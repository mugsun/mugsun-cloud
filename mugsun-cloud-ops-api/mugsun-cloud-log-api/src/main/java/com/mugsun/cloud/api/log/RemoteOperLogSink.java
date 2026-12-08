package com.mugsun.cloud.api.log;

import com.mugsun.boot.log.spi.OperLogEntry;
import com.mugsun.boot.log.spi.OperLogSink;

/**
 * 操作审计日志远程投递实现：把业务服务采集的操作日志异步转发到日志服务统一串行落链。
 */
public class RemoteOperLogSink implements OperLogSink {

	private final LogInnerExchange exchange;
	private final LogDispatchExecutor executor;

	public RemoteOperLogSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		this.exchange = exchange;
		this.executor = executor;
	}

	@Override
	public void saveAsync(OperLogEntry entry) {
		if (entry == null) {
			return;
		}
		executor.dispatch("oper", null, () -> exchange.recordOper(entry));
	}
}
