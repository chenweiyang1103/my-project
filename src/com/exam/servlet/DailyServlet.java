package com.exam.servlet;

import com.exam.dao.*;
import com.exam.model.*;
import com.exam.service.AIService;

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

    /** 每日一题固定为单选题（选择题） */
    private static final int DAILY_QUESTION_TYPE = 1;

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
                // 科目分组：子科目归入父级名下展示；无子科目的顶级科目直接展示（默认目标即此类）
                List<Subject> childSubjects = new ArrayList<>();
                Map<Integer, String> parentNames = new HashMap<>();
                Set<Integer> parentIds = new HashSet<>();
                for (Subject s : allSubjects) {
                    if (s.getParentId() > 0) parentIds.add(s.getParentId());
                }
                for (Subject s : allSubjects) {
                    if (s.getParentId() > 0) {
                        childSubjects.add(s);
                    } else if (!parentIds.contains(s.getId())) {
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

        // 出题：随机选科目 + 随机选知识点，AI 生成全新单选题（失败则回退题库随机）
        Question question = getDailyQuestion(userId, dailySubjectId, seenIds);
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

        // 错题入错题本（按题目所属科目分类，避免落进“未分类”）
        if (!isCorrect && questionId > 0) {
            try {
                Question q = questionDAO.findById(questionId);
                if (q != null && !wrongDAO.existsByUserAndQuestion(userId, questionId)) {
                    WrongQuestion wq = new WrongQuestion();
                    wq.setUserId(userId); wq.setQuestionId(questionId); wq.setUserAnswer(userAnswer);
                    if (q.getCategory() != null && !q.getCategory().isEmpty()) {
                        wq.setCategory(q.getCategory());
                    }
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

    private Question getDailyQuestion(int userId, Integer subjectId, Set<Integer> seenIds) {
        // 1. 随机选科目（用户指定了用指定的，否则从目标里随机抽一个）
        Subject subject = pickSubject(userId, subjectId);

        // 2. 优先 AI 生成一道全新单选题（随机科目 + 随机知识点），保证每次都不重复
        String topic = subject != null ? pickTopic(subject) : null;
        if (topic != null) {
            try {
                AIService ai = new AIService();
                List<Question> generated = ai.generateQuestions(topic, 2, DAILY_QUESTION_TYPE, 1);
                if (generated != null && !generated.isEmpty()) {
                    Question q = generated.get(0);
                    q.setType(DAILY_QUESTION_TYPE);
                    if (subject != null && subject.getName() != null) {
                        q.setCategory(subject.getName());
                    }
                    int realId = questionDAO.add(q);
                    if (realId > 0) {
                        q.setId(realId);
                        try { questionDAO.updateCategory(realId, subject != null ? subject.getName() : ""); } catch (Exception ignored) {}
                    }
                    return q;
                }
            } catch (Exception e) {
                // AI 不可用或失败 → 回退到题库随机
            }
        }

        // 3. 回退：指定科目从题库匹配，否则全库随机（排除已做过的题）
        if (subjectId != null && subjectId > 0) {
            Question q = randomBySubject(subjectId, seenIds);
            if (q != null) return q;
        }
        try {
            Question q = questionDAO.randomOneExcluding(seenIds, DAILY_QUESTION_TYPE);
            if (q != null) return q;
        } catch (Exception ignored) {}

        // 4. 所有题都做过了 → 清除记录重新开始
        seenIds.clear();
        try {
            Question q = questionDAO.randomOneExcluding(null, DAILY_QUESTION_TYPE);
            if (q != null) return q;
        } catch (Exception ignored) {}

        return null;
    }

    /** 从目标里随机选一个科目；用户指定了科目则优先用指定的 */
    private Subject pickSubject(int userId, Integer subjectId) {
        try {
            LearningGoal activeGoal = goalDAO.findActive(userId);
            if (activeGoal == null) return null;
            List<Subject> all = subjectDAO.findByGoalId(activeGoal.getId());
            if (all == null || all.isEmpty()) return null;
            if (subjectId != null && subjectId > 0) {
                for (Subject s : all) {
                    if (s.getId() == subjectId) return s;
                }
            }
            // 随机选一个有知识点的科目（有章节才好按知识点出题）
            List<Subject> candidates = new ArrayList<>();
            for (Subject s : all) {
                try {
                    if (!kpDAO.findBySubjectId(s.getId()).isEmpty()) candidates.add(s);
                } catch (Exception ignored) {}
            }
            if (candidates.isEmpty()) candidates = all;
            return candidates.get((int)(Math.random() * candidates.size()));
        } catch (Exception e) {
            return null;
        }
    }

    /** 随机选一个知识点名作为出题主题；没有知识点就用科目名 */
    private String pickTopic(Subject subject) {
        try {
            List<KnowledgePoint> kps = kpDAO.findBySubjectId(subject.getId());
            if (kps != null && !kps.isEmpty()) {
                return kps.get((int)(Math.random() * kps.size())).getName();
            }
        } catch (Exception ignored) {}
        return subject.getName();
    }

    /** 在指定科目下随机抽一道未做过的题：优先按科目名匹配分类，其次按知识点关键词匹配 */
    private Question randomBySubject(int subjectId, Set<Integer> seenIds) {
        // 1) 按科目名匹配题目分类（question.category）
        try {
            Subject subject = subjectDAO.findById(subjectId);
            if (subject != null && subject.getName() != null && !subject.getName().trim().isEmpty()) {
                Question q = questionDAO.randomOneByCategory(subject.getName(), seenIds, DAILY_QUESTION_TYPE);
                if (q != null) return q;
            }
        } catch (Exception ignored) {}

        // 2) 按知识点关键词匹配，收集所有候选后随机取一
        try {
            List<com.exam.model.KnowledgePoint> kps = kpDAO.findBySubjectId(subjectId);
            if (kps != null && !kps.isEmpty()) {
                List<Question> candidates = new ArrayList<>();
                for (com.exam.model.KnowledgePoint kp : kps) {
                    List<Question> matched = questionDAO.searchByKeyword(kp.getName(), 1, 50);
                    if (matched != null) {
                        for (Question q : matched) {
                            if (q.getType() == DAILY_QUESTION_TYPE && !seenIds.contains(q.getId())) candidates.add(q);
                        }
                    }
                }
                if (!candidates.isEmpty()) {
                    return candidates.get((int)(Math.random() * candidates.size()));
                }
            }
        } catch (Exception ignored) {}

        return null;
    }

    private int parseInt(String s, int d) { try { return Integer.parseInt(s); } catch (Exception e) { return d; } }
    private String trim(String s) { return s == null ? "" : s.trim(); }
}
