package com.exam.dao;

import com.exam.model.DailyTask;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 每日任务数据访问对象
 */
public class DailyTaskDAO {

    /** 批量插入每日任务（单事务） */
    public void createBatch(List<DailyTask> tasks) {
        if (tasks == null || tasks.isEmpty()) return;
        String sql = "INSERT INTO daily_task (goal_id, user_id, plan_date, subject_id, subject_name, target_count, done_count) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            conn.setAutoCommit(false);
            ps = conn.prepareStatement(sql);
            for (DailyTask t : tasks) {
                ps.setInt(1, t.getGoalId());
                ps.setInt(2, t.getUserId());
                ps.setString(3, t.getPlanDate());
                if (t.getSubjectId() > 0) {
                    ps.setInt(4, t.getSubjectId());
                } else {
                    ps.setNull(4, Types.INTEGER);
                }
                ps.setString(5, t.getSubjectName() != null ? t.getSubjectName() : "");
                ps.setInt(6, t.getTargetCount());
                ps.setInt(7, t.getDoneCount());
                ps.addBatch();
            }
            ps.executeBatch();
            conn.commit();
        } catch (SQLException e) {
            try { if (conn != null) conn.rollback(); } catch (SQLException ex) {}
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
    }

    /** 查询某目标某天的所有任务 */
    public List<DailyTask> findByGoalIdAndDate(int goalId, String date) {
        List<DailyTask> list = new ArrayList<>();
        String sql = "SELECT * FROM daily_task WHERE goal_id = ? AND plan_date = ? ORDER BY id";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, goalId);
            ps.setString(2, date);
            rs = ps.executeQuery();
            while (rs.next()) list.add(rowToTask(rs));
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /** 查询某目标已有的完成题数：key = plan_date|subject_id → done_count（仅已完成 >0 的） */
    public Map<String, Integer> findDoneMapByGoalId(int goalId) {
        Map<String, Integer> map = new HashMap<>();
        String sql = "SELECT plan_date, subject_id, done_count FROM daily_task WHERE goal_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, goalId);
            rs = ps.executeQuery();
            while (rs.next()) {
                int done = rs.getInt("done_count");
                if (done <= 0) continue;
                String date = rs.getString("plan_date");
                int sid = rs.getInt("subject_id");
                map.put(date + "|" + sid, done);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return map;
    }

    /** 删除某目标的所有每日任务 */
    public boolean deleteByGoalId(int goalId) {
        String sql = "DELETE FROM daily_task WHERE goal_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, goalId);
            return ps.executeUpdate() >= 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    /** 累加某天某科目的完成题数（封顶到 target_count） */
    public boolean incrementDone(int goalId, String date, String subjectName, int count) {
        if (count <= 0 || subjectName == null || subjectName.isEmpty()) return false;
        String sql = "UPDATE daily_task SET done_count = LEAST(done_count + ?, target_count) " +
                "WHERE goal_id = ? AND plan_date = ? AND subject_name = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, count);
            ps.setInt(2, goalId);
            ps.setString(3, date);
            ps.setString(4, subjectName);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    /** 手动设置某任务完成题数（封顶到 target_count） */
    public boolean setDone(int taskId, int userId, int doneCount) {
        if (doneCount < 0) doneCount = 0;
        String sql = "UPDATE daily_task SET done_count = LEAST(?, target_count) WHERE id = ? AND user_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, doneCount);
            ps.setInt(2, taskId);
            ps.setInt(3, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    private DailyTask rowToTask(ResultSet rs) throws SQLException {
        DailyTask t = new DailyTask();
        t.setId(rs.getInt("id"));
        t.setGoalId(rs.getInt("goal_id"));
        t.setUserId(rs.getInt("user_id"));
        t.setPlanDate(rs.getString("plan_date"));
        int sid = rs.getInt("subject_id");
        t.setSubjectId(rs.wasNull() ? 0 : sid);
        t.setSubjectName(rs.getString("subject_name"));
        t.setTargetCount(rs.getInt("target_count"));
        t.setDoneCount(rs.getInt("done_count"));
        return t;
    }
}
