package com.mugsun.cloud.api.log;

import com.mugsun.boot.log.spi.UsualLogEntry;
import com.mugsun.boot.log.spi.UsualLogSink;

/**
 * 通用业务日志远程投递实现：把各服务调用 {@code UsualLogService} 写入的日志异步转发到日志服务落库。
 */
public class RemoteUsualLogSink implements UsualLogSink {

	private final LogInnerExchange exchange;
	private final LogDispatchExecutor executor;

	public RemoteUsualLogSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		this.exchange = exchange;
		this.executor = executor;
	}

	@Override
	public void record(UsualLogEntry entry) {
		if (entry == null) {
			return;
		}
		executor.dispatch("usual", entry.tenantId(), () -> exchange.recordUsual(entry));
	}
}
