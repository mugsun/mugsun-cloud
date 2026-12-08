package com.mugsun.cloud.system.ai;

import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.common.inner.ServiceNames;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 删租户时委托 AI 服务清理密钥：AI 在线时发起内部调用，未部署或租户编码为空时跳过。
 */
class CloudAiSecretPurgerTest {

	private final InnerClient client = mock(InnerClient.class);
	private final ServiceNames names = new ServiceNames("mugsun-gis", "mugsun-track", "mugsun-ai");
	private final CloudAiSecretPurger purger = new CloudAiSecretPurger(client, names);

	@Test
	void callsAiServiceWhenReachable() {
		when(client.reachable("mugsun-ai")).thenReturn(true);

		purger.purgeByTenantCode("T10001");

		verify(client).call("mugsun-ai", InnerPaths.AI_TENANT_PURGE, Map.of("tenantCode", "T10001"));
	}

	@Test
	void skipsWhenAiServiceIsNotDeployed() {
		when(client.reachable("mugsun-ai")).thenReturn(false);

		purger.purgeByTenantCode("T10001");

		verify(client, never()).call("mugsun-ai", InnerPaths.AI_TENANT_PURGE, Map.of("tenantCode", "T10001"));
	}

	@Test
	void doesNothingWithoutATenantCode() {
		purger.purgeByTenantCode(null);
		purger.purgeByTenantCode("");
		purger.purgeByTenantCode("  ");

		verifyNoInteractions(client);
	}
}
