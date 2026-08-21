package com.exam.model;

/**
 * 学习目标实体类
 * 对应数据库 learning_goal 表
 */
public class LearningGoal {
    private int id;
    private int userId;
    private String name;
    private String description;
    private String targetDate;    // 考试日期，格式 yyyy-MM-dd
    private int isActive;         // 1=当前激活
    private String createTime;

    public LearningGoal() {}

    public LearningGoal(int id, int userId, String name, String description,
                        String targetDate, int isActive, String createTime) {
        this.id = id;
        this.userId = userId;
        this.name = name;
        this.description = description;
        this.targetDate = targetDate;
        this.isActive = isActive;
        this.createTime = createTime;
    }

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getTargetDate() { return targetDate; }
    public void setTargetDate(String targetDate) { this.targetDate = targetDate; }

    public int getIsActive() { return isActive; }
    public void setIsActive(int isActive) { this.isActive = isActive; }

    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }

    /** 距离考试还有多少天 */
    public long getDaysRemaining() {
        if (targetDate == null || targetDate.isEmpty()) return -1;
        try {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd");
            java.util.Date target = sdf.parse(targetDate);
            long diff = target.getTime() - System.currentTimeMillis();
            return diff / (1000 * 60 * 60 * 24);
        } catch (Exception e) {
            return -1;
        }
    }
}
