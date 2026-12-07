package com.mugsun.cloud.api.system;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * system 内部接口两端约好的字段名和数据结构：用户非敏感摘要与字典项。
 */
public final class SystemApi {

	public static final String USER_ID = "userId";
	public static final String ID = "id";
	public static final String USERNAME = "username";
	public static final String NICKNAME = "nickname";
	public static final String DEPT_ID = "deptId";
	public static final String STATUS = "status";

	public static final String DICT_CODE = "code";
	public static final String DICT_KEY = "dictKey";
	public static final String DICT_VALUE = "dictValue";
	public static final String SORT = "sort";

	private SystemApi() {
	}

	/** 用户非敏感摘要：不包含密码、手机号、身份证号等敏感列 */
	public record UserSummary(Long id, String username, String nickname, Long deptId, Integer status) {
	}

	/** 字典项只读视图 */
	public record DictItem(String code, String dictKey, String dictValue, Integer sort) {
	}

	/** 从内部接口响应解析用户摘要；节点为 null 或缺失 id 时返回 null */
	public static UserSummary readUser(JsonNode node) {
		if (node == null || node.isNull() || !node.hasNonNull(ID)) {
			return null;
		}
		return new UserSummary(
			node.get(ID).asLong(),
			textOrNull(node, USERNAME),
			textOrNull(node, NICKNAME),
			node.hasNonNull(DEPT_ID) ? node.get(DEPT_ID).asLong() : null,
			node.hasNonNull(STATUS) ? node.get(STATUS).asInt() : null);
	}

	/** 从内部接口响应解析单个字典项 */
	public static DictItem readDictItem(JsonNode node) {
		if (node == null || node.isNull()) {
			return null;
		}
		return new DictItem(
			textOrNull(node, DICT_CODE),
			textOrNull(node, DICT_KEY),
			textOrNull(node, DICT_VALUE),
			node.hasNonNull(SORT) ? node.get(SORT).asInt() : null);
	}

	private static String textOrNull(JsonNode node, String field) {
		JsonNode value = node.get(field);
		return value == null || value.isNull() ? null : value.asText();
	}
}
