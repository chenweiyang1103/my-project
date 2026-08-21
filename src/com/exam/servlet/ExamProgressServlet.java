package com.exam.servlet;

import com.exam.dao.ExamProgressDAO;
import com.exam.model.ExamProgress;
import com.exam.model.User;
import org.json.JSONObject;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.io.PrintWriter;

/**
 * 考试进度 Servlet — 断点续考 AJAX 接口
 *
 * GET  ?action=load  → 加载已保存的答题进度
 * POST ?action=save  → 保存当前答题进度（JSON body）
 * POST ?action=clear → 清除进度
 */
@WebServlet("/exam-progress")
public class ExamProgressServlet extends HttpServlet {

    private final ExamProgressDAO progressDAO = new ExamProgressDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String action = req.getParameter("action");
        if (!"load".equals(action)) {
            resp.sendError(400);
            return;
        }

        HttpSession session = req.getSession();
        User user = (User) session.getAttribute("user");
        String examKey = (String) session.getAttribute("examKey");

        if (user == null || examKey == null) {
            resp.setContentType("application/json;charset=UTF-8");
            resp.getWriter().write("{\"ok\":false,\"error\":\"no exam\"}");
            return;
        }

        ExamProgress progress = progressDAO.load(user.getId(), examKey);

        // 如果按当前 examKey 查不到，尝试查找用户最近一次进度（断点续考核心逻辑）
        // 但仅当 GET 请求的 forceResume 参数为 "1" 时才启用此 fallback
        if (progress == null && "1".equals(req.getParameter("forceResume"))) {
            progress = progressDAO.findLatestByUser(user.getId());
        }

        resp.setContentType("application/json;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        if (progress != null) {
            JSONObject result = new JSONObject();
            result.put("ok", true);
            result.put("answers", new JSONObject(
                    progress.getAnswersJson() != null ? progress.getAnswersJson() : "{}"));
            result.put("deadline", progress.getDeadline());
            result.put("examKey", progress.getExamKey());
            out.write(result.toString());
        } else {
            out.write("{\"ok\":true,\"answers\":{},\"deadline\":0}");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        String action = req.getParameter("action");

        HttpSession session = req.getSession();
        User user = (User) session.getAttribute("user");
        String examKey = (String) session.getAttribute("examKey");

        resp.setContentType("application/json;charset=UTF-8");
        PrintWriter out = resp.getWriter();

        if (user == null || examKey == null) {
            out.write("{\"ok\":false,\"error\":\"no exam\"}");
            return;
        }

        if ("save".equals(action)) {
            try {
                // 用 getInputStream 读取请求体（避免 getParameter 提前消费了 body）
                java.io.InputStream is = req.getInputStream();
                byte[] buf = new byte[4096];
                int total = 0, n;
                java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                while ((n = is.read(buf)) != -1) {
                    bos.write(buf, 0, n);
                    total += n;
                    if (total > 65536) break; // 64KB 上限
                }
                String bodyStr = bos.toString("UTF-8");
                System.out.println("[ExamProgress] save body(" + total + "b): " +
                    bodyStr.substring(0, Math.min(200, bodyStr.length())));
                JSONObject body = new JSONObject(bodyStr);
                String answersJson = body.optJSONObject("answers") != null
                        ? body.getJSONObject("answers").toString() : "{}";
                long deadline = body.optLong("deadline", 0);
                boolean ok = progressDAO.save(user.getId(), examKey, answersJson, deadline);
                System.out.println("[ExamProgress] saved ok=" + ok + " examKey=" + examKey);
                out.write("{\"ok\":" + ok + "}");
            } catch (Exception e) {
                System.err.println("[ExamProgress] save error: " + e.getMessage());
                out.write("{\"ok\":false,\"error\":\"invalid json\"}");
            }

        } else if ("clear".equals(action)) {
            progressDAO.delete(user.getId(), examKey);
            out.write("{\"ok\":true}");

        } else {
            resp.sendError(400);
        }
    }
}
