-- v6 升级脚本：错题表去重（同一用户同一题只保留一条记录）

-- 1. 先清理已有重复数据：保留每道题最新的一条记录，删除旧的
DELETE w1 FROM wrong_question w1
INNER JOIN wrong_question w2
WHERE w1.user_id = w2.user_id
  AND w1.question_id = w2.question_id
  AND w1.id < w2.id;

-- 2. 添加唯一索引，防止以后再出现重复
ALTER TABLE wrong_question
  ADD UNIQUE INDEX idx_user_question (user_id, question_id);
