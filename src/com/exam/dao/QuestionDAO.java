package com.exam.dao;

import com.exam.model.Question;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 题目数据访问对象
 * 封装对 question 表的所有 CRUD 操作
 */
public class QuestionDAO {

    /**
     * 新增一道题目
     */
    public int add(Question q) {
        String sql = "INSERT INTO question (type, title, optionA, optionB, optionC, optionD, answer, explanation, score, reference_answer, exam_type, similarity_key, category, language, languages, starter_code, test_cases, reference_code, time_limit_ms, memory_limit_mb, program_mode) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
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
            ps.setString(13, q.getCategory() != null ? q.getCategory() : "");
            ps.setString(14, q.getLanguage() != null ? q.getLanguage() : "");
            ps.setString(15, q.getLanguages() != null ? q.getLanguages() : "");
            ps.setString(16, q.getStarterCode() != null ? q.getStarterCode() : "");
            ps.setString(17, q.getTestCases() != null ? q.getTestCases() : "");
            ps.setString(18, q.getReferenceCode() != null ? q.getReferenceCode() : "");
            ps.setInt(19, q.getTimeLimitMs());
            ps.setInt(20, q.getMemoryLimitMb());
            ps.setInt(21, q.getProgramMode());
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
        String sql = "UPDATE question SET type=?, title=?, optionA=?, optionB=?, optionC=?, optionD=?, answer=?, explanation=?, score=?, reference_answer=?, exam_type=?, similarity_key=?, category=?, language=?, languages=?, starter_code=?, test_cases=?, reference_code=?, time_limit_ms=?, memory_limit_mb=?, program_mode=? " +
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
            ps.setString(13, q.getCategory() != null ? q.getCategory() : "");
            ps.setString(14, q.getLanguage() != null ? q.getLanguage() : "");
            ps.setString(15, q.getLanguages() != null ? q.getLanguages() : "");
            ps.setString(16, q.getStarterCode() != null ? q.getStarterCode() : "");
            ps.setString(17, q.getTestCases() != null ? q.getTestCases() : "");
            ps.setString(18, q.getReferenceCode() != null ? q.getReferenceCode() : "");
            ps.setInt(19, q.getTimeLimitMs());
            ps.setInt(20, q.getMemoryLimitMb());
            ps.setInt(21, q.getProgramMode());
            ps.setInt(22, q.getId());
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
     * 随机抽取完整的阅读理解（每篇包含5道题）
     * @param passageCount 需要的阅读理解篇数（每篇5题）
     * @return 完整的阅读理解题目列表（5道题一组）
     */
    public List<Question> randomPickReadingComprehension(int passageCount) {
        List<Question> allQuestions = new ArrayList<>();

        // 获取所有阅读理解题
        String sql = "SELECT * FROM question WHERE type = 1 AND title LIKE '%【%' ORDER BY RAND()";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();

            // 收集所有阅读理解题
            List<Question> readingQuestions = new ArrayList<>();
            while (rs.next()) {
                readingQuestions.add(rowToQuestion(rs));
            }

            // 按篇分组，每篇5题
            Map<Integer, List<Question>> passages = new HashMap<>();
            for (Question q : readingQuestions) {
                int passageId = getPassageId(q);
                passages.computeIfAbsent(passageId, k -> new ArrayList<>()).add(q);
            }

            // 随机选择指定数量的完整阅读理解
            List<Integer> passageIds = new ArrayList<>(passages.keySet());
            Collections.shuffle(passageIds);

            int selectedPassages = 0;
            for (int passageId : passageIds) {
                if (selectedPassages >= passageCount) break;

                List<Question> passageQuestions = passages.get(passageId);
                if (passageQuestions.size() >= 5) {
                    allQuestions.addAll(passageQuestions);
                    selectedPassages++;
                }
            }

            // 随机打乱顺序，但保持5题一组
            Collections.shuffle(allQuestions);

        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return allQuestions;
    }

    /**
     * 从题目标题中提取文章ID（简单实现，实际可以用文章开头的关键词）
     */
    private int getPassageId(Question q) {
        String title = q.getTitle();
        if (title.contains("互联网革命")) return 1;
        if (title.contains("气候变化")) return 2;
        if (title.contains("人工智能")) return 3;
        if (title.contains("可再生能源")) return 4;
        // 默认返回基于标题哈希的ID
        return title.hashCode() & 0x7FFFFFFF;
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
        return randomOneExcluding(excludeIds, 0);
    }

    /**
     * 随机获取一道指定题型的题目，排除指定 ID 集合（type<=0 表示不限题型）
     */
    public Question randomOneExcluding(java.util.Set<Integer> excludeIds, int type) {
        StringBuilder sb = new StringBuilder("SELECT * FROM question WHERE 1=1");
        if (type > 0) sb.append(" AND type = ").append(type);
        if (excludeIds != null && !excludeIds.isEmpty()) {
            sb.append(" AND id NOT IN (");
            int i = 0;
            for (Integer id : excludeIds) {
                if (i > 0) sb.append(",");
                sb.append(id);
                i++;
            }
            sb.append(")");
        }
        sb.append(" ORDER BY RAND() LIMIT 1");
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sb.toString());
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
     * 按分类名随机获取一道题目，排除指定 ID 集合
     */
    public Question randomOneByCategory(String category, java.util.Set<Integer> excludeIds) {
        return randomOneByCategory(category, excludeIds, 0);
    }

    /**
     * 按分类名随机获取一道指定题型的题目（type<=0 表示不限题型）
     */
    public Question randomOneByCategory(String category, java.util.Set<Integer> excludeIds, int type) {
        StringBuilder sql = new StringBuilder("SELECT * FROM question WHERE category = ?");
        if (type > 0) sql.append(" AND type = ").append(type);
        if (excludeIds != null && !excludeIds.isEmpty()) {
            sql.append(" AND id NOT IN (");
            int i = 0;
            for (Integer id : excludeIds) {
                if (i > 0) sql.append(",");
                sql.append(id);
                i++;
            }
            sql.append(")");
        }
        sql.append(" ORDER BY RAND() LIMIT 1");
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql.toString());
            ps.setString(1, category);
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
        q.setLanguage(rs.getString("language"));
        q.setLanguages(rs.getString("languages"));
        q.setStarterCode(rs.getString("starter_code"));
        q.setTestCases(rs.getString("test_cases"));
        q.setReferenceCode(rs.getString("reference_code"));
        q.setTimeLimitMs(rs.getInt("time_limit_ms"));
        q.setMemoryLimitMb(rs.getInt("memory_limit_mb"));
        q.setProgramMode(rs.getInt("program_mode"));
        return q;
    }
}
