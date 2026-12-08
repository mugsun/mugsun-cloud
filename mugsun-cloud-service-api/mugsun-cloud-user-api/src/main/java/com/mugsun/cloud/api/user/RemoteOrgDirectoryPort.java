package com.mugsun.cloud.api.user;

import com.mugsun.boot.system.spi.OrgDirectoryPort;
import com.mugsun.boot.system.spi.UserOption;
import com.mugsun.boot.system.spi.UserProfile;
import com.mugsun.cloud.common.inner.InnerTenantScope;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 组织与用户目录远程实现：非 system 微服务经内部签名接口向 system 批量查询用户与部门只读信息。
 */
public class RemoteOrgDirectoryPort implements OrgDirectoryPort {

	private final UserInnerExchange exchange;

	public RemoteOrgDirectoryPort(UserInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public UserProfile findUserById(Long userId) {
		if (userId == null) {
			return null;
		}
		return InnerTenantScope.execute(InnerTenantScope.ALL, () -> exchange.findUserById(userId));
	}

	@Override
	public Map<Long, UserProfile> findUsersByIds(Collection<Long> userIds) {
		if (userIds == null || userIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, UserProfile> result = InnerTenantScope.execute(currentOrAll(),
			() -> exchange.findUsersByIds(userIds));
		return result == null ? Map.of() : result;
	}

	@Override
	public Map<Long, String> findDisplayNamesByIds(Collection<Long> userIds) {
		if (userIds == null || userIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, String> result = InnerTenantScope.execute(currentOrAll(),
			() -> exchange.findDisplayNamesByIds(userIds));
		return result == null ? Map.of() : result;
	}

	@Override
	public List<Long> findUserIdsByKeyword(String keyword) {
		if (keyword == null || keyword.isBlank()) {
			return List.of();
		}
		List<Long> result = InnerTenantScope.execute(currentOrAll(),
			() -> exchange.findUserIdsByKeyword(keyword));
		return result == null ? List.of() : result;
	}

	@Override
	public List<UserOption> searchUserOptions(String keyword, List<Long> ids) {
		List<UserOption> result = InnerTenantScope.execute(currentOrAll(),
			() -> exchange.searchUserOptions(keyword, ids));
		return result == null ? List.of() : result;
	}

	@Override
	public Map<Long, String> findDeptNamesByIds(Collection<Long> deptIds) {
		if (deptIds == null || deptIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, String> result = InnerTenantScope.execute(currentOrAll(),
			() -> exchange.findDeptNamesByIds(deptIds));
		return result == null ? Map.of() : result;
	}

	@Override
	public List<Long> findActiveAdminUserIds(String tenantId) {
		if (tenantId == null || tenantId.isBlank()) {
			return List.of();
		}
		List<Long> result = InnerTenantScope.execute(tenantId,
			() -> exchange.findActiveAdminUserIds(tenantId));
		return result == null ? List.of() : result;
	}

	private static String currentOrAll() {
		try {
			String cur = InnerTenantScope.currentTenant();
			return cur == null || cur.isBlank() ? InnerTenantScope.ALL : cur;
		} catch (RuntimeException ignored) {
			return InnerTenantScope.ALL;
		}
	}
}
