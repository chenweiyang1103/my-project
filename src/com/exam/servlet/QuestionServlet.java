package com.exam.servlet;

import com.exam.dao.QuestionDAO;
import com.exam.model.Question;
import com.exam.model.User;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.List;

/**
 * 题库管理 Servlet
 */
@WebServlet("/question")
public class QuestionServlet extends HttpServlet {

    private final QuestionDAO questionDAO = new QuestionDAO();
    private static final int PAGE_SIZE = 15;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (User) (session != null ? session.getAttribute("user") : null);
        if (currentUser == null || !currentUser.isAdmin()) {
            resp.sendRedirect(req.getContextPath() + "/");
            return;
        }

        String action = req.getParameter("action");

        if ("edit".equals(action)) {
            int id = Integer.parseInt(req.getParameter("id"));
            Question editQ = questionDAO.findById(id);
            req.setAttribute("editQuestion", editQ);
        }

        // 分页列出题目
        int page = pageParam(req);
        int total = questionDAO.countAll();
        int totalPages = (int) Math.ceil(total / (double) PAGE_SIZE);
        if (page < 1) page = 1;
        if (page > totalPages && totalPages > 0) page = totalPages;

        List<Question> list = questionDAO.findPage(page, PAGE_SIZE);
        req.setAttribute("questions", list);
        req.setAttribute("page", page);
        req.setAttribute("totalPages", totalPages);
        req.setAttribute("total", total);
        req.getRequestDispatcher("/questionManage.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (User) (session != null ? session.getAttribute("user") : null);
        if (currentUser == null || !currentUser.isAdmin()) {
            resp.sendRedirect(req.getContextPath() + "/");
            return;
        }

        req.setCharacterEncoding("UTF-8");
        String action = req.getParameter("action");

        // 删除题目（从 GET 改为 POST，CSRF 由 AuthFilter 统一校验）
        if ("delete".equals(action)) {
            int id = Integer.parseInt(req.getParameter("id"));
            questionDAO.delete(id);
            resp.sendRedirect("question?action=list&page=" + pageParam(req));
            return;
        }

        if ("update".equals(action)) {
            Question q = new Question();
            q.setId(Integer.parseInt(req.getParameter("id")));
            q.setType(Integer.parseInt(req.getParameter("type")));
            q.setTitle(req.getParameter("title"));
            int type = q.getType();
            boolean hasOptions = type == 1 || type == 4;
            q.setOptionA(hasOptions ? nullToEmpty(req.getParameter("optionA")) : "");
            q.setOptionB(hasOptions ? nullToEmpty(req.getParameter("optionB")) : "");
            q.setOptionC(hasOptions ? nullToEmpty(req.getParameter("optionC")) : "");
            q.setOptionD(hasOptions ? nullToEmpty(req.getParameter("optionD")) : "");
            q.setAnswer(getAnswer(req, type));
            q.setExplanation(nullToEmpty(req.getParameter("explanation")));
            q.setScore(Integer.parseInt(req.getParameter("score")));
            questionDAO.update(q);
        } else if (!"delete".equals(action)) {
            // 新增题目
            Question q = new Question();
            q.setType(Integer.parseInt(req.getParameter("type")));
            q.setTitle(req.getParameter("title"));
            int type = q.getType();
            boolean hasOptions = type == 1 || type == 4;
            q.setOptionA(hasOptions ? nullToEmpty(req.getParameter("optionA")) : "");
            q.setOptionB(hasOptions ? nullToEmpty(req.getParameter("optionB")) : "");
            q.setOptionC(hasOptions ? nullToEmpty(req.getParameter("optionC")) : "");
            q.setOptionD(hasOptions ? nullToEmpty(req.getParameter("optionD")) : "");
            q.setAnswer(getAnswer(req, type));
            q.setExplanation(nullToEmpty(req.getParameter("explanation")));
            q.setScore(Integer.parseInt(req.getParameter("score")));
            questionDAO.add(q);
        }

        resp.sendRedirect("question?action=list&page=" + pageParam(req));
    }

    private static int pageParam(HttpServletRequest req) {
        try { return Integer.parseInt(req.getParameter("page")); }
        catch (NumberFormatException e) { return 1; }
    }

    /** 多选题答案：收集多个 checkbox 值，排序拼接 */
    private static String getAnswer(HttpServletRequest req, int type) {
        if (type == 4) {
            String[] values = req.getParameterValues("answer");
            if (values == null || values.length == 0) return "";
            java.util.Arrays.sort(values);
            return String.join("", values);
        }
        return req.getParameter("answer") != null ? req.getParameter("answer") : "";
    }

    private static String nullToEmpty(String s) {
        return s != null ? s : "";
    }
}
