package com.mugsun.cloud.rpc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.cloud.common.inner.InnerCall;
import com.mugsun.cloud.common.inner.InnerEndpoint;

import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * 强类型内部接口适配器：把 {@link InnerCall} 的 {@code JsonNode} 请求体自动反序列化为强类型请求对象（如 Java {@code record}），
 * 让被调服务端写一个 {@link InnerEndpoint} 只需数行代码，告别手工拆字段。
 *
 * @param <Req>  请求 DTO 类型
 * @param <Resp> 响应 DTO 类型
 */
public final class TypedInnerEndpoint<Req, Resp> implements InnerEndpoint {

	private final String path;
	private final Class<Req> requestType;
	private final ObjectMapper objectMapper;
	private final BiFunction<InnerCall, Req, Resp> handler;

	public TypedInnerEndpoint(String path, Class<Req> requestType, ObjectMapper objectMapper,
							  BiFunction<InnerCall, Req, Resp> handler) {
		this.path = Objects.requireNonNull(path, "path must not be null");
		this.requestType = Objects.requireNonNull(requestType, "requestType must not be null");
		this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
		this.handler = Objects.requireNonNull(handler, "handler must not be null");
	}

	/** 创建仅关心请求体的强类型内部接口 */
	public static <Req, Resp> TypedInnerEndpoint<Req, Resp> of(String path, Class<Req> requestType,
															   ObjectMapper objectMapper,
															   Function<Req, Resp> handler) {
		Objects.requireNonNull(handler, "handler must not be null");
		return new TypedInnerEndpoint<>(path, requestType, objectMapper, (call, req) -> handler.apply(req));
	}

	/** 创建同时需要调用元信息（caller/tenant）与强类型请求体的内部接口 */
	public static <Req, Resp> TypedInnerEndpoint<Req, Resp> withCall(String path, Class<Req> requestType,
																	 ObjectMapper objectMapper,
																	 BiFunction<InnerCall, Req, Resp> handler) {
		return new TypedInnerEndpoint<>(path, requestType, objectMapper, handler);
	}

	@Override
	public String path() {
		return path;
	}

	@Override
	public Object handle(InnerCall call) {
		Req req = objectMapper.convertValue(call.body(), requestType);
		return handler.apply(call, req);
	}
}
