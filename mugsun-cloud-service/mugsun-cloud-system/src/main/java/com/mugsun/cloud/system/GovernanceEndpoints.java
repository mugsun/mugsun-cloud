package com.mugsun.cloud.system;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mugsun.boot.client.spi.ClientLookupPort;
import com.mugsun.boot.datascope.spi.DataScopeLookupPort;
import com.mugsun.boot.datasource.spi.TenantDatasourceLookupPort;
import com.mugsun.boot.feedback.spi.FeedbackLookupPort;
import com.mugsun.boot.mail.spi.MailSendPort;
import com.mugsun.boot.message.spi.MessageSendPort;
import com.mugsun.boot.security.spi.ApiScopeLookupPort;
import com.mugsun.boot.security.spi.PasswordPolicyPort;
import com.mugsun.boot.security.spi.PermissionLookupPort;
import com.mugsun.boot.system.service.ParamService;
import com.mugsun.boot.system.spi.MenuCheckPort;
import com.mugsun.boot.system.spi.ParamLookupPort;
import com.mugsun.boot.system.spi.UserAvatarPort;
import com.mugsun.boot.tenant.spi.TenantLookupPort;
import com.mugsun.cloud.common.inner.InnerEndpoint;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.TypedInnerEndpoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * system 服务核心治理内部端点：向其余业务服务提供权限、数据权限、接口权限、租户、系统参数、密码策略与租户数据源查询，
 * 全部复用单体版同一份本地查库实现。
 */
@Configuration
public class GovernanceEndpoints {

	/** 按用户编号查询的请求体 */
	public record UserIdRequest(Long userId) {
	}

	/** 空请求体 */
	public record EmptyRequest() {
	}

	/** 按租户编号查询的请求体 */
	public record TenantCodeRequest(String tenantCode) {
	}

	/** 按套餐编号查询的请求体 */
	public record PackageIdRequest(Long packageId) {
	}

	/** 按参数键读取的请求体 */
	public record ParamKeyRequest(String paramKey) {
	}

	/** 写入参数值的请求体 */
	public record ParamUpsertRequest(String paramKey, String paramValue) {
	}

	/** 查询历史密码的请求体 */
	public record RecentPasswordRequest(Long userId, int limit) {
	}

	/** 记录历史密码的请求体 */
	public record RecordPasswordRequest(Long userId, String encodedPassword) {
	}

	/** 系统参数值响应体 */
	public record ParamValueResponse(String value) {
	}

	/** 布尔标记响应体 */
	public record FlagResponse(boolean value) {
	}

	/** 计数响应体 */
	public record CountResponse(long count) {
	}

	/** 时间戳响应体 */
	public record PasswordTimeResponse(LocalDateTime time) {
	}

	/** 文本响应体 */
	public record TextResponse(String value) {
	}

	/** 系统站内信发送请求体 */
	public record MessageSendRequest(String title, String content, String type, List<Long> recipientIds) {
	}

	/** 通用单编号请求体 */
	public record IdRequest(Long id) {
	}

	/** 客户端标识请求体 */
	public record ClientIdRequest(String clientId) {
	}

	/** 反馈编号请求体 */
	public record FeedbackIdRequest(Long feedbackId) {
	}

	/** 用户头像写入请求体 */
	public record UserAvatarRequest(long userId, String avatar) {
	}

	/** 模板邮件发送请求体 */
	public record MailSendRequest(String to, String code, Map<String, String> params) {
	}

	@Bean
	public InnerEndpoint authPermissionsEndpoint(PermissionLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_PERMISSIONS, UserIdRequest.class, mapper,
			req -> port.findPermissions(req.userId()));
	}

	@Bean
	public InnerEndpoint authRolesEndpoint(PermissionLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_AUTH_ROLES, UserIdRequest.class, mapper,
			req -> port.findRoles(req.userId()));
	}

	@Bean
	public InnerEndpoint dataScopeUserEndpoint(DataScopeLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_DATA_SCOPE_USER, UserIdRequest.class, mapper,
			req -> port.resolveUserScope(req.userId()));
	}

	@Bean
	public InnerEndpoint dataScopeRulesEndpoint(DataScopeLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_DATA_SCOPE_RULES, EmptyRequest.class, mapper,
			req -> port.listEnabledRules());
	}

	@Bean
	public InnerEndpoint apiScopeSnapshotEndpoint(ApiScopeLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_API_SCOPE_SNAPSHOT, EmptyRequest.class, mapper,
			req -> port.loadSnapshot());
	}

	@Bean
	public InnerEndpoint tenantByCodeEndpoint(TenantLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_TENANT_BY_CODE, TenantCodeRequest.class, mapper,
			req -> port.findByCode(req.tenantCode()));
	}

	@Bean
	public InnerEndpoint tenantExistsEndpoint(TenantLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_TENANT_EXISTS, TenantCodeRequest.class, mapper,
			req -> new FlagResponse(port.activeTenantExists(req.tenantCode())));
	}

	@Bean
	public InnerEndpoint tenantPackageKeysEndpoint(TenantLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_TENANT_PACKAGE_KEYS, PackageIdRequest.class, mapper,
			req -> port.findPackageMenuKeys(req.packageId()));
	}

	@Bean
	public InnerEndpoint tenantUserCountEndpoint(TenantLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_TENANT_USER_COUNT, TenantCodeRequest.class, mapper,
			req -> new CountResponse(port.countUsers(req.tenantCode())));
	}

	@Bean
	public InnerEndpoint tenantNamesEndpoint(TenantLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_TENANT_NAMES, EmptyRequest.class, mapper,
			req -> port.listTenantNames());
	}

	@Bean
	public InnerEndpoint paramGetEndpoint(ParamLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_PARAM_GET, ParamKeyRequest.class, mapper,
			req -> new ParamValueResponse(port.getValue(req.paramKey())));
	}

	@Bean
	public InnerEndpoint paramUpsertEndpoint(ParamService paramService, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_PARAM_UPSERT, ParamUpsertRequest.class, mapper, req -> {
			paramService.setValue(req.paramKey(), req.paramValue());
			return Map.of("ok", true);
		});
	}

	@Bean
	public InnerEndpoint passwordMustChangeEndpoint(PasswordPolicyPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_PASSWORD_MUST_CHANGE, UserIdRequest.class, mapper,
			req -> new FlagResponse(port.isMustChangePassword(req.userId())));
	}

	@Bean
	public InnerEndpoint passwordRecentEndpoint(PasswordPolicyPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_PASSWORD_RECENT, RecentPasswordRequest.class, mapper,
			req -> port.findRecentEncodedPasswords(req.userId(), req.limit()));
	}

	@Bean
	public InnerEndpoint passwordRecordEndpoint(PasswordPolicyPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_PASSWORD_RECORD, RecordPasswordRequest.class, mapper, req -> {
			port.recordPassword(req.userId(), req.encodedPassword());
			return Map.of("ok", true);
		});
	}

	@Bean
	public InnerEndpoint passwordLatestTimeEndpoint(PasswordPolicyPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_PASSWORD_LATEST_TIME, UserIdRequest.class, mapper,
			req -> new PasswordTimeResponse(port.findLatestPasswordTime(req.userId())));
	}

	@Bean
	public InnerEndpoint tenantDatasourcesEndpoint(TenantDatasourceLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_TENANT_DATASOURCES, EmptyRequest.class, mapper,
			req -> port.listEnabled());
	}

	@Bean
	public InnerEndpoint messageSendEndpoint(MessageSendPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_MESSAGE_SEND, MessageSendRequest.class, mapper, req -> {
			port.sendSystem(req.title(), req.content(), req.type(), req.recipientIds());
			return Map.of("ok", true);
		});
	}

	@Bean
	public InnerEndpoint menuExistsEndpoint(MenuCheckPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_MENU_EXISTS, IdRequest.class, mapper,
			req -> new FlagResponse(port.exists(req.id())));
	}

	@Bean
	public InnerEndpoint clientByIdEndpoint(ClientLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_CLIENT_BY_ID, ClientIdRequest.class, mapper,
			req -> port.findByClientId(req.clientId()));
	}

	@Bean
	public InnerEndpoint feedbackAttachRefEndpoint(FeedbackLookupPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_FEEDBACK_ATTACH_REF, FeedbackIdRequest.class, mapper,
			req -> port.findAttachRef(req.feedbackId()));
	}

	@Bean
	public InnerEndpoint userAvatarEndpoint(UserAvatarPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_USER_AVATAR, UserAvatarRequest.class, mapper, req -> {
			port.write(req.userId(), req.avatar());
			return Map.of("ok", true);
		});
	}

	@Bean
	public InnerEndpoint mailConfiguredEndpoint(MailSendPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_MAIL_CONFIGURED, EmptyRequest.class, mapper,
			req -> new FlagResponse(port.isConfigured()));
	}

	@Bean
	public InnerEndpoint mailSendTemplateEndpoint(MailSendPort port, ObjectMapper mapper) {
		return TypedInnerEndpoint.of(InnerPaths.SYSTEM_MAIL_SEND_TEMPLATE, MailSendRequest.class, mapper,
			req -> new TextResponse(port.sendByTemplate(req.to(), req.code(), req.params())));
	}
}
