<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*, com.exam.dao.*, java.util.*" %>
<%
    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) {
        response.sendRedirect(request.getContextPath() + "/user?action=login");
        return;
    }

    LearningGoal activeGoal = (LearningGoal) request.getAttribute("activeGoal");
    List<Subject> subjects = (List<Subject>) request.getAttribute("subjects");
    Boolean checkedInToday = (Boolean) request.getAttribute("checkedInToday");
    Integer streak = (Integer) request.getAttribute("streak");
    Integer totalQuestions = (Integer) request.getAttribute("totalQuestions");
    String accuracy = (String) request.getAttribute("accuracy");
    Integer wrongCount = (Integer) request.getAttribute("wrongCount");
    List<Score> recentScores = (List<Score>) request.getAttribute("recentScores");
    List<String> checkinDates = (List<String>) request.getAttribute("checkinDates");
    List<UserProgress> progressList = (List<UserProgress>) request.getAttribute("progressList");
    List<UserProgress> weakCategories = (List<UserProgress>) request.getAttribute("weakCategories");

    if (streak == null) streak = 0;
    if (totalQuestions == null) totalQuestions = 0;
    if (accuracy == null) accuracy = "0.0";
    if (wrongCount == null) wrongCount = 0;
    if (checkinDates == null) checkinDates = new ArrayList<>();

    long daysRemaining = activeGoal != null ? activeGoal.getDaysRemaining() : -1;

    int checkinCount = checkinDates != null ? checkinDates.size() : 0;
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>学习仪表盘 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
    <style>
        .dash-header {
            background: linear-gradient(135deg, #6366f1, #8b5cf6);
            border-radius: 16px;
            padding: 32px 36px;
            color: #fff;
            margin-bottom: 24px;
            position: relative;
            overflow: hidden;
        }
        .dash-header::after {
            content: '';
            position: absolute;
            top: -50px; right: -50px;
            width: 200px; height: 200px;
            background: rgba(255,255,255,0.08);
            border-radius: 50%;
        }
        .dash-header h1 { font-size: 1.6rem; font-weight: 700; margin-bottom: 6px; position: relative; z-index: 1; }
        .dash-header .goal-info { font-size: 0.95rem; opacity: 0.9; position: relative; z-index: 1; }
        .dash-header .countdown {
            display: inline-block;
            background: rgba(255,255,255,0.2);
            padding: 4px 14px;
            border-radius: 20px;
            font-size: 0.9rem;
            margin-top: 8px;
            position: relative; z-index: 1;
        }
        .dash-header .countdown.urgent { background: rgba(255,200,100,0.35); }

        .stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 24px; }
        .stat-card {
            background: #fff;
            border-radius: 12px;
            padding: 20px 24px;
            text-align: center;
            box-shadow: 0 1px 3px rgba(0,0,0,0.06);
            transition: transform 0.2s;
        }
        .stat-card:hover { transform: translateY(-2px); }
        .stat-card .stat-num { font-size: 2rem; font-weight: 800; color: #6366f1; }
        .stat-card .stat-label { font-size: 0.85rem; color: #94a3b8; margin-top: 4px; }

        .quick-actions { display: flex; gap: 12px; margin-bottom: 24px; flex-wrap: wrap; }
        .quick-btn {
            display: inline-flex; align-items: center; gap: 6px;
            padding: 10px 20px;
            border-radius: 10px;
            font-size: 0.95rem; font-weight: 600;
            text-decoration: none;
            transition: all 0.2s;
        }
        .quick-btn-primary   { background: #6366f1; color: #fff; }
        .quick-btn-primary:hover { background: #4f46e5; transform: translateY(-1px); }
        .quick-btn-secondary { background: #f1f5f9; color: #475569; }
        .quick-btn-secondary:hover { background: #e2e8f0; }
        .quick-btn-accent    { background: #fef3c7; color: #92400e; }
        .quick-btn-accent:hover { background: #fde68a; }

        .two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 24px; margin-bottom: 24px; }
        .panel {
            background: #fff;
            border-radius: 12px;
            padding: 24px;
            box-shadow: 0 1px 3px rgba(0,0,0,0.06);
        }
        .panel h3 { font-size: 1.05rem; font-weight: 700; margin-bottom: 16px; color: #1e293b; }

        .subject-item { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }
        .subject-item .sub-icon { font-size: 1.4rem; width: 36px; text-align: center; }
        .subject-item .sub-name { flex: 1; font-size: 0.9rem; font-weight: 600; }
        .subject-item .sub-bar {
            width: 120px; height: 8px;
            background: #e2e8f0; border-radius: 4px;
            overflow: hidden;
        }
        .subject-item .sub-bar-fill {
            height: 100%; border-radius: 4px;
            background: linear-gradient(90deg, #6366f1, #8b5cf6);
        }

        .score-row { display: flex; justify-content: space-between; align-items: center;
            padding: 10px 0; border-bottom: 1px solid #f1f5f9; font-size: 0.9rem; }
        .score-row:last-child { border-bottom: none; }
        .score-badge {
            padding: 2px 10px; border-radius: 12px;
            font-size: 0.8rem; font-weight: 600;
        }
        .score-badge-good { background: #dcfce7; color: #16a34a; }
        .score-badge-ok   { background: #fef3c7; color: #92400e; }
        .score-badge-bad  { background: #fee2e2; color: #dc2626; }

        .empty-hint { text-align: center; color: #94a3b8; padding: 24px; font-size: 0.9rem; }

        @media (max-width: 768px) {
            .stat-grid { grid-template-columns: repeat(2, 1fr); }
            .two-col { grid-template-columns: 1fr; }
        }
    </style>
</head>
<body>
<div class="container">
    <div class="topbar">
        <div class="topbar-left">
            <span class="logo-text">🎓 考研智能刷题平台</span>
        </div>
        <div class="topbar-right">
            <span class="user-welcome">👋 <%= currentUser.getUsername() %></span>
            <a href="./?browse=1" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">🏠 首页</a>
            <a href="goals" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">🎯 我的目标</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
            <button class="btn-settings" onclick="openSettings()" title="高级设置">⚙️</button>
        </div>
    </div>

    <!-- 目标横幅 -->
    <div class="dash-header">
        <% if (activeGoal != null) { %>
            <h1>📚 <%= activeGoal.getName() %></h1>
            <div class="goal-info"><%= activeGoal.getDescription() %></div>
            <% if (daysRemaining >= 0) { %>
                <div class="countdown <%= daysRemaining < 30 ? "urgent" : "" %>">
                    ⏰ 距离考试还有 <strong><%= daysRemaining %></strong> 天
                </div>
            <% } %>
        <% } else { %>
            <h1>👋 欢迎使用考研智能刷题</h1>
            <div class="goal-info">设定你的考研目标，开启高效备考之旅</div>
            <a href="goals" class="quick-btn quick-btn-accent" style="margin-top:12px;display:inline-flex;">🎯 创建学习目标</a>
        <% } %>
    </div>

    <!-- 统计卡片 -->
    <div class="stat-grid">
        <div class="stat-card">
            <%
                int realTotal = 0, realCorrect = 0;
                if (progressList != null) {
                    for (UserProgress p : progressList) { realTotal += p.getTotalDone(); realCorrect += p.getTotalCorrect(); }
                }
                int displayTotal = realTotal > 0 ? realTotal : totalQuestions;
            %>
            <div class="stat-num"><%= displayTotal %></div>
            <div class="stat-label">📝 累计刷题</div>
        </div>
        <div class="stat-card">
            <%
                double realAcc = realTotal > 0 ? (realCorrect * 100.0 / realTotal) : Double.parseDouble(accuracy);
            %>
            <div class="stat-num"><%= String.format("%.1f", realAcc) %>%</div>
            <div class="stat-label">✅ 正确率</div>
        </div>
        <div class="stat-card">
            <div class="stat-num"><%= streak %></div>
            <div class="stat-label">🔥 连续打卡</div>
        </div>
        <div class="stat-card">
            <div class="stat-num"><%= wrongCount %></div>
            <div class="stat-label">📝 待复习错题</div>
        </div>
    </div>

    <!-- 快捷操作 -->
    <div class="quick-actions">
        <a href="aiexam" class="quick-btn quick-btn-primary">⚡ 开始刷题</a>
        <a href="material" class="quick-btn quick-btn-secondary">📄 上传真题生成模拟卷</a>
        <a href="wrong" class="quick-btn quick-btn-accent">📝 错题复习</a>
        <a href="daily" class="quick-btn <%= (checkedInToday != null && checkedInToday) ? "quick-btn-accent" : "quick-btn-secondary" %>">
            <%= (checkedInToday != null && checkedInToday) ? "✅ 每日一题" : "☀️ 今日打卡" %>
        </a>
    </div>

    <!-- 双栏 -->
    <div class="two-col">
        <!-- 学习进度 — 扁平科目 + 408分组可折叠 -->
        <div class="panel">
            <h3>📊 学习进度</h3>
            <%
                // 过滤掉旧数据里的题型名
                Set<String> typeNames = new HashSet<>(Arrays.asList("单选题","多选题","判断题","填空题","解答题"));
                // 构建 progress map：category → UserProgress
                Map<String, UserProgress> progMap = new LinkedHashMap<>();
                if (progressList != null) {
                    for (UserProgress p : progressList) {
                        if (!typeNames.contains(p.getCategory())) {
                            progMap.put(p.getCategory(), p);
                        }
                    }
                }

                // 用分组数据
                List<Subject> parentSubjects = (List<Subject>) request.getAttribute("parentSubjects");
                Map<Integer, List<Subject>> childMap = (Map<Integer, List<Subject>>) request.getAttribute("childMap");

                if (subjects != null && !subjects.isEmpty()) {
                    // 分离：有子科目的父级 vs 扁平科目
                    int maxDone = 1;
                    for (UserProgress p : progMap.values()) { if (p.getTotalDone() > maxDone) maxDone = p.getTotalDone(); }
                    int barDenom = Math.max(maxDone, 50);  // 进度条分母至少50，避免2题就满

                    // 构建 child 查找表
                    Set<Integer> childIds = new HashSet<>();
                    Map<Integer, Subject> parentById = new LinkedHashMap<>();

                    if (parentSubjects != null && childMap != null) {
                        for (Subject p : parentSubjects) {
                            parentById.put(p.getId(), p);
                            List<Subject> children = childMap.get(p.getId());
                            if (children != null) {
                                for (Subject c : children) childIds.add(c.getId());
                            }
                        }
                    }

                    // 先渲染扁平科目（没有子科目的父级 或 无parent_id的旧数据）
                    for (Subject s : subjects) {
                        if (childIds.contains(s.getId())) continue; // 是某父科目的子科目，跳过
                        List<Subject> children = childMap != null ? childMap.get(s.getId()) : null;
                        boolean hasChildren = children != null && !children.isEmpty();

                        if (hasChildren) {
                            // 有子科目 → 折叠组（如408）
                            int groupDone = 0, groupCorrect = 0;
                            for (Subject child : children) {
                                UserProgress prog = progMap.get(child.getName());
                                if (prog != null) { groupDone += prog.getTotalDone(); groupCorrect += prog.getTotalCorrect(); }
                            }
                            int groupPct = groupDone * 100 / barDenom;
                            String groupId = "group_" + s.getId();
                %>
                <div class="subject-group">
                    <div class="subject-group-header" onclick="toggleGroup('<%= groupId %>')" style="cursor:pointer;display:flex;align-items:center;gap:8px;padding:10px 0;border-bottom:1px solid #f1f5f9;user-select:none;">
                        <span class="group-arrow" id="<%= groupId %>_arrow" style="transition:transform 0.2s;font-size:0.7rem;">▼</span>
                        <span class="sub-icon" style="font-size:1.2rem;"><%= s.getIcon() %></span>
                        <span style="font-weight:700;font-size:1rem;flex:1;"><%= s.getName() %></span>
                        <span style="font-size:0.78rem;color:#64748b;">
                            <%= groupDone %>题 · <%= Math.min(groupPct, 100) %>%
                        </span>
                        <div class="sub-bar" style="width:80px;">
                            <div class="sub-bar-fill" style="width:<%= Math.min(groupPct, 100) %>%"></div>
                        </div>
                    </div>
                    <div class="subject-group-body" id="<%= groupId %>" style="padding-left:8px;">
                    <% for (Subject child : children) {
                        UserProgress prog = progMap.get(child.getName());
                        int done = prog != null ? prog.getTotalDone() : 0;
                        int correct = prog != null ? prog.getTotalCorrect() : 0;
                        int pct = done * 100 / barDenom;
                        String kpId = "kp_" + child.getId();
                        Map<Integer, List<KnowledgePoint>> kpMap2 = (Map<Integer, List<KnowledgePoint>>) request.getAttribute("kpMap");
                        List<KnowledgePoint> kps2 = kpMap2 != null ? kpMap2.get(child.getId()) : null;
                    %>
                        <div class="subject-item" style="padding-left:16px;flex-wrap:wrap;cursor:pointer;" onclick="toggleKP('<%= kpId %>')">
                            <span class="sub-icon"><%= child.getIcon() %></span>
                            <span class="sub-name" style="font-size:0.85rem;"><%= child.getName() %></span>
                            <div class="sub-bar">
                                <div class="sub-bar-fill" style="width:<%= Math.min(pct, 100) %>%"></div>
                            </div>
                            <span style="font-size:0.75rem;color:#64748b;min-width:55px;text-align:right;">
                                <%= done %>题 · <%= Math.min(pct, 100) %>%
                            </span>
                            <a href="aiexam?subjectId=<%= child.getId() %>" onclick="event.stopPropagation()" style="font-size:0.75rem;color:#6366f1;text-decoration:none;">刷题 →</a>
                            <% if (kps2 != null && !kps2.isEmpty()) { %>
                            <span class="kp-toggle" id="<%= kpId %>_arrow" style="font-size:0.65rem;color:#94a3b8;margin-left:4px;">▶</span>
                            <% } %>
                        </div>
                        <% if (kps2 != null && !kps2.isEmpty()) { %>
                        <div class="kp-tags" id="<%= kpId %>" style="display:none;padding:4px 0 8px 52px;flex-wrap:wrap;gap:4px;">
                            <% for (KnowledgePoint kp : kps2) { %>
                            <a href="select-topics?topic=<%= java.net.URLEncoder.encode(child.getName() + "：" + kp.getName(), "UTF-8") %>"
                               class="kp-tag" style="text-decoration:none;display:inline-block;padding:3px 10px;background:#f1f5f9;border-radius:14px;font-size:0.72rem;color:#475569;transition:all 0.15s;"
                               onmouseover="this.style.background='#e2e8f0'" onmouseout="this.style.background='#f1f5f9'"
                               onclick="event.stopPropagation()"><%= kp.getName() %></a>
                            <% } %>
                        </div>
                        <% } %>
                    <% } %>
                    </div>
                </div>
                <%      } else {
                            // 扁平科目
                            UserProgress prog = progMap.get(s.getName());
                            int done = prog != null ? prog.getTotalDone() : 0;
                            int correct = prog != null ? prog.getTotalCorrect() : 0;
                            int pct = done * 100 / barDenom;
                            String kpId = "kp_" + s.getId();
                            Map<Integer, List<KnowledgePoint>> kpMap = (Map<Integer, List<KnowledgePoint>>) request.getAttribute("kpMap");
                            List<KnowledgePoint> kps = kpMap != null ? kpMap.get(s.getId()) : null;
                %>
                <div class="subject-item" style="flex-wrap:wrap;cursor:pointer;" onclick="toggleKP('<%= kpId %>')">
                    <span class="sub-icon"><%= s.getIcon() %></span>
                    <span class="sub-name"><%= s.getName() %></span>
                    <div class="sub-bar">
                        <div class="sub-bar-fill" style="width:<%= Math.min(pct, 100) %>%"></div>
                    </div>
                    <span style="font-size:0.78rem;color:#64748b;min-width:60px;text-align:right;">
                        <%= done %>题 · <%= Math.min(pct, 100) %>%
                    </span>
                    <a href="aiexam?subjectId=<%= s.getId() %>" onclick="event.stopPropagation()" style="font-size:0.8rem;color:#6366f1;text-decoration:none;">刷题 →</a>
                    <% if (kps != null && !kps.isEmpty()) { %>
                    <span class="kp-toggle" id="<%= kpId %>_arrow" style="font-size:0.65rem;color:#94a3b8;margin-left:4px;">▶</span>
                    <% } %>
                </div>
                <% if (kps != null && !kps.isEmpty()) { %>
                <div class="kp-tags" id="<%= kpId %>" style="display:none;padding:4px 0 8px 36px;flex-wrap:wrap;gap:4px;">
                    <% for (KnowledgePoint kp : kps) { %>
                    <a href="select-topics?topic=<%= java.net.URLEncoder.encode(s.getName() + "：" + kp.getName(), "UTF-8") %>"
                       class="kp-tag" style="text-decoration:none;display:inline-block;padding:3px 10px;background:#f1f5f9;border-radius:14px;font-size:0.75rem;color:#475569;transition:all 0.15s;"
                       onmouseover="this.style.background='#e2e8f0'" onmouseout="this.style.background='#f1f5f9'"
                       onclick="event.stopPropagation()"><%= kp.getName() %></a>
                    <% } %>
                </div>
                <% } %>
                <%      }
                    }
                } else if (!progMap.isEmpty()) {
                    // 无科目但有进度数据（兼容旧数据）
                    int maxDone = 1;
                    for (UserProgress p : progMap.values()) { if (p.getTotalDone() > maxDone) maxDone = p.getTotalDone(); }
                    int barDenom2 = Math.max(maxDone, 50);
                    for (UserProgress p : progMap.values()) {
                        int pct = p.getTotalDone() * 100 / barDenom2;
                %>
                <div class="subject-item">
                    <span class="sub-icon">📝</span>
                    <span class="sub-name"><%= p.getCategory() %></span>
                    <div class="sub-bar">
                        <div class="sub-bar-fill" style="width:<%= Math.min(pct, 100) %>%"></div>
                    </div>
                    <span style="font-size:0.78rem;color:#64748b;min-width:60px;text-align:right;">
                        <%= p.getTotalDone() %>题 · <%= String.format("%.0f%%", p.getAccuracy() * 100) %>
                    </span>
                </div>
                <% }
                } else { %>
                <div class="empty-hint">还没有学习记录，<a href="aiexam">开始刷题</a></div>
            <% } %>
        </div>

        <!-- 薄弱分类 + 最近成绩 -->
        <div class="panel">
            <% if (weakCategories != null && !weakCategories.isEmpty()) { %>
            <h3>🎯 薄弱知识点</h3>
            <div style="margin-bottom:16px;">
                <% for (UserProgress wp : weakCategories) { %>
                <div style="display:flex;justify-content:space-between;align-items:center;padding:8px 12px;background:#fef2f2;border-radius:8px;margin-bottom:6px;">
                    <span style="font-weight:600;font-size:0.9rem;"><%= wp.getCategory() %></span>
                    <span style="font-size:0.85rem;color:#dc2626;">
                        正确率 <%= String.format("%.0f%%", wp.getAccuracy() * 100) %>
                        （<%= wp.getTotalCorrect() %>/<%= wp.getTotalDone() %>）
                    </span>
                    <a href="aiexam?topic=<%= java.net.URLEncoder.encode(wp.getCategory(), "UTF-8") %>"
                       style="font-size:0.8rem;color:#6366f1;text-decoration:none;">专练 →</a>
                </div>
                <% } %>
            </div>
            <hr style="border:none;border-top:1px solid #f1f5f9;margin:16px 0;">
            <% } %>

            <h3>📋 最近记录</h3>
            <% if (recentScores != null && !recentScores.isEmpty()) { %>
                <% for (Score s : recentScores) { %>
                <a href="score?action=detail&id=<%= s.getId() %>" style="text-decoration:none;color:inherit;">
                <div class="score-row" style="cursor:pointer;transition:background 0.15s;" onmouseover="this.style.background='#f8fafc'" onmouseout="this.style.background=''">
                    <span><%= s.getExamTime() != null ? s.getExamTime().substring(0, Math.min(16, s.getExamTime().length())) : "" %></span>
                    <span><%= s.getStudentName() != null ? s.getStudentName() : "模拟卷" %></span>
                    <span class="score-badge <%= s.getTotalScore() >= 80 ? "score-badge-good" : (s.getTotalScore() >= 60 ? "score-badge-ok" : "score-badge-bad") %>">
                        <%= s.getTotalScore() %> 分
                    </span>
                </div>
                </a>
                <% } %>
            <% } else { %>
                <div class="empty-hint">还没有考试记录，<a href="aiexam">开始刷题</a></div>
            <% } %>
        </div>
    </div>

    <!-- 打卡概览 -->
    <% if (checkinCount > 0) { %>
    <div class="panel" style="margin-bottom:24px;display:flex;align-items:center;justify-content:space-between;">
        <div>
            <span style="font-size:1.5rem;">🔥</span>
            <strong style="font-size:1.1rem;">已累计打卡 <%= checkinCount %> 天</strong>
            <span style="color:#94a3b8;margin-left:8px;">连续 <%= streak %> 天</span>
        </div>
        <a href="dashboard?action=checkin" style="color:#6366f1;text-decoration:none;font-weight:600;">每日一题 →</a>
    </div>
    <% } %>

    <div class="footer">
        <p>考研智能刷题平台 v3.0 | <a href="ai-stats" style="color:#6366f1;">📊 AI调用统计</a> | JSP + Servlet + MySQL + AI</p>
    </div>
</div>

<script>
function toggleGroup(groupId) {
    var body = document.getElementById(groupId);
    var arrow = document.getElementById(groupId + '_arrow');
    if (!body || !arrow) return;
    if (body.style.display === 'none') {
        body.style.display = 'block';
        arrow.textContent = '▼';
    } else {
        body.style.display = 'none';
        arrow.textContent = '▶';
    }
}
function toggleKP(kpId) {
    var body = document.getElementById(kpId);
    var arrow = document.getElementById(kpId + '_arrow');
    if (!body || !arrow) return;
    if (body.style.display === 'none' || body.style.display === '') {
        body.style.display = 'flex';
        arrow.textContent = '▼';
    } else {
        body.style.display = 'none';
        arrow.textContent = '▶';
    }
}
function openSettings() { document.getElementById('settingsOverlay').style.display = 'flex'; }
function closeSettings() { document.getElementById('settingsOverlay').style.display = 'none'; }
function setPref(key, val) { localStorage.setItem(key, val); applyPrefs(); }
function applyPrefs() {
    var theme = localStorage.getItem('theme') || 'light';
    var font = localStorage.getItem('font') || 'm';
    document.documentElement.className = 'theme-' + theme + ' font-' + font;
}
applyPrefs();
</script>
</body>
</html>
