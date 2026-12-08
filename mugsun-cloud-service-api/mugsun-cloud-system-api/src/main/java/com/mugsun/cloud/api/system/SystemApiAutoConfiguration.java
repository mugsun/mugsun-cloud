package com.mugsun.cloud.api.system;

import com.mugsun.cloud.rpc.InnerExchangeFactory;
import com.mugsun.cloud.rpc.MugsunCloudRpcAutoConfiguration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * 依赖了 system-api 的服务自动得到声明式 {@link SystemInnerExchange} 与 {@link SystemApiClient}，零数据库依赖。
 */
@AutoConfiguration(after = MugsunCloudRpcAutoConfiguration.class)
public class SystemApiAutoConfiguration {

	static final String SERVICE_ID_KEY = "mugsun.cloud.system.service-id";

	@Bean
	@ConditionalOnBean(InnerExchangeFactory.class)
	@ConditionalOnMissingBean(SystemInnerExchange.class)
	public SystemInnerExchange systemInnerExchange(InnerExchangeFactory factory,
												   @Value("${" + SERVICE_ID_KEY + ":mugsun-system}") String service) {
		return factory.create(SystemInnerExchange.class, service);
	}

	@Bean
	@ConditionalOnBean(SystemInnerExchange.class)
	@ConditionalOnMissingBean(SystemApiClient.class)
	public SystemApiClient systemApiClient(SystemInnerExchange exchange) {
		return new SystemApiClient(exchange);
	}
}
