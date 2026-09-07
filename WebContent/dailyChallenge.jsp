<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*, com.exam.util.CsrfUtil, java.util.*" %>
<%
    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) {
        response.sendRedirect(request.getContextPath() + "/user?action=login");
        return;
    }
    Question dailyQuestion = (Question) request.getAttribute("dailyQuestion");
    Boolean alreadyCheckedIn = (Boolean) request.getAttribute("alreadyCheckedIn");
    Boolean checkinSuccess = (Boolean) request.getAttribute("checkinSuccess");
    Boolean isCorrect = (Boolean) request.getAttribute("isCorrect");
    Integer streak = (Integer) request.getAttribute("streak");
    String userAnswer = (String) request.getAttribute("userAnswer");
    String correctAnswer = (String) request.getAttribute("correctAnswer");
    if (streak == null) streak = 0;

    // 科目选择数据
    List<Subject> dailySubjects = (List<Subject>) request.getAttribute("dailySubjects");
    Map<Integer, String> dailyParentNames = (Map<Integer, String>) request.getAttribute("dailyParentNames");
    Integer dailySubjectId = (Integer) request.getAttribute("dailySubjectId");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>每日一题 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
    <%@ include file="mathjax.jsp" %>
    <style>
        .challenge-card { max-width: 1200px; margin: 40px auto; background: #fff; border-radius: 16px; padding: 40px; box-shadow: 0 4px 24px rgba(0,0,0,0.08); }
        .challenge-header { text-align: center; margin-bottom: 28px; }
        .challenge-header .day-icon { font-size: 3rem; }
        .challenge-header h2 { font-size: 1.4rem; margin: 8px 0; }
        .streak-info { display: inline-block; background: linear-gradient(135deg, #fef3c7, #fde68a); color: #92400e; padding: 4px 16px; border-radius: 20px; font-size: 0.9rem; font-weight: 600; }
        .question-block { background: #f8fafc; border-radius: 12px; padding: 24px; margin-bottom: 24px; }
        .q-title { font-size: 1.1rem; font-weight: 600; margin-bottom: 16px; line-height: 1.8; }
        .q-options { display: flex; flex-direction: column; gap: 10px; }
        .q-option { display: flex; align-items: center; gap: 10px; padding: 12px 16px; background: #fff; border: 2px solid #e2e8f0; border-radius: 10px; cursor: pointer; transition: all 0.2s; font-size: 0.95rem; }
        .q-option:hover { border-color: #6366f1; background: #eef2ff; }
        .q-option.selected { border-color: #6366f1; background: #eef2ff; }
        .opt-letter { width: 32px; height: 32px; display: flex; align-items: center; justify-content: center; border-radius: 50%; background: #e2e8f0; font-weight: 700; font-size: 0.85rem; flex-shrink: 0; }
        .q-option.selected .opt-letter { background: #6366f1; color: #fff; }
        .fill-input { width: 100%; padding: 12px 16px; border: 2px solid #e2e8f0; border-radius: 10px; font-size: 1rem; }
        .fill-input:focus { outline: none; border-color: #6366f1; }
        .challenge-actions { display: flex; gap: 12px; justify-content: center; }
        .btn-challenge { padding: 12px 32px; border-radius: 10px; font-size: 1rem; font-weight: 600; border: none; cursor: pointer; transition: all 0.2s; }
        .btn-submit { background: #6366f1; color: #fff; }
        .btn-submit:hover { background: #4f46e5; }
        .btn-submit:disabled { background: #cbd5e1; cursor: not-allowed; }
        .btn-back { background: #f1f5f9; color: #475569; text-decoration: none; text-align: center; line-height: 2.5; }
        .result-banner { text-align: center; padding: 20px; border-radius: 12px; margin-bottom: 24px; }
        .result-banner.correct { background: #dcfce7; color: #16a34a; }
        .result-banner.wrong { background: #fee2e2; color: #dc2626; }
        .result-icon { font-size: 2.5rem; }
        .result-text { font-size: 1.2rem; font-weight: 700; margin-top: 4px; }
        .done-card { text-align: center; padding: 60px 40px; }
        .done-icon { font-size: 4rem; }
        .loading-overlay { position: fixed; inset: 0; background: rgba(255,255,255,0.88); display: none; align-items: center; justify-content: center; z-index: 9999; flex-direction: column; gap: 16px; }
        .loading-overlay.show { display: flex; }
        .loading-spinner { width: 48px; height: 48px; border: 4px solid #e2e8f0; border-top-color: #6366f1; border-radius: 50%; animation: challenge-spin 0.8s linear infinite; }
        @keyframes challenge-spin { to { transform: rotate(360deg); } }
        .loading-text { font-size: 1rem; color: #475569; font-weight: 600; }
    </style>
</head>
<body>
<div class="container">
    <div class="topbar">
        <div class="topbar-left"><span class="logo-text">🎓 考研智能刷题平台</span></div>
        <div class="topbar-right">
            <span class="user-welcome">👋 <%= currentUser.getUsername() %></span>
            <a href="dashboard" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">📊 仪表盘</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
        </div>
    </div>

    <% if (dailySubjects != null && !dailySubjects.isEmpty()) { %>
    <div style="text-align:center;margin:0 0 16px;">
        <label for="subjectSelect" style="font-size:0.9rem;color:#64748b;">📚 出题科目：</label>
        <select id="subjectSelect" onchange="changeSubject()" style="padding:8px 12px;border:2px solid #e2e8f0;border-radius:8px;font-size:0.95rem;background:#fff;">
            <option value="">全部科目（随机）</option>
            <% for (Subject s : dailySubjects) {
                String parentLabel = "";
                if (s.getParentId() > 0 && dailyParentNames != null) {
                    String pn = dailyParentNames.get(s.getParentId());
                    if (pn != null) parentLabel = pn + " / ";
                }
                boolean sel = (dailySubjectId != null && dailySubjectId == s.getId());
            %>
            <option value="<%= s.getId() %>" <%= sel ? "selected" : "" %>><%= parentLabel + s.getName() %></option>
            <% } %>
        </select>
    </div>
    <% } %>

    <% if (alreadyCheckedIn != null && alreadyCheckedIn) { %>
    <div class="challenge-card done-card">
        <div class="done-icon">✅</div>
        <h2>今日已完成打卡！</h2>
        <p>连续打卡 <strong><%= streak %></strong> 天 🔥</p>
        <div style="margin-top:24px;"><a href="dashboard" class="btn-challenge btn-submit" style="text-decoration:none;">回仪表盘</a></div>
    </div>

    <% } else if (checkinSuccess != null) { %>
    <div class="challenge-card">
        <div class="result-banner <%= (isCorrect != null && isCorrect) ? "correct" : "wrong" %>">
            <div class="result-icon"><%= (isCorrect != null && isCorrect) ? "✅" : "❌" %></div>
            <div class="result-text"><%= (isCorrect != null && isCorrect) ? "回答正确！" : "回答错误" %></div>
        </div>
        <div style="text-align:center;margin:16px 0;font-size:1rem;">
            你的答案：<strong style="color:<%= (isCorrect != null && isCorrect) ? "#16a34a" : "#dc2626" %>;"><%= userAnswer != null ? userAnswer : "(未作答)" %></strong>
            <% if (isCorrect == null || !isCorrect) { %>
            &nbsp;→&nbsp; 正确答案：<strong style="color:#16a34a;"><%= correctAnswer != null ? correctAnswer : "" %></strong>
            <% } %>
        </div>
        <% if (dailyQuestion != null && dailyQuestion.getId() > 0) { %>
        <div style="background:#f8fafc;border-radius:12px;padding:20px;margin-top:12px;">
            <div style="font-weight:600;color:#64748b;margin-bottom:8px;">📝 题目回顾</div>
            <div style="font-size:1rem;line-height:1.8;margin-bottom:12px;"><%= dailyQuestion.getTitleHtml() %></div>
            <% if (dailyQuestion.getOptionA() != null && !dailyQuestion.getOptionA().isEmpty()) {
                String[] labels = {"A","B","C","D"};
                String[] opts = {dailyQuestion.getOptionA(), dailyQuestion.getOptionB(), dailyQuestion.getOptionC(), dailyQuestion.getOptionD()};
                for (int oi = 0; oi < 4; oi++) {
                    if (opts[oi] != null && !opts[oi].isEmpty()) {
                        boolean isRight = labels[oi].equals(dailyQuestion.getAnswer());
            %>
            <div style="padding:6px 12px;margin:4px 0;border-radius:6px;<%= isRight ? "background:#dcfce7;font-weight:600;" : "" %>"><%= labels[oi] %>. <%= opts[oi] %><%= isRight ? " ✅" : "" %></div>
            <% }}} %>
            <% if (dailyQuestion.getExplanation() != null && !dailyQuestion.getExplanation().isEmpty()) { %>
            <div style="background:#f0fdf4;padding:12px 16px;border-radius:8px;border-left:3px solid #16a34a;line-height:1.8;margin-top:12px;"><strong>💡 解析：</strong><%= dailyQuestion.getExplanationHtml() %></div>
            <% } %>
        </div>
        <% } %>
        <div style="text-align:center;color:#64748b;margin-top:16px;">🔥 连续打卡 <strong><%= streak %></strong> 天</div>
        <div class="challenge-actions" style="margin-top:16px;">
            <a href="dashboard" class="btn-challenge btn-submit" style="text-decoration:none;">📊 返回仪表盘</a>
            <a href="daily?action=next&lastQid=<%= dailyQuestion != null ? dailyQuestion.getId() : 0 %>" class="btn-challenge btn-back" onclick="showLoading()">🔄 再来一题</a>
        </div>
    </div>

    <% } else if (dailyQuestion != null) { %>
    <div class="challenge-card">
        <div class="challenge-header">
            <div class="day-icon">☀️</div>
            <h2>每日一题</h2>
            <div class="streak-info">🔥 已连续打卡 <%= streak %> 天</div>
        </div>
        <form action="daily" method="post" id="challengeForm" onsubmit="return prepareSubmit()">
            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
            <input type="hidden" name="action" value="checkin">
            <input type="hidden" name="questionId" value="<%= dailyQuestion.getId() %>">
            <input type="hidden" name="correctAnswer" value="<%= Question.escapeHtml(dailyQuestion.getAnswer()) %>">
            <input type="hidden" name="userAnswer" id="userAnswer">
            <div class="question-block">
                <div class="q-title"><span style="color:#94a3b8;font-size:0.85rem;"><%= dailyQuestion.getTypeName() %> · <%= dailyQuestion.getScore() %>分</span><br><%= dailyQuestion.getTitleHtml() %></div>
                <% int qType = dailyQuestion.getType();
                if (qType == 1 || qType == 4) {
                    String[] labels = {"A","B","C","D"};
                    String[] opts = {dailyQuestion.getOptionA(), dailyQuestion.getOptionB(), dailyQuestion.getOptionC(), dailyQuestion.getOptionD()}; %>
                <div class="q-options" id="optionList">
                    <% for (int i = 0; i < 4; i++) { if (opts[i] != null && !opts[i].isEmpty()) { %>
                    <div class="q-option" onclick="selectOption('<%= labels[i] %>', this)"><span class="opt-letter"><%= labels[i] %></span><span><%= opts[i] %></span></div>
                    <% }} %>
                </div>
                <% } else if (qType == 2) { %>
                <div class="q-options" id="optionList">
                    <div class="q-option" onclick="selectOption('对', this)"><span class="opt-letter">✓</span><span>对</span></div>
                    <div class="q-option" onclick="selectOption('错', this)"><span class="opt-letter">✗</span><span>错</span></div>
                </div>
                <% } else if (qType == 3) { %>
                <input type="text" class="fill-input" id="textAnswer" placeholder="请输入你的答案..." autocomplete="off">
                <% } else { %>
                <textarea class="fill-input" id="textAnswer" rows="4" placeholder="请输入你的答案..." style="resize:vertical;"></textarea>
                <% } %>
            </div>
            <div class="challenge-actions">
                <button type="submit" class="btn-challenge btn-submit" id="submitBtn">✅ 提交并打卡</button>
                <a href="dashboard" class="btn-challenge btn-back">跳过</a>
            </div>
        </form>
    </div>
    <% } else { %>
    <div class="challenge-card done-card">
        <div class="done-icon">📭</div>
        <h2>题库暂无可用的题目</h2>
        <p>先去 <a href="aiexam">AI 出题</a> 生成一些题目吧</p>
    </div>
    <% } %>
    <div class="footer"><p>考研智能刷题平台 v3.0</p></div>
</div>
<div class="loading-overlay" id="loadingOverlay">
    <div class="loading-spinner"></div>
    <div class="loading-text">🔄 正在出题，请稍候...</div>
</div>
<script>
function showLoading() {
    document.getElementById('loadingOverlay').classList.add('show');
}
function changeSubject() {
    showLoading();
    var sel = document.getElementById('subjectSelect');
    var subjectId = sel.value;
    if (subjectId) {
        location.href = 'daily?subjectId=' + subjectId + '&action=next';
    } else {
        location.href = 'daily?action=next';
    }
}
var selectedAnswer = null;
var questionType = <%= dailyQuestion != null ? dailyQuestion.getType() : 1 %>;
function selectOption(val, el) {
    selectedAnswer = val;
    document.getElementById('userAnswer').value = val;
    var opts = document.querySelectorAll('#optionList .q-option');
    for (var i = 0; i < opts.length; i++) { opts[i].classList.remove('selected'); }
    el.classList.add('selected');
}
function prepareSubmit() {
    if (questionType === 1 || questionType === 2 || questionType === 4) {
        if (!selectedAnswer) { alert('请先选择一个答案'); return false; }
        document.getElementById('userAnswer').value = selectedAnswer;
    } else {
        var textEl = document.getElementById('textAnswer');
        if (!textEl) { alert('页面加载异常，请刷新后重试'); return false; }
        var fillVal = textEl.value.trim();
        if (!fillVal) { alert('请输入你的答案'); return false; }
        document.getElementById('userAnswer').value = fillVal;
    }
    document.getElementById('submitBtn').disabled = true;
    document.getElementById('submitBtn').textContent = '⏳ 提交中...';
    return true;
}
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
