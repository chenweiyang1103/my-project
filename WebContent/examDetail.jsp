<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*, com.exam.dao.*, com.exam.util.CsrfUtil, java.util.*" %>
<%
    Score score = (Score) request.getAttribute("score");
    @SuppressWarnings("unchecked")
    List<Question> questions = (List<Question>) request.getAttribute("questions");
    int totalCount = (Integer) request.getAttribute("totalCount");
    int correctCount = (Integer) request.getAttribute("correctCount");

    // 当前用户 & 错题状态
    User detailUser = (User) session.getAttribute("user");
    WrongQuestionDAO wqDAO = new WrongQuestionDAO();
    Set<Integer> inWrongBook = new HashSet<>();
    if (detailUser != null && questions != null) {
        for (Question q : questions) {
            try {
                if (wqDAO.existsByUserAndQuestion(detailUser.getId(), q.getId())) {
                    inWrongBook.add(q.getId());
                }
            } catch (Exception e) { /* ignore */ }
        }
    }
    List<String> userCategories = detailUser != null ? wqDAO.getCategoriesForUser(detailUser.getId()) : new ArrayList<>();
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>试卷详情 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=39">
    <%@ include file="mathjax.jsp" %>
</head>
<body>
<div class="container">
    <div class="header">
        <h1>📋 试卷详情</h1>
        <a href="dashboard" class="btn btn-back">← 仪表盘</a>
        <a href="score" class="btn btn-back">← 返回成绩列表</a>
    </div>

    <div class="result-card">
        <div class="result-score pass">
            <div class="score-number"><%= score.getTotalScore() %></div>
            <div class="score-total">分</div>
        </div>
        <div class="result-info">
            <p>考生：<strong><%= score.getStudentName() %></strong></p>
            <p>考试时间：<strong><%= score.getExamTime() %></strong></p>
            <p>正确率：<strong><%= String.format("%.0f%%", totalCount > 0 ? correctCount * 100.0 / totalCount : 0) %></strong>（<%= correctCount %>/<%= totalCount %>）</p>
        </div>
    </div>

    <% for (Question q : questions) {
        boolean isWrong = !q.isCorrect();
        boolean alreadyIn = inWrongBook.contains(q.getId());
    %>
    <div class="panel">
        <div class="question-card <%= q.getCardClass() %>" id="qcard_<%= q.getId() %>">
            <div class="question-header">
                <span class="question-num">第 <%= q.getId() %> 题</span>
                <span class="badge <%= q.getTypeBadge() %>"><%= q.getTypeName() %></span>
                <span style="margin-left:8px;">（<%= q.getScore() %> 分）</span>
                <span style="margin-left:auto;"><%= q.getResultBadge() %></span>
                <% if (detailUser != null) { %>
                <button type="button" class="btn-wrong-add" id="wbtn_<%= q.getId() %>"
                    onclick="addToWrongBook(<%= q.getId() %>, this)"
                    style="margin-left:12px;padding:4px 12px;border:1px solid #94a3b8;border-radius:6px;background:<%= alreadyIn ? "#dcfce7" : "#fff" %>;color:<%= alreadyIn ? "#16a34a" : "#64748b" %>;cursor:pointer;font-size:0.8rem;"
                    <%= alreadyIn ? "disabled" : "" %>>
                    <%= alreadyIn ? "✅ 已加入" : "📌 加入错题本" %>
                </button>
                <% } %>
            </div>
            <div class="question-title"><%= q.getType() == 6 ? q.getProgrammingTitleHtml() : q.getTitleHtml() %></div>
            <% if (q.getType() == 6) { %>
            <div class="code-review">
                <div class="your-answer"><strong>你的代码：</strong></div>
                <pre class="code-block"><%= Question.escapeHtml(q.getUserAnswer()) %></pre>
                <% if (q.getAiJudgment() != null && !q.getAiJudgment().isEmpty()) { %>
                <div class="judge-result"><strong>⚖️ 判题结果：</strong><%= Question.escapeHtml(q.getAiJudgment()) %></div>
                <% } %>
                <% if (q.getReferenceCode() != null && !q.getReferenceCode().isEmpty()) { %>
                <div class="correct-label"><strong>参考代码：</strong></div>
                <pre class="code-block"><%= Question.escapeHtml(q.getReferenceCode()) %></pre>
                <% } %>
            </div>
            <% } else if (q.getType() != 3) { %>
            <div class="options result-options"><%= q.getOptionsReviewHtml() %></div>
            <% } else { %>
            <%= q.getOptionsReviewHtml() %>
            <% } %>
            <% if (q.getType() != 6) { %>
            <div class="answer-compare">
                <span class="<%= q.isCorrect() ? "your-answer-correct" : "your-answer" %>">你的答案：<strong><%= q.getUserAnswerDisplay() %></strong></span>
                <span class="correct-label">正确答案：<strong><%= q.getAnswer() %></strong></span>
            </div>
            <% } %>
            <% if (q.getType() == 3 && q.hasAiJudgment()) { %>
            <div class="explanation-box" style="background:linear-gradient(135deg,#fef3c7 0%,#fffbeb 100%);border-color:#fcd34d;">
                <div class="explanation-title" style="color:#d97706;">🤖 AI 批改评语</div>
                <div class="explanation-content" style="color:#92400e;"><%= Question.escapeHtml(q.getAiJudgment()) %></div>
            </div>
            <% } %>
            <% if (q.hasExplanation()) { %>
            <div class="explanation-box">
                <div class="explanation-title">💡 解析</div>
                <div class="explanation-content"><%= q.getExplanationHtml() %></div>
            </div>
            <% } %>
        </div>
    </div>
    <% } %>
</div>
<div class="form-actions">
    <a href="score" class="btn-back">← 返回成绩列表</a>
</div>

<!-- 加入错题本：选择分类 -->
<div id="addWrongOverlay" style="display:none;position:fixed;inset:0;background:rgba(15,23,42,0.45);z-index:9999;align-items:center;justify-content:center;" onclick="closeAddWrong()">
    <div style="background:#fff;border-radius:14px;padding:24px;min-width:300px;max-width:90%;box-shadow:0 20px 60px rgba(0,0,0,0.3);" onclick="event.stopPropagation()">
        <h3 style="margin:0 0 16px;font-size:1.05rem;">📌 加入哪个错题本？</h3>
        <select id="addWrongCatSelect" onchange="onAddWrongCatChange()" style="width:100%;padding:9px 12px;border:1px solid #cbd5e1;border-radius:8px;font-size:0.9rem;box-sizing:border-box;"></select>
        <input id="addWrongCatInput" type="text" placeholder="输入新分类名，如：数据结构" style="display:none;width:100%;padding:9px 12px;border:1px solid #cbd5e1;border-radius:8px;font-size:0.9rem;box-sizing:border-box;margin-top:8px;">
        <div style="margin-top:18px;text-align:right;">
            <button type="button" onclick="closeAddWrong()" style="padding:7px 16px;border:1px solid #e2e8f0;border-radius:8px;background:#fff;color:#64748b;cursor:pointer;font-size:0.85rem;">取消</button>
            <button type="button" onclick="confirmAddWrong()" style="margin-left:8px;padding:7px 18px;border:none;border-radius:8px;background:#6366f1;color:#fff;cursor:pointer;font-size:0.85rem;">加入</button>
        </div>
    </div>
</div>

<script>
// 题目数据（从 JSP 渲染到 JS）
var QUESTIONS_DATA = {
<% for (int qi = 0; qi < questions.size(); qi++) {
    Question qq = questions.get(qi);
    if (qi > 0) out.print(",");
%>
<%= qq.getId() %>:{id:<%= qq.getId() %>,type:<%= qq.getType() %>,title:<%= org.json.JSONObject.quote(qq.getTitle() != null ? qq.getTitle() : "") %>,optionA:<%= org.json.JSONObject.quote(qq.getOptionA() != null ? qq.getOptionA() : "") %>,optionB:<%= org.json.JSONObject.quote(qq.getOptionB() != null ? qq.getOptionB() : "") %>,optionC:<%= org.json.JSONObject.quote(qq.getOptionC() != null ? qq.getOptionC() : "") %>,optionD:<%= org.json.JSONObject.quote(qq.getOptionD() != null ? qq.getOptionD() : "") %>,answer:<%= org.json.JSONObject.quote(qq.getAnswer() != null ? qq.getAnswer() : "") %>,explanation:<%= org.json.JSONObject.quote(qq.getExplanation() != null ? qq.getExplanation() : "") %>,referenceAnswer:<%= org.json.JSONObject.quote(qq.getReferenceAnswer() != null ? qq.getReferenceAnswer() : "") %>,score:<%= qq.getScore() %>}
<% } %>
};

var EXISTING_CATEGORIES = [<% for (int ci = 0; ci < userCategories.size(); ci++) { if (ci > 0) out.print(","); %><%= org.json.JSONObject.quote(userCategories.get(ci)) %><% } %>];

var _pendingQid = null;
var _pendingBtn = null;

function addToWrongBook(qid, btn) {
    var q = QUESTIONS_DATA[qid];
    if (!q) { console.error('Question not found: ' + qid); return; }
    _pendingQid = qid;
    _pendingBtn = btn;
    openAddWrong();
}

function openAddWrong() {
    var sel = document.getElementById('addWrongCatSelect');
    var inp = document.getElementById('addWrongCatInput');
    sel.innerHTML = '';
    inp.style.display = 'none';
    inp.value = '';
    if (EXISTING_CATEGORIES.length > 0) {
        EXISTING_CATEGORIES.forEach(function(c) {
            var o = document.createElement('option');
            o.value = c; o.textContent = c;
            sel.appendChild(o);
        });
        var n = document.createElement('option');
        n.value = '__new__'; n.textContent = '➕ 新建分类...';
        sel.appendChild(n);
        sel.style.display = '';
    } else {
        sel.style.display = 'none';
        inp.style.display = '';
    }
    document.getElementById('addWrongOverlay').style.display = 'flex';
    if (EXISTING_CATEGORIES.length === 0) { setTimeout(function() { inp.focus(); }, 50); }
}

function onAddWrongCatChange() {
    var sel = document.getElementById('addWrongCatSelect');
    var inp = document.getElementById('addWrongCatInput');
    if (sel.value === '__new__') {
        inp.style.display = '';
        inp.value = '';
        inp.focus();
    } else {
        inp.style.display = 'none';
        inp.value = '';
    }
}

function closeAddWrong() {
    document.getElementById('addWrongOverlay').style.display = 'none';
    _pendingQid = null; _pendingBtn = null;
}

function confirmAddWrong() {
    var sel = document.getElementById('addWrongCatSelect');
    var inp = document.getElementById('addWrongCatInput');
    var category = '';
    if (EXISTING_CATEGORIES.length > 0 && sel.style.display !== 'none') {
        category = (sel.value === '__new__') ? inp.value : sel.value;
    } else {
        category = inp.value;
    }
    category = (category || '').trim();
    if (!category) { alert('请选择或输入分类名'); return; }
    var qid = _pendingQid, btn = _pendingBtn;
    closeAddWrong();
    doAddToWrongBook(qid, btn, category);
}

function doAddToWrongBook(qid, btn, category) {
    var q = QUESTIONS_DATA[qid];
    if (!q) return;

    btn.textContent = '⏳ 添加中...';
    btn.disabled = true;

    var csrf = '<%= CsrfUtil.getToken(session) %>';
    var params = '_csrf=' + encodeURIComponent(csrf)
        + '&action=add'
        + '&questionId=' + encodeURIComponent(q.id)
        + '&type=' + encodeURIComponent(q.type)
        + '&title=' + encodeURIComponent(q.title)
        + '&optionA=' + encodeURIComponent(q.optionA)
        + '&optionB=' + encodeURIComponent(q.optionB)
        + '&optionC=' + encodeURIComponent(q.optionC)
        + '&optionD=' + encodeURIComponent(q.optionD)
        + '&answer=' + encodeURIComponent(q.answer)
        + '&explanation=' + encodeURIComponent(q.explanation)
        + '&referenceAnswer=' + encodeURIComponent(q.referenceAnswer)
        + '&score=' + encodeURIComponent(q.score)
        + '&category=' + encodeURIComponent(category);

    var xhr = new XMLHttpRequest();
    xhr.open('POST', 'wrong', true);
    xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
    xhr.onload = function() {
        try {
            var resp = JSON.parse(xhr.responseText);
            if (resp.ok) {
                btn.textContent = '✅ 已加入';
                btn.style.background = '#dcfce7';
                btn.style.color = '#16a34a';
                btn.style.borderColor = '#16a34a';
            } else {
                btn.textContent = '❌ 失败';
                btn.disabled = false;
                setTimeout(function() { btn.textContent = '📌 加入错题本'; btn.style.background = '#fff'; btn.style.color = '#64748b'; btn.style.borderColor = '#94a3b8'; }, 2500);
            }
        } catch(e) {
            btn.textContent = '📌 加入错题本';
            btn.disabled = false;
        }
    };
    xhr.onerror = function() {
        btn.textContent = '📌 加入错题本';
        btn.disabled = false;
    };
    xhr.send(params);
}
</script>

<script>
// 复制题干中【样例输入/输出】块的内容
function copyToClipboard(text, btn) {
    function done(ok) {
        if (!btn) return;
        var old = btn.textContent;
        btn.textContent = ok ? '✓ 已复制' : '✗ 失败';
        setTimeout(function() { btn.textContent = old; }, 1200);
    }
    if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(function() { done(true); }, function() { done(false); });
    } else {
        try {
            var ta = document.createElement('textarea');
            ta.value = text;
            ta.style.position = 'fixed';
            ta.style.opacity = '0';
            document.body.appendChild(ta);
            ta.focus();
            ta.select();
            var ok = document.execCommand('copy');
            document.body.removeChild(ta);
            done(ok);
        } catch (e) { done(false); }
    }
}
function copyCodeSample(btn) {
    var box = btn && btn.closest ? btn.closest('.code-sample') : null;
    var body = box ? box.querySelector('.code-sample-body') : null;
    if (!body) return;
    copyToClipboard(body.textContent, btn);
}
</script>
</body>
</html>
