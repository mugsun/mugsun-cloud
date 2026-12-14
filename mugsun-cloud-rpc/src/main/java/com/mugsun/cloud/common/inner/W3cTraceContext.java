package com.mugsun.cloud.common.inner;

import org.slf4j.MDC;

import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * W3C Trace Context（{@code traceparent: 00-<traceId>-<spanId>-<flags>}）跨服务链路传播工具：
 * 解析/生成标准 32 位 trace-id 与 16 位子 span-id，并在服务间 {@code /inner} 调用两端自动维护 SLF4J MDC，
 * 与 OpenTelemetry / Jaeger / Tempo / 网关 {@code TraceIdFilter} 无缝对齐。
 */
public final class W3cTraceContext {

	/** W3C Trace Context 标准请求头名 */
	public static final String TRACEPARENT_HEADER = "traceparent";

	/** MDC 键：当前 span 编号 */
	public static final String MDC_SPAN_ID = "spanId";

	/** MDC 键：上游父 span 编号 */
	public static final String MDC_PARENT_SPAN_ID = "parentSpanId";

	private static final String ZERO_TRACE_ID = "00000000000000000000000000000000";
	private static final String ZERO_SPAN_ID = "0000000000000000";

	/** 解析后的 W3C 上下文 */
	public record Parsed(String traceId, String spanId, String flags) {
	}

	/** MDC 快照，用于在请求结束时无损恢复调用线程原有 MDC */
	public record MdcScope(String prevTraceId, String prevSpanId, String prevParentSpanId) implements AutoCloseable {

		@Override
		public void close() {
			restore(InnerProtocol.TRACE_MDC_KEY, prevTraceId);
			restore(MDC_SPAN_ID, prevSpanId);
			restore(MDC_PARENT_SPAN_ID, prevParentSpanId);
		}

		private static void restore(String key, String value) {
			if (value == null) {
				MDC.remove(key);
			} else {
				MDC.put(key, value);
			}
		}
	}

	private W3cTraceContext() {
	}

	/** 生成合法的 32 位小写十六进制 W3C trace-id */
	public static String newTraceId() {
		ThreadLocalRandom r = ThreadLocalRandom.current();
		HexFormat hex = HexFormat.of();
		long hi = r.nextLong();
		long lo = r.nextLong();
		if (hi == 0L && lo == 0L) {
			lo = 1L;
		}
		return hex.toHexDigits(hi) + hex.toHexDigits(lo);
	}

	/** 生成合法的 16 位小写十六进制 W3C span-id */
	public static String newSpanId() {
		long v = ThreadLocalRandom.current().nextLong();
		if (v == 0L) {
			v = 1L;
		}
		return HexFormat.of().toHexDigits(v);
	}

	/** 判断字符串是否为合法的 32 位小写十六进制 W3C trace-id */
	public static boolean isValidTraceId(String value) {
		return value != null && value.length() == 32 && !ZERO_TRACE_ID.equals(value) && isLowerHex(value);
	}

	/** 按 W3C 格式组装 {@code traceparent}（默认 sampled=01） */
	public static String format(String traceId, String spanId) {
		return "00-" + traceId + "-" + spanId + "-01";
	}

	/**
	 * 生成本次出站内部调用的 {@code traceparent}。
	 * trace-id 沿用当前日志编号：已经是 32 位十六进制就用它（大写、带连字符会先规范化）；
	 * 对不上规范时不发这个头（返回 null），不另起一条链路，避免同一次请求在日志里裂成两段。
	 * parent-id 用当前 span；还没有就现造一个并记进 MDC，同一次请求里连续的内部调用共用这一个父 span。
	 */
	public static String childTraceparentFromMdc() {
		String traceId = w3cTraceId(MDC.get(InnerProtocol.TRACE_MDC_KEY));
		if (traceId == null) {
			return null;
		}
		String spanId = MDC.get(MDC_SPAN_ID);
		if (!isValidSpanId(spanId)) {
			spanId = newSpanId();
			MDC.put(MDC_SPAN_ID, spanId);
		}
		return format(traceId, spanId);
	}

	/** 把日志里的请求编号收成合法的 W3C trace-id；收不成就返回 null（不另起一条） */
	static String w3cTraceId(String current) {
		if (isValidTraceId(current)) {
			return current;
		}
		if (current != null) {
			String hex = current.toLowerCase(Locale.ROOT).replace("-", "");
			if (isValidTraceId(hex)) {
				return hex;
			}
		}
		return null;
	}

	/** 解析 W3C {@code traceparent} 请求头；非法、版本为 ff 或全零时返回 {@code null} */
	public static Parsed parse(String header) {
		if (header == null || header.length() != 55) {
			return null;
		}
		if (header.charAt(2) != '-' || header.charAt(35) != '-' || header.charAt(52) != '-') {
			return null;
		}
		String version = header.substring(0, 2);
		String traceId = header.substring(3, 35);
		String spanId = header.substring(36, 52);
		String flags = header.substring(53, 55);
		if (!isLowerHex(version) || "ff".equals(version)
			|| !isLowerHex(traceId) || ZERO_TRACE_ID.equals(traceId)
			|| !isLowerHex(spanId) || ZERO_SPAN_ID.equals(spanId)
			|| !isLowerHex(flags)) {
			return null;
		}
		return new Parsed(traceId, spanId, flags);
	}

	/** 进入服务端内部接口时绑定子 span MDC，返回自动恢复的 {@link MdcScope} */
	public static MdcScope enterServer(String traceparentHeader) {
		String prevTrace = MDC.get(InnerProtocol.TRACE_MDC_KEY);
		String prevSpan = MDC.get(MDC_SPAN_ID);
		String prevParent = MDC.get(MDC_PARENT_SPAN_ID);
		Parsed parsed = parse(traceparentHeader);
		if (parsed != null) {
			if (prevTrace == null || prevTrace.isBlank()) {
				MDC.put(InnerProtocol.TRACE_MDC_KEY, parsed.traceId());
			}
			MDC.put(MDC_PARENT_SPAN_ID, parsed.spanId());
			MDC.put(MDC_SPAN_ID, newSpanId());
		} else if (prevSpan == null) {
			MDC.put(MDC_SPAN_ID, newSpanId());
		}
		return new MdcScope(prevTrace, prevSpan, prevParent);
	}

	private static boolean isValidSpanId(String value) {
		return value != null && value.length() == 16 && !ZERO_SPAN_ID.equals(value) && isLowerHex(value);
	}

	private static boolean isLowerHex(String text) {
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) {
				return false;
			}
		}
		return !text.isEmpty();
	}
}
