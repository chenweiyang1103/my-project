package com.exam.model;

/**
 * 用户学习进度实体类
 * 对应数据库 user_progress 表
 */
public class UserProgress {
    private int id;
    private int userId;
    private String category;     // 科目/分类名
    private int totalDone;       // 已做题数
    private int totalCorrect;    // 正确题数

    public UserProgress() {}

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public int getTotalDone() { return totalDone; }
    public void setTotalDone(int totalDone) { this.totalDone = totalDone; }

    public int getTotalCorrect() { return totalCorrect; }
    public void setTotalCorrect(int totalCorrect) { this.totalCorrect = totalCorrect; }

    /** 正确率 0.0 ~ 1.0 */
    public double getAccuracy() {
        if (totalDone == 0) return 0;
        return (double) totalCorrect / totalDone;
    }
}
