-- ============================================
-- v12 迁移：考研日历
-- 新增：日历事件表（官方节点勾选/备注 + 用户自定义日程）
-- ============================================

USE exam_system;

CREATE TABLE IF NOT EXISTS calendar_event (
  id          INT AUTO_INCREMENT PRIMARY KEY COMMENT '事件ID',
  user_id     INT NOT NULL COMMENT '用户ID',
  event_key   VARCHAR(64) NOT NULL COMMENT '事件唯一标识（官方节点固定 key，自定义 custom_ 前缀）',
  title       VARCHAR(200) DEFAULT '' COMMENT '标题',
  event_date  DATE DEFAULT NULL COMMENT '事件日期 yyyy-MM-dd',
  event_month VARCHAR(7) DEFAULT '' COMMENT '月份 yyyy-MM（可空）',
  category    VARCHAR(20) DEFAULT 'official' COMMENT '分类：official/exam/custom',
  is_custom   TINYINT DEFAULT 0 COMMENT '0=官方勾选/备注，1=自定义节点',
  note        VARCHAR(500) DEFAULT '' COMMENT '用户备注',
  checked     TINYINT DEFAULT 0 COMMENT '0=未完成，1=已完成',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_event_user_key (user_id, event_key),
  INDEX idx_event_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='考研日历事件表';
