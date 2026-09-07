package com.exam.model;

/**
 * 学习计划实体类
 * 对应数据库 study_plan 表（每个学习目标一条活跃计划）
 */
public class StudyPlan {
    private int id;
    private int goalId;
    private int userId;
    private String title;
    private String major;        // 报考专业（用于重新生成计划）
    private String school;       // 报考院校（用于重新生成计划）
    private int dailyMinutes;    // 每日可投入时间（分钟）
    private String phasesJson;   // 阶段规划 JSON
    private String createTime;

    public StudyPlan() {}

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getGoalId() { return goalId; }
    public void setGoalId(int goalId) { this.goalId = goalId; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getMajor() { return major; }
    public void setMajor(String major) { this.major = major; }

    public String getSchool() { return school; }
    public void setSchool(String school) { this.school = school; }

    public int getDailyMinutes() { return dailyMinutes; }
    public void setDailyMinutes(int dailyMinutes) { this.dailyMinutes = dailyMinutes; }

    public String getPhasesJson() { return phasesJson; }
    public void setPhasesJson(String phasesJson) { this.phasesJson = phasesJson; }

    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }
}
