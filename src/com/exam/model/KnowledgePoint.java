package com.exam.model;

/**
 * 知识点章节实体类
 * 对应数据库 knowledge_point 表
 */
public class KnowledgePoint {
    private int id;
    private int subjectId;
    private String name;
    private int sortOrder;

    public KnowledgePoint() {}

    public KnowledgePoint(int id, int subjectId, String name, int sortOrder) {
        this.id = id;
        this.subjectId = subjectId;
        this.name = name;
        this.sortOrder = sortOrder;
    }

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getSubjectId() { return subjectId; }
    public void setSubjectId(int subjectId) { this.subjectId = subjectId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
