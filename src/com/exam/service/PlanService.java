package com.exam.service;

import com.exam.dao.DailyTaskDAO;
import com.exam.dao.StudyPlanDAO;
import com.exam.model.DailyTask;
import com.exam.model.LearningGoal;
import com.exam.model.StudyPlan;
import com.exam.model.Subject;
import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 考研学习计划编排服务
 *
 * 流程：调用 AI 生成阶段规划 → 解析失败则用确定性公式兜底 → 铺成逐日任务 → 落库。
 * 任何异常都不外抛（计划失败不应影响目标创建 / 页面展示）。
 */
public class PlanService {

    private static final DateTimeFormatter DF = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    /** 最多预生成天数（避免极端目标日期导致海量任务） */
    private static final int MAX_DAYS = 366;

    private final StudyPlanDAO planDAO = new StudyPlanDAO();
    private final DailyTaskDAO taskDAO = new DailyTaskDAO();

    /**
     * 生成并保存学习计划。
     * @param major 专业（可空，为空则直接走兜底）
     * @param school 院校（可空）
     * @param dailyMinutes 每日可投入分钟数
     * @param weakCategories 薄弱科目名列表（用于加权）
     */
    public boolean generateAndSave(LearningGoal goal, String major, String school,
                                   int dailyMinutes, List<Subject> subjects,
                                   List<String> weakCategories) {
        if (goal == null || goal.getId() <= 0) return false;
        int goalId = goal.getId();
        int userId = goal.getUserId();

        List<String> subjectNames = new ArrayList<>();
        Map<String, Integer> progressByName = new LinkedHashMap<>();
        if (subjects != null) {
            for (Subject s : subjects) {
                subjectNames.add(s.getName());
                progressByName.put(s.getName(), Math.max(0, Math.min(100, s.getProgress())));
            }
        }
        Set<String> weakSet = new HashSet<>();
        if (weakCategories != null) weakSet.addAll(weakCategories);

        long daysRemaining = goal.getDaysRemaining();
        if (daysRemaining < 0) daysRemaining = 90; // 未设考试日期 → 默认 90 天

        String title = goal.getName() != null && !goal.getName().isEmpty()
                ? goal.getName() + "备考计划" : "考研全程规划";
        JSONArray phases = null;

        // 1. 优先 AI 生成阶段结构（阶段名称与起止日期）
        if (major != null && !major.trim().isEmpty() && !subjectNames.isEmpty()) {
            try {
                AIService ai = new AIService();
                JSONObject aiResult = ai.generateStudyPlan(major, school, goal.getTargetDate(),
                        daysRemaining, dailyMinutes, subjectNames, new ArrayList<>(weakSet), progressByName);
                phases = aiResult.optJSONArray("phases");
                String aiTitle = aiResult.optString("title", "");
                if (!aiTitle.isEmpty()) title = aiTitle;
            } catch (Exception e) {
                System.err.println("[PlanService] AI 规划生成失败，使用兜底公式: " + e.getMessage());
                phases = null;
            }
        }

        // 2. 阶段结构兜底
        if (phases == null || phases.length() == 0) {
            phases = buildFallbackPhases(daysRemaining, dailyMinutes, subjects, weakSet);
        }

        // 3. 每日配额统一用确定性公式（按进度 + 弱项加权），保证保存进度后任务数量即时变化
        JSONObject quota = buildQuota(dailyMinutes, subjects, weakSet);
        applyQuota(phases, quota);

        List<DailyTask> tasks = materialize(goalId, userId, subjects, phases);
        if (tasks.isEmpty()) {
            phases = buildFallbackPhases(daysRemaining, dailyMinutes, subjects, weakSet);
            applyQuota(phases, quota);
            tasks = materialize(goalId, userId, subjects, phases);
        }

        // 3. 落库前记录旧的已完成题数，重建后恢复，避免「保存进度」把已刷完的任务清零
        Map<String, Integer> doneMap = taskDAO.findDoneMapByGoalId(goalId);
        for (DailyTask t : tasks) {
            Integer prev = doneMap.get(t.getPlanDate() + "|" + t.getSubjectId());
            if (prev != null && prev > 0) {
                t.setDoneCount(Math.min(prev, t.getTargetCount()));
            }
        }

        try {
            taskDAO.deleteByGoalId(goalId);
            planDAO.deleteByGoalId(goalId);

            StudyPlan plan = new StudyPlan();
            plan.setGoalId(goalId);
            plan.setUserId(userId);
            plan.setTitle(title);
            plan.setMajor(major != null ? major : "");
            plan.setSchool(school != null ? school : "");
            plan.setDailyMinutes(dailyMinutes);
            plan.setPhasesJson(phases != null ? phases.toString() : "[]");
            planDAO.create(plan);

            if (!tasks.isEmpty()) {
                taskDAO.createBatch(tasks);
            }
            return !tasks.isEmpty();
        } catch (Exception e) {
            System.err.println("[PlanService] 计划落库失败: " + e.getMessage());
            return false;
        }
    }

    /** 把阶段 JSON 铺成逐日任务（按科目名匹配真实科目；未知科目跳过；去重） */
    private List<DailyTask> materialize(int goalId, int userId, List<Subject> subjects, JSONArray phases) {
        List<DailyTask> tasks = new ArrayList<>();
        if (phases == null || phases.length() == 0 || subjects == null || subjects.isEmpty()) return tasks;

        // 科目名 → Subject
        Map<String, Subject> subjectByName = new HashMap<>();
        for (Subject s : subjects) subjectByName.put(s.getName(), s);

        LocalDate today = LocalDate.now();

        Set<String> seen = new HashSet<>(); // "date|subjectId" 去重
        for (int i = 0; i < phases.length(); i++) {
            JSONObject phase = phases.optJSONObject(i);
            if (phase == null) continue;
            LocalDate pStart = parseDate(phase.optString("start", ""));
            LocalDate pEnd = parseDate(phase.optString("end", ""));
            if (pStart == null || pEnd == null) continue;
            if (pStart.isBefore(today)) pStart = today;
            if (pEnd.isBefore(pStart)) continue;
            LocalDate maxEnd = today.plusDays(MAX_DAYS - 1);
            if (pEnd.isAfter(maxEnd)) pEnd = maxEnd;

            JSONObject quota = phase.optJSONObject("dailyQuota");
            if (quota == null) continue;

            LocalDate d = pStart;
            while (!d.isAfter(pEnd)) {
                for (Subject s : subjects) {
                    int q = quota.optInt(s.getName(), 0);
                    if (q <= 0) continue;
                    String key = d.toString() + "|" + s.getId();
                    if (!seen.add(key)) continue;
                    DailyTask t = new DailyTask();
                    t.setGoalId(goalId);
                    t.setUserId(userId);
                    t.setPlanDate(d.toString());
                    t.setSubjectId(s.getId());
                    t.setSubjectName(s.getName());
                    t.setTargetCount(q);
                    t.setDoneCount(0);
                    tasks.add(t);
                }
                d = d.plusDays(1);
            }
        }
        return tasks;
    }

    /** 每科每日配额：按每日分钟折算总题数，再按进度（越低越多）+ 弱项加权分配 */
    private JSONObject buildQuota(int dailyMinutes, List<Subject> subjects, Set<String> weakSet) {
        // 每日总题量：约 3 分钟/题，限制在 [10,100]
        int budget = dailyMinutes > 0 ? dailyMinutes / 3 : 40;
        budget = Math.max(10, Math.min(100, budget));

        JSONObject quota = new JSONObject();
        if (subjects == null || subjects.isEmpty()) return quota;

        double[] weights = new double[subjects.size()];
        double sum = 0;
        for (int i = 0; i < subjects.size(); i++) {
            Subject s = subjects.get(i);
            double base = weakSet.contains(s.getName()) ? 1.5 : 1.0;
            double progress = Math.max(0, Math.min(100, s.getProgress()));
            double progressFactor = 1.0 + (100.0 - progress) / 100.0; // 进度越低，权重越高
            weights[i] = base * progressFactor;
            sum += weights[i];
        }

        for (int i = 0; i < subjects.size(); i++) {
            int perSubject = (int) Math.max(1, Math.round(budget * weights[i] / sum));
            quota.put(subjects.get(i).getName(), perSubject);
        }
        return quota;
    }

    /** 把统一计算的每日配额覆盖到每个阶段（AI 阶段结构 + 确定性配额） */
    private void applyQuota(JSONArray phases, JSONObject quota) {
        if (phases == null) return;
        for (int i = 0; i < phases.length(); i++) {
            JSONObject p = phases.optJSONObject(i);
            if (p != null) p.put("dailyQuota", quota);
        }
    }

    /** 兜底：按剩余天数切 2~3 段（每段配额由 buildQuota 统一计算） */
    private JSONArray buildFallbackPhases(long daysRemaining, int dailyMinutes,
                                          List<Subject> subjects, Set<String> weakSet) {
        JSONArray phases = new JSONArray();

        long totalDays = daysRemaining > 0 ? Math.min(daysRemaining, MAX_DAYS) : 90;
        if (totalDays < 1) totalDays = 90;

        JSONObject quota = buildQuota(dailyMinutes, subjects, weakSet);

        // 阶段划分
        String[] names;
        double[] ratios;
        if (totalDays >= 60) {
            names = new String[]{"基础期", "强化期", "冲刺期"};
            ratios = new double[]{0.40, 0.35, 0.25};
        } else if (totalDays >= 30) {
            names = new String[]{"基础期", "冲刺期"};
            ratios = new double[]{0.55, 0.45};
        } else {
            names = new String[]{"基础期"};
            ratios = new double[]{1.0};
        }

        LocalDate today = LocalDate.now();
        LocalDate end = today.plusDays(totalDays - 1);
        LocalDate cur = today;
        for (int i = 0; i < names.length; i++) {
            int phaseDays = (i == names.length - 1)
                    ? (int) ChronoUnit.DAYS.between(cur, end) + 1
                    : (int) Math.round(totalDays * ratios[i]);
            if (phaseDays < 1) phaseDays = 1;
            LocalDate pEnd = cur.plusDays(phaseDays - 1);
            if (pEnd.isAfter(end)) pEnd = end;

            JSONObject phase = new JSONObject();
            phase.put("name", names[i]);
            phase.put("start", cur.toString());
            phase.put("end", pEnd.toString());
            phase.put("dailyQuota", quota);
            phases.put(phase);

            cur = pEnd.plusDays(1);
            if (cur.isAfter(end)) break;
        }
        return phases;
    }

    private LocalDate parseDate(String s) {
        if (s == null || s.isEmpty()) return null;
        try {
            return LocalDate.parse(s.trim(), DF);
        } catch (Exception e) {
            return null;
        }
    }
}
