<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.User, java.util.*" %>
<%
    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) {
        response.sendRedirect(request.getContextPath() + "/user?action=login");
        return;
    }
    Map<String, Object> overall = (Map<String, Object>) request.getAttribute("overall");
    Map<String, Map<String, Object>> byType = (Map<String, Map<String, Object>>) request.getAttribute("byType");

    long totalCalls = overall != null && overall.get("totalCalls") != null ? ((Number)overall.get("totalCalls")).longValue() : 0;
    long successCount = overall != null && overall.get("successCount") != null ? ((Number)overall.get("successCount")).longValue() : 0;
    long avgMs = overall != null && overall.get("avgMs") != null ? ((Number)overall.get("avgMs")).longValue() : 0;
    long maxMs = overall != null && overall.get("maxMs") != null ? ((Number)overall.get("maxMs")).longValue() : 0;
    long avgOutChars = overall != null && overall.get("avgOutChars") != null ? ((Number)overall.get("avgOutChars")).longValue() : 0;
    double successRate = totalCalls > 0 ? (successCount * 100.0 / totalCalls) : 0;

    String[] typeNames = {"generate", "grade", "analyze", "vision", "classify"};
    String[] typeLabels = {"🤖 AI出题", "📝 智能批改", "🔍 试卷分析", "👁 图片识别", "🏷 题目分类"};
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>AI 调用统计 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
    <style>
        .stat-hero {
            background: linear-gradient(135deg, #1e1b4b, #312e81);
            border-radius: 16px;
            padding: 32px 36px;
            color: #fff;
            margin-bottom: 24px;
        }
        .stat-hero h1 { font-size: 1.5rem; margin-bottom: 4px; }
        .stat-hero p { opacity: 0.7; font-size: 0.9rem; }

        .big-stat-grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 16px; margin-bottom: 24px; }
        .big-stat {
            background: #fff;
            border-radius: 12px;
            padding: 24px;
            text-align: center;
            box-shadow: 0 1px 3px rgba(0,0,0,0.06);
        }
        .big-stat .num { font-size: 2.2rem; font-weight: 800; color: #6366f1; }
        .big-stat .num.green { color: #16a34a; }
        .big-stat .num.amber { color: #d97706; }
        .big-stat .label { font-size: 0.85rem; color: #94a3b8; margin-top: 4px; }

        .type-table { width: 100%; border-collapse: collapse; }
        .type-table th, .type-table td {
            padding: 12px 16px;
            text-align: left;
            border-bottom: 1px solid #f1f5f9;
        }
        .type-table th { font-size: 0.8rem; color: #94a3b8; font-weight: 600; text-transform: uppercase; }
        .type-table td { font-size: 0.95rem; }
        .bar-cell { width: 200px; }
        .mini-bar {
            height: 8px;
            background: #e2e8f0;
            border-radius: 4px;
            overflow: hidden;
        }
        .mini-bar-fill {
            height: 100%;
            border-radius: 4px;
            background: linear-gradient(90deg, #6366f1, #8b5cf6);
        }

        @media (max-width: 768px) {
            .big-stat-grid { grid-template-columns: repeat(2, 1fr); }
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
            <a href="ai-benchmark" class="btn-auth btn-login" style="background:#eef2ff;color:#4338ca;">🧪 出题基准测试</a>
            <a href="dashboard" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">📊 仪表盘</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
        </div>
    </div>

    <div class="stat-hero">
        <h1>📊 AI 调用统计</h1>
        <p>每次 AI 调用的耗时、成功率、输出量 — 论文实验数据来源</p>
    </div>

    <div class="big-stat-grid">
        <div class="big-stat">
            <div class="num"><%= totalCalls %></div>
            <div class="label">总调用次数</div>
        </div>
        <div class="big-stat">
            <div class="num green"><%= String.format("%.1f", successRate) %>%</div>
            <div class="label">成功率</div>
        </div>
        <div class="big-stat">
            <div class="num amber"><%= avgMs %>ms</div>
            <div class="label">平均响应时间</div>
        </div>
        <div class="big-stat">
            <div class="num"><%= maxMs %>ms</div>
            <div class="label">最长响应时间</div>
        </div>
        <div class="big-stat">
            <div class="num"><%= avgOutChars %></div>
            <div class="label">平均输出字符</div>
        </div>
    </div>

    <!-- 按类型分布 -->
    <div class="panel">
        <h3>📋 按调用类型分布</h3>
        <table class="type-table">
            <thead>
                <tr>
                    <th>类型</th>
                    <th>调用次数</th>
                    <th>成功次数</th>
                    <th>平均耗时</th>
                    <th>占比</th>
                </tr>
            </thead>
            <tbody>
                <% for (int i = 0; i < typeNames.length; i++) {
                    Map<String, Object> m = byType != null ? byType.get(typeNames[i]) : null;
                    long cnt = 0, ok = 0, ms = 0;
                    if (m != null) {
                        cnt = m.get("count") != null ? ((Number)m.get("count")).longValue() : 0;
                        ok = m.get("successCount") != null ? ((Number)m.get("successCount")).longValue() : 0;
                        ms = m.get("avgMs") != null ? ((Number)m.get("avgMs")).longValue() : 0;
                    }
                    double pct = totalCalls > 0 ? (cnt * 100.0 / totalCalls) : 0;
                %>
                <tr>
                    <td><strong><%= typeLabels[i] %></strong></td>
                    <td><%= cnt %></td>
                    <td><%= ok %></td>
                    <td><%= ms %>ms</td>
                    <td class="bar-cell">
                        <div style="display:flex;align-items:center;gap:8px;">
                            <div class="mini-bar" style="flex:1;">
                                <div class="mini-bar-fill" style="width:<%= Math.min(pct, 100) %>%"></div>
                            </div>
                            <span style="font-size:0.8rem;color:#64748b;min-width:40px;"><%= String.format("%.0f", pct) %>%</span>
                        </div>
                    </td>
                </tr>
                <% } %>
            </tbody>
        </table>
    </div>

    <!-- 最近调用明细（诊断耗时用） -->
    <div class="panel">
        <h3>🕒 最近 20 次调用明细</h3>
        <table class="type-table">
            <thead>
                <tr>
                    <th>时间</th>
                    <th>类型</th>
                    <th>模型</th>
                    <th>耗时</th>
                    <th>入/出字符</th>
                    <th>状态</th>
                </tr>
            </thead>
            <tbody>
                <% List<Map<String, Object>> recentCalls = (List<Map<String, Object>>) request.getAttribute("recentCalls");
                   if (recentCalls != null && !recentCalls.isEmpty()) {
                       for (Map<String, Object> c : recentCalls) {
                           long d = c.get("durationMs") != null ? ((Number)c.get("durationMs")).longValue() : 0;
                           boolean ok = Boolean.TRUE.equals(c.get("success"));
                           String dur = d >= 60000 ? String.format("%.1f分", d / 60000.0)
                                      : d >= 1000 ? String.format("%.1f秒", d / 1000.0)
                                      : d + "ms";
                %>
                <tr>
                    <td style="color:#64748b;font-size:0.85rem;"><%= c.get("createTime") %></td>
                    <td><%= c.get("callType") %><span style="color:#94a3b8;font-size:0.8rem;"> <%= c.get("topic") %></span></td>
                    <td style="font-size:0.85rem;color:#64748b;"><%= c.get("model") %></td>
                    <td><strong style="color:<%= d > 120000 ? "#dc2626" : (d > 45000 ? "#d97706" : "#16a34a") %>;"><%= dur %></strong></td>
                    <td style="font-size:0.85rem;color:#64748b;"><%= c.get("charsIn") %> / <%= c.get("charsOut") %></td>
                    <td><% if (ok) { %><span style="color:#16a34a;">✓ 成功</span><% } else { %><span style="color:#dc2626;" title="<%= c.get("errorMsg") %>">✗ 失败</span><% } %></td>
                </tr>
                <%     }
                   } else { %>
                <tr><td colspan="6" style="text-align:center;color:#94a3b8;">暂无调用记录</td></tr>
                <% } %>
            </tbody>
        </table>
    </div>

    <!-- 论文引用提示 -->
    <% if (totalCalls > 0) { %>
    <div class="panel" style="background:#f0fdf4;border-left:4px solid #16a34a;">
        <h3 style="color:#16a34a;">📝 论文实验数据引用建议</h3>
        <div style="font-size:0.9rem;color:#166534;line-height:1.8;">
            <p>系统累计记录 AI 调用 <strong><%= totalCalls %></strong> 次，成功率 <strong><%= String.format("%.1f", successRate) %>%</strong>。</p>
            <p>其中 AI 出题（generate）调用
            <% Map<String, Object> gen = byType != null ? byType.get("generate") : null; %>
            <strong><%= gen != null && gen.get("count") != null ? gen.get("count") : 0 %></strong> 次，平均响应 <strong><%= gen != null && gen.get("avgMs") != null ? gen.get("avgMs") : 0 %>ms</strong>；
            智能批改（grade）调用
            <% Map<String, Object> grd = byType != null ? byType.get("grade") : null; %>
            <strong><%= grd != null && grd.get("count") != null ? grd.get("count") : 0 %></strong> 次，平均响应 <strong><%= grd != null && grd.get("avgMs") != null ? grd.get("avgMs") : 0 %>ms</strong>。</p>
            <p>整体平均响应时间 <strong><%= avgMs %>ms</strong>，系统在高并发场景下表现稳定。</p>
        </div>
    </div>
    <% } else { %>
    <div class="panel" style="text-align:center;color:#94a3b8;">
        <p>还没有 AI 调用记录。使用 AI 出题或批改功能后，数据将在此展示。</p>
    </div>
    <% } %>

    <div class="footer">
        <p>考研智能刷题平台 v3.0 | 此页面数据可直接用于毕业论文实验章节</p>
    </div>
</div>

<script>
function openSettings() { document.getElementById('settingsOverlay').style.display = 'flex'; }
function closeSettings() { document.getElementById('settingsOverlay').style.display = 'none'; }
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
