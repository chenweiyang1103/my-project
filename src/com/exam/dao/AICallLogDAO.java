package com.exam.dao;

import com.exam.util.DBUtil;

import java.sql.*;
import java.util.*;

/**
 * AI 调用日志 DAO — 论文实验数据来源
 *
 * 用法（在 AIService 中每次调用 AI 后调用）：
 *   AICallLogDAO.log(userId, "generate", topic, model, durationMs, true, promptLen, respLen, "");
 */
public class AICallLogDAO {

    /**
     * 记录一次 AI 调用
     */
    public static void log(int userId, String callType, String topic, String model,
                           long durationMs, boolean success, int charsIn, int charsOut, String errorMsg) {
        String sql = "INSERT INTO ai_call_log (user_id, call_type, topic, model, duration_ms, success, chars_in, chars_out, error_msg) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            ps.setString(2, callType);
            ps.setString(3, topic != null && topic.length() > 200 ? topic.substring(0, 200) : topic);
            ps.setString(4, model != null && model.length() > 64 ? model.substring(0, 64) : model);
            ps.setLong(5, durationMs);
            ps.setInt(6, success ? 1 : 0);
            ps.setInt(7, charsIn);
            ps.setInt(8, charsOut);
            ps.setString(9, errorMsg != null && errorMsg.length() > 500 ? errorMsg.substring(0, 500) : errorMsg);
            ps.executeUpdate();
        } catch (SQLException e) {
            // 日志写入失败不应该影响主流程
            System.err.println("[AICallLog] 写入失败: " + e.getMessage());
        } finally {
            DBUtil.close(conn, ps);
        }
    }

    /** 获取统计数据（供论文实验章节） */
    public static Map<String, Object> getStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        String sql = "SELECT " +
                     "COUNT(*) AS total_calls, " +
                     "SUM(CASE WHEN success=1 THEN 1 ELSE 0 END) AS success_count, " +
                     "AVG(duration_ms) AS avg_ms, " +
                     "MAX(duration_ms) AS max_ms, " +
                     "AVG(chars_out) AS avg_out_chars " +
                     "FROM ai_call_log";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();
            if (rs.next()) {
                stats.put("totalCalls", rs.getInt("total_calls"));
                stats.put("successCount", rs.getInt("success_count"));
                stats.put("avgMs", Math.round(rs.getDouble("avg_ms")));
                stats.put("maxMs", rs.getInt("max_ms"));
                stats.put("avgOutChars", Math.round(rs.getDouble("avg_out_chars")));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return stats;
    }

    /** 按类型统计 */
    public static Map<String, Map<String, Object>> getStatsByType() {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        String sql = "SELECT call_type, COUNT(*) AS cnt, AVG(duration_ms) AS avg_ms, " +
                     "SUM(CASE WHEN success=1 THEN 1 ELSE 0 END) AS ok " +
                     "FROM ai_call_log GROUP BY call_type";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("count", rs.getInt("cnt"));
                m.put("avgMs", Math.round(rs.getDouble("avg_ms")));
                m.put("successCount", rs.getInt("ok"));
                result.put(rs.getString("call_type"), m);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return result;
    }

    /** 最近 N 次调用明细（诊断耗时问题用：时间/类型/模型/耗时/出入字符数/错误） */
    public static List<Map<String, Object>> getRecentCalls(int limit) {
        List<Map<String, Object>> list = new ArrayList<>();
        String sql = "SELECT call_type, topic, model, duration_ms, success, chars_in, chars_out, error_msg, create_time " +
                     "FROM ai_call_log ORDER BY id DESC LIMIT ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, limit);
            rs = ps.executeQuery();
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("callType", rs.getString("call_type"));
                m.put("topic", rs.getString("topic"));
                m.put("model", rs.getString("model"));
                m.put("durationMs", rs.getLong("duration_ms"));
                m.put("success", rs.getInt("success") == 1);
                m.put("charsIn", rs.getInt("chars_in"));
                m.put("charsOut", rs.getInt("chars_out"));
                m.put("errorMsg", rs.getString("error_msg"));
                Timestamp ts = rs.getTimestamp("create_time");
                m.put("createTime", ts != null ? new java.text.SimpleDateFormat("MM-dd HH:mm:ss").format(ts) : "");
                list.add(m);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }
}
