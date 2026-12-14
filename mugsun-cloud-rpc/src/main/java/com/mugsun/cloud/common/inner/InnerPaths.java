package com.mugsun.cloud.common.inner;

/**
 * 现有的内部接口。调用方和被调用方在不同的服务里，路径都从这里取，免得两边写得不一样。
 * 新增内部接口时在这里登记，并写明由哪个服务提供、做什么。
 */
public final class InnerPaths {

	/** gis 服务提供：图层的库内实数（有几个图层、各有多少要素），给 AI 解读用 */
	public static final String GIS_INSIGHT_SNAPSHOT = "/inner/gis/insight/snapshot";

	/** track 服务提供：埋点的库内实数（接入了哪些应用、最近 7 天的概览），给 AI 解读用 */
	public static final String TRACK_INSIGHT_SNAPSHOT = "/inner/track/insight/snapshot";

	/** ai 服务提供：用大模型把埋点问答的提问解析成意图（只解析意图，不出数字） */
	public static final String AI_TRACK_ASK_INTENT = "/inner/ai/track-ask/intent";

	/** ai 服务提供：用大模型把一句话的建表描述变成代码生成的草稿 */
	public static final String AI_GEN_DRAFT = "/inner/ai/gen/draft";

	/** ai 服务提供：执行审批流 AI 预审节点绑定的 AI 应用，给审批流服务用 */
	public static final String AI_FLOW_APPROVAL = "/inner/ai/flow/approval";

	/** 文件和短信服务提供：短信验证码的发送、回显和校验，给 system 里的登录用 */
	public static final String RESOURCE_SMS_CODE = "/inner/resource/sms/code";

	/** 文件和短信服务提供：发一条文本短信，给 system 里的双因子登录和短信通知用 */
	public static final String RESOURCE_SMS_TEXT = "/inner/resource/sms/text";

	/** 审批流服务提供：一个用户的待办列表，给 system 里的手机端首页用 */
	public static final String FLOW_APP_TODOS = "/inner/flow/app/todos";

	/** 工作台服务提供：一个用户的公告未读条数和最近几条公告，给 system 里的手机端首页用 */
	public static final String DESK_APP_NOTICE_SUMMARY = "/inner/desk/app/notices/summary";

	/** 工作台服务提供：按标题找一个用户看得到的公告，给 system 里的全局搜索用 */
	public static final String DESK_NOTICE_TITLES = "/inner/desk/notice/titles";

	/** system 服务提供：按编号查单个用户的非敏感摘要（账号、昵称、部门、状态），给业务微服务用 */
	public static final String SYSTEM_USER_SUMMARY = "/inner/system/user/summary";

	/** system 服务提供：按字典编码查字典项列表，给业务微服务做编码翻译用 */
	public static final String SYSTEM_DICT_ITEMS = "/inner/system/dict/items";

	/** log 服务提供：写入一条操作日志（串行落链），给各业务服务操作审计切面用 */
	public static final String LOG_OPER = "/inner/log/oper";

	/** log 服务提供：写入一条接口访问日志，给各业务服务 ApiLogFilter 用 */
	public static final String LOG_API = "/inner/log/api";

	/** log 服务提供：写入一条异常错误日志，给各业务服务 ErrorLogRecorder 用 */
	public static final String LOG_ERROR = "/inner/log/error";

	/** log 服务提供：写入一条登录日志，给 auth 登录服务用 */
	public static final String LOG_LOGIN = "/inner/log/login";

	/** log 服务提供：写入一条通用业务日志，给各业务服务 UsualLogService 用 */
	public static final String LOG_USUAL = "/inner/log/usual";

	/** log 服务提供：写入一条数据变更审计日志，给各业务服务 AuditService 用 */
	public static final String LOG_AUDIT = "/inner/log/audit";

	/** log 服务提供：按保留天数清理过期日志并回写锚点，给 job 定时任务服务用 */
	public static final String LOG_CLEAN = "/inner/log/clean";

	/** system 服务提供：按用户编号查询菜单权限码列表，给各业务服务 Sa-Token 鉴权用 */
	public static final String SYSTEM_AUTH_PERMISSIONS = "/inner/system/auth/permissions";

	/** system 服务提供：按用户编号查询角色编码列表，给各业务服务 Sa-Token 鉴权用 */
	public static final String SYSTEM_AUTH_ROLES = "/inner/system/auth/roles";

	/** system 服务提供：按用户编号预解析数据权限范围与关联部门/子树，给各业务服务 DataScopeAspect 用 */
	public static final String SYSTEM_DATA_SCOPE_USER = "/inner/system/datascope/user";

	/** system 服务提供：拉取启用中的受控表数据权限规则清单，给各业务服务 DataScopeRuleLoader 用 */
	public static final String SYSTEM_DATA_SCOPE_RULES = "/inner/system/datascope/rules";

	/** system 服务提供：拉取启用中的接口权限规则及角色授权全量快照，给各业务服务 ApiScopeRuleLoader 用 */
	public static final String SYSTEM_API_SCOPE_SNAPSHOT = "/inner/system/apiscope/snapshot";

	/** system 服务提供：按租户编号查询租户核心元数据快照，给各业务服务租户守卫与验证码门控用 */
	public static final String SYSTEM_TENANT_BY_CODE = "/inner/system/tenant/by-code";

	/** system 服务提供：判断指定编号的未删除租户是否存在，给写入前校验用 */
	public static final String SYSTEM_TENANT_EXISTS = "/inner/system/tenant/exists";

	/** system 服务提供：查询套餐允许的前端路由 name 集合，给租户套餐门控用 */
	public static final String SYSTEM_TENANT_PACKAGE_KEYS = "/inner/system/tenant/package-keys";

	/** system 服务提供：统计指定租户下活跃用户数，给租户账号配额校验用 */
	public static final String SYSTEM_TENANT_USER_COUNT = "/inner/system/tenant/user-count";

	/** system 服务提供：拉取全平台租户「编号→名称」映射，给统计图表标签展示用 */
	public static final String SYSTEM_TENANT_NAMES = "/inner/system/tenant/names";

	/** system 服务提供：按键读取系统参数值，给各业务服务 ParamService 用 */
	public static final String SYSTEM_PARAM_GET = "/inner/system/param/get";

	/** system 服务提供：按键写入或更新系统参数值，给日志链锚点等运行期状态落参用 */
	public static final String SYSTEM_PARAM_UPSERT = "/inner/system/param/upsert";

	/** system 服务提供：查询用户是否仍须强制改密，给强制改密拦截器用 */
	public static final String SYSTEM_PASSWORD_MUST_CHANGE = "/inner/system/password/must-change";

	/** system 服务提供：查询用户最近若干次历史密码密文，给登录与改密服务防重校验用 */
	public static final String SYSTEM_PASSWORD_RECENT = "/inner/system/password/recent";

	/** system 服务提供：记录一条用户历史密码密文，给改密服务用 */
	public static final String SYSTEM_PASSWORD_RECORD = "/inner/system/password/record";

	/** system 服务提供：查询用户最近一次改密时间，给口令到期策略判定用 */
	public static final String SYSTEM_PASSWORD_LATEST_TIME = "/inner/system/password/latest-time";

	/** system 服务提供：拉取全部启用中的租户独立数据源配置，给各服务动态数据源注册与同步用 */
	public static final String SYSTEM_TENANT_DATASOURCES = "/inner/system/tenant/datasources";

	/** system 服务提供：发送一条系统站内信，给埋点告警等业务服务用 */
	public static final String SYSTEM_MESSAGE_SEND = "/inner/system/message/send";

	/** system 服务提供：校验指定菜单编号是否存在，给代码生成服务用 */
	public static final String SYSTEM_MENU_EXISTS = "/inner/system/menu/exists";

	/** system 服务提供：按客户端标识查询登录策略，给 auth 服务用 */
	public static final String SYSTEM_CLIENT_BY_ID = "/inner/system/client/by-id";

	/** system 服务提供：按反馈编号查询关联附件与提交人，给文件和短信服务读反馈附件用 */
	public static final String SYSTEM_FEEDBACK_ATTACH_REF = "/inner/system/feedback/attach-ref";

	/** system 服务提供：更新指定用户头像地址，给文件和短信服务上传头像与 auth 绑定头像用 */
	public static final String SYSTEM_USER_AVATAR = "/inner/system/user/avatar";

	/** system 服务提供：查询邮件通道是否已配置可用，给 auth 找回密码与双因子登录用 */
	public static final String SYSTEM_MAIL_CONFIGURED = "/inner/system/mail/configured";

	/** system 服务提供：按模板编码发送邮件，给 auth 找回密码与双因子登录用 */
	public static final String SYSTEM_MAIL_SEND_TEMPLATE = "/inner/system/mail/send-template";

	/** resource 服务提供：按编号查询附件摘要，给 system 意见反馈校验用 */
	public static final String RESOURCE_ATTACH_SUMMARY = "/inner/resource/attach/summary";

	/** resource 服务提供：按编号批量删除附件登记，给 system 删除意见反馈联动清理用 */
	public static final String RESOURCE_ATTACH_DELETE_BATCH = "/inner/resource/attach/delete-batch";

	/** resource 服务提供：校验头像入参对应的公开附件归属并返回规范地址，给 auth 绑定头像用 */
	public static final String RESOURCE_ATTACH_BIND_AVATAR = "/inner/resource/attach/bind-avatar";

	/** auth 服务提供：删除指定租户的全部 OAuth 客户端记录，给 system 删除租户联动清理用 */
	public static final String AUTH_OAUTH_REMOVE_TENANT = "/inner/auth/oauth/remove-tenant";

	/** auth 服务提供：撤销指定租户的全部 OAuth 令牌，给 system 删除租户提交后清理用 */
	public static final String AUTH_OAUTH_REVOKE_TENANT = "/inner/auth/oauth/revoke-tenant";

	/** ai 服务提供：清理指定租户的全部 AI 凭据与密钥，给 system 删除租户联动清理用 */
	public static final String AI_TENANT_PURGE = "/inner/ai/tenant/purge";

	/** system 服务提供：按编号查询单个用户只读资料（忽略租户过滤），给非 system 服务用 */
	public static final String SYSTEM_ORG_USER_BY_ID = "/inner/system/org/user/by-id";

	/** system 服务提供：按编号集合批量查询用户只读资料（按当前租户过滤），给通知阅读人等装配用 */
	public static final String SYSTEM_ORG_USERS_BY_IDS = "/inner/system/org/users/by-ids";

	/** system 服务提供：按编号集合批量查询用户展示名（昵称优先，否则用户名），给操作日志与问题单等回显用 */
	public static final String SYSTEM_ORG_DISPLAY_NAMES = "/inner/system/org/users/display-names";

	/** system 服务提供：按用户名或昵称关键字模糊查询用户编号列表，给操作日志按人筛选用 */
	public static final String SYSTEM_ORG_USER_IDS_BY_KEYWORD = "/inner/system/org/users/ids-by-keyword";

	/** system 服务提供：查询用户下拉选项列表，给审批流待办转办选人等组件用 */
	public static final String SYSTEM_ORG_USER_OPTIONS = "/inner/system/org/users/options";

	/** system 服务提供：按部门编号集合批量查询部门名称，给公告阅读记录部门回显用 */
	public static final String SYSTEM_ORG_DEPT_NAMES = "/inner/system/org/depts/names";

	/** system 服务提供：查询指定租户下启用状态的管理员用户编号列表，给埋点错误告警收件人解析用 */
	public static final String SYSTEM_ORG_ACTIVE_ADMINS = "/inner/system/org/admins/active";

	/** system 服务提供：按租户与用户名查询认证账号快照（忽略租户过滤），给 auth 账密登录与找回密码用 */
	public static final String SYSTEM_AUTH_BY_TENANT_USERNAME = "/inner/system/auth-account/by-tenant-username";

	/** system 服务提供：按用户编号查询认证账号快照（忽略租户过滤），给 auth 二次验证、个人中心与改密用 */
	public static final String SYSTEM_AUTH_BY_ID = "/inner/system/auth-account/by-id";

	/** system 服务提供：按手机号查询最新认证账号快照（忽略租户过滤），给 auth 短信登录用 */
	public static final String SYSTEM_AUTH_BY_PHONE = "/inner/system/auth-account/by-phone";

	/** system 服务提供：按租户与手机号查询认证账号快照（忽略租户过滤），给 auth 带租户的短信登录用 */
	public static final String SYSTEM_AUTH_BY_TENANT_PHONE = "/inner/system/auth-account/by-tenant-phone";

	/** system 服务提供：按编号集合批量查询认证账号快照（忽略租户过滤），给 auth 在线会话列表用 */
	public static final String SYSTEM_AUTH_BY_IDS = "/inner/system/auth-account/by-ids";

	/** system 服务提供：判断指定租户下用户名是否已存在（忽略租户过滤），给 auth 自助注册用 */
	public static final String SYSTEM_AUTH_EXISTS_USERNAME = "/inner/system/auth-account/exists-username";

	/** system 服务提供：自助注册建号并按角色码绑定默认角色（忽略租户过滤），给 auth 注册接口用 */
	public static final String SYSTEM_AUTH_REGISTER = "/inner/system/auth-account/register";

	/** system 服务提供：社交登录自动建号（忽略租户过滤），给 auth 社交登录服务用 */
	public static final String SYSTEM_AUTH_CREATE_SOCIAL = "/inner/system/auth-account/create-social";

	/** system 服务提供：更新用户昵称（忽略租户过滤），给 auth 个人中心修改资料用 */
	public static final String SYSTEM_AUTH_UPDATE_NICKNAME = "/inner/system/auth-account/update-nickname";

	/** system 服务提供：更新用户密码及强制改密标记（忽略租户过滤），给 auth 改密与忘记密码重置用 */
	public static final String SYSTEM_AUTH_UPDATE_PASSWORD = "/inner/system/auth-account/update-password";

	/** system 服务提供：查询用户头像地址（忽略租户过滤），给 auth 个人信息接口用 */
	public static final String SYSTEM_AUTH_AVATAR = "/inner/system/auth-account/avatar";

	/** system 服务提供：查询当前租户下开放接口用户非敏感摘要列表，给 auth 开放接口演示用 */
	public static final String SYSTEM_AUTH_OPEN_USERS = "/inner/system/auth-account/open-users";

	/** system 服务提供：统计当前租户下开放接口用户总数，给 auth 开放接口演示用 */
	public static final String SYSTEM_AUTH_OPEN_USER_COUNT = "/inner/system/auth-account/open-user-count";

	/** system 服务提供：按角色编码查询用户编号列表（按指定租户收口），给审批流候选人解析用 */
	public static final String SYSTEM_ORG_USERS_BY_ROLE = "/inner/system/org/users/by-role";

	/** system 服务提供：按部门编号查询用户编号列表（按指定租户收口），给审批流候选人解析用 */
	public static final String SYSTEM_ORG_USERS_BY_DEPT = "/inner/system/org/users/by-dept";

	/** system 服务提供：按岗位编号查询用户编号列表（按指定租户收口），给审批流候选人解析用 */
	public static final String SYSTEM_ORG_USERS_BY_POST = "/inner/system/org/users/by-post";

	/** system 服务提供：查询用户所在部门负责人编号列表，给审批流部门负责人占位解析用 */
	public static final String SYSTEM_ORG_DEPT_LEADERS = "/inner/system/org/dept/leaders";

	/** system 服务提供：校验指定用户是否属于指定租户，给审批流租户边界校验用 */
	public static final String SYSTEM_ORG_USER_IN_TENANT = "/inner/system/org/user/in-tenant";

	/** system 服务提供：查询指定租户全部未删除用户编号列表，给审批流实例租户过滤用 */
	public static final String SYSTEM_ORG_USERS_BY_TENANT = "/inner/system/org/users/by-tenant";

	/** system 服务提供：按用户编号集合批量查询登录用户名，给审批流历史节点回显用 */
	public static final String SYSTEM_ORG_USERNAMES_BY_IDS = "/inner/system/org/users/usernames";

	/** system 服务提供：工作台概览计数（用户/部门/角色），给工作台服务用 */
	public static final String SYSTEM_ANALYTICS_OVERVIEW = "/inner/system/analytics/overview";

	/** system 服务提供：已注册白名单报表数据集元信息清单，给报表服务用 */
	public static final String SYSTEM_ANALYTICS_DATASETS = "/inner/system/analytics/datasets";

	/** system 服务提供：执行白名单聚合数据集查询，给工作台与报表服务用 */
	public static final String SYSTEM_ANALYTICS_QUERY = "/inner/system/analytics/query";

	/** system 服务提供：按表单标识与租户查询已发布表单定义快照，给审批流绑定表单用 */
	public static final String SYSTEM_ANALYTICS_FORM = "/inner/system/analytics/form";

	private InnerPaths() {
	}
}
