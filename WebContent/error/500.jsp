<%@ page contentType="text/html;charset=UTF-8" language="java" isErrorPage="true" %>
<!DOCTYPE html>
   <html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>500 - 服务器错误</title>
    <link rel="stylesheet" href="<%= request.getContextPath() %>/css/style.css?v=17">
</head>
<body>
<div class="error-page">
    <div class="error-card">
        <div class="error-code error-code-500">500</div>
        <div class="error-title">⚠️ 服务器内部错误</div>
        <p class="error-desc">服务器遇到了意外情况，无法完成您的请求。<br>请稍后重试，或联系管理员。</p>
        <div class="error-actions">
            <a href="<%= request.getContextPath() %>/" class="btn-error btn-error-primary">🏠 返回首页</a>
            <a href="javascript:history.back()" class="btn-error btn-error-secondary">← 返回上页</a>
        </div>
    </div>
</div>
</body>
</html>
