<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*, java.util.*" %>
<%
    // 创建一个示例阅读理解题目
    Question readingQ = new Question();
    readingQ.setType(1);
    readingQ.setTitle("【The Internet has revolutionized modern society. People can now communicate instantly across the globe, access information from anywhere, and work remotely. This digital transformation has changed how we learn, shop, and entertain ourselves. However, it also brings challenges like privacy concerns and digital divide issues. 1. What is the main idea of the passage? A. The history of the internet B. The impact of the internet on society C. Technical details about the internet D. Future internet predictions 2. According to the passage, what is one challenge of the internet? A. Slow communication B. Privacy concerns C. Lack of information D. Poor entertainment options】");
    readingQ.setOptionA("The history of the internet");
    readingQ.setOptionB("The impact of the internet on society");
    readingQ.setOptionC("Technical details about the internet");
    readingQ.setOptionD("Future internet predictions");
    readingQ.setAnswer("B");
    readingQ.setExplanation("文章主要讨论了互联网对社会的广泛影响。");
    readingQ.setScore(10);
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>阅读理解演示</title>
    <style>
        body {
            font-family: 'Microsoft YaHei', Arial, sans-serif;
            margin: 0;
            padding: 20px;
            background-color: #f5f5f5;
        }
        .container {
            max-width: 800px;
            margin: 0 auto;
            background: white;
            border-radius: 12px;
            box-shadow: 0 2px 10px rgba(0,0,0,0.1);
            padding: 30px;
        }
        .passage {
            background: #f8f9fa;
            padding: 20px;
            border-radius: 8px;
            margin-bottom: 30px;
            line-height: 1.8;
            font-size: 1.1rem;
            border-left: 4px solid #007bff;
        }
        .question {
            margin-bottom: 25px;
            padding: 20px;
            background: #fff;
            border-radius: 8px;
            border: 1px solid #e9ecef;
        }
        .question-number {
            font-weight: bold;
            color: #007bff;
            margin-bottom: 10px;
            font-size: 1.1rem;
        }
        .question-text {
            font-weight: 600;
            margin-bottom: 15px;
            line-height: 1.6;
        }
        .options {
            display: flex;
            flex-direction: column;
            gap: 10px;
        }
        .option {
            display: flex;
            align-items: flex-start;
            padding: 12px;
            border: 2px solid #e9ecef;
            border-radius: 8px;
            cursor: pointer;
            transition: all 0.2s;
        }
        .option:hover {
            border-color: #007bff;
            background: #f8f9ff;
        }
        .option-letter {
            width: 32px;
            height: 32px;
            display: flex;
            align-items: center;
            justify-content: center;
            background: #e9ecef;
            border-radius: 50%;
            font-weight: bold;
            margin-right: 12px;
            flex-shrink: 0;
        }
        .option.selected .option-letter {
            background: #007bff;
            color: white;
        }
        .explanation {
            margin-top: 20px;
            padding: 15px;
            background: #e7f3ff;
            border-radius: 8px;
            border-left: 4px solid #007bff;
        }
        .header {
            text-align: center;
            margin-bottom: 30px;
        }
        .header h1 {
            color: #333;
            margin-bottom: 10px;
        }
        .header p {
            color: #666;
            font-size: 1.1rem;
        }
        .score-info {
            text-align: right;
            color: #666;
            font-size: 0.9rem;
        }
    </style>
</head>
<body>
<div class="container">
    <div class="header">
        <h1>英语阅读理解</h1>
        <p>阅读下面的文章，然后回答后面的题目</p>
        <div class="score-info">本题共：<span style="color: #007bff; font-weight: bold;"><%= readingQ.getScore() %></span> 分</div>
    </div>

    <!-- 文章内容 -->
    <div class="passage">
        <strong>文章：</strong><br>
        <%= readingQ.getTitle().substring(2, readingQ.getTitle().indexOf("】")) %>
    </div>

    <%-- 解析题目 --%>
    <%
        // 提取问题部分
        String questionPart = readingQ.getTitle().substring(readingQ.getTitle().indexOf("】") + 1);
        // 分割问题
        String[] questions = questionPart.split("\\d+\\.");
        int questionCount = questions.length - 1; // 减去第一个空元素
    %>

    <%-- 显示所有问题 --%>
    <%
        for (int i = 1; i <= questionCount; i++) {
            String questionText = questions[i].trim();
            if (!questionText.isEmpty() && !questionText.startsWith("A")) {
                // 提取问题和选项
                String[] parts = questionText.split("(?=[ABCD]\\s*\\.)");
                String question = parts[0].trim();
                String[] options = new String[4];

                // 提取选项
                for (int j = 0; j < 4 && j + 1 < parts.length; j++) {
                    if (parts[j + 1].startsWith("A")) options[0] = parts[j + 1].trim();
                    if (parts[j + 1].startsWith("B")) options[1] = parts[j + 1].trim();
                    if (parts[j + 1].startsWith("C")) options[2] = parts[j + 1].trim();
                    if (parts[j + 1].startsWith("D")) options[3] = parts[j + 1].trim();
                }
    %>
    <div class="question">
        <div class="question-number">问题 <%= i %></div>
        <div class="question-text"><%= question %></div>
        <div class="options">
            <% if (options[0] != null) { %>
            <div class="option" onclick="selectOption(this, '<%= i %>', 'A')">
                <div class="option-letter">A</div>
                <div><%= options[0].substring(2).trim() %></div>
            </div>
            <% } %>
            <% if (options[1] != null) { %>
            <div class="option" onclick="selectOption(this, '<%= i %>', 'B')">
                <div class="option-letter">B</div>
                <div><%= options[1].substring(2).trim() %></div>
            </div>
            <% } %>
            <% if (options[2] != null) { %>
            <div class="option" onclick="selectOption(this, '<%= i %>', 'C')">
                <div class="option-letter">C</div>
                <div><%= options[2].substring(2).trim() %></div>
            </div>
            <% } %>
            <% if (options[3] != null) { %>
            <div class="option" onclick="selectOption(this, '<%= i %>', 'D')">
                <div class="option-letter">D</div>
                <div><%= options[3].substring(2).trim() %></div>
            </div>
            <% } %>
        </div>
    </div>
    <%
            }
        }
    %>

    <div class="explanation">
        <strong>解析：</strong><br>
        <%= readingQ.getExplanation() %>
    </div>
</div>

<script>
    // 存储用户选择的答案
    const userAnswers = {};

    function selectOption(element, questionNumber, answer) {
        // 移除同一问题的其他选中状态
        const questionDiv = element.closest('.question');
        questionDiv.querySelectorAll('.option').forEach(opt => {
            opt.classList.remove('selected');
        });

        // 添加选中状态
        element.classList.add('selected');

        // 记录答案
        userAnswers[questionNumber] = answer;

        console.log('Question ' + questionNumber + ': ' + answer);
    }

    // 提交答案（示例）
    function submitAnswers() {
        const answers = [];
        for (let q in userAnswers) {
            answers.push('问题 ' + q + ': ' + userAnswers[q]);
        }

        if (answers.length > 0) {
            alert('你的答案：\n' + answers.join('\n'));
        } else {
            alert('请至少选择一个答案！');
        }
    }
</script>
</body>
</html>