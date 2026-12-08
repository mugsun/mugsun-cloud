package com.mugsun.cloud.api.scope;

import com.mugsun.boot.system.spi.MenuCheckPort;
import com.mugsun.cloud.common.inner.InnerTenantScope;

/**
 * 菜单存在性远程校验实现：代码生成服务经内部接口向 system 服务校验父菜单编号是否存在。
 */
public class RemoteMenuCheckPort implements MenuCheckPort {

	private final ScopeInnerExchange exchange;

	public RemoteMenuCheckPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public boolean exists(Long id) {
		if (id == null) {
			return false;
		}
		ScopeInnerExchange.FlagResult res = InnerTenantScope.execute(InnerTenantScope.ALL, () -> exchange.menuExists(id));
		return res != null && res.value();
	}
}
