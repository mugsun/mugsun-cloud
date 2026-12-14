package com.mugsun.cloud.admin.config;

import de.codecentric.boot.admin.server.config.AdminServerProperties;
import de.codecentric.boot.admin.server.web.client.InstanceWebClient;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 监控中心两道守卫：公开的默认口令在非开发环境拒绝启动；直连实例的监控令牌太短拒绝启动、不配则不带头。
 */
class AdminSecurityGuardTest {

	@Test
	void defaultPasswordIsRejectedOutsideDev() {
		SecurityConfiguration config = new SecurityConfiguration(new AdminServerProperties(),
			new MockEnvironment().withProperty("spring.security.user.password", "mugsun"));

		assertThatThrownBy(config::rejectDefaultMonitorPasswordOutsideDev)
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("MUGSUN_MONITOR_PASSWORD");
	}

	@Test
	void missingPasswordIsRejectedOutsideDev() {
		SecurityConfiguration config = new SecurityConfiguration(new AdminServerProperties(), new MockEnvironment());

		assertThatThrownBy(config::rejectDefaultMonitorPasswordOutsideDev)
			.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void defaultPasswordIsAllowedInDev() {
		MockEnvironment env = new MockEnvironment().withProperty("spring.security.user.password", "mugsun");
		env.setActiveProfiles("dev");
		SecurityConfiguration config = new SecurityConfiguration(new AdminServerProperties(), env);

		assertThatCode(config::rejectDefaultMonitorPasswordOutsideDev).doesNotThrowAnyException();
	}

	@Test
	void customPasswordIsAllowedOutsideDev() {
		SecurityConfiguration config = new SecurityConfiguration(new AdminServerProperties(),
			new MockEnvironment().withProperty("spring.security.user.password", "not-the-default"));

		assertThatCode(config::rejectDefaultMonitorPasswordOutsideDev).doesNotThrowAnyException();
	}

	@Test
	void shortMonitorTokenIsRejected() {
		MonitorTokenConfiguration config = new MonitorTokenConfiguration();

		assertThatThrownBy(() -> config.monitorTokenCustomizer("short"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("32");
	}

	@Test
	void blankMonitorTokenAddsNoFilter() {
		InstanceWebClient.Builder builder = Mockito.mock(InstanceWebClient.Builder.class);

		new MonitorTokenConfiguration().monitorTokenCustomizer("").customize(builder);

		verify(builder, never()).filter(any());
	}
}
