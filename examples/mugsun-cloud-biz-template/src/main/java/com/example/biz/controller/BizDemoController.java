package com.example.biz.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.mugsun.boot.tenant.TenantContext;
import com.mugsun.cloud.api.system.SystemApi;
import com.mugsun.cloud.api.system.SystemApiClient;
import com.mugsun.core.tool.api.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 业务微服务示例控制器：演示权限校验、租户读取以及经 {@link SystemApiClient} 跨服务查询用户与字典（带降级）。
 */
@RestController
@RequestMapping("/biz/demo")
public class BizDemoController {

	private final SystemApiClient systemApiClient;

	public BizDemoController(SystemApiClient systemApiClient) {
		this.systemApiClient = systemApiClient;
	}

	@GetMapping("/profile")
	@SaCheckPermission("biz:demo:view")
	public R<Map<String, Object>> profile(@RequestParam(defaultValue = "user_sex") String dictCode) {
		Long userId = StpUtil.getLoginIdAsLong();
		SystemApi.UserSummary user = systemApiClient.findUserOrNull(userId);
		List<SystemApi.DictItem> dict = systemApiClient.listDictItemsOrEmpty(dictCode);

		Map<String, Object> result = new LinkedHashMap<>();
		result.put("tenantId", TenantContext.current());
		result.put("user", user);
		result.put("dict", dict);
		return R.data(result);
	}
}
