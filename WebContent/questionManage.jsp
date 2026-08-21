<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.Question, com.exam.model.User, java.util.List, com.exam.util.CsrfUtil" %>
<%
    User qmUser = (User) session.getAttribute("user");
    boolean isAdmin = qmUser != null && qmUser.isAdmin();
%>
<%
    @SuppressWarnings("unchecked")
    List<Question> questions = (List<Question>) request.getAttribute("questions");
    Question editQ = (Question) request.getAttribute("editQuestion");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>题库管理 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=17">
    <%@ include file="mathjax.jsp" %>
</head>
<body>
<div class="container">
    <div class="header">
        <h1>📚 题库管理</h1>
        <a href="dashboard" class="btn btn-back">← 仪表盘</a>
    </div>

    <%-- 新增 / 编辑表单 --%>
    <div class="panel">
        <h2><%= editQ != null ? "✏️ 编辑题目" : "➕ 新增题目" %></h2>
        <form action="question" method="post" class="form">
            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
            <input type="hidden" name="action" value="<%= editQ != null ? "update" : "add" %>">
            <% if (editQ != null) { %>
            <input type="hidden" name="id" value="<%= editQ.getId() %>">
            <% } %>

            <div class="form-row">
                <label>题型：</label>
                <select name="type" id="qtype" onchange="toggleOptions()">
                    <option value="1" <%= editQ != null && editQ.getType() == 1 ? "selected" : "" %>>单选题</option>
                    <option value="2" <%= editQ != null && editQ.getType() == 2 ? "selected" : "" %>>判断题</option>
                    <option value="3" <%= editQ != null && editQ.getType() == 3 ? "selected" : "" %>>填空题</option>
                    <option value="4" <%= editQ != null && editQ.getType() == 4 ? "selected" : "" %>>多选题</option>
                </select>
            </div>

            <div class="form-row">
                <label>题干：</label>
                <textarea name="title" rows="3" required
                    placeholder="<%= editQ != null && editQ.getType() == 3 ? "填空题请用 ______ 标记填空位置" : "" %>"><%= editQ != null ? editQ.getTitle() : "" %></textarea>
            </div>

            <div id="optionsArea">
                <div class="form-row">
                    <label>选项A：</label>
                    <input type="text" name="optionA" value="<%= editQ != null ? editQ.getOptionA() : "" %>">
                </div>
                <div class="form-row">
                    <label>选项B：</label>
                    <input type="text" name="optionB" value="<%= editQ != null ? editQ.getOptionB() : "" %>">
                </div>
                <div class="form-row">
                    <label>选项C：</label>
                    <input type="text" name="optionC" value="<%= editQ != null ? editQ.getOptionC() : "" %>">
                </div>
                <div class="form-row">
                    <label>选项D：</label>
                    <input type="text" name="optionD" value="<%= editQ != null ? editQ.getOptionD() : "" %>">
                </div>
            </div>

            <div class="form-row" id="answerRow">
                <label>正确答案：</label>
                <select name="answer" id="answerSelect">
                    <option value="A" <%= editQ != null && "A".equals(editQ.getAnswer()) ? "selected" : "" %>>A</option>
                    <option value="B" <%= editQ != null && "B".equals(editQ.getAnswer()) ? "selected" : "" %>>B</option>
                    <option value="C" <%= editQ != null && "C".equals(editQ.getAnswer()) ? "selected" : "" %>>C</option>
                    <option value="D" <%= editQ != null && "D".equals(editQ.getAnswer()) ? "selected" : "" %>>D</option>
                </select>
                <input type="text" name="answer" id="answerText" style="display:none;flex:1;"
                    placeholder="参考答案（多个答案用分号或"或"分隔）"
                    value="<%= editQ != null && editQ.getType() == 3 ? editQ.getAnswer() : "" %>">
                <span id="multiAnswerChecks" style="display:none;">
                    <label><input type="checkbox" value="A" <%= editQ != null && editQ.getAnswer() != null && editQ.getAnswer().contains("A") ? "checked" : "" %>> A</label>
                    <label style="margin-left:8px;"><input type="checkbox" value="B" <%= editQ != null && editQ.getAnswer() != null && editQ.getAnswer().contains("B") ? "checked" : "" %>> B</label>
                    <label style="margin-left:8px;"><input type="checkbox" value="C" <%= editQ != null && editQ.getAnswer() != null && editQ.getAnswer().contains("C") ? "checked" : "" %>> C</label>
                    <label style="margin-left:8px;"><input type="checkbox" value="D" <%= editQ != null && editQ.getAnswer() != null && editQ.getAnswer().contains("D") ? "checked" : "" %>> D</label>
                </span>
            </div>

            <div class="form-row">
                <label>解析：</label>
                <textarea name="explanation" rows="2" placeholder="题目解析（可选）"><%= editQ != null && editQ.getExplanation() != null ? editQ.getExplanation() : "" %></textarea>
            </div>

            <div class="form-row">
                <label>分值：</label>
                <input type="number" name="score" value="<%= editQ != null ? editQ.getScore() : 5 %>" min="1" max="100" style="width:80px;">
            </div>

            <button type="submit" class="btn btn-primary">
                <%= editQ != null ? "保存修改" : "添加题目" %>
            </button>
            <% if (editQ != null) { %>
            <a href="question?action=list&page=<%= request.getAttribute("page") != null ? request.getAttribute("page") : 1 %>" class="btn btn-secondary">取消编辑</a>
            <% } %>
        </form>
    </div>

    <%-- 题目列表 --%>
    <div class="panel">
        <h2>📋 题目列表（共 <%= request.getAttribute("total") != null ? request.getAttribute("total") : 0 %> 道）</h2>
        <table>
            <thead>
                <tr>
                    <th style="width:50px;">ID</th>
                    <th style="width:60px;">题型</th>
                    <th>题干</th>
                    <th style="width:60px;">答案</th>
                    <th style="width:50px;">分值</th>
                    <th style="width:120px;">操作</th>
                </tr>
            </thead>
            <tbody>
                <% if (questions != null && !questions.isEmpty()) {
                    for (Question q : questions) { %>
                <tr>
                    <td><%= q.getId() %></td>
                    <td><span class="badge <%= q.getTypeBadge() %>"><%= q.getTypeName() %></span></td>
                    <td class="text-left"><%= q.getTitleHtml() %></td>
                    <td><strong><%= q.getAnswer() %></strong></td>
                    <td><%= q.getScore() %></td>
                    <td>
                        <a href="question?action=edit&id=<%= q.getId() %>" class="btn btn-sm">编辑</a>
                        <% if (isAdmin) { %>
                        <form method="post" action="question" style="display:inline"
                              onsubmit="return confirm('确认删除这道题目吗？')">
                            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
                            <input type="hidden" name="action" value="delete">
                            <input type="hidden" name="id" value="<%= q.getId() %>">
                            <button type="submit" class="btn btn-sm btn-danger">删除</button>
                        </form>
                        <% } %>
                    </td>
                </tr>
                <%  }
                } else { %>
                <tr><td colspan="6">暂无题目，请先添加。</td></tr>
                <% } %>
            </tbody>
        </table>
        <%
            request.setAttribute("baseUrl", "question?action=list&");
        %>
        <%@ include file="pagination.jsp" %>
    </div>
</div>

<script>
function toggleOptions() {
    var type = document.getElementById('qtype').value;
    var optArea = document.getElementById('optionsArea');
    var answerSelect = document.getElementById('answerSelect');
    var answerText = document.getElementById('answerText');
    var titleText = document.querySelector('textarea[name="title"]');

    var multiChecks = document.getElementById('multiAnswerChecks');

    // 先全部隐藏/重置
    answerSelect.style.display = 'none';
    answerText.style.display = 'none';
    if (multiChecks) multiChecks.style.display = 'none';
    answerSelect.name = '_answer_ignore';
    answerText.name = '_answer_ignore';

    if (type == '1') {
        // 单选题
        optArea.style.display = 'block';
        answerSelect.style.display = 'inline';
        answerSelect.name = 'answer';
        answerSelect.innerHTML = '<option value="A">A</option><option value="B">B</option><option value="C">C</option><option value="D">D</option>';
        titleText.placeholder = '';
    } else if (type == '2') {
        // 判断题
        optArea.style.display = 'none';
        answerSelect.style.display = 'inline';
        answerSelect.name = 'answer';
        answerSelect.innerHTML = '<option value="对">对 ✓</option><option value="错">错 ✗</option>';
        titleText.placeholder = '';
    } else if (type == '3') {
        // 填空题
        optArea.style.display = 'none';
        answerText.style.display = 'inline';
        answerText.name = 'answer';
        titleText.placeholder = '填空题请用 ______ 标记填空位置';
    } else if (type == '4') {
        // 多选题
        optArea.style.display = 'block';
        if (multiChecks) multiChecks.style.display = 'inline';
        titleText.placeholder = '';
    }
}
// 页面加载时根据当前题型初始化
window.onload = function() { toggleOptions(); };
</script>
<div class="form-actions">
    <a href="dashboard" class="btn-back">← 仪表盘</a>
</div>
<%@ include file="theme.jsp" %>
</body>
</html>
