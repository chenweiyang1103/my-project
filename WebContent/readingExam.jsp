<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*, java.util.*, com.exam.util.CsrfUtil" %>
<%
    List<Question> readingQuestions = (List<Question>) request.getAttribute("readingQuestions");
    String questionType = (String) request.getAttribute("questionType");
    int totalScore = request.getAttribute("totalScore") != null ? (Integer) request.getAttribute("totalScore") : 25;

    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) {
        response.sendRedirect(request.getContextPath() + "/user?action=login");
        return;
    }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>英语阅读理解 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=100">
    <%@ include file="mathjax.jsp" %>
    <style>
        .reading-container {
            max-width: 900px;
            margin: 0 auto;
            padding: 20px;
        }

        .reading-header {
            text-align: center;
            margin-bottom: 30px;
            padding: 20px;
            background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
            color: white;
            border-radius: 12px;
        }

        .reading-header h1 {
            margin-bottom: 10px;
            font-size: 1.8rem;
        }

        .reading-header .info {
            font-size: 1rem;
            opacity: 0.9;
        }

        .reading-passage {
            background: #f8f9fa;
            padding: 25px;
            border-radius: 12px;
            margin-bottom: 30px;
            line-height: 1.8;
            font-size: 1.1rem;
            border-left: 5px solid #667eea;
        }

        .reading-passage h3 {
            color: #667eea;
            margin-bottom: 15px;
            font-size: 1.2rem;
        }

        .question-section {
            background: white;
            padding: 25px;
            border-radius: 12px;
            margin-bottom: 25px;
            box-shadow: 0 2px 8px rgba(0,0,0,0.1);
            border: 1px solid #e9ecef;
        }

        .question-header {
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 15px;
            padding-bottom: 10px;
            border-bottom: 2px solid #f1f3f4;
        }

        .question-number {
            background: #667eea;
            color: white;
            width: 40px;
            height: 40px;
            border-radius: 50%;
            display: flex;
            align-items: center;
            justify-content: center;
            font-weight: bold;
            font-size: 1.1rem;
        }

        .question-title {
            font-weight: 600;
            font-size: 1.1rem;
            color: #333;
            flex-grow: 1;
            margin-left: 15px;
        }

        .options-container {
            display: grid;
            grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
            gap: 15px;
            margin-top: 20px;
        }

        .option {
            background: #f8f9fa;
            border: 2px solid #e9ecef;
            border-radius: 8px;
            padding: 15px;
            cursor: pointer;
            transition: all 0.3s ease;
            display: flex;
            align-items: flex-start;
        }

        .option:hover {
            border-color: #667eea;
            background: #f0f4ff;
            transform: translateY(-2px);
            box-shadow: 0 4px 12px rgba(102, 126, 234, 0.15);
        }

        .option.selected {
            border-color: #667eea;
            background: #e7efff;
            box-shadow: 0 0 0 3px rgba(102, 126, 234, 0.1);
        }

        .option-letter {
            background: #667eea;
            color: white;
            width: 32px;
            height: 32px;
            border-radius: 50%;
            display: flex;
            align-items: center;
            justify-content: center;
            font-weight: bold;
            margin-right: 12px;
            flex-shrink: 0;
        }

        .option.selected .option-letter {
            background: #4c63d2;
        }

        .option-text {
            font-size: 1rem;
            line-height: 1.5;
        }

        .submit-section {
            text-align: center;
            margin-top: 40px;
            padding: 30px;
            background: #f8f9fa;
            border-radius: 12px;
        }

        .btn-submit {
            background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
            color: white;
            border: none;
            padding: 15px 50px;
            font-size: 1.1rem;
            font-weight: 600;
            border-radius: 8px;
            cursor: pointer;
            transition: all 0.3s ease;
            box-shadow: 0 4px 15px rgba(102, 126, 234, 0.3);
        }

        .btn-submit:hover {
            transform: translateY(-2px);
            box-shadow: 0 6px 20px rgba(102, 126, 234, 0.4);
        }

        .btn-submit:disabled {
            background: #94a3b8;
            cursor: not-allowed;
            box-shadow: none;
        }

        .progress-bar {
            background: #e9ecef;
            height: 8px;
            border-radius: 4px;
            margin: 20px 0;
            overflow: hidden;
        }

        .progress-fill {
            background: linear-gradient(90deg, #667eea, #764ba2);
            height: 100%;
            width: 0%;
            transition: width 0.3s ease;
            border-radius: 4px;
        }

        .required-note {
            color: #e74c3c;
            font-size: 0.9rem;
            margin-top: 10px;
        }

        .footer {
            text-align: center;
            margin-top: 40px;
            padding: 20px;
            color: #6c757d;
        }
    </style>
</head>
<body>
<div class="container">
    <div class="topbar">
        <div class="topbar-left"><span class="logo-text">🎓 考研智能刷题平台</span></div>
        <div class="topbar-right">
            <span class="user-welcome">👋 <%= currentUser.getUsername() %></span>
            <a href="dashboard" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">📊 仪表盘</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
        </div>
    </div>

    <div class="reading-container">
        <div class="reading-header">
            <h1>英语阅读理解</h1>
            <div class="info">
                <p>📚 每篇阅读理解包含5道选择题</p>
                <p>🎯 总分：<%= totalScore %> 分（每题5分）</p>
                <p>⏰ 请在30分钟内完成</p>
            </div>
        </div>

        <!-- 进度条 -->
        <div class="progress-bar">
            <div class="progress-fill" id="progressFill"></div>
        </div>

        <!-- 文章内容 -->
        <%
            if (readingQuestions != null && !readingQuestions.isEmpty()) {
                Question firstQuestion = readingQuestions.get(0);
                String passage = firstQuestion.getTitle();
                int startIndex = passage.indexOf("【") + 2;
                int endIndex = passage.indexOf("】");
                String passageContent = passage.substring(startIndex, endIndex);
        %>
        <div class="reading-passage">
            <h3>📖 阅读文章</h3>
            <%= passageContent %>
        </div>
        <% } %>

        <!-- 问题列表 -->
        <%
            int questionNumber = 1;
            for (Question q : readingQuestions) {
                String title = q.getTitle();
                // 提取问题部分
                String questionText = title.substring(title.indexOf("】") + 1);
                // 找到第一个问题
                int firstQIndex = questionText.indexOf("1.");
                if (firstQIndex >= 0) {
                    questionText = questionText.substring(firstQIndex);
                }
        %>
        <div class="question-section" id="question_<%= questionNumber %>">
            <div class="question-header">
                <div class="question-number"><%= questionNumber %></div>
                <div class="question-title"><%= questionText.substring(0, Math.min(questionText.indexOf("A.") + 2, 100)) %></div>
            </div>

            <div class="options-container">
                <div class="option" onclick="selectOption(this, '<%= q.getId() %>', 'A')">
                    <div class="option-letter">A</div>
                    <div class="option-text"><%= q.getOptionA() %></div>
                </div>
                <div class="option" onclick="selectOption(this, '<%= q.getId() %>', 'B')">
                    <div class="option-letter">B</div>
                    <div class="option-text"><%= q.getOptionB() %></div>
                </div>
                <div class="option" onclick="selectOption(this, '<%= q.getId() %>', 'C')">
                    <div class="option-letter">C</div>
                    <div class="option-text"><%= q.getOptionC() %></div>
                </div>
                <div class="option" onclick="selectOption(this, '<%= q.getId() %>', 'D')">
                    <div class="option-letter">D</div>
                    <div class="option-text"><%= q.getOptionD() %></div>
                </div>
            </div>
        </div>
        <%
                questionNumber++;
            }
        %>

        <!-- 提交区域 -->
        <div class="submit-section">
            <h3 style="margin-bottom: 20px;">📝 提交答案</h3>
            <p class="required-note">⚠️ 请完成所有5道题目才能提交</p>
            <button type="button" class="btn-submit" id="submitBtn" onclick="submitExam()">
                提交答案
            </button>
        </div>
    </div>

    <div class="footer">
        <p>考研智能刷题平台 v3.0 - 专注于考研英语阅读训练</p>
    </div>
</div>

<form id="examForm" method="post" action="reading" style="display: none;">
    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
    <input type="hidden" name="action" value="submitReading">
    <input type="hidden" name="questionId" id="questionId">
    <input type="hidden" name="answer" id="answer">
</form>

<script>
    // 存储用户答案
    const userAnswers = {};
    const totalQuestions = <%= readingQuestions != null ? readingQuestions.size() : 0 %>;

    function selectOption(element, questionId, answer) {
        // 移除同一题目的其他选中状态
        const questionSection = element.closest('.question-section');
        questionSection.querySelectorAll('.option').forEach(opt => {
            opt.classList.remove('selected');
        });

        // 添加选中状态
        element.classList.add('selected');

        // 记录答案
        userAnswers[questionId] = answer;

        // 更新进度条
        updateProgress();

        console.log('Question ' + questionId + ': ' + answer);
    }

    function updateProgress() {
        const answeredCount = Object.keys(userAnswers).length;
        const progress = (answeredCount / totalQuestions) * 100;
        document.getElementById('progressFill').style.width = progress + '%';

        // 如果所有题目都答了，启用提交按钮
        const submitBtn = document.getElementById('submitBtn');
        if (answeredCount === totalQuestions) {
            submitBtn.disabled = false;
            submitBtn.textContent = '提交答案 (' + answeredCount + '/' + totalQuestions + ')';
        } else {
            submitBtn.disabled = true;
            submitBtn.textContent = '请完成所有题目 (' + answeredCount + '/' + totalQuestions + ')';
        }
    }

    function submitExam() {
        // 检查是否所有题目都已回答
        if (Object.keys(userAnswers).length !== totalQuestions) {
            alert('请完成所有题目！');
            return;
        }

        // 构建提交数据
        const formData = new FormData();
        formData.append('_csrf', document.querySelector('input[name="_csrf"]').value);
        formData.append('action', 'submitReading');

        // 添加所有答案
        for (let questionId in userAnswers) {
            formData.append('questionId', questionId);
            formData.append('answer', userAnswers[questionId]);
        }

        // 提交表单
        fetch('reading', {
            method: 'POST',
            body: formData
        })
        .then(response => response.text())
        .then(html => {
            document.open();
            document.write(html);
            document.close();
        })
        .catch(error => {
            console.error('Error:', error);
            alert('提交失败，请重试！');
        });
    }

    // 页面加载时初始化
    document.addEventListener('DOMContentLoaded', function() {
        updateProgress();
    });
</script>
</body>
</html>