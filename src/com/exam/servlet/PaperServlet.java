package com.exam.servlet;

import com.exam.dao.GeneratedPaperDAO;
import com.exam.model.GeneratedPaper;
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
 * 试卷列表 Servlet
 * GET → 分页展示用户已生成的试卷（支持来源筛选）
 */
@WebServlet("/papers")
public class PaperServlet extends HttpServlet {

    private final GeneratedPaperDAO paperDAO = new GeneratedPaperDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        try {
            HttpSession session = req.getSession();
            User currentUser = (User) session.getAttribute("user");
            if (currentUser == null) {
                resp.sendRedirect("user?action=login");
                return;
            }

            // 来源筛选参数（仅接受合法值）
            String sourceFilter = req.getParameter("source");
            if (sourceFilter != null
                    && !"ai_generated".equals(sourceFilter)
                    && !"extracted".equals(sourceFilter)) {
                sourceFilter = null;
            }

            // 分页参数
            int pageSize = 5;
            String pageStr = req.getParameter("page");
            int pageNum = 1;
            try {
                pageNum = Integer.parseInt(pageStr);
            } catch (Exception e) {
                pageNum = 1;
            }
            if (pageNum < 1) pageNum = 1;

            // 查询数据
            int total = paperDAO.countByUserId(currentUser.getId(), sourceFilter);
            int totalPages = (int) Math.ceil((double) total / pageSize);
            if (totalPages < 1) totalPages = 1;
            if (pageNum > totalPages) pageNum = totalPages;

            int offset = (pageNum - 1) * pageSize;
            List<GeneratedPaper> papers = paperDAO.findByUserIdPaginated(
                    currentUser.getId(), offset, pageSize, sourceFilter);

            // 设置 request 属性，JSP 通过 request.getAttribute 读取
            req.setAttribute("papers", papers);
            req.setAttribute("page", pageNum);
            req.setAttribute("totalPages", totalPages);
            req.setAttribute("total", total);
            req.setAttribute("sourceFilter", sourceFilter);

            // 构建分页 base URL
            String baseUrl = "papers?";
            if (sourceFilter != null && !sourceFilter.isEmpty()) {
                baseUrl += "source=" + sourceFilter + "&";
            }
            req.setAttribute("baseUrl", baseUrl);

            req.getRequestDispatcher("/paperList.jsp").forward(req, resp);
        } catch (Exception e) {
            e.printStackTrace();
            resp.setContentType("text/html;charset=UTF-8");
            resp.getWriter().write("<h2>500 错误</h2><pre>" + e.toString() + "</pre>");
        }
    }
}
