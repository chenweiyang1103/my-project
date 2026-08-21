package com.exam.dao;

import com.exam.model.Score;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 成绩数据访问对象
 * 封装对 score 表的 CRUD 操作
 */
public class ScoreDAO {

    /**
     * 保存成绩记录（兼容有/无 user_id 列两种表结构）
     */
    public int save(Score s) {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            // 先尝试包含 user_id + exam_detail 的新格式
            try {
                String sql = "INSERT INTO score (user_id, student_name, total_score, exam_detail, exam_time) VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)";
                ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                ps.setInt(1, s.getUserId());
                ps.setString(2, s.getStudentName());
                ps.setInt(3, s.getTotalScore());
                ps.setString(4, s.getExamDetail());
            } catch (SQLException e) {
                // 旧表无新列，回退
                DBUtil.close(null, ps);
                ps = null;
                try {
                    String sql = "INSERT INTO score (user_id, student_name, total_score, exam_time) VALUES (?, ?, ?, CURRENT_TIMESTAMP)";
                    ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                    ps.setInt(1, s.getUserId());
                    ps.setString(2, s.getStudentName());
                    ps.setInt(3, s.getTotalScore());
                } catch (SQLException e2) {
                    DBUtil.close(null, ps);
                    ps = null;
                    String sql = "INSERT INTO score (student_name, total_score, exam_time) VALUES (?, ?, CURRENT_TIMESTAMP)";
                    ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                    ps.setString(1, s.getStudentName());
                    ps.setInt(2, s.getTotalScore());
                }
            }
            int rows = ps.executeUpdate();
            if (rows > 0) {
                ResultSet rs = ps.getGeneratedKeys();
                if (rs.next()) return rs.getInt(1);
            }
            return -1;
        } catch (SQLException e) {
            e.printStackTrace();
            return -1;
        } finally {
            DBUtil.close(conn, ps);
        }
    }

    /**
     * 根据ID查询单条成绩（含试卷详情）
     */
    public Score findById(int id) {
        String sql = "SELECT * FROM score WHERE id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, id);
            rs = ps.executeQuery();
            if (rs.next()) {
                return rowToScore(rs);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return null;
    }

    /**
     * 查询所有成绩，按时间倒序
     */
    public List<Score> findAll() {
        List<Score> list = new ArrayList<>();
        String sql = "SELECT * FROM score ORDER BY exam_time DESC";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(rowToScore(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /**
     * 查询指定用户的成绩列表
     */
    public List<Score> findByUserId(int userId) {
        List<Score> list = new ArrayList<>();
        String sql = "SELECT * FROM score WHERE user_id = ? ORDER BY exam_time DESC";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(rowToScore(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    // ========== 分页接口 ==========

    /** 统计全部成绩总数 */
    public int countAll() {
        String sql = "SELECT COUNT(*) FROM score";
        Connection conn = null; PreparedStatement ps = null; ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) { e.printStackTrace(); }
        finally { DBUtil.close(conn, ps, rs); }
        return 0;
    }

    /** 统计某用户成绩总数 */
    public int countByUserId(int userId) {
        String sql = "SELECT COUNT(*) FROM score WHERE user_id = ?";
        Connection conn = null; PreparedStatement ps = null; ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) { e.printStackTrace(); }
        finally { DBUtil.close(conn, ps, rs); }
        return 0;
    }

    /** 分页查询全部成绩 */
    public List<Score> findPage(int page, int pageSize) {
        List<Score> list = new ArrayList<>();
        String sql = "SELECT * FROM score ORDER BY exam_time DESC LIMIT ? OFFSET ?";
        Connection conn = null; PreparedStatement ps = null; ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, pageSize);
            ps.setInt(2, (page - 1) * pageSize);
            rs = ps.executeQuery();
            while (rs.next()) list.add(rowToScore(rs));
        } catch (SQLException e) { e.printStackTrace(); }
        finally { DBUtil.close(conn, ps, rs); }
        return list;
    }

    /** 分页查询某用户成绩 */
    public List<Score> findPageByUserId(int userId, int page, int pageSize) {
        List<Score> list = new ArrayList<>();
        String sql = "SELECT * FROM score WHERE user_id = ? ORDER BY exam_time DESC LIMIT ? OFFSET ?";
        Connection conn = null; PreparedStatement ps = null; ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            ps.setInt(2, pageSize);
            ps.setInt(3, (page - 1) * pageSize);
            rs = ps.executeQuery();
            while (rs.next()) list.add(rowToScore(rs));
        } catch (SQLException e) { e.printStackTrace(); }
        finally { DBUtil.close(conn, ps, rs); }
        return list;
    }

    /**
     * 根据ID删除成绩
     */
    public boolean delete(int id) {
        String sql = "DELETE FROM score WHERE id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        } finally {
            DBUtil.close(conn, ps);
        }
    }

    /**
     * ResultSet → Score 对象映射
     * 兼容 user_id 列存在与否两种情况
     */
    private Score rowToScore(ResultSet rs) throws SQLException {
        Score s = new Score();
        s.setId(rs.getInt("id"));
        try { s.setUserId(rs.getInt("user_id")); } catch (SQLException e) { s.setUserId(0); }
        s.setStudentName(rs.getString("student_name"));
        s.setTotalScore(rs.getInt("total_score"));
        try { s.setExamDetail(rs.getString("exam_detail")); } catch (SQLException e) { /* 旧表无此列 */ }
        s.setExamTime(rs.getString("exam_time"));
        return s;
    }
}
