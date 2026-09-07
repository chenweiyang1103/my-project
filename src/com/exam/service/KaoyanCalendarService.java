package com.exam.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 考研日历时间轴生成器
 *
 * 参照「粉笔考研」的时间轴框架，把一年的考研关键节点按月份排成一条可勾选、
 * 可标注的日历。所有官方节点都根据「考试年份」动态推导，年份变化时无需改代码。
 */
public class KaoyanCalendarService {

    public static final List<String> PHASES = Collections.unmodifiableList(
            java.util.Arrays.asList("准备择校", "基础夯实", "强化提升", "报名冲刺", "冲刺应试", "复试调剂"));

    /** 时间轴节点（JSP 直接读取 public 字段） */
    public static class Node {
        public String eventKey;
        public String icon;
        public String title;
        public String monthLabel;
        public String monthShow;   // 展示用月份（如「9月」），区别于用于计算的 yyyy-MM
        public String dateLabel;
        public String effective;
        public int phaseIndex;
        public String phaseName;
        public String status;
        public long daysRemaining;
        public boolean key;
        public boolean custom;
        public String category;
        public String tip;
        public String todo;
        public boolean checked;
        public boolean expired;   // 已过时间（自动划掉，不可再勾选）
        public String note = "";
        public int customId;

        public Node() {}
    }

    public List<Node> generate(int examYear) {
        List<Node> nodes = new ArrayList<>();
        int y = 2000 + examYear;   // examYear 为 27/28，转为完整年份 2027/2028
        LocalDate exam = computeExamDate(examYear);

        // 阶段 0：准备择校
        add(nodes, "intro", "🌱", "考研初印象 · 确定方向", "", y - 1 + "年秋",
                "早点想清楚「要不要考、考什么」，比刷题更重要",
                "确认自己是否要考研、考学硕还是专硕", 0);
        add(nodes, "winter_plan", "🧭", "择校择专业 · 复习规划", "", (y - 1) + "-02",
                "寒假是拉开差距的黄金窗口，先把目标院校定下来",
                "寒假完成目标院校/专业初筛，搭好全年计划", 0);

        // 阶段 1：基础夯实
        add(nodes, "basic", "📘", "基础阶段 · 单词与数学", "", (y - 1) + "-03",
                "英语单词和数学基础每天都不能断",
                "开始基础复习，养成每日学习节奏", 1);
        add(nodes, "choose_school", "🎯", "择校定校 · 收集分数信息", "", (y - 1) + "-05",
                "综合报录比、复录比、专业课难度，别只看分数线",
                "6月底前确定 1-2 所目标院校（冲/稳）", 1);

        // 阶段 2：强化提升（暑期强化覆盖 7-8 月）
        Node summer = add(nodes, "summer", "🔥", "暑期强化 · 刷题黄金期", "", (y - 1) + "-07",
                "得暑假者得考研，政治/英语真题可以启动了",
                "完成各科第一轮强化与第一遍真题", 2);
        summer.monthShow = "7-8月";

        // 阶段 3：报名冲刺
        add(nodes, "syllabus", "📢", "招生简章 & 考试大纲发布", "", (y - 1) + "-09",
                "9月中下旬：招生简章、专业课大纲、报名公告陆续公布",
                "核对大纲变动，调整复习方向", 3);
        add(nodes, "pre_register", "🖊️", "网上预报名", "", (y - 1) + "-09",
                "应届生可预报名，抢占报考点；往届生关注报考点要求",
                "完成预报名，核对个人信息", 3);
        add(nodes, "register", "✅", "正式报名", "", (y - 1) + "-10",
                "逾期不补报，信息务必反复核对",
                "完成正式报名并保存报名号", 3);
        add(nodes, "confirm", "🖼️", "网上确认 / 现场确认", "", (y - 1) + "-11",
                "漏了确认＝报名无效，别到最后一刻才上传材料",
                "完成报名确认，留存截图", 3);

        // 阶段 4：冲刺应试
        add(nodes, "sprint", "🚀", "冲刺阶段 · 查漏补缺", "", (y - 1) + "-11",
                "政治背诵、英语作文模板、专业课真题二刷",
                "按考试时间做全真模拟", 4);
        add(nodes, "ticket", "🎫", "打印准考证", exam.minusDays(10).toString(), "12月",
                "准考证多打几份，看清考场与防疫要求",
                "打印准考证、订好考场附近住宿", 4);
        add(nodes, "exam", "🎓", "全国硕士研究生招生考试（初试）", exam.toString(), "12月",
                "调整作息、备好文具证件；考完一科忘一科",
                "沉着应考，完成初试", 4);

        // 阶段 5：复试调剂
        add(nodes, "estimate", "📐", "初试估分 & 复试准备", "", (y) + "-01",
                "考完别完全放松，估分后立刻准备复试",
                "完成估分，启动复试准备", 5);
        add(nodes, "score", "🔢", "初试成绩公布", "", (y) + "-02",
                "成绩公布后先看单科与总分是否过线，再看排名",
                "查分并判断是否进入复试范围", 5);
        add(nodes, "line", "📈", "国家线 / 自划线公布", "", (y) + "-03",
                "国家线、34 所自划线相继公布，复试与调剂同步开启",
                "确认是否过线，进入复试/调剂", 5);
        add(nodes, "retest", "🤝", "复试 & 调剂", "", (y) + "-03",
                "复试可能笔试+面试，调剂讲究信息战、手速快",
                "参加复试或完成调剂", 5);
        add(nodes, "admit", "📬", "拟录取 & 录取通知书", "", (y) + "-06",
                "拟录取公示后还有体检、政审、调档等手续",
                "收到录取通知书，办理入学手续", 5);

        // 计算状态
        LocalDate today = LocalDate.now();
        for (Node n : nodes) {
            n.phaseName = PHASES.get(n.phaseIndex);
            LocalDate eff = toEffective(n.effective);
            n.daysRemaining = eff != null ? ChronoUnit.DAYS.between(today, eff) : Long.MAX_VALUE;
            n.expired = !n.checked && n.daysRemaining < 0;
            n.status = statusOf(n.daysRemaining, n.checked);
        }
        Collections.sort(nodes, Comparator.comparing(n -> n.effective));
        return nodes;
    }

    public Node customNode(int id, String title, String eventDate) {
        Node n = new Node();
        n.eventKey = "custom_" + id;
        n.icon = "⭐";
        n.title = title;
        n.category = "custom";
        n.custom = true;
        n.customId = id;
        n.phaseIndex = -1;
        n.phaseName = "自定义";
        n.monthLabel = monthOf(eventDate);
        n.monthShow = monthOf(eventDate);
        n.dateLabel = eventDate != null ? eventDate : "";
        n.effective = eventDate != null && !eventDate.isEmpty() ? eventDate : "9999-12-31";
        n.tip = "自定义日程";
        LocalDate today = LocalDate.now();
        LocalDate eff = toEffective(n.effective);
        n.daysRemaining = eff != null ? ChronoUnit.DAYS.between(today, eff) : Long.MAX_VALUE;
        n.expired = n.daysRemaining < 0;
        n.status = statusOf(n.daysRemaining, false);
        return n;
    }

    public LocalDate computeExamDate(int examYear) {
        int fullYear = 2000 + examYear;   // 27/28 考研 → 2027/2028 完整年份
        LocalDate d = LocalDate.of(fullYear - 1, 12, 20);
        while (d.getDayOfWeek() != DayOfWeek.SATURDAY) {
            d = d.plusDays(1);
        }
        return d;
    }

    private Node add(List<Node> nodes, String key, String icon, String title, String dateLabel,
                     String monthLabel, String tip, String todo, int phaseIndex) {
        Node n = new Node();
        n.eventKey = key;
        n.icon = icon;
        n.title = title;
        n.dateLabel = dateLabel != null ? dateLabel : "";
        n.monthLabel = monthLabel != null ? monthLabel : "";
        n.monthShow = friendlyMonth(n.monthLabel);
        n.effective = n.dateLabel.isEmpty() ? monthToEffective(n.monthLabel) : n.dateLabel;
        n.phaseIndex = phaseIndex;
        n.category = "exam".equals(key) ? "exam" : "official";
        n.tip = tip;
        n.todo = todo;
        n.key = "exam".equals(key) || "score".equals(key) || "syllabus".equals(key)
                || "register".equals(key) || "confirm".equals(key);
        nodes.add(n);
        return n;
    }

    private String friendlyMonth(String label) {
        if (label == null || label.isEmpty()) return "";
        if (label.matches("\\d{4}-\\d{2}")) {
            try {
                return label.substring(5, 7).replaceFirst("^0", "") + "月";
            } catch (Exception e) {
                return label;
            }
        }
        return label;
    }

    private String monthToEffective(String label) {
        if (label == null) return "9999-12-31";
        if (label.matches("\\d{4}-\\d{2}-\\d{2}")) return label;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\\d{4}).*?([01]\\d)")
                .matcher(label);
        if (m.find()) {
            String mo = m.group(2);
            int month = Integer.parseInt(mo);
            if (month >= 1 && month <= 12) return m.group(1) + "-" + mo + "-15";
        }
        return "9999-12-31";
    }

    private LocalDate toEffective(String effective) {
        if (effective == null || effective.isEmpty()) return null;
        try {
            return LocalDate.parse(effective);
        } catch (Exception e) {
            return null;
        }
    }

    private String statusOf(long daysRemaining, boolean checked) {
        if (checked) return "done";
        if (daysRemaining < 0) return "done";
        if (daysRemaining == 0) return "current";
        if (daysRemaining <= 30) return "upcoming";
        return "later";
    }

    private String monthOf(String date) {
        if (date == null || date.length() < 7) return "";
        try {
            return date.substring(5, 7).replaceFirst("^0", "") + "月";
        } catch (Exception e) {
            return "";
        }
    }
}
