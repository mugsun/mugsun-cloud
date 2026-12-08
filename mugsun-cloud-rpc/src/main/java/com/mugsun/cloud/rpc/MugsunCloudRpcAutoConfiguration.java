package com.mugsun.cloud.rpc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.cloud.common.inner.InnerClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * 内部通信内核自动配置：当容器存在 {@link InnerClient} 时自动注册 {@link InnerExchangeFactory}。
 */
@AutoConfiguration
public class MugsunCloudRpcAutoConfiguration {

	@Bean
	@ConditionalOnBean(InnerClient.class)
	@ConditionalOnMissingBean
	public InnerExchangeFactory innerExchangeFactory(InnerClient client, ObjectMapper objectMapper,
													 Environment environment) {
		return new InnerExchangeFactory(client, objectMapper, environment);
	}
}
