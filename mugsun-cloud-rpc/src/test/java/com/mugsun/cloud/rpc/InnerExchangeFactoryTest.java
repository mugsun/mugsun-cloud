package com.mugsun.cloud.rpc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import com.mugsun.cloud.common.inner.InnerCall;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.core.tool.api.R;
import com.mugsun.core.tool.exception.ServiceException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("声明式 @InnerExchange 代理与强类型端点测试")
class InnerExchangeFactoryTest {

	record EchoReq(String text, int count) {
	}

	record EchoResp(String echoed, int count) {
	}

	@InnerExchange(service = "mugsun-demo")
	interface DemoExchange {

		@InnerMethod("/inner/demo/echo")
		EchoResp echo(EchoReq req);

		@InnerMethod(value = "/inner/demo/items", fallback = InnerFallback.EMPTY)
		List<EchoResp> listItems(@InnerParam("tenant") String tenant, @InnerParam("limit") int limit);

		@InnerMethod(value = "/inner/demo/find", fallback = InnerFallback.EMPTY)
		Optional<EchoResp> find(@InnerParam("id") long id);

		@InnerMethod(value = "/inner/demo/wrapped", fallback = InnerFallback.EMPTY)
		R<EchoResp> wrapped(@InnerParam("id") long id);

		@InnerMethod(value = "/inner/demo/slow", slow = true)
		EchoResp slowCall(EchoReq req);

		default String helper(String s) {
			return "default:" + s;
		}
	}

	private final ObjectMapper mapper = new ObjectMapper();
	private final InnerClient client = mock(InnerClient.class);
	private final DemoExchange proxy = new InnerExchangeFactory(client, mapper).create(DemoExchange.class);

	@Test
	void serializesRecordAndDeserializesTypedReturnAndList() throws Exception {
		JsonNode single = mapper.readTree("{\"echoed\":\"hi\",\"count\":2}");
		when(client.call("mugsun-demo", "/inner/demo/echo", new EchoReq("hi", 2))).thenReturn(single);

		assertThat(proxy.echo(new EchoReq("hi", 2))).isEqualTo(new EchoResp("hi", 2));
		assertThat(proxy.helper("ok")).isEqualTo("default:ok");

		JsonNode list = mapper.readTree("[{\"echoed\":\"a\",\"count\":1},{\"echoed\":\"b\",\"count\":2}]");
		when(client.call("mugsun-demo", "/inner/demo/items", Map.of("tenant", "t1", "limit", 5))).thenReturn(list);

		assertThat(proxy.listItems("t1", 5)).containsExactly(new EchoResp("a", 1), new EchoResp("b", 2));
	}

	@Test
	void emptyFallbackHandlesOptionalListAndRWhilePropagatingBusinessException() {
		when(client.call(eq("mugsun-demo"), eq("/inner/demo/find"), any()))
			.thenThrow(new InnerCallException(InnerCallException.Kind.BREAKER_OPEN, "breaker open"));
		when(client.call(eq("mugsun-demo"), eq("/inner/demo/items"), any()))
			.thenThrow(new InnerCallException(InnerCallException.Kind.BUSY, "busy"));
		when(client.call(eq("mugsun-demo"), eq("/inner/demo/wrapped"), any()))
			.thenThrow(new InnerCallException(InnerCallException.Kind.FAILED, "timeout"));

		assertThat(proxy.find(1L)).isEmpty();
		assertThat(proxy.listItems("t1", 3)).isEmpty();
		R<EchoResp> r = proxy.wrapped(9L);
		assertThat(r.isSuccess()).isFalse();
		assertThat(r.getMsg()).contains("timeout");

		// 业务异常绝不被 EMPTY 降级吞掉
		when(client.call(eq("mugsun-demo"), eq("/inner/demo/find"), any()))
			.thenThrow(new ServiceException("无权限查看该记录"));
		assertThatThrownBy(() -> proxy.find(1L))
			.isInstanceOf(ServiceException.class)
			.hasMessage("无权限查看该记录");
	}

	@Test
	void slowFlagUsesCallSlowAndNullNodeReturnsOptionalEmpty() throws Exception {
		when(client.callSlow("mugsun-demo", "/inner/demo/slow", new EchoReq("llm", 1)))
			.thenReturn(mapper.readTree("{\"echoed\":\"done\",\"count\":1}"));
		assertThat(proxy.slowCall(new EchoReq("llm", 1))).isEqualTo(new EchoResp("done", 1));
		verify(client).callSlow("mugsun-demo", "/inner/demo/slow", new EchoReq("llm", 1));

		when(client.call("mugsun-demo", "/inner/demo/find", Map.of("id", 7L))).thenReturn(NullNode.getInstance());
		assertThat(proxy.find(7L)).isEmpty();
	}

	@Test
	void typedInnerEndpointDeserializesRequestCleanly() throws Exception {
		TypedInnerEndpoint<EchoReq, EchoResp> endpoint = TypedInnerEndpoint.of(
			"/inner/demo/echo", EchoReq.class, mapper, req -> new EchoResp(req.text().toUpperCase(), req.count() + 1));

		assertThat(endpoint.path()).isEqualTo("/inner/demo/echo");
		InnerCall call = new InnerCall("mugsun-ai", "000000", mapper.readTree("{\"text\":\"hello\",\"count\":3}"));
		assertThat(endpoint.handle(call)).isEqualTo(new EchoResp("HELLO", 4));
	}
}
