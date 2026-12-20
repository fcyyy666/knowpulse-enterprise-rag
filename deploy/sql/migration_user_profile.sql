SET NAMES utf8mb4;
USE `knowpulse`;

-- 幂等添加 employee_no 与 job_title 字段
SET @col_emp_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'employee_no'
);
SET @sql_emp := IF(@col_emp_exists = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `employee_no` VARCHAR(32) DEFAULT NULL COMMENT ''企业员工工号（如 KP-1001）'' AFTER `id`',
  'SELECT 1');
PREPARE stmt_emp FROM @sql_emp;
EXECUTE stmt_emp;
DEALLOCATE PREPARE stmt_emp;

SET @col_job_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'job_title'
);
SET @sql_job := IF(@col_job_exists = 0,
  'ALTER TABLE `sys_user` ADD COLUMN `job_title` VARCHAR(64) NOT NULL DEFAULT '''' COMMENT ''职务/岗位'' AFTER `nickname`',
  'SELECT 1');
PREPARE stmt_job FROM @sql_job;
EXECUTE stmt_job;
DEALLOCATE PREPARE stmt_job;

-- 幂等添加 employee_no 唯一索引
SET @idx_emp_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND INDEX_NAME = 'uk_sys_user_employee_no'
);
SET @sql_idx := IF(@idx_emp_exists = 0,
  'ALTER TABLE `sys_user` ADD UNIQUE KEY `uk_sys_user_employee_no` (`employee_no`)',
  'SELECT 1');
PREPARE stmt_idx FROM @sql_idx;
EXECUTE stmt_idx;
DEALLOCATE PREPARE stmt_idx;

-- 清洗 12 个预置演示账号为纯姓名 + 企业工号 + 真实职务
UPDATE `sys_user` SET `employee_no` = 'KP-1001', `nickname` = '系统管理员', `job_title` = '平台超级管理员' WHERE `username` = 'admin';
UPDATE `sys_user` SET `employee_no` = 'KP-1002', `nickname` = '张明', `job_title` = '行政专员' WHERE `username` = 'employee';
UPDATE `sys_user` SET `employee_no` = 'KP-1003', `nickname` = '周琳', `job_title` = '行政主管' WHERE `username` = 'adm_zhou';
UPDATE `sys_user` SET `employee_no` = 'KP-1004', `nickname` = '吴磊', `job_title` = 'IT资产管理员' WHERE `username` = 'adm_wu';
UPDATE `sys_user` SET `employee_no` = 'KP-1005', `nickname` = '李华', `job_title` = '高级Java开发工程师' WHERE `username` = 'dev_li';
UPDATE `sys_user` SET `employee_no` = 'KP-1006', `nickname` = '陈涛', `job_title` = 'Java架构师' WHERE `username` = 'dev_chen';
UPDATE `sys_user` SET `employee_no` = 'KP-1007', `nickname` = '徐佳', `job_title` = 'SRE运维工程师' WHERE `username` = 'dev_xu';
UPDATE `sys_user` SET `employee_no` = 'KP-1008', `nickname` = '王芳', `job_title` = '资深HRBP' WHERE `username` = 'hr_wang';
UPDATE `sys_user` SET `employee_no` = 'KP-1009', `nickname` = '林悦', `job_title` = '招聘经理' WHERE `username` = 'hr_lin';
UPDATE `sys_user` SET `employee_no` = 'KP-1010', `nickname` = '孙强', `job_title` = '薪酬专员' WHERE `username` = 'hr_sun_left';
UPDATE `sys_user` SET `employee_no` = 'KP-1011', `nickname` = '赵敏', `job_title` = '财务经理' WHERE `username` = 'fin_zhao';
UPDATE `sys_user` SET `employee_no` = 'KP-1012', `nickname` = '钱程', `job_title` = '费用会计' WHERE `username` = 'fin_qian';

-- 其余注册用户兜底补全工号与默认职务
UPDATE `sys_user`
SET `employee_no` = CONCAT('KP-', 1000 + `id`)
WHERE `employee_no` IS NULL OR `employee_no` = '';

UPDATE `sys_user`
SET `job_title` = IF(`role` = 'ADMIN', '平台系统管理员', '员工')
WHERE `job_title` IS NULL OR `job_title` = '';
