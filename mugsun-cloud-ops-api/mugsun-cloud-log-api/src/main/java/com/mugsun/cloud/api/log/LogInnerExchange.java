package com.mugsun.cloud.api.log;

import com.mugsun.boot.log.spi.ApiLogEntry;
import com.mugsun.boot.log.spi.DataAuditEntry;
import com.mugsun.boot.log.spi.ErrorLogEntry;
import com.mugsun.boot.log.spi.LoginLogEntry;
import com.mugsun.boot.log.spi.OperLogEntry;
import com.mugsun.boot.log.spi.UsualLogEntry;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.InnerExchange;
import com.mugsun.cloud.rpc.InnerMethod;
import com.mugsun.cloud.rpc.InnerParam;

import java.util.Map;

/**
 * 日志服务声明式内部调用契约：承接各业务服务的六类日志写入与定时任务服务的过期日志清理。
 */
@InnerExchange(service = "mugsun-log", serviceProperty = LogApiAutoConfiguration.SERVICE_ID_KEY)
public interface LogInnerExchange {

	/** 写入一条操作审计日志 */
	@InnerMethod(InnerPaths.LOG_OPER)
	void recordOper(OperLogEntry entry);

	/** 写入一条接口访问日志 */
	@InnerMethod(InnerPaths.LOG_API)
	void recordApi(ApiLogEntry entry);

	/** 写入一条异常错误日志 */
	@InnerMethod(InnerPaths.LOG_ERROR)
	void recordError(ErrorLogEntry entry);

	/** 写入一条登录日志 */
	@InnerMethod(InnerPaths.LOG_LOGIN)
	void recordLogin(LoginLogEntry entry);

	/** 写入一条通用业务日志 */
	@InnerMethod(InnerPaths.LOG_USUAL)
	void recordUsual(UsualLogEntry entry);

	/** 写入一条数据变更审计日志 */
	@InnerMethod(InnerPaths.LOG_AUDIT)
	void recordAudit(DataAuditEntry entry);

	/** 按保留天数清理过期的访问、错误与操作日志，返回各表删除条数 */
	@InnerMethod(value = InnerPaths.LOG_CLEAN, slow = true)
	Map<String, Integer> cleanExpired(@InnerParam("apiErrorRetentionDays") int apiErrorRetentionDays,
									  @InnerParam("operRetentionDays") int operRetentionDays);
}
