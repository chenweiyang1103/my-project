package com.exam.dao;

import com.exam.model.Subject;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 科目数据访问对象
 */
public class SubjectDAO {

    /** 创建科目，返回新ID */
    public int create(int goalId, String name, String icon, int sortOrder) {
        String sql = "INSERT INTO subject (goal_id, name, icon, sort_order) VALUES (?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, goalId);
            ps.setString(2, name);
            ps.setString(3, icon != null ? icon : "📐");
            ps.setInt(4, sortOrder);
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

    /** 根据目标ID查所有科目 */
    public List<Subject> findByGoalId(int goalId) {
        List<Subject> list = new ArrayList<>();
        String sql = "SELECT * FROM subject WHERE goal_id = ? ORDER BY sort_order";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, goalId);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(rowToSubject(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /** 根据ID查询科目 */
    public Subject findById(int subjectId) {
        String sql = "SELECT * FROM subject WHERE id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, subjectId);
            rs = ps.executeQuery();
            if (rs.next()) return rowToSubject(rs);
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return null;
    }

    /** 自动创建科目（若不存在） */
    public int createIfNotExists(int goalId, String name, String icon, int sortOrder) {
        List<Subject> existing = findByGoalId(goalId);
        for (Subject s : existing) {
            if (s.getName().equals(name)) return s.getId();
        }
        return create(goalId, name, icon, sortOrder);
    }

    /** 根据 parent_id 查子科目 */
    public List<Subject> findByParentId(int parentId) {
        List<Subject> list = new ArrayList<>();
        String sql = "SELECT * FROM subject WHERE parent_id = ? ORDER BY sort_order";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, parentId);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(rowToSubject(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /** 创建科目（支持 parent_id） */
    public int create(int goalId, int parentId, String name, String icon, int sortOrder) {
        String sql = "INSERT INTO subject (goal_id, parent_id, name, icon, sort_order) VALUES (?, ?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, goalId);
            if (parentId > 0) {
                ps.setInt(2, parentId);
            } else {
                ps.setNull(2, java.sql.Types.INTEGER);
            }
            ps.setString(3, name);
            ps.setString(4, icon != null ? icon : "📐");
            ps.setInt(5, sortOrder);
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

    /** 自动创建普通科目（若不存在） */
    public int createIfNotExists(int goalId, int parentId, String name, String icon, int sortOrder) {
        List<Subject> existing = findByGoalId(goalId);
        for (Subject s : existing) {
            if (s.getName().equals(name)) return s.getId();
        }
        return create(goalId, parentId, name, icon, sortOrder);
    }

    /** 修改科目名称 */
    public boolean update(int subjectId, String name) {
        String sql = "UPDATE subject SET name = ? WHERE id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, name);
            ps.setInt(2, subjectId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    /** 删除科目（连同其子科目与知识点） */
    public boolean delete(int subjectId) {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            conn.setAutoCommit(false);
            // 删除子科目的知识点
            ps = conn.prepareStatement(
                "DELETE FROM knowledge_point WHERE subject_id IN (SELECT id FROM subject WHERE parent_id = ?)");
            ps.setInt(1, subjectId);
            ps.executeUpdate();
            ps.close();
            // 删除子科目
            ps = conn.prepareStatement("DELETE FROM subject WHERE parent_id = ?");
            ps.setInt(1, subjectId);
            ps.executeUpdate();
            ps.close();
            // 删除自身知识点
            ps = conn.prepareStatement("DELETE FROM knowledge_point WHERE subject_id = ?");
            ps.setInt(1, subjectId);
            ps.executeUpdate();
            ps.close();
            // 删除自身
            ps = conn.prepareStatement("DELETE FROM subject WHERE id = ?");
            ps.setInt(1, subjectId);
            int rows = ps.executeUpdate();
            conn.commit();
            return rows > 0;
        } catch (SQLException e) {
            try { if (conn != null) conn.rollback(); } catch (SQLException ex) {}
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    private Subject rowToSubject(ResultSet rs) throws SQLException {
        Subject s = new Subject();
        s.setId(rs.getInt("id"));
        s.setGoalId(rs.getInt("goal_id"));
        try {
            int pId = rs.getInt("parent_id");
            if (!rs.wasNull()) s.setParentId(pId);
        } catch (SQLException e) { /* column might not exist yet */ }
        s.setName(rs.getString("name"));
        s.setIcon(rs.getString("icon"));
        s.setSortOrder(rs.getInt("sort_order"));
        try {
            s.setProgress(rs.getInt("progress"));
        } catch (SQLException e) { /* progress 列可能还不存在 */ }
        return s;
    }

    /** 更新科目的用户自填进度（0-100） */
    public boolean updateProgress(int subjectId, int progress) {
        if (progress < 0) progress = 0;
        if (progress > 100) progress = 100;
        String sql = "UPDATE subject SET progress = ? WHERE id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, progress);
            ps.setInt(2, subjectId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }
}
