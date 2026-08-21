<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.User, com.exam.util.CsrfUtil" %>
<%
    User currentUser = (User) session.getAttribute("user");
    // 未登录跳转
    if (currentUser == null) {
        response.sendRedirect("user?action=login&redirect=/material");
        return;
    }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>文件出题 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=18">
    <%@ include file="mathjax.jsp" %>
</head>
<body>
<div class="container">
    <!-- 顶部栏 -->
    <div class="topbar">
        <div class="topbar-left">
            <span class="logo-text">📝 考研智能刷题平台</span>
        </div>
        <div class="topbar-right">
            <span class="user-welcome">👋 <%= currentUser.getUsername() %></span>
            <a href="dashboard" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">📊 仪表盘</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
        </div>
    </div>

    <!-- 页面标题 -->
    <div class="upload-page-header">
        <h1>📄 文件出题</h1>
        <p>上传 PPT / Word / Excel / TXT / PDF 文件，AI 自动分析内容并生成考题</p>
    </div>

    <!-- 错误/提示信息 -->
    <% String error = (String) request.getAttribute("error");
       if (error != null) { %>
        <div class="msg-error" style="margin-bottom:20px;"><%= error %></div>
    <% } %>

    <!-- 上传区 -->
    <div class="upload-zone" id="uploadZone">
        <div class="upload-icon">📤</div>
        <div class="upload-text">点击上传或拖拽文件到此处</div>
        <div class="upload-hint">支持 .pptx、.ppt、.docx、.doc、.xlsx、.xls、.txt、.pdf，最大 20MB</div>
        <input type="file" id="fileInput" accept=".pptx,.ppt,.docx,.doc,.xlsx,.xls,.txt,.pdf">
    </div>

    <!-- 文件信息（隐藏） -->
    <div class="file-info" id="fileInfo" style="display:none;">
        <span class="file-icon">📎</span>
        <span class="file-name" id="fileName"></span>
        <span class="file-badge" id="charCount"></span>
        <span class="file-warn" id="truncatedBadge" style="display:none;">已截断</span>
    </div>

    <!-- 出题设置（隐藏） -->
    <div class="material-options" id="optionsPanel" style="display:none;">
        <div class="options-title-row">
            <span class="options-title">⚙️ 出题设置</span>
            <div class="opt-item" style="margin-left:auto;">
                <span class="opt-label">难度</span>
                <select id="difficultySelect">
                    <option value="1">简单</option>
                    <option value="2" selected>中等</option>
                    <option value="3">困难</option>
                </select>
            </div>
        </div>

        <!-- 知识点分析加载中 -->
        <div class="topic-loading" id="topicLoading" style="margin-bottom:16px;">
            <div class="spinner" style="display:inline-block;vertical-align:middle;margin-right:8px;"></div>
            <span>🤖 AI 正在分析文件知识点...</span>
        </div>

        <!-- 知识点选择面板 -->
        <div class="subtopic-panel" id="subtopicArea" style="display:none;margin-bottom:16px;">
            <div class="subtopic-panel-head">📌 选择要考察的知识点</div>
            <p class="subtopic-panel-hint">默认全选，取消勾选可排除不需要的知识点</p>
            <div class="subtopic-list" id="subtopicList"></div>
        </div>

        <!-- AI 分析失败时的兜底输入框 -->
        <div class="options-row" id="topicInputRow" style="display:none;">
            <span class="opt-label">知识点</span>
            <input type="text" class="topic-input" id="topicInput"
                placeholder="请输入或修改知识点，多个用逗号分隔">
        </div>

        <div class="options-row">
            <div class="opt-item">
                <span class="opt-label">单选</span>
                <div class="stepper-group">
                    <button type="button" class="stepper-btn" onclick="step('singleNum',-1)">−</button>
                    <span class="stepper-val" id="singleNum">3</span>
                    <button type="button" class="stepper-btn" onclick="step('singleNum',1)">+</button>
                </div>
            </div>
            <div class="opt-item">
                <span class="opt-label">判断</span>
                <div class="stepper-group">
                    <button type="button" class="stepper-btn" onclick="step('judgeNum',-1)">−</button>
                    <span class="stepper-val" id="judgeNum">2</span>
                    <button type="button" class="stepper-btn" onclick="step('judgeNum',1)">+</button>
                </div>
            </div>
            <div class="opt-item">
                <span class="opt-label">填空</span>
                <div class="stepper-group">
                    <button type="button" class="stepper-btn" onclick="step('fillNum',-1)">−</button>
                    <span class="stepper-val" id="fillNum">2</span>
                    <button type="button" class="stepper-btn" onclick="step('fillNum',1)">+</button>
                </div>
            </div>
            <div class="opt-item">
                <span class="opt-label">多选</span>
                <div class="stepper-group">
                    <button type="button" class="stepper-btn" onclick="step('multiNum',-1)">−</button>
                    <span class="stepper-val" id="multiNum">0</span>
                    <button type="button" class="stepper-btn" onclick="step('multiNum',1)">+</button>
                </div>
            </div>
            <div class="opt-item">
                <span class="opt-label">解答</span>
                <div class="stepper-group">
                    <button type="button" class="stepper-btn" onclick="step('shortNum',-1)">−</button>
                    <span class="stepper-val" id="shortNum">0</span>
                    <button type="button" class="stepper-btn" onclick="step('shortNum',1)">+</button>
                </div>
            </div>
        </div>
        <div class="options-row">
            <label class="opt-save-db" style="border-left:none;padding-left:0;">
                <input type="checkbox" id="saveToDB"> 保存题目到题库（可选）
            </label>
        </div>
    </div>

    <!-- 仿卷分析结果（隐藏） -->
    <div class="sim-result-panel" id="simResultPanel" style="display:none;">
        <div class="options-title-row">
            <span class="options-title">📊 题型分析结果</span>
            <span class="sim-subtitle">AI 已分析出题型分布，点击下方按钮生成仿卷</span>
        </div>
        <div class="sim-distribution" id="simDistribution"></div>
        <div class="options-row" style="margin-top:16px;">
            <label class="opt-save-db" style="border-left:none;padding-left:0;">
                <input type="checkbox" id="saveToDBSim"> 保存题目到题库（可选）
            </label>
        </div>
        <div class="form-actions" style="margin-top:16px;">
            <button type="button" class="btn btn-primary" onclick="confirmSimExam()">🚀 生成仿卷</button>
            <button type="button" class="btn btn-secondary" onclick="backToOptions()">← 返回出题设置</button>
        </div>
    </div>

    <!-- 提交区（隐藏） -->
    <div class="submit-area" id="submitArea" style="display:none;">
        <div class="submit-buttons">
            <button type="button" class="btn-generate btn-generate-quick" id="generateQuickBtn" onclick="startGenerateQuick()">
                🚀 开始出题
            </button>
            <button type="button" class="btn-generate btn-generate-sim" id="simExamBtn" onclick="startSimExam()" style="display:none;">
                📋 出仿卷
            </button>
            <button type="button" class="btn-generate btn-generate-exam" id="genExamBtn" onclick="startGenExam()">
                📄 生成试卷
            </button>
            <button type="button" class="btn-generate btn-generate-extract" id="extractBtn" onclick="startExtract()">
                📑 提取内容
            </button>
        </div>
        <p class="extract-hint">💡 「提取内容」：从文件中识别完整试卷（题目+选项+答案），生成在线电子版</p>
    </div>

    <!-- 试卷预览弹窗 -->
    <div class="exam-preview-overlay" id="previewOverlay" style="display:none;">
        <div class="exam-preview-modal">
            <div class="preview-head">
                <span>📄 试卷预览</span>
                <button class="preview-close" onclick="closePreview()">✕</button>
            </div>
            <div class="preview-body" id="previewBody"></div>
            <div class="preview-foot">
                <button class="btn btn-secondary" onclick="closePreview()">← 返回修改</button>
                <button class="btn btn-download" onclick="downloadWord()">📥 下载 Word</button>
                <button class="btn btn-primary" id="onlineExamBtn" onclick="startOnlineExam()">📝 在线做题</button>
            </div>
        </div>
    </div>

    <!-- 返回链接 -->
    <div style="text-align:center;margin-top:20px;">
        <a href="dashboard" class="btn-back">← 仪表盘</a>
    </div>
</div>

<!-- AI 生成中加载遮罩 -->
<div class="upload-loading-overlay" id="loadingOverlay">
    <div class="upload-loading-card">
        <div class="spinner-big"></div>
        <div class="loading-title">🤖 AI 正在分析文件内容并出题...</div>
        <div class="loading-desc" id="loadingDesc">这可能需要 30-60 秒，请耐心等待</div>
    </div>
</div>

<!-- 隐藏表单，用于提交出题请求 -->
<form id="generateForm" action="material" method="post" style="display:none;">
    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
    <input type="hidden" name="action" value="generate">
    <input type="hidden" name="text" id="formText">
    <input type="hidden" name="topic" id="formTopic">
    <input type="hidden" name="topics" id="formTopics">
    <input type="hidden" name="difficulty" id="formDifficulty">
    <input type="hidden" name="singleNum" id="formSingleNum">
    <input type="hidden" name="judgeNum" id="formJudgeNum">
    <input type="hidden" name="fillNum" id="formFillNum">
    <input type="hidden" name="multiNum" id="formMultiNum">
    <input type="hidden" name="shortNum" id="formShortNum">
    <input type="hidden" name="saveToDB" id="formSaveToDB">
</form>

<!-- 隐藏表单，用于提交仿卷请求 -->
<form id="simExamForm" action="material" method="post" style="display:none;">
    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
    <input type="hidden" name="action" value="generate">
    <input type="hidden" name="text" id="simFormText">
    <input type="hidden" name="topic" id="simFormTopic">
    <input type="hidden" name="difficulty" id="simFormDifficulty">
    <input type="hidden" name="singleNum" id="simFormSingleNum">
    <input type="hidden" name="judgeNum" id="simFormJudgeNum">
    <input type="hidden" name="fillNum" id="simFormFillNum">
    <input type="hidden" name="multiNum" id="simFormMultiNum">
    <input type="hidden" name="shortNum" id="simFormShortNum">
    <input type="hidden" name="saveToDB" id="simFormSaveToDB">
</form>

<!-- 隐藏表单，用于在线做题 -->
<form id="onlineExamForm" action="material" method="post" style="display:none;">
    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
    <input type="hidden" name="action" value="start-exam">
    <input type="hidden" name="questions" id="examQuestions">
	    <input type="hidden" name="source" id="examSourceInput">
</form>

<!-- 隐藏表单，用于下载 Word -->
<form id="downloadForm" action="material" method="post" style="display:none;">
    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
    <input type="hidden" name="action" value="download-word">
    <input type="hidden" name="questions" id="downloadQuestions">
</form>

<script>
// ===== 上传区交互 =====
var uploadZone = document.getElementById('uploadZone');
var fileInput = document.getElementById('fileInput');

uploadZone.addEventListener('click', function(e) {
    if (e.target !== fileInput) fileInput.click();
});

// 拖拽效果
uploadZone.addEventListener('dragover', function(e) {
    e.preventDefault();
    uploadZone.classList.add('drag-over');
});
uploadZone.addEventListener('dragleave', function() {
    uploadZone.classList.remove('drag-over');
});
uploadZone.addEventListener('drop', function(e) {
    e.preventDefault();
    uploadZone.classList.remove('drag-over');
    var files = e.dataTransfer.files;
    if (files.length > 0) {
        fileInput.files = files;
        handleFile(files[0]);
    }
});

fileInput.addEventListener('change', function() {
    if (fileInput.files.length > 0) {
        handleFile(fileInput.files[0]);
    }
});

// ===== 处理文件上传 =====
function handleFile(file) {
    // 校验格式
    var name = file.name.toLowerCase();
    var valid = name.endsWith('.pptx') || name.endsWith('.ppt')
              || name.endsWith('.docx') || name.endsWith('.doc')
              || name.endsWith('.xlsx') || name.endsWith('.xls')
              || name.endsWith('.txt')
              || name.endsWith('.pdf');
    if (!valid) {
        alert('不支持的文件格式，请上传 .pptx / .ppt / .docx / .doc / .xlsx / .xls / .txt / .pdf 文件');
        return;
    }
    if (file.size > 20 * 1024 * 1024) {
        alert('文件大小不能超过 20MB');
        return;
    }

    // 显示加载状态
    showUploading(true);

    var formData = new FormData();
    formData.append('_csrf', '<%= CsrfUtil.getToken(session) %>');
    formData.append('action', 'analyze');
    formData.append('file', file);

    var xhr = new XMLHttpRequest();
    xhr.open('POST', 'material', true);
    xhr.onload = function() {
        showUploading(false);
        try {
            var resp = JSON.parse(xhr.responseText);
            if (resp.ok) {
                showResult(resp);
            } else {
                alert('文件解析失败：' + (resp.error || '未知错误'));
            }
        } catch (e) {
            alert('服务器响应异常，请重试');
        }
    };
    xhr.onerror = function() {
        showUploading(false);
        alert('网络错误，请检查网络后重试');
    };
    xhr.send(formData);
}

function showUploading(loading) {
    var zone = document.getElementById('uploadZone');
    if (loading) {
        zone.querySelector('.upload-icon').textContent = '⏳';
        zone.querySelector('.upload-text').textContent = '正在提取文本...';
        zone.querySelector('.upload-hint').textContent = '请稍候';
        zone.style.pointerEvents = 'none';
        zone.style.opacity = '0.6';
    } else {
        zone.querySelector('.upload-icon').textContent = '📤';
        zone.querySelector('.upload-text').textContent = '点击上传或拖拽文件到此处';
        zone.querySelector('.upload-hint').textContent = '支持 .pptx、.ppt、.docx、.doc、.xlsx、.xls、.txt、.pdf，最大 20MB';
        zone.style.pointerEvents = '';
        zone.style.opacity = '';
    }
}

// 保存原始提取文本（供 AI 出题用）
var rawExtractedText = '';

function showResult(resp) {
    // 文件信息栏
    document.getElementById('fileInfo').style.display = 'flex';
    document.getElementById('fileName').textContent = resp.fileName;
    document.getElementById('charCount').textContent = resp.charCount + ' 字符';
    if (resp.truncated) {
        document.getElementById('truncatedBadge').style.display = '';
    } else {
        document.getElementById('truncatedBadge').style.display = 'none';
    }

    // 保存原始文本
    rawExtractedText = resp.text;

    // 显示出题设置面板
    document.getElementById('optionsPanel').style.display = '';
    document.getElementById('topicLoading').style.display = 'none';
    document.getElementById('submitArea').style.display = '';
}

function analyzeTopics(text) {
    var formData = new FormData();
    formData.append('_csrf', '<%= CsrfUtil.getToken(session) %>');
    formData.append('action', 'topics');
    formData.append('text', text);

    var xhr = new XMLHttpRequest();
    xhr.open('POST', 'material', true);
    xhr.onload = function() {
        document.getElementById('topicLoading').style.display = 'none';
        try {
            var resp = JSON.parse(xhr.responseText);
            if (resp.ok && resp.topics.length > 0) {
                showSubTopics(resp.topics);
                return;
            }
        } catch(e) {}
        // 失败：由用户在输入框中自行输入
        showTopicsFallback();
    };
    xhr.onerror = function() {
        showTopicsFallback();
    };
    xhr.send(formData);
}

function showTopicsFallback() {
    document.getElementById('topicLoading').style.display = 'none';
    // 显示输入框作为备用
    document.getElementById('topicInputRow').style.display = 'flex';
}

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
}

// ===== 步进器 =====
function step(id, delta) {
    var el = document.getElementById(id);
    var val = parseInt(el.textContent) + delta;
    if (val < 0) val = 0;
    if (val > 20) val = 20;
    el.textContent = val;
}

// ===== 提交出题（跳过知识点分析，直接出题）=====
function startGenerateQuick() {
    var text = rawExtractedText;
    if (!text) {
        alert('请先上传文件并提取文本内容');
        return;
    }

    var singleNum = parseInt(document.getElementById('singleNum').textContent);
    var judgeNum  = parseInt(document.getElementById('judgeNum').textContent);
    var fillNum   = parseInt(document.getElementById('fillNum').textContent);
    var multiNum  = parseInt(document.getElementById('multiNum').textContent);
    var shortNum  = parseInt(document.getElementById('shortNum').textContent);

    if (singleNum + judgeNum + fillNum + multiNum + shortNum <= 0) {
        alert('请至少选择一道题目');
        return;
    }

    // 直接出题，不传知识点
    document.getElementById('formTopics').value = '';
    doSubmit(text, singleNum, judgeNum, fillNum, multiNum, shortNum);
}

// ===== 提交出题（带知识点分析）=====
function startGenerate() {
    var text = rawExtractedText;
    if (!text) {
        alert('请先上传文件并提取文本内容');
        return;
    }

    var singleNum = parseInt(document.getElementById('singleNum').textContent);
    var judgeNum  = parseInt(document.getElementById('judgeNum').textContent);
    var fillNum   = parseInt(document.getElementById('fillNum').textContent);
    var multiNum  = parseInt(document.getElementById('multiNum').textContent);
    var shortNum  = parseInt(document.getElementById('shortNum').textContent);

    if (singleNum + judgeNum + fillNum + multiNum + shortNum <= 0) {
        alert('请至少选择一道题目');
        return;
    }

    // 收集选中的知识点
    var checks = document.querySelectorAll('#subtopicList input:checked');
    var selected = [];
    checks.forEach(function(c) { selected.push(c.value); });
    if (selected.length === 0) {
        var manualInput = document.getElementById('topicInput').value.trim();
        if (manualInput) selected.push(manualInput);
    }
    document.getElementById('formTopics').value = selected.join(',');
    doSubmit(text, singleNum, judgeNum, fillNum, multiNum);
}

function doSubmit(text, singleNum, judgeNum, fillNum, multiNum, shortNum) {
    // 填充隐藏表单
    document.getElementById('formText').value = text;
    document.getElementById('formTopic').value = '';
    document.getElementById('formDifficulty').value = document.getElementById('difficultySelect').value;
    document.getElementById('formSingleNum').value = singleNum;
    document.getElementById('formJudgeNum').value = judgeNum;
    document.getElementById('formFillNum').value = fillNum;
    document.getElementById('formMultiNum').value = multiNum;
    document.getElementById('formShortNum').value = shortNum;
    document.getElementById('formSaveToDB').value = document.getElementById('saveToDB').checked ? 'on' : '';

    // 显示加载遮罩
    document.getElementById('loadingOverlay').style.display = 'flex';
    var qb = document.getElementById('generateQuickBtn');
    if (qb) qb.disabled = true;

    // 根据题目数量给出预估时间
    var total = singleNum + judgeNum + fillNum + multiNum + shortNum;
    var types = (singleNum > 0 ? 1 : 0) + (judgeNum > 0 ? 1 : 0)
              + (fillNum > 0 ? 1 : 0) + (multiNum > 0 ? 1 : 0) + (shortNum > 0 ? 1 : 0);
    var est = Math.max(20, types * 15 + total * 3);
    document.getElementById('loadingDesc').textContent =
        '预计需要 ' + est + ' 秒，共生成 ' + total + ' 道题，请耐心等待';

    // 提交表单
    document.getElementById('generateForm').submit();
}

// ===== 仿卷功能 =====
function showSimExamBtn() {
    document.getElementById('simExamBtn').style.display = 'inline-block';
}

function startSimExam() {
    var text = rawExtractedText;
    if (!text) {
        alert('请先上传文件并提取文本内容');
        return;
    }

    // 显示加载遮罩
    document.getElementById('loadingOverlay').style.display = 'flex';
    document.getElementById('simExamBtn').disabled = true;
    document.getElementById('loadingDesc').textContent = 'AI 正在分析试卷题型分布...';

    var formData = new FormData();
    formData.append('_csrf', '<%= CsrfUtil.getToken(session) %>');
    formData.append('action', 'analyze-type');
    formData.append('text', text);

    var xhr = new XMLHttpRequest();
    xhr.open('POST', 'material', true);
    xhr.onload = function() {
        try {
            var resp = JSON.parse(xhr.responseText);
            if (resp.ok && resp.distribution) {
                showSimDistribution(resp.distribution);
            } else {
                alert('题型分析失败：' + (resp.error || '未知错误'));
                document.getElementById('loadingOverlay').style.display = 'none';
                document.getElementById('simExamBtn').disabled = false;
            }
        } catch(e) {
            alert('服务器响应异常，请重试');
            document.getElementById('loadingOverlay').style.display = 'none';
            document.getElementById('simExamBtn').disabled = false;
        }
    };
    xhr.onerror = function() {
        alert('网络错误，请检查网络后重试');
        document.getElementById('loadingOverlay').style.display = 'none';
        document.getElementById('simExamBtn').disabled = false;
    };
    xhr.send(formData);
}

function showSimDistribution(d) {
    // 隐藏加载遮罩
    document.getElementById('loadingOverlay').style.display = 'none';

    // 更新题型分布显示
    var items = [
        {label: '单选题', key: 'single', defaultVal: d.single},
        {label: '判断题', key: 'judge', defaultVal: d.judge},
        {label: '填空题', key: 'fill', defaultVal: d.fill},
        {label: '多选题', key: 'multi', defaultVal: d.multi},
        {label: '解答题', key: 'short', defaultVal: d.short}
    ];

    var html = '';
    items.forEach(function(item) {
        html += '<div class="sim-item">';
        html += '<span class="sim-label">' + item.label + '</span>';
        html += '<div class="sim-stepper">';
        html += '<button type="button" onclick="simStep(\'' + item.key + '\',-1)">−</button>';
        html += '<span class="sim-val" id="sim_' + item.key + '">' + item.defaultVal + '</span>';
        html += '<button type="button" onclick="simStep(\'' + item.key + '\',1)">+</button>';
        html += '</div></div>';
    });
    document.getElementById('simDistribution').innerHTML = html;

    // 显示仿卷分析结果面板，隐藏出题设置面板
    document.getElementById('optionsPanel').style.display = 'none';
    document.getElementById('simResultPanel').style.display = 'block';
    document.getElementById('submitArea').style.display = 'none';
}

function simStep(key, delta) {
    var el = document.getElementById('sim_' + key);
    var val = parseInt(el.textContent) + delta;
    if (val < 0) val = 0;
    if (val > 20) val = 20;
    el.textContent = val;
}

function confirmSimExam() {
    var singleNum = parseInt(document.getElementById('sim_single').textContent);
    var judgeNum  = parseInt(document.getElementById('sim_judge').textContent);
    var fillNum   = parseInt(document.getElementById('sim_fill').textContent);
    var multiNum  = parseInt(document.getElementById('sim_multi').textContent);
    var shortNum  = parseInt(document.getElementById('sim_short').textContent);

    if (singleNum + judgeNum + fillNum + multiNum + shortNum <= 0) {
        alert('请至少生成一道题目');
        return;
    }

    document.getElementById('simFormText').value = rawExtractedText;
    document.getElementById('simFormTopic').value = '';
    document.getElementById('simFormDifficulty').value = document.getElementById('difficultySelect').value;
    document.getElementById('simFormSingleNum').value = singleNum;
    document.getElementById('simFormJudgeNum').value = judgeNum;
    document.getElementById('simFormFillNum').value = fillNum;
    document.getElementById('simFormMultiNum').value = multiNum;
    document.getElementById('simFormShortNum').value = shortNum;
    document.getElementById('simFormSaveToDB').value = document.getElementById('saveToDBSim').checked ? 'on' : '';

    document.getElementById('loadingOverlay').style.display = 'flex';
    document.getElementById('loadingDesc').textContent = 'AI 正在根据题型分布生成仿卷，请稍候...';

    document.getElementById('simExamForm').submit();
}

function backToOptions() {
    document.getElementById('simResultPanel').style.display = 'none';
    document.getElementById('optionsPanel').style.display = '';
    document.getElementById('submitArea').style.display = '';
    document.getElementById('simExamBtn').style.display = 'inline-block';
}

// ===== 生成试卷（识别题型结构，生成同结构新试卷）=====
var generatedQuestions = [];
	var previewSource = '';

function startGenExam() {
    if (!rawExtractedText) {
        alert('请先上传文件并提取文本内容');
        return;
    }
    document.getElementById('loadingOverlay').style.display = 'flex';
    document.getElementById('loadingDesc').textContent = 'AI 正在分析试卷结构并生成新试卷...';
    document.getElementById('genExamBtn').disabled = true;

    var xhr = new XMLHttpRequest();
    xhr.open('POST', 'material', true);
    xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
    xhr.onload = function() {
        document.getElementById('loadingOverlay').style.display = 'none';
        document.getElementById('genExamBtn').disabled = false;
        try {
            var resp = JSON.parse(xhr.responseText);
            if (resp.ok && resp.questions && resp.questions.length > 0) {
                generatedQuestions = resp.questions;
	                previewSource = 'genexam';
                showPreview(resp.structure, resp.questions);
            } else {
                alert('生成失败：' + (resp.error || '未知错误'));
            }
        } catch(e) {
            alert('服务器响应异常，请重试');
        }
    };
    xhr.onerror = function() {
        document.getElementById('loadingOverlay').style.display = 'none';
        document.getElementById('genExamBtn').disabled = false;
        alert('网络错误，请重试');
    };
    var body = '_csrf=' + encodeURIComponent(document.querySelector('[name="_csrf"]').value)
        + '&action=generate-exam&text=' + encodeURIComponent(rawExtractedText);
    xhr.send(body);
}

// ===== 提取内容：从上传文件中识别试卷题目 =====
function startExtract() {
    if (!rawExtractedText) {
        alert('请先上传文件并提取文本内容');
        return;
    }
    document.getElementById('loadingOverlay').style.display = 'flex';
    document.getElementById('loadingDesc').textContent = 'AI 正在从文件中识别试卷题目...';
    document.getElementById('extractBtn').disabled = true;

    var xhr = new XMLHttpRequest();
    xhr.open('POST', 'material', true);
    xhr.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
    xhr.onload = function() {
        document.getElementById('loadingOverlay').style.display = 'none';
        document.getElementById('extractBtn').disabled = false;
        try {
            var resp = JSON.parse(xhr.responseText);
            if (resp.ok && resp.questions && resp.questions.length > 0) {
                generatedQuestions = resp.questions;
	                previewSource = 'extract';
                showPreview(resp.structure, resp.questions);
                if (resp.saveMsg) {
                    console.log('[提取] ' + resp.saveMsg);
                }
            } else {
                alert('提取失败：' + (resp.error || '未知错误'));
            }
        } catch(e) {
            alert('服务器响应异常，请重试');
        }
    };
    xhr.onerror = function() {
        document.getElementById('loadingOverlay').style.display = 'none';
        document.getElementById('extractBtn').disabled = false;
        alert('网络错误，请重试');
    };
    var body = '_csrf=' + encodeURIComponent(document.querySelector('[name="_csrf"]').value)
        + '&action=extract&text=' + encodeURIComponent(rawExtractedText);
    xhr.send(body);
}


// 渲染题目文本：保护LaTeX公式，转义HTML，支持换行
function renderQuestionText(title) {
    try {
        var text = title || '';
        if (!text) return '';

        // Step 1: 保护已有的 $$...$$ 和 $...$ 数学块，防止被 HTML 转义破坏
        var mathBlocks = [];
        // 先保护 $$...$$（多行）
        text = text.replace(/\$\$([\s\S]*?)\$\$/g, function(m, inner) {
            mathBlocks.push('$$' + inner + '$$');
            return '￰D' + (mathBlocks.length - 1) + '￰';
        });
        // 再保护 $...$（单行）
        text = text.replace(/\$([^$\n\r]+)\$/g, function(m, inner) {
            mathBlocks.push('$' + inner + '$');
            return '￰M' + (mathBlocks.length - 1) + '￰';
        });

        // Step 2: HTML 转义（防止 < > & 等破坏页面）
        text = text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

        // Step 3: 恢复数学块
        text = text.replace(/￰D(\d+)￰/g, function(m, i) { return mathBlocks[parseInt(i)] || ''; });
        text = text.replace(/￰M(\d+)￰/g, function(m, i) { return mathBlocks[parseInt(i)] || ''; });

        // Step 4: 换行转 <br>
        text = text.replace(/\n/g, '<br>');

        return text;
    } catch(e) {
        // 容错：解析失败时返回 HTML 转义后的文本
        var t = title || '';
        return t.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
    }
}
function showPreview(structure, questions) {
	    var typeLabels = {1:'一、', 2:'二、', 3:'三、', 4:'四、', 5:'五、'};
	    var html = '';
	    var qIdx = 0;
	    if (structure && structure.length > 0) {
	        for (var s = 0; s < structure.length; s++) {
	            var st = structure[s];
	            var label = (typeLabels[s] || '') + st.name + '（共' + st.count + '题）';
	            html += '<div class="preview-section"><h3>' + label + '</h3>';
	            for (var k = 0; k < st.count && qIdx < questions.length; k++) {
	                var q = questions[qIdx];
	                qIdx++;
	                html += '<div class="preview-q"><p><strong>' + qIdx + '.</strong> ' + renderQuestionText(q.title || q.question || '题目内容缺失') + '</p>';
	                if (q.optionA) {
	                    html += '<p class="preview-opt">A. ' + renderQuestionText(q.optionA) + '</p>';
	                    html += '<p class="preview-opt">B. ' + renderQuestionText(q.optionB) + '</p>';
	                    html += '<p class="preview-opt">C. ' + renderQuestionText(q.optionC) + '</p>';
	                    html += '<p class="preview-opt">D. ' + renderQuestionText(q.optionD) + '</p>';
	                }
	                if (q.type == 2 || q.type === '2') {
	                    html += '<p class="preview-opt">（  ）对      （  ）错</p>';
	                } else if (q.type == 3 || q.type === '3') {
	                    html += '<p class="preview-opt" style="color:#94a3b8;">（填空题，请在横线上作答）</p>';
	                }
	                html += '</div>';
	            }
	            html += '</div>';
	        }
	    } else {
	        // 无结构信息时直接按题目 type 分组
	        var types = {1:{name:'一、单选题'}, 2:{name:'二、判断题'}, 3:{name:'三、填空题'}, 4:{name:'四、多选题'}, 5:{name:'五、解答题'}};
	        var curType = 0, curName = '';
	        for (var i = 0; i < questions.length; i++) {
	            var q = questions[i];
	            if (q.type != curType) {
	                if (curType !== 0) html += '</div>';
	                curType = q.type;
	                var t2 = types[curType] || {name:'题目'};
	                html += '<div class="preview-section"><h3>' + t2.name + '</h3>';
	            }
	            var n = i + 1;
	            html += '<div class="preview-q"><p><strong>' + n + '.</strong> ' + renderQuestionText(q.title || q.question || '题目内容缺失') + '</p>';
	            if (q.optionA) {
	                html += '<p class="preview-opt">A. ' + renderQuestionText(q.optionA) + '</p>';
	                html += '<p class="preview-opt">B. ' + renderQuestionText(q.optionB) + '</p>';
	                html += '<p class="preview-opt">C. ' + renderQuestionText(q.optionC) + '</p>';
	                html += '<p class="preview-opt">D. ' + renderQuestionText(q.optionD) + '</p>';
	            }
	            if (q.type == 2 || q.type === '2') {
	                html += '<p class="preview-opt">（  ）对      （  ）错</p>';
	            } else if (q.type == 3 || q.type === '3') {
	                html += '<p class="preview-opt" style="color:#94a3b8;">（填空题，请在横线上作答）</p>';
	            }
	        }
	        if (curType !== 0) html += '</div>';
	    }
	    document.getElementById('previewBody').innerHTML = html;
	    document.getElementById('previewOverlay').style.display = 'flex';
	    // 等待 MathJax 加载完成后渲染（异步加载可能还没 ready）
	    var retry = 0;
	    function renderMath() {
	        if (window.MathJax && MathJax.typesetPromise) {
	            MathJax.typesetPromise([document.getElementById('previewBody')]).catch(function(){});
	        } else if (retry < 30) {
	            retry++;
	            setTimeout(renderMath, 200);
	        }
	    }
	    setTimeout(renderMath, 100);
	}
function closePreview() {
    document.getElementById('previewOverlay').style.display = 'none';
}

function downloadWord() {
	    if (generatedQuestions.length === 0) {
	        alert('没有可下载的题目');
	        return;
	    }
	    document.getElementById('downloadQuestions').value = JSON.stringify(generatedQuestions);
	    document.getElementById('downloadForm').submit();
	}

	// 在线做题：将生成的试卷存入 session 并跳转答题页
	function startOnlineExam() {
	    if (generatedQuestions.length === 0) {
	        alert('没有可用的题目');
	        return;
	    }
		    document.getElementById('examQuestions').value = JSON.stringify(generatedQuestions);
		    document.getElementById('examSourceInput').value = previewSource || '';
	    document.getElementById('onlineExamForm').submit();
	}

// 修复浏览器后退时 bfcache 恢复导致遮罩残留
window.addEventListener('pageshow', function(e) {
    var overlay = document.getElementById('loadingOverlay');
    if (overlay) overlay.style.display = 'none';
});
document.addEventListener('DOMContentLoaded', function() {
    var overlay = document.getElementById('loadingOverlay');
    if (overlay) overlay.style.display = 'none';
});
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
