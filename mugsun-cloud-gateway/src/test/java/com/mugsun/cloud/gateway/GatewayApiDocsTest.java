package com.mugsun.cloud.gateway;

import com.mugsun.cloud.gateway.support.GatewayClients;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关聚合接口文档：开启 {@code mugsun.gateway.api-docs=true} 时，自动发现已登记服务、排除网关和监控中心、
 * 代理拉取单个服务的 OpenAPI JSON 并改写 {@code servers}，拒绝未登记服务名。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
	"spring.cloud.nacos.discovery.enabled=false",
	"spring.cloud.nacos.config.enabled=false",
	"spring.cloud.service-registry.auto-registration.enabled=false",
	"mugsun.gateway.api-docs=true"})
class GatewayApiDocsTest {

	private static final List<String> HIT_URIS = new CopyOnWriteArrayList<>();

	private static final DisposableServer SYSTEM_BACKEND = HttpServer.create().host("127.0.0.1").port(0)
		.handle((request, response) -> {
			HIT_URIS.add(request.uri());
			if ("/v3/api-docs".equals(request.uri())) {
				String body = "{\"openapi\":\"3.0.1\",\"info\":{\"title\":\"mugsun-system\"},"
					+ "\"servers\":[{\"url\":\"http://172.30.89.130:8101\"}],\"paths\":{\"/ping\":{}}}";
				return response.header("Content-Type", "application/json").sendString(Mono.just(body));
			}
			return response.status(404).send();
		})
		.bindNow();

	private static final DisposableServer AI_BACKEND = HttpServer.create().host("127.0.0.1").port(0)
		.handle((request, response) -> {
			HIT_URIS.add("ai:" + request.uri());
			if ("/v3/api-docs".equals(request.uri())) {
				String body = "{\"openapi\":\"3.0.1\",\"info\":{\"title\":\"mugsun-ai\"},"
					+ "\"servers\":[{\"url\":\"http://172.30.89.131:8104\"}],\"paths\":{\"/v1/models\":{}}}";
				return response.header("Content-Type", "application/json").sendString(Mono.just(body));
			}
			return response.status(404).send();
		})
		.bindNow();

	@LocalServerPort
	int gatewayPort;

	@DynamicPropertySource
	static void discovery(DynamicPropertyRegistry registry) {
		String base = "spring.cloud.discovery.client.simple.instances.";
		registry.add(base + "mugsun-ai[0].uri", () -> "http://127.0.0.1:" + AI_BACKEND.port());
		registry.add(base + "mugsun-system[0].uri", () -> "http://127.0.0.1:" + SYSTEM_BACKEND.port());
		registry.add(base + "mugsun-demo[0].uri", () -> "http://127.0.0.1:" + SYSTEM_BACKEND.port());
		registry.add(base + "mugsun-gateway[0].uri", () -> "http://127.0.0.1:8080");
		registry.add(base + "mugsun-admin[0].uri", () -> "http://127.0.0.1:8200");
	}

	@BeforeEach
	void clear() {
		HIT_URIS.clear();
	}

	private WebTestClient client() {
		return GatewayClients.onPort(gatewayPort);
	}

	@Test
	void swaggerConfigListsDiscoveredServicesInOrderExcludingGatewayAndAdmin() {
		client().get().uri("/v3/api-docs/swagger-config")
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.urls.length()").isEqualTo(3)
			.jsonPath("$.urls[0].name").isEqualTo("mugsun-system")
			.jsonPath("$.urls[0].url").isEqualTo("../v3/api-docs/mugsun-system")
			.jsonPath("$.urls[1].name").isEqualTo("mugsun-ai")
			.jsonPath("$.urls[1].url").isEqualTo("../v3/api-docs/mugsun-ai")
			.jsonPath("$.urls[2].name").isEqualTo("mugsun-demo")
			.jsonPath("$.urls[2].url").isEqualTo("../v3/api-docs/mugsun-demo");
	}

	@Test
	void swaggerInitializerUsesRelativeConfigUrl() {
		String js = client().get().uri("/swagger-ui/swagger-initializer.js")
			.exchange()
			.expectStatus().isOk()
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();
		assertThat(js).contains("configUrl: \"../v3/api-docs/swagger-config\"");
	}

	@Test
	void serviceDocFetchesBackendAndRewritesServersUrl() {
		client().get().uri("/v3/api-docs/mugsun-system")
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.info.title").isEqualTo("mugsun-system")
			.jsonPath("$.servers[0].url").isEqualTo("/")
			.jsonPath("$.paths['/ping']").exists();

		client().get().uri("/v3/api-docs/mugsun-ai")
			.header("X-Forwarded-Prefix", "/api/")
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.info.title").isEqualTo("mugsun-ai")
			.jsonPath("$.servers[0].url").isEqualTo("/api");

		// 不可信的前缀写法回落到根路径
		client().get().uri("/v3/api-docs/mugsun-system")
			.header("X-Forwarded-Prefix", "//evil.example/api")
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.servers[0].url").isEqualTo("/");
	}

	@Test
	void unknownOrExcludedServicesAreRejectedWithoutOutboundCalls() {
		client().get().uri("/v3/api-docs/mugsun-gateway").exchange().expectStatus().isNotFound();
		client().get().uri("/v3/api-docs/mugsun-admin").exchange().expectStatus().isNotFound();
		client().get().uri("/v3/api-docs/not-registered").exchange().expectStatus().isNotFound();
		client().get().uri("/v3/api-docs/127.0.0.1").exchange().expectStatus().isNotFound();
		assertThat(HIT_URIS).isEmpty();
	}
}
