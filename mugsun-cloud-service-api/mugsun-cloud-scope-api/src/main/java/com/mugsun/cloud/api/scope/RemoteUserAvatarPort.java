package com.mugsun.cloud.api.scope;

import com.mugsun.boot.system.spi.UserAvatarPort;
import com.mugsun.cloud.common.inner.InnerTenantScope;

/**
 * 用户头像远程写入实现：文件和短信服务或 auth 服务更新头像时委托 system 服务写 sys_user.avatar。
 */
public class RemoteUserAvatarPort implements UserAvatarPort {

	private final ScopeInnerExchange exchange;

	public RemoteUserAvatarPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public void write(long userId, String avatar) {
		InnerTenantScope.execute(InnerTenantScope.ALL, () -> {
			exchange.writeUserAvatar(userId, avatar);
			return null;
		});
	}
}
