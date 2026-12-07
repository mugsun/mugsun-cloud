package com.mugsun.cloud.gateway.apidocs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.cloud.client.discovery.ReactiveDiscoveryClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 聚合注册中心里各业务服务的 OpenAPI 文档，提供 Swagger UI 所需的配置与文档代理端点。
 *
 * <p>只允许拉取注册中心里已登记、且不在排除名单里的后端服务，防止经路径参数发起任意地址请求；
 * 拉回的 OpenAPI 文档会把 {@code servers} 改写为经网关访问的相对地址，避免「Try it out」指向不可达的容器内网地址。
 */
public class ApiDocsHandler {

	private static final Pattern SERVICE_NAME = Pattern.compile("^[a-z0-9][a-z0-9-]{0,62}$");

	private static final Set<String> EXCLUDED_SERVICES = Set.of("mugsun-gateway", "mugsun-admin");

	private static final List<String> PREFERRED_ORDER = List.of(
		"mugsun-system", "mugsun-auth", "mugsun-desk",
		"mugsun-gis", "mugsun-track", "mugsun-ai",
		"mugsun-log", "mugsun-report", "mugsun-develop",
		"mugsun-job", "mugsun-resource", "mugsun-flow");

	private static final Duration FETCH_TIMEOUT = Duration.ofSeconds(10);

	private static final MediaType JAVASCRIPT_UTF8 = new MediaType("application", "javascript", StandardCharsets.UTF_8);

	private static final String SWAGGER_INITIALIZER_JS = """
		window.onload = function() {
		  window.ui = SwaggerUIBundle({
		    configUrl: "../v3/api-docs/swagger-config",
		    dom_id: '#swagger-ui',
		    deepLinking: true,
		    presets: [
		      SwaggerUIBundle.presets.apis,
		      SwaggerUIStandalonePreset
		    ],
		    plugins: [
		      SwaggerUIBundle.plugins.DownloadUrl
		    ],
		    layout: "StandaloneLayout"
		  });
		};
		""";

	private final ReactiveDiscoveryClient discoveryClient;
	private final WebClient webClient;
	private final ObjectMapper objectMapper;

	public ApiDocsHandler(ReactiveDiscoveryClient discoveryClient, WebClient webClient, ObjectMapper objectMapper) {
		this.discoveryClient = discoveryClient;
		this.webClient = webClient;
		this.objectMapper = objectMapper;
	}

	/** 返回 Swagger UI 下拉菜单清单，路径用相对地址，直连网关与经 /api 反代都能用 */
	public Mono<ServerResponse> swaggerConfig(ServerRequest request) {
		return discoverServices().collectList().flatMap(services -> {
			List<Map<String, String>> urls = services.stream()
				.map(service -> {
					Map<String, String> item = new LinkedHashMap<>();
					item.put("name", service);
					item.put("url", "../v3/api-docs/" + service);
					return item;
				})
				.toList();
			Map<String, Object> body = new LinkedHashMap<>();
			body.put("urls", urls);
			body.put("validatorUrl", "");
			return ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(body);
		});
	}

	/** 返回使用相对 configUrl 的 Swagger UI 初始化脚本，解决挂在 /api 前缀下时拉不到配置的问题 */
	public Mono<ServerResponse> swaggerInitializer(ServerRequest request) {
		return ServerResponse.ok().contentType(JAVASCRIPT_UTF8).bodyValue(SWAGGER_INITIALIZER_JS);
	}

	/** 代理拉取单个已登记服务的 OpenAPI 文档，并把 servers 改写成经网关访问的前缀 */
	public Mono<ServerResponse> serviceDoc(ServerRequest request) {
		String service = request.pathVariable("service");
		if (!isAllowedServiceName(service)) {
			return errorJson(HttpStatus.NOT_FOUND, "接口文档不存在");
		}
		String serverUrl = resolveServerUrl(request.headers().firstHeader("X-Forwarded-Prefix"));
		return discoverServices()
			.any(service::equals)
			.flatMap(exists -> {
				if (!exists) {
					return errorJson(HttpStatus.NOT_FOUND, "接口文档不存在");
				}
				return fetchServiceDoc(service, serverUrl);
			});
	}

	private Flux<String> discoverServices() {
		if (discoveryClient == null) {
			return Flux.empty();
		}
		return discoveryClient.getServices()
			.filter(ApiDocsHandler::isAllowedServiceName)
			.distinct()
			.sort(Comparator.comparingInt(ApiDocsHandler::orderOf).thenComparing(Comparator.naturalOrder()));
	}

	private Mono<ServerResponse> fetchServiceDoc(String service, String serverUrl) {
		return webClient.get()
			.uri("http://" + service + "/v3/api-docs")
			.accept(MediaType.APPLICATION_JSON)
			.exchangeToMono(response -> response.bodyToMono(byte[].class)
				.defaultIfEmpty(new byte[0])
				.flatMap(bytes -> {
					if (response.statusCode().is2xxSuccessful() && bytes.length > 0) {
						byte[] rewritten = rewriteServers(bytes, serverUrl);
						return ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(rewritten);
					}
					if (response.statusCode().value() == HttpStatus.NOT_FOUND.value()) {
						return errorJson(HttpStatus.NOT_FOUND, "目标服务未开放接口文档");
					}
					return errorJson(HttpStatus.BAD_GATEWAY, "拉取接口文档失败");
				}))
			.timeout(FETCH_TIMEOUT)
			.onErrorResume(error -> errorJson(HttpStatus.SERVICE_UNAVAILABLE, "目标服务暂不可用"));
	}

	private byte[] rewriteServers(byte[] raw, String serverUrl) {
		try {
			JsonNode root = objectMapper.readTree(raw);
			if (root instanceof ObjectNode objectNode) {
				ArrayNode servers = objectMapper.createArrayNode();
				ObjectNode entry = objectMapper.createObjectNode();
				entry.put("url", serverUrl);
				servers.add(entry);
				objectNode.set("servers", servers);
				return objectMapper.writeValueAsBytes(objectNode);
			}
			return raw;
		} catch (Exception ignored) {
			return raw;
		}
	}

	private Mono<ServerResponse> errorJson(HttpStatus status, String message) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("code", status.value());
		body.put("msg", message);
		body.put("data", null);
		return ServerResponse.status(status).contentType(MediaType.APPLICATION_JSON).bodyValue(body);
	}

	static boolean isAllowedServiceName(String name) {
		return name != null && SERVICE_NAME.matcher(name).matches() && !EXCLUDED_SERVICES.contains(name);
	}

	static String resolveServerUrl(String forwardedPrefix) {
		if (forwardedPrefix == null || forwardedPrefix.isBlank()) {
			return "/";
		}
		String candidate = forwardedPrefix.split(",", 2)[0].trim();
		if (!candidate.startsWith("/") || candidate.startsWith("//") || candidate.contains("..")) {
			return "/";
		}
		for (int i = 0; i < candidate.length(); i++) {
			char c = candidate.charAt(i);
			boolean safe = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
				|| (c >= '0' && c <= '9') || c == '/' || c == '-' || c == '_' || c == '.';
			if (!safe) {
				return "/";
			}
		}
		return candidate.length() > 1 && candidate.endsWith("/") ? candidate.substring(0, candidate.length() - 1) : candidate;
	}

	private static int orderOf(String service) {
		int index = PREFERRED_ORDER.indexOf(service);
		return index >= 0 ? index : PREFERRED_ORDER.size();
	}
}
