package com.exam.model;

/**
 * 成绩实体类 (JavaBean)
 * 对应数据库 score 表
 */
public class Score {
    private int id;
    private int userId;
    private String studentName;
    private int totalScore;
    private String examDetail; // JSON：完整试卷答题详情
    private String examTime;

    // ====== 构造方法 ======
    public Score() {}

    public Score(int id, int userId, String studentName, int totalScore, String examTime) {
        this.id = id;
        this.userId = userId;
        this.studentName = studentName;
        this.totalScore = totalScore;
        this.examTime = examTime;
    }

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }

    public int getTotalScore() { return totalScore; }
    public void setTotalScore(int totalScore) { this.totalScore = totalScore; }

    public String getExamDetail() { return examDetail; }
    public void setExamDetail(String examDetail) { this.examDetail = examDetail; }

    public String getExamTime() { return examTime; }
    public void setExamTime(String examTime) { this.examTime = examTime; }
}
