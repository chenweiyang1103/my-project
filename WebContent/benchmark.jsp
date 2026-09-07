<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.User, com.exam.service.AIService, java.util.*" %>
<%
    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) {
        response.sendRedirect(request.getContextPath() + "/user?action=login");
        return;
    }
    List<AIService.BenchResult> results = (List<AIService.BenchResult>) request.getAttribute("results");
    boolean running = Boolean.TRUE.equals(request.getAttribute("running"));
    String benchMsg = (String) session.getAttribute("benchMsg");
    session.removeAttribute("benchMsg");
%>
<%!
    private String fmtMs(long ms) {
        if (ms >= 60000) return String.format("%.1f分", ms / 60000.0);
        if (ms >= 1000) return String.format("%.1f秒", ms / 1000.0);
        return ms + "ms";
    }
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>深度出题基准测试 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
    <style>
        .bench-hero { background: linear-gradient(135deg, #1e1b4b, #312e81); border-radius: 16px; padding: 32px 36px; color: #fff; margin-bottom: 24px; }
        .bench-hero h1 { font-size: 1.5rem; margin-bottom: 4px; }
        .bench-hero p { opacity: 0.75; font-size: 0.9rem; }
        .bench-form { display: grid; grid-template-columns: 2fr 1fr 1fr 1fr 1fr auto; gap: 12px; align-items: end; margin-bottom: 20px; }
        .bench-form label { display: block; font-size: 0.8rem; color: #64748b; margin-bottom: 4px; }
        .bench-form input, .bench-form select { width: 100%; padding: 9px 12px; border: 1px solid #e2e8f0; border-radius: 8px; font-size: 0.9rem; box-sizing: border-box; }
        .preset-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; margin-bottom: 20px; }
        .preset-card { border: 2px solid #e2e8f0; border-radius: 10px; padding: 12px 14px; cursor: pointer; transition: all .15s; background: #fff; }
        .preset-card:has(input:checked) { border-color: #6366f1; background: #eef2ff; }
        .preset-card b { display: block; color: #4338ca; margin-bottom: 3px; }
        .preset-card span { font-size: 0.78rem; color: #64748b; line-height: 1.4; display: block; }
        .preset-card input { display: none; }
        .bench-table { width: 100%; border-collapse: collapse; }
        .bench-table th, .bench-table td { padding: 10px 12px; text-align: left; border-bottom: 1px solid #f1f5f9; font-size: 0.88rem; }
        .bench-table th { font-size: 0.75rem; color: #94a3b8; text-transform: uppercase; }
        .good { color: #16a34a; font-weight: 700; }
        .bad { color: #dc2626; font-weight: 700; }
        .warn { color: #d97706; font-weight: 700; }
        .badge { display: inline-block; padding: 2px 10px; border-radius: 999px; font-size: 0.78rem; font-weight: 700; }
        .badge-a { background: #eef2ff; color: #4338ca; } .badge-b { background: #fdf4ff; color: #a21caf; }
        .badge-c { background: #f0fdfa; color: #0f766e; } .badge-d { background: #fff7ed; color: #c2410c; }
        @media (max-width: 900px) { .bench-form { grid-template-columns: 1fr 1fr; } .preset-grid { grid-template-columns: 1fr 1fr; } }
    </style>
</head>
<body>
<div class="container">
    <div class="topbar">
        <div class="topbar-left"><span class="logo-text">🎓 考研智能刷题平台</span></div>
        <div class="topbar-right">
            <span class="user-welcome">👋 <%= currentUser.getUsername() %></span>
            <a href="dashboard" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">📊 仪表盘</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
        </div>
    </div>

    <div class="bench-hero">
        <h1>🧪 深度出题基准测试</h1>
        <p>同一题目分别用 4 种配置跑深度出题，实测「耗时 + 质检保留率」——在保证质量的同时选出最快配置。结果只做测量，不入题库。</p>
    </div>

    <% if (benchMsg != null) { %>
    <div class="panel" style="background:#fef2f2;border-left:4px solid #dc2626;margin-bottom:16px;">
        <p style="color:#b91c1c;">⚠️ <%= benchMsg %></p>
    </div>
    <% } %>

    <div class="panel">
        <h3>⚙️ 测试参数</h3>
        <% if (running) { %>
        <p style="color:#d97706;font-weight:600;">⏳ 有一组测试正在运行中（深度模式每组约 1.5~3 分钟），完成后自动回到本页…</p>
        <% } %>
        <form method="post" action="ai-benchmark" onsubmit="return beforeRun();">
            <div class="preset-grid">
                <% for (String[] p : AIService.BENCH_PRESETS) { %>
                <label class="preset-card">
                    <input type="radio" name="preset" value="<%= p[0] %>" <%= "A".equals(p[0]) ? "checked" : "" %>>
                    <b>配置 <%= p[0] %></b>
                    <span><%= p[1] %></span>
                </label>
                <% } %>
            </div>
            <div class="bench-form">
                <div>
                    <label>知识点主题</label>
                    <input type="text" name="topic" value="高等数学-中值定理" required>
                </div>
                <div>
                    <label>难度</label>
                    <select name="difficulty">
                        <option value="1">简单</option>
                        <option value="2" selected>中等</option>
                        <option value="3">困难</option>
                    </select>
                </div>
                <div>
                    <label>题型</label>
                    <select name="type">
                        <option value="1" selected>单选</option>
                        <option value="2">判断</option>
                        <option value="3">填空</option>
                        <option value="4">多选</option>
                    </select>
                </div>
                <div>
                    <label>题量（≤5）</label>
                    <input type="number" name="count" value="2" min="1" max="5">
                </div>
                <div>&nbsp;</div>
                <div>
                    <button type="submit" class="btn-auth btn-login" id="benchBtn" style="background:#6366f1;border:none;padding:10px 22px;">▶ 运行</button>
                </div>
            </div>
        </form>
        <p style="font-size:0.8rem;color:#94a3b8;">提示：深度配置单组约 1.5~3 分钟。建议题量填 2、先用同一主题把 4 组各跑一遍（约 10 分钟），对比「保留率接近 100% 且总耗时最短」的组。</p>
    </div>

    <div class="panel">
        <h3>📏 测试结果
            <% if (results != null && !results.isEmpty()) { %>
            <form method="post" action="ai-benchmark" style="display:inline;float:right;"
                  onsubmit="return confirm('清空全部测试结果？')">
                <input type="hidden" name="action" value="clear">
                <button type="submit" style="background:none;border:1px solid #e2e8f0;border-radius:6px;padding:4px 12px;color:#94a3b8;cursor:pointer;">清空</button>
            </form>
            <% } %>
        </h3>
        <% if (results == null || results.isEmpty()) { %>
        <p style="color:#94a3b8;text-align:center;padding:24px;">还没有测试记录。选好配置点「运行」开始第一组。</p>
        <% } else { %>
        <table class="bench-table">
            <thead>
                <tr>
                    <th>时间</th><th>配置</th><th>出题耗时</th><th>质检耗时</th><th>总耗时</th>
                    <th>产出/要求</th><th>结构有效</th><th>质检保留</th><th>状态</th>
                </tr>
            </thead>
            <tbody>
                <% for (AIService.BenchResult r : results) { %>
                <tr>
                    <td style="color:#64748b;font-size:0.82rem;"><%= r.time %></td>
                    <td><span class="badge badge-<%= r.preset.toLowerCase() %>">配置 <%= r.preset %></span></td>
                    <td><strong><%= fmtMs(r.generateMs) %></strong></td>
                    <td><%= fmtMs(r.verifyMs) %></td>
                    <td><strong style="color:<%= r.totalMs > 180000 ? "#dc2626" : (r.totalMs > 90000 ? "#d97706" : "#16a34a") %>;"><%= fmtMs(r.totalMs) %></strong></td>
                    <td><%= r.generated %> / <%= r.requested %></td>
                    <td class="<%= r.localValid >= r.generated ? "good" : "warn" %>"><%= r.localValid %></td>
                    <td class="<%= r.dropped == 0 && r.kept > 0 ? "good" : (r.dropped > 0 ? "bad" : "") %>">
                        <%= r.kept %><%= r.dropped > 0 ? " (弃" + r.dropped + ")" : "" %>
                    </td>
                    <td>
                        <% if (r.error != null) { %>
                            <span class="bad" title="<%= r.error %>">✗ 失败</span>
                        <% } else if (r.dropped == 0 && r.kept == r.requested) { %>
                            <span class="good">✓ 全对保留</span>
                        <% } else if (r.dropped > 0) { %>
                            <span class="warn">△ 有硬伤被弃</span>
                        <% } else { %>
                            <span>－</span>
                        <% } %>
                    </td>
                </tr>
                <% } %>
            </tbody>
        </table>
        <div style="margin-top:14px;padding:12px 16px;background:#f8fafc;border-radius:8px;font-size:0.85rem;color:#475569;line-height:1.7;">
            <b>怎么选：</b>「质检保留 = 产出且无弃题」说明该配置质量过关；在质量过关的组里选<b>总耗时最短</b>的。
            若配置 C（紧凑）出现产出 &lt; 要求或解析被截断，说明 16384 token 不够，退回 A。
            跑完把结果发我，我来把胜出配置固化成线上默认值。
        </div>
        <% } %>
    </div>

    <div class="footer"><p>考研智能刷题平台 v3.0 | 基准测试工具（仅测量，不入库）</p></div>
</div>

<script>
function beforeRun() {
    var btn = document.getElementById('benchBtn');
    btn.disabled = true;
    btn.textContent = '⏳ 运行中…';
    return true;
}
</script>
<%@ include file="theme.jsp" %>
</body>
</html>
