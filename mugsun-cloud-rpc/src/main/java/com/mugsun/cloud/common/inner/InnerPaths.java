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

	private InnerPaths() {
	}
}
