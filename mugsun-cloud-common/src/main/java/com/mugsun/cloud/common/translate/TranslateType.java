package com.mugsun.cloud.common.translate;

/**
 * 声明式字段回显的翻译维度。
 */
public enum TranslateType {
	/** 用户编号 → 展示名（昵称优先，否则用户名） */
	USER,
	/** 部门编号 → 部门名称 */
	DEPT,
	/** 字典项编码 → 字典展示标签 */
	DICT
}
