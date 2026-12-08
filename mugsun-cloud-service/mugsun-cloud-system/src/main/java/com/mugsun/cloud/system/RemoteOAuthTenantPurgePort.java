package com.mugsun.cloud.system;

import com.mugsun.boot.oauth.spi.OAuthTenantPurgePort;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 删租户时委托登录服务清理 OAuth 客户端与撤销令牌，消除 system 服务复制 OAuth 实体与 Mapper。
 */
@Component
public class RemoteOAuthTenantPurgePort implements OAuthTenantPurgePort {

	private static final Logger log = LoggerFactory.getLogger(RemoteOAuthTenantPurgePort.class);

	private final InnerClient client;
	private final String authServiceId;

	public RemoteOAuthTenantPurgePort(InnerClient client,
									  @Value("${mugsun.cloud.auth.service-id:mugsun-auth}") String authServiceId) {
		this.client = client;
		this.authServiceId = authServiceId;
	}

	@Override
	public void removeByTenantCode(String tenantCode) {
		if (tenantCode == null || tenantCode.isBlank()) {
			return;
		}
		if (!client.reachable(authServiceId)) {
			log.warn("登录服务 {} 未在线，跳过租户 {} 的 OAuth 客户端清理", authServiceId, tenantCode);
			return;
		}
		InnerTenantScope.execute(InnerTenantScope.ALL, () -> {
			client.call(authServiceId, InnerPaths.AUTH_OAUTH_REMOVE_TENANT, Map.of("tenantCode", tenantCode));
			return null;
		});
	}

	@Override
	public void revokeTokensByTenantCode(String tenantCode) {
		if (tenantCode == null || tenantCode.isBlank()) {
			return;
		}
		if (!client.reachable(authServiceId)) {
			return;
		}
		try {
			InnerTenantScope.execute(InnerTenantScope.ALL, () -> {
				client.call(authServiceId, InnerPaths.AUTH_OAUTH_REVOKE_TENANT, Map.of("tenantCode", tenantCode));
				return null;
			});
		} catch (InnerCallException e) {
			log.warn("委托 {} 撤销租户 {} 的 OAuth 令牌失败（{}）：{}", authServiceId, tenantCode, e.kind(), e.getMessage());
		}
	}
}
