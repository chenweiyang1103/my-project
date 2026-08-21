<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.User, com.exam.model.GeneratedPaper, java.util.List" %>
<%
    // 所有数据由 PaperServlet(/papers) 通过 request 属性传入
    // 直接访问 paperList.jsp 时 request 属性为空 → 重定向到 /papers
    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) { response.sendRedirect("user?action=login"); return; }

    Object papersObj = request.getAttribute("papers");
    List<GeneratedPaper> papers = null;
    if (papersObj instanceof List) {
        papers = (List<GeneratedPaper>) papersObj;
    }
    String sourceFilter = (String) request.getAttribute("sourceFilter");
    Integer pageNumObj = (Integer) request.getAttribute("page");
    Integer totalPagesObj = (Integer) request.getAttribute("totalPages");
    Integer totalObj = (Integer) request.getAttribute("total");

    // 如果 request 属性未设置（直接访问 JSP），重定向到 Servlet
    if (papers == null) {
        if (sourceFilter != null) {
            response.sendRedirect("papers?source=" + sourceFilter);
        } else {
            response.sendRedirect("papers");
        }
        return;
    }

    int pageNum = pageNumObj != null ? pageNumObj : 1;
    int totalPages = totalPagesObj != null ? totalPagesObj : 1;
    int total = totalObj != null ? totalObj : 0;
    // baseUrl 由 pagination.jsp 从 request 属性读取，不在此重复声明
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>我的试卷 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=29">
    <style>
        .filter-tabs { display: flex; gap: 8px; margin-bottom: 20px; flex-wrap: wrap; }
        .filter-tab { padding: 8px 20px; border-radius: 20px; border: 2px solid #e2e8f0; background: #fff;
            color: #64748b; cursor: pointer; font-size: 14px; font-weight: 500; text-decoration: none; transition: all 0.2s; }
        .filter-tab:hover { border-color: #6366f1; color: #6366f1; }
        .filter-tab.active { background: #6366f1; color: #fff; border-color: #6366f1; }
        .source-badge { display: inline-block; padding: 2px 10px; border-radius: 12px; font-size: 12px;
            font-weight: 500; margin-left: 8px; vertical-align: middle; }
        .source-badge.ai { background: #ede9fe; color: #7c3aed; }
        .source-badge.extracted { background: #dbeafe; color: #2563eb; }
    </style>
</head>
<body>
<div class="container">
    <div class="header">
        <h1>📄 我的试卷</h1>
        <a href="dashboard" class="btn btn-back">仪表盘</a>
    </div>

    <!-- 来源筛选标签（总是显示，不额外查DB） -->
    <div class="filter-tabs">
        <a href="papers" class="filter-tab <%= (sourceFilter == null) ? "active" : "" %>">全部</a>
        <a href="papers?source=ai_generated" class="filter-tab <%= "ai_generated".equals(sourceFilter) ? "active" : "" %>">🤖 AI生成</a>
        <a href="papers?source=extracted" class="filter-tab <%= "extracted".equals(sourceFilter) ? "active" : "" %>">📑 提取</a>
    </div>

    <% if (total == 0) { %>
        <div class="empty-state">
            <% if (sourceFilter != null) { %>
                该分类下还没有试卷，<a href="papers">查看全部</a>
            <% } else { %>
                还没有生成过试卷，去<a href="material">文件出题</a>试试吧
            <% } %>
        </div>
    <% } else { %>
        <div class="paper-list">
        <% for (GeneratedPaper p : papers) {
            String src = p.getSource();
            boolean isExtracted = "extracted".equals(src);
        %>
            <div class="paper-item<%= p.getPinnedAt() != null ? " paper-pinned" : "" %>" id="paper-<%= p.getId() %>" style="<%= p.getPinnedAt() != null ? "border-left:4px solid #6366f1;background:linear-gradient(90deg,#eef2ff 0%,#fff 8%);" : "" %>">
                <div class="paper-info">
                    <strong class="paper-title" id="title-<%= p.getId() %>">
                        <% if (p.getPinnedAt() != null) { %><span style="color:#6366f1;margin-right:4px;" title="已置顶">📌</span><% } %>
                        <%= p.getTitle() %>
                        <span class="source-badge <%= isExtracted ? "extracted" : "ai" %>">
                            <%= isExtracted ? "📑 提取" : "🤖 AI生成" %>
                        </span>
                    </strong>
                    <span><%= p.getQuestionCount() %> 题 · <%= p.getCreateTime() %><% if (p.getPinnedAt() != null) { %> · <span style="color:#6366f1;">📌 已置顶</span><% } %></span>
                </div>
                <div class="paper-actions">
                    <form action="material" method="post" style="display:inline">
                        <input type="hidden" name="_csrf" value="<%= com.exam.util.CsrfUtil.getToken(session) %>">
                        <input type="hidden" name="action" value="pin-paper">
                        <input type="hidden" name="id" value="<%= p.getId() %>">
                        <button type="submit" class="btn btn-sm" title="<%= p.getPinnedAt() != null ? "取消置顶" : "置顶" %>"
                            style="<%= p.getPinnedAt() != null ? "background:#6366f1;color:#fff;" : "" %>"><%= p.getPinnedAt() != null ? "📌 已置顶" : "📌 置顶" %></button>
                    </form>
                    <button class="btn btn-sm" onclick="startRename(<%= p.getId() %>, '<%= p.getTitle().replace("'", "\\'").replace("\\", "\\\\") %>')">重命名</button>
                    <form action="material" method="post" style="display:inline">
                        <input type="hidden" name="_csrf" value="<%= com.exam.util.CsrfUtil.getToken(session) %>">
                        <input type="hidden" name="action" value="start-exam">
                        <input type="hidden" name="questions" value="<%= p.getQuestionsJson().replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;") %>">
                        <input type="hidden" name="source" value="<%= isExtracted ? "extract" : "" %>">
                        <button type="submit" class="btn btn-sm">再次练习</button>
                    </form>
                    <form action="material" method="post" style="display:inline" onsubmit="return confirm('确定删除这份试卷？')">
                        <input type="hidden" name="_csrf" value="<%= com.exam.util.CsrfUtil.getToken(session) %>">
                        <input type="hidden" name="action" value="delete-paper">
                        <input type="hidden" name="id" value="<%= p.getId() %>">
                        <button type="submit" class="btn btn-sm" style="color:#ef4444;">删除</button>
                    </form>
                </div>
            </div>
        <% } %>
        </div>
        <%@ include file="pagination.jsp" %>
    <% } %>
</div>

<script>
function startRename(id, oldTitle) {
    var el = document.getElementById('title-' + id);
    var current = oldTitle;
    var input = document.createElement('input');
    input.type = 'text';
    input.value = current;
    input.style.cssText = 'font-size:inherit;font-weight:700;padding:4px 8px;border:2px solid #6366f1;border-radius:6px;width:300px;';
    input.onkeydown = function(e) {
        if (e.key === 'Enter') confirmRename(id, input.value);
        if (e.key === 'Escape') cancelRename(id, current);
    };
    input.onblur = function() { confirmRename(id, input.value); };
    el.innerHTML = '';
    el.appendChild(input);
    input.focus();
    input.select();
}

function confirmRename(id, newTitle) {
    newTitle = newTitle.trim();
    if (!newTitle) {
        cancelRename(id, document.getElementById('title-'+id).querySelector('input')?.value || '');
        return;
    }
    var form = document.createElement('form');
    form.method = 'post';
    form.action = 'material';
    form.style.display = 'none';
    form.innerHTML = '<input type="hidden" name="_csrf" value="<%= com.exam.util.CsrfUtil.getToken(session) %>">'
        + '<input type="hidden" name="action" value="rename-paper">'
        + '<input type="hidden" name="id" value="' + id + '">'
        + '<input type="hidden" name="title" value="' + newTitle.replace(/"/g, '&quot;') + '">';
    document.body.appendChild(form);
    form.submit();
}

function cancelRename(id, oldTitle) {
    document.getElementById('title-' + id).textContent = oldTitle;
}
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
