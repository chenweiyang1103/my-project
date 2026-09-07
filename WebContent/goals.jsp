<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*, com.exam.dao.*, com.exam.util.CsrfUtil, java.util.*" %>
<%
    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) {
        response.sendRedirect(request.getContextPath() + "/user?action=login");
        return;
    }
    List<LearningGoal> goals = (List<LearningGoal>) request.getAttribute("goals");
    LearningGoal activeGoal = (LearningGoal) request.getAttribute("activeGoal");
    List<Subject> subjects = (List<Subject>) request.getAttribute("subjects");
    String error = (String) request.getAttribute("error");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>学习目标 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
    <style>
        .goal-card {
            background: #fff;
            border-radius: 16px;
            padding: 20px 24px;
            margin-bottom: 16px;
            border: 1px solid #edf1f7;
            box-shadow: 0 1px 2px rgba(15,23,42,0.04), 0 8px 24px -8px rgba(15,23,42,0.10);
            display: flex;
            justify-content: space-between;
            align-items: center;
            transition: transform 0.2s cubic-bezier(0.4,0,0.2,1), box-shadow 0.2s cubic-bezier(0.4,0,0.2,1);
        }
        .goal-card:hover { transform: translateY(-3px); box-shadow: 0 4px 10px rgba(15,23,42,0.06), 0 20px 44px -12px rgba(15,23,42,0.16); }
        .goal-card.active { border-left: 4px solid #6366f1; }
        .goal-card .goal-name { font-size: 1.1rem; font-weight: 700; }
        .goal-card .goal-meta { font-size: 0.85rem; color: #94a3b8; margin-top: 4px; }
        .goal-card .goal-actions { display: flex; gap: 8px; }
        .btn-sm {
            padding: 6px 14px;
            border-radius: 8px;
            font-size: 0.85rem;
            font-weight: 600;
            border: none;
            cursor: pointer;
            text-decoration: none;
            display: inline-block;
            transition: all 0.2s;
        }
        .btn-sm-primary { background: linear-gradient(135deg, #6366f1, #7c3aed); color: #fff; box-shadow: 0 4px 12px -4px rgba(99,102,241,0.5); }
        .btn-sm-primary:hover { background: linear-gradient(135deg, #4f46e5, #6d28d9); box-shadow: 0 8px 20px -6px rgba(99,102,241,0.6); }
        .btn-sm-danger { background: #fee2e2; color: #dc2626; }
        .btn-sm-danger:hover { background: #fecaca; }
        .btn-sm-ghost { background: #f1f5f9; color: #64748b; }
        .btn-sm-ghost:hover { background: #e2e8f0; }
        .active-badge {
            display: inline-block;
            background: #dcfce7;
            color: #16a34a;
            padding: 2px 10px;
            border-radius: 12px;
            font-size: 0.8rem;
            font-weight: 600;
            margin-left: 10px;
        }

        .create-panel {
            background: #fff;
            border-radius: 16px;
            padding: 24px;
            margin-bottom: 24px;
            border: 1px solid #edf1f7;
            box-shadow: 0 1px 2px rgba(15,23,42,0.04), 0 8px 24px -8px rgba(15,23,42,0.10);
        }
        .create-panel h3 { margin-bottom: 16px; }
        .form-row { display: flex; gap: 12px; margin-bottom: 12px; flex-wrap: wrap; }
        .form-row input {
            padding: 10px 14px;
            border: 1px solid #e2e8f0;
            border-radius: 8px;
            font-size: 0.9rem;
            flex: 1;
            min-width: 150px;
        }
        .form-row input:focus { outline: none; border-color: #6366f1; box-shadow: 0 0 0 3px rgba(99,102,241,0.1); }

        .subject-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 16px; margin-top: 24px; }
        .subject-card {
            background: #fff;
            border: 1px solid #edf1f7;
            border-radius: 14px;
            padding: 16px;
            box-shadow: 0 1px 2px rgba(15,23,42,0.04), 0 8px 24px -8px rgba(15,23,42,0.10);
            transition: transform 0.2s cubic-bezier(0.4,0,0.2,1), box-shadow 0.2s cubic-bezier(0.4,0,0.2,1);
        }
        .subject-card:hover { transform: translateY(-3px); box-shadow: 0 4px 10px rgba(15,23,42,0.06), 0 20px 44px -12px rgba(15,23,42,0.16); }
        .subject-card .sub-header { font-weight: 700; margin-bottom: 8px; font-size: 0.95rem; }
        .kp-tag {
            display: inline-block;
            background: #f1f5f9;
            border: 1px solid #eef2f7;
            padding: 3px 11px;
            border-radius: 999px;
            font-size: 0.75rem;
            margin: 2px 4px 2px 0;
            color: #475569;
            text-decoration: none;
            transition: all 0.15s;
        }
        .kp-tag:hover { background: #eef2ff; color: #4f46e5; border-color: #c7d2fe; }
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
            <a href="dashboard" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">📊 仪表盘</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
            <button class="btn-settings" onclick="openSettings()" title="高级设置">⚙️</button>
        </div>
    </div>

    <h2 style="margin-bottom:20px;">🎯 学习目标管理</h2>

    <% if (error != null) { %>
    <div class="auth-error" style="margin-bottom:16px;">⚠ <%= error %></div>
    <% } %>

    <% String lastDeletedName = (String) request.getAttribute("lastDeletedName");
       Integer lastDeletedCount = (Integer) request.getAttribute("lastDeletedCount");
       if (lastDeletedName != null) { %>
    <div style="background:#fff7ed;border:1px solid #fed7aa;color:#c2410c;border-radius:8px;padding:10px 16px;margin-bottom:16px;display:flex;justify-content:space-between;align-items:center;">
        <span>已删除「<%= lastDeletedName %>」<% if (lastDeletedCount != null && lastDeletedCount > 0) { %>及 <%= lastDeletedCount %> 个子科目<% } %>，需要的话可以撤销。</span>
        <form action="goals" method="post" style="margin:0;">
            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
            <input type="hidden" name="action" value="undoDelete">
            <button type="submit" class="btn-sm btn-sm-primary" style="padding:4px 12px;">↩ 撤销</button>
        </form>
    </div>
    <% } %>

    <!-- 创建新目标（可折叠） -->
    <div style="display:flex;justify-content:flex-end;margin-bottom:16px;">
        <button type="button" class="btn-sm btn-sm-primary" onclick="toggleCreate()" id="toggleCreateBtn"><%= error != null ? "✕ 收起" : "➕ 创建新的学习目标" %></button>
    </div>
    <div class="create-panel" id="createPanel" style="display:<%= error != null ? "block" : "none" %>;">
        <h3>➕ 创建新的学习目标</h3>
        <form action="goals" method="post">
            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
            <input type="hidden" name="action" value="create">
            <div class="form-row">
                <input type="text" name="name" placeholder="目标名称，如：2026考研" required>
                <input type="date" name="targetDate" placeholder="考试日期">
            </div>
            <div class="form-row">
                <input type="text" name="major" placeholder="考研专业/方向，如：计算机408、金融学、临床医学…" style="flex:2;">
                <span style="font-size:0.75rem;color:#94a3b8;line-height:2.5;">🤖 填了专业，AI 自动推荐科目</span>
            </div>
            <div class="form-row">
                <input type="text" name="school" placeholder="报考院校（可选），如：清华大学、复旦大学…" style="flex:2;">
                <span style="font-size:0.75rem;color:#94a3b8;line-height:2.5;">🎓 填了院校，AI 结合院校分析考试科目</span>
            </div>
            <div class="form-row">
                <input type="number" name="dailyMinutes" min="0" max="600" placeholder="每天可投入分钟数（可选），如：180" style="flex:2;">
                <span style="font-size:0.75rem;color:#94a3b8;line-height:2.5;">⏱ 用于生成每日刷题计划</span>
            </div>
            <div class="form-row">
                <input type="text" name="description" placeholder="简短描述（可选），如：计算机408 + 数学一" style="flex:3;">
                <button type="submit" class="btn-sm btn-sm-primary" style="flex:0;">创建目标</button>
            </div>
        </form>
    </div>

    <!-- 已有目标列表 -->
    <% if (goals != null && !goals.isEmpty()) { %>
        <% for (LearningGoal g : goals) { %>
        <div class="goal-card <%= (activeGoal != null && activeGoal.getId() == g.getId()) ? "active" : "" %>" style="display:block;">
            <div style="display:flex;justify-content:space-between;align-items:center;">
                <div>
                    <span class="goal-name"><%= g.getName() %></span>
                    <% if (activeGoal != null && activeGoal.getId() == g.getId()) { %>
                        <span class="active-badge">当前激活</span>
                    <% } %>
                    <div class="goal-meta">
                        <%= g.getDescription() != null && !g.getDescription().isEmpty() ? g.getDescription() + " · " : "" %>
                        <% if (g.getTargetDate() != null && !g.getTargetDate().isEmpty()) { %>
                            考试日期: <%= g.getTargetDate() %>
                            <% long dr = g.getDaysRemaining(); %>
                            <% if (dr >= 0) { %>（剩余 <%= dr %> 天）<% } %>
                        <% } %>
                    </div>
                </div>
                <div class="goal-actions">
                    <% if (activeGoal == null || activeGoal.getId() != g.getId()) { %>
                    <a href="goals?action=activate&id=<%= g.getId() %>" class="btn-sm btn-sm-primary">激活</a>
                    <% } %>
                    <button type="button" class="btn-sm btn-sm-ghost" onclick="toggleEdit(<%= g.getId() %>)">✏️ 修改</button>
                    <a href="goals?action=delete&id=<%= g.getId() %>" class="btn-sm btn-sm-danger"
                       onclick="return confirm('确定删除「<%= g.getName() %>」及其所有科目和知识点吗？')">删除</a>
                </div>
            </div>
            <div id="editForm<%= g.getId() %>" style="display:none;margin-top:12px;border-top:1px solid #f1f5f9;padding-top:12px;">
                <form action="goals" method="post">
                    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                    <input type="hidden" name="action" value="update">
                    <input type="hidden" name="id" value="<%= g.getId() %>">
                    <div class="form-row">
                        <input type="text" name="name" value="<%= g.getName() %>" placeholder="目标名称" required>
                        <input type="date" name="targetDate" value="<%= g.getTargetDate() != null ? g.getTargetDate() : "" %>">
                    </div>
                    <div class="form-row">
                        <input type="text" name="description" value="<%= g.getDescription() != null ? g.getDescription() : "" %>" placeholder="简短描述（可选）" style="flex:3;">
                        <button type="submit" class="btn-sm btn-sm-primary">保存</button>
                        <button type="button" class="btn-sm btn-sm-ghost" onclick="toggleEdit(<%= g.getId() %>)">取消</button>
                    </div>
                </form>
            </div>
        </div>
        <% } %>
    <% } else { %>
        <div style="text-align:center;color:#94a3b8;padding:40px;">
            <p style="font-size:1.1rem;">还没有学习目标</p>
            <p>在上方创建你的第一个考研目标，系统将自动预置科目和知识点</p>
        </div>
    <% } %>

    <!-- 当前激活目标的科目与知识点 -->
    <% if (activeGoal != null && subjects != null && !subjects.isEmpty()) { %>
    <h3 style="margin-top:32px;margin-bottom:16px;">📚 <%= activeGoal.getName() %> — 科目与知识点</h3>
    <div class="subject-grid">
        <% for (Subject s : subjects) { %>
        <div class="subject-card">
            <div style="display:flex;justify-content:space-between;align-items:center;">
                <a href="aiexam?subjectId=<%= s.getId() %>" style="text-decoration:none;color:inherit;">
                    <div class="sub-header"><%= s.getIcon() %> <%= s.getName() %> <span style="font-size:0.75rem;color:#6366f1;">刷题 →</span></div>
                </a>
                <div style="display:flex;gap:6px;align-items:center;">
                    <button type="button" class="btn-sm btn-sm-ghost" style="padding:3px 10px;font-size:0.75rem;" onclick="toggleSubjectEdit(<%= s.getId() %>)">✏️ 修改</button>
                    <form action="goals" method="post" style="margin:0;" onsubmit="return confirm('确定删除「<%= s.getName() %>」及其子科目和知识点吗？');">
                        <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                        <input type="hidden" name="action" value="deleteSubject">
                        <input type="hidden" name="subjectId" value="<%= s.getId() %>">
                        <button type="submit" class="btn-sm btn-sm-danger" style="padding:3px 10px;font-size:0.75rem;">删除</button>
                    </form>
                </div>
            </div>
            <div id="subjectEdit<%= s.getId() %>" style="display:none;margin-top:8px;">
                <form action="goals" method="post" style="margin:0;">
                    <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                    <input type="hidden" name="action" value="updateSubject">
                    <input type="hidden" name="subjectId" value="<%= s.getId() %>">
                    <div style="display:flex;gap:6px;">
                        <input type="text" name="name" value="<%= s.getName() %>" placeholder="科目名称" required style="flex:1;padding:6px 10px;border:1px solid #e2e8f0;border-radius:6px;font-size:0.85rem;">
                        <button type="submit" class="btn-sm btn-sm-primary" style="padding:3px 10px;font-size:0.75rem;">保存并分析</button>
                        <button type="button" class="btn-sm btn-sm-ghost" style="padding:3px 10px;font-size:0.75rem;" onclick="toggleSubjectEdit(<%= s.getId() %>)">取消</button>
                    </div>
                    <div style="font-size:0.72rem;color:#94a3b8;margin-top:4px;">保存后会用 AI 重新分析该科目的知识点</div>
                </form>
            </div>
            <%
                List<KnowledgePoint> kps = new ArrayList<>();
                try {
                    KnowledgePointDAO kpDAO = new KnowledgePointDAO();
                    kps = kpDAO.findBySubjectId(s.getId());
                } catch (Exception e) { /* 表可能还不存在 */ }
                for (KnowledgePoint kp : kps) {
            %>
                <a href="select-topics?topic=<%= java.net.URLEncoder.encode(s.getName() + "：" + kp.getName(), "UTF-8") %>"
                   class="kp-tag" style="text-decoration:none;cursor:pointer;"
                   title="用此知识点出题"><%= kp.getName() %></a>
            <% } %>
        </div>
        <% } %>
    </div>
    <% } %>

    <% if (activeGoal != null) { %>
    <div style="margin-top:20px;display:flex;justify-content:flex-end;">
        <button type="button" class="btn-sm btn-sm-primary" onclick="toggleAddSubject()" id="toggleAddBtn">➕ 添加科目</button>
    </div>
    <div class="create-panel" id="addSubjectPanel" style="display:none;margin-top:12px;">
        <h3>➕ 手动添加科目</h3>
        <p style="font-size:0.8rem;color:#94a3b8;margin-bottom:12px;">AI 推荐不准？这里可以手动补充或调整科目。删除只需点科目卡片右上角的「删除」。</p>
        <form action="goals" method="post">
            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
            <input type="hidden" name="action" value="addSubject">
            <input type="hidden" name="goalId" value="<%= activeGoal.getId() %>">
            <div class="form-row">
                <input type="text" name="name" placeholder="科目名称，如：数学一、编译原理…" required style="flex:2;">
                <select name="parentId" style="padding:10px 14px;border:1px solid #e2e8f0;border-radius:8px;font-size:0.9rem;">
                    <option value="0">顶级科目（独立）</option>
                    <% if (subjects != null) { for (Subject s : subjects) { if (s.getParentId() == 0) { %>
                    <option value="<%= s.getId() %>">作为「<%= s.getName() %>」的子科目</option>
                    <% }}} %>
                </select>
                <button type="submit" class="btn-sm btn-sm-primary">添加</button>
            </div>
        </form>
    </div>
    <% } %>

    <div class="footer" style="margin-top:40px;">
        <p>考研智能刷题平台 v3.0</p>
    </div>
</div>

<!-- 设置弹窗 -->
<div class="settings-overlay" id="settingsOverlay" onclick="closeSettings()">
    <div class="settings-modal" onclick="event.stopPropagation()">
        <div class="settings-head">
            <span style="font-size:1.1rem;font-weight:700;color:#1e293b;">⚙️ 高级设置</span>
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

<script>
function toggleCreate() {
    var panel = document.getElementById('createPanel');
    var btn = document.getElementById('toggleCreateBtn');
    if (panel.style.display === 'none') {
        panel.style.display = 'block';
        btn.textContent = '✕ 收起';
    } else {
        panel.style.display = 'none';
        btn.textContent = '➕ 创建新的学习目标';
    }
}
function toggleAddSubject() {
    var panel = document.getElementById('addSubjectPanel');
    var btn = document.getElementById('toggleAddBtn');
    if (panel.style.display === 'none' || panel.style.display === '') {
        panel.style.display = 'block';
        btn.textContent = '✕ 收起';
    } else {
        panel.style.display = 'none';
        btn.textContent = '➕ 添加科目';
    }
}
function toggleEdit(id) {
    var form = document.getElementById('editForm' + id);
    form.style.display = (form.style.display === 'none' || form.style.display === '') ? 'block' : 'none';
}
function toggleSubjectEdit(id) {
    var form = document.getElementById('subjectEdit' + id);
    form.style.display = (form.style.display === 'none' || form.style.display === '') ? 'block' : 'none';
}
function openSettings() { document.getElementById('settingsOverlay').style.display = 'flex'; }
function closeSettings() { document.getElementById('settingsOverlay').style.display = 'none'; }
function setPref(key, val) { localStorage.setItem(key, val); applyPrefs(); }
function applyPrefs() {
    var theme = localStorage.getItem('theme') || 'light';
    var font = localStorage.getItem('font') || 'm';
    document.documentElement.className = 'theme-' + theme + ' font-' + font;

    // 更新设置按钮状态
    document.getElementById('tLight').classList.toggle('active', theme === 'light');
    document.getElementById('tDark').classList.toggle('active', theme === 'dark');
    document.getElementById('fM').classList.toggle('active', font === 'm');
    document.getElementById('fL').classList.toggle('active', font === 'l');
}
applyPrefs();
</script>
</body>
</html>
