package com.mugsun.cloud.api.system;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.rpc.InnerExchangeFactory;

import java.util.List;
import java.util.Objects;

/**
 * 业务微服务向 system 服务查询用户摘要与字典项的远程客户端，底层委托声明式 {@link SystemInnerExchange} 代理执行。
 */
public class SystemApiClient {

	private final SystemInnerExchange exchange;

	public SystemApiClient(SystemInnerExchange exchange) {
		this.exchange = Objects.requireNonNull(exchange, "exchange must not be null");
	}

	public SystemApiClient(InnerClient client, String service) {
		this(new InnerExchangeFactory(client, resolveMapper(client)).create(SystemInnerExchange.class, service));
	}

	/** 按编号查询当前租户下的用户非敏感摘要；不存在时返回 null，调用失败抛 InnerCallException */
	public SystemApi.UserSummary findUser(Long userId) {
		if (userId == null) {
			return null;
		}
		return exchange.findUser(userId).orElse(null);
	}

	/** 查询用户非敏感摘要，system 不可用或触发熔断时降级返回 null */
	public SystemApi.UserSummary findUserOrNull(Long userId) {
		if (userId == null) {
			return null;
		}
		return exchange.findUserOrEmpty(userId).orElse(null);
	}

	/** 按字典编码查询字典项列表；编码为空返回空列表，调用失败抛 InnerCallException */
	public List<SystemApi.DictItem> listDictItems(String code) {
		if (code == null || code.isBlank()) {
			return List.of();
		}
		return exchange.listDictItems(code);
	}

	/** 查询字典项列表，system 不可用或触发熔断时降级返回空列表 */
	public List<SystemApi.DictItem> listDictItemsOrEmpty(String code) {
		if (code == null || code.isBlank()) {
			return List.of();
		}
		return exchange.listDictItemsOrEmpty(code);
	}

	private static ObjectMapper resolveMapper(InnerClient client) {
		ObjectMapper mapper = client != null ? client.objectMapper() : null;
		return mapper != null ? mapper : new ObjectMapper();
	}
}
