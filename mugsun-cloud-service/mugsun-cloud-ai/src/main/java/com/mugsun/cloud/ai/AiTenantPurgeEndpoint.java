package com.mugsun.cloud.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.tenant.TenantCredentialPurger;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.TypedInnerEndpoint;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * AI 服务租户凭据清理内部端点：system 删除租户时委托本服务执行全部 AI 模块的 {@link TenantCredentialPurger}。
 */
@Configuration
public class AiTenantPurgeEndpoint {

	/** 按租户编号清理请求体 */
	public record TenantCodeRequest(String tenantCode) {
	}

	@Bean
	public InnerEndpoint aiTenantPurgeInnerEndpoint(ObjectProvider<TenantCredentialPurger> purgers, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.AI_TENANT_PURGE, TenantCodeRequest.class, mapper, req -> {
			if (req.tenantCode() != null && !req.tenantCode().isBlank()) {
				purgers.orderedStream().forEach(p -> p.purgeByTenantCode(req.tenantCode()));
			}
			return Map.of("ok", true);
		});
	}
}
