package com.mugsun.cloud.api.scope;

import com.mugsun.boot.client.spi.ClientLookupPort;
import com.mugsun.boot.datascope.spi.DataScopeLookupPort;
import com.mugsun.boot.datasource.spi.TenantDatasourceLookupPort;
import com.mugsun.boot.feedback.spi.FeedbackLookupPort;
import com.mugsun.boot.mail.spi.MailSendPort;
import com.mugsun.boot.message.spi.MessageSendPort;
import com.mugsun.boot.security.spi.ApiScopeLookupPort;
import com.mugsun.boot.security.spi.PasswordPolicyPort;
import com.mugsun.boot.security.spi.PermissionLookupPort;
import com.mugsun.boot.system.spi.MenuCheckPort;
import com.mugsun.boot.system.spi.ParamLookupPort;
import com.mugsun.boot.system.spi.UserAvatarPort;
import com.mugsun.boot.tenant.spi.TenantLookupPort;
import com.mugsun.cloud.common.sync.SharedStateListener;
import com.mugsun.cloud.rpc.InnerExchangeFactory;
import com.mugsun.cloud.rpc.MugsunCloudRpcAutoConfiguration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * 核心治理端口远程自动配置：非 system 微服务自动注入七类远程实现；
 * system 服务内已有本地查库实现，按 {@link ConditionalOnMissingBean} 自动让位，零本机 HTTP 回环。
 */
@AutoConfiguration(after = MugsunCloudRpcAutoConfiguration.class)
public class ScopeApiAutoConfiguration {

	static final String SERVICE_ID_KEY = "mugsun.cloud.system.service-id";
	static final String CACHE_TTL_MS_KEY = "mugsun.cloud.scope.cache-ttl-ms";

	@Bean
	@ConditionalOnBean(InnerExchangeFactory.class)
	@ConditionalOnMissingBean(ScopeInnerExchange.class)
	public ScopeInnerExchange scopeInnerExchange(InnerExchangeFactory factory,
												 @Value("${" + SERVICE_ID_KEY + ":mugsun-system}") String service) {
		return factory.create(ScopeInnerExchange.class, service);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(PermissionLookupPort.class)
	public PermissionLookupPort remotePermissionLookupPort(
		ScopeInnerExchange exchange,
		@Value("${" + CACHE_TTL_MS_KEY + ":15000}") long cacheTtlMs) {
		return new RemotePermissionLookupPort(exchange, cacheTtlMs);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(DataScopeLookupPort.class)
	public DataScopeLookupPort remoteDataScopeLookupPort(
		ScopeInnerExchange exchange,
		@Value("${" + CACHE_TTL_MS_KEY + ":15000}") long cacheTtlMs) {
		return new RemoteDataScopeLookupPort(exchange, cacheTtlMs);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(ApiScopeLookupPort.class)
	public ApiScopeLookupPort remoteApiScopeLookupPort(ScopeInnerExchange exchange) {
		return new RemoteApiScopeLookupPort(exchange);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(TenantLookupPort.class)
	public TenantLookupPort remoteTenantLookupPort(ScopeInnerExchange exchange) {
		return new RemoteTenantLookupPort(exchange);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(ParamLookupPort.class)
	public ParamLookupPort remoteParamLookupPort(ScopeInnerExchange exchange) {
		return new RemoteParamLookupPort(exchange);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(PasswordPolicyPort.class)
	public PasswordPolicyPort remotePasswordPolicyPort(ScopeInnerExchange exchange) {
		return new RemotePasswordPolicyPort(exchange);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(TenantDatasourceLookupPort.class)
	public TenantDatasourceLookupPort remoteTenantDatasourceLookupPort(ScopeInnerExchange exchange) {
		return new RemoteTenantDatasourceLookupPort(exchange);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(MessageSendPort.class)
	public MessageSendPort remoteMessageSendPort(ScopeInnerExchange exchange) {
		return new RemoteMessageSendPort(exchange);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(MenuCheckPort.class)
	public MenuCheckPort remoteMenuCheckPort(ScopeInnerExchange exchange) {
		return new RemoteMenuCheckPort(exchange);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(ClientLookupPort.class)
	public ClientLookupPort remoteClientLookupPort(ScopeInnerExchange exchange) {
		return new RemoteClientLookupPort(exchange);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(FeedbackLookupPort.class)
	public FeedbackLookupPort remoteFeedbackLookupPort(ScopeInnerExchange exchange) {
		return new RemoteFeedbackLookupPort(exchange);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(UserAvatarPort.class)
	public UserAvatarPort remoteUserAvatarPort(ScopeInnerExchange exchange) {
		return new RemoteUserAvatarPort(exchange);
	}

	@Bean
	@ConditionalOnBean(ScopeInnerExchange.class)
	@ConditionalOnMissingBean(MailSendPort.class)
	public MailSendPort remoteMailSendPort(ScopeInnerExchange exchange) {
		return new RemoteMailSendPort(exchange);
	}

	@Bean
	public SharedStateListener scopeCacheInvalidationListener(ObjectProvider<PermissionLookupPort> permPort,
															  ObjectProvider<DataScopeLookupPort> dataScopePort) {
		return () -> {
			if (permPort.getIfAvailable() instanceof RemotePermissionLookupPort remote) {
				remote.evictAll();
			}
			if (dataScopePort.getIfAvailable() instanceof RemoteDataScopeLookupPort remote) {
				remote.evictAll();
			}
		};
	}
}
