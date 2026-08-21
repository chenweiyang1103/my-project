package com.exam.model;

/**
 * 用户实体类 (JavaBean)
 * 对应数据库 user 表
 *
 * 角色说明：
 *   admin — 管理员，可管理题库、查看所有成绩
 *   user  — 普通用户，只能做题和查看自己的成绩
 */
public class User {

    /** 管理员角色常量 */
    public static final String ROLE_ADMIN = "admin";
    /** 普通用户角色常量 */
    public static final String ROLE_USER = "user";

    private int id;
    private String username;
    private String password;
    private String role;
    private String createTime;

    // ====== 构造方法 ======
    public User() {}

    public User(int id, String username, String password, String role, String createTime) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.role = role;
        this.createTime = createTime;
    }

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getRole() { return role != null ? role : ROLE_USER; }
    public void setRole(String role) { this.role = role; }

    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }

    // ====== 便捷方法 ======
    public boolean isAdmin() {
        return ROLE_ADMIN.equals(getRole());
    }
}
