package com.exam.model;

/**
 * 考研日历事件实体类
 * 对应数据库 calendar_event 表
 *
 * 两类用途：
 *   1) is_custom = 0 —— 官方节点的「已完成勾选 / 备注」持久化（event_key 固定）
 *   2) is_custom = 1 —— 用户自定义节点（择校、复试等私人日程）
 */
public class CalendarEvent {
    private int id;
    private int userId;
    private String eventKey;     // 官方节点唯一标识（custom_ 前缀为自定义）
    private String title;        // 标题（官方节点用于冗余展示，自定义节点为必填）
    private String eventDate;    // 日期，格式 yyyy-MM-dd（可空）
    private String eventMonth;   // 月份，格式 yyyy-MM（可空）
    private String category;     // 分类：official / exam / custom
    private int isCustom;        // 0=官方勾选/备注，1=自定义节点
    private String note;         // 用户备注
    private int checked;         // 0=未完成，1=已完成
    private String createTime;

    public CalendarEvent() {}

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getEventKey() { return eventKey; }
    public void setEventKey(String eventKey) { this.eventKey = eventKey; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getEventDate() { return eventDate; }
    public void setEventDate(String eventDate) { this.eventDate = eventDate; }

    public String getEventMonth() { return eventMonth; }
    public void setEventMonth(String eventMonth) { this.eventMonth = eventMonth; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public int getIsCustom() { return isCustom; }
    public void setIsCustom(int isCustom) { this.isCustom = isCustom; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public int getChecked() { return checked; }
    public void setChecked(int checked) { this.checked = checked; }

    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }
}
