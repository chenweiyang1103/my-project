package com.exam.util;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * CSRF 防护工具
 * 基于 Session 的同步令牌模式（Synchronizer Token Pattern）
 */
public class CsrfUtil {

    private static final String CSRF_TOKEN_ATTR = "_csrf_token";
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * 获取当前 Session 的 CSRF Token，如不存在则自动生成
     */
    public static String getToken(HttpSession session) {
        if (session == null) return "";
        String token = (String) session.getAttribute(CSRF_TOKEN_ATTR);
        if (token == null) {
            token = generateToken();
            session.setAttribute(CSRF_TOKEN_ATTR, token);
        }
        return token;
    }

    /**
     * 验证请求中的 CSRF Token 是否与 Session 中的一致
     */
    public static boolean isValid(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) return false;

        String sessionToken = (String) session.getAttribute(CSRF_TOKEN_ATTR);
        if (sessionToken == null) return false;

        String requestToken = request.getParameter("_csrf");
        return sessionToken.equals(requestToken);
    }

    /**
     * 生成随机 Token
     */
    private static String generateToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
