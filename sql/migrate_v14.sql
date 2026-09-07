-- ============================================
-- v14 迁移：编程题多语言支持（type=6）
-- 为 question 表新增 languages 列，承载“允许作答的编程语言”列表（逗号分隔）。
-- 说明：H2 内嵌库由 DBUtil.ensureSchema() 内联 ALTER 自动补齐，本脚本仅用于 MySQL 手工对齐。
-- ============================================

USE exam_system;

ALTER TABLE question
  ADD COLUMN languages VARCHAR(50) NOT NULL DEFAULT '' COMMENT '允许作答的语言(逗号分隔, 如 java,python,c,cpp; 空=全部)' AFTER language;
