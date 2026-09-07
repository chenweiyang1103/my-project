package com.exam.servlet;

import com.exam.dao.UserDAO;
import com.exam.model.User;
import com.exam.util.RememberMeUtil;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 用户 Servlet
 * 处理登录、注册、登出请求
 *
 * URL 映射：
 *   /user?action=login     → 登录
 *   /user?action=register  → 注册
 *   /user?action=logout    → 登出
 */
@WebServlet("/user")
public class UserServlet extends HttpServlet {

    private final UserDAO userDAO = new UserDAO();

    // ========== 登录失败次数限制 ==========
    private static final int MAX_ATTEMPTS = 5;           // 最大失败次数
    private static final long LOCK_DURATION_MS = 15 * 60 * 1000; // 锁定 15 分钟
    private static final long CLEANUP_THRESHOLD_MS = 60 * 60 * 1000; // 超过 1 小时的记录清理

    /** 记录每个用户名的登录失败信息 */
    private static final Map<String, LoginAttempt> attemptMap = new ConcurrentHashMap<>();

    private static class LoginAttempt {
        int count;
        long lastAttemptTime;
        long lockUntil; // 0 表示未锁定

        LoginAttempt() {
            this.count = 1;
            this.lastAttemptTime = System.currentTimeMillis();
            this.lockUntil = 0;
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String action = req.getParameter("action");

        if ("logout".equals(action)) {
            // 登出：清空 session、清除"记住我"令牌，并返回首页
            HttpSession session = req.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            Cookie rememberCookie = new Cookie(RememberMeUtil.COOKIE_NAME, "");
            rememberCookie.setMaxAge(0);
            rememberCookie.setPath(cookiePath(req));
            rememberCookie.setHttpOnly(true);
            resp.addCookie(rememberCookie);
            resp.sendRedirect(req.getContextPath() + "/");
        } else if ("login".equals(action)) {
            // 展示登录页
            req.getRequestDispatcher("/login.jsp").forward(req, resp);
        } else if ("register".equals(action)) {
            // 展示注册页
            req.getRequestDispatcher("/register.jsp").forward(req, resp);
        } else {
            // 其他 GET 请求重定向到首页
            resp.sendRedirect(req.getContextPath() + "/");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        String action = req.getParameter("action");

        if ("login".equals(action)) {
            handleLogin(req, resp);
        } else if ("register".equals(action)) {
            handleRegister(req, resp);
        } else {
            resp.sendRedirect(req.getContextPath() + "/");
        }
    }

    /**
     * 处理登录
     */
    private void handleLogin(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        // 惰性清理过期记录（超过 1 小时未活动的条目）
        long now = System.currentTimeMillis();
        attemptMap.entrySet().removeIf(e ->
            (e.getValue().lockUntil > 0 && now > e.getValue().lockUntil + CLEANUP_THRESHOLD_MS) ||
            (e.getValue().lockUntil <= 0 && now - e.getValue().lastAttemptTime > CLEANUP_THRESHOLD_MS)
        );

        String username = trim(req.getParameter("username"));
        String password = trim(req.getParameter("password"));

        // 参数校验
        if (username.isEmpty() || password.isEmpty()) {
            req.setAttribute("error", "用户名和密码不能为空");
            req.getRequestDispatcher("/login.jsp").forward(req, resp);
            return;
        }

        // 检查是否被锁定
        LoginAttempt attempt = attemptMap.get(username);
        if (attempt != null && attempt.lockUntil > 0) {
            if (System.currentTimeMillis() < attempt.lockUntil) {
                long remainMin = (attempt.lockUntil - System.currentTimeMillis()) / 60000 + 1;
                req.setAttribute("error", "登录失败次数过多，请 " + remainMin + " 分钟后再试");
                req.setAttribute("username", username);
                req.getRequestDispatcher("/login.jsp").forward(req, resp);
                return;
            } else {
                // 锁定期已过，清除记录
                attemptMap.remove(username);
            }
        }

        // 登录验证
        User user = userDAO.login(username, password);
        if (user != null) {
            // 登录成功：清除失败记录
            attemptMap.remove(username);

            // 保存用户信息到 Session
            HttpSession session = req.getSession();
            session.setAttribute("user", user);

            // "记住我"：勾选后写入长期 Cookie，服务重启后仍可自动登录
            if ("on".equals(req.getParameter("remember"))) {
                long expiry = System.currentTimeMillis() + RememberMeUtil.MAX_AGE_SECONDS * 1000;
                String token = RememberMeUtil.generate(user.getUsername(), user.getPassword(), expiry);
                Cookie cookie = new Cookie(RememberMeUtil.COOKIE_NAME, token);
                cookie.setMaxAge((int) RememberMeUtil.MAX_AGE_SECONDS);
                cookie.setPath(cookiePath(req));
                cookie.setHttpOnly(true);
                resp.addCookie(cookie);
            }

            // 如果带有 redirect 参数，登录后跳回原始请求页面
            String redirect = req.getParameter("redirect");
            if (redirect != null && !redirect.isEmpty()) {
                // 安全检查：只允许相对路径，防止开放重定向攻击
                if (redirect.startsWith("/") && !redirect.startsWith("//")) {
                    resp.sendRedirect(req.getContextPath() + redirect);
                    return;
                }
            }
            resp.sendRedirect(req.getContextPath() + "/");
        } else {
            // 登录失败：记录次数
            LoginAttempt la = attemptMap.get(username);
            if (la == null) {
                la = new LoginAttempt();
                attemptMap.put(username, la);
            } else {
                la.count++;
                la.lastAttemptTime = System.currentTimeMillis();
            }

            if (la.count >= MAX_ATTEMPTS) {
                la.lockUntil = System.currentTimeMillis() + LOCK_DURATION_MS;
                req.setAttribute("error", "登录失败次数过多，账号已锁定 15 分钟");
            } else {
                int remaining = MAX_ATTEMPTS - la.count;
                req.setAttribute("error", "用户名或密码错误，还剩 " + remaining + " 次尝试机会");
            }
            req.setAttribute("username", username); // 回填用户名
            req.getRequestDispatcher("/login.jsp").forward(req, resp);
        }
    }

    /**
     * 处理注册
     */
    private void handleRegister(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String username = trim(req.getParameter("username"));
        String password = trim(req.getParameter("password"));
        String confirmPassword = trim(req.getParameter("confirmPassword"));

        // 参数校验
        if (username.isEmpty() || password.isEmpty()) {
            req.setAttribute("error", "用户名和密码不能为空");
            req.setAttribute("username", username);
            req.getRequestDispatcher("/register.jsp").forward(req, resp);
            return;
        }

        if (username.length() < 2 || username.length() > 20) {
            req.setAttribute("error", "用户名长度应为 2-20 个字符");
            req.setAttribute("username", username);
            req.getRequestDispatcher("/register.jsp").forward(req, resp);
            return;
        }

        if (password.length() < 6) {
            req.setAttribute("error", "密码长度不能少于 6 位");
            req.setAttribute("username", username);
            req.getRequestDispatcher("/register.jsp").forward(req, resp);
            return;
        }

        if (!password.equals(confirmPassword)) {
            req.setAttribute("error", "两次输入的密码不一致");
            req.setAttribute("username", username);
            req.getRequestDispatcher("/register.jsp").forward(req, resp);
            return;
        }

        // 执行注册
        User newUser = new User();
        newUser.setUsername(username);
        newUser.setPassword(password);

        int userId = userDAO.register(newUser);
        if (userId > 0) {
            // 注册成功：自动登录
            User registeredUser = userDAO.findByUsername(username);
            HttpSession session = req.getSession();
            session.setAttribute("user", registeredUser);

            // 如果带有 redirect 参数，注册后跳回原始请求页面
            String redirect = req.getParameter("redirect");
            if (redirect != null && !redirect.isEmpty()) {
                if (redirect.startsWith("/") && !redirect.startsWith("//")) {
                    resp.sendRedirect(req.getContextPath() + redirect);
                    return;
                }
            }
            resp.sendRedirect(req.getContextPath() + "/");
        } else if (userId == -3) {
            // 保留用户名（如 admin）
            req.setAttribute("error", "该用户名为系统保留，无法注册");
            req.setAttribute("username", username);
            req.getRequestDispatcher("/register.jsp").forward(req, resp);
        } else if (userId == -1) {
            // 用户名已存在
            req.setAttribute("error", "该用户名已被注册，请换一个试试");
            req.setAttribute("username", username);
            req.getRequestDispatcher("/register.jsp").forward(req, resp);
        } else {
            // 数据库错误 (userId == -2)
            req.setAttribute("error", "服务器内部错误，注册失败，请稍后重试");
            req.setAttribute("username", username);
            req.getRequestDispatcher("/register.jsp").forward(req, resp);
        }
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }

    /** Cookie 生效路径：应用上下文路径，根部署时为 "/" */
    private String cookiePath(HttpServletRequest req) {
        String ctx = req.getContextPath();
        return (ctx == null || ctx.isEmpty()) ? "/" : ctx;
    }
}
