package com.mugsun.cloud.system.ai;

import com.mugsun.boot.tenant.TenantCredentialPurger;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import com.mugsun.cloud.common.inner.ServiceNames;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 删租户时委托 AI 服务清理该租户的 AI 密钥，彻底消除 system 服务复制 AI 模块实体与 Mapper 的跨库耦合。
 */
@Component
public class CloudAiSecretPurger implements TenantCredentialPurger {

	private static final Logger log = LoggerFactory.getLogger(CloudAiSecretPurger.class);

	private final InnerClient client;
	private final ServiceNames names;

	public CloudAiSecretPurger(InnerClient client, ServiceNames names) {
		this.client = client;
		this.names = names;
	}

	@Override
	public void purgeByTenantCode(String tenantCode) {
		if (tenantCode == null || tenantCode.isBlank()) {
			return;
		}
		String ai = names.ai();
		if (!client.reachable(ai)) {
			log.info("AI 服务 {} 未部署或未在线，跳过租户 {} 的 AI 密钥清理", ai, tenantCode);
			return;
		}
		InnerTenantScope.execute(InnerTenantScope.ALL, () -> {
			client.call(ai, InnerPaths.AI_TENANT_PURGE, Map.of("tenantCode", tenantCode));
			return null;
		});
	}
}
