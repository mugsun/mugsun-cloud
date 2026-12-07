package com.mugsun.cloud.api.system;

import com.mugsun.cloud.common.inner.InnerClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * 依赖了 system-api 的服务自动得到 {@link SystemApiClient}，按配置名向 system 服务发起内部查询。
 */
@AutoConfiguration
public class SystemApiAutoConfiguration {

	static final String SERVICE_ID_KEY = "mugsun.cloud.system.service-id";

	@Bean
	@ConditionalOnMissingBean(SystemApiClient.class)
	public SystemApiClient systemApiClient(InnerClient client,
										   @Value("${" + SERVICE_ID_KEY + ":mugsun-system}") String service) {
		return new SystemApiClient(client, service);
	}
}
