package com.exam.model;

/**
 * 每日任务实体类
 * 对应数据库 daily_task 表（每科每天一条，含目标配额与完成数）
 */
public class DailyTask {
    private int id;
    private int goalId;
    private int userId;
    private String planDate;      // yyyy-MM-dd
    private int subjectId;        // 跳 aiexam?subjectId=
    private String subjectName;   // 匹配 CorrectServlet 计数
    private int targetCount;      // 目标题数
    private int doneCount;        // 已完成题数

    public DailyTask() {}

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getGoalId() { return goalId; }
    public void setGoalId(int goalId) { this.goalId = goalId; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getPlanDate() { return planDate; }
    public void setPlanDate(String planDate) { this.planDate = planDate; }

    public int getSubjectId() { return subjectId; }
    public void setSubjectId(int subjectId) { this.subjectId = subjectId; }

    public String getSubjectName() { return subjectName; }
    public void setSubjectName(String subjectName) { this.subjectName = subjectName; }

    public int getTargetCount() { return targetCount; }
    public void setTargetCount(int targetCount) { this.targetCount = targetCount; }

    public int getDoneCount() { return doneCount; }
    public void setDoneCount(int doneCount) { this.doneCount = doneCount; }

    /** 完成百分比 0~100 */
    public int getPercent() {
        if (targetCount <= 0) return doneCount > 0 ? 100 : 0;
        return Math.min(100, doneCount * 100 / targetCount);
    }
}
