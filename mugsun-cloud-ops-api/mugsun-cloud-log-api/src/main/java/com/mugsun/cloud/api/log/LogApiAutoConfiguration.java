package com.mugsun.cloud.api.log;

import com.mugsun.boot.log.spi.ApiLogSink;
import com.mugsun.boot.log.spi.DataAuditSink;
import com.mugsun.boot.log.spi.ErrorLogSink;
import com.mugsun.boot.log.spi.LogCleanPort;
import com.mugsun.boot.log.spi.LoginLogSink;
import com.mugsun.boot.log.spi.OperLogSink;
import com.mugsun.boot.log.spi.UsualLogSink;
import com.mugsun.cloud.rpc.InnerExchangeFactory;
import com.mugsun.cloud.rpc.MugsunCloudRpcAutoConfiguration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * 日志远程调用自动配置：依赖 {@code mugsun-cloud-log-api} 的业务服务自动把六类日志写入与清理转发到日志服务；
 * 日志服务自身已有本地落库实现，按 {@link ConditionalOnMissingBean} 自动让位，零本机 HTTP 回环。
 */
@AutoConfiguration(after = MugsunCloudRpcAutoConfiguration.class)
public class LogApiAutoConfiguration {

	static final String SERVICE_ID_KEY = "mugsun.cloud.log.service-id";
	static final String MAX_IN_FLIGHT_KEY = "mugsun.cloud.log.max-in-flight";

	@Bean
	@ConditionalOnBean(InnerExchangeFactory.class)
	@ConditionalOnMissingBean(LogInnerExchange.class)
	public LogInnerExchange logInnerExchange(InnerExchangeFactory factory,
											 @Value("${" + SERVICE_ID_KEY + ":mugsun-log}") String service) {
		return factory.create(LogInnerExchange.class, service);
	}

	@Bean
	@ConditionalOnMissingBean(LogDispatchExecutor.class)
	public LogDispatchExecutor logDispatchExecutor(
		@Value("${" + MAX_IN_FLIGHT_KEY + ":" + LogDispatchExecutor.DEFAULT_MAX_IN_FLIGHT + "}") int maxInFlight) {
		return new LogDispatchExecutor(maxInFlight);
	}

	@Bean
	@ConditionalOnBean(LogInnerExchange.class)
	@ConditionalOnMissingBean(OperLogSink.class)
	public OperLogSink remoteOperLogSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		return new RemoteOperLogSink(exchange, executor);
	}

	@Bean
	@ConditionalOnBean(LogInnerExchange.class)
	@ConditionalOnMissingBean(ApiLogSink.class)
	public ApiLogSink remoteApiLogSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		return new RemoteApiLogSink(exchange, executor);
	}

	@Bean
	@ConditionalOnBean(LogInnerExchange.class)
	@ConditionalOnMissingBean(ErrorLogSink.class)
	public ErrorLogSink remoteErrorLogSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		return new RemoteErrorLogSink(exchange, executor);
	}

	@Bean
	@ConditionalOnBean(LogInnerExchange.class)
	@ConditionalOnMissingBean(LoginLogSink.class)
	public LoginLogSink remoteLoginLogSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		return new RemoteLoginLogSink(exchange, executor);
	}

	@Bean
	@ConditionalOnBean(LogInnerExchange.class)
	@ConditionalOnMissingBean(UsualLogSink.class)
	public UsualLogSink remoteUsualLogSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		return new RemoteUsualLogSink(exchange, executor);
	}

	@Bean
	@ConditionalOnBean(LogInnerExchange.class)
	@ConditionalOnMissingBean(DataAuditSink.class)
	public DataAuditSink remoteDataAuditSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		return new RemoteDataAuditSink(exchange, executor);
	}

	@Bean
	@ConditionalOnBean(LogInnerExchange.class)
	@ConditionalOnMissingBean(LogCleanPort.class)
	public LogCleanPort remoteLogCleanPort(LogInnerExchange exchange) {
		return new RemoteLogCleanPort(exchange);
	}
}
