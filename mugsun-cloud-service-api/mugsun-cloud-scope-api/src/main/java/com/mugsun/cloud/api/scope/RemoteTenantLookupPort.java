package com.mugsun.cloud.api.scope;

import com.mugsun.boot.tenant.spi.TenantLookupPort;
import com.mugsun.boot.tenant.spi.TenantSnapshot;
import com.mugsun.cloud.common.inner.InnerTenantScope;

import java.util.Map;
import java.util.Set;

/**
 * 租户与套餐元数据远程查询实现：经内部接口向 system 服务查询租户快照、套餐路由集合、账号配额与租户名称映射。
 */
public class RemoteTenantLookupPort implements TenantLookupPort {

	private final ScopeInnerExchange exchange;

	public RemoteTenantLookupPort(ScopeInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public TenantSnapshot findByCode(String tenantCode) {
		if (tenantCode == null || tenantCode.isBlank()) {
			return null;
		}
		return InnerTenantScope.execute(InnerTenantScope.ALL, () -> exchange.findTenantByCode(tenantCode));
	}

	@Override
	public boolean activeTenantExists(String tenantCode) {
		if (tenantCode == null || tenantCode.isBlank()) {
			return false;
		}
		ScopeInnerExchange.FlagResult result = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.activeTenantExists(tenantCode));
		return result != null && result.value();
	}

	@Override
	public Set<String> findPackageMenuKeys(Long packageId) {
		if (packageId == null) {
			return Set.of();
		}
		Set<String> keys = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.findPackageMenuKeys(packageId));
		return keys == null ? Set.of() : keys;
	}

	@Override
	public long countUsers(String tenantCode) {
		if (tenantCode == null || tenantCode.isBlank()) {
			return 0L;
		}
		ScopeInnerExchange.CountResult result = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.countTenantUsers(tenantCode));
		return result == null ? 0L : result.count();
	}

	@Override
	public Map<String, String> listTenantNames() {
		Map<String, String> names = InnerTenantScope.execute(InnerTenantScope.ALL, exchange::listTenantNames);
		return names == null ? Map.of() : names;
	}
}
