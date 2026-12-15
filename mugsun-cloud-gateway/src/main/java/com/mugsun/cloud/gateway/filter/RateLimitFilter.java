package com.mugsun.cloud.gateway.filter;

import com.mugsun.boot.common.web.IpCidr;
import com.mugsun.cloud.gateway.error.GatewayRejectedException;
import com.mugsun.cloud.gateway.props.GatewayGuardProperties;
import com.mugsun.cloud.gateway.ratelimit.RateLimitRules;
import com.mugsun.cloud.gateway.ratelimit.RateLimiter;
import com.mugsun.cloud.gateway.ratelimit.ReactiveRateLimiter;
import com.mugsun.cloud.gateway.ratelimit.RedisReactiveRateLimiter;
import com.mugsun.cloud.gateway.ratelimit.RejectionReport;
import com.mugsun.cloud.gateway.support.ClientView;
import com.mugsun.cloud.gateway.support.ClientViewResolver;
import com.mugsun.cloud.gateway.support.IpRanges;
import com.mugsun.cloud.gateway.support.RequestPaths;
import com.mugsun.core.trace.web.TraceWebFilter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

/**
 * 限流：按客户端地址数请求，超过限额的不转发，返回 429，响应头 {@code Retry-After} 写明过几秒再试。
 *
 * <ul>
 *   <li>默认限额（{@code mugsun.gateway.rate-limit}）：没有单独定限额的路径都用它</li>
 *   <li>单独定的限额（{@code mugsun.gateway.rate-limit-paths}）：给个别路径前缀定得更严、更松或者不限流</li>
 *   <li>不限流的地址（{@code mugsun.gateway.rate-limit-exempt-ips}）</li>
 *   <li>存储模式（{@code mugsun.gateway.rate-limit-store}）：默认 {@code MEMORY} 本地桶；{@code REDIS} 启用
 *       Bucket4j + Lettuce 全异步分布式桶（Redis 异常自动降级本地桶，绝不阻塞网关事件循环）</li>
 * </ul>
 */
@Component
public class RateLimitFilter implements GlobalFilter, Ordered {

	/**
	 * 排在按客户端地址限制转发（{@link ClientAccessFilter}）之后：黑名单里的地址、不对外开放的路径先被拒绝，不占限额。
	 * 也在选实例之前：超限额的请求不用去选。
	 */
	public static final int ORDER = ClientAccessFilter.ORDER + 1;

	/** 返回给调用方的说明，和单体版限流时用的是同一句 */
	static final String MESSAGE = "请求过于频繁，请稍后再试";

	private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
	private static final String TRUSTED_PROXIES = "mugsun.gateway.trusted-proxies，环境变量 MUGSUN_OPENAPI_TRUSTED_PROXIES";
	private static final int MAX_LOGGED_PATH = 200;
	private static final long NANOS_PER_SECOND = 1_000_000_000L;

	private final ClientViewResolver clientViewResolver;
	private final AtomicReference<RateLimitRules> rulesRef;
	private final List<IpCidr> exempt;
	private final ReactiveRateLimiter limiter;
	private final RejectionReport report;
	private final boolean noTrustedProxies;
	private final MeterRegistry meterRegistry;

	@Autowired
	public RateLimitFilter(GatewayGuardProperties properties, ClientViewResolver clientViewResolver,
						   ObjectProvider<MeterRegistry> meterRegistryProvider) {
		this(properties, clientViewResolver, System::nanoTime, Schedulers.parallel(),
			meterRegistryProvider == null ? null : meterRegistryProvider.getIfAvailable());
	}

	/** 兼容两参构造（单测直接实例化） */
	public RateLimitFilter(GatewayGuardProperties properties, ClientViewResolver clientViewResolver) {
		this(properties, clientViewResolver, System::nanoTime, Schedulers.parallel(), null);
	}

	/**
	 * @param nanoClock       数请求用的时钟
	 * @param reportScheduler 到时间记限流汇总日志用的调度器
	 */
	RateLimitFilter(GatewayGuardProperties properties, ClientViewResolver clientViewResolver, LongSupplier nanoClock,
					Scheduler reportScheduler) {
		this(properties, clientViewResolver, nanoClock, reportScheduler, null);
	}

	RateLimitFilter(GatewayGuardProperties properties, ClientViewResolver clientViewResolver, LongSupplier nanoClock,
					Scheduler reportScheduler, MeterRegistry meterRegistry) {
		this.clientViewResolver = clientViewResolver;
		RateLimitRules parsed = RateLimitRules.parse(properties.getRateLimit(), "mugsun.gateway.rate-limit",
			properties.getRateLimitPaths(), "mugsun.gateway.rate-limit-paths");
		this.rulesRef = new AtomicReference<>(parsed);
		this.exempt = IpRanges.parse(properties.getRateLimitExemptIps(), "mugsun.gateway.rate-limit-exempt-ips");
		this.limiter = buildLimiter(parsed, properties, nanoClock);
		this.report = new RejectionReport(reportScheduler);
		this.noTrustedProxies = !clientViewResolver.hasTrustedProxies();
		this.meterRegistry = meterRegistry;
		if (!parsed.isEmpty()) {
			String storeLabel = properties.getRateLimitStore() == GatewayGuardProperties.RateLimitStore.REDIS
				? "多网关共享异步 Redis 令牌桶（异常降级本地内存）"
				: "这个网关实例的内存里";
			log.info("限流已启用，按客户端地址数请求，计数在{}：默认限额 {}，单独定了限额的路径前缀 {} 个，"
					+ "不限流的地址 {} 段{}",
				storeLabel,
				parsed.defaultRule() == null ? "没有" : parsed.defaultRule().quota(), parsed.pathRuleCount(), exempt.size(),
				noTrustedProxies
					? "。没有配可信代理（" + TRUSTED_PROXIES + "），客户端地址按直接连上网关的地址算；"
						+ "网关前面有反向代理的话必须配，否则所有请求都算在代理的地址上"
					: "");
		}
	}

	private static ReactiveRateLimiter buildLimiter(RateLimitRules rules, GatewayGuardProperties properties,
													LongSupplier nanoClock) {
		if (rules.isEmpty()) {
			return null;
		}
		RateLimiter local = new RateLimiter(nanoClock);
		if (properties.getRateLimitStore() == GatewayGuardProperties.RateLimitStore.REDIS) {
			return new RedisReactiveRateLimiter(
				properties.getRateLimitRedisUri(),
				properties.getRateLimitKeyPrefix(),
				Duration.ofMillis(properties.getRateLimitRedisTimeoutMillis()),
				local);
		}
		return local;
	}

	/** 运行期原子热更新限流规则（无需重启网关） */
	public void reloadRules(RateLimitRules newRules) {
		if (newRules != null) {
			rulesRef.set(newRules);
		}
	}

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		if (limiter == null) {
			return chain.filter(exchange);
		}
		String clientIp = clientViewResolver.resolve(exchange.getRequest()).clientIp();
		if (IpCidr.anyContains(exempt, clientIp)) {
			return chain.filter(exchange);
		}
		RateLimitRules.Rule rule = rulesRef.get().ruleFor(RequestPaths.of(exchange));
		if (rule == null || rule.unlimited()) {
			return chain.filter(exchange);
		}
		// IPv4 按单个地址数，IPv6 按 /64 数；算不出地址的请求（空串）共用一个桶
		String client = ClientView.bucketKey(clientIp);
		return limiter.tryAcquireAsync(rule, client).flatMap(waitNanos -> {
			if (waitNanos <= 0L) {
				return chain.filter(exchange);
			}
			if (meterRegistry != null) {
				meterRegistry.counter("mugsun.gateway.ratelimit.rejected", "rule", rule.name()).increment();
			}
			report.rejected(rule.toString(), client.isEmpty() ? "（算不出地址）" : client, () -> describe(exchange));
			HttpHeaders headers = new HttpHeaders();
			headers.set(HttpHeaders.RETRY_AFTER, Long.toString((waitNanos + NANOS_PER_SECOND - 1) / NANOS_PER_SECOND));
			return Mono.error(new GatewayRejectedException(HttpStatus.TOO_MANY_REQUESTS, MESSAGE, headers));
		});
	}

	@PreDestroy
	public void shutdown() {
		if (limiter instanceof AutoCloseable closeable) {
			try {
				closeable.close();
			} catch (Exception ignored) {
				// 停机阶段忽略底层连接关闭异常
			}
		}
	}

	private String describe(ServerWebExchange exchange) {
		String path = AccessLogFilter.clean(exchange.getRequest().getURI().getRawPath(), MAX_LOGGED_PATH);
		String text = exchange.getRequest().getMethod() + " " + path + "，请求编号 " + TraceWebFilter.traceIdOf(exchange);
		if (noTrustedProxies && exchange.getRequest().getHeaders().containsHeader(ClientView.X_FORWARDED_FOR)) {
			text += "。这个请求带着 X-Forwarded-For，而可信代理（" + TRUSTED_PROXIES + "）没有配："
				+ "网关前面有反向代理的话，所有请求都被算在了代理这一个地址上";
		}
		return text;
	}

	@Override
	public int getOrder() {
		return ORDER;
	}
}
