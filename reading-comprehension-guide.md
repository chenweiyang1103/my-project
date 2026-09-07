# 阅读理解题型实现指南

## 核心概念

阅读理解题型的正确格式应该是：
1. **一篇文章**（包含在【】或「」中）
2. **多个问句**（每个问句独立）
3. **每个问句有自己的选项**

## 题目格式示例

### 格式1：简单阅读理解（一篇文章，一个问题）

```
【文章内容。这里是阅读理解的全文。1. 问题内容？A. 选项A B. 选项B C. 选项C D. 选项D】
```

### 格式2：多问题阅读理解（一篇文章，多个问题）

```
【文章内容。这里是阅读理解的全文。1. 第一个问题内容？A. 选项A B. 选项B C. 选项C D. 选项D 2. 第二个问题内容？A. 选项A B. 选项B C. 选项C D. 选项D】
```

## 实现方案

### 1. 数据存储方式

```java
Question readingQuestion = new Question();
readingQuestion.setType(1); // 使用单选题类型
readingQuestion.setTitle("【文章内容。这里是阅读理解的全文。1. 问题内容？A. 选项A B. 选项B C. 选项C D. 选项D】");
readingQuestion.setOptionA("选项A");
readingQuestion.setOptionB("选项B");
readingQuestion.setOptionC("选项C");
readingQuestion.setOptionD("选项D");
readingQuestion.setAnswer("B"); // 存储第一个问题的答案
readingQuestion.setExplanation("文章主要讨论了...");
readingQuestion.setScore(5);
```

### 2. 解析文章内容

```java
// 从标题中提取文章
String extractPassage(Question question) {
    String title = question.getTitle();
    int start = title.indexOf("【") + 2;
    int end = title.indexOf("】");
    if (start > 1 && end > start) {
        return title.substring(start, end);
    }
    return "";
}
```

### 3. 解析问题列表

```java
List<String> extractQuestions(Question question) {
    List<String> questions = new ArrayList<>();
    String title = question.getTitle();
    
    // 找到第一个问题
    int questionStart = title.indexOf("】") + 1;
    String questionText = title.substring(questionStart);
    
    // 使用正则表达式分割问题
    Pattern pattern = Pattern.compile("(\\d+[.)]\\s*([^ABCD]+?)(?=\\s*[ABCD]\\s*\\.|$)");
    Matcher matcher = pattern.matcher(questionText);
    
    while (matcher.find()) {
        questions.add(matcher.group(0).trim());
    }
    
    return questions;
}
```

### 4. JSP页面显示

```jsp
<%@ page import="com.exam.model.*" %>
<%
    Question readingQ = (Question) request.getAttribute("question");
%>

<!-- 文章内容 -->
<div class="passage">
    <strong>文章：</strong><br>
    <%= extractPassage(readingQ) %>
</div>

<!-- 问题列表 -->
<%
    List<String> questions = extractQuestions(readingQ);
    for (int i = 0; i < questions.size(); i++) {
        String questionText = questions.get(i);
%>
<div class="question">
    <div class="question-number">问题 <%= i + 1 %></div>
    <div class="question-text"><%= questionText %></div>
    
    <!-- 显示选项 -->
    <div class="options">
        <label class="option">
            <input type="radio" name="answer_<%= readingQ.getId() %>" value="A">
            <span>A. <%= extractOption(questionText, "A") %></span>
        </label>
        <label class="option">
            <input type="radio" name="answer_<%= readingQ.getId() %>" value="B">
            <span>B. <%= extractOption(questionText, "B") %></span>
        </label>
        <label class="option">
            <input type="radio" name="answer_<%= readingQ.getId() %>" value="C">
            <span>C. <%= extractOption(questionText, "C") %></span>
        </label>
        <label class="option">
            <input type="radio" name="answer_<%= readingQ.getId() %>" value="D">
            <span>D. <%= extractOption(questionText, "D") %></span>
        </label>
    </div>
</div>
<%
    }
%>
```

## 题目生成器

### 使用生成器创建阅读理解题目

```java
// 简单阅读理解
Question simpleReading = ReadingComprehensionGenerator.generateSimpleReading();

// 多问题阅读理解
Question multiQuestionReading = ReadingComprehensionGenerator.generateMultiQuestionReading();

// 科技主题阅读
Question techReading = ReadingComprehensionGenerator.generateTechReading();

// 环保主题阅读
Question envReading = ReadingComprehensionGenerator.generateEnvironmentalReading();
```

### 生成的题目示例

1. **简单阅读理解**
   - 文章：关于互联网对社会的影响
   - 问题：文章的主要思想是什么？
   - 选项：4个选项

2. **多问题阅读理解**
   - 文章：关于气候变化的影响
   - 问题1：气候变化的原因是什么？
   - 问题2：气候变化的影响有哪些？
   - 问题3：科学家推荐什么行动？
   - 每个问题4个选项

## 数据库插入

```sql
-- 插入简单阅读理解
INSERT INTO question (type, title, optionA, optionB, optionC, optionD, answer, explanation, score, category)
VALUES (1, 
'【The Internet has revolutionized modern society. People can now communicate instantly across the globe, access information from anywhere, and work remotely. This digital transformation has changed how we learn, shop, and entertain ourselves. However, it also brings challenges like privacy concerns and digital divide issues. 1. What is the main idea of the passage? A. The history of the internet B. The impact of the internet on society C. Technical details about the internet D. Future internet predictions】',
'The history of the internet', 
'The impact of the internet on society', 
'Technical details about the internet', 
'Future internet predictions', 
'B', 
'文章主要讨论了互联网对社会的广泛影响。', 
5, 
'英语阅读理解');

-- 插入多问题阅读理解
INSERT INTO question (type, title, optionA, optionB, optionC, optionD, answer, explanation, score, category)
VALUES (1, 
'【Climate change is one of the most pressing issues of our time. Rising global temperatures are causing glaciers to melt, sea levels to rise, and weather patterns to become more extreme. These changes are affecting ecosystems, agriculture, and human settlements worldwide. Scientists warn that urgent action is needed to reduce greenhouse gas emissions and adapt to the changes that are already happening. 1. What is causing climate change? A. Natural climate cycles B. Human activities that produce greenhouse gases C. Solar radiation changes D. Volcanic eruptions 2. What are some effects of climate change? A. Lower sea levels and milder weather B. Glaciers melting and sea levels rising C. Better agricultural yields D. Fewer extreme weather events】',
'Natural climate cycles', 
'Human activities that produce greenhouse gases', 
'Solar radiation changes', 
'Volcanic eruptions', 
'B', 
'人类活动产生的温室气体是导致气候变化的主要原因。', 
10, 
'英语阅读理解');
```

## 注意事项

1. **文章格式**：文章必须用【】或「」括起来
2. **问题编号**：每个问题以数字加点开始（1. 2. 3.）
3. **选项格式**：每个选项以字母加点开始（A. B. C. D.）
4. **答案存储**：目前只存储第一个问题的答案，多题目需要扩展
5. **界面显示**：需要分块显示文章和问题列表

## 未来改进方向

1. **支持多答案存储**：修改数据库结构，支持存储每个问题的答案
2. **自动评分**：根据用户选择的每个问题答案进行独立评分
3. **难度分级**：根据文章长度和问题数量设置不同难度
4. **题型混合**：支持一篇阅读理解包含不同类型的问题（单选、多选等）

通过以上方案，可以实现标准的阅读理解题型，包含一篇文章和多个独立的问题。