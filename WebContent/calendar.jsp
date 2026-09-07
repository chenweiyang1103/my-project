<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*, com.exam.util.CsrfUtil, java.util.*" %>
<%@ page import="com.exam.service.KaoyanCalendarService" %>
<%
    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) {
        response.sendRedirect(request.getContextPath() + "/user?action=login");
        return;
    }
    LearningGoal activeGoal = (LearningGoal) request.getAttribute("activeGoal");
    List<KaoyanCalendarService.Node> nodes = (List<KaoyanCalendarService.Node>) request.getAttribute("nodes");
    List<String> phases = (List<String>) request.getAttribute("phases");
    String examDate = (String) request.getAttribute("examDate");
    String examDayOfWeek = (String) request.getAttribute("examDayOfWeek");
    Integer examYear = (Integer) request.getAttribute("examYear");
    if (nodes == null) nodes = new ArrayList<>();
    if (phases == null) phases = new ArrayList<>();

    // 按阶段分组（保持阶段顺序；自定义节点归入「自定义」）
    Map<String, List<KaoyanCalendarService.Node>> byPhase = new LinkedHashMap<>();
    for (String p : phases) byPhase.put(p, new ArrayList<KaoyanCalendarService.Node>());
    List<KaoyanCalendarService.Node> customList = new ArrayList<>();
    for (KaoyanCalendarService.Node n : nodes) {
        if (n.custom) { customList.add(n); continue; }
        List<KaoyanCalendarService.Node> l = byPhase.get(n.phaseName);
        if (l == null) l = byPhase.get(phases.get(0));
        l.add(n);
    }

    // 汇总统计
    int totalOfficial = 0, doneCount = 0;
    for (KaoyanCalendarService.Node n : nodes) {
        if (n.custom) continue;
        totalOfficial++;
        if (n.checked || n.expired) doneCount++;
    }
    int pct = totalOfficial == 0 ? 0 : (int) Math.round(doneCount * 100.0 / totalOfficial);

    // 当前所处阶段：第一个未过期的官方节点所在阶段（已过期的阶段不再作为默认）
    String currentPhase = phases.isEmpty() ? "" : phases.get(0);
    for (KaoyanCalendarService.Node n : nodes) {
        if (!n.custom && !n.expired && n.daysRemaining >= 0) { currentPhase = n.phaseName; break; }
    }
    // 接下来 30 天内待办
    List<KaoyanCalendarService.Node> upcoming = new ArrayList<>();
    for (KaoyanCalendarService.Node n : nodes) {
        if (!n.checked && n.daysRemaining >= 0 && n.daysRemaining <= 30) upcoming.add(n);
    }
    upcoming.sort(Comparator.comparing(n -> n.daysRemaining));
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>考研日历 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
    <style>
        /* —— 考研日历（粉笔考研式时间轴）—— */
        .cal-hero {
            background: linear-gradient(135deg, #4f46e5, #7c3aed);
            border-radius: 16px; padding: 20px 24px; color: #fff;
            display: flex; align-items: center; gap: 20px; flex-wrap: wrap;
            margin-bottom: 16px; position: relative; overflow: hidden;
        }
        .cal-hero::after {
            content: ''; position: absolute; right: -40px; top: -40px;
            width: 160px; height: 160px; border-radius: 50%;
            background: rgba(255,255,255,0.08);
        }
        .cal-count { text-align: center; min-width: 150px; }
        .cal-count .big { font-size: 3rem; font-weight: 800; line-height: 1; }
        .cal-count .lbl { font-size: 0.8rem; opacity: 0.85; margin-top: 6px; }
        .cal-hero-main { flex: 1; min-width: 220px; }
        .cal-hero-main h1 { font-size: 1.35rem; font-weight: 800; margin: 0 0 6px; }
        .cal-hero-main .sub { font-size: 0.88rem; opacity: 0.9; }
        .cal-hero-main .meta { margin-top: 8px; font-size: 0.82rem; opacity: 0.85; display: flex; gap: 12px; flex-wrap: wrap; }
        .cal-hero-progress { margin-top: 14px; }
        .cal-hero-progress .bar { height: 8px; background: rgba(255,255,255,0.25); border-radius: 4px; overflow: hidden; }
        .cal-hero-progress .bar-fill { height: 100%; background: #fbbf24; border-radius: 4px; transition: width .4s; }
        .cal-hero-progress .cap { font-size: 0.76rem; opacity: 0.9; margin-top: 5px; }

        /* 备考年份切换（27 / 28 考研） */
        .cal-year-switch { display: flex; align-items: center; gap: 8px; margin-top: 10px; }
        .cal-year-switch .lbl { font-size: 0.78rem; opacity: 0.85; }
        .cal-year-btn {
            display: inline-block; padding: 5px 16px; border-radius: 999px; font-size: 0.82rem; font-weight: 700;
            background: rgba(255,255,255,0.18); color: #fff; text-decoration: none; cursor: pointer; border: none;
        }
        .cal-year-btn:hover { background: rgba(255,255,255,0.3); }
        .cal-year-btn.active { background: #fff; color: #4f46e5; }

        /* 阶段导航 chips */
        .cal-phases { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 16px; }
        .cal-phase-chip {
            padding: 6px 14px; border-radius: 999px; font-size: 0.82rem; font-weight: 600;
            background: #eef2f7; color: #475569; text-decoration: none; transition: all .18s;
        }
        .cal-phase-chip:hover { background: #e0e7ff; color: #4f46e5; }
        .cal-phase-chip.active { background: #4f46e5; color: #fff; }

        .cal-layout { display: flex; gap: 16px; align-items: flex-start; }
        .cal-timeline { flex: 1; min-width: 0; }
        .cal-side { width: 320px; flex-shrink: 0; }

        .cal-panel { background: #fff; border-radius: 12px; padding: 16px 18px;
            box-shadow: 0 1px 3px rgba(0,0,0,0.06); margin-bottom: 14px; }
        .cal-panel h3 { font-size: 1rem; font-weight: 700; margin: 0 0 12px; color: #1e293b; }

        .cal-phase-sec { display: none; margin-bottom: 18px; }
        .cal-phase-sec.show { display: block; }
        .cal-phase-head { display: flex; align-items: center; gap: 10px; margin: 4px 0 12px; }
        .cal-phase-head .name { font-size: 0.98rem; font-weight: 800; color: #1e293b; }
        .cal-phase-head .count { font-size: 0.72rem; color: #94a3b8; }

        .cal-node { display: flex; gap: 14px; position: relative; }
        .cal-node .rail { width: 96px; flex-shrink: 0; text-align: right; }
        .cal-node .rail .d { font-size: 0.76rem; color: #64748b; font-weight: 600; line-height: 1.3; }
        .cal-node .rail .m { font-size: 0.7rem; color: #94a3b8; }
        .cal-node .stem { position: relative; width: 22px; flex-shrink: 0; display: flex; justify-content: center; }
        .cal-node .stem .dot {
            width: 12px; height: 12px; border-radius: 50%; background: #cbd5e1;
            margin-top: 4px; z-index: 1; border: 2px solid #fff; box-shadow: 0 0 0 2px #e2e8f0;
        }
        .cal-node .stem::before { content: ''; position: absolute; top: 20px; bottom: -20px; width: 2px; background: #e2e8f0; }
        .cal-node:last-child .stem::before { display: none; }
        .cal-node .card {
            flex: 1; min-width: 0; background: #fff; border: 1px solid #eef2f7; border-radius: 12px;
            padding: 12px 14px; margin-bottom: 12px; box-shadow: 0 1px 2px rgba(15,23,42,0.04);
            transition: transform .15s, box-shadow .15s;
        }
        .cal-node .card:hover { transform: translateY(-2px); box-shadow: 0 8px 20px rgba(79,70,229,0.1); }
        .cal-node .card.is-key { border-left: 4px solid #f59e0b; }
        .cal-node .card.is-exam { border-left: 4px solid #ef4444; background: #fff7f7; }
        .cal-node .card.is-custom { border-left: 4px solid #22c55e; border-style: dashed; }
        .cal-node .card.is-done { opacity: 0.82; }
        .cal-node .card.is-done .c-title { text-decoration: line-through; color: #94a3b8; }

        .cal-node .c-top { display: flex; align-items: flex-start; gap: 8px; }
        .cal-node .c-icon { font-size: 1.2rem; line-height: 1.2; }
        .cal-node .c-title { font-weight: 700; color: #1e293b; font-size: 0.95rem; flex: 1; }
        .cal-node .c-badge { flex-shrink: 0; font-size: 0.68rem; font-weight: 700; padding: 2px 8px; border-radius: 999px; white-space: nowrap; }
        .cal-node .b-done { background: #dcfce7; color: #16a34a; }
        .cal-node .b-current { background: #fef3c7; color: #b45309; }
        .cal-node .b-upcoming { background: #e0e7ff; color: #4f46e5; }
        .cal-node .b-later { background: #f1f5f9; color: #64748b; }

        .cal-node .c-tip { font-size: 0.82rem; color: #64748b; margin: 6px 0; line-height: 1.5; }
        .cal-node .c-foot { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 8px; }
        .cal-node .c-todo { flex: 1; min-width: 180px; display: flex; align-items: center; gap: 8px; font-size: 0.82rem; color: #475569; }
        .cal-node .c-note { font-size: 0.78rem; color: #b45309; background: #fffbeb; border-radius: 6px; padding: 5px 8px; margin-top: 8px; }
        .cal-node .c-note-empty { font-size: 0.72rem; color: #cbd5e1; }

        .cal-btn { display: inline-flex; align-items: center; gap: 4px; padding: 6px 12px; border-radius: 8px;
            font-size: 0.8rem; font-weight: 600; cursor: pointer; border: none; text-decoration: none; }
        .cal-btn-primary { background: #6366f1; color: #fff; }
        .cal-btn-primary:hover { background: #4f46e5; }
        .cal-btn-ghost { background: #f1f5f9; color: #475569; }
        .cal-btn-danger { background: #fee2e2; color: #dc2626; }

        .cal-note-input { width: 100%; margin-top: 8px; padding: 8px 10px; border: 1px solid #e2e8f0; border-radius: 8px; font-size: 0.82rem; box-sizing: border-box; }
        .cal-note-input:focus { outline: none; border-color: #a5b4fc; }

        .cal-upitem { display: flex; gap: 10px; align-items: center; padding: 8px 0; border-bottom: 1px solid #f1f5f9; }
        .cal-upitem:last-child { border-bottom: none; }
        .cal-upitem .n-days { font-size: 0.72rem; color: #dc2626; font-weight: 700; white-space: nowrap; min-width: 52px; }
        .cal-upitem .n-title { flex: 1; font-size: 0.86rem; color: #1e293b; }
        .cal-upitem .n-date { font-size: 0.74rem; color: #94a3b8; }

        .cal-form-row { margin-bottom: 10px; }
        .cal-form-row input { width: 100%; padding: 9px 11px; border: 1px solid #e2e8f0; border-radius: 8px; font-size: 0.88rem; box-sizing: border-box; }
        .cal-form-row input:focus { outline: none; border-color: #a5b4fc; }

        .cal-empty { text-align: center; color: #94a3b8; padding: 20px; font-size: 0.88rem; }

        @media (max-width: 900px) {
            .cal-layout { flex-direction: column; }
            .cal-side { width: 100%; }
            .cal-node .rail { width: 72px; }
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
            <a href="dashboard" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">📊 仪表盘</a>
            <a href="study-plan" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">📋 学习计划</a>
            <a href="calendar" class="btn-auth btn-login" style="background:#e0e7ff;color:#4f46e5;">🗓️ 考研日历</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
        </div>
    </div>

    <!-- 倒计时头部 -->
    <div class="cal-hero">
        <div class="cal-count">
            <div class="big" id="countdownDays">--</div>
            <div class="lbl">距考研初试还有</div>
        </div>
        <div class="cal-hero-main">
            <h1>🗓️ 考研日历</h1>
            <div class="sub">
                <% if (activeGoal != null) { %><%= activeGoal.getName() %> · <%= activeGoal.getTargetDate() != null ? "目标 " + activeGoal.getTargetDate() : "尚未设置考试日期" %><% } else { %>尚未创建学习目标<% } %>
            </div>
            <div class="meta">
                <span>📅 <%= examDate %>（<%= examDayOfWeek %>）</span>
                <span>🚩 当前阶段：<%= currentPhase %></span>
            </div>
            <div class="cal-year-switch">
                <span class="lbl">备考年份：</span>
                <% for (int yr = 27; yr <= 28; yr++) { %>
                    <form action="calendar" method="post" style="margin:0;">
                        <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                        <input type="hidden" name="action" value="setYear">
                        <input type="hidden" name="examYear" value="<%= yr %>">
                        <button type="submit" class="cal-year-btn<%= yr == examYear ? " active" : "" %>"><%= yr %> 考研</button>
                    </form>
                <% } %>
            </div>
            <div class="cal-hero-progress">
                <div class="bar"><div class="bar-fill" style="width:<%= pct %>%"></div></div>
                <div class="cap">已完成 / 已过关键节点 <%= doneCount %>/<%= totalOfficial %>（<%= pct %>%）</div>
            </div>
        </div>
    </div>

    <!-- 阶段导航（Tab 分页：默认只显示当前阶段） -->
    <div class="cal-phases">
        <% int chipPi = 0; for (String p : phases) {
            List<KaoyanCalendarService.Node> chipList = byPhase.get(p);
            if (chipList == null || chipList.isEmpty()) { chipPi++; continue; }
        %>
            <button type="button" class="cal-phase-chip<%= p.equals(currentPhase) ? " active" : "" %>" data-target="phase-<%= chipPi %>"><%= p %></button>
        <% chipPi++; } %>
        <% if (!customList.isEmpty()) { %>
            <button type="button" class="cal-phase-chip" data-target="phase-custom">⭐ 自定义</button>
        <% } %>
    </div>

    <div class="cal-layout">
        <!-- 时间轴 -->
        <div class="cal-timeline">
            <% int pi = 0; for (String p : phases) {
                List<KaoyanCalendarService.Node> list = byPhase.get(p);
                if (list == null || list.isEmpty()) { pi++; continue; }
                int doneInPhase = 0; for (KaoyanCalendarService.Node n : list) if (n.checked || n.expired) doneInPhase++;
            %>
            <div class="cal-phase-sec<%= p.equals(currentPhase) ? " show" : "" %>" id="phase-<%= pi %>" data-phase="phase-<%= pi %>">
                <div class="cal-phase-head">
                    <span class="name"><%= p %></span>
                    <span class="count">完成 <%= doneInPhase %>/<%= list.size() %></span>
                </div>
                <% for (KaoyanCalendarService.Node n : list) { %>
                <div class="cal-node">
                    <div class="rail">
                        <div class="d"><%= n.dateLabel.isEmpty() ? n.monthShow : n.dateLabel %></div>
                        <div class="m"><%= n.dateLabel.isEmpty() ? "" : n.monthShow %></div>
                    </div>
                    <div class="stem">
                        <div class="dot" style="<%= n.checked ? "background:#22c55e;" : ("current".equals(n.status) ? "background:#f59e0b;" : "done".equals(n.status) ? "background:#94a3b8;" : "") %>"></div>
                    </div>
                    <div class="card <%= (n.checked || n.expired) ? "is-done" : "" %> <%= n.key && "exam".equals(n.category) ? "is-exam" : (n.key ? "is-key" : "") %> <%= n.custom ? "is-custom" : "" %>">
                        <div class="c-top">
                            <span class="c-icon"><%= n.icon %></span>
                            <span class="c-title"><%= n.title %></span>
                            <% String badge = "b-later", badgeTxt = "待办";
                               if (n.checked) { badge = "b-done"; badgeTxt = "已完成"; }
                               else if (n.expired) { badge = "b-later"; badgeTxt = "已过期"; }
                               else if ("current".equals(n.status)) { badge = "b-current"; badgeTxt = "今天"; }
                               else if ("upcoming".equals(n.status)) { badge = "b-upcoming"; badgeTxt = "临近"; }
                            %>
                            <span class="c-badge <%= badge %>"><%= badgeTxt %></span>
                        </div>
                        <div class="c-tip"><%= n.tip %></div>
                        <% if (!n.custom && n.daysRemaining >= 0 && n.daysRemaining <= 365) { %>
                            <div class="c-tip" style="color:#d97706;font-weight:600;"><%= n.daysRemaining == 0 ? "就是今天，别忘了处理" : "还剩 " + n.daysRemaining + " 天" %></div>
                        <% } %>

                        <% if (!n.note.isEmpty()) { %>
                            <div class="c-note">📝 <%= n.note %></div>
                        <% } %>

                        <div class="c-foot">
                            <% if (!n.custom && !n.todo.isEmpty()) { %>
                                <% if (n.expired) { %>
                                    <span class="c-todo" style="color:#94a3b8;"><s><%= n.todo %></s>（已过）</span>
                                <% } else { %>
                                <form action="calendar" method="post" style="margin:0;flex:1;min-width:180px;display:flex;align-items:center;gap:8px;">
                                    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                                    <input type="hidden" name="action" value="toggle">
                                    <input type="hidden" name="eventKey" value="<%= n.eventKey %>">
                                    <input type="hidden" name="title" value="<%= n.title %>">
                                    <input type="hidden" name="checked" value="<%= n.checked ? "0" : "1" %>">
                                    <label class="c-todo" style="cursor:pointer;">
                                        <input type="checkbox" <%= n.checked ? "checked" : "" %> onchange="this.form.submit()" style="cursor:pointer;">
                                        <span><%= n.todo %></span>
                                    </label>
                                </form>
                                <% } %>
                            <% } else if (n.custom) { %>
                                <span class="c-todo" style="color:#94a3b8;">自定义日程</span>
                            <% } %>
                            <% if (n.custom) { %>
                                <form action="calendar" method="post" style="margin:0;">
                                    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                                    <input type="hidden" name="action" value="deleteCustom">
                                    <input type="hidden" name="id" value="<%= n.customId %>">
                                    <button type="submit" class="cal-btn cal-btn-danger" onclick="return confirm('删除该日程？');">删除</button>
                                </form>
                            <% } %>
                        </div>

                        <!-- 备注折叠输入 -->
                        <details style="margin-top:6px;">
                            <summary style="cursor:pointer;font-size:0.76rem;color:#94a3b8;">备注</summary>
                            <form action="calendar" method="post" style="margin:0;">
                                <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                                <input type="hidden" name="action" value="note">
                                <input type="hidden" name="eventKey" value="<%= n.eventKey %>">
                                <input class="cal-note-input" type="text" name="note" maxlength="200" placeholder="写点备注，如院校/专业/注意事项…" value="<%= n.note != null ? n.note : "" %>">
                                <button type="submit" class="cal-btn cal-btn-ghost" style="margin-top:6px;">保存备注</button>
                            </form>
                        </details>
                    </div>
                </div>
                <% } %>
            </div>
            <% pi++; } %>

            <% if (!customList.isEmpty()) { %>
            <div class="cal-phase-sec" id="phase-custom" data-phase="phase-custom">
                <div class="cal-phase-head"><span class="name">⭐ 自定义日程</span></div>
                <% for (KaoyanCalendarService.Node n : customList) { %>
                <div class="cal-node">
                    <div class="rail"><div class="d"><%= n.monthShow %></div><div class="m"><%= n.dateLabel %></div></div>
                    <div class="stem"><div class="dot" style="background:#22c55e;"></div></div>
                    <div class="card is-custom<%= n.expired ? " is-done" : "" %>">
                        <div class="c-top">
                            <span class="c-icon">⭐</span>
                            <span class="c-title"><%= n.title %></span>
                            <% if (n.expired) { %>
                                <span class="c-badge b-later">已过期</span>
                            <% } else if (n.daysRemaining >= 0) { %>
                                <span class="c-badge b-upcoming"><%= n.daysRemaining == 0 ? "今天" : n.daysRemaining + "天后" %></span>
                            <% } %>
                        </div>
                        <% if (!n.note.isEmpty()) { %><div class="c-note">📝 <%= n.note %></div><% } %>
                        <div class="c-foot">
                            <form action="calendar" method="post" style="margin:0;">
                                <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                                <input type="hidden" name="action" value="deleteCustom">
                                <input type="hidden" name="id" value="<%= n.customId %>">
                                <button type="submit" class="cal-btn cal-btn-danger" onclick="return confirm('删除该日程？');">删除</button>
                            </form>
                        </div>
                    </div>
                </div>
                <% } %>
            </div>
            <% } %>
        </div>

        <!-- 侧栏 -->
        <div class="cal-side">
            <div class="cal-panel">
                <h3>⏰ 接下来 30 天</h3>
                <% if (upcoming.isEmpty()) { %>
                    <div class="cal-empty">近期没有临近的节点，继续按计划推进～</div>
                <% } else { %>
                    <% for (KaoyanCalendarService.Node n : upcoming) { %>
                    <div class="cal-upitem">
                        <span class="n-days"><%= n.daysRemaining == 0 ? "今天" : "剩 " + n.daysRemaining + " 天" %></span>
                        <span class="n-title"><%= n.icon %> <%= n.title %></span>
                        <span class="n-date"><%= n.dateLabel.isEmpty() ? n.monthShow : n.dateLabel %></span>
                    </div>
                    <% } %>
                <% } %>
            </div>

            <div class="cal-panel">
                <h3>➕ 添加自定义日程</h3>
                <form action="calendar" method="post" style="margin:0;">
                    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                    <input type="hidden" name="action" value="addCustom">
                    <div class="cal-form-row">
                        <input type="text" name="title" maxlength="100" placeholder="日程名称，如：目标院校复试线公布" required>
                    </div>
                    <div class="cal-form-row">
                        <input type="date" name="eventDate">
                    </div>
                    <button type="submit" class="cal-btn cal-btn-primary" style="width:100%;justify-content:center;">添加日程</button>
                </form>
                <p style="font-size:0.72rem;color:#94a3b8;margin:8px 0 0;line-height:1.5;">把目标院校的复试线公布、拟录取名单、报名确认等私人节点加进来，日历会按时间自动排序。</p>
            </div>

            <div class="cal-panel">
                <h3>ℹ️ 说明</h3>
                <p style="font-size:0.78rem;color:#64748b;line-height:1.7;margin:0;">
                    官方节点按 <%= examYear %> 考研推导，具体日期以<a href="https://yz.chsi.com.cn" target="_blank" style="color:#4f46e5;">研招网</a>及目标院校研究生院通知为准。把节点勾掉，顶部进度会实时更新。
                </p>
            </div>
        </div>
    </div>

    <div class="footer">
        <p>考研智能刷题平台 v3.0 | JSP + Servlet + MySQL + AI</p>
    </div>
</div>

<script>
    (function () {
        // 倒计时
        var exam = new Date("<%= examDate %>T00:00:00");
        function refresh() {
            var now = new Date();
            var start = new Date(now.getFullYear(), now.getMonth(), now.getDate());
            var diff = Math.round((exam - start) / 86400000);
            var el = document.getElementById("countdownDays");
            if (el) el.textContent = diff >= 0 ? diff : 0;
        }
        refresh();

        // 阶段 Tab 切换：默认只显示当前阶段，点击切换其他阶段
        var chips = document.querySelectorAll('.cal-phase-chip');
        var secs = document.querySelectorAll('.cal-phase-sec');
        function showPhase(target) {
            secs.forEach(function (s) {
                s.classList.toggle('show', s.getAttribute('data-phase') === target);
            });
            chips.forEach(function (c) {
                c.classList.toggle('active', c.getAttribute('data-target') === target);
            });
        }
        chips.forEach(function (c) {
            c.addEventListener('click', function () { showPhase(c.getAttribute('data-target')); });
        });
    })();
</script>
</body>
</html>
