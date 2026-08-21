-- ============================================
-- 智能出题与批改系统 - 数据库初始化脚本
-- 适用: MySQL 5.7+
-- ============================================

-- 1. 创建数据库
CREATE DATABASE IF NOT EXISTS exam_system
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE exam_system;

-- ============================================
-- 2. 用户表 (user)
-- ============================================
CREATE TABLE IF NOT EXISTS user (
  id          INT AUTO_INCREMENT PRIMARY KEY COMMENT '用户ID',
  username    VARCHAR(50)  NOT NULL UNIQUE COMMENT '用户名',
  password    VARCHAR(128) NOT NULL COMMENT '密码（SHA-256 + 盐值加密）',
  role        VARCHAR(20)  NOT NULL DEFAULT 'user' COMMENT '角色: admin-管理员, user-普通用户',
  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '注册时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

-- 测试用户请通过应用的注册页面创建，密码使用 SHA-256 + 随机盐值加密存储
-- 如需手动插入，密码格式为 hex(salt):hex(sha256(salt+password))

-- ============================================
-- 3. 题目表 (question)
-- ============================================
CREATE TABLE IF NOT EXISTS question (
  id        INT AUTO_INCREMENT PRIMARY KEY COMMENT '题目ID',
  type      TINYINT     NOT NULL COMMENT '题型: 1-单选, 2-判断',
  title     VARCHAR(500) NOT NULL COMMENT '题目标题/题干',
  optionA   VARCHAR(300) DEFAULT '' COMMENT '选项A',
  optionB   VARCHAR(300) DEFAULT '' COMMENT '选项B',
  optionC   VARCHAR(300) DEFAULT '' COMMENT '选项C',
  optionD   VARCHAR(300) DEFAULT '' COMMENT '选项D',
  answer    VARCHAR(10)  NOT NULL COMMENT '正确答案 (A/B/C/D 或 对/错)',
  explanation VARCHAR(500) DEFAULT '' COMMENT '题目解析',
  score     INT          NOT NULL DEFAULT 5 COMMENT '题目分值',
  create_time DATETIME   DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='题库表';

-- ============================================
-- 4. 错题表 (wrong_question)
-- ============================================
CREATE TABLE IF NOT EXISTS wrong_question (
  id          INT AUTO_INCREMENT PRIMARY KEY COMMENT '记录ID',
  user_id     INT          NOT NULL COMMENT '用户ID',
  question_id INT          NOT NULL COMMENT '题目ID',
  user_answer VARCHAR(10)  DEFAULT '' COMMENT '用户提交的答案',
  exam_time   DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '答题时间',
  category    VARCHAR(64)  DEFAULT '' COMMENT '按题型自动分类：单选题/判断题/填空题/多选题/解答题',
  INDEX idx_user_id (user_id),
  UNIQUE INDEX idx_user_question (user_id, question_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='错题记录表';

-- ============================================
-- 5. 成绩表 (score)
-- ============================================
CREATE TABLE IF NOT EXISTS score (
  id           INT AUTO_INCREMENT PRIMARY KEY COMMENT '成绩ID',
  user_id      INT          NOT NULL COMMENT '用户ID（关联 user 表）',
  student_name VARCHAR(50)  NOT NULL COMMENT '考生姓名',
  total_score  INT          NOT NULL DEFAULT 0 COMMENT '总分',
  exam_detail  TEXT         COMMENT '完整试卷答题详情(JSON)',
  exam_time    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '考试/提交时间',
  INDEX idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成绩记录表';

-- ============================================
-- 5. 示例数据 (20道题)
-- ============================================

-- 单选题 (10道)
INSERT INTO question (type, title, optionA, optionB, optionC, optionD, answer, score) VALUES
(1, 'Java 中，哪个关键字用于实现继承？', 'implements', 'extends', 'inherit', 'using', 'B', 5),
(1, 'HTTP 协议默认端口号是？', '21', '25', '80', '443', 'C', 5),
(1, 'MySQL 中删除表中所有数据但不删除表结构的命令是？', 'DELETE', 'DROP', 'TRUNCATE', 'REMOVE', 'C', 5),
(1, 'Servlet 的生命周期不包括以下哪个阶段？', '初始化', '服务', '销毁', '编译', 'D', 5),
(1, '在 JSP 中，<%! ... %> 用于声明什么？', '局部变量', '成员变量/方法', '表达式', '注释', 'B', 5),
(1, '下列哪个不是 Java 的基本数据类型？', 'int', 'boolean', 'String', 'double', 'C', 5),
(1, 'CSS 中，以下哪个属性用于设置背景颜色？', 'color', 'bgcolor', 'background-color', 'font-color', 'C', 5),
(1, 'TCP/IP 协议栈中，传输层使用的协议是？', 'IP', 'HTTP', 'TCP', 'DNS', 'C', 5),
(1, '在 Java 中，ArrayList 属于哪个包？', 'java.lang', 'java.util', 'java.io', 'java.sql', 'B', 5),
(1, '以下哪个 SQL 子句用于筛选分组后的结果？', 'WHERE', 'GROUP BY', 'HAVING', 'ORDER BY', 'C', 5);

-- 判断题 (10道)
INSERT INTO question (type, title, optionA, optionB, optionC, optionD, answer, score) VALUES
(2, 'Java 是纯面向对象语言，没有基本数据类型。', '', '', '', '', '错', 5),
(2, 'Servlet 是运行在服务器端的 Java 程序。', '', '', '', '', '对', 5),
(2, 'JSP 最终会被编译成 Servlet 再执行。', '', '', '', '', '对', 5),
(2, 'GET 请求比 POST 请求更安全。', '', '', '', '', '错', 5),
(2, 'MySQL 中，PRIMARY KEY 约束唯一标识表中的每条记录。', '', '', '', '', '对', 5),
(2, 'CSS 中的 # 选择器用于选择 class 属性。', '', '', '', '', '错', 5),
(2, 'JDBC 是 Java 连接数据库的标准 API。', '', '', '', '', '对', 5),
(2, 'Java 中的 final 关键字修饰的类可以被继承。', '', '', '', '', '错', 5),
(2, 'HTML 中的 <br> 标签用于段落换行。', '', '', '', '', '对', 5),
(2, 'Session 是 JSP 的九大内置对象之一。', '', '', '', '', '对', 5);

-- 示例成绩数据（需 user 表存在对应 id 的用户，执行前请确认）
-- INSERT INTO score (user_id, student_name, total_score, exam_time) VALUES
-- (1, '张三', 85, '2026-06-10 10:30:00'),
-- (2, '李四', 70, '2026-06-11 14:20:00'),
-- (1, '王五', 95, '2026-06-12 09:15:00');
