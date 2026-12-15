package com.mugsun.cloud.common.monitor;

import com.mugsun.core.observability.web.ActuatorAuthFilter;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Principal;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Set;

/**
 * 决定 {@code /actuator} 下面的监控接口谁能访问。
 *
 * <p><b>经网关来的</b>只开放原来就有的那几个（{@link #THROUGH_GATEWAY}），其中哪些要登录、要什么权限，
 * 仍然由 core 的 {@link ActuatorAuthFilter}（starter-observability）判断，管理后台的监控页照旧能用；其余的按没有这个接口处理。
 * BladeX 的网关把 {@code /actuator} 整个拦掉；这里多留这几个，是因为管理后台的监控页在用。
 *
 * <p><b>直接连上来的</b>（监控中心 {@code mugsun-cloud-admin} 从 Nacos 拿到实例地址后直连）必须带
 * 监控令牌头 {@link #TOKEN_HEADER}，令牌对得上（{@code mugsun.cloud.monitor.token}，
 * 环境变量 {@code MUGSUN_MONITOR_TOKEN}，不少于 32 字符）才放行，并给它“已授权”身份——
 * 健康检查明细只给有身份的请求看（{@code show-details: when-authorized}）。
 * <b>没带令牌的直连一律按没有这个接口回 404</b>，唯一例外是 {@code health} 本身：
 * 容器与编排的探活要能直接问到它，而它不带身份时只回正常/不正常、不回明细。
 *
 * <p>为什么不再认“没带转发头就是监控中心”：没带转发头只说明请求没走网关，同网络里任何容器、
 * 端口映射或 {@code kubectl port-forward} 都能做到，{@code env}/{@code heapdump}/{@code loggers}
 * 就那样对未登录者打开了。分辨“是不是经网关”仍靠网关写的转发头（见下），但那只决定走哪道门，
 * 不再决定要不要凭证。令牌由编排的 {@code gen-secrets.sh} 生成、写进各服务与监控中心各自的密钥文件，
 * 监控中心用 {@code InstanceWebClientCustomizer} 给每个直连请求带上它。
 *
 * <p>怎么分辨经网关：网关给每个转发的请求都写 {@code X-Forwarded-Proto} 和 {@code X-Forwarded-Port}，客户端自己带的转发头
 * 在网关就被删掉重写了（网关的 {@code ClientAddressFilter}），所以经网关来的请求一定带转发头，客户端去不掉。
 * 带任何一个转发头的都按经网关来的处理。Tomcat 采信转发头的时候只拿走 {@code X-Forwarded-For}，
 * 另外几个原样留着，到这里还看得到。注意这条只用来分流：经网关的那道门是登录校验，直连那道门是令牌校验，
 * 两边都不是“没头就放行”。客户端就算直连时伪造转发头闯进经网关这道门，也要过登录，伪造不了令牌那道门。
 *
 * <p>{@link ActuatorAuthFilter} 不再由容器直接调用，只在这里按需调用，见 {@link MonitorAccessConfiguration}。
 */
public class MonitorAccessFilter extends OncePerRequestFilter {

	/** 和 {@link ActuatorAuthFilter} 原来的排序号一样：排在登录态准备好以后 */
	public static final int ORDER = -80;

	/** 经网关也能访问的监控接口，就是监控接口全部打开以前开放的那几个。空串是 {@code /actuator} 这个目录本身 */
	static final Set<String> THROUGH_GATEWAY = Set.of("", "health", "info", "metrics", "prometheus");

	/** 监控中心直连时带上的令牌头 */
	public static final String TOKEN_HEADER = "X-Mugsun-Monitor-Token";

	/** 令牌最短长度：短了等于猜得到，配上就拒绝启动（和内部调用密钥一个规矩） */
	static final int MIN_TOKEN_LENGTH = 32;

	private static final String ROOT = "/actuator";

	/** 和 {@link ActuatorAuthFilter} 用同一种办法算路径，两边对同一个请求的判断才一致 */
	private static final UrlPathHelper PATHS = UrlPathHelper.defaultInstance;

	/** 带对令牌直连过来的请求记成这个身份。健康检查的明细只给有身份的请求看（{@code show-details: when-authorized}） */
	private static final Principal MONITOR = () -> "monitor";

	/** 过了登录这一关、但这个接口不经网关开放时（或直连没带对令牌时），按没有这个接口回 */
	private static final FilterChain NOT_FOUND =
		(request, response) -> ((HttpServletResponse) response).sendError(HttpServletResponse.SC_NOT_FOUND);

	private final Filter loginGate;

	/** 配置好的监控令牌的字节形式；没配就是空数组，这时直连的敏感接口一律进不去（只剩 health 本身） */
	private final byte[] monitorToken;

	/**
	 * @param loginGate 经网关来的请求要过的登录和权限这一关，运行时是 {@link ActuatorAuthFilter}
	 * @param monitorToken 监控中心直连用的令牌（{@code MUGSUN_MONITOR_TOKEN}）。可空（没配）；
	 *                       配了就必须不少于 {@link #MIN_TOKEN_LENGTH} 字符，否则拒绝构造（启动失败）
	 */
	public MonitorAccessFilter(Filter loginGate, String monitorToken) {
		this.loginGate = loginGate;
		if (monitorToken == null || monitorToken.isBlank()) {
			this.monitorToken = new byte[0];
		} else {
			if (monitorToken.length() < MIN_TOKEN_LENGTH) {
				throw new IllegalArgumentException("mugsun.cloud.monitor.token（MUGSUN_MONITOR_TOKEN）长度不能少于 "
					+ MIN_TOKEN_LENGTH + " 个字符");
			}
			this.monitorToken = monitorToken.getBytes(StandardCharsets.UTF_8);
		}
	}

	/**
	 * 直连时带的令牌对不对。没配令牌时恒为假；比较用常量时间比法，不让时序把令牌一个个猜出来。
	 * 除专用头外也认 {@code Authorization: Bearer <令牌>}：Prometheus 的抓取配置只能发 Bearer
	 * （或 Basic），发不了自定义头——叠加编排的 Prometheus 靠这一路拿监控令牌直连抓取，
	 * 与专用头是同一个令牌、同一道校验，不放宽任何别的面。
	 */
	boolean tokenMatches(HttpServletRequest request) {
		if (monitorToken.length == 0) {
			return false;
		}
		String given = request.getHeader(TOKEN_HEADER);
		if (given == null) {
			given = bearerToken(request.getHeader("Authorization"));
		}
		if (given == null) {
			return false;
		}
		return MessageDigest.isEqual(monitorToken, given.getBytes(StandardCharsets.UTF_8));
	}

	/** 从 Authorization 头里取 Bearer 令牌（方案名大小写不敏感）；不是 Bearer 或格式不对返回 null */
	static String bearerToken(String authorization) {
		if (authorization == null) {
			return null;
		}
		int space = authorization.indexOf(' ');
		if (space <= 0 || !authorization.substring(0, space).equalsIgnoreCase("Bearer")) {
			return null;
		}
		String token = authorization.substring(space + 1).strip();
		return token.isEmpty() ? null : token;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
		throws ServletException, IOException {
		String endpoint = endpointOf(request);
		if (endpoint == null) {
			chain.doFilter(request, response);
			return;
		}
		if (!cameThroughGateway(request)) {
			if (tokenMatches(request)) {
				chain.doFilter(new FromMonitor(request), response);
				return;
			}
			if ("health".equals(endpoint)) {
				// 探活专用：不给身份，健康明细（库、Redis 各自怎么样）因此看不到
				chain.doFilter(request, response);
				return;
			}
			NOT_FOUND.doFilter(request, response);
			return;
		}
		// 先过登录这一关，再说有没有这个接口：没登录的人问哪个地址得到的都是 401，和以前一样
		loginGate.doFilter(request, response, THROUGH_GATEWAY.contains(endpoint) ? chain : NOT_FOUND);
	}

	/**
	 * 请求的是哪个监控接口：{@code /actuator/metrics/jvm.memory.used} 是 {@code metrics}，{@code /actuator} 本身是空串。
	 * 不在 {@code /actuator} 下面的（包括 {@code /actuatorx} 这种只是开头一样的）返回 null。
	 */
	static String endpointOf(HttpServletRequest request) {
		String path = PATHS.getLookupPathForRequest(request);
		if (path.equals(ROOT)) {
			return "";
		}
		if (!path.startsWith(ROOT + "/")) {
			return null;
		}
		String rest = path.substring(ROOT.length() + 1);
		int slash = rest.indexOf('/');
		return slash < 0 ? rest : rest.substring(0, slash);
	}

	/** 带任何一个转发头就算经网关来的。认哪几个头和网关删掉重写的那几个一样 */
	static boolean cameThroughGateway(HttpServletRequest request) {
		Enumeration<String> names = request.getHeaderNames();
		while (names != null && names.hasMoreElements()) {
			String name = names.nextElement().toLowerCase(Locale.ROOT);
			if (name.startsWith("x-forwarded-") || name.equals("forwarded") || name.equals("x-real-ip")) {
				return true;
			}
		}
		return false;
	}

	private static final class FromMonitor extends HttpServletRequestWrapper {

		FromMonitor(HttpServletRequest request) {
			super(request);
		}

		@Override
		public Principal getUserPrincipal() {
			return MONITOR;
		}
	}
}
