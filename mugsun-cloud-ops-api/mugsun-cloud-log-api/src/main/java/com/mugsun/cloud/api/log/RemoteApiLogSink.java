package com.mugsun.cloud.api.log;

import com.mugsun.boot.log.spi.ApiLogEntry;
import com.mugsun.boot.log.spi.ApiLogSink;

/**
 * 接口访问日志远程投递实现：把各服务的 HTTP 访问日志异步转发到日志服务落库。
 */
public class RemoteApiLogSink implements ApiLogSink {

	private final LogInnerExchange exchange;
	private final LogDispatchExecutor executor;

	public RemoteApiLogSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		this.exchange = exchange;
		this.executor = executor;
	}

	@Override
	public void saveAsync(ApiLogEntry entry) {
		if (entry == null) {
			return;
		}
		executor.dispatch("api", null, () -> exchange.recordApi(entry));
	}
}
