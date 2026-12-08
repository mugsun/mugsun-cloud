package com.mugsun.cloud.api.scope;

import com.mugsun.boot.system.spi.ParamLookupPort;
import com.mugsun.cloud.common.inner.InnerTenantScope;

/**
 * 系统参数远程读写实现：经内部接口向 system 服务读写全局参数，配合 {@code ParamService} 两级缓存使用。
 */
public class RemoteParamLookupPort implements ParamLookupPort {

	private final ScopeInnerExchange exchange;

	public RemoteParamLookupPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public String getValue(String paramKey) {
		if (paramKey == null || paramKey.isBlank()) {
			return null;
		}
		ScopeInnerExchange.ParamValue result = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.getParamValue(paramKey));
		return result == null ? null : result.value();
	}

	@Override
	public void upsertValue(String paramKey, String paramValue) {
		InnerTenantScope.execute(InnerTenantScope.ALL, () -> {
			exchange.upsertParamValue(paramKey, paramValue);
			return null;
		});
	}
}
