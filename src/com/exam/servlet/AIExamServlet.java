package com.exam.servlet;

import com.exam.dao.GoalDAO;
import com.exam.dao.QuestionDAO;
import com.exam.dao.SubjectDAO;
import com.exam.model.LearningGoal;
import com.exam.model.Question;
import com.exam.model.Subject;
import com.exam.model.User;
import com.exam.service.AIService;
import com.exam.util.ExamCache;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * AI 智能出题 Servlet
 * GET  → 显示出题设置页（?subjectId=X 预选科目，?topic=X 预填主题）
 * POST → 调用 AI 生成试卷 → 跳转答题页
 */
@WebServlet("/aiexam")
public class AIExamServlet extends HttpServlet {

    private final QuestionDAO questionDAO = new QuestionDAO();
    private final SubjectDAO subjectDAO = new SubjectDAO();
    private final GoalDAO goalDAO = new GoalDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");

        String subjectId = req.getParameter("subjectId");
        String prefilledTopic = req.getParameter("topic");

        // ===== 从仪表盘/目标页点"刷题"进来：跳到设置页并预选科目，不再自动出题 =====
        if (subjectId != null && !subjectId.isEmpty()) {
            try {
                int sId = Integer.parseInt(subjectId);
                Subject subject = null;
                try {
                    LearningGoal activeGoal = goalDAO.findActive(currentUser != null ? currentUser.getId() : 0);
                    if (activeGoal != null) {
                        for (Subject s : subjectDAO.findByGoalId(activeGoal.getId())) {
                            if (s.getId() == sId) { subject = s; break; }
                        }
                    }
                } catch (Exception e) { /* 查不到科目，降级 */ }

                if (subject != null) {
                    req.setAttribute("prefilledSubjectId", sId);
                    req.setAttribute("prefilledTopic", subject.getName());
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/aiExamSetup.jsp").forward(req, resp);
            return;
        }

        // ===== 普通模式：显示出题设置页 =====
        req.setAttribute("topics", AIService.getTopicSuggestions());
        if (prefilledTopic != null && !prefilledTopic.isEmpty()) {
            req.setAttribute("prefilledTopic", prefilledTopic);
        }
        req.getRequestDispatcher("/aiExamSetup.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");

        String rawTopic = req.getParameter("topic");
        String subTopics = req.getParameter("subTopics");
        final String topic;
        if (subTopics != null && !subTopics.trim().isEmpty()) {
            topic = rawTopic + "（重点考察：" + subTopics + "）";
        } else {
            topic = rawTopic;
        }
        int difficulty = parseInt(req.getParameter("difficulty"), 2);
        int singleNum = parseInt(req.getParameter("singleNum"), 1);
        int judgeNum  = parseInt(req.getParameter("judgeNum"), 1);
        int fillNum   = parseInt(req.getParameter("fillNum"), 0);
        int multiNum  = parseInt(req.getParameter("multiNum"), 0);
        int shortNum  = parseInt(req.getParameter("shortNum"), 0);
        boolean hasReading = "on".equals(req.getParameter("hasReading"));
        int readingNum = parseInt(req.getParameter("readingNum"), 0);
        boolean saveToDB = "on".equals(req.getParameter("saveToDB"));

        // 校验阅读理解的特殊规则
        if (hasReading) {
            // 勾选了阅读理解
            if (readingNum <= 0) {
                req.setAttribute("error", "请选择阅读理解数量（每篇5道题）");
                req.setAttribute("topics", AIService.getTopicSuggestions());
                req.getRequestDispatcher("/aiExamSetup.jsp").forward(req, resp);
                return;
            }
            // 阅读理解模式：只生成阅读理解题（每篇含5道单选题），其余题型强制归零
            singleNum = 0;
            judgeNum = 0;
            fillNum = 0;
            multiNum = 0;
            shortNum = 0;
        } else {
            // 没有勾选阅读理解，必须有其他题型
            if (singleNum + judgeNum + fillNum + multiNum + shortNum <= 0) {
                req.setAttribute("error", "请至少选择一道题目");
                req.setAttribute("topics", AIService.getTopicSuggestions());
                req.getRequestDispatcher("/aiExamSetup.jsp").forward(req, resp);
                return;
            }
        }

        boolean deep = "on".equals(req.getParameter("deep")) || "true".equals(req.getParameter("deep"));
        generateAndForward(req, resp, topic, difficulty, singleNum, judgeNum, fillNum, multiNum, shortNum, hasReading, readingNum, saveToDB, false, deep);
    }

    /**
     * 核心出题逻辑 — doGet 快速模式和 doPost 共用
     * @param skipOnError 出错时不回设置页（快速模式已经跳过了设置页）
     */
    private void generateAndForward(HttpServletRequest req, HttpServletResponse resp,
            String topic, int difficulty, int singleNum, int judgeNum, int fillNum,
            int multiNum, int shortNum,
            boolean hasReading, int readingNum, boolean saveToDB, boolean skipSetupOnError, boolean deep)
            throws ServletException, IOException {

        // 初始化 AI
        AIService aiService;
        try {
            aiService = new AIService();
        } catch (IOException e) {
            // 初始化失败不抛 500，回设置页友好提示
            req.setAttribute("error", "AI 服务初始化失败: " + e.getMessage());
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/aiExamSetup.jsp").forward(req, resp);
            return;
        }

        List<Question> examPaper = new ArrayList<>();

        // 深度模式且无阅读理解：分块并行请求推理模型，总耗时≈最慢一块，大幅加速
        if (deep && !hasReading) {
            try {
                examPaper = aiService.generateMixedBatch(topic, difficulty, singleNum, judgeNum, fillNum, multiNum, shortNum, deep);
                // 解答题标记 examType
                for (Question q : examPaper) {
                    if (q.getType() == 5) q.setExamType(1);
                }
                // 入库
                for (Question q : examPaper) {
                    int realId = questionDAO.add(q);
                    if (realId > 0) q.setId(realId);
                    else q.setId(-1);
                }
                if (saveToDB) {
                    req.setAttribute("info", "已保存题目到题库");
                }
            } catch (IOException e) {
                // 深度模式偶发失败（超时/网关抖动）不抛 500，统一回设置页给出友好提示可重试
                String msg = e.getMessage() != null ? e.getMessage() : "未知错误";
                if (msg.contains("timed out") || msg.contains("超时")) {
                    msg = "推理超时（深度模式耗时较长）";
                }
                req.setAttribute("error", "深度出题失败：" + msg + "。已自动重试仍失败，请稍后重试、减少题量或改用普通模式。");
                req.setAttribute("topics", AIService.getTopicSuggestions());
                req.getRequestDispatcher("/aiExamSetup.jsp").forward(req, resp);
                return;
            }
        } else {
        // 普通模式或含阅读理解：并行出题
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            CompletableFuture<List<Question>> singleFuture = singleNum > 0
                ? CompletableFuture.supplyAsync(() -> wrapGenerate(aiService, topic, difficulty, 1, singleNum, deep), executor)
                : CompletableFuture.completedFuture(Collections.emptyList());
            CompletableFuture<List<Question>> judgeFuture = judgeNum > 0
                ? CompletableFuture.supplyAsync(() -> wrapGenerate(aiService, topic, difficulty, 2, judgeNum, deep), executor)
                : CompletableFuture.completedFuture(Collections.emptyList());
            CompletableFuture<List<Question>> fillFuture = fillNum > 0
                ? CompletableFuture.supplyAsync(() -> wrapGenerate(aiService, topic, difficulty, 3, fillNum, deep), executor)
                : CompletableFuture.completedFuture(Collections.emptyList());
            CompletableFuture<List<Question>> multiFuture = multiNum > 0
                ? CompletableFuture.supplyAsync(() -> wrapGenerate(aiService, topic, difficulty, 4, multiNum, deep), executor)
                : CompletableFuture.completedFuture(Collections.emptyList());
            CompletableFuture<List<Question>> shortFuture = shortNum > 0
                ? CompletableFuture.supplyAsync(() -> wrapShortGenerate(aiService, topic, difficulty, shortNum, deep), executor)
                : CompletableFuture.completedFuture(Collections.emptyList());
            CompletableFuture<List<Question>> readingFuture = hasReading && readingNum > 0
                ? CompletableFuture.supplyAsync(() -> generateReadingComprehensions(aiService, topic, difficulty, readingNum, deep), executor)
                : CompletableFuture.completedFuture(Collections.emptyList());

            // 等待所有并行任务完成
            int futureTimeout = deep ? 320 : 60;
            List<Question> singleList = singleFuture.get(futureTimeout, TimeUnit.SECONDS);
            List<Question> judgeList  = judgeFuture.get(futureTimeout, TimeUnit.SECONDS);
            List<Question> fillList   = fillFuture.get(futureTimeout, TimeUnit.SECONDS);
            List<Question> multiList  = multiFuture.get(futureTimeout, TimeUnit.SECONDS);
            List<Question> shortList  = shortFuture.get(futureTimeout, TimeUnit.SECONDS);
            List<Question> readingList = readingFuture.get(futureTimeout, TimeUnit.SECONDS);

            examPaper.addAll(readingList); // 阅读理解放在最前面
            int singleOff = examPaper.size();
            for (Question q : singleList) q.setId(q.getId() + singleOff);
            examPaper.addAll(singleList);
            int judgeOff = examPaper.size();
            for (Question q : judgeList) q.setId(q.getId() + judgeOff);
            examPaper.addAll(judgeList);
            int fillOff = examPaper.size();
            for (Question q : fillList) q.setId(q.getId() + fillOff);
            examPaper.addAll(fillList);
            int multiOff = examPaper.size();
            for (Question q : multiList) q.setId(q.getId() + multiOff);
            examPaper.addAll(multiList);
            int shortOff = examPaper.size();
            for (Question q : shortList) { q.setId(q.getId() + shortOff); q.setExamType(1); }
            examPaper.addAll(shortList);

            // 入库
            for (Question q : examPaper) {
                int realId = questionDAO.add(q);
                if (realId > 0) q.setId(realId);
                else q.setId(-1);
            }
            if (saveToDB) {
                req.setAttribute("info", "已保存题目到题库");
            }
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (skipSetupOnError) {
                req.setAttribute("error", "AI 出题失败: " + (cause != null ? cause.getMessage() : "未知错误"));
                req.setAttribute("topics", AIService.getTopicSuggestions());
                req.getRequestDispatcher("/aiExamSetup.jsp").forward(req, resp);
                executor.shutdown();
                return;
            }
            if (cause instanceof RuntimeException && cause.getCause() instanceof IOException) {
                throw (IOException) cause.getCause();
            }
            if (cause instanceof IOException) throw (IOException) cause;
            throw new IOException("AI 出题失败: " + (cause != null ? cause.getMessage() : ""), cause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("AI 出题被中断", e);
        } catch (java.util.concurrent.TimeoutException e) {
            if (skipSetupOnError) {
                req.setAttribute("error", "AI 出题超时，深度模式推理时间较长，请减少题目数量或使用普通模式重试");
                req.setAttribute("topics", AIService.getTopicSuggestions());
                req.getRequestDispatcher("/aiExamSetup.jsp").forward(req, resp);
                executor.shutdown();
                return;
            }
            throw new IOException("AI 出题超时，深度模式推理时间较长，请减少题目数量或使用普通模式重试", e);
        } finally {
            executor.shutdown();
            try { executor.awaitTermination(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        }
        } // end of else (非深度模式)

        // 存入 Session + 缓存 → 跳转答题
        HttpSession session = req.getSession();
        String examKey = UUID.randomUUID().toString().replace("-", "");
        int totalScore = examPaper.stream().mapToInt(Question::getScore).sum();

        // 存入 ExamCache（批改时按 examKey 读取，不依赖 session）
        ExamCache.put(examKey, examPaper, totalScore, topic);

        session.setAttribute("examPaper", examPaper);
        User currentUser = (User) session.getAttribute("user");
        session.setAttribute("studentName", currentUser != null ? currentUser.getUsername() : "匿名");
        session.setAttribute("examKey", examKey);
        session.setAttribute("totalScore", totalScore);
        session.setAttribute("examSource", "aiexam");
        session.setAttribute("examTopic", topic);
        session.setAttribute("examReady", true);
        resp.sendRedirect("exam");
    }

    private List<Question> wrapGenerate(AIService ai, String topic, int diff, int type, int count, boolean deep) {
        try { return ai.generateQuestions(topic, diff, type, count, deep); }
        catch (IOException e) { throw new RuntimeException(e); }
    }
    private List<Question> wrapShortGenerate(AIService ai, String topic, int diff, int count, boolean deep) {
        try { return ai.generateShortAnswer(topic, diff, count, deep); }
        catch (IOException e) { throw new RuntimeException(e); }
    }

    private int parseInt(String s, int defaultVal) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return defaultVal; }
    }

    /**
     * 生成阅读理解题目（每篇5道单选题）
     * 复用 AIService 的“阅读理解模式”：先让 AI 写一篇英文短文，再基于短文出5道题。
     * 每道题的 title 形如 【短文内容】N. 题干，exam.jsp 会只显示一次短文、逐题渲染。
     */
    private List<Question> generateReadingComprehensions(AIService ai, String topic, int difficulty, int passageCount, boolean deep) {
        List<Question> readingComprehensions = new ArrayList<>();
        for (int i = 0; i < passageCount; i++) {
            try {
                // 每篇返回 5 道单选题，短文只嵌在第一题里
                readingComprehensions.addAll(ai.generateReadingComprehension(topic, difficulty, deep));
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
        return readingComprehensions;
    }
}
