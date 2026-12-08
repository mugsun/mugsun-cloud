package com.mugsun.cloud.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.oauth.spi.OAuthTenantPurgePort;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.TypedInnerEndpoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * 登录服务 OAuth 租户清理内部端点：system 删除租户时委托本服务删除该租户的 OAuth 客户端并撤销其令牌。
 */
@Configuration
public class OAuthTenantPurgeEndpoints {

	/** 按租户编号清理请求体 */
	public record TenantCodeRequest(String tenantCode) {
	}

	@Bean
	public InnerEndpoint oauthRemoveTenantEndpoint(OAuthTenantPurgePort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.AUTH_OAUTH_REMOVE_TENANT, TenantCodeRequest.class, mapper, req -> {
			port.removeByTenantCode(req.tenantCode());
			return Map.of("ok", true);
		});
	}

	@Bean
	public InnerEndpoint oauthRevokeTenantEndpoint(OAuthTenantPurgePort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.AUTH_OAUTH_REVOKE_TENANT, TenantCodeRequest.class, mapper, req -> {
			port.revokeTokensByTenantCode(req.tenantCode());
			return Map.of("ok", true);
		});
	}
}
