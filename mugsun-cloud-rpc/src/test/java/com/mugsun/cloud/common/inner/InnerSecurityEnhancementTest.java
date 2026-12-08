package com.mugsun.cloud.common.inner;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("内部调用双密钥滚动轮换与调用方白名单 ACL 测试")
class InnerSecurityEnhancementTest {

	private static final String KEY_OLD = "old-secret-key-at-least-32-chars-0000001";
	private static final String KEY_NEW = "new-secret-key-at-least-32-chars-0000002";
	private static final String KEY_BAD = "bad-secret-key-at-least-32-chars-9999999";
	private static final String PATH = "/inner/system/user/summary";
	private static final long NOW = 1_700_000_000_000L;

	private final ObjectMapper mapper = new ObjectMapper();

	@Test
	@DisplayName("滚动换密钥窗口期内：新旧两把密钥均验签通过，且响应各自用命中的密钥签名；错误密钥返回 401")
	void dualKeyRollingRotation() throws Exception {
		InnerProperties props = new InnerProperties();
		props.setSecret(KEY_NEW);
		props.setPreviousSecret(KEY_OLD);
		props.validate();

		InnerRequestFilter filter = newFilter(props);

		// 1. 旧密钥发来的请求：200 且响应签名用旧密钥可验过
		MockHttpServletResponse oldResp = send(filter, "mugsun-flow", KEY_OLD, "nonce-old-1234567890");
		assertThat(oldResp.getStatus()).isEqualTo(200);
		String oldSig = oldResp.getHeader(InnerProtocol.HEADER_SIGNATURE);
		assertThat(oldSig).isEqualTo(InnerProtocol.signResponse(
			KEY_OLD.getBytes(StandardCharsets.UTF_8), PATH, "nonce-old-1234567890", "mugsun-flow", "mugsun-system",
			oldResp.getContentAsByteArray()));

		// 2. 新密钥发来的请求：200 且响应签名用新密钥可验过
		MockHttpServletResponse newResp = send(filter, "mugsun-flow", KEY_NEW, "nonce-new-1234567890");
		assertThat(newResp.getStatus()).isEqualTo(200);
		String newSig = newResp.getHeader(InnerProtocol.HEADER_SIGNATURE);
		assertThat(newSig).isEqualTo(InnerProtocol.signResponse(
			KEY_NEW.getBytes(StandardCharsets.UTF_8), PATH, "nonce-new-1234567890", "mugsun-flow", "mugsun-system",
			newResp.getContentAsByteArray()));

		// 3. 陌生密钥：401
		MockHttpServletResponse badResp = send(filter, "mugsun-flow", KEY_BAD, "nonce-bad-1234567890");
		assertThat(badResp.getStatus()).isEqualTo(401);
	}

	@Test
	@DisplayName("路径配置 allowedCallers 白名单后：白名单内服务返回 200，白名单外服务即使验签通过也返回 403")
	void callerAclBlocksUnauthorizedService() throws Exception {
		InnerProperties props = new InnerProperties();
		props.setSecret(KEY_NEW);
		props.setAllowedCallers(Map.of(PATH, List.of("mugsun-flow", "mugsun-auth")));
		props.validate();

		InnerRequestFilter filter = newFilter(props);

		assertThat(send(filter, "mugsun-flow", KEY_NEW, "nonce-acl-ok-1234567").getStatus()).isEqualTo(200);
		assertThat(send(filter, "mugsun-report", KEY_NEW, "nonce-acl-no-1234567").getStatus()).isEqualTo(403);
	}

	private InnerRequestFilter newFilter(InnerProperties props) {
		Set<String> used = ConcurrentHashMap.newKeySet();
		InnerNonceStore store = new InnerNonceStore(null, "mugsun-system") {
			@Override
			public boolean firstUse(String nonce, Duration ttl) {
				return used.add(nonce);
			}
		};
		InnerEndpoint ep = new InnerEndpoint() {
			@Override
			public String path() {
				return PATH;
			}

			@Override
			public Object handle(InnerCall call) {
				return Map.of("tenant", call.tenant(), "caller", call.caller());
			}
		};
		InnerRequestFilter filter = new InnerRequestFilter(props, store, mapper, "mugsun-system", () -> List.of(ep), () -> NOW);
		filter.afterSingletonsInstantiated();
		return filter;
	}

	private MockHttpServletResponse send(InnerRequestFilter filter, String caller, String key, String nonce) throws Exception {
		byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
		String ts = Long.toString(NOW);
		String sig = InnerProtocol.signRequest(key.getBytes(StandardCharsets.UTF_8), "POST", PATH, ts, nonce,
			caller, "mugsun-system", "000000", body);
		MockHttpServletRequest req = new MockHttpServletRequest("POST", PATH);
		req.setContentType("application/json");
		req.setContent(body);
		req.addHeader(InnerProtocol.HEADER_CALLER, caller);
		req.addHeader(InnerProtocol.HEADER_TENANT, "000000");
		req.addHeader(InnerProtocol.HEADER_TIMESTAMP, ts);
		req.addHeader(InnerProtocol.HEADER_NONCE, nonce);
		req.addHeader(InnerProtocol.HEADER_SIGNATURE, sig);
		MockHttpServletResponse resp = new MockHttpServletResponse();
		filter.doFilter(req, resp, new MockFilterChain());
		return resp;
	}
}
