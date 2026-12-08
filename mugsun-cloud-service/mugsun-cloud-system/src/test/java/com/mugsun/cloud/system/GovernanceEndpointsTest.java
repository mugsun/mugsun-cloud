package com.mugsun.cloud.system;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.mugsun.boot.datascope.spi.DataScopeLookupPort;
import com.mugsun.boot.datascope.spi.DataScopeRule;
import com.mugsun.boot.datascope.spi.UserDataScope;
import com.mugsun.boot.datasource.spi.TenantDatasourceConfig;
import com.mugsun.boot.datasource.spi.TenantDatasourceLookupPort;
import com.mugsun.boot.security.spi.ApiScopeLookupPort;
import com.mugsun.boot.security.spi.ApiScopeRuleEntry;
import com.mugsun.boot.security.spi.ApiScopeSnapshot;
import com.mugsun.boot.security.spi.PasswordPolicyPort;
import com.mugsun.boot.security.spi.PermissionLookupPort;
import com.mugsun.boot.system.service.ParamService;
import com.mugsun.boot.system.spi.ParamLookupPort;
import com.mugsun.boot.tenant.spi.TenantLookupPort;
import com.mugsun.boot.tenant.spi.TenantSnapshot;
import com.mugsun.cloud.common.inner.InnerCall;
import com.mugsun.cloud.common.inner.InnerPaths;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GovernanceEndpointsTest {

	private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
	private final GovernanceEndpoints endpoints = new GovernanceEndpoints();

	@Test
	void delegatesAllGovernanceEndpointsToLocalPorts() {
		PermissionLookupPort perm = mock(PermissionLookupPort.class);
		when(perm.findPermissions(1L)).thenReturn(List.of("*"));
		when(perm.findRoles(1L)).thenReturn(List.of("admin"));
		var permEp = endpoints.authPermissionsEndpoint(perm, mapper);
		assertThat(permEp.path()).isEqualTo(InnerPaths.SYSTEM_AUTH_PERMISSIONS);
		assertThat(permEp.handle(call(Map.of("userId", 1L)))).isEqualTo(List.of("*"));
		var roleEp = endpoints.authRolesEndpoint(perm, mapper);
		assertThat(roleEp.path()).isEqualTo(InnerPaths.SYSTEM_AUTH_ROLES);
		assertThat(roleEp.handle(call(Map.of("userId", 1L)))).isEqualTo(List.of("admin"));

		DataScopeLookupPort ds = mock(DataScopeLookupPort.class);
		UserDataScope userScope = new UserDataScope(1L, 10L, Set.of(1), List.of(), List.of(), List.of());
		List<DataScopeRule> dsRules = List.of(new DataScopeRule("t", "dept_id", "create_by", 1));
		when(ds.resolveUserScope(1L)).thenReturn(userScope);
		when(ds.listEnabledRules()).thenReturn(dsRules);
		assertThat(endpoints.dataScopeUserEndpoint(ds, mapper).handle(call(Map.of("userId", 1L)))).isEqualTo(userScope);
		assertThat(endpoints.dataScopeRulesEndpoint(ds, mapper).handle(call(Map.of()))).isEqualTo(dsRules);

		ApiScopeLookupPort api = mock(ApiScopeLookupPort.class);
		ApiScopeSnapshot snap = new ApiScopeSnapshot(List.of(new ApiScopeRuleEntry(1L, "n", "/p")), Map.of());
		when(api.loadSnapshot()).thenReturn(snap);
		assertThat(endpoints.apiScopeSnapshotEndpoint(api, mapper).handle(call(Map.of()))).isEqualTo(snap);

		TenantLookupPort tenant = mock(TenantLookupPort.class);
		TenantSnapshot ts = new TenantSnapshot("000000", "平台", 1, null, null, -1, 1, null);
		when(tenant.findByCode("000000")).thenReturn(ts);
		when(tenant.activeTenantExists("000000")).thenReturn(true);
		when(tenant.findPackageMenuKeys(2L)).thenReturn(Set.of("User"));
		when(tenant.countUsers("000000")).thenReturn(5L);
		when(tenant.listTenantNames()).thenReturn(Map.of("000000", "平台"));
		assertThat(endpoints.tenantByCodeEndpoint(tenant, mapper).handle(call(Map.of("tenantCode", "000000")))).isEqualTo(ts);
		assertThat(endpoints.tenantExistsEndpoint(tenant, mapper).handle(call(Map.of("tenantCode", "000000"))))
			.isEqualTo(new GovernanceEndpoints.FlagResponse(true));
		assertThat(endpoints.tenantPackageKeysEndpoint(tenant, mapper).handle(call(Map.of("packageId", 2L))))
			.isEqualTo(Set.of("User"));
		assertThat(endpoints.tenantUserCountEndpoint(tenant, mapper).handle(call(Map.of("tenantCode", "000000"))))
			.isEqualTo(new GovernanceEndpoints.CountResponse(5L));
		assertThat(endpoints.tenantNamesEndpoint(tenant, mapper).handle(call(Map.of())))
			.isEqualTo(Map.of("000000", "平台"));

		ParamLookupPort paramPort = mock(ParamLookupPort.class);
		ParamService paramService = mock(ParamService.class);
		when(paramPort.getValue("a.b")).thenReturn("true");
		assertThat(endpoints.paramGetEndpoint(paramPort, mapper).handle(call(Map.of("paramKey", "a.b"))))
			.isEqualTo(new GovernanceEndpoints.ParamValueResponse("true"));
		endpoints.paramUpsertEndpoint(paramService, mapper).handle(call(Map.of("paramKey", "a.b", "paramValue", "false")));
		verify(paramService).setValue("a.b", "false");

		PasswordPolicyPort pw = mock(PasswordPolicyPort.class);
		LocalDateTime t = LocalDateTime.of(2026, 12, 8, 12, 0);
		when(pw.isMustChangePassword(3L)).thenReturn(true);
		when(pw.findRecentEncodedPasswords(3L, 3)).thenReturn(List.of("enc"));
		when(pw.findLatestPasswordTime(3L)).thenReturn(t);
		assertThat(endpoints.passwordMustChangeEndpoint(pw, mapper).handle(call(Map.of("userId", 3L))))
			.isEqualTo(new GovernanceEndpoints.FlagResponse(true));
		assertThat(endpoints.passwordRecentEndpoint(pw, mapper).handle(call(Map.of("userId", 3L, "limit", 3))))
			.isEqualTo(List.of("enc"));
		endpoints.passwordRecordEndpoint(pw, mapper).handle(call(Map.of("userId", 3L, "encodedPassword", "enc2")));
		verify(pw).recordPassword(3L, "enc2");
		assertThat(endpoints.passwordLatestTimeEndpoint(pw, mapper).handle(call(Map.of("userId", 3L))))
			.isEqualTo(new GovernanceEndpoints.PasswordTimeResponse(t));

		TenantDatasourceLookupPort tds = mock(TenantDatasourceLookupPort.class);
		List<TenantDatasourceConfig> dss = List.of(new TenantDatasourceConfig("100001", 1, "jdbc:postgresql://h/d", "u", "p", null));
		when(tds.listEnabled()).thenReturn(dss);
		assertThat(endpoints.tenantDatasourcesEndpoint(tds, mapper).handle(call(Map.of()))).isEqualTo(dss);
	}

	private InnerCall call(Object body) {
		return new InnerCall("mugsun-auth", "-1", mapper.valueToTree(body));
	}
}
