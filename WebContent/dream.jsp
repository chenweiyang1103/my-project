<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*" %>
<%
    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) {
        response.sendRedirect(request.getContextPath() + "/user?action=login");
        return;
    }
    DreamProfile dream = (DreamProfile) request.getAttribute("dream");
    if (dream == null) {
        dream = new DreamProfile();
        dream.setUserId(currentUser.getId());
    }

    String school = dream.getTargetSchool() != null ? dream.getTargetSchool() : "";
    String major = dream.getTargetMajor() != null ? dream.getTargetMajor() : "";
    String motivation = dream.getMotivation() != null ? dream.getMotivation() : "";
    int targetScore = dream.getTargetScore();

    // 年薪：元 → 万元（展示用）
    String salaryWanStr = "";
    if (dream.getTargetSalary() > 0) {
        double w = dream.getTargetSalary() / 10000.0;
        salaryWanStr = (w % 1 == 0) ? String.valueOf((int) w) : String.format("%.1f", w);
    }

    String campusImage = dream.getCampusImage() != null ? dream.getCampusImage() : "";
    String selectedScene = campusImage.startsWith("builtin:") ? campusImage.substring("builtin:".length()) : "none";
    String customUrl = (!campusImage.isEmpty() && !campusImage.startsWith("builtin:")) ? campusImage : "";

    // 喜欢的车（用于回显勾选）
    java.util.Set<String> favCars = new java.util.HashSet<>();
    String favRaw = dream.getFavoriteCars() != null ? dream.getFavoriteCars() : "";
    if (!favRaw.isEmpty()) {
        for (String s : favRaw.split(",")) if (!s.trim().isEmpty()) favCars.add(s.trim());
    }

    String csrfToken = (String) request.getAttribute("csrfToken");

    // 抖音直达链接（可选）：用户自己填的账号主页或任意车相关视频链接
    String douyinUrl = dream.getDouyinUrl() != null ? dream.getDouyinUrl() : "";

    // 上岸幻想时刻（可选，单条）
    String momentText = (String) request.getAttribute("momentText");
    if (momentText == null) momentText = "";
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>编辑我的梦想 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=100">
    <script src="js/schools.js"></script>
    <script src="js/majors.js"></script>
    <script src="js/schoolData.js"></script>
    <style>
        body { background: #f8fafc; min-height: 100vh; }
        .container { max-width: 1040px; margin: 0 auto; padding: 0 20px 60px; }
        .topbar { max-width: 1040px; margin-left: auto; margin-right: auto; padding: 12px 20px; }

        .dream-card {
            background: #fff;
            border: 1px solid #edf1f7;
            border-radius: 16px;
            padding: 28px 30px;
            box-shadow: 0 1px 2px rgba(15,23,42,0.04), 0 12px 32px -12px rgba(15,23,42,0.14);
        }
        .dream-card h1 { font-size: 1.35rem; font-weight: 800; color: #1e293b; margin-bottom: 4px; }
        .dream-card .sub { font-size: 0.85rem; color: #94a3b8; margin-bottom: 24px; }

        .field { margin-bottom: 20px; }
        .field label { display: block; font-size: 0.9rem; font-weight: 700; color: #374151; margin-bottom: 8px; }
        .field label .hint { font-weight: 400; color: #94a3b8; font-size: 0.78rem; }
        .field input, .field textarea {
            width: 100%; box-sizing: border-box;
            padding: 11px 14px; font-size: 0.95rem;
            border: 1px solid #e5e7eb; border-radius: 10px;
            color: #1e293b; outline: none;
            transition: border-color 0.15s, box-shadow 0.15s;
            font-family: inherit;
        }
        .field input:focus, .field textarea:focus {
            border-color: #6366f1;
            box-shadow: 0 0 0 3px rgba(99,102,241,0.12);
        }
        .field textarea { resize: vertical; min-height: 76px; }
        .two-fields { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }

        /* 场景图库 */
        .scene-grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 10px; }
        .scene-item {
            position: relative; border-radius: 12px; overflow: hidden;
            cursor: pointer; border: 3px solid transparent;
            transition: border-color 0.15s, transform 0.15s;
        }
        .scene-item:hover { transform: translateY(-2px); }
        .scene-item.selected { border-color: #6366f1; }
        .scene-item img { width: 100%; height: 64px; object-fit: cover; display: block; }
        .scene-item .scene-name {
            position: absolute; left: 0; right: 0; bottom: 0;
            padding: 3px 0; text-align: center;
            font-size: 0.7rem; color: #fff; font-weight: 600;
            background: linear-gradient(transparent, rgba(0,0,0,0.55));
        }
        .scene-item .check {
            position: absolute; top: 6px; right: 6px;
            width: 20px; height: 20px; border-radius: 50%;
            background: #6366f1; color: #fff; font-size: 0.75rem;
            display: none; align-items: center; justify-content: center;
        }
        .scene-item.selected .check { display: flex; }

        .car-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
        .car-check {
            display: flex; align-items: center; gap: 8px; padding: 10px 12px;
            background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 10px;
            cursor: pointer; transition: border-color 0.15s, background 0.15s;
        }
        .car-check:hover { border-color: #c7d2fe; }
        .car-check input { accent-color: #6366f1; width: 16px; height: 16px; cursor: pointer; flex-shrink: 0; }
        .car-check:has(input:checked) { background: #eef2ff; border-color: #6366f1; }
        .car-check .car-name { font-size: 0.85rem; color: #334155; font-weight: 600; }

        .url-preview {
            display: none; margin-top: 10px;
            width: 100%; max-height: 180px; object-fit: cover;
            border-radius: 12px; border: 1px solid #eef2f7;
        }

        .ai-fill-btn {
            width: 100%; padding: 12px;
            border: 1px dashed #a5b4fc; border-radius: 12px;
            background: linear-gradient(135deg, #eef2ff, #f5f3ff);
            color: #4f46e5; font-size: 0.92rem; font-weight: 700;
            cursor: pointer; transition: border-color 0.15s, background 0.15s, transform 0.15s;
        }
        .ai-fill-btn:hover { border-color: #6366f1; background: linear-gradient(135deg, #e0e7ff, #ede9fe); transform: translateY(-1px); }
        .ai-fill-btn.loading { opacity: 0.65; cursor: wait; }
        .ai-note { display: none; margin-top: 8px; font-size: 0.78rem; color: #64748b; line-height: 1.5; }
        .ai-note.show { display: block; }
        .ai-note.ok { color: #059669; }
        .ai-note.err { color: #dc2626; }

        /* 学硕/专硕筛选 */
        .type-toggle { display: inline-flex; margin-bottom: 8px; border: 1px solid #e5e7eb; border-radius: 999px; overflow: hidden; }
        .type-toggle button {
            border: none; background: #fff; padding: 5px 14px; font-size: 0.78rem;
            font-weight: 600; color: #64748b; cursor: pointer;
        }
        .type-toggle button.active { background: #6366f1; color: #fff; }

        /* 只读字段 */
        .field input[readonly] {
            background: #f1f5f9; color: #475569; cursor: default;
            border-style: dashed;
        }
        .field input[readonly]:focus { box-shadow: none; border-color: #e5e7eb; }

        /* 择校情报面板 */
        .intel-panel {
            display: none; margin-bottom: 20px; padding: 18px 20px;
            background: linear-gradient(135deg, #f5f7ff, #fdf4ff);
            border: 1px solid #e0e7ff; border-radius: 14px;
        }
        .intel-panel.show { display: block; }
        .intel-title { font-size: 0.88rem; font-weight: 800; color: #3730a3; margin-bottom: 12px; }
        .intel-title .badge { font-size: 0.7rem; font-weight: 600; padding: 1px 8px; border-radius: 999px; margin-left: 6px; vertical-align: middle; }
        .intel-title .badge.real { background: #dcfce7; color: #15803d; }
        .intel-title .badge.ai { background: #fef3c7; color: #b45309; }
        .intel-metrics { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; margin-bottom: 12px; }
        .intel-metric { background: #fff; border: 1px solid #eef2f7; border-radius: 10px; padding: 10px 12px; text-align: center; }
        .intel-metric .m-label { font-size: 0.72rem; color: #94a3b8; }
        .intel-metric .m-num { font-size: 1.05rem; font-weight: 800; color: #1e293b; margin-top: 2px; }
        .trend-block { margin-top: 14px; }
        .trend-head { font-size: 0.8rem; font-weight: 700; color: #475569; margin-bottom: 8px; }
        .trend-body { display: flex; align-items: flex-start; gap: 10px; }
        .trend-chart { flex: 1.5; min-width: 0; background: #fff; border: 1px solid #eef2f7; border-radius: 10px; padding: 10px; }
        .trend-chart svg { display: block; width: 100%; height: auto; }
        .chart-empty { display: flex; align-items: center; justify-content: center; height: 90px; color: #cbd5e1; font-size: 0.8rem; }
        .trend-table { flex: 1; border-collapse: collapse; background: #fff; border: 1px solid #eef2f7; border-radius: 10px; overflow: hidden; }
        .trend-table th, .trend-table td { padding: 6px 10px; font-size: 0.78rem; text-align: center; border-bottom: 1px solid #f1f5f9; }
        .trend-table th { background: #f8fafc; color: #64748b; font-weight: 700; }
        .trend-table td { color: #1e293b; }
        .trend-table td:last-child { font-weight: 700; color: #4338ca; }
        .intel-src { margin-top: 10px; font-size: 0.72rem; color: #94a3b8; }

        .save-btn {
            width: 100%; margin-top: 8px; padding: 13px;
            border: none; border-radius: 12px;
            background: linear-gradient(135deg, #6366f1, #7c3aed);
            color: #fff; font-size: 1rem; font-weight: 700;
            cursor: pointer; transition: transform 0.15s, box-shadow 0.15s;
            box-shadow: 0 6px 16px -6px rgba(99,102,241,0.6);
        }
        .save-btn:hover { transform: translateY(-2px); box-shadow: 0 10px 24px -6px rgba(99,102,241,0.7); }
        .cancel-link { display: block; text-align: center; margin-top: 14px; color: #94a3b8; text-decoration: none; font-size: 0.85rem; }
        .cancel-link:hover { color: #64748b; }

        @media (max-width: 600px) {
            .two-fields { grid-template-columns: 1fr; }
            .scene-grid { grid-template-columns: repeat(3, 1fr); }
            .trend-body { flex-direction: column; }
        }
    </style>
</head>
<body>
    <div class="topbar">
        <div class="topbar-left">
            <span class="logo-text">🎓 考研智能刷题平台</span>
        </div>
        <div class="topbar-right">
            <a href="dashboard" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">← 返回仪表盘</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
        </div>
    </div>

    <div class="container">
        <div class="dream-card">
            <h1>✏️ 编辑我的梦想</h1>
            <div class="sub">把那个想去的地方写下来，它会贴在首页愿景墙上，每天提醒你为什么出发。</div>

            <form method="post" action="dream">
                <input type="hidden" name="_csrf" value="<%= csrfToken != null ? csrfToken : "" %>">

                <div class="two-fields">
                    <div class="field">
                        <label>目标学校 <span class="hint">（输入关键字自动匹配）</span></label>
                        <input type="text" name="targetSchool" id="targetSchool" list="schoolList" value="<%= school %>" placeholder="例如：清华大学" autocomplete="off">
                        <datalist id="schoolList"></datalist>
                    </div>
                    <div class="field">
                        <label>目标专业 <span class="hint">（全目录自动匹配，可分学硕/专硕）</span></label>
                        <div class="type-toggle">
                            <button type="button" data-type="all" class="active">全部</button>
                            <button type="button" data-type="academic">学硕</button>
                            <button type="button" data-type="professional">专硕</button>
                        </div>
                        <input type="text" name="targetMajor" id="targetMajor" list="majorList" value="<%= major %>" placeholder="例如：计算机科学与技术 / 0854 电子信息" autocomplete="off">
                        <datalist id="majorList"></datalist>
                    </div>
                </div>

                <div class="field">
                    <button type="button" id="aiFillBtn" class="ai-fill-btn">✨ 一键获取 分数线 / 年薪 / 校园风光</button>
                    <div id="aiNote" class="ai-note">填好学校（和专业）后点这里，系统自动匹配真实数据，未收录的用 AI 估算兜底。分数线与年薪由系统提供，不可手改。</div>
                </div>

                <!-- 择校情报面板：历年分数线 / 复录比（曲线图+表格） / 复试人数 / 年薪 -->
                <div id="intelPanel" class="intel-panel">
                    <div class="intel-title">
                        📊 <span id="intelSchool">目标院校</span> 择校情报
                        <span id="intelBadge" class="badge real">真实数据</span>
                    </div>
                    <div class="intel-metrics">
                        <div class="intel-metric">
                            <div class="m-label">毕业年薪</div>
                            <div class="m-num" id="intelSalary">待收录</div>
                        </div>
                        <div class="intel-metric">
                            <div class="m-label">复试人数</div>
                            <div class="m-num" id="intelReexam">待收录</div>
                        </div>
                        <div class="intel-metric">
                            <div class="m-label">复录比（复试:录取）</div>
                            <div class="m-num" id="intelRatio">待收录</div>
                        </div>
                    </div>
                    <div class="trend-block">
                        <div class="trend-head">📈 历年复试线</div>
                        <div class="trend-body">
                            <div class="trend-chart" id="scoreChart"></div>
                            <table class="trend-table" id="scoreTable"></table>
                        </div>
                    </div>
                    <div class="trend-block">
                        <div class="trend-head">📉 历年复录比</div>
                        <div class="trend-body">
                            <div class="trend-chart" id="ratioChart"></div>
                            <table class="trend-table" id="ratioTable"></table>
                        </div>
                    </div>
                    <div class="intel-src" id="intelSrc"></div>
                </div>

                <!-- 年薪/分数线已并入上方「择校情报」面板展示，这里保留隐藏字段随表单一并保存 -->
                <input type="hidden" name="targetSalaryWan" id="targetSalaryWan" value="<%= salaryWanStr %>">
                <input type="hidden" name="targetScore" id="targetScore" value="<%= targetScore > 0 ? targetScore : "" %>">

                <div class="field">
                    <label>校园风光 <span class="hint">（选一张内置场景，或粘贴你自己的图片链接）</span></label>
                    <input type="hidden" name="scene" id="scene" value="<%= selectedScene %>">
                    <div class="scene-grid">
                        <div class="scene-item <%= "gate".equals(selectedScene) ? "selected" : "" %>" data-scene="gate" onclick="selectScene('gate', this)">
                            <img src="images/campus/gate.svg" alt="校门·晚霞">
                            <span class="scene-name">校门·晚霞</span>
                            <span class="check">✓</span>
                        </div>
                        <div class="scene-item <%= "library".equals(selectedScene) ? "selected" : "" %>" data-scene="library" onclick="selectScene('library', this)">
                            <img src="images/campus/library.svg" alt="图书馆">
                            <span class="scene-name">图书馆</span>
                            <span class="check">✓</span>
                        </div>
                        <div class="scene-item <%= "teaching".equals(selectedScene) ? "selected" : "" %>" data-scene="teaching" onclick="selectScene('teaching', this)">
                            <img src="images/campus/teaching.svg" alt="教学楼">
                            <span class="scene-name">教学楼</span>
                            <span class="check">✓</span>
                        </div>
                        <div class="scene-item <%= "sakura".equals(selectedScene) ? "selected" : "" %>" data-scene="sakura" onclick="selectScene('sakura', this)">
                            <img src="images/campus/sakura.svg" alt="樱花大道">
                            <span class="scene-name">樱花大道</span>
                            <span class="check">✓</span>
                        </div>
                        <div class="scene-item <%= "night".equals(selectedScene) ? "selected" : "" %>" data-scene="night" onclick="selectScene('night', this)">
                            <img src="images/campus/night.svg" alt="星空图书馆">
                            <span class="scene-name">星空图书馆</span>
                            <span class="check">✓</span>
                        </div>
                    </div>
                </div>

                <div class="field">
                    <label>自定义图片链接 <span class="hint">（可选，粘贴后优先于内置场景）</span></label>
                    <input type="text" name="customUrl" id="customUrl" value="<%= customUrl %>" placeholder="https://... 图片地址">
                    <img id="urlPreview" class="url-preview" alt="预览">
                </div>

                <div class="field">
                    <label>喜欢的车 <span class="hint">（勾选几辆，愿景墙只从这几辆里随机；不勾=全部随机）</span></label>
                    <div class="car-grid">
                        <% for (com.exam.service.SalaryVisualizer.Good c : com.exam.service.SalaryVisualizer.CARS) {
                               boolean on = favCars.contains(c.name); %>
                        <label class="car-check">
                            <input type="checkbox" name="favCar" value="<%= c.name %>" <%= on ? "checked" : "" %>>
                            <span class="car-name"><%= c.name %></span>
                        </label>
                        <% } %>
                    </div>
                </div>

                <div class="field">
                    <label>抖音直达链接 <span class="hint">（可选，粘贴你自己的抖音主页或任意车相关视频链接，愿景墙直接跳转，不用经过搜索登录页）</span></label>
                    <input type="text" name="douyinUrl" id="douyinUrl" value="<%= douyinUrl %>" placeholder="https://v.douyin.com/xxxx/ 或 https://www.douyin.com/user/xxxx">
                </div>

                <!-- 上岸幻想时刻：可选，一句话，跟梦想一起保存 -->
                <div class="field">
                    <label>✨ 上岸幻想时刻 <span class="hint">（可选，一句话即可，会展示在首页愿景墙上给自己充电）</span></label>
                    <textarea name="momentContent" maxlength="500" placeholder="例如：查分那天，我的名字出现在拟录取名单第一行，妈妈在旁边哭了……"><%= momentText %></textarea>
                </div>

                <button type="submit" class="save-btn">💾 保存我的梦想</button>
            </form>

            <a href="dashboard" class="cancel-link">先不填，回仪表盘看看</a>
        </div>
    </div>

<script>
// 1) 填充学校下拉（字符串匹配）
(function () {
    var dl = document.getElementById('schoolList');
    var list = window.SCHOOLS || [];
    if (!dl || !list.length) return;
    var html = '';
    for (var i = 0; i < list.length; i++) {
        html += '<option value="' + list[i] + '">';
    }
    dl.innerHTML = html;
})();

// 2) 专业下拉：全目录 + 学硕/专硕区分，输入关键字即时匹配
(function () {
    var majorList = document.getElementById('majorList');
    if (!majorList) return;

    var ACAD = window.MAJORS_ACADEMIC || [];
    var PROF = window.MAJORS_PROFESSIONAL || [];
    var currentType = 'all';

    function render() {
        var html = '';
        if (currentType === 'all' || currentType === 'academic') {
            for (var i = 0; i < ACAD.length; i++) html += '<option value="' + ACAD[i] + '（学硕）">';
        }
        if (currentType === 'all' || currentType === 'professional') {
            for (var i = 0; i < PROF.length; i++) html += '<option value="' + PROF[i] + '（专硕）">';
        }
        majorList.innerHTML = html;
    }
    render();

    var toggles = document.querySelectorAll('.type-toggle button');
    for (var t = 0; t < toggles.length; t++) {
        toggles[t].addEventListener('click', function () {
            currentType = this.getAttribute('data-type');
            for (var k = 0; k < toggles.length; k++) {
                toggles[k].classList.toggle('active', toggles[k] === this);
            }
            render();
        });
    }
})();

// 3) 一键获取 分数线 / 年薪 / 校园风光：先查真实数据库，未收录再用 AI 兜底
(function () {
    var btn = document.getElementById('aiFillBtn');
    var note = document.getElementById('aiNote');
    if (!btn || !note) return;

    function showNote(text, cls) {
        note.textContent = text;
        note.className = 'ai-note show' + (cls ? ' ' + cls : '');
    }

    // 清洗专业名：去代码前缀 + 去（学硕/专硕）后缀
    function cleanMajor(v) {
        if (!v) return '';
        return v.replace(/^\d{4,6}\s+/, '').replace(/[（(]学硕[）)]/g, '').replace(/[（(]专硕[）)]/g, '').trim();
    }

    // 考研届：2026 → "26考研"
    function kaoyanYear(y) {
        return String(y).slice(-2) + '考研';
    }

    // 渲染「折线图 + 表格」组合（自绘 SVG，无外部图表库）
    function renderTrend(chartEl, tableEl, data, opts) {
        opts = opts || {};
        var color = opts.color || '#4338ca';
        var unit = opts.unit || '';
        var fmt = opts.fmt || function (v) { return v; };

        // 表格
        var tbody = '';
        for (var i = 0; i < data.length; i++) {
            tbody += '<tr><td>' + kaoyanYear(data[i].year) + '</td><td>' + fmt(data[i].value) + unit + '</td></tr>';
        }
        tableEl.innerHTML = '<thead><tr><th>届</th><th>' + (opts.tableHeader || '数值') + '</th></tr></thead><tbody>' + tbody + '</tbody>';

        // 折线图
        if (!data.length) {
            chartEl.innerHTML = '<div class="chart-empty">待收录</div>';
            return;
        }
        var W = 360, H = 130, padL = 30, padR = 16, padT = 24, padB = 24;
        var vals = data.map(function (d) { return d.value; });
        var min = Math.min.apply(null, vals), max = Math.max.apply(null, vals);
        if (data.length === 1) { min -= 10; max += 10; }
        else { var pad = (max - min) * 0.15 || 5; min -= pad; max += pad; }
        var range = max - min || 1;
        var n = data.length;
        function px(i) { return padL + (n === 1 ? (W - padL - padR) / 2 : i * (W - padL - padR) / (n - 1)); }
        function py(v) { return padT + (max - v) / range * (H - padT - padB); }

        var svg = '<svg viewBox="0 0 ' + W + ' ' + H + '">';
        for (var g = 0; g <= 2; g++) {
            var gy = padT + g * (H - padT - padB) / 2;
            svg += '<line x1="' + padL + '" y1="' + gy.toFixed(1) + '" x2="' + (W - padR) + '" y2="' + gy.toFixed(1) + '" stroke="#eef2f7" stroke-width="1"/>';
        }
        var pts = '';
        for (var j = 0; j < n; j++) pts += (j ? ' ' : '') + px(j).toFixed(1) + ',' + py(vals[j]).toFixed(1);
        svg += '<polyline fill="none" stroke="' + color + '" stroke-width="2.5" stroke-linejoin="round" stroke-linecap="round" points="' + pts + '"/>';
        for (var k = 0; k < n; k++) {
            var cx = px(k), cy = py(vals[k]);
            svg += '<circle cx="' + cx.toFixed(1) + '" cy="' + cy.toFixed(1) + '" r="3.5" fill="' + color + '"/>';
            svg += '<text x="' + cx.toFixed(1) + '" y="' + (cy - 7).toFixed(1) + '" text-anchor="middle" font-size="11" fill="#475569">' + fmt(vals[k]) + unit + '</text>';
            svg += '<text x="' + cx.toFixed(1) + '" y="' + (H - 7) + '" text-anchor="middle" font-size="10" fill="#94a3b8">' + kaoyanYear(data[k].year) + '</text>';
        }
        svg += '</svg>';
        chartEl.innerHTML = svg;
    }

    // 把数据填进只读字段 + 情报面板
    function fillPanel(data, isReal) {
        var panel = document.getElementById('intelPanel');
        if (panel) panel.classList.add('show');
        document.getElementById('intelSchool').textContent = document.getElementById('targetSchool').value.trim() || '目标院校';
        var badge = document.getElementById('intelBadge');
        badge.textContent = isReal ? '真实数据' : 'AI 估算';
        badge.className = 'badge ' + (isReal ? 'real' : 'ai');

        // 年薪
        var salaryEl = document.getElementById('intelSalary');
        if (data.salaryWan) {
            salaryEl.textContent = '¥' + data.salaryWan + '万';
            var f = document.getElementById('targetSalaryWan');
            if (f) f.value = data.salaryWan;
        } else {
            salaryEl.textContent = '待收录';
        }
        // 复试人数
        document.getElementById('intelReexam').textContent = data.reexamCount ? data.reexamCount + ' 人' : '待收录';
        // 复录比（最新）
        var ratioLines = data.ratioLines || [];
        var ratioText = '待收录';
        if (ratioLines.length) {
            ratioText = ratioLines[ratioLines.length - 1].ratio + ' : 1';
        } else if (data.ratio) {
            ratioText = data.ratio;
        } else if (data.reexamCount && data.admitCount) {
            ratioText = (data.reexamCount / data.admitCount).toFixed(1) + ' : 1';
        }
        document.getElementById('intelRatio').textContent = ratioText;

        // 历年复试线 → 折线图 + 表格
        var scoreLines = data.scoreLines || [];
        var scoreVals = scoreLines.map(function (s) { return { year: s.year, value: s.score }; });
        renderTrend(document.getElementById('scoreChart'), document.getElementById('scoreTable'), scoreVals,
            { color: '#4338ca', unit: '分', tableHeader: '复试线' });
        if (scoreLines.length) {
            var sf = document.getElementById('targetScore');
            if (sf) sf.value = scoreLines[scoreLines.length - 1].score;
        } else if (data.scoreLine) {
            var sf2 = document.getElementById('targetScore');
            if (sf2) sf2.value = data.scoreLine;
        }

        // 历年复录比 → 折线图 + 表格
        var ratioVals = ratioLines.map(function (r) { return { year: r.year, value: r.ratio }; });
        renderTrend(document.getElementById('ratioChart'), document.getElementById('ratioTable'), ratioVals,
            { color: '#059669', fmt: function (v) { return v + ' : 1'; }, tableHeader: '复录比' });

        // 来源
        var srcText = '';
        if (isReal && data.source) srcText += '数据来源：' + data.source + '　';
        if (data.note) srcText += data.note;
        document.getElementById('intelSrc').textContent = srcText;
    }

    function fetchReal(school, major) {
        return (window.findSchoolData && window.findSchoolData(school, major)) || null;
    }

    // 合并：真实数据库（已核实）按年份覆盖 AI 估算；真实库为 0/空的字段回退到 AI
    function mergeData(real, ai) {
        ai = ai || {};
        var scoreMap = {};
        var ratioMap = {};
        (ai.scoreLines || []).forEach(function (s) { scoreMap[s.year] = s.score; });
        (ai.ratioLines || []).forEach(function (r) { ratioMap[r.year] = r.ratio; });
        if (real) {
            (real.scoreLines || []).forEach(function (s) { scoreMap[s.year] = s.score; });
            (real.ratioLines || []).forEach(function (r) { ratioMap[r.year] = r.ratio; });
        }
        function sorted(map) {
            return Object.keys(map).map(Number).sort(function (a, b) { return a - b; })
                .map(function (y) { return { year: y, value: map[y] }; });
        }
        var scoreLines = Object.keys(scoreMap).map(Number).sort(function (a, b) { return a - b; })
            .map(function (y) { return { year: y, score: scoreMap[y] }; });
        var ratioLines = Object.keys(ratioMap).map(Number).sort(function (a, b) { return a - b; })
            .map(function (y) { return { year: y, ratio: ratioMap[y] }; });
        var data = {
            scoreLines: scoreLines,
            ratioLines: ratioLines,
            reexamCount: (real && real.reexamCount) ? real.reexamCount : ai.reexamCount,
            admitCount: (real && real.admitCount) ? real.admitCount : ai.admitCount,
            salaryWan: (real && real.salaryWan) ? real.salaryWan : ai.salaryWan,
            note: (real && real.note) ? real.note : ai.note,
            source: (real && real.source) ? real.source : (ai.note ? 'AI 估算' : '')
        };
        if (!scoreLines.length && !ratioLines.length && !data.reexamCount && !data.salaryWan) return null;
        return data;
    }

    var lastQuery = '';
    function doFetch() {
        var school = document.getElementById('targetSchool').value.trim();
        var major = cleanMajor(document.getElementById('targetMajor').value.trim());
        if (!school) {
            showNote('请先填目标学校。', 'err');
            return;
        }
        var key = school + '|' + major;
        if (key === lastQuery) return; // 同一查询不重复请求
        lastQuery = key;

        var real = fetchReal(school, major);
        btn.classList.add('loading');
        btn.disabled = true;
        btn.textContent = '⏳ AI 正在查询…';
        showNote('正在查询「' + school + (major ? ' · ' + major : '') + '」的择校数据…', '');
        var xhr = new XMLHttpRequest();
        xhr.open('GET', 'dream?action=profile&school=' + encodeURIComponent(school) + '&major=' + encodeURIComponent(major), true);
        xhr.onreadystatechange = function () {
            if (xhr.readyState !== 4) return;
            btn.classList.remove('loading');
            btn.disabled = false;
            btn.textContent = '✨ 一键获取 分数线 / 年薪 / 校园风光';
            var aiData = null;
            if (xhr.status === 200) {
                try {
                    var res = JSON.parse(xhr.responseText);
                    if (res.ok) aiData = res;
                } catch (e) { /* ignore */ }
            }
            var merged = mergeData(real, aiData);
            if (merged) {
                fillPanel(merged, !!real);
                if (aiData && aiData.scene && aiData.scene !== 'none') {
                    selectScene(aiData.scene, document.querySelector('.scene-item[data-scene="' + aiData.scene + '"]'));
                }
                showNote(real
                    ? '已匹配真实数据（' + (real.source || '官方') + '），其余年份/复录比/年薪由 AI 补充估算，以官方为准。'
                    : 'AI 估算完成，仅供参考，以官方为准。', 'ok');
            } else {
                showNote('查询失败，请稍后重试。', 'err');
            }
        };
        xhr.send();
    }

    btn.addEventListener('click', function () {
        lastQuery = ''; // 手动点击强制刷新
        doFetch();
    });

    // 选好专业后自动查询（无需点按钮，仿呱呱研选）
    var majorInput = document.getElementById('targetMajor');
    if (majorInput) {
        majorInput.addEventListener('change', function () {
            var school = document.getElementById('targetSchool').value.trim();
            var major = cleanMajor(majorInput.value.trim());
            if (school && major) doFetch();
        });
    }

    // 页面加载时：已填院校自动带出上次结果（本地秒开 + 后端24h缓存补全；未换校/专业不重复耗 token）
    (function autoShow() {
        var school = document.getElementById('targetSchool').value.trim();
        var major = cleanMajor(document.getElementById('targetMajor').value.trim());
        if (school) {
            var real = fetchReal(school, major);
            if (real) fillPanel(real, true);
            // 后端命中缓存时秒回（不耗 token），没缓存才触发一次 AI，之后 24h 内复用
            doFetch();
        }
    })();
})();

function selectScene(key, el) {
    document.getElementById('scene').value = key;
    document.querySelectorAll('.scene-item').forEach(function (item) {
        item.classList.toggle('selected', item === el);
    });
    // 选内置场景时清空自定义链接
    document.getElementById('customUrl').value = '';
    document.getElementById('urlPreview').style.display = 'none';
}

// 自定义 URL 实时预览
(function () {
    var input = document.getElementById('customUrl');
    var preview = document.getElementById('urlPreview');
    function refresh() {
        var v = input.value.trim();
        if (v && /^https?:\/\//i.test(v)) {
            preview.src = v;
            preview.style.display = 'block';
            // 填了自定义链接，取消内置场景选中
            document.getElementById('scene').value = 'none';
            document.querySelectorAll('.scene-item').forEach(function (item) {
                item.classList.remove('selected');
            });
        } else {
            preview.style.display = 'none';
        }
    }
    input.addEventListener('input', refresh);
    refresh();
})();
</script>
</body>
</html>
