package com.exam.servlet;

import com.exam.dao.GoalDAO;
import com.exam.dao.SubjectDAO;
import com.exam.dao.KnowledgePointDAO;
import com.exam.model.*;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.*;

/**
 * 学习目标管理 Servlet
 *
 * URL 映射：
 *   /goals              → 目标管理页面
 *   /goals?action=create → 创建目标（POST）
 *   /goals?action=activate&id=X → 激活目标
 *   /goals?action=delete&id=X   → 删除目标
 *   /goals?action=api&id=X      → JSON API（供前端 AJAX）
 */
@WebServlet("/goals")
public class GoalServlet extends HttpServlet {

    private final GoalDAO goalDAO = new GoalDAO();
    private final SubjectDAO subjectDAO = new SubjectDAO();
    private final KnowledgePointDAO kpDAO = new KnowledgePointDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");

        if (currentUser == null) {
            resp.sendRedirect(req.getContextPath() + "/user?action=login");
            return;
        }

        String action = req.getParameter("action");
        int userId = currentUser.getId();

        if ("activate".equals(action)) {
            int goalId = parseInt(req.getParameter("id"), -1);
            if (goalId > 0) {
                goalDAO.activate(goalId, userId);
            }
            resp.sendRedirect(req.getContextPath() + "/goals");
            return;
        }

        if ("delete".equals(action)) {
            int goalId = parseInt(req.getParameter("id"), -1);
            if (goalId > 0) {
                goalDAO.delete(goalId, userId);
            }
            resp.sendRedirect(req.getContextPath() + "/goals");
            return;
        }

        if ("api".equals(action)) {
            // JSON API：返回当前激活目标 + 科目 + 知识点
            resp.setContentType("application/json;charset=UTF-8");
            LearningGoal activeGoal = goalDAO.findActive(userId);
            StringBuilder json = new StringBuilder();
            json.append("{");
            if (activeGoal != null) {
                json.append("\"goal\":{");
                json.append("\"id\":").append(activeGoal.getId()).append(",");
                json.append("\"name\":\"").append(escapeJson(activeGoal.getName())).append("\",");
                json.append("\"targetDate\":\"").append(activeGoal.getTargetDate() != null ? activeGoal.getTargetDate() : "").append("\",");
                json.append("\"daysRemaining\":").append(activeGoal.getDaysRemaining());
                json.append("},");
                json.append("\"subjects\":[");
                List<Subject> subjects = subjectDAO.findByGoalId(activeGoal.getId());
                for (int i = 0; i < subjects.size(); i++) {
                    Subject s = subjects.get(i);
                    if (i > 0) json.append(",");
                    json.append("{");
                    json.append("\"id\":").append(s.getId()).append(",");
                    json.append("\"name\":\"").append(escapeJson(s.getName())).append("\",");
                    json.append("\"icon\":\"").append(escapeJson(s.getIcon())).append("\",");
                    json.append("\"parentId\":").append(s.getParentId()).append(",");
                    json.append("\"points\":[");
                    List<KnowledgePoint> kps = kpDAO.findBySubjectId(s.getId());
                    for (int j = 0; j < kps.size(); j++) {
                        KnowledgePoint kp = kps.get(j);
                        if (j > 0) json.append(",");
                        json.append("{");
                        json.append("\"id\":").append(kp.getId()).append(",");
                        json.append("\"name\":\"").append(escapeJson(kp.getName())).append("\"");
                        json.append("}");
                    }
                    json.append("]");
                    json.append("}");
                }
                json.append("]");
            }
            json.append("}");
            resp.getWriter().write(json.toString());
            return;
        }

        // 默认：展示目标管理页面
        try {
            List<LearningGoal> goals = goalDAO.findByUserId(userId);
            req.setAttribute("goals", goals);

            LearningGoal activeGoal = goalDAO.findActive(userId);
            req.setAttribute("activeGoal", activeGoal);

            if (activeGoal != null) {
                try {
                    List<Subject> subjects = subjectDAO.findByGoalId(activeGoal.getId());
                    req.setAttribute("subjects", subjects);
                } catch (Exception e) {
                    req.setAttribute("subjects", null);
                    System.err.println("[GoalServlet] 科目查询失败: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            req.setAttribute("goals", null);
            req.setAttribute("error", "数据加载失败：" + e.getMessage());
            System.err.println("[GoalServlet] 目标查询失败: " + e.getMessage());
        }

        // 撤销横幅信息
        Object lastDeleted = session.getAttribute("lastDeletedSubject");
        if (lastDeleted instanceof List && !((List) lastDeleted).isEmpty()) {
            List<Map<String, Object>> nodes = (List<Map<String, Object>>) lastDeleted;
            Map<String, Object> root = nodes.get(0);
            req.setAttribute("lastDeletedName", root.get("name"));
            req.setAttribute("lastDeletedCount", Math.max(0, nodes.size() - 1));
        }

        req.getRequestDispatcher("/goals.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");

        if (currentUser == null) {
            resp.sendRedirect(req.getContextPath() + "/user?action=login");
            return;
        }

        String action = req.getParameter("action");
        int userId = currentUser.getId();

        if ("create".equals(action)) {
            String name = trim(req.getParameter("name"));
            String description = trim(req.getParameter("description"));
            String targetDate = trim(req.getParameter("targetDate"));
            String major = trim(req.getParameter("major"));
            String school = trim(req.getParameter("school"));
            int dailyMinutes = parseInt(req.getParameter("dailyMinutes"), 0);

            if (name.isEmpty()) {
                req.setAttribute("error", "目标名称不能为空");
                doGet(req, resp);
                return;
            }

            LearningGoal goal = new LearningGoal();
            goal.setUserId(userId);
            goal.setName(name);
            goal.setDescription(description);
            goal.setTargetDate(targetDate.isEmpty() ? null : targetDate);

            try {
                int goalId;
                // 如果填了专业，调用 AI 推荐科目
                if (!major.isEmpty()) {
                    try {
                        com.exam.service.AIService ai = new com.exam.service.AIService();
                        org.json.JSONObject aiResult = ai.suggestSubjectsForMajor(major, school);
                        goalId = goalDAO.createWithAISubjects(goal, aiResult);
                        // 更新描述，附上 AI 的备注
                        String note = aiResult.optString("note", "");
                        if (!note.isEmpty() && description.isEmpty()) {
                            goal.setDescription("专业：" + major + "（" + note + "）");
                            // 简单更新描述
                            goal.setId(goalId > 0 ? goalId : -1);
                        }
                    } catch (Exception aiEx) {
                        System.err.println("[GoalServlet] AI 科目推荐失败，使用默认科目: " + aiEx.getMessage());
                        goalId = goalDAO.createWithDefaults(goal);
                    }
                } else {
                    goalId = goalDAO.createWithDefaults(goal);
                }

                if (goalId > 0) {
                    // 生成学习计划（AI 阶段规划 → 每日任务），失败不影响目标创建
                    try {
                        goal.setId(goalId);
                        List<Subject> subs = subjectDAO.findByGoalId(goalId);
                        List<String> weak = new ArrayList<>();
                        for (UserProgress p : new com.exam.dao.UserProgressDAO().getWeakCategories(userId)) {
                            weak.add(p.getCategory());
                        }
                        new com.exam.service.PlanService().generateAndSave(goal, major, school, dailyMinutes, subs, weak);
                    } catch (Exception planEx) {
                        System.err.println("[GoalServlet] 学习计划生成失败: " + planEx.getMessage());
                    }
                    goalDAO.activate(goalId, userId);
                    resp.sendRedirect(req.getContextPath() + "/study-plan");
                } else {
                    req.setAttribute("error", "创建失败，请重试");
                    doGet(req, resp);
                }
            } catch (Exception e) {
                e.printStackTrace();
                req.setAttribute("error", "创建失败：" + e.getMessage());
                doGet(req, resp);
            }
        }

        // 修改目标（名称/描述/考试日期）
        if ("update".equals(action)) {
            int goalId = parseInt(req.getParameter("id"), -1);
            String name = trim(req.getParameter("name"));
            String description = trim(req.getParameter("description"));
            String targetDate = trim(req.getParameter("targetDate"));
            if (goalId > 0 && !name.isEmpty() && ownsGoal(goalId, userId)) {
                goalDAO.update(goalId, userId, name, description, targetDate);
            }
            resp.sendRedirect(req.getContextPath() + "/goals");
            return;
        }

        // 手动添加科目（AI 推荐不准时可手动补充）
        if ("addSubject".equals(action)) {
            int goalId = parseInt(req.getParameter("goalId"), -1);
            String name = trim(req.getParameter("name"));
            int parentId = parseInt(req.getParameter("parentId"), 0);
            if (goalId > 0 && !name.isEmpty() && ownsGoal(goalId, userId)) {
                int sortOrder = 1;
                for (Subject s : subjectDAO.findByGoalId(goalId)) {
                    sortOrder = Math.max(sortOrder, s.getSortOrder() + 1);
                }
                int newId = subjectDAO.create(goalId, parentId, name, "📐", sortOrder);
                // 添加完立即用 AI 分析该科目的知识点
                if (newId > 0) {
                    try {
                        com.exam.service.AIService ai = new com.exam.service.AIService();
                        String[] kps = ai.suggestSubTopics(name);
                        for (int i = 0; i < kps.length; i++) {
                            kpDAO.create(newId, kps[i], i + 1);
                        }
                    } catch (Exception e) {
                        System.err.println("[GoalServlet] 添加科目后 AI 分析知识点失败: " + e.getMessage());
                    }
                }
            }
            resp.sendRedirect(req.getContextPath() + "/goals");
            return;
        }

        // 修改科目（改名后重新用 AI 分析知识点）
        if ("updateSubject".equals(action)) {
            int subjectId = parseInt(req.getParameter("subjectId"), -1);
            String name = trim(req.getParameter("name"));
            Subject target = subjectId > 0 ? findSubjectById(subjectId, userId) : null;
            if (target != null && !name.isEmpty()) {
                subjectDAO.update(subjectId, name);
                kpDAO.deleteBySubjectId(subjectId);
                try {
                    com.exam.service.AIService ai = new com.exam.service.AIService();
                    String[] kps = ai.suggestSubTopics(name);
                    for (int i = 0; i < kps.length; i++) {
                        kpDAO.create(subjectId, kps[i], i + 1);
                    }
                } catch (Exception e) {
                    System.err.println("[GoalServlet] 修改科目后 AI 分析知识点失败: " + e.getMessage());
                }
            }
            resp.sendRedirect(req.getContextPath() + "/goals");
            return;
        }

        // 手动删除科目（连同子科目与知识点，删除后可撤销）
        if ("deleteSubject".equals(action)) {
            int subjectId = parseInt(req.getParameter("subjectId"), -1);
            Subject target = subjectId > 0 ? findSubjectById(subjectId, userId) : null;
            if (target != null) {
                session.setAttribute("lastDeletedSubject", captureSubtree(target));
                subjectDAO.delete(subjectId);
            }
            resp.sendRedirect(req.getContextPath() + "/goals");
            return;
        }

        // 撤销上一步删除
        if ("undoDelete".equals(action)) {
            undoDelete(session);
            resp.sendRedirect(req.getContextPath() + "/goals");
            return;
        }
    }

    /** 校验目标是否属于当前用户 */
    private boolean ownsGoal(int goalId, int userId) {
        for (LearningGoal g : goalDAO.findByUserId(userId)) {
            if (g.getId() == goalId) return true;
        }
        return false;
    }

    /** 校验科目是否属于当前用户的某个目标 */
    private boolean ownsSubject(int subjectId, int userId) {
        for (LearningGoal g : goalDAO.findByUserId(userId)) {
            for (Subject s : subjectDAO.findByGoalId(g.getId())) {
                if (s.getId() == subjectId) return true;
            }
        }
        return false;
    }

    /** 查找属于当前用户的科目 */
    private Subject findSubjectById(int subjectId, int userId) {
        for (LearningGoal g : goalDAO.findByUserId(userId)) {
            for (Subject s : subjectDAO.findByGoalId(g.getId())) {
                if (s.getId() == subjectId) return s;
            }
        }
        return null;
    }

    /** 删除前快照整棵子树（含知识点），用于撤销 */
    private List<Map<String, Object>> captureSubtree(Subject root) {
        int goalId = root.getGoalId();
        List<Subject> all = subjectDAO.findByGoalId(goalId);
        // 收集子树内所有 id（root + 后代）
        Set<Integer> ids = new HashSet<>();
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(root.getId());
        while (!queue.isEmpty()) {
            int cur = queue.poll();
            if (!ids.add(cur)) continue;
            for (Subject s : all) {
                if (s.getParentId() == cur) queue.add(s.getId());
            }
        }
        List<Map<String, Object>> nodes = new ArrayList<>();
        for (Subject s : all) {
            if (ids.contains(s.getId())) {
                Map<String, Object> node = new LinkedHashMap<>();
                node.put("oldId", s.getId());
                node.put("goalId", goalId);
                node.put("parentId", s.getParentId());
                node.put("name", s.getName());
                node.put("icon", s.getIcon());
                node.put("sortOrder", s.getSortOrder());
                List<String> kpNames = new ArrayList<>();
                for (KnowledgePoint kp : kpDAO.findBySubjectId(s.getId())) kpNames.add(kp.getName());
                node.put("kps", kpNames);
                nodes.add(node);
            }
        }
        return nodes;
    }

    /** 撤销删除：按快照重建整棵子树 */
    private void undoDelete(HttpSession session) {
        Object snap = session.getAttribute("lastDeletedSubject");
        if (!(snap instanceof List) || ((List) snap).isEmpty()) return;
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) snap;
        Set<Integer> subtreeIds = new HashSet<>();
        for (Map<String, Object> n : nodes) subtreeIds.add(((Number) n.get("oldId")).intValue());

        Map<Integer, Integer> idMap = new HashMap<>();
        for (int pass = 0; pass < nodes.size(); pass++) {
            boolean progressed = false;
            for (Map<String, Object> node : nodes) {
                int oldId = ((Number) node.get("oldId")).intValue();
                if (idMap.containsKey(oldId)) continue;
                int parentId = ((Number) node.get("parentId")).intValue();
                int newParent;
                if (parentId <= 0) {
                    newParent = 0;
                } else if (subtreeIds.contains(parentId)) {
                    Integer mapped = idMap.get(parentId);
                    if (mapped == null) continue; // 父节点还没恢复，下轮再试
                    newParent = mapped;
                } else {
                    newParent = parentId; // 父科目仍在库中
                }
                int goalId = ((Number) node.get("goalId")).intValue();
                int newId = subjectDAO.create(goalId, newParent,
                        (String) node.get("name"), (String) node.get("icon"),
                        ((Number) node.get("sortOrder")).intValue());
                if (newId > 0) {
                    idMap.put(oldId, newId);
                    List<String> kps = (List<String>) node.get("kps");
                    if (kps != null) {
                        for (int i = 0; i < kps.size(); i++) kpDAO.create(newId, kps.get(i), i + 1);
                    }
                    progressed = true;
                }
            }
            if (!progressed) break;
        }
        session.removeAttribute("lastDeletedSubject");
    }

    private int parseInt(String s, int defaultValue) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
