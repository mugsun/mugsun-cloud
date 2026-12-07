package com.mugsun.cloud.api.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.mugsun.cloud.common.inner.InnerClient;
import com.mugsun.cloud.common.inner.InnerPaths;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 业务微服务向 system 服务查询用户摘要与字典项的远程客户端，提供抛错与显式降级两套方法。
 */
public class SystemApiClient {

	private final InnerClient client;
	private final String service;

	public SystemApiClient(InnerClient client, String service) {
		this.client = client;
		this.service = service;
	}

	/** 按编号查询当前租户下的用户非敏感摘要；不存在时返回 null，调用失败抛 InnerCallException */
	public SystemApi.UserSummary findUser(Long userId) {
		if (userId == null) {
			return null;
		}
		JsonNode response = client.call(service, InnerPaths.SYSTEM_USER_SUMMARY, Map.of(SystemApi.USER_ID, userId));
		return SystemApi.readUser(response);
	}

	/** 查询用户非敏感摘要，system 不可用或触发熔断时降级返回 null */
	public SystemApi.UserSummary findUserOrNull(Long userId) {
		if (userId == null) {
			return null;
		}
		JsonNode response = client.callOrDefault(service, InnerPaths.SYSTEM_USER_SUMMARY,
			Map.of(SystemApi.USER_ID, userId), NullNode::getInstance);
		return SystemApi.readUser(response);
	}

	/** 按字典编码查询字典项列表；编码为空返回空列表，调用失败抛 InnerCallException */
	public List<SystemApi.DictItem> listDictItems(String code) {
		if (code == null || code.isBlank()) {
			return List.of();
		}
		JsonNode response = client.call(service, InnerPaths.SYSTEM_DICT_ITEMS, Map.of(SystemApi.DICT_CODE, code));
		return readDictList(response);
	}

	/** 查询字典项列表，system 不可用或触发熔断时降级返回空列表 */
	public List<SystemApi.DictItem> listDictItemsOrEmpty(String code) {
		if (code == null || code.isBlank()) {
			return List.of();
		}
		JsonNode response = client.callOrDefault(service, InnerPaths.SYSTEM_DICT_ITEMS,
			Map.of(SystemApi.DICT_CODE, code), NullNode::getInstance);
		return readDictList(response);
	}

	private static List<SystemApi.DictItem> readDictList(JsonNode response) {
		if (response == null || !response.isArray()) {
			return List.of();
		}
		List<SystemApi.DictItem> result = new ArrayList<>(response.size());
		for (JsonNode item : response) {
			SystemApi.DictItem parsed = SystemApi.readDictItem(item);
			if (parsed != null) {
				result.add(parsed);
			}
		}
		return List.copyOf(result);
	}
}
