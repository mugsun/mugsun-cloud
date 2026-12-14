package com.mugsun.cloud.system;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.system.spi.SystemAnalyticsPort;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.TypedInnerEndpoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * system 服务统计分析、无状态报表数据集与表单定义内部端点，供工作台、报表与审批流服务零跨库 SQL 调用。
 */
@Configuration
public class SystemAnalyticsEndpoints {

	/** 空请求体 */
	public record EmptyRequest() {
	}

	/** 租户请求体 */
	public record TenantRequest(String tenantId) {
	}

	/** 报表数据集查询请求体 */
	public record DatasetQueryRequest(String key, String tenantId, Map<String, String> filters) {
	}

	/** 表单定义查询请求体 */
	public record FormQueryRequest(String formKey, String tenantId) {
	}

	@Bean
	public InnerEndpoint analyticsOverviewEndpoint(SystemAnalyticsPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ANALYTICS_OVERVIEW, TenantRequest.class, mapper,
			req -> port.overviewCounts(req.tenantId()));
	}

	@Bean
	public InnerEndpoint analyticsDatasetsEndpoint(SystemAnalyticsPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ANALYTICS_DATASETS, EmptyRequest.class, mapper,
			req -> port.listDatasets());
	}

	@Bean
	public InnerEndpoint analyticsQueryEndpoint(SystemAnalyticsPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ANALYTICS_QUERY, DatasetQueryRequest.class, mapper,
			req -> port.queryDataset(req.key(), req.tenantId(), req.filters()));
	}

	@Bean
	public InnerEndpoint analyticsFormEndpoint(SystemAnalyticsPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ANALYTICS_FORM, FormQueryRequest.class, mapper,
			req -> port.findActiveForm(req.formKey(), req.tenantId()));
	}
}
