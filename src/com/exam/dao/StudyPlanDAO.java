package com.exam.dao;

import com.exam.model.StudyPlan;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 学习计划数据访问对象
 */
public class StudyPlanDAO {

    /** 创建学习计划，返回新ID */
    public int create(StudyPlan plan) {
        String sql = "INSERT INTO study_plan (goal_id, user_id, title, major, school, daily_minutes, phases_json) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, plan.getGoalId());
            ps.setInt(2, plan.getUserId());
            ps.setString(3, plan.getTitle() != null ? plan.getTitle() : "");
            ps.setString(4, plan.getMajor() != null ? plan.getMajor() : "");
            ps.setString(5, plan.getSchool() != null ? plan.getSchool() : "");
            ps.setInt(6, plan.getDailyMinutes());
            ps.setString(7, plan.getPhasesJson() != null ? plan.getPhasesJson() : "");
            ps.executeUpdate();
            rs = ps.getGeneratedKeys();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return -1;
    }

    /** 查询目标对应的计划（一个目标一条） */
    public StudyPlan findByGoalId(int goalId) {
        String sql = "SELECT * FROM study_plan WHERE goal_id = ? LIMIT 1";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, goalId);
            rs = ps.executeQuery();
            if (rs.next()) return rowToPlan(rs);
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return null;
    }

    /** 删除计划（仅 study_plan 行，daily_task 由 DailyTaskDAO 负责） */
    public boolean deleteByGoalId(int goalId) {
        String sql = "DELETE FROM study_plan WHERE goal_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, goalId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    private StudyPlan rowToPlan(ResultSet rs) throws SQLException {
        StudyPlan p = new StudyPlan();
        p.setId(rs.getInt("id"));
        p.setGoalId(rs.getInt("goal_id"));
        p.setUserId(rs.getInt("user_id"));
        p.setTitle(rs.getString("title"));
        p.setMajor(rs.getString("major"));
        p.setSchool(rs.getString("school"));
        p.setDailyMinutes(rs.getInt("daily_minutes"));
        p.setPhasesJson(rs.getString("phases_json"));
        p.setCreateTime(rs.getString("create_time"));
        return p;
    }
}
