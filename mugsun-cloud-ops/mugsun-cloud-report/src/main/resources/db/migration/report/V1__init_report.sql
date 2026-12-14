-- mugsun-cloud-report 独立物理分库迁移脚本（从 mugsun-boot V1__baseline_0_2.sql 按本域表自动切片）
-- 仅在物理分库模式（SPRING_FLYWAY_ENABLED=true, SPRING_FLYWAY_LOCATIONS=classpath:db/migration/report）下执行

-- ========== 原 V12__report.sql ==========
CREATE TABLE sys_report (
	id          BIGINT       PRIMARY KEY,
	report_name VARCHAR(128) NOT NULL,
	report_key  VARCHAR(64)  NOT NULL,
	chart_type  VARCHAR(16),
	remark      VARCHAR(255),
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT          NOT NULL DEFAULT 0
);

COMMENT ON TABLE sys_report IS '报表定义';

COMMENT ON COLUMN sys_report.report_key IS '内置数据集标识（user_status/dept_user 等）';

COMMENT ON COLUMN sys_report.chart_type IS '展示类型 table/bar/pie/line';

-- ========== 原 V36__report_charts.sql ==========
ALTER TABLE sys_report ADD COLUMN charts TEXT;

COMMENT ON COLUMN sys_report.charts IS '多图表仪表盘配置 JSON：[{dataset,chartType,title}]';
