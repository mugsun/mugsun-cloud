package com.mugsun.cloud.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.mugsun.boot.system.entity.SysDict;
import com.mugsun.boot.system.service.DictService;
import com.mugsun.cloud.api.system.SystemApi;
import com.mugsun.cloud.common.inner.InnerCall;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 内部接口：按字典编码返回字典项列表，供其他业务微服务做编码翻译。
 */
@Component
public class DictItemsEndpoint implements InnerEndpoint {

	private final DictService dictService;

	public DictItemsEndpoint(DictService dictService) {
		this.dictService = dictService;
	}

	@Override
	public String path() {
		return InnerPaths.SYSTEM_DICT_ITEMS;
	}

	@Override
	public Object handle(InnerCall call) {
		JsonNode body = call.body();
		if (body == null || !body.hasNonNull(SystemApi.DICT_CODE)) {
			return List.of();
		}
		String code = body.get(SystemApi.DICT_CODE).asText("");
		if (code.isBlank()) {
			return List.of();
		}
		List<SysDict> items = dictService.listItems(code);
		List<Map<String, Object>> result = new ArrayList<>(items.size());
		for (SysDict item : items) {
			Map<String, Object> row = new LinkedHashMap<>();
			row.put(SystemApi.DICT_CODE, item.getCode());
			row.put(SystemApi.DICT_KEY, item.getDictKey());
			row.put(SystemApi.DICT_VALUE, item.getDictValue());
			row.put(SystemApi.SORT, item.getSort());
			result.add(row);
		}
		return result;
	}
}
