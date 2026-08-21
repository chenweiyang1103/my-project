-- v4 升级脚本：考试计时与断点续考
-- 新增 exam_progress 表，用于保存考试中途的答题进度

-- 考试进度表（断点续考）
CREATE TABLE IF NOT EXISTS exam_progress (
  id           INT AUTO_INCREMENT PRIMARY KEY COMMENT '记录ID',
  user_id      INT          NOT NULL COMMENT '用户ID',
  exam_key     VARCHAR(64)  NOT NULL COMMENT '考试唯一标识（UUID）',
  answers_json TEXT         COMMENT '答题进度 JSON: {questionId: userAnswer, ...}',
  deadline     BIGINT       DEFAULT 0 COMMENT '考试截止时间戳（毫秒）',
  created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_user_exam (user_id, exam_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考试进度表（断点续考）';
