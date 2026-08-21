<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%
    if (session.getAttribute("user") != null) {
        response.sendRedirect(request.getContextPath() + "/");
        return;
    }
    String error = (String) request.getAttribute("error");
    String username = (String) request.getAttribute("username");
    String redirect = request.getParameter("redirect");
    String formAction = "user?action=register";
    if (redirect != null && !redirect.isEmpty()) {
        formAction = "user?action=register&redirect=" + java.net.URLEncoder.encode(redirect, "UTF-8");
    }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>注册 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
</head>
<body>
<div class="auth-page">
    <div class="auth-card">
        <div class="auth-card-header">
            <div class="icon-circle">📝</div>
            <h2>创建账号</h2>
            <p>注册后即可使用完整功能</p>
        </div>

        <% if (error != null) { %>
        <div class="auth-error">⚠ <%= error %></div>
        <% } %>

        <form action="<%= formAction %>" method="post" autocomplete="off" id="registerForm">
            <% if (redirect != null && !redirect.isEmpty()) { %>
            <input type="hidden" name="redirect" value="<%= redirect %>">
            <% } %>
            <div class="auth-input-group">
                <span class="input-icon">👤</span>
                <input type="text" id="username" name="username"
                       placeholder="请输入用户名（2-20个字符）"
                       value="<%= username != null ? username : "" %>"
                       minlength="2" maxlength="20" required autofocus>
            </div>
            <div class="auth-input-group">
                <span class="input-icon">🔒</span>
                <input type="password" id="password" name="password"
                       placeholder="请输入密码（至少6位）"
                       minlength="6" required
                       oninput="updateStrength(this.value)">
            </div>
            <div class="auth-input-group">
                <span class="input-icon">🔐</span>
                <input type="password" id="confirmPassword" name="confirmPassword"
                       placeholder="请再次输入密码" minlength="6" required>
            </div>

            <!-- 密码强度指示器 -->
            <div class="pw-strength" id="pwStrength">
                <span class="bar" id="bar1"></span>
                <span class="bar" id="bar2"></span>
                <span class="bar" id="bar3"></span>
                <span class="bar" id="bar4"></span>
            </div>

            <div class="auth-agreement" style="margin-top: 12px;">
                <input type="checkbox" id="agree" required>
                <label for="agree">我已阅读并同意《用户服务协议》</label>
            </div>

            <button type="submit" class="auth-btn auth-btn-register">注 册</button>
        </form>

        <div class="auth-footer">
            <p>已有账号？<a href="user?action=login<%= redirect != null && !redirect.isEmpty() ? "&redirect=" + java.net.URLEncoder.encode(redirect, "UTF-8") : "" %>">立即登录 →</a></p>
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
<script>
    // 密码强度实时检测
    function updateStrength(pw) {
        var bars = [
            document.getElementById('bar1'),
            document.getElementById('bar2'),
            document.getElementById('bar3'),
            document.getElementById('bar4')
        ];
        // 清除
        bars.forEach(function(b) { b.className = 'bar'; });

        if (pw.length === 0) return;

        var score = 0;
        if (pw.length >= 6)  score++;
        if (pw.length >= 10) score++;
        if (/[a-z]/.test(pw) && /[A-Z]/.test(pw)) score++;
        if (/\d/.test(pw)) score++;
        if (/[^a-zA-Z0-9]/.test(pw)) score++;

        var level = score <= 1 ? 1 : (score <= 2 ? 2 : (score <= 3 ? 3 : 4));
        var cls = score <= 1 ? 'weak' : (score <= 2 ? 'medium' : 'strong');

        for (var i = 0; i < level; i++) {
            bars[i].className = 'bar ' + cls;
        }
    }

    // 前端确认密码校验
    document.getElementById('registerForm').addEventListener('submit', function(e) {
        var pw = document.getElementById('password').value;
        var cpw = document.getElementById('confirmPassword').value;
        if (pw !== cpw) {
            e.preventDefault();
            alert('两次输入的密码不一致，请检查！');
        }
    });
</script>
</body>
</html>
