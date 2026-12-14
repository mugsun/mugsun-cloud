package com.mugsun.cloud.common.inner;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 W3C traceparent 生成、解析、子 span 派生及服务端 MDC 作用域恢复。
 */
class W3cTraceContextTest {

	@AfterEach
	void clearMdc() {
		MDC.clear();
	}

	@Test
	void parsesAndFormatsValidTraceparentAndCreatesChildSpans() {
		String tid = "4bf92f3577b34da6a3ce929d0e0e4736";
		String sid = "00f067aa0ba902b7";
		String header = W3cTraceContext.format(tid, sid);

		W3cTraceContext.Parsed parsed = W3cTraceContext.parse(header);
		assertThat(parsed).isNotNull();
		assertThat(parsed.traceId()).isEqualTo(tid);
		assertThat(parsed.spanId()).isEqualTo(sid);
		assertThat(parsed.flags()).isEqualTo("01");

		MDC.put(InnerProtocol.TRACE_MDC_KEY, tid);
		String child = W3cTraceContext.childTraceparentFromMdc();
		W3cTraceContext.Parsed childParsed = W3cTraceContext.parse(child);
		assertThat(childParsed).isNotNull();
		assertThat(childParsed.traceId()).isEqualTo(tid);
		assertThat(childParsed.spanId()).hasSize(16);
		assertThat(MDC.get(W3cTraceContext.MDC_SPAN_ID)).isEqualTo(childParsed.spanId());
		assertThat(W3cTraceContext.childTraceparentFromMdc()).isEqualTo(child);
	}

	@Test
	void reusesNormalizedTraceIdAndIgnoresValuesThatAreNotHex() {
		MDC.put(InnerProtocol.TRACE_MDC_KEY, "4BF92F35-77B3-4DA6-A3CE-929D0E0E4736");
		W3cTraceContext.Parsed dashed = W3cTraceContext.parse(W3cTraceContext.childTraceparentFromMdc());
		assertThat(dashed).isNotNull();
		assertThat(dashed.traceId()).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");

		MDC.clear();
		MDC.put(InnerProtocol.TRACE_MDC_KEY, "abc-123");
		String raw = W3cTraceContext.childTraceparentFromMdc();
		W3cTraceContext.Parsed fresh = W3cTraceContext.parse(raw);
		assertThat(fresh).isNotNull();
		assertThat(fresh.traceId()).hasSize(32);
		assertThat(raw).doesNotContain("abc-123");
	}

	@Test
	void rejectsMalformedAndAllZeroHeaders() {
		assertThat(W3cTraceContext.parse(null)).isNull();
		assertThat(W3cTraceContext.parse("invalid")).isNull();
		assertThat(W3cTraceContext.parse("ff-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01")).isNull();
		assertThat(W3cTraceContext.parse("00-00000000000000000000000000000000-00f067aa0ba902b7-01")).isNull();
		assertThat(W3cTraceContext.parse("00-4bf92f3577b34da6a3ce929d0e0e4736-0000000000000000-01")).isNull();
	}

	@Test
	void serverMdcScopeBindsChildSpanAndRestoresOnClose() {
		String header = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";
		try (W3cTraceContext.MdcScope ignored = W3cTraceContext.enterServer(header)) {
			assertThat(MDC.get(InnerProtocol.TRACE_MDC_KEY)).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
			assertThat(MDC.get(W3cTraceContext.MDC_PARENT_SPAN_ID)).isEqualTo("00f067aa0ba902b7");
			assertThat(MDC.get(W3cTraceContext.MDC_SPAN_ID)).hasSize(16).isNotEqualTo("00f067aa0ba902b7");
		}
		assertThat(MDC.get(InnerProtocol.TRACE_MDC_KEY)).isNull();
		assertThat(MDC.get(W3cTraceContext.MDC_PARENT_SPAN_ID)).isNull();
		assertThat(MDC.get(W3cTraceContext.MDC_SPAN_ID)).isNull();
	}
}
