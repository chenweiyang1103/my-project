package com.exam.dao;

import com.exam.model.User;
import com.exam.util.DBUtil;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.*;

/**
 * 用户数据访问对象
 * 封装对 user 表的注册/登录/查询操作
 * 密码使用 SHA-256 + 随机盐值加密
 */
public class UserDAO {

    /** 盐值长度（字节） */
    private static final int SALT_LENGTH = 16;

    // ==================== 密码工具 ====================

    /**
     * 使用 SHA-256 + 随机盐值对密码进行哈希
     * 返回格式：hex(salt) + ":" + hex(hash)
     */
    public static String hashPassword(String plainPassword) {
        try {
            // 生成随机盐值
            SecureRandom sr = new SecureRandom();
            byte[] salt = new byte[SALT_LENGTH];
            sr.nextBytes(salt);

            // 计算 SHA-256(salt + password)
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt);
            byte[] hash = md.digest(plainPassword.getBytes("UTF-8"));

            return bytesToHex(salt) + ":" + bytesToHex(hash);
        } catch (NoSuchAlgorithmException | java.io.UnsupportedEncodingException e) {
            throw new RuntimeException("密码加密失败", e);
        }
    }

    /**
     * 验证明文密码是否匹配已存储的哈希
     * @param plainPassword  用户输入的明文密码
     * @param storedHash     数据库中存储的 "salt:hash" 字符串
     */
    public static boolean verifyPassword(String plainPassword, String storedHash) {
        try {
            String[] parts = storedHash.split(":");
            if (parts.length != 2) return false;

            byte[] salt = hexToBytes(parts[0]);
            byte[] expectedHash = hexToBytes(parts[1]);

            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt);
            byte[] actualHash = md.digest(plainPassword.getBytes("UTF-8"));

            return MessageDigest.isEqual(expectedHash, actualHash);
        } catch (NoSuchAlgorithmException | java.io.UnsupportedEncodingException e) {
            throw new RuntimeException("密码验证失败", e);
        }
    }

    // ==================== 数据库操作 ====================

    /**
     * 根据用户名查找用户
     */
    public User findByUsername(String username) {
        String sql = "SELECT * FROM user WHERE username = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, username);
            rs = ps.executeQuery();
            if (rs.next()) {
                return rowToUser(rs);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return null;
    }

    /**
     * 注册新用户
     * @param user  包含 username 和 password（明文）
     * @return 成功返回用户ID，失败返回 -1（用户名已存在）或 -2（数据库错误）
     */
    public int register(User user) {
        // 保护 admin 用户名不被注册
        if ("admin".equalsIgnoreCase(user.getUsername().trim())) {
            return -3; // 保留用户名
        }

        // 检查用户名是否已存在
        if (findByUsername(user.getUsername()) != null) {
            return -1;
        }

        // 先尝试包含 role 列的新格式
        String sql = "INSERT INTO user (username, password, role) VALUES (?, ?, ?)";
        boolean hasRoleCol = true;
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            try {
                ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                ps.setString(1, user.getUsername());
                ps.setString(2, hashPassword(user.getPassword()));
                ps.setString(3, User.ROLE_USER);
            } catch (SQLException e) {
                // 旧表无 role 列，回退
                DBUtil.close(null, ps);
                ps = null;
                hasRoleCol = false;
                sql = "INSERT INTO user (username, password) VALUES (?, ?)";
                ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                ps.setString(1, user.getUsername());
                ps.setString(2, hashPassword(user.getPassword()));
            }

            int rows = ps.executeUpdate();
            if (rows <= 0) {
                return -2; // 插入失败
            }

            // 尝试获取自增ID
            rs = ps.getGeneratedKeys();
            if (rs.next()) {
                return rs.getInt(1);
            }

            // 极端情况：getGeneratedKeys 拿不到 ID，但数据已成功写入
            // 通过用户名反查获取 ID
            DBUtil.close(null, ps, rs);
            ps = null;
            rs = null;

            User saved = findByUsername(user.getUsername());
            if (saved != null) {
                return saved.getId();
            }

            // 数据已写入但无法获取 ID，返回 1 表示成功
            return 1;
        } catch (SQLException e) {
            e.printStackTrace();
            return -2;
        } finally {
            DBUtil.close(conn, ps, rs);
        }
    }

    /**
     * 登录验证
     * @return 成功返回 User 对象，失败返回 null
     */
    public User login(String username, String plainPassword) {
        User user = findByUsername(username);
        if (user == null) return null;

        if (verifyPassword(plainPassword, user.getPassword())) {
            return user;
        }
        return null;
    }

    // ==================== 辅助方法 ====================

    private User rowToUser(ResultSet rs) throws SQLException {
        User user = new User();
        user.setId(rs.getInt("id"));
        user.setUsername(rs.getString("username"));
        user.setPassword(rs.getString("password"));
        // 兼容旧表无 role 列
        try {
            user.setRole(rs.getString("role"));
        } catch (SQLException e) {
            // "admin" 用户自动设为管理员
            user.setRole("admin".equals(user.getUsername())
                    ? User.ROLE_ADMIN : User.ROLE_USER);
        }
        user.setCreateTime(rs.getString("create_time"));
        return user;
    }

    // ==================== 字节/十六进制转换 ====================

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private static byte[] hexToBytes(String hex) {
        int len = hex.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                                + Character.digit(hex.charAt(i + 1), 16));
        }
        return data;
    }
}
