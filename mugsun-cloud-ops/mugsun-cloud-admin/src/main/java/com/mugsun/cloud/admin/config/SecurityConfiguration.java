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

	/** CSRF 令牌仓：Cookie 仓（httpOnly=false，页面脚本要读 cookie 值回填请求头） */
	private final org.springframework.security.web.server.csrf.ServerCsrfTokenRepository csrfRepository =
		org.springframework.security.web.server.csrf.CookieServerCsrfTokenRepository.withHttpOnlyFalse();

	public SecurityConfiguration(AdminServerProperties adminServer, Environment environment) {
		this.adminServer = adminServer;
		this.environment = environment;
	}

	/**
	 * 口令守卫：非开发环境下，监控口令没配或仍是仓库里公开的默认值 {@code mugsun} 就拒绝启动。
	 * 编排默认只把端口绑在本机，但只要有人改成对外绑定、忘了改口令，监控中心就带着公开口令对外——
	 * 它还能直连各实例的监控接口，所以不能只靠注释提醒。开发档（{@code dev} profile）放行，方便本地起。
	 * 注意这道守卫只管“口令是不是默认值”；CSRF 已开启（见下面安全链与 csrfExposeFilter 的说明），
	 * 内嵌窗口靠关 X-Frame-Options 实现，残留风险与兜底见部署文档。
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
			// CSRF 开启（2026-12-14 复评后落地）：SBA 4.x 前端支持这套机制——设置页把 _csrf 的
			// parameterName/headerName 注入页面脚本，axios 从 XSRF-TOKEN cookie 取值回填请求头。
			// 因此令牌仓必须用 Cookie 仓（withHttpOnlyFalse，JS 只读不写）：默认的 Session 仓不下发
			// cookie，页面就会在所有 POST 上 403。内嵌到管理后台（跨源 iframe）不受 CSRF 影响，
			// 影响的只有跨站表单伪造，与内嵌无关，故不再以「页面直调」为由关闭。
			// 请求处理器用普通型（裸令牌比对）：默认 Xor 型假设客户端总发掩码后的头，而 SBA 登录页
			// 表单发的是隐藏字段的裸令牌、axios 也发 cookie 里的裸值，Xor 型会解掩码后比错位直接 403
			// 唯一豁免：POST /mcp（SBA 4.x UI 的 JSON-RPC 客户端用 fetch 发起、不带 XSRF 头，实测 403）。
			// 该端点只收 application/json 的 RPC 请求——跨站表单伪造造不出这种内容类型（会触发预检且无 CORS 放行），
			// 其余一切 POST（登录、退出、实例操作）照常受 CSRF 保护。
			.csrf(csrf -> csrf.csrfTokenRepository(csrfRepository)
				.csrfTokenRequestHandler(new org.springframework.security.web.server.csrf.ServerCsrfTokenRequestAttributeHandler())
				.requireCsrfProtectionMatcher(exchange -> {
					// 只管变更类方法（与默认要求一致），且豁免 POST /mcp——GET 若 match 会被过滤器
					// 当成需要校验的请求直接 403（实测踩过）
					org.springframework.http.HttpMethod method = exchange.getRequest().getMethod();
					boolean mutating = org.springframework.http.HttpMethod.POST.equals(method)
						|| org.springframework.http.HttpMethod.PUT.equals(method)
						|| org.springframework.http.HttpMethod.PATCH.equals(method)
						|| org.springframework.http.HttpMethod.DELETE.equals(method);
					boolean mcpPost = org.springframework.http.HttpMethod.POST.equals(method)
						&& adminServer.path("/mcp").equals(exchange.getRequest().getPath().value());
					return mutating && !mcpPost
						? org.springframework.security.web.server.util.matcher.ServerWebExchangeMatcher.MatchResult.match()
						: org.springframework.security.web.server.util.matcher.ServerWebExchangeMatcher.MatchResult.notMatch();
				}))
			// 允许被别的页面用内嵌窗口打开：管理后台要把这个页面嵌进去
			.headers(headers -> headers.frameOptions(ServerHttpSecurity.HeaderSpec.FrameOptionsSpec::disable))
			.build();
	}

	/**
	 * 把 CSRF 令牌喂给 SBA 的页面（2026-12-14 实测必需）：WebFlux 的 CsrfWebFilter 只以
	 * {@code Mono<CsrfToken>} 延迟形式把「从 cookie 读到的令牌」放进 exchange 属性，从不主动生成、
	 * 也不下发 cookie；SBA 的 login.html / sba-settings.js 模板要的却是 Thymeleaf 模型变量
	 * {@code _csrf}（含 token 值），两边对不上会渲染出 {@code csrf = null}、登录直接 403。
	 * 本过滤器排在安全链之后、渲染之前，用与安全链同一个令牌仓：无令牌则生成（32 字节随机、
	 * 与 Spring 默认生成器同口径），有则复用并回写 cookie（axios 靠 XSRF-TOKEN cookie 取值回填头），
	 * 再以 {@code _csrf} 暴露给 Thymeleaf 合并进模型。生成只走本过滤器一套，与 CsrfWebFilter 的
	 * 校验共用同一令牌仓/cookie，不会出现两套令牌打架。
	 */
	@Bean
	public org.springframework.web.server.WebFilter csrfExposeFilter() {
		java.security.SecureRandom random = new java.security.SecureRandom();
		return (exchange, chain) -> csrfRepository.loadToken(exchange)
			.switchIfEmpty(reactor.core.publisher.Mono.fromSupplier(() -> {
				byte[] bytes = new byte[32];
				random.nextBytes(bytes);
				return new org.springframework.security.web.server.csrf.DefaultCsrfToken(
					"X-XSRF-TOKEN", "_csrf",
					java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
			}))
			.flatMap(token -> csrfRepository.saveToken(exchange, token)
				.thenReturn(token))
			.doOnNext(token -> exchange.getAttributes().put("_csrf", token))
			.then(chain.filter(exchange));
	}
}
