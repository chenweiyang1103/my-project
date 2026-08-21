-- ============================================
-- v9 迁移：考研学习平台改造
-- 新增：学习目标 / 科目 / 知识点 / 打卡
-- ============================================

USE exam_system;

-- 1. 学习目标表
CREATE TABLE IF NOT EXISTS learning_goal (
  id          INT AUTO_INCREMENT PRIMARY KEY COMMENT '目标ID',
  user_id     INT NOT NULL COMMENT '用户ID',
  name        VARCHAR(100) NOT NULL COMMENT '目标名称（如"2026考研"）',
  description VARCHAR(500) DEFAULT '' COMMENT '目标描述',
  target_date DATE DEFAULT NULL COMMENT '考试日期（用于倒计时）',
  is_active   TINYINT DEFAULT 1 COMMENT '是否当前激活',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_goal_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学习目标表';

-- 2. 科目表
CREATE TABLE IF NOT EXISTS subject (
  id         INT AUTO_INCREMENT PRIMARY KEY COMMENT '科目ID',
  goal_id    INT NOT NULL COMMENT '所属学习目标ID',
  name       VARCHAR(50) NOT NULL COMMENT '科目名称（如"高等数学"）',
  icon       VARCHAR(10) DEFAULT '📐' COMMENT '图标',
  sort_order INT DEFAULT 0 COMMENT '排序',
  INDEX idx_subject_goal (goal_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='科目表';

-- 3. 知识点章节表
CREATE TABLE IF NOT EXISTS knowledge_point (
  id         INT AUTO_INCREMENT PRIMARY KEY COMMENT '知识点ID',
  subject_id INT NOT NULL COMMENT '所属科目ID',
  name       VARCHAR(100) NOT NULL COMMENT '知识点名称（如"极限与连续"）',
  sort_order INT DEFAULT 0 COMMENT '排序',
  INDEX idx_kp_subject (subject_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识点章节表';

-- 4. 打卡记录表
CREATE TABLE IF NOT EXISTS checkin (
  id           INT AUTO_INCREMENT PRIMARY KEY COMMENT '打卡ID',
  user_id      INT NOT NULL COMMENT '用户ID',
  checkin_date DATE NOT NULL COMMENT '打卡日期',
  question_id  INT DEFAULT NULL COMMENT '当天每日一题ID',
  is_correct   TINYINT DEFAULT NULL COMMENT '是否答对 0-错 1-对',
  create_time  DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '打卡时间',
  UNIQUE KEY uk_checkin_user_date (user_id, checkin_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='打卡记录表';

-- ============================================
-- 预置考研科目数据（以408计算机考研为例）
-- ============================================

-- 示例：为测试用户预置考研目标（实际使用时由用户自行创建）
-- INSERT INTO learning_goal (user_id, name, description, target_date, is_active) VALUES
-- (1, '2026考研', '计算机408 + 数学一 + 英语一 + 政治', '2025-12-20', 1);

-- 预置科目（可在应用内通过"创建目标"自动生成）
-- INSERT INTO subject (goal_id, name, icon, sort_order) VALUES
-- (1, '高等数学', '📐', 1),
-- (1, '线性代数', '📊', 2),
-- (1, '概率论', '🎲', 3),
-- (1, '英语一', '📖', 4),
-- (1, '政治', '📰', 5),
-- (1, '数据结构', '🌲', 6),
-- (1, '操作系统', '💻', 7),
-- (1, '计算机网络', '🌐', 8),
-- (1, '计算机组成原理', '🔧', 9);

-- 预置知识点章节（高等数学为例）
-- INSERT INTO knowledge_point (subject_id, name, sort_order) VALUES
-- (1, '极限与连续', 1),
-- (1, '导数与微分', 2),
-- (1, '中值定理', 3),
-- (1, '不定积分', 4),
-- (1, '定积分', 5),
-- (1, '微分方程', 6),
-- (1, '多元函数微分学', 7),
-- (1, '重积分', 8),
-- (1, '曲线曲面积分', 9),
-- (1, '无穷级数', 10);
