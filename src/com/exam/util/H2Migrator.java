package com.exam.util;

import java.sql.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一次性数据迁移工具：把 MySQL 中的数据复制到 H2 内嵌数据库。
 *
 * 只读取 MySQL，不删除、不修改 MySQL 中的任何数据。
 *
 * 运行前提：MySQL 服务已启动（端口 3306），库名 exam_system。
 *
 * 账号密码不写死在代码里，通过命令行参数或环境变量传入（见 main 方法）。
 *
 * 运行方式（在项目根目录，配合 Maven 构建 classpath）：
 *   mvn -q compile
 *   mvn -q dependency:build-classpath -Dmdep.outputFile=cp.txt
 *   java -cp "target/classes;$(cat cp.txt)" com.exam.util.H2Migrator <mysql用户名> <mysql密码>
 * 或：
 *   MYSQL_USER=root MYSQL_PASSWORD=你的密码 java -cp "target/classes;$(cat cp.txt)" com.exam.util.H2Migrator
 */
public class H2Migrator {

    private static final String MYSQL_URL =
        "jdbc:mysql://localhost:3306/exam_system?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&useUnicode=true&allowPublicKeyRetrieval=true";

    private static final String H2_URL =
        "jdbc:h2:file:~/exam-system/data/exam;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER";
    private static final String H2_USER = "sa";
    private static final String H2_PASSWORD = "";

    /** 迁移顺序（无外键约束，顺序不敏感；subject.parent_id 自引用靠保留原 id 保证正确） */
    private static final String[] TABLES = {
        "user", "question", "learning_goal", "subject", "knowledge_point",
        "score", "wrong_question", "exam_progress", "generated_papers",
        "checkin", "user_progress", "ai_call_log"
    };

    public static void main(String[] args) {
        System.out.println("================ H2 数据迁移 ================");
        System.out.println("从 MySQL(" + MYSQL_URL + ")");
        System.out.println("到 H2(" + H2_URL + ")");
        System.out.println();

        // 账号密码从命令行参数或环境变量读取，避免写死在代码里被提交到仓库
        String mysqlUser = args.length >= 1 ? args[0] : System.getenv("MYSQL_USER");
        String mysqlPassword = args.length >= 2 ? args[1] : System.getenv("MYSQL_PASSWORD");
        if (mysqlUser == null || mysqlUser.trim().isEmpty() || mysqlPassword == null) {
            System.err.println("请提供 MySQL 账号密码：");
            System.err.println("  方式一（命令行参数）：java ... com.exam.util.H2Migrator <mysql用户名> <mysql密码>");
            System.err.println("  方式二（环境变量）：  MYSQL_USER=xxx MYSQL_PASSWORD=xxx java ... com.exam.util.H2Migrator");
            System.exit(1);
            return;
        }

        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            Class.forName("org.h2.Driver");
        } catch (ClassNotFoundException e) {
            System.err.println("✗ 驱动加载失败: " + e.getMessage());
            System.exit(1);
        }

        try (Connection mysql = DriverManager.getConnection(MYSQL_URL, mysqlUser, mysqlPassword);
             Connection h2 = DriverManager.getConnection(H2_URL, H2_USER, H2_PASSWORD)) {

            System.out.println("✓ MySQL 连接成功");
            System.out.println("✓ H2 连接成功");

            // 清空 H2 旧表（幂等，可重复执行）
            dropAll(h2);

            // 建表（不插入示例题）
            DBUtil.ensureSchema(h2);
            System.out.println("✓ H2 表结构已创建");
            System.out.println();

            int total = 0;
            for (String table : TABLES) {
                total += migrateTable(mysql, h2, table);
            }

            System.out.println();
            System.out.println("✓ 迁移完成，共 " + total + " 行数据。MySQL 数据保持不变。");
            System.out.println("提示：重启应用后即可使用 H2 内嵌数据库。");
        } catch (SQLException e) {
            System.err.println("✗ 迁移失败: " + e.getMessage());
            System.err.println();
            System.err.println("请确认：");
            System.err.println("  1. MySQL 服务已启动（端口 3306）");
            System.err.println("  2. 传入的账号密码正确，库名为 exam_system");
            e.printStackTrace();
            System.exit(1);
        }
    }

    private static void dropAll(Connection h2) throws SQLException {
        try (Statement st = h2.createStatement()) {
            for (int i = TABLES.length - 1; i >= 0; i--) {
                st.execute("DROP TABLE IF EXISTS " + TABLES[i]);
            }
        }
    }

    private static int migrateTable(Connection mysql, Connection h2, String table) throws SQLException {
        // 读取 MySQL 列名（保持与 H2 小写标识符一致）
        List<String> cols = new ArrayList<>();
        try (Statement st = mysql.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM " + table + " WHERE 1=0")) {
            ResultSetMetaData md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                cols.add(md.getColumnName(i));
            }
        }
        if (cols.isEmpty()) return 0;

        String colList = String.join(", ", cols);
        String placeholders = String.join(", ", Collections.nCopies(cols.size(), "?"));
        String insertSql = "INSERT INTO " + table + " (" + colList + ") VALUES (" + placeholders + ")";

        int count = 0;
        try (Statement st = mysql.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM " + table);
             PreparedStatement ps = h2.prepareStatement(insertSql)) {
            while (rs.next()) {
                for (int i = 0; i < cols.size(); i++) {
                    Object v = rs.getObject(i + 1);
                    if (v instanceof Boolean) v = ((Boolean) v) ? 1 : 0;
                    ps.setObject(i + 1, v);
                }
                ps.addBatch();
                count++;
            }
            ps.executeBatch();
        }

        // 重置自增序列，避免后续插入主键冲突
        resetIdentity(h2, table);

        System.out.println("  ✓ " + table + ": " + count + " 行");
        return count;
    }

    private static void resetIdentity(Connection h2, String table) {
        try (Statement st = h2.createStatement();
             ResultSet rs = st.executeQuery("SELECT MAX(id) FROM " + table)) {
            if (rs.next()) {
                long max = rs.getLong(1);
                if (max > 0) {
                    st.execute("ALTER TABLE " + table + " ALTER COLUMN id RESTART WITH " + (max + 1));
                }
            }
        } catch (SQLException e) {
            System.err.println("  ⚠ 重置 " + table + " 自增序列失败（可忽略）: " + e.getMessage());
        }
    }
}
