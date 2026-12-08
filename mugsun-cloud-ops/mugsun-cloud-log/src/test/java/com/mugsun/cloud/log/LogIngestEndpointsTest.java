package com.mugsun.cloud.log;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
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
import com.mugsun.cloud.common.inner.InnerCall;
import com.mugsun.cloud.common.inner.InnerPaths;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LogIngestEndpointsTest {

	private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
	private final LogIngestEndpoints config = new LogIngestEndpoints();

	@Test
	void delegatesAllSevenEndpointsToLocalPorts() {
		OperLogSink operSink = mock(OperLogSink.class);
		OperLogEntry oper = new OperLogEntry("t", "m", "POST", "/u", "{}", "admin", "127.0.0.1", 1, null, 5L);
		var operEp = config.operLogIngestEndpoint(operSink, mapper);
		assertThat(operEp.path()).isEqualTo(InnerPaths.LOG_OPER);
		operEp.handle(call(oper));
		verify(operSink).saveAsync(oper);

		ApiLogSink apiSink = mock(ApiLogSink.class);
		ApiLogEntry api = new ApiLogEntry("tr", "t", "m", "GET", "/p", null, "u", "127.0.0.1", "ua", 200, 3L, 0, null);
		var apiEp = config.apiLogIngestEndpoint(apiSink, mapper);
		assertThat(apiEp.path()).isEqualTo(InnerPaths.LOG_API);
		apiEp.handle(call(api));
		verify(apiSink).saveAsync(api);

		ErrorLogSink errorSink = mock(ErrorLogSink.class);
		ErrorLogEntry err = new ErrorLogEntry("tr", "/e", "GET", "NPE", "m", "C", "C.java", "m", 1, "s", 500, "u");
		var errEp = config.errorLogIngestEndpoint(errorSink, mapper);
		assertThat(errEp.path()).isEqualTo(InnerPaths.LOG_ERROR);
		errEp.handle(call(err));
		verify(errorSink).saveAsync(err);

		LoginLogSink loginSink = mock(LoginLogSink.class);
		LoginLogEntry login = new LoginLogEntry("alice", "127.0.0.1", "ua", "Chrome", "macOS", "local", "web",
			"000000", 1, "ok", "password", LocalDateTime.of(2026, 12, 8, 12, 0));
		var loginEp = config.loginLogIngestEndpoint(loginSink, mapper);
		assertThat(loginEp.path()).isEqualTo(InnerPaths.LOG_LOGIN);
		loginEp.handle(call(login));
		verify(loginSink).record(login);

		UsualLogSink usualSink = mock(UsualLogSink.class);
		UsualLogEntry usual = new UsualLogEntry("000000", "info", "id", "msg", "/u", "POST", "127.0.0.1", "ua");
		var usualEp = config.usualLogIngestEndpoint(usualSink, mapper);
		assertThat(usualEp.path()).isEqualTo(InnerPaths.LOG_USUAL);
		usualEp.handle(call(usual));
		verify(usualSink).record(usual);

		DataAuditSink auditSink = mock(DataAuditSink.class);
		DataAuditEntry audit = new DataAuditEntry("sys_user", "1", "{}", "{}", "diff", "admin", "UPDATE", "PUT", "/u", "127.0.0.1");
		var auditEp = config.dataAuditIngestEndpoint(auditSink, mapper);
		assertThat(auditEp.path()).isEqualTo(InnerPaths.LOG_AUDIT);
		auditEp.handle(call(audit));
		verify(auditSink).record(audit);

		LogCleanPort cleanPort = mock(LogCleanPort.class);
		when(cleanPort.cleanExpired(30, 180)).thenReturn(Map.of("apiLog", 2, "errorLog", 0, "operLog", 4));
		var cleanEp = config.logCleanEndpoint(cleanPort, mapper);
		assertThat(cleanEp.path()).isEqualTo(InnerPaths.LOG_CLEAN);
		Object result = cleanEp.handle(call(Map.of("apiErrorRetentionDays", 30, "operRetentionDays", 180)));
		assertThat(result).isEqualTo(Map.of("apiLog", 2, "errorLog", 0, "operLog", 4));
	}

	private InnerCall call(Object body) {
		return new InnerCall("mugsun-system", "000000", mapper.valueToTree(body));
	}
}
