-- ============================================
-- v2 升级脚本
-- 执行方式：mysql -u root -p exam_system < migrate_v2.sql
-- ============================================

-- 1. 为 score 表添加 user_id 列和 exam_detail 列
ALTER TABLE score ADD COLUMN user_id INT NOT NULL DEFAULT 0 AFTER id;
ALTER TABLE score ADD COLUMN exam_detail TEXT AFTER total_score;
ALTER TABLE score ADD INDEX idx_user_id (user_id);

-- 2. 为 user 表添加 role 列
ALTER TABLE user ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'user' COMMENT '角色' AFTER password;

-- 3. 将 admin 用户设为管理员角色
UPDATE user SET role = 'admin' WHERE username = 'admin';

-- 4. 创建错题表
CREATE TABLE IF NOT EXISTS wrong_question (
  id          INT AUTO_INCREMENT PRIMARY KEY COMMENT '记录ID',
  user_id     INT          NOT NULL COMMENT '用户ID',
  question_id INT          NOT NULL COMMENT '题目ID',
  user_answer VARCHAR(10)  DEFAULT '' COMMENT '用户提交的答案',
  exam_time   DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '答题时间',
  INDEX idx_wq_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='错题记录表';

-- 验证
DESC user;
DESC score;
DESC wrong_question;
SELECT id, username, role FROM user;
