-- v8: 试卷置顶功能
ALTER TABLE generated_papers ADD COLUMN pinned_at DATETIME DEFAULT NULL COMMENT '置顶时间，NULL=未置顶';
