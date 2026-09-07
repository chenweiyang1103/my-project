package com.exam.model;

/**
 * 科目实体类
 * 对应数据库 subject 表
 */
public class Subject {
    private int id;
    private int goalId;
    private int parentId;
    private String name;
    private String icon;
    private int sortOrder;
    private int progress;    // 用户自填进度 0-100（用于生成学习计划）

    public Subject() {}

    public Subject(int id, int goalId, String name, String icon, int sortOrder) {
        this.id = id;
        this.goalId = goalId;
        this.name = name;
        this.icon = icon;
        this.sortOrder = sortOrder;
    }

    public Subject(int id, int goalId, int parentId, String name, String icon, int sortOrder) {
        this.id = id;
        this.goalId = goalId;
        this.parentId = parentId;
        this.name = name;
        this.icon = icon;
        this.sortOrder = sortOrder;
    }

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getGoalId() { return goalId; }
    public void setGoalId(int goalId) { this.goalId = goalId; }

    public int getParentId() { return parentId; }
    public void setParentId(int parentId) { this.parentId = parentId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getIcon() { return icon != null ? icon : "📐"; }
    public void setIcon(String icon) { this.icon = icon; }

    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }

    public int getProgress() { return progress; }
    public void setProgress(int progress) { this.progress = progress; }
}
