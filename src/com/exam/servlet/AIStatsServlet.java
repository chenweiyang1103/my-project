package com.exam.servlet;

import com.exam.dao.AICallLogDAO;
import com.exam.model.User;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * AI 调用统计页 — 论文实验数据来源
 */
@WebServlet("/ai-stats")
public class AIStatsServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");

        if (currentUser == null) {
            resp.sendRedirect(req.getContextPath() + "/user?action=login");
            return;
        }

        // 总体统计
        Map<String, Object> overall = AICallLogDAO.getStats();
        req.setAttribute("overall", overall);

        // 按类型统计
        Map<String, Map<String, Object>> byType = AICallLogDAO.getStatsByType();
        req.setAttribute("byType", byType);

        // 最近调用明细（诊断耗时/失败用）
        List<Map<String, Object>> recent = AICallLogDAO.getRecentCalls(20);
        req.setAttribute("recentCalls", recent);

        req.getRequestDispatcher("/stats.jsp").forward(req, resp);
    }
}
