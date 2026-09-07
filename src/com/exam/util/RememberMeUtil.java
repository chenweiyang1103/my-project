package com.exam.util;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * "记住我" 登录令牌工具。
 *
 * 生成一个自包含的签名令牌存进浏览器 Cookie（长期有效，服务重启后依然可用），
 * 下次访问时无需重新输入密码即可自动登录。
 *
 * 令牌格式：base64url(username) : 过期时间戳(毫秒) : HMAC-SHA256 签名
 * 签名数据 = username + ":" + passwordHash + ":" + 过期时间戳，
 * 因为签名里包含了用户当前的密码哈希，所以用户修改密码后旧令牌会自动失效。
 */
public final class RememberMeUtil {

    /** 服务端签名密钥（固定常量，重启不变） */
    private static final String SECRET = "kaoyan-exam-remember-me-secret-v1";

    /** Cookie 名称 */
    public static final String COOKIE_NAME = "rememberme";

    /** 有效期：30 天 */
    public static final long MAX_AGE_SECONDS = 30L * 24 * 60 * 60;

    private RememberMeUtil() {}

    /** 生成令牌 */
    public static String generate(String username, String passwordHash, long expiryMillis) {
        return encodeUsername(username) + ":" + expiryMillis + ":" + sign(username, passwordHash, expiryMillis);
    }

    /** 从令牌中解出用户名；令牌格式非法返回 null */
    public static String extractUsername(String token) {
        if (token == null) return null;
        int first = token.indexOf(':');
        if (first <= 0) return null;
        String encoded = token.substring(0, first);
        try {
            return new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 校验令牌：未过期且签名匹配 */
    public static boolean isValid(String token, String username, String passwordHash) {
        if (token == null || username == null || passwordHash == null) return false;
        int first = token.indexOf(':');
        int second = token.indexOf(':', first + 1);
        if (first <= 0 || second < 0) return false;

        long expiry;
        try {
            expiry = Long.parseLong(token.substring(first + 1, second));
        } catch (NumberFormatException e) {
            return false;
        }
        if (expiry < System.currentTimeMillis()) return false;

        String expected = sign(username, passwordHash, expiry);
        String provided = token.substring(second + 1);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }

    private static String encodeUsername(String username) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(username.getBytes(StandardCharsets.UTF_8));
    }

    private static String sign(String username, String passwordHash, long expiryMillis) {
        try {
            String data = username + ":" + passwordHash + ":" + expiryMillis;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return bytesToHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException("令牌签名失败", e);
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
