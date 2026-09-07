package com.exam.servlet;

import com.exam.dao.QuestionDAO;
import com.exam.model.Question;
import com.exam.util.DBUtil;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/**
 * 阅读理解题目Servlet
 * 专门处理5道题为一组的阅读理解题目
 */
@WebServlet("/reading")
public class ReadingServlet extends HttpServlet {

    /**
     * 处理GET请求 - 获取阅读理解题目
     */
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        String action = request.getParameter("action");
        QuestionDAO questionDAO = new QuestionDAO();

        if ("getReadingPassages".equals(action)) {
            // 获取指定数量的阅读理解（每篇5题）
            String countStr = request.getParameter("count");
            int count = countStr != null ? Integer.parseInt(countStr) : 1;

            // 获取完整的阅读理解（每篇5题）
            List<Question> readingQuestions = questionDAO.randomPickReadingComprehension(count);

            request.setAttribute("readingQuestions", readingQuestions);
            request.setAttribute("questionType", "reading"); // 标识为阅读理解
            request.setAttribute("totalScore", count * 25); // 每篇25分

            request.getRequestDispatcher("/readingExam.jsp").forward(request, response);

        } else {
            // 默认获取一篇阅读理解
            List<Question> readingQuestions = questionDAO.randomPickReadingComprehension(1);
            request.setAttribute("readingQuestions", readingQuestions);
            request.setAttribute("questionType", "reading");
            request.setAttribute("totalScore", 25);

            request.getRequestDispatcher("/readingExam.jsp").forward(request, response);
        }
    }

    /**
     * 处理POST请求 - 提交阅读理解答案
     */
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");

        // 获取提交的答案
        String action = request.getParameter("action");

        if ("submitReading".equals(action)) {
            // 这里可以处理答案提交逻辑
            // 由于是5道题一组，需要验证是否所有题都答了

            String[] answers = request.getParameterValues("answer");
            String[] questionIds = request.getParameterValues("questionId");

            if (answers == null || answers.length != 5) {
                // 需要答满5题
                request.setAttribute("errorMessage", "请完成所有5道题目！");
                doGet(request, response);
                return;
            }

            // TODO: 批改逻辑
            // 1. 每道题单独批改
            // 2. 计算总分
            // 3. 保存到答题记录

            request.setAttribute("submitSuccess", true);
            request.getRequestDispatcher("/readingResult.jsp").forward(request, response);
        } else {
            response.sendRedirect(request.getContextPath() + "/reading");
        }
    }
}