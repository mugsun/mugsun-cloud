package com.mugsun.cloud.gateway.ratelimit;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.AsyncBucketProxy;
import io.github.bucket4j.distributed.proxy.AsyncProxyManager;
import io.github.bucket4j.distributed.proxy.RemoteAsyncBucketBuilder;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证分布式异步 Redis 限流器的参数校验、异常自动降级到本地桶与非阻塞语义。
 */
class RedisReactiveRateLimiterTest {

	@Test
	void blankRedisUriRejectedAtStartup() {
		RateLimiter fallback = new RateLimiter(System::nanoTime);
		assertThatThrownBy(() -> new RedisReactiveRateLimiter("  ", "mugsun:gw:rl:", Duration.ofMillis(200), fallback))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("rate-limit-redis-uri");
	}

	@Test
	void malformedRedisUriRejectedWithoutEmbeddingTheValue() {
		RateLimiter fallback = new RateLimiter(System::nanoTime);
		assertThatThrownBy(() -> new RedisReactiveRateLimiter("http://not-redis", "mugsun:gw:rl:",
			Duration.ofMillis(200), fallback))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("rate-limit-redis-uri")
			.hasMessageNotContaining("not-redis");
	}

	@Test
	void unreachableRedisDoesNotFailConstructionAndFallsBackLocally() {
		AtomicLong clock = new AtomicLong(1_000_000_000L);
		RateLimiter fallback = new RateLimiter(clock::get);
		RedisReactiveRateLimiter limiter = new RedisReactiveRateLimiter(
			"redis://127.0.0.1:1", "mugsun:gw:rl:", Duration.ofMillis(200), fallback);
		try {
			RateLimitRules.Rule rule = RateLimitRules.parse("2/60s", "default", "", "paths").defaultRule();
			StepVerifier.create(limiter.tryAcquireAsync(rule, "192.0.2.10"))
				.expectNext(0L)
				.expectComplete()
				.verify(Duration.ofSeconds(5));
			StepVerifier.create(limiter.tryAcquireAsync(rule, "192.0.2.10"))
				.expectNext(0L)
				.expectComplete()
				.verify(Duration.ofSeconds(5));
		} finally {
			limiter.close();
		}
	}

	@Test
	@SuppressWarnings("unchecked")
	void fallsBackToLocalBucketWhenRedisThrowsWithoutBlockingEventLoop() {
		AtomicLong clock = new AtomicLong(1_000_000_000L);
		RateLimiter fallback = new RateLimiter(clock::get);
		AsyncProxyManager<byte[]> brokenProxy = mock(AsyncProxyManager.class);
		when(brokenProxy.builder()).thenThrow(new RuntimeException("redis down"));

		RedisReactiveRateLimiter limiter = new RedisReactiveRateLimiter(
			"mugsun:gw:rl:", Duration.ofMillis(50), fallback, brokenProxy);
		RateLimitRules.Rule rule = RateLimitRules.parse("2/60s", "default", "", "paths").defaultRule();

		StepVerifier.create(limiter.tryAcquireAsync(rule, "192.0.2.9")).expectNext(0L).verifyComplete();
		StepVerifier.create(limiter.tryAcquireAsync(rule, "192.0.2.9")).expectNext(0L).verifyComplete();
		StepVerifier.create(limiter.tryAcquireAsync(rule, "192.0.2.9"))
			.assertNext(wait -> assertThat(wait).isGreaterThan(0L))
			.verifyComplete();
	}

	@Test
	@SuppressWarnings("unchecked")
	void connectionIsDroppedAfterCommandFailureSoNextRequestsSkipRedis() {
		RateLimiter fallback = new RateLimiter(System::nanoTime);
		AsyncProxyManager<byte[]> brokenProxy = mock(AsyncProxyManager.class);
		when(brokenProxy.builder()).thenThrow(new RuntimeException("redis down"));

		RedisReactiveRateLimiter limiter = new RedisReactiveRateLimiter(
			"mugsun:gw:rl:", Duration.ofMillis(50), fallback, brokenProxy);
		RateLimitRules.Rule rule = RateLimitRules.parse("2/60s", "default", "", "paths").defaultRule();

		StepVerifier.create(limiter.tryAcquireAsync(rule, "192.0.2.11")).expectNext(0L).verifyComplete();
		StepVerifier.create(limiter.tryAcquireAsync(rule, "192.0.2.11")).expectNext(0L).verifyComplete();

		verify(brokenProxy, times(1)).builder();
	}

	/**
	 * 共享桶语义（架构第 8 项）：两个限流器实例（模拟两个网关副本）共用同一份分布式存储时，
	 * 同一客户端的配额是两边合计的——一方用掉的名额另一方看得到，不会双倍放行。
	 * 同步 Bucket 替身按完整 Redis 键存放在同一张表里，等价于同一个 Redis 库的共享键空间；
	 * 真 Redis 双实例验证待 Docker 恢复后在冒烟里补。
	 */
	@Test
	@SuppressWarnings("unchecked")
	void twoLimitersShareOneBucketWhenBackedByTheSameStore() {
		Map<String, Bucket> store = new ConcurrentHashMap<>();
		AsyncProxyManager<byte[]> shared = mock(AsyncProxyManager.class);
		RemoteAsyncBucketBuilder<byte[]> builder = mock(RemoteAsyncBucketBuilder.class);
		when(shared.builder()).thenReturn(builder);
		when(builder.build(org.mockito.ArgumentMatchers.<byte[]>any(), org.mockito.ArgumentMatchers.<Supplier<CompletableFuture<BucketConfiguration>>>any())).thenAnswer(inv -> {
			byte[] key = inv.getArgument(0);
			@SuppressWarnings("unchecked")
			Supplier<CompletableFuture<BucketConfiguration>> supplier = inv.getArgument(1);
			BucketConfiguration cfg = supplier.get().join();
			Bucket bucket = store.computeIfAbsent(new String(key, StandardCharsets.UTF_8), k -> {
				var b = Bucket.builder();
				for (var bandwidth : cfg.getBandwidths()) {
					b.addLimit(bandwidth);
				}
				return b.build();
			});
			AsyncBucketProxy proxy = mock(AsyncBucketProxy.class);
			when(proxy.tryConsumeAndReturnRemaining(1L))
				.thenAnswer(i2 -> CompletableFuture.completedFuture(bucket.tryConsumeAndReturnRemaining(1L)));
			return proxy;
		});

		RateLimitRules.Rule rule = RateLimitRules.parse("2/60s", "default", "", "paths").defaultRule();
		RedisReactiveRateLimiter gatewayA = new RedisReactiveRateLimiter(
			"mugsun:gw:rl:", Duration.ofMillis(200), new RateLimiter(System::nanoTime), shared);
		RedisReactiveRateLimiter gatewayB = new RedisReactiveRateLimiter(
			"mugsun:gw:rl:", Duration.ofMillis(200), new RateLimiter(System::nanoTime), shared);

		StepVerifier.create(gatewayA.tryAcquireAsync(rule, "192.0.2.20")).expectNext(0L).verifyComplete();
		StepVerifier.create(gatewayB.tryAcquireAsync(rule, "192.0.2.20")).expectNext(0L).verifyComplete();
		// 两边合计用掉 2 个名额后，第三个请求（无论到哪一台网关）都拿不到
		StepVerifier.create(gatewayA.tryAcquireAsync(rule, "192.0.2.20"))
			.assertNext(wait -> assertThat(wait).isGreaterThan(0L)).verifyComplete();
		StepVerifier.create(gatewayB.tryAcquireAsync(rule, "192.0.2.20"))
			.assertNext(wait -> assertThat(wait).isGreaterThan(0L)).verifyComplete();
	}

}
