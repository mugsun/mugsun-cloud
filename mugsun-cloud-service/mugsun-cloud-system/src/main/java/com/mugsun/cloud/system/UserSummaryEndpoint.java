package com.mugsun.cloud.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.mugsun.boot.system.entity.SysUser;
import com.mugsun.boot.system.mapper.SysUserMapper;
import com.mugsun.cloud.api.system.SystemApi;
import com.mugsun.cloud.common.inner.InnerCall;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 内部接口：按编号返回当前租户下单个用户的非敏感摘要（不返回口令、手机号、身份证号）。
 */
@Component
public class UserSummaryEndpoint implements InnerEndpoint {

	private final SysUserMapper userMapper;

	public UserSummaryEndpoint(SysUserMapper userMapper) {
		this.userMapper = userMapper;
	}

	@Override
	public String path() {
		return InnerPaths.SYSTEM_USER_SUMMARY;
	}

	@Override
	public Object handle(InnerCall call) {
		JsonNode body = call.body();
		if (body == null || !body.hasNonNull(SystemApi.USER_ID) || !body.get(SystemApi.USER_ID).canConvertToLong()) {
			return null;
		}
		long userId = body.get(SystemApi.USER_ID).asLong();
		SysUser user = userMapper.selectOneById(userId);
		if (user == null) {
			return null;
		}
		Map<String, Object> summary = new LinkedHashMap<>();
		summary.put(SystemApi.ID, user.getId());
		summary.put(SystemApi.USERNAME, user.getUsername());
		summary.put(SystemApi.NICKNAME, user.getNickname());
		summary.put(SystemApi.DEPT_ID, user.getDeptId());
		summary.put(SystemApi.STATUS, user.getStatus());
		return summary;
	}
}
