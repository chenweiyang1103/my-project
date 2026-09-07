package com.exam.filter;

import com.exam.dao.UserDAO;
import com.exam.model.User;
import com.exam.util.CsrfUtil;
import com.exam.util.RememberMeUtil;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;

/**
 * 登录认证过滤器
 * 拦截所有请求，检查用户是否已登录。
 * 未登录用户访问受保护页面时，自动重定向到登录页。
 * 已登录用户也不允许直接访问 .jsp，必须通过 Servlet 接口。
 *
 * 公开路径（无需登录）：首页、登录、注册、静态资源
 * 受保护路径（需要登录）：出题、答题、题库管理、成绩查询等所有功能页面
 */
@WebFilter("/*")
public class AuthFilter implements Filter {

    private final UserDAO userDAO = new UserDAO();

    /**
     * 判断路径是否为公开路径（无需登录即可访问）
     */
    private boolean isPublicPath(String path) {
        // 根路径
        if ("/".equals(path)) {
            return true;
        }
        // 首页（welcome-file，由 Tomcat 从 / 内部转发）
        if ("/index.jsp".equals(path)) {
            return true;
        }
        // 用户登录/注册/登出处理（由 UserServlet 统一管理，不再直接暴露 JSP）
        if (path.startsWith("/user")) {
            return true;
        }
        // 心跳端点：答题页保活会话，公开访问但过滤器仍会尝试"记住我"自动登录
        if ("/heartbeat".equals(path)) {
            return true;
        }
        // 仪表盘和目标是受保护页面，不放行（需要登录）
        // 静态资源（CSS、JS、图片等）
        if (path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/img/")) {
            return true;
        }
        // WEB-INF 内部资源
        if (path.startsWith("/WEB-INF/")) {
            return true;
        }
        // 错误页面
        if (path.startsWith("/error/")) {
            return true;
        }
        return false;
    }

    /**
     * 所有 JSP 页面必须通过 Servlet 访问，禁止直接 URL 输入 .jsp。
     * 内部 forward（Servlet → JSP）不受影响，因为 @WebFilter 默认只拦截 REQUEST。
     *
     * @return 如果应该拦截则返回重定向 URL，否则返回 null
     */
    private String blockDirectJsp(String path) {
        // index.jsp 是 welcome-file，允许直接访问
        if ("/index.jsp".equals(path)) {
            return null;
        }
        if (!path.endsWith(".jsp")) {
            return null;
        }

        // 映射 JSP → Servlet URL
        if ("/paperList.jsp".equals(path)) return "papers";
        if ("/exam.jsp".equals(path)) return "exam";
        if ("/aiExamSetup.jsp".equals(path)) return "aiexam";
        if ("/selectTopics.jsp".equals(path)) return "select-topics";
        if ("/materialUpload.jsp".equals(path)) return "material";
        if ("/login.jsp".equals(path)) return "user?action=login";
        if ("/register.jsp".equals(path)) return "user?action=register";
        if ("/result.jsp".equals(path)) return "exam";
        if ("/examDetail.jsp".equals(path)) return "score";
        if ("/scoreList.jsp".equals(path)) return "score";
        if ("/questionManage.jsp".equals(path)) return "question?action=list";
        if ("/wrongList.jsp".equals(path)) return "wrong";
        if ("/examSetup.jsp".equals(path)) return "aiexam";
        if ("/dashboard.jsp".equals(path)) return "dashboard";
        if ("/goals.jsp".equals(path)) return "goals";
        if ("/dailyChallenge.jsp".equals(path)) return "dashboard";
        if ("/stats.jsp".equals(path)) return "ai-stats";
        if ("/loading.jsp".equals(path)) return null; // 允许直接访问（过渡加载页）
        if ("/studyPlan.jsp".equals(path)) return "study-plan";
        if ("/calendar.jsp".equals(path)) return "calendar";
        if ("/programmingExam.jsp".equals(path)) return "program";

        // 未知 JSP → 跳回首页
        return "";
    }

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        // 必须在任何 getParameter() 调用之前设置编码，
        // 否则 Tomcat 会用默认 ISO-8859-1 解析 POST 参数，导致中文乱码
        try {
            req.setCharacterEncoding("UTF-8");
        } catch (Exception ignored) {}

        // 获取请求路径（不含上下文路径）
        String path = req.getRequestURI();
        String contextPath = req.getContextPath();
        if (contextPath != null && !contextPath.isEmpty()) {
            path = path.substring(contextPath.length());
        }

        // 公开路径也要尝试"记住我"自动登录（服务重启后 Session 丢失，用户访问首页时应恢复登录态）
        if (isPublicPath(path)) {
            HttpSession pubSession = req.getSession(false);
            User pubUser = (pubSession != null) ? (User) pubSession.getAttribute("user") : null;
            if (pubUser == null) {
                User autoUser = autoLoginFromRememberMe(req);
                if (autoUser != null) {
                    pubSession = req.getSession(true);
                    pubSession.setAttribute("user", autoUser);
                }
            }
            chain.doFilter(request, response);
            return;
        }

        // 受保护路径：检查登录状态
        HttpSession session = req.getSession(false);
        User user = (session != null) ? (User) session.getAttribute("user") : null;

        // 未登录但带有"记住我"令牌 → 自动登录（服务重启后 Session 丢失时据此恢复）
        if (user == null) {
            User autoUser = autoLoginFromRememberMe(req);
            if (autoUser != null) {
                session = req.getSession(true);
                session.setAttribute("user", autoUser);
                user = autoUser;
            }
        }

        if (user != null) {
            // 禁止直接访问 JSP（必须通过 Servlet 接口）
            String jspRedirect = blockDirectJsp(path);
            if (jspRedirect != null) {
                resp.sendRedirect(jspRedirect.isEmpty() ? contextPath + "/" : jspRedirect);
                return;
            }

            // 已登录：POST/PUT/DELETE 等写操作需要验证 CSRF Token
            String method = req.getMethod().toUpperCase();
            if ("POST".equals(method) || "PUT".equals(method) || "DELETE".equals(method)) {
                // 登录/注册处理本身不需要 CSRF Token
                if (!path.startsWith("/user") && !CsrfUtil.isValid(req)) {
                    resp.sendError(HttpServletResponse.SC_FORBIDDEN,
                            "CSRF 验证失败，请刷新页面后重试");
                    return;
                }
            }
            chain.doFilter(request, response);
        } else {
            // AJAX 请求：返回 401 让前端自行处理
            if ("XMLHttpRequest".equals(req.getHeader("X-Requested-With"))) {
                resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                resp.setContentType("application/json;charset=UTF-8");
                resp.getWriter().write("{\"error\":\"unauthorized\",\"redirect\":\"" + req.getContextPath() + "/user?action=login\"}");
                return;
            }
            // 未登录，重定向到登录页，并带上原始请求路径
            String redirectPath = path;
            String queryString = req.getQueryString();
            if (queryString != null && !queryString.isEmpty()) {
                redirectPath = path + "?" + queryString;
            }

            // 检测是否为 Session 过期（有 JSESSIONID Cookie 但无有效 Session/User）
            boolean sessionExpired = hasSessionCookie(req) && (session == null
                    || session.getAttribute("user") == null);

            String loginUrl = req.getContextPath() + "/user?action=login&redirect="
                    + java.net.URLEncoder.encode(redirectPath, "UTF-8");
            if (sessionExpired) {
                loginUrl += "&expired=1";
            }
            resp.sendRedirect(loginUrl);
        }
    }

    /**
     * 检测请求中是否带有 JSESSIONID Cookie（说明之前有过 Session）
     */
    private boolean hasSessionCookie(HttpServletRequest req) {
        Cookie[] cookies = req.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if ("JSESSIONID".equals(cookie.getName())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 尝试通过"记住我"令牌自动登录。
     * 令牌校验失败（伪造/过期/密码已改）时静默返回 null，走正常登录流程。
     */
    private User autoLoginFromRememberMe(HttpServletRequest req) {
        Cookie[] cookies = req.getCookies();
        if (cookies == null) return null;

        String token = null;
        for (Cookie cookie : cookies) {
            if (RememberMeUtil.COOKIE_NAME.equals(cookie.getName())) {
                token = cookie.getValue();
                break;
            }
        }
        if (token == null) return null;

        String username = RememberMeUtil.extractUsername(token);
        if (username == null) return null;

        User user = userDAO.findByUsername(username);
        if (user == null) return null;

        if (!RememberMeUtil.isValid(token, user.getUsername(), user.getPassword())) {
            return null;
        }
        return user;
    }

    @Override
    public void destroy() {
    }
}
