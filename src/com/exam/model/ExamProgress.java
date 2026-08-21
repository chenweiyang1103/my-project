package com.exam.model;

/**
 * 考试进度（断点续考用）
 */
public class ExamProgress {
    private int id;
    private int userId;
    private String examKey;
    private String answersJson;  // JSON: {questionId: userAnswer, ...}
    private long deadline;       // 考试截止时间戳（毫秒）

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getExamKey() { return examKey; }
    public void setExamKey(String examKey) { this.examKey = examKey; }

    public String getAnswersJson() { return answersJson; }
    public void setAnswersJson(String answersJson) { this.answersJson = answersJson; }

    public long getDeadline() { return deadline; }
    public void setDeadline(long deadline) { this.deadline = deadline; }
}
