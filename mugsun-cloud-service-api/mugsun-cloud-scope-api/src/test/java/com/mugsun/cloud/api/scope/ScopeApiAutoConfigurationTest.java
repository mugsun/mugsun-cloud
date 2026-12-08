package com.mugsun.cloud.api.scope;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.datascope.spi.DataScopeLookupPort;
import com.mugsun.boot.datasource.spi.TenantDatasourceLookupPort;
import com.mugsun.boot.security.spi.ApiScopeLookupPort;
import com.mugsun.boot.security.spi.PasswordPolicyPort;
import com.mugsun.boot.security.spi.PermissionLookupPort;
import com.mugsun.boot.system.spi.ParamLookupPort;
import com.mugsun.boot.tenant.spi.TenantLookupPort;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.rpc.InnerExchangeFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ScopeApiAutoConfigurationTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(ScopeApiAutoConfiguration.class,
			com.mugsun.cloud.rpc.MugsunCloudRpcAutoConfiguration.class))
		.withBean(InnerClient.class, () -> mock(InnerClient.class))
		.withBean(ObjectMapper.class, ObjectMapper::new);

	@Test
	void registersAllSevenRemotePortsWhenNoLocalBeanPresent() {
		runner.run(ctx -> {
			assertThat(ctx).hasSingleBean(ScopeInnerExchange.class);
			assertThat(ctx.getBean(PermissionLookupPort.class)).isInstanceOf(RemotePermissionLookupPort.class);
			assertThat(ctx.getBean(DataScopeLookupPort.class)).isInstanceOf(RemoteDataScopeLookupPort.class);
			assertThat(ctx.getBean(ApiScopeLookupPort.class)).isInstanceOf(RemoteApiScopeLookupPort.class);
			assertThat(ctx.getBean(TenantLookupPort.class)).isInstanceOf(RemoteTenantLookupPort.class);
			assertThat(ctx.getBean(ParamLookupPort.class)).isInstanceOf(RemoteParamLookupPort.class);
			assertThat(ctx.getBean(PasswordPolicyPort.class)).isInstanceOf(RemotePasswordPolicyPort.class);
			assertThat(ctx.getBean(TenantDatasourceLookupPort.class)).isInstanceOf(RemoteTenantDatasourceLookupPort.class);
		});
	}

	@Test
	void backsOffWhenLocalPortsExistInSystemService() {
		PermissionLookupPort localPerm = new PermissionLookupPort() {
			@Override
			public List<String> findPermissions(Long userId) {
				return List.of("*");
			}

			@Override
			public List<String> findRoles(Long userId) {
				return List.of("admin");
			}
		};
		ParamLookupPort localParam = new ParamLookupPort() {
			@Override
			public String getValue(String paramKey) {
				return "local";
			}

			@Override
			public void upsertValue(String paramKey, String paramValue) {
			}
		};
		runner.withBean("localPerm", PermissionLookupPort.class, () -> localPerm)
			.withBean("localParam", ParamLookupPort.class, () -> localParam)
			.run(ctx -> {
				assertThat(ctx.getBean(PermissionLookupPort.class)).isSameAs(localPerm);
				assertThat(ctx.getBean(ParamLookupPort.class)).isSameAs(localParam);
				assertThat(ctx.getBean(TenantLookupPort.class)).isInstanceOf(RemoteTenantLookupPort.class);
			});
	}
}
