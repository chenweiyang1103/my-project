package com.exam.service;

import com.exam.model.Question;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;

/**
 * AI 出题服务
 * 调用 AI API 根据主题/难度/题型/数量自动生成题目
 *
 * 兼容 OpenAI 和 Anthropic 两种 API 格式
 */
public class AIService {

    private final String apiKey;
    private final String apiUrl;
    private final String model;
    private final int maxTokens;
    private final int timeoutMs;
    private final double temperature;
    private final String visionUrl;
    private final String visionModel;

    /**
     * 加载配置，优先级：环境变量 > 外部配置文件 > classpath apikey.properties
     */
    public AIService() throws IOException {
        Properties props = new Properties();

        // 1. 尝试从 classpath 加载默认配置
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("apikey.properties")) {
            if (in != null) {
                props.load(in);
            }
        }

        // 2. 尝试从外部配置文件加载（通过系统属性指定路径）
        String externalConfig = System.getProperty("ai.config.file");
        if (externalConfig != null && !externalConfig.trim().isEmpty()) {
            java.io.File extFile = new java.io.File(externalConfig.trim());
            if (extFile.exists()) {
                try (InputStream in = new java.io.FileInputStream(extFile)) {
                    Properties extProps = new Properties();
                    extProps.load(in);
                    props.putAll(extProps); // 外部配置覆盖 classpath 默认值
                }
            }
        }

        // 3. 环境变量覆盖（优先级最高）
        overrideFromEnv(props, "AI_API_KEY", "api.key");
        overrideFromEnv(props, "AI_API_URL", "api.url");
        overrideFromEnv(props, "AI_MODEL", "api.model");
        overrideFromEnv(props, "AI_MAX_TOKENS", "api.max_tokens");
        overrideFromEnv(props, "AI_TIMEOUT_MS", "api.timeout_ms");
        overrideFromEnv(props, "AI_TEMPERATURE", "api.temperature");

        this.apiKey = props.getProperty("api.key", "").trim();
        this.apiUrl = props.getProperty("api.url", "https://api.deepseek.com/v1/chat/completions").trim();
        this.model = props.getProperty("api.model", "deepseek-chat").trim();
        this.maxTokens = Integer.parseInt(props.getProperty("api.max_tokens", "4096").trim());
        this.timeoutMs = Integer.parseInt(props.getProperty("api.timeout_ms", "60000").trim());
        this.temperature = Double.parseDouble(props.getProperty("api.temperature", "0.85").trim());
        this.visionUrl = props.getProperty("vision.url", this.apiUrl).trim();
        this.visionModel = props.getProperty("vision.model", this.model).trim();

        if (apiKey.isEmpty() || apiKey.equals("your-api-key-here")) {
            throw new IOException("请在 apikey.properties 中配置有效的 API 密钥，"
                    + "或设置环境变量 AI_API_KEY。"
                    + "可参考 apikey.properties.template 模板文件。");
        }
    }

    /** 用环境变量覆盖配置 */
    private void overrideFromEnv(Properties props, String envKey, String propKey) {
        String value = System.getenv(envKey);
        if (value != null && !value.trim().isEmpty()) {
            props.setProperty(propKey, value.trim());
        }
    }

    /**
     * AI 视觉识别：将图片用 vision 模型转文字
     * @param images 页面图片列表
     * @return 识别出的文字内容
     */
    public String visionOcr(java.util.List<java.awt.image.BufferedImage> images) throws IOException {
        // 每页图片压缩为 JPEG base64
        JSONArray imageContents = new JSONArray();
        imageContents.put(new JSONObject("{\"type\":\"text\",\"text\":\"请逐一识别以下图片中的全部文字内容，包括题目、选项、公式符号等。直接输出识别结果，不要加任何说明。\"}"));
        for (java.awt.image.BufferedImage img : images) {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(img, "JPEG", bos);
            String b64 = java.util.Base64.getEncoder().encodeToString(bos.toByteArray());
            imageContents.put(new JSONObject(
                "{\"type\":\"image_url\",\"image_url\":{\"url\":\"data:image/jpeg;base64," + b64 + "\"}}"));
        }

        JSONObject body = new JSONObject();
        body.put("model", visionModel);
        body.put("max_tokens", 4096);
        JSONArray messages = new JSONArray();
        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", imageContents);
        messages.put(userMsg);
        body.put("messages", messages);

        String resp = httpPostWithLog(visionUrl, body.toString(), "vision", "OCR图片识别");
        return extractContent(resp);
    }

    /**
     * 调用 AI 批改填空题答案
     * @param question  填空题及其参考答案
     * @param userAnswer 学生填写的答案
     * @return JSON 格式的批改结果: {correct: boolean, score: int, judgment: string}
     */
    public String judgeFillBlank(Question question, String userAnswer) throws IOException {
        if (userAnswer == null || userAnswer.trim().isEmpty()) {
            return "{\"correct\":false,\"score\":0,\"judgment\":\"未作答\"}";
        }

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 512);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", "你是一个严格的阅卷老师。你的任务是判断学生的填空题答案是否正确。\n"
                + "规则：\n"
                + "1. 语义等价即可算对（不需要逐字匹配）\n"
                + "2. 核心意思/关键术语正确即可\n"
                + "3. 数学答案：数值等价即可。例如：\"1/2\"=\"0.5\"=\"二分之一\"=\"50%\"=\"½\"；\"x^2\"=\"x²\"；\"3.14\"≈\"π\"\n"
                + "4. 英文大小写不敏感，中英文同义词可接受\n"
                + "5. 多个可接受答案用分号或\"或\"分隔时，学生只需答出其一即可\n"
                + "\n"
                + "返回严格的 JSON 格式，不要其他内容：\n"
                + "{\"correct\": true/false, \"score\": 0-该题分值, \"judgment\": \"简短评语，说明为什么对/错\"}");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "题目：" + question.getTitle() + "\n"
                + "参考答案：" + (question.getAnswer() != null ? question.getAnswer() : "") + "\n"
                + "该题分值：" + question.getScore() + "\n"
                + "学生答案：" + userAnswer.trim() + "\n"
                + "\n请批改并返回 JSON。");
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade",
            "填空批改:" + (question.getTitle() != null ? question.getTitle().substring(0, Math.min(30, question.getTitle().length())) : ""));
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        try {
            new JSONObject(jsonStr);
            return jsonStr;
        } catch (Exception e) {
            try {
                String repaired = repairJSON(jsonStr);
                new JSONObject(repaired);
                return repaired;
            } catch (Exception e2) {
                return "{\"correct\":false,\"score\":0,\"judgment\":\"AI 批改异常，请联系老师\"}";
            }
        }
    }

    /**
     * 根据主专题，让 AI 分析出具体的子知识点列表
     * @param topic 主专题
     * @return 子知识点数组
     */
    public String[] suggestSubTopics(String topic) throws IOException {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 1024);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", "你是一个教育专家。用户给你一个学科或大专题名称，你需要列出该专题下5-8个具体的关键知识点。"
                + "只返回一个 JSON 数组，每个元素是字符串。不要包含任何其他文字。例如输入\"Java基础\"，"
                + "返回 [\"面向对象\",\"异常处理\",\"集合框架\",\"多线程\",\"IO流\",\"泛型\",\"注解\"]");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", topic);
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);

        // 先用 extractJSON 清洗 AI 返回内容（去除 Markdown 代码块等包装），
        // 再解析 JSON 数组。与 generateQuestions() 保持一致。
        String jsonStr = extractJSON(rawText);

        // 解析 JSON 数组
        try {
            JSONArray arr = new JSONArray(jsonStr);
            String[] result = new String[arr.length()];
            for (int i = 0; i < arr.length(); i++) {
                result[i] = arr.getString(i);
            }
            return result;
        } catch (Exception e) {
            // 尝试从文本中提取
            String cleaned = jsonStr.replaceAll("^\\[|\\]$", "").replaceAll("\"", "");
            String[] parts = cleaned.split(",");
            for (int i = 0; i < parts.length; i++) {
                parts[i] = parts[i].trim();
            }
            return parts;
        }
    }

    /**
     * 根据教案文本内容，让 AI 提取关键知识点列表
     * @param materialText 从 PPT/文档/PDF 中提取的文本内容
     * @return 知识点数组（3-8个）
     */
    public String[] suggestMaterialTopics(String materialText) throws IOException {
        // 截断过长的文本，与 generateFromMaterial 保持一致
        final int MAX_CHARS = 12000;
        String text = materialText.length() > MAX_CHARS
            ? materialText.substring(0, MAX_CHARS) : materialText;

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 1024);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", "你是一个教育专家。用户给你一段教案/课件文本，你需要从中提取出3-8个关键知识点。"
                + "只返回一个 JSON 数组，每个元素是字符串。不要包含任何其他文字。"
                + "例如输入一段关于\"计算机网络\"的教案，返回 [\"OSI七层模型\",\"TCP三次握手\",\"IP地址分类\",\"子网掩码\",\"路由协议\"]"
                + "知识点命名应简洁明确，每个知识点不超过10个字。");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "请从以下教案内容中提取关键知识点：\n\n" + text);
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        try {
            JSONArray arr = new JSONArray(jsonStr);
            String[] result = new String[arr.length()];
            for (int i = 0; i < arr.length(); i++) {
                result[i] = arr.getString(i);
            }
            return result;
        } catch (Exception e) {
            String cleaned = jsonStr.replaceAll("^\\[|\\]$", "").replaceAll("\"", "");
            String[] parts = cleaned.split(",");
            for (int i = 0; i < parts.length; i++) {
                parts[i] = parts[i].trim();
            }
            return parts;
        }
    }

    /**
     * @param topic      知识点/主题
     * @param difficulty 难度: 1-简单, 2-中等, 3-困难
     * @param type       题型: 1-单选, 2-判断, 3-填空
     * @param count      数量
     * @return 题目列表，每道题有临时序号 ID (1, 2, 3...)
     */
    public List<Question> generateQuestions(String topic, int difficulty, int type, int count) throws IOException {
        if (count <= 0) {
            return new ArrayList<>();
        }

        // ===== 1. 构造请求体 =====
        boolean isReadingMode = topic.contains("阅读") || topic.contains("完形") || topic.contains("cloze");
        JSONObject body = new JSONObject();
        body.put("model", model);
        // 阅读理解需要更大的 token 限制（短文+5道题+选项+解析）
        body.put("max_tokens", isReadingMode ? 8192 : maxTokens);
        body.put("temperature", temperature);

        JSONArray messages = new JSONArray();

        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", buildSystemPrompt());
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", buildUserPrompt(topic, difficulty, type, count));
        messages.put(userMsg);

        body.put("messages", messages);

        // ===== 2. 发起 HTTP 请求 =====
        String responseBody;
        try {
            responseBody = httpPostWithLog(apiUrl, body.toString(), "generate", topic);
        } catch (IOException e) {
            throw new IOException("AI API 请求失败: " + e.getMessage(), e);
        }

        // ===== 3. 解析响应（兼容 OpenAI / Anthropic 格式）=====
        String rawText = extractContent(responseBody);

        // ===== 4. 提取并解析 JSON =====
        return parseQuestions(rawText);
    }

    /**
     * 根据教案文本内容，AI 分析并生成题目（一次请求生成多题型）
     * 避免多次并行调用重复传材料文本，大幅提升生成速度
     * @param materialText  从 PPT/文档中提取的文本内容
     * @param topic         教师指定的主题（可选，为空则 AI 自动识别）
     * @param difficulty    难度: 1-简单, 2-中等, 3-困难
     * @param singleNum     单选题数量
     * @param judgeNum      判断题数量
     * @param fillNum       填空题数量
     * @param multiNum      多选题数量
     * @return 题目列表
     */
    public List<Question> generateFromMaterialAll(String materialText, String topic,
                                                   int difficulty,
                                                   int singleNum, int judgeNum,
                                                   int fillNum, int multiNum) throws IOException {
        int total = singleNum + judgeNum + fillNum + multiNum;
        if (total <= 0) {
            return new ArrayList<>();
        }
        // 截断过长文本，减少 token 消耗加速响应
        final int MAX_CHARS = 10000;
        if (materialText.length() > MAX_CHARS) {
            materialText = materialText.substring(0, MAX_CHARS) + "\n...(已截断)";
        }

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 3072);
        body.put("temperature", temperature);

        JSONArray messages = new JSONArray();

        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "你是出题专家。根据教案文本生成考试题目，返回纯JSON对象（不要Markdown）。\n"
            + "格式: {\"single\":[单选题数组],\"judge\":[判断题数组],\"fill\":[填空题数组],\"multi\":[多选题数组]}\n"
            + "数量为0的题型填空数组[]。每题字段: type(1单选/2判断/3填空/4多选), title, optionA-D, answer, explanation, score(默认5)。\n"
            + "单选/多选必须四个选项都不为空。判断option填\"\"，answer填\"对\"或\"错\"。填空用______标记。多选answer如\"ABC\"。\n"
            + "LaTeX数学公式: 行内$...$，块级$$...$$，JSON内反斜杠双转义\\\\。\n"
            + "禁止编造教案中不存在的概念，题目覆盖不同知识点避免雷同。");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", buildMaterialAllUserPrompt(materialText, topic, difficulty,
                singleNum, judgeNum, fillNum, multiNum));
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "generate",
            "教案出题:" + (topic != null ? topic : "自动识别"));
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        // 解析合并各题型
        List<Question> result = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(jsonStr);
            int idCounter = 0;
            for (String typeKey : new String[]{"single", "judge", "fill", "multi"}) {
                if (root.has(typeKey)) {
                    JSONArray arr = root.getJSONArray(typeKey);
                    for (int i = 0; i < arr.length(); i++) {
                        Question q = buildQuestion(arr.getJSONObject(i), ++idCounter,
                                new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new java.util.Date()));
                        if (q != null) result.add(q);
                    }
                }
            }
        } catch (Exception e) {
            // 回退：尝试按数组解析（AI 可能忽略指令返回数组）
            try {
                result = parseQuestions(jsonStr);
            } catch (Exception e2) {
                throw new IOException("AI 生成题目解析失败: " + e.getMessage(), e);
            }
        }
        if (result.isEmpty()) {
            throw new IOException("AI 未能生成任何题目，请重试");
        }
        return result;
    }

    /**
     * 教案材料多题型出题 - 用户提示词
     */
    private String buildMaterialAllUserPrompt(String materialText, String topic,
                                               int difficulty,
                                               int singleNum, int judgeNum,
                                               int fillNum, int multiNum) {
        String diffLabel;
        switch (difficulty) {
            case 1: diffLabel = "简单（考察基础概念）"; break;
            case 3: diffLabel = "困难（深入理解和综合运用）"; break;
            default: diffLabel = "中等（理解与应用）"; break;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("请根据以下教案内容生成题目。\n");
        if (topic != null && !topic.trim().isEmpty()) {
            sb.append("重点围绕主题：「").append(topic).append("」。\n");
        } else {
            sb.append("请自动识别教案中的核心知识点并据此出题。\n");
        }
        sb.append("难度：").append(diffLabel).append("\n");
        sb.append("数量要求：");
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (singleNum > 0) parts.add(singleNum + " 道单选题");
        if (judgeNum > 0) parts.add(judgeNum + " 道判断题");
        if (fillNum > 0) parts.add(fillNum + " 道填空题");
        if (multiNum > 0) parts.add(multiNum + " 道多选题");
        sb.append(String.join("、", parts)).append("。\n");
        sb.append("\n【教案内容】\n");
        sb.append(materialText);
        sb.append("\n\n只返回 JSON 对象（非数组，不用代码块），键名：single/judge/fill/multi。")
          .append("若某题型数量为 0，对应值填空数组 []。")
          .append("严禁出教科书经典例题！每道题都必须是原创的，数字、场景、问法都不能与常见题库雷同。")
          .append("本次唯一标识: ").append(Long.toHexString(System.nanoTime()));
        return sb.toString();
    }

    /**
     * 根据教案文本生成单一题型（供仿卷等场景使用）
     */
    public List<Question> generateFromMaterial(String materialText, String topic,
                                                int difficulty, int type, int count) throws IOException {
        if (count <= 0) return new ArrayList<>();
        final int MAX_CHARS = 12000;
        if (materialText.length() > MAX_CHARS) {
            materialText = materialText.substring(0, MAX_CHARS) + "\n...(内容已截断)";
        }
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", maxTokens);
        body.put("temperature", temperature);
        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", buildMaterialSystemPrompt());
        messages.put(sysMsg);
        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", buildMaterialUserPrompt(materialText, topic, difficulty, type, count));
        messages.put(userMsg);
        body.put("messages", messages);
        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);
        return parseQuestions(rawText);
    }

    /**
     * 分析文件内容 → 识别题型结构和数量 → 生成同结构新试卷
     * @return JSON: {"structure":[{"type":1,"name":"单选题","count":7},...], "questions":[...]}
     */
    public JSONObject generateExamPaper(String materialText, String topic) throws IOException {
        final int MAX_CHARS = 12000;
        if (materialText.length() > MAX_CHARS) {
            materialText = materialText.substring(0, MAX_CHARS) + "\n...(内容已截断)";
        }

        // 第一步：分析题型结构 + 逐题提取知识点
        JSONObject body1 = new JSONObject();
        body1.put("model", model);
        body1.put("max_tokens", 1024);
        JSONArray msgs1 = new JSONArray();
        JSONObject sys1 = new JSONObject();
        sys1.put("role", "system");
        sys1.put("content",
            "你是试卷分析专家。分析试卷内容，逐题识别每道题考察的知识点。\n"
            + "返回纯JSON:{\"structure\":[{\"type\":1,\"name\":\"单选题\",\"count\":5,\"topics\":[\"知识点1\",\"知识点2\",...]},...]}\n"
            + "题型type对照(极其重要, 必须准确区分):\n"
            + "  1=单选(有ABCD四个选项)\n"
            + "  2=判断(只有对/错两个选项的判断题。极其罕见！数学试卷基本没有判断题)\n"
            + "  3=填空(有横线______填答案,无ABCD选项)\n"
            + "  4=多选(有ABCD多个正确选项)\n"
            + "  5=解答题(含计算题、证明题、简答题、综合应用题等需要写出过程的题型)\n"
            + "【重要】数学/理科试卷中，计算题、证明题、推导题都是解答题(type=5)，绝对不要识别为判断题！\n"
            + "只有明确标注\"判断题\"且答案为\"对/错\"或\"√/×\"的才算判断题(type=2)。\n"
            + "如果原卷没有判断题，不要凭空添加判断题分类。\n"
            + "name字段请根据实际题型命名(如\"解答题\"、\"计算题\"、\"证明题\")，不要统一叫\"简答题\"。\n"
            + "topics数组必须按原卷题目顺序，列出每道题考察的核心知识点。\n"
            + "每个知识点用简洁术语命名（如\"极大似然估计\"、\"条件概率\"、\"中心极限定理\"），不超过10个字。\n"
            + "如果原卷同一知识点出现多次（如多道题考极大似然估计），topics中也要出现多次。\n"
            + "topics数量必须等于count。只返回JSON对象, 不要其他内容。");
        msgs1.put(sys1);
        JSONObject user1 = new JSONObject();
        user1.put("role", "user");
        user1.put("content", "请分析以下试卷的题型结构：\n\n" + materialText);
        msgs1.put(user1);
        body1.put("messages", msgs1);
        String resp1 = httpPostWithLog(apiUrl, body1.toString(), "analyze", "仿卷分析:" + (topic != null ? topic : ""));
        JSONObject analysis = new JSONObject(extractJSON(extractContent(resp1)));

        // 第二步：按结构逐题型生成题目；OCR 文本结构混乱时用默认题型兜底
        JSONArray structure = analysis.optJSONArray("structure");
        if (structure == null || structure.length() == 0) {
            System.err.println("[generateExamPaper] 结构分析返回空，使用默认题型");
            structure = new JSONArray();
            structure.put(new JSONObject("{\"type\":1,\"name\":\"单选题\",\"count\":5,\"topics\":[]}"));
            structure.put(new JSONObject("{\"type\":3,\"name\":\"填空题\",\"count\":3,\"topics\":[]}"));
            structure.put(new JSONObject("{\"type\":5,\"name\":\"解答题\",\"count\":3,\"topics\":[]}"));
        }
        System.out.println("[generateExamPaper] 结构分析结果: " + structure.length() + " 个题型");
        JSONArray allQuestions = new JSONArray();
        // 修正后的 structure：count 字段与实际问题数量对齐
        JSONArray fixedStructure = new JSONArray();

        for (int i = 0; i < structure.length(); i++) {
            JSONObject item = structure.getJSONObject(i);
            int type = item.getInt("type");
            int requestedCount = item.getInt("count");

            // 提取该题型下每道题的知识点列表，topics 长度作为权威数量
            // （AI 在 Step1 中被告知 topics 数量必须等于 count，但偶尔会不一致）
            String topicsList = "";
            JSONArray topicsArr = null;
            int topicCount = requestedCount;
            if (item.has("topics")) {
                topicsArr = item.getJSONArray("topics");
                topicCount = topicsArr.length();
                StringBuilder sb = new StringBuilder();
                for (int t = 0; t < topicsArr.length(); t++) {
                    if (t > 0) sb.append("、");
                    sb.append(topicsArr.getString(t));
                }
                topicsList = sb.toString();
                System.out.println("[generateExamPaper] 题型 type=" + type + " 知识点(" + topicCount + "个): " + topicsList);
            }

            // 以 topics 实际数量为权威 count（AI 被告知每个知识点一道题）
            int count = topicCount > 0 ? topicCount : requestedCount;
            if (count != requestedCount) {
                System.out.println("[generateExamPaper] count 修正: " + requestedCount + " → " + count);
            }
            // 解答题每道都很长，单次请求生成太多容易截断 → 拆成小批
            if (type == 5 && count > 3) {
                System.out.println("[generateExamPaper] 解答题" + count + "道过多，分批生成");
                int batchSize = 3;
                for (int batch = 0; batch < count; batch += batchSize) {
                    int end = Math.min(batch + batchSize, count);
                    int batchCount = end - batch;
                    JSONArray batchTopics = new JSONArray();
                    for (int t = batch; t < end && t < topicsArr.length(); t++) {
                        batchTopics.put(topicsArr.getString(t));
                    }
                    generateQuestionsForType(materialText, type, batchCount, batchTopics, allQuestions);
                }
                // 更新结构中的 count 需要等生成完后才知道
                // 先记录结构条目，后面统一修正
                JSONObject fixedItem = new JSONObject();
                fixedItem.put("type", type);
                fixedItem.put("name", item.optString("name", "解答题"));
                fixedItem.put("count", 0); // 占位，稍后修正
                fixedItem.put("_pending", true);
                fixedStructure.put(fixedItem);
                continue;
            }

            generateQuestionsForType(materialText, type, count, topicsArr, allQuestions);

            // 记录修正后的结构
            JSONObject fixedItem = new JSONObject();
            fixedItem.put("type", type);
            fixedItem.put("name", item.optString("name", getDefaultTypeName(type)));
            fixedItem.put("count", Math.min(count, allQuestions.length())); // 临时，后面统一计算
            fixedItem.put("_pending", true);
            fixedStructure.put(fixedItem);
        }

        // 统一修正结构：按 type 合并，以实际题目数量为准
        JSONArray mergedStructure = mergeStructureByType(fixedStructure, allQuestions);
        System.out.println("[generateExamPaper] 最终结构: " + mergedStructure.toString());

        JSONObject result = new JSONObject();
        result.put("structure", mergedStructure);
        result.put("questions", allQuestions);
        return result;
    }

    /** 抽取出的题目生成逻辑（供 generateExamPaper 分批调用） */
    private void generateQuestionsForType(String materialText, int type, int count,
                                          JSONArray topicsArr, JSONArray allQuestions)
            throws IOException {
        // 构建 topicsList
        String topicsList = "";
        if (topicsArr != null && topicsArr.length() > 0) {
            StringBuilder sb = new StringBuilder();
            for (int t = 0; t < topicsArr.length(); t++) {
                if (t > 0) sb.append("、");
                sb.append(topicsArr.getString(t));
            }
            topicsList = sb.toString();
        }

        JSONObject body2 = new JSONObject();
        body2.put("model", model);
        body2.put("max_tokens", maxTokens);
        body2.put("temperature", temperature);
        JSONArray msgs2 = new JSONArray();
        JSONObject sys2 = new JSONObject();
        sys2.put("role", "system");
        sys2.put("content", buildSimExamSystemPrompt());
        msgs2.put(sys2);
        JSONObject user2 = new JSONObject();
        user2.put("role", "user");
        user2.put("content", buildSimExamUserPrompt(materialText, type, count, topicsList));
        msgs2.put(user2);
        body2.put("messages", msgs2);

        String resp2 = httpPostWithLog(apiUrl, body2.toString(), "generate", "仿卷出题");
        String raw2 = extractContent(resp2);
        try {
            List<Question> parsed = parseQuestions(raw2);
            int before = allQuestions.length();
            int added = 0;
            for (Question q : parsed) {
                if (added >= count) break; // 裁剪：不超过请求数量
                q.setType(type);
                JSONObject qj = new JSONObject();
                qj.put("type", q.getType());
                qj.put("title", q.getTitle());
                qj.put("optionA", q.getOptionA() != null ? q.getOptionA() : "");
                qj.put("optionB", q.getOptionB() != null ? q.getOptionB() : "");
                qj.put("optionC", q.getOptionC() != null ? q.getOptionC() : "");
                qj.put("optionD", q.getOptionD() != null ? q.getOptionD() : "");
                qj.put("answer", q.getAnswer() != null ? q.getAnswer() : "");
                qj.put("referenceAnswer", q.getReferenceAnswer() != null ? q.getReferenceAnswer() : "");
                qj.put("explanation", q.getExplanation() != null ? q.getExplanation() : "");
                qj.put("score", q.getScore());
                allQuestions.put(qj);
                added++;
            }
            int after = allQuestions.length();
            if (added < count) {
                System.err.println("[generateExamPaper] 题型 type=" + type
                    + " 生成不足：期望 " + count + " 题，实际 " + added + " 题");
            }
            System.out.println("[generateExamPaper] 题型 type=" + type + " 成功生成 " + added + " 题");
        } catch (Exception e) {
            System.err.println("[generateExamPaper] 题型 type=" + type + " 解析失败: " + e.getMessage());
            System.err.println("[generateExamPaper] raw(前300): " + raw2.substring(0, Math.min(300, raw2.length())));
        }
    }

    /** 根据实际题目数据合并/修正结构 */
    private JSONArray mergeStructureByType(JSONArray rawStructure, JSONArray allQuestions) {
        // 统计各题型实际数量
        java.util.Map<Integer, Integer> actualCounts = new java.util.LinkedHashMap<>();
        java.util.Map<Integer, String> typeNames = new java.util.LinkedHashMap<>();
        for (int i = 0; i < allQuestions.length(); i++) {
            JSONObject q = allQuestions.getJSONObject(i);
            int t = q.optInt("type", 0);
            actualCounts.put(t, actualCounts.getOrDefault(t, 0) + 1);
            if (!typeNames.containsKey(t)) {
                typeNames.put(t, getDefaultTypeName(t));
            }
        }

        // 保留原始结构中的 name（如果 AI 给了更具体的名称）
        for (int i = 0; i < rawStructure.length(); i++) {
            JSONObject item = rawStructure.getJSONObject(i);
            int t = item.getInt("type");
            String name = item.optString("name", "");
            if (!name.isEmpty() && !"未知".equals(name)) {
                typeNames.put(t, name);
            }
        }

        JSONArray result = new JSONArray();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        // 按原始结构顺序输出
        for (int i = 0; i < rawStructure.length(); i++) {
            JSONObject item = rawStructure.getJSONObject(i);
            int t = item.getInt("type");
            if (seen.contains(t)) continue; // 合并同类型条目
            seen.add(t);
            int actual = actualCounts.getOrDefault(t, 0);
            if (actual == 0) continue; // 没有生成任何题目的类型不显示
            JSONObject merged = new JSONObject();
            merged.put("type", t);
            merged.put("name", typeNames.getOrDefault(t, getDefaultTypeName(t)));
            merged.put("count", actual);
            result.put(merged);
        }
        return result;
    }

    /** 题型默认名称 */
    private String getDefaultTypeName(int type) {
        switch (type) {
            case 1: return "单选题";
            case 2: return "判断题";
            case 3: return "填空题";
            case 4: return "多选题";
            case 5: return "解答题";
            default: return "未知";
        }
    }

    // ==================== 响应解析 ====================

    /**
     * 分析上传的试卷文本，返回各题型数量分布
     * @param materialText 从试卷文件中提取的文本
     * @return JSON: {"single": N, "judge": N, "fill": N, "multi": N, "short": N}
     */
    public JSONObject analyzeExamPaper(String materialText) throws IOException {
        final int MAX_CHARS = 12000;
        String text = materialText.length() > MAX_CHARS
            ? materialText.substring(0, MAX_CHARS) : materialText;

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 512);

        JSONArray messages = new JSONArray();

        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", "你是一个试卷分析助手。用户给你一份试卷内容，你需要分析其中的题型分布（单选题、判断题、填空题、多选题、解答题各多少道）。\n"
                + "只返回一个 JSON 对象，字段为：single(单选题数量), judge(判断题数量), fill(填空题数量), multi(多选题数量), short(解答题数量，含计算/证明/简答/综合题)。\n"
                + "【极其重要——判断题识别规则】\n"
                + "判断题（是非题）是要求判断对错的题目，通常有\"正确/错误\"、\"对/错\"、\"√/×\"等选项。\n"
                + "数学试卷中极少出现判断题！计算题、证明题、简答题都属于解答题(type=short)，不是判断题！\n"
                + "只有明确标注为\"判断题\"或\"是非题\"且答案为\"对/错\"或\"√/×\"的才算判断题。\n"
                + "如果试卷中没有明显的判断题部分，judge字段必须设为0。\n"
                + "不要包含任何其他文字。例如: {\"single\":5,\"judge\":0,\"fill\":2,\"multi\":1,\"short\":3}");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "请分析以下试卷中的题型分布：\n\n" + text);
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        try {
            return new JSONObject(jsonStr);
        } catch (Exception e) {
            throw new IOException("AI 分析试卷题型失败: " + e.getMessage(), e);
        }
    }

    /**
     * 生成简答题
     * @param topic      主题/知识点
     * @param difficulty 难度: 1-简单, 2-中等, 3-困难
     * @param count      数量
     * @return 题目列表
     */
    public List<Question> generateShortAnswer(String topic, int difficulty, int count) throws IOException {
        if (count <= 0) {
            return new ArrayList<>();
        }

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", maxTokens);
        body.put("temperature", temperature);

        JSONArray messages = new JSONArray();

        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", buildShortAnswerSystemPrompt());
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", buildShortAnswerUserPrompt(topic, difficulty, count));
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);
        return parseQuestions(rawText);
    }

    /**
     * 根据教案材料生成简答题（题型 5），基于文件内容而非只靠主题
     */
    public List<Question> generateShortAnswerFromMaterial(String materialText, String topic,
                                                           int difficulty, int count) throws IOException {
        if (count <= 0) return new ArrayList<>();
        final int MAX_CHARS = 12000;
        if (materialText.length() > MAX_CHARS) {
            materialText = materialText.substring(0, MAX_CHARS) + "\n...(内容已截断)";
        }
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", maxTokens);
        body.put("temperature", temperature);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "你是出题专家。根据教案文本生成解答题（type=5），返回纯JSON数组。\n"
            + "每题字段: type填5, title(题干), optionA-D填\"\", answer(参考答案要点), referenceAnswer(同answer), explanation(解析), score(默认10)。\n"
            + "若教案涉及数学内容，解答题必须包含完整已知条件和求解目标，使用LaTeX公式（行内$...$，块级$$...$$，JSON内反斜杠双转义\\\\）。\n"
            + "若教案涉及数学，可出计算题、证明题、综合应用题，参考答案包含关键步骤。\n"
            + "若教案非数学，可出简答题，参考答案包含2-3个关键要点。\n"
            + "题目必须基于教案内容，严禁编造无关概念。不要Markdown代码块。");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "生成 " + count + " 道简答题。"
            + "难度：" + (difficulty == 1 ? "简单" : difficulty == 3 ? "困难" : "中等") + "。"
            + (topic != null && !topic.trim().isEmpty() ? "围绕主题：「" + topic + "」。\n" : "")
            + "\n【教案内容】\n" + materialText
            + "\n\n只返回 JSON 数组。唯一标识: " + Long.toHexString(System.nanoTime()));
        messages.put(userMsg);

        body.put("messages", messages);
        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);
        return parseQuestions(rawText);
    }

    /**
     * AI 批改简答题
     * @param question   简答题及参考答案
     * @param userAnswer 学生答案
     * @return JSON: {correct: boolean, score: int, judgment: string}
     */
    public String judgeShortAnswer(Question question, String userAnswer) throws IOException {
        if (userAnswer == null || userAnswer.trim().isEmpty()) {
            return "{\"correct\":false,\"score\":0,\"judgment\":\"未作答\"}";
        }

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 512);

        JSONArray messages = new JSONArray();

        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", "你是一个严格的阅卷老师。你的任务是判断学生的简答题答案是否正确。\n"
                + "规则：\n"
                + "1. 核心观点/关键词匹配即可算对，不要求逐字匹配\n"
                + "2. 语义等价即可（意思相近、同义词均可）\n"
                + "3. 参考要点有多条时，学生答出主要要点即可得高分\n"
                + "4. 根据答准程度给分：全部要点都答到给满分，部分要点给部分分\n"
                + "\n"
                + "返回严格的 JSON 格式，不要其他内容：\n"
                + "{\"correct\": true/false, \"score\": 0-该题分值, \"judgment\": \"简短评语，说明为什么对/错，以及答到了哪些要点\"}");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "题目：" + question.getTitle() + "\n"
                + "参考答案：" + (question.getReferenceAnswer() != null ? question.getReferenceAnswer() : question.getAnswer()) + "\n"
                + "该题分值：" + question.getScore() + "\n"
                + "学生答案：" + userAnswer.trim() + "\n"
                + "\n请批改并返回 JSON。");
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        try {
            new JSONObject(jsonStr);
            return jsonStr;
        } catch (Exception e) {
            try {
                String repaired = repairJSON(jsonStr);
                new JSONObject(repaired);
                return repaired;
            } catch (Exception e2) {
                return "{\"correct\":false,\"score\":0,\"judgment\":\"AI 批改异常，请联系老师\"}";
            }
        }
    }

    /**
     * 根据用户填写的考研专业，让 AI 推荐需要备考的科目和知识点
     * @param major 用户填写的专业名称（如"计算机科学与技术 408"、"金融学"）
     * @return JSON: {"subjects":[{"name":"数据结构","icon":"🌲","points":["线性表","栈与队列",...]}, ...]}
     */
    public JSONObject suggestSubjectsForMajor(String major) throws IOException {
        return suggestSubjectsForMajor(major, null);
    }

    public JSONObject suggestSubjectsForMajor(String major, String school) throws IOException {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 2048);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "你是考研辅导专家。用户告诉你ta的考研专业/方向，你需要推荐需要备考的科目和每个科目的核心知识点。\n"
            + "规则：\n"
            + "1. 考研通常考4门：政治、英语、数学（或专业课一）、专业课二。不同专业科目不同。\n"
            + "2. 数学分数学一/二/三，不同专业要求不同。\n"
            + "3. 专业课根据专业而定（如408计算机综合、311教育学综合等）。\n"
            + "4. 如果用户提供了报考院校，可结合该院校往年初试科目特点微调推荐（部分院校专业课自命题）。\n"
            + "5. 如果用户说的是408或计算机，返回数据结构、计算机组成原理、操作系统、计算机网络4门作为独立科目。408是这四门的总称，不是一门课，不要把它们包在一个408分组里。\n"
            + "6. 每个科目给出5-8个核心知识点。\n"
            + "7. 每个科目配上合适的emoji图标。\n"
            + "\n"
            + "返回严格JSON格式（不要Markdown）：\n"
            + "{\"subjects\":[\n"
            + "  {\"name\":\"科目名\",\"icon\":\"📐\",\"points\":[\"知识点1\",\"知识点2\",...]},\n"
            + "  ...\n"
            + "], \"note\":\"简短说明（如考试科目组成）\"}\n"
            + "\n"
            + "只有真正的学科大类（一门科目下确实细分多个子科目）才用group字段表示父子结构。\n"
            + "408、数学、英语、政治等考试科目本身不要用group，直接作为独立科目列出。\n"
            + "group格式示例：{\"name\":\"大类名\",\"icon\":\"📚\",\"group\":true,\"children\":[{\"name\":\"子科目\",\"icon\":\"📝\",\"points\":[...]}]}\n"
            + "没有子分组的科目不加group和children字段。");
        messages.put(sysMsg);

        String schoolPart = (school != null && !school.trim().isEmpty())
                ? "，报考院校是：" + school.trim()
                : "";
        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "我的考研专业是：" + major + schoolPart + "。请推荐需要备考的科目和知识点。");
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "analyze", "科目推荐:" + major);
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        try {
            return new JSONObject(jsonStr);
        } catch (Exception e) {
            throw new IOException("AI 科目推荐解析失败: " + e.getMessage() + "\n原始返回: " + rawText.substring(0, Math.min(200, rawText.length())));
        }
    }

    /**
     * AI 题目分类：根据题目内容判断所属学科/知识领域
     * @return 分类名称（如 "操作系统", "概率论"），最多20字
     */
    public String classifyQuestion(Question question) throws IOException {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 50);
        body.put("temperature", 0.3);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "你是一个题目分类专家。根据题目内容判断它属于哪个学科/知识领域。\n"
            + "规则：\n"
            + "1. 只返回一个简短的分类名称（中文，不超过10个字）\n"
            + "2. 不要加任何前缀、后缀、标点或说明文字\n"
            + "3. 常见分类示例：操作系统、计算机网络、Java、数据结构、概率论、线性代数、数据库、软件工程\n"
            + "4. 如果题目不属于以上示例，请给出最接近的分类名称");
        messages.put(sysMsg);

        StringBuilder userPrompt = new StringBuilder();
        userPrompt.append("题型：").append(question.getTypeName()).append("\n");
        userPrompt.append("题目：").append(question.getTitle()).append("\n");
        if (question.getOptionA() != null && !question.getOptionA().isEmpty())
            userPrompt.append("A. ").append(question.getOptionA()).append("\n");
        if (question.getOptionB() != null && !question.getOptionB().isEmpty())
            userPrompt.append("B. ").append(question.getOptionB()).append("\n");
        if (question.getOptionC() != null && !question.getOptionC().isEmpty())
            userPrompt.append("C. ").append(question.getOptionC()).append("\n");
        if (question.getOptionD() != null && !question.getOptionD().isEmpty())
            userPrompt.append("D. ").append(question.getOptionD()).append("\n");
        userPrompt.append("\n请判断这道题属于哪个学科/知识领域，只返回分类名称。");

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", userPrompt.toString());
        messages.put(userMsg);
        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);
        String category = rawText.trim()
            .replaceAll("^[\"'\"'']+|[\"'\"'']+$", "")
            .replaceAll("[，。！？、：；]+$", "")
            .replaceAll("^分类[：:]\\s*", "")
            .trim();
        if (category.length() > 20) category = category.substring(0, 20);
        if (category.isEmpty()) category = "其他";
        return category;
    }

    // ==================== 响应解析 ====================

    /**
     * 从 API 响应中提取文本内容
     * 兼容 OpenAI (choices[0].message.content) 和 Anthropic (content[0].text) 两种格式
     */
    private String extractContent(String responseBody) throws IOException {
        try {
            JSONObject respJson = new JSONObject(responseBody);

            // 检查错误
            if (respJson.has("error")) {
                JSONObject err = respJson.getJSONObject("error");
                throw new IOException("API 错误: " + err.optString("message", "未知错误"));
            }

            // OpenAI 兼容格式: choices[0].message.content
            if (respJson.has("choices")) {
                JSONArray choices = respJson.getJSONArray("choices");
                if (choices.length() > 0) {
                    JSONObject choice = choices.getJSONObject(0);
                    if (choice.has("message")) {
                        return choice.getJSONObject("message").getString("content");
                    }
                    if (choice.has("text")) {
                        return choice.getString("text");
                    }
                }
            }

            // Anthropic 格式: content[0].text
            if (respJson.has("content")) {
                Object contentObj = respJson.get("content");
                if (contentObj instanceof JSONArray) {
                    JSONArray contentArr = (JSONArray) contentObj;
                    if (contentArr.length() > 0) {
                        JSONObject block = contentArr.getJSONObject(0);
                        if (block.has("text")) {
                            return block.getString("text");
                        }
                    }
                } else if (contentObj instanceof String) {
                    return (String) contentObj;
                }
            }

            throw new IOException("无法从 API 响应中提取文本内容，响应格式: " +
                    respJson.toString().substring(0, Math.min(200, respJson.toString().length())));
        } catch (org.json.JSONException e) {
            throw new IOException("AI 返回了无法解析的响应: " + e.getMessage(), e);
        }
    }

    // ==================== JSON 解析（核心：容错处理）====================

    /**
     * 从 AI 原始文本中解析出题目列表
     * 采用多重容错策略，适应 AI 各种输出变体
     */
    private List<Question> parseQuestions(String rawText) throws IOException {
        String jsonStr = extractJSON(rawText);

        // 保存截断后的内容用于错误日志
        String preview = jsonStr.length() > 500 ? jsonStr.substring(0, 500) + "..." : jsonStr;

        // 策略 1: 直接解析为 JSONArray
        try {
            return parseAsArray(jsonStr);
        } catch (Exception e1) {
            // 策略 2: 尝试作为 JSONObject，查找内部的题目数组
            try {
                return parseAsObject(jsonStr);
            } catch (Exception e2) {
                // 策略 3: 修复常见 JSON 问题后重试
                try {
                    String repaired = repairJSON(jsonStr);
                    return parseAsArray(repaired);
                } catch (Exception e3) {
                    // 策略 4: 逐个提取 { } 对象单独解析
                    try {
                        return extractAndParseObjects(jsonStr);
                    } catch (Exception e4) {
                        // 策略 5: 修复后再提取
                        try {
                            String repaired = repairJSON(jsonStr);
                            return extractAndParseObjects(repaired);
                        } catch (Exception e5) {
                            String msg = "AI 生成的题目格式异常，请重试。\n"
                                    + "错误1 (数组): " + e1.getMessage() + "\n"
                                    + "错误2 (对象): " + e2.getMessage() + "\n"
                                    + "错误3 (修复): " + e3.getMessage() + "\n"
                                    + "错误4 (提取): " + e4.getMessage() + "\n"
                                    + "错误5 (修复提取): " + e5.getMessage() + "\n"
                                    + "AI 原始输出(前500字符): " + preview;
                            throw new IOException(msg, e1);
                        }
                    }
                }
            }
        }
    }

    /**
     * 策略 4/5: 从 JSON 文本中逐个提取 { } 对象
     * 不依赖整体数组结构，每个对象单独解析，容错性最强
     */
    private List<Question> extractAndParseObjects(String jsonText) {
        List<Question> list = new ArrayList<>();
        String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());

        // 找到所有顶层 { } 对象
        int i = 0;
        int len = jsonText.length();
        int idCounter = 0;

        while (i < len) {
            // 跳到下一个 {
            while (i < len && jsonText.charAt(i) != '{') i++;
            if (i >= len) break;

            int close = findMatchingBrace(jsonText, i);
            if (close < 0) {
                // 尝试到字符串末尾
                close = len - 1;
            }

            String objStr = jsonText.substring(i, close + 1);

            // 尝试解析单个对象
            try {
                // 先尝试直接解析
                JSONObject qJson = new JSONObject(objStr);
                Question q = buildQuestion(qJson, ++idCounter, now);
                if (q != null) list.add(q);
            } catch (Exception e1) {
                // 对这个单独的对象做修复再试
                try {
                    String repaired = repairJSON(objStr);
                    JSONObject qJson = new JSONObject(repaired);
                    Question q = buildQuestion(qJson, ++idCounter, now);
                    if (q != null) list.add(q);
                } catch (Exception ignored) {
                    // 跳过无法解析的对象
                }
            }

            i = close + 1;
        }

        if (list.isEmpty()) {
            throw new RuntimeException("无法从文本中提取任何题目对象");
        }
        return list;
    }

    /** 从 JSONObject 构建单个 Question */
    private Question buildQuestion(JSONObject qJson, int id, String now) {
        if (!qJson.has("title") || !qJson.has("type")) {
            return null;
        }
        int qType = qJson.getInt("type");
        String title = qJson.getString("title");

        // 单选题(type=1)或多选题(type=4)必须有4个非空选项，否则丢弃
        if (qType == 1 || qType == 4) {
            String optA = qJson.optString("optionA", "").trim();
            String optB = qJson.optString("optionB", "").trim();
            String optC = qJson.optString("optionC", "").trim();
            String optD = qJson.optString("optionD", "").trim();
            if (optA.isEmpty() || optB.isEmpty() || optC.isEmpty() || optD.isEmpty()) {
                return null; // 选项不完整，丢弃此题
            }
        }

        Question q = new Question();
        q.setId(id);
        q.setType(qType);
        q.setTitle(title);
        q.setOptionA(qJson.optString("optionA", ""));
        q.setOptionB(qJson.optString("optionB", ""));
        q.setOptionC(qJson.optString("optionC", ""));
        q.setOptionD(qJson.optString("optionD", ""));
        q.setAnswer(qJson.getString("answer"));
        q.setReferenceAnswer(qJson.optString("referenceAnswer", ""));
        q.setExplanation(qJson.optString("explanation", ""));
        q.setScore(qJson.optInt("score", 5));
        q.setCreateTime(now);
        return q;
    }

    /** 策略 1: 直接按 JSONArray 解析 */
    private List<Question> parseAsArray(String jsonStr) {
        JSONArray arr = new JSONArray(jsonStr);
        return jsonArrayToQuestions(arr);
    }

    /** 策略 2: 按 JSONObject 解析，查找包含题目的数组字段 */
    private List<Question> parseAsObject(String jsonStr) {
        JSONObject obj = new JSONObject(jsonStr);

        // 尝试常见的数组字段名
        String[] arrayKeys = {"questions", "data", "items", "result", "list", "题目", "quizzes"};
        for (String key : arrayKeys) {
            if (obj.has(key)) {
                Object val = obj.get(key);
                if (val instanceof JSONArray) {
                    return jsonArrayToQuestions((JSONArray) val);
                }
            }
        }

        // 遍历所有 key，找到第一个数组类型的值
        for (String key : obj.keySet()) {
            Object val = obj.get(key);
            if (val instanceof JSONArray) {
                JSONArray arr = (JSONArray) val;
                if (arr.length() > 0 && arr.get(0) instanceof JSONObject) {
                    // 检查是否像题目数组（包含 title/type 等字段）
                    JSONObject first = arr.getJSONObject(0);
                    if (first.has("title") || first.has("type")) {
                        return jsonArrayToQuestions(arr);
                    }
                }
            }
        }

        throw new RuntimeException("JSON 对象中未找到题目数组字段，可用字段: " + obj.keySet());
    }

    /** 将 JSONArray 转为 Question 列表 */
    private List<Question> jsonArrayToQuestions(JSONArray arr) {
        List<Question> list = new ArrayList<>();
        String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());

        for (int i = 0; i < arr.length(); i++) {
            Object elem = arr.get(i);
            if (!(elem instanceof JSONObject)) {
                continue; // 跳过非对象元素
            }
            JSONObject qJson = (JSONObject) elem;

            Question q = buildQuestion(qJson, i + 1, now);
            if (q != null) {
                list.add(q);
            }
        }

        if (list.isEmpty()) {
            throw new RuntimeException("解析成功但题目列表为空");
        }
        return list;
    }

    // ==================== JSON 修复 ====================

    /**
     * 修复 AI 产出的常见 JSON 问题
     * 1. 对象中重复的 key（保留最后一个）
     * 2. 尾部多余逗号（在 ] 或 } 之前）
     * 3. 相邻对象/数组之间缺少逗号
     * 4. 字符串内未转义的控制字符
     */
    private String repairJSON(String jsonStr) {
        // 1. 移除尾部多余逗号
        jsonStr = jsonStr.replaceAll(",\\s*([}\\]])", "$1");

        // 2. 修复相邻对象/数组之间缺少逗号
        jsonStr = jsonStr.replaceAll("\\}\\s*\\{", "},{");
        jsonStr = jsonStr.replaceAll("\\]\\s*\\[", "],[");
        jsonStr = jsonStr.replaceAll("\\]\\s*\\{", "],{");
        jsonStr = jsonStr.replaceAll("\\}\\s*\\]", "},]");

        // 3. 修复字符串内的未转义控制字符
        jsonStr = fixUnescapedCharsInStrings(jsonStr);

        // 4. 对每个顶层 JSON 对象进行 key 去重
        jsonStr = dedupeAllObjects(jsonStr);

        return jsonStr;
    }

    /**
     * 修复 JSON 字符串值内的未转义字符
     * - 将字面的换行/回车/制表符转义
     * - 尝试修复字符串内未转义的双引号
     */
    private String fixUnescapedCharsInStrings(String json) {
        StringBuilder out = new StringBuilder();
        int len = json.length();
        int i = 0;

        while (i < len) {
            char c = json.charAt(i);

            if (c == '"') {
                // 进入字符串：找到闭合引号，期间修复控制字符
                out.append('"');
                i++;
                while (i < len) {
                    char ch = json.charAt(i);
                    if (ch == '\\') {
                        // 已有的转义序列，原样保留
                        out.append('\\');
                        i++;
                        if (i < len) {
                            out.append(json.charAt(i));
                            i++;
                        }
                    } else if (ch == '"') {
                        // 检查这个引号是否是真正的结束引号
                        // 往前看：下一个非空白字符应该是 :  ,  }  ]
                        int peek = i + 1;
                        while (peek < len && (json.charAt(peek) == ' ' || json.charAt(peek) == '\t')) {
                            peek++;
                        }
                        if (peek < len) {
                            char next = json.charAt(peek);
                            if (next == ':' || next == ',' || next == '}' || next == ']') {
                                // 是真正的结束引号
                                out.append('"');
                                i++;
                                break;
                            }
                        }
                        // 很可能不是结束引号（字符串内的未转义引号），转义它
                        out.append("\\\"");
                        i++;
                    } else if (ch == '\n') {
                        out.append("\\n");
                        i++;
                    } else if (ch == '\r') {
                        out.append("\\r");
                        i++;
                    } else if (ch == '\t') {
                        out.append("\\t");
                        i++;
                    } else if (ch < 0x20) {
                        // 其他控制字符，移除
                        i++;
                    } else {
                        out.append(ch);
                        i++;
                    }
                }
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    /**
     * 扫描整个 JSON 字符串，对其中每一个 JSON 对象 { ... } 进行 key 去重。
     * 正确处理嵌套、字符串内的花括号等边界情况。
     */
    private String dedupeAllObjects(String json) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        int len = json.length();

        while (i < len) {
            char c = json.charAt(i);

            if (c == '"') {
                // 字符串字面量：原样复制
                int end = findStringEnd(json, i);
                out.append(json, i, end + 1);
                i = end + 1;
            } else if (c == '{') {
                // 找到配对的 }
                int close = findMatchingBrace(json, i);
                if (close < 0) {
                    out.append(c);
                    i++;
                } else {
                    // 提取对象内部内容（不含 { }）
                    String inner = json.substring(i + 1, close);
                    String deduped = dedupeObjectContent(inner);
                    out.append('{').append(deduped).append('}');
                    i = close + 1;
                }
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    /**
     * 对 JSON 对象内部内容（花括号内的部分）进行 key 去重。
     * 遇到重复 key 时保留最后一次出现，删除之前的出现。
     *
     * 例如: "a":1, "b":2, "a":3  →  "b":2, "a":3
     */
    private String dedupeObjectContent(String content) {
        // 解析出所有的 key-value 对（按顺序）
        java.util.List<String> pairs = new java.util.ArrayList<>();
        java.util.Map<String, Integer> keyToIndex = new java.util.LinkedHashMap<>();

        int i = 0;
        int len = content.length();
        // 跳过前导空白
        while (i < len && Character.isWhitespace(content.charAt(i))) i++;

        while (i < len) {
            // 跳过空白和逗号
            while (i < len && (Character.isWhitespace(content.charAt(i)) || content.charAt(i) == ',')) {
                i++;
            }
            if (i >= len) break;

            // 期望读到 "key":
            if (content.charAt(i) != '"') {
                // 非法格式，原样返回
                return content;
            }

            int keyStart = i;
            int keyEnd = findStringEnd(content, keyStart);
            if (keyEnd < 0) return content;
            String key = content.substring(keyStart + 1, keyEnd); // 去掉引号

            // 跳过 : 和空白
            i = keyEnd + 1;
            while (i < len && (Character.isWhitespace(content.charAt(i)) || content.charAt(i) == ':')) {
                i++;
            }
            if (i >= len) return content;

            // 读取 value（可能是字符串、数字、对象、数组、true/false/null）
            int valStart = i;
            int valEnd = findValueEnd(content, valStart);
            if (valEnd < 0) return content;

            String fullPair = content.substring(keyStart, valEnd + 1);

            // 检查是否重复 key
            if (keyToIndex.containsKey(key)) {
                // 重复：把旧的标记为删除（设为 null）
                int oldIdx = keyToIndex.get(key);
                pairs.set(oldIdx, null);
            }
            keyToIndex.put(key, pairs.size());
            pairs.add(fullPair);

            i = valEnd + 1;
        }

        // 重新组装（跳过 null）
        StringBuilder result = new StringBuilder();
        boolean first = true;
        for (String pair : pairs) {
            if (pair == null) continue;
            if (!first) result.append(", ");
            result.append(pair);
            first = false;
        }
        return result.toString();
    }

    /** 找到字符串的结束引号位置 */
    private int findStringEnd(String s, int start) {
        if (start >= s.length() || s.charAt(start) != '"') return -1;
        for (int i = start + 1; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') {
                i++; // 跳过转义字符
            } else if (c == '"') {
                return i;
            }
        }
        return -1;
    }

    /** 找到 JSON value 的结束位置 */
    private int findValueEnd(String s, int start) {
        if (start >= s.length()) return -1;
        char c = s.charAt(start);

        if (c == '"') {
            return findStringEnd(s, start);
        } else if (c == '{') {
            return findMatchingBrace(s, start);
        } else if (c == '[') {
            return findMatchingBracket(s, start);
        } else {
            // 数字、true、false、null：读到逗号、空白或 } ]
            int i = start;
            while (i < s.length()) {
                char ch = s.charAt(i);
                if (ch == ',' || ch == '}' || ch == ']' || Character.isWhitespace(ch)) {
                    break;
                }
                i++;
            }
            return i - 1;
        }
    }

    /** 找到与 start 位置的花括号 { 匹配的 } */
    private int findMatchingBrace(String json, int start) {
        if (start >= json.length() || json.charAt(start) != '{') return -1;
        return findMatchingClose(json, start, '{', '}');
    }

    /** 找到与 start 位置的方括号 [ 匹配的 ] */
    private int findMatchingBracket(String json, int start) {
        if (start >= json.length() || json.charAt(start) != '[') return -1;
        return findMatchingClose(json, start, '[', ']');
    }

    private int findMatchingClose(String json, int start, char open, char close) {
        int depth = 0;
        boolean inString = false;
        boolean escape = false;

        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                if (escape) escape = false;
                else if (c == '\\') escape = true;
                else if (c == '"') inString = false;
            } else {
                if (c == '"') inString = true;
                else if (c == open) depth++;
                else if (c == close) {
                    depth--;
                    if (depth == 0) return i;
                }
            }
        }
        return -1;
    }

    // ==================== 文本提取 ====================

    /**
     * 从 AI 返回的原始文本中提取 JSON 部分
     *
     * 处理以下情况：
     *   - 纯 JSON 数组: [...]
     *   - 纯 JSON 对象: {...}
     *   - Markdown 代码块包裹: ```json ... ```
     *   - 带前言/后语的文本: "这是题目：\n[...]\n希望满意"
     */
    String extractJSON(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "[]";
        }

        raw = raw.trim();

        // 1. 去掉 Markdown 代码块标记
        String cleaned = raw;
        // 匹配 ```json 或 ``` 开头
        if (cleaned.startsWith("```")) {
            int firstNewline = cleaned.indexOf('\n');
            if (firstNewline > 0) {
                cleaned = cleaned.substring(firstNewline + 1);
            }
        }
        if (cleaned.endsWith("```")) {
            cleaned = cleaned.substring(0, cleaned.lastIndexOf("```")).trim();
        }

        // 2. 找到第一个 [ 或 { 作为 JSON 起点
        int start = -1;
        for (int i = 0; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            if (c == '[' || c == '{') {
                start = i;
                break;
            }
        }

        if (start == -1) {
            return "[]"; // 找不到任何 JSON
        }

        // 3. 从 start 开始，找到匹配的闭合
        char openChar = cleaned.charAt(start);
        char closeChar = (openChar == '[') ? ']' : '}';

        int depth = 0;
        boolean inString = false;
        boolean escape = false;
        int end = -1;

        for (int i = start; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);

            if (inString) {
                if (escape) {
                    escape = false;
                } else if (c == '\\') {
                    escape = true;
                } else if (c == '"') {
                    inString = false;
                }
            } else {
                if (c == '"') {
                    inString = true;
                } else if (c == openChar) {
                    depth++;
                } else if (c == closeChar) {
                    depth--;
                    if (depth == 0) {
                        end = i;
                        break;
                    }
                }
            }
        }

        if (end == -1) {
            // 没找到匹配的闭合，返回从 start 到末尾
            return cleaned.substring(start).trim();
        }

        return cleaned.substring(start, end + 1).trim();
    }

    // ==================== 请求构造 ====================

    /** 构建系统提示词 */
    private String buildSystemPrompt() {
        return "你是一个专业的考试出题助手。严格遵循以下规则：\n"
                + "\n"
                + "【输出格式】\n"
                + "你必须且只能返回一个纯 JSON 数组，不要包含任何说明文字、Markdown 标记或代码块。\n"
                + "第一个字符必须是 [，最后一个字符必须是 ]。\n"
                + "\n"
                + "【数学公式规范】极其重要\n"
                + "涉及数学公式时，必须使用 LaTeX 语法，并包裹在正确的分隔符中：\n"
                + "  - 行内公式用 $...$ 包裹，如：$E=mc^2$、$x=\\frac{-b\\pm\\sqrt{b^2-4ac}}{2a}$\n"
                + "  - 块级公式用 $$...$$ 包裹，如：$$\\sum_{n=1}^{\\infty} \\frac{1}{n^2} = \\frac{\\pi^2}{6}$$\n"
                + "  - JSON 字符串内的反斜杠必须双重转义，如：\\\\frac、\\\\sum、\\\\infty\n"
                + "  - 常用符号：分数 \\\\frac{a}{b}、根号 \\\\sqrt{x}、求和 \\\\sum、积分 \\\\int\n"
                + "  - 严禁使用 Unicode 粗体/斜体数学字母（如 𝐱、𝑦），必须用 LaTeX\n"
                + "  - 严禁使用全角符号（如 ！、＝）替代数学符号\n"
                + "【数学符号规范 - 必须遵守】\n"
                + "  - 方差用 D(X)，严禁使用 Var(X) 或 \\\\operatorname{Var}(X)\n"
                + "  - 期望用 E(X)\n"
                + "  - 标准差用 σ 或 S\n"
                + "  - 样本均值用 X̄\n"
                + "  - 正态分布写 N(μ,σ²)，t分布写 t(n)，F分布写 F(m,n)，卡方分布写 χ²(n)\n"
                + "  - 下标用下划线如 X₁、X₂，上标用 ^ 如 σ²\n"
                + "  - 向量用小写粗体如 b，矩阵用大写粗体如 A\n"
                + "\n"
                + "【JSON 结构】\n"
                + "数组中每个元素是一个题目对象，字段如下：\n"
                + "  type   : 整数，1=单选题，2=判断题，3=填空题，4=多选题，5=解答题\n"
                + "  title  : 字符串，题目的题干。填空题需要填空处用 ______ 或 ____ 标记\n"
                + "  optionA: 字符串，单选题和多选题必须填写4个选项内容且不为空，判断题和填空题填空字符串 \"\"\n"
                + "  optionB: 字符串，单选题和多选题必须填写4个选项内容且不为空，判断题和填空题填空字符串 \"\"\n"
                + "  optionC: 字符串，单选题和多选题必须填写4个选项内容且不为空，判断题和填空题填空字符串 \"\"\n"
                + "  optionD: 字符串，单选题和多选题必须填写4个选项内容且不为空，判断题和填空题填空字符串 \"\"\n"
                + "  answer : 字符串，单选填A/B/C/D单个字母，判断填\"对\"或\"错\"，填空填参考答案，多选填正确选项字母拼接如\"ABC\"\n"
                + "  referenceAnswer: 字符串，简答题的参考答案要点（仅 type=5 时填写，其他题型填 \"\"）\n"
                + "  explanation: 字符串，题目解析（50-200字）\n"
                + "  score  : 整数，默认5\n"
                + "\n"
                + "【单选题/多选题 · 选项必须有内容】\n"
                + "单选题和多选题的 optionA/optionB/optionC/optionD 四个字段都必须填写具体内容，绝不允许为空。\n"
                + "A、B、C、D 四个选项必须具体、明确、互不相同、有实际区分度。\n"
                + "\n"
                + "【多选题特别说明】\n"
                + "多选题至少有2个正确选项，answer字段为正确选项字母按顺序拼接（如\"ABD\"、\"BC\"）\n"
                + "每个选项必须看起来合理，起到干扰作用\n"
                + "\n"
                + "【填空题特别说明】\n"
                + "填空题的 answer 字段填写参考答案。参考答案可以给出多个可接受的答案，用分号或\"或\"分隔\n"
                + "例如：\"面向对象编程；OOP\" 或 \"TCP 或 传输控制协议\"\n"
                + "题干的填空位置请用连续下划线标记，如 \"______\"\n"
                + "\n"
                + "【解答题特别说明（type=5）】\n"
                + "解答题包括简答题、计算题、证明题、综合题等需要写出过程的题型。\n"
                + "不需要 optionA/optionB/optionC/optionD 字段（留空字符串即可）\n"
                + "answer 字段填写参考答案要点，referenceAnswer 字段也填写参考答案要点（内容相同）\n"
                + "数学解答题必须包含完整的题干信息（已知条件、求解目标），并使用 LaTeX 公式\n"
                + "数学解答题应分小题（如(1)(2)），参考答案包含关键步骤和最终结果\n"
                + "非数学解答题每道参考答案应包含2-3个关键要点\n"
                + "\n"
                + "【严禁事项】\n"
                + "- 严禁在 JSON 之外的任何地方添加文字\n"
                + "- 严禁返回对象格式（{...}），必须是数组格式（[...]）\n"
                + "- 严禁在解释中使用未转义的引号\n"
                + "- 严禁在 explanation 中包含 JSON 或代码块\n"
                + "- 严禁单选题和多选题的选项为空字符串\n"
                + "- 严禁两道题目出现完全相同的选项组合（即使考察角度不同，也必须设计不同的选项）\n"
                + "\n"
                + "【示例输出】\n"
                + "[{\"type\":1,\"title\":\"函数 $f(x)=\\\\frac{\\\\sin x}{x}$ 在 $x=0$ 处的极限是？\",\"optionA\":\"$0$\",\"optionB\":\"$1$\",\"optionC\":\"$\\\\infty$\",\"optionD\":\"不存在\",\"answer\":\"B\",\"referenceAnswer\":\"\",\"explanation\":\"重要极限 $\\\\lim_{x\\\\to 0}\\\\frac{\\\\sin x}{x}=1$ 是微积分的基础结论。\",\"score\":5}]";
    }

    /**
     * 构建用户提示词
     */
    private String buildUserPrompt(String topic, int difficulty, int type, int count) {
        String typeName;
        String typeExtraHint = "";
        switch (type) {
            case 1: typeName = "单选题"; break;
            case 2: typeName = "判断题"; break;
            case 3: typeName = "填空题"; break;
            case 4: typeName = "多选题"; break;
            case 5:
                typeName = "解答题";
                typeExtraHint = "【解答题特别要求】题干必须包含完整已知条件和明确的求解/证明目标。"
                    + "必须是疑问句或\"求证...\"格式。不是概念背诵题——要出需要计算、推导、分析的综合大题。"
                    + "若涉及数学必须用LaTeX公式，可包含多个小问(1)(2)(3)。"
                    + "answer和referenceAnswer都必须填写参考答案（含关键步骤和最终结果）。\n";
                break;
            default: typeName = "题目";
        }
        String diffLabel;
        String diffDesc;
        switch (difficulty) {
            case 1:
                diffLabel = "简单";
                diffDesc = "考察基础概念和常见知识点，适合初学者";
                break;
            case 3:
                diffLabel = "困难";
                diffDesc = "考察深入理解和综合运用，涉及细节和边缘情况";
                break;
            default:
                diffLabel = "中等";
                diffDesc = "考察理解与应用能力，需要一定的分析判断";
                break;
        }

        // 随机种子：让 AI 每次出不同的题
        String[] angles = {
            "从基础定义和概念辨析入手",
            "从核心定理/公式的理解和推导入手",
            "从常见易错点和陷阱入手",
            "从知识点之间的联系和对比入手",
            "从经典题型的变形和拓展入手",
            "从边界条件和特殊情况入手",
            "从抽象概念的具体化理解入手"
        };
        String[] hints = {
            "难度递增排列，不要出思路雷同的题",
            "每道题考察不同的子知识点，题目之间不能有相似",
            "多出一些需要理解而非死记硬背的题",
            "题目风格偏理论分析，突出知识点本身",
            "可以结合具体的数学式子出题，保持抽象和严谨"
        };
        String angle = angles[(int) (Math.random() * angles.length)];
        String hint = hints[(int) (Math.random() * hints.length)];
        boolean isMath = topic.contains("数学") || topic.contains("高数") || topic.contains("微积分")
                || topic.contains("线性代数") || topic.contains("概率") || topic.contains("几何")
                || topic.contains("统计");
        String mathGuard = isMath ? "- 【重要】严禁出物理、力学、工程应用类题目，必须聚焦数学理论本身，出纯数学题\n" : "";
        // 强随机种子
        String nonce = Long.toHexString(System.nanoTime());

        // 常见套路题禁止列表（根据主题动态生成）——作为提示词中明确禁止的题目
        String bannedPatterns = "";
        if (topic.contains("泊松") || topic.contains("概率")) {
            bannedPatterns = "【严禁以下套路题】\n- 禁止出「P(X=1)=P(X=2) 求λ」及其变形\n- 禁止出「已知期望和方差相等判断分布」\n";
        }
        if (topic.contains("矩阵") || topic.contains("线性代数")) {
            bannedPatterns = "【严禁以下套路题】\n- 禁止出「求2×2矩阵的逆矩阵」\n- 禁止出「判断向量是否线性相关」这种过于简单的题\n";
        }
        if (topic.contains("微积分") || topic.contains("高数")) {
            bannedPatterns = "【严禁以下套路题】\n- 禁止出「求y=x²的导数」这种过于基础的题\n- 禁止出「求∫x dx」\n";
        }

        // 阅读理解类主题 → 先生成短文，再出题
        boolean isReading = topic.contains("阅读") || topic.contains("完形") || topic.contains("cloze");
        String readingPrefix = "";
        if (isReading) {
            readingPrefix = "【阅读理解模式-严格遵循】请先写一篇与「" + topic + "」相关的英文短文。\n"
                + "【篇幅铁律】写4个完整段落，每段不少于120英文单词。短文总词数必须≥500词。词数不够就加具体例子、数据、引用、对比论证。绝对不能少于400词！\n"
                + "【格式】把短文放到每道题的 title 开头，用【】框起来，格式：【短文内容】题目文本。\n"
                + "【题目】基于短文细节内容出阅读理解题（细节题、推断题、主旨题），不是概念解释题。\n\n";
        }

        return readingPrefix
                + "生成 " + count + " 道关于「" + topic + "」的" + typeName + "。\n"
                + "难度：" + diffLabel + "（" + diffDesc + "）\n"
                + "\n"
                + typeExtraHint
                + bannedPatterns
                + "要求：\n"
                + "- 只返回纯 JSON 数组，不要 Markdown 代码块\n"
                + "- 题目要覆盖该主题的不同方面，避免雷同\n"
                + "- 本次出题角度：「" + angle + "」\n"
                + "- " + hint + "\n"
                + mathGuard
                + "- 【极高优先级】严禁出教科书中的经典例题及其数字变形！\n"
                + "- 【极高优先级】你之前可能出过的任何题目本次都禁止再次出现！\n"
                + "- 每道题必须使用不同的数字、不同的场景、不同的问法\n"
                + "- 直接输出，不要任何前缀或后缀文字\n"
                + "- 【关键】本次请求唯一标识: " + nonce + "。这是一个全新的出题任务，请生成与你训练数据中任何典型题目都不同的原创题目。";
    }

    /** 解答题系统提示词 */
    private String buildShortAnswerSystemPrompt() {
        return "你是一个专业的考试出题助手。请根据用户给定的主题，生成解答题。\n"
                + "\n"
                + "【输出格式】\n"
                + "你必须且只能返回一个纯 JSON 数组，不要包含任何说明文字、Markdown 标记或代码块。\n"
                + "第一个字符必须是 [，最后一个字符必须是 ]。\n"
                + "\n"
                + "【JSON 结构（解答题 type=5）】\n"
                + "数组中每个元素是一个解答题对象，字段如下：\n"
                + "  type              : 整数，固定填 5\n"
                + "  title             : 字符串，解答题题干。数学题必须包含完整已知条件、求解目标，可用 LaTeX（行内$...$，块级$$...$$，JSON内反斜杠双转义\\\\）\n"
                + "  optionA-D         : 字符串，解答题不用，填 \"\"\n"
                + "  answer            : 字符串，参考答案（含关键步骤和最终结果）\n"
                + "  referenceAnswer   : 字符串，与 answer 相同，应包含关键得分点和步骤\n"
                + "  explanation       : 字符串，题目解析（50-200字）\n"
                + "  score             : 整数，默认10\n"
                + "\n"
                + "【数学解答题要求】\n"
                + "- 题干必须包含完整信息（已知、求解），可用 $...$ 和 $$...$$ 包裹数学公式\n"
                + "- 可包含多个小问（如(1)(2)(3)）\n"
                + "- 参考答案给出关键推导步骤和最终答案\n"
                + "- 严禁出纯概念背诵题，必须出需要计算/推导/分析的综合题\n"
                + "\n"
                + "【严禁事项】\n"
                + "- 严禁在 JSON 之外的任何地方添加文字\n"
                + "- 严禁返回对象格式（{...}），必须是数组格式（[...]）\n"
                + "- 严禁 optionA-D 不为空（解答题不需要选项）\n";
    }

    /** 解答题用户提示词 */
    private String buildShortAnswerUserPrompt(String topic, int difficulty, int count) {
        String diffLabel;
        String diffDesc;
        switch (difficulty) {
            case 1:
                diffLabel = "简单";
                diffDesc = "考察基础概念和基本计算";
                break;
            case 3:
                diffLabel = "困难";
                diffDesc = "考察深入理解、综合运用和复杂推导能力";
                break;
            default:
                diffLabel = "中等";
                diffDesc = "考察对知识点的理解与综合运用能力";
                break;
        }

        String nonce = Long.toHexString(System.nanoTime());

        // 判断是否为数学主题
        boolean isMath = topic.contains("数学") || topic.contains("高数") || topic.contains("微积分")
                || topic.contains("线性代数") || topic.contains("概率") || topic.contains("几何")
                || topic.contains("统计") || topic.contains("函数");

        StringBuilder sb = new StringBuilder();
        sb.append("生成 ").append(count).append(" 道关于「").append(topic).append("」的解答题（type=5）。\n");
        sb.append("难度：").append(diffLabel).append("（").append(diffDesc).append("）\n");
        if (isMath) {
            sb.append("【重要】这是数学主题，必须出完整的计算题/证明题/综合应用题，不是简答题！\n");
            sb.append("每道题必须包含：已知条件、求解目标，可用LaTeX公式。\n");
            sb.append("可包含多个小问如(1)(2)(3)，参考答案给出推导步骤和最终答案。\n");
            sb.append("严禁出纯文字背诵题、概念解释题！\n");
        }
        sb.append("\n要求：\n");
        sb.append("- 只返回纯 JSON 数组，不要 Markdown 代码块\n");
        sb.append("- 题目要覆盖该主题的不同方面，避免雷同\n");
        sb.append("- 直接输出，不要任何前缀或后缀文字\n");
        sb.append("- 【关键】本次请求唯一标识: ").append(nonce)
          .append("。请确保生成的题目与你以往出过的完全不同。");
        return sb.toString();
    }

    /**
     * 教案材料出题 - 系统提示词
     */
    private String buildMaterialSystemPrompt() {
        return "你是一个资深的教育专家和考试出题人。你的任务是：阅读教师提供的教案/课件文本内容，"
                + "从中提取关键知识点，并据此设计高质量的考试题目。\n"
                + "\n"
                + "【核心原则】\n"
                + "1. 题目必须基于教案中实际涉及的知识点，严禁编造教案中不存在的概念\n"
                + "2. 优先考察教案中的重点、难点和核心概念\n"
                + "3. 题目难度应与教案的教学深度匹配\n"
                + "4. 覆盖教案中不同章节/方面的知识点，避免题目雷同\n"
                + "\n"
                + "【输出格式】\n"
                + "你必须且只能返回一个纯 JSON 数组，不要包含任何说明文字、Markdown 标记或代码块。\n"
                + "第一个字符必须是 [，最后一个字符必须是 ]。\n"
                + "\n"
                + "【数学公式规范】极其重要\n"
                + "涉及数学公式时，必须使用 LaTeX 语法，并包裹在正确的分隔符中：\n"
                + "  - 行内公式用 $...$ 包裹\n"
                + "  - 块级公式用 $$...$$ 包裹\n"
                + "  - JSON 字符串内的反斜杠必须双重转义，如：\\\\frac、\\\\sum\n"
                + "  - 严禁使用 Unicode 粗体/斜体数学字母\n"
                + "\n"
                + "【JSON 结构】\n"
                + "数组中每个元素是一个题目对象，字段如下：\n"
                + "  type   : 整数，1=单选题，2=判断题，3=填空题，4=多选题，5=解答题\n"
                + "  title  : 字符串，题目的题干。填空题需要填空处用 ______ 或 ____ 标记\n"
                + "  optionA: 字符串，单选和多选必须填写4个选项且不为空，判断/填空/解答题填空字符串 \"\"\n"
                + "  optionB: 字符串，单选和多选必须填写4个选项且不为空，判断/填空/解答题填空字符串 \"\"\n"
                + "  optionC: 字符串，单选和多选必须填写4个选项且不为空，判断/填空/解答题填空字符串 \"\"\n"
                + "  optionD: 字符串，单选和多选必须填写4个选项且不为空，判断/填空/解答题填空字符串 \"\"\n"
                + "  answer : 字符串，单选填A/B/C/D单个字母，判断填\"对\"或\"错\"，填空填参考答案，多选填正确选项字母拼接如\"ABC\"，解答题填参考答案要点\n"
                + "  referenceAnswer: 字符串，解答题(type=5)的参考答案要点（与answer相同），其他题型填空字符串 \"\"\n"
                + "  explanation: 字符串，题目解析（50-200字），应引用教案中的对应知识点\n"
                + "  score  : 整数，单选/判断/填空/多选默认5，解答题默认10\n"
                + "\n"
                + "【单选题/多选题 · 选项必须有内容】\n"
                + "单选题和多选题的 optionA/optionB/optionC/optionD 四个字段都必须填写具体内容，绝不允许为空。\n"
                + "A、B、C、D 四个选项必须具体、明确、互不相同、有实际区分度。\n"
                + "\n"
                + "【严禁事项】\n"
                + "- 严禁在 JSON 之外的任何地方添加文字\n"
                + "- 严禁返回对象格式（{...}），必须是数组格式（[...]）\n"
                + "- 严禁编造教案中不存在的概念或术语\n"
                + "- 严禁在解释中使用未转义的引号\n"
                + "- 严禁单选题和多选题的选项为空字符串\n"
                + "- 严禁两道题目出现完全相同的选项组合（不同题目必须设计不同的选项内容）";
    }

    /**
     * 教案材料出题 - 用户提示词
     */
    private String buildMaterialUserPrompt(String materialText, String topic,
                                            int difficulty, int type, int count) {
        String typeName;
        switch (type) {
            case 1: typeName = "单选题"; break;
            case 2: typeName = "判断题"; break;
            case 3: typeName = "填空题"; break;
            case 4: typeName = "多选题"; break;
            case 5: typeName = "解答题"; break;
            default: typeName = "题目";
        }
        String diffLabel;
        String diffDesc;
        switch (difficulty) {
            case 1:
                diffLabel = "简单";
                diffDesc = "考察基础概念和常见知识点，适合初学者";
                break;
            case 3:
                diffLabel = "困难";
                diffDesc = "考察深入理解和综合运用，涉及细节和边缘情况";
                break;
            default:
                diffLabel = "中等";
                diffDesc = "考察理解与应用能力，需要一定的分析判断";
                break;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("请根据以下教案内容，生成 ").append(count).append(" 道").append(typeName)
          .append("，难度：").append(diffLabel).append("（").append(diffDesc).append("）。\n");
        if (topic != null && !topic.trim().isEmpty()) {
            sb.append("重点围绕主题：「").append(topic).append("」出题。\n");
        } else {
            sb.append("请自动识别教案中的核心知识点并据此出题。\n");
        }
        sb.append("\n");
        sb.append("【教案内容】\n");
        sb.append(materialText);
        sb.append("\n\n");
        sb.append("要求：\n");
        sb.append("- 只返回纯 JSON 数组，不要 Markdown 代码块\n");
        sb.append("- 题目必须基于以上教案内容，不要超出教案范围\n");
        sb.append("- 覆盖教案中不同方面的知识点，避免雷同\n");
        sb.append("- 即使多次出同一知识点，每次必须换数字、换场景、换问法——绝不出重复题！\n");
        sb.append("- 严禁出教科书经典例题及其数字变形\n");
        sb.append("- 直接输出，不要任何前缀或后缀文字\n");
        sb.append("- 【关键】本次请求唯一标识: ").append(Long.toHexString(System.nanoTime()))
          .append("。这是一个全新的出题任务，请生成原创题目，不得与任何常见题库中的题目雷同。");

        return sb.toString();
    }

    /**
     * 仿卷出题 - 系统提示词（严格要求全新原创，不得抄原题）
     */
    private String buildSimExamSystemPrompt() {
        return "你是一个专业的考试出题人。用户给你一份原始试卷内容和知识点列表，你需要生成全新的题目。\n"
            + "\n"
            + "【核心铁律——违反将导致出题失败】\n"
            + "1. 严禁照抄原题！严禁仅改数字的抄袭！每道题都必须从原题完全重构！\n"
            + "2. 必须出与原卷知识点相同但题干、数据、场景、问法完全不同的新题\n"
            + "3. 如果原卷有「P(X=1)=P(X=2)求λ」，你必须出一个完全不同的概率题，比如换分布、换条件、换问法\n"
            + "4. 你是出卷老师，不是抄写员——必须原创！\n"
            + "5. 【最重要】当用户列出具体知识点列表时，你必须逐一覆盖每个知识点，不得遗漏任何一个！\n"
            + "6. 每道题对应一个知识点，按用户列出的顺序出题。严禁将多个知识点合并到一道题中！\n"
            + "\n"
            + "【输出格式】\n"
            + "你必须且只能返回一个纯 JSON 数组，不要 Markdown 代码块。\n"
            + "第一个字符必须是 [，最后一个字符必须是 ]。\n"
            + "每个题目必须包含以下字段，缺一不可：type, title, optionA, optionB, optionC, optionD, answer, explanation, score, referenceAnswer\n"
            + "\n"
            + "【数学符号规范 - 必须遵守】\n"
            + "方差用D(X)，不用Var(X)；期望用E(X)；标准差用σ或S；样本均值用X̄。\n"
            + "正态分布写N(μ,σ²)，t分布写t(n)，F分布写F(m,n)，卡方分布写χ²(n)。\n"
            + "下标用下划线如X₁、X₂，上标用^如σ²、x̄。\n"
            + "\n"
            + "【数学公式规范】\n"
            + "使用 LaTeX 语法：行内 $...$，块级 $$...$$，JSON 内反斜杠双转义 \\\\。\n"
            + "严禁使用 Unicode 粗体/斜体数学字母，必须用 LaTeX。\n"
            + "严禁使用全角符号（如 ！、＝）替代数学符号。\n"
            + "\n"
            + "【JSON 字段详细说明——极其重要，必须严格遵守】\n"
            + "  type   : 整数，1=单选题，2=判断题，3=填空题，4=多选题，5=解答题\n"
            + "  title  : 字符串，题目的题干。必须是完整的疑问句或陈述句。解答题题干必须包含完整已知条件和求解目标。\n"
            + "  optionA: 字符串，单选和多选必须填具体内容且不为空，判断/填空/解答填 \"\"\n"
            + "  optionB: 字符串，单选和多选必须填具体内容且不为空，判断/填空/解答填 \"\"\n"
            + "  optionC: 字符串，单选和多选必须填具体内容且不为空，判断/填空/解答填 \"\"\n"
            + "  optionD: 字符串，单选和多选必须填具体内容且不为空，判断/填空/解答填 \"\"\n"
            + "  answer : 字符串，单选填A/B/C/D，判断填\"对\"或\"错\"，填空填参考答案，多选填\"ABC\"，解答填完整参考答案及关键步骤\n"
            + "  referenceAnswer: 字符串，解答题(type=5)必填，内容与answer相同，其他题型填 \"\"\n"
            + "  explanation: 字符串，题目解析（50-200字）\n"
            + "  score  : 整数，单选/判断/填空/多选默认5，解答题默认10\n"
            + "\n"
            + "【各题型格式要求——逐条检查】\n"
            + "★ 单选题(type=1)：optionA-D必须全部填写具体内容且不为空，answer填单个字母。题干必须是疑问句。\n"
            + "  示例：{\"type\":1,\"title\":\"关于XX，以下哪个说法是正确的？\",\"optionA\":\"AA\",\"optionB\":\"BB\",\"optionC\":\"CC\",\"optionD\":\"DD\",\"answer\":\"A\",\"referenceAnswer\":\"\",\"explanation\":\"...\",\"score\":5}\n"
            + "★ 判断题(type=2)：optionA-D全部填\"\"，answer填\"对\"或\"错\"。题干必须是陈述句。\n"
            + "★ 填空题(type=3)：optionA-D全部填\"\"，题干用______标出填空位置，answer填参考答案。\n"
            + "★ 多选题(type=4)：optionA-D必须全部填写且不为空，answer填正确选项字母如\"ABC\"，至少2个正确选项。\n"
            + "★ 解答题(type=5)：optionA-D全部填\"\"，题干必须包含完整已知条件和明确要求解什么/证明什么，必须是疑问句（问号结尾）或\"求证...\"格式。\n"
            + "  重要：解答题不是概念背诵题！要出需要计算、推导、分析的综合大题。\n"
            + "  每题应包含具体数据和计算要求，学生需要写出完整计算过程。\n"
            + "  示例：{\"type\":5,\"title\":\"设某工厂生产的零件长度服从正态分布N(μ,σ²)，其中μ未知、σ=2。现随机抽取25件，测得平均长度为98.5mm。（1）求μ的95%置信区间；（2）若标准长度为100mm，检验这批零件是否合格。（已知z₀.₀₂₅=1.96）\",\"optionA\":\"\",\"optionB\":\"\",\"optionC\":\"\",\"optionD\":\"\",\"answer\":\"（1）置信区间为[97.72,99.28]；（2）拒绝H₀，不合格\",\"referenceAnswer\":\"（1）置信区间为[97.72,99.28]；（2）拒绝H₀，不合格\",\"explanation\":\"使用z检验，计算置信区间并进行假设检验\",\"score\":10}\n"
            + "\n"
            + "【严禁事项】\n"
            + "- 严禁在 JSON 之外的任何地方添加文字\n"
            + "- 严禁返回对象格式（{...}），必须是数组格式（[...]）\n"
            + "- 严禁单选题和多选题的选项为空字符串\n"
            + "- 严禁两道题目出现完全相同的内容\n"
            + "- 严禁解答题的title缺少疑问句式——必须是完整的问题！\n"
            + "- 严禁照抄原题中的任何一道题！\n";
    }

    /**
     * 仿卷出题 - 用户提示词
     */
    private String buildSimExamUserPrompt(String materialText, int type, int count, String topicsList) {
        String typeName;
        String typeExtraHint;
        switch (type) {
            case 1:
                typeName = "单选题";
                typeExtraHint = "每题4个选项必须全部非空。题干必须是疑问句。";
                break;
            case 2:
                typeName = "判断题";
                typeExtraHint = "题干必须是陈述句。answer填\"对\"或\"错\"。";
                break;
            case 3:
                typeName = "填空题";
                typeExtraHint = "题干用______标记填空位置。";
                break;
            case 4:
                typeName = "多选题";
                typeExtraHint = "每题4个选项必须全部非空。至少2个正确选项。";
                break;
            case 5:
                typeName = "解答题";
                typeExtraHint = "【极其重要】题干必须包含完整已知条件和明确的求解/证明目标。"
                    + "必须是疑问句（如\"求...\"、\"证明...\"、\"问...是否...？\"）。"
                    + "不要出概念背诵题——要出需要计算、推导、分析的综合大题。"
                    + "不是简单问答，而是有完整计算过程的题目。"
                    + "若涉及数学，必须用LaTeX公式。可包含多个小问(1)(2)(3)。"
                    + "answer和referenceAnswer字段都必须填写参考答案（含关键步骤）。";
                break;
            default:
                typeName = "题目";
                typeExtraHint = "";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("原始试卷内容如下（仅供分析知识点和难度）：\n\n").append(materialText);
        sb.append("\n\n请生成 ").append(count).append(" 道全新的").append(typeName).append("。\n");
        sb.append("提醒：").append(typeExtraHint).append("\n");

        // 如果有知识点列表，强制按知识点逐一覆盖
        if (topicsList != null && !topicsList.isEmpty()) {
            sb.append("\n【必须逐一覆盖的知识点——一个都不许漏！】\n");
            sb.append("原卷该题型考察了以下 ").append(count).append(" 个知识点（按题目顺序）：\n");
            sb.append(topicsList).append("\n");
            sb.append("你必须严格按照以上顺序，每个知识点出一道全新的题目。\n");
            sb.append("严禁跳过任何知识点！严禁将多个知识点合并！每道题只考一个知识点。\n");
            sb.append("每道题的难度和深度与原卷对应位置的题目保持一致。\n");
        }

        sb.append("\n要求：\n");
        sb.append("- 知识点必须覆盖原卷中的核心考点，难度与原卷持平\n");
        sb.append("- 但每道题都必须是原创——绝不允许照抄或仅改数字！\n");
        sb.append("- 题干、数据、场景、问法都必须与原卷完全不同\n");
        sb.append("- 如果原卷有经典套路题，你必须换一个全新的出法\n");
        sb.append("- 只返回纯 JSON 数组，不要 Markdown 代码块\n");
        sb.append("- 唯一标识: ").append(Long.toHexString(System.nanoTime()));
        return sb.toString();
    }

    // ==================== 预设主题 ====================

    /**
     * 从文件内容中提取试卷题目（提取内容功能）
     * AI 识别文件中的真实考试题目，提取题目、选项、答案
     * 如果内容不是有效试卷则抛出异常
     * @param materialText 从文件中提取的文本
     * @return JSONArray 提取出的题目列表
     */
    public JSONArray extractExamPaper(String materialText) throws IOException {
        final int CHUNK_SIZE = 5000;
        String text = materialText;

        // 如果文本较短，直接一次提取
        if (text.length() <= CHUNK_SIZE + 1000) {
            String lastError = "";
            try {
                JSONArray result = extractChunk(text, 0, 1);
                if (result != null && result.length() >= 2) return result;
            } catch (Exception ex) {
                lastError = ex.getMessage();
                System.err.println("[extractExamPaper] 单块提取失败: " + lastError);
            }
            try {
                JSONArray result = generateFromChunk(text.substring(0, Math.min(text.length(), 6000)));
                if (result != null && result.length() >= 2) return result;
            } catch (Exception ex) {
                lastError = ex.getMessage();
                System.err.println("[extractExamPaper] 回退生成失败: " + lastError);
            }
            throw new IOException("提取失败：" + (lastError != null ? lastError : "未知错误"));
        }

        // 文本较长，分块提取
        java.util.List<String> chunks = splitIntoChunks(text, CHUNK_SIZE);
        System.out.println("[extractExamPaper] 分" + chunks.size() + "块提取，每块约" + CHUNK_SIZE + "字符");

        JSONArray allQuestions = new JSONArray();
        int failCount = 0;
        StringBuilder errors = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            try {
                JSONArray chunkResult = extractChunk(chunks.get(i), i, chunks.size());
                if (chunkResult != null) {
                    for (int j = 0; j < chunkResult.length(); j++) {
                        allQuestions.put(chunkResult.get(j));
                    }
                    System.out.println("[extractExamPaper] 第" + (i+1) + "块提取了" + chunkResult.length() + "题");
                } else {
                    failCount++;
                    if (errors.length() > 0) errors.append("; ");
                    errors.append("第").append(i+1).append("块JSON解析失败");
                }
            } catch (Exception e) {
                failCount++;
                if (errors.length() > 0) errors.append("; ");
                errors.append("第").append(i+1).append("块:").append(e.getMessage());
            }
        }

        System.out.println("[extractExamPaper] 分块提取完成（去重前），共" + allQuestions.length() + "题，" + failCount + "块失败");

        // 去重：块间重叠可能导致同一题被多次提取
        JSONArray deduped = deduplicateQuestions(allQuestions);
        System.out.println("[extractExamPaper] 去重后共" + deduped.length() + "题");
        if (deduped.length() >= 2) return deduped;

        // 所有分块都失败，回退到生成模式
        try {
            JSONArray generated = generateFromChunk(text.substring(0, Math.min(text.length(), 6000)));
            if (generated != null && generated.length() >= 2) return generated;
        } catch (Exception e) {
            errors.append("; 回退生成也失败:").append(e.getMessage());
        }

        throw new IOException("提取失败，详情：" + errors.toString());
    }

    /** 将文本按大致等长切分，带重叠区防止跨块截断题目，尽量在换行处断开 */
    private java.util.List<String> splitIntoChunks(String text, int chunkSize) {
        final int OVERLAP = 800; // 块间重叠 800 字符，确保跨边界题目完整出现在至少一个块中
        java.util.List<String> chunks = new java.util.ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + chunkSize, text.length());
            if (end < text.length()) {
                // 尽量在换行处断开
                int nl = text.lastIndexOf('\n', end);
                if (nl > start + chunkSize / 2) end = nl + 1; // +1 包含换行符
            }
            String chunk = text.substring(start, Math.min(end, text.length()));
            chunks.add(chunk);
            // 下一块从 end - OVERLAP 开始（有重叠），但不能倒退
            int nextStart = end - OVERLAP;
            if (nextStart <= start) nextStart = end; // 防止死循环
            start = nextStart;
        }
        return chunks;
    }

    /** 从一块文本中提取题目 */
    private JSONArray extractChunk(String text, int chunkIndex, int totalChunks) throws IOException {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 8192);  // 足够输出~30题+解析
        body.put("temperature", 0.3);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "从文档中提取所有题目。返回纯JSON数组。\n"
            + "每题格式：{\"type\":类型,\"title\":\"题干\",\"optionA\":\"A\",\"optionB\":\"B\",\"optionC\":\"C\",\"optionD\":\"D\",\"answer\":\"答案\",\"explanation\":\"解析\",\"referenceAnswer\":\"\",\"score\":5}\n"
            + "type判定规则：\n"
            + "  1=单选题：有ABCD四个不同内容的选项（选项必须互不相同，禁止A=C或B=D等重复）\n"
            + "  2=判断题：选项只有「正确/错误」「对/错」「√/×」或题干后面有（ ）对（ ）错标记→optionA-D填空\"\"，answer填\"对\"或\"错\"\n"
            + "  3=填空题：题中有______或（ ）留空→optionA-D填空\"\"。【重要】题干title中必须保留______作为填空标记，一个______对应一个空。多个空用多个______，答案用中文分号；分隔\n"
            + "  4=多选题：明确标注「多选」或有多个正确答案（选项必须互不相同）\n"
            + "  5=解答题：计算/证明/简答/综合题→optionA-D填空\"\"，answer填参考答案，score=10，referenceAnswer也填参考答案\n"
            + "【数学公式规范 · 极其重要 · 必须遵守】\n"
            + "- 题目中所有数学表达式必须使用 LaTeX 语法，并用 $...$ 包裹（行内公式）或 $$...$$ 包裹（块级公式）\n"
            + "- 例如原文「x₁²+y²=1」必须写成「$x_1^2+y^2=1$」\n"
            + "- 例如原文「3x1^2+4x2^2+3x3^2+2x1x3」必须写成「$3x_1^2+4x_2^2+3x_3^2+2x_1x_3$」\n"
            + "- 下标用 _ 如 x_1、X_i、μ_0，上标用 ^ 如 x^2、σ^2、e^x\n"
            + "- 分数用 \\\\frac{a}{b}，根号用 \\\\sqrt{x}，求和用 \\\\sum，积分用 \\\\int\n"
            + "- 希腊字母用 LaTeX 命令：\\\\alpha、\\\\beta、\\\\mu、\\\\sigma、\\\\pi 等\n"
            + "- JSON 字符串内反斜杠必须双转义，如 \\\\\\\\frac、\\\\\\\\sum\n"
            + "- 严禁使用 Unicode 数学粗体/斜体字母（如 𝐱、𝑦），必须用 LaTeX\n"
            + "- 严禁保留原文中的纯文本 ^ 或 _ 符号而不加 $ 包裹\n"
            + "【重要规则】\n"
            + "- 文档开头或结尾可能有不完整的截断题目（题干/选项缺失），跳过不完整的题目，只提取完整的题目\n"
            + "- 分块文本边界处可能重复出现同一道题——如果相邻两题标题高度相似（仅微小差异），只保留一道\n"
            + "- 单选题的四个选项必须各不相同，绝不能有重复内容。如果原文某个选项内容缺失，根据题目内容合理推断补齐，确保四个选项都不为空且互不相同\n"
            + "- 只提取原文中真实存在的题目，不要自己编造。遇到选项重复或缺失时，优先保证选项正确性\n"
            + "- 答案你自己根据专业知识判断。explanation填简要解析。\n"
            + "- 所有题型都提取，文档有多少题就提多少题。只输出JSON数组。");
        messages.put(sysMsg);

        String hint = totalChunks > 1 ? "（第" + (chunkIndex+1) + "/" + totalChunks + "部分）" : "";
        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "提取以下文档" + hint + "中的所有题目：\n\n" + text);
        messages.put(userMsg);
        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);

        // 直接在原始响应中找JSON，不用复杂的extractJSON
        JSONArray arr = parseAIResponse(rawText);
        if (arr != null) return arr;

        String preview = rawText.substring(0, Math.min(200, rawText.length())).replace("\n", " ").replace("\r", "");
        throw new IOException("AI返回无法解析(前200字): " + preview);
    }

    /** 从AI原始响应中解析出JSONArray，尝试多种策略 */
    private JSONArray parseAIResponse(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;

        // 策略1: 直接解析
        JSONArray arr = tryParseArray(raw.trim());
        if (arr != null) return arr;

        // 策略2: 去掉markdown代码块标记
        String cleaned = raw.trim();
        if (cleaned.startsWith("```")) {
            int nl = cleaned.indexOf('\n');
            if (nl > 0) cleaned = cleaned.substring(nl + 1);
        }
        if (cleaned.endsWith("```")) {
            int last = cleaned.lastIndexOf("```");
            if (last >= 0) cleaned = cleaned.substring(0, last);
        }
        // 去掉开头可能残留的 ``` 或结尾的 ```
        cleaned = cleaned.replaceAll("^```\\w*\\s*", "").replaceAll("\\s*```$", "").trim();

        arr = tryParseArray(cleaned);
        if (arr != null) return arr;

        // 策略3: 找到第一个 [ 并从那里开始
        int bracketStart = cleaned.indexOf('[');
        if (bracketStart > 0) {
            String fromBracket = cleaned.substring(bracketStart);
            arr = tryParseArray(fromBracket);
            if (arr != null) return arr;
            arr = tryParseArray(repairJSON(fromBracket));
            if (arr != null) return arr;
        }

        // 策略4: 找到 JSONObject，尝试提取内部数组
        int braceStart = cleaned.indexOf('{');
        if (braceStart >= 0) {
            try {
                JSONObject obj = new JSONObject(cleaned.substring(braceStart));
                for (String key : new String[]{"questions", "data", "items", "result"}) {
                    if (obj.has(key)) {
                        arr = tryParseArray(obj.getJSONArray(key).toString());
                        if (arr != null) return arr;
                    }
                }
            } catch (Exception ignored) {}
        }

        // 策略5: repairJSON 后解析
        try {
            arr = tryParseArray(repairJSON(cleaned));
            if (arr != null) return arr;
        } catch (Exception ignored) {}

        // 策略6: 响应被截断，尝试恢复完整的题目对象
        arr = recoverTruncatedArray(cleaned);
        if (arr != null) return arr;

        return null;
    }

    /** 从被截断的JSON数组中恢复可解析的部分 */
    private JSONArray recoverTruncatedArray(String text) {
        // 找到第一个 [
        int start = text.indexOf('[');
        if (start < 0) return null;
        text = text.substring(start);

        // 找到每个完整的 {...} 对象（平衡花括号）
        JSONArray result = new JSONArray();
        int i = 1; // 跳过开头的 [
        int len = text.length();
        while (i < len) {
            // 跳过空白
            while (i < len && Character.isWhitespace(text.charAt(i))) i++;
            if (i >= len || text.charAt(i) != '{') break;

            // 找到匹配的 }
            int close = findMatchingBrace(text, i);
            if (close < 0) break; // 截断的对象，停止

            String objStr = text.substring(i, close + 1);
            try {
                JSONObject obj = new JSONObject(objStr);
                if (obj.has("title") && obj.has("type")) {
                    result.put(obj);
                }
            } catch (Exception e) {
                // 尝试修复
                try {
                    JSONObject obj = new JSONObject(repairJSON(objStr));
                    if (obj.has("title") && obj.has("type")) {
                        result.put(obj);
                    }
                } catch (Exception ignored) {}
            }
            i = close + 1;
            // 跳过逗号和空白
            while (i < len && (Character.isWhitespace(text.charAt(i)) || text.charAt(i) == ',')) i++;
        }

        return result.length() > 0 ? result : null;
    }

    /** 回退方案：基于文本生成题目 */
    private JSONArray generateFromChunk(String text) throws IOException {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 4096);
        body.put("temperature", 0.7);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "根据文档内容出题，尽量多出。返回纯JSON数组。\n"
            + "每题格式：{\"type\":类型,\"title\":\"题干\",\"optionA\":\"A\",\"optionB\":\"B\",\"optionC\":\"C\",\"optionD\":\"D\",\"answer\":\"答案\",\"explanation\":\"解析\",\"referenceAnswer\":\"\",\"score\":5}\n"
            + "type: 1单选(4个不同选项) 2判断(对/错,选项填空) 3填空(____,选项填空) 4多选 5解答(score=10,选项填空)\n"
            + "判断/填空/解答题optionA-D填空\"\"。答案自己判断。explanation填解析。\n"
            + "【数学公式】所有数学表达式必须用 $...$ 包裹（行内）或 $$...$$ 包裹（块级），下标用_上标用^，JSON内反斜杠双转义\\\\\\\\。只输出JSON数组。");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "根据以下内容出题：\n\n" + text);
        messages.put(userMsg);
        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);
        return parseAIResponse(rawText);
    }

    /** 尝试将字符串解析为 JSONArray，失败返回 null */
    private JSONArray tryParseArray(String jsonStr) {
        try {
            return new JSONArray(jsonStr);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 自动根据文件内容和类型推荐出题数量配置
     * @param materialText 从文件中提取的文本
     * @param fileType 文件扩展名（pptx/docx/pdf/txt 等）
     * @return JSON: {"single":N, "judge":N, "fill":N, "multi":N, "short":N}
     */
    public JSONObject autoQuestionSetup(String materialText, String fileType) throws IOException {
        final int MAX_CHARS = 12000;
        String text = materialText.length() > MAX_CHARS
            ? materialText.substring(0, MAX_CHARS) : materialText;

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 512);

        JSONArray messages = new JSONArray();

        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "你是一个自动出题系统。用户给你一份教案/课件的文本内容和文件类型，"
            + "你需要分析内容并自动决定各题型的出题数量。\n"
            + "规则：\n"
            + "1. 总题数控制在 8-15 道之间\n"
            + "2. 优先根据内容深度和广度分配题型\n"
            + "3. 单选题和填空题为基础（3-5道），"
            + "多选题适合概念辨析（1-3道），解答题适合深度理解和综合运用（1-3道）\n"
            + "4. 判断题(judge)：只在内容中有大量明确\"是/否\"、\"对/错\"判断类知识点时才出，一般0-2道\n"
            + "5. 如果内容较浅，减少多选题和解答题\n"
            + "6. 如果内容较深，增加多选题和解答题\n"
            + "7. 若内容为数学/理科，以计算题和证明题（解答题）为主，判断题谨慎设置\n"
            + "只返回 JSON 对象，字段为：single, judge, fill, multi, short\n"
            + "例如: {\"single\":4,\"judge\":0,\"fill\":2,\"multi\":2,\"short\":3}");
        messages.put(sysMsg);

        String typeHint = "";
        if ("pptx".equals(fileType) || "ppt".equals(fileType)) {
            typeHint = "\n\n文件类型是 PPT（演示文稿），适合出概念理解类题目（单选、判断）。";
        } else if ("docx".equals(fileType) || "doc".equals(fileType)) {
            typeHint = "\n\n文件类型是 Word（文档），适合出综合类题目（单选、多选、解答题）。";
        } else if ("pdf".equals(fileType)) {
            typeHint = "\n\n文件类型是 PDF，可能是教材或试卷内容，适合出全面题型。";
        } else {
            typeHint = "\n\n文件类型是纯文本，适合出全面题型。";
        }

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content",
            "请分析以下内容并自动出题数量：" + typeHint + "\n\n【文本内容】\n" + text);
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        try {
            return new JSONObject(jsonStr);
        } catch (Exception e) {
            throw new IOException("AI 自动出题分析失败: " + e.getMessage(), e);
        }
    }

    /** 去重：基于题目标题规范化后比对，移除重复题目。
     *  分两轮：第一轮精确匹配（完整key），第二轮模糊匹配（前40字符相同即视为重复）。
     *  分块提取时同一道题可能因AI措辞微调而逃过精确去重，模糊匹配兜底。 */
    private JSONArray deduplicateQuestions(JSONArray all) {
        // 第一轮：精确 key 去重
        JSONArray round1 = new JSONArray();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject q = all.getJSONObject(i);
            String title = q.optString("title", "");
            String key = normalizeTitleKey(title);
            if (key.length() < 4 || !seen.contains(key)) {
                if (key.length() >= 4) seen.add(key);
                round1.put(q);
            } else {
                System.out.println("[dedup] 精确去重: " + title.substring(0, Math.min(60, title.length())));
            }
        }

        // 第二轮：前40字符模糊去重（同一题从不同块提取时措辞可能微调）
        if (round1.length() <= 1) return round1;
        JSONArray result = new JSONArray();
        java.util.Set<String> seenPrefix = new java.util.HashSet<>();
        for (int i = 0; i < round1.length(); i++) {
            JSONObject q = round1.getJSONObject(i);
            String title = q.optString("title", "");
            String key = normalizeTitleKey(title);
            // 用前40个字符作为模糊标识；如果前40字符相同，几乎肯定是同一题
            String prefix = key.length() > 40 ? key.substring(0, 40) : key;
            if (prefix.length() < 4 || !seenPrefix.contains(prefix)) {
                if (prefix.length() >= 4) seenPrefix.add(prefix);
                result.put(q);
            } else {
                System.out.println("[dedup] 模糊去重(prefix): " + title.substring(0, Math.min(60, title.length())));
            }
        }
        return result;
    }

    /** 规范化标题用于去重比对：去空白、转小写、去标点和LaTeX标记 */
    private String normalizeTitleKey(String title) {
        if (title == null) return "";
        // 移除所有空白、标点、LaTeX标记，只保留字母数字和中文
        return title.replaceAll("[\\s\\p{Punct}\\u2018\\u2019\\u201c\\u201d，。！？、：；（）《》【】$\\\\_{}^~`@#%&*+=|<>/]", "")
                 .toLowerCase();
    }

    /** 获取推荐的出题主题列表（Java 接口，不在 JSP 硬编码） */
    public static String[] getTopicSuggestions() {
        return new String[] {
            "Java 基础", "计算机网络", "数据结构", "MySQL 数据库",
            "操作系统", "设计模式", "Spring 框架", "Python 基础",
            "Linux 命令", "前端基础", "软件工程", "信息安全"
        };
    }

    // ==================== HTTP 通信 ====================

    /**
     * HTTP POST 请求
     */
    private String httpPost(String urlStr, String jsonBody) throws IOException {
        return httpPostWithLog(urlStr, jsonBody, "api", "");
    }

    /** 带日志的 HTTP POST — 记录每次 AI 调用的耗时和结果（论文实验数据） */
    private String httpPostWithLog(String urlStr, String jsonBody, String callType, String topic) throws IOException {
        long start = System.currentTimeMillis();
        try {
            URL url = new URL(urlStr);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + apiKey);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes("UTF-8"));
                os.flush();
            }

            int status = conn.getResponseCode();
            InputStream stream = (status >= 200 && status < 300)
                    ? conn.getInputStream()
                    : conn.getErrorStream();

            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, "UTF-8"))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
            }

            String respBody = sb.toString();
            long duration = System.currentTimeMillis() - start;

            if (status >= 300) {
                com.exam.dao.AICallLogDAO.log(0, callType, topic, model, duration, false,
                        jsonBody.length(), respBody.length(), "HTTP " + status + ": " + respBody);
                throw new IOException("API 返回 HTTP " + status + ": " + respBody);
            }

            com.exam.dao.AICallLogDAO.log(0, callType, topic, model, duration, true,
                    jsonBody.length(), respBody.length(), "");
            conn.disconnect();
            return respBody;
        } catch (IOException e) {
            long duration = System.currentTimeMillis() - start;
            com.exam.dao.AICallLogDAO.log(0, callType, topic, model, duration, false,
                    jsonBody.length(), 0, e.getMessage());
            throw e;
        }
    }
}
