package com.exam.dao;

import com.exam.model.KnowledgePoint;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 知识点章节数据访问对象
 */
public class KnowledgePointDAO {

    /** 创建知识点 */
    public int create(int subjectId, String name, int sortOrder) {
        String sql = "INSERT INTO knowledge_point (subject_id, name, sort_order) VALUES (?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, subjectId);
            ps.setString(2, name);
            ps.setInt(3, sortOrder);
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

    /** 根据科目ID查知识点 */
    public List<KnowledgePoint> findBySubjectId(int subjectId) {
        List<KnowledgePoint> list = new ArrayList<>();
        String sql = "SELECT * FROM knowledge_point WHERE subject_id = ? ORDER BY sort_order";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, subjectId);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(rowToKP(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /** 删除某科目的全部知识点 */
    public int deleteBySubjectId(int subjectId) {
        String sql = "DELETE FROM knowledge_point WHERE subject_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, subjectId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return 0;
    }

    private KnowledgePoint rowToKP(ResultSet rs) throws SQLException {
        KnowledgePoint kp = new KnowledgePoint();
        kp.setId(rs.getInt("id"));
        kp.setSubjectId(rs.getInt("subject_id"));
        kp.setName(rs.getString("name"));
        kp.setSortOrder(rs.getInt("sort_order"));
        return kp;
    }
}
