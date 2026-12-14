package com.mugsun.cloud.api.user;

import com.mugsun.boot.auth.spi.AuthAccountPort;
import com.mugsun.boot.system.spi.OrgDirectoryPort;
import com.mugsun.boot.system.spi.SystemAnalyticsPort;
import com.mugsun.cloud.rpc.InnerExchangeFactory;
import com.mugsun.cloud.rpc.MugsunCloudRpcAutoConfiguration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * 组织目录与认证账号远程自动配置：非 system 服务自动注入远程实现；
 * system 服务已有本地实现，按 {@link ConditionalOnMissingBean} 自动让位，零回环。
 */
@AutoConfiguration(after = MugsunCloudRpcAutoConfiguration.class)
public class UserApiAutoConfiguration {

	static final String SERVICE_ID_KEY = "mugsun.cloud.system.service-id";

	@Bean
	@ConditionalOnBean(InnerExchangeFactory.class)
	@ConditionalOnMissingBean(UserInnerExchange.class)
	public UserInnerExchange userInnerExchange(InnerExchangeFactory factory,
											   @Value("${" + SERVICE_ID_KEY + ":mugsun-system}") String service) {
		return factory.create(UserInnerExchange.class, service);
	}

	@Bean
	@ConditionalOnBean(UserInnerExchange.class)
	@ConditionalOnMissingBean(OrgDirectoryPort.class)
	public OrgDirectoryPort remoteOrgDirectoryPort(UserInnerExchange exchange) {
		return new RemoteOrgDirectoryPort(exchange);
	}

	@Bean
	@ConditionalOnBean(UserInnerExchange.class)
	@ConditionalOnMissingBean(AuthAccountPort.class)
	public AuthAccountPort remoteAuthAccountPort(UserInnerExchange exchange) {
		return new RemoteAuthAccountPort(exchange);
	}

	@Bean
	@ConditionalOnBean(UserInnerExchange.class)
	@ConditionalOnMissingBean(SystemAnalyticsPort.class)
	public SystemAnalyticsPort remoteSystemAnalyticsPort(UserInnerExchange exchange) {
		return new RemoteSystemAnalyticsPort(exchange);
	}
}
