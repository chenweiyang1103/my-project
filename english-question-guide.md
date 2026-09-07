# 英语题型实现指南

## 概述

考研智能刷题平台已经支持多种英语题型，无需创建新的题目类型。通过灵活运用现有的5种题型（单选、判断、填空、多选、简答），可以实现各种英语考试题型。

## 题型分类说明

### 1. **阅读理解** - 使用单选题类型 (type=1)

**实现方式：**
- 题目标题以【开头，包含短文内容
- 后面跟着问题选项
- 使用 `isReadingComprehension()` 判断是否为阅读理解

**示例数据：**
```java
Question readingQ = new Question();
readingQ.setType(1); // 单选题
readingQ.setTitle("【The Internet has revolutionized modern society. People now can communicate instantly across the globe, access information from anywhere, and work remotely. 1. What is the main idea of the passage? A. The history of the internet B. How the internet changed our lives C. Problems with internet security D. Future internet technologies】");
readingQ.setOptionA("The history of the internet");
readingQ.setOptionB("How the internet changed our lives");
readingQ.setOptionC("Problems with internet security");
readingQ.setOptionD("Future internet technologies");
readingQ.setAnswer("B");
readingQ.setExplanation("短文主要讲述了互联网如何改变了我们的生活，B选项概括了主要内容。");
readingQ.setScore(5);
```

### 2. **选词填空** - 使用填空题类型 (type=3)

**实现方式：**
- 题目标题包含"选词填空"或"完形填空"
- 使用 `isWordCompletion()` 判断
- 选项存储在题干中，用 [A], [B], [C] 等标记

**示例数据：**
```java
Question wordQ = new Question();
wordQ.setType(3); // 填空题
wordQ.setTitle("选词填空：[A] develop [B] research [C] solve [D] analyze Scientists need to _____ problems in their field.");
wordQ.setAnswer("D");
wordQ.setReferenceAnswer("analyze");
wordQ.setExplanation("根据语境，科学家需要分析（analyze）他们领域中的问题。");
wordQ.setScore(3);
```

### 3. **翻译** - 使用简答题类型 (type=5)

**实现方式：**
- 题目标题包含"翻译"
- 使用 `isTranslation()` 判断
- 可以是中译英或英译中

**示例数据：**
```java
Question translationQ = new Question();
translationQ.setType(5); // 简答题
translationQ.setTitle("翻译：The quick brown fox jumps over the lazy dog. → 中译英");
translationQ.setAnswer("敏捷的棕色狐狸跳过了懒惰的狗。");
translationQ.setReferenceAnswer("The quick brown fox jumps over the lazy dog.");
translationQ.setExplanation("这是英语中最著名的包含所有26个字母的句子。");
translationQ.setScore(10);
```

### 4. **写作** - 使用简答题类型 (type=5)

**实现方式：**
- 题目标题包含"写作"
- 使用 `isWriting()` 判断
- 提供写作要求和评分标准

**示例数据：**
```java
Question writingQ = new Question();
writingQ.setType(5); // 简答题
writingQ.setTitle("写作：请写一篇不少于150词的英语短文，题目为'The Importance of Learning English'。要求结构清晰，观点明确，语法正确。");
writingQ.setReferenceAnswer("Learning English is crucial in today's globalized world. Firstly, English is the international language of business, science, and technology. Secondly, it provides access to a vast amount of information and resources online. Thirdly, it enhances career opportunities worldwide. Therefore, we should continue to improve our English skills to succeed in the 21st century.");
writingQ.setExplanation("评分要点：内容充实性（40%）、语言准确性（30%）、结构完整性（20%）、创新性（10%）");
writingQ.setScore(20);
```

### 5. **完形填空** - 使用多选题类型 (type=4)

**实现方式：**
- 题目包含多个空白，需要选择合适的词
- 使用 `isReadingComprehension()` 判断（可以是一个变种）

**示例数据：**
```java
Question clozeQ = new Question();
clozeQ.setType(4); // 多选题
clozeQ.setTitle("完形填空：I _____ to school every day. I usually _____ at 8:00 AM. Classes _____ at 8:30. After school, I _____ my homework. 1. go / goes / went / gone 2. arrive / arrives / arrived / arriving 3. start / starts / started / starting 4. do / does / did / done");
clozeQ.setOptionA("go");
clozeQ.setOptionB("arrives");
clozeQ.setOptionC("starts");
clozeQ.setOptionD("do");
clozeQ.setAnswer("ABCD");
clozeQ.setExplanation("第一空：主语I用go；第二空：主语Classes用arrives；第三空：Classes用starts；第四空：主语I用do。");
clozeQ.setScore(8);
```

## 特殊方法说明

### Question类新增的英语题型方法：

1. **`isReadingComprehension()`** - 判断是否为阅读理解题
2. **`isWordCompletion()`** - 判断是否为选词填空题
3. **`isTranslation()`** - 判断是否为翻译题
4. **`isWriting()`** - 判断是否为写作题
5. **`getEnglishTypeName()`** - 获取英语题型中文名称
6. **`getEnglishTypeBadge()`** - 获取英语题型CSS类名
7. **`getReadingQuestions()`** - 获取阅读理解问题列表
8. **`getWordOptions()`** - 获取选词填空选项列表
9. **`getTranslationHint()`** - 获取翻译题目提示

## JSP页面适配

### 在JSP中使用英语题型：

```jsp
<%@ page import="com.exam.model.*" %>
<%
    Question question = (Question) request.getAttribute("question");
%>

<!-- 题型徽章 -->
<span class="type-badge <%= question.getEnglishTypeBadge() %>">
    <%= question.getEnglishTypeName() %>
</span>

<!-- 阅读理解特殊处理 -->
<c:if test="${question.isReadingComprehension()}">
    <div class="reading-passage">
        ${question.getReadingPassage()}
    </div>
    <c:forEach items="${question.getReadingQuestions()}" var="q">
        <div class="reading-question">${q}</div>
    </c:forEach>
</c:if>

<!-- 选词填空特殊处理 -->
<c:if test="${question.isWordCompletion()}">
    <div class="word-options">
        <c:forEach items="${question.getWordOptions()}" var="opt">
            <div class="word-option">${opt}</div>
        </c:forEach>
    </div>
</c:if>

<!-- 翻译特殊处理 -->
<c:if test="${question.isTranslation()}">
    <div class="translation-hint">
        ${question.getTranslationHint()}
    </div>
</c:if>
```

## AI出题集成

### 在AI出题时指定英语题型：

```java
// 在AI出题请求中添加题型标识
Map<String, Object> promptParams = new HashMap<>();
promptParams.put("subject", "英语");
promptParams.put("questionType", "reading"); // reading, wordFill, translation, writing
promptParams.put("difficulty", "medium");
```

### AI生成阅读理解示例：

```
生成一道英语阅读理解题，包含：
1. 一篇150-200词的短文
2. 3-5个单选题
3. 每题4个选项
4. 正确答案和详细解析
```

### AI生成翻译题示例：

```
生成一道英语翻译题，要求：
1. 中译英或英译中
2. 句子长度适中（20-50词）
3. 包含常见考点
4. 提供参考答案
```

## CSS样式建议

```css
/* 英语题型徽章样式 */
.type-badge {
    padding: 4px 12px;
    border-radius: 20px;
    font-size: 0.85rem;
    font-weight: 600;
    color: white;
    display: inline-block;
}

.badge-reading { background: #3b82f6; }
.badge-word-fill { background: #10b981; }
.badge-translation { background: #f59e0b; }
.badge-writing { background: #8b5cf6; }

/* 阅读理解样式 */
.reading-passage {
    background: #f3f4f6;
    padding: 16px;
    border-radius: 8px;
    margin-bottom: 16px;
    line-height: 1.8;
}

.reading-question {
    background: #fff;
    padding: 12px;
    border-radius: 8px;
    margin-bottom: 12px;
    border: 1px solid #e5e7eb;
}

/* 选词填空样式 */
.word-options {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    margin-bottom: 16px;
}

.word-option {
    padding: 8px 16px;
    background: #f3f4f6;
    border-radius: 20px;
    cursor: pointer;
    transition: all 0.2s;
}

.word-option:hover {
    background: #e5e7eb;
}
```

## 总结

通过现有的5种题型类型，可以灵活实现各种英语考试题型：

1. **阅读理解** → 单选题 (type=1)
2. **选词填空** → 填空题 (type=3)
3. **翻译** → 简答题 (type=5)
4. **写作** → 简答题 (type=5)
5. **完形填空** → 多选题 (type=4)

这种方式的优势：
- 无需修改数据库结构
- 复用现有的题型管理逻辑
- 保持系统的一致性
- 易于维护和扩展

只需要在题目标题中特定的关键词，就可以自动识别为对应的英语题型，并显示相应的界面和处理逻辑。