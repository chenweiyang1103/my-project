package com.exam.servlet;

import com.exam.dao.*;
import com.exam.model.*;
import com.exam.service.DailyQuoteService;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.*;

/**
 * 个人仪表盘 Servlet — 聚合展示学习数据 + 每日一题 + 打卡
 *
 * URL 映射：
 *   /dashboard              → 仪表盘页面
 *   /dashboard?action=checkin → 每日一题打卡页
 */
@WebServlet("/dashboard")
public class DashboardServlet extends HttpServlet {

    /** 每日一题固定为单选题（选择题） */
    private static final int DAILY_QUESTION_TYPE = 1;

    private final GoalDAO goalDAO = new GoalDAO();
    private final SubjectDAO subjectDAO = new SubjectDAO();
    private final KnowledgePointDAO kpDAO = new KnowledgePointDAO();
    private final CheckinDAO checkinDAO = new CheckinDAO();
    private final ScoreDAO scoreDAO = new ScoreDAO();
    private final WrongQuestionDAO wrongDAO = new WrongQuestionDAO();
    private final QuestionDAO questionDAO = new QuestionDAO();
    private final UserProgressDAO progressDAO = new UserProgressDAO();
    private final DailyTaskDAO dailyTaskDAO = new DailyTaskDAO();
    private final StudyPlanDAO studyPlanDAO = new StudyPlanDAO();
    private final DreamProfileDAO dreamProfileDAO = new DreamProfileDAO();
    private final com.exam.dao.DreamMomentDAO dreamMomentDAO = new com.exam.dao.DreamMomentDAO();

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
        String action = req.getParameter("action");

        // 每日一题打卡页面
        if ("checkin".equals(action)) {
            // 每日一题统一交给 /daily 处理（AI 随机出题 + 科目选择 + 去重）
            resp.sendRedirect(req.getContextPath() + "/daily");
            return;
        }

        // 默认：仪表盘
        showDashboard(req, resp, currentUser);
    }

    /** 展示仪表盘 */
    private void showDashboard(HttpServletRequest req, HttpServletResponse resp, User currentUser)
            throws ServletException, IOException {
        int userId = currentUser.getId();

        // 1. 学习目标
        LearningGoal activeGoal = goalDAO.findActive(userId);
        req.setAttribute("activeGoal", activeGoal);

        if (activeGoal != null) {
            List<Subject> allSubjects = subjectDAO.findByGoalId(activeGoal.getId());
            req.setAttribute("subjects", allSubjects);

            // 加载每个科目的知识点（供前端展开查看）
            Map<Integer, List<KnowledgePoint>> kpMap = new LinkedHashMap<>();
            for (Subject s : allSubjects) {
                try {
                    List<KnowledgePoint> kps = kpDAO.findBySubjectId(s.getId());
                    if (kps != null && !kps.isEmpty()) {
                        kpMap.put(s.getId(), kps);
                    }
                } catch (Exception e) { /* ignore */ }
            }
            req.setAttribute("kpMap", kpMap);

            // 分组：parentSubjects = 顶级父科目，childMap = parentId → 子科目列表
            List<Subject> parentSubjects = new ArrayList<>();
            Map<Integer, List<Subject>> childMap = new LinkedHashMap<>();
            for (Subject s : allSubjects) {
                if (s.getParentId() == 0) {
                    parentSubjects.add(s);
                    if (!childMap.containsKey(s.getId())) {
                        childMap.put(s.getId(), new ArrayList<>());
                    }
                } else {
                    childMap.computeIfAbsent(s.getParentId(), k -> new ArrayList<>()).add(s);
                }
            }
            req.setAttribute("parentSubjects", parentSubjects);
            req.setAttribute("childMap", childMap);

            // 今日任务（每日计划）
            List<DailyTask> todayTasks = new ArrayList<>();
            try {
                todayTasks = dailyTaskDAO.findByGoalIdAndDate(activeGoal.getId(), java.time.LocalDate.now().toString());
            } catch (Exception e) { /* 表可能还不存在 */ }
            req.setAttribute("todayTasks", todayTasks);
        }

        // 2. 打卡信息（checkin 表可能还不存在）
        boolean checkedInToday = false;
        int streak = 0;
        List<String> checkinDates = new ArrayList<>();
        try {
            checkedInToday = checkinDAO.hasCheckedInToday(userId);
            streak = checkinDAO.getStreak(userId);
            checkinDates = checkinDAO.getCheckinDates(userId);
        } catch (Exception e) { /* checkin 表可能还不存在 */ }
        req.setAttribute("checkedInToday", checkedInToday);
        req.setAttribute("streak", streak);
        req.setAttribute("checkinDates", checkinDates);

        // 3. 统计数据
        int totalQuestions = getTotalQuestions(userId);
        req.setAttribute("totalQuestions", totalQuestions);

        double accuracy = getAccuracy(userId);
        req.setAttribute("accuracy", String.format("%.1f", accuracy * 100));

        int wrongCount = getWrongCount(userId);
        req.setAttribute("wrongCount", wrongCount);

        // 4. 学习进度（按分类）— 表可能还不存在
        List<UserProgress> progressList = new ArrayList<>();
        try { progressList = progressDAO.findByUserId(userId); } catch (Exception e) { /* ignore */ }
        req.setAttribute("progressList", progressList);

        // 5. 薄弱分类推荐
        List<UserProgress> weakCategories = new ArrayList<>();
        try { weakCategories = progressDAO.getWeakCategories(userId); } catch (Exception e) { /* ignore */ }
        req.setAttribute("weakCategories", weakCategories);

        // 最近成绩
        List<Score> recentScores = scoreDAO.findByUserId(userId);
        if (recentScores.size() > 5) {
            recentScores = recentScores.subList(0, 5);
        }
        req.setAttribute("recentScores", recentScores);

        // 6. 梦想愿景墙数据（用户自填的目标院校愿景）
        DreamProfile dream = dreamProfileDAO.findByUserId(userId);
        if (dream == null) {
            dream = new DreamProfile();
            dream.setUserId(userId);
        }
        // 学校/专业为空时，用学习计划里已填的报考院校/专业兜底预填
        if (activeGoal != null) {
            try {
                boolean needSchool = dream.getTargetSchool() == null || dream.getTargetSchool().trim().isEmpty();
                boolean needMajor = dream.getTargetMajor() == null || dream.getTargetMajor().trim().isEmpty();
                if (needSchool || needMajor) {
                    StudyPlan sp = studyPlanDAO.findByGoalId(activeGoal.getId());
                    if (sp != null) {
                        if (needSchool) dream.setTargetSchool(sp.getSchool() != null ? sp.getSchool() : "");
                        if (needMajor) dream.setTargetMajor(sp.getMajor() != null ? sp.getMajor() : "");
                    }
                }
            } catch (Exception e) { /* ignore */ }
        }
        req.setAttribute("dream", dream);

        // 上岸幻想时刻：愿景墙展示（表可能还不存在，失败忽略）
        try {
            req.setAttribute("dreamMoment", dreamMomentDAO.getContent(userId));
        } catch (Exception e) { /* ignore */ }

        // 累计答对题数（供愿景墙"价值换算"使用）
        int totalCorrect = 0;
        if (progressList != null) {
            for (UserProgress p : progressList) totalCorrect += p.getTotalCorrect();
        }
        req.setAttribute("totalCorrect", totalCorrect);

        // 每日一句走心鸡汤（按日期+用户轮换）
        req.setAttribute("dailyQuote", DailyQuoteService.getQuote(userId));

        req.getRequestDispatcher("/dashboard.jsp").forward(req, resp);
    }

    /** 每日一题 */
    private void showDailyChallenge(HttpServletRequest req, HttpServletResponse resp, User currentUser)
            throws ServletException, IOException {
        int userId = currentUser.getId();

        // 加载科目列表供前端选择（与 DailyServlet 保持一致）
        try {
            LearningGoal activeGoal = goalDAO.findActive(userId);
            if (activeGoal != null) {
                List<Subject> allSubjects = subjectDAO.findByGoalId(activeGoal.getId());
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

        try {
            // 今日已打卡 → 加载今天答的题，展示回顾
            if (checkinDAO.hasCheckedInToday(userId)) {
                Map<String, Object> today = checkinDAO.getTodayCheckin(userId);
                int qid = today.containsKey("questionId") ? ((Number)today.get("questionId")).intValue() : -1;
                boolean wasCorrect = today.containsKey("isCorrect") && ((Number)today.get("isCorrect")).intValue() == 1;
                Question detailQ = qid > 0 ? questionDAO.findById(qid) : null;
                if (detailQ != null) {
                    req.setAttribute("checkinSuccess", true);
                    req.setAttribute("isCorrect", wasCorrect);
                    req.setAttribute("dailyQuestion", detailQ);
                    req.setAttribute("correctAnswer", detailQ.getAnswer());
                    req.setAttribute("userAnswer", wasCorrect ? detailQ.getAnswer() : "?");
                } else {
                    req.setAttribute("alreadyCheckedIn", true);
                }
                req.setAttribute("streak", checkinDAO.getStreak(userId));
                req.getRequestDispatcher("/dailyChallenge.jsp").forward(req, resp);
                return;
            }
        } catch (Exception e) {
            // checkin 表可能还不存在，继续显示题目
        }

        // 随机抽取一道题
        Question question = getRandomQuestion();
        if (question == null) {
            question = new Question();
            question.setId(-1);
            question.setType(1);
            question.setTitle("下列哪个不是 Java 的基本数据类型？");
            question.setOptionA("int");
            question.setOptionB("boolean");
            question.setOptionC("String");
            question.setOptionD("double");
            question.setAnswer("C");
            question.setScore(5);
        }

        req.setAttribute("dailyQuestion", question);
        try {
            req.setAttribute("streak", checkinDAO.getStreak(userId));
        } catch (Exception e) {
            req.setAttribute("streak", 0);
        }
        req.getRequestDispatcher("/dailyChallenge.jsp").forward(req, resp);
    }

    /** 从题库中随机抽一道单选题（覆盖目标内所有科目） */
    private Question getRandomQuestion() {
        try {
            Question q = questionDAO.randomOneExcluding(null, DAILY_QUESTION_TYPE);
            if (q != null) return q;
        } catch (Exception ignored) {}
        return null;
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

        if ("checkin".equals(action)) {
            int userId = currentUser.getId();
            int questionId = parseInt(req.getParameter("questionId"), -1);
            String userAnswer = trim(req.getParameter("userAnswer"));
            String correctAnswer = trim(req.getParameter("correctAnswer"));

            boolean isCorrect = userAnswer.equalsIgnoreCase(correctAnswer);
            boolean success = checkinDAO.checkin(userId, questionId, isCorrect);

            // 错题入错题本（按题目所属科目分类，避免落进"未分类"）
            if (!isCorrect && questionId > 0) {
                try {
                    if (!wrongDAO.existsByUserAndQuestion(userId, questionId)) {
                        Question wrongQ = questionDAO.findById(questionId);
                        WrongQuestion wq = new WrongQuestion();
                        wq.setUserId(userId);
                        wq.setQuestionId(questionId);
                        wq.setUserAnswer(userAnswer);
                        if (wrongQ != null && wrongQ.getCategory() != null && !wrongQ.getCategory().isEmpty()) {
                            wq.setCategory(wrongQ.getCategory());
                        }
                        wrongDAO.save(wq);
                    }
                } catch (Exception ignored) {}
            }

            // 加载题目详情（用于展示解析）
            Question detailQ = questionDAO.findById(questionId);
            if (detailQ == null) {
                detailQ = new Question();
                detailQ.setId(questionId);
            }

            if (success) {
                req.setAttribute("checkinSuccess", true);
                req.setAttribute("isCorrect", isCorrect);
            } else {
                req.setAttribute("alreadyCheckedIn", true);
            }
            req.setAttribute("streak", checkinDAO.getStreak(userId));
            req.setAttribute("userAnswer", userAnswer);
            req.setAttribute("correctAnswer", correctAnswer);
            req.setAttribute("dailyQuestion", detailQ);
            req.getRequestDispatcher("/dailyChallenge.jsp").forward(req, resp);
        }
    }

    // ==================== 统计辅助方法 ====================

    private int getTotalQuestions(int userId) {
        try {
            List<Score> scores = scoreDAO.findByUserId(userId);
            int total = 0;
            for (Score s : scores) {
                if (s.getExamDetail() != null && !s.getExamDetail().isEmpty()) {
                    total += countJsonQuestions(s.getExamDetail());
                }
            }
            return Math.max(total, 0);
        } catch (Exception e) {
            return 0;
        }
    }

    private int countJsonQuestions(String json) {
        int count = 0;
        int idx = 0;
        while ((idx = json.indexOf("\"title\"", idx)) != -1) {
            count++;
            idx++;
        }
        return Math.max(count, 1);
    }

    private double getAccuracy(int userId) {
        try {
            List<Score> scores = scoreDAO.findByUserId(userId);
            if (scores.isEmpty()) return 0;
            int totalScore = 0;
            int totalMax = 0;
            for (Score s : scores) {
                totalScore += s.getTotalScore();
                if (s.getExamDetail() != null) {
                    totalMax += estimateMaxScore(s.getExamDetail());
                }
            }
            if (totalMax == 0) return 0;
            return (double) totalScore / totalMax;
        } catch (Exception e) {
            return 0;
        }
    }

    private int estimateMaxScore(String json) {
        int max = 0;
        int idx = 0;
        while ((idx = json.indexOf("\"score\"", idx)) != -1) {
            int colon = json.indexOf(":", idx);
            if (colon > 0) {
                try {
                    String sub = json.substring(colon + 1, Math.min(colon + 10, json.length()))
                        .replaceAll("[^0-9]", "");
                    if (!sub.isEmpty()) {
                        max += Integer.parseInt(sub);
                    }
                } catch (NumberFormatException ignored) {}
            }
            idx++;
        }
        return Math.max(max, 5);
    }

    private int getWrongCount(int userId) {
        try {
            return wrongDAO.countByUserId(userId);
        } catch (Exception e) {
            return 0;
        }
    }

    private int parseInt(String s, int defaultValue) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return defaultValue; }
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
