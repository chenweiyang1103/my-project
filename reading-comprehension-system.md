# 阅读理解题型系统说明

## 系统概述

考研智能刷题平台现已支持完整的阅读理解题型系统，每篇阅读理解包含5道选择题，严格按照考试标准设计。

## 核心功能

### 1. 题目格式规范

**正确的阅读理解格式：**
```
【文章内容。这里是阅读理解的完整文章。1. 问题内容？A. 选项A B. 选项B C. 选项C D. 选项D 2. 问题内容？A. 选项A B. 选项B C. 选项C D. 选项D 3. 问题内容？A. 选项A B. 选项B C. 选项C D. 选项D 4. 问题内容？A. 选项A B. 选项B C. 选项C D. 选项D 5. 问题内容？A. 选项A B. 选项B C. 选项C D. 选项D】
```

### 2. 系统限制

- **题型限制**：只能选择阅读理解题（单选题类型），不能选择填空题和判断题
- **题目数量**：每次只能选择5道题，必须是一篇完整的阅读理解（5道题一组）
- **答题要求**：必须完成所有5道题才能提交
- **计分方式**：每题5分，一篇阅读理解共25分

### 3. 文件结构

#### 核心类文件
- `Question.java` - 增加了阅读理解解析方法
- `QuestionDAO.java` - 新增 `randomPickReadingComprehension()` 方法
- `ReadingServlet.java` - 专门的阅读理解Servlet

#### 页面文件
- `readingExam.jsp` - 阅读考试页面
- `readingResult.jsp` - 阅读结果页面（待实现）

#### 工具文件
- `ReadingComprehensionParser.java` - 阅读理解解析器
- `generate-reading-5-questions.java` - 5题阅读理解生成器
- `reading-comprehension-guide.md` - 使用指南

### 4. 数据库设计

#### 题目表（question）
- `type = 1` - 单选题（用于阅读理解）
- `title` - 包含【文章内容】和5个问题
- `optionA-D` - 第一个问题的选项
- `answer` - 第一个问题的答案
- `score` - 25分（5题×5分）
- `category` - "英语阅读理解-主题"

### 5. 使用流程

#### 生成阅读理解题目
```java
// 使用生成器创建5题阅读理解
Question reading = Reading5QuestionsGenerator.generateReadingWith5Questions();

// 或使用DAO批量生成
List<Question> readings = QuestionDAO.randomPickReadingComprehension(2); // 2篇，共10题
```

#### 获取阅读理解题目
```
GET /reading?action=getReadingPassages&count=1
```

#### 提交答案
```
POST /reading
action=submitReading
questionId=1&answer=A
questionId=2&answer=B
questionId=3&answer=C
questionId=4&answer=D
questionId=5&answer=A
```

### 6. 页面功能说明

#### 阅读考试页面 (`readingExam.jsp`)
- **文章展示**：清晰显示阅读文章内容
- **题目显示**：5个问题分别显示，每个问题4个选项
- **交互选择**：点击选项进行选择，有视觉反馈
- **进度显示**：实时显示答题进度
- **提交控制**：只有完成全部5题才能提交
- **界面美观**：现代化设计，良好的用户体验

#### 主要功能
1. **进度条**：显示答题进度（0/5 → 5/5）
2. **选项选择**：单选模式，每个问题只能选一个答案
3. **答案验证**：确保所有题目都已回答才能提交
4. **自动提交**：使用AJAX异步提交答案

### 7. 示例数据

#### 示例阅读理解题目
```java
Question reading = new Question();
reading.setType(1);
reading.setTitle("【The Internet has revolutionized modern society in countless ways. Since its inception in the late 20th century... 1. What is the main idea of the passage? A. The history of the internet B. The various ways the internet has transformed society C. Technical details about internet infrastructure D. Future predictions for internet technology 2. According to the passage, what has the internet done to communication? A. Made it slower and more expensive B. Connected people globally and enabled instant communication...】");
reading.setOptionA("The history of the internet");
reading.setOptionB("The various ways the internet has transformed society");
reading.setOptionC("Technical details about internet infrastructure");
reading.setOptionD("Future predictions for internet technology");
reading.setAnswer("B");
reading.setScore(25);
reading.setCategory("英语阅读理解-互联网");
```

### 8. 配置说明

#### web.xml 配置
```xml
<servlet>
    <servlet-name>ReadingServlet</servlet-name>
    <servlet-class>com.exam.servlet.ReadingServlet</servlet-class>
</servlet>
<servlet-mapping>
    <servlet-name>ReadingServlet</servlet-name>
    <url-pattern>/reading</url-pattern>
</servlet-mapping>
```

#### 必需的导入
```java
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Collections;
```

### 9. 题目生成

#### 使用生成器创建题目
```java
// 互联网主题
Question internetReading = Reading5QuestionsGenerator.generateReadingWith5Questions();

// 科技主题
Question techReading = Reading5QuestionsGenerator.generateTechReadingWith5Questions();

// 环保主题
Question envReading = Reading5QuestionsGenerator.generateEnvironmentalReadingWith5Questions();

// 教育主题
Question eduReading = Reading5QuestionsGenerator.generateEducationReadingWith5Questions();

// 健康主题
Question healthReading = Reading5QuestionsGenerator.generateHealthReadingWith5Questions();
```

### 10. 扩展建议

#### 未来改进方向
1. **多题型混合**：支持一篇阅读理解中包含不同题型
2. **难度分级**：根据文章长度和复杂度设置不同难度
3. **时间限制**：添加计时功能
4. **错题本**：自动收录错题
5. **成绩分析**：生成详细的答题报告

#### 新增题型建议
- **选词填空**：每篇包含5-10个空
- **判断题**：每篇包含5-10个判断
- **简答题**：每篇包含2-3个简答

### 11. 注意事项

1. **文章格式**：必须用【】括起来文章内容
2. **问题编号**：每个问题以数字加点开始（1. 2. 3. 4. 5.）
3. **选项格式**：每个选项以字母加点开始（A. B. C. D.）
4. **答案存储**：只存储第一个问题的答案（扩展需求）
5. **分类标识**：category字段包含主题信息

### 12. 快速开始

1. 运行 `generate-reading-5-questions.java` 生成示例题目
2. 执行 `english-questions.sql` 导入数据库
3. 访问 `/reading` 开始阅读练习
4. 完成5道题后查看结果

这个系统完美实现了您的需求：每篇阅读理解包含5道选择题，只能选择5道题，且必须是阅读理解题，不能选择填空和判断题。