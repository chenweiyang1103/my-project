-- ============================================
-- ⚠️ 数据库重置脚本 - 会删除所有数据！
-- ============================================
-- 仅在需要完全清空数据库重新开始时使用
-- 日常使用请执行 init.sql（不会删除已有数据）

USE exam_system;

DROP TABLE IF EXISTS exam_progress;
DROP TABLE IF EXISTS wrong_question;
DROP TABLE IF EXISTS score;
DROP TABLE IF EXISTS question;
DROP TABLE IF EXISTS user;

-- 重置后执行 init.sql 重建表结构
SOURCE init.sql;
