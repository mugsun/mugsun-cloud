package com.mugsun.cloud.api.log;

import com.mugsun.boot.log.spi.DataAuditEntry;
import com.mugsun.boot.log.spi.DataAuditSink;

/**
 * 数据变更审计远程投递实现：把业务服务记录的字段前后对比异步转发到日志服务落库。
 */
public class RemoteDataAuditSink implements DataAuditSink {

	private final LogInnerExchange exchange;
	private final LogDispatchExecutor executor;

	public RemoteDataAuditSink(LogInnerExchange exchange, LogDispatchExecutor executor) {
		this.exchange = exchange;
		this.executor = executor;
	}

	@Override
	public void record(DataAuditEntry entry) {
		if (entry == null) {
			return;
		}
		executor.dispatch("audit", null, () -> exchange.recordAudit(entry));
	}
}
