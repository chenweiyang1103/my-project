-- v5 升级脚本：简答题 + 仿卷功能

-- 1. question 表新增字段
ALTER TABLE question
  ADD COLUMN reference_answer VARCHAR(500) DEFAULT '' COMMENT '简答题参考答案' AFTER explanation,
  ADD COLUMN exam_type TINYINT DEFAULT 1 COMMENT '试卷来源: 1-常规出题, 2-仿卷' AFTER score,
  ADD COLUMN similarity_key VARCHAR(64) DEFAULT '' COMMENT '仿卷去重用标识' AFTER exam_type;

-- 2. 更新 type 注释（1=单选, 2=判断, 3=填空, 4=多选, 5=简答题）
--    MySQL ALTER 不支持直接修改列注释，在文档中说明即可

-- 3. 试卷生成记录表
CREATE TABLE IF NOT EXISTS generated_papers (
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    title VARCHAR(255) DEFAULT '',
    questions_json LONGTEXT,
    structure_json TEXT,
    question_count INT DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
