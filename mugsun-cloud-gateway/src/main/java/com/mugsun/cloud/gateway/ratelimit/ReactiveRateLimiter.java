package com.mugsun.cloud.gateway.ratelimit;

import reactor.core.publisher.Mono;

/**
 * 响应式限流器契约：返回 0 表示放行；大于 0 表示需等待的纳秒数。全程非阻塞，适配网关 WebFlux 事件循环。
 */
public interface ReactiveRateLimiter {

	/** 异步尝试扣减 1 枚令牌，返回 0 表示放行，大于 0 表示需等待的纳秒数 */
	Mono<Long> tryAcquireAsync(RateLimitRules.Rule rule, String client);
}
