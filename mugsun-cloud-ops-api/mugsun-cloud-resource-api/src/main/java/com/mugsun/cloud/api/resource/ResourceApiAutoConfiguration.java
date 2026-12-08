package com.mugsun.cloud.api.resource;

import com.mugsun.boot.common.sms.SmsGateway;
import com.mugsun.boot.system.spi.AttachPort;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.rpc.InnerExchangeFactory;
import com.mugsun.cloud.rpc.MugsunCloudRpcAutoConfiguration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * 依赖了这个模块的服务自动得到的 Bean：服务自己没有短信的实现时，用转给文件和短信服务的那一个。
 *
 * <p>写成自动配置而不是 {@code @Component}：自动配置排在各服务自己扫描到的类后面处理，这样才看得出这个服务里
 * 有没有短信的实现。文件和短信服务自己带着 mugsun-boot 的 {@code SmsService}，转发的那个在它那里不注册；
 * 别的服务里没有，就注册转发的。
 *
 * <p>所以这个包不能放在各服务启动类扫描的包（{@code com.mugsun.cloud.common}、{@code com.mugsun.cloud.<服务名>}）下面：
 * 被扫描到的话就不是排在后面处理了。
 */
@AutoConfiguration(after = MugsunCloudRpcAutoConfiguration.class)
public class ResourceApiAutoConfiguration {

	/** 文件和短信服务的服务名，不配是 mugsun-resource */
	static final String SERVICE_ID_KEY = "mugsun.cloud.resource.service-id";

	@Bean
	@ConditionalOnMissingBean(SmsGateway.class)
	public SmsGateway remoteSmsGateway(InnerClient client,
									   @Value("${" + SERVICE_ID_KEY + ":mugsun-resource}") String service) {
		return new RemoteSmsGateway(client, service);
	}

	@Bean
	@ConditionalOnBean(InnerExchangeFactory.class)
	@ConditionalOnMissingBean(ResourceInnerExchange.class)
	public ResourceInnerExchange resourceInnerExchange(InnerExchangeFactory factory,
													   @Value("${" + SERVICE_ID_KEY + ":mugsun-resource}") String service) {
		return factory.create(ResourceInnerExchange.class, service);
	}

	@Bean
	@ConditionalOnBean(ResourceInnerExchange.class)
	@ConditionalOnMissingBean(AttachPort.class)
	public AttachPort remoteAttachPort(ResourceInnerExchange exchange) {
		return new RemoteAttachPort(exchange);
	}
}
