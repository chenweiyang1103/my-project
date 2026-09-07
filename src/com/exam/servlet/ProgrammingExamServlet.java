package com.exam.servlet;

import com.exam.dao.QuestionDAO;
import com.exam.model.Question;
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
import java.util.List;
import java.util.UUID;

/**
 * 编程题独立入口 Servlet
 * GET  → 显示出题设置页（只出编程题）
 * POST → 调用 AI 生成编程题 → 跳转答题页
 */
@WebServlet("/program")
public class ProgrammingExamServlet extends HttpServlet {

    private final QuestionDAO questionDAO = new QuestionDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setAttribute("topics", AIService.getProgrammingTopicSuggestions());
        req.getRequestDispatcher("/programmingExam.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");

        String topic = req.getParameter("topic");
        int difficulty = parseInt(req.getParameter("difficulty"), 2);
        String language = req.getParameter("language");
        if (language == null || language.trim().isEmpty()) language = "java";
        int programNum = parseInt(req.getParameter("programNum"), 1);
        int functionNum = parseInt(req.getParameter("functionNum"), 0);
        programNum = Math.max(0, Math.min(5, programNum));
        functionNum = Math.max(0, Math.min(5, functionNum));
        if (programNum + functionNum < 1) {
            req.setAttribute("error", "编程题和函数题至少选择 1 道才能生成");
            req.setAttribute("topics", AIService.getProgrammingTopicSuggestions());
            req.getRequestDispatcher("/programmingExam.jsp").forward(req, resp);
            return;
        }

        if (topic == null || topic.trim().isEmpty()) {
            req.setAttribute("error", "请输入知识点/主题");
            req.setAttribute("topics", AIService.getProgrammingTopicSuggestions());
            req.getRequestDispatcher("/programmingExam.jsp").forward(req, resp);
            return;
        }

        AIService ai;
        try {
            ai = new AIService();
        } catch (IOException e) {
            req.setAttribute("error", "AI 服务初始化失败: " + e.getMessage());
            req.setAttribute("topics", AIService.getProgrammingTopicSuggestions());
            req.getRequestDispatcher("/programmingExam.jsp").forward(req, resp);
            return;
        }

        List<Question> examPaper = new ArrayList<>();
        try {
            // 编程题（完整程序）与函数题（补全函数体）分别生成
            if (programNum > 0) {
                examPaper.addAll(ai.generateProgramming(topic, difficulty, language, programNum, 0));
            }
            if (functionNum > 0) {
                examPaper.addAll(ai.generateProgramming(topic, difficulty, language, functionNum, 1));
            }
        } catch (Exception e) {
            req.setAttribute("error", "AI 出题失败: " + (e.getMessage() != null ? e.getMessage() : "未知错误"));
            req.setAttribute("topics", AIService.getProgrammingTopicSuggestions());
            req.getRequestDispatcher("/programmingExam.jsp").forward(req, resp);
            return;
        }

        // 入库
        for (Question q : examPaper) {
            int realId = questionDAO.add(q);
            if (realId > 0) q.setId(realId);
            else q.setId(-1);
        }

        // 存入 Session + 缓存 → 跳转答题
        HttpSession session = req.getSession();
        String examKey = UUID.randomUUID().toString().replace("-", "");
        int totalScore = examPaper.stream().mapToInt(Question::getScore).sum();
        ExamCache.put(examKey, examPaper, totalScore, topic);

        session.setAttribute("examPaper", examPaper);
        User currentUser = (User) session.getAttribute("user");
        session.setAttribute("studentName", currentUser != null ? currentUser.getUsername() : "匿名");
        session.setAttribute("examKey", examKey);
        session.setAttribute("totalScore", totalScore);
        session.setAttribute("examSource", "program");
        session.setAttribute("examTopic", topic);
        session.setAttribute("examReady", true);
        resp.sendRedirect("exam");
    }

    private static int parseInt(String s, int d) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return d; }
    }
}
