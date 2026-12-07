package com.mugsun.cloud.common.inner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import com.mugsun.core.tool.exception.ServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.discovery.DiscoveryClient;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 内部调用显式降级：调用失败（无实例、未配置密钥等）走降级回调；业务异常（ServiceException）照常抛出。
 */
class InnerClientFallbackTest {

	private final ObjectMapper mapper = new ObjectMapper();

	@Test
	void fallsBackOnInnerCallExceptionWithKind() {
		InnerProperties properties = new InnerProperties();
		// 未配置密钥，调用会抛 NOT_CONFIGURED
		DiscoveryClient discovery = mock(DiscoveryClient.class);
		InnerClient client = new InnerClient(properties, discovery, mapper, "mugsun-demo", null,
			(uri, headers, payload, timeout) -> {
				throw new AssertionError("不应发出请求");
			}, System::currentTimeMillis, () -> 0L);

		AtomicReference<InnerCallException.Kind> seen = new AtomicReference<>();
		JsonNode result = client.callOrFallback("mugsun-system", InnerPaths.SYSTEM_DICT_ITEMS, null, ex -> {
			seen.set(ex.kind());
			return TextNode.valueOf("fallback-ok");
		});

		assertThat(seen.get()).isEqualTo(InnerCallException.Kind.NOT_CONFIGURED);
		assertThat(result.asText()).isEqualTo("fallback-ok");
	}

	@Test
	void callOrDefaultReturnsFallbackWhenNoInstances() {
		InnerProperties properties = new InnerProperties();
		properties.setSecret("0123456789abcdef0123456789abcdef");
		DiscoveryClient discovery = mock(DiscoveryClient.class);
		when(discovery.getInstances("mugsun-system")).thenReturn(List.of());
		InnerClient client = new InnerClient(properties, discovery, mapper, "mugsun-demo", null,
			(uri, headers, payload, timeout) -> {
				throw new AssertionError("不应发出请求");
			}, System::currentTimeMillis, () -> 0L);

		com.mugsun.boot.tenant.TenantContext.execute("000000", () -> {
			JsonNode value = client.callOrDefault("mugsun-system", InnerPaths.SYSTEM_USER_SUMMARY,
				null, () -> TextNode.valueOf("default-val"));
			assertThat(value.asText()).isEqualTo("default-val");
			return null;
		});
	}

	@Test
	void propagatesServiceExceptionWithoutInvokingFallback() {
		InnerClient client = new InnerClient(new InnerProperties(), mock(DiscoveryClient.class), mapper, "mugsun-demo", null,
			(uri, headers, payload, timeout) -> null, System::currentTimeMillis, () -> 0L) {
			@Override
			public JsonNode call(String serviceId, String path, Object body, Duration readTimeout) {
				throw new ServiceException("业务拒绝");
			}
		};

		assertThatThrownBy(() -> client.callOrFallback("mugsun-system", InnerPaths.SYSTEM_USER_SUMMARY, null, ex -> {
			throw new AssertionError("业务异常不应走降级");
		}))
			.isInstanceOf(ServiceException.class)
			.hasMessage("业务拒绝");
	}
}
