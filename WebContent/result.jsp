<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.Question, com.exam.model.User, com.exam.dao.WrongQuestionDAO, java.util.List, java.util.ArrayList, com.exam.util.CsrfUtil" %>
<%
    String examSource = (String) session.getAttribute("examSource");
    boolean isMaterial = "material".equals(examSource);
    boolean isProgram = "program".equals(examSource);
    String studentName = (String) request.getAttribute("studentName");
    int earnedScore = (Integer) request.getAttribute("earnedScore");
    int totalScore = (Integer) request.getAttribute("totalScore");
    int totalCount = (Integer) request.getAttribute("totalCount");
    int correctCount = (Integer) request.getAttribute("correctCount");
    @SuppressWarnings("unchecked")
    List<Question> wrongQuestions = (List<Question>) request.getAttribute("wrongQuestions");
    double percent = totalScore > 0 ? (earnedScore * 100.0 / totalScore) : 0;
    User resultUser = (User) session.getAttribute("user");
    List<String> resultCategories = resultUser != null ? new WrongQuestionDAO().getCategoriesForUser(resultUser.getId()) : new ArrayList<String>();
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>批改结果 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=39">
    <%@ include file="mathjax.jsp" %>
</head>
<body>
<div class="container">
    <div class="header">
        <h1>📊 批改结果</h1>
    </div>

    <%-- 成绩卡片 --%>
    <div class="result-card">
        <div class="result-score <%= percent >= 60 ? "pass" : "fail" %>">
            <div class="score-number"><%= earnedScore %></div>
            <div class="score-total">/ <%= totalScore %> 分</div>
        </div>
        <div class="result-info">
            <p>考生：<strong><%= studentName %></strong></p>
            <p>正确率：<strong><%= String.format("%.0f%%", percent) %></strong></p>
            <p>正确 <strong><%= correctCount %></strong> 题 / 共 <strong><%= totalCount %></strong> 题</p>
            <p class="result-verdict">
                <%= percent >= 90 ? "🏆 优秀！" : percent >= 60 ? "👍 及格" : "📚 继续加油！" %>
            </p>
        </div>
    </div>

    <%-- 错题列表 --%>
    <% if (wrongQuestions != null && !wrongQuestions.isEmpty()) { %>
    <div class="panel">
        <h2> 错题回顾（<%= wrongQuestions.size() %> 道）
            <button type="button" class="btn btn-sm" onclick="addAllToWrongBook()" style="margin-left:16px;background:#6366f1;color:#fff;border:none;padding:6px 16px;border-radius:8px;cursor:pointer;">
                📥 全部加入错题本
            </button>
            <span id="wrongBookStatus" style="font-size:0.85rem;color:#94a3b8;margin-left:8px;"></span>
        </h2>
        <% int i = 1; %>
        <% for (Question q : wrongQuestions) { %>
        <div class="question-card wrong-card">
            <div class="question-header">
                <span class="question-num">错题 <%= i %></span>
                <span class="badge <%= q.getTypeBadge() %>"><%= q.getTypeName() %></span>
                <button type="button" class="exam-q-wrong-btn" onclick="addWrongToBook(<%= i - 1 %>)" title="加入错题本"
                    style="margin-left:12px;background:none;border:1px solid #94a3b8;border-radius:6px;padding:2px 10px;cursor:pointer;font-size:0.85rem;">
                    📌 加入错题本
                </button>
            </div>
            <div class="question-title"><%= q.getType() == 6 ? q.getProgrammingTitleHtml() : q.getTitleHtml() %></div>
            <% if (q.getType() != 3 && q.getType() != 5 && q.getType() != 6) { %>
            <div class="options result-options"><%= q.getOptionsReviewHtml() %></div>
            <% } else if (q.getType() == 5) { %>
            <div class="short-answer-review">
                <div class="your-answer"><strong>你的答案：</strong><%= Question.escapeHtml(q.getUserAnswerDisplay()) %></div>
                <div class="correct-label"><strong>参考答案：</strong><%= Question.escapeHtml(q.getReferenceAnswer() != null ? q.getReferenceAnswer() : q.getAnswer()) %></div>
            </div>
            <% } else if (q.getType() == 6) { %>
            <div class="code-review">
                <div class="your-answer"><strong>你的代码：</strong></div>
                <pre class="code-block"><%= Question.escapeHtml(q.getUserAnswer()) %></pre>
                <% if (q.hasAiJudgment()) { %>
                <div class="judge-result"><strong>⚖️ 判题结果：</strong><%= Question.escapeHtml(q.getAiJudgment()) %></div>
                <% } %>
                <% if (q.getReferenceCode() != null && !q.getReferenceCode().isEmpty()) { %>
                <div class="correct-label"><strong>参考代码：</strong></div>
                <pre class="code-block"><%= Question.escapeHtml(q.getReferenceCode()) %></pre>
                <% } %>
            </div>
            <% } %>
            <div class="answer-compare">
                <% if (q.getType() != 5 && q.getType() != 6) { %>
                <span class="your-answer">你的答案：<strong><%= q.getUserAnswerDisplay() %></strong></span>
                <span class="correct-label">正确答案：<strong><%= q.getAnswer() %></strong></span>
                <% } %>
            </div>
            <% if ((q.getType() == 3 || q.getType() == 5) && q.hasAiJudgment()) { %>
            <div class="explanation-box" style="margin-top:12px;background:linear-gradient(135deg,#fef3c7 0%,#fffbeb 100%);border-color:#fcd34d;">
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
        <% i++; %>
        <% } %>
    </div>
    <% } else { %>
    <div class="panel perfect-panel">
        <h2>🎉 全部正确！满分通过！</h2>
    </div>
    <% } %>

    <%-- 考研场景：薄弱知识点提示 --%>
    <% if (wrongQuestions != null && !wrongQuestions.isEmpty()) { %>
    <div class="panel" style="background:#fff7ed;border-left:4px solid #f97316;margin-bottom:24px;">
        <h3 style="color:#c2410c;">💡 薄弱知识点提醒</h3>
        <p style="color:#9a3412;font-size:0.9rem;">
            本次考试有 <strong><%= wrongQuestions.size() %></strong> 道错题。
            建议将这些题目加入错题本，系统会按知识点分类帮你针对性复习。
            也可以针对错误的知识点，让 AI 生成更多同类变式题，避免重复犯错。
        </p>
        <div style="margin-top:12px;">
            <a href="wrong" class="quick-btn quick-btn-accent" style="font-size:0.85rem;">📝 去错题本复习</a>
            <a href="aiexam" class="quick-btn quick-btn-secondary" style="font-size:0.85rem;">🤖 AI 出同类题</a>
        </div>
    </div>
    <% } %>

    <div class="form-actions">
        <% if (isMaterial) { %>
            <a href="material" class="btn btn-primary">📄 再次上传文件出题</a>
        <% } else if (isProgram) { %>
            <a href="program" class="btn btn-primary">💻 再出编程题</a>
        <% } else { %>
            <a href="aiexam" class="btn btn-primary">📝 继续刷题</a>
        <% } %>
        <a href="score" class="btn btn-secondary">📊 查看成绩单</a>
        <a href="dashboard" class="btn-back">← 仪表盘</a>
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
    // ========== 错题数据（供"加入错题本"按钮使用）==========
    var WRONG_QUESTIONS_DATA = [
        <%
            if (wrongQuestions != null) {
                for (int wi = 0; wi < wrongQuestions.size(); wi++) {
                    Question wq = wrongQuestions.get(wi);
                    if (wi > 0) out.print(",");
        %>
        {id:<%= wq.getId() %>,type:<%= wq.getType() %>,title:<%= org.json.JSONObject.quote(wq.getTitle() != null ? wq.getTitle() : "") %>,optionA:<%= org.json.JSONObject.quote(wq.getOptionA() != null ? wq.getOptionA() : "") %>,optionB:<%= org.json.JSONObject.quote(wq.getOptionB() != null ? wq.getOptionB() : "") %>,optionC:<%= org.json.JSONObject.quote(wq.getOptionC() != null ? wq.getOptionC() : "") %>,optionD:<%= org.json.JSONObject.quote(wq.getOptionD() != null ? wq.getOptionD() : "") %>,answer:<%= org.json.JSONObject.quote(wq.getAnswer() != null ? wq.getAnswer() : "") %>,explanation:<%= org.json.JSONObject.quote(wq.getExplanation() != null ? wq.getExplanation() : "") %>,referenceAnswer:<%= org.json.JSONObject.quote(wq.getReferenceAnswer() != null ? wq.getReferenceAnswer() : "") %>,score:<%= wq.getScore() %>}
        <%      }
            }
        %>
    ];

    // ========== 已有错题本分类 & 分类选择弹窗 ==========
    var EXISTING_CATEGORIES = [<% for (int ci = 0; ci < resultCategories.size(); ci++) { if (ci > 0) out.print(","); %><%= org.json.JSONObject.quote(resultCategories.get(ci)) %><% } %>];
    var _pendingIdx = null;   // 单个错题的索引
    var _pendingAll = false;  // 是否"全部加入"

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
        if (sel.value === '__new__') { inp.style.display = ''; inp.value = ''; inp.focus(); }
        else { inp.style.display = 'none'; inp.value = ''; }
    }
    function closeAddWrong() {
        document.getElementById('addWrongOverlay').style.display = 'none';
        _pendingIdx = null; _pendingAll = false;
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
        var idx = _pendingIdx, all = _pendingAll;
        closeAddWrong();
        if (all) { doAddAllToWrongBook(category); }
        else { doAddSingleToWrongBook(idx, category); }
    }

    // ========== 单道错题加入错题本 ==========
    window.addWrongToBook = function(idx) {
        var q = WRONG_QUESTIONS_DATA[idx];
        if (!q) { console.error('addWrongToBook: question not found at index', idx); return; }
        _pendingIdx = idx; _pendingAll = false;
        openAddWrong();
    };
    function doAddSingleToWrongBook(idx, category) {
        var q = WRONG_QUESTIONS_DATA[idx];
        if (!q) return;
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

        // 找到对应卡片的按钮
        var cards = document.querySelectorAll('.question-card.wrong-card');
        var btn = cards[idx] ? cards[idx].querySelector('.exam-q-wrong-btn') : null;
        if (btn) { btn.textContent = '⏳ 添加中...'; btn.disabled = true; }

        var xhr = new XMLHttpRequest();
        xhr.open('POST', 'wrong', true);
        xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
        xhr.onload = function() {
            try {
                var resp = JSON.parse(xhr.responseText);
                if (resp.ok) {
                    if (btn) { btn.textContent = '✅ 已加入'; btn.style.color = '#00b894'; btn.style.borderColor = '#00b894'; }
                } else {
                    var msg = resp.error || '失败';
                    if (btn) { btn.textContent = msg; btn.disabled = false; btn.style.color = '#f59e0b';
                        setTimeout(function() { btn.textContent = '📌 加入错题本'; btn.style.color = ''; btn.style.borderColor = ''; }, 2500); }
                }
            } catch(e) {
                if (btn) { btn.textContent = '📌 加入错题本'; btn.disabled = false; }
            }
        };
        xhr.onerror = function() {
            if (btn) { btn.textContent = '📌 加入错题本'; btn.disabled = false; }
        };
        xhr.send(params);
    }

    // ========== 全部错题加入错题本 ==========
    window.addAllToWrongBook = function() {
        if (WRONG_QUESTIONS_DATA.length === 0) return;
        _pendingIdx = null; _pendingAll = true;
        openAddWrong();
    };
    function doAddAllToWrongBook(category) {
        var statusEl = document.getElementById('wrongBookStatus');
        var total = WRONG_QUESTIONS_DATA.length;
        var done = 0;
        var failed = 0;

        function updateStatus() {
            if (statusEl) {
                statusEl.textContent = '已处理 ' + done + ' / ' + total + (failed > 0 ? '（' + failed + ' 道失败）' : '');
            }
        }
        updateStatus();

        WRONG_QUESTIONS_DATA.forEach(function(q, idx) {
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
                        var cards = document.querySelectorAll('.question-card.wrong-card');
                        var btn = cards[idx] ? cards[idx].querySelector('.exam-q-wrong-btn') : null;
                        if (btn) { btn.textContent = '✅ 已加入'; btn.style.color = '#00b894'; btn.style.borderColor = '#00b894'; }
                    } else {
                        failed++;
                    }
                } catch(e) { failed++; }
                done++;
                updateStatus();
            };
            xhr.onerror = function() { failed++; done++; updateStatus(); };
            xhr.send(params);
        });
    }

    // 复制题干中的样例块（【样例输入】/【样例输出】）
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
</div>
<%@ include file="theme.jsp" %>
</body>
</html>
