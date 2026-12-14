package com.mugsun.cloud.admin.config;

import de.codecentric.boot.admin.server.config.AdminServerProperties;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.authentication.RedirectServerAuthenticationSuccessHandler;

/**
 * 监控中心的登录。页面和它背后的接口都要先登录，账号口令是配置里的 {@code spring.security.user}。
 * 不用登录的只有三样：登录页、页面的静态文件、它自己的健康检查（容器的健康检查要请求，它监控自己时也要请求）。
 * 写法照 Spring Boot Admin 文档里 WebFlux 的那一份，和 BladeX 的 blade-admin 一致。
 */
@Configuration(proxyBeanMethods = false)
@EnableWebFluxSecurity
public class SecurityConfiguration {

	/** 用它算地址：监控页面可以挂在一个路径前缀下面（{@code spring.boot.admin.context-path}），默认没有前缀 */
	private final AdminServerProperties adminServer;

	private final Environment environment;

	public SecurityConfiguration(AdminServerProperties adminServer, Environment environment) {
		this.adminServer = adminServer;
		this.environment = environment;
	}

	/**
	 * 口令守卫：非开发环境下，监控口令没配或仍是仓库里公开的默认值 {@code mugsun} 就拒绝启动。
	 * 编排默认只把端口绑在本机，但只要有人改成对外绑定、忘了改口令，监控中心就带着公开口令对外——
	 * 它还能直连各实例的监控接口，所以不能只靠注释提醒。开发档（{@code dev} profile）放行，方便本地起。
	 * 注意这道守卫只管“口令是不是默认值”；CSRF 与内嵌窗口的取舍仍照下面安全链的写法
	 * （关掉是为了页面脚本能直调接口、后台能内嵌），靠绑本机与口令守卫兜住，见部署文档。
	 */
	@PostConstruct
	void rejectDefaultMonitorPasswordOutsideDev() {
		if (environment.matchesProfiles("dev")) {
			return;
		}
		String password = environment.getProperty("spring.security.user.password");
		if (password == null || password.isBlank() || "mugsun".equals(password)) {
			throw new IllegalStateException(
				"监控中心口令未配置或仍是公开的默认值 mugsun，非开发环境拒绝启动："
					+ "请把 MUGSUN_MONITOR_PASSWORD 配成你自己的口令后重启");
		}
	}

	@Bean
	public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
		return http
			.authorizeExchange(exchanges -> exchanges
				.pathMatchers(adminServer.path("/assets/**"), adminServer.path("/login")).permitAll()
				.pathMatchers("/actuator/health", "/actuator/health/**").permitAll()
				.anyExchange().authenticated())
			.formLogin(form -> form
				.loginPage(adminServer.path("/login"))
				.authenticationSuccessHandler(new RedirectServerAuthenticationSuccessHandler(adminServer.path("/"))))
			.logout(logout -> logout.logoutUrl(adminServer.path("/logout")))
			.httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
			// 页面上的操作是页面里的脚本直接发的请求，不带防跨站的令牌
			.csrf(ServerHttpSecurity.CsrfSpec::disable)
			// 允许被别的页面用内嵌窗口打开：管理后台要把这个页面嵌进去
			.headers(headers -> headers.frameOptions(ServerHttpSecurity.HeaderSpec.FrameOptionsSpec::disable))
			.build();
	}
}
