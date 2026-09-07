package com.exam.dao;

import com.exam.model.LearningGoal;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * 学习目标数据访问对象
 */
public class GoalDAO {

    /** 为用户创建学习目标，返回新ID */
    public int create(LearningGoal goal) {
        String sql = "INSERT INTO learning_goal (user_id, name, description, target_date, is_active) VALUES (?, ?, ?, ?, 1)";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, goal.getUserId());
            ps.setString(2, goal.getName());
            ps.setString(3, goal.getDescription() != null ? goal.getDescription() : "");
            if (goal.getTargetDate() != null && !goal.getTargetDate().isEmpty()) {
                ps.setString(4, goal.getTargetDate());
            } else {
                ps.setNull(4, java.sql.Types.DATE);
            }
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

    /** 创建目标并使用 AI 推荐的科目（来自 suggestSubjectsForMajor） */
    public int createWithAISubjects(LearningGoal goal, org.json.JSONObject aiResult) {
        int goalId = create(goal);
        if (goalId <= 0) return -1;

        SubjectDAO subjectDAO = new SubjectDAO();
        KnowledgePointDAO kpDAO = new KnowledgePointDAO();
        int sort = 0;

        org.json.JSONArray subjects = aiResult.optJSONArray("subjects");
        if (subjects == null || subjects.length() == 0) {
            // AI 没返回科目，用默认兜底
            return createWithDefaults(goal);
        }

        for (int i = 0; i < subjects.length(); i++) {
            org.json.JSONObject sub = subjects.getJSONObject(i);
            String name = sub.optString("name", "");
            String icon = sub.optString("icon", "📐");

            if (sub.optBoolean("group", false)) {
                // 考试科目一律平铺：不建父科目，子科目直接作为顶级科目。
                // （408/数学/英语等是若干独立科目的总称，不是父子关系；建父科目会导致删父连删子）
                org.json.JSONArray children = sub.optJSONArray("children");
                if (children != null) {
                    for (int c = 0; c < children.length(); c++) {
                        org.json.JSONObject child = children.getJSONObject(c);
                        String cName = child.optString("name", "");
                        String cIcon = child.optString("icon", "📝");
                        int childId = subjectDAO.create(goalId, 0, cName, cIcon, ++sort);
                        org.json.JSONArray points = child.optJSONArray("points");
                        if (points != null) {
                            for (int p = 0; p < points.length(); p++) {
                                kpDAO.create(childId, points.optString(p, ""), p + 1);
                            }
                        }
                    }
                }
            } else {
                // 扁平科目
                int subId = subjectDAO.create(goalId, 0, name, icon, ++sort);
                org.json.JSONArray points = sub.optJSONArray("points");
                if (points != null) {
                    for (int p = 0; p < points.length(); p++) {
                        kpDAO.create(subId, points.optString(p, ""), p + 1);
                    }
                }
            }
        }

        return goalId;
    }

    /** 创建目标并自动生成预置科目与知识点（兜底） */
    public int createWithDefaults(LearningGoal goal) {
        int goalId = create(goal);
        if (goalId <= 0) return -1;

        SubjectDAO subjectDAO = new SubjectDAO();
        KnowledgePointDAO kpDAO = new KnowledgePointDAO();

        int sort = 0;

        // 扁平科目（无父级）：数学、英语、政治
        String[][] flatSubjects = {
            {"高等数学", "📐"}, {"线性代数", "📊"}, {"概率论", "🎲"},
            {"英语一", "📖"}, {"政治", "📰"},
        };
        String[][] flatKps = {
            {"极限与连续","导数与微分","中值定理","不定积分","定积分","微分方程","多元函数微分学","重积分","曲线曲面积分","无穷级数"},
            {"行列式","矩阵","向量组","线性方程组","特征值与特征向量","二次型"},
            {"随机事件与概率","随机变量","多维随机变量","数字特征","大数定律","参数估计"},
            {"完形填空","阅读理解","新题型","翻译","写作"},
            {"马原","毛中特","史纲","思修","时政"},
        };
        for (int i = 0; i < flatSubjects.length; i++) {
            int subId = subjectDAO.create(goalId, 0, flatSubjects[i][0], flatSubjects[i][1], ++sort);
            if (subId > 0 && i < flatKps.length) {
                for (int j = 0; j < flatKps[i].length; j++) {
                    kpDAO.create(subId, flatKps[i][j], j + 1);
                }
            }
        }

        // 408 是四门课的总称，直接作为独立科目（不建父分组）
        String[][] csSubs = {
            {"数据结构", "🌲"}, {"计算机组成原理", "🔧"}, {"操作系统", "💻"}, {"计算机网络", "🌐"}
        };
        String[][] csKps = {
            {"线性表","栈与队列","树与二叉树","图","查找算法","排序算法"},
            {"数制与编码","运算器","存储器","指令系统","CPU","总线","I/O"},
            {"进程管理","内存管理","文件系统","设备管理","死锁"},
            {"物理层","数据链路层","网络层","传输层","应用层"},
        };
        for (int i = 0; i < csSubs.length; i++) {
            int subId = subjectDAO.create(goalId, 0, csSubs[i][0], csSubs[i][1], ++sort);
            if (subId > 0 && i < csKps.length) {
                for (int j = 0; j < csKps[i].length; j++) {
                    kpDAO.create(subId, csKps[i][j], j + 1);
                }
            }
        }
        return goalId;
    }

    /** 根据用户ID查询所有目标 */
    public List<LearningGoal> findByUserId(int userId) {
        List<LearningGoal> list = new ArrayList<>();
        String sql = "SELECT * FROM learning_goal WHERE user_id = ? ORDER BY is_active DESC, create_time DESC";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            while (rs.next()) {
                list.add(rowToGoal(rs));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /** 获取用户当前激活的目标 */
    public LearningGoal findActive(int userId) {
        String sql = "SELECT * FROM learning_goal WHERE user_id = ? AND is_active = 1 LIMIT 1";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            if (rs.next()) return rowToGoal(rs);
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return null;
    }

    /** 更新目标（名称/描述/考试日期） */
    public boolean update(int goalId, int userId, String name, String description, String targetDate) {
        String sql = "UPDATE learning_goal SET name = ?, description = ?, target_date = ? WHERE id = ? AND user_id = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, name);
            ps.setString(2, description != null ? description : "");
            if (targetDate != null && !targetDate.isEmpty()) {
                ps.setString(3, targetDate);
            } else {
                ps.setNull(3, java.sql.Types.DATE);
            }
            ps.setInt(4, goalId);
            ps.setInt(5, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    /** 切换激活目标（先取消所有，再激活指定） */
    public boolean activate(int goalId, int userId) {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            conn.setAutoCommit(false);
            // 取消所有激活
            ps = conn.prepareStatement("UPDATE learning_goal SET is_active = 0 WHERE user_id = ?");
            ps.setInt(1, userId);
            ps.executeUpdate();
            ps.close();
            // 激活指定
            ps = conn.prepareStatement("UPDATE learning_goal SET is_active = 1 WHERE id = ? AND user_id = ?");
            ps.setInt(1, goalId);
            ps.setInt(2, userId);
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

    /** 删除目标 */
    public boolean delete(int goalId, int userId) {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            conn.setAutoCommit(false);
            // 先删知识点
            ps = conn.prepareStatement(
                "DELETE FROM knowledge_point WHERE subject_id IN (SELECT id FROM subject WHERE goal_id = ?)");
            ps.setInt(1, goalId);
            ps.executeUpdate();
            ps.close();
            // 删科目
            ps = conn.prepareStatement("DELETE FROM subject WHERE goal_id = ?");
            ps.setInt(1, goalId);
            ps.executeUpdate();
            ps.close();
            // 删每日任务与学习计划
            ps = conn.prepareStatement("DELETE FROM daily_task WHERE goal_id = ?");
            ps.setInt(1, goalId);
            ps.executeUpdate();
            ps.close();
            ps = conn.prepareStatement("DELETE FROM study_plan WHERE goal_id = ?");
            ps.setInt(1, goalId);
            ps.executeUpdate();
            ps.close();
            // 删目标
            ps = conn.prepareStatement("DELETE FROM learning_goal WHERE id = ? AND user_id = ?");
            ps.setInt(1, goalId);
            ps.setInt(2, userId);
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

    private LearningGoal rowToGoal(ResultSet rs) throws SQLException {
        LearningGoal g = new LearningGoal();
        g.setId(rs.getInt("id"));
        g.setUserId(rs.getInt("user_id"));
        g.setName(rs.getString("name"));
        g.setDescription(rs.getString("description"));
        g.setTargetDate(rs.getString("target_date"));
        g.setIsActive(rs.getInt("is_active"));
        g.setCreateTime(rs.getString("create_time"));
        return g;
    }
}
