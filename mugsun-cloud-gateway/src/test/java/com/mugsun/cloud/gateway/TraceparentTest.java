package com.mugsun.cloud.gateway;

import com.mugsun.core.trace.W3cTraceContext;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * W3C {@code traceparent} 对齐：客户端未传 {@code X-Trace-Id} 但带了合法 {@code traceparent} 时，
 * 网关沿用其中的 32 位 trace-id 作为 {@code X-Trace-Id} 传给下游；不合法或全零的被忽略。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
	"spring.cloud.nacos.discovery.enabled=false",
	"spring.cloud.nacos.config.enabled=false",
	"spring.cloud.service-registry.auto-registration.enabled=false"})
class TraceparentTest extends GatewayTestBase {

	@Test
	void extractsTraceIdFromValidTraceparentHeader() {
		String w3cTraceId = "4bf92f3577b34da6a3ce929d0e0e4736";
		client().get().uri(raw("/ping"))
			.header("traceparent", "00-" + w3cTraceId + "-00f067aa0ba902b7-01")
			.exchange()
			.expectStatus().isOk()
			.expectHeader().valueEquals("X-Trace-Id", w3cTraceId);

		assertThat(RECEIVED).singleElement()
			.satisfies(req -> assertThat(req.header("X-Trace-Id")).containsExactly(w3cTraceId));
	}

	@Test
	void explicitXTraceIdTakesPrecedenceOverTraceparent() {
		client().get().uri(raw("/ping"))
			.header("X-Trace-Id", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa")
			.header("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01")
			.exchange()
			.expectStatus().isOk()
			.expectHeader().valueEquals("X-Trace-Id", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa");
	}

	@Test
	void rejectsMalformedOrAllZeroTraceparent() {
		assertThat(W3cTraceContext.extractTraceId("00-00000000000000000000000000000000-00f067aa0ba902b7-01")).isNull();
		assertThat(W3cTraceContext.extractTraceId("00-4bf92f3577b34da6a3ce929d0e0e4736-0000000000000000-01")).isNull();
		assertThat(W3cTraceContext.extractTraceId("ff-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01")).isNull();
		assertThat(W3cTraceContext.extractTraceId("00-4BF92F3577B34DA6A3CE929D0E0E4736-00f067aa0ba902b7-01")).isNull();
		assertThat(W3cTraceContext.extractTraceId("not-a-traceparent")).isNull();
	}
}
