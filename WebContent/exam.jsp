<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.Question, com.exam.model.User, com.exam.dao.WrongQuestionDAO, java.util.List, java.util.ArrayList, com.exam.util.CsrfUtil, org.json.JSONObject" %>
<%
    Object examPaperObj = request.getAttribute("examPaper");
    List<Question> examPaper = null;
    if (examPaperObj instanceof List) {
        examPaper = (List<Question>) examPaperObj;
    }
    String studentName = (String) request.getAttribute("studentName");
    String examKey = (String) request.getAttribute("examKey");
    String examSource = (String) request.getAttribute("examSource");
    boolean isExtractExam = "extract".equals(examSource);
    User examUser = (User) session.getAttribute("user");
    List<String> examCategories = examUser != null ? new WrongQuestionDAO().getCategoriesForUser(examUser.getId()) : new ArrayList<String>();

    if (examPaper == null || examPaper.isEmpty()) {
        response.sendRedirect(".");
        return;
    }

    String questionsJsonStr = (String) request.getAttribute("questionsJsonStr");
    if (questionsJsonStr == null) questionsJsonStr = "[]";
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>模拟考试 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=28">
    <%@ include file="mathjax.jsp" %>
</head>
<body>
<div class="container">
    <%-- ===== 底部悬浮按钮组 ===== --%>
    <div class="float-actions">
        <a href="javascript:history.back()" class="float-btn float-btn-back" title="返回">
            <span class="float-btn-icon">←</span>
            <span class="float-btn-text">返回</span>
        </a>
        <button type="button" class="float-btn float-btn-save" id="saveBtn" onclick="manualSave()" title="保存进度">
            <span class="float-btn-icon">💾</span>
            <span class="float-btn-text">保存</span>
            <span class="float-btn-status" id="saveStatusSide">已保存</span>
        </button>
        <button type="button" class="float-btn float-btn-answer" id="toggleAnswerFloat" onclick="toggleAnswers()" title="查看答案">
            <span class="float-btn-icon">🔍</span>
            <span class="float-btn-text">查看答案</span>
        </button>
        <button type="submit" class="float-btn float-btn-submit" id="submitFloatBtn" form="examForm" onclick="return confirmSubmit()" title="提交答卷">
            <span class="float-btn-icon">📤</span>
            <span class="float-btn-text">交卷</span>
        </button>
    </div>

    <div class="header">
        <h1>📝 模拟考试</h1>
        <p>考生：<strong><%= studentName %></strong> | 共 <strong><%= examPaper.size() %></strong> 题 | 总分 <strong><%= request.getAttribute("totalScore") != null ? request.getAttribute("totalScore") : "?" %></strong> 分
            <button type="button" class="btn btn-download" onclick="downloadPaper()" style="margin-left:16px;padding:6px 18px;font-size:14px;">📥 下载 Word 试卷</button>
        </p>
        <a href="dashboard" style="font-size:0.85rem;color:#6366f1;">← 返回仪表盘</a>
    </div>

    <%-- ===== 提取内容专用：隐藏题目操作栏 ===== --%>
    <% if (isExtractExam) { %>
    <div class="exam-hide-actions" id="examHideActions">
        <span class="exam-hidden-count" id="examHiddenCount">已隐藏 0 题</span>
        <button type="button" class="exam-hide-action-btn btn-restore" onclick="restoreAllHiddenExam()">🔓 一键恢复隐藏</button>
        <button type="button" class="exam-hide-action-btn btn-reset" onclick="resetAllAnswersExam()">🔄 一键重置</button>
    </div>
    <% } %>

    <%-- 倒计时已移除 — 考试不限时 --%>

    <%-- ===== 进度提示（自动恢复，仅异常时显示） ===== --%>
    <div class="resume-banner" id="resumeBanner" style="display:none;">
        <span>💾 检测到上次答题进度，已自动恢复</span>
        <button type="button" class="btn-ignore" onclick="clearProgress()" title="清除所有已保存的答题进度">清除进度</button>
    </div>

    <form action="correct" method="post" id="examForm" accept-charset="UTF-8">
        <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
        <input type="hidden" name="examKey" value="<%= examKey != null ? examKey : "" %>">
        <%
            // 阅读理解模式：短文只显示一次
            boolean isReadingMode = !examPaper.isEmpty() && examPaper.get(0).hasReadingPassage();
            if (isReadingMode) {
        %>
            <div class="reading-passage" style="background:#f8fafc;border-left:4px solid #6366f1;padding:20px 24px;border-radius:8px;margin-bottom:24px;line-height:2;font-size:1rem;">
                <div style="font-weight:700;color:#6366f1;margin-bottom:8px;">📖 Reading Passage</div>
                <%= examPaper.get(0).getReadingPassage() %>
            </div>
        <%
            }
            for (int i = 0; i < examPaper.size(); i++) {
                Question q = examPaper.get(i);
                int qNum = i + 1;
        %>
            <div class="question-card<%= isExtractExam ? " exam-extract" : "" %>" data-qindex="<%= i %>">
                <% if (isExtractExam) { %>
                <div class="exam-q-hidden-bar" onclick="toggleHideQuestionExam(<%= i %>)">
                    <span class="hidden-icon">🙈</span>
                    <span class="hidden-text">第 <%= qNum %> 题 - 已隐藏</span>
                    <span class="hidden-restore">点击恢复</span>
                </div>
                <% } %>
                <div class="question-header">
                    <span class="question-num">第 <%= qNum %> 题</span>
                    <span class="badge <%= q.getTypeBadge() %>"><%= q.getTypeName() %></span>
                    <span class="question-score">（<%= q.getScore() %> 分）</span>
                    <button type="button" class="exam-q-wrong-btn" onclick="event.stopPropagation();addToWrongBook(<%= i %>)" title="加入错题本">📌 加入错题本</button>
                    <% if (isExtractExam) { %>
                    <button type="button" class="exam-q-hide-btn" onclick="event.stopPropagation();toggleHideQuestionExam(<%= i %>)" title="隐藏此题">🙈</button>
                    <% } %>
                </div>
                <div class="question-title"><%= isReadingMode ? q.getQuestionOnly() : q.getTitleHtml() %></div>
                <div class="options"><%= q.getOptionsExamHtml(qNum) %></div>
                <div class="correct-answer-reveal" style="display:none;">
                    <div class="answer-reveal-head">✅ 正确答案：<span class="answer-reveal-text"><%= q.getAnswer() %></span></div>
                    <% if (q.getExplanation() != null && !q.getExplanation().isEmpty()) { %>
                    <div class="answer-reveal-explain"><strong>解析：</strong><%= q.getExplanation() %></div>
                    <% } %>
                </div>
            </div>
        <%
            }
        %>

        <div class="form-actions">
            <button type="submit" class="btn btn-primary btn-large" onclick="return confirmSubmit()">
                📤 提交答卷
            </button>
        </div>
    </form>

    <!-- 下载表单（隐藏） -->
    <form id="downloadForm" action="material" method="post" style="display:none;">
        <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
        <input type="hidden" name="action" value="download-word">
        <input type="hidden" name="questions" value="<%= questionsJsonStr.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;") %>">
    </form>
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
(function() {
    var TOTAL_QUESTIONS = <%= examPaper.size() %>;
    var TOTAL_SCORE = <%= examPaper.stream().mapToInt(q -> q.getScore()).sum() %>;
    var EXAM_KEY = '<%= examKey != null ? examKey : "" %>';
    var SAVE_INTERVAL = 15;

    // 题目数据（供"加入错题本"等 AJAX 使用）
    var EXAM_QUESTIONS_DATA = [
        <%
            for (int qi = 0; qi < examPaper.size(); qi++) {
                Question qq = examPaper.get(qi);
                if (qi > 0) out.print(",");
        %>
        {id:<%= qq.getId() %>,type:<%= qq.getType() %>,title:<%= org.json.JSONObject.quote(qq.getTitle() != null ? qq.getTitle() : "") %>,optionA:<%= org.json.JSONObject.quote(qq.getOptionA() != null ? qq.getOptionA() : "") %>,optionB:<%= org.json.JSONObject.quote(qq.getOptionB() != null ? qq.getOptionB() : "") %>,optionC:<%= org.json.JSONObject.quote(qq.getOptionC() != null ? qq.getOptionC() : "") %>,optionD:<%= org.json.JSONObject.quote(qq.getOptionD() != null ? qq.getOptionD() : "") %>,answer:<%= org.json.JSONObject.quote(qq.getAnswer() != null ? qq.getAnswer() : "") %>,explanation:<%= org.json.JSONObject.quote(qq.getExplanation() != null ? qq.getExplanation() : "") %>,referenceAnswer:<%= org.json.JSONObject.quote(qq.getReferenceAnswer() != null ? qq.getReferenceAnswer() : "") %>,score:<%= qq.getScore() %>}
        <% } %>
    ];

    // ========== 错题本分类选择 ==========
    var EXISTING_CATEGORIES = [<% for (int ci = 0; ci < examCategories.size(); ci++) { if (ci > 0) out.print(","); %><%= org.json.JSONObject.quote(examCategories.get(ci)) %><% } %>];
    var _pendingIdx = null;

    function openAddWrongModal() {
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

    window.onAddWrongCatChange = function() {
        var sel = document.getElementById('addWrongCatSelect');
        var inp = document.getElementById('addWrongCatInput');
        if (sel.value === '__new__') { inp.style.display = ''; inp.value = ''; inp.focus(); }
        else { inp.style.display = 'none'; inp.value = ''; }
    };

    window.closeAddWrong = function() {
        document.getElementById('addWrongOverlay').style.display = 'none';
        _pendingIdx = null;
    };

    window.confirmAddWrong = function() {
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
        var idx = _pendingIdx;
        window.closeAddWrong();
        doAddToWrongBook(idx, category);
    };

    function doAddToWrongBook(idx, category) {
        var q = EXAM_QUESTIONS_DATA[idx];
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

        var btn = document.querySelector('.question-card[data-qindex="' + idx + '"] .exam-q-wrong-btn');
        if (btn) { btn.textContent = '⏳ 添加中...'; btn.disabled = true; }

        var xhr = new XMLHttpRequest();
        xhr.open('POST', 'wrong', true);
        xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
        xhr.onload = function() {
            try {
                var resp = JSON.parse(xhr.responseText);
                if (resp.ok) {
                    if (btn) { btn.textContent = '✅ 已加入'; btn.style.color = '#00b894'; }
                } else {
                    var msg = resp.error || '失败';
                    if (btn) { btn.textContent = msg; btn.disabled = false; btn.style.color = '#f59e0b';
                        setTimeout(function() { btn.textContent = '📌 加入错题本'; btn.style.color = ''; }, 2500); }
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

    // ========== 答案自动保存 ==========
    function collectAnswers() {
        var answers = {};
        var form = document.getElementById('examForm');
        var inputs = form.querySelectorAll('input');
        var checkedNames = {};

        inputs.forEach(function(inp) {
            if (inp.type === 'radio' && inp.checked) {
                answers[inp.name] = inp.value;
                checkedNames[inp.name] = true;
            }
        });
        inputs.forEach(function(inp) {
            if (inp.type === 'checkbox' && inp.checked) {
                if (!answers[inp.name]) answers[inp.name] = '';
                answers[inp.name] += inp.value;
            }
        });
        Object.keys(answers).forEach(function(name) {
            var chkInputs = form.querySelectorAll('input[type="checkbox"][name="' + name + '"]');
            if (chkInputs.length > 0 && answers[name]) {
                answers[name] = answers[name].split('').sort().join('');
                checkedNames[name] = true;
            }
        });
        inputs.forEach(function(inp) {
            if (inp.type === 'text' && inp.value.trim() !== '') {
                var name = inp.name;
                if (answers[name] && answers[name] !== '') {
                    answers[name] = answers[name] + '；' + inp.value.trim();
                } else {
                    answers[name] = inp.value.trim();
                }
                checkedNames[name] = true;
            }
        });
        var textareas = form.querySelectorAll('textarea');
        textareas.forEach(function(ta) {
            if (ta.value.trim() !== '') {
                answers[ta.name] = ta.value.trim();
                checkedNames[ta.name] = true;
            }
        });
        return answers;
    }

    function saveAllAnswers(callback) {
        if (!EXAM_KEY) {
            if (callback) callback();
            return;
        }
        var answers = collectAnswers();
        try {
            localStorage.setItem('exam_answers_' + EXAM_KEY, JSON.stringify(answers));
        } catch(e) {}

        var csrf = document.querySelector('[name="_csrf"]').value;
        var xhr = new XMLHttpRequest();
        xhr.open('POST', 'exam-progress?action=save&_csrf=' + encodeURIComponent(csrf), true);
        xhr.setRequestHeader('Content-Type', 'application/json;charset=UTF-8');
        xhr.onload = function() {
            if (xhr.status === 200) {
                var status = document.getElementById('saveStatus');
                var statusSide = document.getElementById('saveStatusSide');
                if (status) {
                    try {
                        var resp = JSON.parse(xhr.responseText);
                        if (resp.ok) {
                            status.textContent = '已保存';
                            status.style.color = '';
                            if (statusSide) { statusSide.textContent = '已保存'; statusSide.style.color = ''; }
                        } else {
                            status.textContent = '保存失败';
                            status.style.color = '#ef4444';
                            if (statusSide) { statusSide.textContent = '失败'; statusSide.style.color = '#ef4444'; }
                        }
                    } catch(e) {
                        status.textContent = '已保存';
                        if (statusSide) { statusSide.textContent = '已保存'; statusSide.style.color = ''; }
                    }
                    status.style.opacity = '1';
                    setTimeout(function() {
                        if (status) status.style.opacity = '0.4';
                    }, 1500);
                }
            } else {
                var status = document.getElementById('saveStatus');
                var statusSide = document.getElementById('saveStatusSide');
                if (status) {
                    status.textContent = '保存失败';
                    status.style.color = '#ef4444';
                }
                if (statusSide) { statusSide.textContent = '失败'; statusSide.style.color = '#ef4444'; }
            }
            if (callback) callback();
        };
        xhr.onerror = function() {
            if (callback) callback();
        };
        var body = JSON.stringify({
            answers: answers,
            deadline: 0
        });
        xhr.send(body);
    }

    function markDirty() {
        var status = document.getElementById('saveStatus');
        if (status) { status.textContent = '保存中...'; status.style.opacity = '1'; }
        var statusSide = document.getElementById('saveStatusSide');
        if (statusSide) { statusSide.textContent = '未保存'; statusSide.style.color = '#fbbf24'; }
        if (EXAM_KEY) {
            try {
                var answers = collectAnswers();
                localStorage.setItem('exam_answers_' + EXAM_KEY, JSON.stringify(answers));
            } catch(e) {}
        }
    }

    var form = document.getElementById('examForm');
    var allInputs = form.querySelectorAll('input');
    allInputs.forEach(function(inp) {
        if (inp.type === 'radio' || inp.type === 'text' || inp.type === 'checkbox') {
            inp.addEventListener('change', markDirty);
        }
    });
    form.querySelectorAll('textarea').forEach(function(ta) {
        ta.addEventListener('input', markDirty);
    });

    var saveTimer = setInterval(function() {
        saveAllAnswers();
    }, SAVE_INTERVAL * 1000);

    // ========== 断点续考：自动恢复进度 ==========
    var savedAnswers = null;
    var isSubmitting = false;

    function cleanOldProgress() {
        if (!EXAM_KEY) return;
        try {
            var keysToRemove = [];
            for (var i = 0; i < localStorage.length; i++) {
                var key = localStorage.key(i);
                if (key && key.indexOf('exam_answers_') === 0 && key !== 'exam_answers_' + EXAM_KEY) {
                    keysToRemove.push(key);
                }
            }
            keysToRemove.forEach(function(k) { localStorage.removeItem(k); });
        } catch(e) {}
    }

    function applyAnswersToForm(answers) {
        if (!answers) return;
        var keys = Object.keys(answers);
        if (keys.length === 0) return;
        keys.forEach(function(name) {
            var val = answers[name];
            var inputs = document.getElementsByName(name);
            if (inputs.length === 0) return;

            if (inputs[0].type === 'radio') {
                for (var i = 0; i < inputs.length; i++) {
                    if (inputs[i].value === val) {
                        inputs[i].checked = true;
                        break;
                    }
                }
            } else if (inputs[0].type === 'checkbox') {
                for (var i = 0; i < val.length; i++) {
                    var ch = val.charAt(i);
                    for (var j = 0; j < inputs.length; j++) {
                        if (inputs[j].value === ch && inputs[j].type === 'checkbox') {
                            inputs[j].checked = true;
                            break;
                        }
                    }
                }
            } else if (inputs[0].type === 'text') {
                var parts = val.split('；');
                for (var i = 0; i < inputs.length && i < parts.length; i++) {
                    inputs[i].value = parts[i];
                }
            } else if (inputs[0].tagName === 'TEXTAREA') {
                inputs[0].value = val;
            }
        });
    }

    function loadSavedAnswers() {
        cleanOldProgress();
        var restored = false;

        try {
            var raw = localStorage.getItem('exam_answers_' + EXAM_KEY);
            if (raw) {
                savedAnswers = JSON.parse(raw);
                if (Object.keys(savedAnswers).length > 0) {
                    applyAnswersToForm(savedAnswers);
                    restored = true;
                }
            }
        } catch(e) {}

        if (EXAM_KEY) {
            var xhr = new XMLHttpRequest();
            xhr.open('GET', 'exam-progress?action=load&forceResume=1', true);
            xhr.onload = function() {
                if (xhr.status === 200) {
                    try {
                        var resp = JSON.parse(xhr.responseText);
                        if (resp.ok && resp.answers) {
                            var keys = Object.keys(resp.answers);
                            if (keys.length > 0) {
                                savedAnswers = resp.answers;
                                applyAnswersToForm(resp.answers);
                                restored = true;
                                var syncKey = resp.examKey || EXAM_KEY;
                                try {
                                    localStorage.setItem('exam_answers_' + syncKey, JSON.stringify(resp.answers));
                                } catch(e) {}
                                document.getElementById('resumeBanner').style.display = 'flex';
                            }
                        }
                    } catch(e) {}
                }
            };
            xhr.send();
        }

        if (restored) {
            document.getElementById('resumeBanner').style.display = 'flex';
        }
    }

    window.clearProgress = function() {
        var form = document.getElementById('examForm');
        form.querySelectorAll('input[type="radio"]:checked').forEach(function(r) { r.checked = false; });
        form.querySelectorAll('input[type="checkbox"]:checked').forEach(function(c) { c.checked = false; });
        form.querySelectorAll('input[type="text"]').forEach(function(t) { t.value = ''; });
        form.querySelectorAll('textarea').forEach(function(ta) { ta.value = ''; });
        cleanOldProgress();
        try { localStorage.removeItem('exam_answers_' + EXAM_KEY); } catch(e) {}
        if (EXAM_KEY) {
            var csrf = document.querySelector('[name="_csrf"]').value;
            var xhr = new XMLHttpRequest();
            xhr.open('POST', 'exam-progress?action=clear&_csrf=' + encodeURIComponent(csrf), true);
            xhr.send();
        }
        document.getElementById('resumeBanner').style.display = 'none';
        var saveStatus = document.getElementById('saveStatus');
        var saveStatusSide = document.getElementById('saveStatusSide');
        if (saveStatus) { saveStatus.textContent = '未保存'; saveStatus.style.color = '#fbbf24'; }
        if (saveStatusSide) { saveStatusSide.textContent = '已清除'; saveStatusSide.style.color = '#94a3b8'; }
    };

    loadSavedAnswers();

    // ========== 手动保存 ==========
    window.manualSave = function() {
        var btn = document.getElementById('saveBtn');
        if (!btn) return;
        var iconEl = btn.querySelector('.float-btn-icon');
        var textEl = btn.querySelector('.float-btn-text');
        var statusEl = document.getElementById('saveStatusSide');
        iconEl.textContent = '⏳';
        textEl.textContent = '保存中';
        if (statusEl) { statusEl.textContent = '...'; statusEl.style.color = ''; }
        btn.disabled = true;
        saveAllAnswers(function() {
            iconEl.textContent = '💾';
            textEl.textContent = '已保存';
            if (statusEl) { statusEl.textContent = '已保存'; statusEl.style.color = '#10b981'; }
            btn.classList.add('save-success');
            var timerStatus = document.getElementById('saveStatus');
            if (timerStatus) { timerStatus.textContent = '已保存'; timerStatus.style.color = ''; timerStatus.style.opacity = '1'; }
            setTimeout(function() {
                btn.classList.remove('save-success');
                btn.disabled = false;
                if (timerStatus) timerStatus.style.opacity = '0.4';
            }, 2000);
        });
    };

    // ========== 查看答案（切换显示/隐藏） ==========
    var answersVisible = false;
    window.toggleAnswers = function() {
        answersVisible = !answersVisible;
        var reveals = document.querySelectorAll('.correct-answer-reveal');
        reveals.forEach(function(el) {
            el.style.display = answersVisible ? 'block' : 'none';
        });
        // MathJax 在 display:none 元素中可能无法正确测量和渲染，
        // 切换为可见后需要通知 MathJax 重新排版
        if (answersVisible && window.MathJax && MathJax.typesetPromise) {
            MathJax.typesetPromise([document.querySelector('.container')]).catch(function(){});
        }
        var floatBtn = document.getElementById('toggleAnswerFloat');
        if (floatBtn) {
            var icon = floatBtn.querySelector('.float-btn-icon');
            var text = floatBtn.querySelector('.float-btn-text');
            if (answersVisible) {
                if (icon) icon.textContent = '🙈';
                if (text) text.textContent = '隐藏答案';
                floatBtn.classList.add('shown');
            } else {
                if (icon) icon.textContent = '🔍';
                if (text) text.textContent = '查看答案';
                floatBtn.classList.remove('shown');
            }
        }
    };

    // ========== 下载试卷 ==========
    window.downloadPaper = function() {
        document.getElementById('downloadForm').submit();
    };

    // ========== 提交确认 ==========
    window.confirmSubmit = function() {
        var unanswered = 0;
        var uniqueNames = {};
        var form = document.getElementById('examForm');
        var inputs = form.querySelectorAll('input');
        inputs.forEach(function(inp) {
            if (inp.type === 'radio' && inp.checked) uniqueNames[inp.name] = true;
            if (inp.type === 'checkbox' && inp.checked) uniqueNames[inp.name] = true;
            if (inp.type === 'text' && inp.value.trim() !== '') uniqueNames[inp.name] = true;
        });
        form.querySelectorAll('textarea').forEach(function(ta) {
            if (ta.value.trim() !== '') uniqueNames[ta.name] = true;
        });
        unanswered = TOTAL_QUESTIONS - Object.keys(uniqueNames).length;
        var confirmed;
        if (unanswered > 0) {
            confirmed = confirm('还有 ' + unanswered + ' 道题未作答，确认提交吗？');
        } else {
            confirmed = confirm('确认提交答卷吗？提交后将立即批改并显示成绩。');
        }
        if (confirmed) {
            isSubmitting = true;
            saveAllAnswers();
            try { localStorage.removeItem('exam_answers_' + EXAM_KEY); } catch(e) {}
        }
        return confirmed;
    };

    window.addEventListener('beforeunload', function() {
        if (!EXAM_KEY || isSubmitting) return;
        var answers = collectAnswers();
        if (Object.keys(answers).length === 0) return;
        var csrf = document.querySelector('[name="_csrf"]').value;
        var body = JSON.stringify({ answers: answers, deadline: DEADLINE });
        var blob = new Blob([body], { type: 'application/json;charset=UTF-8' });
        navigator.sendBeacon('exam-progress?action=save&_csrf=' + encodeURIComponent(csrf), blob);
    });

    document.addEventListener('visibilitychange', function() {
        if (document.hidden && EXAM_KEY && !isSubmitting) {
            var answers = collectAnswers();
            if (Object.keys(answers).length === 0) return;
            var csrf = document.querySelector('[name="_csrf"]').value;
            var body = JSON.stringify({ answers: answers, deadline: DEADLINE });
            var blob = new Blob([body], { type: 'application/json;charset=UTF-8' });
            navigator.sendBeacon('exam-progress?action=save&_csrf=' + encodeURIComponent(csrf), blob);
        }
    });

    // ========== 手动加入错题本（所有考试类型）==========
    window.addToWrongBook = function(idx) {
        var q = EXAM_QUESTIONS_DATA[idx];
        if (!q) {
            console.error('addToWrongBook: question not found at index', idx);
            return;
        }
        _pendingIdx = idx;
        openAddWrongModal();
    };

    <% if (isExtractExam) { %>
    // ========== 隐藏题目功能（仅提取内容考试）==========
    var HIDDEN_KEY = (function() {
        var ids = [];
        for (var i = 0; i < EXAM_QUESTIONS_DATA.length; i++) {
            ids.push(EXAM_QUESTIONS_DATA[i].id);
        }
        return 'exam_hidden_' + ids.join(',');
    })();

    var examHiddenQuestions = {};
    if (HIDDEN_KEY) {
        try {
            var savedHidden = localStorage.getItem(HIDDEN_KEY);
            if (savedHidden) {
                examHiddenQuestions = JSON.parse(savedHidden);
            }
        } catch(e) { examHiddenQuestions = {}; }
    }

    function saveHiddenState() {
        if (!HIDDEN_KEY) return;
        try {
            localStorage.setItem(HIDDEN_KEY, JSON.stringify(examHiddenQuestions));
        } catch(e) {}
    }

    window.toggleHideQuestionExam = function(idx) {
        var card = document.querySelector('.question-card[data-qindex="' + idx + '"]');
        if (!card) return;
        if (examHiddenQuestions[idx]) {
            // 恢复显示：不清空选项，DOM 状态原样保留
            delete examHiddenQuestions[idx];
            card.classList.remove('q-hidden-exam');
        } else {
            // 隐藏：只加 CSS 类，不清除任何已选选项
            examHiddenQuestions[idx] = true;
            card.classList.add('q-hidden-exam');
        }
        saveHiddenState();
        updateExamHiddenCount();
    };

    window.restoreAllHiddenExam = function() {
        Object.keys(examHiddenQuestions).forEach(function(idx) {
            var card = document.querySelector('.question-card[data-qindex="' + idx + '"]');
            if (card) card.classList.remove('q-hidden-exam');
        });
        examHiddenQuestions = {};
        saveHiddenState();
        updateExamHiddenCount();
    };

    // ========== 手动加入错题本 ==========
    window.addToWrongBook = function(idx) {
        var q = EXAM_QUESTIONS_DATA[idx];
        if (!q) {
            console.error('addToWrongBook: question not found at index', idx);
            return;
        }
        _pendingIdx = idx;
        openAddWrongModal();
    };

    window.resetAllAnswersExam = function() {
        restoreAllHiddenExam();
        var f = document.getElementById('examForm');
        f.querySelectorAll('input[type="radio"]:checked').forEach(function(r) { r.checked = false; });
        f.querySelectorAll('input[type="checkbox"]:checked').forEach(function(c) { c.checked = false; });
        f.querySelectorAll('input[type="text"]').forEach(function(t) { t.value = ''; });
        f.querySelectorAll('textarea').forEach(function(ta) { ta.value = ''; });
        markDirty();
        saveAllAnswers();
    };

    function updateExamHiddenCount() {
        var count = Object.keys(examHiddenQuestions).length;
        var el = document.getElementById('examHiddenCount');
        if (el) {
            if (count > 0) {
                el.textContent = '已隐藏 ' + count + ' 题';
                el.classList.add('show');
            } else {
                el.classList.remove('show');
            }
        }
    }
    // 页面加载时恢复隐藏题目的视觉状态
    function restoreHiddenVisual() {
        Object.keys(examHiddenQuestions).forEach(function(idx) {
            var card = document.querySelector('.question-card[data-qindex="' + idx + '"]');
            if (card) card.classList.add('q-hidden-exam');
        });
        updateExamHiddenCount();
    }
    restoreHiddenVisual();
    <% } %>

})();
</script>
<%@ include file="theme.jsp" %>
</body>
</html>