package com.mugsun.cloud.api.user;

import com.mugsun.boot.auth.spi.AuthAccount;
import com.mugsun.boot.auth.spi.AuthAccountPort;
import com.mugsun.boot.auth.spi.OpenUserSummary;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 认证账号端口远程实现：auth 服务经内部签名接口读写 system 用户账号，不直连 sys_user 表。
 */
public class RemoteAuthAccountPort implements AuthAccountPort {

	private final UserInnerExchange exchange;

	public RemoteAuthAccountPort(UserInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public AuthAccount findByTenantAndUsername(String tenantId, String username) {
		if (tenantId == null || username == null) {
			return null;
		}
		return exchange.findByTenantAndUsername(tenantId, username);
	}

	@Override
	public AuthAccount findById(Long userId) {
		if (userId == null) {
			return null;
		}
		return exchange.findAuthById(userId);
	}

	@Override
	public AuthAccount findLatestByPhone(String phone) {
		if (phone == null || phone.isBlank()) {
			return null;
		}
		return exchange.findLatestByPhone(phone);
	}

	@Override
	public Map<Long, AuthAccount> findByIdsIgnoreTenant(Collection<Long> userIds) {
		if (userIds == null || userIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, AuthAccount> result = exchange.findAuthByIdsIgnoreTenant(userIds);
		return result == null ? Map.of() : result;
	}

	@Override
	public boolean existsByTenantAndUsername(String tenantId, String username) {
		if (tenantId == null || username == null) {
			return false;
		}
		UserInnerExchange.FlagResponse resp = exchange.existsByTenantAndUsername(tenantId, username);
		return resp != null && resp.value();
	}

	@Override
	public Long registerUserWithRole(String tenantId, String username, String nickname,
									 String encodedPassword, String phone, String roleCode) {
		UserInnerExchange.IdResponse resp = exchange.registerUserWithRole(
			tenantId, username, nickname, encodedPassword, phone, roleCode);
		return resp == null ? null : resp.id();
	}

	@Override
	public AuthAccount createSocialUser(String tenantId, String username, String nickname, String encodedPassword) {
		return exchange.createSocialUser(tenantId, username, nickname, encodedPassword);
	}

	@Override
	public boolean updateNickname(Long userId, String nickname) {
		if (userId == null) {
			return false;
		}
		UserInnerExchange.FlagResponse resp = exchange.updateNickname(userId, nickname);
		return resp != null && resp.value();
	}

	@Override
	public void updatePassword(Long userId, String encodedPassword, int mustChangePassword) {
		if (userId == null) {
			return;
		}
		exchange.updatePassword(userId, encodedPassword, mustChangePassword);
	}

	@Override
	public String findAvatarById(Long userId) {
		if (userId == null) {
			return null;
		}
		UserInnerExchange.TextResponse resp = exchange.findAvatarById(userId);
		return resp == null ? null : resp.value();
	}

	@Override
	public List<OpenUserSummary> listOpenUsers(int limit) {
		List<OpenUserSummary> result = exchange.listOpenUsers(limit);
		return result == null ? List.of() : result;
	}

	@Override
	public long countOpenUsers() {
		UserInnerExchange.CountResponse resp = exchange.countOpenUsers();
		return resp == null ? 0L : resp.count();
	}
}
