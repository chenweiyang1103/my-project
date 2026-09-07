package com.exam.dao;

import com.exam.model.CalendarEvent;
import com.exam.util.DBUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 考研日历事件数据访问对象
 *
 * H2（MySQL 兼容模式）与 MySQL 通用：不做 ON DUPLICATE KEY UPDATE，
 * 统一采用「先查后写」的写法（与 WrongQuestionDAO 一致）。
 */
public class CalendarEventDAO {

    /** 兜底建表（正常由 DBUtil.ensureSchema 在启动时创建） */
    public void ensureTable() {
        String sql = "CREATE TABLE IF NOT EXISTS calendar_event ("
                + "id INT AUTO_INCREMENT PRIMARY KEY,"
                + "user_id INT NOT NULL,"
                + "event_key VARCHAR(64) NOT NULL,"
                + "title VARCHAR(200) DEFAULT '',"
                + "event_date DATE DEFAULT NULL,"
                + "event_month VARCHAR(7) DEFAULT '',"
                + "category VARCHAR(20) DEFAULT 'official',"
                + "is_custom TINYINT DEFAULT 0,"
                + "note VARCHAR(500) DEFAULT '',"
                + "checked TINYINT DEFAULT 0,"
                + "create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "UNIQUE (user_id, event_key))";
        Connection conn = null;
        Statement stmt = null;
        try {
            conn = DBUtil.getConnection();
            stmt = conn.createStatement();
            stmt.execute(sql);
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, stmt);
        }
    }

    /** 查询某用户所有已勾选的官方节点 key */
    public Map<String, CalendarEvent> findChecked(int userId) {
        Map<String, CalendarEvent> map = new HashMap<>();
        String sql = "SELECT * FROM calendar_event WHERE user_id = ? AND is_custom = 0";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            while (rs.next()) map.put(rowToEvent(rs).getEventKey(), rowToEvent(rs));
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return map;
    }

    /** 查询某用户的自定义节点，按日期升序 */
    public List<CalendarEvent> findCustom(int userId) {
        List<CalendarEvent> list = new ArrayList<>();
        String sql = "SELECT * FROM calendar_event WHERE user_id = ? AND is_custom = 1 "
                + "ORDER BY event_date IS NULL, event_date, event_month, id";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            rs = ps.executeQuery();
            while (rs.next()) list.add(rowToEvent(rs));
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
        return list;
    }

    /** 勾选 / 取消勾选官方节点（先查后写，H2 兼容） */
    public void upsertChecked(int userId, String eventKey, String title, int checked) {
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            String check = "SELECT id FROM calendar_event WHERE user_id = ? AND event_key = ?";
            ps = conn.prepareStatement(check);
            ps.setInt(1, userId);
            ps.setString(2, eventKey);
            rs = ps.executeQuery();
            if (rs.next()) {
                DBUtil.close(conn, ps, rs);
                conn = DBUtil.getConnection();
                String upd = "UPDATE calendar_event SET checked = ?, title = ? "
                        + "WHERE user_id = ? AND event_key = ?";
                ps = conn.prepareStatement(upd);
                ps.setInt(1, checked);
                ps.setString(2, title != null ? title : "");
                ps.setInt(3, userId);
                ps.setString(4, eventKey);
                ps.executeUpdate();
            } else {
                DBUtil.close(conn, ps, rs);
                conn = DBUtil.getConnection();
                String ins = "INSERT INTO calendar_event (user_id, event_key, title, is_custom, checked) "
                        + "VALUES (?, ?, ?, 0, ?)";
                ps = conn.prepareStatement(ins);
                ps.setInt(1, userId);
                ps.setString(2, eventKey);
                ps.setString(3, title != null ? title : "");
                ps.setInt(4, checked);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
    }

    /** 保存 / 更新某节点的备注 */
    public void setNote(int userId, String eventKey, String note) {
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            String check = "SELECT id FROM calendar_event WHERE user_id = ? AND event_key = ?";
            ps = conn.prepareStatement(check);
            ps.setInt(1, userId);
            ps.setString(2, eventKey);
            rs = ps.executeQuery();
            if (rs.next()) {
                DBUtil.close(conn, ps, rs);
                conn = DBUtil.getConnection();
                String upd = "UPDATE calendar_event SET note = ? WHERE user_id = ? AND event_key = ?";
                ps = conn.prepareStatement(upd);
                ps.setString(1, note != null ? note : "");
                ps.setInt(2, userId);
                ps.setString(3, eventKey);
                ps.executeUpdate();
            } else {
                DBUtil.close(conn, ps, rs);
                conn = DBUtil.getConnection();
                String ins = "INSERT INTO calendar_event (user_id, event_key, note, is_custom, checked) "
                        + "VALUES (?, ?, ?, 0, 0)";
                ps = conn.prepareStatement(ins);
                ps.setInt(1, userId);
                ps.setString(2, eventKey);
                ps.setString(3, note != null ? note : "");
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps, rs);
        }
    }

    /** 新增自定义节点 */
    public boolean createCustom(int userId, String title, String eventDate) {
        String sql = "INSERT INTO calendar_event (user_id, event_key, title, event_date, category, is_custom, checked) "
                + "VALUES (?, ?, ?, ?, 'custom', 1, 0)";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, userId);
            ps.setString(2, "custom_" + System.currentTimeMillis());
            ps.setString(3, title);
            if (eventDate != null && !eventDate.isEmpty()) {
                ps.setString(4, eventDate);
            } else {
                ps.setNull(4, Types.DATE);
            }
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    /** 删除自定义节点 */
    public boolean deleteCustom(int userId, int id) {
        String sql = "DELETE FROM calendar_event WHERE id = ? AND user_id = ? AND is_custom = 1";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setInt(1, id);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            DBUtil.close(conn, ps);
        }
        return false;
    }

    private CalendarEvent rowToEvent(ResultSet rs) throws SQLException {
        CalendarEvent e = new CalendarEvent();
        e.setId(rs.getInt("id"));
        e.setUserId(rs.getInt("user_id"));
        e.setEventKey(rs.getString("event_key"));
        e.setTitle(rs.getString("title"));
        e.setEventDate(rs.getString("event_date"));
        e.setEventMonth(rs.getString("event_month"));
        e.setCategory(rs.getString("category"));
        e.setIsCustom(rs.getInt("is_custom"));
        e.setNote(rs.getString("note"));
        e.setChecked(rs.getInt("checked"));
        e.setCreateTime(rs.getString("create_time"));
        return e;
    }
}
