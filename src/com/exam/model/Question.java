package com.exam.model;

import java.util.regex.Pattern;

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
                    sb.append(escapeHtml(opts[i])).append("</label>");
                }
            }
        } else if (type == 2) {
            sb.append("<label class=\"option\">");
            sb.append("<input type=\"radio\" name=\"answer_").append(id)
              .append("\" value=\"对\" required>");
            sb.append("<span class=\"option-letter correct\">✓</span> 对</label>");
            sb.append("<label class=\"option\">");
            sb.append("<input type=\"radio\" name=\"answer_").append(id)
              .append("\" value=\"错\">");
            sb.append("<span class=\"option-letter wrong\">✗</span> 错</label>");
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
                    sb.append(escapeHtml(opts[i])).append("</label>");
                }
            }
        } else if (type == 5) {
            // 简答题：textarea 输入
            sb.append("<div class=\"short-answer-input\">");
            sb.append("<textarea name=\"answer_").append(id)
              .append("\" placeholder=\"请输入你的答案...\" autocomplete=\"off\"></textarea>");
            sb.append("</div>");
        }
        return sb.toString();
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
     *  会保护 LaTeX 数学块（$...$ / $$...$$ / \(...\) / \[...\]）内的内容不被转义，
     *  避免 MathJax 渲染时因 &lt; 等实体导致公式显示异常。 */
    public static String escapeHtml(String s) {
        if (s == null) return "";
        // 1. 提取所有 LaTeX 数学块，用占位符替换
        java.util.List<String> mathBlocks = new java.util.ArrayList<>();
        StringBuilder sb = new StringBuilder();
        int i = 0;
        int len = s.length();
        while (i < len) {
            // 匹配 $$...$$ (多行)
            if (i + 1 < len && s.charAt(i) == '$' && s.charAt(i+1) == '$') {
                int end = s.indexOf("$$", i + 2);
                if (end >= 0) {
                    mathBlocks.add(s.substring(i, end + 2));
                    sb.append("￰D").append(mathBlocks.size() - 1).append("￰");
                    i = end + 2;
                    continue;
                }
            }
            // 匹配 $...$ (单行，不跨换行)
            if (s.charAt(i) == '$') {
                int end = -1;
                for (int j = i + 1; j < len; j++) {
                    if (s.charAt(j) == '$' && (j == 0 || s.charAt(j-1) != '\\')) {
                        end = j;
                        break;
                    }
                    if (s.charAt(j) == '\n' || s.charAt(j) == '\r') break;
                }
                if (end > i) {
                    mathBlocks.add(s.substring(i, end + 1));
                    sb.append("￰M").append(mathBlocks.size() - 1).append("￰");
                    i = end + 1;
                    continue;
                }
            }
            // 匹配 \(...\)
            if (i + 1 < len && s.charAt(i) == '\\' && s.charAt(i+1) == '(') {
                int end = s.indexOf("\\)", i + 2);
                if (end >= 0) {
                    mathBlocks.add(s.substring(i, end + 2));
                    sb.append("￰P").append(mathBlocks.size() - 1).append("￰");
                    i = end + 2;
                    continue;
                }
            }
            // 匹配 \[...\]
            if (i + 1 < len && s.charAt(i) == '\\' && s.charAt(i+1) == '[') {
                int end = s.indexOf("\\]", i + 2);
                if (end >= 0) {
                    mathBlocks.add(s.substring(i, end + 2));
                    sb.append("￰B").append(mathBlocks.size() - 1).append("￰");
                    i = end + 2;
                    continue;
                }
            }
            sb.append(s.charAt(i));
            i++;
        }

        // 2. 对非数学部分做 HTML 转义
        String escaped = sb.toString()
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");

        // 3. 恢复数学块（￰ 不含 HTML 特殊字符，不会被转义破坏）
        for (int k = 0; k < mathBlocks.size(); k++) {
            String ph = "￰";
            escaped = escaped.replace(ph + "D" + k + ph, mathBlocks.get(k));
            escaped = escaped.replace(ph + "M" + k + ph, mathBlocks.get(k));
            escaped = escaped.replace(ph + "P" + k + ph, mathBlocks.get(k));
            escaped = escaped.replace(ph + "B" + k + ph, mathBlocks.get(k));
        }

        return escaped;
    }

    public String getTitleHtml() { return escapeHtml(title); }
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
}
