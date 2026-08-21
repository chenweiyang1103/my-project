package com.exam.servlet;

import com.exam.dao.*;
import com.exam.model.*;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 每日一题 Servlet — 独立 URL: /daily
 */
@WebServlet("/daily")
public class DailyServlet extends HttpServlet {

    private final CheckinDAO checkinDAO = new CheckinDAO();
    private final QuestionDAO questionDAO = new QuestionDAO();
    private final WrongQuestionDAO wrongDAO = new WrongQuestionDAO();
    private final GoalDAO goalDAO = new GoalDAO();
    private final SubjectDAO subjectDAO = new SubjectDAO();
    private final KnowledgePointDAO kpDAO = new KnowledgePointDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        try {
            doGetInternal(req, resp);
        } catch (Exception e) {
            e.printStackTrace();
            throw new ServletException("每日一题加载失败: " + e.getMessage(), e);
        }
    }

    private void doGetInternal(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");
        if (currentUser == null) {
            resp.sendRedirect(req.getContextPath() + "/user?action=login");
            return;
        }
        int userId = currentUser.getId();

        // 加载科目列表供前端选择
        try {
            LearningGoal activeGoal = goalDAO.findActive(userId);
            if (activeGoal != null) {
                List<Subject> allSubjects = subjectDAO.findByGoalId(activeGoal.getId());
                // 只取子科目（有 parentId 的）
                List<Subject> childSubjects = new ArrayList<>();
                Map<Integer, String> parentNames = new HashMap<>();
                for (Subject s : allSubjects) {
                    if (s.getParentId() > 0) {
                        childSubjects.add(s);
                    } else {
                        parentNames.put(s.getId(), s.getName());
                    }
                }
                req.setAttribute("dailySubjects", childSubjects);
                req.setAttribute("dailyParentNames", parentNames);
            }
        } catch (Exception e) { /* ignore */ }

        // 用户选择的出题科目（从 session 或请求参数取）
        String subjectIdParam = req.getParameter("subjectId");
        if (subjectIdParam != null && !subjectIdParam.isEmpty()) {
            session.setAttribute("dailySubjectId", Integer.parseInt(subjectIdParam));
        }
        Integer dailySubjectId = (Integer) session.getAttribute("dailySubjectId");
        req.setAttribute("dailySubjectId", dailySubjectId);

        String action = req.getParameter("action");
        boolean isNextQuestion = "next".equals(action);

        // 今日已做题 ID 集合（session 级别，避免重复出同一道题）
        @SuppressWarnings("unchecked")
        Set<Integer> seenIds = (Set<Integer>) session.getAttribute("dailySeenIds");
        if (seenIds == null) {
            seenIds = new HashSet<>();
            session.setAttribute("dailySeenIds", seenIds);
        }
        // 如果是再来一题，把上一题的 ID 也加入排除列表
        String lastQidParam = req.getParameter("lastQid");
        if (lastQidParam != null && !lastQidParam.isEmpty()) {
            try { seenIds.add(Integer.parseInt(lastQidParam)); } catch (NumberFormatException ignored) {}
        }

        // 今天已打卡 → 加载今天答的题展示回顾（但"再来一题"跳过此检查）
        if (!isNextQuestion) {
            try {
                if (checkinDAO.hasCheckedInToday(userId)) {
                    Map<String, Object> today = checkinDAO.getTodayCheckin(userId);
                    int qid = today.containsKey("questionId") ? ((Number)today.get("questionId")).intValue() : -1;
                    boolean wasCorrect = today.containsKey("isCorrect") && ((Number)today.get("isCorrect")).intValue() == 1;
                    Question q = qid > 0 ? questionDAO.findById(qid) : null;
                    if (q != null) {
                        req.setAttribute("checkinSuccess", true);
                        req.setAttribute("isCorrect", wasCorrect);
                        req.setAttribute("dailyQuestion", q);
                        req.setAttribute("correctAnswer", q.getAnswer());
                        req.setAttribute("userAnswer", wasCorrect ? q.getAnswer() : "?");
                    } else {
                        req.setAttribute("alreadyCheckedIn", true);
                    }
                    req.setAttribute("streak", checkinDAO.getStreak(userId));
                    req.getRequestDispatcher("/dailyChallenge.jsp").forward(req, resp);
                    return;
                }
            } catch (Exception e) { /* 表不存在，继续显示新题 */ }
        }

        // 随机抽题（优先从选定科目，排除已做过的题）
        Question question = getRandomQuestion(userId, dailySubjectId, seenIds);
        if (question == null) {
            question = new Question();
            question.setId(-1); question.setType(1);
            question.setTitle("下列哪个不是 Java 的基本数据类型？");
            question.setOptionA("int"); question.setOptionB("boolean");
            question.setOptionC("String"); question.setOptionD("double");
            question.setAnswer("C"); question.setScore(5);
        }
        req.setAttribute("dailyQuestion", question);
        try { req.setAttribute("streak", checkinDAO.getStreak(userId)); } catch (Exception e) { req.setAttribute("streak", 0); }
        req.getRequestDispatcher("/dailyChallenge.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        try {
            doPostInternal(req, resp);
        } catch (Exception e) {
            e.printStackTrace();
            throw new ServletException("每日一题提交失败: " + e.getMessage(), e);
        }
    }

    private void doPostInternal(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");
        if (currentUser == null) {
            resp.sendRedirect(req.getContextPath() + "/user?action=login");
            return;
        }
        int userId = currentUser.getId();
        int questionId = parseInt(req.getParameter("questionId"), -1);

        // 记录已做题 ID
        @SuppressWarnings("unchecked")
        Set<Integer> seenIds = (Set<Integer>) session.getAttribute("dailySeenIds");
        if (seenIds == null) {
            seenIds = new HashSet<>();
            session.setAttribute("dailySeenIds", seenIds);
        }
        if (questionId > 0) seenIds.add(questionId);

        String userAnswer = trim(req.getParameter("userAnswer"));
        String correctAnswer = trim(req.getParameter("correctAnswer"));

        boolean isCorrect = userAnswer.equalsIgnoreCase(correctAnswer);
        checkinDAO.checkin(userId, questionId, isCorrect);

        // 错题入错题本
        if (!isCorrect && questionId > 0) {
            try {
                Question q = questionDAO.findById(questionId);
                if (q != null && !wrongDAO.existsByUserAndQuestion(userId, questionId)) {
                    WrongQuestion wq = new WrongQuestion();
                    wq.setUserId(userId); wq.setQuestionId(questionId); wq.setUserAnswer(userAnswer);
                    wrongDAO.save(wq);
                }
            } catch (Exception ignored) {}
        }

        // 加载题目详情展示解析
        Question detailQ = questionId > 0 ? questionDAO.findById(questionId) : null;
        if (detailQ == null) { detailQ = new Question(); detailQ.setId(questionId); }

        req.setAttribute("checkinSuccess", true);
        req.setAttribute("isCorrect", isCorrect);
        req.setAttribute("dailyQuestion", detailQ);
        req.setAttribute("correctAnswer", correctAnswer);
        req.setAttribute("userAnswer", userAnswer);
        try { req.setAttribute("streak", checkinDAO.getStreak(userId)); } catch (Exception e) { req.setAttribute("streak", 0); }
        req.getRequestDispatcher("/dailyChallenge.jsp").forward(req, resp);
    }

    private Question getRandomQuestion(int userId, Integer subjectId, Set<Integer> seenIds) {
        // 1. 优先从错题本随机抽（排除已做过的）
        try {
            List<WrongQuestion> wrongs = wrongDAO.findByUserId(userId);
            if (wrongs != null && !wrongs.isEmpty()) {
                // 过滤掉已做过的错题
                List<WrongQuestion> fresh = new ArrayList<>();
                for (WrongQuestion wq : wrongs) {
                    if (!seenIds.contains(wq.getQuestionId())) {
                        fresh.add(wq);
                    }
                }
                if (!fresh.isEmpty()) {
                    Question q = questionDAO.findById(fresh.get((int)(Math.random() * fresh.size())).getQuestionId());
                    if (q != null) return q;
                }
            }
        } catch (Exception ignored) {}

        // 2. 从指定科目的知识点中匹配（排除已做过的）
        if (subjectId != null && subjectId > 0) {
            try {
                List<com.exam.model.KnowledgePoint> kps = kpDAO.findBySubjectId(subjectId);
                if (kps != null && !kps.isEmpty()) {
                    for (int attempt = 0; attempt < 30; attempt++) {
                        com.exam.model.KnowledgePoint kp = kps.get((int)(Math.random() * kps.size()));
                        List<Question> matched = questionDAO.searchByKeyword(kp.getName(), 1, 10);
                        if (matched != null) {
                            for (Question q : matched) {
                                if (!seenIds.contains(q.getId()) && Math.random() < 0.3) {
                                    return q;
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        // 3. 兜底：全库随机排除已做过的题
        try {
            Question q = questionDAO.randomOneExcluding(seenIds);
            if (q != null) return q;
        } catch (Exception ignored) {}

        // 4. 所有题都做过了 → 清除记录重新开始
        seenIds.clear();
        try {
            Question q = questionDAO.randomOneExcluding(null);
            if (q != null) return q;
        } catch (Exception ignored) {}

        return null;
    }

    private int parseInt(String s, int d) { try { return Integer.parseInt(s); } catch (Exception e) { return d; } }
    private String trim(String s) { return s == null ? "" : s.trim(); }
}
