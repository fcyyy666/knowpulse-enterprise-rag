SET NAMES utf8mb4;
USE `knowpulse`;

-- 1. sys_user 幂等新增 department 字段与索引
SET @col_dept = (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'department'
);
SET @sql_dept = IF(@col_dept = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `department` VARCHAR(64) NOT NULL DEFAULT ''行政部'' COMMENT ''所属部门'' AFTER `role`',
  'SELECT 1'
);
PREPARE stmt FROM @sql_dept;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_dept = (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND INDEX_NAME = 'idx_sys_user_department'
);
SET @sql_idx_dept = IF(@idx_dept = 0,
  'ALTER TABLE `sys_user` ADD INDEX `idx_sys_user_department` (`department`)',
  'SELECT 1'
);
PREPARE stmt FROM @sql_idx_dept;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. kb_base 幂等新增 visibility 与 allowed_departments 字段
SET @col_vis = (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'kb_base' AND COLUMN_NAME = 'visibility'
);
SET @sql_vis = IF(@col_vis = 0,
  'ALTER TABLE `kb_base` ADD COLUMN `visibility` VARCHAR(20) NOT NULL DEFAULT ''PUBLIC'' COMMENT ''可见范围：PUBLIC全员/DEPARTMENT指定部门/ADMIN_ONLY仅管理员'' AFTER `icon`',
  'SELECT 1'
);
PREPARE stmt FROM @sql_vis;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_allowed = (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'kb_base' AND COLUMN_NAME = 'allowed_departments'
);
SET @sql_allowed = IF(@col_allowed = 0,
  'ALTER TABLE `kb_base` ADD COLUMN `allowed_departments` VARCHAR(500) DEFAULT '''' COMMENT ''授权部门列表（逗号分隔）'' AFTER `visibility`',
  'SELECT 1'
);
PREPARE stmt FROM @sql_allowed;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3. 幂等创建 chat_favorite 表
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

-- 4. 幂等创建 sys_audit_log 表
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

-- 5. 无损更新已有账号部门与知识库可见范围，并预置第 3 个研发部专属知识库
UPDATE `sys_user` SET `department` = '系统管理' WHERE `username` = 'admin';
UPDATE `sys_user` SET `department` = '行政部' WHERE `username` = 'employee';
UPDATE `kb_base` SET `visibility` = 'PUBLIC', `allowed_departments` = '' WHERE `id` IN (1, 2);

INSERT IGNORE INTO `kb_base` (`id`, `name`, `description`, `icon`, `visibility`, `allowed_departments`, `doc_count`, `chunk_count`, `creator_id`)
VALUES
  (3, '研发部核心架构与安全规范', '包含生产网关配置、微服务架构设计、密钥轮换与数据库安全规范，仅研发部与管理员可见。', 'cpu', 'DEPARTMENT', '研发部', 0, 0, 1);
