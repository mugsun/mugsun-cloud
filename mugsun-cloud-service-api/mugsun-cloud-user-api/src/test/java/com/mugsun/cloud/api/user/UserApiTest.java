package com.mugsun.cloud.api.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.auth.spi.AuthAccount;
import com.mugsun.boot.auth.spi.AuthAccountPort;
import com.mugsun.boot.auth.spi.OpenUserSummary;
import com.mugsun.boot.system.spi.FormSchemaSnapshot;
import com.mugsun.boot.system.spi.OrgDirectoryPort;
import com.mugsun.boot.system.spi.OverviewCounts;
import com.mugsun.boot.system.spi.ReportDatasetMeta;
import com.mugsun.boot.system.spi.SystemAnalyticsPort;
import com.mugsun.boot.system.spi.UserOption;
import com.mugsun.boot.system.spi.UserProfile;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import com.mugsun.cloud.rpc.InnerExchangeFactory;
import com.mugsun.cloud.rpc.MugsunCloudRpcAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证 user-api 远程组织目录、认证账号客户端及自动配置顺序。
 */
class UserApiTest {

	private final ObjectMapper mapper = new ObjectMapper();

	@Test
	void orgDirectoryRemotePortDelegatesAndDeserializesTypedCollections() throws Exception {
		InnerClient client = mock(InnerClient.class);
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_ORG_USER_BY_ID), any()))
			.thenReturn(mapper.valueToTree(new UserProfile(1L, "admin", "超管", 10L, "13800138000", "a@b.c", 1, "000000", 0)));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_ORG_DISPLAY_NAMES), any()))
			.thenReturn(mapper.valueToTree(Map.of(1L, "超管", 2L, "张三")));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_ORG_USER_OPTIONS), any()))
			.thenReturn(mapper.valueToTree(List.of(new UserOption(1L, "超管（admin）"))));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_ORG_DEPT_NAMES), any()))
			.thenReturn(mapper.valueToTree(Map.of(10L, "研发部")));

		UserInnerExchange exchange = new InnerExchangeFactory(client, mapper).create(UserInnerExchange.class, "mugsun-system");
		RemoteOrgDirectoryPort port = new RemoteOrgDirectoryPort(exchange);

		assertThat(port.findUserById(1L).displayName()).isEqualTo("超管");
		assertThat(port.findDisplayNamesByIds(List.of(1L, 2L))).containsEntry(1L, "超管").containsEntry(2L, "张三");
		assertThat(port.searchUserOptions("ad", null)).containsExactly(new UserOption(1L, "超管（admin）"));
		assertThat(port.findDeptNamesByIds(List.of(10L))).containsEntry(10L, "研发部");
		assertThat(port.findUsersByIds(List.of())).isEmpty();
	}

	@Test
	void authAccountRemotePortHandlesReadsAndMutations() {
		InnerClient client = mock(InnerClient.class);
		AuthAccount acc = new AuthAccount(7L, "alice", "爱丽丝", "{bcrypt}x", "13900000000", "a@m.c", 1, "000000", 0);
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_AUTH_BY_TENANT_USERNAME), any()))
			.thenReturn(mapper.valueToTree(acc));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_AUTH_EXISTS_USERNAME), any()))
			.thenReturn(mapper.valueToTree(new UserInnerExchange.FlagResponse(true)));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_AUTH_REGISTER), any()))
			.thenReturn(mapper.valueToTree(new UserInnerExchange.IdResponse(99L)));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_AUTH_AVATAR), any()))
			.thenReturn(mapper.valueToTree(new UserInnerExchange.TextResponse("/file/a.png")));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_AUTH_OPEN_USERS), any()))
			.thenReturn(mapper.valueToTree(List.of(new OpenUserSummary("alice", "爱丽丝"))));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_AUTH_OPEN_USER_COUNT), any()))
			.thenReturn(mapper.valueToTree(new UserInnerExchange.CountResponse(12L)));

		UserInnerExchange exchange = new InnerExchangeFactory(client, mapper).create(UserInnerExchange.class, "mugsun-system");
		RemoteAuthAccountPort port = new RemoteAuthAccountPort(exchange);

		assertThat(port.findByTenantAndUsername("000000", "alice")).isEqualTo(acc);
		assertThat(port.existsByTenantAndUsername("000000", "alice")).isTrue();
		assertThat(port.registerUserWithRole("000000", "bob", "鲍勃", "enc", null, "user")).isEqualTo(99L);
		assertThat(port.findAvatarById(7L)).isEqualTo("/file/a.png");
		assertThat(port.listOpenUsers(20)).containsExactly(new OpenUserSummary("alice", "爱丽丝"));
		assertThat(port.countOpenUsers()).isEqualTo(12L);
		port.updatePassword(7L, "enc2", 0);
		verify(client).call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_AUTH_UPDATE_PASSWORD), any());
	}

	@Test
	void authAccountAndOrgLookupBindInnerTenantScopeWithoutSession() {
		InnerClient client = mock(InnerClient.class);
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_AUTH_BY_TENANT_USERNAME), any())).thenAnswer(inv -> {
			assertThat(InnerTenantScope.currentTenant()).isEqualTo(InnerTenantScope.ALL);
			return mapper.valueToTree(new AuthAccount(1L, "admin", "超管", "h", null, null, 1, "000000", 0));
		});
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_ORG_ACTIVE_ADMINS), any())).thenAnswer(inv -> {
			assertThat(InnerTenantScope.currentTenant()).isEqualTo("100001");
			return mapper.valueToTree(List.of(1L));
		});

		UserInnerExchange exchange = new InnerExchangeFactory(client, mapper).create(UserInnerExchange.class, "mugsun-system");
		assertThat(new RemoteAuthAccountPort(exchange).findByTenantAndUsername("000000", "admin").id()).isEqualTo(1L);
		assertThat(new RemoteOrgDirectoryPort(exchange).findActiveAdminUserIds("100001")).containsExactly(1L);
	}

	@Test
	void autoConfigurationOrdersAfterRpcAutoConfiguration() {
		new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(UserApiAutoConfiguration.class, MugsunCloudRpcAutoConfiguration.class))
			.withBean(InnerClient.class, () -> mock(InnerClient.class))
			.withBean(ObjectMapper.class, ObjectMapper::new)
			.run(ctx -> {
				assertThat(ctx).hasSingleBean(UserInnerExchange.class);
				assertThat(ctx).hasSingleBean(OrgDirectoryPort.class);
				assertThat(ctx).hasSingleBean(AuthAccountPort.class);
				assertThat(ctx).hasSingleBean(SystemAnalyticsPort.class);
				assertThat(ctx.getBean(SystemAnalyticsPort.class)).isInstanceOf(RemoteSystemAnalyticsPort.class);
			});
	}

	@Test
	void systemAnalyticsRemotePortDelegatesTypedResults() {
		InnerClient client = mock(InnerClient.class);
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_ANALYTICS_OVERVIEW), any()))
			.thenReturn(mapper.valueToTree(new OverviewCounts(3L, 2L, 1L)));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_ANALYTICS_DATASETS), any()))
			.thenReturn(mapper.valueToTree(List.of(
				new ReportDatasetMeta("user_status", "用户状态分布", "org", "desc", List.of("name", "value")))));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_ANALYTICS_QUERY), any()))
			.thenReturn(mapper.valueToTree(List.of(Map.of("name", "启用", "key", "enabled", "value", 4))));
		when(client.call(eq("mugsun-system"), eq(InnerPaths.SYSTEM_ANALYTICS_FORM), any()))
			.thenReturn(mapper.valueToTree(new FormSchemaSnapshot("请假", "{}", null)));

		UserInnerExchange exchange = new InnerExchangeFactory(client, mapper).create(UserInnerExchange.class, "mugsun-system");
		RemoteSystemAnalyticsPort port = new RemoteSystemAnalyticsPort(exchange);

		assertThat(port.overviewCounts("000000")).isEqualTo(new OverviewCounts(3L, 2L, 1L));
		assertThat(port.listDatasets()).extracting(ReportDatasetMeta::key).containsExactly("user_status");
		assertThat(port.supportsDataset("user_status")).isTrue();
		assertThat(port.supportsDataset("missing")).isFalse();
		assertThat(port.queryDataset("user_status", "000000", Map.of())).hasSize(1);
		assertThat(port.findActiveForm("leave", "000000")).isEqualTo(new FormSchemaSnapshot("请假", "{}", null));
		assertThat(port.queryDataset(" ", null, null)).isEmpty();
		assertThat(port.findActiveForm(" ", "000000")).isNull();
		assertThat(port.supportsDataset(" ")).isFalse();
	}
}
