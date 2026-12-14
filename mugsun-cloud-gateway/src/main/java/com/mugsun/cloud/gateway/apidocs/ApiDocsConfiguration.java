package com.mugsun.cloud.gateway.apidocs;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.cloud.client.discovery.ReactiveDiscoveryClient;
import org.springframework.cloud.client.loadbalancer.reactive.ReactorLoadBalancerExchangeFilterFunction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.web.reactive.function.server.RequestPredicates.GET;

/**
 * 网关聚合接口文档的总开关：{@code mugsun.gateway.api-docs} 不是 true 时不注册任何路由和处理器，默认关闭。
 */
@Configuration
@ConditionalOnBooleanProperty(prefix = "mugsun.gateway", name = "api-docs")
public class ApiDocsConfiguration {

	/** OpenAPI 文档响应上限（4 MiB），避免单个服务的接口清单过大被默认 256 KiB 缓冲区截断 */
	private static final int MAX_DOC_BYTES = 4 * 1024 * 1024;

	@Bean
	ApiDocsHandler apiDocsHandler(ObjectProvider<ReactiveDiscoveryClient> discoveryClient,
			ObjectProvider<ReactorLoadBalancerExchangeFilterFunction> loadBalancerFilter,
			ObjectMapper objectMapper) {
		WebClient.Builder builder = WebClient.builder()
			.exchangeStrategies(ExchangeStrategies.builder()
				.codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(MAX_DOC_BYTES))
				.build());
		ReactorLoadBalancerExchangeFilterFunction lb = loadBalancerFilter.getIfAvailable();
		if (lb != null) {
			builder.filter(lb);
		}
		return new ApiDocsHandler(discoveryClient.getIfAvailable(), builder.build(), objectMapper);
	}

	@Bean
	RouterFunction<ServerResponse> apiDocsRoutes(ApiDocsHandler handler) {
		// 审计核-18：聚合文档默认关；一旦显式打开，未登录即可拉各服务 OpenAPI——启动时高声告警，
		// 提醒把 /v3/api-docs 放进 restricted-paths（仅受限 IP 可访）或只在内网开启这一开关
		org.slf4j.LoggerFactory.getLogger(ApiDocsConfiguration.class).warn(
			"网关聚合接口文档已启用（mugsun.gateway.api-docs=true）：/v3/api-docs/{{service}} 可被未登录请求拉取各服务 OpenAPI。"
			+ "生产环境请将 /v3/api-docs 加入 mugsun.gateway.restricted-paths，或关闭此开关");
		return RouterFunctions
			.route(GET("/v3/api-docs/swagger-config"), handler::swaggerConfig)
			.andRoute(GET("/v3/api-docs/{service}"), handler::serviceDoc)
			.andRoute(GET("/swagger-ui/swagger-initializer.js"), handler::swaggerInitializer);
	}
}
