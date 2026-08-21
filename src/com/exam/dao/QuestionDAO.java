package com.exam.dao;

import com.exam.model.Question;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 题目数据访问对象
 * 封装对 question 表的所有 CRUD 操作
 */
public class QuestionDAO {

    /**
     * 新增一道题目
     */
    public int add(Question q) {
        String sql = "INSERT INTO question (type, title, optionA, optionB, optionC, optionD, answer, explanation, score, reference_answer, exam_type, similarity_key) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, q.getType());
            ps.setString(2, q.getTitle());
            ps.setString(3, q.getOptionA());
            ps.setString(4, q.getOptionB());
            ps.setString(5, q.getOptionC());
            ps.setString(6, q.getOptionD());
            ps.setString(7, q.getAnswer());
            ps.setString(8, q.getExplanation() != null ? q.getExplanation() : "");
            ps.setInt(9, q.getScore());
            ps.setString(10, q.getReferenceAnswer() != null ? q.getReferenceAnswer() : "");
            ps.setInt(11, q.getExamType());
            ps.setString(12, q.getSimilarityKey() != null ? q.getSimilarityKey() : "");
            int rows = ps.executeUpdate();
            // 获取自增ID
            if (rows > 0) {
                ResultSet rs = ps.getGeneratedKeys();
                if (rs.next()) return rs.getInt(1);
            }
            return -1;
        } catch (SQLException e) {
            e.printStackTrace();
            return -1;
        } finally {
            DBUtil.close(conn, ps);
        }
    }

    /**
     * 根据ID删除题目
     */
    public boolean delete(int id) {
        String sql = "DELETE FROM question WHERE id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        } finally {
            DBUtil.close(conn, ps);
        }
    }

    /**
     * 更新题目（按ID）
     */
    public boolean update(Question q) {
        String sql = "UPDATE question SET type=?, title=?, optionA=?, optionB=?, optionC=?, optionD=?, answer=?, explanation=?, score=?, reference_answer=?, exam_type=?, similarity_key=? " +
                     "WHERE id=?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, q.getType());
            ps.setString(2, q.getTitle());
            ps.setString(3, q.getOptionA());
            ps.setString(4, q.getOptionB());
            ps.setString(5, q.getOptionC());
            ps.setString(6, q.getOptionD());
            ps.setString(7, q.getAnswer());
            ps.setString(8, q.getExplanation() != null ? q.getExplanation() : "");
            ps.setInt(9, q.getScore());
            ps.setString(10, q.getReferenceAnswer() != null ? q.getReferenceAnswer() : "");
            ps.setInt(11, q.getExamType());
            ps.setString(12, q.getSimilarityKey() != null ? q.getSimilarityKey() : "");
            ps.setInt(13, q.getId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        } finally {
            DBUtil.close(conn, ps);
        }
    }

    /**
     * 更新题目分类
     */
    public boolean updateCategory(int questionId, String category) {
        String sql = "UPDATE question SET category = ? WHERE id = ?";
        Connection conn = null; PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, category != null ? category : "");
            ps.setInt(2, questionId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) { e.printStackTrace(); return false; }
        finally { DBUtil.close(conn, ps); }
    }

    /**
     * 查询用户错题本中未分类的题目（去重）
     */
    public List<Question> findUnclassifiedByUserId(int userId) {
        List<Question> list = new ArrayList<>();
        String sql = "SELECT DISTINCT q.* FROM question q " +
                     "JOIN wrong_question wq ON q.id = wq.question_id " +
                     "WHERE wq.user_id = ? AND (q.category IS NULL OR q.category = '')";
        Connection conn = null; PreparedStatement ps = null; ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            while (rs.next()) list.add(rowToQuestion(rs));
        } catch (SQLException e) { e.printStackTrace(); }
        finally { DBUtil.close(conn, ps, rs); }
        return list;
    }

    /**
     * 查询所有题目
     */
    public List<Question> findAll() {
        List<Question> list = new ArrayList<>();
        String sql = "SELECT * FROM question ORDER BY type, id DESC";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(rowToQuestion(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /**
     * 分页查询题目
     */
    public List<Question> findPage(int page, int pageSize) {
        List<Question> list = new ArrayList<>();
        String sql = "SELECT * FROM question ORDER BY type, id DESC LIMIT ? OFFSET ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, pageSize);
            ps.setInt(2, (page - 1) * pageSize);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(rowToQuestion(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /**
     * 按题型随机抽取指定数量的题目（核心：智能出题逻辑）
     * @param type  题型 (1-单选, 2-判断)
     * @param count 抽取数量
     * @return 随机题目列表
     */
    public List<Question> randomPick(int type, int count) {
        List<Question> list = new ArrayList<>();
        String sql = "SELECT * FROM question WHERE type = ? ORDER BY RAND() LIMIT ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, type);
            ps.setInt(2, count);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(rowToQuestion(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /**
     * 根据ID查询单道题目
     */
    public Question findById(int id) {
        String sql = "SELECT * FROM question WHERE id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, id);
            rs = ps.executeQuery();
            if (rs.next()) {
                return rowToQuestion(rs);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return null;
    }

    /**
     * 统计题库总数（所有题型）
     */
    public int countAll() {
        String sql = "SELECT COUNT(*) FROM question";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return 0;
    }

    /**
     * 统计题库总数（按题型可选）
     */
    public int countByType(int type) {
        String sql = "SELECT COUNT(*) FROM question WHERE type = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, type);
            rs = ps.executeQuery();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return 0;
    }

    /**
     * 按关键词搜索题目（模糊匹配标题）
     */
    public List<Question> searchByKeyword(String keyword, int page, int pageSize) {
        List<Question> list = new ArrayList<>();
        String sql = "SELECT * FROM question WHERE title LIKE ? ORDER BY RAND() LIMIT ? OFFSET ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, "%" + keyword + "%");
            ps.setInt(2, pageSize);
            ps.setInt(3, (page - 1) * pageSize);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(rowToQuestion(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /**
     * 随机获取一道题目，排除指定 ID 集合
     */
    public Question randomOneExcluding(java.util.Set<Integer> excludeIds) {
        String sql;
        if (excludeIds != null && !excludeIds.isEmpty()) {
            // 构建 NOT IN 子句
            StringBuilder sb = new StringBuilder();
            sb.append("SELECT * FROM question WHERE id NOT IN (");
            int i = 0;
            for (Integer id : excludeIds) {
                if (i > 0) sb.append(",");
                sb.append(id);
                i++;
            }
            sb.append(") ORDER BY RAND() LIMIT 1");
            sql = sb.toString();
        } else {
            sql = "SELECT * FROM question ORDER BY RAND() LIMIT 1";
        }
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();
            if (rs.next()) return rowToQuestion(rs);
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return null;
    }

    /**
     * ResultSet → Question 对象映射
     */
    private Question rowToQuestion(ResultSet rs) throws SQLException {
        Question q = new Question();
        q.setId(rs.getInt("id"));
        q.setType(rs.getInt("type"));
        q.setTitle(rs.getString("title"));
        q.setOptionA(rs.getString("optionA"));
        q.setOptionB(rs.getString("optionB"));
        q.setOptionC(rs.getString("optionC"));
        q.setOptionD(rs.getString("optionD"));
        q.setAnswer(rs.getString("answer"));
        q.setExplanation(rs.getString("explanation"));
        q.setScore(rs.getInt("score"));
        q.setCreateTime(rs.getString("create_time"));
        q.setReferenceAnswer(rs.getString("reference_answer"));
        q.setExamType(rs.getInt("exam_type"));
        q.setSimilarityKey(rs.getString("similarity_key"));
        q.setCategory(rs.getString("category"));
        return q;
    }
}
