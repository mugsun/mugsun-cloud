package com.mugsun.cloud.system;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.system.spi.OrgDirectoryPort;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.TypedInnerEndpoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * system 服务组织目录内部端点：向非 system 微服务提供用户基础资料、展示名、选人选项、部门名与管理员列表查询。
 */
@Configuration
public class OrgDirectoryEndpoints {

	/** 单个用户编号请求体 */
	public record UserIdRequest(Long userId) {
	}

	/** 多个用户编号请求体 */
	public record UserIdsRequest(List<Long> userIds) {
	}

	/** 关键字查询请求体 */
	public record KeywordRequest(String keyword) {
	}

	/** 选人选项请求体 */
	public record UserOptionsRequest(String keyword, List<Long> ids) {
	}

	/** 多个部门编号请求体 */
	public record DeptIdsRequest(List<Long> deptIds) {
	}

	/** 租户编号请求体 */
	public record TenantIdRequest(String tenantId) {
	}

	@Bean
	public InnerEndpoint orgUserByIdEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_USER_BY_ID, UserIdRequest.class, mapper,
			req -> port.findUserById(req.userId()));
	}

	@Bean
	public InnerEndpoint orgUsersByIdsEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_USERS_BY_IDS, UserIdsRequest.class, mapper,
			req -> port.findUsersByIds(req.userIds()));
	}

	@Bean
	public InnerEndpoint orgDisplayNamesEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_DISPLAY_NAMES, UserIdsRequest.class, mapper,
			req -> port.findDisplayNamesByIds(req.userIds()));
	}

	@Bean
	public InnerEndpoint orgUserIdsByKeywordEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_USER_IDS_BY_KEYWORD, KeywordRequest.class, mapper,
			req -> port.findUserIdsByKeyword(req.keyword()));
	}

	@Bean
	public InnerEndpoint orgUserOptionsEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_USER_OPTIONS, UserOptionsRequest.class, mapper,
			req -> port.searchUserOptions(req.keyword(), req.ids()));
	}

	@Bean
	public InnerEndpoint orgDeptNamesEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_DEPT_NAMES, DeptIdsRequest.class, mapper,
			req -> port.findDeptNamesByIds(req.deptIds()));
	}

	@Bean
	public InnerEndpoint orgActiveAdminsEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_ACTIVE_ADMINS, TenantIdRequest.class, mapper,
			req -> port.findActiveAdminUserIds(req.tenantId()));
	}
}
