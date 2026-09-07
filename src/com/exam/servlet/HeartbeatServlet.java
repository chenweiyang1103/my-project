package com.exam.servlet;

import com.exam.util.CsrfUtil;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;

/**
 * 心跳端点：答题页长时间停留时定期轮询。
 * 作用：
 * 1. 刷新会话空闲计时器，防止 30 分钟会话超时；
 * 2. 会话已过期时，配合 AuthFilter 的"记住我"自动登录重建会话；
 * 3. 返回当前会话最新 CSRF token，前端据此自动替换表单里的旧 token，
 *    避免"生成题目后放很久再提交 → 403 CSRF 验证失败"。
 */
@WebServlet("/heartbeat")
public class HeartbeatServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        resp.setContentType("text/plain;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        HttpSession session = req.getSession(true);
        resp.getWriter().write(CsrfUtil.getToken(session));
    }
}
