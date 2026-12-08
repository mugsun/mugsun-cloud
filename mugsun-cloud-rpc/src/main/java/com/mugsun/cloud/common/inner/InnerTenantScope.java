package com.mugsun.cloud.common.inner;

import java.util.ServiceLoader;
import java.util.function.Supplier;

/**
 * 内部调用的租户上下文桥接点：让 {@code mugsun-cloud-rpc} 无需依赖业务公共层的租户实现，
 * 运行时通过 {@link ServiceLoader} 自动接入业务租户上下文，未接入时退回本类自带的线程局部租户上下文。
 */
public final class InnerTenantScope {

	/** 表示「平台管理员看全部租户，不按租户过滤」的约定值 */
	public static final String ALL = "-1";

	/** 业务侧通过 {@code META-INF/services} 注册的租户上下文提供者 */
	public interface Provider {

		/** 解析当前生效租户；无租户上下文时抛出异常 */
		String currentTenant();

		/** 在指定租户上下文内执行回调，退出时恢复先前状态 */
		<T> T execute(String tenant, Supplier<T> action);
	}

	private static final ThreadLocal<String> FALLBACK = new ThreadLocal<>();

	private static final Provider DEFAULT_PROVIDER = discover();

	private static volatile Provider overrideProvider;

	private InnerTenantScope() {
	}

	private static Provider discover() {
		return ServiceLoader.load(Provider.class, InnerTenantScope.class.getClassLoader())
			.findFirst()
			.orElse(null);
	}

	/** 显式覆盖租户上下文提供者（测试或自定义容器用），传 null 恢复自动发现 */
	public static void setProvider(Provider provider) {
		overrideProvider = provider;
	}

	/** 读取当前生效的租户编号 */
	public static String currentTenant() {
		Provider p = activeProvider();
		if (p != null) {
			return p.currentTenant();
		}
		String tenant = FALLBACK.get();
		if (tenant == null || tenant.isBlank()) {
			throw new IllegalStateException("当前没有租户上下文");
		}
		return tenant;
	}

	/** 在指定租户上下文内执行回调 */
	public static <T> T execute(String tenant, Supplier<T> action) {
		Provider p = activeProvider();
		if (p != null) {
			return p.execute(tenant, action);
		}
		String previous = FALLBACK.get();
		if (tenant == null || tenant.isBlank()) {
			FALLBACK.remove();
		} else {
			FALLBACK.set(tenant);
		}
		try {
			return action.get();
		} finally {
			if (previous == null) {
				FALLBACK.remove();
			} else {
				FALLBACK.set(previous);
			}
		}
	}

	private static Provider activeProvider() {
		Provider p = overrideProvider;
		return p != null ? p : DEFAULT_PROVIDER;
	}
}
