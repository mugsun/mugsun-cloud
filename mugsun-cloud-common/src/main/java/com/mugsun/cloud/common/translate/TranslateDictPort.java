package com.mugsun.cloud.common.translate;

import java.util.Map;

/**
 * 字典标签查询扩展点：按字典编码返回「字典键 → 展示标签」映射，供 {@link BatchTranslator} 批量回显。
 */
@FunctionalInterface
public interface TranslateDictPort {

	/** 按字典编码返回键值映射；不存在或不可用时返回空 Map */
	Map<String, String> labelsByCode(String dictCode);
}
