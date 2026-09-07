-- ============================================
-- v13 迁移：编程题（type=6）
-- 为 question 表新增 6 列，承载编程题的语言/初始骨架/测试用例/参考代码/时限/内存上限
-- 说明：H2 内嵌库由 DBUtil.ensureSchema() 内联 ALTER 自动补齐，本脚本仅用于 MySQL 手工对齐。
-- ============================================

USE exam_system;

ALTER TABLE question
  ADD COLUMN language       VARCHAR(20)   NOT NULL DEFAULT ''  COMMENT '编程语言: java / python / cpp' AFTER category,
  ADD COLUMN starter_code   VARCHAR(8000) NOT NULL DEFAULT ''  COMMENT '初始代码模板（含 main / stdin 读取骨架）' AFTER language,
  ADD COLUMN test_cases     VARCHAR(8000) NOT NULL DEFAULT ''  COMMENT '测试用例 JSON 数组' AFTER starter_code,
  ADD COLUMN reference_code VARCHAR(8000) NOT NULL DEFAULT ''  COMMENT '参考实现' AFTER test_cases,
  ADD COLUMN time_limit_ms  INT           NOT NULL DEFAULT 2000 COMMENT '运行时限（毫秒）' AFTER reference_code,
  ADD COLUMN memory_limit_mb INT          NOT NULL DEFAULT 256  COMMENT '内存上限（MB）' AFTER time_limit_ms;
