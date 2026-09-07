package com.exam.servlet;

import com.exam.dao.DreamMomentDAO;
import com.exam.dao.DreamProfileDAO;
import com.exam.dao.GoalDAO;
import com.exam.dao.StudyPlanDAO;
import com.exam.model.DreamProfile;
import com.exam.model.LearningGoal;
import com.exam.model.StudyPlan;
import com.exam.model.User;
import com.exam.util.CsrfUtil;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 梦想愿景墙编辑 Servlet
 *
 * URL 映射：
 *   /dream      → 编辑梦想表单（GET）
 *   /dream      → 保存梦想（POST，保存后跳转 /dashboard）
 */
@WebServlet("/dream")
public class DreamServlet extends HttpServlet {

    private final DreamProfileDAO dreamDAO = new DreamProfileDAO();
    private final DreamMomentDAO momentDAO = new DreamMomentDAO();
    private final GoalDAO goalDAO = new GoalDAO();
    private final StudyPlanDAO studyPlanDAO = new StudyPlanDAO();

    /** AI 择校档案缓存：key = school|major，24h 有效，避免同一目标反复调 AI 浪费 token */
    private static final Map<String, org.json.JSONObject> PROFILE_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Long> PROFILE_CACHE_TIME = new ConcurrentHashMap<>();
    private static final long PROFILE_CACHE_TTL_MS = 24L * 60 * 60 * 1000L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");
        if (currentUser == null) {
            resp.sendRedirect(req.getContextPath() + "/user?action=login");
            return;
        }

        int userId = currentUser.getId();

        // JSON API：根据学校列出考研招生专业
        if ("majors".equals(req.getParameter("action"))) {
            resp.setContentType("application/json;charset=UTF-8");
            org.json.JSONObject result = new org.json.JSONObject();
            try {
                com.exam.service.AIService ai = new com.exam.service.AIService();
                org.json.JSONArray majors = ai.suggestMajorsForSchool(trim(req.getParameter("school")));
                result.put("ok", true);
                result.put("majors", majors);
            } catch (Exception e) {
                result.put("ok", false);
                result.put("error", e.getMessage() != null ? e.getMessage() : "获取专业失败");
            }
            resp.getWriter().write(result.toString());
            return;
        }

        // JSON API：根据学校+专业自动估算 年薪/分数线/校园风光（按 school|major 缓存，避免重复浪费 token）
        if ("profile".equals(req.getParameter("action"))) {
            resp.setContentType("application/json;charset=UTF-8");
            String school = trim(req.getParameter("school"));
            String major = trim(req.getParameter("major"));
            String cacheKey = school + "|" + major;
            org.json.JSONObject result;

            long now = System.currentTimeMillis();
            Long cachedAt = PROFILE_CACHE_TIME.get(cacheKey);
            org.json.JSONObject cached = (cachedAt != null && now - cachedAt < PROFILE_CACHE_TTL_MS)
                    ? PROFILE_CACHE.get(cacheKey) : null;

            if (cached != null) {
                result = new org.json.JSONObject(cached.toString());
                result.put("ok", true);
            } else {
                try {
                    com.exam.service.AIService ai = new com.exam.service.AIService();
                    result = ai.suggestSchoolProfile(school, major);
                    result.put("ok", true);
                    PROFILE_CACHE.put(cacheKey, new org.json.JSONObject(result.toString()));
                    PROFILE_CACHE_TIME.put(cacheKey, now);
                } catch (Exception e) {
                    result = new org.json.JSONObject();
                    result.put("ok", false);
                    result.put("error", e.getMessage() != null ? e.getMessage() : "估算失败");
                }
            }
            resp.getWriter().write(result.toString());
            return;
        }

        DreamProfile dream = dreamDAO.findByUserId(userId);
        if (dream == null) {
            dream = new DreamProfile();
            dream.setUserId(userId);
        }

        // 学校/专业为空时，用学习计划里已填的报考院校/专业兜底预填
        boolean needSchool = isBlank(dream.getTargetSchool());
        boolean needMajor = isBlank(dream.getTargetMajor());
        if (needSchool || needMajor) {
            try {
                LearningGoal goal = goalDAO.findActive(userId);
                if (goal != null) {
                    StudyPlan sp = studyPlanDAO.findByGoalId(goal.getId());
                    if (sp != null) {
                        if (needSchool) dream.setTargetSchool(sp.getSchool() != null ? sp.getSchool() : "");
                        if (needMajor) dream.setTargetMajor(sp.getMajor() != null ? sp.getMajor() : "");
                    }
                }
            } catch (Exception e) {
                System.err.println("[DreamServlet] 预填院校失败: " + e.getMessage());
            }
        }

        req.setAttribute("dream", dream);
        req.setAttribute("momentText", momentDAO.getContent(userId));
        req.setAttribute("csrfToken", CsrfUtil.getToken(session));
        req.getRequestDispatcher("/dream.jsp").forward(req, resp);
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

        int userId = currentUser.getId();

        String targetSchool = trim(req.getParameter("targetSchool"));
        String targetMajor = trim(req.getParameter("targetMajor"));
        int targetSalary = parseSalaryWan(req.getParameter("targetSalaryWan"));
        int targetScore = parseInt(req.getParameter("targetScore"), 0);
        String motivation = trim(req.getParameter("motivation"));

        // 校园图：自定义 URL 优先，其次内置场景，最后留空（默认场景）
        String customUrl = trim(req.getParameter("customUrl"));
        String scene = trim(req.getParameter("scene"));
        String campusImage;
        if (!customUrl.isEmpty()) {
            campusImage = customUrl;
        } else if (!scene.isEmpty() && !"none".equals(scene)) {
            campusImage = "builtin:" + scene;
        } else {
            campusImage = "";
        }

        DreamProfile dream = new DreamProfile();
        dream.setUserId(userId);
        dream.setTargetSchool(targetSchool);
        dream.setTargetMajor(targetMajor);
        dream.setTargetSalary(targetSalary);
        dream.setTargetScore(targetScore);
        dream.setMotivation(motivation);
        dream.setCampusImage(campusImage);
        dream.setFavoriteCars(joinCars(req.getParameterValues("favCar")));
        dream.setDouyinUrl(trim(req.getParameter("douyinUrl")));
        dreamDAO.save(dream);

        // 上岸幻想时刻（可选，单条，跟梦想一起保存）
        momentDAO.save(userId, req.getParameter("momentContent"));

        resp.sendRedirect(req.getContextPath() + "/dashboard");
    }

    /** 万元 → 元（允许小数，如 25 或 28.6） */
    private int parseSalaryWan(String s) {
        if (s == null || s.trim().isEmpty()) return 0;
        try {
            return (int) Math.round(Double.parseDouble(s.trim()) * 10000);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int parseInt(String s, int defaultValue) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /** 多选的车名数组 → 逗号分隔字符串（未选返回空串） */
    private String joinCars(String[] cars) {
        if (cars == null || cars.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (String c : cars) {
            if (c == null || c.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append(",");
            sb.append(c.trim());
        }
        return sb.toString();
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
