package com.mugsun.cloud.api.log;

import com.mugsun.boot.log.spi.LogCleanPort;
import com.mugsun.cloud.common.inner.InnerTenantScope;

import java.util.Map;

/**
 * 过期日志清理远程端口：定时任务服务调用此实现，把清理任务同步委托给日志服务在自身库内执行并回写截断锚点。
 */
public class RemoteLogCleanPort implements LogCleanPort {

	private final LogInnerExchange exchange;

	public RemoteLogCleanPort(LogInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public Map<String, Integer> cleanExpired(int apiErrorRetentionDays, int operRetentionDays) {
		Map<String, Integer> result = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.cleanExpired(apiErrorRetentionDays, operRetentionDays));
		return result == null ? Map.of() : result;
	}
}
