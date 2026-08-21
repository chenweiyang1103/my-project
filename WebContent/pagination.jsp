<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%--
  分页组件
  需要设置属性: page(当前页), totalPages(总页数), total(总条数), baseUrl(基础链接)
--%>
<%
    Integer pgObj = (Integer) request.getAttribute("page");
    Integer tpObj = (Integer) request.getAttribute("totalPages");
    Integer tObj  = (Integer) request.getAttribute("total");
    int pg = pgObj != null ? pgObj : 1;
    int tp = tpObj != null ? tpObj : 1;
    int t  = tObj != null ? tObj : 0;
    String baseUrl = (String) request.getAttribute("baseUrl");
    if (baseUrl == null) baseUrl = "?";
%>
<% if (tp > 1) { %>
<div class="pagination">
    <span class="page-info">共 <strong><%= t %></strong> 条，第 <strong><%= pg %>/<%= tp %></strong> 页</span>
    <div class="page-links">
        <% if (pg > 1) { %>
        <a href="<%= baseUrl %>page=1" class="page-btn" title="首页">«</a>
        <a href="<%= baseUrl %>page=<%= pg - 1 %>" class="page-btn">‹</a>
        <% } else { %>
        <span class="page-btn disabled">«</span>
        <span class="page-btn disabled">‹</span>
        <% } %>

        <%
            // 显示页码：当前页前后各 2 页
            int start = Math.max(1, pg - 2);
            int end = Math.min(tp, pg + 2);
            if (start > 1) { %><span class="page-ellipsis">…</span><% }
            for (int i = start; i <= end; i++) {
                if (i == pg) {
        %>
        <span class="page-btn current"><%= i %></span>
        <%      } else { %>
        <a href="<%= baseUrl %>page=<%= i %>" class="page-btn"><%= i %></a>
        <%      }
            }
            if (end < tp) { %><span class="page-ellipsis">…</span><% }
        %>

        <% if (pg < tp) { %>
        <a href="<%= baseUrl %>page=<%= pg + 1 %>" class="page-btn">›</a>
        <a href="<%= baseUrl %>page=<%= tp %>" class="page-btn" title="末页">»</a>
        <% } else { %>
        <span class="page-btn disabled">›</span>
        <span class="page-btn disabled">»</span>
        <% } %>
    </div>
</div>
<% } %>
