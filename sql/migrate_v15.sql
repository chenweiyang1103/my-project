-- ============================================
-- v15 迁移：梦想愿景墙（dream_profile 表）
-- 保存用户自填的目标院校愿景：目标学校/专业、毕业年薪、
-- 上岸分数线、"为什么想考这里"、校园风光图。
-- 说明：H2 内嵌库由 DBUtil.ensureSchema() 内联 CREATE 自动补齐，
--       本脚本仅用于 MySQL 手工对齐。
-- ============================================

USE exam_system;

CREATE TABLE IF NOT EXISTS dream_profile (
  id INT AUTO_INCREMENT PRIMARY KEY,
  user_id INT NOT NULL,
  target_school VARCHAR(100) NOT NULL DEFAULT '' COMMENT '目标学校',
  target_major  VARCHAR(100) NOT NULL DEFAULT '' COMMENT '目标专业',
  target_salary INT NOT NULL DEFAULT 0 COMMENT '目标毕业年薪(元)',
  target_score  INT NOT NULL DEFAULT 0 COMMENT '目标分数线',
  motivation    VARCHAR(500) NOT NULL DEFAULT '' COMMENT '为什么想考这里',
  campus_image  VARCHAR(500) NOT NULL DEFAULT '' COMMENT '校园图:自定义URL 或 builtin:<场景key>',
  create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_dream_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='梦想愿景墙档案';
