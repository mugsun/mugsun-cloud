package com.mugsun.cloud.log;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.log.spi.ApiLogEntry;
import com.mugsun.boot.log.spi.ApiLogSink;
import com.mugsun.boot.log.spi.DataAuditEntry;
import com.mugsun.boot.log.spi.DataAuditSink;
import com.mugsun.boot.log.spi.ErrorLogEntry;
import com.mugsun.boot.log.spi.ErrorLogSink;
import com.mugsun.boot.log.spi.LogCleanPort;
import com.mugsun.boot.log.spi.LoginLogEntry;
import com.mugsun.boot.log.spi.LoginLogSink;
import com.mugsun.boot.log.spi.OperLogEntry;
import com.mugsun.boot.log.spi.OperLogSink;
import com.mugsun.boot.log.spi.UsualLogEntry;
import com.mugsun.boot.log.spi.UsualLogSink;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.TypedInnerEndpoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * 日志服务内部接收端点：承接其余业务服务投递的六类日志写入与定时任务服务的过期日志清理请求，
 * 全部复用单体版同一份本地落库与哈希链签名实现。
 */
@Configuration
public class LogIngestEndpoints {

	/** 日志清理请求参数 */
	public record CleanRequest(int apiErrorRetentionDays, int operRetentionDays) {
	}

	@Bean
	public InnerEndpoint operLogIngestEndpoint(OperLogSink sink, ObjectMapper objectMapper) {
		return TypedInnerEndpoint.of(InnerPaths.LOG_OPER, OperLogEntry.class, objectMapper, entry -> {
			sink.saveAsync(entry);
			return Map.of("accepted", true);
		});
	}

	@Bean
	public InnerEndpoint apiLogIngestEndpoint(ApiLogSink sink, ObjectMapper objectMapper) {
		return TypedInnerEndpoint.of(InnerPaths.LOG_API, ApiLogEntry.class, objectMapper, entry -> {
			sink.saveAsync(entry);
			return Map.of("accepted", true);
		});
	}

	@Bean
	public InnerEndpoint errorLogIngestEndpoint(ErrorLogSink sink, ObjectMapper objectMapper) {
		return TypedInnerEndpoint.of(InnerPaths.LOG_ERROR, ErrorLogEntry.class, objectMapper, entry -> {
			sink.saveAsync(entry);
			return Map.of("accepted", true);
		});
	}

	@Bean
	public InnerEndpoint loginLogIngestEndpoint(LoginLogSink sink, ObjectMapper objectMapper) {
		return TypedInnerEndpoint.of(InnerPaths.LOG_LOGIN, LoginLogEntry.class, objectMapper, entry -> {
			sink.record(entry);
			return Map.of("accepted", true);
		});
	}

	@Bean
	public InnerEndpoint usualLogIngestEndpoint(UsualLogSink sink, ObjectMapper objectMapper) {
		return TypedInnerEndpoint.of(InnerPaths.LOG_USUAL, UsualLogEntry.class, objectMapper, entry -> {
			sink.record(entry);
			return Map.of("accepted", true);
		});
	}

	@Bean
	public InnerEndpoint dataAuditIngestEndpoint(DataAuditSink sink, ObjectMapper objectMapper) {
		return TypedInnerEndpoint.of(InnerPaths.LOG_AUDIT, DataAuditEntry.class, objectMapper, entry -> {
			sink.record(entry);
			return Map.of("accepted", true);
		});
	}

	@Bean
	public InnerEndpoint logCleanEndpoint(LogCleanPort cleanPort, ObjectMapper objectMapper) {
		return TypedInnerEndpoint.of(InnerPaths.LOG_CLEAN, CleanRequest.class, objectMapper,
			req -> cleanPort.cleanExpired(req.apiErrorRetentionDays(), req.operRetentionDays()));
	}
}
