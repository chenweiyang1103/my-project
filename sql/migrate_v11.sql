-- ============================================
-- v11 迁移：考研学习规划
-- 新增：学习计划表 / 每日任务表
-- ============================================

USE exam_system;

-- 1. 学习计划表（每个目标一条活跃计划，阶段以 JSON 存 phases_json）
CREATE TABLE IF NOT EXISTS study_plan (
  id            INT AUTO_INCREMENT PRIMARY KEY COMMENT '计划ID',
  goal_id       INT NOT NULL COMMENT '所属学习目标ID',
  user_id       INT NOT NULL COMMENT '用户ID',
  title         VARCHAR(100) DEFAULT '' COMMENT '计划标题',
  major         VARCHAR(100) DEFAULT '' COMMENT '报考专业（用于重新生成）',
  school        VARCHAR(100) DEFAULT '' COMMENT '报考院校（用于重新生成）',
  daily_minutes INT DEFAULT 0 COMMENT '每日可投入分钟',
  phases_json   TEXT COMMENT '阶段规划JSON',
  create_time   DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_plan_goal (goal_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习计划表';

-- 2. 每日任务表（每科每天一条，含目标配额与完成数）
CREATE TABLE IF NOT EXISTS daily_task (
  id           INT AUTO_INCREMENT PRIMARY KEY COMMENT '任务ID',
  goal_id      INT NOT NULL COMMENT '所属学习目标ID',
  user_id      INT NOT NULL COMMENT '用户ID',
  plan_date    DATE NOT NULL COMMENT '计划日期',
  subject_id   INT DEFAULT NULL COMMENT '科目ID（跳转刷题用）',
  subject_name VARCHAR(50) DEFAULT '' COMMENT '科目名（冗余，计数匹配用）',
  target_count INT DEFAULT 0 COMMENT '当日目标题数',
  done_count   INT DEFAULT 0 COMMENT '已完成题数',
  UNIQUE KEY uk_task_goal_date_subject (goal_id, plan_date, subject_id),
  INDEX idx_task_goal_date (goal_id, plan_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='每日学习任务表';

-- 3. 为 subject 补充用户自填进度列（幂等）
SET @col_progress = 0;
SELECT COUNT(*) INTO @col_progress
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'exam_system' AND TABLE_NAME = 'subject' AND COLUMN_NAME = 'progress';

SET @sql = IF(@col_progress = 0,
    'ALTER TABLE subject ADD COLUMN progress INT DEFAULT 0 COMMENT ''用户自填进度0-100'' AFTER sort_order',
    'SELECT ''progress column already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
