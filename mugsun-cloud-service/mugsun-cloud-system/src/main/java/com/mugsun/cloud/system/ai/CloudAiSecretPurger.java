package com.mugsun.cloud.system.ai;

import com.mugsun.boot.tenant.TenantCredentialPurger;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import com.mugsun.cloud.common.inner.ServiceNames;
import com.mugsun.cloud.module.CloudAiModuleStatus;
import com.mugsun.core.tool.exception.ServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 删租户时委托 AI 服务清理该租户的 AI 密钥，彻底消除 system 服务复制 AI 模块实体与 Mapper 的跨库耦合。
 *
 * <p>失败不静默（架构「接下来在 main 上」第 4 项）：本部署在配置层面开启了 AI（{@code mugsun.ai.enabled}）
 * 时，AI 服务不可达或内部调用失败都抛 {@link ServiceException}，删租户的事务随之回滚，调用方明确知道
 * 没清成、删一下也没删成。只有部署层面显式关掉 AI（{@code MUGSUN_AI_ENABLED=false}）才跳过清理——
 * 那种部署里本就没有 AI 数据。运行时的参数开关 {@code ai.module.enabled} 只管菜单与功能显隐，
 * 不改变这里的口径：关着的时候数据照样要清，或等 AI 在线时清。
 */
@Component
public class CloudAiSecretPurger implements TenantCredentialPurger {

	private static final Logger log = LoggerFactory.getLogger(CloudAiSecretPurger.class);

	/** 没清成时统一的话术：调用方（删租户）看到的是业务异常，事务回滚后再删即可重试 */
	static final String NOT_PURGED = "AI 服务暂时不可用，租户的 AI 密钥没有清理干净，删除已取消，请稍后重试";

	private final InnerClient client;
	private final ServiceNames names;
	private final CloudAiModuleStatus aiStatus;

	public CloudAiSecretPurger(InnerClient client, ServiceNames names, CloudAiModuleStatus aiStatus) {
		this.client = client;
		this.names = names;
		this.aiStatus = aiStatus;
	}

	@Override
	public void purgeByTenantCode(String tenantCode) {
		if (tenantCode == null || tenantCode.isBlank()) {
			return;
		}
		if (!aiStatus.switchedOn()) {
			log.info("本部署已在配置层面关闭 AI 服务（mugsun.ai.enabled），跳过租户 {} 的 AI 密钥清理", tenantCode);
			return;
		}
		String ai = names.ai();
		if (!client.reachable(ai)) {
			log.warn("AI 服务 {} 未在线，租户 {} 的 AI 密钥无法确认清理，删租户中止", ai, tenantCode);
			throw new ServiceException(NOT_PURGED);
		}
		try {
			InnerTenantScope.execute(InnerTenantScope.ALL, () -> {
				client.call(ai, InnerPaths.AI_TENANT_PURGE, Map.of("tenantCode", tenantCode));
				return null;
			});
		} catch (InnerCallException e) {
			log.warn("调用 AI 服务清理租户 {} 的密钥失败（{}），删租户中止", tenantCode, e.kind());
			throw new ServiceException(NOT_PURGED);
		}
	}
}
