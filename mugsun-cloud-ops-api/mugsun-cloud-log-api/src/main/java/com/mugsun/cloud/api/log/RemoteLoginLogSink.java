package com.mugsun.cloud.api.log;

import com.mugsun.boot.log.spi.LoginLogEntry;
import com.mugsun.boot.log.spi.LoginLogSink;

/**
 * 登录日志远程投递实现：把登录服务记录的成败日志异步转发到日志服务落库。
 */
public class RemoteLoginLogSink implements LoginLogSink {

	private final LogInnerExchange exchange;
	private final LogDispatchExecutor executor;

	public RemoteLoginLogSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		this.exchange = exchange;
		this.executor = executor;
	}

	@Override
	public void record(LoginLogEntry entry) {
		if (entry == null) {
			return;
		}
		executor.dispatch("login", entry.tenantId(), () -> exchange.recordLogin(entry));
	}
}
