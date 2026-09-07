package com.exam.dao;

import com.exam.util.DBUtil;

import java.sql.*;

/**
 * 上岸幻想时刻数据访问对象（单条覆盖式：一个用户只存一条）
 * 对应 dream_moment 表：
 * 用户写下自己幻想中「上岸那一刻」的画面，保存在愿景墙展示，学不下去时给自己充电。
 */
public class DreamMomentDAO {

    /** 兜底建表（正常由 DBUtil.ensureSchema 在启动时创建） */
    public void ensureTable() {
        String sql = "CREATE TABLE IF NOT EXISTS dream_moment ("
                + "id INT AUTO_INCREMENT PRIMARY KEY,"
                + "user_id INT NOT NULL,"
                + "content VARCHAR(500) NOT NULL,"
                + "create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)";
        Connection conn = null;
        Statement stmt = null;
        try {
            conn = DBUtil.getConnection();
            stmt = conn.createStatement();
            stmt.execute(sql);
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, stmt);
        }
    }

    /** 取用户的幻想时刻文本，没有返回 "" */
    public String getContent(int userId) {
        ensureTable();
        String sql = "SELECT content FROM dream_moment WHERE user_id = ? ORDER BY id DESC LIMIT 1";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            if (rs.next()) {
                String c = rs.getString("content");
                return c != null ? c : "";
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return "";
    }

    /** 保存（覆盖式：清掉旧记录再写入；文本为空=清除） */
    public boolean save(int userId, String content) {
        ensureTable();
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            conn.setAutoCommit(false);
            ps = conn.prepareStatement("DELETE FROM dream_moment WHERE user_id = ?");
            ps.setInt(1, userId);
            ps.executeUpdate();
            ps.close();

            boolean ok = true;
            if (content != null) {
                content = content.trim();
                if (content.length() > 500) content = content.substring(0, 500);
                if (!content.isEmpty()) {
                    ps = conn.prepareStatement("INSERT INTO dream_moment (user_id, content) VALUES (?, ?)");
                    ps.setInt(1, userId);
                    ps.setString(2, content);
                    ok = ps.executeUpdate() > 0;
                }
            }
            conn.commit();
            return ok;
        } catch (SQLException e) {
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ignore) {}
            }
            e.printStackTrace();
            return false;
        } finally {
            if (conn != null) {
                try { conn.setAutoCommit(true); } catch (SQLException ignore) {}
            }
            DBUtil.close(conn, ps);
        }
    }
}
