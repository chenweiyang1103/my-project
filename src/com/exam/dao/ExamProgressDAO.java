package com.exam.dao;

import com.exam.model.ExamProgress;
import com.exam.util.DBUtil;
import org.json.JSONObject;

import java.sql.*;

/**
 * 考试进度 DAO — 断点续考
 */
public class ExamProgressDAO {

    /**
     * 保存或更新答题进度（upsert）
     */
    public boolean save(int userId, String examKey, String answersJson, long deadline) {
        // H2 不支持 ON DUPLICATE KEY UPDATE，改为先查后写
        if (load(userId, examKey) != null) {
            String sql = "UPDATE exam_progress SET answers_json = ?, deadline = ?, updated_at = CURRENT_TIMESTAMP " +
                         "WHERE user_id = ? AND exam_key = ?";
            Connection conn = null;
            PreparedStatement ps = null;
            try {
                conn = DBUtil.getConnection();
                ps = conn.prepareStatement(sql);
                ps.setString(1, answersJson);
                ps.setLong(2, deadline);
                ps.setInt(3, userId);
                ps.setString(4, examKey);
                return ps.executeUpdate() > 0;
            } catch (SQLException e) {
                e.printStackTrace();
                return false;
            } finally {
                close(conn, ps, null);
            }
        }
        String sql = "INSERT INTO exam_progress (user_id, exam_key, answers_json, deadline) VALUES (?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            ps.setString(2, examKey);
            ps.setString(3, answersJson);
            ps.setLong(4, deadline);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        } finally {
            close(conn, ps, null);
        }
    }

    /**
     * 根据用户ID和考试key加载进度
     */
    public ExamProgress load(int userId, String examKey) {
        String sql = "SELECT * FROM exam_progress WHERE user_id = ? AND exam_key = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            ps.setString(2, examKey);
            rs = ps.executeQuery();
            if (rs.next()) {
                return rowToProgress(rs);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            close(conn, ps, rs);
        }
        return null;
    }

    /**
     * 查找用户最近一次未完成的考试进度
     */
    public ExamProgress findLatestByUser(int userId) {
        String sql = "SELECT * FROM exam_progress WHERE user_id = ? ORDER BY updated_at DESC LIMIT 1";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            if (rs.next()) {
                return rowToProgress(rs);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            close(conn, ps, rs);
        }
        return null;
    }

    /**
     * 清除考试进度
     */
    public boolean delete(int userId, String examKey) {
        String sql = "DELETE FROM exam_progress WHERE user_id = ? AND exam_key = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            ps.setString(2, examKey);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        } finally {
            close(conn, ps, null);
        }
    }

    private ExamProgress rowToProgress(ResultSet rs) throws SQLException {
        ExamProgress p = new ExamProgress();
        p.setId(rs.getInt("id"));
        p.setUserId(rs.getInt("user_id"));
        p.setExamKey(rs.getString("exam_key"));
        p.setAnswersJson(rs.getString("answers_json"));
        p.setDeadline(rs.getLong("deadline"));
        return p;
    }

    private void close(Connection conn, PreparedStatement ps, ResultSet rs) {
        try { if (rs != null) rs.close(); } catch (SQLException ignored) {}
        try { if (ps != null) ps.close(); } catch (SQLException ignored) {}
        try { if (conn != null) conn.close(); } catch (SQLException ignored) {}
    }
}
