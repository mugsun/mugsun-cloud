package com.mugsun.cloud.gateway.ratelimit;

import io.github.bucket4j.distributed.proxy.AsyncProxyManager;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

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
}
