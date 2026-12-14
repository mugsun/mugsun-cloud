package com.mugsun.cloud.system;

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
import com.mugsun.cloud.common.inner.InnerCall;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证 system 服务组织目录与认证账号内部端点正确委派到本地端口实现。
 */
class OrgAndAuthEndpointsTest {

	private final ObjectMapper mapper = new ObjectMapper();

	@Test
	void orgDirectoryEndpointsDelegateToPort() {
		OrgDirectoryPort port = mock(OrgDirectoryPort.class);
		UserProfile profile = new UserProfile(1L, "admin", "超管", 10L, null, null, 1, "000000", 0);
		when(port.findUserById(1L)).thenReturn(profile);
		when(port.findDisplayNamesByIds(List.of(1L))).thenReturn(Map.of(1L, "超管"));
		when(port.searchUserOptions("a", null)).thenReturn(List.of(new UserOption(1L, "超管（admin）")));
		when(port.findActiveAdminUserIds("000000")).thenReturn(List.of(1L));

		OrgDirectoryEndpoints cfg = new OrgDirectoryEndpoints();
		assertThat(cfg.orgUserByIdEndpoint(port, mapper).handle(call(Map.of("userId", 1L)))).isEqualTo(profile);
		assertThat(cfg.orgDisplayNamesEndpoint(port, mapper).handle(call(Map.of("userIds", List.of(1L)))))
			.isEqualTo(Map.of(1L, "超管"));
		assertThat(cfg.orgUserOptionsEndpoint(port, mapper).handle(call(Map.of("keyword", "a"))))
			.isEqualTo(List.of(new UserOption(1L, "超管（admin）")));
		assertThat(cfg.orgActiveAdminsEndpoint(port, mapper).handle(call(Map.of("tenantId", "000000"))))
			.isEqualTo(List.of(1L));
	}

	@Test
	void authAccountEndpointsDelegateToPort() {
		AuthAccountPort port = mock(AuthAccountPort.class);
		AuthAccount acc = new AuthAccount(2L, "bob", "鲍勃", "{bcrypt}h", null, "b@m.c", 1, "000000", 0);
		when(port.findByTenantAndUsername("000000", "bob")).thenReturn(acc);
		when(port.registerUserWithRole("000000", "bob", "鲍勃", "enc", "13800138000", "user")).thenReturn(88L);
		when(port.listOpenUsers(20)).thenReturn(List.of(new OpenUserSummary("bob", "鲍勃")));
		when(port.countOpenUsers()).thenReturn(3L);

		AuthAccountEndpoints cfg = new AuthAccountEndpoints();
		assertThat(cfg.authByTenantUsernameEndpoint(port, mapper)
			.handle(call(Map.of("tenantId", "000000", "username", "bob")))).isEqualTo(acc);
		assertThat(cfg.authRegisterEndpoint(port, mapper).handle(call(Map.of(
			"tenantId", "000000", "username", "bob", "nickname", "鲍勃",
			"encodedPassword", "enc", "phone", "13800138000", "roleCode", "user"))))
			.isEqualTo(new AuthAccountEndpoints.IdResponse(88L));

		cfg.authUpdatePasswordEndpoint(port, mapper)
			.handle(call(Map.of("userId", 2L, "encodedPassword", "enc2", "mustChangePassword", 0)));
		verify(port).updatePassword(2L, "enc2", 0);

		assertThat(cfg.authOpenUsersEndpoint(port, mapper).handle(call(Map.of("limit", 20))))
			.isEqualTo(List.of(new OpenUserSummary("bob", "鲍勃")));
		assertThat(cfg.authOpenUserCountEndpoint(port, mapper).handle(call(Map.of())))
			.isEqualTo(new AuthAccountEndpoints.CountResponse(3L));
	}

	@Test
	void analyticsEndpointsDelegateToPort() {
		SystemAnalyticsPort port = mock(SystemAnalyticsPort.class);
		OverviewCounts counts = new OverviewCounts(1L, 2L, 3L);
		ReportDatasetMeta meta = new ReportDatasetMeta("user_status", "用户状态", "org", "d", List.of("name"));
		FormSchemaSnapshot form = new FormSchemaSnapshot("请假", "{}", null);
		when(port.overviewCounts("000000")).thenReturn(counts);
		when(port.listDatasets()).thenReturn(List.of(meta));
		when(port.queryDataset("user_status", "000000", Map.of("keyword", "启用"))).thenReturn(List.of(Map.of("name", "启用")));
		when(port.findActiveForm("leave", "000000")).thenReturn(form);

		SystemAnalyticsEndpoints cfg = new SystemAnalyticsEndpoints();
		assertThat(cfg.analyticsOverviewEndpoint(port, mapper).handle(call(Map.of("tenantId", "000000")))).isEqualTo(counts);
		assertThat(cfg.analyticsDatasetsEndpoint(port, mapper).handle(call(Map.of()))).isEqualTo(List.of(meta));
		assertThat(cfg.analyticsQueryEndpoint(port, mapper).handle(call(Map.of(
			"key", "user_status", "tenantId", "000000", "filters", Map.of("keyword", "启用")))))
			.isEqualTo(List.of(Map.of("name", "启用")));
		assertThat(cfg.analyticsFormEndpoint(port, mapper).handle(call(Map.of("formKey", "leave", "tenantId", "000000"))))
			.isEqualTo(form);
	}

	private InnerCall call(Object body) {
		return new InnerCall("mugsun-auth", "-1", mapper.valueToTree(body));
	}
}
