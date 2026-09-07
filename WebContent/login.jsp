<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%
    // 如果已登录，跳转到 redirect 参数指定的页面（如果有），否则回首页
    if (session.getAttribute("user") != null) {
        String redirect = request.getParameter("redirect");
        if (redirect != null && !redirect.isEmpty()) {
            response.sendRedirect(request.getContextPath() + redirect);
        } else {
            response.sendRedirect(request.getContextPath() + "/");
        }
        return;
    }
    String error = (String) request.getAttribute("error");
    String username = (String) request.getAttribute("username");
    String redirect = request.getParameter("redirect");
    String expired = request.getParameter("expired");
    String formAction = "user?action=login";
    if (redirect != null && !redirect.isEmpty()) {
        formAction = "user?action=login&redirect=" + java.net.URLEncoder.encode(redirect, "UTF-8");
    }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>登录 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
</head>
<body>
<div class="auth-page">
    <div class="auth-card">
        <div class="auth-card-header">
            <div class="icon-circle">🔑</div>
            <h2>欢迎回来</h2>
            <p>登录以继续你的考研备战之旅</p>
        </div>

        <% if ("1".equals(expired)) { %>
        <div class="auth-error auth-error-warning">
            ⏰ 会话已过期，请重新登录
        </div>
        <% } %>
        <% if (error != null) { %>
        <div class="auth-error">⚠ <%= error %></div>
        <% } %>

        <form action="<%= formAction %>" method="post" autocomplete="off">
            <% if (redirect != null && !redirect.isEmpty()) { %>
            <input type="hidden" name="redirect" value="<%= redirect %>">
            <% } %>
            <div class="auth-input-group">
                <span class="input-icon">👤</span>
                <input type="text" id="username" name="username"
                       placeholder="请输入用户名"
                       value="<%= username != null ? username : "" %>"
                       required autofocus>
            </div>
            <div class="auth-input-group">
                <span class="input-icon">🔒</span>
                <input type="password" id="password" name="password"
                       placeholder="请输入密码" required>
            </div>
            <label style="display:flex;align-items:center;gap:8px;margin:14px 0 2px;font-size:0.9rem;color:#64748b;cursor:pointer;user-select:none;">
                <input type="checkbox" name="remember" id="remember" style="accent-color:#6366f1;width:15px;height:15px;cursor:pointer;">
                记住我（下次自动登录）
            </label>
            <button type="submit" class="auth-btn auth-btn-primary">登 录</button>
        </form>

        <div class="auth-footer">
            <p>还没有账号？<a href="user?action=register<%= redirect != null && !redirect.isEmpty() ? "&redirect=" + java.net.URLEncoder.encode(redirect, "UTF-8") : "" %>">立即注册 →</a></p>
        </div>
    </div>
</div>
<div class="auth-back">
    <a href=".">← 返回首页</a>
    <span style="margin: 0 12px; color: #cbd5e1;">|</span>
    <a href="javascript:void(0)" onclick="openSettings()" style="cursor:pointer;">⚙️ 高级设置</a>
</div>

<!-- 设置弹窗 -->
<div class="settings-overlay" id="settingsOverlay" onclick="closeSettings()">
    <div class="settings-modal" onclick="event.stopPropagation()">
        <div class="settings-head">
            <span>⚙️ 高级设置</span>
            <button class="settings-close" onclick="closeSettings()">✕</button>
        </div>
        <div class="settings-body">
            <div class="settings-row">
                <span class="settings-label">主题</span>
                <div class="settings-options">
                    <button class="adv-btn active" data-theme="light" onclick="setPref('theme','light')" id="tLight">☀️ 浅色</button>
                    <button class="adv-btn" data-theme="dark" onclick="setPref('theme','dark')" id="tDark">🌙 深色</button>
                </div>
            </div>
            <div class="settings-row">
                <span class="settings-label">字号</span>
                <div class="settings-options">
                    <button class="adv-btn active" data-font="m" onclick="setPref('font','m')" id="fM">中</button>
                    <button class="adv-btn" data-font="l" onclick="setPref('font','l')" id="fL">大</button>
                </div>
            </div>
        </div>
    </div>
</div>

<script>
function openSettings() {
    document.getElementById('settingsOverlay').style.display = 'flex';
}
function closeSettings() {
    document.getElementById('settingsOverlay').style.display = 'none';
}
function setPref(key, val) {
    localStorage.setItem(key, val);
    applyPrefs();
}
function applyPrefs() {
    var theme = localStorage.getItem('theme') || 'light';
    var font = localStorage.getItem('font') || 'm';
    document.documentElement.className = 'theme-' + theme + ' font-' + font;
    document.querySelectorAll('.adv-btn').forEach(function(b) {
        var active = (b.dataset.theme === theme && theme) || (b.dataset.font === font && font);
        b.classList.toggle('active', active);
    });
}
applyPrefs();
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
