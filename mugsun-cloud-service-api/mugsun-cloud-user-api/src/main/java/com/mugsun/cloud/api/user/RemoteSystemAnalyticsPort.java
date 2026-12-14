package com.mugsun.cloud.api.user;

import com.mugsun.boot.system.spi.FormSchemaSnapshot;
import com.mugsun.boot.system.spi.OverviewCounts;
import com.mugsun.boot.system.spi.ReportDatasetMeta;
import com.mugsun.boot.system.spi.SystemAnalyticsPort;
import com.mugsun.cloud.common.inner.InnerTenantScope;

import java.util.List;
import java.util.Map;

/**
 * 系统域聚合统计与无状态报表数据集远程实现：供工作台、报表与审批流服务通过内部接口查询 system，实现零跨库 SQL。
 */
public class RemoteSystemAnalyticsPort implements SystemAnalyticsPort {

	private final UserInnerExchange exchange;

	public RemoteSystemAnalyticsPort(UserInnerExchange exchange) {
		this.exchange = exchange;
	}

	@Override
	public OverviewCounts overviewCounts(String tenantId) {
		OverviewCounts counts = InnerTenantScope.execute(InnerTenantScope.ALL, () -> exchange.overviewCounts(tenantId));
		return counts == null ? new OverviewCounts(0L, 0L, 0L) : counts;
	}

	@Override
	public List<ReportDatasetMeta> listDatasets() {
		List<ReportDatasetMeta> list = InnerTenantScope.execute(InnerTenantScope.ALL, exchange::listDatasets);
		return list == null ? List.of() : list;
	}

	@Override
	public boolean supportsDataset(String key) {
		if (key == null || key.isBlank()) {
			return false;
		}
		return listDatasets().stream().anyMatch(d -> d.key().equals(key));
	}

	@Override
	public List<Map<String, Object>> queryDataset(String key, String tenantId, Map<String, String> filters) {
		if (key == null || key.isBlank()) {
			return List.of();
		}
		List<Map<String, Object>> rows = InnerTenantScope.execute(InnerTenantScope.ALL,
			() -> exchange.queryDataset(key, tenantId, filters == null ? Map.of() : filters));
		return rows == null ? List.of() : rows;
	}

	@Override
	public FormSchemaSnapshot findActiveForm(String formKey, String tenantId) {
		if (formKey == null || formKey.isBlank()) {
			return null;
		}
		return InnerTenantScope.execute(InnerTenantScope.ALL, () -> exchange.findActiveForm(formKey, tenantId));
	}
}
