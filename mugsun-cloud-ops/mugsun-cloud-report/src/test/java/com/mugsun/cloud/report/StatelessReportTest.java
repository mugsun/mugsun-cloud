package com.mugsun.cloud.report;

import com.mugsun.boot.system.controller.SysReportController;
import com.mugsun.boot.system.entity.SysReport;
import com.mugsun.boot.system.mapper.SysReportMapper;
import com.mugsun.boot.system.spi.ReportDatasetMeta;
import com.mugsun.boot.system.spi.SystemAnalyticsPort;
import com.mugsun.core.tool.api.R;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证无状态报表控制器的多图整包汇总、CSV（含公式注入防护与 UTF-8 BOM）及 JSON 导出能力。
 */
class StatelessReportTest {

	@Test
	void summaryAndExportsWorkStatelesslyWithoutSessionOrDirectDb() {
		SysReportMapper mapper = mock(SysReportMapper.class);
		SystemAnalyticsPort analytics = mock(SystemAnalyticsPort.class);

		SysReport report = new SysReport();
		report.setId(1L);
		report.setReportName("用户概览");
		report.setReportKey("user_status");
		report.setCharts("[{\"dataset\":\"user_status\"},{\"dataset\":\"dept_user\"}]");

		when(mapper.selectOneById(1L)).thenReturn(report);
		when(analytics.listDatasets()).thenReturn(List.of(
			new ReportDatasetMeta("user_status", "用户状态分布", "org", "desc", List.of("name", "key", "value")),
			new ReportDatasetMeta("dept_user", "部门人员分布", "org", "desc", List.of("name", "key", "value"))
		));
		when(analytics.supportsDataset("user_status")).thenReturn(true);
		when(analytics.supportsDataset("dept_user")).thenReturn(true);
		when(analytics.queryDataset(eq("user_status"), any(), any())).thenReturn(List.of(
			Map.of("name", "启用", "key", "enabled", "value", 12L),
			Map.of("name", "=CMD", "key", "disabled", "value", 3L)
		));
		when(analytics.queryDataset(eq("dept_user"), any(), any())).thenReturn(List.of(
			Map.of("name", "研发部", "key", "10", "value", 15L)
		));

		SysReportController controller = new SysReportController(mapper, analytics);

		R<Map<String, Object>> summary = controller.summary(1L, null, null);
		assertThat(summary.getData()).containsKey("datasets");
		@SuppressWarnings("unchecked")
		Map<String, Map<String, Object>> ds = (Map<String, Map<String, Object>>) summary.getData().get("datasets");
		assertThat(ds.get("user_status").get("total")).isEqualTo(15L);
		assertThat(ds.get("user_status").get("max")).isEqualTo(12L);
		assertThat(ds.get("dept_user").get("total")).isEqualTo(15L);

		ResponseEntity<byte[]> csvResp = controller.export(1L, null, "csv", null, null);
		String csv = new String(csvResp.getBody(), StandardCharsets.UTF_8);
		assertThat(csv).startsWith("\uFEFFname,key,value");
		assertThat(csv).contains("启用,enabled,12");
		// 防 CSV 公式注入：=CMD 前置单引号
		assertThat(csv).contains("'=CMD,disabled,3");

		ResponseEntity<byte[]> jsonResp = controller.export(1L, null, "json", null, null);
		String json = new String(jsonResp.getBody(), StandardCharsets.UTF_8);
		assertThat(json).contains("\"name\":\"启用\"").contains("\"value\":12");
	}
}
