package com.exam.dao;

import com.exam.model.UserProgress;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.*;

/**
 * 用户学习进度数据访问对象
 */
public class UserProgressDAO {

    /** 更新进度（累加） */
    public void accumulate(int userId, String category, int done, int correct) {
        // H2 不支持 ON DUPLICATE KEY UPDATE，改为先查后写
        if (exists(userId, category)) {
            String sql = "UPDATE user_progress SET total_done = total_done + ?, total_correct = total_correct + ?, " +
                         "updated_at = CURRENT_TIMESTAMP WHERE user_id = ? AND category = ?";
            Connection conn = null;
            PreparedStatement ps = null;
            try {
                conn = DBUtil.getConnection();
                ps = conn.prepareStatement(sql);
                ps.setInt(1, done);
                ps.setInt(2, correct);
                ps.setInt(3, userId);
                ps.setString(4, category);
                ps.executeUpdate();
            } catch (SQLException e) {
                e.printStackTrace();
            } finally {
                DBUtil.close(conn, ps);
            }
        } else {
            String sql = "INSERT INTO user_progress (user_id, category, total_done, total_correct) VALUES (?, ?, ?, ?)";
            Connection conn = null;
            PreparedStatement ps = null;
            try {
                conn = DBUtil.getConnection();
                ps = conn.prepareStatement(sql);
                ps.setInt(1, userId);
                ps.setString(2, category);
                ps.setInt(3, done);
                ps.setInt(4, correct);
                ps.executeUpdate();
            } catch (SQLException e) {
                e.printStackTrace();
            } finally {
                DBUtil.close(conn, ps);
            }
        }
    }

    /** 判断某用户某分类是否已有进度记录 */
    private boolean exists(int userId, String category) {
        String sql = "SELECT COUNT(*) FROM user_progress WHERE user_id = ? AND category = ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, category);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1) > 0;
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return false;
    }

    /** 查用户所有分类进度 */
    public List<UserProgress> findByUserId(int userId) {
        List<UserProgress> list = new ArrayList<>();
        String sql = "SELECT * FROM user_progress WHERE user_id = ? ORDER BY total_done DESC";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            while (rs.next()) {
                UserProgress p = new UserProgress();
                p.setId(rs.getInt("id"));
                p.setUserId(rs.getInt("user_id"));
                p.setCategory(rs.getString("category"));
                p.setTotalDone(rs.getInt("total_done"));
                p.setTotalCorrect(rs.getInt("total_correct"));
                list.add(p);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /** 查用户总体统计 */
    public Map<String, Integer> getStats(int userId) {
        Map<String, Integer> stats = new LinkedHashMap<>();
        String sql = "SELECT SUM(total_done) AS total_done, SUM(total_correct) AS total_correct FROM user_progress WHERE user_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            if (rs.next()) {
                stats.put("totalDone", rs.getInt("total_done"));
                stats.put("totalCorrect", rs.getInt("total_correct"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return stats;
    }

    /** 获取薄弱分类（正确率低于 80%、且做过至少 3 道题，按正确率升序取前 3 个） */
    public List<UserProgress> getWeakCategories(int userId) {
        List<UserProgress> all = findByUserId(userId);
        // 按正确率升序，取前 3 个正确率低于 80% 的分类（满分/高分的分类不算薄弱）
        all.sort((a, b) -> Double.compare(a.getAccuracy(), b.getAccuracy()));
        List<UserProgress> result = new ArrayList<>();
        for (UserProgress p : all) {
            if (p.getTotalDone() >= 3 && p.getAccuracy() < 0.8) {
                result.add(p);
                if (result.size() >= 3) break;
            }
        }
        return result;
    }
}
