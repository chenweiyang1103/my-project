package com.exam.servlet;

import com.exam.model.User;
import com.exam.service.AIService;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 深度出题基准测试 — 在保证质量的前提下找最快出题配置。
 * 每次运行一组预设：出题 → 结构校验 → 严格质检，记录耗时与保留率；结果仅存内存，不入题库。
 */
@WebServlet("/ai-benchmark")
public class BenchmarkServlet extends HttpServlet {

    /** 基准结果（内存保存最近 30 条，重启清空） */
    private static final List<AIService.BenchResult> RESULTS = new CopyOnWriteArrayList<>();
    private static final Object RUN_LOCK = new Object();
    private static volatile boolean running = false;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");
        if (currentUser == null) {
            resp.sendRedirect(req.getContextPath() + "/user?action=login");
            return;
        }
        req.setAttribute("results", RESULTS);
        req.setAttribute("running", running);
        req.getRequestDispatcher("/benchmark.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");
        if (currentUser == null) {
            resp.sendRedirect(req.getContextPath() + "/user?action=login");
            return;
        }

        if ("clear".equals(req.getParameter("action"))) {
            RESULTS.clear();
            resp.sendRedirect(req.getContextPath() + "/ai-benchmark");
            return;
        }

        if (running) {
            session.setAttribute("benchMsg", "已有测试在运行中，请等待其完成后再试");
            resp.sendRedirect(req.getContextPath() + "/ai-benchmark");
            return;
        }

        String topic = req.getParameter("topic");
        if (topic == null || topic.trim().isEmpty()) topic = "高等数学-中值定理";
        int difficulty = 2;
        try { difficulty = Integer.parseInt(req.getParameter("difficulty")); } catch (Exception ignored) {}
        int type = 1;
        try { type = Integer.parseInt(req.getParameter("type")); } catch (Exception ignored) {}
        int count = 2;
        try { count = Integer.parseInt(req.getParameter("count")); } catch (Exception ignored) {}
        if (count < 1) count = 1;
        if (count > 5) count = 5;
        String preset = req.getParameter("preset");
        if (preset == null || preset.trim().isEmpty()) preset = "A";

        synchronized (RUN_LOCK) {
            try {
                running = true;
                AIService aiService = new AIService();
                AIService.BenchResult r = aiService.benchmarkOnce(topic.trim(), difficulty, type, count, preset);
                RESULTS.add(0, r);
                while (RESULTS.size() > 30) RESULTS.remove(RESULTS.size() - 1);
            } catch (Exception e) {
                AIService.BenchResult r = new AIService.BenchResult();
                r.preset = preset;
                r.topic = topic;
                r.requested = count;
                r.time = new java.text.SimpleDateFormat("HH:mm:ss").format(new java.util.Date());
                r.error = "初始化失败: " + e.getMessage();
                RESULTS.add(0, r);
            } finally {
                running = false;
            }
        }
        resp.sendRedirect(req.getContextPath() + "/ai-benchmark");
    }
}
