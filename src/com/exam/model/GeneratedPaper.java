package com.exam.model;

/**
 * 生成的试卷记录
 */
public class GeneratedPaper {
    private int id;
    private int userId;
    private String title;
    private String questionsJson;
    private String structureJson;
    private int questionCount;
    private String source;
    private String createTime;
    private String pinnedAt;  // NULL=未置顶, 非NULL=置顶时间

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getQuestionsJson() { return questionsJson; }
    public void setQuestionsJson(String questionsJson) { this.questionsJson = questionsJson; }

    public String getStructureJson() { return structureJson; }
    public void setStructureJson(String structureJson) { this.structureJson = structureJson; }

    public int getQuestionCount() { return questionCount; }
    public void setQuestionCount(int questionCount) { this.questionCount = questionCount; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }

    public String getPinnedAt() { return pinnedAt; }
    public void setPinnedAt(String pinnedAt) { this.pinnedAt = pinnedAt; }
}
