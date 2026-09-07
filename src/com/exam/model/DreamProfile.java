package com.exam.model;

/**
 * 梦想档案实体类（愿景墙数据）
 * 对应数据库 dream_profile 表，每个用户一行
 *
 * 保存用户自己填写的目标院校愿景：
 * 目标学校/专业、毕业年薪、上岸分数线、"为什么想考这里"、校园风光图。
 */
public class DreamProfile {

    private int id;
    private int userId;
    private String targetSchool;   // 目标学校
    private String targetMajor;    // 目标专业
    private int targetSalary;      // 目标毕业年薪（元）
    private int targetScore;       // 目标分数线
    private String motivation;     // 为什么想考这里
    private String campusImage;    // 校园图：自定义URL 或 "builtin:<场景key>"，空=默认场景
    private String favoriteCars;   // 喜欢的车（逗号分隔车名；空=默认全池随机）
    private String douyinUrl;      // 抖音直达链接（用户自己填的账号/视频链接；愿景墙直接跳转不经搜索页）
    private String createTime;
    private String updateTime;

    public DreamProfile() {}

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getTargetSchool() { return targetSchool; }
    public void setTargetSchool(String targetSchool) { this.targetSchool = targetSchool; }

    public String getTargetMajor() { return targetMajor; }
    public void setTargetMajor(String targetMajor) { this.targetMajor = targetMajor; }

    public int getTargetSalary() { return targetSalary; }
    public void setTargetSalary(int targetSalary) { this.targetSalary = targetSalary; }

    public int getTargetScore() { return targetScore; }
    public void setTargetScore(int targetScore) { this.targetScore = targetScore; }

    public String getMotivation() { return motivation; }
    public void setMotivation(String motivation) { this.motivation = motivation; }

    public String getCampusImage() { return campusImage; }
    public void setCampusImage(String campusImage) { this.campusImage = campusImage; }

    public String getFavoriteCars() { return favoriteCars; }
    public void setFavoriteCars(String favoriteCars) { this.favoriteCars = favoriteCars; }

    public String getDouyinUrl() { return douyinUrl; }
    public void setDouyinUrl(String douyinUrl) { this.douyinUrl = douyinUrl; }

    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }

    public String getUpdateTime() { return updateTime; }
    public void setUpdateTime(String updateTime) { this.updateTime = updateTime; }
}
