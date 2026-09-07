package com.exam.dao;

import com.exam.model.DreamProfile;
import com.exam.util.DBUtil;

import java.sql.*;

/**
 * 梦想档案数据访问对象
 * 对应 dream_profile 表，每个用户至多一行
 */
public class DreamProfileDAO {

    /** 按用户查询梦想档案，不存在返回 null */
    public DreamProfile findByUserId(int userId) {
        String sql = "SELECT * FROM dream_profile WHERE user_id = ? LIMIT 1";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            if (rs.next()) return rowToProfile(rs);
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return null;
    }

    /**
     * 保存（存在则更新，不存在则插入）
     */
    public boolean save(DreamProfile p) {
        DreamProfile existing = findByUserId(p.getUserId());
        return existing == null ? insert(p) : update(p);
    }

    private boolean insert(DreamProfile p) {
        String sql = "INSERT INTO dream_profile " +
                "(user_id, target_school, target_major, target_salary, target_score, motivation, campus_image, favorite_cars, douyin_url) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, p.getUserId());
            ps.setString(2, p.getTargetSchool() != null ? p.getTargetSchool() : "");
            ps.setString(3, p.getTargetMajor() != null ? p.getTargetMajor() : "");
            ps.setInt(4, p.getTargetSalary());
            ps.setInt(5, p.getTargetScore());
            ps.setString(6, p.getMotivation() != null ? p.getMotivation() : "");
            ps.setString(7, p.getCampusImage() != null ? p.getCampusImage() : "");
            ps.setString(8, p.getFavoriteCars() != null ? p.getFavoriteCars() : "");
            ps.setString(9, p.getDouyinUrl() != null ? p.getDouyinUrl() : "");
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    private boolean update(DreamProfile p) {
        String sql = "UPDATE dream_profile SET target_school = ?, target_major = ?, " +
                "target_salary = ?, target_score = ?, motivation = ?, campus_image = ?, favorite_cars = ?, douyin_url = ? WHERE user_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, p.getTargetSchool() != null ? p.getTargetSchool() : "");
            ps.setString(2, p.getTargetMajor() != null ? p.getTargetMajor() : "");
            ps.setInt(3, p.getTargetSalary());
            ps.setInt(4, p.getTargetScore());
            ps.setString(5, p.getMotivation() != null ? p.getMotivation() : "");
            ps.setString(6, p.getCampusImage() != null ? p.getCampusImage() : "");
            ps.setString(7, p.getFavoriteCars() != null ? p.getFavoriteCars() : "");
            ps.setString(8, p.getDouyinUrl() != null ? p.getDouyinUrl() : "");
            ps.setInt(9, p.getUserId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    private DreamProfile rowToProfile(ResultSet rs) throws SQLException {
        DreamProfile p = new DreamProfile();
        p.setId(rs.getInt("id"));
        p.setUserId(rs.getInt("user_id"));
        p.setTargetSchool(rs.getString("target_school"));
        p.setTargetMajor(rs.getString("target_major"));
        p.setTargetSalary(rs.getInt("target_salary"));
        p.setTargetScore(rs.getInt("target_score"));
        p.setMotivation(rs.getString("motivation"));
        p.setCampusImage(rs.getString("campus_image"));
        p.setFavoriteCars(rs.getString("favorite_cars"));
        p.setDouyinUrl(rs.getString("douyin_url"));
        p.setCreateTime(rs.getString("create_time"));
        p.setUpdateTime(rs.getString("update_time"));
        return p;
    }
}
