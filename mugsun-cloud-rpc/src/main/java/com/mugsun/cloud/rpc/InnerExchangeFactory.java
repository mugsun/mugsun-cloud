package com.mugsun.cloud.rpc;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.core.tool.api.R;
import com.mugsun.core.tool.api.ResultCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Proxy;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 声明式内部调用代理工厂：为标注了 {@link InnerExchange} 的接口生成 JDK 动态代理，
 * 自动完成参数序列化、调用 {@link InnerClient}、按泛型强类型反序列化以及零样板自动降级。
 */
public class InnerExchangeFactory {

	private static final Logger log = LoggerFactory.getLogger(InnerExchangeFactory.class);

	private final InnerClient client;
	private final ObjectMapper objectMapper;
	private final Environment environment;

	public InnerExchangeFactory(InnerClient client, ObjectMapper objectMapper) {
		this(client, objectMapper, null);
	}

	public InnerExchangeFactory(InnerClient client, ObjectMapper objectMapper, Environment environment) {
		this.client = Objects.requireNonNull(client, "client must not be null");
		this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
		this.environment = environment;
	}

	/** 按接口注解配置的目标服务名创建代理 */
	public <T> T create(Class<T> exchangeType) {
		InnerExchange meta = exchangeType.getAnnotation(InnerExchange.class);
		if (meta == null) {
			throw new IllegalArgumentException(exchangeType.getName() + " 缺少 @InnerExchange 注解");
		}
		String service = meta.service();
		if (environment != null && !meta.serviceProperty().isBlank()) {
			service = environment.getProperty(meta.serviceProperty(), service);
		}
		return create(exchangeType, service);
	}

	/** 显式指定目标服务名创建代理（适合同一契约接口指向自定义服务名或单元测试） */
	@SuppressWarnings("unchecked")
	public <T> T create(Class<T> exchangeType, String serviceId) {
		Objects.requireNonNull(exchangeType, "exchangeType must not be null");
		if (!exchangeType.isInterface()) {
			throw new IllegalArgumentException("@InnerExchange 只能用于接口：" + exchangeType.getName());
		}
		InnerExchange classMeta = exchangeType.getAnnotation(InnerExchange.class);
		boolean defaultSlow = classMeta != null && classMeta.slow();
		if (serviceId == null || serviceId.isBlank()) {
			throw new IllegalArgumentException("目标服务名不能为空：" + exchangeType.getName());
		}

		InvocationHandler handler = (proxy, method, args) -> {
			if (method.getDeclaringClass() == Object.class) {
				return handleObjectMethod(exchangeType, serviceId, proxy, method, args);
			}
			if (method.isDefault()) {
				return InvocationHandler.invokeDefault(proxy, method, args);
			}
			InnerMethod methodMeta = method.getAnnotation(InnerMethod.class);
			if (methodMeta == null) {
				throw new IllegalStateException("声明式内部调用方法缺少 @InnerMethod 注解：" + method);
			}
			Object requestBody = buildRequestBody(method, args);
			boolean slow = methodMeta.slow() || defaultSlow;
			try {
				JsonNode response = slow
					? client.callSlow(serviceId, methodMeta.value(), requestBody)
					: client.call(serviceId, methodMeta.value(), requestBody);
				return decodeResponse(method, response);
			} catch (InnerCallException e) {
				if (methodMeta.fallback() == InnerFallback.EMPTY) {
					log.warn("声明式内部调用 {} {} 触发自动空降级（{}）：{}",
						serviceId, methodMeta.value(), e.kind(), e.getMessage());
					return emptyFallback(method, e);
				}
				throw e;
			}
		};

		return (T) Proxy.newProxyInstance(exchangeType.getClassLoader(), new Class<?>[]{exchangeType}, handler);
	}

	private Object buildRequestBody(Method method, Object[] args) {
		if (args == null || args.length == 0) {
			return Map.of();
		}
		Parameter[] parameters = method.getParameters();
		if (args.length == 1 && !parameters[0].isAnnotationPresent(InnerParam.class)) {
			return args[0] == null ? Map.of() : args[0];
		}
		Map<String, Object> body = new LinkedHashMap<>();
		for (int i = 0; i < parameters.length; i++) {
			InnerParam ann = parameters[i].getAnnotation(InnerParam.class);
			String name = (ann != null && !ann.value().isBlank()) ? ann.value() : parameters[i].getName();
			if (args[i] != null) {
				body.put(name, args[i]);
			}
		}
		return body;
	}

	private Object decodeResponse(Method method, JsonNode response) {
		Class<?> rawReturn = method.getReturnType();
		if (rawReturn == void.class || rawReturn == Void.class) {
			return null;
		}
		if (rawReturn == JsonNode.class) {
			return response;
		}
		boolean isNull = response == null || response.isNull() || response.isMissingNode();
		if (rawReturn == Optional.class) {
			if (isNull) {
				return Optional.empty();
			}
			Type innerType = extractTypeArg(method.getGenericReturnType(), 0);
			JavaType javaType = objectMapper.getTypeFactory().constructType(innerType);
			return Optional.ofNullable(objectMapper.convertValue(response, javaType));
		}
		if (isNull) {
			return emptyForNull(rawReturn);
		}
		JavaType javaType = objectMapper.getTypeFactory().constructType(method.getGenericReturnType());
		return objectMapper.convertValue(response, javaType);
	}

	private static Object emptyFallback(Method method, InnerCallException cause) {
		Class<?> raw = method.getReturnType();
		if (raw == R.class) {
			return R.fail(ResultCode.SERVER_ERROR, cause.getMessage());
		}
		return emptyForNull(raw);
	}

	private static Object emptyForNull(Class<?> raw) {
		if (raw == Optional.class) {
			return Optional.empty();
		}
		if (raw == List.class || raw == Collection.class || raw == Iterable.class) {
			return List.of();
		}
		if (raw == Set.class) {
			return Set.of();
		}
		if (raw == Map.class) {
			return Map.of();
		}
		if (raw == boolean.class) {
			return false;
		}
		if (raw == int.class) {
			return 0;
		}
		if (raw == long.class) {
			return 0L;
		}
		if (raw == double.class) {
			return 0.0d;
		}
		return null;
	}

	private static Type extractTypeArg(Type genericType, int index) {
		if (genericType instanceof ParameterizedType pt && pt.getActualTypeArguments().length > index) {
			return pt.getActualTypeArguments()[index];
		}
		return Object.class;
	}

	private static Object handleObjectMethod(Class<?> type, String serviceId, Object proxy, Method method, Object[] args) {
		return switch (method.getName()) {
			case "toString" -> "InnerExchangeProxy[" + type.getSimpleName() + "->" + serviceId + "]";
			case "hashCode" -> System.identityHashCode(proxy);
			case "equals" -> proxy == args[0];
			default -> null;
		};
	}
}
