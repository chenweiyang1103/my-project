package com.exam.servlet;

import com.exam.dao.*;
import com.exam.model.*;
import com.exam.service.PlanService;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

/**
 * 学习计划 Servlet
 *
 * URL 映射：
 *   /study-plan               → 学习计划页面
 *   /study-plan?action=regenerate → 重新生成计划（POST）
 */
@WebServlet("/study-plan")
public class StudyPlanServlet extends HttpServlet {

    private final GoalDAO goalDAO = new GoalDAO();
    private final SubjectDAO subjectDAO = new SubjectDAO();
    private final StudyPlanDAO planDAO = new StudyPlanDAO();
    private final DailyTaskDAO taskDAO = new DailyTaskDAO();
    private final UserProgressDAO progressDAO = new UserProgressDAO();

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

        LearningGoal activeGoal = goalDAO.findActive(userId);
        req.setAttribute("activeGoal", activeGoal);

        if (activeGoal != null) {
            int goalId = activeGoal.getId();
            List<Subject> subjects = subjectDAO.findByGoalId(goalId);
            req.setAttribute("subjects", subjects);

            StudyPlan plan = planDAO.findByGoalId(goalId);
            req.setAttribute("plan", plan);

            // 解析阶段（供时间轴展示）
            List<Map<String, String>> phases = new ArrayList<>();
            if (plan != null && plan.getPhasesJson() != null && !plan.getPhasesJson().isEmpty()) {
                try {
                    JSONArray arr = new JSONArray(plan.getPhasesJson());
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject p = arr.optJSONObject(i);
                        if (p == null) continue;
                        Map<String, String> m = new LinkedHashMap<>();
                        m.put("name", p.optString("name", ""));
                        m.put("start", p.optString("start", ""));
                        m.put("end", p.optString("end", ""));
                        phases.add(m);
                    }
                } catch (Exception e) { /* ignore malformed phases */ }
            }
            req.setAttribute("phases", phases);

            // 今日任务
            List<DailyTask> todayTasks = new ArrayList<>();
            try {
                todayTasks = taskDAO.findByGoalIdAndDate(goalId, LocalDate.now().toString());
            } catch (Exception e) { /* 表可能还不存在 */ }
            req.setAttribute("todayTasks", todayTasks);
        }

        req.getRequestDispatcher("/studyPlan.jsp").forward(req, resp);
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

        String action = req.getParameter("action");
        if ("regenerate".equals(action)) {
            LearningGoal activeGoal = goalDAO.findActive(userId);
            if (activeGoal != null) regenerate(activeGoal, userId);
        } else if ("saveProgress".equals(action)) {
            // 用户自填每科当前进度（0-100），保存后按新进度重新生成计划，任务随之更新
            LearningGoal activeGoal = goalDAO.findActive(userId);
            if (activeGoal != null) {
                for (Subject s : subjectDAO.findByGoalId(activeGoal.getId())) {
                    int progress = parseInt(req.getParameter("progress_" + s.getId()), -1);
                    if (progress >= 0) {
                        subjectDAO.updateProgress(s.getId(), progress);
                    }
                }
                regenerate(activeGoal, userId);
            }
        } else if ("updateTask".equals(action)) {
            // 手动填写某任务已完成题数
            int taskId = parseInt(req.getParameter("taskId"), -1);
            int doneCount = parseInt(req.getParameter("doneCount"), -1);
            if (taskId > 0 && doneCount >= 0) {
                taskDAO.setDone(taskId, userId, doneCount);
            }
        }
        String back = req.getParameter("back");
        resp.sendRedirect(req.getContextPath() + ("dashboard".equals(back) ? "/dashboard" : "/study-plan"));
    }

    /** 按当前目标 + 已保存的每科进度重新生成学习计划（AI 失败自动兜底） */
    private void regenerate(LearningGoal activeGoal, int userId) {
        int goalId = activeGoal.getId();
        StudyPlan oldPlan = planDAO.findByGoalId(goalId);
        String major = oldPlan != null ? oldPlan.getMajor() : "";
        String school = oldPlan != null ? oldPlan.getSchool() : "";
        int dailyMinutes = oldPlan != null ? oldPlan.getDailyMinutes() : 0;

        List<Subject> subjects = subjectDAO.findByGoalId(goalId);
        List<String> weak = new ArrayList<>();
        try {
            for (UserProgress p : progressDAO.getWeakCategories(userId)) {
                weak.add(p.getCategory());
            }
        } catch (Exception e) { /* ignore */ }

        try {
            new PlanService().generateAndSave(activeGoal, major, school, dailyMinutes, subjects, weak);
        } catch (Exception e) {
            System.err.println("[StudyPlanServlet] 重新生成计划失败: " + e.getMessage());
        }
    }

    private int parseInt(String s, int defaultValue) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}
