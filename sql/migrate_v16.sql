-- ============================================
-- v16 迁移：梦想档案增加「喜欢的车」字段
-- 用户勾选几辆心仪的车，愿景墙年薪具象化只从这几辆里随机；
-- 不勾则默认全车池随机。逗号分隔车名存储。
-- 说明：H2 内嵌库由 DBUtil.ensureSchema() 内联 CREATE + ALTER 自动补齐，
--       本脚本仅用于 MySQL 手工对齐。
-- ============================================

USE exam_system;

ALTER TABLE dream_profile
  ADD COLUMN favorite_cars VARCHAR(500) NOT NULL DEFAULT '' COMMENT '喜欢的车(逗号分隔车名,空=全池随机)' AFTER campus_image;
