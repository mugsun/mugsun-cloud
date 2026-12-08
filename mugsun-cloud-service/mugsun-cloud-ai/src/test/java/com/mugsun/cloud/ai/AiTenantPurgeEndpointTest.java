package com.mugsun.cloud.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.tenant.TenantCredentialPurger;
import com.mugsun.cloud.common.inner.InnerCall;
import com.mugsun.cloud.common.inner.InnerPaths;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiTenantPurgeEndpointTest {

	@Test
	@SuppressWarnings("unchecked")
	void invokesAllLocalCredentialPurgers() {
		ObjectMapper mapper = new ObjectMapper();
		TenantCredentialPurger purger = mock(TenantCredentialPurger.class);
		ObjectProvider<TenantCredentialPurger> provider = mock(ObjectProvider.class);
		when(provider.orderedStream()).thenReturn(Stream.of(purger));

		var ep = new AiTenantPurgeEndpoint().aiTenantPurgeInnerEndpoint(provider, mapper);
		assertThat(ep.path()).isEqualTo(InnerPaths.AI_TENANT_PURGE);
		ep.handle(new InnerCall("mugsun-system", "-1", mapper.valueToTree(Map.of("tenantCode", "100001"))));

		verify(purger).purgeByTenantCode("100001");
	}
}
