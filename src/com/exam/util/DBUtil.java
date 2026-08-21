package com.exam.util;

import com.alibaba.druid.pool.DruidDataSource;
import com.alibaba.druid.pool.DruidDataSourceFactory;

import javax.sql.DataSource;
import java.io.InputStream;
import java.sql.*;
import java.util.Properties;

/**
 * 数据库连接工具类（基于 Druid 连接池）
 *
 * 配置加载优先级：环境变量 > db.properties 配置文件
 *
 * 环境变量：
 *   DB_URL      - 数据库连接地址
 *   DB_USERNAME - 数据库用户名
 *   DB_PASSWORD - 数据库密码
 */
public class DBUtil {

    private static volatile DruidDataSource dataSource;

    /** 初始化连接池 */
    private static DataSource getDataSource() {
        if (dataSource == null) {
            synchronized (DBUtil.class) {
                if (dataSource == null) {
                    try {
                        // 加载配置
                        Properties props = new Properties();

                        // 1. 从 db.properties 加载默认配置
                        try (InputStream in = DBUtil.class.getClassLoader()
                                .getResourceAsStream("db.properties")) {
                            if (in != null) {
                                props.load(in);
                            }
                        }

                        // 2. 环境变量覆盖（优先级更高）
                        overrideFromEnv(props, "DB_URL", "db.url");
                        overrideFromEnv(props, "DB_USERNAME", "db.username");
                        overrideFromEnv(props, "DB_PASSWORD", "db.password");

                        // 3. 将 db.* 映射为 Druid 配置
                        Properties druidProps = new Properties();
                        druidProps.setProperty("driverClassName",
                                props.getProperty("db.driver", "com.mysql.cj.jdbc.Driver"));
                        druidProps.setProperty("url", props.getProperty("db.url"));
                        druidProps.setProperty("username", props.getProperty("db.username"));
                        druidProps.setProperty("password", props.getProperty("db.password"));
                        druidProps.setProperty("initialSize",
                                props.getProperty("druid.initialSize", "5"));
                        druidProps.setProperty("minIdle",
                                props.getProperty("druid.minIdle", "5"));
                        druidProps.setProperty("maxActive",
                                props.getProperty("druid.maxActive", "20"));
                        druidProps.setProperty("maxWait",
                                props.getProperty("druid.maxWait", "60000"));
                        druidProps.setProperty("timeBetweenEvictionRunsMillis",
                                props.getProperty("druid.timeBetweenEvictionRunsMillis", "60000"));
                        druidProps.setProperty("minEvictableIdleTimeMillis",
                                props.getProperty("druid.minEvictableIdleTimeMillis", "300000"));
                        druidProps.setProperty("validationQuery",
                                props.getProperty("druid.validationQuery", "SELECT 1"));
                        druidProps.setProperty("testWhileIdle",
                                props.getProperty("druid.testWhileIdle", "true"));
                        druidProps.setProperty("testOnBorrow",
                                props.getProperty("druid.testOnBorrow", "false"));
                        druidProps.setProperty("testOnReturn",
                                props.getProperty("druid.testOnReturn", "false"));
                        druidProps.setProperty("filters",
                                props.getProperty("druid.filters", "stat"));

                        dataSource = (DruidDataSource) DruidDataSourceFactory
                                .createDataSource(druidProps);

                        System.out.println("✅ Druid 连接池初始化成功，最大连接数: "
                                + dataSource.getMaxActive());

                        // 自动补齐 Schema（兼容旧数据库）
                        autoMigrate(dataSource);
                    } catch (Exception e) {
                        throw new RuntimeException("Druid 连接池初始化失败", e);
                    }
                }
            }
        }
        return dataSource;
    }

    /** 用环境变量覆盖配置 */
    private static void overrideFromEnv(Properties props, String envKey, String propKey) {
        String value = System.getenv(envKey);
        if (value != null && !value.trim().isEmpty()) {
            props.setProperty(propKey, value.trim());
        }
    }

    // ==================== API ====================

    /**
     * 获取数据库连接
     */
    public static Connection getConnection() throws SQLException {
        return getDataSource().getConnection();
    }

    /**
     * 关闭资源（查询用）
     */
    public static void close(Connection conn, Statement stmt, ResultSet rs) {
        try { if (rs != null)   rs.close();   } catch (SQLException e) { /* ignore */ }
        try { if (stmt != null) stmt.close(); } catch (SQLException e) { /* ignore */ }
        try { if (conn != null) conn.close(); } catch (SQLException e) { /* ignore */ }
    }

    /**
     * 关闭资源（更新用，无 ResultSet）
     */
    public static void close(Connection conn, Statement stmt) {
        close(conn, stmt, null);
    }

    /**
     * 自动补齐 Schema（H2 内嵌模式）
     */
    private static void autoMigrate(DruidDataSource ds) {
        try (Connection conn = ds.getConnection()) {
            ensureSchema(conn);
            seedIfEmpty(conn);
            System.out.println("✅ Schema 初始化完成");
        } catch (SQLException e) {
            System.err.println("⚠ Schema 初始化失败: " + e.getMessage());
        }
    }

    /**
     * 创建/补齐所有表结构（H2 兼容语法），并在题库为空时插入 20 道示例题。
     * 供应用启动和 H2 数据迁移共用。
     */
    public static void ensureSchema(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE IF NOT EXISTS user ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(50) NOT NULL UNIQUE,"
                + "password VARCHAR(128) NOT NULL, role VARCHAR(20) NOT NULL DEFAULT 'user',"
                + "create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
            stmt.execute("CREATE TABLE IF NOT EXISTS question ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, type TINYINT NOT NULL, title VARCHAR(500) NOT NULL,"
                + "optionA VARCHAR(300) DEFAULT '', optionB VARCHAR(300) DEFAULT '',"
                + "optionC VARCHAR(300) DEFAULT '', optionD VARCHAR(300) DEFAULT '',"
                + "answer VARCHAR(10) NOT NULL, explanation VARCHAR(500) DEFAULT '',"
                + "reference_answer VARCHAR(500) DEFAULT '', score INT NOT NULL DEFAULT 5,"
                + "category VARCHAR(50) DEFAULT '', exam_type TINYINT DEFAULT 1,"
                + "similarity_key VARCHAR(64) DEFAULT '', create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
            stmt.execute("CREATE TABLE IF NOT EXISTS score ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL DEFAULT 0,"
                + "student_name VARCHAR(50) NOT NULL, total_score INT NOT NULL DEFAULT 0,"
                + "exam_detail CLOB, exam_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
            stmt.execute("CREATE TABLE IF NOT EXISTS wrong_question ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, question_id INT NOT NULL,"
                + "user_answer VARCHAR(1000) DEFAULT '', exam_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "category VARCHAR(64) DEFAULT '', UNIQUE (user_id, question_id))");
            stmt.execute("CREATE TABLE IF NOT EXISTS exam_progress ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, exam_key VARCHAR(64) NOT NULL,"
                + "answers_json CLOB, deadline BIGINT DEFAULT 0,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "UNIQUE (user_id, exam_key))");
            stmt.execute("CREATE TABLE IF NOT EXISTS generated_papers ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, title VARCHAR(255) DEFAULT '',"
                + "questions_json CLOB, structure_json CLOB, question_count INT DEFAULT 0,"
                + "source VARCHAR(20) DEFAULT 'ai_generated', create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "pinned_at TIMESTAMP DEFAULT NULL)");
            stmt.execute("CREATE TABLE IF NOT EXISTS learning_goal ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, name VARCHAR(100) NOT NULL,"
                + "description VARCHAR(500) DEFAULT '', target_date DATE DEFAULT NULL,"
                + "is_active TINYINT DEFAULT 1, create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
            stmt.execute("CREATE TABLE IF NOT EXISTS subject ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, goal_id INT NOT NULL, parent_id INT DEFAULT NULL,"
                + "name VARCHAR(50) NOT NULL, icon VARCHAR(20) DEFAULT '?', sort_order INT DEFAULT 0)");
            stmt.execute("CREATE TABLE IF NOT EXISTS knowledge_point ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, subject_id INT NOT NULL, name VARCHAR(100) NOT NULL,"
                + "sort_order INT DEFAULT 0)");
            stmt.execute("CREATE TABLE IF NOT EXISTS checkin ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, checkin_date DATE NOT NULL,"
                + "question_id INT DEFAULT NULL, is_correct TINYINT DEFAULT NULL,"
                + "create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP, UNIQUE (user_id, checkin_date))");
            stmt.execute("CREATE TABLE IF NOT EXISTS user_progress ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, user_id INT NOT NULL, category VARCHAR(64) NOT NULL,"
                + "total_done INT DEFAULT 0, total_correct INT DEFAULT 0,"
                + "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, UNIQUE (user_id, category))");
            stmt.execute("CREATE TABLE IF NOT EXISTS ai_call_log ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, user_id INT DEFAULT 0, call_type VARCHAR(32) NOT NULL,"
                + "topic VARCHAR(200) DEFAULT '', model VARCHAR(64) DEFAULT '', duration_ms INT DEFAULT 0,"
                + "success TINYINT DEFAULT 1, chars_in INT DEFAULT 0, chars_out INT DEFAULT 0,"
                + "error_msg VARCHAR(500) DEFAULT '', create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        }
    }

    /** 题库为空时插入示例题（仅首次启动，迁移场景不会触发） */
    private static void seedIfEmpty(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM question")) {
            if (rs.next() && rs.getInt(1) == 0) {
                seedQuestions(stmt);
            }
        }
    }

    /** 插入 20 道示例题（单选题 + 判断题） */
    private static void seedQuestions(Statement stmt) throws SQLException {
        String[][] q = {
            {"1", "Java 中，哪个关键字用于实现继承？", "implements", "extends", "inherit", "using", "B", "5"},
            {"1", "HTTP 协议默认端口号是？", "21", "25", "80", "443", "C", "5"},
            {"1", "MySQL 中删除表中所有数据但不删除表结构的命令是？", "DELETE", "DROP", "TRUNCATE", "REMOVE", "C", "5"},
            {"1", "Servlet 的生命周期不包括以下哪个阶段？", "初始化", "服务", "销毁", "编译", "D", "5"},
            {"1", "在 JSP 中，<%! ... %> 用于声明什么？", "局部变量", "成员变量/方法", "表达式", "注释", "B", "5"},
            {"1", "下列哪个不是 Java 的基本数据类型？", "int", "boolean", "String", "double", "C", "5"},
            {"1", "CSS 中，以下哪个属性用于设置背景颜色？", "color", "bgcolor", "background-color", "font-color", "C", "5"},
            {"1", "TCP/IP 协议栈中，传输层使用的协议是？", "IP", "HTTP", "TCP", "DNS", "C", "5"},
            {"1", "在 Java 中，ArrayList 属于哪个包？", "java.lang", "java.util", "java.io", "java.sql", "B", "5"},
            {"1", "以下哪个 SQL 子句用于筛选分组后的结果？", "WHERE", "GROUP BY", "HAVING", "ORDER BY", "C", "5"},
            {"2", "Java 是纯面向对象语言，没有基本数据类型。", "", "", "", "", "错", "5"},
            {"2", "Servlet 是运行在服务器端的 Java 程序。", "", "", "", "", "对", "5"},
            {"2", "JSP 最终会被编译成 Servlet 再执行。", "", "", "", "", "对", "5"},
            {"2", "GET 请求比 POST 请求更安全。", "", "", "", "", "错", "5"},
            {"2", "MySQL 中，PRIMARY KEY 约束唯一标识表中的每条记录。", "", "", "", "", "对", "5"},
            {"2", "CSS 中的 # 选择器用于选择 class 属性。", "", "", "", "", "错", "5"},
            {"2", "JDBC 是 Java 连接数据库的标准 API。", "", "", "", "", "对", "5"},
            {"2", "Java 中的 final 关键字修饰的类可以被继承。", "", "", "", "", "错", "5"},
            {"2", "HTML 中的 <br> 标签用于段落换行。", "", "", "", "", "对", "5"},
            {"2", "Session 是 JSP 的九大内置对象之一。", "", "", "", "", "对", "5"},
        };
        for (String[] r : q) {
            stmt.execute("INSERT INTO question (type, title, optionA, optionB, optionC, optionD, answer, score) VALUES (" +
                r[0] + ", '" + r[1].replace("'", "''") + "', '" + r[2].replace("'", "''") + "', '" +
                r[3].replace("'", "''") + "', '" + r[4].replace("'", "''") + "', '" + r[5].replace("'", "''") + "', '" +
                r[6].replace("'", "''") + "', " + r[7] + ")");
        }
    }

    /**
     * 关闭连接池（应用停止时调用）
     */
    public static void destroy() {
        if (dataSource != null) {
            synchronized (DBUtil.class) {
                if (dataSource != null) {
                    dataSource.close();
                    dataSource = null;
                }
            }
        }
    }
}
