package com.exam.servlet;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 选择知识点页面 Servlet
 * GET → 校验 topic 参数 → forward 到 selectTopics.jsp
 */
@WebServlet("/select-topics")
public class SelectTopicsServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String topic = req.getParameter("topic");
        if (topic == null || topic.trim().isEmpty()) {
            resp.sendRedirect(".");
            return;
        }

        req.setAttribute("topic", topic.trim());
        req.getRequestDispatcher("/selectTopics.jsp").forward(req, resp);
    }
}
