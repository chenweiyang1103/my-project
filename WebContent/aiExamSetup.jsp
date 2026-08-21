<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.util.CsrfUtil, com.exam.model.User" %>
<%
    String error = (String) request.getAttribute("error");
    String info = (String) request.getAttribute("info");
    String[] topics = (String[]) request.getAttribute("topics");
    User currentUser = (User) session.getAttribute("user");
    String studentName = currentUser != null ? currentUser.getUsername() : "匿名";
    // 从 URL 参数或 request 属性预填知识点（首页"直接出题" / 仪表盘"刷题"跳转过来）
    String prefilledTopic = request.getParameter("topic");
    Object prefilledTopicAttr = request.getAttribute("prefilledTopic");
    if (prefilledTopicAttr != null && !prefilledTopicAttr.toString().isEmpty()) {
        prefilledTopic = prefilledTopicAttr.toString();
    }
    Integer prefilledSubjectId = (Integer) request.getAttribute("prefilledSubjectId");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>AI 智能出题 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=17">
</head>
<body>
<div class="container">
    <div class="header">
        <h1>🤖 AI 智能出题</h1>
        <a href="dashboard" class="btn btn-back">← 仪表盘</a>
    </div>

    <% if (error != null) { %>
    <div class="msg-error">⚠️ <%= error %></div>
    <% } %>
    <% if (info != null) { %>
    <div class="msg-info">✅ <%= info %></div>
    <% } %>

    <div class="panel form-panel">
        <h2>📝 AI 出题设置</h2>
        <p style="color:#94a3b8;margin-bottom:16px;">
            指定主题和难度，AI 将自动生成专属试卷。生成需要 3~8 秒，请耐心等待。
        </p>
        <form action="aiexam" method="post" id="aiForm" onsubmit="return startSubmit()">
            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">

            <input type="hidden" name="studentName" value="<%= studentName %>">
            <div class="form-row">
                <label>考生：</label>
                <span style="color:#6366f1;font-weight:600;">👤 <%= studentName %></span>
            </div>

            <!-- 科目选择（考研场景） -->
            <div class="form-row">
                <label>选择科目：</label>
                <select id="subjectSelect" style="flex:1;padding:10px 14px;border:1px solid #e2e8f0;border-radius:8px;font-size:0.9rem;" onchange="onSubjectChange()">
                    <option value="">-- 自由输入知识点（不限科目）--</option>
                </select>
            </div>
            <div id="kpPanel" style="display:none;margin-bottom:8px;">
                <div style="font-size:0.85rem;color:#64748b;margin-bottom:6px;">📌 选择要考察的知识点章节（可多选）：</div>
                <div id="kpCheckboxes" style="display:flex;flex-wrap:wrap;gap:6px;"></div>
            </div>

            <div class="form-row">
                <label>知识点 / 主题：</label>
                <input type="text" name="topic" id="topicInput" placeholder="例如：Java 基础、计算机网络、数据结构" required style="flex:1;"
                    value="<%= prefilledTopic != null ? prefilledTopic.replace("\"", "&quot;") : "" %>">
            </div>
            <div class="topic-suggestions">
                <% if (topics != null) { for (String t : topics) { %>
                <span class="topic-tag" onclick="setTopic('<%= t %>')"><%= t %></span>
                <% }} %>
            </div>

            <!-- AI 知识点分析 -->
            <div class="form-row" style="margin-top:8px;">
                <label></label>
                <button type="button" class="btn btn-secondary" id="analyzeBtn" onclick="analyzeTopics()"
                    style="padding:8px 18px;font-size:0.85rem;">🔍 AI 分析知识点</button>
                <span id="analyzeLoading" style="display:none;color:#94a3b8;font-size:0.8rem;">⏳ 正在分析...</span>
            </div>
            <div id="subtopicPanel" style="display:none;margin-bottom:12px;">
                <div style="font-size:0.85rem;font-weight:600;color:#475569;margin-bottom:6px;">📌 AI 识别到的子知识点（可取消勾选）</div>
                <div id="subtopicList" style="display:flex;flex-wrap:wrap;gap:6px;"></div>
                <input type="hidden" name="subTopics" id="subTopicsField">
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
                <label>单选题数量：</label>
                <button type="button" class="stepper-btn" onclick="stepper('singleNum', -1, 20)">−</button>
                <span class="stepper-val" id="singleNum_v">1</span>
                <button type="button" class="stepper-btn" onclick="stepper('singleNum', 1, 20)">+</button>
                <input type="hidden" name="singleNum" id="singleNum" value="1">
                <span class="hint">（0 表示不生成单选题）</span>
            </div>

            <div class="form-row">
                <label>判断题数量：</label>
                <button type="button" class="stepper-btn" onclick="stepper('judgeNum', -1, 20)">−</button>
                <span class="stepper-val" id="judgeNum_v">1</span>
                <button type="button" class="stepper-btn" onclick="stepper('judgeNum', 1, 20)">+</button>
                <input type="hidden" name="judgeNum" id="judgeNum" value="1">
                <span class="hint">（0 表示不生成判断题）</span>
            </div>

            <div class="form-row">
                <label>填空题数量：</label>
                <button type="button" class="stepper-btn" onclick="stepper('fillNum', -1, 10)">−</button>
                <span class="stepper-val" id="fillNum_v">0</span>
                <button type="button" class="stepper-btn" onclick="stepper('fillNum', 1, 10)">+</button>
                <input type="hidden" name="fillNum" id="fillNum" value="0">
                <span class="hint">（0 表示不生成填空题，非数学类填空题由 AI 批改）</span>
            </div>

            <div class="form-actions">
                <button type="submit" class="btn btn-primary btn-large" id="submitBtn">🚀 AI 生成试卷，开始考试</button>
                <a href="dashboard" class="btn-back">← 仪表盘</a>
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
</div>

<script>
// ===== AI 知识点分析 =====
function analyzeTopics() {
    var topic = document.getElementById('topicInput').value.trim();
    if (!topic) { alert('请先输入知识点/主题'); return; }

    var btn = document.getElementById('analyzeBtn');
    var loading = document.getElementById('analyzeLoading');
    var panel = document.getElementById('subtopicPanel');
    var list = document.getElementById('subtopicList');

    btn.disabled = true;
    loading.style.display = 'inline';
    panel.style.display = 'none';

    var csrf = document.querySelector('[name="_csrf"]').value;
    var xhr = new XMLHttpRequest();
    xhr.open('POST', 'ai-topics', true);
    xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
    xhr.onload = function() {
        btn.disabled = false;
        loading.style.display = 'none';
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
        alert('AI 分析失败，请手动输入知识点');
    };
    xhr.onerror = function() { btn.disabled = false; loading.style.display = 'none'; alert('网络错误，请重试'); };
    xhr.send('_csrf=' + encodeURIComponent(csrf) + '&topic=' + encodeURIComponent(topic));
}

function showSubTopics(topics) {
    var list = document.getElementById('subtopicList');
    var html = '';
    topics.forEach(function(t, i) {
        var num = i + 1;
        html += '<label style="cursor:pointer;display:inline-flex;align-items:center;gap:4px;padding:5px 12px;background:#f1f5f9;border:2px solid #e2e8f0;border-radius:16px;font-size:0.83rem;transition:all 0.15s;" onmouseover="this.style.borderColor=\'#6366f1\'" onmouseout="if(!this.querySelector(\'input\').checked)this.style.borderColor=\'#e2e8f0\'">'
            + '<span style="color:#94a3b8;font-size:0.7rem;">' + num + '</span>'
            + '<span>' + t + '</span>'
            + '<input type="checkbox" value="' + t.replace(/"/g, '&quot;') + '" checked onchange="updateSubTopics()" style="accent-color:#6366f1;">'
            + '</label>';
    });
    list.innerHTML = html;
    document.getElementById('subtopicPanel').style.display = 'block';
    updateSubTopics();
}

function updateSubTopics() {
    var checks = document.querySelectorAll('#subtopicList input:checked');
    var selected = [];
    checks.forEach(function(c) { selected.push(c.value); });
    document.getElementById('subTopicsField').value = selected.join(',');
}

// ===== 加载科目和知识点 =====
var subjectData = [];

(function loadSubjects() {
    var xhr = new XMLHttpRequest();
    xhr.open('GET', 'goals?action=api', true);
    xhr.onload = function() {
        if (xhr.status === 200) {
            try {
                var data = JSON.parse(xhr.responseText);
                if (data.subjects && data.subjects.length > 0) {
                    subjectData = data.subjects;
                    var sel = document.getElementById('subjectSelect');
                    data.subjects.forEach(function(s) {
                        var opt = document.createElement('option');
                        opt.value = s.id;
                        opt.textContent = s.icon + ' ' + s.name;
                        sel.appendChild(opt);
                    });
                    // 从仪表盘/目标页"刷题"跳转过来：预选该科目并展示其知识点
                    var pfSubjectId = <%= prefilledSubjectId != null ? prefilledSubjectId : "null" %>;
                    if (pfSubjectId != null) {
                        sel.value = pfSubjectId;
                        onSubjectChange();
                    }
                }
            } catch(e) {}
        }
    };
    xhr.send();
})();

function onSubjectChange() {
    var subjectId = document.getElementById('subjectSelect').value;
    var kpPanel = document.getElementById('kpPanel');
    var kpDiv = document.getElementById('kpCheckboxes');
    if (!subjectId) {
        kpPanel.style.display = 'none';
        return;
    }
    var sub = subjectData.find(function(s) { return s.id == subjectId; });
    if (!sub || !sub.points || sub.points.length === 0) {
        kpPanel.style.display = 'none';
        return;
    }
    var html = '';
    sub.points.forEach(function(kp) {
        html += '<label style="cursor:pointer;display:inline-flex;align-items:center;gap:4px;padding:4px 10px;background:#f1f5f9;border-radius:16px;font-size:0.83rem;transition:all 0.2s;" onmouseover="this.style.background=\'#e2e8f0\'" onmouseout="this.style.background=\'#f1f5f9\'">'
            + '<input type="checkbox" value="' + kp.name.replace(/"/g, '&quot;') + '" onchange="updateTopicFromKPs()" style="accent-color:#6366f1;">'
            + kp.name
            + '</label>';
    });
    kpDiv.innerHTML = html;
    kpPanel.style.display = 'block';
}

function updateTopicFromKPs() {
    var checks = document.querySelectorAll('#kpCheckboxes input:checked');
    var names = [];
    checks.forEach(function(c) { names.push(c.value); });
    var sub = subjectData.find(function(s) { return s.id == document.getElementById('subjectSelect').value; });
    var topic = sub ? sub.name : '';
    if (names.length > 0) {
        topic = topic + '：' + names.join('、');
    }
    document.getElementById('topicInput').value = topic;
}

function setTopic(t) {
    document.getElementById('topicInput').value = t;
}
function stepper(id, delta, max) {
    var input = document.getElementById(id);
    var val = parseInt(input.value) || 0;
    val = Math.max(0, Math.min(max, val + delta));
    input.value = val;
    document.getElementById(id + '_v').textContent = val;
}
function startSubmit() {
    var sn = parseInt(document.getElementById('singleNum').value) || 0;
    var jn = parseInt(document.getElementById('judgeNum').value) || 0;
    var fn = parseInt(document.getElementById('fillNum').value) || 0;
    if (sn + jn + fn === 0) {
        alert('请至少选择一道题目');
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
// 页面加载时确保遮罩隐藏
document.addEventListener('DOMContentLoaded', function() {
    document.getElementById('loadingOverlay').style.display = 'none';
});
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
