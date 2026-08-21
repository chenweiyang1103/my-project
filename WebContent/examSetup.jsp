<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.util.CsrfUtil, com.exam.model.User" %>
<%
    int singleCount = (Integer) request.getAttribute("singleCount");
    int judgeCount = (Integer) request.getAttribute("judgeCount");
    int fillCount = (Integer) request.getAttribute("fillCount");
    User currentUser = (User) session.getAttribute("user");
    String studentName = currentUser != null ? currentUser.getUsername() : "匿名";
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>随机出题 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=17">
</head>
<body>
<div class="container">
    <div class="header">
        <h1>🎲 随机出题</h1>
        <a href="dashboard" class="btn btn-back">← 仪表盘</a>
    </div>

    <div class="panel form-panel">
        <h2>📝 组卷设置</h2>
        <form action="exam" method="post" class="form" onsubmit="return checkForm()">
            <input type="hidden" name="_csrf" value="<%= CsrfUtil.getToken(session) %>">
            <input type="hidden" name="studentName" value="<%= studentName %>">
            <div class="form-row">
                <label>考生：</label>
                <span style="color:#6366f1;font-weight:600;">👤 <%= studentName %></span>
            </div>

            <div class="form-row">
                <label>单选题数量：</label>
                <button type="button" class="stepper-btn" onclick="stepper('singleNum', -1, <%= singleCount %>)">−</button>
                <span class="stepper-val" id="singleNum_v">1</span>
                <button type="button" class="stepper-btn" onclick="stepper('singleNum', 1, <%= singleCount %>)">+</button>
                <input type="hidden" name="singleNum" id="singleNum" value="1">
                <span class="hint">（题库共 <%= singleCount %> 道单选题）</span>
            </div>

            <div class="form-row">
                <label>判断题数量：</label>
                <button type="button" class="stepper-btn" onclick="stepper('judgeNum', -1, <%= judgeCount %>)">−</button>
                <span class="stepper-val" id="judgeNum_v">1</span>
                <button type="button" class="stepper-btn" onclick="stepper('judgeNum', 1, <%= judgeCount %>)">+</button>
                <input type="hidden" name="judgeNum" id="judgeNum" value="1">
                <span class="hint">（题库共 <%= judgeCount %> 道判断题）</span>
            </div>

            <div class="form-row">
                <label>填空题数量：</label>
                <button type="button" class="stepper-btn" onclick="stepper('fillNum', -1, <%= fillCount %>)">−</button>
                <span class="stepper-val" id="fillNum_v">0</span>
                <button type="button" class="stepper-btn" onclick="stepper('fillNum', 1, <%= fillCount %>)">+</button>
                <input type="hidden" name="fillNum" id="fillNum" value="0">
                <span class="hint">（题库共 <%= fillCount %> 道填空题）</span>
            </div>

            <div class="form-actions">
                <button type="submit" class="btn btn-primary btn-large">🚀 生成试卷，开始考试</button>
                <a href="dashboard" class="btn-back">← 仪表盘</a>
            </div>
        </form>
    </div>
</div>
<script>
function stepper(id, delta, max) {
    var input = document.getElementById(id);
    var val = parseInt(input.value) || 0;
    val = Math.max(0, Math.min(max, val + delta));
    input.value = val;
    document.getElementById(id + '_v').textContent = val;
}
function checkForm() {
    var sn = parseInt(document.getElementById('singleNum').value) || 0;
    var jn = parseInt(document.getElementById('judgeNum').value) || 0;
    var fn = parseInt(document.getElementById('fillNum').value) || 0;
    if (sn + jn + fn === 0) {
        alert('请至少选择一道题目');
        return false;
    }
    return true;
}
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
