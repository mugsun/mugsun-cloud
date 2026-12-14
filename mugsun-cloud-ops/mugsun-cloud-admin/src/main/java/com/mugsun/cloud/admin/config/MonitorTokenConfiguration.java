package com.mugsun.cloud.admin.config;

import de.codecentric.boot.admin.server.web.client.InstanceWebClientCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.ClientRequest;

/**
 * 监控中心直连各实例 {@code /actuator} 时带上监控令牌。
 *
 * <p>实例侧由公共层的 {@code MonitorAccessFilter} 校验这个头（{@code X-Mugsun-Monitor-Token}）：
 * 直连不带对令牌的敏感接口一律 404（{@code health} 本身除外）。令牌从
 * {@code mugsun.cloud.monitor.token} 读（环境变量 {@code MUGSUN_MONITOR_TOKEN}），
 * 编排里由 {@code gen-secrets.sh} 生成、单独写进监控中心能读的密钥文件，与各业务服务配同一个。
 * 没配令牌时监控中心只问得到各实例的 health，内存、线程、日志级别这些页面会是空的——这是有意的：
 * 宁可监控页缺数据，也不能为了让它有数据而把实例的监控接口对同网络里任何人打开。
 *
 * <p>头的名字与实例侧 {@code MonitorAccessFilter.TOKEN_HEADER} 是同一个值；
 * 本模块不依赖公共层（监控中心不带业务代码），所以这里单独写一份，两边改时要一起改。
 */
@Configuration(proxyBeanMethods = false)
public class MonitorTokenConfiguration {

	/** 令牌头的名字，与实例侧 {@code MonitorAccessFilter.TOKEN_HEADER} 一致 */
	static final String TOKEN_HEADER = "X-Mugsun-Monitor-Token";

	/** 与实例侧同一个下限：短了等于猜得到，配上就拒绝启动 */
	static final int MIN_TOKEN_LENGTH = 32;

	@Bean
	public InstanceWebClientCustomizer monitorTokenCustomizer(
			@Value("${mugsun.cloud.monitor.token:}") String monitorToken) {
		if (monitorToken != null && !monitorToken.isBlank() && monitorToken.length() < MIN_TOKEN_LENGTH) {
			throw new IllegalArgumentException(
				"mugsun.cloud.monitor.token（MUGSUN_MONITOR_TOKEN）长度不能少于 " + MIN_TOKEN_LENGTH + " 个字符");
		}
		return builder -> {
			if (monitorToken == null || monitorToken.isBlank()) {
				return;
			}
			builder.filter((instance, request, next) -> next.exchange(
				ClientRequest.from(request)
					.headers(headers -> headers.set(TOKEN_HEADER, monitorToken)).build()));
		};
	}
}
