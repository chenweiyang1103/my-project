package com.exam.servlet;

import com.exam.service.AIService;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * AI 知识点分析 Servlet
 * POST /ai-topics  →  根据主专题返回子知识点列表（JSON）
 */
@WebServlet("/ai-topics")
public class AiTopicServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        String action = req.getParameter("action");

        // 仿卷分析：分析上传文件中的题型分布
        if ("analyze".equals(action)) {
            handleAnalyze(req, resp);
            return;
        }

        String topic = req.getParameter("topic");

        resp.setContentType("application/json;charset=UTF-8");
        if (topic == null || topic.trim().isEmpty()) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"topic required\"}");
            return;
        }

        try {
            AIService ai = new AIService();
            String[] subTopics = ai.suggestSubTopics(topic.trim());
            JSONArray arr = new JSONArray();
            for (String s : subTopics) arr.put(s);
            resp.getWriter().write("{\"ok\":true,\"topics\":" + arr.toString() + "}");
        } catch (Exception e) {
            e.printStackTrace();
            resp.getWriter().write("{\"ok\":false,\"error\":\"" + e.getMessage() + "\"}");
        }
    }

    /**
     * 仿卷分析：分析上传文件中的题型分布
     */
    private void handleAnalyze(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String text = req.getParameter("text");
        if (text == null || text.trim().isEmpty()) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"文本内容为空\"}");
            return;
        }
        try {
            AIService ai = new AIService();
            JSONObject distribution = ai.analyzeExamPaper(text.trim());
            resp.getWriter().write("{\"ok\":true," + distribution.toString() + "}");
        } catch (Exception e) {
            e.printStackTrace();
            resp.getWriter().write("{\"ok\":false,\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }
}
