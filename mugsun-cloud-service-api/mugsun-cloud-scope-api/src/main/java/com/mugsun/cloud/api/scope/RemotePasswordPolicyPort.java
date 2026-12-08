package com.mugsun.cloud.api.scope;

import com.mugsun.boot.security.spi.PasswordPolicyPort;
import com.mugsun.cloud.common.inner.InnerTenantScope;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 密码合规与历史防重远程实现：经内部接口向 system 服务查询须改密标记、历史密码密文与改密时间。
 */
public class RemotePasswordPolicyPort implements PasswordPolicyPort {

	private final ScopeInnerExchange exchange;

	public RemotePasswordPolicyPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public boolean isMustChangePassword(Long userId) {
		if (userId == null) {
			return false;
		}
		ScopeInnerExchange.FlagResult result = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.isMustChangePassword(userId));
		return result != null && result.value();
	}

	@Override
	public List<String> findRecentEncodedPasswords(Long userId, int limit) {
		if (userId == null || limit <= 0) {
			return List.of();
		}
		List<String> list = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.findRecentEncodedPasswords(userId, limit));
		return list == null ? List.of() : list;
	}

	@Override
	public void recordPassword(Long userId, String encodedPassword) {
		if (userId == null || encodedPassword == null) {
			return;
		}
		InnerTenantScope.execute(InnerTenantScope.ALL, () -> {
			exchange.recordPassword(userId, encodedPassword);
			return null;
		});
	}

	@Override
	public LocalDateTime findLatestPasswordTime(Long userId) {
		if (userId == null) {
			return null;
		}
		ScopeInnerExchange.PasswordTime result = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.findLatestPasswordTime(userId));
		return result == null ? null : result.time();
	}
}
