package com.mugsun.cloud.gateway.ratelimit;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.AsyncProxyManager;
import io.github.bucket4j.redis.lettuce.cas.LettuceBasedProxyManager;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 分布式异步 Redis 限流器：基于 Bucket4j + Lettuce {@link AsyncProxyManager}，全程非阻塞运行在网关事件循环；
 * 多网关副本共享同一份全局令牌桶，Redis 超时或断连时自动降级到本地内存 {@link RateLimiter}，绝不拖垮网关。
 *
 * <p>构造时只检查地址写得对不对，不连 Redis。第一次扣减时才在弹性线程上建连；连不上就用本地桶，
 * 并隔几秒再试。已经连上以后，命令失败或探测超时就丢掉这条连接并进入同样的退避，本次请求回落本地桶，
 * 不让后续每个请求都先等一遍探测超时。
 */
public final class RedisReactiveRateLimiter implements ReactiveRateLimiter, AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(RedisReactiveRateLimiter.class);
	private static final long FALLBACK_LOG_INTERVAL_NANOS = Duration.ofSeconds(30).toNanos();
	private static final long CONNECT_BACKOFF_NANOS = Duration.ofSeconds(5).toNanos();

	private final String keyPrefix;
	private final Duration timeout;
	private final RateLimiter fallback;
	private final RedisClient redisClient;
	private volatile StatefulRedisConnection<byte[], byte[]> connection;
	private volatile AsyncProxyManager<byte[]> asyncProxyManager;
	private volatile long nextConnectAttemptNanos;
	private volatile boolean closed;
	private final AtomicLong lastFallbackLogNanos = new AtomicLong(0);

	/** 按 Redis URI 准备异步客户端。地址为空或写错时拒绝启动；此刻不连 Redis */
	public RedisReactiveRateLimiter(String redisUri, String keyPrefix, Duration timeout, RateLimiter fallback) {
		if (redisUri == null || redisUri.isBlank()) {
			throw new IllegalArgumentException(
				"启用分布式限流（mugsun.gateway.rate-limit-store=REDIS）时必须配置 mugsun.gateway.rate-limit-redis-uri");
		}
		this.keyPrefix = keyPrefix == null || keyPrefix.isBlank() ? "mugsun:gw:rl:" : keyPrefix;
		this.timeout = timeout == null || timeout.isNegative() || timeout.isZero() ? Duration.ofMillis(200) : timeout;
		this.fallback = fallback;
		RedisURI parsed;
		try {
			parsed = RedisURI.create(redisUri.trim());
		} catch (RuntimeException ex) {
			throw new IllegalArgumentException("mugsun.gateway.rate-limit-redis-uri 不是合法的 Redis 地址", ex);
		}
		parsed.setTimeout(this.timeout);
		this.redisClient = RedisClient.create(parsed);
		this.redisClient.setOptions(ClientOptions.builder()
			.socketOptions(SocketOptions.builder().connectTimeout(this.timeout).build())
			.disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
			.build());
	}

	/** 供单元测试注入自定义异步代理，验证超时与异常降级 */
	RedisReactiveRateLimiter(String keyPrefix, Duration timeout, RateLimiter fallback,
							 AsyncProxyManager<byte[]> asyncProxyManager) {
		this.keyPrefix = keyPrefix;
		this.timeout = timeout;
		this.fallback = fallback;
		this.redisClient = null;
		this.asyncProxyManager = asyncProxyManager;
	}

	@Override
	public Mono<Long> tryAcquireAsync(RateLimitRules.Rule rule, String client) {
		AsyncProxyManager<byte[]> ready = asyncProxyManager;
		if (ready != null) {
			return consume(ready, rule, client);
		}
		if (redisClient == null || closed || System.nanoTime() < nextConnectAttemptNanos) {
			return Mono.just(fallback.tryAcquire(rule, client));
		}
		// fromCallable 在返回 null 时是空序列，连不上就改用本地桶
		return Mono.fromCallable(this::proxyOrConnect)
			.subscribeOn(Schedulers.boundedElastic())
			.flatMap(proxy -> consume(proxy, rule, client))
			.switchIfEmpty(Mono.fromSupplier(() -> fallback.tryAcquire(rule, client)));
	}

	private Mono<Long> consume(AsyncProxyManager<byte[]> proxy, RateLimitRules.Rule rule, String client) {
		Quota quota = rule.quota();
		byte[] key = (keyPrefix + rule.name() + ":" + quota + ":" + client).getBytes(StandardCharsets.UTF_8);
		BucketConfiguration cfg = BucketConfiguration.builder()
			.addLimit(Bandwidth.builder()
				.capacity(quota.requests())
				.refillGreedy(quota.requests(), quota.per())
				.build())
			.build();
		return Mono.defer(() -> Mono.fromCompletionStage(
				proxy.builder()
					.build(key, () -> CompletableFuture.completedFuture(cfg))
					.tryConsumeAndReturnRemaining(1)))
			.timeout(timeout)
			.map(RedisReactiveRateLimiter::waitNanosOf)
			.onErrorResume(ex -> {
				invalidateConnection(proxy);
				logFallbackThrottled(ex);
				return Mono.just(fallback.tryAcquire(rule, client));
			});
	}

	/** 命令失败后丢掉当前连接并进入建连退避：下个请求直接用本地桶，不再逐个等探测超时 */
	private void invalidateConnection(AsyncProxyManager<byte[]> failedProxy) {
		StatefulRedisConnection<byte[], byte[]> stale = null;
		synchronized (this) {
			if (asyncProxyManager != failedProxy) {
				return;
			}
			asyncProxyManager = null;
			stale = connection;
			connection = null;
			nextConnectAttemptNanos = System.nanoTime() + CONNECT_BACKOFF_NANOS;
		}
		if (stale != null) {
			try {
				stale.close();
			} catch (RuntimeException ignored) {
				// 连接已经坏了，关闭失败不影响退避
			}
		}
	}

	private AsyncProxyManager<byte[]> proxyOrConnect() {
		AsyncProxyManager<byte[]> ready = asyncProxyManager;
		if (ready != null || redisClient == null || closed) {
			return ready;
		}
		synchronized (this) {
			if (asyncProxyManager != null || closed) {
				return asyncProxyManager;
			}
			if (System.nanoTime() < nextConnectAttemptNanos) {
				return null;
			}
			StatefulRedisConnection<byte[], byte[]> opened = null;
			try {
				opened = redisClient.connect(ByteArrayCodec.INSTANCE);
				asyncProxyManager = LettuceBasedProxyManager.builderFor(opened)
					.withExpirationStrategy(
						ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(Duration.ofSeconds(10)))
					.build()
					.asAsync();
				connection = opened;
				return asyncProxyManager;
			} catch (RuntimeException ex) {
				if (opened != null) {
					try {
						opened.close();
					} catch (RuntimeException ignored) {
						// 建连失败后的收尾，不再往外抛
					}
				}
				nextConnectAttemptNanos = System.nanoTime() + CONNECT_BACKOFF_NANOS;
				logFallbackThrottled(ex);
				return null;
			}
		}
	}

	private static long waitNanosOf(ConsumptionProbe probe) {
		return probe.isConsumed() ? 0L : Math.max(1L, probe.getNanosToWaitForRefill());
	}

	private void logFallbackThrottled(Throwable ex) {
		long now = System.nanoTime();
		long prev = lastFallbackLogNanos.get();
		if (now - prev >= FALLBACK_LOG_INTERVAL_NANOS && lastFallbackLogNanos.compareAndSet(prev, now)) {
			String detail = ex.toString().replaceAll("://[^@\\s/]*@", "://***@");
			// 退回本地桶是降级不是常态：日志要能看出是哪套桶、什么原因，运维才知道多实例限流正在失效
			log.warn("分布式 Redis 限流探测异常，已自动降级为本地内存桶（桶前缀 {}，限流将按实例各自计数）：{}",
				keyPrefix, detail);
		}
	}

	@Override
	public void close() {
		closed = true;
		StatefulRedisConnection<byte[], byte[]> open = connection;
		if (open != null) {
			try {
				open.close();
			} catch (RuntimeException ignored) {
				// 关闭阶段静默收尾
			}
		}
		if (redisClient != null) {
			try {
				redisClient.shutdown();
			} catch (RuntimeException ignored) {
				// 关闭阶段静默收尾
			}
		}
	}
}
