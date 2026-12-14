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

	/** 角色加租户请求体 */
	public record RoleTenantRequest(String roleCode, String tenantId) {
	}

	/** 部门加租户请求体 */
	public record DeptTenantRequest(Long deptId, String tenantId) {
	}

	/** 岗位加租户请求体 */
	public record PostTenantRequest(Long postId, String tenantId) {
	}

	/** 用户加租户请求体 */
	public record UserTenantRequest(Long userId, String tenantId) {
	}

	/** 布尔标记响应体 */
	public record FlagResponse(boolean value) {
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

	@Bean
	public InnerEndpoint orgUsersByRoleEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_USERS_BY_ROLE, RoleTenantRequest.class, mapper,
			req -> port.findUserIdsByRole(req.roleCode(), req.tenantId()));
	}

	@Bean
	public InnerEndpoint orgUsersByDeptEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_USERS_BY_DEPT, DeptTenantRequest.class, mapper,
			req -> port.findUserIdsByDept(req.deptId(), req.tenantId()));
	}

	@Bean
	public InnerEndpoint orgUsersByPostEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_USERS_BY_POST, PostTenantRequest.class, mapper,
			req -> port.findUserIdsByPost(req.postId(), req.tenantId()));
	}

	@Bean
	public InnerEndpoint orgDeptLeadersEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_DEPT_LEADERS, UserIdRequest.class, mapper,
			req -> port.findDeptLeaderIdsByUser(req.userId()));
	}

	@Bean
	public InnerEndpoint orgUserInTenantEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_USER_IN_TENANT, UserTenantRequest.class, mapper,
			req -> new FlagResponse(port.existsUserInTenant(req.userId(), req.tenantId())));
	}

	@Bean
	public InnerEndpoint orgUsersByTenantEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_USERS_BY_TENANT, TenantIdRequest.class, mapper,
			req -> port.findUserIdsByTenant(req.tenantId()));
	}

	@Bean
	public InnerEndpoint orgUsernamesByIdsEndpoint(OrgDirectoryPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_ORG_USERNAMES_BY_IDS, UserIdsRequest.class, mapper,
			req -> port.findUsernamesByIds(req.userIds()));
	}
}
