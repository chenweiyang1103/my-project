package com.exam.dao;

import com.exam.model.Question;
import com.exam.model.WrongQuestion;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 错题数据访问对象
 */
public class WrongQuestionDAO {

    public void save(WrongQuestion wq) {
        // H2 不支持 ON DUPLICATE KEY UPDATE，改为先查后写
        // userAnswer 为 null 表示"不改动已记录的答案"（如手动加入错题本时保留原作答）
        // pinned=1 表示手动固定：已存在时只升不降（自动记录不会把手动固定错题降级）
        boolean keepAnswer = wq.getUserAnswer() == null;
        if (existsByUserAndQuestion(wq.getUserId(), wq.getQuestionId())) {
            String sql = keepAnswer
                    ? "UPDATE wrong_question SET exam_time = CURRENT_TIMESTAMP, category = ?, " +
                      "pinned = CASE WHEN ? = 1 THEN 1 ELSE pinned END " +
                      "WHERE user_id = ? AND question_id = ?"
                    : "UPDATE wrong_question SET user_answer = ?, exam_time = CURRENT_TIMESTAMP, category = ?, " +
                      "pinned = CASE WHEN ? = 1 THEN 1 ELSE pinned END " +
                      "WHERE user_id = ? AND question_id = ?";
            try (Connection conn = DBUtil.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                if (!keepAnswer) {
                    ps.setString(1, wq.getUserAnswer());
                    ps.setString(2, wq.getCategory() != null ? wq.getCategory() : "");
                    ps.setInt(3, wq.getPinned());
                    ps.setInt(4, wq.getUserId());
                    ps.setInt(5, wq.getQuestionId());
                } else {
                    ps.setString(1, wq.getCategory() != null ? wq.getCategory() : "");
                    ps.setInt(2, wq.getPinned());
                    ps.setInt(3, wq.getUserId());
                    ps.setInt(4, wq.getQuestionId());
                }
                ps.executeUpdate();
            } catch (SQLException e) {
                System.err.println("[WrongQuestionDAO] 更新错题失败: " + e.getMessage());
            }
        } else {
            String sql = "INSERT INTO wrong_question (user_id, question_id, user_answer, exam_time, category, pinned) " +
                         "VALUES (?, ?, ?, CURRENT_TIMESTAMP, ?, ?)";
            try (Connection conn = DBUtil.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, wq.getUserId());
                ps.setInt(2, wq.getQuestionId());
                ps.setString(3, wq.getUserAnswer() != null ? wq.getUserAnswer() : "");
                ps.setString(4, wq.getCategory() != null ? wq.getCategory() : "");
                ps.setInt(5, wq.getPinned());
                ps.executeUpdate();
            } catch (SQLException e) {
                System.err.println("[WrongQuestionDAO] 保存错题失败: " + e.getMessage());
            }
        }
    }

    public List<WrongQuestion> findByUserId(int userId) {
        return findPageByUserId(userId, 1, Integer.MAX_VALUE);
    }

    public int countByUserId(int userId) {
        String sql = "SELECT COUNT(*) FROM wrong_question WHERE user_id = ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    public List<WrongQuestion> findPageByUserId(int userId, int page, int pageSize) {
        List<WrongQuestion> list = new ArrayList<>();
        String sql = "SELECT wq.*, q.type, q.title, q.optionA, q.optionB, q.optionC, q.optionD, " +
                     "q.answer, q.explanation, q.score, q.category AS q_category, q.reference_code " +
                     "FROM wrong_question wq " +
                     "LEFT JOIN question q ON wq.question_id = q.id " +
                     "WHERE wq.user_id = ? " +
                     "ORDER BY wq.exam_time DESC LIMIT ? OFFSET ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, pageSize);
            ps.setInt(3, (page - 1) * pageSize);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapWQ(rs));
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }

    private WrongQuestion mapWQ(ResultSet rs) throws SQLException {
        WrongQuestion wq = new WrongQuestion();
        wq.setId(rs.getInt("id"));
        wq.setUserId(rs.getInt("user_id"));
        wq.setQuestionId(rs.getInt("question_id"));
        wq.setUserAnswer(rs.getString("user_answer"));
        wq.setExamTime(rs.getString("exam_time"));
        wq.setCategory(rs.getString("category"));
        Question q = new Question();
        q.setId(rs.getInt("question_id"));
        int t = rs.getInt("type");
        if (rs.wasNull()) {
            q.setType(0); q.setTitle("(题目缺失)"); q.setOptionA(""); q.setOptionB("");
            q.setOptionC(""); q.setOptionD(""); q.setAnswer("?"); q.setExplanation(""); q.setCategory(""); q.setScore(0);
        } else {
            q.setType(t);
            String s = rs.getString("title"); q.setTitle(s != null ? s : "");
            s = rs.getString("optionA"); q.setOptionA(s != null ? s : "");
            s = rs.getString("optionB"); q.setOptionB(s != null ? s : "");
            s = rs.getString("optionC"); q.setOptionC(s != null ? s : "");
            s = rs.getString("optionD"); q.setOptionD(s != null ? s : "");
            s = rs.getString("answer"); q.setAnswer(s != null ? s : "");
            s = rs.getString("explanation"); q.setExplanation(s != null ? s : "");
            q.setScore(rs.getInt("score"));
            s = rs.getString("q_category"); q.setCategory(s != null ? s : "");
            s = rs.getString("reference_code"); q.setReferenceCode(s != null ? s : "");
        }
        wq.setQuestion(q);
        return wq;
    }

    public int countByUserIdAndCategory(int userId, String category) {
        String sql = "SELECT COUNT(*) FROM wrong_question WHERE user_id = ? AND category = ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, category);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    public List<WrongQuestion> findPageByUserIdAndCategory(int userId, String category, int page, int pageSize) {
        List<WrongQuestion> list = new ArrayList<>();
        String sql = "SELECT wq.*, q.type, q.title, q.optionA, q.optionB, q.optionC, q.optionD, " +
                     "q.answer, q.explanation, q.score, q.category AS q_category, q.reference_code " +
                     "FROM wrong_question wq " +
                     "LEFT JOIN question q ON wq.question_id = q.id " +
                     "WHERE wq.user_id = ? AND wq.category = ? " +
                     "ORDER BY wq.exam_time DESC LIMIT ? OFFSET ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, category);
            ps.setInt(3, pageSize);
            ps.setInt(4, (page - 1) * pageSize);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapWQ(rs));
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }

    public List<String> getCategoriesForUser(int userId) {
        List<String> list = new ArrayList<>();
        String sql = "SELECT DISTINCT category FROM wrong_question WHERE user_id = ? AND category IS NOT NULL AND category != '' ORDER BY category";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(rs.getString("category"));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }

    public void delete(int id) {
        String sql = "DELETE FROM wrong_question WHERE id = ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public void deleteByUserId(int userId) {
        String sql = "DELETE FROM wrong_question WHERE user_id = ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public void deleteByUserIdAndCategory(int userId, String category) {
        String sql = "DELETE FROM wrong_question WHERE user_id = ? AND category = ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, category);
            ps.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public boolean existsByUserAndQuestion(int userId, int questionId) {
        String sql = "SELECT COUNT(*) FROM wrong_question WHERE user_id = ? AND question_id = ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, questionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1) > 0;
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return false;
    }

    public void deleteByUserAndQuestion(int userId, int questionId) {
        // 答对自动清除只针对自动记录的错题；手动固定（pinned=1）的保留，需手动删除
        String sql = "DELETE FROM wrong_question WHERE user_id = ? AND question_id = ? AND (pinned IS NULL OR pinned = 0)";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, questionId);
            ps.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public void autoClassify(int userId, int realQid) {
    }
}
