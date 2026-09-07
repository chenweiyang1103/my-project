<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.util.CsrfUtil, com.exam.model.User" %>
<%
    String error = (String) request.getAttribute("error");
    String info = (String) request.getAttribute("info");
    String[] topics = (String[]) request.getAttribute("topics");
    User currentUser = (User) session.getAttribute("user");
    String studentName = currentUser != null ? currentUser.getUsername() : "匿名";
    String prefilledTopic = request.getParameter("topic");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>编程题练习 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=18">
    <style>
        .form-panel { max-width: 720px; }
        .form-row label:first-child { width: 130px; }
    </style>
</head>
<body>
<div class="container">
    <div class="header">
        <h1>💻 编程题练习</h1>
        <a href="dashboard" class="btn btn-back">← 仪表盘</a>
    </div>

    <% if (error != null) { %>
    <div class="msg-error">⚠️ <%= error %></div>
    <% } %>
    <% if (info != null) { %>
    <div class="msg-info">✅ <%= info %></div>
    <% } %>

    <div class="panel form-panel">
        <h2>📝 出题设置</h2>
        <p style="color:#94a3b8;margin-bottom:16px;">
            输入知识点，AI 生成编程题，在线编译运行、按测试用例自动判分。生成后可在答题页右上角切换编程语言。生成需要数秒，请耐心等待。
        </p>
        <form action="program" method="post" id="programForm" onsubmit="return startSubmit()">
            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
            <input type="hidden" name="studentName" value="<%= studentName %>">

            <div class="form-row">
                <label>知识点 / 主题：</label>
                <input type="text" name="topic" id="topicInput" placeholder="例如：数组、二叉树、字符串、排序算法" required style="flex:1;"
                    value="<%= prefilledTopic != null ? prefilledTopic.replace("\"", "&quot;") : "" %>">
            </div>
            <div class="topic-suggestions">
                <% if (topics != null) { for (String t : topics) { %>
                <span class="topic-tag" onclick="setTopic('<%= t %>')"><%= t %></span>
                <% }} %>
            </div>

            <div class="form-row" style="margin-top:16px;">
                <label>难度等级：</label>
                <div class="diff-options" style="flex:1;">
                    <div class="diff-option">
                        <input type="radio" name="difficulty" value="1" id="diff1">
                        <label for="diff1">🟢 简单</label>
                    </div>
                    <div class="diff-option">
                        <input type="radio" name="difficulty" value="2" id="diff2" checked>
                        <label for="diff2">🟡 中等</label>
                    </div>
                    <div class="diff-option">
                        <input type="radio" name="difficulty" value="3" id="diff3">
                        <label for="diff3">🔴 困难</label>
                    </div>
                </div>
            </div>

            <div class="form-row">
                <label>编程题数量：</label>
                <select name="programNum" id="programNum" style="flex:1;padding:10px 14px;border:1px solid #e2e8f0;border-radius:8px;font-size:0.9rem;">
                    <option value="0">0 道（不出）</option>
                    <option value="1" selected>1 道</option>
                    <option value="2">2 道</option>
                    <option value="3">3 道</option>
                </select>
            </div>
            <div class="form-row">
                <label>函数题数量：</label>
                <select name="functionNum" id="functionNum" style="flex:1;padding:10px 14px;border:1px solid #e2e8f0;border-radius:8px;font-size:0.9rem;">
                    <option value="0" selected>0 道（不出）</option>
                    <option value="1">1 道</option>
                    <option value="2">2 道</option>
                    <option value="3">3 道</option>
                </select>
                <span style="font-size:0.8rem;color:#94a3b8;">（函数题只需补全函数体，语言同编程题）</span>
            </div>

            <div class="form-actions">
                <button type="submit" class="btn btn-primary btn-large" id="submitBtn">🚀 生成编程题，开始答题</button>
                <a href="dashboard" class="btn-back">← 仪表盘</a>
            </div>
        </form>
    </div>
</div>

<!-- 加载遮罩 -->
<div class="loading-overlay" id="loadingOverlay">
    <div class="loading-box">
        <div class="spinner"></div>
        <p>🤖 AI 正在生成编程题...</p>
        <p style="color:#94a3b8;font-size:13px;">请稍候，这可能需要几秒钟</p>
    </div>
</div>

<script>
function setTopic(t) {
    document.getElementById('topicInput').value = t;
}
function startSubmit() {
    var pn = parseInt(document.getElementById('programNum').value) || 0;
    var fn = parseInt(document.getElementById('functionNum').value) || 0;
    if (pn + fn < 1) {
        alert('编程题和函数题至少选择 1 道才能生成');
        return false;
    }
    document.getElementById('loadingOverlay').style.display = 'flex';
    document.getElementById('submitBtn').disabled = true;
    return true;
}
// 修复浏览器后退时 bfcache 恢复导致遮罩残留
window.addEventListener('pageshow', function(e) {
    if (e.persisted) {
        document.getElementById('loadingOverlay').style.display = 'none';
        var btn = document.getElementById('submitBtn');
        if (btn) btn.disabled = false;
    }
});
document.addEventListener('DOMContentLoaded', function() {
    document.getElementById('loadingOverlay').style.display = 'none';
});
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
