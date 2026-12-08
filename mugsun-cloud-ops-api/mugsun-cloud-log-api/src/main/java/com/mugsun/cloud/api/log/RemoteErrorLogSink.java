package com.mugsun.cloud.api.log;

import com.mugsun.boot.log.spi.ErrorLogEntry;
import com.mugsun.boot.log.spi.ErrorLogSink;

/**
 * 错误异常日志远程投递实现：把各服务捕获的异常日志异步转发到日志服务落库。
 */
public class RemoteErrorLogSink implements ErrorLogSink {

	private final LogInnerExchange exchange;
	private final LogDispatchExecutor executor;

	public RemoteErrorLogSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		this.exchange = exchange;
		this.executor = executor;
	}

	@Override
	public void saveAsync(ErrorLogEntry entry) {
		if (entry == null) {
			return;
		}
		executor.dispatch("error", null, () -> exchange.recordError(entry));
	}
}
