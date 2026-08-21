<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.User, com.exam.util.CsrfUtil" %>
<%
    User currentUser = (User) session.getAttribute("user");
    String studentName = currentUser != null ? currentUser.getUsername() : "匿名";
    String topic = request.getParameter("topic");
    if (topic == null || topic.trim().isEmpty()) {
        response.sendRedirect(".");
        return;
    }
    topic = topic.trim();
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>选择知识点 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=17">
</head>
<body>
<div class="container">
    <!-- 顶部栏 -->
    <div class="topbar">
        <div class="topbar-left">
            <span class="logo-text">🎓 考研智能刷题平台</span>
        </div>
        <div class="topbar-right">
            <% if (currentUser != null) { %>
                <span class="user-welcome">👋 <%= currentUser.getUsername() %>
                    <% if (currentUser.isAdmin()) { %>
                    <span class="admin-tag">👑 管理员</span>
                    <% } %>
                </span>
                <a href="dashboard" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">📊 仪表盘</a>
                <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
            <% } else { %>
                <a href="user?action=login" class="btn-auth btn-login">🔑 登录</a>
                <a href="user?action=register" class="btn-auth btn-register">📝 注册</a>
            <% } %>
        </div>
    </div>

    <div class="select-page">
        <h1 class="page-title">🎯 选择考察知识点</h1>
        <p class="page-subtitle">AI 将根据您选择的知识点生成专属试卷</p>

        <!-- 已选主题卡片 -->
        <div class="topic-card">
            <div class="topic-card-left">
                <div class="topic-card-icon">📚</div>
                <div>
                    <div class="topic-card-label">主专题</div>
                    <div class="topic-card-name"><%= topic %></div>
                </div>
            </div>
            <a href="." class="btn-back-sm">← 返回重选</a>
        </div>

        <form action="aiexam" method="post" onsubmit="return submitExam()">
            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
            <input type="hidden" name="topic" value="<%= topic %>">
            <input type="hidden" name="subTopics" id="subTopics">

            <!-- AI分析加载中 -->
            <div id="topicLoading" class="topic-loading">
                <div class="spinner"></div>
                <p>🤖 AI 正在分析「<%= topic %>」的知识点...</p>
            </div>

            <!-- 错误提示 -->
            <div class="msg-error" id="topicError" style="display:none; margin-bottom:24px;"></div>

            <!-- 子知识点选择面板 -->
            <div class="subtopic-panel" id="subtopicArea" style="display:none;">
                <div class="subtopic-panel-head">📌 选择要考察的具体知识点</div>
                <p class="subtopic-panel-hint">默认全选，取消勾选可排除不需要的知识点</p>
                <div class="subtopic-list" id="subtopicList"></div>
            </div>

            <!-- 出题参数面板 -->
            <div class="options-panel" id="examOptions" style="display:none;">
                <div class="options-panel-head">⚙️ 出题设置</div>
                <div class="options-grid">
                    <div class="opt-item">
                        <span class="opt-label">难度</span>
                        <select name="difficulty">
                            <option value="1">🟢 简单</option>
                            <option value="2" selected>🟡 中等</option>
                            <option value="3">🔴 困难</option>
                        </select>
                    </div>
                    <div class="opt-item">
                        <span class="opt-label">单选</span>
                        <div class="stepper-group">
                            <button type="button" class="stepper-btn" onclick="stepper('singleNum',-1,20)">−</button>
                            <span class="stepper-val" id="singleNum_v">1</span>
                            <button type="button" class="stepper-btn" onclick="stepper('singleNum',1,20)">+</button>
                        </div>
                        <input type="hidden" name="singleNum" id="singleNum" value="1">
                    </div>
                    <div class="opt-item">
                        <span class="opt-label">判断</span>
                        <div class="stepper-group">
                            <button type="button" class="stepper-btn" onclick="stepper('judgeNum',-1,20)">−</button>
                            <span class="stepper-val" id="judgeNum_v">1</span>
                            <button type="button" class="stepper-btn" onclick="stepper('judgeNum',1,20)">+</button>
                        </div>
                        <input type="hidden" name="judgeNum" id="judgeNum" value="1">
                    </div>
                    <div class="opt-item">
                        <span class="opt-label">填空</span>
                        <div class="stepper-group">
                            <button type="button" class="stepper-btn" onclick="stepper('fillNum',-1,10)">−</button>
                            <span class="stepper-val" id="fillNum_v">0</span>
                            <button type="button" class="stepper-btn" onclick="stepper('fillNum',1,10)">+</button>
                        </div>
                        <input type="hidden" name="fillNum" id="fillNum" value="0">
                    </div>
                    <label class="opt-save-db">
                        <input type="checkbox" name="saveToDB"> 保存到题库
                    </label>
                </div>
            </div>

            <!-- 提交按钮 - 居中 -->
            <div class="submit-area" id="submitRow" style="display:none;">
                <button type="submit" class="btn-generate" id="submitBtn">
                    🚀 AI 生成试卷
                </button>
            </div>
        </form>
    </div>
</div>

<!-- 加载遮罩 -->
<div class="loading-overlay" id="loadingOverlay">
    <div class="loading-box">
        <div class="spinner"></div>
        <p>🤖 AI 正在生成题目...</p>
        <p style="color:#94a3b8;font-size:13px;">请稍候，这可能需要几秒钟</p>
    </div>
</div>

<script>
// 页面加载时自动分析知识点
(function() {
    var topic = '<%= topic %>';
    var csrf = document.querySelector('[name="_csrf"]').value;
    var xhr = new XMLHttpRequest();
    xhr.open('POST', 'ai-topics', true);
    xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
    xhr.setRequestHeader('X-Requested-With', 'XMLHttpRequest');
    xhr.onload = function() {
        document.getElementById('topicLoading').style.display = 'none';
        if (xhr.status === 401) {
            try { var r = JSON.parse(xhr.responseText); location.href = r.redirect; } catch(e) { location.href = 'user?action=login'; }
            return;
        }
        if (xhr.status === 200) {
            try {
                var resp = JSON.parse(xhr.responseText);
                if (resp.ok && resp.topics.length > 0) {
                    showSubTopics(resp.topics);
                    return;
                }
            } catch(e) {}
        }
        // 失败：仍然显示选项
        showFallback();
    };
    xhr.onerror = function() {
        showFallback();
    };
    xhr.send('_csrf=' + encodeURIComponent(csrf) + '&topic=' + encodeURIComponent(topic));

    function showFallback() {
        document.getElementById('topicLoading').style.display = 'none';
        var err = document.getElementById('topicError');
        err.textContent = '⚠️ AI 分析知识点失败，您可以跳过此步骤直接生成试卷';
        err.style.display = 'block';
        document.getElementById('examOptions').style.display = 'block';
        document.getElementById('submitRow').style.display = 'flex';
    }
})();

function showSubTopics(topics) {
    var list = document.getElementById('subtopicList');
    var html = '';
    topics.forEach(function(t, i) {
        var num = i + 1;
        html += '<label class="subtopic-chip">'
            + '<span class="chip-num">' + num + '</span>'
            + '<span class="chip-text">' + t + '</span>'
            + '<span class="chip-check">✓</span>'
            + '<input type="checkbox" value="' + t.replace(/"/g, '&quot;') + '" checked>'
            + '</label>';
    });
    list.innerHTML = html;
    document.getElementById('subtopicArea').style.display = 'block';
    document.getElementById('examOptions').style.display = 'block';
    document.getElementById('submitRow').style.display = 'flex';
}

function stepper(id, delta, max) {
    var input = document.getElementById(id);
    var val = parseInt(input.value) || 0;
    val = Math.max(0, Math.min(max, val + delta));
    input.value = val;
    document.getElementById(id + '_v').textContent = val;
}

function submitExam() {
    var sn = parseInt(document.getElementById('singleNum').value) || 0;
    var jn = parseInt(document.getElementById('judgeNum').value) || 0;
    var fn = parseInt(document.getElementById('fillNum').value) || 0;
    if (sn + jn + fn === 0) {
        alert('请至少选择一道题目');
        return false;
    }
    // 收集选中的子知识点
    var checks = document.querySelectorAll('#subtopicList input:checked');
    var selected = [];
    checks.forEach(function(c) { selected.push(c.value); });
    document.getElementById('subTopics').value = selected.join(',');
    document.getElementById('loadingOverlay').style.display = 'flex';
    document.getElementById('submitBtn').disabled = true;
    return true;
}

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
