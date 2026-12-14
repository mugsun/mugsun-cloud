package com.mugsun.cloud.api.log;

import com.mugsun.cloud.common.inner.InnerCallException;
import com.mugsun.cloud.common.inner.InnerTenantScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.LongAdder;

/**
 * 远程日志异步投递执行器：使用有界并发信号量与虚拟线程把日志写入转发到日志服务，
 * 避免日志服务抖动反压业务线程；转发前自动捕获调用方租户上下文，匿名请求兜底按平台全租户发送。
 */
public class LogDispatchExecutor implements DisposableBean {

	private static final Logger log = LoggerFactory.getLogger(LogDispatchExecutor.class);

	/** 默认允许同时在途的远程日志投递请求数 */
	public static final int DEFAULT_MAX_IN_FLIGHT = 512;

	private final Executor executor;
	private final ExecutorService managedPool;
	private final Semaphore permits;
	private final LongAdder dropped = new LongAdder();
	private final LongAdder failed = new LongAdder();

	public LogDispatchExecutor(int maxInFlight) {
		this(maxInFlight, Executors.newVirtualThreadPerTaskExecutor(), true);
	}

	LogDispatchExecutor(int maxInFlight, Executor executor) {
		this(maxInFlight, executor, false);
	}

	private LogDispatchExecutor(int maxInFlight, Executor executor, boolean managed) {
		if (maxInFlight <= 0) {
			throw new IllegalArgumentException("maxInFlight must be > 0");
		}
		this.executor = Objects.requireNonNull(executor, "executor must not be null");
		this.managedPool = managed && executor instanceof ExecutorService es ? es : null;
		this.permits = new Semaphore(maxInFlight);
	}

	/** 捕获当前租户并异步投递；在途满载时直接丢弃并告警，不阻塞业务请求 */
	public void dispatch(String category, String explicitTenant, Runnable action) {
		Objects.requireNonNull(action, "action must not be null");
		if (!permits.tryAcquire()) {
			dropped.increment();
			log.warn("远程日志投递在途已满，丢弃 1 条 {} 日志（累计丢弃 {}）", category, dropped.sum());
			return;
		}
		String tenant = resolveTenant(explicitTenant);
		try {
			executor.execute(() -> {
				try {
					InnerTenantScope.execute(tenant, () -> {
						action.run();
						return null;
					});
				} catch (InnerCallException e) {
					failed.increment();
					log.warn("远程投递 {} 日志失败（{}）：{}", category, e.kind(), e.getMessage());
				} catch (RuntimeException e) {
					failed.increment();
					log.warn("远程投递 {} 日志异常：{}", category, e.getMessage());
				} finally {
					permits.release();
				}
			});
		} catch (RuntimeException e) {
			permits.release();
			dropped.increment();
			log.warn("提交 {} 日志投递任务失败：{}", category, e.getMessage());
		}
	}

	/** 解析本次投递携带的租户：优先当前线程租户，其次日志负载自带租户，匿名场景回落全局约定值 */
	static String resolveTenant(String explicitTenant) {
		try {
			String current = InnerTenantScope.currentTenant();
			if (current != null && !current.isBlank()) {
				return current;
			}
		} catch (RuntimeException ignored) {
			// 无租户上下文（匿名请求或后台线程）继续走兜底
		}
		if (explicitTenant != null && !explicitTenant.isBlank()) {
			return explicitTenant.strip();
		}
		// 审计核-17：无上下文不再兜底 ALL(-1)——「全部租户」是读取语义不是写入归属，
		// 无租户来源的系统日志落到默认租户（TenantConstants.DEFAULT_TENANT_ID），
		// 不会被当作 -1 写进不可见区、更不会串进别的租户的可见范围
		return "000000";
	}

	/** 累计因队列满载丢弃的日志条数 */
	public long droppedCount() {
		return dropped.sum();
	}

	/** 累计因远程调用失败丢弃的日志条数 */
	public long failedCount() {
		return failed.sum();
	}

	@Override
	public void destroy() {
		if (managedPool != null) {
			managedPool.shutdown();
		}
	}
}
