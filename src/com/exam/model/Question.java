package com.exam.model;

import java.util.regex.Pattern;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 题目实体类 (JavaBean)
 * 对应数据库 question 表
 */
public class Question {

    /** 匹配填空题占位符 ______ （至少3个连续下划线） */
    private static final Pattern BLANK_PATTERN = Pattern.compile("_{3,}");
    private int id;
    private int type;       // 1-单选, 2-判断
    private String title;   // 题干
    private String optionA;
    private String optionB;
    private String optionC;
    private String optionD;
    private String answer;      // 正确答案 (A/B/C/D 或 对/错)
    private int score;          // 分值
    private String userAnswer;  // 考生答案（非持久字段，批改/查看时临时赋值）
    private boolean correct;    // 是否答对（非持久字段）
    private String explanation; // 题目解析
    private String aiJudgment;  // AI 批改评语（填空题专用，非持久字段）
    private int awardedScore;   // AI 批改给的分数（填空题专用，非持久字段）
    private String createTime;

    // 简答题/仿卷新增字段
    private String referenceAnswer;  // 简答题参考答案（持久字段）
    private int examType;            // 试卷来源: 1=常规出题, 2=仿卷（持久字段）
    private String similarityKey;    // 仿卷去重用标识（持久字段）
    private String category;         // 题目分类（如: "操作系统", "Java", "概率论"）
    private String passageTranslation; // 阅读理解短文的中文翻译（非持久字段，仅答题页展示用）
    private String passageTitle;       // 阅读理解短文的标题（非持久字段，仅答题页展示用）
    private String passageVocabulary;  // 阅读理解短文重点词汇 JSON（非持久字段，仅答题页展示用）

    // 编程题新增字段（持久字段）
    private String language;       // 编程语言: java / python / cpp
    private String starterCode;    // 初始代码模板（含 main / stdin 读取骨架）
    private String testCases;      // 测试用例 JSON 数组: [{"input":"...","output":"...","score":5}, ...]
    private String referenceCode;  // 参考实现
    private int timeLimitMs;       // 运行时限（毫秒）
    private int memoryLimitMb;     // 内存上限（MB）
    private String languages;      // 允许的编程语言（逗号分隔，如 java,python,c,cpp；空=全部）
    private int programMode;       // 编程题子类型: 0=完整编程题, 1=函数题(补全函数体)

    // ====== 构造方法 ======
    public Question() {}

    public Question(int id, int type, String title,
                    String optionA, String optionB, String optionC, String optionD,
                    String answer, int score, String createTime) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.optionA = optionA;
        this.optionB = optionB;
        this.optionC = optionC;
        this.optionD = optionD;
        this.answer = answer;
        this.score = score;
        this.createTime = createTime;
    }

    public Question(int id, int type, String title,
                    String optionA, String optionB, String optionC, String optionD,
                    String answer, int score, String explanation, String createTime) {
        this(id, type, title, optionA, optionB, optionC, optionD, answer, score, createTime);
        this.explanation = explanation;
    }

    // ====== Getter / Setter ======
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getType() { return type; }
    public void setType(int type) { this.type = type; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getOptionA() { return optionA; }
    public void setOptionA(String optionA) { this.optionA = optionA; }

    public String getOptionB() { return optionB; }
    public void setOptionB(String optionB) { this.optionB = optionB; }

    public String getOptionC() { return optionC; }
    public void setOptionC(String optionC) { this.optionC = optionC; }

    public String getOptionD() { return optionD; }
    public void setOptionD(String optionD) { this.optionD = optionD; }

    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }

    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }

    public String getUserAnswer() { return userAnswer; }
    public void setUserAnswer(String userAnswer) { this.userAnswer = userAnswer; }

    public boolean isCorrect() { return correct; }
    public void setCorrect(boolean correct) { this.correct = correct; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public String getAiJudgment() { return aiJudgment; }
    public void setAiJudgment(String aiJudgment) { this.aiJudgment = aiJudgment; }

    public int getAwardedScore() { return awardedScore; }
    public void setAwardedScore(int awardedScore) { this.awardedScore = awardedScore; }

    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }

    public String getReferenceAnswer() { return referenceAnswer; }
    public void setReferenceAnswer(String referenceAnswer) { this.referenceAnswer = referenceAnswer; }

    public int getExamType() { return examType; }
    public void setExamType(int examType) { this.examType = examType; }

    public String getSimilarityKey() { return similarityKey; }
    public void setSimilarityKey(String similarityKey) { this.similarityKey = similarityKey; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getPassageTranslation() { return passageTranslation; }
    public void setPassageTranslation(String passageTranslation) { this.passageTranslation = passageTranslation; }

    public String getPassageTitle() { return passageTitle; }
    public void setPassageTitle(String passageTitle) { this.passageTitle = passageTitle; }

    public String getPassageVocabulary() { return passageVocabulary; }
    public void setPassageVocabulary(String passageVocabulary) { this.passageVocabulary = passageVocabulary; }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    public String getStarterCode() { return starterCode; }
    public void setStarterCode(String starterCode) { this.starterCode = starterCode; }

    public String getTestCases() { return testCases; }
    public void setTestCases(String testCases) { this.testCases = testCases; }

    public String getReferenceCode() { return referenceCode; }
    public void setReferenceCode(String referenceCode) { this.referenceCode = referenceCode; }

    public int getTimeLimitMs() { return timeLimitMs; }
    public void setTimeLimitMs(int timeLimitMs) { this.timeLimitMs = timeLimitMs; }

    public int getMemoryLimitMb() { return memoryLimitMb; }
    public void setMemoryLimitMb(int memoryLimitMb) { this.memoryLimitMb = memoryLimitMb; }

    public String getLanguages() { return languages; }
    public void setLanguages(String languages) { this.languages = languages; }

    public int getProgramMode() { return programMode; }
    public void setProgramMode(int programMode) { this.programMode = programMode; }

    /** 是否为函数题（补全函数体，而非写完整程序） */
    public boolean isFunctionQuestion() { return type == 6 && programMode == 1; }

    /** 函数题框架里的函数体占位标记（AI 生成 starterCode 时在此处留空） */
    public static final String FN_BODY_MARKER = "__FUNCTION_BODY__";

    /**
     * 函数题框架拆分：把含 __FUNCTION_BODY__ 标记的 starterCode 拆成 [前缀, 后缀, 缩进]。
     * 前缀 = import + 函数签名（及开括号），后缀 = 闭括号 + main 驱动，
     * 缩进 = 标记行的前导空白（用于给答题框预填带缩进的提示）。
     * 无标记时返回 null。
     */
    public static String[] splitFunctionFramework(String starterCode) {
        if (starterCode == null) return null;
        String[] lines = starterCode.replace("\r\n", "\n").replace("\r", "\n").split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].indexOf(FN_BODY_MARKER) >= 0) {
                StringBuilder prefix = new StringBuilder();
                for (int j = 0; j < i; j++) {
                    if (prefix.length() > 0) prefix.append('\n');
                    prefix.append(lines[j]);
                }
                StringBuilder suffix = new StringBuilder();
                for (int j = i + 1; j < lines.length; j++) {
                    if (suffix.length() > 0) suffix.append('\n');
                    suffix.append(lines[j]);
                }
                String indent = lines[i].replaceAll("^([ \\t]*).*$", "$1");
                return new String[]{ prefix.toString(), suffix.toString(), indent };
            }
        }
        return null;
    }

    /**
     * 函数题：把学生只写的函数体插回框架，拼成完整可运行代码。
     * starterCode 无标记时原样返回 body（兜底兼容旧数据）。
     */
    public static String wrapFunctionBody(String starterCode, String body) {
        String[] parts = splitFunctionFramework(starterCode);
        if (parts == null) return body == null ? "" : body;
        String b = body == null ? "" : body;
        StringBuilder sb = new StringBuilder();
        if (!parts[0].isEmpty()) sb.append(parts[0]).append('\n');
        sb.append(b);
        if (!parts[1].isEmpty()) sb.append('\n').append(parts[1]);
        return sb.toString();
    }

    /**
     * 编程题提交内容是否为未修改的预填模板（整段 starterCode，或函数题的"在这里补全函数体"提示）。
     * 未修改的模板应视为未作答，避免把题目模板当成考生答案存入错题本。
     */
    public boolean isPristineSubmission(String answer, String lang) {
        if (answer == null) return false;
        String a = answer.replace("\r\n", "\n").replace("\r", "\n").trim();
        if (a.isEmpty()) return false;
        if (starterCode != null && !starterCode.isEmpty()
                && a.equals(starterCode.replace("\r\n", "\n").replace("\r", "\n").trim())) {
            return true;
        }
        if (programMode == 1) {
            String[] parts = splitFunctionFramework(starterCode);
            if (parts != null) {
                String comment = "python".equals(lang) ? "#" : "//";
                String hint = (parts[2] + comment + " 在这里补全函数体").trim();
                if (a.equals(hint)) return true;
            }
        }
        return false;
    }

    /** 将短文/译文按段落渲染为带首行缩进、两端对齐的 HTML 段落 */
    public static String passageToHtml(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        String[] paras = text.split("\\n+");
        for (String para : paras) {
            String p = para.trim();
            if (p.isEmpty()) continue;
            sb.append("<p style=\"margin:0 0 1em;text-indent:2em;text-align:justify;\">")
              .append(escapeHtml(p))
              .append("</p>");
        }
        return sb.toString();
    }

    /**
     * 将英文短文 + 中文译文按「一句原文 + 一句译文」交错渲染，
     * 并对重点词汇（vocabularyJson）在原文中加行内中文释义。
     * 中文句带 .rs-zh 类，由前端「查看答案」控制显隐；词义带 .gloss 类常显。
     */
    public static String passageWithTranslationHtml(String passage, String translation, String vocabularyJson) {
        List<String> en = splitEnglishSentences(passage);
        List<String> zh = splitChineseSentences(translation);
        List<String[]> vocab = parseVocabulary(vocabularyJson);
        // 长词优先替换，避免短词截断长词（如 act 先于 activity）
        vocab.sort((a, b) -> Integer.compare(b[0].length(), a[0].length()));

        StringBuilder sb = new StringBuilder();
        int n = Math.max(en.size(), zh.size());
        for (int i = 0; i < n; i++) {
            if (i < en.size()) {
                sb.append("<p class=\"rs-en\" style=\"margin:0 0 0.35em;text-indent:2em;text-align:justify;\">")
                  .append(applyGlosses(escapeHtml(en.get(i)), vocab))
                  .append("</p>");
            }
            if (i < zh.size()) {
                sb.append("<p class=\"rs-zh\" style=\"margin:0 0 0.9em;text-indent:2em;text-align:justify;color:#0ea5e9;\">")
                  .append(escapeHtml(zh.get(i)))
                  .append("</p>");
            }
        }
        return sb.length() == 0 ? passageToHtml(passage) : sb.toString();
    }

    /** 将英文文本按句切分（按句末标点 + 大写开头切分，保留句末标点） */
    private static List<String> splitEnglishSentences(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String para : text.split("\\n+")) {
            String p = para.trim();
            if (p.isEmpty()) continue;
            String[] parts = p.split("(?<=[.!?])\\s+(?=[A-Z\"'“])");
            for (String s : parts) {
                String t = s.trim();
                if (!t.isEmpty()) out.add(t);
            }
        }
        return out;
    }

    /** 将中文文本按句切分（按 。！？； 切分，保留标点） */
    private static List<String> splitChineseSentences(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String para : text.split("\\n+")) {
            String p = para.trim();
            if (p.isEmpty()) continue;
            String[] parts = p.split("(?<=[。！？；])");
            for (String s : parts) {
                String t = s.trim();
                if (!t.isEmpty()) out.add(t);
            }
        }
        return out;
    }

    /** 解析重点词汇 JSON：[{"word":"economy","meaning":"经济"}] → List<String[]>{word, meaning} */
    private static List<String[]> parseVocabulary(String json) {
        List<String[]> out = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String w = o.optString("word", "").trim();
                String m = o.optString("meaning", "").trim();
                if (!w.isEmpty() && !m.isEmpty()) out.add(new String[]{w, m});
            }
        } catch (Exception e) { /* 忽略格式错误 */ }
        return out;
    }

    /**
     * 对已转义的原句，为每个重点词在其首次出现处加行内释义（词（释义））。
     * 输入 sentence 已是 HTML 转义后的字符串，词/释义均为普通单词，匹配后直接插入标记。
     */
    private static String applyGlosses(String sentence, List<String[]> vocab) {
        if (sentence == null || vocab.isEmpty()) return sentence;
        String result = sentence;
        for (String[] v : vocab) {
            String word = v[0];
            String meaning = v[1];
            if (word == null || word.isEmpty() || meaning == null || meaning.isEmpty()) continue;
            String regex = "(?i)\\b" + Pattern.quote(word) + "\\b";
            Matcher m = Pattern.compile(regex).matcher(result);
            if (m.find()) {
                String gloss = m.group() + "<span class=\"gloss\">（" + escapeHtml(meaning) + "）</span>";
                result = m.replaceFirst(Matcher.quoteReplacement(gloss));
            }
        }
        return result;
    }

    /**
     * 获取题型的中文描述
     */
    public String getTypeName() {
        switch (type) {
            case 1: return "单选题";
            case 2: return "判断题";
            case 3: return "填空题";
            case 4: return "多选题";
            case 5: return "解答题";
            case 6: return programMode == 1 ? "函数题" : "编程题";
            default: return "未知";
        }
    }

    // ==================== 答案规范化 ====================

    /**
     * 规范化答案，解决 AI 出题时答案格式不一致的问题
     * 例如: "D." → "D", "Ｄ" → "D", "A " → "A", "对" → "对"
     */
    public static String normalizeAnswer(String raw, int type) {
        if (raw == null) return "";
        String s = raw.trim();

        // 全角转半角
        s = s.replace('Ａ', 'A').replace('Ｂ', 'B').replace('Ｃ', 'C').replace('Ｄ', 'D');
        s = s.replace('ａ', 'A').replace('ｂ', 'B').replace('ｃ', 'C').replace('ｄ', 'D');

        if (type == 1) {
            // 单选题：提取 A-D 字母
            s = s.toUpperCase();
            s = s.replaceAll("^[\\s\\(\\[（【]*", "");
            s = s.replaceAll("[\\s\\)\\]）】、。．.]*$", "");
            if (s.matches("[A-D]")) return s;
            // 数字映射到字母（1→A, 2→B, 3→C, 4→D）
            if (s.equals("1") || s.equals("１")) return "A";
            if (s.equals("2") || s.equals("２")) return "B";
            if (s.equals("3") || s.equals("３")) return "C";
            if (s.equals("4") || s.equals("４")) return "D";
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("[ABCD]").matcher(s);
            if (m.find()) return m.group();
        } else if (type == 2) {
            // 判断题：规范化为 "对" 或 "错"
            // 兼容 A→对, B→错 的格式（部分数据源使用）
            if (s.equalsIgnoreCase("A")) return "对";
            if (s.equalsIgnoreCase("B")) return "错";
            if (s.contains("对") || s.contains("√") || s.equalsIgnoreCase("T")
                    || s.equalsIgnoreCase("TRUE") || s.equalsIgnoreCase("YES")
                    || s.equalsIgnoreCase("Y")) {
                return "对";
            }
            if (s.contains("错") || s.contains("×") || s.contains("✗")
                    || s.equalsIgnoreCase("F") || s.equalsIgnoreCase("FALSE")
                    || s.equalsIgnoreCase("NO") || s.equalsIgnoreCase("N")) {
                return "错";
            }
        } else if (type == 3) {
            // 填空题：保留原始答案文本，仅 trim 和全角转半角
            return s;
        } else if (type == 4) {
            // 多选题：提取 A-D 字母，排序后拼接（"CAB" → "ABC"）
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("[ABCD]").matcher(s.toUpperCase());
            java.util.Set<Character> set = new java.util.TreeSet<>();
            while (m.find()) set.add(m.group().charAt(0));
            StringBuilder sb = new StringBuilder();
            for (char c : set) sb.append(c);
            return sb.toString();
        }
        return s;
    }

    // ==================== 展示用方法（封装 JSP 中的 if/else 逻辑）====================

    /** 题型徽章 CSS 类名 */
    public String getTypeBadge() {
        switch (type) {
            case 1: return "badge-single";
            case 2: return "badge-judge";
            case 3: return "badge-fill";
            case 4: return "badge-multi";
            case 5: return "badge-short";
            case 6: return programMode == 1 ? "badge-function" : "badge-program";
            default: return "";
        }
    }

    /** 题目卡片 CSS 类名（错题标红） */
    public String getCardClass() {
        return correct ? "" : "wrong-card";
    }

    /** 答题结果徽章 HTML */
    public String getResultBadge() {
        if (correct) {
            return "<span style=\"color:#00b894;\">✅ 正确</span>";
        }
        return "<span style=\"color:#e17055;\">❌ 错误</span>";
    }

    /** 用户答案展示文本（自动规范化为字母/中文） */
    public String getUserAnswerDisplay() {
        if (userAnswer == null || userAnswer.isEmpty()) {
            return "未作答";
        }
        String normalized = normalizeAnswer(userAnswer, this.type);
        if (type == 4 && normalized.length() > 1) {
            // 多选题：ABC → A, B, C
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < normalized.length(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(normalized.charAt(i));
            }
            return sb.toString();
        }
        return normalized;
    }

    /** 评阅模式下选项的完整 HTML（标注正确答案） */
    public String getOptionsReviewHtml() {
        StringBuilder sb = new StringBuilder();
        if (type == 1) {
            String[][] opts = {{"A", optionA}, {"B", optionB}, {"C", optionC}, {"D", optionD}};
            for (String[] opt : opts) {
                if (opt[1] != null && !opt[1].isEmpty()) {
                    String cls = opt[0].equals(answer) ? "correct-answer" : "";
                    sb.append("<div class=\"option ").append(cls).append("\">");
                    sb.append("<span class=\"option-letter\">").append(opt[0]).append("</span> ");
                    sb.append(escapeHtml(opt[1])).append("</div>");
                }
            }
        } else if (type == 2) {
            sb.append("<div class=\"option ").append("对".equals(answer) ? "correct-answer" : "").append("\">");
            sb.append("<span class=\"option-letter correct\">✓</span> 对</div>");
            sb.append("<div class=\"option ").append("错".equals(answer) ? "correct-answer" : "").append("\">");
            sb.append("<span class=\"option-letter wrong\">✗</span> 错</div>");
        } else if (type == 3) {
            // 填空题：显示参考答案
            sb.append("<div class=\"fill-answer-review\">");
            sb.append("<span class=\"correct-label\">📝 参考答案：</span>");
            sb.append("<span class=\"correct-answer-text\">").append(escapeHtml(answer != null ? answer : "")).append("</span>");
            sb.append("</div>");
        } else if (type == 4) {
            // 多选题：标注全部正确选项
            String[][] opts = {{"A", optionA}, {"B", optionB}, {"C", optionC}, {"D", optionD}};
            for (String[] opt : opts) {
                if (opt[1] != null && !opt[1].isEmpty()) {
                    boolean isCorrectOpt = answer != null && answer.contains(opt[0]);
                    String cls = isCorrectOpt ? "correct-answer" : "";
                    sb.append("<div class=\"option ").append(cls).append("\">");
                    sb.append("<span class=\"option-letter\">").append(opt[0]).append("</span> ");
                    sb.append(escapeHtml(opt[1]));
                    if (isCorrectOpt) sb.append(" ✅");
                    sb.append("</div>");
                }
            }
        }
        return sb.toString();
    }

    /** 答题模式下选项的完整 HTML（不标答案） */
    public String getOptionsExamHtml(int questionIndex) {
        StringBuilder sb = new StringBuilder();
        if (type == 1) {
            String[] labels = {"A", "B", "C", "D"};
            String[] opts = {optionA, optionB, optionC, optionD};
            for (int i = 0; i < 4; i++) {
                if (opts[i] != null && !opts[i].trim().isEmpty()) {
                    sb.append("<label class=\"option\">");
                    sb.append("<input type=\"radio\" name=\"answer_").append(id)
                      .append("\" value=\"").append(labels[i]).append("\" required>");
                    sb.append("<span class=\"option-letter\">").append(labels[i]).append("</span> ");
                    sb.append("<span class=\"option-text\">").append(escapeHtml(opts[i])).append("</span></label>");
                }
            }
        } else if (type == 2) {
            sb.append("<label class=\"option\">");
            sb.append("<input type=\"radio\" name=\"answer_").append(id)
              .append("\" value=\"对\" required>");
            sb.append("<span class=\"option-letter correct\">✓</span> <span class=\"option-text\">对</span></label>");
            sb.append("<label class=\"option\">");
            sb.append("<input type=\"radio\" name=\"answer_").append(id)
              .append("\" value=\"错\">");
            sb.append("<span class=\"option-letter wrong\">✗</span> <span class=\"option-text\">错</span></label>");
        } else if (type == 3) {
            // 填空题：根据题干中 ______ 的数量动态生成输入框（一空一框）
            int blankCount = countBlanks(title);
            if (blankCount <= 0) blankCount = 1;
            for (int b = 0; b < blankCount; b++) {
                sb.append("<div class=\"fill-input-area\">");
                if (blankCount > 1) {
                    sb.append("<span class=\"fill-blank-label\">第").append(b + 1).append("空：</span>");
                }
                sb.append("<input type=\"text\" name=\"answer_").append(id)
                  .append("\" class=\"fill-blank-input\" placeholder=\"")
                  .append(blankCount > 1 ? "请输入第" + (b + 1) + "空的答案..." : "请输入你的答案...")
                  .append("\" autocomplete=\"off\">");
                sb.append("</div>");
            }
        } else if (type == 4) {
            // 多选题：checkboxes
            String[] labels = {"A", "B", "C", "D"};
            String[] opts = {optionA, optionB, optionC, optionD};
            sb.append("<p style=\"color:#94a3b8;font-size:0.85rem;margin-bottom:6px;\">（可多选）</p>");
            for (int i = 0; i < 4; i++) {
                if (opts[i] != null && !opts[i].trim().isEmpty()) {
                    sb.append("<label class=\"option\">");
                    sb.append("<input type=\"checkbox\" name=\"answer_").append(id)
                      .append("\" value=\"").append(labels[i]).append("\">");
                    sb.append("<span class=\"option-letter\">").append(labels[i]).append("</span> ");
                    sb.append("<span class=\"option-text\">").append(escapeHtml(opts[i])).append("</span></label>");
                }
            }
        } else if (type == 5) {
            // 简答题：textarea 输入
            sb.append("<div class=\"short-answer-input\">");
            sb.append("<textarea name=\"answer_").append(id)
              .append("\" placeholder=\"请输入你的答案...\" autocomplete=\"off\"></textarea>");
            sb.append("</div>");
        } else if (type == 6) {
            // 编程题：语言标签 + 右上角语言切换 + 代码编辑框 + 「测试用例」面板（本地编译运行，不判分）
            String curLang = normalizeLangCode(language);
            java.util.List<String> langs = getAllowedLanguages();
            if (curLang.isEmpty() || !langs.contains(curLang)) {
                curLang = langs.isEmpty() ? "java" : langs.get(0);
            }
            boolean singleLang = langs.size() <= 1;

            sb.append("<div class=\"code-input\" data-lang=\"").append(escapeHtml(curLang))
              .append("\" data-langs=\"").append(escapeHtml(String.join(",", langs)))
              .append("\" data-qid=\"").append(id)
              .append("\" data-time=\"").append(timeLimitMs > 0 ? timeLimitMs : 2000)
              .append("\" data-mem=\"").append(memoryLimitMb > 0 ? memoryLimitMb : 256)
              .append("\" data-cases=\"").append(escapeHtml(testCases != null ? testCases : "[]"))
              .append("\" data-mode=\"").append(programMode).append("\">");

            sb.append("<div class=\"code-lang-row\">");
            sb.append("<span class=\"code-lang-tag\">🖥️ 语言：<span id=\"codelang_label_").append(id).append("\">")
              .append(escapeHtml(languageLabel(curLang))).append("</span></span>");
            if (singleLang) {
                sb.append("<span class=\"code-lang-lock\">🔒 本题仅支持 ").append(escapeHtml(languageLabel(curLang))).append("</span>");
            } else {
                sb.append("<select class=\"code-lang-select\" onchange=\"switchCodeLang(").append(id).append(", this.value)\">");
                for (String l : langs) {
                    sb.append("<option value=\"").append(escapeHtml(l)).append("\"")
                      .append(l.equals(curLang) ? " selected" : "")
                      .append(">").append(escapeHtml(languageLabel(l))).append("</option>");
                }
                sb.append("</select>");
            }
            sb.append("</div>");

            // 隐藏字段：提交/判题时告知服务器当前所选语言
            sb.append("<input type=\"hidden\" name=\"lang_").append(id).append("\" id=\"codelang_").append(id).append("\" value=\"").append(escapeHtml(curLang)).append("\">");

            // 函数题：只显示函数体，import/函数签名/main 驱动在运行时自动补全
            if (programMode == 1) {
                String[] parts = splitFunctionFramework(starterCode);
                if (parts != null) {
                    String langComment = "python".equals(curLang) ? "#" : "//";
                    String bodyHint = parts[2] + langComment + " 在这里补全函数体";
                    sb.append("<div class=\"code-fn-hint\">🧩 函数题：只写函数体即可，import 与 main 入口会自动补全。</div>");
                    sb.append("<div class=\"code-editor-wrap\"><div class=\"code-line-nums\" aria-hidden=\"true\"></div>");
                    sb.append("<textarea name=\"answer_").append(id)
                      .append("\" class=\"code-editor\" spellcheck=\"false\" autocomplete=\"off\" wrap=\"off\"")
                      .append(" data-fn-prefix=\"").append(escapeHtmlAttr(parts[0]))
                      .append("\" data-fn-suffix=\"").append(escapeHtmlAttr(parts[1]))
                      .append("\" data-prefill=\"").append(escapeHtmlAttr(bodyHint))
                      .append("\">").append(escapeHtml(bodyHint)).append("</textarea>");
                    sb.append("</div>");
                } else {
                    // 旧数据无标记：回退到显示完整框架
                    sb.append("<div class=\"code-editor-wrap\"><div class=\"code-line-nums\" aria-hidden=\"true\"></div>");
                    sb.append("<textarea name=\"answer_").append(id)
                      .append("\" class=\"code-editor\" spellcheck=\"false\" autocomplete=\"off\" wrap=\"off\"")
                      .append(" data-prefill=\"").append(escapeHtmlAttr(starterCode != null ? starterCode : ""))
                      .append("\">")
                      .append(escapeHtml(starterCode)).append("</textarea>");
                    sb.append("</div>");
                }
            } else {
                sb.append("<div class=\"code-editor-wrap\"><div class=\"code-line-nums\" aria-hidden=\"true\"></div>");
                sb.append("<textarea name=\"answer_").append(id)
                  .append("\" class=\"code-editor\" spellcheck=\"false\" autocomplete=\"off\" wrap=\"off\"")
                  .append(" data-prefill=\"").append(escapeHtmlAttr(starterCode != null ? starterCode : ""))
                  .append("\">")
                  .append(escapeHtml(starterCode))
                  .append("</textarea>");
                sb.append("</div>");
            }
            // 测试用例入口：一个按钮从底部弹出半高面板；运行后才会出现「编译器输出」标签
            sb.append("<div class=\"code-test-bar\">");
            sb.append("<button type=\"button\" class=\"code-test-toggle\" onclick=\"toggleTestCase(").append(id).append(", this)\">🧪 测试用例</button>");
            sb.append("</div>");
            sb.append("<div class=\"code-test-pop\" id=\"casepop_").append(id).append("\" style=\"display:none;\">");
            sb.append("<div class=\"code-test-pop-head\">");
            sb.append("<button type=\"button\" class=\"code-test-tab active\" id=\"testtab_").append(id)
              .append("\" onclick=\"showView(").append(id).append(", 'case')\">🧪 测试用例</button>");
            sb.append("<button type=\"button\" class=\"code-test-tab\" id=\"comptab_").append(id)
              .append("\" style=\"display:none;\" onclick=\"showView(").append(id).append(", 'comp')\">🖥 编译器输出</button>");
            sb.append("<button type=\"button\" class=\"code-test-close\" title=\"关闭\" onclick=\"closeTestCase(").append(id).append(")\">×</button>");
            sb.append("</div>");
            // 页面 1：测试用例（输入 + ▶ 运行测试）
            sb.append("<div class=\"code-test-view\" id=\"caseview_").append(id).append("\">");
            sb.append("<textarea class=\"code-run-input\" id=\"runinput_").append(id)
              .append("\" placeholder=\"输入测试数据…\" autocomplete=\"off\"></textarea>");
            sb.append("<div class=\"code-test-pop-foot\">");
            sb.append("<button type=\"button\" class=\"code-run-btn\" onclick=\"runCode(").append(id)
              .append(", null, this)\">▶ 运行测试</button>");
            sb.append("</div>");
            sb.append("</div>");
            // 页面 2：编译器输出（真实编译/运行输出，原始报错不加中文标签）
            sb.append("<div class=\"code-test-view\" id=\"compview_").append(id).append("\" style=\"display:none;\">");
            sb.append("<pre class=\"code-run-out\" id=\"compout_").append(id).append("\">点击「▶ 运行测试」运行后，这里显示编译器的真实输出。</pre>");
            sb.append("</div>");
            sb.append("</div>");
            sb.append("</div>");
        }
        return sb.toString();
    }

    /** 编程语言的中文/友好标签 */
    public String getLanguageLabel() {
        return languageLabel(language);
    }

    /** 编程语言代码 → 友好标签（静态） */
    public static String languageLabel(String code) {
        if (code == null) return "";
        String l = code.trim().toLowerCase();
        if (l.equals("java")) return "Java";
        if (l.equals("python") || l.equals("py") || l.equals("python3")) return "Python";
        if (l.equals("c")) return "C";
        if (l.equals("cpp") || l.equals("c++") || l.equals("cplusplus")) return "C++";
        return code;
    }

    /** 规范化语言代码（供 languages 解析使用） */
    private static String normalizeLangCode(String code) {
        if (code == null) return "";
        String l = code.trim().toLowerCase();
        if (l.equals("python3") || l.equals("py")) return "python";
        if (l.equals("c++") || l.equals("cplusplus")) return "cpp";
        return l;
    }

    /**
     * 允许使用的编程语言列表（有序）。
     * 解析 languages 字段（逗号分隔）；为空则默认四种语言全开，并把当前 language 置顶。
     */
    public List<String> getAllowedLanguages() {
        List<String> list = new ArrayList<>();
        if (languages != null && !languages.trim().isEmpty()) {
            for (String s : languages.split("[,，;；\\s]+")) {
                String norm = normalizeLangCode(s);
                if (!norm.isEmpty() && !list.contains(norm)) list.add(norm);
            }
        }
        if (list.isEmpty()) {
            list.add("java");
            list.add("python");
            list.add("c");
            list.add("cpp");
        }
        // 当前题目语言若不在列表中，置顶（保证 native 语言永远可选且默认选中）
        String cur = normalizeLangCode(language);
        if (!cur.isEmpty() && !list.contains(cur)) {
            list.add(0, cur);
        }
        return list;
    }

    /** 是否只能使用单一语言（语言锁定） */
    public boolean isSingleLanguage() {
        return getAllowedLanguages().size() <= 1;
    }

    /** 统计题干中填空标记 ______ 的数量；若标题无标记则从答案推断（分号分隔数） */
    private int countBlanks(String title) {
        if (title == null) return 0;
        int count = 0;
        java.util.regex.Matcher m = BLANK_PATTERN.matcher(title);
        while (m.find()) count++;
        // 标题无 ______ 标记时，从答案推断空数（AI 提取可能丢失标记）
        if (count == 0 && answer != null && answer.contains("；")) {
            // 答案用中文分号分隔多空：每个分号分隔一个空
            int parts = answer.split("；").length;
            count = Math.max(count, parts);
        }
        return count;
    }

    /** 是否有解析 */
    public boolean hasExplanation() {
        return explanation != null && !explanation.isEmpty();
    }

    /** 是否有 AI 批改评语（填空题） */
    public boolean hasAiJudgment() {
        return aiJudgment != null && !aiJudgment.isEmpty();
    }

    /** HTML 转义，防止题目中的 < > & 被浏览器当成标签吃掉。
     *
     *  LaTeX 公式同样要转义。浏览器解析 HTML 时会把 &lt; 还原成 <，
     *  而 MathJax 读的是 DOM 文本节点，拿到的仍然是真正的 <，公式照常渲染。
     *  反过来，若为了"保护公式"而让 $...$ 原样输出，像
     *  $\begin{cases} 6xy, & 0<x<1 \end{cases}$ 这种内容里的 <x<1
     *  会被浏览器当作未闭合标签，从 < 起后面全被吞掉。 */
    public static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /** 属性值转义：在 escapeHtml 基础上把换行编码为 &#10;，避免 HTML 属性把换行折叠成空格 */
    public static String escapeHtmlAttr(String s) {
        return escapeHtml(s).replace("\n", "&#10;");
    }

    public String getTitleHtml() { return escapeHtml(title); }

    /**
     * 编程题题干 HTML：把换行渲染为 &lt;br&gt;，把 ``` 代码块渲染为 &lt;pre&gt;，
     * 解决“题目挤在一起、输入/输出格式全糊成一团”的问题。
     */
    public String getProgrammingTitleHtml() {
        return formatCodeStatement(title);
    }

    /** 把含换行和 ``` 代码块的题干文本渲染为 HTML */
    public static String formatCodeStatement(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        String[] parts = text.split("```", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i % 2 == 1) {
                // 代码块：去掉开头可能的语言标识行（如 java / cpp / text）
                String code = parts[i];
                int nl = code.indexOf('\n');
                if (nl >= 0) {
                    String first = code.substring(0, nl).trim();
                    if (first.isEmpty() || first.matches("[a-zA-Z+#\\-]+")) {
                        code = code.substring(nl + 1);
                    }
                }
                sb.append("<pre class=\"code-stmt\">").append(escapeHtml(code)).append("</pre>");
            } else {
                // 普通文本：转义后换行转 <br>；【xxx】开头的段落标题加粗放大；
                // 【样例输入】/【样例输出】整段包进可复制的框，并带「复制」按钮
                String[] lines = parts[i].split("\n", -1);
                StringBuilder sampleBuf = null;
                String sampleLabel = null;
                for (int j = 0; j < lines.length; j++) {
                    String line = lines[j];
                    int start = 0;
                    while (start < line.length() && Character.isWhitespace(line.charAt(start))) start++;
                    String trimmed = line.substring(start);
                    int close = trimmed.startsWith("【") ? trimmed.indexOf('】') : -1;
                    if (close > 0) {
                        // 遇到新段落标题：先关闭上一个未关闭的样例块
                        if (sampleBuf != null) {
                            sb.append(renderSampleBlock(sampleLabel, sampleBuf.toString()));
                            sampleBuf = null;
                            sampleLabel = null;
                        }
                        String marker = trimmed.substring(0, close + 1);
                        String rest = trimmed.substring(close + 1);
                        if (marker.contains("样例")) {
                            sampleLabel = marker;
                            sampleBuf = new StringBuilder();
                            if (!rest.isEmpty()) sampleBuf.append(rest.trim());
                        } else {
                            sb.append("<span class=\"code-sec\">").append(escapeHtml(marker)).append("</span>");
                            if (!rest.isEmpty()) sb.append(escapeHtml(rest));
                            if (j < lines.length - 1) sb.append("<br>");
                        }
                    } else {
                        if (sampleBuf != null) {
                            if (sampleBuf.length() > 0) sampleBuf.append('\n');
                            sampleBuf.append(line);
                        } else {
                            sb.append(escapeHtml(line));
                            if (j < lines.length - 1) sb.append("<br>");
                        }
                    }
                }
                if (sampleBuf != null) {
                    sb.append(renderSampleBlock(sampleLabel, sampleBuf.toString()));
                }
            }
        }
        return sb.toString();
    }

    /** 渲染一个可复制的样例块（样例输入 / 样例输出） */
    private static String renderSampleBlock(String label, String content) {
        String body = content == null ? "" : content;
        body = body.replaceAll("^[\\r\\n]+", "");
        while (body.endsWith("\n") || body.endsWith("\r")) {
            body = body.substring(0, body.length() - 1);
        }
        StringBuilder b = new StringBuilder();
        b.append("<div class=\"code-sample\">");
        b.append("<div class=\"code-sample-head\">");
        b.append("<span class=\"code-sec\">").append(escapeHtml(label)).append("</span>");
        b.append("<button type=\"button\" class=\"code-case-btn\" onclick=\"copyCodeSample(this)\">复制</button>");
        b.append("</div>");
        b.append("<pre class=\"code-sample-body\">").append(escapeHtml(body)).append("</pre>");
        b.append("</div>");
        return b.toString();
    }

    /** 去掉短文前缀后的题目文本（已转义，供 JSP 直接输出） */
    public String getQuestionOnlyHtml() { return escapeHtml(getQuestionOnly()); }
    public String getExplanationHtml() { return escapeHtml(explanation); }

    /**
     * 检测题目是否涉及数学内容
     * 用于判断填空题是否需要精确匹配（数学题）还是 AI 语义判断
     */
    public boolean isMathQuestion() {
        String full = (title != null ? title : "") + (answer != null ? answer : "");
        // 检测 LaTeX 数学公式标记
        if (full.contains("$") || full.contains("\\\\frac") || full.contains("\\\\sum")
                || full.contains("\\\\int") || full.contains("\\\\sqrt")) {
            return true;
        }
        // 检测常见数学关键词
        String[] mathKeywords = {"=", "方程", "导数", "积分", "极限", "函数", "计算",
                "sin", "cos", "tan", "log", "ln", "lim", "∑", "∫", "√", "π",
                "x=", "y=", "f(", "g(", "导数", "微分", "矩阵", "向量"};
        for (String kw : mathKeywords) {
            if (full.contains(kw)) return true;
        }
        return false;
    }

    /** 是否包含阅读理解短文（title 以 【 或 「 开头） */
    public boolean hasReadingPassage() {
        return title != null && (title.startsWith("【") || title.startsWith("「"));
    }

    /** 提取阅读理解短文（【...】或「...」之间的内容） */
    public String getReadingPassage() {
        if (title == null) return "";
        for (String[] pair : new String[][]{{"【","】"},{"「","」"}}) {
            int start = title.indexOf(pair[0]);
            int end = title.indexOf(pair[1], start + 1);
            if (start == 0 && end > start) {
                return title.substring(start + 1, end).trim();
            }
        }
        return "";
    }

    /** 去掉短文前缀后的题目文本 */
    public String getQuestionOnly() {
        if (title == null) return "";
        for (String endMark : new String[]{"】","」"}) {
            int end = title.indexOf(endMark);
            if (end > 0 && end < title.length() - 1) {
                return title.substring(end + 1).trim();
            }
        }
        return title;
    }

    // ==================== 英语题型专用方法 ====================

    /** 是否为英语阅读理解题 */
    public boolean isReadingComprehension() {
        return type == 1 && hasReadingPassage();
    }

    /** 是否为英语选词填空题 */
    public boolean isWordCompletion() {
        return type == 3 && (title != null && (title.contains("选词填空") || title.contains("完形填空")));
    }

    /** 是否为英语翻译题 */
    public boolean isTranslation() {
        return type == 5 && (title != null && title.contains("翻译"));
    }

    /** 是否为英语写作题 */
    public boolean isWriting() {
        return type == 5 && (title != null && title.contains("写作"));
    }

    /** 获取英语题型的中文描述 */
    public String getEnglishTypeName() {
        if (isReadingComprehension()) {
            return "阅读理解";
        } else if (isWordCompletion()) {
            return "选词填空";
        } else if (isTranslation()) {
            return "翻译";
        } else if (isWriting()) {
            return "写作";
        }
        return getTypeName();
    }

    /** 获取英语题型的CSS类名 */
    public String getEnglishTypeBadge() {
        if (isReadingComprehension()) {
            return "badge-reading";
        } else if (isWordCompletion()) {
            return "badge-word-fill";
        } else if (isTranslation()) {
            return "badge-translation";
        } else if (isWriting()) {
            return "badge-writing";
        }
        return getTypeBadge();
    }

    /** 获取阅读理解题目的问题列表（短文后的题目） */
    public List<String> getReadingQuestions() {
        List<String> questions = new ArrayList<>();
        String questionOnly = getQuestionOnly();

        // 使用正则匹配问题编号（如 1. What is... 2. When did...）
        Pattern pattern = Pattern.compile("(\\d+[.)]\\s+(.*?)(?=\\s+\\d+[.)]|\\s*$))");
        Matcher matcher = pattern.matcher(questionOnly);

        while (matcher.find()) {
            questions.add(matcher.group(1).trim());
        }

        return questions;
    }

    
    /** 获取阅读理解文章后的问句部分 */
    public String getReadingQuestionsText() {
        if (title == null) return "";
        for (String endMark : new String[]{"】","»"}) {
            int end = title.indexOf(endMark);
            if (end > 0 && end < title.length() - 1) {
                return title.substring(end + 1).trim();
            }
        }
        return "";
    }

    /** 解析阅读理解，返回问题列表（简单版） */
    public List<String> parseReadingQuestions() {
        List<String> questions = new ArrayList<>();
        String questionText = getReadingQuestionsText();

        if (questionText.isEmpty()) {
            return questions;
        }

        // 使用正则匹配每个问题（1. 问题内容）
        Pattern pattern = Pattern.compile("(\\d+[.)]\\s*([^ABCD]+?)(?=\\s*[ABCD]\\s*\\.|\\s*\\d+[.)]|$)");
        Matcher matcher = pattern.matcher(questionText);

        while (matcher.find()) {
            questions.add(matcher.group(0).trim());
        }

        return questions;
    }

    /** 解析阅读理解，返回选项列表 */
    public List<String> parseReadingOptions(int questionIndex) {
        List<String> options = new ArrayList<>();
        String questionText = getReadingQuestionsText();

        if (questionText.isEmpty()) {
            return options;
        }

        // 找到指定索引的问题
        Pattern questionPattern = Pattern.compile("(\\d+[.)]\\s*([^ABCD]+?)(?=\\s*[ABCD]\\s*\\.|\\s*\\d+[.)]|$)");
        Matcher matcher = questionPattern.matcher(questionText);

        int currentQuestion = 0;
        while (matcher.find()) {
            if (currentQuestion == questionIndex) {
                String questionEnd = matcher.group(0);
                int questionStart = questionText.indexOf(questionEnd);
                String remainingText = questionText.substring(questionStart + questionEnd.length());

                // 提取A、B、C、D选项
                Pattern optionPattern = Pattern.compile("([ABCD])\\s*\\.\\s*([^ABCD]+?)(?=\\s*[ABCD]\\s*\\.|$)", Pattern.DOTALL);
                Matcher optionMatcher = optionPattern.matcher(remainingText);

                while (optionMatcher.find()) {
                    options.add(optionMatcher.group(0).trim());
                }
                break;
            }
            currentQuestion++;
        }

        return options;
    }

    /** 获取当前问题对应的正确答案 */
    public String getCurrentAnswer(int questionIndex) {
        // 对于多题阅读理解，我们需要修改存储方式
        // 目前假设只有最后一题的答案被存储
        return answer;
    }

    /** 获取选词填空的选项列表（从题干中提取） */
    public List<String> getWordOptions() {
        List<String> options = new ArrayList<>();

        // 从题干中提取选项 [A] content, [B] content 等
        Pattern pattern = Pattern.compile("\\[([A-Z])\\]\\s*(.+?)(?=\\s*\\[|$)");
        Matcher matcher = pattern.matcher(title);

        while (matcher.find()) {
            options.add(matcher.group(1).toUpperCase() + ". " + matcher.group(2));
        }

        return options;
    }

    /** 获取翻译题目的提示（如中译英/英译中） */
    public String getTranslationHint() {
        if (title == null) return "";

        if (title.contains("中译英")) {
            return "将下面的中文翻译成英文";
        } else if (title.contains("英译中")) {
            return "将下面的英文翻译成中文";
        } else if (title.contains("翻译")) {
            // 根据判断题答案模式推断
            if (answer != null && (answer.startsWith("中") || answer.contains("中"))) {
                return "将下面的英文翻译成中文";
            } else if (answer != null && (answer.startsWith("英") || answer.contains("英"))) {
                return "将下面的中文翻译成英文";
            }
        }

        return "请完成翻译";
    }
}
