package com.exam.dao;

import com.exam.util.DBUtil;

import java.sql.*;
import java.util.*;

/**
 * 打卡记录数据访问对象
 */
public class CheckinDAO {

    /** 今日打卡 */
    public boolean checkin(int userId, int questionId, boolean isCorrect) {
        String sql = "INSERT INTO checkin (user_id, checkin_date, question_id, is_correct) VALUES (?, CURDATE(), ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            ps.setInt(2, questionId);
            ps.setInt(3, isCorrect ? 1 : 0);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            // 今天已打卡（唯一约束冲突）
            if (e.getMessage() != null && e.getMessage().contains("Duplicate")) {
                return false; // 已打卡不算错误
            }
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    /** 获取今日打卡记录（questionId, isCorrect） */
    public Map<String, Object> getTodayCheckin(int userId) {
        Map<String, Object> result = new LinkedHashMap<>();
        String sql = "SELECT question_id, is_correct FROM checkin WHERE user_id = ? AND checkin_date = CURDATE() LIMIT 1";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            if (rs.next()) {
                result.put("questionId", rs.getInt("question_id"));
                result.put("isCorrect", rs.getInt("is_correct"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return result;
    }

    /** 今日是否已打卡 */
    public boolean hasCheckedInToday(int userId) {
        String sql = "SELECT COUNT(*) FROM checkin WHERE user_id = ? AND checkin_date = CURDATE()";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            if (rs.next()) return rs.getInt(1) > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return false;
    }

    /** 连续打卡天数 */
    public int getStreak(int userId) {
        String sql = "SELECT checkin_date FROM checkin WHERE user_id = ? ORDER BY checkin_date DESC LIMIT 365";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            List<String> dates = new ArrayList<>();
            while (rs.next()) dates.add(rs.getString("checkin_date"));

            if (dates.isEmpty()) return 0;

            // 从今天开始往前数连续天数
            java.time.LocalDate today = java.time.LocalDate.now();
            int streak = 0;
            for (int i = 0; i < 365; i++) {
                String dateStr = today.minusDays(i).toString();
                if (dates.contains(dateStr)) {
                    streak++;
                } else if (i == 0) {
                    // 今天还没打卡，从昨天开始算
                    continue;
                } else {
                    break;
                }
            }
            return streak;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return 0;
    }

    /** 获取最近一年的打卡日期列表（用于热力图） */
    public List<String> getCheckinDates(int userId) {
        List<String> dates = new ArrayList<>();
        String sql = "SELECT checkin_date FROM checkin WHERE user_id = ? AND checkin_date >= DATE_SUB(CURDATE(), INTERVAL 365 DAY) ORDER BY checkin_date";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            while (rs.next()) {
                dates.add(rs.getString("checkin_date"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return dates;
    }
}
