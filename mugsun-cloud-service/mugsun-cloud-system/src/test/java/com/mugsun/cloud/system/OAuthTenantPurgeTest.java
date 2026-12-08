package com.mugsun.cloud.system;

import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OAuthTenantPurgeTest {

	@Test
	void forwardsRemoveAndRevokeWhenAuthReachable() {
		InnerClient client = mock(InnerClient.class);
		when(client.reachable("mugsun-auth")).thenReturn(true);
		RemoteOAuthTenantPurgePort port = new RemoteOAuthTenantPurgePort(client, "mugsun-auth");

		port.removeByTenantCode("100001");
		port.revokeTokensByTenantCode("100001");

		verify(client).call("mugsun-auth", InnerPaths.AUTH_OAUTH_REMOVE_TENANT, Map.of("tenantCode", "100001"));
		verify(client).call("mugsun-auth", InnerPaths.AUTH_OAUTH_REVOKE_TENANT, Map.of("tenantCode", "100001"));
	}

	@Test
	void skipsWhenAuthOffline() {
		InnerClient client = mock(InnerClient.class);
		when(client.reachable("mugsun-auth")).thenReturn(false);
		RemoteOAuthTenantPurgePort port = new RemoteOAuthTenantPurgePort(client, "mugsun-auth");

		port.removeByTenantCode("100001");
		port.revokeTokensByTenantCode("100001");

		verify(client, never()).call("mugsun-auth", InnerPaths.AUTH_OAUTH_REMOVE_TENANT, Map.of("tenantCode", "100001"));
	}
}
