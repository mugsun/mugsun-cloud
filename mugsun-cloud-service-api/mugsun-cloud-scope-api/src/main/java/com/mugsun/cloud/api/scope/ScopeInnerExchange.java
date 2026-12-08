package com.mugsun.cloud.api.scope;

import com.mugsun.boot.datascope.spi.DataScopeRule;
import com.mugsun.boot.datascope.spi.UserDataScope;
import com.mugsun.boot.datasource.spi.TenantDatasourceConfig;
import com.mugsun.boot.security.spi.ApiScopeSnapshot;
import com.mugsun.boot.tenant.spi.TenantSnapshot;
import com.mugsun.cloud.common.inner.InnerPaths;
import com.mugsun.cloud.rpc.InnerExchange;
import com.mugsun.cloud.rpc.InnerMethod;
import com.mugsun.cloud.rpc.InnerParam;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 核心治理数据声明式内部调用契约：承接非 system 微服务对权限、数据权限、接口权限、租户、系统参数、密码策略与租户数据源的远程查询。
 */
@InnerExchange(service = "mugsun-system", serviceProperty = ScopeApiAutoConfiguration.SERVICE_ID_KEY)
public interface ScopeInnerExchange {

	/** 系统参数值包装对象（避免裸字符串在空值场景下歧义） */
	record ParamValue(String value) {
	}

	/** 密码最近修改时间包装对象 */
	record PasswordTime(LocalDateTime time) {
	}

	/** 布尔结果包装对象 */
	record FlagResult(boolean value) {
	}

	/** 计数结果包装对象 */
	record CountResult(long count) {
	}

	/** 查询用户权限码列表 */
	@InnerMethod(InnerPaths.SYSTEM_AUTH_PERMISSIONS)
	List<String> findPermissions(@InnerParam("userId") Long userId);

	/** 查询用户角色编码列表 */
	@InnerMethod(InnerPaths.SYSTEM_AUTH_ROLES)
	List<String> findRoles(@InnerParam("userId") Long userId);

	/** 预解析用户数据权限范围 */
	@InnerMethod(InnerPaths.SYSTEM_DATA_SCOPE_USER)
	UserDataScope resolveUserScope(@InnerParam("userId") Long userId);

	/** 拉取启用中的受控表数据权限规则 */
	@InnerMethod(InnerPaths.SYSTEM_DATA_SCOPE_RULES)
	List<DataScopeRule> listEnabledDataScopeRules();

	/** 拉取接口权限全量规则快照 */
	@InnerMethod(InnerPaths.SYSTEM_API_SCOPE_SNAPSHOT)
	ApiScopeSnapshot loadApiScopeSnapshot();

	/** 按编号查询租户核心快照 */
	@InnerMethod(InnerPaths.SYSTEM_TENANT_BY_CODE)
	TenantSnapshot findTenantByCode(@InnerParam("tenantCode") String tenantCode);

	/** 判断指定编号的未删除租户是否存在 */
	@InnerMethod(InnerPaths.SYSTEM_TENANT_EXISTS)
	FlagResult activeTenantExists(@InnerParam("tenantCode") String tenantCode);

	/** 查询套餐允许的前端路由 name 集合 */
	@InnerMethod(InnerPaths.SYSTEM_TENANT_PACKAGE_KEYS)
	Set<String> findPackageMenuKeys(@InnerParam("packageId") Long packageId);

	/** 统计指定租户下的活跃用户数 */
	@InnerMethod(InnerPaths.SYSTEM_TENANT_USER_COUNT)
	CountResult countTenantUsers(@InnerParam("tenantCode") String tenantCode);

	/** 拉取全平台租户「编号→名称」映射 */
	@InnerMethod(InnerPaths.SYSTEM_TENANT_NAMES)
	Map<String, String> listTenantNames();

	/** 按键读取系统参数值 */
	@InnerMethod(InnerPaths.SYSTEM_PARAM_GET)
	ParamValue getParamValue(@InnerParam("paramKey") String paramKey);

	/** 按键写入或更新系统参数值 */
	@InnerMethod(InnerPaths.SYSTEM_PARAM_UPSERT)
	void upsertParamValue(@InnerParam("paramKey") String paramKey, @InnerParam("paramValue") String paramValue);

	/** 查询用户是否仍须强制改密 */
	@InnerMethod(InnerPaths.SYSTEM_PASSWORD_MUST_CHANGE)
	FlagResult isMustChangePassword(@InnerParam("userId") Long userId);

	/** 查询用户最近若干次历史密码密文 */
	@InnerMethod(InnerPaths.SYSTEM_PASSWORD_RECENT)
	List<String> findRecentEncodedPasswords(@InnerParam("userId") Long userId, @InnerParam("limit") int limit);

	/** 记录一条用户历史密码密文 */
	@InnerMethod(InnerPaths.SYSTEM_PASSWORD_RECORD)
	void recordPassword(@InnerParam("userId") Long userId, @InnerParam("encodedPassword") String encodedPassword);

	/** 查询用户最近一次改密时间 */
	@InnerMethod(InnerPaths.SYSTEM_PASSWORD_LATEST_TIME)
	PasswordTime findLatestPasswordTime(@InnerParam("userId") Long userId);

	/** 拉取全部启用中的租户独立数据源配置 */
	@InnerMethod(InnerPaths.SYSTEM_TENANT_DATASOURCES)
	List<TenantDatasourceConfig> listEnabledTenantDatasources();
}
