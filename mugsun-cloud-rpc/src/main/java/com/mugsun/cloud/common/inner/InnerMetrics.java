package com.mugsun.cloud.common.inner;

import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.Timer;

import java.util.concurrent.TimeUnit;

/**
 * 内部调用 Micrometer 指标埋点助手：在 Prometheus 暴露 {@code mugsun.inner.client.duration}
 * 与 {@code mugsun.inner.server.duration} 耗时与结果分布；无 Micrometer 依赖时安全静默跳过。
 */
final class InnerMetrics {

	private static final boolean AVAILABLE = isMicrometerPresent();

	private InnerMetrics() {
	}

	private static boolean isMicrometerPresent() {
		try {
			Class.forName("io.micrometer.core.instrument.Metrics", false, InnerMetrics.class.getClassLoader());
			return true;
		} catch (ClassNotFoundException | NoClassDefFoundError e) {
			return false;
		}
	}

	static void recordClient(String service, String path, String outcome, long durationNanos) {
		if (!AVAILABLE) {
			return;
		}
		try {
			Timer.builder("mugsun.inner.client.duration")
				.description("Duration of outbound /inner RPC calls")
				.tag("service", safe(service))
				.tag("path", safe(path))
				.tag("outcome", safe(outcome))
				.register(Metrics.globalRegistry)
				.record(Math.max(0L, durationNanos), TimeUnit.NANOSECONDS);
		} catch (Throwable ignored) {
			// 指标异常不得影响主业务调用
		}
	}

	static void recordServer(String caller, String path, String outcome, long durationNanos) {
		if (!AVAILABLE) {
			return;
		}
		try {
			Timer.builder("mugsun.inner.server.duration")
				.description("Duration of inbound /inner RPC endpoint execution")
				.tag("caller", safe(caller))
				.tag("path", safe(path))
				.tag("outcome", safe(outcome))
				.register(Metrics.globalRegistry)
				.record(Math.max(0L, durationNanos), TimeUnit.NANOSECONDS);
		} catch (Throwable ignored) {
			// 指标异常不得影响主业务调用
		}
	}

	private static String safe(String v) {
		return v == null || v.isBlank() ? "unknown" : v;
	}
}
