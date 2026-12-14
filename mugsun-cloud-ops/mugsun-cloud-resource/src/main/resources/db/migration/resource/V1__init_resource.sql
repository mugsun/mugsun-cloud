-- mugsun-cloud-resource 独立物理分库迁移脚本（从 mugsun-boot V1__baseline_0_2.sql 按本域表自动切片）
-- 仅在物理分库模式（SPRING_FLYWAY_ENABLED=true, SPRING_FLYWAY_LOCATIONS=classpath:db/migration/resource）下执行

-- ========== 原 V7__attach_sms.sql ==========
CREATE TABLE sys_attach (
	id           BIGINT       PRIMARY KEY,
	tenant_id    VARCHAR(12),
	name         VARCHAR(255),
	url          VARCHAR(512),
	path         VARCHAR(255),
	filename     VARCHAR(255),
	ext          VARCHAR(32),
	content_type VARCHAR(128),
	size         BIGINT,
	platform     VARCHAR(32),
	create_time  TIMESTAMP,
	update_time  TIMESTAMP,
	is_deleted   INT          NOT NULL DEFAULT 0
);

CREATE TABLE sys_sms_code (
	id          BIGINT      PRIMARY KEY,
	phone       VARCHAR(20) NOT NULL,
	code        VARCHAR(8)  NOT NULL,
	expire_time TIMESTAMP   NOT NULL,
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT         NOT NULL DEFAULT 0
);

COMMENT ON TABLE sys_attach IS '附件登记';

COMMENT ON TABLE sys_sms_code IS '短信验证码';

COMMENT ON COLUMN sys_attach.name IS '原始文件名';

COMMENT ON COLUMN sys_attach.filename IS '存储文件名';

-- ========== 原 V13__oss_sms.sql ==========
CREATE TABLE sys_oss (
	id           BIGINT       PRIMARY KEY,
	tenant_id    VARCHAR(12),
	name         VARCHAR(64)  NOT NULL,
	oss_code     VARCHAR(32)  NOT NULL,
	category     VARCHAR(32)  NOT NULL DEFAULT 'local',
	endpoint     VARCHAR(255),
	access_key   VARCHAR(255),
	secret_key   VARCHAR(255),
	bucket_name  VARCHAR(128),
	domain       VARCHAR(255),
	storage_path VARCHAR(255),
	status       INT          NOT NULL DEFAULT 0,
	remark       VARCHAR(255),
	create_time  TIMESTAMP,
	update_time  TIMESTAMP,
	is_deleted   INT          NOT NULL DEFAULT 0
);

CREATE TABLE sys_sms (
	id          BIGINT       PRIMARY KEY,
	tenant_id   VARCHAR(12),
	name        VARCHAR(64)  NOT NULL,
	sms_code    VARCHAR(32)  NOT NULL,
	category    VARCHAR(32)  NOT NULL DEFAULT 'alibaba',
	access_key  VARCHAR(512),
	secret_key  VARCHAR(512),
	signature   VARCHAR(64),
	template_id VARCHAR(64),
	endpoint    VARCHAR(255),
	sender      VARCHAR(64),
	template_var VARCHAR(64),
	status      INT          NOT NULL DEFAULT 0,
	remark      VARCHAR(255),
	create_time TIMESTAMP,
	update_time TIMESTAMP,
	is_deleted  INT          NOT NULL DEFAULT 0
);

COMMENT ON TABLE sys_oss IS '对象存储配置';

COMMENT ON TABLE sys_sms IS '短信平台配置';

COMMENT ON COLUMN sys_oss.oss_code IS '存储平台唯一标识';

COMMENT ON COLUMN sys_oss.category IS '存储类型：local/minio/aliyun 等';

COMMENT ON COLUMN sys_oss.storage_path IS '本地存储绝对路径（local 类型用）';

COMMENT ON COLUMN sys_oss.status IS '状态：1启用 0禁用（同租户仅一个启用）';

COMMENT ON COLUMN sys_sms.sms_code IS '短信配置唯一标识';

COMMENT ON COLUMN sys_sms.category IS '供应商：alibaba/tencent 等';

COMMENT ON COLUMN sys_sms.status IS '状态：1启用 0禁用（同租户仅一个启用）';

-- 附件公私访问：public 直取 / private 需授权下载
ALTER TABLE sys_attach ADD COLUMN access VARCHAR(16) NOT NULL DEFAULT 'private';

COMMENT ON COLUMN sys_attach.access IS '访问级别：public 公开直取 / private 私有授权下载';

-- ========== 原 V37__attach_base_path.sql ==========
ALTER TABLE sys_attach ADD COLUMN base_path VARCHAR(255);

COMMENT ON COLUMN sys_attach.base_path IS '存储平台基础路径（授权流式下载定位文件用）';

-- ========== 原 V54__oss_cloud.sql ==========
-- G89 对象存储多云：分片登记（FileRecorder.saveFilePart 落库，支撑分片上传/断点续传的分片追踪与清理）
-- + 私有附件预签名下载 URL 有效期参数种子

-- 分片上传的分片登记：x-file-storage FileRecorder 语义对齐 FilePartInfo 字段，
-- upload_id 关联一次分片上传会话，完成/中止时按 upload_id 级联清理（deleteFilePartByUploadId）
CREATE TABLE sys_attach_part (
	id            BIGINT       PRIMARY KEY,
	tenant_id     VARCHAR(12),
	platform      VARCHAR(64)  NOT NULL,
	upload_id     VARCHAR(128) NOT NULL,
	e_tag         VARCHAR(255),
	part_number   INT,
	part_size     BIGINT,
	hash_info     VARCHAR(512),
	last_modified TIMESTAMP,
	create_time   TIMESTAMP,
	update_time   TIMESTAMP,
	is_deleted    INT          NOT NULL DEFAULT 0
);

CREATE INDEX idx_attach_part_upload ON sys_attach_part (upload_id) WHERE is_deleted = 0;

COMMENT ON TABLE sys_attach_part IS '附件分片登记（x-file-storage 分片上传会话的分片追踪，upload_id 级联清理）';

COMMENT ON COLUMN sys_attach_part.upload_id IS '分片上传会话标识（平台侧 multipart uploadId）';

COMMENT ON COLUMN sys_attach_part.e_tag IS '分片 ETag（completeMultipartUpload 合并凭证）';

COMMENT ON COLUMN sys_attach_part.hash_info IS '分片摘要 JSON（x-file-storage HashInfo 序列化，可空）';

-- ====================================================================
-- 原 V2__file_perm.sql
-- ====================================================================
-- 0.1.1：附件越权治理（原 B4 / PR #11 误追加进已发布 V1，现移到这里）
-- 幂等：部分开发库跑过「带 B4 的 V1」并 flyway repair 过，列/权限/授权可能已存在。

-- 附件归属：上传者用户 id（历史行为空，仅 sys:file:manage 可操作其私有文件）
ALTER TABLE sys_attach ADD COLUMN IF NOT EXISTS create_user BIGINT;

COMMENT ON COLUMN sys_attach.create_user IS '上传者用户 id';
