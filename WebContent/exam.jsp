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

    // 收集所有阅读短文的重点词汇（word→meaning），供「点读笔」查词用
    java.util.LinkedHashMap<String, String> readingVocab = new java.util.LinkedHashMap<>();
    if (examPaper != null) {
        for (Question _qq : examPaper) {
            String _vj = _qq.getPassageVocabulary();
            if (_vj == null || _vj.trim().isEmpty()) continue;
            try {
                org.json.JSONArray _arr = new org.json.JSONArray(_vj);
                for (int _vi = 0; _vi < _arr.length(); _vi++) {
                    org.json.JSONObject _o = _arr.optJSONObject(_vi);
                    if (_o == null) continue;
                    String _w = _o.optString("word", "").trim();
                    String _m = _o.optString("meaning", "").trim();
                    if (!_w.isEmpty() && !_m.isEmpty()) readingVocab.put(_w.toLowerCase(), _m);
                }
            } catch (Exception ignore) {}
        }
    }
    StringBuilder _vocabJs = new StringBuilder();
    int _vc = 0;
    for (java.util.Map.Entry<String, String> _e : readingVocab.entrySet()) {
        if (_vc++ > 0) _vocabJs.append(",");
        _vocabJs.append(JSONObject.quote(_e.getKey())).append(":").append(JSONObject.quote(_e.getValue()));
    }
    String readingVocabJs = _vocabJs.toString();
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>模拟考试 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=44">
    <style>
        .container { max-width: 1400px; }
        .reading-layout { display: flex; gap: 20px; align-items: flex-start; margin-bottom: 24px; }
        .reading-passage-col { flex: 0 0 48%; position: sticky; top: 16px; background: #f8fafc; border-left: 4px solid #6366f1; padding: 20px; border-radius: 8px; line-height: 1.9; font-size: 1rem; max-height: 78vh; overflow-y: auto; box-sizing: border-box; }
        .reading-passage-title { font-weight: 700; color: #6366f1; margin-bottom: 12px; font-size: 1.05rem; line-height: 1.4; }
        .rs-zh { display: none; }
        .gloss { font-size: 0.82em; color: #0ea5e9; }
        .reading-questions-col { flex: 1 1 52%; min-width: 0; max-height: 82vh; overflow-y: auto; padding-right: 4px; }
        .reading-pager { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 14px; background: #eef2ff; border: 1px solid #c7d2fe; border-radius: 10px; margin-bottom: 16px; }
        .reading-pager-bottom { margin-bottom: 0; margin-top: 20px; background: #eef2ff; }
        .reading-pager-btn { padding: 9px 20px; border: 1px solid #6366f1; border-radius: 8px; background: #fff; color: #4f46e5; cursor: pointer; font-size: 0.9rem; font-weight: 600; }
        .reading-pager-btn:hover:not(:disabled) { background: #6366f1; border-color: #6366f1; color: #fff; }
        .reading-pager-btn:disabled { opacity: 0.4; cursor: not-allowed; }
        .reading-pager-info { font-size: 0.95rem; color: #3730a3; font-weight: 700; white-space: nowrap; }
        .reading-question { display: none; }
        .reading-question.reading-active { display: block; }
        .reading-questions-col .question-card { margin-bottom: 20px; }

        /* 编程题：题目左半、编辑器右半（中间分隔条可拖拽调节宽度） */
        .program-split { display: flex; gap: 0; align-items: flex-start; }
        .program-statement { flex: 0 0 auto; width: 40%; min-width: 260px; position: sticky; top: 16px; max-height: calc(100vh - 280px); overflow-y: auto; background: #f8fafc; border-left: 4px solid #6366f1; padding: 16px 18px; border-radius: 8px; line-height: 1.75; box-sizing: border-box; }
        .program-divider { flex: 0 0 16px; align-self: stretch; cursor: col-resize; position: relative; box-sizing: border-box; -webkit-user-select: none; user-select: none; touch-action: none; }
        .program-divider::before { content: ''; position: absolute; left: 7px; top: 0; bottom: 0; width: 3px; background: #cbd5e1; border-radius: 2px; transition: background 0.15s, box-shadow 0.15s; }
        .program-divider:hover::before, .program-divider.dragging::before { background: #6366f1; box-shadow: 0 0 0 4px rgba(99,102,241,0.15); }
        .program-editor { flex: 1 1 auto; min-width: 300px; }
        body.program-resizing { -webkit-user-select: none; user-select: none; }
        .program-statement .question-title { font-size: 1.2rem !important; line-height: 1.75; margin-bottom: 0; }
        .program-statement .code-stmt { font-size: 1.05rem; }
        @media (max-width: 900px) {
            .program-split { flex-direction: column; }
            .program-statement { position: static; flex: none; width: 100%; min-width: 0; max-width: none; max-height: none; }
            .program-divider { display: none; }
            .program-editor { width: 100%; }
        }

        /* 增大题目和选项字体 */
        .question-title {
            font-size: 1.2rem !important;
            font-weight: 600;
            margin-bottom: 16px;
            line-height: 1.7;
            color: #1e293b;
        }
        .option {
            font-size: 1.1rem !important;
        }

        @media (max-width: 900px) {
            .reading-layout { flex-direction: column; }
            .reading-passage-col { position: static; flex: none; width: 100%; max-height: none; }
            .reading-questions-col { width: 100%; max-height: none; }
        }

        /* ===== 荧光笔 ===== */
        mark.hl-mark {
            background: #fde047;
            color: inherit;
            padding: 0;
            border-radius: 2px;
        }
        .theme-dark mark.hl-mark { color: #1e293b; }

        body.hl-on .question-title,
        body.hl-on .option-text,
        body.hl-on .reading-passage-col p,
        body.hl-on .program-statement {
            cursor: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='28' height='28' viewBox='0 0 28 28'%3E%3Cpath d='M5 3 L5 19 L9 15 L12 22 L15 20 L12 13 L18 13 Z' fill='%23fde047' stroke='%23333' stroke-width='1.5' stroke-linejoin='round'/%3E%3C/svg%3E") 2 2, text;
        }
        body.hl-erase mark.hl-mark { cursor: pointer; }
        body.hl-erase mark.hl-mark:hover { outline: 2px dashed #ef4444; }

        .hl-toolbar {
            position: fixed; left: 14px; bottom: 20px; z-index: 9000;
            display: flex; flex-direction: column; align-items: center; gap: 6px;
            padding: 10px 7px; background: #fff; border: 1px solid #e2e8f0; border-radius: 14px;
            box-shadow: 0 10px 30px rgba(15,23,42,0.16);
            transition: transform 0.3s ease, opacity 0.3s ease;
            transform: translateX(-78%);
        }
        .hl-toolbar:hover,
        .hl-toolbar.expanded {
            transform: translateX(0);
            opacity: 1;
        }
        .hl-toolbar::after {
            content: '≫'; position: absolute; right: -14px; top: 50%; transform: translateY(-50%);
            font-size: 0.7rem; color: #94a3b8; pointer-events: none;
            background: #fff; border-radius: 0 6px 6px 0; padding: 8px 2px;
            border: 1px solid #e2e8f0; border-left: none;
        }
        .theme-dark .hl-toolbar::after { background: #1e293b; border-color: #334155; color: #64748b; }
        .theme-dark .hl-toolbar { background: #1e293b; border-color: #334155; }
        .hl-toolbar button {
            border: none; background: none; cursor: pointer; border-radius: 8px;
            padding: 4px; font-size: 1.1rem; line-height: 1; color: inherit;
        }
        .hl-toolbar .hl-toggle { font-size: 1.35rem; }
        .hl-toolbar .hl-toggle.on { background: #eef2ff; box-shadow: inset 0 0 0 2px #6366f1; }
        .hl-toolbar .hl-pen-icon { color: #fde047; transition: color 0.2s ease; }
        .hl-toolbar .hl-colors {
            display: flex; flex-direction: column; gap: 7px; padding: 7px 2px;
            border-top: 1px solid #eef2f1; border-bottom: 1px solid #eef2f1;
        }
        .theme-dark .hl-toolbar .hl-colors { border-color: #334155; }
        .hl-toolbar .hl-color {
            width: 22px; height: 22px; border-radius: 50% !important;
            border: 2px solid #e2e8f0 !important; padding: 0 !important;
        }
        .hl-toolbar .hl-yellow { background: #fde047; }
        .hl-toolbar .hl-green { background: #86efac; }
        .hl-toolbar .hl-pink { background: #f9a8d4; }
        .hl-toolbar .hl-blue { background: #93c5fd; }
        .hl-toolbar .hl-color.active {
            border-color: #6366f1 !important; box-shadow: 0 0 0 3px rgba(99,102,241,0.25);
        }
        .hl-toolbar .hl-eraser.on { background: #fef2f2; box-shadow: inset 0 0 0 2px #ef4444; }
        .hl-toolbar .hl-clear { opacity: 0.65; }
        .hl-toolbar .hl-clear:hover { opacity: 1; color: #ef4444; }
        .hl-toolbar .hl-tap.on { background: #f0fdf4; box-shadow: inset 0 0 0 2px #22c55e; }
        body.tap-on .reading-passage-col .rs-en { cursor: pointer; }
        mark.tap-mark { background: #c7d2fe; color: inherit; border-bottom: 2px solid #6366f1; border-radius: 2px; padding: 0 1px; }
        .theme-dark mark.tap-mark { background: #3730a3; color: #e0e7ff; }
        .tap-tip {
            position: fixed; z-index: 9500; display: none;
            background: #1e293b; color: #fff; padding: 6px 12px; border-radius: 8px;
            font-size: 0.85rem; box-shadow: 0 8px 24px rgba(15,23,42,0.3);
            pointer-events: none; max-width: 320px;
        }
        .exam-tips {
            margin: 0 0 14px; padding: 9px 14px;
            background: #eef2ff; border: 1px solid #e0e7ff; border-radius: 10px;
            font-size: 0.85rem; color: #475569;
        }
        .exam-tips strong { color: #4f46e5; }
        .theme-dark .exam-tips { background: #1e293b; border-color: #334155; color: #cbd5e1; }
        .theme-dark .exam-tips strong { color: #a5b4fc; }
    </style>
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

    <%-- ===== 荧光笔工具栏（高亮关键词） ===== --%>
    <div class="hl-toolbar" id="hlToolbar">
        <button type="button" class="hl-toggle" id="hlToggle" onclick="toggleHighlighter()" title="荧光笔开关">
            <svg class="hl-pen-icon" width="22" height="22" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
                <path d="M4 20 L4 16 L16 4 L20 8 L8 20 Z" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/>
                <rect x="14" y="2" width="6" height="6" transform="rotate(45 14 2)" fill="currentColor"/>
                <line x1="4" y1="20" x2="8" y2="20" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
            </svg>
        </button>
        <% if (!readingVocab.isEmpty()) { %>
        <button type="button" class="hl-toggle hl-tap" id="hlTap" onclick="toggleTap()" title="点读笔：点击单词查中文">🔍</button>
        <% } %>
        <div class="hl-colors">
            <button type="button" class="hl-color hl-yellow active" data-color="#fde047" onclick="pickHlColor(this,'#fde047')" title="黄色"></button>
            <button type="button" class="hl-color hl-green" data-color="#86efac" onclick="pickHlColor(this,'#86efac')" title="绿色"></button>
            <button type="button" class="hl-color hl-pink" data-color="#f9a8d4" onclick="pickHlColor(this,'#f9a8d4')" title="粉色"></button>
            <button type="button" class="hl-color hl-blue" data-color="#93c5fd" onclick="pickHlColor(this,'#93c5fd')" title="蓝色"></button>
        </div>
        <button type="button" class="hl-eraser" id="hlEraser" onclick="toggleEraser()" title="橡皮擦">🧽</button>
        <button type="button" class="hl-clear" onclick="clearAllHighlights()" title="清除全部荧光笔">🗑️</button>
    </div>

    <div class="header">
        <h1>📝 模拟考试</h1>
        <p>考生：<strong><%= studentName %></strong> | 共 <strong><%= examPaper.size() %></strong> 题 | 总分 <strong><%= request.getAttribute("totalScore") != null ? request.getAttribute("totalScore") : "?" %></strong> 分
            <button type="button" class="btn btn-download" onclick="downloadPaper()" style="margin-left:16px;padding:6px 18px;font-size:14px;">📥 下载 Word 试卷</button>
        </p>
        <a href="dashboard" style="font-size:0.85rem;color:#6366f1;">← 返回仪表盘</a>
    </div>

    <%-- 操作提示：长按划掉错误选项 --%>
    <div class="exam-tips">
        💡 小技巧：<strong>长按选项</strong>可划掉错误选项（排除法），再次长按恢复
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
            boolean readingGroupOpen = false;
            for (int i = 0; i < examPaper.size(); i++) {
                Question q = examPaper.get(i);
                int qNum = i + 1;
                boolean isReadingQ = "英语阅读理解".equals(q.getCategory());
                if (q.hasReadingPassage() && q.getType() != 6) {
                    // 新的一篇：先关闭上一篇（若有）
                    if (readingGroupOpen) {
        %>
            </div><!-- /reading-questions-col -->
        </div><!-- /reading-layout -->
        <%
                    }
        %>
        <div class="reading-layout">
            <div class="reading-passage-col">
                <% if (q.getPassageTitle() != null && !q.getPassageTitle().isEmpty()) { %>
                <div class="reading-passage-title">📖 <%= Question.escapeHtml(q.getPassageTitle()) %></div>
                <% } else { %>
                <div class="reading-passage-title">📖 Reading Passage</div>
                <% } %>
                <%= Question.passageWithTranslationHtml(q.getReadingPassage(), q.getPassageTranslation(), q.getPassageVocabulary()) %>
            </div>
            <div class="reading-questions-col">
                <div class="reading-pager">
                    <button type="button" class="reading-pager-btn reading-pager-prev" onclick="readingNav(this, -1)">‹ 上一题</button>
                    <span class="reading-pager-info">第 1 / 1 题</span>
                    <button type="button" class="reading-pager-btn reading-pager-next" onclick="readingNav(this, 1)">下一题 ›</button>
                </div>
        <%
                    readingGroupOpen = true;
                } else if (!isReadingQ && readingGroupOpen) {
                    // 阅读题后出现普通题：关闭当前阅读分组
        %>
                <div class="reading-pager reading-pager-bottom">
                    <button type="button" class="reading-pager-btn reading-pager-prev" onclick="readingNav(this, -1)">‹ 上一题</button>
                    <span class="reading-pager-info">第 1 / 1 题</span>
                    <button type="button" class="reading-pager-btn reading-pager-next" onclick="readingNav(this, 1)">下一题 ›</button>
                </div>
            </div><!-- /reading-questions-col -->
        </div><!-- /reading-layout -->
        <%
                    readingGroupOpen = false;
                }
        %>
            <div class="question-card<%= isExtractExam ? " exam-extract" : "" %><%= isReadingQ ? " reading-question" : "" %>" data-qindex="<%= i %>">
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
                <% if (q.getType() == 6) { %>
                <div class="program-split">
                    <div class="program-statement">
                        <div class="question-title"><%= q.getProgrammingTitleHtml() %></div>
                    </div>
                    <div class="program-divider" title="拖动调节题目与答题区大小"></div>
                    <div class="program-editor">
                        <div class="options"><%= q.getOptionsExamHtml(qNum) %></div>
                    </div>
                </div>
                <% } else { %>
                <div class="question-title"><%= q.hasReadingPassage() ? q.getQuestionOnlyHtml() : q.getTitleHtml() %></div>
                <div class="options"><%= q.getOptionsExamHtml(qNum) %></div>
                <% } %>
                <div class="correct-answer-reveal" style="display:none;">
                    <div class="answer-reveal-head">✅ 正确答案：<span class="answer-reveal-text"><%= Question.escapeHtml(q.getAnswer()) %></span></div>
                    <% if (q.getExplanation() != null && !q.getExplanation().isEmpty()) { %>
                    <div class="answer-reveal-explain"><strong>解析：</strong><%= q.getExplanationHtml() %></div>
                    <% } %>
                </div>
            </div>
        <%
            }
            // 循环结束：关闭可能仍打开的阅读分组
            if (readingGroupOpen) {
        %>
                <div class="reading-pager reading-pager-bottom">
                    <button type="button" class="reading-pager-btn reading-pager-prev" onclick="readingNav(this, -1)">‹ 上一题</button>
                    <span class="reading-pager-info">第 1 / 1 题</span>
                    <button type="button" class="reading-pager-btn reading-pager-next" onclick="readingNav(this, 1)">下一题 ›</button>
                </div>
            </div><!-- /reading-questions-col -->
        </div><!-- /reading-layout -->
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
            if (isPristineEditor(ta)) return; // 未修改的编程题模板不算作答
            if (ta.value.trim() !== '') {
                answers[ta.name] = ta.value.trim();
                checkedNames[ta.name] = true;
            }
        });
        return answers;
    }

    // 编程题编辑框内容与预填模板完全一致 → 视为未作答（避免把模板代码当成"你的答案"）
    function isPristineEditor(ta) {
        if (!ta || !ta.classList || !ta.classList.contains('code-editor')) return false;
        var pf = ta.getAttribute('data-prefill');
        if (pf == null) return false;
        return ta.value.replace(/\r/g, '').trim() === String(pf).replace(/\r/g, '').trim();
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
        document.querySelectorAll('.rs-zh').forEach(function(el) {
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
            if (isPristineEditor(ta)) return; // 未修改的模板按未作答统计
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
            // 提交前清空未修改的编程题模板，避免模板代码被当成考生答案存档/进错题本
            form.querySelectorAll('textarea.code-editor').forEach(function(ta) {
                if (isPristineEditor(ta)) ta.value = '';
            });
            isSubmitting = true;
            saveAllAnswers();   // 先落本地，万一提交时登录态过期，恢复试卷后答案还在
            submitExamViaFetch();
        }
        return false;   // 始终阻止原生提交，统一走 fetch
    };

    // ========== fetch 提交：登录态过期(403/401)时自动恢复试卷，而不是白屏报错 ==========
    function submitExamViaFetch() {
        var form = document.getElementById('examForm');
        var params = new URLSearchParams();
        new FormData(form).forEach(function(v, k) { params.append(k, v); });

        // 提交期间禁用按钮，防止重复交卷
        document.querySelectorAll('[form="examForm"], #examForm button[type="submit"]').forEach(function(b) {
            b.disabled = true;
        });

        fetch('correct', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/x-www-form-urlencoded',
                'X-Requested-With': 'XMLHttpRequest'
            },
            body: params.toString()
        }).then(function(resp) {
            if (resp.status === 403 || resp.status === 401) {
                return { expired: true };
            }
            if (!resp.ok) {
                return { failed: true };
            }
            return resp.text().then(function(html) { return { html: html }; });
        }).then(function(r) {
            if (r.expired) {
                isSubmitting = false;
                alert('登录状态已过期，正在为你恢复试卷……\n已填写的答案会自动保留，请恢复后再次点击提交。');
                location.href = 'exam';   // cookie + ExamCache 恢复同一张卷，localStorage 自动回填答案
            } else if (r.failed) {
                isSubmitting = false;
                document.querySelectorAll('#examForm button').forEach(function(b) { b.disabled = false; });
                alert('提交失败，请稍后重试。');
            } else {
                try { localStorage.removeItem('exam_answers_' + EXAM_KEY); } catch(e) {}
                document.open();
                document.write(r.html);
                document.close();
            }
        }).catch(function() {
            isSubmitting = false;
            document.querySelectorAll('#examForm button').forEach(function(b) { b.disabled = false; });
            alert('网络异常，请检查连接后重试。');
        });
    }

    // ========== 会话保活 + CSRF token 自愈 ==========
    // 每 5 分钟心跳一次：刷新会话空闲计时器；会话已过期时配合"记住我"重建会话，
    // 并把表单里过期的 _csrf 替换成新 token，防止"放很久再提交 → 403"
    (function() {
        function heartbeat() {
            try {
                fetch('heartbeat', { cache: 'no-store' })
                    .then(function(r) { return r.ok ? r.text() : null; })
                    .then(function(token) {
                        token = (token || '').trim();
                        if (token && token.length > 20) {
                            document.querySelectorAll('input[name="_csrf"]').forEach(function(inp) {
                                if (inp.value !== token) inp.value = token;
                            });
                        }
                    })
                    .catch(function() {});
            } catch (e) {}
        }
        setInterval(heartbeat, 5 * 60 * 1000);
    })();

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

    // ========== 阅读理解分页（右栏单独滚动 + 每页2题） ==========
    var READING_PER_PAGE = 2;
    window.readingShow = function(group, page) {
        var qs = group.querySelectorAll('.reading-question');
        if (qs.length === 0) return;
        var total = qs.length;
        var pages = Math.ceil(total / READING_PER_PAGE);
        if (page < 0) page = 0;
        if (page >= pages) page = pages - 1;
        var start = page * READING_PER_PAGE;
        var end = Math.min(start + READING_PER_PAGE, total);
        qs.forEach(function(q, i) { q.classList.toggle('reading-active', i >= start && i < end); });
        var label = '第 ' + (start + 1) + '-' + end + ' 题 / 共 ' + total + ' 题';
        group.querySelectorAll('.reading-pager-info').forEach(function(el) { el.textContent = label; });
        group.querySelectorAll('.reading-pager-prev').forEach(function(el) { el.disabled = (page === 0); });
        group.querySelectorAll('.reading-pager-next').forEach(function(el) { el.disabled = (page === pages - 1); });
    };

    window.readingNav = function(btn, delta) {
        var group = btn.closest('.reading-layout');
        if (!group) return;
        var qs = group.querySelectorAll('.reading-question');
        var curPage = 0;
        for (var i = 0; i < qs.length; i++) {
            if (qs[i].classList.contains('reading-active')) { curPage = Math.floor(i / READING_PER_PAGE); break; }
        }
        window.readingShow(group, curPage + delta);
    };

    (function initReadingPager() {
        document.querySelectorAll('.reading-layout').forEach(function(group) {
            window.readingShow(group, 0);
        });
    })();

    // ========== 设置功能 ==========
    function openSettings() { document.getElementById('settingsOverlay').style.display = 'flex'; }
    function closeSettings() { document.getElementById('settingsOverlay').style.display = 'none'; }
    function setPref(key, val) { localStorage.setItem(key, val); applyPrefs(); }
    function applyPrefs() {
        var theme = localStorage.getItem('theme') || 'light';
        var font = localStorage.getItem('font') || 'm';
        document.documentElement.className = 'theme-' + theme + ' font-' + font;

        // 更新设置按钮状态（设置弹窗在页面底部，脚本执行时可能尚未解析，需判空）
        var tl = document.getElementById('tLight');
        var td = document.getElementById('tDark');
        var fm = document.getElementById('fM');
        var fl = document.getElementById('fL');
        if (tl) tl.classList.toggle('active', theme === 'light');
        if (td) td.classList.toggle('active', theme === 'dark');
        if (fm) fm.classList.toggle('active', font === 'm');
        if (fl) fl.classList.toggle('active', font === 'l');
    }
    applyPrefs();

    // ========== 编程题：测试用例（本地编译运行，不判分） ==========
    window._cases = window._cases || {};

    function parseCases(wrap) {
        try { return JSON.parse(wrap.getAttribute('data-cases') || '[]') || []; }
        catch (e) { return []; }
    }

    function normalizeOut(s) {
        if (s == null) return '';
        var lines = s.replace(/\r\n/g, '\n').replace(/\r/g, '\n').split('\n');
        // 严格比对：不去除行尾空格、不忽略大小写；仅容忍末尾换行
        while (lines.length && lines[lines.length - 1] === '') lines.pop();
        return lines.join('\n');
    }

    window._expected = window._expected || {};

    // 初始化：把第一个样例输入预填进测试框，并记录预期输出
    function initTestCase(qid) {
        var wrap = document.querySelector('.code-input[data-qid="' + qid + '"]');
        if (!wrap) return;
        var cases = parseCases(wrap);
        window._cases[qid] = cases;
        var inputEl = document.getElementById('runinput_' + qid);
        if (cases.length) {
            var c = cases[0];
            var input = (c.input || '').replace(/\|/g, '\n');
            window._expected[qid] = (c.output != null) ? String(c.output) : null;
            if (inputEl) inputEl.value = input;
        } else {
            window._expected[qid] = null;
        }
    }

    // 在弹出面板内切换「测试用例 / 编译器输出」两个页面（顶部标签既是标题也是切换按钮）
    window.showView = function(qid, which) {
        var caseview = document.getElementById('caseview_' + qid);
        var compview = document.getElementById('compview_' + qid);
        var testtab = document.getElementById('testtab_' + qid);
        var comptab = document.getElementById('comptab_' + qid);
        if (caseview) caseview.style.display = (which === 'case') ? 'block' : 'none';
        if (compview) compview.style.display = (which === 'comp') ? 'block' : 'none';
        if (testtab) testtab.classList.toggle('active', which === 'case');
        if (comptab) comptab.classList.toggle('active', which === 'comp');
    }

    // 复制题干中的样例块（【样例输入】/【样例输出】）到剪贴板
    window.copyToClipboard = function(text, btn) {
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
    };
    window.copyCodeSample = function(btn) {
        var box = btn && btn.closest ? btn.closest('.code-sample') : null;
        var body = box ? box.querySelector('.code-sample-body') : null;
        if (!body) return;
        copyToClipboard(body.textContent, btn);
    };

    window.toggleTestCase = function(qid, btn) {
        var pop = document.getElementById('casepop_' + qid);
        if (!pop) return;
        var caseview = document.getElementById('caseview_' + qid);
        var isOpen = pop.style.display === 'block';
        var onCase = isOpen && caseview && caseview.style.display !== 'none';
        if (onCase) { pop.style.display = 'none'; return; } // 再点一次关闭
        pop.style.display = 'block';
        showView(qid, 'case');
        var inputEl = document.getElementById('runinput_' + qid);
        if (inputEl) inputEl.focus();
    };

    window.closeTestCase = function(qid) {
        var pop = document.getElementById('casepop_' + qid);
        if (pop) pop.style.display = 'none';
    };

    window.runCode = function(qid, caseIdx, btnEl) {
        var wrap = document.querySelector('.code-input[data-qid="' + qid + '"]');
        if (!wrap) return;
        var ta = wrap.querySelector('textarea.code-editor');
        var out = document.getElementById('compout_' + qid);
        var code = ta ? ta.value : '';
        // 函数题：只写了函数体，运行前把 import/签名/main 驱动补全
        if (wrap.getAttribute('data-mode') === '1' && ta) {
            var fnPrefix = ta.getAttribute('data-fn-prefix') || '';
            var fnSuffix = ta.getAttribute('data-fn-suffix') || '';
            code = (fnPrefix ? fnPrefix + '\n' : '') + code + (fnSuffix ? '\n' + fnSuffix : '');
        }
        var lang = wrap.getAttribute('data-lang') || 'java';
        var time = parseInt(wrap.getAttribute('data-time') || '2000', 10);
        var mem = parseInt(wrap.getAttribute('data-mem') || '256', 10);

        var inputEl = document.getElementById('runinput_' + qid);
        var input = inputEl ? inputEl.value : '';

        // 若输入仍是样例输入，则与样例预期输出比对
        var cases = window._cases[qid] || parseCases(wrap);
        var expected = null;
        if (cases.length) {
            var sample = (cases[0].input || '').replace(/\|/g, '\n');
            if (input === sample && cases[0].output != null) expected = String(cases[0].output);
        }

        var btn = btnEl || wrap.querySelector('.code-run-btn');
        if (btn) { btn.disabled = true; btn.textContent = '⏳ 运行中...'; }
        var popOpen = document.getElementById('casepop_' + qid);
        if (popOpen) popOpen.style.display = 'block';

        if (!code || !code.trim()) {
            if (btn) { btn.disabled = false; btn.textContent = '▶ 运行测试'; }
            alert('请先编写代码');
            return;
        }

        var csrfEl = document.querySelector('[name="_csrf"]');
        var csrf = csrfEl ? csrfEl.value : '';

        var params = '_csrf=' + encodeURIComponent(csrf)
            + '&language=' + encodeURIComponent(lang)
            + '&code=' + encodeURIComponent(code)
            + '&input=' + encodeURIComponent(input)
            + '&timeLimitMs=' + encodeURIComponent(time)
            + '&memoryLimitMb=' + encodeURIComponent(mem);

        var xhr = new XMLHttpRequest();
        xhr.open('POST', 'run-code', true);
        xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
        xhr.onload = function() {
            var verdict = '';
            try {
                var resp = JSON.parse(xhr.responseText);
                // 编译器输出面板：展示真实编译器/运行器的原始输出（英文/原生报错，不加中文标签）
                var raw = [];
                if (resp.compileError) { raw.push(resp.compileError); }
                if (resp.stdout) { raw.push(resp.stdout); }
                if (resp.stderr) { raw.push(resp.stderr); }

                if (resp.compiled === false) {
                    verdict = '❌ 编译失败';
                } else if (resp.status === 'TLE') {
                    verdict = '⏱️ 运行超时';
                } else if (resp.status === 'RE') {
                    verdict = '❌ 运行错误';
                } else if (expected !== null) {
                    var my = normalizeOut(resp.stdout || '');
                    verdict = (my === normalizeOut(expected)) ? '✅ 样例通过' : '❌ 输出不匹配';
                } else {
                    verdict = '✅ 运行完成';
                }

                if (out) {
                    out.textContent = raw.join('\n') || resp.summary || '(无输出)';
                    var cls = 'code-run-out';
                    if (resp.compiled === false) cls += ' code-run-err';
                    else if (verdict === '✅ 样例通过') cls += ' code-run-ok';
                    else if (verdict === '❌ 输出不匹配') cls += ' code-run-err';
                    else if (verdict === '✅ 运行完成') cls += ' code-run-ok';
                    else cls += ' code-run-warn';
                    out.className = cls;
                }
            } catch (e) {
                verdict = '❌ 运行失败';
                if (out) { out.textContent = '运行失败：' + xhr.responseText; out.className = 'code-run-out code-run-err'; }
            }
            // 运行后显示「编译器输出」标签，并自动切到编译器输出页面
            var comptabEl = document.getElementById('comptab_' + qid);
            if (comptabEl) comptabEl.style.display = '';
            showView(qid, 'comp');
            // 完成反馈：按钮短暂显示结果
            if (btn) {
                btn.disabled = false;
                btn.textContent = verdict || '▶ 运行测试';
                btn.style.background = verdict.indexOf('✅') === 0 ? '#10b981'
                    : verdict.indexOf('❌') === 0 ? '#ef4444' : '';
                setTimeout(function() { btn.textContent = '▶ 运行测试'; btn.style.background = ''; }, 2000);
            }
            if (out) { try { out.scrollIntoView({ behavior: 'smooth', block: 'nearest' }); } catch (e2) {} }
        };
        xhr.onerror = function() {
            if (btn) {
                btn.disabled = false;
                btn.textContent = '❌ 网络错误';
                btn.style.background = '#ef4444';
                setTimeout(function() { btn.textContent = '▶ 运行测试'; btn.style.background = ''; }, 2000);
            }
            if (out) { out.textContent = '网络错误，请重试'; out.className = 'code-run-out code-run-err'; }
            var comptabEl = document.getElementById('comptab_' + qid);
            if (comptabEl) comptabEl.style.display = '';
            showView(qid, 'comp');
        };
        xhr.send(params);
    };

    // ========== 编程题：多语言切换（右上角下拉） ==========
    var CODE_LANG_LABELS = { java: 'Java', python: 'Python', c: 'C', cpp: 'C++' };
    var CODE_LANG_TEMPLATES = {
        java: "import java.util.*;\n\npublic class Main {\n    public static void main(String[] args) {\n        // TODO: 在此实现你的解法\n    }\n}\n",
        python: "import sys\n\n# TODO: 在此实现你的解法\n",
        c: "#include <stdio.h>\n\nint main() {\n    // TODO: 在此实现你的解法\n    return 0;\n}\n",
        cpp: "#include <bits/stdc++.h>\nusing namespace std;\n\nint main() {\n    // TODO: 在此实现你的解法\n    return 0;\n}\n"
    };
    window._codeCache = window._codeCache || {};

    function updateLangUI(qid, lang, ta) {
        var label = document.getElementById('codelang_label_' + qid);
        if (label) label.textContent = CODE_LANG_LABELS[lang] || lang;
        var hidden = document.getElementById('codelang_' + qid);
        if (hidden) hidden.value = lang;
        if (ta) syncCodeLineNumbers(ta);
    }

    window.switchCodeLang = function(qid, lang) {
        var wrap = document.querySelector('.code-input[data-qid="' + qid + '"]');
        if (!wrap) return;
        var ta = wrap.querySelector('textarea.code-editor');
        if (!ta) return;
        var oldLang = wrap.getAttribute('data-lang');
        var cache = window._codeCache[qid] = window._codeCache[qid] || {};
        if (oldLang) cache[oldLang] = ta.value; // 保存当前语言代码
        if (lang !== oldLang) {
            if (cache[lang] == null) cache[lang] = CODE_LANG_TEMPLATES[lang] || '';
            ta.value = cache[lang];
            // 预填基准始终对应当前语言的模板，保证"未修改"判定随语言切换保持正确
            ta.setAttribute('data-prefill', CODE_LANG_TEMPLATES[lang] || '');
        }
        wrap.setAttribute('data-lang', lang);
        updateLangUI(qid, lang, ta);
    };

    // 初始化：预填每个编程题的测试用例 + 缓存初始语言代码
    document.querySelectorAll('.code-input').forEach(function(wrap) {
        var qid = wrap.getAttribute('data-qid');
        if (!qid) return;
        initTestCase(qid);
        var ta = wrap.querySelector('textarea.code-editor');
        var lang = wrap.getAttribute('data-lang');
        if (ta && lang) {
            window._codeCache[qid] = window._codeCache[qid] || {};
            if (window._codeCache[qid][lang] == null) window._codeCache[qid][lang] = ta.value;
        }
    });

    // ========== 代码编辑框：行号显示 ==========
    function syncCodeLineNumbers(ta) {
        if (!ta) return;
        var wrap = ta.parentNode;
        if (!wrap || !wrap.classList || !wrap.classList.contains('code-editor-wrap')) return;
        var nums = wrap.querySelector('.code-line-nums');
        if (!nums) return;
        var lineCount = ta.value.split('\n').length;
        var parts = [];
        for (var i = 1; i <= lineCount; i++) parts.push(i);
        nums.textContent = parts.join('\n');
        nums.scrollTop = ta.scrollTop;
    }
    document.querySelectorAll('textarea.code-editor').forEach(function(ta) {
        syncCodeLineNumbers(ta);
        ta.addEventListener('input', function() { syncCodeLineNumbers(ta); });
        ta.addEventListener('scroll', function() { syncCodeLineNumbers(ta); });
    });

    // ========== 编程题：答题框高度贴齐视口，让底部「测试用例」入口一进页面即可见 ==========
    function fitCodeEditorHeight() {
        // 仅宽屏（题目在左、编辑器在右）时精确贴齐；窄屏保持默认高度
        if (window.matchMedia && !window.matchMedia('(min-width: 901px)').matches) return;
        document.querySelectorAll('.code-input').forEach(function(wrap) {
            var top = wrap.getBoundingClientRect().top;
            var h = window.innerHeight - top - 20;
            if (h > 260) wrap.style.height = h + 'px';
        });
    }
    window.addEventListener('resize', fitCodeEditorHeight);
    window.addEventListener('pageshow', fitCodeEditorHeight);
    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', fitCodeEditorHeight);
    } else {
        fitCodeEditorHeight();
    }

    // ========== 编程题：拖拽分隔条调节题目/答题区宽度 ==========
    function initProgramSplitter(split) {
        var stmt = split.querySelector('.program-statement');
        var divider = split.querySelector('.program-divider');
        if (!stmt || !divider) return;

        var dragging = false;
        var startX = 0, startW = 0, totalW = 0;

        function onDown(e) {
            if (window.matchMedia && window.matchMedia('(max-width: 900px)').matches) return;
            if (e.button != null && e.button !== 0) return; // 仅左键
            e.preventDefault();
            dragging = true;
            totalW = split.getBoundingClientRect().width;
            startX = e.clientX;
            startW = stmt.getBoundingClientRect().width;
            divider.classList.add('dragging');
            document.body.classList.add('program-resizing');
            document.body.style.cursor = 'col-resize';
        }

        function onMove(ev) {
            if (!dragging) return;
            var newW = startW + (ev.clientX - startX);
            var minW = 260;
            var maxW = totalW - 300;
            if (maxW < minW) maxW = minW;
            newW = Math.max(minW, Math.min(maxW, newW));
            stmt.style.width = newW + 'px';
            stmt.style.maxWidth = 'none';
        }

        function onUp() {
            if (!dragging) return;
            dragging = false;
            divider.classList.remove('dragging');
            document.body.classList.remove('program-resizing');
            document.body.style.cursor = '';
        }

        divider.addEventListener('mousedown', onDown);
        document.addEventListener('mousemove', onMove);
        document.addEventListener('mouseup', onUp);
    }
    document.querySelectorAll('.program-split').forEach(initProgramSplitter);

    // ========== 长按划掉错误选项（单选/多选） ==========
    function initStrikeOut() {
        var LONG_PRESS_MS = 400;
        document.querySelectorAll('.question-card .option').forEach(function(opt) {
            // 判断题（✓/✗ 两选）不参与划掉
            if (opt.querySelector('.option-letter.correct, .option-letter.wrong')) return;
            var timer = null;
            var longPressed = false;
            var startX = 0, startY = 0;

            function toggleStrike() {
                opt.classList.toggle('struck');
                if (navigator.vibrate) { try { navigator.vibrate(30); } catch(e) {} }
            }
            function cancelTimer() {
                if (timer) { clearTimeout(timer); timer = null; }
            }

            // ---- 长按（触屏 / 鼠标按住）划掉 ----
            opt.addEventListener('pointerdown', function(e) {
                if (e.pointerType === 'mouse' && e.button !== 0) return;
                longPressed = false;
                startX = e.clientX;
                startY = e.clientY;
                cancelTimer();
                timer = setTimeout(function() {
                    longPressed = true;
                    toggleStrike();
                    cancelTimer();
                }, LONG_PRESS_MS);
            });
            opt.addEventListener('pointerup', cancelTimer);
            opt.addEventListener('pointercancel', cancelTimer);
            opt.addEventListener('pointerleave', cancelTimer);
            opt.addEventListener('pointermove', function(e) {
                if (Math.abs(e.clientX - startX) > 12 || Math.abs(e.clientY - startY) > 12) {
                    cancelTimer();
                }
            });
            // 长按松手触发的 click 不再顺带选中该项
            opt.addEventListener('click', function(e) {
                if (longPressed) {
                    e.preventDefault();
                    e.stopPropagation();
                    longPressed = false;
                }
            });
        });
    }
    initStrikeOut();

    // ========== 荧光笔：拖选文字高亮关键词 ==========
    var HL_KEY = EXAM_KEY ? 'exam_hl_' + EXAM_KEY : null;
    var hlEnabled = false;
    var eraserMode = false;
    var hlColor = '#fde047';
    var lastHighlightTime = 0;
    var HIGHLIGHTABLE = '.question-title, .option-text, .reading-passage-col, .program-statement';
    var tapMode = false;
    var READING_VOCAB = {<%= readingVocabJs %>};
    var tapTipEl = null;
    var hlToolbarCollapseTimer = null;

    // 工具栏展开/收起
    function hlToolbarExpand() {
        var tb = document.getElementById('hlToolbar');
        if (!tb) return;
        tb.classList.add('expanded');
        if (hlToolbarCollapseTimer) { clearTimeout(hlToolbarCollapseTimer); hlToolbarCollapseTimer = null; }
    }
    function hlToolbarScheduleCollapse() {
        if (hlToolbarCollapseTimer) clearTimeout(hlToolbarCollapseTimer);
        hlToolbarCollapseTimer = setTimeout(function() {
            var tb = document.getElementById('hlToolbar');
            if (tb) tb.classList.remove('expanded');
        }, 2500);
    }

    function hlState() {
        document.body.classList.toggle('hl-on', hlEnabled);
        document.body.classList.toggle('hl-erase', eraserMode);
        document.body.classList.toggle('tap-on', tapMode);
        var tg = document.getElementById('hlToggle');
        var er = document.getElementById('hlEraser');
        var tp = document.getElementById('hlTap');
        if (tg) tg.classList.toggle('on', hlEnabled);
        if (er) er.classList.toggle('on', eraserMode);
        if (tp) tp.classList.toggle('on', tapMode);
        document.querySelectorAll('.hl-toolbar .hl-color').forEach(function(b) {
            b.classList.toggle('active', b.getAttribute('data-color') === hlColor);
        });
        // 笔图标颜色随选中色变化
        var penIcon = document.querySelector('.hl-pen-icon');
        if (penIcon) penIcon.style.color = hlColor;
        // 鼠标光标颜色随选中色变化（动态生成 SVG cursor）
        if (hlEnabled) {
            var encodedColor = encodeURIComponent(hlColor);
            var cursorSvg = "url(\"data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='28' height='28' viewBox='0 0 28 28'%3E%3Cpath d='M5 3 L5 19 L9 15 L12 22 L15 20 L12 13 L18 13 Z' fill='" + encodedColor + "' stroke='%23333' stroke-width='1.5' stroke-linejoin='round'/%3E%3C/svg%3E\") 2 2, text";
            var styleId = '_hl_cursor_style';
            var s = document.getElementById(styleId);
            if (!s) { s = document.createElement('style'); s.id = styleId; document.head.appendChild(s); }
            s.textContent = "body.hl-on .question-title, body.hl-on .option-text, body.hl-on .reading-passage-col p, body.hl-on .program-statement { cursor: " + cursorSvg + " }";
        }
        if (!tapMode && tapTipEl) { tapTipEl.style.display = 'none'; }
    }

    window.toggleHighlighter = function() {
        hlEnabled = !hlEnabled;
        if (hlEnabled) eraserMode = false;
        hlState();
        hlToolbarExpand();
        hlToolbarScheduleCollapse();
    };
    window.toggleEraser = function() {
        eraserMode = !eraserMode;
        if (eraserMode) hlEnabled = false;
        hlState();
        hlToolbarExpand();
        hlToolbarScheduleCollapse();
    };
    window.toggleTap = function() {
        tapMode = !tapMode;
        if (tapMode) { hlEnabled = false; eraserMode = false; }
        hlState();
        hlToolbarExpand();
        hlToolbarScheduleCollapse();
    };
    window.pickHlColor = function(btn, color) {
        hlColor = color;
        eraserMode = false;
        if (!hlEnabled) hlEnabled = true;
        hlState();
        hlToolbarExpand();
        hlToolbarScheduleCollapse();
    };
    window.clearAllHighlights = function() {
        document.querySelectorAll('mark.hl-mark').forEach(function(m) { unwrapMark(m); });
        if (HL_KEY) { try { localStorage.removeItem(HL_KEY); } catch(e) {} }
    };

    function inHighlightable(node) {
        var el = node && (node.nodeType === 1 ? node : node.parentNode);
        if (!el || !el.closest) return false;
        return !!el.closest(HIGHLIGHTABLE);
    }

    // 在一个文本节点内包裹指定片段，顺序严格为：before + <mark> + after
    function wrapTextAt(node, idx, length, color) {
        var parent = node.parentNode;
        if (!parent) return false;
        var before = node.nodeValue.slice(0, idx);
        var after = node.nodeValue.slice(idx + length);
        var mark = document.createElement('mark');
        mark.className = 'hl-mark';
        mark.style.backgroundColor = color;
        mark.textContent = node.nodeValue.slice(idx, idx + length);
        if (after !== '') parent.insertBefore(document.createTextNode(after), node.nextSibling);
        parent.insertBefore(mark, node);
        if (before !== '') parent.insertBefore(document.createTextNode(before), mark);
        parent.removeChild(node);
        return true;
    }

    var MATH_SEL = 'mjx-container, .MathJax, .katex';

    function mathTopContainer(node) {
        var el = node && (node.nodeType === 1 ? node : node.parentNode);
        if (!el || !el.closest) return null;
        return el.closest(MATH_SEL);
    }

    // 公式的"规范文本"：MathJax v3 CHTML 的可见字形由 CSS 绘制（DOM 无文字），
    // 另藏一份辅助 MathML（mjx-assistive-mml）供复制/无障碍；KaTeX 同理藏有 .katex-mathml 副本。
    // 取副本文本做保存/匹配，避免把隐藏副本与可见部分重复计入。
    function mathCanonicalText(container) {
        var mml = container.querySelector('mjx-assistive-mml, .katex-mathml, .MathJax_MathML');
        var t = mml ? mml.textContent : container.textContent;
        return (t || '').replace(/\s+/g, '');
    }

    function isOutermostMath(el) {
        var p = el.parentElement;
        return !p || !p.closest || !p.closest(MATH_SEL);
    }

    function wrapElementInMark(el, color) {
        if (el.closest('mark.hl-mark')) return false;
        var mark = document.createElement('mark');
        mark.className = 'hl-mark';
        mark.style.backgroundColor = color;
        el.parentNode.insertBefore(mark, el);
        mark.appendChild(el);
        return true;
    }

    function wrapRange(range, color) {
        if (!range.toString()) return false;
        var sc = range.startContainer, ec = range.endContainer;

        // 同一文本节点且不在公式内：直接包裹（最快路径）
        if (sc === ec && sc.nodeType === 3 && !mathTopContainer(sc)) {
            return wrapTextAt(sc, range.startOffset, range.endOffset - range.startOffset, color);
        }

        var root = range.commonAncestorContainer;
        var rootEl = root.nodeType === 1 ? root : root.parentNode;
        if (!rootEl) return false;

        var done = false;

        // 1) 公式容器整体包裹，绝不在公式内部做节点手术。
        //    MathJax CHTML 在 DOM 里藏有一份隐藏的辅助 MathML 文本，之前用
        //    extractContents 会把它抠到可见位置，导致"13"高亮后显示"113"这类重复。
        var cands = [];
        var mathSc = mathTopContainer(sc);
        if (mathSc && mathSc === mathTopContainer(ec)) {
            cands.push(mathSc);
        } else {
            if (rootEl.matches && rootEl.matches(MATH_SEL)) cands.push(rootEl);
            if (rootEl.querySelectorAll) {
                rootEl.querySelectorAll(MATH_SEL).forEach(function(c) {
                    if (cands.indexOf(c) === -1) cands.push(c);
                });
            }
        }
        cands.forEach(function(c) {
            if (!isOutermostMath(c) || c.closest('mark.hl-mark')) return;
            try { if (range.intersectsNode(c) && wrapElementInMark(c, color)) done = true; } catch (e) {}
        });

        // 2) 普通文本节点：逐个就地包裹，不移动/抽取任何其它节点，结构零破坏
        var walker = document.createTreeWalker(rootEl, NodeFilter.SHOW_TEXT, {
            acceptNode: function(n) {
                if (!n.nodeValue || !n.nodeValue.length) return NodeFilter.FILTER_REJECT;
                try { if (!range.intersectsNode(n)) return NodeFilter.FILTER_REJECT; } catch (e) { return NodeFilter.FILTER_REJECT; }
                var p = n.parentNode;
                if (p && p.closest && p.closest('mark.hl-mark, input, textarea, button, select, .code-editor')) return NodeFilter.FILTER_REJECT;
                if (p && p.closest && p.closest(MATH_SEL)) return NodeFilter.FILTER_REJECT;
                return NodeFilter.FILTER_ACCEPT;
            }
        });
        var nodes = [], n;
        while ((n = walker.nextNode())) nodes.push(n);
        nodes.forEach(function(n) {
            var s = (n === sc) ? range.startOffset : 0;
            var e = (n === ec) ? range.endOffset : n.nodeValue.length;
            if (e > s && wrapTextAt(n, s, e - s, color)) done = true;
        });
        return done;
    }

    function unwrapMark(mark) {
        var parent = mark.parentNode;
        while (mark.firstChild) parent.insertBefore(mark.firstChild, mark);
        parent.removeChild(mark);
        if (parent.normalize) parent.normalize();
    }

    function saveHighlights() {
        if (!HL_KEY) return;
        var records = [];
        document.querySelectorAll('mark.hl-mark').forEach(function(m) {
            var mathEl = m.querySelector(MATH_SEL);
            var text = mathEl ? mathCanonicalText(mathEl) : m.textContent;
            if (!text) return;
            var scope = m.closest('.question-card') || m.closest('.reading-passage-col');
            var key;
            if (!scope) {
                key = 'g';
            } else if (scope.classList.contains('reading-passage-col')) {
                var pIdx = Array.prototype.indexOf.call(document.querySelectorAll('.reading-passage-col'), scope);
                key = 'p:' + pIdx;
            } else {
                key = 'q:' + (scope.getAttribute('data-qindex') || '');
            }
            records.push({ k: key, t: text, c: m.style.backgroundColor || '#fde047', m: mathEl ? 1 : 0 });
        });
        try { localStorage.setItem(HL_KEY, JSON.stringify(records)); } catch (e) {}
    }

    function wrapTextInScope(scopeEl, text, color, preferMath) {
        if (!text) return;
        var target = String(text).replace(/\s+/g, '');
        // 公式高亮：按规范文本匹配公式容器后整体包裹（与拖选时行为一致）
        if (scopeEl.querySelectorAll) {
            var exact = null, partial = null;
            var maths = scopeEl.querySelectorAll(MATH_SEL);
            for (var mi = 0; mi < maths.length; mi++) {
                var mc = maths[mi];
                if (!isOutermostMath(mc) || mc.closest('mark.hl-mark')) continue;
                var ct = mathCanonicalText(mc);
                if (ct === target) { exact = mc; break; }
                if (partial === null && ct.indexOf(target) !== -1) partial = mc;
            }
            var hit = exact || partial;
            if (hit) { wrapElementInMark(hit, color); return; }
            // 数学记录不做普通文本匹配，防止高亮到页面其它位置的同文字
            if (preferMath) return;
        }
        // 先尝试直接文本节点匹配（普通文本）
        var walker = document.createTreeWalker(scopeEl, NodeFilter.SHOW_TEXT, {
            acceptNode: function(n) {
                if (!n.nodeValue || n.nodeValue.indexOf(text) === -1) return NodeFilter.FILTER_REJECT;
                var p = n.parentNode;
                if (p && p.closest && p.closest('mark.hl-mark')) return NodeFilter.FILTER_REJECT;
                if (p && p.closest && p.closest('input, textarea, button, select, .code-editor')) return NodeFilter.FILTER_REJECT;
                // 跳过 MathJax 内部的零散文本节点，用后面的拼接逻辑处理
                if (p && p.closest && p.closest('mjx-container, .MathJax, .katex')) return NodeFilter.FILTER_REJECT;
                return NodeFilter.FILTER_ACCEPT;
            }
        });
        var node;
        while ((node = walker.nextNode())) {
            var idx = node.nodeValue.indexOf(text);
            if (idx === -1) continue;
            wrapTextAt(node, idx, text.length, color);
            return;
        }
        // 未找到：尝试把包含该文字的叶子元素整体包裹
        var allEls = scopeEl.querySelectorAll('*');
        for (var i = 0; i < allEls.length; i++) {
            var el = allEls[i];
            // 跳过公式内部（隐藏副本不能包，否则高亮不可见）、已含高亮或表单元素
            if (el.closest(MATH_SEL)) continue;
            if (el.querySelector('mark.hl-mark') || el.closest('mark.hl-mark')) continue;
            if (el.closest('input, textarea, button, select, .code-editor')) continue;
            // 只处理叶子级元素（无子元素）的文本拼接
            if (el.children.length > 0) continue;
            var fullText = el.textContent;
            if (!fullText || fullText.indexOf(text) === -1) continue;
            // 用 mark 包裹整个叶子元素
            var mark = document.createElement('mark');
            mark.className = 'hl-mark';
            mark.style.backgroundColor = color;
            el.parentNode.insertBefore(mark, el);
            mark.appendChild(el);
            return;
        }
    }

    function restoreHighlights() {
        if (!HL_KEY) return;
        var records = [];
        try { records = JSON.parse(localStorage.getItem(HL_KEY) || '[]'); } catch (e) { records = []; }
        if (!records || !records.length) return;
        var byScope = {};
        records.forEach(function(r) { if (!byScope[r.k]) byScope[r.k] = []; byScope[r.k].push(r); });
        Object.keys(byScope).forEach(function(key) {
            var scopeEl;
            if (key.indexOf('p:') === 0) {
                var pi = parseInt(key.slice(2), 10);
                scopeEl = document.querySelectorAll('.reading-passage-col')[pi];
            } else if (key.indexOf('q:') === 0) {
                scopeEl = document.querySelector('.question-card[data-qindex="' + key.slice(2) + '"]');
            } else {
                scopeEl = document.querySelector('.container');
            }
            if (!scopeEl) return;
            byScope[key].forEach(function(r) { wrapTextInScope(scopeEl, r.t, r.c, r.m); });
        });
    }

    // 拖选文字后自动高亮
    document.addEventListener('mouseup', function(e) {
        if (!hlEnabled || eraserMode) return;
        var upTarget = e.target;
        setTimeout(function() {
            var sel = window.getSelection();
            if (!sel || sel.rangeCount === 0) return;
            var range = sel.getRangeAt(0);
            var text = (range.toString() || '').trim();
            if (!text) {
                // 公式的可见字形由 CSS 绘制（DOM 里没有文字），拖选锚点经常落空，
                // 导致渲染后的公式"选不中"；按鼠标命中位置把整条公式直接高亮
                var mEl = upTarget && upTarget.closest ? upTarget.closest(MATH_SEL) : null;
                if (mEl && !mEl.closest('mark.hl-mark') && inHighlightable(mEl)) {
                    var outer = mEl;
                    while (outer.parentElement && outer.parentElement.closest(MATH_SEL)) {
                        outer = outer.parentElement.closest(MATH_SEL);
                    }
                    if (wrapElementInMark(outer, hlColor)) {
                        lastHighlightTime = Date.now();
                        saveHighlights();
                    }
                }
                sel.removeAllRanges();
                return;
            }
            if (!inHighlightable(range.commonAncestorContainer)) return;
            if (wrapRange(range, hlColor)) {
                lastHighlightTime = Date.now();
                saveHighlights();
            }
            sel.removeAllRanges();
        }, 0);
    });

    // 双击公式时清掉原生选区（高亮已在点击时完成，避免残留蓝色选区）
    document.addEventListener('dblclick', function(e) {
        if (!hlEnabled || eraserMode) return;
        if (e.target && e.target.closest && e.target.closest(MATH_SEL)) {
            var sel = window.getSelection();
            if (sel) sel.removeAllRanges();
        }
    });

    // 橡皮擦：点击荧光笔痕迹将其擦除
    document.addEventListener('mousedown', function(e) {
        if (!eraserMode) return;
        var mark = e.target && e.target.closest ? e.target.closest('mark.hl-mark') : null;
        if (!mark) return;
        e.preventDefault();
        unwrapMark(mark);
        saveHighlights();
    });

    // 荧光笔开启时，避免拖选选项文字误触勾选
    document.addEventListener('click', function(e) {
        if (!hlEnabled) return;
        if (Date.now() - lastHighlightTime < 300) {
            var label = e.target && e.target.closest ? e.target.closest('label.option') : null;
            if (label) { e.preventDefault(); e.stopPropagation(); }
        }
    }, true);

    // ========== 点读笔：点击单词 → 标记 + 查中文释义 ==========
    function wordAtPoint(x, y) {
        var range = null;
        if (document.caretRangeFromPoint) {
            range = document.caretRangeFromPoint(x, y);
        } else if (document.caretPositionFromPoint) {
            var pos = document.caretPositionFromPoint(x, y);
            if (!pos) return null;
            range = document.createRange();
            range.setStart(pos.offsetNode, pos.offset);
            range.setEnd(pos.offsetNode, pos.offset);
        }
        if (!range) return null;
        var node = range.startContainer;
        if (!node || node.nodeType !== 3) return null;
        var text = node.nodeValue;
        var offset = range.startOffset;
        var start = offset, end = offset;
        while (start > 0 && /[A-Za-z'’\-]/.test(text.charAt(start - 1))) start--;
        while (end < text.length && /[A-Za-z'’\-]/.test(text.charAt(end))) end++;
        var word = text.slice(start, end).replace(/^['’\-]+|['’\-]+$/g, '').trim();
        return (word && word.length >= 2) ? word : null;
    }

    function wrapTapWord(node, idx, length) {
        var parent = node.parentNode;
        if (!parent) return;
        var before = node.nodeValue.slice(0, idx);
        var after = node.nodeValue.slice(idx + length);
        var mark = document.createElement('mark');
        mark.className = 'tap-mark';
        mark.textContent = node.nodeValue.slice(idx, idx + length);
        if (after !== '') parent.insertBefore(document.createTextNode(after), node.nextSibling);
        parent.insertBefore(mark, node);
        if (before !== '') parent.insertBefore(document.createTextNode(before), mark);
        parent.removeChild(node);
    }

    function markTapWord(word, col) {
        var lower = word.toLowerCase();
        var walker = document.createTreeWalker(col, NodeFilter.SHOW_TEXT, {
            acceptNode: function(n) {
                if (!n.nodeValue || n.nodeValue.toLowerCase().indexOf(lower) === -1) return NodeFilter.FILTER_REJECT;
                var p = n.parentNode;
                if (!p || !p.closest) return NodeFilter.FILTER_REJECT;
                if (!p.closest('.rs-en')) return NodeFilter.FILTER_REJECT;
                if (p.closest('mark, .gloss, .rs-zh')) return NodeFilter.FILTER_REJECT;
                return NodeFilter.FILTER_ACCEPT;
            }
        });
        var node;
        while ((node = walker.nextNode())) {
            var idx = node.nodeValue.toLowerCase().indexOf(lower);
            if (idx === -1) continue;
            wrapTapWord(node, idx, word.length);
            return;
        }
    }

    function contextSentence(word, col) {
        var els = col.querySelectorAll('.rs-en');
        for (var i = 0; i < els.length; i++) {
            if (els[i].textContent.toLowerCase().indexOf(word.toLowerCase()) !== -1) {
                var t = els[i].textContent.trim();
                return t.length > 80 ? t.slice(0, 80) : t;
            }
        }
        return word;
    }

    function showTapTip(word, meaning, x, y) {
        if (!tapTipEl) {
            tapTipEl = document.createElement('div');
            tapTipEl.className = 'tap-tip';
            document.body.appendChild(tapTipEl);
        }
        tapTipEl.textContent = word + ' · ' + meaning;
        tapTipEl.style.left = x + 'px';
        tapTipEl.style.top = (y + 16) + 'px';
        tapTipEl.style.display = 'block';
    }

    function doTapLookup(word, x, y, col) {
        var lower = word.toLowerCase();
        var meaning = READING_VOCAB[lower];
        if (meaning) {
            markTapWord(word, col);
            showTapTip(word, meaning, x, y);
            return;
        }
        showTapTip(word, '查询中…', x, y);
        fetch('translate?word=' + encodeURIComponent(word) + '&context=' + encodeURIComponent(contextSentence(word, col)))
            .then(function(r) { return r.json(); })
            .then(function(j) {
                if (j && j.ok && j.meaning) {
                    READING_VOCAB[lower] = j.meaning;
                    markTapWord(word, col);
                    showTapTip(word, j.meaning, x, y);
                } else {
                    showTapTip(word, '未找到释义', x, y);
                }
            })
            .catch(function() { showTapTip(word, '翻译失败', x, y); });
    }

    document.addEventListener('click', function(e) {
        if (!tapMode) return;
        var col = e.target && e.target.closest ? e.target.closest('.reading-passage-col') : null;
        if (!col) return;
        if (e.target.closest && (e.target.closest('.rs-zh') || e.target.closest('.gloss'))) return;
        e.preventDefault();
        e.stopPropagation();
        var word = wordAtPoint(e.clientX, e.clientY);
        if (!word) return;
        doTapLookup(word, e.clientX, e.clientY, col);
    });

    restoreHighlights();
    hlState();

})();
</script>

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
<%@ include file="theme.jsp" %>
</body>
</html>