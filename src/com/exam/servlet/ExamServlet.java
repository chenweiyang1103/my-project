package com.exam.servlet;

import com.exam.dao.QuestionDAO;
import com.exam.model.Question;
import com.exam.model.User;
import com.exam.util.ExamCache;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 随机出题 Servlet
 * GET  → 显示出题设置页 / 答题页
 * POST → 从题库随机抽取题目组成试卷
 */
@WebServlet("/exam")
public class ExamServlet extends HttpServlet {

    private final QuestionDAO questionDAO = new QuestionDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession();

        // 刚生成完试卷 → 展示答题页
        if (session.getAttribute("examReady") != null) {
            session.removeAttribute("examReady");
            prepareExamRequest(req, resp, session);
            req.getRequestDispatcher("/exam.jsp").forward(req, resp);
            return;
        }

        // examReady 可能已被 iframe/重定向消耗，但试卷仍在 session 中
        @SuppressWarnings("unchecked")
        java.util.List<Question> examPaper =
            (java.util.List<Question>) session.getAttribute("examPaper");
        if (examPaper != null && !examPaper.isEmpty()) {
            prepareExamRequest(req, resp, session);
            req.getRequestDispatcher("/exam.jsp").forward(req, resp);
            return;
        }

        // 会话已过期（如放了很久才回来）：凭 cookie 中的 examKey 从 ExamCache（2 小时有效）恢复同一张试卷
        String cookieExamKey = null;
        Cookie[] cookies = req.getCookies();
        if (cookies != null) {
            for (Cookie c : cookies) {
                if ("examKey".equals(c.getName())) { cookieExamKey = c.getValue(); break; }
            }
        }
        if (cookieExamKey != null) {
            ExamCache.CacheEntry cached = ExamCache.get(cookieExamKey);
            if (cached != null && cached.questions != null && !cached.questions.isEmpty()) {
                session = req.getSession(true);
                session.setAttribute("examPaper", cached.questions);
                session.setAttribute("examKey", cookieExamKey);
                session.setAttribute("totalScore", cached.totalScore);
                User u = (User) session.getAttribute("user");
                session.setAttribute("studentName", u != null ? u.getUsername() : "匿名");
                prepareExamRequest(req, resp, session);
                req.getRequestDispatcher("/exam.jsp").forward(req, resp);
                return;
            }
        }

        // 默认 → 跳转 AI 出题页（随机出题功能已废弃）
        resp.sendRedirect("aiexam");
    }

    /**
     * 从 session 提取试卷数据，设置到 request 属性供 JSP 视图使用。
     * 这是标准 MVC 模式：Servlet(Controller) → 设置数据 → JSP(View)
     */
    private void prepareExamRequest(HttpServletRequest req, HttpServletResponse resp, HttpSession session) {
        @SuppressWarnings("unchecked")
        List<Question> examPaper = (List<Question>) session.getAttribute("examPaper");
        String studentName = (String) session.getAttribute("studentName");
        String examKey = (String) session.getAttribute("examKey");
        String examSource = (String) session.getAttribute("examSource");
        Object deadlineObj = session.getAttribute("examDeadline");

        // 写 examKey cookie：会话超时后可凭它从 ExamCache 恢复同一张试卷（TTL 与缓存一致：2 小时）
        if (examKey != null && !examKey.isEmpty()) {
            Cookie ck = new Cookie("examKey", examKey);
            ck.setMaxAge(2 * 60 * 60);
            ck.setPath(req.getContextPath().isEmpty() ? "/" : req.getContextPath());
            resp.addCookie(ck);
        }

        // 设置 request 属性，JSP 通过 request.getAttribute 读取
        req.setAttribute("examPaper", examPaper);
        req.setAttribute("studentName", studentName);
        req.setAttribute("examKey", examKey);
        req.setAttribute("examSource", examSource);
        req.setAttribute("examDeadline", deadlineObj);

        // 构建 questions JSON 字符串（供下载 Word 试卷的表单使用）
        if (examPaper != null) {
            JSONArray jarr = new JSONArray();
            for (Question q : examPaper) {
                JSONObject jo = new JSONObject();
                jo.put("type", q.getType());
                jo.put("title", q.getTitle() != null ? q.getTitle() : "");
                jo.put("optionA", q.getOptionA() != null ? q.getOptionA() : "");
                jo.put("optionB", q.getOptionB() != null ? q.getOptionB() : "");
                jo.put("optionC", q.getOptionC() != null ? q.getOptionC() : "");
                jo.put("optionD", q.getOptionD() != null ? q.getOptionD() : "");
                jo.put("answer", q.getAnswer() != null ? q.getAnswer() : "");
                jo.put("explanation", q.getExplanation() != null ? q.getExplanation() : "");
                jo.put("score", q.getScore());
                jarr.put(jo);
            }
            req.setAttribute("questionsJsonStr", jarr.toString());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");

        int singleNum = parseInt(req.getParameter("singleNum"), 1);
        int judgeNum  = parseInt(req.getParameter("judgeNum"), 1);
        int fillNum   = parseInt(req.getParameter("fillNum"), 0);

        List<Question> examPaper = new ArrayList<>();
        examPaper.addAll(questionDAO.randomPick(1, singleNum));
        examPaper.addAll(questionDAO.randomPick(2, judgeNum));
        examPaper.addAll(questionDAO.randomPick(3, fillNum));

        // 存入 Session + 缓存
        HttpSession session = req.getSession();
        String examKey = UUID.randomUUID().toString().replace("-", "");
        int totalScore = examPaper.stream().mapToInt(Question::getScore).sum();

        ExamCache.put(examKey, examPaper, totalScore, null);

        session.setAttribute("examPaper", examPaper);
        User currentUser = (User) session.getAttribute("user");
        String studentName = currentUser != null ? currentUser.getUsername() : "匿名";
        session.setAttribute("studentName", studentName);
        session.setAttribute("examKey", examKey);
        session.setAttribute("totalScore", totalScore);
        session.setAttribute("examReady", true);
        resp.sendRedirect("exam");
    }

    private int parseInt(String s, int defaultVal) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return defaultVal; }
    }
}
