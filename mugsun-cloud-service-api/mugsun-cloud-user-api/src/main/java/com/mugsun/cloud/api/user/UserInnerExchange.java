package com.mugsun.cloud.api.user;

import com.mugsun.boot.auth.spi.AuthAccount;
import com.mugsun.boot.auth.spi.OpenUserSummary;
import com.mugsun.boot.system.spi.FormSchemaSnapshot;
import com.mugsun.boot.system.spi.OverviewCounts;
import com.mugsun.boot.system.spi.ReportDatasetMeta;
import com.mugsun.boot.system.spi.UserOption;
import com.mugsun.boot.system.spi.UserProfile;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.InnerExchange;
import com.mugsun.cloud.rpc.InnerMethod;
import com.mugsun.cloud.rpc.InnerParam;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 组织目录与认证账号声明式内部调用契约，面向 system 服务。
 */
@InnerExchange(service = "mugsun-system", serviceProperty = UserApiAutoConfiguration.SERVICE_ID_KEY)
public interface UserInnerExchange {

	/** 布尔标记响应 */
	record FlagResponse(boolean value) {
	}

	/** 计数响应 */
	record CountResponse(long count) {
	}

	/** 编号响应 */
	record IdResponse(Long id) {
	}

	/** 文本响应 */
	record TextResponse(String value) {
	}

	@InnerMethod(InnerPaths.SYSTEM_ORG_USER_BY_ID)
	UserProfile findUserById(@InnerParam("userId") Long userId);

	@InnerMethod(InnerPaths.SYSTEM_ORG_USERS_BY_IDS)
	Map<Long, UserProfile> findUsersByIds(@InnerParam("userIds") Collection<Long> userIds);

	@InnerMethod(InnerPaths.SYSTEM_ORG_DISPLAY_NAMES)
	Map<Long, String> findDisplayNamesByIds(@InnerParam("userIds") Collection<Long> userIds);

	@InnerMethod(InnerPaths.SYSTEM_ORG_USER_IDS_BY_KEYWORD)
	List<Long> findUserIdsByKeyword(@InnerParam("keyword") String keyword);

	@InnerMethod(InnerPaths.SYSTEM_ORG_USER_OPTIONS)
	List<UserOption> searchUserOptions(@InnerParam("keyword") String keyword, @InnerParam("ids") List<Long> ids);

	@InnerMethod(InnerPaths.SYSTEM_ORG_DEPT_NAMES)
	Map<Long, String> findDeptNamesByIds(@InnerParam("deptIds") Collection<Long> deptIds);

	@InnerMethod(InnerPaths.SYSTEM_ORG_ACTIVE_ADMINS)
	List<Long> findActiveAdminUserIds(@InnerParam("tenantId") String tenantId);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_BY_TENANT_USERNAME)
	AuthAccount findByTenantAndUsername(@InnerParam("tenantId") String tenantId,
										@InnerParam("username") String username);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_BY_ID)
	AuthAccount findAuthById(@InnerParam("userId") Long userId);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_BY_PHONE)
	AuthAccount findLatestByPhone(@InnerParam("phone") String phone);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_BY_TENANT_PHONE)
	AuthAccount findByTenantAndPhone(@InnerParam("tenantId") String tenantId,
									 @InnerParam("phone") String phone);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_BY_IDS)
	Map<Long, AuthAccount> findAuthByIdsIgnoreTenant(@InnerParam("userIds") Collection<Long> userIds);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_EXISTS_USERNAME)
	FlagResponse existsByTenantAndUsername(@InnerParam("tenantId") String tenantId,
										   @InnerParam("username") String username);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_REGISTER)
	IdResponse registerUserWithRole(@InnerParam("tenantId") String tenantId,
									@InnerParam("username") String username,
									@InnerParam("nickname") String nickname,
									@InnerParam("encodedPassword") String encodedPassword,
									@InnerParam("phone") String phone,
									@InnerParam("roleCode") String roleCode);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_CREATE_SOCIAL)
	AuthAccount createSocialUser(@InnerParam("tenantId") String tenantId,
								 @InnerParam("username") String username,
								 @InnerParam("nickname") String nickname,
								 @InnerParam("encodedPassword") String encodedPassword);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_UPDATE_NICKNAME)
	FlagResponse updateNickname(@InnerParam("userId") Long userId, @InnerParam("nickname") String nickname);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_UPDATE_PASSWORD)
	void updatePassword(@InnerParam("userId") Long userId,
						@InnerParam("encodedPassword") String encodedPassword,
						@InnerParam("mustChangePassword") int mustChangePassword);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_AVATAR)
	TextResponse findAvatarById(@InnerParam("userId") Long userId);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_OPEN_USERS)
	List<OpenUserSummary> listOpenUsers(@InnerParam("limit") int limit);

	@InnerMethod(InnerPaths.SYSTEM_AUTH_OPEN_USER_COUNT)
	CountResponse countOpenUsers();

	@InnerMethod(InnerPaths.SYSTEM_ORG_USERS_BY_ROLE)
	List<Long> findUserIdsByRole(@InnerParam("roleCode") String roleCode, @InnerParam("tenantId") String tenantId);

	@InnerMethod(InnerPaths.SYSTEM_ORG_USERS_BY_DEPT)
	List<Long> findUserIdsByDept(@InnerParam("deptId") Long deptId, @InnerParam("tenantId") String tenantId);

	@InnerMethod(InnerPaths.SYSTEM_ORG_USERS_BY_POST)
	List<Long> findUserIdsByPost(@InnerParam("postId") Long postId, @InnerParam("tenantId") String tenantId);

	@InnerMethod(InnerPaths.SYSTEM_ORG_DEPT_LEADERS)
	List<Long> findDeptLeaderIdsByUser(@InnerParam("userId") Long userId);

	@InnerMethod(InnerPaths.SYSTEM_ORG_USER_IN_TENANT)
	FlagResponse existsUserInTenant(@InnerParam("userId") Long userId, @InnerParam("tenantId") String tenantId);

	@InnerMethod(InnerPaths.SYSTEM_ORG_USERS_BY_TENANT)
	List<Long> findUserIdsByTenant(@InnerParam("tenantId") String tenantId);

	@InnerMethod(InnerPaths.SYSTEM_ORG_USERNAMES_BY_IDS)
	Map<Long, String> findUsernamesByIds(@InnerParam("userIds") Collection<Long> userIds);

	@InnerMethod(InnerPaths.SYSTEM_ANALYTICS_OVERVIEW)
	OverviewCounts overviewCounts(@InnerParam("tenantId") String tenantId);

	@InnerMethod(InnerPaths.SYSTEM_ANALYTICS_DATASETS)
	List<ReportDatasetMeta> listDatasets();

	@InnerMethod(InnerPaths.SYSTEM_ANALYTICS_QUERY)
	List<Map<String, Object>> queryDataset(@InnerParam("key") String key,
										   @InnerParam("tenantId") String tenantId,
										   @InnerParam("filters") Map<String, String> filters);

	@InnerMethod(InnerPaths.SYSTEM_ANALYTICS_FORM)
	FormSchemaSnapshot findActiveForm(@InnerParam("formKey") String formKey, @InnerParam("tenantId") String tenantId);
}
