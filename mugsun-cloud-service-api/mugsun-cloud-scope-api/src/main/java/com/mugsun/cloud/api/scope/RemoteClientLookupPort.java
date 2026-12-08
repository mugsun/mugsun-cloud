package com.mugsun.cloud.api.scope;

import com.mugsun.boot.client.spi.ClientLookupPort;
import com.mugsun.boot.client.spi.ClientPolicy;
import com.mugsun.cloud.common.inner.InnerTenantScope;

/**
 * 登录客户端策略远程查询实现：auth 服务经内部接口向 system 服务查询客户端配置策略。
 */
public class RemoteClientLookupPort implements ClientLookupPort {

	private final ScopeInnerExchange exchange;

	public RemoteClientLookupPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public ClientPolicy findByClientId(String clientId) {
		if (clientId == null || clientId.isBlank()) {
			return null;
		}
		return InnerTenantScope.execute(InnerTenantScope.ALL, () -> exchange.findClientById(clientId));
	}
}
