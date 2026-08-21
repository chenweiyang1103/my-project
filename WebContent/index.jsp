<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.User, com.exam.service.AIService" %>
<%
    User currentUser = (User) session.getAttribute("user");
    // 已登录且不是浏览模式 → 直接进仪表盘
    String browse = request.getParameter("browse");
    if (currentUser != null && !"1".equals(browse)) {
        response.sendRedirect(request.getContextPath() + "/dashboard");
        return;
    }
    String[] topics = AIService.getTopicSuggestions();
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>考研智能刷题平台 — AI 出题 · 真题模拟 · 智能批改</title>
    <link rel="stylesheet" href="css/style.css?v=99">
    <style>
        .course-browser { background:#fff; border-radius:12px; padding:20px 24px; margin-bottom:24px; box-shadow:0 1px 3px rgba(0,0,0,0.06); }
        .course-loading { color:#94a3b8; font-size:0.9rem; text-align:center; padding:16px; }
        .course-group { margin-bottom:12px; }
        .course-group-head { font-weight:700; font-size:1rem; color:#1e293b; padding:10px 0; border-bottom:1px solid #f1f5f9; display:flex; align-items:center; gap:8px; }
        .course-group-body { padding-left:16px; }
        .course-unit { display:flex; align-items:center; gap:8px; padding:8px 0; flex-wrap:wrap; }
        .course-unit-name { font-weight:600; font-size:0.9rem; color:#334155; }
        .course-unit-link { font-size:0.78rem; color:#6366f1; text-decoration:none; }
        .course-kps { display:flex; flex-wrap:wrap; gap:6px; padding:2px 0 10px 24px; }
        .course-kp { display:inline-block; padding:3px 12px; background:#f1f5f9; border-radius:14px; font-size:0.78rem; color:#475569; text-decoration:none; transition:all 0.15s; }
        .course-kp:hover { background:#e2e8f0; color:#1e293b; }
    </style>
</head>
<body>
<div class="container">
    <!-- 顶部导航 -->
    <div class="topbar">
        <div class="topbar-left">
            <span class="logo-text">🎓 考研智能刷题平台</span>
        </div>
        <div class="topbar-right">
            <% if (currentUser != null) { %>
                <span class="user-welcome">👋 <%= currentUser.getUsername() %></span>
                <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
            <% } else { %>
                <a href="user?action=login" class="btn-auth btn-login">🔑 登录</a>
                <a href="user?action=register" class="btn-auth btn-register">📝 注册</a>
            <% } %>
            <button class="btn-settings" onclick="openSettings()" title="高级设置">⚙️</button>
        </div>
    </div>

    <!-- 主宣传区 -->
    <div class="hero">
        <div class="hero-icon">🎯</div>
        <h1>考研刷题，用 AI 更高效</h1>
        <p class="hero-desc">
            上传历年真题 → AI 分析考点结构 → 生成无限变式卷<br>
            智能批改填空 + 解答题，错题自动归类，薄弱知识点一目了然
        </p>

        <div class="hero-form">
            <div class="hero-input-row">
                <input type="text" id="topicInput" class="hero-input"
                    placeholder="试试输入知识点：高等数学、数据结构、英语阅读..." autocomplete="off"
                    onkeydown="if(event.key==='Enter') goSelectTopics()">
                <button type="button" class="btn hero-analyze-btn" id="analyzeBtn" onclick="goSelectTopics()">🔍 AI 出题</button>
                <button type="button" class="btn hero-direct-btn" id="directBtn" onclick="goDirectExam()">⚡ 直接开刷</button>
            </div>
            <div class="topic-suggestions">
                <% if (topics != null) { for (String t : topics) { %>
                <span class="topic-tag" onclick="setTopic('<%= t %>')"><%= t %></span>
                <% }} %>
            </div>
        </div>
    </div>

    <!-- 核心功能 -->
    <div class="section-title">💡 核心功能</div>
    <div class="feature-grid">
<%-- 生成功能链接：已登录直接跳转，未登录走登录页带 redirect --%>
<%
    String loginPrefix = "user?action=login&redirect=";
    String[] featUrls = {"/material", "/material", "/wrong", "/dashboard"};
    String[][] featCards = {
        {"🎯", "真题变式模拟", "上传一份真题，AI 生成 N 份同考点新卷"},
        {"📄", "教案/笔记出题", "上传复习资料，AI 提取知识点出题"},
        {"📝", "错题本", "自动收集错题，按知识点分类复习"},
        {"📊", "仪表盘", "查看刷题量、正确率与打卡热力图"},
    };
    for (int fi = 0; fi < featCards.length; fi++) {
        String href;
        if (currentUser != null) {
            href = featUrls[fi];
        } else {
            href = loginPrefix + java.net.URLEncoder.encode(featUrls[fi], "UTF-8");
        }
%>
        <a href="<%= href %>" class="feature-card">
            <span class="feature-icon"><%= featCards[fi][0] %></span>
            <span class="feature-name"><%= featCards[fi][1] %></span>
            <span class="feature-desc"><%= featCards[fi][2] %></span>
        </a>
<%  } %>
    </div>

    <div class="footer">
        <p>考研智能刷题平台 v3.0 | JSP + Servlet + MySQL + AI</p>
    </div>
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
function setTopic(t) { document.getElementById('topicInput').value = t; document.getElementById('topicInput').focus(); }
function goSelectTopics() {
    var t = document.getElementById('topicInput').value.trim();
    if (!t) { alert('请先输入知识点'); return; }
    location.href = 'user?action=login&redirect=' + encodeURIComponent('/select-topics?topic=' + encodeURIComponent(t));
}
function goDirectExam() {
    var t = document.getElementById('topicInput').value.trim();
    if (!t) { alert('请先输入知识点'); return; }
    location.href = 'user?action=login&redirect=' + encodeURIComponent('/aiexam?topic=' + encodeURIComponent(t));
}
function openSettings() { document.getElementById('settingsOverlay').style.display = 'flex'; }
function closeSettings() { document.getElementById('settingsOverlay').style.display = 'none'; }
function setPref(key, val) { localStorage.setItem(key, val); applyPrefs(); }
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
</body>
</html>
