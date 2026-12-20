-- ============================================================
-- 增量无损迁移脚本：为问答反馈表增加管理员处理备注字段
-- 适用于已初始化旧版数据库的环境，支持重复幂等执行
-- ============================================================
USE `knowpulse`;

SET @col_exists := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'knowpulse'
    AND TABLE_NAME = 'chat_feedback'
    AND COLUMN_NAME = 'handle_remark'
);

SET @ddl := IF(
  @col_exists = 0,
  'ALTER TABLE `chat_feedback` ADD COLUMN `handle_remark` VARCHAR(500) DEFAULT NULL COMMENT ''管理员处理说明/回复备注'' AFTER `status`;',
  'SELECT ''chat_feedback.handle_remark already exists'' AS info;'
);

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
