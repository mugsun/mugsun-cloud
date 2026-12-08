package com.mugsun.cloud.common.inner;

import com.mugsun.boot.tenant.TenantContext;

import java.util.function.Supplier;

/**
 * 将 {@link InnerTenantScope} 桥接到业务层 {@link TenantContext}，通过 {@code META-INF/services} 自动发现。
 */
public final class BootInnerTenantProvider implements InnerTenantScope.Provider {

	@Override
	public String currentTenant() {
		Object[] ids = TenantContext.resolveTenantIds();
		return ids == null ? TenantContext.ALL : String.valueOf(ids[0]);
	}

	@Override
	public <T> T execute(String tenant, Supplier<T> action) {
		return TenantContext.execute(tenant, action);
	}
}
