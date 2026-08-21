<%@ page contentType="text/html;charset=UTF-8" language="java" isErrorPage="true" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>404 - 页面未找到</title>
    <link rel="stylesheet" href="<%= request.getContextPath() %>/css/style.css?v=17">
</head>
<body>
<div class="error-page">
    <div class="error-card">
        <div class="error-code">404</div>
        <div class="error-title">🔍 页面未找到</div>
        <p class="error-desc">您访问的页面不存在或已被移除。<br>请检查 URL 是否正确。</p>
        <div class="error-actions">
            <a href="<%= request.getContextPath() %>/" class="btn-error btn-error-primary">🏠 返回首页</a>
            <a href="javascript:history.back()" class="btn-error btn-error-secondary">← 返回上页</a>
        </div>
    </div>
</div>
</body>
</html>
