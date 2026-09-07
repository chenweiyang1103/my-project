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
    <style>
        /* 出题表单更宽，避免默认 form-panel 640px 太窄 */
        .form-panel { max-width: 880px; }
        .form-row label:first-child { width: 130px; }
    </style>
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
                    value="<%= prefilledTopic != null ? prefilledTopic.replace("\"", "&quot;") : "" %>" oninput="checkReadingVisibility()">
            </div>
            <div class="topic-suggestions" id="topicSuggestions"
                <% if (prefilledSubjectId != null) { %>style="display:none;"<% } %>>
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
                <button type="button" id="singleMinusBtn" class="stepper-btn" onclick="stepper('singleNum', -1, 20)">−</button>
                <span class="stepper-val" id="singleNum_v">1</span>
                <button type="button" id="singlePlusBtn" class="stepper-btn" onclick="stepper('singleNum', 1, 20)">+</button>
                <input type="hidden" name="singleNum" id="singleNum" value="1">
                <span class="hint">（0 表示不生成单选题）</span>
            </div>

            <div class="form-row">
                <label>判断题数量：</label>
                <button type="button" id="judgeMinusBtn" class="stepper-btn" onclick="stepper('judgeNum', -1, 20)">−</button>
                <span class="stepper-val" id="judgeNum_v">1</span>
                <button type="button" id="judgePlusBtn" class="stepper-btn" onclick="stepper('judgeNum', 1, 20)">+</button>
                <input type="hidden" name="judgeNum" id="judgeNum" value="1">
                <span class="hint">（0 表示不生成判断题）</span>
            </div>

            <div class="form-row">
                <label>填空题数量：</label>
                <button type="button" id="fillMinusBtn" class="stepper-btn" onclick="stepper('fillNum', -1, 10)">−</button>
                <span class="stepper-val" id="fillNum_v">0</span>
                <button type="button" id="fillPlusBtn" class="stepper-btn" onclick="stepper('fillNum', 1, 10)">+</button>
                <input type="hidden" name="fillNum" id="fillNum" value="0">
                <span class="hint">（0 表示不生成填空题，非数学类填空题由 AI 批改）</span>
            </div>

            <div id="readingSection" style="display:none;">
                <div class="form-row">
                    <label>阅读理解：</label>
                    <label style="display:flex;align-items:center;gap:8px;">
                        <input type="checkbox" name="hasReading" id="hasReading" onchange="toggleReadingOptions()">
                        <span style="color:#6366f1;font-weight:600;">📚 包含阅读理解</span>
                    </label>
                    <span class="hint">（勾选后将自动生成5道阅读理解题）</span>
                </div>

                <div id="readingOptions" style="display:none;margin-top:16px;padding:16px;background:#f8fafc;border-radius:8px;">
                    <div class="form-row" style="margin-bottom:12px;">
                        <label>阅读理解篇数：</label>
                        <button type="button" class="stepper-btn" onclick="stepper('readingNum', -1, 10)">−</button>
                        <span class="stepper-val" id="readingNum_v">1</span>
                        <button type="button" class="stepper-btn" onclick="stepper('readingNum', 1, 10)">+</button>
                        <input type="hidden" name="readingNum" id="readingNum" value="1">
                        <span class="hint">（1 篇 = 5 道选择题，最少 1 篇）</span>
                    </div>
                    <div style="font-size:0.85rem;color:#64748b;">
                        <p>⚠️ 注意：选择阅读理解后，只生成阅读理解题（每篇 5 道选择题），不再单独生成单选/判断/填空题。</p>
                    </div>
                </div>
            </div>

            <div class="form-row" style="margin-top:16px;">
                <label>深度出题：</label>
                <label style="display:flex;align-items:center;gap:8px;">
                    <input type="checkbox" name="deep" id="deep" value="on">
                    <span style="color:#6366f1;font-weight:600;">🧠 深度模式（慢但更准）</span>
                </label>
                <span class="hint">（默认关闭＝快速出题）</span>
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
        <p id="loadingTitle">🤖 AI 正在生成题目...</p>
        <p id="loadingHint" style="color:#94a3b8;font-size:13px;">请稍候，这可能需要几秒钟</p>
        <p style="font-size:1.6rem;font-weight:700;color:#6366f1;font-variant-numeric:tabular-nums;letter-spacing:0.05em;" id="genCounter">0</p>
        <p id="genStage" style="color:#64748b;font-size:13px;"></p>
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
    // 科目已选 → 隐藏通用快捷知识点标签（避免和科目具体知识点重复）
    var sug = document.getElementById('topicSuggestions');
    if (sug) sug.style.display = subjectId ? 'none' : '';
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
    checkReadingVisibility();
}

function setTopic(t) {
    document.getElementById('topicInput').value = t;
    checkReadingVisibility();
}

// 只有当知识点/主题包含“阅读”时才显示“包含阅读理解”选项；否则隐藏并复位
function checkReadingVisibility() {
    var topicInput = document.getElementById('topicInput');
    var section = document.getElementById('readingSection');
    var checkbox = document.getElementById('hasReading');
    if (!topicInput || !section || !checkbox) return;
    var showReading = (topicInput.value || '').indexOf('阅读') >= 0;
    if (showReading) {
        section.style.display = '';
    } else {
        section.style.display = 'none';
        if (checkbox.checked) {
            checkbox.checked = false;
            toggleReadingOptions();
        }
    }
}
function stepper(id, delta, max, step) {
    var hasReading = document.getElementById('hasReading').checked;
    var input = document.getElementById(id);

    // 阅读理解模式下，单选/填空/判断/编程/函数都不允许加减（阅读理解已包含5道选择题）
    if (hasReading && (id === 'fillNum' || id === 'judgeNum' || id === 'singleNum')) {
        return;
    }

    var val = parseInt(input.value) || 0;
    if (id === 'readingNum') {
        // 阅读理解数量 = 篇数，每篇5道选择题，最少1篇
        val = Math.max(1, Math.min(max, val + delta));
    } else {
        val = Math.max(0, Math.min(max, val + delta));
    }

    input.value = val;
    document.getElementById(id + '_v').textContent = val;

    // 如果是阅读理解数量，检查兼容性
    if (id === 'readingNum') {
        checkReadingCompatibility();
    }
}
function toggleReadingOptions() {
    var checkbox = document.getElementById('hasReading');
    var readingOptions = document.getElementById('readingOptions');
    var fillNumInput = document.getElementById('fillNum');
    var judgeNumInput = document.getElementById('judgeNum');
    var fillNumVal = document.getElementById('fillNum_v');
    var judgeNumVal = document.getElementById('judgeNum_v');
    var singleNumInput = document.getElementById('singleNum');
    var singleNumVal = document.getElementById('singleNum_v');

    if (checkbox.checked) {
        // 显示阅读理解选项
        readingOptions.style.display = 'block';
        // 单选/填空/判断都归零，且不允许加减（阅读理解已包含5道选择题，保持 input 可用以便正常提交 0）
        singleNumInput.value = 0;
        singleNumVal.textContent = '0';
        fillNumInput.value = 0;
        judgeNumInput.value = 0;
        fillNumVal.textContent = '0';
        judgeNumVal.textContent = '0';
        singleNumVal.style.color = '#94a3b8';
        fillNumVal.style.color = '#94a3b8';
        judgeNumVal.style.color = '#94a3b8';
        setStepperBtns(['singleMinusBtn', 'singlePlusBtn', 'fillMinusBtn', 'fillPlusBtn', 'judgeMinusBtn', 'judgePlusBtn'], true);
    } else {
        // 隐藏阅读理解选项
        readingOptions.style.display = 'none';
        // 启用单选/填空/判断
        singleNumVal.style.color = '';
        fillNumVal.style.color = '';
        judgeNumVal.style.color = '';
        setStepperBtns(['singleMinusBtn', 'singlePlusBtn', 'fillMinusBtn', 'fillPlusBtn', 'judgeMinusBtn', 'judgePlusBtn'], false);
    }

    checkReadingCompatibility();
}

// 批量启用/禁用加减按钮（禁用时置灰）
function setStepperBtns(ids, disabled) {
    ids.forEach(function(id) {
        var btn = document.getElementById(id);
        if (!btn) return;
        btn.disabled = disabled;
        btn.style.opacity = disabled ? '0.45' : '';
        btn.style.cursor = disabled ? 'not-allowed' : '';
    });
}
function checkReadingCompatibility() {
    var hasReading = document.getElementById('hasReading').checked;
    var readingNum = parseInt(document.getElementById('readingNum').value) || 0;
    var submitBtn = document.getElementById('submitBtn');
    var errorMsg = '';

    if (hasReading && readingNum === 0) {
        errorMsg = '请选择阅读理解数量';
    }

    // 显示或隐藏错误提示
    var existingError = document.querySelector('.reading-error');
    if (existingError) {
        existingError.remove();
    }

    if (errorMsg) {
        var errorDiv = document.createElement('div');
        errorDiv.className = 'reading-error';
        errorDiv.style.color = '#dc2626';
        errorDiv.style.fontSize = '0.85rem';
        errorDiv.style.marginTop = '8px';
        errorDiv.textContent = '⚠️ ' + errorMsg;
        document.getElementById('readingOptions').appendChild(errorDiv);
        submitBtn.disabled = true;
    } else {
        submitBtn.disabled = false;
    }
}
function startSubmit() {
    var hasReading = document.getElementById('hasReading').checked;
    var readingNum = parseInt(document.getElementById('readingNum').value) || 0;
    var sn = parseInt(document.getElementById('singleNum').value) || 0;
    var jn = parseInt(document.getElementById('judgeNum').value) || 0;
    var fn = parseInt(document.getElementById('fillNum').value) || 0;

    // 检查是否勾选了阅读理解
    if (hasReading) {
        // 勾选了阅读理解，必须至少有1篇
        if (readingNum === 0) {
            alert('请选择阅读理解数量');
            return false;
        }
    } else {
        // 没有勾选阅读理解，必须有其他题型
        if (sn + jn + fn === 0) {
            alert('请至少选择一道题目');
            return false;
        }
    }

    document.getElementById('loadingOverlay').style.display = 'flex';
    document.getElementById('submitBtn').disabled = true;
    // 深度模式等待提示：逐题推理慢，提前告知预期避免误以为卡死
    var isDeep = document.getElementById('deep').checked;
    document.getElementById('loadingTitle').textContent = isDeep ? '🧠 深度推理出题中...' : '🤖 AI 正在生成题目...';
    document.getElementById('loadingHint').textContent = isDeep
        ? '深度模式逐题思考，每题约 1~2 分钟（数学/408 略久），请勿关闭页面'
        : '请稍候，这可能需要几秒钟';
    startGenCounter(isDeep);
    return true;
}

// 出题计数器：每4位打逗号，如 1000,0000
var genCounterVal = 0;
var genCounterTimer = null;
function fmt4(n) {
    var s = String(n);
    var parts = [];
    while (s.length > 4) {
        parts.unshift(s.slice(-4));
        s = s.slice(0, -4);
    }
    parts.unshift(s);
    return parts.join(',');
}
function startGenCounter(isDeep) {
    genCounterVal = 0;
    genCounterDeep = !!isDeep;
    var el = document.getElementById('genCounter');
    if (el) el.textContent = fmt4(0);
    var stage = document.getElementById('genStage');
    if (stage) stage.textContent = '';
    if (genCounterTimer) clearInterval(genCounterTimer);
    genCounterTimer = setInterval(function() {
        genCounterVal += 1;
        var el2 = document.getElementById('genCounter');
        if (el2) el2.textContent = fmt4(genCounterVal);
        updateGenStage();
    }, 1000);
}
function updateGenStage() {
    var stage = document.getElementById('genStage');
    if (!stage) return;
    var t = genCounterVal;
    if (genCounterDeep) {
        if (t < 20) stage.textContent = '正在读取题目要求并规划推理...';
        else if (t < 90) stage.textContent = '逐题深度推理中（这一步最耗时）...';
        else if (t < 150) stage.textContent = '生成完毕，AI 质检复核中...';
        else stage.textContent = '网络响应较慢，仍在处理中，请继续等待...';
    } else {
        if (t < 20) stage.textContent = '正在生成题目...';
        else if (t < 45) stage.textContent = 'AI 质检复核中...';
        else stage.textContent = '网络响应较慢，仍在处理中...';
    }
}
var genCounterDeep = false;
function stopGenCounter() {
    if (genCounterTimer) { clearInterval(genCounterTimer); genCounterTimer = null; }
    var el = document.getElementById('genCounter');
    if (el) el.textContent = fmt4(genCounterVal);
}

// 修复浏览器后退时 bfcache 恢复导致遮罩残留
window.addEventListener('pageshow', function(e) {
    if (e.persisted) {
        document.getElementById('loadingOverlay').style.display = 'none';
        var btn = document.getElementById('submitBtn');
        if (btn) btn.disabled = false;
        stopGenCounter();
    }
});
// 页面加载时确保遮罩隐藏
document.addEventListener('DOMContentLoaded', function() {
    document.getElementById('loadingOverlay').style.display = 'none';
    checkReadingVisibility();
});
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
