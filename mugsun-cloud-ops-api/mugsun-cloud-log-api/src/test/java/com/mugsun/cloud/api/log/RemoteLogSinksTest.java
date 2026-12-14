package com.mugsun.cloud.api.log;

import com.mugsun.boot.log.spi.ApiLogEntry;
import com.mugsun.boot.log.spi.DataAuditEntry;
import com.mugsun.boot.log.spi.ErrorLogEntry;
import com.mugsun.boot.log.spi.LoginLogEntry;
import com.mugsun.boot.log.spi.OperLogEntry;
import com.mugsun.boot.log.spi.UsualLogEntry;
import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RemoteLogSinksTest {

	@Test
	void dispatchesAllSixSinksAndPreservesTenant() {
		LogInnerExchange exchange = mock(LogInnerExchange.class);
		LogDispatchExecutor executor = new LogDispatchExecutor(8, Runnable::run);
		AtomicReference<String> seenTenant = new AtomicReference<>();
		doAnswer(inv -> {
			seenTenant.set(InnerTenantScope.currentTenant());
			return null;
		}).when(exchange).recordOper(any());

		OperLogEntry oper = new OperLogEntry("新建用户", "m", "POST", "/system/user", "{}", "admin", "127.0.0.1", 1, null, 12L);
		InnerTenantScope.execute("100001", () -> {
			new RemoteOperLogSink(exchange, executor).saveAsync(oper);
			return null;
		});
		verify(exchange).recordOper(oper);
		assertThat(seenTenant.get()).isEqualTo("100001");

		ApiLogEntry api = new ApiLogEntry("t1", "ok", "m", "GET", "/ping", null, "u", "127.0.0.1", "ua", 200, 3L, 0, null);
		new RemoteApiLogSink(exchange, executor).saveAsync(api);
		verify(exchange).recordApi(api);

		ErrorLogEntry err = new ErrorLogEntry("t2", "/x", "POST", "NPE", "boom", "C", "C.java", "m", 10, "st", 500, "u");
		new RemoteErrorLogSink(exchange, executor).saveAsync(err);
		verify(exchange).recordError(err);

		AtomicReference<String> loginTenant = new AtomicReference<>();
		doAnswer(inv -> {
			loginTenant.set(InnerTenantScope.currentTenant());
			return null;
		}).when(exchange).recordLogin(any());
		LoginLogEntry login = new LoginLogEntry("alice", "127.0.0.1", "ua", "Chrome", "macOS", "local", "web",
			"200002", 1, "登录成功", "password", LocalDateTime.now());
		new RemoteLoginLogSink(exchange, executor).record(login);
		verify(exchange).recordLogin(login);
		assertThat(loginTenant.get()).isEqualTo("200002");

		UsualLogEntry usual = new UsualLogEntry("300003", "info", "id", "msg", "/u", "POST", "127.0.0.1", "ua");
		new RemoteUsualLogSink(exchange, executor).record(usual);
		verify(exchange).recordUsual(usual);

		DataAuditEntry audit = new DataAuditEntry("sys_user", "1", "{}", "{}", "changed", "admin", "UPDATE", "PUT", "/user", "127.0.0.1");
		new RemoteDataAuditSink(exchange, executor).record(audit);
		verify(exchange).recordAudit(audit);
	}

	@Test
	void fallsBackToDefaultTenantWhenAnonymousAndSwallowsRemoteErrors() {
		LogInnerExchange exchange = mock(LogInnerExchange.class);
		LogDispatchExecutor executor = new LogDispatchExecutor(4, Runnable::run);
		AtomicReference<String> captured = new AtomicReference<>();
		doAnswer(inv -> {
			captured.set(InnerTenantScope.currentTenant());
			throw new InnerCallException(InnerCallException.Kind.NO_INSTANCE, "log offline");
		}).when(exchange).recordError(any());

		ErrorLogEntry err = new ErrorLogEntry("t", "/e", "GET", "E", "m", "C", "C.java", "m", 1, "s", 500, null);
		new RemoteErrorLogSink(exchange, executor).saveAsync(err);

		// 核-17：无上下文兜底默认租户，不再是 ALL(-1)
		assertThat(captured.get()).isEqualTo("000000");
		assertThat(executor.failedCount()).isEqualTo(1);
	}

	@Test
	void spillsToCallerThreadWhenInFlightFullInsteadOfDropping() throws Exception {
		LogInnerExchange exchange = mock(LogInnerExchange.class);
		CountDownLatch entered = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		java.util.concurrent.atomic.AtomicBoolean first = new java.util.concurrent.atomic.AtomicBoolean(true);
		java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
		doAnswer(inv -> {
			calls.incrementAndGet();
			if (first.compareAndSet(true, false)) {
				entered.countDown();
				release.await(5, TimeUnit.SECONDS);
			}
			return null;
		}).when(exchange).recordOper(any());

		LogDispatchExecutor executor = new LogDispatchExecutor(1);
		try {
			RemoteOperLogSink sink = new RemoteOperLogSink(exchange, executor);
			OperLogEntry entry = new OperLogEntry("t", "m", "POST", "/a", null, "u", "ip", 1, null, 1L);
			sink.saveAsync(entry);
			assertThat(entered.await(3, TimeUnit.SECONDS)).isTrue();
			// 第 2 条在途已满：不再丢弃，由当前线程同步投递（架构第 5 项定案：满载补写、业务不失败）
			sink.saveAsync(entry);
			assertThat(calls.get()).isEqualTo(2);
			assertThat(executor.spilledCount()).isEqualTo(1);
			assertThat(executor.droppedCount()).isEqualTo(0);
			assertThat(executor.failedCount()).isEqualTo(0);
		} finally {
			release.countDown();
			executor.destroy();
		}
		// 恢复后第 1 条只投递一次，不重复
		assertThat(calls.get()).isEqualTo(2);
	}

	@Test
	void busyFailureIsRetriedOnceAndDelivered() {
		LogInnerExchange exchange = mock(LogInnerExchange.class);
		LogDispatchExecutor executor = new LogDispatchExecutor(4, Runnable::run);
		java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
		doAnswer(inv -> {
			if (calls.incrementAndGet() == 1) {
				throw new InnerCallException(InnerCallException.Kind.BUSY, "log busy");
			}
			return null;
		}).when(exchange).recordOper(any());

		OperLogEntry entry = new OperLogEntry("t", "m", "POST", "/a", null, "u", "ip", 1, null, 1L);
		new RemoteOperLogSink(exchange, executor).saveAsync(entry);

		// 对方明确回正忙（这次肯定没执行）：补投一次且成功，不计失败、不丢
		assertThat(calls.get()).isEqualTo(2);
		assertThat(executor.failedCount()).isEqualTo(0);
		assertThat(executor.droppedCount()).isEqualTo(0);
	}

	@Test
	void ambiguousFailureIsNotRetried() {
		LogInnerExchange exchange = mock(LogInnerExchange.class);
		LogDispatchExecutor executor = new LogDispatchExecutor(4, Runnable::run);
		java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
		doAnswer(inv -> {
			calls.incrementAndGet();
			throw new InnerCallException(InnerCallException.Kind.FAILED, "timeout");
		}).when(exchange).recordOper(any());

		OperLogEntry entry = new OperLogEntry("t", "m", "POST", "/a", null, "u", "ip", 1, null, 1L);
		// 业务调用方不失败：异常被派发器吞下只计数
		new RemoteOperLogSink(exchange, executor).saveAsync(entry);

		// 结果不确定（可能已落库）：不重投防重复，计失败+丢弃各一条
		assertThat(calls.get()).isEqualTo(1);
		assertThat(executor.failedCount()).isEqualTo(1);
		assertThat(executor.droppedCount()).isEqualTo(1);
	}

	@Test
	void cleanPortRunsUnderAllTenantScope() {
		LogInnerExchange exchange = mock(LogInnerExchange.class);
		AtomicReference<String> seenTenant = new AtomicReference<>();
		when(exchange.cleanExpired(30, 180)).thenAnswer(inv -> {
			seenTenant.set(InnerTenantScope.currentTenant());
			return Map.of("apiLog", 3, "errorLog", 1, "operLog", 2);
		});

		Map<String, Integer> result = new RemoteLogCleanPort(exchange).cleanExpired(30, 180);

		assertThat(seenTenant.get()).isEqualTo(InnerTenantScope.ALL);
		assertThat(result).containsEntry("apiLog", 3).containsEntry("errorLog", 1).containsEntry("operLog", 2);
	}

	@Test
	void ignoresNullEntries() {
		LogInnerExchange exchange = mock(LogInnerExchange.class);
		LogDispatchExecutor executor = new LogDispatchExecutor(4, Runnable::run);
		new RemoteOperLogSink(exchange, executor).saveAsync(null);
		new RemoteApiLogSink(exchange, executor).saveAsync(null);
		new RemoteErrorLogSink(exchange, executor).saveAsync(null);
		new RemoteLoginLogSink(exchange, executor).record(null);
		new RemoteUsualLogSink(exchange, executor).record(null);
		new RemoteDataAuditSink(exchange, executor).record(null);
		verifyNoInteractions(exchange);
	}
}
