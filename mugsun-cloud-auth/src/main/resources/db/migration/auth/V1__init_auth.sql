-- mugsun-cloud-auth 独立物理分库迁移脚本（从 mugsun-boot V1__baseline_0_2.sql 按本域表自动切片）
-- 仅在物理分库模式（SPRING_FLYWAY_ENABLED=true, SPRING_FLYWAY_LOCATIONS=classpath:db/migration/auth）下执行

-- ========== 原 V31__user_oauth.sql ==========
-- G53 社交登录：用户第三方账号绑定（微信/支付宝/QQ 等，回调后按 source+open_id 绑定/登录）
CREATE TABLE sys_user_oauth (
	id          BIGINT PRIMARY KEY,
	user_id     BIGINT NOT NULL,
	source      VARCHAR(32) NOT NULL,
	open_id     VARCHAR(128) NOT NULL,
	union_id    VARCHAR(128),
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_user_oauth_source_openid ON sys_user_oauth (source, open_id) WHERE is_deleted = 0;

COMMENT ON TABLE sys_user_oauth IS '用户第三方账号绑定（社交登录 source+open_id 唯一）';

-- ========== 原 V32__oauth_client.sql ==========
CREATE TABLE sys_oauth_client (
	id                    BIGINT       PRIMARY KEY,
	tenant_id             VARCHAR(12),
	name                  VARCHAR(64)  NOT NULL,
	client_id             VARCHAR(64)  NOT NULL,
	client_secret         VARCHAR(128) NOT NULL,
	grant_types           VARCHAR(128) NOT NULL DEFAULT 'client_credentials',
	scopes                VARCHAR(255),
	redirect_uri          VARCHAR(255),
	access_token_validity INT          NOT NULL DEFAULT 7200,
	status                INT          NOT NULL DEFAULT 1,
	remark                VARCHAR(255),
	create_time           TIMESTAMP,
	update_time           TIMESTAMP,
	is_deleted            INT          NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_oauth_client_id ON sys_oauth_client (client_id) WHERE is_deleted = 0;

CREATE TABLE sys_oauth_log (
	id          BIGINT       PRIMARY KEY,
	tenant_id   VARCHAR(12),
	client_id   VARCHAR(64)  NOT NULL,
	api_path    VARCHAR(255),
	scope       VARCHAR(128),
	status      INT          NOT NULL DEFAULT 1,
	ip          VARCHAR(64),
	msg         VARCHAR(255),
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT          NOT NULL DEFAULT 0
);

CREATE INDEX idx_oauth_log_client ON sys_oauth_log (client_id);

COMMENT ON TABLE sys_oauth_client IS 'OAuth2 客户端（开放平台）';

COMMENT ON COLUMN sys_oauth_client.client_id IS '客户端标识';

COMMENT ON COLUMN sys_oauth_client.client_secret IS '客户端密钥';

COMMENT ON COLUMN sys_oauth_client.grant_types IS '授权类型（逗号分隔：client_credentials,authorization_code）';

COMMENT ON COLUMN sys_oauth_client.scopes IS '可授权的接口范围（逗号分隔）';

COMMENT ON COLUMN sys_oauth_client.redirect_uri IS '授权码回调地址';

COMMENT ON COLUMN sys_oauth_client.access_token_validity IS '令牌有效期（秒）';

COMMENT ON COLUMN sys_oauth_client.status IS '状态：1启用 0停用';

COMMENT ON TABLE sys_oauth_log IS '开放接口调用日志';

COMMENT ON COLUMN sys_oauth_log.status IS '状态：1放行 0拒绝';

-- ========== 原 V56__production_hardening.sql ==========
-- V56 生产就绪加固：存量数据回填 + 唯一约束补齐 + 查询索引 + 脏数据清洗
-- 背景：15 路对抗审查发现的数据层问题集中修复（详见审查报告）。全部幂等（IF NOT EXISTS / 条件 UPDATE）。

-- ① sys_oauth_client 存量行 tenant_id 回填：G66 加列后存量为 NULL 形成「UI 不可见但仍可用」的鬼影凭据
UPDATE sys_oauth_client SET tenant_id = '000000' WHERE tenant_id IS NULL;

-- ② OAuth 客户端 redirect_uri 回填：fail-closed 改造后未登记 redirect_uri 的客户端禁止授权码模式，
--    存量两个 dev 客户端补登记前端调试回调（生产环境应改登真实客户端地址）
UPDATE sys_oauth_client SET redirect_uri = 'http://localhost:3006/#/oauth-debug'
WHERE (redirect_uri IS NULL OR redirect_uri = '') AND is_deleted = 0;
