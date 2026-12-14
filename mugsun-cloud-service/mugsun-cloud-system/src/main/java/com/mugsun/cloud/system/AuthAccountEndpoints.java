package com.mugsun.cloud.system;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.auth.spi.AuthAccountPort;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.TypedInnerEndpoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

/**
 * system 服务认证账号内部端点：专供 auth 服务按签名通道读写用户认证凭据、注册建号与开放接口用户摘要。
 */
@Configuration
public class AuthAccountEndpoints {

	/** 租户加用户名请求体 */
	public record TenantUsernameRequest(String tenantId, String username) {
	}

	/** 用户编号请求体 */
	public record UserIdRequest(Long userId) {
	}

	/** 手机号请求体 */
	public record PhoneRequest(String phone) {
	}

	/** 租户加手机号请求体 */
	public record TenantPhoneRequest(String tenantId, String phone) {
	}

	/** 用户编号集合请求体 */
	public record UserIdsRequest(List<Long> userIds) {
	}

	/** 自助注册请求体 */
	public record RegisterRequest(String tenantId, String username, String nickname,
								  String encodedPassword, String phone, String roleCode) {
	}

	/** 社交登录自动建号请求体 */
	public record CreateSocialRequest(String tenantId, String username, String nickname, String encodedPassword) {
	}

	/** 修改昵称请求体 */
	public record UpdateNicknameRequest(Long userId, String nickname) {
	}

	/** 修改密码请求体 */
	public record UpdatePasswordRequest(Long userId, String encodedPassword, int mustChangePassword) {
	}

	/** 条数限制请求体 */
	public record LimitRequest(int limit) {
	}

	/** 空请求体 */
	public record EmptyRequest() {
	}

	/** 布尔标记响应体 */
	public record FlagResponse(boolean value) {
	}

	/** 编号响应体 */
	public record IdResponse(Long id) {
	}

	/** 文本响应体 */
	public record TextResponse(String value) {
	}

	/** 计数响应体 */
	public record CountResponse(long count) {
	}

	@Bean
	public InnerEndpoint authByTenantUsernameEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_BY_TENANT_USERNAME, TenantUsernameRequest.class, mapper,
			req -> port.findByTenantAndUsername(req.tenantId(), req.username()));
	}

	@Bean
	public InnerEndpoint authByIdEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_BY_ID, UserIdRequest.class, mapper,
			req -> port.findById(req.userId()));
	}

	@Bean
	public InnerEndpoint authByPhoneEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_BY_PHONE, PhoneRequest.class, mapper,
			req -> port.findLatestByPhone(req.phone()));
	}

	@Bean
	public InnerEndpoint authByTenantPhoneEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_BY_TENANT_PHONE, TenantPhoneRequest.class, mapper,
			req -> port.findByTenantAndPhone(req.tenantId(), req.phone()));
	}

	@Bean
	public InnerEndpoint authByIdsEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_BY_IDS, UserIdsRequest.class, mapper,
			req -> port.findByIdsIgnoreTenant(req.userIds()));
	}

	@Bean
	public InnerEndpoint authExistsUsernameEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_EXISTS_USERNAME, TenantUsernameRequest.class, mapper,
			req -> new FlagResponse(port.existsByTenantAndUsername(req.tenantId(), req.username())));
	}

	@Bean
	public InnerEndpoint authRegisterEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_REGISTER, RegisterRequest.class, mapper,
			req -> new IdResponse(port.registerUserWithRole(
				req.tenantId(), req.username(), req.nickname(),
				req.encodedPassword(), req.phone(), req.roleCode())));
	}

	@Bean
	public InnerEndpoint authCreateSocialEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_CREATE_SOCIAL, CreateSocialRequest.class, mapper,
			req -> port.createSocialUser(req.tenantId(), req.username(), req.nickname(), req.encodedPassword()));
	}

	@Bean
	public InnerEndpoint authUpdateNicknameEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_UPDATE_NICKNAME, UpdateNicknameRequest.class, mapper,
			req -> new FlagResponse(port.updateNickname(req.userId(), req.nickname())));
	}

	@Bean
	public InnerEndpoint authUpdatePasswordEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_UPDATE_PASSWORD, UpdatePasswordRequest.class, mapper, req -> {
			port.updatePassword(req.userId(), req.encodedPassword(), req.mustChangePassword());
			return Map.of("ok", true);
		});
	}

	@Bean
	public InnerEndpoint authAvatarEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_AVATAR, UserIdRequest.class, mapper,
			req -> new TextResponse(port.findAvatarById(req.userId())));
	}

	@Bean
	public InnerEndpoint authOpenUsersEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_OPEN_USERS, LimitRequest.class, mapper,
			req -> port.listOpenUsers(req.limit()));
	}

	@Bean
	public InnerEndpoint authOpenUserCountEndpoint(AuthAccountPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_OPEN_USER_COUNT, EmptyRequest.class, mapper,
			req -> new CountResponse(port.countOpenUsers()));
	}
}
