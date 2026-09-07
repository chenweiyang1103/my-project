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
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI 出题服务
 * 调用 AI API 根据主题/难度/题型/数量自动生成题目
 *
 * 兼容 OpenAI 和 Anthropic 两种 API 格式
 */
public class AIService {

    /** 深度模式（reasoner）超时上限：链式推理较慢，给足时间避免超时 500 */
    private static final int DEEP_TIMEOUT_MS = 300000;

    private final String apiKey;
    private final String apiUrl;
    private final String model;
    private final String genModel;   // 出题专用推理模型（deepseek-reasoner）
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
        overrideFromEnv(props, "AI_GEN_MODEL", "api.gen_model");
        overrideFromEnv(props, "AI_MAX_TOKENS", "api.max_tokens");
        overrideFromEnv(props, "AI_TIMEOUT_MS", "api.timeout_ms");
        overrideFromEnv(props, "AI_TEMPERATURE", "api.temperature");

        this.apiKey = props.getProperty("api.key", "").trim();
        this.apiUrl = props.getProperty("api.url", "https://api.deepseek.com/v1/chat/completions").trim();
        this.model = props.getProperty("api.model", "deepseek-chat").trim();
        this.genModel = props.getProperty("api.gen_model", "deepseek-reasoner").trim();
        this.maxTokens = Integer.parseInt(props.getProperty("api.max_tokens", "4096").trim());
        this.timeoutMs = Integer.parseInt(props.getProperty("api.timeout_ms", "60000").trim());
        this.temperature = Double.parseDouble(props.getProperty("api.temperature", "0.4").trim());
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
        return generateQuestions(topic, difficulty, type, count, false);
    }

    public List<Question> generateQuestions(String topic, int difficulty, int type, int count, boolean deep) throws IOException {
        if (count <= 0) {
            return new ArrayList<>();
        }
        List<Question> list = generateQuestionsOnce(topic, difficulty, type, count, deep, null, deep);
        list = selfVerify(list, topic, deep);
        // 兜底补生成：题目被校验/质检丢弃导致不足时，重试补齐缺口
        // 深度模式每次请求较慢，减少重试次数避免超时
        int maxAttempts = deep ? 1 : 3;
        int attempts = 0;
        while (list.size() < count && attempts < maxAttempts) {
            int deficit = count - list.size();
            try {
                List<Question> more = generateQuestionsOnce(topic, difficulty, type, deficit, deep, null, deep);
                more = selfVerify(more, topic, deep);
                list.addAll(more);
            } catch (IOException e) {
                break; // 重试失败则停止，按已有题目交付
            }
            attempts++;
        }
        while (list.size() > count) list.remove(list.size() - 1);
        return list;
    }

    /**
     * 单次出题（不含质检，质检由调用方负责，便于基准测试分别计时）。
     * @param maxTokensOverride 覆盖 max_tokens（null=用默认值；基准测试对比不同 token 预算用）
     * @param efficiencyHint    是否附加「推理精炼」效率约束（基准测试对比其对耗时/质量的影响）
     */
    private List<Question> generateQuestionsOnce(String topic, int difficulty, int type, int count, boolean deep,
                                                 Integer maxTokensOverride, boolean efficiencyHint) throws IOException {
        // ===== 1. 构造请求体 =====
        boolean isReadingMode = topic.contains("阅读") || topic.contains("完形") || topic.contains("cloze");
        JSONObject body = new JSONObject();
        putGenModel(body, deep);
        // 阅读理解需要更大的 token 限制（短文+5道题+选项+解析）；深度模式(reasoner)需要额外 token 预算给链式推理
        int tok = isReadingMode ? 8192 : (deep ? 32768 : maxTokens);
        if (maxTokensOverride != null) tok = maxTokensOverride;
        body.put("max_tokens", tok);

        JSONArray messages = new JSONArray();

        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", buildSystemPrompt());
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        String userContent = buildUserPrompt(topic, difficulty, type, count);
        if (deep && efficiencyHint) {
            // 深度模式：reasoner 直接出题，要求推理精炼但必须验算（质量优先于速度）
            userContent += "\n【效率要求】推理过程要精炼高效：每题先规划再验算一遍即可，"
                    + "严禁对同一题反复验算或推倒重来；把节省的时间用于保证正文 JSON 完整。";
        }
        userMsg.put("content", userContent);
        messages.put(userMsg);

        body.put("messages", messages);

        // ===== 2. 发起 HTTP 请求 =====
        String responseBody;
        try {
            responseBody = httpPostWithLog(apiUrl, body.toString(), "generate", topic, deep ? DEEP_TIMEOUT_MS : timeoutMs);
        } catch (IOException e) {
            throw new IOException("AI API 请求失败: " + e.getMessage(), e);
        }

        // ===== 3. 解析响应（兼容 OpenAI / Anthropic 格式）=====
        String rawText = extractContent(responseBody);

        // ===== 4. 提取并解析 JSON（质检由调用方 selfVerify 负责）=====
        return parseQuestions(rawText);
    }

    // ==================== 深度出题基准测试（质量达标下找最快配置） ====================

    /** 一轮基准测试结果（公开字段供 JSP 直接读取） */
    public static class BenchResult {
        public String preset;      // 配置代号
        public String presetDesc;  // 配置说明
        public String topic;
        public int requested;
        public int generated;      // 解析出的题数
        public int localValid;     // 结构有效（答案字母/选项/解析齐全）
        public int kept;           // 严格质检后保留
        public int dropped;        // 严格质检丢弃（硬伤题）
        public long generateMs;    // 出题耗时（含解析）
        public long verifyMs;      // 严格质检耗时
        public long totalMs;
        public boolean parseOk;
        public String error;
        public String time;        // 记录时间 HH:mm:ss
        public List<Question> questions; // 质检后保留的题目（供逐题人工/AI 验算，页面不展示）
    }

    /** 预设清单（供页面展示） */
    public static final String[][] BENCH_PRESETS = {
        {"A", "现状：32768 token + 推理精炼约束（当前线上配置）"},
        {"B", "自由思考：32768 token，无精炼约束（对照：约束是否拖慢/提质）"},
        {"C", "紧凑：16384 token + 推理精炼约束（试能否再快且不截断）"},
        {"D", "普通模式对照：快模型直出（速度上限参考）"}
    };

    /**
     * 跑一轮基准：同一主题/题型/数量，按预设配置出题 → 结构校验 → 严格质检，
     * 分别记录出题与质检耗时、产出与保留题数。只做测量，不入题库。
     */
    public BenchResult benchmarkOnce(String topic, int difficulty, int type, int count, String preset) {
        BenchResult r = new BenchResult();
        r.topic = topic;
        r.requested = count;
        r.time = new SimpleDateFormat("HH:mm:ss").format(new Date());
        for (String[] p : BENCH_PRESETS) {
            if (p[0].equalsIgnoreCase(preset)) { r.preset = p[0]; r.presetDesc = p[1]; break; }
        }
        if (r.preset == null) { r.preset = "A"; r.presetDesc = BENCH_PRESETS[0][1]; }

        boolean deep;
        Integer tokOverride = null;
        boolean hint;
        switch (r.preset) {
            case "B": deep = true;  hint = false; break;
            case "C": deep = true;  hint = true;  tokOverride = 16384; break;
            case "D": deep = false; hint = false; break;
            default:  deep = true;  hint = true;  break; // A
        }

        try {
            long t0 = System.currentTimeMillis();
            List<Question> qs = generateQuestionsOnce(topic, difficulty, type, count, deep, tokOverride, hint);
            r.generateMs = System.currentTimeMillis() - t0;
            r.parseOk = true;
            r.generated = qs.size();
            r.localValid = countStructurallyValid(qs);

            // 严格质检（keep/drop）作为质量代理：硬伤题越多 → kept 越少
            long t1 = System.currentTimeMillis();
            List<Question> after = selfVerify(qs, topic, deep);
            r.verifyMs = System.currentTimeMillis() - t1;
            r.kept = after.size();
            r.dropped = qs.size() - r.kept;
            r.questions = after;
        } catch (Exception e) {
            r.error = e.getMessage() != null ? e.getMessage() : e.toString();
            if (r.error.length() > 300) r.error = r.error.substring(0, 300);
            if (r.generateMs == 0) r.generateMs = 0;
        }
        r.totalMs = r.generateMs + r.verifyMs;
        return r;
    }

    /** 结构有效性统计：答案字母合法、解析非空（数值对错交给 AI 严格质检） */
    private int countStructurallyValid(List<Question> qs) {
        int ok = 0;
        for (Question q : qs) {
            String a = q.getAnswer() == null ? "" : q.getAnswer().trim().toUpperCase();
            boolean ansOk;
            switch (q.getType()) {
                case 1: ansOk = a.matches("[A-D]"); break;
                case 4: ansOk = a.matches("[A-D]{2,4}") && a.chars().distinct().count() == a.length(); break;
                case 2: ansOk = a.matches("[A-D]|对|错|正确|错误"); break;
                default: ansOk = !a.isEmpty(); break;
            }
            boolean expOk = q.getExplanation() != null && q.getExplanation().trim().length() >= 10;
            if (ansOk && expOk) ok++;
        }
        return ok;
    }

    /** 深度模式最大并行分块数（也是并发上限，避免触发限流） */
    private static final int DEEP_MAX_PARALLEL = 4;

    /**
     * 深度模式批量出题：把题目切成最多 DEEP_MAX_PARALLEL 块并行请求 reasoner，
     * 无论总题数多少都保证所有分块一波并发跑完，总耗时≈最慢一块（约 1~2 分钟），
     * 而不是所有题打包一个请求串行等 3 分钟以上。
     * 同时保留单题型难度锚定 + 禁令 + 跨板块分布，避免深度模式下难度"降档"回课本坐标系。
     * 仅在深度模式 + 无阅读理解时使用。
     */
    public List<Question> generateMixedBatch(String topic, int difficulty,
            int singleNum, int judgeNum, int fillNum, int multiNum, int shortNum, boolean deep) throws IOException {
        int total = singleNum + judgeNum + fillNum + multiNum + shortNum;
        if (total <= 0) return new ArrayList<>();

        // ===== 1. 构建分块任务 =====
        // 实测：网关对同一 key 的并发请求可能排队串行，分块过细反而更慢。
        // 小批量(≤6)合并为一次调用：reasoner 只做一次推理规划、共享一次前缀处理，最快；
        // 大批量才分 2/4 块并行（若网关串行则退化为顺序，但可降低输出 token 截断风险）。
        int chunkCount;
        if (total <= 6) {
            chunkCount = 1;
        } else if (total <= 14) {
            chunkCount = 2;
        } else {
            chunkCount = DEEP_MAX_PARALLEL;
        }
        int chunkSize = (total + chunkCount - 1) / chunkCount;

        int[] counts = {singleNum, judgeNum, fillNum, multiNum, shortNum};
        List<int[]> remaining = new ArrayList<>();
        for (int t = 1; t <= 5; t++) {
            if (counts[t - 1] > 0) remaining.add(new int[]{t, counts[t - 1]});
        }
        List<List<int[]>> chunks = new ArrayList<>();
        List<int[]> cur = new ArrayList<>();
        int curTotal = 0;
        for (int[] tc : remaining) {
            int n = tc[1];
            while (n > 0) {
                int take = Math.min(n, chunkSize - curTotal);
                cur.add(new int[]{tc[0], take});
                curTotal += take;
                n -= take;
                if (curTotal == chunkSize) {
                    chunks.add(cur);
                    cur = new ArrayList<>();
                    curTotal = 0;
                }
            }
        }
        if (!cur.isEmpty()) chunks.add(cur);

        // ===== 2. 并行执行各分块（分块数 ≤ 4 = 并发上限，必然一波跑完） =====
        if (chunks.size() == 1) {
            List<Question> merged = callMixedChunkWithRetry(topic, difficulty, chunks.get(0), 0, 1, deep);
            normalizeMixed(merged);
            return selfVerify(merged, topic, deep);
        }

        ExecutorService pool = Executors.newFixedThreadPool(chunks.size());
        try {
            List<CompletableFuture<List<Question>>> futures = new ArrayList<>();
            for (int i = 0; i < chunks.size(); i++) {
                final int chunkIndex = i;
                final int chunkTotal = chunks.size();
                futures.add(CompletableFuture.supplyAsync(() -> {
                    try {
                        return callMixedChunkWithRetry(topic, difficulty, chunks.get(chunkIndex), chunkIndex, chunkTotal, deep);
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                }, pool));
            }
            List<Question> merged = new ArrayList<>();
            try {
                for (CompletableFuture<List<Question>> f : futures) {
                    // 深度模式每块 = 快模型生成 + reasoner 验算两段调用，等待上限放宽到两倍
                    long waitMs = deep ? DEEP_TIMEOUT_MS * 2L + 60000L : DEEP_TIMEOUT_MS + 60000L;
                    merged.addAll(f.get(waitMs, TimeUnit.MILLISECONDS));
                }
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                if (cause instanceof RuntimeException && cause.getCause() instanceof IOException) {
                    throw (IOException) cause.getCause();
                }
                throw new IOException("AI 出题失败: " + (cause != null ? cause.getMessage() : ""), cause);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("AI 出题被中断", e);
            } catch (java.util.concurrent.TimeoutException e) {
                throw new IOException("AI 出题超时，请减少题目数量或改用普通模式重试", e);
            }
            normalizeMixed(merged);
            return selfVerify(merged, topic, deep);
        } finally {
            pool.shutdown();
            try { pool.awaitTermination(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        }
    }

    /** 合并后整理：重排 id、修正非法题型、按类型排序（单选→判断→填空→多选→解答） */
    private void normalizeMixed(List<Question> list) {
        int idCounter = 0;
        for (Question q : list) {
            q.setId(++idCounter);
            if (q.getType() <= 0 || q.getType() > 5) {
                q.setType(1); // 默认单选
            }
        }
        list.sort((a, b) -> Integer.compare(a.getType(), b.getType()));
    }

    /**
     * 单个分块请求：失败自动重试一次（深度模式偶发网络抖动/网关 500，重试可消除大部分偶发失败）。
     * chunkIndex/chunkTotal 用于让并行分块错开子知识点，避免重复出题。
     */
    private List<Question> callMixedChunkWithRetry(String topic, int difficulty,
            List<int[]> typeCounts, int chunkIndex, int chunkTotal, boolean deep) throws IOException {
        try {
            return callMixedChunk(topic, difficulty, typeCounts, chunkIndex, chunkTotal, deep);
        } catch (IOException e) {
            // 只对网络/超时类失败重试一次（稍作退避，避免网关限流时雪上加霜）
            try { Thread.sleep(2500L); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
            return callMixedChunk(topic, difficulty, typeCounts, chunkIndex, chunkTotal, deep);
        }
    }

    /** 单个分块的一次 API 调用：构建混合题型 prompt → 请求 → 解析 */
    private List<Question> callMixedChunk(String topic, int difficulty,
            List<int[]> typeCounts, int chunkIndex, int chunkTotal, boolean deep) throws IOException {
        JSONObject body = new JSONObject();
        putGenModel(body, deep);
        body.put("max_tokens", deep ? 32768 : maxTokens);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", buildSystemPrompt());
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        String userContent = buildMixedUserPrompt(topic, difficulty, typeCounts, chunkIndex, chunkTotal);
        if (deep) {
            // 深度模式效率约束：砍掉重复验算的冗长思维链，但不放松正确性自检（每题仍验算一遍）
            userContent += "\n【效率要求】推理过程要精炼高效：每题先规划再验算一遍即可，"
                    + "严禁对同一题反复验算或推倒重来；把节省的时间用于保证正文 JSON 完整。";
        }
        userMsg.put("content", userContent);
        messages.put(userMsg);
        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "generate", topic, deep ? DEEP_TIMEOUT_MS : timeoutMs);
        String rawText = extractContent(responseBody);
        return parseQuestions(rawText);
    }

    /** 混合题型 prompt：复用单题型的难度锚定 + 禁令 + 跨板块分布 */
    private String buildMixedUserPrompt(String topic, int difficulty, List<int[]> typeCounts, int chunkIndex, int chunkTotal) {
        StringBuilder sb = new StringBuilder();
        sb.append("关于「").append(topic).append("」，请生成以下题目：\n");
        // 并行分块时错开子知识点，避免不同分块重复出题
        if (chunkTotal > 1) {
            sb.append("（本次共 ").append(chunkTotal).append(" 组并行出题，你负责第 ").append(chunkIndex + 1)
              .append(" 组：请挑选与其他组明显不同的子知识点出题，按顺序轮换考点）\n");
        }
        int total = 0;
        for (int[] tc : typeCounts) {
            int t = tc[0], n = tc[1];
            total += n;
            if (t == 1)      sb.append("- ").append(n).append(" 道单选题（type=1，answer填A/B/C/D）\n");
            else if (t == 2) sb.append("- ").append(n).append(" 道判断题（type=2，answer填T或F）\n");
            else if (t == 3) sb.append("- ").append(n).append(" 道填空题（type=3，answer填答案文本）\n");
            else if (t == 4) sb.append("- ").append(n).append(" 道多选题（type=4，answer填排序后的字母如ABC）\n");
            else             sb.append("- ").append(n).append(" 道解答题（type=5，answer和referenceAnswer都填参考答案。解答题题干必须有完整已知条件和明确求解/证明目标，可含多个小问）\n");
        }

        String diffLabel = difficulty == 1 ? "简单" : difficulty == 3 ? "困难" : "中等";
        String diffDesc  = difficultyDesc(topic, difficulty);
        sb.append("难度：").append(diffLabel).append("（").append(diffDesc).append("）\n");

        boolean isMath = isMathTopic(topic);
        boolean kyMath = isKaoyanMath(topic);
        // 考研数学铁律 + 套路题禁令（与 buildUserPrompt 保持一致）
        if (kyMath) {
            sb.append("【严禁以下套路题】\n")
              .append("- 【考研数学铁律-极高优先级】严禁任何「本科期末考以下」难度的题！即使简单档也必须有变形/辨析/联动之一。\n")
              .append("- 禁止出：2×2矩阵求逆、一步代公式求特征、直接算行列式/秩的送分题；sinx/x、(1+1/x)^x 等重要极限默写；\n")
              .append("  y=x²求导、∫x dx 等套表题；P(X=1)=P(X=2)求λ；拉格朗日一步代入；掷骰子/查表等高中题。\n")
              .append("- 单选题4个选项必须都是强干扰项，分别对应典型错误做法（符号错/漏条件/概念混淆/计算漏项）。\n");
        } else if (isMath) {
            sb.append("- 严禁过于基础的套公式题。\n");
        }
        sb.append(mathSanityGuard(isMath));
        sb.append(csSanityGuard(isCS408(topic)));
        sb.append(spreadInstruction(topic, total));

        sb.append("只返回纯 JSON 数组，不要 Markdown 代码块。\n");
        sb.append("每道题的 JSON 字段：type, title, optionA, optionB, optionC, optionD, answer, explanation, score\n");
        sb.append("判断题的 optionA=T 正确，optionB=F 错误，optionC/D 留空。\n");
        sb.append("填空题 optionA-D 留空，answer 填答案。\n");
        sb.append("- 题目要覆盖不同子知识点，避免雷同。\n")
          .append("- 严禁教科书中的经典例题及其数字变形。\n")
          .append("本次唯一标识: ").append(Long.toHexString(System.nanoTime()));
        return sb.toString();
    }

    /**
     * 生成一篇英语阅读理解（短文 + 5 道单选题）
     * 让 AI 返回结构化 JSON：{passage, questions[]}，短文只嵌在第一题的 title 中（【短文】形式），
     * exam.jsp 据此在顶部只显示一次短文、逐题渲染 5 个问题（每题 4 个选项）。
     */
    public List<Question> generateReadingComprehension(String topic, int difficulty) throws IOException {
        return generateReadingComprehension(topic, difficulty, false);
    }

    public List<Question> generateReadingComprehension(String topic, int difficulty, boolean deep) throws IOException {
        JSONObject body = new JSONObject();
        putGenModel(body, deep);
        body.put("max_tokens", deep ? 8192 : 4096);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "你是考研英语阅读理解出题专家。生成一篇完整的阅读理解，只返回严格 JSON 对象（不要 Markdown 代码块、不要数组）。\n"
            + "格式：{\"title\":\"文章标题\",\"passage\":\"英文短文\",\"passageTranslation\":\"中文翻译\",\"vocabulary\":[{\"word\":\"...\",\"meaning\":\"...\"}],\"questions\":[{\"question\":\"问题\",\"optionA\":\"\",\"optionB\":\"\",\"optionC\":\"\",\"optionD\":\"\",\"answer\":\"A\",\"explanation\":\"解析\"}]}\n"
            + "硬性要求：\n"
            + "1. passage 是一篇完整英文短文，400~500 词（不得少于 400 词），分成 3~4 个自然段（段落之间用空行分隔），难度符合考研英语一。\n"
            + "2. questions 数组必须恰好 5 个元素。\n"
            + "3. 每题 4 个选项（optionA/B/C/D 全部非空），只有一个正确，answer 填 A/B/C/D 单个字母。\n"
            + "4. 题型覆盖：主旨题、细节题、推理题、词义猜测题、作者态度题。\n"
            + "5. explanation 写该题解析（50~100 字），必须用中文为主、可中英结合（保留关键英文词句），说明正确选项依据和干扰项错误原因，严禁只写英文解析。\n"
            + "6. 题目必须基于短文内容，选项有区分度、无歧义。\n"
            + "7. passage、question、optionA-D 用英文；explanation 用中文（可中英结合）。\n"
            + "8. passageTranslation 必须是 passage 的完整中文翻译，通顺、忠实原文，尽量做到「一句英文对应一句中文」、句子顺序一一对应，便于逐句对照阅读。\n"
            + "9. 文章主题要多样、避免套路：严禁总是写人工智能/AI/科技主题；可从教育、社会、环境、文化、经济、健康、历史、心理、法律等考研常考话题中选一个具体且有区分度的题目。\n"
            + "10. title 是文章的一个简短英文标题（8~15 个单词），概括文章主旨。\n"
            + "11. vocabulary 是文中 8~15 个较难或关键的生词/词组，word 必须是原文中实际出现的原形（不得自行变形或虚构），meaning 是该词在文中的简短中文释义（2~4 字）。");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "请生成一篇考研英语阅读理解（短文 + 5 道单选题）。"
            + "文章主题自选一个考研常见话题，注意要多样、避免总是人工智能/科技类：可从教育、社会、环境、文化、经济、健康、历史、心理、法律等话题中选一个具体的。"
            + "难度：" + (difficulty == 1 ? "简单" : difficulty == 3 ? "困难" : "中等") + "。"
            + "只返回 JSON 对象。唯一标识：" + Long.toHexString(System.nanoTime()));
        messages.put(userMsg);
        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "generate", "阅读理解:" + topic, deep ? DEEP_TIMEOUT_MS : timeoutMs);
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        JSONObject root = new JSONObject(jsonStr);
        String passage = root.getString("passage");
        String passageTranslation = root.optString("passageTranslation", "").trim();
        String passageTitle = root.optString("title", "").trim();
        JSONArray vocabArr = root.optJSONArray("vocabulary");
        String vocabularyJson = (vocabArr != null && vocabArr.length() > 0) ? vocabArr.toString() : "";
        JSONArray questions = root.getJSONArray("questions");

        List<Question> result = new ArrayList<>();
        for (int i = 0; i < questions.length(); i++) {
            JSONObject qj = questions.getJSONObject(i);
            String qText = qj.optString("question", "").trim();
            String optA = qj.optString("optionA", "").trim();
            String optB = qj.optString("optionB", "").trim();
            String optC = qj.optString("optionC", "").trim();
            String optD = qj.optString("optionD", "").trim();
            // 题干或任一选项缺失则跳过该题
            if (qText.isEmpty() || optA.isEmpty() || optB.isEmpty() || optC.isEmpty() || optD.isEmpty()) {
                continue;
            }
            // 选项去重：任意两项内容相同 → 歧义，丢弃
            if (hasDuplicateOption(optA, optB, optC, optD)) {
                continue;
            }
            // 答案必须是单个 A-D 字母，否则丢弃
            String ans = singleChoiceLetter(qj.optString("answer", ""));
            if (ans == null) {
                continue;
            }
            Question q = new Question();
            q.setType(1);
            // 短文只嵌在第一题 title 中，后续题目直接放题干
            q.setTitle(i == 0 ? "【" + passage + "】" + qText : qText);
            q.setOptionA(optA);
            q.setOptionB(optB);
            q.setOptionC(optC);
            q.setOptionD(optD);
            q.setAnswer(ans);
            q.setExplanation(qj.optString("explanation", ""));
            q.setScore(5);
            q.setCategory("英语阅读理解");
            q.setPassageTranslation(i == 0 ? passageTranslation : "");
            q.setPassageTitle(i == 0 ? passageTitle : "");
            q.setPassageVocabulary(i == 0 ? vocabularyJson : "");
            result.add(q);
        }
        if (result.isEmpty()) {
            throw new IOException("AI 未能生成有效的阅读理解题目，请重试");
        }
        return result;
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
        putGenModel(body, false);
        body.put("max_tokens", 3072);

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
        // 质检：对单选/判断/多选做语义复查（答案冲突/多答案/歧义）
        result = selfVerify(result, topic, false);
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
            sb.append("必须严格围绕主题：「").append(topic).append("」出题，题目的考点必须属于该主题，禁止自行更换为其他考点或章节。\n");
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
        putGenModel(body, false);
        body.put("max_tokens", maxTokens);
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
        return selfVerify(parseQuestions(rawText), topic, false);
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
        putGenModel(body2, false);
        body2.put("max_tokens", maxTokens);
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
            List<Question> parsed = selfVerify(parseQuestions(raw2), null, false);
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
        return generateShortAnswer(topic, difficulty, count, false);
    }

    public List<Question> generateShortAnswer(String topic, int difficulty, int count, boolean deep) throws IOException {
        if (count <= 0) {
            return new ArrayList<>();
        }

        JSONObject body = new JSONObject();
        putGenModel(body, deep);
        body.put("max_tokens", deep ? 32768 : maxTokens);

        JSONArray messages = new JSONArray();

        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", buildShortAnswerSystemPrompt());
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        String saContent = buildShortAnswerUserPrompt(topic, difficulty, count);
        if (deep) {
            saContent += "\n【效率要求】推理过程要精炼高效：每题规划并验算一遍即可，严禁反复验算；保证正文 JSON 完整。";
        }
        userMsg.put("content", saContent);
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "generate", topic, deep ? DEEP_TIMEOUT_MS : timeoutMs);
        String rawText = extractContent(responseBody);
        List<Question> list = parseQuestions(rawText);
        while (list.size() > count) list.remove(list.size() - 1);
        return list;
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
        putGenModel(body, false);
        body.put("max_tokens", maxTokens);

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
            + (topic != null && !topic.trim().isEmpty() ? "必须严格围绕主题：「" + topic + "」出题，考点不得偏离。\n" : "")
            + "\n【教案内容】\n" + materialText
            + "\n\n只返回 JSON 数组。唯一标识: " + Long.toHexString(System.nanoTime()));
        messages.put(userMsg);

        body.put("messages", messages);
        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "简答批改");
        String rawText = extractContent(responseBody);
        return parseQuestions(rawText);
    }

    /**
     * 生成编程题（type=6）
     * @param topic      主题/知识点
     * @param difficulty 难度: 1-简单, 2-中等, 3-困难
     * @param language   编程语言: java / python / cpp
     * @param count      数量
     * @return 题目列表
     */
    public List<Question> generateProgramming(String topic, int difficulty, String language, int count) throws IOException {
        return generateProgramming(topic, difficulty, language, count, -1);
    }

    /**
     * 生成编程题。
     * @param mode -1=混合（完整编程题 + 函数题），0=只生成完整编程题，1=只生成函数题
     */
    public List<Question> generateProgramming(String topic, int difficulty, String language, int count, int mode) throws IOException {
        if (count <= 0) {
            return new ArrayList<>();
        }
        String lang = normalizeProgrammingLang(language);

        JSONObject body = new JSONObject();
        putGenModel(body, false);
        body.put("max_tokens", 8192);

        JSONArray messages = new JSONArray();

        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", buildProgrammingSystemPrompt());
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", buildProgrammingUserPrompt(topic, difficulty, lang, count, mode));
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "generate", "编程题:" + topic);
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        List<Question> result = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(jsonStr);
            for (int i = 0; i < arr.length(); i++) {
                Question q = buildProgrammingQuestion(arr.getJSONObject(i), lang);
                if (q != null) result.add(q);
            }
        } catch (Exception e) {
            // 回退：AI 可能返回 {questions:[...]} 包裹对象
            try {
                JSONObject root = new JSONObject(jsonStr);
                JSONArray arr = root.optJSONArray("questions");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        Question q = buildProgrammingQuestion(arr.getJSONObject(i), lang);
                        if (q != null) result.add(q);
                    }
                }
            } catch (Exception ignored) { /* 交给下方空判断 */ }
        }
        if (result.isEmpty()) {
            throw new IOException("AI 未能生成有效的编程题，请重试");
        }
        // 裁剪：AI 可能多返回（如把「完整题/函数题」各出了一道），严格不超过请求数量
        while (result.size() > count) {
            result.remove(result.size() - 1);
        }
        return result;
    }

    /** 从 JSONObject 构建单个编程题 Question */
    private Question buildProgrammingQuestion(JSONObject qj, String defaultLang) {
        if (!qj.has("title")) return null;
        String title = qj.optString("title", "").trim();
        if (title.isEmpty()) return null;

        // testCases 可能被 AI 返回为数组或已序列化字符串，统一存为 JSON 字符串
        String testCases = "";
        Object tcObj = qj.opt("testCases");
        if (tcObj instanceof JSONArray) {
            testCases = ((JSONArray) tcObj).toString();
        } else if (tcObj != null) {
            testCases = tcObj.toString();
        }

        // 语言：AI 可能返回 language 字段（语言锁定时必须与 starterCode 一致），否则用默认
        String lang = normalizeProgrammingLang(qj.optString("language", defaultLang));

        Question q = new Question();
        q.setType(6);
        q.setTitle(title);
        q.setOptionA("");
        q.setOptionB("");
        q.setOptionC("");
        q.setOptionD("");
        q.setAnswer(""); // 编程题无标准答案，判题走编译运行
        q.setExplanation(qj.optString("explanation", ""));
        q.setScore(qj.optInt("score", 10));
        q.setLanguage(lang);
        q.setLanguages(parseLanguages(qj));
        q.setStarterCode(qj.optString("starterCode", ""));
        q.setTestCases(testCases);
        q.setReferenceCode(qj.optString("referenceCode", ""));
        q.setTimeLimitMs(qj.optInt("timeLimitMs", 2000));
        q.setMemoryLimitMb(qj.optInt("memoryLimitMb", 256));
        q.setProgramMode(qj.optInt("mode", 0));
        q.setCategory("编程题");
        return q;
    }

    /** 从 AI 返回 JSON 中解析允许语言列表（数组或逗号分隔字符串），返回逗号分隔串；空返回 "" */
    private String parseLanguages(JSONObject qj) {
        Object obj = qj.opt("languages");
        if (obj instanceof JSONArray) {
            JSONArray arr = (JSONArray) obj;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                String s = String.valueOf(arr.opt(i)).trim();
                if (!s.isEmpty()) {
                    if (sb.length() > 0) sb.append(",");
                    sb.append(s);
                }
            }
            return sb.toString();
        } else if (obj != null) {
            return obj.toString().trim();
        }
        return "";
    }

    /** 规范化编程语言标识 */
    private String normalizeProgrammingLang(String language) {
        if (language == null) return "java";
        String l = language.trim().toLowerCase();
        if (l.equals("java")) return "java";
        if (l.equals("python") || l.equals("py") || l.equals("python3")) return "python";
        if (l.equals("c")) return "c";
        if (l.equals("cpp") || l.equals("c++") || l.equals("cplusplus")) return "cpp";
        return "java";
    }

    /** 编程题系统提示词 */
    private String buildProgrammingSystemPrompt() {
        return "你是一个专业的编程出题与判题助手。请根据用户给定的主题和编程语言，生成可在线判题（OJ）的编程题。\n"
                + "\n"
                + "【输出格式】\n"
                + "你必须且只能返回一个纯 JSON 数组，不要包含任何说明文字、Markdown 标记或代码块。\n"
                + "第一个字符必须是 [，最后一个字符必须是 ]。\n"
                + "\n"
                + "【JSON 结构（编程题 type=6）】\n"
                + "数组中每个元素是一个编程题对象，字段如下：\n"
                + "  type          : 整数，固定填 6\n"
                + "  title         : 字符串，完整题目，必须严格按以下固定结构组织，每段都不能省略：\n"
                + "                    【题目描述】题目背景、已知条件与求解目标\n"
                + "                    【函数接口定义】仅函数题（mode=1）需要，紧跟【题目描述】之后：明确给出函数名、参数（名字与类型）与返回类型，如 Python 写「def MaxProduct2( array , m )」、C 写「int MaxProduct2(int* array, int m)」、Java 写「int maxProduct2(int[] array, int m)」，必须与 starterCode 里的函数签名完全一致\n"
                + "                    【裁判测试程序样例】仅函数题（mode=1）需要：给出调用该函数的 main 驱动样例（读输入→调用函数→打印输出），与 starterCode 里的 main 驱动保持一致\n"
                + "                    【输入格式】输入格式说明\n"
                + "                    【输出格式】输出格式说明\n"
                + "                    【样例输入】样例输入内容\n"
                + "                    【样例输出】样例输出内容\n"
                + "                    【代码长度限制】如「16 KB」\n"
                + "                    【时间限制】与 timeLimitMs 字段一致（如 400 ms）\n"
                + "                    【内存限制】与 memoryLimitMb 字段一致（如 64 MB）\n"
                + "                  严禁 title 只写一个题目名称（如“宝石收集者”）而省略描述、格式与样例。\n"
                + "  optionA-D     : 字符串，编程题不用，填 \"\"\n"
                + "  answer        : 字符串，编程题不用，填 \"\"\n"
                + "  language      : 字符串，填 starterCode/referenceCode 实际使用的语言\n"
                + "  languages     : 数组，允许作答的编程语言代码（java/python/c/cpp 的子集）。绝大多数算法题填 [\"java\",\"python\",\"c\",\"cpp\"]；仅当题目明确依赖某种语言特性（如“用 Python 的列表推导式实现”）时才填单元素数组，如 [\"python\"]\n"
                + "  starterCode   : 字符串，初始代码模板（规则见下方【框架与函数题要求】）\n"
                + "  testCases     : 数组，3~5 个测试用例，每个元素 {\"input\":\"...\",\"output\":\"...\",\"score\":n}，各用例 score 之和必须等于该题 score\n"
                + "  referenceCode : 字符串，参考实现，必须能通过全部 testCases\n"
                + "  explanation   : 字符串，解题思路（60~200字，中文）\n"
                + "  score         : 整数，默认 10\n"
                + "  timeLimitMs   : 整数，默认 2000\n"
                + "  memoryLimitMb : 整数，默认 256\n"
                + "  mode          : 整数，编程题子类型：0=完整编程题（写完整程序），1=函数题（补全函数体）。一次生成多道时要两种类型都覆盖，不要全是一种。\n"
                + "\n"
                + "【语言骨架硬性要求】\n"
                + "- Java：文件名 Main.java，必须用 public class Main（不要 package 声明），main 方法从标准输入读取（Scanner 或 BufferedReader），输出到标准输出。\n"
                + "- Python：直接读 stdin（input() 或 sys.stdin），print 输出到 stdout。\n"
                + "- C++：必须 #include <bits/stdc++.h>，用 int main()，从标准输入读取（cin 或 scanf），输出到标准输出（cout 或 printf）。\n"
                + "- C：必须 #include <stdio.h>（必要时可加 <stdlib.h>、<string.h>），用 int main()，从标准输入读取（scanf），输出到标准输出（printf）。\n"
                + "- 若 languages 是单元素数组（语言锁定），则 language 字段与 starterCode/referenceCode 必须使用该语言；若 languages 是多语言，language 用 java。\n"
                + "\n"
                + "【框架与函数题要求】\n"
                + "- 框架不强制每次都给：编程题（mode=0）的 starterCode 有时给空字符串（让学生从零写完整程序），有时给一个只含输入读取的最小 main 骨架；不要每道题都塞满框架。\n"
                + "- 函数题（mode=1）：title 必须包含【函数接口定义】段，把函数名、参数（名字与类型）、返回类型讲清楚（例如「函数接口定义：def MaxProduct2( array , m )」），让只看题目就知道要写哪个函数、签名是什么。\n"
                + "- 函数题（mode=1）：starterCode 是「补全函数体」框架——完整写好 import、函数签名（带参数与返回类型，且与【函数接口定义】完全一致）、以及一个已写好的 main 驱动（读输入→调用函数→打印输出，且与 title 里的【裁判测试程序样例】一致）。函数体内只放一行占位标记 \"__FUNCTION_BODY__\"（该行要带正确缩进，如 Python 的 \"    __FUNCTION_BODY__\"），表示学生补全的位置。学生只写函数体，import 与 main 由系统在运行时自动补全。\n"
                + "- 函数题（mode=1）必须语言锁定：languages 填单元素数组（如 [\"python\"]），language 字段与 starterCode/referenceCode 使用同一种语言，不要用多语言。\n"
                + "- 无论何种 mode，starterCode 严禁给出核心算法实现；referenceCode 是完整可运行解（能通过全部 testCases），严禁与 starterCode 完全相同。\n"
                + "\n"
                + "【测试用例要求】\n"
                + "- 3~5 个用例，必须覆盖：普通情况、边界情况（最小值/最大值/空/0）、特殊情况。\n"
                + "- 各用例 output 严禁完全相同：每个用例必须考察不同方面、输出应各不相同，避免学生靠写死输出蒙混过关。\n"
                + "- 至少包含 1 个边界用例（0/空输入/单元素/负数）和 1 个易溢出或大数据量用例（大数相加/相乘、n 取最大范围等），用于\"故意找茬\"。\n"
                + "- output 每条用例要精确匹配 referenceCode 的实际输出（末尾无多余空格、无多余换行）。\n"
                + "- 每个用例的 score 之和必须等于该题 score。\n"
                + "\n"
                + "【严禁事项】\n"
                + "- 严禁在 JSON 之外的任何地方添加文字\n"
                + "- 严禁返回对象格式（{...}），必须是数组格式（[...]）\n"
                + "- 严禁 title 只写题目名称而没有【题目描述】【输入格式】【输出格式】【样例输入】【样例输出】\n"
                + "- 严禁 starterCode 给出完整答案或核心算法实现（必须留 TODO 让学生补全）\n"
                + "- 严禁 referenceCode 与 starterCode 完全相同（starterCode 必须留出需要学生补全的部分）\n"
                + "- 严禁输出与 testCases 期望不符的 referenceCode\n";
    }

    /** 编程题用户提示词 */
    private String buildProgrammingUserPrompt(String topic, int difficulty, String lang, int count, int mode) {
        String diffLabel = difficulty == 1 ? "简单" : difficulty == 3 ? "困难" : "中等";
        String nonce = Long.toHexString(System.nanoTime());
        String l = (lang == null || lang.trim().isEmpty()) ? "java" : lang;
        StringBuilder sb = new StringBuilder();
        sb.append("请生成恰好 ").append(count).append(" 道关于「").append(topic).append("」的编程题（type=6），不要多也不要少。\n");
        sb.append("编程语言：").append(l).append("，language 字段填 \"").append(l).append("\"。\n");
        sb.append("难度：").append(diffLabel).append("。\n");
        sb.append("题目要覆盖该主题的不同方面，避免雷同，侧重考察算法思维与编码实现能力。\n");
        if (mode == 0) {
            sb.append("本题只生成「完整编程题」：每道 mode=0，学生写完整程序（含 main 入口），starterCode 有时给空字符串、有时给最小 main 骨架，languages 填 [\"java\",\"python\",\"c\",\"cpp\"]。\n");
        } else if (mode == 1) {
            sb.append("本题只生成「函数题」：每道 mode=1，学生只补全函数体，starterCode 必须用 __FUNCTION_BODY__ 标记函数体位置；必须语言锁定，languages 填 [\"").append(l).append("\"]。\n");
            sb.append("每道题的 title 必须包含【函数接口定义】段（明确函数名、参数与返回类型，如「def MaxProduct2( array , m )」）和【裁判测试程序样例】段（给出调用该函数的 main 驱动），且与 starterCode 里的函数签名、main 驱动完全一致。\n");
            sb.append("每道题 title 末尾还要带【代码长度限制】【时间限制】【内存限制】三段，时间/内存分别与 timeLimitMs、memoryLimitMb 字段一致。\n");
        } else {
            sb.append("请混合出「完整编程题（mode=0）」和「函数题（mode=1，补全函数体）」两类，不要全是同一类。\n");
        }
        sb.append("只返回纯 JSON 数组。\n");
        sb.append("唯一标识：").append(nonce).append("。请确保生成的题目与你以往出过的完全不同。");
        return sb.toString();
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
     * AI 严格判题：编程题提交后对代码做"找茬式"审查。
     * 重点排查本地固定用例覆盖不到的隐患：边界值、整数溢出、除零、空输入、
     * 负数、极大输入、off-by-one、数组越界、特殊情况等。
     *
     * @param question   编程题（含题目、参考代码、分值）
     * @param userAnswer 学生提交的代码
     * @param language   学生作答使用的语言（java/python/c/cpp）
     * @return JSON: {correct: boolean, score: int, judgment: string}
     */
    public String judgeProgramming(Question question, String userAnswer, String language) throws IOException {
        if (userAnswer == null || userAnswer.trim().isEmpty()) {
            return "{\"correct\":false,\"score\":0,\"judgment\":\"未作答\"}";
        }

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 768);

        JSONArray messages = new JSONArray();

        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", "你是一个严格的 OJ 判题老师，负责对学生的编程代码做\"找茬式\"审查。\n"
                + "学生代码可能已经通过题目给出的样例或常规用例，但你必须主动寻找隐藏缺陷，不能因为样例通过就放水。\n"
                + "\n"
                + "审查重点（故意找茬）：\n"
                + "1. 边界值：0、空输入、空字符串、空数组、单元素、负数、最小/最大值\n"
                + "2. 整数溢出：大数相加/相乘、阶乘、斐波那契、累加等可能超出 int/long 范围\n"
                + "3. 除零、对零取模\n"
                + "4. off-by-one：循环边界、数组索引 ±1、length 与 length-1 混淆\n"
                + "5. 特殊情况：重复元素、极端输入规模、超时风险、输入格式处理（多空格/换行）\n"
                + "\n"
                + "评分规则：\n"
                + "- 代码逻辑正确且无明显隐患 → correct=true，score 给满分\n"
                + "- 存在边界/溢出/特殊情况隐患但常规输入能过 → correct=false，按严重程度扣分\n"
                + "- 存在会导致判题错误（WA/RE）的确定 bug → correct=false，score 给低分或 0\n"
                + "\n"
                + "返回严格的 JSON 格式，不要其他内容：\n"
                + "{\"correct\": true/false, \"score\": 0-该题分值, \"judgment\": \"简短评语，指出发现的具体问题（若无问题则说明通过）\"}");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "题目：\n" + question.getTitle() + "\n"
                + "\n参考代码：\n" + (question.getReferenceCode() != null ? question.getReferenceCode() : "") + "\n"
                + "该题分值：" + question.getScore() + "\n"
                + "学生作答语言：" + (language != null ? language : "未知") + "\n"
                + "学生代码：\n" + userAnswer.trim() + "\n"
                + "\n请严格审查并返回 JSON。");
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "grade", "编程严格判题");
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
                // 复查失败：返回中性结果（correct=true 满分），由调用方沿用本地判题结果
                return "{\"correct\":true,\"score\":" + question.getScore()
                        + ",\"judgment\":\"AI 复查异常，已采用本地判题结果\"}";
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
     * AI 估算目标院校的择校情报：历年复试线、历年复录比、复试人数、年薪、校园风光
     * @param school 目标院校
     * @param major  目标专业
     * @return JSON: {"scoreLines":[{"year":..,"score":..}],"ratioLines":[{"year":..,"ratio":..}],
     *                 "reexamCount":..,"salaryWan":..,"scene":"..","note":".."}
     */
    public JSONObject suggestSchoolProfile(String school, String major) throws IOException {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 1024);
        body.put("temperature", 0.3);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "你是考研择校数据助手。根据目标院校和专业，给出择校情报（均为 AI 估算，供参考）。\n"
            + "规则：\n"
            + "1. scoreLines 给近 4 年该专业考研复试线（初试总分整数），按年份升序；年份用考研届年份（如 2023 表示 23考研，2026 表示 26考研）。\n"
            + "2. ratioLines 给近 4 年复录比（复试人数÷拟录取人数，保留 1 位小数，如 1.4），年份与 scoreLines 对齐。\n"
            + "3. reexamCount 给最近一年该专业一志愿进入复试的大致人数（整数）。\n"
            + "4. salaryWan 给研究生毕业平均年薪（万元/年，整数）。\n"
            + "5. scene 从 gate|library|teaching|sakura|night 选一个最贴合该校气质。\n"
            + "6. note 简短说明，并注明\"AI 估算/仅供参考，以官方为准\"。\n"
            + "若专业不明确，给出相近专业合理估算并在 note 说明。\n"
            + "返回严格 JSON（不要 Markdown）：\n"
            + "{\"scoreLines\":[{\"year\":2023,\"score\":300},{\"year\":2024,\"score\":295},{\"year\":2025,\"score\":295},{\"year\":2026,\"score\":325}],\"ratioLines\":[{\"year\":2023,\"ratio\":1.3},{\"year\":2024,\"ratio\":1.4},{\"year\":2025,\"ratio\":1.4},{\"year\":2026,\"ratio\":1.5}],\"reexamCount\":200,\"salaryWan\":25,\"scene\":\"gate\",\"note\":\"AI 估算/仅供参考\"}");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "目标院校：" + (school == null ? "" : school)
                + "，目标专业：" + (major == null ? "" : major));
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "analyze", "择校情报:" + school);
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);
        return new JSONObject(jsonStr);
    }

    /**
     * AI 列出目标院校的考研招生专业
     * @param school 目标院校
     * @return JSON 数组：专业名称列表（中文）
     */
    public JSONArray suggestMajorsForSchool(String school) throws IOException {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 512);
        body.put("temperature", 0.3);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "你是考研择校助手。列出指定院校考研招生的主要专业（含学术型与专业型热门专业）。\n"
            + "规则：\n"
            + "1. 列出 8~15 个该校最有代表性的考研招生专业名称。\n"
            + "2. 只返回一个 JSON 数组，每个元素是专业名称字符串（中文）。\n"
            + "3. 不要 Markdown、不要解释文字。\n"
            + "例如：[\"计算机科学与技术\",\"软件工程\",\"电子信息\",\"金融学\",\"会计学\"]");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "院校：" + (school == null ? "" : school));
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "analyze", "专业列表:" + school);
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);
        return new JSONArray(jsonStr);
    }

    /**
     * AI 生成考研分阶段备考规划
     * @return JSON: {"title":"...","phases":[{"name":"基础期","start":"2026-08-24","end":"2026-09-30",
     *         "dailyQuota":{"高等数学":15,"英语一":10}}, ...], "note":"..."}
     */
    public JSONObject generateStudyPlan(String major, String school, String targetDate,
                                        long daysRemaining, int dailyMinutes,
                                        List<String> subjects, List<String> weakCategories,
                                        Map<String, Integer> progressByName) throws IOException {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 2048);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content",
            "你是考研备考规划专家。根据用户信息制定分阶段每日刷题计划。\n"
            + "规则：\n"
            + "1. 按剩余天数切成3-4个阶段（如基础期、强化期、冲刺期、模考期），用日期区间表示（start/end，格式 yyyy-MM-dd）。\n"
            + "2. 每个阶段给出 dailyQuota：键必须是用户提供的科目名，值是每科每天建议刷题数量（8-25题之间）。\n"
            + "3. 弱项科目（如果提供了）每天配额适当增加。\n"
            + "4. 根据用户提供的各科当前进度调整配额：进度低的科目每天配额更高，进度高的科目适当降低。\n"
            + "5. 每天总刷题量应匹配用户每日可投入时间（约3分钟/题）。\n"
            + "返回严格JSON格式（不要Markdown）：\n"
            + "{\"title\":\"计划标题\",\"phases\":[\n"
            + "  {\"name\":\"基础期\",\"start\":\"2026-08-24\",\"end\":\"2026-09-30\",\"dailyQuota\":{\"科目名\":题数}},\n"
            + "  ...\n"
            + "], \"note\":\"简短说明\"}");
        messages.put(sysMsg);

        StringBuilder sb = new StringBuilder();
        sb.append("我要考研，专业：").append(major == null ? "" : major);
        if (school != null && !school.trim().isEmpty()) sb.append("，报考院校：").append(school.trim());
        sb.append("。考试日期：").append(targetDate == null || targetDate.isEmpty() ? "未定" : targetDate);
        sb.append("，剩余约").append(daysRemaining).append("天，每日可投入约").append(dailyMinutes).append("分钟。");
        if (subjects != null && !subjects.isEmpty()) {
            sb.append("备考科目：").append(String.join("、", subjects)).append("。");
        }
        if (progressByName != null && !progressByName.isEmpty()) {
            StringBuilder pb = new StringBuilder();
            for (Map.Entry<String, Integer> e : progressByName.entrySet()) {
                if (pb.length() > 0) pb.append("、");
                pb.append(e.getKey()).append(" 已复习 ").append(e.getValue()).append("%");
            }
            sb.append("各科当前进度：").append(pb).append("。");
        }
        if (weakCategories != null && !weakCategories.isEmpty()) {
            sb.append("薄弱科目：").append(String.join("、", weakCategories)).append("。");
        }
        sb.append("请制定分阶段每日刷题计划。");

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", sb.toString());
        messages.put(userMsg);

        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "analyze", "考研规划:" + major);
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        try {
            return new JSONObject(jsonStr);
        } catch (Exception e) {
            throw new IOException("AI 规划生成解析失败: " + e.getMessage());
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
                        JSONObject msg = choice.getJSONObject("message");
                        // deepseek-reasoner 的 content 可能为 JSON null，需容错处理
                        String content = "";
                        if (msg.has("content") && !msg.isNull("content")) {
                            content = msg.getString("content").trim();
                        }
                        if (!content.isEmpty()) {
                            return content;
                        }
                        // 关键修复：content 为空时严禁回退返回 reasoning_content（思维链）——
                        // 那是推理文本不是 JSON，拿去解析只会产出 {π/2} 这类碎片并报"格式异常"。
                        // 这里直接抛可重试错误：token 预算被推理耗尽 / 网关截断，重试大多能恢复。
                        if (msg.has("reasoning_content") && !msg.isNull("reasoning_content")) {
                            String reasoning = msg.getString("reasoning_content");
                            throw new IOException("AI 正文为空、仅返回推理文本（长度 "
                                    + reasoning.length() + " 字符），通常是输出 token 预算被推理耗尽或网关截断");
                        }
                        throw new IOException("AI 返回了空内容（content 和 reasoning_content 均为空），可能 token 不足或触发内容过滤");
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

        // 保存原始输出预览用于错误诊断（用 rawText 而非提取碎片，能看到真实开头）
        String preview = rawText.length() > 500 ? rawText.substring(0, 500) + "..." : rawText;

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
        if (title == null || title.trim().isEmpty()) {
            return null;
        }

        String optionA = qJson.optString("optionA", "").trim();
        String optionB = qJson.optString("optionB", "").trim();
        String optionC = qJson.optString("optionC", "").trim();
        String optionD = qJson.optString("optionD", "").trim();

        // 单选题(type=1)或多选题(type=4)必须有4个非空选项，否则丢弃
        if (qType == 1 || qType == 4) {
            if (optionA.isEmpty() || optionB.isEmpty() || optionC.isEmpty() || optionD.isEmpty()) {
                return null; // 选项不完整，丢弃此题
            }
            // 选项去重：任意两项内容相同（忽略大小写）→ 歧义，丢弃
            if (hasDuplicateOption(optionA, optionB, optionC, optionD)) {
                System.out.println("[AIService] 丢弃选项重复的题 type=" + qType
                        + ": " + (title.length() > 50 ? title.substring(0, 50) + "…" : title));
                return null;
            }
        }

        String answer = qJson.optString("answer", "");
        String explanation = qJson.optString("explanation", "");
        // 单选/判断/多选必然存在唯一正确答案：解析若声称「无正确选项 / 无答案」，
        // 说明模型把推理过程算对了、最后结论却写错（例如算出安全序列后仍写“无正确选项”），
        // 这类题会在批改时把用户答案误判为错，入库前直接丢弃，由上层触发重生成。
        if (claimsNoCorrectAnswer(qType, explanation)) {
            System.out.println("[AIService] 丢弃疑似“无正确答案”的题 type=" + qType
                    + ": " + (title.length() > 50 ? title.substring(0, 50) + "…" : title));
            return null;
        }
        answer = reconcileAnswerExplanation(qType, answer, explanation,
                new String[]{optionA, optionB, optionC, optionD});

        // 答案规范化 + 确定性合法性校验（答案与选项冲突的第一道防线）
        answer = normalizeAndValidateAnswer(qType, answer, title);
        if (answer == null) {
            return null; // 答案非法（单选填了多字母、判断非对/错等），丢弃此题
        }

        Question q = new Question();
        q.setId(id);
        q.setType(qType);
        q.setTitle(title);
        q.setOptionA(optionA);
        q.setOptionB(optionB);
        q.setOptionC(optionC);
        q.setOptionD(optionD);
        q.setAnswer(answer);
        q.setReferenceAnswer(qJson.optString("referenceAnswer", ""));
        q.setExplanation(explanation);
        q.setScore(qJson.optInt("score", 5));
        q.setCreateTime(now);
        return q;
    }

    /**
     * 规范化并校验答案合法性；非法返回 null（调用方丢弃该题）。
     *
     *  - 单选(1)：提取唯一 A-D 字母；出现 0 个或 ≥2 个字母（如 "AB"、"A和B"）视为歧义 → null
     *  - 多选(4)：规范化为去重排序后的 A-D 字母，且至少 2 个；否则 → null
     *  - 判断(2)：规范化为 "对"/"错"；否则 → null
     *  - 填空(3)/其他：仅规范化，不丢弃
     */
    private String normalizeAndValidateAnswer(int qType, String answer, String title) {
        if (answer == null) answer = "";
        String a = answer.trim();
        if (qType == 1) {
            String letter = singleChoiceLetter(a);
            if (letter == null) {
                System.out.println("[AIService] 丢弃单选答案非法的题: "
                        + (title.length() > 50 ? title.substring(0, 50) + "…" : title) + " (answer=" + a + ")");
                return null;
            }
            return letter;
        }
        String norm = Question.normalizeAnswer(a, qType);
        if (qType == 4) {
            if (norm.length() < 2) {
                System.out.println("[AIService] 丢弃多选答案非法的题: "
                        + (title.length() > 50 ? title.substring(0, 50) + "…" : title) + " (answer=" + a + ")");
                return null;
            }
        } else if (qType == 2) {
            if ("正确".equals(norm)) norm = "对";
            else if ("错误".equals(norm)) norm = "错";
            if (!norm.equals("对") && !norm.equals("错")) {
                System.out.println("[AIService] 丢弃判断答案非法的题: "
                        + (title.length() > 50 ? title.substring(0, 50) + "…" : title) + " (answer=" + a + ")");
                return null;
            }
        }
        return norm;
    }

    /** 提取单个 A-D 字母；出现 0 个或 ≥2 个不同字母返回 null（用于单选答案校验，杜绝“多答案”） */
    private String singleChoiceLetter(String s) {
        if (s == null) return null;
        String t = s.replace('Ａ', 'A').replace('Ｂ', 'B').replace('Ｃ', 'C').replace('Ｄ', 'D').toUpperCase();
        java.util.Set<Character> letters = new java.util.TreeSet<>();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= 'A' && c <= 'D') letters.add(c);
        }
        if (letters.size() == 1) return letters.iterator().next().toString();
        return null;
    }

    /** 选项去重：任意两项内容相同（忽略大小写）即视为歧义 */
    private boolean hasDuplicateOption(String a, String b, String c, String d) {
        String[] arr = {a, b, c, d};
        for (int i = 0; i < arr.length; i++) {
            for (int j = i + 1; j < arr.length; j++) {
                if (arr[i].equalsIgnoreCase(arr[j])) return true;
            }
        }
        return false;
    }

    /**
     * 纠正「answer 与 explanation 自相矛盾」的题。
     *
     * 模型偶发把 answer 写成一个选项字母，但 explanation 里推导出的结论是另一个选项
     * （例如 answer=B、解析结尾写「因此正确答案是 D」）。这类矛盾会直接判错用户答案，
     * 必须在入库前纠掉。策略：当 explanation 明确点出最终结论时，以其为准覆盖 answer；
     * 同时把选项字母规范化为 A/B/C/D 单字母，避免全角Ａ等导致判定失败。
     *
     * 判断题(type=2)同理：answer 写「对」、解析却推出「故命题错误」时，以解析结论为准
     * 覆盖 answer，避免入库后按错误答案批改用户。
     */
    private String reconcileAnswerExplanation(int qType, String answer, String explanation, String[] opts) {
        if (answer == null) answer = "";
        String a = answer.trim();

        // 1. 选项题：answer 必须是单个 A/B/C/D 字母（兼容全角ＡＢＣＤ 与 "A." 等写法）
        if (qType == 1 || qType == 4) {
            String letter = extractOptionLetter(a);
            if (letter != null) {
                a = letter;
            }
            // 2. 从解析中提取最终结论：正确答案是X / 故选X / 答案是X / 选X
            String concluded = extractConclusionLetter(explanation);
            if (concluded != null && !concluded.equals(a)) {
                System.out.println("[AIService] 纠偏 answer/explanation 矛盾: answer=" + a
                        + " -> " + concluded + "（依据解析结论）");
                return concluded;
            }
        }
        // 3. 判断题：解析若给出明确结论（命题正确/错误），且与 answer 矛盾，则以结论为准
        if (qType == 2) {
            String concluded = extractJudgeConclusion(explanation);
            if (concluded != null && !concluded.equals(a)) {
                System.out.println("[AIService] 纠偏判断题 answer/explanation 矛盾: answer=" + a
                        + " -> " + concluded + "（依据解析结论）");
                return concluded;
            }
        }
        return a;
    }

    /** 判断解析是否声称「没有正确答案」。
     *
     *  单选/判断/多选必然存在唯一正确答案。解析一旦出现「无正确选项 / 本题无答案 /
     *  以上均不对」这类话，说明模型把推理过程算对了、最后结论却写错（例如算出安全序列后
     *  仍写「本题无正确选项」）。这类题会在批改时把用户答案误判为错，必须在入库前丢弃。
     */
    private boolean claimsNoCorrectAnswer(int qType, String explanation) {
        if (explanation == null || explanation.isEmpty()) return false;
        if (qType != 1 && qType != 2 && qType != 4) return false;
        String[] markers = {
            "无正确选项", "没有正确选项", "无正确答案", "没有正确答案",
            "本题无答案", "本题没有答案",
            "以上均不对", "以上都不对", "以上均错误", "以上都不正确", "以上均不正确",
            "没有选项正确", "无选项正确"
        };
        for (String m : markers) {
            if (explanation.contains(m)) return true;
        }
        return false;
    }

    /** 从「A」「A.」「Ａ」等写法中提取单个选项字母，非法时返回 null */
    private String extractOptionLetter(String s) {
        if (s == null) return null;
        String t = s.replaceAll("[．.]\\s*$", "").trim().toUpperCase();
        // 全角转半角
        t = t.replace('Ａ', 'A').replace('Ｂ', 'B').replace('Ｃ', 'C').replace('Ｄ', 'D');
        if (t.length() == 1 && t.charAt(0) >= 'A' && t.charAt(0) <= 'D') {
            return t;
        }
        return null;
    }

    /** 从解析文本中提取明确结论的选项字母，例如「因此正确答案是D」「故选 B」「答案为Ｃ」 */
    private String extractConclusionLetter(String explanation) {
        if (explanation == null || explanation.isEmpty()) return null;
        String e = explanation.replace('Ａ', 'A').replace('Ｂ', 'B').replace('Ｃ', 'C').replace('Ｄ', 'D');
        Pattern p = Pattern.compile("(?:正确选项|正确答案|答案|因此选|所以选|故选|应选|选)\\s*(?:是|为|:|：)?\\s*([ABCD])\\b");
        Matcher m = p.matcher(e);
        String found = null;
        while (m.find()) {
            found = m.group(1);
        }
        return found;
    }

    /**
     * 从判断题解析中提取最终结论（对/错）。
     *
     * 模型偶发在判断题里把 answer 写成「对」，解析却推导出「故命题错误」。这里识别解析里
     * 明确的结论性表述，取最后一次出现（结论通常在结尾），返回「对」或「错」；无明确结论返回 null。
     * 只匹配强结论词（命题/说法 + 正确|错误|成立|不成立，或 故/因此/所以/综上/于是 + 正确|错误|成立|不成立，
     * 或 答案为 对|错|正确|错误），刻意避开单字「对/错」，防止把「对应」「配对」这类词误判成结论。
     */
    private String extractJudgeConclusion(String explanation) {
        if (explanation == null || explanation.isEmpty()) return null;
        Pattern p = Pattern.compile(
            "(?:命题|说法|该命题|该说法|此命题|此说法|上述命题|上述说法)\\s*(?:是|为)?\\s*(正确|错误|成立|不成立)"
            + "|(?:故|因此|所以|综上|因而|由此可见|于是)\\s*(?:是|为)?\\s*(正确|错误|成立|不成立)"
            + "|答案\\s*(?:是|为)?\\s*(正确|错误|对|错)");
        Matcher m = p.matcher(explanation);
        String last = null;
        while (m.find()) {
            String g = m.group();
            if (g.contains("错误") || g.contains("不成立") || g.endsWith("错")) {
                last = "错";
            } else if (g.contains("正确") || g.contains("成立") || g.endsWith("对")) {
                last = "对";
            }
        }
        return last;
    }

    /**
     * AI 质检：深度模式默认跳过验证（reasoner 推理能力强）；
     * 但数学/408 计算类题目例外——实测 reasoner 也会犯「已执行时长双重计算」
     * 这类算术错误（如调度题把 Q1 已跑的 4ms 又计入 Q2，周转时间全错），
     * 因此深度模式下这两类科目仍要做一轮质检。
     * 普通模式单轮全量复查（keep/fix/drop）。
     * 非选择题原样保留；质检失败（网络/解析异常）时原样返回，不阻塞出题。
     */
    private List<Question> selfVerify(List<Question> questions, String topic, boolean deep) throws IOException {
        if (questions == null || questions.isEmpty()) return questions;
        if (topic != null && (topic.contains("阅读") || topic.contains("完形") || topic.contains("cloze"))) {
            return questions;
        }
        // 所有模式（含深度）都必须跑质检：reasoner 出题虽准但偶有计算/答案矛盾，质检是最后一道防线。
        // 深度模式质检更严格：发现硬伤直接 drop（不再 fix），宁缺毋滥。
        System.out.println("[AIService][selfVerify] enter size=" + questions.size() + " deep=" + deep
                + " topic=" + topic);
        List<Question> verified = verifyOnce(questions, topic, deep);
        System.out.println("[AIService][selfVerify] exit size=" + verified.size());
        return verified;
    }

    /**
     * 单轮 AI 质检。strict=true（深度模式）时只做严格终审：只保留/丢弃、不再 fix，且只抓确定硬伤，
     * 避免过度挑剔误删好题；宁缺毋滥，错题直接丢弃。strict=false（普通模式）允许 fix 小问题。
     * 返回质检后的题目列表（非选择题原样保留）。
     */
    private List<Question> verifyOnce(List<Question> questions, String topic, boolean strict) throws IOException {
        java.util.List<Integer> choiceIdx = new ArrayList<>();
        JSONArray arr = new JSONArray();
        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            if (q.getType() == 1 || q.getType() == 2 || q.getType() == 4) {
                choiceIdx.add(i);
                JSONObject o = new JSONObject();
                o.put("type", q.getType());
                o.put("title", q.getTitle() != null ? q.getTitle() : "");
                o.put("optionA", q.getOptionA() != null ? q.getOptionA() : "");
                o.put("optionB", q.getOptionB() != null ? q.getOptionB() : "");
                o.put("optionC", q.getOptionC() != null ? q.getOptionC() : "");
                o.put("optionD", q.getOptionD() != null ? q.getOptionD() : "");
                o.put("answer", q.getAnswer() != null ? q.getAnswer() : "");
                o.put("explanation", q.getExplanation() != null ? q.getExplanation() : "");
                o.put("score", q.getScore());
                arr.put(o);
            }
        }
        if (arr.length() == 0) return questions;

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 8192);
        body.put("temperature", 0.2); // 低温度更稳定
        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        String prompt;
        if (strict) {
            prompt = "你是严格的出题终审员（深度模式质检）。\n"
                + "质检流程（强制三步，不得跳过）：\n"
                + "第一步：忽略题目给出的 answer 与 explanation，自己独立解题；\n"
                + "第二步：将独立结果与题目 answer、解析逐项比对；\n"
                + "第三步：按下述清单查硬伤并裁决。\n"
                + "返回 JSON 中每题必须带 check 字段，如实写出第一步的解题过程：数学题必须写出实际算出的关键数值"
                + "（极限值/导数/积分/概率等）；计算类题（调度/页面置换/磁盘调度/子网划分/Cache）必须列出完整时间轴或逐步模拟表。"
                + "check 缺失或没有实际计算内容的裁决无效，必须重新质检。\n"
                + "只抓确定存在的硬伤并判 drop（不要修复、不要改题）：\n"
                + "1. 多个答案：单选题不止一个正确选项，或多选题漏选/多选了正确项\n"
                + "2. 答案与选项冲突：answer 指向的选项内容其实不是正确答案\n"
                + "3. 选项互为等价表述：多个选项是同一条件的等价改写，导致多个选项都对\n"
                + "4. 题干含糊导致答案无法唯一确定\n"
                + "5. 计算数值错误：各段执行时长之和必须等于总需求（严禁把前面阶段已执行的时长重复计入后面阶段）、"
                + "每段不超过时间片上限、时间轴首尾相接无重叠无空洞、周转时间=完成时刻−到达时刻。\n"
                + "没有硬伤一律 keep，question 字段填 null。\n"
                + "只返回严格 JSON（不要 Markdown 代码块）：{\"results\":[{\"index\":0,\"check\":\"你的独立解题过程\",\"verdict\":\"keep|drop\",\"reason\":\"一句话理由\",\"question\":null},...]}\n"
                + "index 是输入数组的下标，必须与输入顺序一致，逐题对应，不要遗漏任何一题。";
        } else {
            prompt = "你是严格的出题质检员。逐题复查以下题目，重点抓五类问题：\n"
                + "质检流程（强制）：先忽略题目给出的 answer 与 explanation 独立解题（在 check 字段写出解题过程与关键数值），"
                + "再与题目答案比对，然后按下述清单裁决。check 缺失或没有实际计算内容的裁决无效。\n"
                + "1. 答案与选项冲突：answer 指向的选项内容其实不是正确答案\n"
                + "2. 多个答案：单选题不止一个正确选项，或多选题漏选/多选了正确项\n"
                + "3. 有争议/歧义：题干表述含糊，导致答案不唯一或无法唯一确定\n"
                + "4. 选项互为等价表述：单选/多选里多个选项是同一条件的等价改写（如「结点有左孩子」「2k≤结点总数」「结点不是叶子」本质是同一条件），导致多个选项都对——这类题直接判 drop\n"
                + "5. 计算类题目数值错误：凡调度/页面置换/磁盘调度/子网划分/Cache 等计算题，必须自己逐步模拟一遍再核对答案与解析。"
                + "重点核查：①各段执行时长之和是否恰好等于给定总需求（严禁把前面阶段已执行的时长重复计入后面阶段，"
                + "例如进程在第1级队列已跑4ms、总需求5ms，进入第2级队列后只能再跑1ms 而不是5ms）；"
                + "②每段时长是否超过所在队列时间片上限；③时间轴是否首尾相接无重叠无空洞；"
                + "④周转时间=完成时刻−到达时刻。凡答案或解析与逐步模拟结果不符的：能修正答案和解析则 fix，修正不了则 drop\n"
                + "对每道题返回一个裁决：\n"
                + "- verdict=keep：题目没问题，question 字段可省略\n"
                + "- verdict=fix：题目有小问题，question 字段给出修正后的完整题目 JSON（含 type/title/optionA-D/answer/explanation/score，答案必须是唯一正确的 A-D 字母或多选排序字母）\n"
                + "- verdict=drop：题目有严重歧义、无法修复，question 填 null\n"
                + "只返回严格 JSON（不要 Markdown 代码块）：{\"results\":[{\"index\":0,\"check\":\"你的独立解题过程\",\"verdict\":\"keep|fix|drop\",\"reason\":\"一句话理由\",\"question\":{...}},...]}\n"
                + "index 是输入数组的下标，必须与输入顺序一致，逐题对应，不要遗漏任何一题。";
        }
        sysMsg.put("content", prompt);
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", "请复查以下题目：\n" + arr.toString());
        messages.put(userMsg);
        body.put("messages", messages);

        long vt0 = System.currentTimeMillis();
        String responseBody = httpPostWithLog(apiUrl, body.toString(), "verify",
                "质检:" + (topic != null ? topic : "") + (strict ? "(严格终审)" : ""));
        System.out.println("[AIService][verifyOnce] http耗时=" + (System.currentTimeMillis() - vt0)
                + "ms 响应长度=" + (responseBody == null ? -1 : responseBody.length()));
        System.out.println("[AIService][verifyOnce] 响应预览="
                + (responseBody != null && responseBody.length() > 600 ? responseBody.substring(0, 600) : responseBody));
        String rawText = extractContent(responseBody);
        String jsonStr = extractJSON(rawText);

        try {
            JSONObject root = new JSONObject(jsonStr);
            JSONArray results = root.getJSONArray("results");
            String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());

            // 原题下标 → choice 子数组下标 的映射
            java.util.Map<Integer, Integer> subOf = new java.util.HashMap<>();
            for (int s = 0; s < choiceIdx.size(); s++) subOf.put(choiceIdx.get(s), s);

            java.util.Map<Integer, String> verdicts = new java.util.HashMap<>();
            java.util.Map<Integer, JSONObject> fixes = new java.util.HashMap<>();
            for (int i = 0; i < results.length(); i++) {
                JSONObject r = results.getJSONObject(i);
                int idx = r.optInt("index", -1);
                if (idx < 0 || idx >= arr.length()) continue;
                String v = r.optString("verdict", "keep");
                // 严格模式（深度）只允许 keep/drop：忽略模型的 fix，避免修复引入新错误
                if (strict && !"drop".equals(v)) v = "keep";
                verdicts.put(idx, v);
                if ("fix".equals(v) && r.opt("question") instanceof JSONObject) {
                    fixes.put(idx, r.getJSONObject("question"));
                }
            }

            List<Question> out = new ArrayList<>();
            for (int i = 0; i < questions.size(); i++) {
                Integer sub = subOf.get(i);
                if (sub == null) { // 非选择题原样保留
                    out.add(questions.get(i));
                    continue;
                }
                String v = verdicts.get(sub);
                if ("drop".equals(v)) {
                    Question dq = questions.get(i);
                    System.out.println("[AIService] 质检丢弃题: " + (dq.getTitle() != null && dq.getTitle().length() > 40 ? dq.getTitle().substring(0, 40) + "…" : dq.getTitle()));
                    continue;
                }
                if ("fix".equals(v) && fixes.containsKey(sub)) {
                    JSONObject fj = fixes.get(sub);
                    if (!fj.has("type")) fj.put("type", questions.get(i).getType());
                    if (!fj.has("score")) fj.put("score", questions.get(i).getScore());
                    Question fixed = buildQuestion(fj, -1, now);
                    if (fixed != null) {
                        fixed.setId(questions.get(i).getId());
                        out.add(fixed);
                    } else {
                        // 修正后仍非法 → 丢弃
                        System.out.println("[AIService] 质检修正后仍非法，丢弃题 index=" + i);
                    }
                    continue;
                }
                out.add(questions.get(i));
            }
            return out;
        } catch (Exception e) {
            System.err.println("[AIService] 质检解析失败，忽略质检: " + e.getMessage());
            return questions;
        }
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

    /** 出题设置模型：deep=true 走推理模型(genModel)，否则走通用模型(model)快速出题。
     *  deepseek-reasoner 不支持 temperature/top_p 等采样参数，携带可能被网关拒绝(400)，故省略。 */
    private void putGenModel(JSONObject body, boolean deep) {
        String m = deep ? genModel : model;
        body.put("model", m);
        if (!m.toLowerCase().contains("reasoner")) {
            body.put("temperature", temperature);
        }
    }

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
                + "【答案化简规范 - 必须遵守】\n"
                + "  - 所有答案必须化简到最简形式：能算出具体数值的一定要算出最终结果，严禁把未化简的表达式当答案\n"
                + "  - 例如：sin(π/2) 要写成 1、cos 0 写成 1、√4 写成 2、2³ 写成 8、log 1 写成 0\n"
                + "  - 分式必须约分：4/8 写成 1/2；根式必须化简：√8 写成 2√2\n"
                + "  - 单选/多选的正确选项内容必须是化简后的最简结果，answer 字母必须指向那个化简后的选项；填空/解答题的参考答案也必须给出化简后的最终结果\n"
                + "\n"
                + "【题目表述严谨性 - 必须遵守】\n"
                + "  - 涉及极限、趋近的表述必须用精确术语：\"趋近于0 / 趋于0 / 趋于无穷大 / 无限接近\"，严禁用\"远小于 / 差得多 / 很小 / 很大\"等含糊说法替代\n"
                + "  - 例：\"时间片趋近于0\" 不得写成 \"时间片远小于切换开销\"（10 远小于 1000000，但 10 并不趋近于 0）\n"
                + "  - 题目给出的条件必须明确、无歧义、可据以唯一确定答案，禁止因表述含糊而导致答案不唯一或无法判断\n"
                + "\n"
                + "【答案一致性 - 必须遵守】\n"
                + "  - explanation 的结论必须与 answer 字段完全一致：answer 填哪个字母，解析里\"正确答案/应选\"就必须是哪个字母\n"
                + "  - 严禁解析结论与 answer 字段矛盾（如 answer=D 但解析却写\"正确答案是 C\"，这是严重错误）\n"
                + "  - 解析里凡是提到正确选项的字母，都必须与 answer 字段一致\n"
                + "  - 判断题同理：answer=\"对\"时解析结论必须是\"对/正确\"，answer=\"错\"时解析结论必须是\"错/错误\"\n"
                + "  - 解析必须给出唯一、明确的结论，严禁自相矛盾、反复改口（如\"对…但错…因此又是对的\"这种来回摇摆一律禁止）\n"
                + "  - 严禁在解析中暴露你的犹豫、推导过程的反转或\"其实有两种说法\"等自我否定式表述\n"
                + "\n"
                + "【唯一正确答案 - 最高优先级】\n"
                + "  - 单选题必须有且仅有一个正确选项，其余三个选项必须明显错误、可被明确排除\n"
                + "  - 严禁出现两个选项都正确、或都说得通的情况；一旦出现多答案，该题作废重出\n"
                + "  - 多选题的正确答案集合必须完整且无争议，干扰项必须明显错误\n"
                + "  - 判断题必须是客观事实/定义上的唯一判断，严禁出学界尚有争议、或依赖主观判断的命题\n"
                + "  - 严禁出答案依赖语境缺失、表述含糊、无法唯一确定答案的歧义题\n"
                + "  - answer 必须准确指向那个唯一正确选项的字母，且该选项内容必须确实是正确答案（答案与选项绝不能冲突）\n"
                + "  - 严禁出「下列哪项是……的前提/条件/充要条件」这类问法：一旦正确条件存在多种等价表述，模型往往会把等价说法同时塞进 A/B/C，导致多个正确选项（例如「结点有左孩子」「2k≤结点总数」「结点不是叶子」本质是同一条件）——这类题一律禁止\n"
                + "  - 单选题四个选项必须是同一层面、彼此并列、互不等价的可区分概念；严禁把正确条件的等价改写拆成多个选项\n"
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
                + "【判断题特别说明】\n"
                + "判断题的 answer 字段只能填 \"对\" 或 \"错\"，且必须是该命题在客观事实/定义上的正确判断。\n"
                + "出题步骤：先独立判断命题本身是真还是假，再据此填 answer——命题为真填\"对\"，命题为假填\"错\"，不允许凭感觉或为了\"设置陷阱\"而故意写反。\n"
                + "explanation 必须给出唯一结论（对/错）+ 一条关键理由，简短有力，禁止把推演过程的正反两种说法都写出来。\n"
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
        String diffLabel = difficulty == 1 ? "简单" : difficulty == 3 ? "困难" : "中等";
        String diffDesc = difficultyDesc(topic, difficulty);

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
        boolean isMath = isMathTopic(topic);
        String mathGuard = isMath ? "- 【重要】严禁出物理、力学、工程应用类题目，必须聚焦数学理论本身，出纯数学题\n" : "";
        // 强随机种子
        String nonce = Long.toHexString(System.nanoTime());

        // 常见套路题禁止列表（根据主题动态生成）——作为提示词中明确禁止的题目。
        // 注意：科目名「数一/数二/数三」并不含「概率」「矩阵」「高数」字样，
        // 因此必须把整个考研数学也算进来，否则按大科目出题时这些禁令会全部失效。
        boolean kyMath = isKaoyanMath(topic);
        StringBuilder banned = new StringBuilder();
        if (kyMath || topic.contains("泊松") || topic.contains("概率")) {
            banned.append("- 禁止出「P(X=1)=P(X=2) 求λ」及其一切变形（包括 P(X=1)=2P(X=2) 这类只换系数的）\n")
                  .append("- 禁止出「已知期望和方差相等判断分布」\n")
                  .append("- 禁止出「投一枚硬币/掷一个骰子…」这种高中古典概型送分题\n")
                  .append("- 禁止出「已知正态分布 N(μ,σ²)，查表求 P(X<a)」这种一步查表题\n");
        }
        if (kyMath || topic.contains("矩阵") || topic.contains("线性代数")) {
            banned.append("- 禁止出「求2×2矩阵的逆矩阵」\n")
                  .append("- 禁止出「判断向量是否线性相关」这种过于简单的题\n")
                  .append("- 禁止出「已知特征值与特征向量，直接求 Aβ 的坐标」这类一步代入题\n")
                  .append("- 禁止出「给一个具体3×3矩阵，直接算行列式」这种计算器题\n")
                  .append("- 禁止出「求矩阵 A=[] 的秩」且矩阵本身已是行阶梯形或接近阶梯形的送分题\n");
        }
        if (kyMath || topic.contains("微积分") || topic.contains("高数")) {
            banned.append("- 禁止出「求y=x²的导数」这种过于基础的题\n")
                  .append("- 禁止出「求∫x dx」\n")
                  .append("- 禁止出「给定 f(a)、f(b) 直接用拉格朗日中值定理求 f'(ξ)」这类一步代入题\n")
                  .append("- 禁止出「求 lim(x→0) sinx/x」「求 lim(x→∞) (1+1/x)^x」这种重要极限的纯数字默写题\n")
                  .append("- 禁止出「求 y=e^x 的不定积分」「y=lnx 求 dy/dx」这种套微分/积分表题\n")
                  .append("- 禁止出「给一个多项式，求其在某点的函数值/极值」这种初中代数题\n");
        }
        // 考研数学：统一强化禁令，防止"简单档"退回课本坐标系
        if (kyMath) {
            banned.append("- 【考研数学铁律-极高优先级】严禁任何「本科期末考以下」难度的题！\n")
                  .append("- 【考研数学铁律】即使难度选了简单，也不能出'定义抄一遍、公式代一次'的题。\n")
                  .append("  真题的第 1 题都不会这样出：必须有变形/辨析/联动之一，否则就是废题，必须重出。\n")
                  .append("- 单选题的4个选项必须都是精心设计的干扰项，不能出现'A比B大一眼就能排除'的凑数选项；\n")
                  .append("  每个错误选项都对应一种典型错误做法（符号错、漏条件、概念混淆、计算漏项）。\n");
        }
        String bannedPatterns = banned.length() == 0 ? "" : "【严禁以下套路题】\n" + banned;

        // 阅读理解类主题 → 先生成短文，再出题
        boolean isReading = topic.contains("阅读") || topic.contains("完形") || topic.contains("cloze");
        String readingPrefix = "";
        if (isReading) {
            readingPrefix = "【阅读理解模式-严格遵循】请先写一篇与「" + topic + "」相关的英文短文。\n"
                + "【篇幅铁律】写4个完整段落，每段不少于120英文单词。短文总词数必须≥500词。词数不够就加具体例子、数据、引用、对比论证。绝对不能少于400词！\n"
                + "【格式】把短文放到每道题的 title 开头，用【】框起来，格式：【短文内容】题目文本。\n"
                + "【题目】基于短文细节内容出阅读理解题（细节题、推断题、主旨题），不是概念解释题。\n"
                + "【解析语言】explanation 必须用中文为主、可中英结合（保留关键英文词句），严禁只写英文解析。\n\n";
        }

        return readingPrefix
                + "生成 " + count + " 道关于「" + topic + "」的" + typeName + "。\n"
                + "难度：" + diffLabel + "（" + diffDesc + "）\n"
                + "\n"
                + typeExtraHint
                + bannedPatterns
                + spreadInstruction(topic, count)
                + "要求：\n"
                + "- 只返回纯 JSON 数组，不要 Markdown 代码块\n"
                + "- 题目要覆盖该主题的不同方面，避免雷同\n"
                + "- 本次出题角度：「" + angle + "」\n"
                + "- " + hint + "\n"
                + mathGuard
                + mathSanityGuard(isMath)
                + csSanityGuard(isCS408(topic))
                + "- 【极高优先级】严禁出教科书中的经典例题及其数字变形！\n"
                + "- 【极高优先级】你之前可能出过的任何题目本次都禁止再次出现！\n"
                + "- 每道题必须使用不同的数字、不同的场景、不同的问法\n"
                + "- 直接输出，不要任何前缀或后缀文字\n"
                + "- 【关键】本次请求唯一标识: " + nonce + "。这是一个全新的出题任务，请生成与你训练数据中任何典型题目都不同的原创题目。";
    }

    /** 是否为考研数学科目。注意「数一」等科目名里没有「数学」二字，
     *  只判 contains("数学") 会漏掉整个大科目出题的场景。 */
    private boolean isKaoyanMath(String topic) {
        if (topic == null) return false;
        return topic.contains("数一") || topic.contains("数二") || topic.contains("数三")
                || topic.contains("数学一") || topic.contains("数学二") || topic.contains("数学三")
                || topic.contains("考研数学");
    }

    /** 是否为数学类主题（含考研数学科目名与各分支名） */
    private boolean isMathTopic(String topic) {
        if (topic == null) return false;
        return isKaoyanMath(topic) || topic.contains("数学") || topic.contains("高数")
                || topic.contains("微积分") || topic.contains("线性代数") || topic.contains("概率")
                || topic.contains("几何") || topic.contains("统计");
    }

    /** 是否为 408 计算机学科科目（数据结构/组成原理/操作系统/计算机网络） */
    private boolean isCS408(String topic) {
        if (topic == null) return false;
        return topic.contains("408") || topic.contains("数据结构") || topic.contains("计算机组成")
                || topic.contains("操作系统") || topic.contains("计算机网络");
    }

    /**
     * 难度描述。
     *
     * 考研数学三档难度必须完整锚定在"真题坐标系"里，而不是课本坐标系：
     *  - 模型默认把「简单」理解为「课本例题 / 定义代入」，但真题里即使是公认最容易的
     *    选择题第 1~3 题，也高于本科期末考水平——考的是概念辨析 + 关键变形，不是白送。
     *  - 「中等」要覆盖真题选择中段到后段（4~6/7 题），需要自己找方法、算多步。
     *  - 「困难」对应选择压轴（第 7~8 题）+ 填空最后一题 + 解答题后半段，
     *    这是用户反馈"数一选择难才刚刚符合"的难度基准线。
     */
    private String difficultyDesc(String topic, int difficulty) {
        String t = topic == null ? "" : topic;
        if (isKaoyanMath(t)) {
            switch (difficulty) {
                case 1:
                    return "【基准】对标考研数学真题『容易档』——即真题 选择题 1~3 题、填空题 1~2 题的位置。\n"
                         + "【强调】这不是「本科高数课本题」：即使是真题的送分题，也仍然是考研语境下的容易，\n"
                         + "       至少满足以下之一：① 概念辨析 + 易错陷阱（4个选项对应4种常见错法）；\n"
                         + "       ② 一次非平凡的转化/变形后再接 2~3 步计算；\n"
                         + "       ③ 两个知识点联动（例如极限+间断点、矩阵秩+线性方程组）。\n"
                         + "【严禁】定义直接代入、套一个公式即出答案、课后习题数字变形、一眼就能看出答案的题——\n"
                         + "       这类题在考研真题中不存在，连第 1 题都不会这么出。";
                case 3:
                    return "【基准】对标考研数学真题『困难档』——即 选择题第 7~8 题（选择压轴）、\n"
                         + "       填空题最后一题、解答题后半段/最后一问 的水平。\n"
                         + "【选择压轴特征】不要以为选择题就简单：数一第 7~8 题（线代/概率位置）本身就是「小型解答题」，\n"
                         + "       必须具备：① 跨知识点综合（例如 二次型+特征值+几何应用、多维分布+大数定律）；\n"
                         + "       ② 多步推理或分类讨论；③ 四个干扰项分别对应高频易错点，不能一眼排除。\n"
                         + "【大题压轴特征】跨章节综合（中值定理+级数、二重积分+分布函数、空间解析+多元极值），\n"
                         + "       含技巧性构造、辅助函数、边界/端点讨论，答案不明显。";
                default:
                    return "【基准】对标考研数学真题『中档』——即 选择题第 4~6 题、填空题第 3~5 题、\n"
                         + "       解答题前两道（非压轴）的水平。\n"
                         + "【要求】需要多步计算并自行选择正确方法；选择题的四个选项必须设置强干扰项\n"
                         + "       （典型错误做法算出来恰好对应某个错误选项），禁止凑数选项。\n"
                         + "       题目读一遍不能直接报答案，至少要动笔 2~3 步以上才能锁定结果。";
            }
        }
        if (t.contains("408") || t.contains("数据结构") || t.contains("计算机组成")
                || t.contains("操作系统") || t.contains("计算机网络")) {
            switch (difficulty) {
                case 1:
                    return "对标 408 真题中的『容易题』——单项选择题前段水平，"
                         + "考察概念的准确辨析而非名词复述，仍需一步推理或计算";
                case 3:
                    return "对标 408 真题中的『综合应用题』——需要多知识点联动、"
                         + "带具体数值计算或完整算法/流程分析";
                default:
                    return "对标 408 真题中的『中档选择题』水平，考察机制理解与典型场景分析";
            }
        }
        if (t.contains("政治")) {
            switch (difficulty) {
                case 1:  return "对标考研政治真题单选题水平，考察对原理表述的准确辨析，而非死记硬背";
                case 3:  return "对标考研政治真题多选题/材料分析题水平，需要辨析易混选项并结合材料";
                default: return "对标考研政治真题中档题水平，考察原理理解与时政结合";
            }
        }
        // 非考研科目：保留原有通用描述
        switch (difficulty) {
            case 1:  return "考察基础概念和常见知识点";
            case 3:  return "考察深入理解和综合运用，涉及细节和边缘情况";
            default: return "考察理解与应用能力，需要一定的分析判断";
        }
    }

    /**
     * 数学题正确性自检要求。
     *
     * 起因：曾生成过 f(x,y)=6xy 在单位正方形上的「概率密度」（全域积分为 3 而非 1），
     * 且模型在 explanation 里自述「题目有误…此处按 f(x,y)=4xy 计算」，
     * 废题仍照常发给了用户。
     */
    private String mathSanityGuard(boolean isMath) {
        if (!isMath) return "";
        return "- 【正确性自检-极高优先级】每道题输出前必须自检：概率密度在全域上的积分必须恰好等于 1；"
             + "分布参数、矩阵阶数、积分上下限等条件必须相容且有解；最终答案应能化简为确定的值。\n"
             + "- 【正确性自检】若自检不通过，必须重新构造题目后再输出。"
             + "严禁把有问题的题目连同「题目有误」「此处按…计算」「正确题目应改为…」之类的说明"
             + "一起写进 explanation —— 这类输出一律视为不合格。\n";
    }

    /**
     * 408 计算类题目数值自检要求。
     *
     * 起因：曾生成过多级反馈队列调度题，解析中 P2 在第2级队列「运行 5ms 完成」，
     * 但 P2 已在第1级队列跑了 4ms（总需求才 5ms，只剩 1ms），属于典型的
     * 「已执行时长双重计算」错误，导致周转时间答案严重偏差。数学有 mathSanityGuard，
     * 408 的调度/置换/划分类计算题同样需要数值自检。
     */
    private String csSanityGuard(boolean isCS) {
        if (!isCS) return "";
        return "- 【数值自检-极高优先级】凡涉及计算的题（进程调度/周转时间、页面置换、磁盘调度、"
             + "Cache 映射、子网划分、CRC、流水线、PV 操作信号量值等），输出前必须先逐步模拟再作答：\n"
             + "  ① 每个进程/请求的各段执行时长之和必须恰好等于题目给定的总需求，"
             + "严禁把前面阶段已执行的时长重复计入后面阶段；\n"
             + "  ② 每一段执行时长不得超过所在队列/设备的时间片或服务上限；\n"
             + "  ③ 时间轴必须首尾相接：下一段的开始时刻 = 上一段结束时刻，不得重叠或留洞；\n"
             + "  ④ 周转时间 = 完成时刻 − 到达时刻；带权周转时间 = 周转时间 ÷ 服务时间；\n"
             + "  ⑤ 最终答案必须能从时间轴逐步推出，explanation 中的每一时刻都要与答案互相一致。\n"
             + "- 【数值自检】若自检不通过，必须重新计算后再输出。"
             + "严禁把错误过程连同「题目有误」「应为…」之类的说明写进 explanation。\n";
    }

    /** 大科目（未选知识点）需跨板块分布出题，避免全部集中在单一子科目 */
    private String spreadInstruction(String topic, int count) {
        if (topic == null) return "";
        if (topic.contains("重点考察")) return ""; // 已选知识点 → 聚焦出题，不强制分散
        String subAreas;
        if (topic.contains("数一") || topic.contains("数学一") || topic.contains("数三") || topic.contains("数学三")) {
            subAreas = "高等数学、线性代数、概率论与数理统计";
        } else if (topic.contains("数二") || topic.contains("数学二")) {
            subAreas = "高等数学、线性代数（不含概率论）";
        } else if (topic.contains("408") || topic.contains("计算机综合")) {
            subAreas = "数据结构、计算机组成原理、操作系统、计算机网络";
        } else if (topic.contains("政治")) {
            subAreas = "马克思主义基本原理、毛泽东思想和中国特色社会主义理论体系、中国近现代史纲要、思想道德与法治、形势与政策";
        } else {
            return "";
        }
        return "【跨板块分布-极高优先级】「" + topic + "」是一个综合科目，本次 " + count
            + " 道题必须平均分散到它的各主要板块（" + subAreas + "），严禁全部集中在单一板块（例如不能都出概率论），每道题尽量落在不同板块。\n";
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
                + "- 最终答案必须化简到最简：如 sin(π/2) 写成 1、√8 写成 2√2、4/8 写成 1/2\n"
                + "- 严禁出纯概念背诵题，必须出需要计算/推导/分析的综合题\n"
                + "\n"
                + "【严禁事项】\n"
                + "- 严禁在 JSON 之外的任何地方添加文字\n"
                + "- 严禁返回对象格式（{...}），必须是数组格式（[...]）\n"
                + "- 严禁 optionA-D 不为空（解答题不需要选项）\n";
    }

    /** 解答题用户提示词 */
    private String buildShortAnswerUserPrompt(String topic, int difficulty, int count) {
        String diffLabel = difficulty == 1 ? "简单" : difficulty == 3 ? "困难" : "中等";
        String diffDesc = difficultyDesc(topic, difficulty);

        String nonce = Long.toHexString(System.nanoTime());

        // 判断是否为数学主题
        boolean isMath = isMathTopic(topic) || topic.contains("函数");

        StringBuilder sb = new StringBuilder();
        sb.append("生成 ").append(count).append(" 道关于「").append(topic).append("」的解答题（type=5）。\n");
        sb.append("难度：").append(diffLabel).append("（").append(diffDesc).append("）\n");
        if (isMath) {
            sb.append("【重要】这是数学主题，必须出完整的计算题/证明题/综合应用题，不是简答题！\n");
            sb.append("每道题必须包含：已知条件、求解目标，可用LaTeX公式。\n");
            sb.append("可包含多个小问如(1)(2)(3)，参考答案给出推导步骤和最终答案。\n");
            sb.append("严禁出纯文字背诵题、概念解释题！\n");
        }
        sb.append(spreadInstruction(topic, count));
        sb.append("\n要求：\n");
        sb.append("- 只返回纯 JSON 数组，不要 Markdown 代码块\n");
        sb.append("- 题目要覆盖该主题的不同方面，避免雷同\n");
        sb.append(mathSanityGuard(isMath));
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
                + "5. 数学答案必须化简到最简形式，能算出具体数值的一定要算出最终结果（如 sin(π/2) 写成 1、√8 写成 2√2、4/8 写成 1/2）\n"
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
        String diffLabel = difficulty == 1 ? "简单" : difficulty == 3 ? "困难" : "中等";
        String diffDesc = difficultyDesc(topic, difficulty);

        StringBuilder sb = new StringBuilder();
        sb.append("请根据以下教案内容，生成 ").append(count).append(" 道").append(typeName)
          .append("，难度：").append(diffLabel).append("（").append(diffDesc).append("）。\n");
        if (topic != null && !topic.trim().isEmpty()) {
            sb.append("必须严格围绕主题：「").append(topic).append("」出题，题目的考点必须属于该主题，禁止自行更换为其他考点或章节。\n");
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
        putGenModel(body, false);
        body.put("max_tokens", 8192);  // 足够输出~30题+解析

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
        putGenModel(body, false);
        body.put("max_tokens", 4096);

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

    /** 编程题专属快捷知识点：只保留真正有编程/算法题的领域 */
    public static String[] getProgrammingTopicSuggestions() {
        return new String[] {
            "数组", "字符串", "链表", "二叉树", "排序算法",
            "动态规划", "贪心算法", "栈与队列", "哈希表", "二分查找"
        };
    }

    // ==================== HTTP 通信 ====================

    /**
     * HTTP POST 请求
     */
    /**
     * 点读笔：把单个英文单词/词组翻译成简短中文释义（供阅读理解点击查词用）。
     * @param word    待翻译的单词
     * @param context 所在句子（用于消歧，可为空）
     */
    public String translateWord(String word, String context) throws IOException {
        String w = word == null ? "" : word.trim();
        if (w.isEmpty()) return "";

        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 60);
        body.put("temperature", 0.2);

        JSONArray messages = new JSONArray();
        JSONObject sysMsg = new JSONObject();
        sysMsg.put("role", "system");
        sysMsg.put("content", "你是英汉词典。给出英文单词在给定语境下最准确的中文释义，只返回释义本身（2~8 个汉字），不要拼音、不要例句、不要解释。");
        messages.put(sysMsg);

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        String ctx = (context != null && !context.trim().isEmpty()) ? "语境：" + context.trim() + "。" : "";
        userMsg.put("content", "单词：" + w + "。" + ctx);
        messages.put(userMsg);
        body.put("messages", messages);

        String responseBody = httpPostWithLog(apiUrl, body.toString(), "translate", "单词:" + w);
        String content = extractContent(responseBody);
        if (content == null) return "";
        return content.trim()
                .replaceAll("[\"“”'‘’]", "")
                .replaceAll("[。.；;，,、]+$", "")
                .trim();
    }

    private String httpPost(String urlStr, String jsonBody) throws IOException {
        return httpPostWithLog(urlStr, jsonBody, "api", "");
    }

    /** 带日志的 HTTP POST — 记录每次 AI 调用的耗时和结果（论文实验数据） */
    private String httpPostWithLog(String urlStr, String jsonBody, String callType, String topic) throws IOException {
        return httpPostWithLog(urlStr, jsonBody, callType, topic, timeoutMs);
    }

    private String httpPostWithLog(String urlStr, String jsonBody, String callType, String topic, int timeoutMsOverride) throws IOException {
        long start = System.currentTimeMillis();
        try {
            URL url = new URL(urlStr);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(timeoutMsOverride);
            conn.setReadTimeout(timeoutMsOverride);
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
