package com.mugsun.cloud.common.monitor;

import com.mugsun.core.observability.web.ActuatorAuthFilter;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.annotation.Order;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.security.Principal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MonitorAccessFilterTest {

	/** 够长的监控令牌（构造时要求不少于 32 字符） */
	private static final String TOKEN = "0123456789abcdef0123456789abcdef0123456789abcdef";

	/** 登录这一关被问到了哪些地址 */
	private final List<String> askedLoginGate = new ArrayList<>();

	/** 登录这一关放不放行，不放行时回 401 */
	private boolean loggedIn = true;

	private final Filter loginGate = (request, response, chain) -> {
		askedLoginGate.add(((HttpServletRequest) request).getRequestURI());
		if (loggedIn) {
			chain.doFilter(request, response);
		} else {
			((HttpServletResponse) response).setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		}
	};

	private final MonitorAccessFilter filter = new MonitorAccessFilter(loginGate, TOKEN);

	private final MonitorAccessFilter filterWithoutToken = new MonitorAccessFilter(loginGate, null);

	/** 请求到没到后面的接口；到了的话记下它带的身份，没有身份记成 "无" */
	private final List<String> reached = new ArrayList<>();

	private final FilterChain chain = (request, response) -> {
		Principal principal = ((HttpServletRequest) request).getUserPrincipal();
		reached.add(principal == null ? "无" : principal.getName());
	};

	/** 直连带对令牌的，全部监控接口都看得到（监控中心就是这么直连的） */
	@ParameterizedTest
	@ValueSource(strings = {"/actuator", "/actuator/health", "/actuator/env", "/actuator/heapdump", "/actuator/threaddump",
		"/actuator/loggers/com.mugsun", "/actuator/metrics/jvm.memory.used"})
	void directCallWithTheTokenSeesEveryEndpoint(String path) throws Exception {
		MockHttpServletResponse response = call(path, null, TOKEN);

		assertThat(reached).containsExactly("monitor");
		assertThat(askedLoginGate).isEmpty();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	/** 直连不带令牌的：敏感接口一律按没有这个接口回，关键是不能因为「没带转发头」就放行 */
	@ParameterizedTest
	@ValueSource(strings = {"/actuator", "/actuator/env", "/actuator/heapdump", "/actuator/threaddump",
		"/actuator/loggers/ROOT", "/actuator/configprops", "/actuator/metrics/jvm.memory.used"})
	void directCallWithoutTheTokenFindsNothing(String path) throws Exception {
		MockHttpServletResponse response = call(path, null, null);

		assertThat(reached).isEmpty();
		assertThat(askedLoginGate).isEmpty();
		assertThat(response.getStatus()).isEqualTo(404);
	}

	/** 直连带错令牌的，和没带一样进不去 */
	@ParameterizedTest
	@ValueSource(strings = {"/actuator/env", "/actuator/heapdump", "/actuator/loggers/ROOT"})
	void directCallWithTheWrongTokenFindsNothing(String path) throws Exception {
		MockHttpServletResponse response = call(path, null, "wrong-token-wrong-token-wrong-token-1234");

		assertThat(reached).isEmpty();
		assertThat(response.getStatus()).isEqualTo(404);
	}

	/** Prometheus 抓取没有自定义头可用，只能发 Authorization: Bearer——同一个令牌走这条路一样进得去 */
	@ParameterizedTest
	@ValueSource(strings = {"/actuator/prometheus", "/actuator/env"})
	void directCallWithBearerTokenSeesEndpoints(String path) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
		request.addHeader("Authorization", "Bearer " + TOKEN);
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, chain);

		assertThat(reached).containsExactly("monitor");
		assertThat(response.getStatus()).isEqualTo(200);
	}

	/** Bearer 方案名大小写不敏感（RFC 7235）；带错令牌的 Bearer 和没带一样进不去 */
	@Test
	void bearerSchemeIsCaseInsensitiveAndWrongBearerFindsNothing() throws Exception {
		MockHttpServletRequest ok = new MockHttpServletRequest("GET", "/actuator/prometheus");
		ok.addHeader("Authorization", "bearer " + TOKEN);
		filter.doFilter(ok, new MockHttpServletResponse(), chain);
		assertThat(reached).containsExactly("monitor");

		reached.clear();
		MockHttpServletRequest bad = new MockHttpServletRequest("GET", "/actuator/prometheus");
		bad.addHeader("Authorization", "Bearer wrong-token-wrong-token-wrong-token-1234");
		MockHttpServletResponse resp = new MockHttpServletResponse();
		filter.doFilter(bad, resp, chain);
		assertThat(reached).isEmpty();
		assertThat(resp.getStatus()).isEqualTo(404);
	}

	/** 没配令牌时（手工部署漏配），直连的敏感接口全关；但 health 本身还要能探活，且不带身份所以看不到健康明细 */
	@Test
	void withoutAConfiguredTokenDirectSensitiveEndpointsStayClosedButHealthAnswers() throws Exception {
		MockHttpServletResponse env = callWith(filterWithoutToken, "/actuator/env", null, TOKEN);
		assertThat(reached).isEmpty();
		assertThat(env.getStatus()).isEqualTo(404);

		MockHttpServletResponse health = callWith(filterWithoutToken, "/actuator/health", null, null);
		assertThat(reached).containsExactly("无");
		assertThat(health.getStatus()).isEqualTo(200);
	}

	/** health 直连不带令牌也能问（探活），但没有 monitor 身份，明细不会给它 */
	@Test
	void directHealthWithoutTheTokenAnswersWithoutDetails() throws Exception {
		MockHttpServletResponse response = call("/actuator/health", null, null);

		assertThat(reached).containsExactly("无");
		assertThat(response.getStatus()).isEqualTo(200);
	}

	/** 配了个短令牌直接拒绝构造：短令牌猜得到，宁可启动失败也不带着它跑 */
	@Test
	void aShortTokenIsRejected() {
		assertThatThrownBy(() -> new MonitorAccessFilter(loginGate, "short"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining(MonitorAccessFilter.MIN_TOKEN_LENGTH + "");
	}

	@ParameterizedTest
	@ValueSource(strings = {"/actuator", "/actuator/health", "/actuator/health/liveness", "/actuator/info", "/actuator/metrics",
		"/actuator/metrics/jvm.memory.used", "/actuator/prometheus"})
	void throughGatewayTheOldEndpointsStillGoThroughTheLoginGate(String path) throws Exception {
		MockHttpServletResponse response = call(path, "X-Forwarded-Proto", null);

		assertThat(askedLoginGate).containsExactly(path);
		assertThat(reached).containsExactly("无");
		assertThat(response.getStatus()).isEqualTo(200);
	}

	/** 经网关来的就算带对了令牌头也走登录那道门：令牌只认直连那条路，伪造转发头的人享受不到它 */
	@Test
	void aTokenHeaderDoesNotOpenTheGatewayPath() throws Exception {
		MockHttpServletResponse response = call("/actuator/env", "X-Forwarded-Proto", TOKEN);

		assertThat(askedLoginGate).containsExactly("/actuator/env");
		assertThat(reached).isEmpty();
		assertThat(response.getStatus()).isEqualTo(404);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/actuator/env", "/actuator/heapdump", "/actuator/threaddump", "/actuator/loggers/ROOT", "/actuator/beans",
		"/actuator/healthx", "/actuator/metricsx/a", "/actuator/env;a=b", "/actuator//env"})
	void throughGatewayTheNewEndpointsDoNotExist(String path) throws Exception {
		MockHttpServletResponse response = call(path, "X-Forwarded-Proto", null);

		assertThat(askedLoginGate).containsExactly(path);
		assertThat(reached).isEmpty();
		assertThat(response.getStatus()).isEqualTo(404);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/actuator/metrics", "/actuator/env"})
	void throughGatewayWithoutLoginIsRejectedFirst(String path) throws Exception {
		loggedIn = false;

		MockHttpServletResponse response = call(path, "X-Forwarded-Proto", null);

		assertThat(reached).isEmpty();
		assertThat(response.getStatus()).isEqualTo(401);
	}

	@ParameterizedTest
	@ValueSource(strings = {"X-Forwarded-For", "X-Forwarded-Proto", "X-Forwarded-Port", "X-Forwarded-Host", "x-forwarded-prefix",
		"X-FORWARDED-PROTO", "Forwarded", "X-Real-IP"})
	void anyForwardingHeaderMeansThroughGateway(String header) throws Exception {
		MockHttpServletResponse response = call("/actuator/env", header, null);

		assertThat(reached).isEmpty();
		assertThat(response.getStatus()).isEqualTo(404);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/ping", "/system/user/list", "/actuatorx", "/actuatorx/env"})
	void otherPathsAreLeftAlone(String path) throws Exception {
		call(path, null, null);
		call(path, "X-Forwarded-Proto", null);

		assertThat(reached).containsExactly("无", "无");
		assertThat(askedLoginGate).isEmpty();
	}

	/** core 的过滤器改了排序号时，这里要跟着改：排到登录态准备好之前，经网关来的请求会全部被当成没登录 */
	@Test
	void sameOrderAsTheFilterItStandsInFor() {
		Order order = AnnotationUtils.findAnnotation(ActuatorAuthFilter.class, Order.class);

		assertThat(order).isNotNull();
		assertThat(order.value()).isEqualTo(MonitorAccessFilter.ORDER);
	}

	private MockHttpServletResponse call(String path, String forwardingHeader, String token) throws Exception {
		return callWith(filter, path, forwardingHeader, token);
	}

	private MockHttpServletResponse callWith(MonitorAccessFilter target, String path, String forwardingHeader,
			String token) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
		if (forwardingHeader != null) {
			request.addHeader(forwardingHeader, "http");
		}
		if (token != null) {
			request.addHeader(MonitorAccessFilter.TOKEN_HEADER, token);
		}
		MockHttpServletResponse response = new MockHttpServletResponse();
		target.doFilter(request, response, chain);
		return response;
	}
}
