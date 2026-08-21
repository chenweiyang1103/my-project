-- ============================================
-- v10 迁移：408科目分组 & 每日一题科目选择
-- ============================================

USE exam_system;

-- 1. 添加 parent_id 列（如果还不存在）
SET @col_exists = 0;
SELECT COUNT(*) INTO @col_exists
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'exam_system' AND TABLE_NAME = 'subject' AND COLUMN_NAME = 'parent_id';

SET @sql = IF(@col_exists = 0,
    'ALTER TABLE subject ADD COLUMN parent_id INT DEFAULT NULL COMMENT ''父科目ID'' AFTER goal_id, ADD INDEX idx_subject_parent (parent_id)',
    'SELECT ''parent_id column already exists'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. 修复已有数据：为每个 goal 下的 408 相关科目创建父科目
-- 先创建 408 父科目（如果还不存在）
INSERT INTO subject (goal_id, parent_id, name, icon, sort_order)
SELECT DISTINCT s.goal_id, NULL, '408计算机专业基础', '💻',
    COALESCE((SELECT MAX(s2.sort_order) FROM subject s2 WHERE s2.goal_id = s.goal_id), 0) + 1
FROM subject s
WHERE s.name IN ('数据结构','操作系统','计算机网络','计算机组成原理')
  AND s.parent_id IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM subject s3
      WHERE s3.goal_id = s.goal_id AND s3.name = '408计算机专业基础'
  );

-- 3. 将已有 408 子科目关联到父科目
UPDATE subject child
JOIN subject parent ON child.goal_id = parent.goal_id AND parent.name = '408计算机专业基础'
SET child.parent_id = parent.id
WHERE child.name IN ('数据结构','操作系统','计算机网络','计算机组成原理')
  AND child.parent_id IS NULL;
