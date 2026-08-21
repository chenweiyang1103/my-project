<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%
    String subjectId = request.getParameter("subjectId");
    String topic = request.getParameter("topic");
    String target = "aiexam";
    if (subjectId != null && !subjectId.isEmpty()) {
        target = "aiexam?subjectId=" + java.net.URLEncoder.encode(subjectId, "UTF-8");
    } else if (topic != null && !topic.isEmpty()) {
        target = "aiexam?topic=" + java.net.URLEncoder.encode(topic, "UTF-8");
    }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>准备刷题 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
    <style>
        .loading-full {
            display: flex;
            flex-direction: column;
            align-items: center;
            justify-content: center;
            min-height: 80vh;
            text-align: center;
        }
        .loading-full .spinner {
            width: 56px; height: 56px;
            border: 4px solid #e2e8f0;
            border-top: 4px solid #6366f1;
            border-radius: 50%;
            animation: spin 0.8s linear infinite;
            margin-bottom: 24px;
        }
        @keyframes spin { to { transform: rotate(360deg); } }
        .loading-full h2 { font-size: 1.3rem; color: #1e293b; margin-bottom: 8px; }
        .loading-full p { color: #94a3b8; font-size: 0.9rem; }
    </style>
</head>
<body>
<div class="container">
    <div class="loading-full">
        <div class="spinner"></div>
        <h2>🤖 AI 正在为你生成题目...</h2>
        <p>正在分析知识点、生成专属试卷，预计需要 3~8 秒</p>
        <p style="margin-top:16px;font-size:0.8rem;color:#cbd5e1;">如果没有自动跳转，<a href="<%= target %>">点此手动跳转</a></p>
    </div>
</div>
<script>
(function() {
    var key = 'loading_done_' + '<%= target %>';
    if (sessionStorage.getItem(key) === '1') {
        // 浏览器后退回来的 → 跳回仪表盘而不是重新出题
        sessionStorage.removeItem(key);
        window.location.replace('dashboard');
        return;
    }
    sessionStorage.setItem(key, '1');
    // 延迟 300ms 后用 replace 跳转（不在历史记录中留下 loading.jsp）
    setTimeout(function() {
        window.location.replace('<%= target %>');
    }, 300);
})();
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
