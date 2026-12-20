SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

CREATE DATABASE IF NOT EXISTS `knowpulse`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE `knowpulse`;

-- ============================================================
-- 1. 用户与角色表
-- 默认演示账号由后端 DataInitializer 启动时使用 BCrypt 自动初始化：
--   管理员：admin / admin123 (ADMIN)
--   员工：employee / 123456 (USER)
-- ============================================================
CREATE TABLE IF NOT EXISTS `sys_user` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `employee_no` VARCHAR(32) DEFAULT NULL COMMENT '企业员工工号（如 KP-1001）',
  `username` VARCHAR(64) NOT NULL COMMENT '登录用户名',
  `password_hash` VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码哈希',
  `nickname` VARCHAR(64) NOT NULL COMMENT '真实姓名',
  `job_title` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '职务/岗位',
  `email` VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
  `role` VARCHAR(20) NOT NULL DEFAULT 'USER' COMMENT '角色：USER普通员工 / ADMIN管理员',
  `department` VARCHAR(64) NOT NULL DEFAULT '行政部' COMMENT '所属部门',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 / 0禁用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_username` (`username`),
  UNIQUE KEY `uk_sys_user_employee_no` (`employee_no`),
  KEY `idx_sys_user_role_status` (`role`, `status`),
  KEY `idx_sys_user_department` (`department`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统用户表';

-- ============================================================
-- 2. 知识库分类表
-- ============================================================
CREATE TABLE IF NOT EXISTS `kb_base` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `name` VARCHAR(100) NOT NULL COMMENT '知识库名称',
  `description` VARCHAR(500) DEFAULT '' COMMENT '知识库描述',
  `icon` VARCHAR(32) DEFAULT 'folder' COMMENT '图标标识',
  `visibility` VARCHAR(20) NOT NULL DEFAULT 'PUBLIC' COMMENT '可见范围：PUBLIC全员/DEPARTMENT指定部门/ADMIN_ONLY仅管理员',
  `allowed_departments` VARCHAR(500) DEFAULT '' COMMENT '授权部门列表（逗号分隔）',
  `doc_count` INT NOT NULL DEFAULT 0 COMMENT '文档数量',
  `chunk_count` INT NOT NULL DEFAULT 0 COMMENT '切片总数',
  `creator_id` BIGINT DEFAULT NULL COMMENT '创建人用户ID',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kb_base_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识库分类表';

-- ============================================================
-- 3. 知识库文档表（MinIO 元信息与异步解析状态）
-- ============================================================
CREATE TABLE IF NOT EXISTS `kb_document` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `kb_id` BIGINT NOT NULL COMMENT '所属知识库ID',
  `file_name` VARCHAR(255) NOT NULL COMMENT '原始文件名',
  `file_type` VARCHAR(20) NOT NULL COMMENT '文件类型：pdf/docx/md/txt',
  `file_size` BIGINT NOT NULL DEFAULT 0 COMMENT '文件字节大小',
  `minio_bucket` VARCHAR(100) NOT NULL COMMENT 'MinIO 存储桶',
  `minio_object_key` VARCHAR(500) NOT NULL COMMENT 'MinIO 对象键',
  `parse_status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '解析状态：PENDING/PROCESSING/COMPLETED/FAILED',
  `chunk_count` INT NOT NULL DEFAULT 0 COMMENT '生成切片数',
  `error_msg` VARCHAR(1000) DEFAULT NULL COMMENT '解析失败错误信息',
  `uploader_id` BIGINT DEFAULT NULL COMMENT '上传人用户ID',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_kb_document_kb_id` (`kb_id`),
  KEY `idx_kb_document_status` (`parse_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识库文档表';

-- ============================================================
-- 4. 文档切片表（切片预览、关键词全文检索与引用溯源）
-- ============================================================
CREATE TABLE IF NOT EXISTS `kb_doc_chunk` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `kb_id` BIGINT NOT NULL COMMENT '所属知识库ID',
  `doc_id` BIGINT NOT NULL COMMENT '所属文档ID',
  `chunk_index` INT NOT NULL COMMENT '文档内切片序号（从0开始）',
  `content` TEXT NOT NULL COMMENT '切片文本内容',
  `char_count` INT NOT NULL DEFAULT 0 COMMENT '字符数',
  `vector_id` VARCHAR(128) DEFAULT NULL COMMENT 'Redis 向量库对应ID',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_kb_doc_chunk_doc_id` (`doc_id`, `chunk_index`),
  KEY `idx_kb_doc_chunk_kb_id` (`kb_id`),
  FULLTEXT KEY `ft_chunk_content` (`content`) WITH PARSER ngram
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='文档切片表';

-- ============================================================
-- 5. 多轮对话会话表
-- ============================================================
CREATE TABLE IF NOT EXISTS `chat_session` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `user_id` BIGINT NOT NULL COMMENT '所属用户ID',
  `kb_id` BIGINT DEFAULT NULL COMMENT '限定知识库ID，NULL表示检索全部知识库',
  `title` VARCHAR(128) NOT NULL DEFAULT '新对话' COMMENT '会话标题',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_chat_session_user_updated` (`user_id`, `updated_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对话会话表';

-- ============================================================
-- 6. 对话消息表
-- ============================================================
CREATE TABLE IF NOT EXISTS `chat_message` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `session_id` BIGINT NOT NULL COMMENT '所属会话ID',
  `user_id` BIGINT NOT NULL COMMENT '用户ID',
  `role` VARCHAR(20) NOT NULL COMMENT '角色：USER/ASSISTANT',
  `content` MEDIUMTEXT NOT NULL COMMENT '消息内容',
  `citations_json` JSON DEFAULT NULL COMMENT '引用来源 JSON 数组',
  `prompt_tokens` INT NOT NULL DEFAULT 0 COMMENT '输入 Token 数',
  `completion_tokens` INT NOT NULL DEFAULT 0 COMMENT '输出 Token 数',
  `latency_ms` INT NOT NULL DEFAULT 0 COMMENT '响应耗时（毫秒）',
  `cache_hit` TINYINT NOT NULL DEFAULT 0 COMMENT '是否命中热点缓存：1是 0否',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_chat_message_session_created` (`session_id`, `created_at`),
  KEY `idx_chat_message_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对话消息表';

-- ============================================================
-- 7. 问答评价反馈表
-- ============================================================
CREATE TABLE IF NOT EXISTS `chat_feedback` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `message_id` BIGINT NOT NULL COMMENT '被评价的助手消息ID',
  `session_id` BIGINT NOT NULL COMMENT '所属会话ID',
  `user_id` BIGINT NOT NULL COMMENT '反馈用户ID',
  `rating` TINYINT NOT NULL COMMENT '评分：1点赞 / -1点踩',
  `comment` VARCHAR(500) DEFAULT NULL COMMENT '反馈原因或建议',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '处理状态：0待处理 / 1已处理',
  `handle_remark` VARCHAR(500) DEFAULT NULL COMMENT '管理员处理说明/回复备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chat_feedback_msg_user` (`message_id`, `user_id`),
  KEY `idx_chat_feedback_status` (`status`, `rating`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='问答反馈表';

-- ============================================================
-- 8. 大模型调用与成本监控日志表
-- ============================================================
CREATE TABLE IF NOT EXISTS `api_usage_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `user_id` BIGINT DEFAULT NULL COMMENT '调用用户ID',
  `session_id` BIGINT DEFAULT NULL COMMENT '关联会话ID',
  `model_name` VARCHAR(64) NOT NULL COMMENT '模型名称（如 deepseek-chat）',
  `prompt_tokens` INT NOT NULL DEFAULT 0 COMMENT '输入 Token 数',
  `completion_tokens` INT NOT NULL DEFAULT 0 COMMENT '输出 Token 数',
  `total_tokens` INT NOT NULL DEFAULT 0 COMMENT '总 Token 数',
  `latency_ms` INT NOT NULL DEFAULT 0 COMMENT '调用耗时（毫秒）',
  `cache_hit` TINYINT NOT NULL DEFAULT 0 COMMENT '是否命中缓存：1是 0否',
  `success` TINYINT NOT NULL DEFAULT 1 COMMENT '是否成功：1成功 0失败',
  `error_msg` VARCHAR(500) DEFAULT NULL COMMENT '错误信息',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '调用时间',
  PRIMARY KEY (`id`),
  KEY `idx_api_usage_created` (`created_at`),
  KEY `idx_api_usage_user` (`user_id`),
  KEY `idx_api_usage_model` (`model_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='API调用监控日志表';

-- ============================================================
-- 9. 问答收藏表
-- ============================================================
CREATE TABLE IF NOT EXISTS `chat_favorite` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `user_id` BIGINT NOT NULL COMMENT '收藏用户ID',
  `session_id` BIGINT NOT NULL COMMENT '所属会话ID',
  `message_id` BIGINT NOT NULL COMMENT '收藏消息ID',
  `question` VARCHAR(500) NOT NULL COMMENT '对应问题摘要',
  `answer_preview` VARCHAR(1000) NOT NULL COMMENT '回答内容摘要',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chat_favorite_user_msg` (`user_id`, `message_id`),
  KEY `idx_chat_favorite_user_created` (`user_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='问答收藏表';

-- ============================================================
-- 10. 系统操作审计日志表
-- ============================================================
CREATE TABLE IF NOT EXISTS `sys_audit_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `user_id` BIGINT DEFAULT NULL COMMENT '操作用户ID',
  `username` VARCHAR(64) DEFAULT NULL COMMENT '操作用户名',
  `module` VARCHAR(32) NOT NULL COMMENT '模块：AUTH/USER/KB/DOC/CHAT',
  `action` VARCHAR(64) NOT NULL COMMENT '操作动作',
  `target_type` VARCHAR(32) DEFAULT NULL COMMENT '目标类型',
  `target_id` VARCHAR(64) DEFAULT NULL COMMENT '目标ID',
  `detail` VARCHAR(500) DEFAULT NULL COMMENT '操作详情',
  `ip` VARCHAR(64) DEFAULT NULL COMMENT '客户端IP',
  `success` TINYINT NOT NULL DEFAULT 1 COMMENT '是否成功：1成功 0失败',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (`id`),
  KEY `idx_audit_created` (`created_at`),
  KEY `idx_audit_module_action` (`module`, `action`),
  KEY `idx_audit_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统操作审计日志表';

-- ============================================================
-- 初始化示例知识库分类
-- ============================================================
INSERT IGNORE INTO `kb_base` (`id`, `name`, `description`, `icon`, `visibility`, `allowed_departments`, `doc_count`, `chunk_count`, `creator_id`)
VALUES
  (1, '员工手册与行政制度', '涵盖考勤休假、差旅报销、入转调离及办公规范等企业通用制度文档。', 'notebook', 'PUBLIC', '', 0, 0, 1),
  (2, '后端研发与运维规范', '涵盖 Java 编码规范、API 设计约定、发版流程及线上故障排查手册。', 'cpu', 'PUBLIC', '', 0, 0, 1),
  (3, '研发部核心架构与安全规范', '包含生产网关配置、微服务架构设计、密钥轮换与数据库安全规范，仅研发部与管理员可见。', 'cpu', 'DEPARTMENT', '研发部', 0, 0, 1);

SET FOREIGN_KEY_CHECKS = 1;
