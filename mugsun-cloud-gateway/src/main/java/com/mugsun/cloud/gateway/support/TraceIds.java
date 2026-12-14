package com.mugsun.cloud.gateway.support;

import org.springframework.web.server.ServerWebExchange;

import java.util.HexFormat;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 请求编号：一次请求在网关和后面各服务的日志里用同一个编号，排查问题时拿它把几边的日志对上。
 *
 * <p>编号放在 {@code X-Trace-Id} 请求头里传给服务。服务那边（mugsun-boot 的 {@code TraceIdFilter}）收到合法的编号就沿用，
 * 写进自己的每一行日志，并在响应头里原样带回。
 */
public final class TraceIds {

	public static final String HEADER = "X-Trace-Id";

	/** W3C Trace Context 标准请求头：上游未传 X-Trace-Id 时从中提取 32 位 trace-id 与链路追踪系统对齐 */
	public static final String TRACEPARENT_HEADER = "traceparent";

	/** 编号在请求上下文里的属性名 */
	public static final String ATTRIBUTE = TraceIds.class.getName() + ".traceId";

	private static final String ZERO_TRACE_ID = "00000000000000000000000000000000";
	private static final String ZERO_SPAN_ID = "0000000000000000";

	private TraceIds() {
	}

	/**
	 * 把客户端带来的编号规范成 32 位小写十六进制：本身是 32 位十六进制（大小写皆可）直接小写；
	 * 带连字符的 UUID 形态去连字符后小写。其余写法返回 {@code null}。
	 * 规则和服务那边（mugsun-boot 的 TraceIdFilter）一致，保证网关、服务日志与 traceparent 同号。
	 */
	public static String normalize(String value) {
		if (value == null) {
			return null;
		}
		String hex = value.replace("-", "");
		if (hex.length() != 32) {
			return null;
		}
		String lower = hex.toLowerCase(java.util.Locale.ROOT);
		return isLowerHex(lower) ? lower : null;
	}

	/** 客户端带来的编号能不能沿用：规范化后是非空 32 位十六进制才算 */
	public static boolean acceptable(String value) {
		return normalize(value) != null;
	}

	/** 生成一个新编号：32 位十六进制。只用来对日志，不当凭据用，所以不需要密码学强度的随机数 */
	public static String generate() {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		HexFormat hex = HexFormat.of();
		return hex.toHexDigits(random.nextLong()) + hex.toHexDigits(random.nextLong());
	}

	/**
	 * 从 W3C {@code traceparent}（{@code version-traceId-parentId-flags}）提取 32 位小写十六进制 trace-id；
	 * 格式不合规范、版本为 {@code ff}、或 trace-id / parent-id 全零时返回 {@code null}。
	 */
	public static String extractTraceparent(String value) {
		if (value == null || value.length() != 55) {
			return null;
		}
		if (value.charAt(2) != '-' || value.charAt(35) != '-' || value.charAt(52) != '-') {
			return null;
		}
		String version = value.substring(0, 2);
		String traceId = value.substring(3, 35);
		String spanId = value.substring(36, 52);
		String flags = value.substring(53, 55);
		if (!isLowerHex(version) || "ff".equals(version)
			|| !isLowerHex(traceId) || ZERO_TRACE_ID.equals(traceId)
			|| !isLowerHex(spanId) || ZERO_SPAN_ID.equals(spanId)
			|| !isLowerHex(flags)) {
			return null;
		}
		return traceId;
	}

	private static boolean isLowerHex(String text) {
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
			if (!ok) {
				return false;
			}
		}
		return !text.isEmpty();
	}

	/** 这次请求的编号；还没分配时返回 {@code -} */
	public static String of(ServerWebExchange exchange) {
		Object value = exchange.getAttribute(ATTRIBUTE);
		return value instanceof String text ? text : "-";
	}
}
