<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*, com.exam.util.CsrfUtil, java.util.*" %>
<%
    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) {
        response.sendRedirect(request.getContextPath() + "/user?action=login");
        return;
    }
    LearningGoal activeGoal = (LearningGoal) request.getAttribute("activeGoal");
    StudyPlan plan = (StudyPlan) request.getAttribute("plan");
    List<Subject> subjects = (List<Subject>) request.getAttribute("subjects");
    List<Map<String, String>> phases = (List<Map<String, String>>) request.getAttribute("phases");
    List<DailyTask> todayTasks = (List<DailyTask>) request.getAttribute("todayTasks");

    if (subjects == null) subjects = new ArrayList<>();
    if (phases == null) phases = new ArrayList<>();
    if (todayTasks == null) todayTasks = new ArrayList<>();

    Map<Integer, String> iconById = new HashMap<>();
    Map<Integer, DailyTask> taskBySubjectId = new HashMap<>();
    for (Subject s : subjects) iconById.put(s.getId(), s.getIcon());
    for (DailyTask t : todayTasks) {
        if (t.getSubjectId() > 0) taskBySubjectId.put(t.getSubjectId(), t);
    }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>学习计划 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
    <style>
        .plan-header {
            background: linear-gradient(135deg, #6366f1, #8b5cf6);
            border-radius: 14px;
            padding: 18px 22px;
            color: #fff;
            margin-bottom: 14px;
        }
        .plan-header h1 { font-size: 1.25rem; font-weight: 700; margin-bottom: 4px; }
        .plan-header .sub { font-size: 0.85rem; opacity: 0.9; }

        .panel {
            background: #fff;
            border-radius: 12px;
            padding: 16px 20px;
            box-shadow: 0 1px 3px rgba(0,0,0,0.06);
            margin-bottom: 14px;
        }
        .panel h3 { font-size: 1rem; font-weight: 700; margin-bottom: 12px; color: #1e293b; }

        .subject-item { display: flex; align-items: center; gap: 12px; margin-bottom: 12px; }
        .subject-item .sub-icon { font-size: 1.4rem; width: 36px; text-align: center; }
        .subject-item .sub-name { flex: 1; font-size: 0.9rem; font-weight: 600; }
        .sub-bar { width: 160px; height: 8px; background: #e2e8f0; border-radius: 4px; overflow: hidden; }
        .sub-bar-fill { height: 100%; border-radius: 4px; background: linear-gradient(90deg, #6366f1, #8b5cf6); }

        .subj-card { display: flex; align-items: stretch; gap: 14px; border: 1px solid #e2e8f0; border-left: 4px solid #6366f1; border-radius: 10px; padding: 10px 14px; margin-bottom: 10px; background: #fff; box-shadow: 0 1px 3px rgba(0,0,0,0.05); transition: transform 0.18s ease, box-shadow 0.18s ease; }
        .subj-card:hover { transform: translateY(-2px); box-shadow: 0 6px 16px rgba(99,102,241,0.12); }
        .subj-card.c2 { border-left-color: #22c55e; }
        .subj-card.c3 { border-left-color: #f59e0b; }
        .subj-name-cell { display: flex; flex-direction: column; align-items: flex-start; justify-content: center; min-width: 110px; }
        .subj-icon { font-size: 1.3rem; line-height: 1; }
        .subj-name { font-size: 1.05rem; font-weight: 700; color: #1e293b; margin-top: 4px; }
        .subj-metrics { flex: 1; display: flex; flex-direction: row; align-items: center; gap: 20px; }
        .subj-metric { display: flex; align-items: center; gap: 8px; }
        .subj-metric-task { margin-left: auto; }
        .metric-label { font-size: 0.78rem; color: #64748b; width: 56px; white-space: nowrap; }
        .bar { width: 120px; height: 8px; background: #e2e8f0; border-radius: 4px; overflow: hidden; }
        .bar-fill { height: 100%; border-radius: 4px; }
        .bar-fill-progress { background: linear-gradient(90deg, #f59e0b, #f97316); }
        .bar-fill-done { background: linear-gradient(90deg, #22c55e, #84cc16); }
        .task-pct { font-size: 0.9rem; font-weight: 700; color: #22c55e; white-space: nowrap; }
        .task-count { font-size: 0.78rem; color: #64748b; white-space: nowrap; }

        /* 阶段规划：时间轴卡片 + 环形图（与仪表盘可视化统一） */
        .phase-timeline { display: flex; gap: 14px; align-items: stretch; }
        .phase-item {
            flex: 1; position: relative; overflow: hidden;
            background: #fff; border: 1px solid #eef2f7;
            border-radius: 14px; padding: 18px 14px 14px;
            box-shadow: 0 1px 2px rgba(15,23,42,0.04);
            text-align: center;
        }
        .phase-item::before {
            content: ''; position: absolute; top: 0; left: 0; right: 0; height: 4px;
        }
        .phase-item.phase-done::before     { background: linear-gradient(90deg, #4ade80, #22c55e); }
        .phase-item.phase-current::before  { background: linear-gradient(90deg, #fbbf24, #f59e0b); }
        .phase-item.phase-upcoming::before { background: #e2e8f0; }
        .phase-item.phase-unknown::before  { background: #e2e8f0; }
        .phase-item .p-name { font-weight: 700; color: #1e293b; font-size: 0.95rem; }
        .phase-item .p-date { font-size: 0.7rem; color: #94a3b8; margin-top: 4px; }
        .phase-item .p-remain { font-size: 0.72rem; color: #d97706; font-weight: 600; margin-top: 2px; }
        .phase-donut {
            --p: 0%;
            width: 54px; height: 54px; border-radius: 50%;
            background: conic-gradient(#cbd5e1 var(--p), #eef2f7 0);
            display: flex; align-items: center; justify-content: center;
            position: relative; margin: 10px auto 8px;
        }
        .phase-donut::before {
            content: ''; position: absolute;
            width: 40px; height: 40px; border-radius: 50%; background: #fff;
        }
        .phase-donut span { position: relative; z-index: 1; font-size: 0.7rem; font-weight: 800; color: #94a3b8; }
        .phase-item.phase-done .phase-donut { background: conic-gradient(#22c55e var(--p), #eef2f7 0); }
        .phase-item.phase-done .phase-donut span { color: #16a34a; }
        .phase-item.phase-current .phase-donut { background: conic-gradient(#f59e0b var(--p), #eef2f7 0); }
        .phase-item.phase-current .phase-donut span { color: #d97706; }
        .phase-item.phase-upcoming .phase-donut { background: conic-gradient(#cbd5e1 var(--p), #eef2f7 0); }
        .phase-item.phase-upcoming .phase-donut span { color: #94a3b8; }
        .phase-badge { display: inline-block; margin-left: 6px; padding: 1px 8px; border-radius: 999px; font-size: 0.68rem; font-weight: 600; background: #fef3c7; color: #92400e; vertical-align: middle; }
        .phase-badge-done { background: #dcfce7; color: #16a34a; }

        .btn-sm { display: inline-block; padding: 8px 16px; border-radius: 8px; font-size: 0.9rem; font-weight: 600; cursor: pointer; border: none; text-decoration: none; }
        .btn-sm-primary { background: #6366f1; color: #fff; }
        .btn-sm-primary:hover { background: #4f46e5; }
        .btn-sm-ghost { background: #f1f5f9; color: #475569; }
        .empty-hint { text-align: center; color: #94a3b8; padding: 24px; font-size: 0.9rem; }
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
            <a href="dashboard" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">📊 仪表盘</a>
            <a href="goals" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">🎯 我的目标</a>
            <a href="calendar" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">🗓️ 考研日历</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
        </div>
    </div>

    <div class="plan-header" style="display:flex;justify-content:space-between;align-items:flex-start;gap:16px;">
        <div>
            <h1>📋 <%= plan != null && plan.getTitle() != null && !plan.getTitle().isEmpty() ? plan.getTitle() : "学习计划" %></h1>
            <div class="sub">
                <% if (activeGoal != null) { %>
                    <%= activeGoal.getName() %>
                    <% if (plan != null && plan.getDailyMinutes() > 0) { %> · 每日约 <%= plan.getDailyMinutes() %> 分钟<% } %>
                <% } %>
            </div>
        </div>
        <form action="study-plan" method="post" style="margin:0;flex-shrink:0;">
            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
            <input type="hidden" name="action" value="regenerate">
            <button type="submit" style="background:rgba(255,255,255,0.2);color:#fff;border:none;padding:8px 14px;border-radius:8px;font-weight:600;font-size:0.85rem;cursor:pointer;">🔄 重新生成</button>
        </form>
    </div>

    <!-- 阶段规划（时间轴 + 环形图可视化） -->
    <div class="panel">
        <h3>🗓️ 阶段规划</h3>
        <% if (!phases.isEmpty()) { %>
            <% java.time.LocalDate today = java.time.LocalDate.now(); %>
            <div class="phase-timeline">
                <% for (Map<String, String> p : phases) {
                    java.time.LocalDate ps = null, pe = null;
                    try { ps = java.time.LocalDate.parse(p.get("start")); } catch (Exception e) { }
                    try { pe = java.time.LocalDate.parse(p.get("end")); } catch (Exception e) { }
                    String status = "unknown";
                    int pct = 0;
                    long remaining = -1;
                    if (pe != null && pe.isBefore(today)) {
                        status = "done"; pct = 100;
                    } else if (ps != null && ps.isAfter(today)) {
                        status = "upcoming"; pct = 0;
                    } else if (ps != null && pe != null) {
                        status = "current";
                        long total = java.time.temporal.ChronoUnit.DAYS.between(ps, pe) + 1;
                        long elapsed = java.time.temporal.ChronoUnit.DAYS.between(ps, today) + 1;
                        pct = (int) Math.max(0, Math.min(100, elapsed * 100 / Math.max(1, total)));
                        remaining = java.time.temporal.ChronoUnit.DAYS.between(today, pe);
                    }
                %>
                    <div class="phase-item phase-<%= status %>">
                        <div class="p-name">
                            <%= p.get("name") %>
                            <% if ("current".equals(status)) { %><span class="phase-badge">进行中</span><% } %>
                            <% if ("done".equals(status)) { %><span class="phase-badge phase-badge-done">已完成</span><% } %>
                        </div>
                        <div class="phase-donut" style="--p:<%= pct %>%"><span><%= pct %>%</span></div>
                        <div class="p-date"><%= p.get("start") %> ~ <%= p.get("end") %></div>
                        <% if (remaining >= 0) { %><div class="p-remain">还剩 <%= remaining %> 天</div><% } %>
                    </div>
                <% } %>
            </div>
        <% } else { %>
            <div class="empty-hint">还没有阶段规划。</div>
        <% } %>
    </div>

    <!-- 各科进度 + 今日任务（一行一个科目：进度可填，题数按进度自动分配） -->
    <div class="panel">
        <h3>📊 各科进度 & 今日任务
            <span style="float:right;font-size:0.8rem;color:#94a3b8;font-weight:400;">
                填进度后点「保存」，今日题量按进度自动调整
            </span>
        </h3>
        <% if (activeGoal != null && !subjects.isEmpty()) { %>
            <form action="study-plan" method="post" style="margin:0;">
                <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                <input type="hidden" name="action" value="saveProgress">
                <% int si = 0; for (Subject s : subjects) {
                    si++;
                    String accent = (si % 3 == 1) ? "" : (si % 3 == 2) ? " c2" : " c3";
                    String icon = s.getIcon(); if (icon == null) icon = "📝";
                    DailyTask task = taskBySubjectId.get(s.getId());
                %>
                <div class="subj-card<%= accent %>">
                    <div class="subj-name-cell">
                        <span class="subj-icon"><%= icon %></span>
                        <span class="subj-name"><%= s.getName() %></span>
                    </div>
                    <div class="subj-metrics">
                        <div class="subj-metric">
                            <span class="metric-label">进度</span>
                            <input type="number" name="progress_<%= s.getId() %>" min="0" max="100"
                                   value="<%= s.getProgress() %>"
                                   style="width:56px;padding:4px 6px;border:1px solid #e2e8f0;border-radius:6px;font-size:0.85rem;"> %
                        </div>
                        <div class="subj-metric subj-metric-task">
                            <span class="metric-label">今日刷题</span>
                            <% if (task != null) { %>
                                <div class="bar">
                                    <div class="bar-fill bar-fill-done" style="width:<%= task.getPercent() %>%"></div>
                                </div>
                                <span class="task-pct"><%= task.getPercent() %>%</span>
                                <span class="task-count"><%= task.getDoneCount() %>/<%= task.getTargetCount() %> 题</span>
                                <a href="aiexam?subjectId=<%= s.getId() %>" class="btn-sm btn-sm-primary" style="padding:5px 12px;font-size:0.8rem;">刷题 →</a>
                            <% } else { %>
                                <span style="color:#94a3b8;font-size:0.85rem;">—</span>
                            <% } %>
                        </div>
                    </div>
                </div>
                <% } %>
                <div style="margin-top:16px;text-align:center;">
                    <button type="submit" class="btn-sm btn-sm-primary"
                            style="width:100%;max-width:360px;padding:12px 0;font-size:1.05rem;border-radius:10px;">💾 保存进度</button>
                </div>
            </form>
        <% } else { %>
            <div class="empty-hint">还没有科目，请先在「我的目标」中创建。</div>
        <% } %>
    </div>

    <div class="footer">
        <p>考研智能刷题平台 v3.0 | JSP + Servlet + MySQL + AI</p>
    </div>
</div>
</body>
</html>
