package com.mugsun.cloud.common.translate;

import com.mugsun.boot.system.spi.OrgDirectoryPort;
import com.mugsun.core.tool.api.R;
import com.mybatisflex.core.paginate.Page;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证声明式 @Translate 批量回显引擎的 0 N+1 聚合查询、字典翻译、兜底值与快路径跳过。
 */
class BatchTranslatorTest {

	static class OrderVO {
		@Translate(type = TranslateType.USER, target = "creatorName", fallback = "未知用户")
		private Long createUser;
		private String creatorName;

		@Translate(type = TranslateType.DEPT, target = "deptName")
		private Long deptId;
		private String deptName;

		@Translate(type = TranslateType.DICT, dictCode = "order_status", target = "statusLabel", fallback = "其他")
		private String status;
		private String statusLabel;

		OrderVO(Long createUser, Long deptId, String status) {
			this.createUser = createUser;
			this.deptId = deptId;
			this.status = status;
		}
	}

	static class PlainVO {
		private final String name;

		PlainVO(String name) {
			this.name = name;
		}
	}

	@SuppressWarnings("unchecked")
	private static <T> ObjectProvider<T> providerOf(T bean) {
		ObjectProvider<T> provider = mock(ObjectProvider.class);
		when(provider.getIfAvailable()).thenReturn(bean);
		return provider;
	}

	@Test
	void translatesFiftyRowPageInSingleBatchCallWithoutNPlusOne() {
		OrgDirectoryPort org = mock(OrgDirectoryPort.class);
		when(org.findDisplayNamesByIds(anyCollection())).thenReturn(Map.of(1L, "张三", 2L, "李四"));
		when(org.findDeptNamesByIds(anyCollection())).thenReturn(Map.of(10L, "研发部", 20L, "产品部"));
		TranslateDictPort dict = mock(TranslateDictPort.class);
		when(dict.labelsByCode("order_status")).thenReturn(Map.of("PAID", "已支付", "NEW", "待支付"));

		BatchTranslator translator = new BatchTranslator(providerOf(org), providerOf(dict));

		List<OrderVO> rows = new ArrayList<>();
		for (int i = 0; i < 50; i++) {
			rows.add(new OrderVO(i % 2 == 0 ? 1L : 2L, i % 2 == 0 ? 10L : 20L, i % 2 == 0 ? "PAID" : "NEW"));
		}
		rows.add(new OrderVO(999L, 888L, "UNKNOWN"));
		Page<OrderVO> page = new Page<>(rows, 1, 51, 51);

		translator.translate(R.data(page));

		// 关键断言：51 行数据仅发 1 次用户批量查、1 次部门批量查、1 次字典查（零 N+1）
		verify(org, times(1)).findDisplayNamesByIds(anyCollection());
		verify(org, times(1)).findDeptNamesByIds(anyCollection());
		verify(dict, times(1)).labelsByCode("order_status");

		assertThat(rows.get(0).creatorName).isEqualTo("张三");
		assertThat(rows.get(0).deptName).isEqualTo("研发部");
		assertThat(rows.get(0).statusLabel).isEqualTo("已支付");
		assertThat(rows.get(1).creatorName).isEqualTo("李四");
		assertThat(rows.get(1).deptName).isEqualTo("产品部");
		assertThat(rows.get(1).statusLabel).isEqualTo("待支付");
		// 未命中走 fallback
		assertThat(rows.get(50).creatorName).isEqualTo("未知用户");
		assertThat(rows.get(50).deptName).isNull();
		assertThat(rows.get(50).statusLabel).isEqualTo("其他");
	}

	@Test
	void unannotatedObjectsSkipRemoteCallsCompletely() {
		OrgDirectoryPort org = mock(OrgDirectoryPort.class);
		TranslateDictPort dict = mock(TranslateDictPort.class);
		BatchTranslator translator = new BatchTranslator(providerOf(org), providerOf(dict));

		translator.translate(R.data(List.of(new PlainVO("a"), new PlainVO("b"))));

		assertThat(translator.hasTranslateFields(PlainVO.class)).isFalse();
		assertThat(translator.hasTranslateFields(OrderVO.class)).isTrue();
		verifyNoInteractions(org, dict);
	}

	@Test
	void portFailureFailsOpenWithoutBreakingResponse() {
		OrgDirectoryPort org = mock(OrgDirectoryPort.class);
		when(org.findDisplayNamesByIds(anyCollection())).thenThrow(new RuntimeException("system offline"));
		BatchTranslator translator = new BatchTranslator(providerOf(org), providerOf(null));

		OrderVO vo = new OrderVO(1L, null, null);
		translator.translate(vo);

		assertThat(vo.creatorName).isEqualTo("未知用户");
	}
}
