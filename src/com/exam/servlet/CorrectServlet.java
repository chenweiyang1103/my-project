package com.exam.servlet;

import com.exam.dao.ExamProgressDAO;
import com.exam.dao.ScoreDAO;
import com.exam.dao.UserProgressDAO;
import com.exam.dao.WrongQuestionDAO;
import com.exam.model.Question;
import com.exam.model.Score;
import com.exam.model.User;
import com.exam.model.WrongQuestion;
import com.exam.service.AIService;
import com.exam.service.JudgeService;
import com.exam.util.ExamCache;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 批改 Servlet
 * 接收考生答案 → 自动比对 → 算分 → 显示结果
 */
@WebServlet("/correct")
public class CorrectServlet extends HttpServlet {

    private final ScoreDAO scoreDAO = new ScoreDAO();
    private final WrongQuestionDAO wrongQuestionDAO = new WrongQuestionDAO();
    private final ExamProgressDAO progressDAO = new ExamProgressDAO();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");

        HttpSession session = req.getSession();

        // ===== 优先从 ExamCache 获取试卷数据（按 examKey） =====
        // 这样可以避免 session 中 examPaper 被覆盖导致批改数据不一致
        String submittedExamKey = req.getParameter("examKey");
        List<Question> examPaper = null;
        String studentName = (String) session.getAttribute("studentName");
        String examTopic = (String) session.getAttribute("examTopic");
        int cachedTotalScore = 0;

        if (submittedExamKey != null && !submittedExamKey.isEmpty()) {
            ExamCache.CacheEntry cached = ExamCache.get(submittedExamKey);
            if (cached != null) {
                examPaper = cached.questions;
                cachedTotalScore = cached.totalScore;
                examTopic = cached.topic != null ? cached.topic : examTopic;
            }
        }

        // 缓存未命中，回退到 session（兼容旧版或直接刷新页面后提交）
        if (examPaper == null || examPaper.isEmpty()) {
            @SuppressWarnings("unchecked")
            List<Question> sessionPaper = (List<Question>) session.getAttribute("examPaper");
            examPaper = sessionPaper;
        }

        if (examPaper == null || examPaper.isEmpty()) {
            resp.sendRedirect("exam");
            return;
        }

        // 批改：逐题比对答案
        int totalScore = 0;
        int earnedScore = 0;
        List<Question> wrongQuestions = new ArrayList<>();
        JSONArray detailArr = new JSONArray(); // 完整试卷详情

        // 初始化 AI 服务（填空题批改用，懒加载）
        AIService aiService = null;
        boolean aiAvailable = false;
        try {
            aiService = new AIService();
            aiAvailable = true;
        } catch (Exception e) {
            // AI 不可用时回退到精确匹配
        }

        // 提前获取当前用户（用于自动清除已答对的旧错题）
        User currentUser = (User) session.getAttribute("user");

        for (int i = 0; i < examPaper.size(); i++) {
            Question q = examPaper.get(i);
            String userAnswer;
            if (q.getType() == 3) {
                // 填空题多空：多个输入框同名，getParameterValues 获取全部值，分号拼接
                String[] values = req.getParameterValues("answer_" + q.getId());
                if (values != null && values.length > 0) {
                    StringBuilder sb = new StringBuilder();
                    for (int j = 0; j < values.length; j++) {
                        if (j > 0) sb.append("；");
                        if (values[j] != null && !values[j].trim().isEmpty()) {
                            sb.append(values[j].trim());
                        }
                    }
                    userAnswer = sb.toString();
                } else {
                    userAnswer = req.getParameter("answer_" + q.getId());
                }
            } else if (q.getType() == 4) {
                // 多选题：收集所有选中的 checkbox，排序拼接
                String[] values = req.getParameterValues("answer_" + q.getId());
                if (values != null && values.length > 0) {
                    java.util.Arrays.sort(values);
                    userAnswer = String.join("", values);
                } else {
                    userAnswer = "";
                }
            } else {
                userAnswer = req.getParameter("answer_" + q.getId());
            }

            totalScore += q.getScore();
            boolean correct = false;

            // 未作答 → 直接算错，不走 AI/比对逻辑
            boolean unanswered = (userAnswer == null || userAnswer.trim().isEmpty());
            if (unanswered) {
                q.setUserAnswer("");
                wrongQuestions.add(q);
                // 仍需构建详情 JSON，跳过 grading 逻辑
            } else if (q.getType() == 3) {
                // ===== 填空题：AI 语义批改 =====
                if (!aiAvailable) {
                    // AI 不可用：精确匹配兜底
                    String normalizedUser = Question.normalizeAnswer(userAnswer, q.getType());
                    String normalizedCorrect = Question.normalizeAnswer(q.getAnswer(), q.getType());
                    correct = normalizedUser.equalsIgnoreCase(normalizedCorrect);
                    if (correct) {
                        earnedScore += q.getScore();
                    } else {
                        q.setUserAnswer(userAnswer);
                        wrongQuestions.add(q);
                    }
                } else {
                    try {
                        String resultJson = aiService.judgeFillBlank(q, userAnswer);
                        JSONObject judgment = new JSONObject(resultJson);
                        boolean aiCorrect = judgment.optBoolean("correct", false);
                        int awarded = judgment.optInt("score", 0);
                        String comment = judgment.optString("judgment", "");

                        q.setUserAnswer(userAnswer);
                        q.setAiJudgment(comment);
                        q.setAwardedScore(awarded);

                        if (aiCorrect || awarded >= q.getScore()) {
                            correct = true;
                            earnedScore += q.getScore();
                        } else if (awarded > 0) {
                            // 部分给分
                            earnedScore += awarded;
                            correct = true; // 部分正确不算错题
                        }
                        if (!correct) {
                            wrongQuestions.add(q);
                        }
                    } catch (Exception e) {
                        // AI 批改失败，回退
                        String normalizedUser = Question.normalizeAnswer(userAnswer, q.getType());
                        String normalizedCorrect = Question.normalizeAnswer(q.getAnswer(), q.getType());
                        correct = normalizedUser.equalsIgnoreCase(normalizedCorrect);
                        if (correct) {
                            earnedScore += q.getScore();
                        } else {
                            q.setUserAnswer(userAnswer);
                            q.setAiJudgment("AI 批改异常，已使用精确匹配");
                            wrongQuestions.add(q);
                        }
                    }
                }
            } else if (q.getType() == 5) {
                // ===== 简答题：AI 语义批改 =====
                userAnswer = req.getParameter("answer_" + q.getId());
                if (userAnswer == null) userAnswer = "";

                totalScore += q.getScore();

                if (!aiAvailable) {
                    // AI 不可用：精确匹配兜底
                    String normalizedUser = Question.normalizeAnswer(userAnswer, q.getType());
                    String normalizedCorrect = Question.normalizeAnswer(
                            q.getReferenceAnswer() != null ? q.getReferenceAnswer() : q.getAnswer(), q.getType());
                    correct = normalizedUser.equalsIgnoreCase(normalizedCorrect);
                    if (correct) {
                        earnedScore += q.getScore();
                    } else {
                        q.setUserAnswer(userAnswer);
                        wrongQuestions.add(q);
                    }
                } else {
                    try {
                        String resultJson = aiService.judgeShortAnswer(q, userAnswer);
                        JSONObject judgment = new JSONObject(resultJson);
                        boolean aiCorrect = judgment.optBoolean("correct", false);
                        int awarded = judgment.optInt("score", 0);
                        String comment = judgment.optString("judgment", "");

                        q.setUserAnswer(userAnswer);
                        q.setAiJudgment(comment);
                        q.setAwardedScore(awarded);

                        if (aiCorrect || awarded >= q.getScore()) {
                            correct = true;
                            earnedScore += q.getScore();
                        } else if (awarded > 0) {
                            earnedScore += awarded;
                            correct = true;
                        }
                        if (!correct) {
                            wrongQuestions.add(q);
                        }
                    } catch (Exception e) {
                        // AI 批改失败，回退到精确匹配
                        String normalizedUser = Question.normalizeAnswer(userAnswer, q.getType());
                        String normalizedCorrect = Question.normalizeAnswer(
                                q.getReferenceAnswer() != null ? q.getReferenceAnswer() : q.getAnswer(), q.getType());
                        correct = normalizedUser.equalsIgnoreCase(normalizedCorrect);
                        if (correct) {
                            earnedScore += q.getScore();
                        } else {
                            q.setUserAnswer(userAnswer);
                            q.setAiJudgment("AI 批改异常，已使用精确匹配");
                            wrongQuestions.add(q);
                        }
                    }
                }
            } else if (q.getType() == 6) {
                // ===== 编程题：本地编译运行判题 + 提交后 AI 严格复查 =====
                q.setUserAnswer(userAnswer);
                // 考生可能在答题页切换了语言：优先用提交的语言判题，否则用题目默认语言
                String judgeLang = req.getParameter("lang_" + q.getId());
                if (judgeLang == null || judgeLang.trim().isEmpty()) judgeLang = q.getLanguage();
                // 未修改的预填模板（整段 starterCode 或函数题提示）视为未作答，避免模板代码进入错题本
                if (q.isPristineSubmission(userAnswer, judgeLang)) {
                    userAnswer = "";
                    q.setUserAnswer("");
                }
                // 函数题：学生只写了函数体，判题前把 import/签名/main 驱动补全成完整程序
                String codeToJudge = q.isFunctionQuestion()
                        ? Question.wrapFunctionBody(q.getStarterCode(), userAnswer)
                        : userAnswer;
                try {
                    JudgeService.JudgeResult jr = new JudgeService().judge(
                            judgeLang, codeToJudge, q.getTestCases(),
                            q.getTimeLimitMs(), q.getMemoryLimitMb(), q.getScore());
                    int awarded = jr.score;
                    String judgeSummary = jr.summary;

                    // 提交后 AI 严格复查：故意找茬（边界值/溢出/除零/空输入等），只减分不增分。
                    // 仅在代码可编译运行（非 CE/TLE/RE）时复查，避免对语法错误/超时重复扣分。
                    if (aiAvailable && jr.compiled
                            && !"CE".equals(jr.status) && !"TLE".equals(jr.status) && !"RE".equals(jr.status)) {
                        try {
                            String aiJson = aiService.judgeProgramming(q, codeToJudge, judgeLang);
                            JSONObject aj = new JSONObject(aiJson);
                            boolean aiCorrect = aj.optBoolean("correct", true);
                            int aiScore = aj.optInt("score", -1);
                            if (aiScore < 0) aiScore = aiCorrect ? q.getScore() : 0;
                            aiScore = Math.max(0, Math.min(aiScore, q.getScore()));
                            String aiComment = aj.optString("judgment", "");
                            if (!aiComment.isEmpty()) {
                                judgeSummary += "\n\n⚖️ 严格复查：" + aiComment;
                            }
                            // 只减分不增分：AI 判定有隐藏缺陷时收紧最终得分
                            if (!aiCorrect || aiScore < awarded) {
                                awarded = Math.min(awarded, aiScore);
                            }
                        } catch (Exception e) {
                            // AI 复查失败，保持本地判题结果
                        }
                    }

                    q.setAiJudgment(judgeSummary);
                    q.setAwardedScore(awarded);
                    earnedScore += awarded;
                    if (awarded >= q.getScore()) {
                        correct = true;
                    } else {
                        wrongQuestions.add(q);
                    }
                } catch (Exception e) {
                    q.setAiJudgment("判题异常：" + (e.getMessage() != null ? e.getMessage() : "未知错误"));
                    wrongQuestions.add(q);
                }
            } else {
                String normalizedUser = Question.normalizeAnswer(userAnswer, q.getType());
                String normalizedCorrect = Question.normalizeAnswer(q.getAnswer(), q.getType());
                correct = normalizedUser.equals(normalizedCorrect);

                if (correct) {
                    earnedScore += q.getScore();
                } else {
                    // 规范化后再存储，确保显示统一（数字→字母，全角→半角）
                    q.setUserAnswer(Question.normalizeAnswer(userAnswer, q.getType()));
                    wrongQuestions.add(q);
                }
            }

            // 答对时自动清除该题的历史错题记录
            if (correct && currentUser != null) {
                wrongQuestionDAO.deleteByUserAndQuestion(currentUser.getId(), q.getId());
            }

            // 构建每道题的答题详情
            JSONObject item = new JSONObject();
            item.put("type", q.getType());
            item.put("title", q.getTitle());
            item.put("optionA", q.getOptionA() != null ? q.getOptionA() : "");
            item.put("optionB", q.getOptionB() != null ? q.getOptionB() : "");
            item.put("optionC", q.getOptionC() != null ? q.getOptionC() : "");
            item.put("optionD", q.getOptionD() != null ? q.getOptionD() : "");
            item.put("answer", q.getAnswer());
            // 单选/判断：规范化答案再存储（数字→字母，全角→半角）；填空/编程保留原文
            if (q.getType() == 3 || q.getType() == 6) {
                item.put("userAnswer", userAnswer != null ? userAnswer : "");
            } else {
                item.put("userAnswer", Question.normalizeAnswer(userAnswer, q.getType()));
            }
            item.put("score", q.getScore());
            item.put("correct", correct);
            item.put("explanation", q.getExplanation() != null ? q.getExplanation() : "");
            if (q.getType() == 3) {
                item.put("aiJudgment", q.getAiJudgment() != null ? q.getAiJudgment() : "");
                item.put("awardedScore", q.getAwardedScore());
            } else if (q.getType() == 5) {
                item.put("aiJudgment", q.getAiJudgment() != null ? q.getAiJudgment() : "");
                item.put("awardedScore", q.getAwardedScore());
                item.put("referenceAnswer", q.getReferenceAnswer() != null ? q.getReferenceAnswer() : "");
            } else if (q.getType() == 6) {
                item.put("aiJudgment", q.getAiJudgment() != null ? q.getAiJudgment() : "");
                item.put("awardedScore", q.getAwardedScore());
                String submittedLang = req.getParameter("lang_" + q.getId());
                item.put("language", (submittedLang != null && !submittedLang.trim().isEmpty()) ? submittedLang.trim() : (q.getLanguage() != null ? q.getLanguage() : ""));
                item.put("referenceCode", q.getReferenceCode() != null ? q.getReferenceCode() : "");
            }
            detailArr.put(item);
        }

        // 自动将错题加入错题本（答对时自动清除历史错题）
        if (currentUser != null) {
            int userId = currentUser.getId();

            // 从考试主题推导科目分类
            // examTopic 已在方法顶部声明，此处复用缓存中读取的值
            String derivedCategory = null;
            if (examTopic != null && !examTopic.isEmpty()) {
                // 提取科目名："数据结构：二叉树" → "数据结构"
                String subjectPart = examTopic.split("[：:]")[0].trim();
                // 匹配用户科目
                try {
                    com.exam.dao.GoalDAO gdao = new com.exam.dao.GoalDAO();
                    com.exam.model.LearningGoal ag = gdao.findActive(userId);
                    if (ag != null) {
                        com.exam.dao.SubjectDAO sdao = new com.exam.dao.SubjectDAO();
                        java.util.List<com.exam.model.Subject> subs = sdao.findByGoalId(ag.getId());
                        for (com.exam.model.Subject sub : subs) {
                            if (sub.getName().equals(subjectPart) || examTopic.contains(sub.getName())) {
                                derivedCategory = sub.getName();
                                break;
                            }
                        }
                    }
                } catch (Exception e) { /* ignore */ }
                // 匹配不到就用主题本身
                if (derivedCategory == null) derivedCategory = subjectPart;
            }

            for (Question wq : wrongQuestions) {
                try {
                    // save() 内部先查后写：已存在则更新（刷新本次的作答与时间），不存在则插入
                    WrongQuestion w = new WrongQuestion();
                    w.setUserId(userId);
                    w.setQuestionId(wq.getId());
                    w.setUserAnswer(wq.getUserAnswerDisplay());
                    if (derivedCategory != null) {
                        w.setCategory(derivedCategory);
                    } else if (wq.getCategory() != null && !wq.getCategory().isEmpty()) {
                        w.setCategory(wq.getCategory());
                    }
                    wrongQuestionDAO.save(w);
                } catch (Exception e) {
                    System.err.println("[CorrectServlet] 错题入库失败: " + e.getMessage());
                }
            }
        }

        // 保存成绩（含完整试卷 JSON）
        Score score = new Score();
        score.setUserId(currentUser != null ? currentUser.getId() : 0);
        score.setStudentName(studentName != null ? studentName
                : (currentUser != null ? currentUser.getUsername() : "匿名"));
        score.setTotalScore(earnedScore);
        score.setExamDetail(detailArr.toString());
        scoreDAO.save(score);

        // ===== 更新用户学习进度（按科目追踪） =====
        if (currentUser != null) {
            UserProgressDAO progressDAO = new UserProgressDAO();
            // 从考试主题中提取科目名："高等数学：极限、导数" → "高等数学"
            // examTopic 已在方法顶部声明，此处复用缓存中读取的值
            String subjectName = "综合练习";
            if (examTopic != null && !examTopic.isEmpty()) {
                // 取冒号或括号前的部分作为科目名
                int end = examTopic.indexOf("：");
                if (end < 0) end = examTopic.indexOf("（");
                if (end < 0) end = examTopic.indexOf("(");
                subjectName = end > 0 ? examTopic.substring(0, end).trim() : examTopic.trim();
                if (subjectName.length() > 30) subjectName = subjectName.substring(0, 30);
            }
            java.util.Map<String, Integer> typeDone = new java.util.LinkedHashMap<>();
            java.util.Map<String, Integer> typeCorrect = new java.util.LinkedHashMap<>();
            for (Question q : examPaper) {
                String cat = subjectName;
                typeDone.put(cat, typeDone.getOrDefault(cat, 0) + 1);
                if (wrongQuestions == null || !wrongQuestions.contains(q)) {
                    typeCorrect.put(cat, typeCorrect.getOrDefault(cat, 0) + 1);
                }
            }
            for (String cat : typeDone.keySet()) {
                int done = typeDone.getOrDefault(cat, 0);
                int correct = typeCorrect.getOrDefault(cat, 0);
                progressDAO.accumulate(currentUser.getId(), cat, done, correct);
            }

            // ===== 更新今日任务完成数（按科目名匹配，best-effort，绝不破坏批改） =====
            try {
                com.exam.model.LearningGoal ag = new com.exam.dao.GoalDAO().findActive(currentUser.getId());
                if (ag != null && subjectName != null && !subjectName.isEmpty()) {
                    int doneForSubject = typeDone.getOrDefault(subjectName, 0);
                    if (doneForSubject <= 0 && !typeDone.isEmpty()) {
                        doneForSubject = typeDone.values().iterator().next();
                    }
                    new com.exam.dao.DailyTaskDAO().incrementDone(
                            ag.getId(), java.time.LocalDate.now().toString(), subjectName, doneForSubject);
                }
            } catch (Exception e) { /* ignore */ }
        }

        // 传递结果到 JSP
        req.setAttribute("studentName", score.getStudentName());
        req.setAttribute("earnedScore", earnedScore);
        req.setAttribute("totalScore", totalScore);
        req.setAttribute("wrongQuestions", wrongQuestions);
        req.setAttribute("totalCount", examPaper.size());
        req.setAttribute("correctCount", examPaper.size() - wrongQuestions.size());

        // 清除 session 中的试卷和考试状态（防止重复提交）
        session.removeAttribute("examPaper");
        session.removeAttribute("examReady");
        session.removeAttribute("examDeadline");

        // 清除 ExamCache 中的试卷数据
        if (submittedExamKey != null && !submittedExamKey.isEmpty()) {
            ExamCache.remove(submittedExamKey);
        }

        // 清除断点续考进度
        if (currentUser != null) {
            String examKey = (String) session.getAttribute("examKey");
            if (examKey != null) {
                progressDAO.delete(currentUser.getId(), examKey);
            }
        }
        session.removeAttribute("examKey");

        // 清除 examKey cookie（交卷完成，不再需要会话超时后的试卷恢复）
        javax.servlet.http.Cookie clearCookie = new javax.servlet.http.Cookie("examKey", "");
        clearCookie.setMaxAge(0);
        clearCookie.setPath(req.getContextPath().isEmpty() ? "/" : req.getContextPath());
        resp.addCookie(clearCookie);

        req.getRequestDispatcher("/result.jsp").forward(req, resp);
    }

    /**
     * 根据题型获取题型名称（用于分类）
     */
    private String getTypeName(int type) {
        switch (type) {
            case 1: return "单选题";
            case 2: return "判断题";
            case 3: return "填空题";
            case 4: return "多选题";
            case 5: return "解答题";
            case 6: return "编程题";
            default: return "其他";
        }
    }
}
