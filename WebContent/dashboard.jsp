<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ page import="com.exam.model.*, com.exam.dao.*, com.exam.util.CsrfUtil, com.exam.service.SalaryVisualizer, java.util.*" %>
<%
    User currentUser = (User) session.getAttribute("user");
    if (currentUser == null) {
        response.sendRedirect(request.getContextPath() + "/user?action=login");
        return;
    }
    // 梦想愿景墙/年薪功能仅 Bai&Feng 账户可见
    boolean canSeeDream = "Bai&Feng".equals(currentUser.getUsername());

    LearningGoal activeGoal = (LearningGoal) request.getAttribute("activeGoal");
    List<Subject> subjects = (List<Subject>) request.getAttribute("subjects");
    Boolean checkedInToday = (Boolean) request.getAttribute("checkedInToday");
    Integer streak = (Integer) request.getAttribute("streak");
    Integer totalQuestions = (Integer) request.getAttribute("totalQuestions");
    String accuracy = (String) request.getAttribute("accuracy");
    Integer wrongCount = (Integer) request.getAttribute("wrongCount");
    List<Score> recentScores = (List<Score>) request.getAttribute("recentScores");
    List<String> checkinDates = (List<String>) request.getAttribute("checkinDates");
    List<UserProgress> progressList = (List<UserProgress>) request.getAttribute("progressList");
    List<UserProgress> weakCategories = (List<UserProgress>) request.getAttribute("weakCategories");
    List<DailyTask> todayTasks = (List<DailyTask>) request.getAttribute("todayTasks");

    if (streak == null) streak = 0;
    if (todayTasks == null) todayTasks = new ArrayList<>();
    // 统计今日任务完成科数（达标 = doneCount >= targetCount），角标显示「完成/总数」
    int todayTaskRemaining = 0;
    for (DailyTask t : todayTasks) {
        if (t.getDoneCount() < t.getTargetCount()) todayTaskRemaining++;
    }
    int todayTaskDone = todayTasks.size() - todayTaskRemaining;
    if (totalQuestions == null) totalQuestions = 0;
    if (accuracy == null) accuracy = "0.0";
    if (wrongCount == null) wrongCount = 0;
    if (checkinDates == null) checkinDates = new ArrayList<>();

    long daysRemaining = activeGoal != null ? activeGoal.getDaysRemaining() : -1;

    int checkinCount = checkinDates != null ? checkinDates.size() : 0;

    // ===== 梦想愿景墙数据 =====
    DreamProfile dream = (DreamProfile) request.getAttribute("dream");
    Integer totalCorrectAttr = (Integer) request.getAttribute("totalCorrect");
    int totalCorrect = totalCorrectAttr != null ? totalCorrectAttr : 0;

    String dreamSchool = (dream != null && dream.getTargetSchool() != null) ? dream.getTargetSchool().trim() : "";
    String dreamMajor = (dream != null && dream.getTargetMajor() != null) ? dream.getTargetMajor().trim() : "";
    String dreamMotivation = (dream != null && dream.getMotivation() != null) ? dream.getMotivation().trim() : "";
    int dreamSalary = dream != null ? dream.getTargetSalary() : 0;
    int dreamScore = dream != null ? dream.getTargetScore() : 0;

    // 背景图：自定义URL / 内置场景 / 默认图书馆
    String ci = (dream != null && dream.getCampusImage() != null) ? dream.getCampusImage().trim() : "";
    String dreamBg;
    if (!ci.isEmpty() && !ci.startsWith("builtin:")) {
        dreamBg = "background-image:url('" + ci + "')";
    } else {
        String scene = ci.startsWith("builtin:") ? ci.substring("builtin:".length()) : "library";
        dreamBg = "background-image:url('images/campus/" + scene + ".svg')";
    }

    boolean hasDream = !dreamSchool.isEmpty() || dreamSalary > 0 || dreamScore > 0;

    // 年薪展示：元 → 万
    String salaryShow = "";
    if (dreamSalary > 0) {
        double w = dreamSalary / 10000.0;
        salaryShow = (w % 1 == 0) ? String.valueOf((int) w) : String.format("%.1f", w);
    }

    // 价值换算：已为未来年薪累计 +¥X（激励估算）
    long earnedYuan = dreamSalary > 0 ? (long) totalCorrect * dreamSalary / 2000 : 0;
    String earnedShow = earnedYuan >= 10000 ? String.format("%.1f万", earnedYuan / 10000.0) : String.valueOf(earnedYuan);

    // 每日一句走心鸡汤
    String dailyQuote = (String) request.getAttribute("dailyQuote");
    if (dailyQuote == null || dailyQuote.isEmpty()) dailyQuote = "你终将上岸，阳光万里。";

    // 年薪具象化：年度座驾车池 + 商品池序列化成 JS（前端每次点击随机抽）
    StringBuilder carsJs = new StringBuilder("[");
    for (int i = 0; i < SalaryVisualizer.CARS.length; i++) {
        SalaryVisualizer.Good c = SalaryVisualizer.CARS[i];
        if (i > 0) carsJs.append(",");
        carsJs.append("{n:\"").append(c.name).append("\",p:").append(c.price).append(",u:\"").append(c.url).append("\",d:\"").append(c.dc3d).append("\",i:\"").append(c.img != null ? c.img : "").append("\"}");
    }
    carsJs.append("]");
    StringBuilder goodsJs = new StringBuilder("[");
    for (int i = 0; i < SalaryVisualizer.GOODS_POOL.length; i++) {
        SalaryVisualizer.Good g = SalaryVisualizer.GOODS_POOL[i];
        if (i > 0) goodsJs.append(",");
        goodsJs.append("{e:\"").append(g.emoji).append("\",n:\"").append(g.name).append("\",p:").append(g.price).append(",u:\"").append(g.url).append("\"}");
    }
    goodsJs.append("]");
    long monthlySalary = dreamSalary / 12;

    // 喜欢的车（逗号分隔车名；空=默认全池随机）
    String favRaw = (dream != null && dream.getFavoriteCars() != null) ? dream.getFavoriteCars() : "";
    // 抖音直达链接（用户自己填的账号/视频链接，愿景墙直接跳转、不经搜索页）
    String douyinUrl = (dream != null && dream.getDouyinUrl() != null) ? dream.getDouyinUrl().trim() : "";
    String douyinUrlJs = douyinUrl.replace("\\", "\\\\").replace("'", "\\'").replace("\r", "").replace("\n", "").replace("</", "<\\/");
    String dreamSchoolJs = dreamSchool.replace("\\", "\\\\").replace("'", "\\'").replace("\r", "").replace("\n", "").replace("</", "<\\/");
%>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>学习仪表盘 - 考研智能刷题平台</title>
    <link rel="stylesheet" href="css/style.css?v=99">
    <style>
        body { background: #f8fafc; min-height: 100vh; }
        .container {
            max-width: 1200px;
            margin: 0 auto;
            padding: 0 20px;
        }
        .topbar {
            max-width: 1200px;
            margin-left: auto;
            margin-right: auto;
            padding: 12px 20px;
        }
        .content-wrapper {
            position: relative;
            width: 100%;
            max-width: 1200px;
            margin: 0 auto;
            padding: 0 20px;
        }

        .dash-header {
            background: linear-gradient(135deg, #6366f1, #8b5cf6);
            border-radius: 16px;
            padding: 32px 36px;
            color: #fff;
            margin-bottom: 24px;
            position: relative;
            overflow: hidden;
        }
        .dash-header::after {
            content: '';
            position: absolute;
            top: -50px; right: -50px;
            width: 200px; height: 200px;
            background: rgba(255,255,255,0.08);
            border-radius: 50%;
        }
        .dash-header h1 { font-size: 1.6rem; font-weight: 700; margin-bottom: 6px; position: relative; z-index: 1; }
        .dash-header .goal-info { font-size: 0.95rem; opacity: 0.9; position: relative; z-index: 1; }
        .dash-header .countdown {
            display: inline-block;
            background: rgba(255,255,255,0.2);
            padding: 4px 14px;
            border-radius: 20px;
            font-size: 0.9rem;
            margin-top: 8px;
            position: relative; z-index: 1;
        }
        .dash-header .countdown.urgent { background: rgba(255,200,100,0.35); }

        .stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 24px; }
        .stat-card {
            display: flex; align-items: center; gap: 14px;
            background: #fff;
            border: 1px solid #edf1f7;
            border-radius: 16px;
            padding: 18px 20px;
            box-shadow: 0 1px 2px rgba(15,23,42,0.04), 0 8px 24px -8px rgba(15,23,42,0.10);
            transition: transform 0.2s cubic-bezier(0.4,0,0.2,1), box-shadow 0.2s cubic-bezier(0.4,0,0.2,1);
        }
        .stat-card:hover {
            transform: translateY(-4px);
            box-shadow: 0 4px 10px rgba(15,23,42,0.06), 0 20px 44px -12px rgba(15,23,42,0.16);
        }
        .stat-icon {
            width: 48px; height: 48px; border-radius: 14px;
            display: flex; align-items: center; justify-content: center;
            font-size: 1.45rem; flex-shrink: 0;
            box-shadow: inset 0 1px 0 rgba(255,255,255,0.5), 0 6px 14px -4px rgba(0,0,0,0.25);
        }
        .stat-info .stat-num { font-size: 1.7rem; font-weight: 800; letter-spacing: -0.5px; line-height: 1; color: #1e293b; }
        .stat-info .stat-label { font-size: 0.8rem; color: #64748b; margin-top: 5px; }
        .stat-blue   .stat-icon { background: linear-gradient(135deg, #818cf8, #6366f1); }
        .stat-blue   .stat-num { color: #4f46e5; }
        .stat-green  .stat-icon { background: linear-gradient(135deg, #34d399, #10b981); }
        .stat-green  .stat-num { color: #059669; }
        .stat-orange .stat-icon { background: linear-gradient(135deg, #fbbf24, #f59e0b); }
        .stat-orange .stat-num { color: #d97706; }
        .stat-red    .stat-icon { background: linear-gradient(135deg, #f87171, #ef4444); }
        .stat-red    .stat-num { color: #dc2626; }

        .quick-actions { display: flex; gap: 12px; margin-bottom: 24px; }
        .quick-btn {
            display: inline-flex; align-items: center; gap: 6px;
            padding: 10px 20px;
            border-radius: 12px;
            font-size: 0.95rem; font-weight: 600;
            text-decoration: none;
            transition: all 0.2s cubic-bezier(0.4,0,0.2,1);
        }
        .quick-btn-primary   { background: linear-gradient(135deg, #6366f1, #7c3aed); color: #fff; box-shadow: 0 4px 12px -4px rgba(99,102,241,0.5); }
        .quick-btn-primary:hover { background: linear-gradient(135deg, #4f46e5, #6d28d9); transform: translateY(-2px); box-shadow: 0 8px 20px -6px rgba(99,102,241,0.6); }
        .quick-btn-secondary { background: #f1f5f9; color: #475569; border: 1px solid #eef2f7; }
        .quick-btn-secondary:hover { background: #e2e8f0; }
        .quick-btn-accent    { background: #fef3c7; color: #92400e; border: 1px solid #fde68a; }
        .quick-btn-accent:hover { background: #fde68a; }

        .quick-actions .quick-btn {
            flex: 1;
            justify-content: center;
            text-align: center;
            padding: 10px 16px;
        }

        
        /* 设置弹窗 */
        .settings-overlay {
            display: none;
            position: fixed;
            top: 0;
            left: 0;
            width: 100%;
            height: 100%;
            background: rgba(0,0,0,0.4);
            z-index: 9999;
            align-items: center;
            justify-content: center;
        }
        .settings-modal {
            background: #fff;
            border-radius: 16px;
            width: 340px;
            box-shadow: 0 8px 40px rgba(0,0,0,0.2);
            overflow: hidden;
        }
        .settings-head {
            display: flex;
            align-items: center;
            justify-content: space-between;
            padding: 20px 24px;
            border-bottom: 1px solid #f1f5f9;
        }
        .settings-head span {
            font-size: 1.1rem;
            font-weight: 700;
            color: #1e293b;
        }
        .settings-close {
            width: 32px;
            height: 32px;
            border: none;
            background: #f1f5f9;
            border-radius: 8px;
            cursor: pointer;
            font-size: 1.2rem;
            color: #64748b;
            transition: all 0.2s;
        }
        .settings-close:hover {
            background: #e2e8f0;
            color: #475569;
        }
        .settings-body {
            padding: 24px;
        }
        .settings-row {
            display: flex;
            align-items: center;
            justify-content: space-between;
            margin-bottom: 20px;
        }
        .settings-row:last-child {
            margin-bottom: 0;
        }
        .settings-label {
            font-size: 0.95rem;
            font-weight: 600;
            color: #374151;
        }
        .settings-options {
            display: flex;
            gap: 8px;
        }
        .adv-btn {
            padding: 8px 16px;
            border: 2px solid #e5e7eb;
            border-radius: 10px;
            background: #fff;
            color: #6b7280;
            font-size: 0.9rem;
            font-weight: 500;
            cursor: pointer;
            transition: all 0.2s;
        }
        .adv-btn:hover {
            border-color: #6366f1;
            color: #4f46e5;
        }
        .adv-btn.active {
            background: #6366f1;
            border-color: #6366f1;
            color: #fff;
        }

        .two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 24px; margin-bottom: 24px; }
        .panel {
            background: #fff;
            border: 1px solid #edf1f7;
            border-radius: 16px;
            padding: 24px;
            box-shadow: 0 1px 2px rgba(15,23,42,0.04), 0 8px 24px -8px rgba(15,23,42,0.10);
        }
        .panel h3 { font-size: 1.05rem; font-weight: 700; margin-bottom: 16px; color: #1e293b; }

        /* 学习进度：科目行卡片 */
        .subject-item {
            display: flex; align-items: center; gap: 10px;
            padding: 8px 10px; margin-bottom: 4px;
            border-radius: 10px;
            transition: background 0.15s ease;
        }
        .subject-item:hover { background: #f8fafc; }
        .subject-item .sub-icon {
            width: 34px; height: 34px; flex-shrink: 0;
            display: flex; align-items: center; justify-content: center;
            font-size: 1.05rem; border-radius: 9px;
            background: #eef2ff;
        }
        .subject-item .sub-name { flex: 1; font-size: 0.9rem; font-weight: 600; color: #1e293b; }
        .subject-item .sub-bar {
            width: 110px; height: 7px;
            background: #eef2f7; border-radius: 999px; overflow: hidden;
            box-shadow: inset 0 1px 2px rgba(15,23,42,0.06);
        }
        .subject-item .sub-bar-fill {
            height: 100%; border-radius: 999px;
            background: linear-gradient(90deg, #6366f1, #8b5cf6);
            box-shadow: inset 0 -1px 0 rgba(0,0,0,0.08);
        }
        .subj-stat { font-size: 0.75rem; color: #64748b; min-width: 56px; text-align: right; font-variant-numeric: tabular-nums; white-space: nowrap; }
        .subj-link { font-size: 0.78rem; color: #6366f1; text-decoration: none; font-weight: 600; white-space: nowrap; }
        .subj-link:hover { color: #4f46e5; }

        /* 分组折叠头 */
        .subject-group { margin-bottom: 4px; }
        .subject-group-header {
            display: flex; align-items: center; gap: 10px;
            padding: 9px 10px; border-radius: 10px;
            transition: background 0.15s ease;
        }
        .subject-group-header:hover { background: #f8fafc; }
        .subject-group-header .sub-icon {
            width: 34px; height: 34px; flex-shrink: 0;
            display: flex; align-items: center; justify-content: center;
            font-size: 1.05rem; border-radius: 9px; background: #ede9fe;
        }
        .subject-group-header .group-name { font-weight: 700; font-size: 0.95rem; flex: 1; color: #1e293b; }
        .subject-group-header .sub-bar { width: 80px; height: 7px; background: #eef2f7; border-radius: 999px; overflow: hidden; }
        .subject-group-header .sub-bar-fill { height: 100%; border-radius: 999px; background: linear-gradient(90deg, #a78bfa, #8b5cf6); }
        .group-arrow { transition: transform 0.2s; font-size: 0.7rem; color: #94a3b8; }

        /* 知识点标签 */
        .kp-tag {
            text-decoration: none; display: inline-block;
            padding: 3px 11px; background: #f1f5f9; border-radius: 999px;
            font-size: 0.72rem; color: #475569;
            border: 1px solid #eef2f7;
            transition: all 0.15s;
        }
        .kp-tag:hover { background: #eef2ff; color: #4f46e5; border-color: #c7d2fe; }

        /* 最近记录 */
        .score-row {
            display: flex; align-items: center;
            padding: 10px 12px; border-radius: 10px;
            font-size: 0.9rem; margin-bottom: 2px;
            transition: background 0.15s ease;
        }
        .score-row:hover { background: #f8fafc; }
        .record-time { color: #94a3b8; font-size: 0.78rem; font-variant-numeric: tabular-nums; white-space: nowrap; }
        .record-name { flex: 1; margin: 0 12px; font-weight: 600; color: #334155; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
        .score-badge {
            padding: 3px 12px; border-radius: 999px;
            font-size: 0.82rem; font-weight: 700;
            box-shadow: inset 0 1px 0 rgba(255,255,255,0.5);
        }
        .score-badge-good { background: #dcfce7; color: #16a34a; }
        .score-badge-ok   { background: #fef3c7; color: #b45309; }
        .score-badge-bad  { background: #fee2e2; color: #dc2626; }

        /* 薄弱知识点 */
        .weak-item {
            padding: 12px 14px; border-radius: 12px;
            background: linear-gradient(135deg, #fef2f2, #fff7ed);
            border: 1px solid #fee2e2;
            margin-bottom: 8px;
        }
        .weak-top { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
        .weak-name { font-weight: 700; font-size: 0.9rem; color: #1e293b; }
        .weak-acc { font-weight: 800; font-size: 1.05rem; color: #dc2626; }
        .weak-bar { height: 6px; background: #fee2e2; border-radius: 999px; overflow: hidden; }
        .weak-fill { height: 100%; border-radius: 999px; background: linear-gradient(90deg, #f87171, #f59e0b); }
        .weak-bottom { display: flex; justify-content: space-between; align-items: center; margin-top: 8px; }
        .weak-stat { font-size: 0.78rem; color: #b45309; }
        .weak-link { font-size: 0.8rem; color: #dc2626; text-decoration: none; font-weight: 600; }
        .weak-link:hover { color: #b91c1c; }

        .empty-hint { text-align: center; color: #94a3b8; padding: 24px; font-size: 0.9rem; }

        /* 数据可视化：环形图 */
        .donut {
            --p: 0%;
            width: 64px; height: 64px; border-radius: 50%;
            background: conic-gradient(#22c55e var(--p), #eef2f7 0);
            display: flex; align-items: center; justify-content: center;
            position: relative; flex-shrink: 0;
        }
        .donut::before {
            content: ''; position: absolute;
            width: 46px; height: 46px; border-radius: 50%;
            background: #fff;
        }
        .donut-val {
            position: relative; z-index: 1;
            font-size: 0.9rem; font-weight: 800; color: #16a34a;
        }
        .mini-donut {
            --p: 0%;
            width: 40px; height: 40px; border-radius: 50%;
            background: conic-gradient(#6366f1 var(--p), #eef2f7 0);
            display: flex; align-items: center; justify-content: center;
            position: relative; flex-shrink: 0;
        }
        .mini-donut::before {
            content: ''; position: absolute;
            width: 30px; height: 30px; border-radius: 50%;
            background: #fff;
        }
        .mini-donut span {
            position: relative; z-index: 1;
            font-size: 0.62rem; font-weight: 700; color: #4f46e5;
        }

        /* 右侧悬浮导航：错题本 + 日历 */
        .float-nav-right {
            position: fixed;
            right: max(12px, calc(50% - 680px));
            top: 50%;
            transform: translateY(-50%);
            display: flex;
            flex-direction: column;
            gap: 14px;
            z-index: 997;
        }
        .float-nav-btn {
            position: relative;
            display: flex;
            flex-direction: column;
            align-items: center;
            justify-content: center;
            gap: 2px;
            width: 58px;
            height: 150px;
            border-radius: 16px;
            text-decoration: none;
            color: #fff;
            font-size: 1.35rem;
            line-height: 1;
            box-shadow: 0 6px 18px rgba(0,0,0,0.16);
            transition: transform 0.2s, box-shadow 0.2s;
        }
        .float-nav-btn span { font-size: 0.68rem; font-weight: 700; letter-spacing: 0.5px; }
        .float-nav-btn:hover { transform: translateY(-3px); box-shadow: 0 10px 26px rgba(0,0,0,0.22); }
        .float-nav-wrong { background: linear-gradient(135deg, #6366f1, #7c3aed); }
        .float-nav-calendar { background: linear-gradient(135deg, #6366f1, #7c3aed); }
        .float-nav-badge {
            position: absolute;
            top: -6px;
            right: -6px;
            min-width: 20px;
            height: 20px;
            padding: 0 5px;
            border-radius: 999px;
            background: #ef4444;
            color: #fff;
            font-size: 0.72rem;
            font-style: normal;
            font-weight: 700;
            line-height: 20px;
            text-align: center;
            border: 2px solid #fff;
        }

        /* ===== 梦想愿景墙 ===== */
        .vision-wall {
            position: relative;
            border-radius: 20px;
            padding: 36px 40px;
            color: #fff;
            margin-bottom: 24px;
            background-size: cover;
            background-position: center;
            background-color: #4f46e5;
            overflow: hidden;
            box-shadow: 0 8px 30px -10px rgba(30,27,75,0.5);
        }
        .vision-overlay {
            position: absolute; top: 0; left: 0; right: 0; bottom: 0;
            background: linear-gradient(120deg, rgba(15,23,42,0.82) 0%, rgba(30,27,75,0.55) 45%, rgba(15,23,42,0.32) 100%);
            z-index: 0;
        }
        .vision-content { position: relative; z-index: 1; }
        .vision-top { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; }
        .vision-school h1 {
            font-size: 1.8rem; font-weight: 800; margin: 0;
            letter-spacing: 0.5px; text-shadow: 0 2px 10px rgba(0,0,0,0.3);
        }
        .vision-major { font-size: 1.05rem; font-weight: 600; opacity: 0.9; }
        .vision-motto { margin-top: 8px; font-size: 0.98rem; opacity: 0.92; font-style: italic; max-width: 560px; }
        .vision-edit {
            flex-shrink: 0; text-decoration: none; color: #fff;
            padding: 9px 18px; border-radius: 999px;
            background: rgba(255,255,255,0.18); border: 1px solid rgba(255,255,255,0.3);
            font-size: 0.9rem; font-weight: 600; backdrop-filter: blur(4px);
            transition: background 0.2s, transform 0.2s;
        }
        .vision-edit:hover { background: rgba(255,255,255,0.3); transform: translateY(-2px); }
        .vision-cards { display: grid; grid-template-columns: repeat(3, 1fr); gap: 14px; margin-top: 24px; }
        .vision-card {
            background: rgba(255,255,255,0.14);
            border: 1px solid rgba(255,255,255,0.22);
            border-radius: 14px; padding: 14px 16px;
            backdrop-filter: blur(6px);
        }
        .v-label { display: block; font-size: 0.78rem; opacity: 0.85; margin-bottom: 6px; }
        .v-num { font-size: 1.5rem; font-weight: 800; letter-spacing: -0.5px; }
        .v-num em { font-style: normal; font-size: 0.85rem; font-weight: 600; opacity: 0.85; margin-left: 3px; }
        .vision-earn {
            margin-top: 18px; display: inline-block;
            background: linear-gradient(135deg, rgba(251,191,36,0.25), rgba(245,158,11,0.16));
            border: 1px solid rgba(251,191,36,0.45);
            padding: 8px 18px; border-radius: 999px;
            font-size: 0.95rem;
        }
        .vision-earn b { font-size: 1.1rem; }
        .vision-earn span { font-size: 0.75rem; opacity: 0.8; margin-left: 6px; }

        /* 年薪具象化：把抽象年薪翻译成有画面感的商品 */
        .salary-toggle {
            margin-top: 18px;
            width: 100%;
            padding: 13px 18px;
            background: linear-gradient(135deg, #fbbf24, #f59e0b);
            border: none;
            border-radius: 12px;
            color: #1f2937;
            font-size: 0.98rem;
            font-weight: 700;
            cursor: pointer;
            transition: transform 0.15s, box-shadow 0.15s;
            box-shadow: 0 6px 18px rgba(245,158,11,0.35);
        }
        .salary-toggle:hover { transform: translateY(-2px); box-shadow: 0 10px 22px rgba(245,158,11,0.45); }
        .salary-toggle .st-icon { margin-right: 4px; }
        .salary-viz {
            margin-top: 18px;
            padding: 16px 18px;
            background: rgba(0,0,0,0.30);
            border: 1px solid rgba(255,255,255,0.16);
            border-radius: 14px;
            backdrop-filter: blur(6px);
        }
        .salary-headline { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; margin-bottom: 12px; }
        .salary-big { font-size: 1.7rem; font-weight: 800; color: #fbbf24; letter-spacing: -0.5px; }
        .salary-unit { font-size: 0.9rem; font-weight: 600; opacity: 0.85; margin-left: 2px; }
        .salary-eq { font-size: 0.88rem; opacity: 0.92; }
        .salary-car {
            background: linear-gradient(135deg, rgba(251,191,36,0.22), rgba(245,158,11,0.12));
            border: 1px solid rgba(251,191,36,0.45);
            border-radius: 12px; margin-bottom: 12px;
            transition: transform 0.15s, border-color 0.15s;
        }
        .salary-car:hover { transform: translateY(-2px); border-color: #fbbf24; }
        .salary-car .car-link { display: flex; align-items: center; gap: 14px; padding: 10px 16px; text-decoration: none; color: inherit; }
        .salary-car .car-img { width: 150px; height: auto; border-radius: 8px; filter: drop-shadow(0 4px 10px rgba(0,0,0,0.35)); }
        .salary-car .car-text { display: flex; flex-direction: column; gap: 2px; font-weight: 700; font-size: 0.98rem; }
        .salary-car .car-text b { color: #fbbf24; font-size: 1.15rem; }
        .salary-car .car-note { font-size: 0.78rem; opacity: 0.85; }
        .salary-car .car-actions { display: flex; gap: 8px; padding: 0 16px 12px; }
        .salary-car .car-btn {
            flex: 1; text-align: center; padding: 8px 0; border-radius: 8px;
            font-size: 0.85rem; font-weight: 700; text-decoration: none; color: #fff;
            background: rgba(255,255,255,0.12); border: 1px solid rgba(255,255,255,0.22);
            transition: background 0.15s, transform 0.15s;
        }
        .salary-car .car-btn:hover { background: rgba(255,255,255,0.2); transform: translateY(-1px); }
        .salary-car .car-btn-3d { background: linear-gradient(135deg, #6366f1, #8b5cf6); border-color: transparent; }
        .salary-car .car-btn-3d:hover { filter: brightness(1.1); }
        .goods-grid { display: grid; grid-template-columns: repeat(2, 1fr); gap: 8px; }
        .goods-item {
            display: flex; align-items: center; gap: 6px;
            background: rgba(255,255,255,0.10);
            border-radius: 10px; padding: 8px 12px;
            font-size: 0.8rem;
        }
        .goods-item .g-emoji { font-size: 1.1rem; }
        .goods-item .g-name { flex: 1; opacity: 0.9; }
        .goods-item .g-count { color: #fbbf24; font-size: 0.95rem; font-weight: 800; }
        .goods-item .g-link { color: inherit; text-decoration: none; }
        .goods-item .g-link:hover { color: #fbbf24; text-decoration: underline; }
        .vision-earn2 { margin-top: 12px; font-size: 0.85rem; }
        .vision-earn2 b { color: #fbbf24; font-size: 1rem; }

        /* 离这辆车还有多远 —— 进度条 */
        .car-progress { margin-top: 12px; padding: 10px 12px; background: rgba(255,255,255,0.08); border-radius: 10px; }
        .car-progress .cp-head { font-size: 0.85rem; margin-bottom: 8px; }
        .car-progress .cp-head b { color: #fbbf24; font-size: 1rem; }
        .car-progress .cp-bar { height: 10px; border-radius: 999px; background: rgba(255,255,255,0.15); overflow: hidden; }
        .car-progress .cp-fill { height: 100%; width: 0; background: linear-gradient(90deg, #fbbf24, #f59e0b); border-radius: 999px; transition: width 0.5s ease; }
        .car-progress .cp-sub { font-size: 0.75rem; opacity: 0.85; margin-top: 6px; }

        /* 看别人开它的样子 —— 抖音视频灵感（提车 / 上高速 / 试驾 / 内饰） */
        .video-block { margin-top: 12px; padding: 12px 14px; background: rgba(255,255,255,0.07); border: 1px solid rgba(255,255,255,0.14); border-radius: 12px; }
        .video-title { font-size: 0.85rem; font-weight: 700; margin-bottom: 10px; opacity: 0.95; }
        .video-chips { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; }
        .video-chip {
            display: flex; flex-direction: column; align-items: center; gap: 3px;
            padding: 10px 6px; border-radius: 10px; text-decoration: none; color: #fff;
            background: rgba(255,255,255,0.10); border: 1px solid rgba(255,255,255,0.16);
            font-size: 0.78rem; font-weight: 600; transition: transform 0.15s, background 0.15s;
        }
        .video-chip:hover { transform: translateY(-2px); background: rgba(255,255,255,0.18); }
        .video-chip .v-emoji { font-size: 1.2rem; }
        .video-chip .v-arrow { font-size: 0.7rem; opacity: 0.7; }
        .video-fallback { margin-top: 10px; font-size: 0.74rem; opacity: 0.8; }
        .video-fallback a { color: #fbbf24; text-decoration: none; }
        .video-fallback a:hover { text-decoration: underline; }
        .video-direct { margin-bottom: 10px; }
        .video-direct-link {
            display: block; text-align: center; padding: 10px 12px; border-radius: 10px;
            text-decoration: none; color: #1f2937; font-weight: 700; font-size: 0.85rem;
            background: linear-gradient(135deg, #fbbf24, #f59e0b);
        }
        .video-direct-link:hover { filter: brightness(1.06); }

        /* 上岸幻想时刻（愿景墙展示） */
        .vision-moment {
            display: inline-block; margin-top: 16px; padding: 8px 18px;
            background: rgba(255,255,255,0.14); border: 1px solid rgba(255,255,255,0.25);
            border-radius: 999px; font-size: 0.88rem; color: #fff;
            backdrop-filter: blur(4px); max-width: 92%;
        }

        @media (max-width: 768px) {
            .stat-grid { grid-template-columns: repeat(2, 1fr); }
            .vision-cards { grid-template-columns: 1fr; }
            .video-chips { grid-template-columns: repeat(2, 1fr); }
            .two-col { grid-template-columns: 1fr; }
            .float-nav-right { right: 12px; gap: 10px; }
            .float-nav-btn { width: 50px; height: 50px; font-size: 1.15rem; }
        }
    </style>
</head>
<body>
    <div class="topbar">
        <div class="topbar-left">
            <span class="logo-text">🎓 考研智能刷题平台</span>
        </div>
        <div class="topbar-right">
            <span class="user-welcome">👋 <%= currentUser.getUsername() %></span>
            <a href="./?browse=1" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">🏠 首页</a>
            <a href="goals" class="btn-auth btn-login" style="background:#f1f5f9;color:#475569;">🎯 我的目标</a>
            <a href="user?action=logout" class="btn-auth btn-logout">🚪 退出</a>
            <button class="btn-settings" onclick="openSettings()" title="高级设置">⚙️</button>
        </div>
    </div>



    <div class="content-wrapper">
        <!-- 梦想愿景墙 -->
        <div class="vision-wall" style="<%= dreamBg %>">
            <div class="vision-overlay"></div>
            <div class="vision-content">
                <div class="vision-top">
                    <div class="vision-school">
                        <% if (!dreamSchool.isEmpty()) { %>
                            <h1>🎓 <%= dreamSchool %><% if (!dreamMajor.isEmpty()) { %><span class="vision-major"> · <%= dreamMajor %></span><% } %></h1>
                        <% } else { %>
                            <h1>🎓 你的目标院校</h1>
                        <% } %>
                        <div class="vision-motto"><%= dreamMotivation.isEmpty() ? dailyQuote : dreamMotivation %></div>
                    </div>
                    <a href="dream" class="vision-edit"><%= hasDream ? "✏️ 编辑梦想" : "✏️ 填写梦想" %></a>
                </div>

                <div class="vision-cards">
                    <div class="vision-card">
                        <span class="v-label">目标毕业年薪</span>
                        <span class="v-num"><%= salaryShow.isEmpty() ? "--" : "¥" + salaryShow + "<em>万/年</em>" %></span>
                    </div>
                    <div class="vision-card">
                        <span class="v-label">目标分数线</span>
                        <span class="v-num"><%= dreamScore > 0 ? dreamScore + "<em>分</em>" : "--" %></span>
                    </div>
                    <div class="vision-card">
                        <span class="v-label">距离上岸</span>
                        <span class="v-num"><%= daysRemaining >= 0 ? daysRemaining + "<em>天</em>" : "--" %></span>
                    </div>
                </div>

                <% String dreamMoment = (String) request.getAttribute("dreamMoment");
                   if (dreamMoment != null && !dreamMoment.trim().isEmpty()) { %>
                <div class="vision-moment">💭 <%= dreamMoment.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") %></div>
                <% } %>

                <% if (!dreamSchool.isEmpty()) { %>
                <div class="video-block school-video">
                    <div class="video-title">🎓 看看别人收到「<%= dreamSchool %>」录取通知书的样子，下一个就是你</div>
                    <div class="video-chips" id="schoolVideoChips"></div>
                    <div class="video-fallback" id="schoolVideoFallback"></div>
                </div>
                <% } %>

                <% if (dreamSalary > 0 && canSeeDream) { /* 年薪具象化（买车/看车视频/商品）仅 Bai&Feng 可见 */ %>
                <button type="button" class="salary-toggle" onclick="toggleSalaryViz()">
                    <span class="st-icon">🎁</span><span id="salaryToggleText">点开看看，以后能得到什么</span>
                </button>
                <div class="salary-viz" id="salaryViz" style="display:none;">
                    <div class="salary-car">
                        <div class="car-link">
                            <img class="car-img" id="carImg" src="images/goods/su7.svg" alt="年度座驾">
                            <div class="car-text">
                                <b id="carName"></b>
                                <span class="car-note" id="carNote"></span>
                            </div>
                        </div>
                        <div class="car-actions">
                            <a id="carLink" href="#" target="_blank" rel="noopener" class="car-btn">🏛️ 官网</a>
                            <a id="dc3dLink" href="#" target="_blank" rel="noopener" class="car-btn car-btn-3d">🎮 懂车帝 3D看车</a>
                        </div>
                    </div>
                    <div class="video-block">
                        <div class="video-title">📺 看看别人开它的样子，给自己打点鸡血</div>
                        <div class="video-direct" id="videoDirect" style="display:none;"></div>
                        <div class="video-chips" id="videoChips"></div>
                        <div class="video-fallback" id="videoFallback"></div>
                    </div>
                    <div class="goods-grid" id="goodsGrid"></div>
                    <div class="car-progress">
                        <div class="cp-head">💰 你为这辆车已经攒了 <b id="cpEarned"></b>，还差 <b id="cpLeft"></b></div>
                        <div class="cp-bar"><div class="cp-fill" id="cpFill"></div></div>
                        <div class="cp-sub" id="cpSub"></div>
                    </div>
                </div>
                <% } %>
            </div>
        </div>

    <!-- 统计卡片 -->
    <div class="stat-grid">
        <div class="stat-card stat-blue">
            <div class="stat-icon">📝</div>
            <div class="stat-info">
                <%
                    int realTotal = 0, realCorrect = 0;
                    if (progressList != null) {
                        for (UserProgress p : progressList) { realTotal += p.getTotalDone(); realCorrect += p.getTotalCorrect(); }
                    }
                    int displayTotal = realTotal > 0 ? realTotal : totalQuestions;
                %>
                <div class="stat-num"><%= displayTotal %></div>
                <div class="stat-label">累计刷题</div>
            </div>
        </div>
        <div class="stat-card stat-green">
            <%
                double realAcc = realTotal > 0 ? (realCorrect * 100.0 / realTotal) : Double.parseDouble(accuracy);
            %>
            <div class="donut" style="--p:<%= String.format("%.1f", realAcc) %>%">
                <span class="donut-val"><%= String.format("%.0f", realAcc) %>%</span>
            </div>
            <div class="stat-info">
                <div class="stat-num" style="font-size:1.15rem;">正确率</div>
                <div class="stat-label">累计答题准确度</div>
            </div>
        </div>
        <div class="stat-card stat-orange">
            <div class="stat-icon">🔥</div>
            <div class="stat-info">
                <div class="stat-num"><%= streak %></div>
                <div class="stat-label">连续打卡</div>
            </div>
        </div>
        <div class="stat-card stat-red">
            <div class="stat-icon">📝</div>
            <div class="stat-info">
                <div class="stat-num"><%= wrongCount %></div>
                <div class="stat-label">待复习错题</div>
            </div>
        </div>
    </div>

    <!-- 快捷操作 -->
    <div class="quick-actions">
        <a href="daily" class="quick-btn quick-btn-primary">
            <%= (checkedInToday != null && checkedInToday) ? "✅ 每日一题" : "☀️ 今日打卡" %>
        </a>
        <a href="study-plan" class="quick-btn quick-btn-primary">
            📋 今日任务<% if (todayTasks != null && !todayTasks.isEmpty()) { %><span style="margin-left:6px;font-size:0.8rem;opacity:0.75;">(<%= todayTaskDone + "/" + todayTasks.size() %><%= todayTaskRemaining == 0 ? " ✓" : "" %>)</span><% } %>
        </a>
        <a href="program" class="quick-btn quick-btn-primary" style="background:linear-gradient(135deg,#ec4899,#db2777);box-shadow:0 4px 12px -4px rgba(236,72,153,0.5);">
            💻 编程题
        </a>
    </div>

    <!-- 双栏 -->
    <div class="two-col">
        <!-- 学习进度 — 扁平科目 + 408分组可折叠 -->
        <div class="panel">
            <h3>📊 学习进度</h3>
            <%
                // 过滤掉旧数据里的题型名
                Set<String> typeNames = new HashSet<>(Arrays.asList("单选题","多选题","判断题","填空题","解答题"));
                // 构建 progress map：category → UserProgress
                Map<String, UserProgress> progMap = new LinkedHashMap<>();
                if (progressList != null) {
                    for (UserProgress p : progressList) {
                        if (!typeNames.contains(p.getCategory())) {
                            progMap.put(p.getCategory(), p);
                        }
                    }
                }

                // 用分组数据
                List<Subject> parentSubjects = (List<Subject>) request.getAttribute("parentSubjects");
                Map<Integer, List<Subject>> childMap = (Map<Integer, List<Subject>>) request.getAttribute("childMap");

                if (subjects != null && !subjects.isEmpty()) {
                    // 分离：有子科目的父级 vs 扁平科目
                    int maxDone = 1;
                    for (UserProgress p : progMap.values()) { if (p.getTotalDone() > maxDone) maxDone = p.getTotalDone(); }
                    int barDenom = Math.max(maxDone, 300);  // 进度条分母至少300：考研每科刷题量级是几百题，42题不该显示80%+

                    // 构建 child 查找表
                    Set<Integer> childIds = new HashSet<>();
                    Map<Integer, Subject> parentById = new LinkedHashMap<>();

                    if (parentSubjects != null && childMap != null) {
                        for (Subject p : parentSubjects) {
                            parentById.put(p.getId(), p);
                            List<Subject> children = childMap.get(p.getId());
                            if (children != null) {
                                for (Subject c : children) childIds.add(c.getId());
                            }
                        }
                    }

                    // 先渲染扁平科目（没有子科目的父级 或 无parent_id的旧数据）
                    for (Subject s : subjects) {
                        if (childIds.contains(s.getId())) continue; // 是某父科目的子科目，跳过
                        List<Subject> children = childMap != null ? childMap.get(s.getId()) : null;
                        boolean hasChildren = children != null && !children.isEmpty();

                        if (hasChildren) {
                            // 有子科目 → 折叠组（如408）
                            int groupDone = 0, groupCorrect = 0;
                            for (Subject child : children) {
                                UserProgress prog = progMap.get(child.getName());
                                if (prog != null) { groupDone += prog.getTotalDone(); groupCorrect += prog.getTotalCorrect(); }
                            }
                            int groupPct = groupDone * 100 / barDenom;
                            String groupId = "group_" + s.getId();
                %>
                <div class="subject-group">
                    <div class="subject-group-header" onclick="toggleGroup('<%= groupId %>')" style="cursor:pointer;user-select:none;">
                        <span class="group-arrow" id="<%= groupId %>_arrow">▼</span>
                        <span class="sub-icon"><%= s.getIcon() %></span>
                        <span class="group-name"><%= s.getName() %></span>
                        <span class="subj-stat"><%= groupDone %>题 · <%= Math.min(groupPct, 100) %>%</span>
                        <div class="sub-bar">
                            <div class="sub-bar-fill" style="width:<%= Math.min(groupPct, 100) %>%"></div>
                        </div>
                    </div>
                    <div class="subject-group-body" id="<%= groupId %>" style="padding-left:8px;">
                    <% for (Subject child : children) {
                        UserProgress prog = progMap.get(child.getName());
                        int done = prog != null ? prog.getTotalDone() : 0;
                        int correct = prog != null ? prog.getTotalCorrect() : 0;
                        int pct = done * 100 / barDenom;
                        String kpId = "kp_" + child.getId();
                        Map<Integer, List<KnowledgePoint>> kpMap2 = (Map<Integer, List<KnowledgePoint>>) request.getAttribute("kpMap");
                        List<KnowledgePoint> kps2 = kpMap2 != null ? kpMap2.get(child.getId()) : null;
                    %>
                        <div class="subject-item" style="padding-left:16px;cursor:pointer;" onclick="toggleKP('<%= kpId %>')">
                            <span class="sub-icon"><%= child.getIcon() %></span>
                            <span class="sub-name"><%= child.getName() %></span>
                            <div class="mini-donut" style="--p:<%= Math.min(pct, 100) %>%"><span><%= Math.min(pct, 100) %>%</span></div>
                            <span class="subj-stat"><%= done %>题</span>
                            <a href="aiexam?subjectId=<%= child.getId() %>" onclick="event.stopPropagation()" class="subj-link">刷题 →</a>
                            <% if (kps2 != null && !kps2.isEmpty()) { %>
                            <span class="kp-toggle" id="<%= kpId %>_arrow" style="font-size:0.65rem;color:#94a3b8;margin-left:4px;">▶</span>
                            <% } %>
                        </div>
                        <% if (kps2 != null && !kps2.isEmpty()) { %>
                        <div class="kp-tags" id="<%= kpId %>" style="display:none;padding:4px 0 8px 44px;flex-wrap:wrap;gap:4px;">
                            <% for (KnowledgePoint kp : kps2) { %>
                            <a href="select-topics?topic=<%= java.net.URLEncoder.encode(child.getName() + "：" + kp.getName(), "UTF-8") %>"
                               class="kp-tag" onclick="event.stopPropagation()"><%= kp.getName() %></a>
                            <% } %>
                        </div>
                        <% } %>
                    <% } %>
                    </div>
                </div>
                <%      } else {
                            // 扁平科目
                            UserProgress prog = progMap.get(s.getName());
                            int done = prog != null ? prog.getTotalDone() : 0;
                            int correct = prog != null ? prog.getTotalCorrect() : 0;
                            int pct = done * 100 / barDenom;
                            String kpId = "kp_" + s.getId();
                            Map<Integer, List<KnowledgePoint>> kpMap = (Map<Integer, List<KnowledgePoint>>) request.getAttribute("kpMap");
                            List<KnowledgePoint> kps = kpMap != null ? kpMap.get(s.getId()) : null;
                %>
                <div class="subject-item" style="cursor:pointer;" onclick="toggleKP('<%= kpId %>')">
                    <span class="sub-icon"><%= s.getIcon() %></span>
                    <span class="sub-name"><%= s.getName() %></span>
                    <div class="mini-donut" style="--p:<%= Math.min(pct, 100) %>%"><span><%= Math.min(pct, 100) %>%</span></div>
                    <span class="subj-stat"><%= done %>题</span>
                    <a href="aiexam?subjectId=<%= s.getId() %>" onclick="event.stopPropagation()" class="subj-link">刷题 →</a>
                    <% if (kps != null && !kps.isEmpty()) { %>
                    <span class="kp-toggle" id="<%= kpId %>_arrow" style="font-size:0.65rem;color:#94a3b8;margin-left:4px;">▶</span>
                    <% } %>
                </div>
                <% if (kps != null && !kps.isEmpty()) { %>
                <div class="kp-tags" id="<%= kpId %>" style="display:none;padding:4px 0 8px 36px;flex-wrap:wrap;gap:4px;">
                    <% for (KnowledgePoint kp : kps) { %>
                    <a href="select-topics?topic=<%= java.net.URLEncoder.encode(s.getName() + "：" + kp.getName(), "UTF-8") %>"
                       class="kp-tag" onclick="event.stopPropagation()"><%= kp.getName() %></a>
                    <% } %>
                </div>
                <% } %>
                <%      }
                    }
                } else if (!progMap.isEmpty()) {
                    // 无科目但有进度数据（兼容旧数据）
                    int maxDone = 1;
                    for (UserProgress p : progMap.values()) { if (p.getTotalDone() > maxDone) maxDone = p.getTotalDone(); }
                    int barDenom2 = Math.max(maxDone, 300);  // 与上方保持一致：分母下限300
                    for (UserProgress p : progMap.values()) {
                        int pct = p.getTotalDone() * 100 / barDenom2;
                %>
                <div class="subject-item">
                    <span class="sub-icon">📝</span>
                    <span class="sub-name"><%= p.getCategory() %></span>
                    <div class="mini-donut" style="--p:<%= Math.min(pct, 100) %>%"><span><%= Math.min(pct, 100) %>%</span></div>
                    <span class="subj-stat"><%= p.getTotalDone() %>题 · <%= String.format("%.0f%%", p.getAccuracy() * 100) %></span>
                </div>
                <% }
                } else { %>
                <div class="empty-hint">还没有学习记录，<a href="aiexam">开始刷题</a></div>
            <% } %>
        </div>

        <!-- 薄弱分类 + 最近成绩 -->
        <div class="panel">
            <% if (weakCategories != null && !weakCategories.isEmpty()) { %>
            <h3>🎯 薄弱知识点</h3>
            <div style="margin-bottom:16px;">
                <% for (UserProgress wp : weakCategories) {
                    int acc = (int) Math.round(wp.getAccuracy() * 100);
                %>
                <div class="weak-item">
                    <div class="weak-top">
                        <span class="weak-name"><%= wp.getCategory() %></span>
                        <span class="weak-acc"><%= acc %>%</span>
                    </div>
                    <div class="weak-bar"><div class="weak-fill" style="width:<%= acc %>%"></div></div>
                    <div class="weak-bottom">
                        <span class="weak-stat">正确率 · 答对 <%= wp.getTotalCorrect() %>/<%= wp.getTotalDone() %> 题</span>
                        <a href="aiexam?topic=<%= java.net.URLEncoder.encode(wp.getCategory(), "UTF-8") %>" class="weak-link">专练 →</a>
                    </div>
                </div>
                <% } %>
            </div>
            <hr style="border:none;border-top:1px solid #f1f5f9;margin:16px 0;">
            <% } %>

            <h3>📋 最近记录</h3>
            <% if (recentScores != null && !recentScores.isEmpty()) { %>
                <% for (Score s : recentScores) { %>
                <a href="score?action=detail&id=<%= s.getId() %>" style="text-decoration:none;color:inherit;">
                <div class="score-row">
                    <span class="record-time"><%= s.getExamTime() != null ? s.getExamTime().substring(0, Math.min(16, s.getExamTime().length())) : "" %></span>
                    <span class="record-name"><%= s.getStudentName() != null ? s.getStudentName() : "模拟卷" %></span>
                    <span class="score-badge <%= s.getTotalScore() >= 80 ? "score-badge-good" : (s.getTotalScore() >= 60 ? "score-badge-ok" : "score-badge-bad") %>">
                        <%= s.getTotalScore() %> 分
                    </span>
                </div>
                </a>
                <% } %>
            <% } else { %>
                <div class="empty-hint">还没有考试记录，<a href="aiexam">开始刷题</a></div>
            <% } %>
        </div>
    </div>

    <!-- 打卡概览 -->
    <% if (checkinCount > 0) { %>
    <div class="panel" style="margin-bottom:24px;display:flex;align-items:center;justify-content:space-between;">
        <div>
            <span style="font-size:1.5rem;">🔥</span>
            <strong style="font-size:1.1rem;">已累计打卡 <%= checkinCount %> 天</strong>
            <span style="color:#94a3b8;margin-left:8px;">连续 <%= streak %> 天</span>
        </div>
        <a href="daily" style="color:#6366f1;text-decoration:none;font-weight:600;">每日一题 →</a>
    </div>
    <% } %>

    <div class="footer">
        <p>考研智能刷题平台 v3.0 | <a href="ai-stats" style="color:#6366f1;">📊 AI调用统计</a> | JSP + Servlet + MySQL + AI</p>
    </div>

    <!-- 设置弹窗 -->
    <div class="settings-overlay" id="settingsOverlay" onclick="closeSettings()">
        <div class="settings-modal" onclick="event.stopPropagation()">
            <div class="settings-head">
                <span>⚙️ 高级设置</span>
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
function toggleGroup(groupId) {
    var body = document.getElementById(groupId);
    var arrow = document.getElementById(groupId + '_arrow');
    if (!body || !arrow) return;
    if (body.style.display === 'none') {
        body.style.display = 'block';
        arrow.textContent = '▼';
    } else {
        body.style.display = 'none';
        arrow.textContent = '▶';
    }
}
function toggleKP(kpId) {
    var body = document.getElementById(kpId);
    var arrow = document.getElementById(kpId + '_arrow');
    if (!body || !arrow) return;
    if (body.style.display === 'none' || body.style.display === '') {
        body.style.display = 'flex';
        arrow.textContent = '▼';
    } else {
        body.style.display = 'none';
        arrow.textContent = '▶';
    }
}
function openSettings() { document.getElementById('settingsOverlay').style.display = 'flex'; }

// 年薪具象化：默认隐藏，点击展开，每次随机抽一辆座驾 + 几样商品
var CARS = <%= carsJs %>;
var GOODS_POOL = <%= goodsJs %>;
var ANNUAL_SALARY = <%= dreamSalary %>;
var MONTHLY_SALARY = <%= monthlySalary %>;
var EARNED = <%= earnedYuan %>;
var FAV_CARS = '<%= favRaw %>'.split(',').map(function (s) { return s.trim(); }).filter(function (s) { return s !== ''; });
var DOUYIN_URL = '<%= douyinUrlJs %>';
var DREAM_SCHOOL = '<%= dreamSchoolJs %>';
function toggleSalaryViz() {
    var box = document.getElementById('salaryViz');
    var txt = document.getElementById('salaryToggleText');
    if (!box) return;
    if (box.style.display === 'none') {
        box.style.display = 'block';
        if (txt) txt.textContent = '收起';
        renderRandomGoods();
    } else {
        box.style.display = 'none';
        if (txt) txt.textContent = '点开看看，以后能得到什么';
    }
}
function wan(yuan) {
    if (yuan >= 10000) return '¥' + (yuan / 10000).toFixed(1).replace(/\.0$/, '') + '万';
    return '¥' + yuan;
}
function carAchieve(price) {
    if (ANNUAL_SALARY <= 0) return '攒一攒就开走';
    // 按落地价判断：一年年薪够全款 → 一年；两年够 → 两年；否则算一年首付
    if (ANNUAL_SALARY >= price) return '一年全款拿下';
    if (ANNUAL_SALARY * 2 >= price) return '两年拿下';
    return '一年首付拿下';
}
// 抖音视频灵感：把「提车 / 上高速 / 试驾 / 内饰」这些场景接成搜索直达链接
var VIDEO_ANGLES = [
    { e: '🎬', label: '提车视频', kw: ' 提车' },
    { e: '🛣️', label: '上高速', kw: ' 高速' },
    { e: '🧭', label: '试驾实测', kw: ' 试驾' },
    { e: '🛋️', label: '内饰空间', kw: ' 内饰' }
];
function douyinSearch(name, kw) { return 'https://www.douyin.com/search/' + encodeURIComponent(name + kw); }
function biliSearch(name, kw) { return 'https://search.bilibili.com/all?keyword=' + encodeURIComponent(name + kw); }
function renderCarVideos(carName) {
    // 用户自己填的抖音直达链接：有则优先展示，直接跳转不经过搜索登录页
    var direct = document.getElementById('videoDirect');
    if (direct) {
        if (DOUYIN_URL) {
            direct.style.display = 'block';
            direct.innerHTML = '<a class="video-direct-link" href="' + DOUYIN_URL + '" target="_blank" rel="noopener">📱 打开我的抖音 · 看车不登录</a>';
        } else {
            direct.style.display = 'none';
        }
    }
    var chips = document.getElementById('videoChips');
    if (!chips) return;
    var html = '';
    for (var i = 0; i < VIDEO_ANGLES.length; i++) {
        var a = VIDEO_ANGLES[i];
        html += '<a class="video-chip" href="' + douyinSearch(carName, a.kw) + '" target="_blank" rel="noopener">'
              + '<span class="v-emoji">' + a.e + '</span><span>' + a.label + '</span><span class="v-arrow">↗</span></a>';
    }
    chips.innerHTML = html;
    var fb = document.getElementById('videoFallback');
    if (fb) {
        fb.innerHTML = '抖音网页版要登录看不了？同款视频 B站也很多 → <a href="' + biliSearch(carName, ' 提车')
            + '" target="_blank" rel="noopener">B站搜「' + carName + ' 提车」</a>';
    }
}
// 录取通知书视频灵感：看看别人收到目标院校录取通知书的样子，下一个就是你
var SCHOOL_VIDEO_ANGLES = [
    { e: '🎉', label: '录取通知书', kw: ' 录取通知书' },
    { e: '📦', label: '通知书开箱', kw: ' 录取通知书 开箱' },
    { e: '🏆', label: '上岸报喜', kw: ' 上岸' },
    { e: '🎓', label: '研究生开学', kw: ' 研究生 开学' }
];
function renderSchoolVideos(school) {
    var chips = document.getElementById('schoolVideoChips');
    if (!chips) return;
    var html = '';
    for (var i = 0; i < SCHOOL_VIDEO_ANGLES.length; i++) {
        var a = SCHOOL_VIDEO_ANGLES[i];
        html += '<a class="video-chip" href="' + douyinSearch(school, a.kw) + '" target="_blank" rel="noopener">'
              + '<span class="v-emoji">' + a.e + '</span><span>' + a.label + '</span><span class="v-arrow">↗</span></a>';
    }
    chips.innerHTML = html;
    var fb = document.getElementById('schoolVideoFallback');
    if (fb) {
        fb.innerHTML = '抖音网页版要登录看不了？B站也能看 → <a href="' + biliSearch(school, ' 录取通知书')
            + '" target="_blank" rel="noopener">B站搜「' + school + ' 录取通知书」</a>';
    }
}
if (DREAM_SCHOOL) renderSchoolVideos(DREAM_SCHOOL);

function renderRandomGoods() {
    // 从用户勾选的车里随机；没勾则全池随机
    var carPool = CARS;
    if (FAV_CARS.length > 0) {
        var filtered = CARS.filter(function (c) { return FAV_CARS.indexOf(c.n) !== -1; });
        if (filtered.length > 0) carPool = filtered;
    }
    var car = carPool[Math.floor(Math.random() * carPool.length)];
    // 车名 + 拿下要几年 + 官网 / 懂车帝 3D 两个入口
    var carName = document.getElementById('carName');
    if (carName) {
        carName.textContent = car.n;
        var carImg = document.getElementById('carImg');
        if (carImg && car.i) carImg.src = car.i;
        var carNote = document.getElementById('carNote');
        if (carNote) carNote.textContent = carAchieve(car.p);
        var carLink = document.getElementById('carLink');
        if (carLink) carLink.href = car.u || '#';
        var dc3dLink = document.getElementById('dc3dLink');
        if (dc3dLink) {
            if (car.d) { dc3dLink.href = car.d; dc3dLink.style.display = ''; }
            else { dc3dLink.style.display = 'none'; }
        }
    }
    // 抽到哪辆车，就附上「看别人开它的样子」的抖音视频灵感
    renderCarVideos(car.n);
    // 进度条：你为这辆车已经攒了多少
    var cpEarned = document.getElementById('cpEarned');
    if (cpEarned) {
        var left = car.p - EARNED;
        cpEarned.textContent = wan(EARNED);
        document.getElementById('cpLeft').textContent = left > 0 ? wan(left) : '0（已经够了！）';
        document.getElementById('cpFill').style.width = Math.min(100, Math.round(EARNED / car.p * 100)) + '%';
        document.getElementById('cpSub').textContent = left > 0
            ? '再坚持一段，这辆车就是你的了。'
            : '按现在进度，你已经有能力开走它了 🎉';
    }
    // 随机抽几样日常商品
    var grid = document.getElementById('goodsGrid');
    if (!grid) return;
    var shuffled = GOODS_POOL.slice().sort(function () { return Math.random() - 0.5; });
    var n = Math.min(4, shuffled.length);
    var html = '';
    for (var i = 0; i < n; i++) {
        var g = shuffled[i];
        var cnt = Math.floor(MONTHLY_SALARY / g.p);
        var name = g.u
            ? '<a class="g-link" href="' + g.u + '" target="_blank" rel="noopener">' + g.n + ' ↗</a>'
            : g.n;
        html += '<div class="goods-item"><span class="g-emoji">' + g.e + '</span>'
              + '<span class="g-name">' + name + '</span>'
              + '<b class="g-count">×' + cnt + '</b></div>';
    }
    grid.innerHTML = html;
}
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

    <!-- 右侧悬浮导航：错题本 + 日历 -->
    <div class="float-nav-right">
        <a href="wrong" class="float-nav-btn float-nav-wrong">
            📝
            <span>错题本</span>
            <% if (wrongCount > 0) { %><em class="float-nav-badge"><%= wrongCount %></em><% } %>
        </a>
        <a href="calendar" class="float-nav-btn float-nav-calendar">
            📅
            <span>日历</span>
        </a>
    </div>
</body>
</html>
