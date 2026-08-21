-- v7 升级脚本：错题表按题型自动分类
-- 将分类字段从 question.category 迁移到 wrong_question.category（per-user）
-- 旧记录根据题型自动补充分类

-- 1. 添加 category 列（如果不存在）
ALTER TABLE wrong_question ADD COLUMN category VARCHAR(64) DEFAULT '' COMMENT '按题型自动分类' AFTER exam_time;

-- 2. 根据题型自动填充旧记录的 category
UPDATE wrong_question wq
JOIN question q ON wq.question_id = q.id
SET wq.category =
  CASE q.type
    WHEN 1 THEN '单选题'
    WHEN 2 THEN '判断题'
    WHEN 3 THEN '填空题'
    WHEN 4 THEN '多选题'
    WHEN 5 THEN '解答题'
    ELSE '其他'
  END
WHERE wq.category = '' OR wq.category IS NULL;
