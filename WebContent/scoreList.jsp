<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.Score, com.exam.model.User, java.util.List, com.exam.util.CsrfUtil" %>
<%
    @SuppressWarnings("unchecked")
    List<Score> scores = (List<Score>) request.getAttribute("scores");
    User currentUser = (User) request.getAttribute("currentUser");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>成绩查询 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=17">
</head>
<body>
<div class="container">
    <div class="header">
        <h1>📊 成绩查询</h1>
        <% if (currentUser != null) { %>
        <span style="color:#6366f1;font-weight:600;">👋 <%= currentUser.getUsername() %></span>
        <% } %>
        <a href="dashboard" class="btn btn-back">← 仪表盘</a>
    </div>

    <div class="panel">
        <h2>📋 <% if (currentUser != null && currentUser.isAdmin()) { %>全部<% } %>历史成绩（共 <%= request.getAttribute("total") != null ? request.getAttribute("total") : 0 %> 条）</h2>
        <table>
            <thead>
                <tr>
                    <th style="width:50px;">ID</th>
                    <% if (currentUser != null && currentUser.isAdmin()) { %>
                    <th style="width:70px;">用户ID</th>
                    <% } %>
                    <th>考生姓名</th>
                    <th style="width:100px;">总分</th>
                    <th>考试时间</th>
                    <th style="width:120px;">操作</th>
                </tr>
            </thead>
            <tbody>
                <% if (scores != null && !scores.isEmpty()) {
                    for (Score s : scores) { %>
                <tr>
                    <td><%= s.getId() %></td>
                    <% if (currentUser != null && currentUser.isAdmin()) { %>
                    <td><%= s.getUserId() %></td>
                    <% } %>
                    <td><strong><%= s.getStudentName() %></strong></td>
                    <td>
                        <span class="score-badge"><%= s.getTotalScore() %> 分</span>
                    </td>
                    <td><%= s.getExamTime() %></td>
                    <td>
                        <a href="score?action=detail&id=<%= s.getId() %>" class="btn btn-sm">📋 查看</a>
                        <% if (currentUser != null && currentUser.isAdmin()) { %>
                        <form method="post" action="score" style="display:inline"
                              onsubmit="return confirm('确认删除这条成绩记录吗？')">
                            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                            <input type="hidden" name="action" value="delete">
                            <input type="hidden" name="id" value="<%= s.getId() %>">
                            <button type="submit" class="btn btn-sm btn-danger">删除</button>
                        </form>
                        <% } %>
                    </td>
                </tr>
                <%  }
                } else { %>
                <tr><td colspan="<%= (currentUser != null && currentUser.isAdmin()) ? 6 : 5 %>">暂无成绩记录。</td></tr>
                <% } %>
            </tbody>
        </table>
        <%
            request.setAttribute("baseUrl", "score?");
        %>
        <%@ include file="pagination.jsp" %>
    </div>
</div>
<%@ include file="theme.jsp" %>
</body>
</html>
