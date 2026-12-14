-- mugsun-cloud-desk 独立物理分库迁移脚本（从 mugsun-boot V1__baseline_0_2.sql 按本域表自动切片）
-- 仅在物理分库模式（SPRING_FLYWAY_ENABLED=true, SPRING_FLYWAY_LOCATIONS=classpath:db/migration/desk）下执行

-- ========== 原 V8__notice.sql ==========
CREATE TABLE sys_notice (
	id           BIGINT       PRIMARY KEY,
	tenant_id    VARCHAR(12),
	title        VARCHAR(255) NOT NULL,
	content      TEXT,
	category     VARCHAR(16),
	is_top       INT          NOT NULL DEFAULT 0,
	release_time TIMESTAMP,
	create_time  TIMESTAMP,
	update_time  TIMESTAMP,
	is_deleted   INT          NOT NULL DEFAULT 0
);

COMMENT ON TABLE sys_notice IS '通知公告';

COMMENT ON COLUMN sys_notice.category IS 'notice 通知 / announcement 公告';

COMMENT ON COLUMN sys_notice.is_top IS '是否置顶 0 否 1 是';

-- ========== 原 V28__notice_enhance.sql ==========
-- G49 通知公告增强：可见范围 + 阅读记录/UV
ALTER TABLE sys_notice ADD COLUMN all_visible INT NOT NULL DEFAULT 1;

ALTER TABLE sys_notice ADD COLUMN view_uv     INT NOT NULL DEFAULT 0;

ALTER TABLE sys_notice ADD COLUMN view_pv     INT NOT NULL DEFAULT 0;

COMMENT ON COLUMN sys_notice.all_visible IS '1全部可见/0按范围';

COMMENT ON COLUMN sys_notice.view_uv IS '浏览用户数(去重)';

COMMENT ON COLUMN sys_notice.view_pv IS '浏览次数(累计)';

-- 可见范围（主体+关联，对齐 sys_message_user 风格）
CREATE TABLE sys_notice_scope (
	id          BIGINT PRIMARY KEY,
	notice_id   BIGINT NOT NULL,
	scope_type  INT    NOT NULL,
	scope_id    BIGINT NOT NULL,
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT    NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_notice_scope ON sys_notice_scope (notice_id, scope_type, scope_id) WHERE is_deleted = 0;

CREATE INDEX idx_notice_scope_lookup ON sys_notice_scope (scope_type, scope_id) WHERE is_deleted = 0;

COMMENT ON TABLE sys_notice_scope IS '通知可见范围（scope_type 1员工/2部门）';

-- 阅读记录（每用户一行，read_count 累加）
CREATE TABLE sys_notice_read (
	id          BIGINT PRIMARY KEY,
	notice_id   BIGINT NOT NULL,
	user_id     BIGINT NOT NULL,
	read_count  INT    NOT NULL DEFAULT 1,
	first_time  TIMESTAMP,
	last_time   TIMESTAMP,
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT    NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_notice_read ON sys_notice_read (notice_id, user_id) WHERE is_deleted = 0;

COMMENT ON TABLE sys_notice_read IS '通知阅读记录（每用户一行，read_count 累加）';

-- ========== 原 V29__workbench_shortcut.sql ==========
-- G50 首页工作台：每用户快捷入口持久化
CREATE TABLE sys_workbench_shortcut (
	id          BIGINT PRIMARY KEY,
	user_id     BIGINT NOT NULL,
	config_json TEXT,
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT    NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_workbench_shortcut_user ON sys_workbench_shortcut (user_id) WHERE is_deleted = 0;

COMMENT ON TABLE sys_workbench_shortcut IS '工作台快捷入口（每用户一行，config_json 存 [{name,path}]）';
