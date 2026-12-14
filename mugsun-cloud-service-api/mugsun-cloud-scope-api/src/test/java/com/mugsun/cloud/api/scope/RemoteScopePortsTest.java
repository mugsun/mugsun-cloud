package com.mugsun.cloud.api.scope;

import com.mugsun.boot.datascope.spi.DataScopeRule;
import com.mugsun.boot.datascope.spi.UserDataScope;
import com.mugsun.boot.datasource.spi.TenantDatasourceConfig;
import com.mugsun.boot.security.spi.ApiScopeRuleEntry;
import com.mugsun.boot.security.spi.ApiScopeSnapshot;
import com.mugsun.boot.tenant.spi.TenantSnapshot;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RemoteScopePortsTest {

	@Test
	void cachesPermissionsAndRolesUntilTtlOrEvict() {
		ScopeInnerExchange exchange = mock(ScopeInnerExchange.class);
		AtomicLong clock = new AtomicLong(1_000L);
		AtomicReference<String> seenTenant = new AtomicReference<>();
		when(exchange.findPermissions(7L)).thenAnswer(inv -> {
			seenTenant.set(InnerTenantScope.currentTenant());
			return List.of("sys:user:list");
		});
		when(exchange.findRoles(7L)).thenReturn(List.of("admin"));

		RemotePermissionLookupPort port = new RemotePermissionLookupPort(exchange, 15_000L, clock::get);
		assertThat(port.findPermissions(7L)).containsExactly("sys:user:list");
		assertThat(port.findPermissions(7L)).containsExactly("sys:user:list");
		assertThat(seenTenant.get()).isEqualTo(InnerTenantScope.ALL);
		verify(exchange, times(1)).findPermissions(7L);

		clock.addAndGet(15_001L);
		assertThat(port.findPermissions(7L)).containsExactly("sys:user:list");
		verify(exchange, times(2)).findPermissions(7L);

		assertThat(port.findRoles(7L)).containsExactly("admin");
		port.evictAll();
		assertThat(port.findRoles(7L)).containsExactly("admin");
		verify(exchange, times(2)).findRoles(7L);
	}

	@Test
	void resolvesDataScopeWithCacheAndFetchesRules() {
		ScopeInnerExchange exchange = mock(ScopeInnerExchange.class);
		AtomicLong clock = new AtomicLong(1_000L);
		UserDataScope scope = new UserDataScope(9L, 2L, Set.of(2), List.of(3L), List.of(2L, 4L), List.of());
		when(exchange.resolveUserScope(9L)).thenReturn(scope);
		when(exchange.listEnabledDataScopeRules())
			.thenReturn(List.of(new DataScopeRule("biz_order", "dept_id", "create_by", 1)));

		RemoteDataScopeLookupPort port = new RemoteDataScopeLookupPort(exchange, 10_000L, clock::get);
		assertThat(port.resolveUserScope(9L)).isEqualTo(scope);
		assertThat(port.resolveUserScope(9L)).isEqualTo(scope);
		verify(exchange, times(1)).resolveUserScope(9L);

		port.evictAll();
		assertThat(port.resolveUserScope(9L)).isEqualTo(scope);
		verify(exchange, times(2)).resolveUserScope(9L);

		assertThat(port.listEnabledRules()).hasSize(1);
	}

	@Test
	void forwardsApiScopeTenantParamPasswordAndDatasourcePorts() {
		ScopeInnerExchange exchange = mock(ScopeInnerExchange.class);

		ApiScopeSnapshot snapshot = new ApiScopeSnapshot(
			List.of(new ApiScopeRuleEntry(1L, "users", "/system/user/**")),
			Map.of(1L, Set.of("000000:admin")));
		when(exchange.loadApiScopeSnapshot()).thenReturn(snapshot);
		assertThat(new RemoteApiScopeLookupPort(exchange).loadSnapshot()).isEqualTo(snapshot);

		TenantSnapshot tenant = new TenantSnapshot("100001", "Acme", 1, null, 8L, 50, 1, "SLIDER");
		when(exchange.findTenantByCode("100001")).thenReturn(tenant);
		when(exchange.activeTenantExists("100001")).thenReturn(new ScopeInnerExchange.FlagResult(true));
		when(exchange.findPackageMenuKeys(8L)).thenReturn(Set.of("User", "Role"));
		when(exchange.countTenantUsers("100001")).thenReturn(new ScopeInnerExchange.CountResult(12L));
		when(exchange.listTenantNames()).thenReturn(Map.of("100001", "Acme"));

		RemoteTenantLookupPort tenantPort = new RemoteTenantLookupPort(exchange);
		assertThat(tenantPort.findByCode("100001")).isEqualTo(tenant);
		assertThat(tenantPort.activeTenantExists("100001")).isTrue();
		assertThat(tenantPort.findPackageMenuKeys(8L)).containsExactlyInAnyOrder("User", "Role");
		assertThat(tenantPort.countUsers("100001")).isEqualTo(12L);
		assertThat(tenantPort.listTenantNames()).containsEntry("100001", "Acme");

		when(exchange.getParamValue("k1")).thenReturn(new ScopeInnerExchange.ParamValue("v1"));
		RemoteParamLookupPort paramPort = new RemoteParamLookupPort(exchange);
		assertThat(paramPort.getValue("k1")).isEqualTo("v1");
		paramPort.upsertValue("k1", "v2");
		verify(exchange).upsertParamValue("k1", "v2");

		LocalDateTime changedAt = LocalDateTime.of(2026, 12, 1, 9, 30);
		when(exchange.isMustChangePassword(5L)).thenReturn(new ScopeInnerExchange.FlagResult(true));
		when(exchange.findRecentEncodedPasswords(5L, 3)).thenReturn(List.of("h1", "h2"));
		when(exchange.findLatestPasswordTime(5L)).thenReturn(new ScopeInnerExchange.PasswordTime(changedAt));
		RemotePasswordPolicyPort pwPort = new RemotePasswordPolicyPort(exchange);
		assertThat(pwPort.isMustChangePassword(5L)).isTrue();
		assertThat(pwPort.findRecentEncodedPasswords(5L, 3)).containsExactly("h1", "h2");
		pwPort.recordPassword(5L, "h3");
		verify(exchange).recordPassword(5L, "h3");
		assertThat(pwPort.findLatestPasswordTime(5L)).isEqualTo(changedAt);

		TenantDatasourceConfig ds = new TenantDatasourceConfig("100001", 1, "jdbc:postgresql://h/db", "u", "p", null);
		when(exchange.listEnabledTenantDatasources()).thenReturn(List.of(ds));
		assertThat(new RemoteTenantDatasourceLookupPort(exchange).listEnabled()).containsExactly(ds);
	}

	@Test
	void toleratesSystemOfflineDuringStartupBootstrap() {
		ScopeInnerExchange exchange = mock(ScopeInnerExchange.class);
		var offline = new com.mugsun.cloud.common.inner.InnerCallException(
			com.mugsun.cloud.common.inner.InnerCallException.Kind.NO_INSTANCE, "system offline");
		when(exchange.listEnabledDataScopeRules()).thenThrow(offline);
		when(exchange.loadApiScopeSnapshot()).thenThrow(offline);
		when(exchange.listEnabledTenantDatasources()).thenThrow(offline);

		// 架构第 6 项：启动期连不上 system 时规则端口返回 null（保持「未加载」态拒绝放行），
		// 不是空集（空集会被守卫/引擎当成「已加载且无任何限制」）；租户数据源端口维持空集语义不变
		assertThat(new RemoteDataScopeLookupPort(exchange, 10_000L).listEnabledRules()).isNull();
		assertThat(new RemoteApiScopeLookupPort(exchange).loadSnapshot()).isNull();
		assertThat(new RemoteTenantDatasourceLookupPort(exchange).listEnabled()).isEmpty();
	}
}
