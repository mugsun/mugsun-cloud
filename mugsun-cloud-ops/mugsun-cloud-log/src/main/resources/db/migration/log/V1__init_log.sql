-- mugsun-cloud-log 独立物理分库迁移脚本（从 mugsun-boot V1__baseline_0_2.sql 按本域表自动切片）
-- 仅在物理分库模式（SPRING_FLYWAY_ENABLED=true, SPRING_FLYWAY_LOCATIONS=classpath:db/migration/log）下执行

-- ========== 原 V9__log_audit.sql ==========
CREATE TABLE sys_oper_log (
	id             BIGINT       PRIMARY KEY,
	title          VARCHAR(128),
	method         VARCHAR(255),
	request_method VARCHAR(16),
	request_uri    VARCHAR(255),
	operator       VARCHAR(64),
	ip             VARCHAR(64),
	params         TEXT,
	duration       BIGINT,
	status         INT,
	error_msg      TEXT,
	create_time    TIMESTAMP,
	update_time    TIMESTAMP,
	is_deleted     INT          NOT NULL DEFAULT 0
);

CREATE TABLE sys_data_audit (
	id          BIGINT      PRIMARY KEY,
	biz_table   VARCHAR(64),
	biz_id      VARCHAR(64),
	before_data TEXT,
	after_data  TEXT,
	operator    VARCHAR(64),
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT         NOT NULL DEFAULT 0
);

COMMENT ON TABLE sys_oper_log IS '操作日志';

COMMENT ON TABLE sys_data_audit IS '数据变更审计（前后镜像）';

COMMENT ON COLUMN sys_oper_log.duration IS '耗时（毫秒）';

COMMENT ON COLUMN sys_oper_log.status IS '状态 1 成功 0 失败';

-- ========== 原 V14__auth_security.sql ==========
CREATE TABLE sys_login_log (
	id          BIGINT       PRIMARY KEY,
	tenant_id   VARCHAR(12),
	username    VARCHAR(64)  NOT NULL,
	ip          VARCHAR(64),
	status      INT          NOT NULL DEFAULT 1,
	msg         VARCHAR(255),
	login_time  TIMESTAMP,
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT          NOT NULL DEFAULT 0
);

COMMENT ON TABLE sys_login_log IS '登录日志';

COMMENT ON COLUMN sys_login_log.status IS '状态：1成功 0失败';

-- ========== 原 V20__audit_change_content.sql ==========
-- G42 数据变更记录·字段级 diff：审计表增字段级变更内容
ALTER TABLE sys_data_audit ADD COLUMN change_content TEXT;

COMMENT ON COLUMN sys_data_audit.change_content IS '字段级变更内容 JSON：[{label,old,new}]';

-- 登录日志增强：User-Agent / 设备（tenant_id 列已存在，实体直接映射记录）
ALTER TABLE sys_login_log ADD COLUMN user_agent VARCHAR(512);

ALTER TABLE sys_login_log ADD COLUMN device     VARCHAR(32);

-- ========== 原 V41__oper_log_tenant.sql ==========
-- G68 操作日志租户化：@Async 落库经 TenantTaskDecorator 透传租户，验证异步不丢隔离
ALTER TABLE sys_oper_log ADD COLUMN tenant_id VARCHAR(12);

-- 存量日志回填默认租户，避免租户过滤后管理端视图为空
UPDATE sys_oper_log SET tenant_id = '000000' WHERE tenant_id IS NULL;

-- ========== 原 V52__oper_log_tamper_proof.sql ==========
-- G85 操作日志防篡改：哈希链 + SM2 签名（等保三级审计完整性）
ALTER TABLE sys_oper_log ADD COLUMN prev_hash   VARCHAR(64);

ALTER TABLE sys_oper_log ADD COLUMN record_hash VARCHAR(64);

ALTER TABLE sys_oper_log ADD COLUMN sign        TEXT;

COMMENT ON COLUMN sys_oper_log.prev_hash   IS '前一条记录哈希（链式防篡改，首条为创世 0）';

COMMENT ON COLUMN sys_oper_log.record_hash IS '本条记录 SM3 哈希（含 prev_hash，任一字段改动即失配）';

COMMENT ON COLUMN sys_oper_log.sign        IS '本条记录哈希的 SM2 签名（验签防伪造）';

-- ========== 原 V55__monitor_observability.sql ==========
-- G90 全局可观测：访问日志（轻表无哈希链）+ 错误日志处理闭环 + 监控参数种子 + 权限锚点

-- 访问日志：全量请求流量（含 GET，采样仅对 GET 生效），轻表无哈希链——
-- 刻意不复用 sys_oper_log 落库路径（其 SM3 哈希链 synchronized 串行点无法承受全量 GET 流量）
CREATE TABLE sys_api_log (
	id            BIGINT PRIMARY KEY,
	trace_id      VARCHAR(64),
	title         VARCHAR(255),
	method        VARCHAR(255),
	request_method VARCHAR(8),
	request_uri   VARCHAR(512),
	ip            VARCHAR(64),
	user_agent    VARCHAR(512),
	operator      VARCHAR(64),
	tenant_id     VARCHAR(12),
	status        INT,
	duration      BIGINT,
	slow          INT          NOT NULL DEFAULT 0,
	params        TEXT,
	error_msg     VARCHAR(512),
	create_time   TIMESTAMP,
	update_time   TIMESTAMP,
	is_deleted    INT          NOT NULL DEFAULT 0
);

CREATE INDEX idx_api_log_trace ON sys_api_log (trace_id);

CREATE INDEX idx_api_log_time ON sys_api_log (create_time);

CREATE INDEX idx_api_log_slow ON sys_api_log (slow) WHERE is_deleted = 0 AND slow = 1;

COMMENT ON TABLE sys_api_log IS '访问日志（全量请求流水；慢接口 slow=1 必记不受采样影响；params 结构化递归脱敏截断）';

COMMENT ON COLUMN sys_api_log.trace_id IS '全站链路追踪号（与响应头 X-Trace-Id 一致）';

COMMENT ON COLUMN sys_api_log.title IS '接口标题（@OperationLog ＞ @Operation ＞ @Tag ＞ uri 回退链）';

COMMENT ON COLUMN sys_api_log.status IS 'HTTP 响应状态码';

COMMENT ON COLUMN sys_api_log.slow IS '慢接口标记：1 超 monitor.access-log.slow-ms';

-- 错误日志：全局未捕获异常落库，栈顶四元组精确定位 + 处理闭环（0 未处理/1 已处理/2 已忽略认领）
CREATE TABLE sys_error_log (
	id              BIGINT PRIMARY KEY,
	trace_id        VARCHAR(64),
	request_uri     VARCHAR(512),
	request_method  VARCHAR(8),
	operator        VARCHAR(64),
	tenant_id       VARCHAR(12),
	exception_class VARCHAR(512),
	message         VARCHAR(1024),
	location_class  VARCHAR(255),
	location_file   VARCHAR(255),
	location_method VARCHAR(255),
	location_line   INT,
	stacktrace      TEXT,
	status          INT          NOT NULL DEFAULT 0,
	handle_user     VARCHAR(64),
	handle_note     VARCHAR(512),
	handle_time     TIMESTAMP,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT          NOT NULL DEFAULT 0
);

CREATE INDEX idx_error_log_trace ON sys_error_log (trace_id);

CREATE INDEX idx_error_log_status ON sys_error_log (status) WHERE is_deleted = 0;

COMMENT ON TABLE sys_error_log IS '错误日志（未捕获异常；栈顶四元组定位；处理闭环 0 未处理/1 已处理/2 已忽略）';

COMMENT ON COLUMN sys_error_log.location_class IS '栈顶定位：首个 com.mugsun 业务栈帧类名（无则首帧）';

COMMENT ON COLUMN sys_error_log.stacktrace IS '完整堆栈（截断 8000）';

-- ⑤ 高频日志表查询索引（Flex 租户过滤 + id 倒序分页场景）
CREATE INDEX IF NOT EXISTS idx_oper_log_tenant_id ON sys_oper_log (tenant_id, id DESC);

CREATE INDEX IF NOT EXISTS idx_login_log_id ON sys_login_log (id DESC);

CREATE INDEX IF NOT EXISTS idx_api_log_tenant_id ON sys_api_log (tenant_id, id DESC);

-- ⑦ G85 篡改样本复原：验收期被改 IP 的操作日志记录恢复原值（record_hash 系按原值计算，复原后链验签通过）
UPDATE sys_oper_log SET ip = '0:0:0:0:0:0:0:1' WHERE id = 103432781770000138 AND ip = '9.9.9.9';

-- ========== 原 V59__login_log_ua_location.sql ==========
-- W2 登录日志增强：UA 解析（浏览器/操作系统）+ IP 归属地
-- browser/os 由登录写入时 Hutool UserAgentUtil 解析 user_agent 落列；login_location 由 ip2region 离线库解析
-- （开关 mugsun.ip2region.enabled 缺省关闭、xdb 外置，未开启/历史行一律为 NULL，列表直接展示空值）

ALTER TABLE sys_login_log ADD COLUMN browser        VARCHAR(64);

ALTER TABLE sys_login_log ADD COLUMN os             VARCHAR(64);

ALTER TABLE sys_login_log ADD COLUMN login_location VARCHAR(128);

COMMENT ON COLUMN sys_login_log.browser IS '浏览器（登录时 UA 解析落列）';

COMMENT ON COLUMN sys_login_log.os IS '操作系统（登录时 UA 解析落列）';

COMMENT ON COLUMN sys_login_log.login_location IS 'IP 归属地（ip2region 离线解析，开关关闭/内网/未命中为 NULL）';

ALTER TABLE sys_login_log ADD COLUMN grant_type VARCHAR(32);

COMMENT ON COLUMN sys_login_log.grant_type IS 'password 密码 / sms 短信 / social 社交 / refresh_token 刷新';

-- 通用日志：按级别和业务编号留下业务流水，参数里的口令类内容要隐藏
CREATE TABLE sys_usual_log (
	id          BIGINT PRIMARY KEY,
	tenant_id   VARCHAR(12),
	log_level   VARCHAR(16)  NOT NULL,
	log_id      VARCHAR(64),
	log_data    VARCHAR(1000),
	request_uri VARCHAR(255),
	method      VARCHAR(16),
	remote_ip   VARCHAR(64),
	user_agent  VARCHAR(512),
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT          NOT NULL DEFAULT 0
);

COMMENT ON TABLE sys_usual_log IS '通用日志';

COMMENT ON COLUMN sys_usual_log.log_level IS 'info 信息 / debug 调试 / warn 警告 / error 错误';

COMMENT ON COLUMN sys_usual_log.log_id IS '业务编号，例如被锁定的账号';

ALTER TABLE sys_data_audit ADD COLUMN action VARCHAR(16);

ALTER TABLE sys_data_audit ADD COLUMN http_method VARCHAR(16);

ALTER TABLE sys_data_audit ADD COLUMN request_path VARCHAR(255);

ALTER TABLE sys_data_audit ADD COLUMN client_ip VARCHAR(64);

COMMENT ON COLUMN sys_data_audit.action IS 'create 新增 / update 修改 / delete 删除';

COMMENT ON COLUMN sys_data_audit.http_method IS '触发这次变更的请求方法';

COMMENT ON COLUMN sys_data_audit.request_path IS '触发这次变更的请求路径';

COMMENT ON COLUMN sys_data_audit.client_ip IS '触发这次变更的来源地址';

-- ====================================================================
-- 原 V8__oper_log_chain_guard.sql
-- ====================================================================
-- 0.1.x：操作日志哈希链多节点防分叉（PostgreSQL / 金仓）。
-- ① 链头锁行：落库事务内 SELECT ... FOR UPDATE 串行化各实例的「读链头→写新记录」。
CREATE TABLE IF NOT EXISTS sys_oper_log_chain (
	id          INT       PRIMARY KEY,
	update_time TIMESTAMP
);

INSERT INTO sys_oper_log_chain (id, update_time)
SELECT 1, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM sys_oper_log_chain WHERE id = 1);

COMMENT ON TABLE sys_oper_log_chain IS '操作日志哈希链链头锁（单行 id=1）';

-- ② 唯一兜底：新记录 chain_prev = prev_hash，唯一索引让两条记录无法接在同一链头后。
--    历史记录保持 NULL（不回填，避免历史分叉/重复的 prev_hash 让本迁移失败；NULL 不参与唯一约束）。
ALTER TABLE sys_oper_log ADD COLUMN IF NOT EXISTS chain_prev VARCHAR(64);

COMMENT ON COLUMN sys_oper_log.chain_prev IS '链唯一兜底：新记录等于 prev_hash，历史记录为空';

CREATE UNIQUE INDEX IF NOT EXISTS uk_oper_log_chain_prev ON sys_oper_log (chain_prev);
