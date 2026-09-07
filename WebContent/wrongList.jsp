<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.WrongQuestion, com.exam.model.Question, com.exam.model.User, java.util.*, com.exam.util.CsrfUtil" %>
<%
    @SuppressWarnings("unchecked")
    List<WrongQuestion> wrongList = (List<WrongQuestion>) request.getAttribute("wrongList");
    User wlUser = (User) request.getAttribute("currentUser");
    int totalWrong = request.getAttribute("total") != null ? (Integer) request.getAttribute("total") : 0;
    @SuppressWarnings("unchecked")
    Map<String, Integer> catCounts = (Map<String, Integer>) request.getAttribute("catCounts");
    Integer uncategorized = (Integer) request.getAttribute("uncategorized");
    String activeCategory = (String) request.getAttribute("activeCategory");
    if (activeCategory == null) activeCategory = "";
    String viewMode = (String) request.getAttribute("viewMode");
    boolean isNotebook = "notebook".equals(viewMode);
%>
<%!
    /** HTML 转义（用于 <pre><code> 内展示代码） */
    private static String escHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>错题集 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=17">
    <%@ include file="mathjax.jsp" %>
    <style>
        .wrong-test-panel {
            background: linear-gradient(135deg, #fef9c3 0%, #fef3c7 100%);
            border: 1px solid #fbbf24; border-radius: 16px;
            padding: 20px 24px; margin-bottom: 24px;
            display: flex; align-items: center; gap: 20px; flex-wrap: wrap;
            box-shadow: 0 1px 2px rgba(15,23,42,0.04), 0 8px 24px -8px rgba(245,158,11,0.20);
        }
        .wrong-test-panel .panel-icon { font-size: 2.2rem; }
        .wrong-test-panel .panel-title { font-size: 1.1rem; font-weight: 700; color: #854d0e; }
        .wrong-test-panel .panel-desc { font-size: 0.85rem; color: #a16207; }
        .wrong-test-panel .count-select { display: flex; align-items: center; gap: 8px; margin-left: auto; }
        .wrong-test-panel .count-select input { width: 60px; padding: 8px 12px; border: 2px solid #eab308; border-radius: 8px; font-size: 1rem; font-weight: 700; text-align: center; background: #fffbeb; color: #854d0e; }
        .btn-wrong-test { padding: 10px 20px; background: linear-gradient(135deg, #eab308, #ca8a04); color: #fff; border: none; border-radius: 10px; font-size: 0.95rem; font-weight: 700; cursor: pointer; transition: all 0.2s; box-shadow: 0 4px 12px -4px rgba(202,138,4,0.5); }
        .btn-wrong-test:hover { transform: translateY(-2px); box-shadow: 0 8px 20px -6px rgba(202,138,4,0.6); }
        .btn-wrong-test:disabled { opacity: 0.6; cursor: not-allowed; transform: none; }
        .filter-tab { padding: 8px 20px; border-radius: 999px; border: 1px solid #e2e8f0; background: #fff; color: #64748b; cursor: pointer; font-size: 14px; font-weight: 500; transition: all 0.2s; text-decoration: none; box-shadow: 0 1px 2px rgba(15,23,42,0.04); }
        .filter-tab:hover { border-color: #6366f1; color: #6366f1; transform: translateY(-1px); }
        .filter-tab.active { background: linear-gradient(135deg, #6366f1, #7c3aed); color: #fff; border-color: transparent; box-shadow: 0 4px 12px -4px rgba(99,102,241,0.5); }
    </style>
</head>
<body>
<div class="container">
    <div class="header">
        <h1>📝 我的错题集</h1>
        <a href="dashboard" class="btn btn-back">← 仪表盘</a>
    </div>

    <a href="dashboard" class="side-back">仪<br>表<br>盘</a>

<% if (isNotebook) { %>
    <!-- 笔记本视图 -->
    <div class="panel">
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:16px;">
            <h2 style="margin:0;">📒 错题笔记本（共 <%= totalWrong %> 道）</h2>
            <% if (totalWrong > 0) { %>
            <a href="wrong?category=all" class="quick-btn quick-btn-secondary" style="font-size:0.85rem;">📋 全部错题</a>
            <% } %>
        </div>

        <% if (totalWrong == 0) { %>
        <div style="text-align:center;padding:48px;color:#94a3b8;">
            <p style="font-size:3rem;">🎉</p><p>还没有错题，继续保持！</p>
        </div>
        <% } else { %>
        <div style="display:grid;grid-template-columns:repeat(auto-fill, minmax(200px, 1fr));gap:12px;">
            <% for (Map.Entry<String, Integer> e : catCounts.entrySet()) {
                String cat = e.getKey(); int cnt = e.getValue();
                String icon = cat.contains("单") ? "📝" : cat.contains("判断") ? "✅" : cat.contains("填空") ? "✏️" : cat.contains("多选") ? "☑️" : "📄";
            %>
            <a href="wrong?category=<%= java.net.URLEncoder.encode(cat, "UTF-8") %>" style="text-decoration:none;color:inherit;">
                <div style="background:#fff;border:1px solid #edf1f7;border-radius:16px;padding:20px;text-align:center;transition:all 0.2s cubic-bezier(0.4,0,0.2,1);box-shadow:0 1px 2px rgba(15,23,42,0.04),0 8px 24px -8px rgba(15,23,42,0.10);"
                     onmouseover="this.style.borderColor='#c7d2fe';this.style.transform='translateY(-3px)';this.style.boxShadow='0 4px 10px rgba(15,23,42,0.06),0 20px 44px -12px rgba(15,23,42,0.16)'"
                     onmouseout="this.style.borderColor='#edf1f7';this.style.transform='';this.style.boxShadow='0 1px 2px rgba(15,23,42,0.04),0 8px 24px -8px rgba(15,23,42,0.10)'">
                    <div style="font-size:2rem;"><%= icon %></div>
                    <div style="font-weight:700;font-size:0.95rem;color:#1e293b;"><%= cat %></div>
                    <div style="color:#94a3b8;font-size:0.85rem;"><%= cnt %> 道</div>
                </div>
            </a>
            <% } %>
            <% { %>
            <a href="wrong?nocat=1" style="text-decoration:none;color:inherit;">
                <div style="background:#f8fafc;border:1px dashed #cbd5e1;border-radius:16px;padding:20px;text-align:center;transition:all 0.2s cubic-bezier(0.4,0,0.2,1);box-shadow:0 1px 2px rgba(15,23,42,0.04);"
                     onmouseover="this.style.borderColor='#818cf8';this.style.transform='translateY(-3px)';this.style.boxShadow='0 4px 10px rgba(15,23,42,0.06)'"
                     onmouseout="this.style.borderColor='#cbd5e1';this.style.transform='';this.style.boxShadow='0 1px 2px rgba(15,23,42,0.04)'">
                    <div style="font-size:2rem;">📦</div>
                    <div style="font-weight:700;font-size:0.95rem;color:#64748b;">未分类</div>
                    <div style="color:#94a3b8;font-size:0.85rem;"><%= uncategorized != null ? uncategorized : 0 %> 道</div>
                </div>
            </a>
            <% } %>
        </div>
        <% } %>
    </div>
<% } else { %>

    <div class="panel">
        <% if (totalWrong > 0) { %>
        <div class="wrong-test-panel">
            <span class="panel-icon">🎯</span>
            <div>
                <div class="panel-title">错题重练</div>
                <div class="panel-desc">从错题中随机抽取题目进行测试，巩固薄弱知识点</div>
            </div>
            <div class="count-select">
                <label>抽取数量：</label>
                <input type="number" id="testCount" min="1" max="<%= totalWrong %>" value="<%= Math.min(5, totalWrong) %>">
                <span style="color:#b45309;font-size:0.85rem;">/ <%= totalWrong %> 道</span>
            </div>
            <button type="button" class="btn-wrong-test" onclick="startWrongTest()">📋 开始测试</button>
        </div>
        <% } %>

        <%-- 返回笔记本 --%>
        <div style="margin-bottom:12px;">
            <a href="wrong" style="color:#6366f1;text-decoration:none;font-size:0.85rem;">← 返回笔记本</a>
            <span style="color:#64748b;margin-left:8px;">📌 <strong><%= activeCategory %></strong></span>
        </div>

        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:12px;">
            <h2 style="margin:0;">❌ 错题回顾（共 <%= totalWrong %> 道）</h2>
            <% if (wrongList != null && !wrongList.isEmpty()) { %>
            <form method="post" action="wrong" style="display:inline"
                  onsubmit="return confirm('确认清空所有错题记录吗？')">
                <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                <input type="hidden" name="action" value="clear">
                <button type="submit" class="btn btn-sm btn-danger">🗑 清空错题</button>
            </form>
            <% } %>
        </div>

        <% if (wrongList == null || wrongList.isEmpty()) { %>
        <div style="text-align:center;padding:48px;color:#94a3b8;">
            <p style="font-size:3rem;">🎉</p>
            <p>暂无错题记录，继续保持！</p>
        </div>
        <% } else { %>
        <% int idx = 1; %>
        <% for (WrongQuestion wq : wrongList) {
            Question q = wq.getQuestion();
            if (q == null) continue; %>
        <div class="question-card wrong-card">
            <div class="question-header">
                <span class="question-num">错题 <%= idx %></span>
                <span class="badge <%= q.getTypeBadge() %>"><%= q.getTypeName() %></span>
                <select onchange="reCat(<%= wq.getId() %>, this.value)" style="margin-left:6px;padding:1px 4px;font-size:0.7rem;border:1px solid #e2e8f0;border-radius:3px;max-width:120px;">
                    <option value=""><%= wq.getCategory() != null && !wq.getCategory().isEmpty() ? wq.getCategory() : "未分类" %></option>
                    <% for (Map.Entry<String, Integer> e2 : catCounts.entrySet()) { if (!e2.getKey().equals(wq.getCategory())) { %>
                    <option value="<%= e2.getKey() %>"><%= e2.getKey() %></option>
                    <% }} %>
                    <option value="__new__">➕ 新建...</option>
                </select>
                <span style="color:#94a3b8;font-size:0.8rem;margin-left:8px;"><%= wq.getExamTime() %></span>
                <button type="button" class="btn btn-sm btn-secondary" onclick="deleteWrong(<%= wq.getId() %>, this)" title="移除错题">✕</button>
            </div>
            <div class="question-title"><%= q.getTitleHtml() %></div>
            <div class="options result-options"><%= q.getOptionsReviewHtml() %></div>
            <%
                String ua = wq.getUserAnswer();
                boolean noUa = ua == null || ua.trim().isEmpty() || "未作答".equals(ua.trim());
                String wlCorrect = Question.normalizeAnswer(q.getAnswer(), q.getType());
                String wlRefCode = q.getReferenceCode();
            %>
            <div class="answer-compare" style="display:block;">
                <% if (q.getType() == 6 && !noUa) { %>
                <div class="your-answer">你的答案：</div>
                <pre style="white-space:pre-wrap;word-break:break-word;background:#0f172a;color:#e2e8f0;padding:12px 14px;border-radius:8px;overflow:auto;max-height:320px;font-size:0.85rem;line-height:1.5;margin:6px 0 10px;"><code><%= escHtml(ua) %></code></pre>
                <% } else { %>
                <span class="your-answer">你的答案：<strong><%= noUa ? "未作答" : Question.normalizeAnswer(ua, q.getType()) %></strong></span>
                <% } %>
                <% if (q.getType() == 6 && (wlCorrect == null || wlCorrect.isEmpty()) && wlRefCode != null && !wlRefCode.isEmpty()) { %>
                <div class="correct-label">参考代码：</div>
                <pre style="white-space:pre-wrap;word-break:break-word;background:#f1f5f9;color:#0f172a;padding:12px 14px;border-radius:8px;overflow:auto;max-height:320px;font-size:0.85rem;line-height:1.5;margin:6px 0 10px;"><code><%= escHtml(wlRefCode) %></code></pre>
                <% } else { %>
                <span class="correct-label">正确答案：<strong><%= wlCorrect == null || wlCorrect.isEmpty() ? "见解析" : wlCorrect %></strong></span>
                <% } %>
            </div>
            <% if (q.hasExplanation()) { %>
            <div class="explanation-box">
                <div class="explanation-title">💡 解析</div>
                <div class="explanation-content"><%= q.getExplanationHtml() %></div>
            </div>
            <% } %>
        </div>
        <% idx++; %>
        <% } %>
        <% } %>
        <%
            request.setAttribute("baseUrl", "wrong?category=" + java.net.URLEncoder.encode(activeCategory, "UTF-8") + "&");
        %>
        <%@ include file="pagination.jsp" %>
    </div>
<% } %>
</div>

<form id="wrongTestForm" action="wrong" method="post" style="display:none;">
    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
    <input type="hidden" name="action" value="test">
    <input type="hidden" name="count" id="formTestCount">
</form>

<script>
function reCat(wqId, newCat) {
    if (!newCat) return;
    if (newCat === '__new__') {
        newCat = prompt('输入新分类名称：');
        if (!newCat) return;
    }
    var xhr = new XMLHttpRequest();
    xhr.open('POST', 'wrong', true);
    xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
    xhr.onload = function() { location.reload(); };
    xhr.send('_csrf=' + encodeURIComponent('<%= CsrfUtil.getToken(session) %>') + '&action=reclassify&id=' + wqId + '&category=' + encodeURIComponent(newCat));
}
function deleteWrong(wqId, btn) {
    if (!confirm('确认移除这道错题吗？')) return;
    btn.disabled = true;
    btn.textContent = '...';
    var xhr = new XMLHttpRequest();
    xhr.open('POST', 'wrong', true);
    xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
    xhr.onload = function() {
        // 移除该错题卡片，不刷新页面
        var card = btn.closest('.question-card');
        if (card) {
            card.style.transition = 'opacity 0.3s';
            card.style.opacity = '0';
            setTimeout(function() { card.remove(); }, 300);
        }
    };
    xhr.onerror = function() {
        btn.disabled = false;
        btn.textContent = '✕';
        alert('删除失败，请重试');
    };
    xhr.send('_csrf=' + encodeURIComponent('<%= CsrfUtil.getToken(session) %>') + '&action=delete&id=' + wqId);
}
function startWrongTest() {
    var countInput = document.getElementById('testCount');
    var count = parseInt(countInput.value);
    var max = parseInt(countInput.max);
    if (count < 1) { alert('至少选择 1 道题目'); return; }
    if (count > max) { alert('最多只能选择 ' + max + ' 道题目'); countInput.value = max; return; }
    var btn = event.target;
    btn.disabled = true;
    btn.textContent = '⏳ 组卷中...';
    document.getElementById('formTestCount').value = count;
    document.getElementById('wrongTestForm').submit();
}
</script>

<%@ include file="theme.jsp" %>
</body>
</html>
