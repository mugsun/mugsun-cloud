package com.mugsun.cloud.system.ai;

import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.common.inner.ServiceNames;
import com.mugsun.cloud.module.CloudAiModuleStatus;
import com.mugsun.core.tool.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 删租户时委托 AI 服务清理密钥（架构「接下来在 main 上」第 4 项）：
 * 配置层面开着 AI 时，在线才发起内部调用，不可达或调用失败都抛错中止删除（事务回滚），不静默成功；
 * 部署层面显式关掉 AI（{@code MUGSUN_AI_ENABLED=false}）时才跳过。
 */
class CloudAiSecretPurgerTest {

	private final InnerClient client = mock(InnerClient.class);
	private final ServiceNames names = new ServiceNames("mugsun-gis", "mugsun-track", "mugsun-ai");
	private final CloudAiModuleStatus aiStatus = mock(CloudAiModuleStatus.class);
	private final CloudAiSecretPurger purger = new CloudAiSecretPurger(client, names, aiStatus);

	@Test
	void callsAiServiceWhenReachable() {
		when(aiStatus.switchedOn()).thenReturn(true);
		when(client.reachable("mugsun-ai")).thenReturn(true);

		purger.purgeByTenantCode("T10001");

		verify(client).call("mugsun-ai", InnerPaths.AI_TENANT_PURGE, Map.of("tenantCode", "T10001"));
	}

	@Test
	void failsTheDeletionWhenAiIsSwitchedOnButUnreachable() {
		when(aiStatus.switchedOn()).thenReturn(true);
		when(client.reachable("mugsun-ai")).thenReturn(false);

		assertThatThrownBy(() -> purger.purgeByTenantCode("T10001"))
			.isInstanceOf(ServiceException.class)
			.hasMessageContaining("没有清理干净");

		verify(client, never()).call(eq("mugsun-ai"), eq(InnerPaths.AI_TENANT_PURGE), any());
	}

	@Test
	void failsTheDeletionWhenThePurgeCallFails() {
		when(aiStatus.switchedOn()).thenReturn(true);
		when(client.reachable("mugsun-ai")).thenReturn(true);
		doThrow(new InnerCallException(InnerCallException.Kind.BUSY, "busy"))
			.when(client).call(eq("mugsun-ai"), eq(InnerPaths.AI_TENANT_PURGE), any());

		assertThatThrownBy(() -> purger.purgeByTenantCode("T10001"))
			.isInstanceOf(ServiceException.class)
			.hasMessageContaining("没有清理干净");
	}

	@Test
	void skipsOnlyWhenAiIsSwitchedOffInConfig() {
		when(aiStatus.switchedOn()).thenReturn(false);

		purger.purgeByTenantCode("T10001");

		verifyNoInteractions(client);
	}

	@Test
	void doesNothingWithoutATenantCode() {
		purger.purgeByTenantCode(null);
		purger.purgeByTenantCode("");
		purger.purgeByTenantCode("  ");

		verifyNoInteractions(client);
	}
}
