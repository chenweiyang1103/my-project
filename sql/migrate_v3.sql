-- ============================================
-- v3 升级脚本：新增填空题 (type=3)
-- 执行方式：mysql -u root -p exam_system < migrate_v3.sql
-- ============================================

-- 1. 新增示例填空题 (10道)
INSERT INTO question (type, title, optionA, optionB, optionC, optionD, answer, explanation, score) VALUES
(3, 'Java 中，用于实现多态的核心机制是 ______。', '', '', '', '', '方法重写；Override；重写', '多态是面向对象编程的三大特性之一。Java 中多态主要通过方法重写（Override）实现，子类重写父类方法后，通过父类引用调用时会动态绑定到子类的实现。', 5),
(3, 'HTTP 协议中，状态码 ______ 表示请求成功。', '', '', '', '', '200', 'HTTP 状态码分为 5 类：1xx 信息，2xx 成功，3xx 重定向，4xx 客户端错误，5xx 服务器错误。200 OK 表示请求已成功处理。', 5),
(3, 'MySQL 中，用于模糊匹配的通配符 ______ 表示任意单个字符。', '', '', '', '', '_；下划线', 'SQL LIKE 模糊匹配中，% 表示任意多个字符，_（下划线）表示任意单个字符。例如：LIKE ''_张%'' 匹配第二个字是"张"的所有记录。', 5),
(3, 'TCP 三次握手中，客户端首先发送 ______ 报文。', '', '', '', '', 'SYN；SYN报文', 'TCP 三次握手过程：1) 客户端发送 SYN=1 的报文；2) 服务端回复 SYN+ACK；3) 客户端再回复 ACK。之后连接建立。', 5),
(3, 'Java 中，ArrayList 的底层数据结构是 ______。', '', '', '', '', '数组；动态数组；Object数组', 'ArrayList 底层使用 Object[] 数组存储元素，默认初始容量为 10，扩容时按 1.5 倍增长。LinkedList 底层则是双向链表。', 5),
(3, '在 Linux 系统中，______ 命令用于查看当前工作目录的绝对路径。', '', '', '', '', 'pwd', 'pwd（print working directory）显示当前所在目录的完整路径。常用 Linux 命令还有 ls（列出文件）、cd（切换目录）、mkdir（创建目录）等。', 5),
(3, 'CSS 中，设置元素为弹性布局使用的 display 属性值是 ______。', '', '', '', '', 'flex；display:flex', 'Flexbox 弹性布局是 CSS3 引入的强大布局方式。设置 display: flex 后，子元素变为 flex item，可通过 justify-content、align-items 等属性灵活控制排列。', 5),
(3, 'Java 中，______ 关键字用于创建对象实例。', '', '', '', '', 'new', 'Java 中通过 new 关键字调用构造方法来创建对象。例如：Person p = new Person(); 实际过程是：1) 分配内存空间；2) 初始化成员变量；3) 执行构造方法。', 5),
(3, 'Git 中，将工作区修改暂存到暂存区的命令是 ______。', '', '', '', '', 'git add；git add .', 'Git 工作流程：1) git add 将修改暂存到暂存区（Index）；2) git commit 将暂存区内容提交到本地仓库；3) git push 推送到远程仓库。', 5),
(3, 'Spring 框架中，______ 注解用于标记一个类为 Spring 管理的 Bean。', '', '', '', '', '@Component；@Service；@Repository；@Controller；@Component或@Service或@Repository或@Controller', '@Component 是通用的 Bean 注解，@Service、@Repository、@Controller 是它的特化形式，分别用于服务层、数据访问层和控制层。这些注解使 Spring 能够自动扫描并管理对象。', 5);

-- 2. 更新现有 question 表的答案字段（可选，填空答案可能超过10字符，去掉 answer 的长度限制）
ALTER TABLE question MODIFY COLUMN answer VARCHAR(500) NOT NULL COMMENT '正确答案';

-- 验证
SELECT type, COUNT(*) AS count FROM question GROUP BY type;
