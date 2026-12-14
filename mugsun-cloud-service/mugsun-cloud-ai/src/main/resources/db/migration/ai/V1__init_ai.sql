-- mugsun-cloud-ai 独立物理分库迁移脚本（从 mugsun-boot V1__baseline_0_2.sql 按本域表自动切片）
-- 仅在物理分库模式（SPRING_FLYWAY_ENABLED=true, SPRING_FLYWAY_LOCATIONS=classpath:db/migration/ai）下执行
-- 注：vector 扩展由 01-init-split-db.sh 以 postgres 超级用户预装

-- ========== AI 模块业务表 ==========

CREATE TABLE IF NOT EXISTS ai_model (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	model_name      VARCHAR(64) NOT NULL,
	model_type      VARCHAR(16) NOT NULL,
	provider        VARCHAR(32),
	icon            VARCHAR(255),
	base_url        VARCHAR(255),
	model_code      VARCHAR(64),
	api_key         VARCHAR(512),
	secret_key      VARCHAR(512),
	dimensions      INT,
	price_input     NUMERIC(10,6),
	price_output    NUMERIC(10,6),
	params_json     TEXT,
	vision_flag     INT NOT NULL DEFAULT 0,
	activate_flag   INT NOT NULL DEFAULT 0,
	default_flag    INT NOT NULL DEFAULT 0,
	builtin_flag    INT NOT NULL DEFAULT 0,
	remark          VARCHAR(255),
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_model_tenant ON ai_model (tenant_id) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_prompt (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	name            VARCHAR(64) NOT NULL,
	category        VARCHAR(32),
	scene           VARCHAR(64),
	content         TEXT,
	variables_json  TEXT,
	version         INT NOT NULL DEFAULT 1,
	status          INT NOT NULL DEFAULT 1,
	remark          VARCHAR(255),
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_prompt_tenant ON ai_prompt (tenant_id) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_mcp_tool (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	name            VARCHAR(64) NOT NULL,
	description     VARCHAR(255),
	category        VARCHAR(32),
	transport       VARCHAR(16),
	sse_url         VARCHAR(512),
	headers_json    TEXT,
	command         TEXT,
	env_json        TEXT,
	tools_json      TEXT,
	api_key         VARCHAR(512),
	role_whitelist  VARCHAR(512),
	lock_flag       INT NOT NULL DEFAULT 0,
	default_flag    INT NOT NULL DEFAULT 0,
	status          INT NOT NULL DEFAULT 1,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ai_vector_store (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	name            VARCHAR(64) NOT NULL,
	store_type      VARCHAR(16) NOT NULL,
	host            VARCHAR(128),
	port            INT,
	database_name   VARCHAR(64),
	table_name      VARCHAR(64),
	collection      VARCHAR(64),
	db_index        INT,
	username        VARCHAR(64),
	password        VARCHAR(512),
	dimensions      INT,
	metric          VARCHAR(16),
	index_type      VARCHAR(16),
	builtin_flag    INT NOT NULL DEFAULT 0,
	remark          VARCHAR(255),
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ai_datasource (
	id                      BIGINT PRIMARY KEY,
	tenant_id               VARCHAR(12),
	name                    VARCHAR(64) NOT NULL,
	db_type                 VARCHAR(16) NOT NULL,
	driver_class            VARCHAR(128),
	jdbc_url                VARCHAR(512),
	username                VARCHAR(64),
	password                VARCHAR(512),
	read_only_flag          INT NOT NULL DEFAULT 1,
	table_whitelist         TEXT,
	pool_initial_size       INT DEFAULT 5,
	pool_max_active         INT DEFAULT 20,
	pool_max_wait           INT DEFAULT 60000,
	pool_validation_query   VARCHAR(64) DEFAULT 'SELECT 1',
	remark                  VARCHAR(255),
	create_time             TIMESTAMP,
	update_time             TIMESTAMP,
	is_deleted              INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ai_channel_bind (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	channel_code    VARCHAR(32) NOT NULL,
	template_code   VARCHAR(64),
	alias           VARCHAR(64),
	params_sample   TEXT,
	status          INT NOT NULL DEFAULT 1,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ai_app (
	id                  BIGINT PRIMARY KEY,
	tenant_id           VARCHAR(12),
	icon                VARCHAR(255),
	name                VARCHAR(64) NOT NULL,
	description         VARCHAR(200),
	app_type            VARCHAR(16) NOT NULL,
	dsl                 TEXT,
	model_id            BIGINT,
	params_json         TEXT,
	system_prompt       TEXT,
	opening_remark      TEXT,
	preset_questions    TEXT,
	share_token         VARCHAR(64),
	share_status        INT DEFAULT 0,
	status              INT NOT NULL DEFAULT 1,
	version             INT NOT NULL DEFAULT 1,
	create_time         TIMESTAMP,
	update_time         TIMESTAMP,
	is_deleted          INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ai_app_run (
	id              BIGINT PRIMARY KEY,
	app_id          BIGINT NOT NULL,
	tenant_id       VARCHAR(12),
	user_id         BIGINT,
	trace_id        VARCHAR(64),
	input_json      TEXT,
	output_json     TEXT,
	status          VARCHAR(16),
	error_code      VARCHAR(32),
	error_msg       VARCHAR(512),
	duration_ms     BIGINT,
	total_tokens    INT,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_app_run_app ON ai_app_run (app_id) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_app_node_run (
	id                  BIGINT PRIMARY KEY,
	run_id              BIGINT NOT NULL,
	node_id             VARCHAR(64),
	node_type           VARCHAR(24),
	node_name           VARCHAR(64),
	input_json          TEXT,
	output_json         TEXT,
	status              VARCHAR(16),
	error_msg           VARCHAR(512),
	duration_ms         BIGINT,
	prompt_tokens       INT,
	completion_tokens   INT,
	retry_count         INT DEFAULT 0,
	create_time         TIMESTAMP,
	update_time         TIMESTAMP,
	is_deleted          INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_app_node_run_run ON ai_app_node_run (run_id) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_session (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	user_id         BIGINT,
	title           VARCHAR(128),
	source          VARCHAR(16),
	biz_id          BIGINT,
	model_id        BIGINT,
	message_count   INT DEFAULT 0,
	total_tokens    INT DEFAULT 0,
	last_time       TIMESTAMP,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_session_user ON ai_session (tenant_id, user_id) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_message (
	id                  BIGINT PRIMARY KEY,
	session_id          BIGINT NOT NULL,
	tenant_id           VARCHAR(12),
	user_id             BIGINT,
	role                VARCHAR(16) NOT NULL,
	content             TEXT,
	think_content       TEXT,
	attachments_json    TEXT,
	model_id            BIGINT,
	prompt_tokens       INT,
	completion_tokens   INT,
	total_tokens        INT,
	amount              NUMERIC(12,6),
	ip                  VARCHAR(64),
	request_id          VARCHAR(64),
	rag_refs_json       TEXT,
	status              VARCHAR(16),
	create_time         TIMESTAMP,
	update_time         TIMESTAMP,
	is_deleted          INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_message_session ON ai_message (session_id) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_knowledge (
	id                  BIGINT PRIMARY KEY,
	tenant_id           VARCHAR(12),
	icon                VARCHAR(255),
	name                VARCHAR(64) NOT NULL,
	description         VARCHAR(200),
	vector_store_id     BIGINT,
	embedding_model_id  BIGINT,
	dimensions          INT,
	retrieval_mode      VARCHAR(16) DEFAULT 'hybrid',
	top_k               INT DEFAULT 6,
	min_score           NUMERIC(3,2) DEFAULT 0.70,
	rerank_flag         INT DEFAULT 0,
	rerank_model_id     BIGINT,
	status              INT NOT NULL DEFAULT 1,
	create_time         TIMESTAMP,
	update_time         TIMESTAMP,
	is_deleted          INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ai_knowledge_asset (
	id                  BIGINT PRIMARY KEY,
	knowledge_id        BIGINT NOT NULL,
	tenant_id           VARCHAR(12),
	file_name           VARCHAR(255),
	file_url            VARCHAR(512),
	file_size           BIGINT,
	file_type           VARCHAR(16),
	segment_type        VARCHAR(24),
	segment_length      INT,
	segment_overlap     INT,
	segment_symbol      VARCHAR(16),
	keep_format_flag    INT DEFAULT 0,
	extract_meta_flag   INT DEFAULT 0,
	clean_rule          VARCHAR(32) DEFAULT 'strip_control',
	segment_count       INT DEFAULT 0,
	vector_status       VARCHAR(16) DEFAULT 'pending',
	progress            INT DEFAULT 0,
	fail_reason         VARCHAR(512),
	vector_strategy     VARCHAR(16),
	vector_priority     VARCHAR(8),
	batch_size          INT DEFAULT 32,
	concurrency         INT DEFAULT 4,
	create_time         TIMESTAMP,
	update_time         TIMESTAMP,
	is_deleted          INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_kb_asset_kb ON ai_knowledge_asset (knowledge_id) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_knowledge_segment (
	id              BIGINT PRIMARY KEY,
	knowledge_id    BIGINT NOT NULL,
	asset_id        BIGINT,
	tenant_id       VARCHAR(12),
	seq             INT,
	content         TEXT,
	aux_content     TEXT,
	meta_json       TEXT,
	token_count     INT,
	embedding_id    VARCHAR(64),
	vector_status   VARCHAR(16),
	enabled         INT NOT NULL DEFAULT 1,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_kb_seg_kb ON ai_knowledge_segment (knowledge_id) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_dataset (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	icon            VARCHAR(255),
	name            VARCHAR(64) NOT NULL,
	description     VARCHAR(200),
	dataset_type    VARCHAR(16),
	model_id        BIGINT,
	enabled         INT NOT NULL DEFAULT 1,
	max_rows        INT DEFAULT 1000,
	timeout_ms      INT DEFAULT 30000,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ai_dataset_table (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	dataset_id      BIGINT NOT NULL,
	datasource_id   BIGINT,
	table_name      VARCHAR(64) NOT NULL,
	table_alias     VARCHAR(64),
	table_comment   VARCHAR(255),
	fields_json     TEXT,
	relations_json  TEXT,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_dataset_table_ds ON ai_dataset_table (dataset_id) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_terminology (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	name            VARCHAR(64) NOT NULL,
	term_type       VARCHAR(16),
	content         TEXT,
	synonyms        VARCHAR(512),
	remark          VARCHAR(255),
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ai_dataset_term (
	id              BIGINT PRIMARY KEY,
	dataset_id      BIGINT NOT NULL,
	terminology_id  BIGINT NOT NULL,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ai_dashboard (
	id              BIGINT PRIMARY KEY,
	dataset_id      BIGINT,
	tenant_id       VARCHAR(12),
	name            VARCHAR(64) NOT NULL,
	dashboard_type  VARCHAR(16),
	description     VARCHAR(200),
	dsl             TEXT,
	layout_mode     VARCHAR(8) DEFAULT 'auto',
	enabled         INT NOT NULL DEFAULT 1,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ai_secret (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	secret_key      VARCHAR(64) NOT NULL,
	secret_prefix   VARCHAR(12),
	scope           VARCHAR(16),
	scope_id        BIGINT,
	description     VARCHAR(128) NOT NULL,
	expire_time     TIMESTAMP,
	rate_limit      INT,
	allow_ips       VARCHAR(512),
	last_used_time  TIMESTAMP,
	used_count      BIGINT DEFAULT 0,
	status          INT NOT NULL DEFAULT 1,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_secret_prefix ON ai_secret (secret_prefix) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_bill (
	id                  BIGINT PRIMARY KEY,
	tenant_id           VARCHAR(12),
	message_id          BIGINT,
	session_id          BIGINT,
	user_id             BIGINT,
	model_id            BIGINT,
	model_name          VARCHAR(64),
	prompt_tokens       INT,
	completion_tokens   INT,
	total_tokens        INT,
	amount              NUMERIC(12,6),
	ip                  VARCHAR(64),
	biz_type            VARCHAR(16),
	call_time           TIMESTAMP,
	create_time         TIMESTAMP,
	update_time         TIMESTAMP,
	is_deleted          INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_ai_bill_tenant_time ON ai_bill (tenant_id, call_time) WHERE is_deleted = 0;

CREATE TABLE IF NOT EXISTS ai_quota (
	id              BIGINT PRIMARY KEY,
	tenant_id       VARCHAR(12),
	period          VARCHAR(8) NOT NULL,
	token_limit     BIGINT,
	amount_limit    NUMERIC(12,2),
	warn_ratio      INT DEFAULT 80,
	over_action     VARCHAR(16) DEFAULT 'reject',
	used_tokens     BIGINT DEFAULT 0,
	used_amount     NUMERIC(12,2) DEFAULT 0,
	reset_time      TIMESTAMP,
	status          INT NOT NULL DEFAULT 1,
	create_time     TIMESTAMP,
	update_time     TIMESTAMP,
	is_deleted      INT NOT NULL DEFAULT 0
);

-- 内置 pgvector 指向本库
INSERT INTO ai_vector_store (id, tenant_id, name, store_type, host, port, database_name, table_name,
	dimensions, metric, index_type, builtin_flag, remark, create_time, update_time, is_deleted)
SELECT 1095000000000000901, '000000', '内置 pgvector', 'pgvector', 'localhost', 5432, current_database(), 'vector_store',
	1536, 'COSINE', 'HNSW', 1, '系统内置，指向本服务所在库', now(), now(), 0
WHERE NOT EXISTS (SELECT 1 FROM ai_vector_store WHERE builtin_flag = 1 AND is_deleted = 0);

-- ========== 0.1 收口：V3__ai_rag_vector.sql ==========
-- AI 模块补强：知识库正文列 + 向量表
-- 有 pgvector 才建 embedding 列与 HNSW；没有扩展时表仍建成，检索回落关键词。
-- 不能在扩展失败后无条件使用 vector 类型，否则 Flyway 整次失败（basic 也会跑本脚本）。

DO $$
DECLARE
	has_vector boolean;
BEGIN
	BEGIN
		CREATE EXTENSION IF NOT EXISTS vector;
	EXCEPTION WHEN OTHERS THEN
		RAISE NOTICE 'pgvector 扩展不可用（%），向量检索将回落关键词', SQLERRM;
	END;

	SELECT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'vector') INTO has_vector;

	IF NOT EXISTS (
		SELECT 1 FROM information_schema.columns
		WHERE table_schema = current_schema()
		  AND table_name = 'ai_knowledge_asset'
		  AND column_name = 'content_text'
	) THEN
		ALTER TABLE ai_knowledge_asset ADD COLUMN content_text TEXT;
	END IF;

	IF has_vector THEN
		EXECUTE $ddl$
			CREATE TABLE IF NOT EXISTS ai_kb_vector (
				id              BIGINT PRIMARY KEY,
				tenant_id       VARCHAR(12),
				knowledge_id    BIGINT NOT NULL,
				segment_id      BIGINT NOT NULL,
				asset_id        BIGINT,
				dims            INT NOT NULL DEFAULT 768,
				embedding       vector(768),
				content_preview VARCHAR(512),
				create_time     TIMESTAMP,
				update_time     TIMESTAMP,
				is_deleted      INT NOT NULL DEFAULT 0
			)
		$ddl$;
		BEGIN
			EXECUTE 'CREATE INDEX IF NOT EXISTS idx_ai_kb_vector_hnsw ON ai_kb_vector USING hnsw (embedding vector_cosine_ops)';
		EXCEPTION WHEN OTHERS THEN
			RAISE NOTICE 'HNSW 索引未创建（%），将使用顺序扫描', SQLERRM;
		END;
	ELSE
		EXECUTE $ddl$
			CREATE TABLE IF NOT EXISTS ai_kb_vector (
				id              BIGINT PRIMARY KEY,
				tenant_id       VARCHAR(12),
				knowledge_id    BIGINT NOT NULL,
				segment_id      BIGINT NOT NULL,
				asset_id        BIGINT,
				dims            INT NOT NULL DEFAULT 768,
				content_preview VARCHAR(512),
				create_time     TIMESTAMP,
				update_time     TIMESTAMP,
				is_deleted      INT NOT NULL DEFAULT 0
			)
		$ddl$;
	END IF;

	EXECUTE 'CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_kb_vector_seg ON ai_kb_vector (segment_id) WHERE is_deleted = 0';
	EXECUTE 'CREATE INDEX IF NOT EXISTS idx_ai_kb_vector_kb ON ai_kb_vector (knowledge_id) WHERE is_deleted = 0';
END $$;
