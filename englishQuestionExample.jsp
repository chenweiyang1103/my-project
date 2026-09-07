<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*, java.util.*" %>
<%
    Question question = (Question) request.getAttribute("question");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>英语题型示例</title>
    <style>
        .english-types {
            max-width: 800px;
            margin: 0 auto;
            padding: 20px;
        }

        .question-card {
            background: #fff;
            border-radius: 12px;
            padding: 24px;
            margin-bottom: 24px;
            box-shadow: 0 2px 8px rgba(0,0,0,0.1);
        }

        .question-header {
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 16px;
        }

        .question-title {
            font-size: 1.1rem;
            line-height: 1.6;
        }

        .type-badge {
            padding: 4px 12px;
            border-radius: 20px;
            font-size: 0.85rem;
            font-weight: 600;
            color: white;
        }

        .badge-reading { background: #3b82f6; }
        .badge-word-fill { background: #10b981; }
        .badge-translation { background: #f59e0b; }
        .badge-writing { background: #8b5cf6; }

        .reading-passage {
            background: #f3f4f6;
            padding: 16px;
            border-radius: 8px;
            margin-bottom: 16px;
            font-size: 1rem;
            line-height: 1.8;
        }

        .reading-question {
            background: #fff;
            padding: 12px;
            border-radius: 8px;
            margin-bottom: 12px;
            border: 1px solid #e5e7eb;
        }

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

        .word-blank {
            display: inline-block;
            width: 150px;
            min-width: 100px;
            height: 36px;
            border-bottom: 2px solid #3b82f6;
            vertical-align: middle;
            margin: 0 8px;
        }

        .translation-hint {
            background: #fef3c7;
            padding: 12px;
            border-radius: 8px;
            margin-bottom: 16px;
            color: #92400e;
        }

        .writing-input {
            width: 100%;
            min-height: 200px;
            padding: 16px;
            border: 1px solid #e5e7eb;
            border-radius: 8px;
            font-size: 1rem;
            resize: vertical;
        }
    </style>
</head>
<body>
<div class="english-types">
    <% if (question != null) { %>
        <div class="question-card">
            <div class="question-header">
                <div>
                    <span class="type-badge <%= question.getEnglishTypeBadge() %>">
                        <%= question.getEnglishTypeName() %>
                    </span>
                    <span style="color: #6b7280; font-size: 0.9rem; margin-left: 8px;">
                        <%= question.getScore() %>分
                    </span>
                </div>
            </div>

            <div class="question-title">
                <%= question.getTitleHtml() %>
            </div>

            <%-- 阅读理解特化处理 --%>
            <% if (question.isReadingComprehension()) { %>
                <div class="reading-passage">
                    <%= question.getReadingPassage() %>
                </div>
                <div class="reading-questions">
                    <% for (String q : question.getReadingQuestions()) { %>
                        <div class="reading-question">
                            <%= q %>
                        </div>
                    <% } %>
                </div>
                <div class="reading-options">
                    <p style="font-weight: 600; margin-bottom: 8px;">请选择正确答案：</p>
                    <% String[] labels = {"A","B","C","D"};
                       String[] opts = {question.getOptionA(), question.getOptionB(), question.getOptionC(), question.getOptionD()};
                       for (int i = 0; i < 4; i++) {
                           if (opts[i] != null && !opts[i].isEmpty()) { %>
                        <div style="display: flex; align-items: center; margin-bottom: 8px;">
                            <span style="width: 32px; height: 32px; display: flex; align-items: center; justify-content: center; border-radius: 50%; background: #e5e7eb; margin-right: 12px; font-weight: 700;">
                                <%= labels[i] %>
                            </span>
                            <%= opts[i] %>
                        </div>
                    <% }} %>
                </div>
            <% } %>

            <%-- 选词填空特化处理 --%>
            <% if (question.isWordCompletion()) { %>
                <div style="margin-bottom: 16px;">
                    <p style="font-weight: 600; margin-bottom: 8px;">选项：</p>
                    <div class="word-options">
                        <% for (String opt : question.getWordOptions()) { %>
                            <div class="word-option">
                                <%= opt %>
                            </div>
                        <% } %>
                    </div>
                </div>
                <div>
                    <p style="font-weight: 600; margin-bottom: 8px;">请在横线上填入合适的选项：</p>
                    <div style="line-height: 2.5;">
                        <% String[] blanks = question.getTitle().split("\\s*_____\\s*");
                           for (int i = 0; i < blanks.length; i++) { %>
                        <%= blanks[i] %>
                        <% if (i < blanks.length - 1) { %>
                            <span class="word-blank"></span>
                        <% } %>
                    <% } %>
                    </div>
                </div>
            <% } %>

            <%-- 翻译特化处理 --%>
            <% if (question.isTranslation()) { %>
                <div class="translation-hint">
                    <%= question.getTranslationHint() %>
                </div>
                <textarea class="writing-input" placeholder="请输入你的翻译答案..."></textarea>
            <% } %>

            <%-- 写作特化处理 --%>
            <% if (question.isWriting()) { %>
                <div style="margin-bottom: 16px;">
                    <p style="font-weight: 600;">写作要求：</p>
                    <p><%= question.getTitle() %></p>
                </div>
                <textarea class="writing-input" placeholder="请开始你的写作..."></textarea>
            <% } %>
        </div>
    <% } else { %>
        <div class="question-card">
            <p style="text-align: center; color: #6b7280;">请选择一个英语题型查看示例</p>
        </div>
    <% } %>
</div>
</body>
</html>