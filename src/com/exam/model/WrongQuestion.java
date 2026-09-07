package com.exam.model;

/**
 * 错题实体类
 * 记录用户答错的题目，用于错题集复习
 *
 * category 存储在错题表而非题目表，是 per-user 的：
 * - 系统自动按题型分类（单选题/判断题/…），用户不可见
 * - 后续可扩展为按知识点分类
 */
public class WrongQuestion {
    private int id;
    private int userId;
    private int questionId;
    private String userAnswer;
    private String examTime;
    private String category;      // 当前用户这道错题的分类（按题型自动归类）
    private int pinned;           // 1 = 手动加入的固定错题：答对也不自动移除，只能手动删

    // 关联的题目详情（查询时填充）
    private Question question;

    public WrongQuestion() {}

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public int getQuestionId() { return questionId; }
    public void setQuestionId(int questionId) { this.questionId = questionId; }

    public String getUserAnswer() { return userAnswer; }
    public void setUserAnswer(String userAnswer) { this.userAnswer = userAnswer; }

    public String getExamTime() { return examTime; }
    public void setExamTime(String examTime) { this.examTime = examTime; }

    public Question getQuestion() { return question; }
    public void setQuestion(Question question) { this.question = question; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public int getPinned() { return pinned; }
    public void setPinned(int pinned) { this.pinned = pinned; }
}
