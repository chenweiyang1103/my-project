package com.exam.dao;

import com.exam.model.GeneratedPaper;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class GeneratedPaperDAO {

    public int save(GeneratedPaper paper) {
        String sql = "INSERT INTO generated_papers (user_id, title, questions_json, structure_json, question_count, source, create_time) VALUES (?,?,?,?,?,?,CURRENT_TIMESTAMP)";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, paper.getUserId());
            ps.setString(2, paper.getTitle());
            ps.setString(3, paper.getQuestionsJson());
            ps.setString(4, paper.getStructureJson());
            ps.setInt(5, paper.getQuestionCount());
            ps.setString(6, paper.getSource() != null ? paper.getSource() : "ai_generated");
            ps.executeUpdate();
            ResultSet rs = ps.getGeneratedKeys();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public GeneratedPaper findById(int id) {
        String sql = "SELECT * FROM generated_papers WHERE id=?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return mapRow(rs);
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public List<GeneratedPaper> findByUserId(int userId) {
        List<GeneratedPaper> list = new ArrayList<>();
        String sql = "SELECT * FROM generated_papers WHERE user_id=? ORDER BY pinned_at IS NULL, pinned_at DESC, create_time DESC LIMIT 50";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    /** 分页查询试卷列表（全部） */
    public List<GeneratedPaper> findByUserIdPaginated(int userId, int offset, int limit) {
        return findByUserIdPaginated(userId, offset, limit, null);
    }

    /** 分页查询试卷列表（可按来源筛选） */
    public List<GeneratedPaper> findByUserIdPaginated(int userId, int offset, int limit, String sourceFilter) {
        List<GeneratedPaper> list = new ArrayList<>();
        String sql;
        if (sourceFilter != null && !sourceFilter.isEmpty()) {
            sql = "SELECT * FROM generated_papers WHERE user_id=? AND source=? ORDER BY pinned_at IS NULL, pinned_at DESC, create_time DESC LIMIT ? OFFSET ?";
        } else {
            sql = "SELECT * FROM generated_papers WHERE user_id=? ORDER BY pinned_at IS NULL, pinned_at DESC, create_time DESC LIMIT ? OFFSET ?";
        }
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            if (sourceFilter != null && !sourceFilter.isEmpty()) {
                ps.setString(2, sourceFilter);
                ps.setInt(3, limit);
                ps.setInt(4, offset);
            } else {
                ps.setInt(2, limit);
                ps.setInt(3, offset);
            }
            ResultSet rs = ps.executeQuery();
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    /** 统计用户试卷总数（全部） */
    public int countByUserId(int userId) {
        return countByUserId(userId, null);
    }

    /** 统计用户试卷总数（可按来源筛选） */
    public int countByUserId(int userId, String sourceFilter) {
        String sql;
        if (sourceFilter != null && !sourceFilter.isEmpty()) {
            sql = "SELECT COUNT(*) FROM generated_papers WHERE user_id=? AND source=?";
        } else {
            sql = "SELECT COUNT(*) FROM generated_papers WHERE user_id=?";
        }
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            if (sourceFilter != null && !sourceFilter.isEmpty()) {
                ps.setString(2, sourceFilter);
            }
            ResultSet rs = ps.executeQuery();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public void delete(int id) {
        String sql = "DELETE FROM generated_papers WHERE id=?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void rename(int id, String newTitle) {
        String sql = "UPDATE generated_papers SET title=? WHERE id=?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newTitle);
            ps.setInt(2, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /** 置顶：更新 pinned_at 为当前时间 */
    public void pin(int id) {
        String sql = "UPDATE generated_papers SET pinned_at=CURRENT_TIMESTAMP WHERE id=?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    /** 取消置顶 */
    public void unpin(int id) {
        String sql = "UPDATE generated_papers SET pinned_at=NULL WHERE id=?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    private GeneratedPaper mapRow(ResultSet rs) throws SQLException {
        GeneratedPaper p = new GeneratedPaper();
        p.setId(rs.getInt("id"));
        p.setUserId(rs.getInt("user_id"));
        p.setTitle(rs.getString("title"));
        p.setQuestionsJson(rs.getString("questions_json"));
        p.setStructureJson(rs.getString("structure_json"));
        p.setQuestionCount(rs.getInt("question_count"));
        // source 列是 v6 新增的，旧数据可能没有，用默认值
        try {
            p.setSource(rs.getString("source"));
        } catch (SQLException e) {
            p.setSource("ai_generated");
        }
        p.setCreateTime(rs.getString("create_time"));
        try { p.setPinnedAt(rs.getString("pinned_at")); } catch (SQLException e) { p.setPinnedAt(null); }
        return p;
    }
}
