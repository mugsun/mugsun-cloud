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
 *
 * <p>满载不丢弃（架构「接下来在 main 上」第 5 项定案：补写优先、业务不失败）：
 * 在途信号量占满时由调用线程同步投递同一条日志（业务线程多等一次日志服务往返），
 * 同步投递失败才计数丢弃。对方明确回「正忙」（{@link InnerCallException.Kind#BUSY}，
 * 表示这次没有执行）时允许补投一次——同步路径与异步路径各一次机会；其余失败种类
 * 结果不确定（可能已落库），不重投防重复。进程在条目投递完成前崩溃仍会丢失在途条目，
 * 这是内存队列的硬边界，如实保留。
 */
public class LogDispatchExecutor implements DisposableBean {

	private static final Logger log = LoggerFactory.getLogger(LogDispatchExecutor.class);

	/** 默认允许同时在途的远程日志投递请求数 */
	public static final int DEFAULT_MAX_IN_FLIGHT = 512;

	/** 对方回正忙时补投前的小等（毫秒）：对方只是同时在处理数到上限，等它放出一两个名额 */
	private static final long BUSY_RETRY_PAUSE_MS = 50L;

	private final Executor executor;
	private final ExecutorService managedPool;
	private final Semaphore permits;
	private final LongAdder dropped = new LongAdder();
	private final LongAdder failed = new LongAdder();
	private final LongAdder spilled = new LongAdder();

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

	/**
	 * 捕获当前租户并投递日志：在途没满时异步投递；满了由当前线程同步投递兜底（不阻塞成失败，
	 * 只是多等一次往返）；同步投递也失败才计数丢弃。业务调用方永远不因为日志投递失败而失败。
	 */
	public void dispatch(String category, String explicitTenant, Runnable action) {
		Objects.requireNonNull(action, "action must not be null");
		String tenant = resolveTenant(explicitTenant);
		if (permits.tryAcquire()) {
			try {
				executor.execute(() -> runGuarded(category, tenant, action, true));
				return;
			} catch (RuntimeException e) {
				permits.release();
				// 提交都没成功（执行器已关闭等）时落到下面的同步路径，不在这里丢
				log.warn("提交 {} 日志投递任务失败，改由当前线程同步投递：{}", category, e.getMessage());
			}
		}
		// 在途已满（或提交失败）：当前线程同步兜底，保证满载时条目不丢
		spilled.increment();
		long n = spilled.sum();
		if (n == 1 || n % 100 == 0) {
			log.warn("远程日志投递在途已满，改由调用线程同步投递（累计 {} 条，category={}）", n, category);
		}
		runGuarded(category, tenant, action, false);
	}

	/**
	 * 在给定租户作用域里执行投递。对方明确回正忙（这次肯定没执行）时补投一次；
	 * 其余失败结果不确定（可能已落库），不重投，计数告警。{@code releasePermit} 在异步路径传 true。
	 */
	private void runGuarded(String category, String tenant, Runnable action, boolean releasePermit) {
		try {
			doRun(category, tenant, action);
		} finally {
			if (releasePermit) {
				permits.release();
			}
		}
	}

	private void doRun(String category, String tenant, Runnable action) {
		try {
			InnerTenantScope.execute(tenant, () -> {
				action.run();
				return null;
			});
		} catch (InnerCallException e) {
			if (e.kind() == InnerCallException.Kind.BUSY && pauseBriefly()) {
				try {
					InnerTenantScope.execute(tenant, () -> {
						action.run();
						return null;
					});
					return;
				} catch (RuntimeException retryFailure) {
					failed.increment();
					dropped.increment();
					log.warn("远程投递 {} 日志补投仍失败（{}）：{}", category,
						retryFailure instanceof InnerCallException ice ? ice.kind() : "ERROR",
						retryFailure.getMessage());
					return;
				}
			}
			failed.increment();
			dropped.increment();
			log.warn("远程投递 {} 日志失败（{}）：{}", category, e.kind(), e.getMessage());
		} catch (RuntimeException e) {
			failed.increment();
			dropped.increment();
			log.warn("远程投递 {} 日志异常：{}", category, e.getMessage());
		}
	}

	private static boolean pauseBriefly() {
		try {
			Thread.sleep(BUSY_RETRY_PAUSE_MS);
			return true;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return false;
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

	/** 累计最终丢弃的日志条数：同步兜底也失败，或异步投递失败且不重投/补投仍失败时计入 */
	public long droppedCount() {
		return dropped.sum();
	}

	/** 累计因远程调用失败（补投后仍失败或结果不确定）丢弃的日志条数 */
	public long failedCount() {
		return failed.sum();
	}

	/** 累计在途满载时由调用线程同步投递兜底的条数 */
	public long spilledCount() {
		return spilled.sum();
	}

	@Override
	public void destroy() {
		if (managedPool != null) {
			managedPool.shutdown();
		}
	}
}
