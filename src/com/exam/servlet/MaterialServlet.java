package com.exam.servlet;

import com.exam.dao.QuestionDAO;
import com.exam.model.Question;
import com.exam.model.User;
import com.exam.service.AIService;
import com.exam.util.ExamCache;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;
import java.io.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFSlide;
import org.apache.poi.hslf.usermodel.HSLFTextShape;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.usermodel.Range;
import org.apache.poi.sl.usermodel.Shape;
import org.apache.poi.sl.usermodel.TextShape;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.json.JSONObject;

/**
 * 教案上传 + AI 分析出题 Servlet
 *
 * GET  → 展示上传页面
 * POST action=analyze  → 上传文件 → 提取文本 → 返回 JSON
 * POST action=generate → AI 分析文本 → 生成题目 → 入库 → 跳转答题
 */
@WebServlet("/material")
@MultipartConfig(
    maxFileSize = 20 * 1024 * 1024,      // 单个文件最大 20MB
    maxRequestSize = 25 * 1024 * 1024,    // 整个请求最大 25MB
    fileSizeThreshold = 1024 * 1024       // 超过 1MB 写入临时文件
)
public class MaterialServlet extends HttpServlet {

    private final QuestionDAO questionDAO = new QuestionDAO();

    /** 提取文本最大字符数（超出截断） */
    private static final int MAX_TEXT_CHARS = 60000;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        // 需要登录
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("user") == null) {
            resp.sendRedirect("user?action=login");
            return;
        }

        // 测试端点: /material?test=strip 验证 LaTeX 转换
        if ("strip".equals(req.getParameter("test"))) {
            resp.setContentType("text/plain;charset=UTF-8");
            String[] tests = {
                "\\hat{\\mu}_1",
                "\\bar{X}=20",
                "\\ldots",
                "\\begin{cases} x+y=1 \\\\ x-y=0 \\end{cases}",
                "$\\frac{1}{2}$",
                "\\overline{AB}"
            };
            StringBuilder out = new StringBuilder();
            for (String t : tests) {
                out.append("raw:  ").append(t).append("\n");
                out.append("out:  ").append(stripLatexForWord(t)).append("\n\n");
            }
            resp.getWriter().write(out.toString());
            return;
        }

        req.setAttribute("topics", AIService.getTopicSuggestions());
        req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");

        // 需要登录
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("user") == null) {
            resp.sendRedirect("user?action=login");
            return;
        }

        String action = req.getParameter("action");
        if ("analyze".equals(action)) {
            handleAnalyze(req, resp);
        } else if ("analyze-type".equals(action)) {
            handleAnalyzeTypes(req, resp);
        } else if ("auto-setup".equals(action)) {
            handleAutoSetup(req, resp);
        } else if ("topics".equals(action)) {
            handleTopics(req, resp);
        } else if ("generate".equals(action)) {
            handleGenerate(req, resp);
        } else if ("generate-exam".equals(action)) {
            handleGenerateExam(req, resp);
        } else if ("download-word".equals(action)) {
            handleDownloadWord(req, resp);
        } else if ("start-exam".equals(action)) {
            handleStartExam(req, resp);
        } else if ("delete-paper".equals(action)) {
            handleDeletePaper(req, resp);
        } else if ("pin-paper".equals(action)) {
            handlePinPaper(req, resp);
        } else if ("rename-paper".equals(action)) {
            handleRenamePaper(req, resp);
        } else if ("extract".equals(action)) {
            handleExtract(req, resp);
        } else {
            resp.sendRedirect("material");
        }
    }

    /**
     * 处理文件上传 + 文本提取（AJAX 接口，返回 JSON）
     */
    private void handleAnalyze(HttpServletRequest req, HttpServletResponse resp)
            throws IOException, ServletException {
        resp.setContentType("application/json;charset=UTF-8");

        Part filePart;
        try {
            filePart = req.getPart("file");
        } catch (ServletException e) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"请选择要上传的文件\"}");
            return;
        }

        if (filePart == null || filePart.getSize() == 0) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"请选择要上传的文件\"}");
            return;
        }

        String fileName = getSubmittedFileName(filePart);
        String ext = getFileExtension(fileName).toLowerCase();

        // 校验文件格式
        if (!isSupportedFormat(ext)) {
            resp.getWriter().write(
                "{\"ok\":false,\"error\":\"不支持的格式。支持: .pptx, .ppt, .docx, .doc, .xlsx, .xls, .txt, .pdf\"}");
            return;
        }

        // 保存文件字节（流只能读一次）
        byte[] fileBytes;
        try {
            fileBytes = readPartBytes(filePart);
        } catch (IOException e) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"读取文件失败\"}");
            return;
        } finally {
            try { filePart.delete(); } catch (Exception ignored) {}
        }

        // 提取文本
        String text;
        try {
            text = extractText(fileBytes, ext);
        } catch (Exception e) {
            e.printStackTrace();
            String escaped = escapeJson(e.getMessage());
            resp.getWriter().write("{\"ok\":false,\"error\":\"文件解析失败: " + escaped + "\"}");
            return;
        }

        // PDF 中文含量不足 → 扫描图片，强制 OCR
        if ("pdf".equals(ext)) {
            int chineseChars = 0;
            for (char c : text.toCharArray()) {
                if (c >= '一' && c <= '鿿') chineseChars++;
            }
            if (chineseChars < 20) {
                System.out.println("[OCR] PDF中文仅" + chineseChars + "字，启动OCR...");
                try {
                    String ocrText = ocrFromPdf(fileBytes);
                    if (ocrText != null && ocrText.trim().length() > text.trim().length()) {
                        text = ocrText;
                        System.out.println("[OCR] 识别成功，" + text.length() + "字符");
                    }
                } catch (Exception e) {
                    System.err.println("[OCR] 失败: " + e.getMessage());
                }
            }
        }

        if (text == null || text.trim().isEmpty()) {
            resp.getWriter().write(
                "{\"ok\":false,\"error\":\"未能从文件中提取到文字内容。"
                + ("pdf".equals(ext) ? "该PDF可能是扫描图片且OCR识别失败，请确认已安装Tesseract及中文语言包。\"}" : "请确认文件包含文字而非纯图片。\"}"));
            return;
        }

        System.out.println("[handleAnalyze] 提取文本 " + text.length() + " 字符，前300字: " +
            text.substring(0, Math.min(300, text.length())).replace("\n", "\\n"));

        boolean truncated = text.length() > MAX_TEXT_CHARS;
        if (truncated) {
            text = text.substring(0, MAX_TEXT_CHARS);
        }

        int charCount = text.length();
        String escapedText = escapeJson(text);
        resp.getWriter().write(
            "{\"ok\":true,\"fileName\":\"" + escapeJson(fileName) + "\"," +
            "\"charCount\":" + charCount + "," +
            "\"truncated\":" + truncated + "," +
            "\"fileType\":\"" + ext + "\"," +
            "\"text\":\"" + escapedText + "\"}");
    }

    /**
     * AI 分析教案文本，提取知识点列表（AJAX 接口，返回 JSON）
     */
    private void handleTopics(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        resp.setContentType("application/json;charset=UTF-8");

        String text = req.getParameter("text");
        if (text == null || text.trim().isEmpty()) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"文本内容为空\"}");
            return;
        }

        try {
            AIService ai = new AIService();
            String[] topics = ai.suggestMaterialTopics(text.trim());
            org.json.JSONArray arr = new org.json.JSONArray();
            for (String t : topics) arr.put(t);
            resp.getWriter().write("{\"ok\":true,\"topics\":" + arr.toString() + "}");
        } catch (Exception e) {
            e.printStackTrace();
            resp.getWriter().write("{\"ok\":false,\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    /**
     * 处理 AI 出题请求
     */
    private void handleGenerate(HttpServletRequest req, HttpServletResponse resp)
            throws IOException, ServletException {
        String materialText = req.getParameter("text");
        String topic = req.getParameter("topic");
        // 优先使用用户选择的知识点列表
        String topicsParam = req.getParameter("topics");
        String effectiveTopic = (topicsParam != null && !topicsParam.trim().isEmpty())
            ? topicsParam : (topic != null ? topic : "");
        int difficulty = parseInt(req.getParameter("difficulty"), 2);
        int singleNum = parseInt(req.getParameter("singleNum"), 0);
        int judgeNum  = parseInt(req.getParameter("judgeNum"), 0);
        int fillNum   = parseInt(req.getParameter("fillNum"), 0);
        int multiNum  = parseInt(req.getParameter("multiNum"), 0);
        int shortNum  = parseInt(req.getParameter("shortNum"), 0);
        boolean saveToDB = "on".equals(req.getParameter("saveToDB"));

        if (materialText == null || materialText.trim().isEmpty()) {
            req.setAttribute("error", "文件文本为空，请先上传文件");
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            return;
        }
        if (singleNum + judgeNum + fillNum + multiNum + shortNum <= 0) {
            req.setAttribute("error", "请至少选择一道题目");
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            return;
        }

        // 初始化 AI 服务
        AIService aiService;
        try {
            aiService = new AIService();
        } catch (IOException e) {
            req.setAttribute("error", "AI 服务初始化失败: " + e.getMessage());
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            return;
        }

        // 并行调用 AI 出题（每题型独立小请求）
        List<Question> examPaper = new ArrayList<>();
        ExecutorService executor = Executors.newFixedThreadPool(5);
        try {
            CompletableFuture<List<Question>> singleFuture = singleNum > 0
                ? CompletableFuture.supplyAsync(() -> {
                    try { return aiService.generateFromMaterial(materialText, effectiveTopic, difficulty, 1, singleNum); }
                    catch (IOException e) { throw new RuntimeException(e); }
                  }, executor)
                : CompletableFuture.completedFuture(Collections.emptyList());
            CompletableFuture<List<Question>> judgeFuture = judgeNum > 0
                ? CompletableFuture.supplyAsync(() -> {
                    try { return aiService.generateFromMaterial(materialText, effectiveTopic, difficulty, 2, judgeNum); }
                    catch (IOException e) { throw new RuntimeException(e); }
                  }, executor)
                : CompletableFuture.completedFuture(Collections.emptyList());
            CompletableFuture<List<Question>> fillFuture = fillNum > 0
                ? CompletableFuture.supplyAsync(() -> {
                    try { return aiService.generateFromMaterial(materialText, effectiveTopic, difficulty, 3, fillNum); }
                    catch (IOException e) { throw new RuntimeException(e); }
                  }, executor)
                : CompletableFuture.completedFuture(Collections.emptyList());
            CompletableFuture<List<Question>> multiFuture = multiNum > 0
                ? CompletableFuture.supplyAsync(() -> {
                    try { return aiService.generateFromMaterial(materialText, effectiveTopic, difficulty, 4, multiNum); }
                    catch (IOException e) { throw new RuntimeException(e); }
                  }, executor)
                : CompletableFuture.completedFuture(Collections.emptyList());
            CompletableFuture<List<Question>> shortFuture = shortNum > 0
                ? CompletableFuture.supplyAsync(() -> {
                    try { return aiService.generateShortAnswerFromMaterial(materialText, effectiveTopic, difficulty, shortNum); }
                    catch (IOException e) { throw new RuntimeException(e); }
                  }, executor)
                : CompletableFuture.completedFuture(Collections.emptyList());

            // 每个请求最多等 90 秒
            List<Question> singleList = singleFuture.get(90, TimeUnit.SECONDS);
            List<Question> judgeList  = judgeFuture.get(90, TimeUnit.SECONDS);
            List<Question> fillList   = fillFuture.get(90, TimeUnit.SECONDS);
            List<Question> multiList  = multiFuture.get(90, TimeUnit.SECONDS);
            List<Question> shortList  = shortFuture.get(90, TimeUnit.SECONDS);

            // 按请求数量裁剪，确保题型数量精确匹配（AI 可能返回多余题目）
            if (singleList.size() > singleNum) singleList = singleList.subList(0, singleNum);
            if (judgeList.size() > judgeNum)   judgeList  = judgeList.subList(0, judgeNum);
            if (fillList.size() > fillNum)     fillList   = fillList.subList(0, fillNum);
            if (multiList.size() > multiNum)   multiList  = multiList.subList(0, multiNum);
            if (shortList.size() > shortNum)   shortList  = shortList.subList(0, shortNum);

            examPaper.addAll(singleList);
            int idx = examPaper.size();
            for (Question q : judgeList) q.setId(q.getId() + idx);
            examPaper.addAll(judgeList);
            idx = examPaper.size();
            for (Question q : fillList) q.setId(q.getId() + idx);
            examPaper.addAll(fillList);
            idx = examPaper.size();
            for (Question q : multiList) q.setId(q.getId() + idx);
            examPaper.addAll(multiList);
            idx = examPaper.size();
            for (Question q : shortList) {
                q.setId(q.getId() + idx);
                q.setExamType(1);
            }
            examPaper.addAll(shortList);
        } catch (java.util.concurrent.TimeoutException e) {
            req.setAttribute("error", "AI 出题超时，请减少题目数量或稍后重试");
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            executor.shutdownNow();
            return;
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            String msg = cause instanceof RuntimeException && cause.getCause() != null
                ? cause.getCause().getMessage() : cause.getMessage();
            req.setAttribute("error", "AI 出题失败: " + (msg != null ? msg : "未知错误"));
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            executor.shutdownNow();
            return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            req.setAttribute("error", "AI 出题被中断，请重试");
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            executor.shutdownNow();
            return;
        } finally {
            if (!executor.isShutdown()) {
                executor.shutdown();
                try { executor.awaitTermination(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
            }
        }

        if (examPaper.isEmpty()) {
            req.setAttribute("error", "AI 未能生成题目，请重试或调整参数");
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            return;
        }

        // 存入题库
        int saved = 0;
        int failed = 0;
        for (Question q : examPaper) {
            int realId = questionDAO.add(q);
            if (realId > 0) {
                q.setId(realId);
                saved++;
            } else {
                q.setId(-1);
                failed++;
                System.err.println("[MaterialServlet] WARNING: failed to persist question to DB"
                    + ", title=" + (q.getTitle() != null ? q.getTitle().substring(0, Math.min(40, q.getTitle().length())) : "null"));
            }
        }
        if (failed > 0) {
            System.err.println("[MaterialServlet] " + failed + " / " + examPaper.size() + " questions failed to save");
        }
        if (saveToDB) {
            req.setAttribute("info", "已保存 " + saved + " 道题目到题库");
        }

        // 存入 Session，跳转答题页
        HttpSession session = req.getSession();
        session.setAttribute("examPaper", examPaper);

        // 同步构建 JSONArray 存入 session，供 Word 下载使用
        org.json.JSONArray jarr = new org.json.JSONArray();
        for (Question eq : examPaper) {
            org.json.JSONObject jo = new org.json.JSONObject();
            jo.put("type", eq.getType());
            jo.put("title", eq.getTitle() != null ? eq.getTitle() : "");
            jo.put("optionA", eq.getOptionA() != null ? eq.getOptionA() : "");
            jo.put("optionB", eq.getOptionB() != null ? eq.getOptionB() : "");
            jo.put("optionC", eq.getOptionC() != null ? eq.getOptionC() : "");
            jo.put("optionD", eq.getOptionD() != null ? eq.getOptionD() : "");
            jo.put("answer", eq.getAnswer() != null ? eq.getAnswer() : "");
            jo.put("referenceAnswer", eq.getReferenceAnswer() != null ? eq.getReferenceAnswer() : "");
            jo.put("explanation", eq.getExplanation() != null ? eq.getExplanation() : "");
            jo.put("score", eq.getScore());
            jarr.put(jo);
        }
        session.setAttribute("lastGeneratedQuestions", jarr);

        User currentUser = (User) session.getAttribute("user");
        session.setAttribute("studentName", currentUser != null ? currentUser.getUsername() : "匿名");

        String examKey = UUID.randomUUID().toString().replace("-", "");
        session.setAttribute("examKey", examKey);

        int totalScore = examPaper.stream().mapToInt(Question::getScore).sum();
        session.setAttribute("totalScore", totalScore);

        // 存入 ExamCache（批改时按 examKey 读取，不依赖 session）
        ExamCache.put(examKey, examPaper, totalScore, null);

        session.setAttribute("examSource", "material");

        session.setAttribute("examReady", true);

        resp.sendRedirect("exam");
    }

    // ==================== 生成试卷 + Word 下载 ====================

    /** 单字符转上标 Unicode */
    private String toSupChar(char c) {
        switch (c) {
            case '0': return "⁰"; case '1': return "¹"; case '2': return "²";
            case '3': return "³"; case '4': return "⁴"; case '5': return "⁵";
            case '6': return "⁶"; case '7': return "⁷"; case '8': return "⁸";
            case '9': return "⁹";
            case '+': return "⁺"; case '-': return "⁻"; case '=': return "⁼";
            case '(': return "⁽"; case ')': return "⁾";
            case 'a': return "ᵃ"; case 'b': return "ᵇ"; case 'c': return "ᶜ";
            case 'd': return "ᵈ"; case 'e': return "ᵉ"; case 'f': return "ᶠ";
            case 'g': return "ᵍ"; case 'h': return "ʰ"; case 'i': return "ⁱ";
            case 'j': return "ʲ"; case 'k': return "ᵏ"; case 'l': return "ˡ";
            case 'm': return "ᵐ"; case 'n': return "ⁿ"; case 'o': return "ᵒ";
            case 'p': return "ᵖ"; case 'r': return "ʳ"; case 's': return "ˢ";
            case 't': return "ᵗ"; case 'u': return "ᵘ"; case 'v': return "ᵛ";
            case 'w': return "ʷ"; case 'x': return "ˣ"; case 'y': return "ʸ";
            case 'z': return "ᶻ";
            case 'A': return "ᴬ"; case 'B': return "ᴮ"; case 'D': return "ᴰ";
            case 'E': return "ᴱ"; case 'G': return "ᴳ"; case 'H': return "ᴴ";
            case 'I': return "ᴵ"; case 'J': return "ᴶ"; case 'K': return "ᴷ";
            case 'L': return "ᴸ"; case 'M': return "ᴹ"; case 'N': return "ᴺ";
            case 'O': return "ᴼ"; case 'P': return "ᴾ"; case 'R': return "ᴿ";
            case 'T': return "ᵀ"; case 'U': return "ᵁ"; case 'V': return "ⱽ";
            case 'W': return "ᵂ";
            default: return String.valueOf(c);
        }
    }

    /** 单字符转下标 Unicode */
    private String toSubChar(char c) {
        switch (c) {
            case '0': return "₀"; case '1': return "₁"; case '2': return "₂";
            case '3': return "₃"; case '4': return "₄"; case '5': return "₅";
            case '6': return "₆"; case '7': return "₇"; case '8': return "₈";
            case '9': return "₉";
            case '+': return "₊"; case '-': return "₋"; case '=': return "₌";
            case '(': return "₍"; case ')': return "₎";
            case 'a': return "ₐ"; case 'e': return "ₑ"; case 'h': return "ₕ";
            case 'i': return "ᵢ"; case 'j': return "ⱼ"; case 'k': return "ₖ";
            case 'l': return "ₗ"; case 'm': return "ₘ"; case 'n': return "ₙ";
            case 'o': return "ₒ"; case 'p': return "ₚ"; case 'r': return "ᵣ";
            case 's': return "ₛ"; case 't': return "ₜ"; case 'u': return "ᵤ";
            case 'v': return "ᵥ"; case 'x': return "ₓ";
            default: return String.valueOf(c);
        }
    }

    /** 将字符串中每个字符转为上标（能转则转，不能转保留原样） */
    private String toSuperscript(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) sb.append(toSupChar(c));
        return sb.toString();
    }

    /** 将字符串中每个字符转为下标 */
    private String toSubscript(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) sb.append(toSubChar(c));
        return sb.toString();
    }

    /**
     * 去除 LaTeX 公式标记并转换常见命令为 Unicode 符号，
     * 让 Word 文档中的公式可读
     */
    private String stripLatexForWord(String text) {
        if (text == null || text.isEmpty()) return text;
        // 先去掉 $$ $$ 块级标记
        text = text.replaceAll("\\$\\$", "");
        // 去掉 $ $ 行内标记（保留内容）
        StringBuilder sb = new StringBuilder();
        boolean inMath = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '$') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '$') { i++; continue; }
                inMath = !inMath;
                continue;
            }
            sb.append(c);
        }
        text = sb.toString();

        // ===== 第一步：清除纯粹排版/定位命令（必须在符号替换之前，避免 \left 被 \le 误伤）=====
        text = text.replace("\\left", "");
        text = text.replace("\\right", "");
        text = text.replace("\\bigl", "");
        text = text.replace("\\bigr", "");
        text = text.replace("\\Bigl", "");
        text = text.replace("\\Bigr", "");
        text = text.replace("\\big", "");
        text = text.replace("\\Big", "");
        text = text.replace("\\bigg", "");
        text = text.replace("\\Bigg", "");
        text = text.replace("\\,", " ");
        text = text.replace("\\;", "  ");
        text = text.replace("\\:", " ");
        text = text.replace("\\!", "");
        text = text.replace("\\quad", "  ");
        text = text.replace("\\qquad", "    ");
        text = text.replace("\\limits", "");
        text = text.replace("\\nolimits", "");
        text = text.replace("\\displaystyle", "");
        text = text.replace("\\textstyle", "");
        text = text.replace("\\scriptstyle", "");
        text = text.replace("\\scriptscriptstyle", "");
        // 去掉残留的 \boldsymbol \bm \bold（无花括号时）
        text = text.replace("\\boldsymbol", "");
        text = text.replace("\\bm", "");
        text = text.replace("\\bold", "");

        // 替换常见 LaTeX 命令为 Unicode 符号
        text = text.replace("\\to", "→");
        text = text.replace("\\rightarrow", "→");
        text = text.replace("\\leftarrow", "←");
        text = text.replace("\\Rightarrow", "⇒");
        text = text.replace("\\Leftrightarrow", "⇔");
        text = text.replace("\\infty", "∞");
        text = text.replace("\\simeq", "≃");
        text = text.replaceAll("\\\\sim(?![a-zA-Z])", "∼");
        text = text.replace("\\approx", "≈");
        text = text.replace("\\neq", "≠");
        text = text.replace("\\leq", "≤");
        text = text.replace("\\geq", "≥");
        text = text.replace("\\cdot", "·");
        text = text.replace("\\times", "×");
        text = text.replace("\\div", "÷");
        text = text.replace("\\pm", "±");
        text = text.replace("\\mp", "∓");
        text = text.replace("\\sqrt", "√");
        text = text.replace("\\int", "∫");
        text = text.replace("\\sum", "∑");
        text = text.replace("\\prod", "∏");
        text = text.replace("\\partial", "∂");
        text = text.replace("\\nabla", "∇");
        text = text.replace("\\forall", "∀");
        text = text.replace("\\exists", "∃");
        text = text.replaceAll("\\\\in(?![a-zA-Z])", "∈");
        text = text.replace("\\notin", "∉");
        text = text.replace("\\subset", "⊂");
        text = text.replace("\\supset", "⊃");
        text = text.replace("\\cup", "∪");
        text = text.replace("\\cap", "∩");
        text = text.replace("\\emptyset", "∅");
        // 希腊字母
        text = text.replace("\\alpha", "α");
        text = text.replace("\\beta", "β");
        text = text.replace("\\gamma", "γ");
        text = text.replace("\\delta", "δ");
        text = text.replace("\\varepsilon", "ε");
        text = text.replace("\\epsilon", "ε");
        text = text.replace("\\zeta", "ζ");
        text = text.replace("\\eta", "η");
        text = text.replace("\\theta", "θ");
        text = text.replace("\\vartheta", "ϑ");
        text = text.replace("\\iota", "ι");
        text = text.replace("\\kappa", "κ");
        text = text.replace("\\lambda", "λ");
        text = text.replace("\\mu", "μ");
        text = text.replace("\\nu", "ν");
        text = text.replace("\\xi", "ξ");
        text = text.replace("\\pi", "π");
        text = text.replace("\\varpi", "ϖ");
        text = text.replace("\\rho", "ρ");
        text = text.replace("\\varrho", "ϱ");
        text = text.replace("\\sigma", "σ");
        text = text.replace("\\tau", "τ");
        text = text.replace("\\upsilon", "υ");
        text = text.replace("\\phi", "φ");
        text = text.replace("\\varphi", "ϕ");
        text = text.replace("\\chi", "χ");
        text = text.replace("\\psi", "ψ");
        text = text.replace("\\omega", "ω");
        text = text.replace("\\Gamma", "Γ");
        text = text.replace("\\Delta", "Δ");
        text = text.replace("\\Theta", "Θ");
        text = text.replace("\\Lambda", "Λ");
        text = text.replace("\\Xi", "Ξ");
        text = text.replace("\\Pi", "Π");
        text = text.replace("\\Sigma", "Σ");
        text = text.replace("\\Upsilon", "ϒ");
        text = text.replace("\\Phi", "Φ");
        text = text.replace("\\Psi", "Ψ");
        text = text.replace("\\Omega", "Ω");
        // LaTeX mathbb (must be before the general \text cleanup)
        text = text.replace("\\mathbb{R}", "ℝ");
        text = text.replace("\\mathbb{N}", "ℕ");
        text = text.replace("\\mathbb{Z}", "ℤ");
        text = text.replace("\\mathbb{Q}", "ℚ");
        text = text.replace("\\mathbb{C}", "ℂ");
        // standard function names (strip backslash)
        text = text.replace("\\sin", "sin");
        text = text.replace("\\cos", "cos");
        text = text.replace("\\tan", "tan");
        text = text.replace("\\cot", "cot");
        text = text.replace("\\sec", "sec");
        text = text.replace("\\csc", "csc");
        text = text.replace("\\arcsin", "arcsin");
        text = text.replace("\\arccos", "arccos");
        text = text.replace("\\arctan", "arctan");
        text = text.replace("\\ln", "ln");
        text = text.replace("\\log", "log");
        text = text.replace("\\lg", "lg");
        text = text.replace("\\exp", "exp");
        text = text.replace("\\det", "det");
        text = text.replace("\\dim", "dim");
        text = text.replace("\\gcd", "gcd");
        text = text.replaceAll("\\\\lim(?![a-zA-Z])", "lim");
        text = text.replace("\\sup", "sup");
        text = text.replace("\\inf", "inf");
        text = text.replace("\\ker", "ker");
        text = text.replace("\\Pr", "Pr");
        // ===== 省略号与推理符号 =====
        text = text.replace("\\ldots", "…");
        text = text.replace("\\cdots", "⋯");
        text = text.replace("\\vdots", "⋮");
        text = text.replace("\\ddots", "⋱");
        text = text.replace("\\therefore", "∴");
        text = text.replace("\\because", "∵");
        text = text.replace("\\implies", "⇒");
        text = text.replace("\\iff", "⇔");
        // ===== 上标/下标（带花括号，要在单字符之前处理）=====
        java.util.regex.Matcher supMatcher = java.util.regex.Pattern.compile("\\^\\{([^}]+)\\}").matcher(text);
        StringBuffer supSb = new StringBuffer();
        while (supMatcher.find()) supMatcher.appendReplacement(supSb, toSuperscript(supMatcher.group(1)));
        supMatcher.appendTail(supSb);
        text = supSb.toString();
        java.util.regex.Matcher subMatcher = java.util.regex.Pattern.compile("_\\{([^}]+)\\}").matcher(text);
        StringBuffer subSb = new StringBuffer();
        while (subMatcher.find()) subMatcher.appendReplacement(subSb, toSubscript(subMatcher.group(1)));
        subMatcher.appendTail(subSb);
        text = subSb.toString();
        // 上标/下标（无花括号的单个字符：_1→₁, ^2→² 等）
        text = text.replace("_0", "₀").replace("_1", "₁").replace("_2", "₂").replace("_3", "₃")
                   .replace("_4", "₄").replace("_5", "₅").replace("_6", "₆").replace("_7", "₇")
                   .replace("_8", "₈").replace("_9", "₉");
        text = text.replace("_a", "ₐ").replace("_e", "ₑ").replace("_h", "ₕ").replace("_i", "ᵢ")
                   .replace("_j", "ⱼ").replace("_k", "ₖ").replace("_l", "ₗ").replace("_m", "ₘ")
                   .replace("_n", "ₙ").replace("_o", "ₒ").replace("_p", "ₚ").replace("_r", "ᵣ")
                   .replace("_s", "ₛ").replace("_t", "ₜ").replace("_u", "ᵤ").replace("_v", "ᵥ")
                   .replace("_x", "ₓ");
        text = text.replace("^0", "⁰").replace("^1", "¹").replace("^2", "²").replace("^3", "³")
                   .replace("^4", "⁴").replace("^5", "⁵").replace("^6", "⁶").replace("^7", "⁷")
                   .replace("^8", "⁸").replace("^9", "⁹");
        text = text.replace("^a", "ᵃ").replace("^b", "ᵇ").replace("^x", "ˣ").replace("^y", "ʸ");
        text = text.replace("^n", "ⁿ").replace("^k", "ᵏ").replace("^m", "ᵐ");
        text = text.replace("^r", "ʳ").replace("^t", "ᵗ").replace("^p", "ᵖ");
        text = text.replace("^T", "ᵀ");
        // LaTeX accent commands -> combining Unicode chars
        text = replaceAccent(text, "\\\\bar\\{([^}]+)\\}",    0x0304);
        text = replaceAccent(text, "\\\\hat\\{([^}]+)\\}",    0x0302);
        text = replaceAccent(text, "\\\\tilde\\{([^}]+)\\}",  0x0303);
        text = replaceAccent(text, "\\\\vec\\{([^}]+)\\}",    0x20D7);
        text = replaceAccent(text, "\\\\dot\\{([^}]+)\\}",    0x0307);
        text = replaceAccent(text, "\\\\ddot\\{([^}]+)\\}",   0x0308);
        text = replaceAccent(text, "\\\\breve\\{([^}]+)\\}",  0x0306);
        text = replaceAccent(text, "\\\\check\\{([^}]+)\\}",  0x030C);
        text = replaceAccent(text, "\\\\grave\\{([^}]+)\\}",  0x0300);
        text = replaceAccent(text, "\\\\acute\\{([^}]+)\\}",  0x0301);
        // overline and underline (multi-char combining)
        text = replaceWithCombining(text, "\\\\overline\\{([^}]+)\\}", 0x0305);
        text = replaceWithCombining(text, "\\\\underline\\{([^}]+)\\}", 0x0332);
        // ===== 数学组合与特殊符号 =====
        text = text.replaceAll("\\\\binom\\{([^}]*)}\\{([^}]*)}", "C($1,$2)");
        text = text.replace("\\mid", "|");
        text = text.replace("\\nmid", "∤");
        text = text.replace("\\cdot", "·");
        text = text.replace("\\times", "×");
        text = text.replace("\\div", "÷");
        text = text.replace("\\pm", "±");
        text = text.replace("\\mp", "∓");
        text = text.replace("\\ast", "∗");
        text = text.replace("\\star", "⋆");
        text = text.replace("\\circ", "∘");
        text = text.replace("\\bullet", "•");
        text = text.replace("\\oplus", "⊕");
        text = text.replace("\\ominus", "⊖");
        text = text.replace("\\otimes", "⊗");
        text = text.replace("\\oslash", "⊘");
        text = text.replace("\\odot", "⊙");
        text = text.replace("\\cup", "∪");
        text = text.replace("\\cap", "∩");
        text = text.replace("\\setminus", "\\");
        text = text.replace("\\subset", "⊂");
        text = text.replace("\\supset", "⊃");
        text = text.replace("\\subseteq", "⊆");
        text = text.replace("\\supseteq", "⊇");
        text = text.replace("\\subsetneq", "⊊");
        text = text.replace("\\supsetneq", "⊋");
        text = text.replaceAll("\\\\in(?![a-zA-Z])", "∈");
        text = text.replace("\\notin", "∉");
        text = text.replace("\\ni", "∋");
        text = text.replace("\\emptyset", "∅");
        text = text.replace("\\varnothing", "∅");
        text = text.replace("\\aleph", "ℵ");
        // 关系符
        text = text.replace("\\equiv", "≡");
        text = text.replace("\\propto", "∝");
        text = text.replace("\\parallel", "∥");
        text = text.replace("\\nparallel", "∦");
        text = text.replace("\\perp", "⊥");
        text = text.replace("\\cong", "≅");
        text = text.replace("\\simeq", "≃");
        text = text.replaceAll("\\\\sim(?![a-zA-Z])", "∼");
        text = text.replace("\\approx", "≈");
        text = text.replace("\\neq", "≠");
        text = text.replaceAll("\\\\le(?![a-zA-Z])", "≤");
        text = text.replaceAll("\\\\ge(?![a-zA-Z])", "≥");
        text = text.replace("\\ll", "≪");
        text = text.replace("\\gg", "≫");
        text = text.replace("\\doteq", "≐");
        // 箭头补充
        text = text.replace("\\mapsto", "↦");
        text = text.replace("\\longmapsto", "⟼");
        text = text.replace("\\hookrightarrow", "↪");
        text = text.replace("\\hookleftarrow", "↩");
        text = text.replace("\\leadsto", "⇝");
        text = text.replace("\\gets", "←");
        text = text.replace("\\uparrow", "↑");
        text = text.replace("\\downarrow", "↓");
        text = text.replace("\\updownarrow", "↕");
        // 积分/极限/求和/乘积 (already done via replace list above,
        // but ensure large symbols are kept)
        // 绝对值/范数
        text = text.replace("\\lvert", "|");
        text = text.replace("\\rvert", "|");
        text = text.replace("\\lVert", "‖");
        text = text.replace("\\rVert", "‖");
        text = text.replace("\\vert", "|");
        text = text.replace("\\Vert", "‖");
        text = text.replace("\\|", "‖");
        // ===== 分数（智能递归处理嵌套 {}）=====
        text = smartFrac(text);
        // ===== operatorname / text / mbox → 去包装 =====
        text = text.replaceAll("\\\\operatorname\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\text\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\mbox\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\boldsymbol\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\bm\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\bold\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\textbf\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\textit\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\mathrm\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\mathbf\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\mathit\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\mathsf\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\mathtt\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\mathcal\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\mathfrak\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\mathscr\\{([^}]*)\\}", "$1");
        text = text.replaceAll("\\\\mathbb\\{([^}]*)\\}", "$1");
        // ===== 矩阵/表格环境 =====
        text = text.replace("\\begin{pmatrix}", "(");
        text = text.replace("\\end{pmatrix}", ")");
        text = text.replace("\\begin{bmatrix}", "[");
        text = text.replace("\\end{bmatrix}", "]");
        text = text.replace("\\begin{Bmatrix}", "{");
        text = text.replace("\\end{Bmatrix}", "}");
        text = text.replace("\\begin{vmatrix}", "|");
        text = text.replace("\\end{vmatrix}", "|");
        text = text.replace("\\begin{Vmatrix}", "‖");
        text = text.replace("\\end{Vmatrix}", "‖");
        text = text.replace("\\begin{matrix}", "");
        text = text.replace("\\end{matrix}", "");
        text = text.replace("\\begin{cases}", "{");
        text = text.replace("\\end{cases}", "");
        // 矩阵分隔符
        text = text.replace("\\hline", "---");
        text = text.replace(" & ", " | ");
        text = text.replace("& ", "| ");
        text = text.replace(" &", " |");
        text = text.replace("\\\\", "\n");  // LaTeX 换行 → 实际换行
        // ===== 花括号 =====
        text = text.replace("\\{", "{");
        text = text.replace("\\}", "}");

        // ===== 最后清理：只移除残留的独立反斜杠命令（不伤及\n换行）=====
        // 兜底：万一 smartFrac 没处理到的 \frac
        text = text.replaceAll("\\\\frac\\{([^{}]*)\\}\\{([^{}]*)\\}", "$1/$2");
        text = text.replaceAll("\\\\dfrac\\{([^{}]*)\\}\\{([^{}]*)\\}", "$1/$2");
        text = text.replaceAll("\\\\tfrac\\{([^{}]*)\\}\\{([^{}]*)\\}", "$1/$2");
        // 匹配 \word 形式（反斜杠+字母），替换为 word（去掉反斜杠）
        // 未识别的命令如 \var 至少保留文字部分
        text = text.replaceAll("\\\\([a-zA-Z]+)", "$1");
        return text;
    }

    /**
     * 重音命令替换：\cmd{x} → x + combining char (by code point)
     */
    private String replaceAccent(String text, String regex, int combiningCodePoint) {
        String combining = new String(Character.toChars(combiningCodePoint));
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(regex).matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String inner = m.group(1);
            m.appendReplacement(sb,
                java.util.regex.Matcher.quoteReplacement(inner + combining));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /**
     * 将匹配到的每个字符后附加一个 combining 字符（用于 overline/underline）
     */
    private String replaceWithCombining(String text, String regex, int combiningCodePoint) {
        String combining = new String(Character.toChars(combiningCodePoint));
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(regex).matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String inner = m.group(1);
            StringBuilder replacement = new StringBuilder();
            for (int i = 0; i < inner.length(); i++) {
                replacement.append(inner.charAt(i)).append(combining);
            }
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(replacement.toString()));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /**
     * 智能处理 \frac{num}{den}，循环替换支持嵌套（从内向外）
     * 例如 \frac{\frac{a}{b}}{c} → a/b/c
     */
    private String smartFrac(String text) {
        String prev;
        do {
            prev = text;
            text = text.replaceAll("\\\\frac\\{([^{}]*)\\}\\{([^{}]*)\\}", "$1/$2");
        } while (!text.equals(prev));
        return text;
    }

    /** 分析文件内容，生成同结构试卷（AJAX 返回 JSON） */
    private void handleGenerateExam(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String text = req.getParameter("text");
        String topic = req.getParameter("topic");
        if (text == null || text.trim().isEmpty()) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"文本为空，请先上传文件\"}");
            return;
        }
        if (text.trim().length() < 50) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"提取的文本内容过短（"
                + text.trim().length() + "字符），请确认PDF非扫描图片\"}");
            return;
        }
        try {
            AIService ai = new AIService();
            org.json.JSONObject result = ai.generateExamPaper(text.trim(), topic);
            org.json.JSONArray questions = result.getJSONArray("questions");
            if (questions.length() == 0) {
                resp.getWriter().write("{\"ok\":false,\"error\":\"AI未生成题目，请重试\"}");
                return;
            }
            // 保存试卷记录
            HttpSession session = req.getSession(false);
            User currentUser = (User) (session != null ? session.getAttribute("user") : null);
            if (currentUser != null) {
                try {
                    com.exam.dao.GeneratedPaperDAO dao = new com.exam.dao.GeneratedPaperDAO();
                    com.exam.model.GeneratedPaper paper = new com.exam.model.GeneratedPaper();
                    paper.setUserId(currentUser.getId());
                    paper.setTitle("AI 生成试卷 (" + questions.length() + "题)");
                    paper.setQuestionsJson(questions.toString());
                    paper.setStructureJson(result.getJSONArray("structure").toString());
                    paper.setQuestionCount(questions.length());
                    paper.setSource("ai_generated");
                    int savedId = dao.save(paper);
                    System.out.println("[handleGenerateExam] 试卷已保存, id=" + savedId);
                } catch (Exception e) {
                    System.err.println("[handleGenerateExam] 保存试卷失败: " + e.getMessage());
                    e.printStackTrace();
                }
            }
            // 存入 session，供下载 Word 时直接获取
            // 存原始 JSONArray 而非字符串，避免 toString/parse 来回的转义问题
            if (session != null) {
                session.setAttribute("lastGeneratedQuestions", questions);
            }
            resp.getWriter().write("{\"ok\":true,\"structure\":"
                + result.getJSONArray("structure").toString() + ",\"questions\":"
                + questions.toString() + "}");
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || msg.isEmpty()) {
                msg = e.getClass().getSimpleName();
                Throwable cause = e.getCause();
                if (cause != null && cause.getMessage() != null) msg += ": " + cause.getMessage();
            }
            System.err.println("[handleGenerateExam] 失败: " + msg);
            e.printStackTrace();
            resp.getWriter().write("{\"ok\":false,\"error\":\"" + escapeJson(msg) + "\"}");
        }
    }

    /** 提取内容：从上传文件中识别试卷题目并保存（AJAX 返回 JSON） */
    private void handleExtract(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String text = req.getParameter("text");
        if (text == null || text.trim().isEmpty()) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"文本为空，请先上传文件\"}");
            return;
        }
        if (text.trim().length() < 50) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"提取的文本内容过短（"
                + text.trim().length() + "字符），请确认文件包含试卷题目和选项\"}");
            return;
        }
        try {
            AIService ai = new AIService();
            org.json.JSONArray questions = ai.extractExamPaper(text.trim());
            if (questions.length() < 2) {
                resp.getWriter().write("{\"ok\":false,\"error\":\"文件内容不是有效试卷：题目数量不足\"}");
                return;
            }
            // 分析题型结构
            java.util.Map<Integer, String> typeNames = new java.util.LinkedHashMap<>();
            typeNames.put(1, "单选题"); typeNames.put(2, "判断题");
            typeNames.put(3, "填空题"); typeNames.put(4, "多选题"); typeNames.put(5, "解答题");
            java.util.Map<Integer, Integer> typeCounts = new java.util.LinkedHashMap<>();
            for (int i = 0; i < questions.length(); i++) {
                org.json.JSONObject q = questions.getJSONObject(i);
                int t = q.optInt("type", 1);
                typeCounts.put(t, typeCounts.getOrDefault(t, 0) + 1);
            }
            org.json.JSONArray structure = new org.json.JSONArray();
            for (java.util.Map.Entry<Integer, Integer> entry : typeCounts.entrySet()) {
                org.json.JSONObject st = new org.json.JSONObject();
                st.put("type", entry.getKey());
                st.put("name", typeNames.getOrDefault(entry.getKey(), "题目"));
                st.put("count", entry.getValue());
                structure.put(st);
            }
            // 保存试卷记录
            HttpSession session = req.getSession(false);
            User currentUser = (User) (session != null ? session.getAttribute("user") : null);
            String saveMsg = "";
            if (currentUser != null) {
                try {
                    com.exam.dao.GeneratedPaperDAO dao = new com.exam.dao.GeneratedPaperDAO();
                    com.exam.model.GeneratedPaper paper = new com.exam.model.GeneratedPaper();
                    paper.setUserId(currentUser.getId());
                    paper.setTitle("提取试卷 (" + questions.length() + "题)");
                    paper.setQuestionsJson(questions.toString());
                    paper.setStructureJson(structure.toString());
                    paper.setQuestionCount(questions.length());
                    paper.setSource("extracted");
                    int savedId = dao.save(paper);
                    if (savedId > 0) {
                        System.out.println("[handleExtract] 提取试卷已保存, id=" + savedId);
                        saveMsg = "，已保存到我的试卷";
                    } else {
                        System.err.println("[handleExtract] 保存试卷返回0，可能失败");
                        saveMsg = "，保存到我的试卷失败";
                    }
                } catch (Exception e) {
                    System.err.println("[handleExtract] 保存试卷异常: " + e.getMessage());
                    e.printStackTrace();
                    saveMsg = "，保存失败：" + e.getMessage();
                }
            }
            // 存入 session 供下载/预览
            if (session != null) {
                session.setAttribute("lastGeneratedQuestions", questions);
            }
            resp.getWriter().write("{\"ok\":true,\"saveMsg\":\"" + escapeJson(saveMsg) + "\",\"structure\":"
                + structure.toString() + ",\"questions\":"
                + questions.toString() + "}");
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || msg.isEmpty()) {
                msg = e.getClass().getSimpleName();
                Throwable cause = e.getCause();
                if (cause != null && cause.getMessage() != null) msg += ": " + cause.getMessage();
            }
            System.err.println("[handleExtract] 失败: " + msg);
            e.printStackTrace();
            resp.getWriter().write("{\"ok\":false,\"error\":\"" + escapeJson(msg) + "\"}");
        }
    }

    /** 根据题目 JSON 生成 Word 文档并下载 */
    private void handleDownloadWord(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        req.setCharacterEncoding("UTF-8");
        HttpSession session = req.getSession(false);
        org.json.JSONArray questions = null;

        // 优先从表单参数获取（精确指定下载内容，避免 session 中的旧数据干扰）
        String param = req.getParameter("questions");
        if (param != null && !param.trim().isEmpty()) {
            System.out.println("[handleDownloadWord] from form param, length=" + param.length());
            try {
                questions = new org.json.JSONArray(param);
            } catch (Exception e) {
                System.err.println("[handleDownloadWord] form param parse fail: " + e.getMessage());
            }
        }
        // 回退：从 session 获取
        if (questions == null && session != null) {
            Object cached = session.getAttribute("lastGeneratedQuestions");
            if (cached instanceof org.json.JSONArray) {
                questions = (org.json.JSONArray) cached;
                System.out.println("[handleDownloadWord] from session JSONArray, length=" + questions.length());
            } else if (cached instanceof String && !((String) cached).trim().isEmpty()) {
                String s = (String) cached;
                System.out.println("[handleDownloadWord] from session String, length=" + s.length());
                try { questions = new org.json.JSONArray(s); } catch (Exception e) {
                    System.err.println("[handleDownloadWord] session String parse fail: " + e.getMessage());
                }
            }
        }
        if (questions == null) {
            resp.setContentType("text/plain;charset=UTF-8");
            resp.getWriter().write("题目数据为空，请返回重新生成试卷");
            return;
        }

        // 生成 DOCX
        org.apache.poi.xwpf.usermodel.XWPFDocument doc =
            new org.apache.poi.xwpf.usermodel.XWPFDocument();
        int idx = 0;
        String currentType = "";
        for (int i = 0; i < questions.length(); i++) {
            org.json.JSONObject q = questions.getJSONObject(i);
            int type = q.optInt("type", 1);
            String typeLabel;
            switch (type) {
                case 1: typeLabel = "一、单项选择题"; break;
                case 2: typeLabel = "二、判断题"; break;
                case 3: typeLabel = "三、填空题"; break;
                case 4: typeLabel = "四、多项选择题"; break;
                case 5: typeLabel = "五、解答题"; break;
                default: typeLabel = "题目"; break;
            }
            if (!typeLabel.equals(currentType)) {
                currentType = typeLabel;
                org.apache.poi.xwpf.usermodel.XWPFParagraph typePara = doc.createParagraph();
                org.apache.poi.xwpf.usermodel.XWPFRun typeRun = typePara.createRun();
                typeRun.setText(typeLabel);
                typeRun.setBold(true);
                typeRun.setFontSize(14);
                idx = 0;
            }
            idx++;
            org.apache.poi.xwpf.usermodel.XWPFParagraph qp = doc.createParagraph();
            String rawTitle = q.optString("title", "");
            String title = stripLatexForWord(rawTitle);
            // debug: log raw vs stripped
            if (rawTitle.contains("\\")) {
                System.out.println("[Word] raw:    " + rawTitle.substring(0, Math.min(200, rawTitle.length())));
                System.out.println("[Word] stripped: " + title.substring(0, Math.min(200, title.length())));
            }
            org.apache.poi.xwpf.usermodel.XWPFRun titleRun = qp.createRun();
            titleRun.setText(idx + ". " + title);
            titleRun.setFontSize(12);
            if (type == 1 || type == 4) {
                String[] opts = {"A", "B", "C", "D"};
                for (String o : opts) {
                    String optText = stripLatexForWord(q.optString("option" + o, ""));
                    if (!optText.isEmpty()) {
                        org.apache.poi.xwpf.usermodel.XWPFParagraph op = doc.createParagraph();
                        org.apache.poi.xwpf.usermodel.XWPFRun optRun = op.createRun();
                        optRun.setText("    " + o + ". " + optText);
                        optRun.setFontSize(12);
                    }
                }
            } else if (type == 3) {
                // 填空题换行留空
                org.apache.poi.xwpf.usermodel.XWPFParagraph blankHint = doc.createParagraph();
                org.apache.poi.xwpf.usermodel.XWPFRun hintRun = blankHint.createRun();
                hintRun.setText("    （填空题，请在横线上作答）");
                hintRun.setFontSize(11);
                hintRun.setColor("808080");
            } else if (type == 2) {
                org.apache.poi.xwpf.usermodel.XWPFParagraph jp = doc.createParagraph();
                org.apache.poi.xwpf.usermodel.XWPFRun judgeRun = jp.createRun();
                judgeRun.setText("    （    ）对      （    ）错");
                judgeRun.setFontSize(12);
            }
            // 每题后空一行
            doc.createParagraph();
        }

        // 设置响应头，确保浏览器识别为下载文件
        resp.reset();
        resp.setContentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        resp.setHeader("Content-Disposition", "attachment; filename=\"exam_paper.docx\"");
        resp.setCharacterEncoding("UTF-8");

        try {
            doc.write(resp.getOutputStream());
            resp.getOutputStream().flush();
        } finally {
            doc.close();
        }
    }

    /** 将生成的试卷存入 session → 跳转答题页（不新增记录，原记录在生成时已保存） */
    private void handleStartExam(HttpServletRequest req, HttpServletResponse resp)
            throws IOException, ServletException {
        String questionsJson = req.getParameter("questions");
        if (questionsJson == null || questionsJson.trim().isEmpty()) {
            resp.sendRedirect("material");
            return;
        }
        org.json.JSONArray questions = new org.json.JSONArray(questionsJson);

        // 转成 Question 列表存入 session
        // 注意：此处用临时序号 ID（i+1），非真实 DB ID。
        // 若用户后续点击"加入错题本"，WrongQuestionServlet.handleAdd 会检测
        // title/type 不匹配（ID 碰撞），自动将题目存入 DB 再关联错题本。
        java.util.List<Question> examPaper = new ArrayList<>();
        int totalScore = 0;
        for (int i = 0; i < questions.length(); i++) {
            org.json.JSONObject qj = questions.getJSONObject(i);
            Question q = new Question();
            q.setId(i + 1);
            q.setType(qj.optInt("type", 1));
            q.setTitle(qj.optString("title", ""));
            q.setOptionA(qj.optString("optionA", ""));
            q.setOptionB(qj.optString("optionB", ""));
            q.setOptionC(qj.optString("optionC", ""));
            q.setOptionD(qj.optString("optionD", ""));
            q.setAnswer(qj.optString("answer", ""));
            q.setReferenceAnswer(qj.optString("referenceAnswer", ""));
            q.setExplanation(qj.optString("explanation", ""));
            q.setScore(qj.optInt("score", q.getType() == 5 ? 10 : 5));

            // 填空题兜底：标题无 ______ 标记时，根据答案分号数自动补齐
            if (q.getType() == 3 && !q.getTitle().contains("______") && !q.getTitle().contains("___")) {
                String ans = q.getAnswer();
                int blankCount = 1;
                if (ans != null && ans.contains("；")) {
                    blankCount = ans.split("；").length;
                }
                StringBuilder titleBuilder = new StringBuilder(q.getTitle());
                for (int b = 0; b < blankCount; b++) {
                    titleBuilder.append(" ______");
                }
                q.setTitle(titleBuilder.toString());
            }

            totalScore += q.getScore();
            examPaper.add(q);
        }

        HttpSession session = req.getSession();
        session.setAttribute("examPaper", examPaper);
        User currentUser = (User) session.getAttribute("user");
        session.setAttribute("studentName", currentUser != null ? currentUser.getUsername() : "匿名");

        // 生成新 examKey，但不删除旧进度（断点续考靠 forceResume 恢复）
        String examKey = UUID.randomUUID().toString().replace("-", "");
        session.setAttribute("examKey", examKey);
        session.setAttribute("totalScore", totalScore);

        // 存入 ExamCache
        ExamCache.put(examKey, examPaper, totalScore, null);

        // 检查来源："提取内容"时显示隐藏功能，"生成试卷"或其它则正常
        String source = req.getParameter("source");
        if ("extract".equals(source)) {
            session.setAttribute("examSource", "extract");
        } else {
            session.setAttribute("examSource", "genpaper");
        }
        session.setAttribute("examReady", true);

        // 注意：不在这里保存 GeneratedPaper，因为试卷在生成时（handleGenerateExam）已保存，
        // 从试卷列表"再次练习"也不应重复创建记录，否则每次进入都会多出一个默认标题的副本

        resp.sendRedirect("exam");
    }

    /** 删除试卷记录 */
    private void handleDeletePaper(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        int id = Integer.parseInt(req.getParameter("id"));
        HttpSession session = req.getSession(false);
        User currentUser = (User) (session != null ? session.getAttribute("user") : null);
        if (currentUser != null) {
            new com.exam.dao.GeneratedPaperDAO().delete(id);
        }
        resp.sendRedirect("papers");
    }

    /** 重命名试卷 */
    private void handleRenamePaper(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        req.setCharacterEncoding("UTF-8");
        int id = Integer.parseInt(req.getParameter("id"));
        String newTitle = req.getParameter("title");
        HttpSession session = req.getSession(false);
        User currentUser = (User) (session != null ? session.getAttribute("user") : null);
        if (currentUser != null && newTitle != null && !newTitle.trim().isEmpty()) {
            new com.exam.dao.GeneratedPaperDAO().rename(id, newTitle.trim());
        }
        resp.sendRedirect("papers");
    }

    /** 置顶/取消置顶试卷 */
    private void handlePinPaper(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        int id = Integer.parseInt(req.getParameter("id"));
        HttpSession session = req.getSession(false);
        User currentUser = (User) (session != null ? session.getAttribute("user") : null);
        if (currentUser != null) {
            com.exam.dao.GeneratedPaperDAO dao = new com.exam.dao.GeneratedPaperDAO();
            com.exam.model.GeneratedPaper paper = dao.findById(id);
            if (paper != null) {
                if (paper.getPinnedAt() != null) {
                    dao.unpin(id);  // 已置顶 → 取消
                } else {
                    dao.pin(id);    // 未置顶 → 置顶
                }
            }
        }
        resp.sendRedirect("papers");
    }

    // ==================== 仿卷分析 + 生成 ====================

    /**
     * 分析文件中的题型分布（仿卷功能用）
     */
    private void handleAnalyzeTypes(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String text = req.getParameter("text");
        if (text == null || text.trim().isEmpty()) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"文本内容为空\"}");
            return;
        }
        try {
            AIService ai = new AIService();
            JSONObject distribution = ai.analyzeExamPaper(text.trim());
            resp.getWriter().write("{\"ok\":true,\"distribution\":{"
                    + "\"single\":" + distribution.optInt("single", 0) + ","
                    + "\"judge\":" + distribution.optInt("judge", 0) + ","
                    + "\"fill\":" + distribution.optInt("fill", 0) + ","
                    + "\"multi\":" + distribution.optInt("multi", 0) + ","
                    + "\"short\":" + distribution.optInt("short", 0)
                    + "}}");
        } catch (Exception e) {
            e.printStackTrace();
            resp.getWriter().write("{\"ok\":false,\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    /**
     * AI 自动分析文件内容，推荐各题型数量
     */
    private void handleAutoSetup(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String text = req.getParameter("text");
        String fileType = req.getParameter("fileType");
        if (text == null || text.trim().isEmpty()) {
            resp.getWriter().write("{\"ok\":false,\"error\":\"文本内容为空\"}");
            return;
        }
        try {
            AIService ai = new AIService();
            JSONObject result = ai.autoQuestionSetup(text.trim(), fileType != null ? fileType : "");
            resp.getWriter().write("{\"ok\":true,\"setup\":{"
                    + "\"single\":" + result.optInt("single", 0) + ","
                    + "\"judge\":" + result.optInt("judge", 0) + ","
                    + "\"fill\":" + result.optInt("fill", 0) + ","
                    + "\"multi\":" + result.optInt("multi", 0) + ","
                    + "\"short\":" + result.optInt("short", 0)
                    + "}}");
        } catch (Exception e) {
            e.printStackTrace();
            resp.getWriter().write("{\"ok\":false,\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
        }
    }

    /**
     * 仿卷生成：根据分析结果自动按各题型数量生成新试卷
     */
    private void handleSimExam(HttpServletRequest req, HttpServletResponse resp)
            throws IOException, ServletException {
        String materialText = req.getParameter("text");
        String topic = req.getParameter("topic");
        int difficulty = parseInt(req.getParameter("difficulty"), 2);
        int singleNum = parseInt(req.getParameter("singleNum"), 0);
        int judgeNum  = parseInt(req.getParameter("judgeNum"), 0);
        int fillNum   = parseInt(req.getParameter("fillNum"), 0);
        int multiNum  = parseInt(req.getParameter("multiNum"), 0);
        int shortNum  = parseInt(req.getParameter("shortNum"), 0);
        boolean saveToDB = "on".equals(req.getParameter("saveToDB"));

        if (materialText == null || materialText.trim().isEmpty()) {
            req.setAttribute("error", "文件文本为空，请先上传文件");
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            return;
        }
        if (singleNum + judgeNum + fillNum + multiNum + shortNum <= 0) {
            req.setAttribute("error", "请至少选择一道题目");
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            return;
        }

        AIService aiService;
        try {
            aiService = new AIService();
        } catch (IOException e) {
            req.setAttribute("error", "AI 服务初始化失败: " + e.getMessage());
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            return;
        }

        List<Question> examPaper = new ArrayList<>();
        ExecutorService executor = Executors.newFixedThreadPool(5);
        try {
            // 4种传统题型 + 简答题
            CompletableFuture<List<Question>> singleFuture = singleNum > 0
                ? CompletableFuture.supplyAsync(() -> {
                    try { return aiService.generateFromMaterial(materialText, topic, difficulty, 1, singleNum); }
                    catch (IOException e) { throw new RuntimeException(e); }
                  }, executor)
                : CompletableFuture.completedFuture(Collections.emptyList());

            CompletableFuture<List<Question>> judgeFuture = judgeNum > 0
                ? CompletableFuture.supplyAsync(() -> {
                    try { return aiService.generateFromMaterial(materialText, topic, difficulty, 2, judgeNum); }
                    catch (IOException e) { throw new RuntimeException(e); }
                  }, executor)
                : CompletableFuture.completedFuture(Collections.emptyList());

            CompletableFuture<List<Question>> fillFuture = fillNum > 0
                ? CompletableFuture.supplyAsync(() -> {
                    try { return aiService.generateFromMaterial(materialText, topic, difficulty, 3, fillNum); }
                    catch (IOException e) { throw new RuntimeException(e); }
                  }, executor)
                : CompletableFuture.completedFuture(Collections.emptyList());

            CompletableFuture<List<Question>> multiFuture = multiNum > 0
                ? CompletableFuture.supplyAsync(() -> {
                    try { return aiService.generateFromMaterial(materialText, topic, difficulty, 4, multiNum); }
                    catch (IOException e) { throw new RuntimeException(e); }
                  }, executor)
                : CompletableFuture.completedFuture(Collections.emptyList());

            CompletableFuture<List<Question>> shortFuture = shortNum > 0
                ? CompletableFuture.supplyAsync(() -> {
                    try { return aiService.generateShortAnswer(topic, difficulty, shortNum); }
                    catch (IOException e) { throw new RuntimeException(e); }
                  }, executor)
                : CompletableFuture.completedFuture(Collections.emptyList());

            List<Question> singleList = singleFuture.get();
            List<Question> judgeList  = judgeFuture.get();
            List<Question> fillList   = fillFuture.get();
            List<Question> multiList  = multiFuture.get();
            List<Question> shortList  = shortFuture.get();

            // 按请求数量裁剪，确保题型数量精确匹配
            if (singleList.size() > singleNum) singleList = singleList.subList(0, singleNum);
            if (judgeList.size() > judgeNum)   judgeList  = judgeList.subList(0, judgeNum);
            if (fillList.size() > fillNum)     fillList   = fillList.subList(0, fillNum);
            if (multiList.size() > multiNum)   multiList  = multiList.subList(0, multiNum);
            if (shortList.size() > shortNum)   shortList  = shortList.subList(0, shortNum);

            examPaper.addAll(singleList);

            int judgeOffset = examPaper.size();
            for (Question q : judgeList) q.setId(q.getId() + judgeOffset);
            examPaper.addAll(judgeList);

            int fillOffset = examPaper.size();
            for (Question q : fillList) q.setId(q.getId() + fillOffset);
            examPaper.addAll(fillList);

            int multiOffset = examPaper.size();
            for (Question q : multiList) q.setId(q.getId() + multiOffset);
            examPaper.addAll(multiList);

            int shortOffset = examPaper.size();
            for (Question q : shortList) {
                q.setId(q.getId() + shortOffset);
                q.setExamType(2); // 仿卷
            }
            examPaper.addAll(shortList);

            // 存入题库
            int saved = 0;
            int failed = 0;
            for (Question q : examPaper) {
                int realId = questionDAO.add(q);
                if (realId > 0) {
                    q.setId(realId);
                    saved++;
                } else {
                    q.setId(-1);
                    failed++;
                    System.err.println("[MaterialServlet] WARNING: handleSimExam failed to save question, title="
                        + (q.getTitle() != null ? q.getTitle().substring(0, Math.min(40, q.getTitle().length())) : "null"));
                }
            }
            if (failed > 0) {
                System.err.println("[MaterialServlet] " + failed + " / " + examPaper.size() + " questions failed to save");
            }
            if (saveToDB) {
                req.setAttribute("info", "已保存 " + saved + " 道题目到题库");
            }
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException && cause.getCause() instanceof IOException) {
                throw (IOException) cause.getCause();
            }
            if (cause instanceof IOException) throw (IOException) cause;
            throw new IOException("AI 出题失败: " + cause.getMessage(), cause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("AI 出题被中断", e);
        } finally {
            executor.shutdown();
            try { executor.awaitTermination(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        }

        if (examPaper.isEmpty()) {
            req.setAttribute("error", "AI 未能生成题目，请重试或调整参数");
            req.setAttribute("topics", AIService.getTopicSuggestions());
            req.getRequestDispatcher("/materialUpload.jsp").forward(req, resp);
            return;
        }

        HttpSession session = req.getSession();
        session.setAttribute("examPaper", examPaper);

        // 同步构建 JSONArray 存入 session，供 Word 下载使用
        org.json.JSONArray jarr = new org.json.JSONArray();
        for (Question eq : examPaper) {
            org.json.JSONObject jo = new org.json.JSONObject();
            jo.put("type", eq.getType());
            jo.put("title", eq.getTitle() != null ? eq.getTitle() : "");
            jo.put("optionA", eq.getOptionA() != null ? eq.getOptionA() : "");
            jo.put("optionB", eq.getOptionB() != null ? eq.getOptionB() : "");
            jo.put("optionC", eq.getOptionC() != null ? eq.getOptionC() : "");
            jo.put("optionD", eq.getOptionD() != null ? eq.getOptionD() : "");
            jo.put("answer", eq.getAnswer() != null ? eq.getAnswer() : "");
            jo.put("referenceAnswer", eq.getReferenceAnswer() != null ? eq.getReferenceAnswer() : "");
            jo.put("explanation", eq.getExplanation() != null ? eq.getExplanation() : "");
            jo.put("score", eq.getScore());
            jarr.put(jo);
        }
        session.setAttribute("lastGeneratedQuestions", jarr);

        User currentUser = (User) session.getAttribute("user");
        session.setAttribute("studentName", currentUser != null ? currentUser.getUsername() : "匿名");

        String examKey = UUID.randomUUID().toString().replace("-", "");
        session.setAttribute("examKey", examKey);

        int totalScore = examPaper.stream().mapToInt(Question::getScore).sum();
        session.setAttribute("totalScore", totalScore);

        // 存入 ExamCache
        ExamCache.put(examKey, examPaper, totalScore, null);

        session.setAttribute("examSource", "simexam");

        session.setAttribute("examReady", true);
        resp.sendRedirect("exam");
    }

    // ==================== 文本提取 ====================

    /**
     * 根据文件扩展名调用对应的提取方法
     */
    private String extractText(byte[] fileBytes, String ext) throws Exception {
        switch (ext) {
            case "txt":
                return extractFromTxt(fileBytes);
            case "pptx":
                return extractFromPptx(fileBytes);
            case "ppt":
                return extractFromPpt(fileBytes);
            case "docx":
                return extractFromDocx(fileBytes);
            case "doc":
                return extractFromDoc(fileBytes);
            case "pdf":
                return extractFromPdf(fileBytes);
            case "xlsx":
                return extractFromXlsx(fileBytes);
            case "xls":
                return extractFromXls(fileBytes);
            default:
                throw new IllegalArgumentException("不支持的文件格式: " + ext);
        }
    }

    /** TXT 文本提取 */
    private String extractFromTxt(byte[] fileBytes) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new ByteArrayInputStream(fileBytes), "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
        }
        return sb.toString().trim();
    }

    /** PPTX 文本提取（Office 2007+） */
    private String extractFromPptx(byte[] fileBytes) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (XMLSlideShow ppt = new XMLSlideShow(new ByteArrayInputStream(fileBytes))) {
            int slideNum = 1;
            for (XSLFSlide slide : ppt.getSlides()) {
                sb.append("--- 第").append(slideNum).append("页 ---\n");
                for (Shape shape : slide.getShapes()) {
                    if (shape instanceof XSLFTextShape) {
                        String text = ((XSLFTextShape) shape).getText();
                        if (text != null && !text.trim().isEmpty()) {
                            sb.append(text.trim()).append("\n");
                        }
                    }
                }
                sb.append("\n");
                slideNum++;
            }
        }
        return sb.toString().trim();
    }

    /** PPT 文本提取（Office 97-2003） */
    private String extractFromPpt(byte[] fileBytes) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (HSLFSlideShow ppt = new HSLFSlideShow(new ByteArrayInputStream(fileBytes))) {
            int slideNum = 1;
            for (HSLFSlide slide : ppt.getSlides()) {
                sb.append("--- 第").append(slideNum).append("页 ---\n");
                for (Shape shape : slide.getShapes()) {
                    if (shape instanceof HSLFTextShape) {
                        String text = ((HSLFTextShape) shape).getText();
                        if (text != null && !text.trim().isEmpty()) {
                            sb.append(text.trim()).append("\n");
                        }
                    }
                }
                sb.append("\n");
                slideNum++;
            }
        }
        return sb.toString().trim();
    }

    /** DOCX 文本提取（含段落、表格、公式） */
    private String extractFromDocx(byte[] fileBytes) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(fileBytes))) {
            // 按文档顺序遍历 body 元素（段落和表格交替出现）
            for (IBodyElement elem : doc.getBodyElements()) {
                if (elem instanceof XWPFParagraph) {
                    String text = extractParagraphWithMath((XWPFParagraph) elem);
                    if (text != null && !text.trim().isEmpty()) {
                        sb.append(text.trim()).append("\n");
                    }
                } else if (elem instanceof XWPFTable) {
                    String tableText = extractTableText((XWPFTable) elem);
                    if (!tableText.isEmpty()) {
                        sb.append(tableText).append("\n\n");
                    }
                }
            }
        }
        return sb.toString().trim();
    }

    /** 提取 Word 表格内容，格式化为 Markdown 风格文本表格 */
    private String extractTableText(XWPFTable table) {
        StringBuilder sb = new StringBuilder();
        int rowCount = table.getNumberOfRows();
        if (rowCount == 0) return "";

        // 先收集所有单元格文本（二维数组）
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        int maxCols = 0;
        for (XWPFTableRow row : table.getRows()) {
            java.util.List<XWPFTableCell> cells = row.getTableCells();
            String[] values = new String[cells.size()];
            for (int i = 0; i < cells.size(); i++) {
                values[i] = cells.get(i).getText().trim().replace("\n", " ");
            }
            rows.add(values);
            if (cells.size() > maxCols) maxCols = cells.size();
        }
        if (rows.isEmpty()) return "";

        // 计算每列最大宽度
        int[] colWidths = new int[maxCols];
        for (String[] row : rows) {
            for (int c = 0; c < row.length && c < maxCols; c++) {
                // 中文字符算2个宽度
                int w = 0;
                for (char ch : row[c].toCharArray()) {
                    w += (ch >= '一' && ch <= '鿿') || (ch >= '　' && ch <= '〿')
                         || (ch >= '＀' && ch <= '￯') ? 2 : 1;
                }
                if (w > colWidths[c]) colWidths[c] = w;
            }
        }

        // 输出表格
        for (int r = 0; r < rows.size(); r++) {
            String[] row = rows.get(r);
            sb.append("|");
            for (int c = 0; c < maxCols; c++) {
                String val = c < row.length ? row[c] : "";
                sb.append(" ").append(padRight(val, colWidths[c])).append(" |");
            }
            sb.append("\n");
            // 表头后加分隔线
            if (r == 0) {
                sb.append("|");
                for (int c = 0; c < maxCols; c++) {
                    sb.append(" ").append(repeat("-", colWidths[c])).append(" |");
                }
                sb.append("\n");
            }
        }
        return sb.toString();
    }

    /** 计算字符串显示宽度 */
    private int strWidth(String s) {
        int w = 0;
        for (char ch : s.toCharArray()) {
            w += (ch >= '一' && ch <= '鿿') || (ch >= '　' && ch <= '〿')
                 || (ch >= '＀' && ch <= '￯') ? 2 : 1;
        }
        return w;
    }

    /** 右侧填充空格至指定宽度 */
    private String padRight(String s, int targetWidth) {
        int current = strWidth(s);
        if (current >= targetWidth) return s;
        StringBuilder sb = new StringBuilder(s);
        for (int i = 0; i < targetWidth - current; i++) sb.append(' ');
        return sb.toString();
    }

    /** 重复字符 */
    private String repeat(String ch, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) sb.append(ch);
        return sb.toString();
    }

    /**
     * 提取段落文本，同时解析 OMML 数学公式转为 LaTeX 风格标记
     */
    private String extractParagraphWithMath(XWPFParagraph para) {
        StringBuilder sb = new StringBuilder();
        try {
            String xml = para.getCTP().xmlText();
            // 找到所有 m:oMath 或 m:oMathPara 块，提取其中的文本
            // 用正则匹配 <m:oMath>...</m:oMath> 或 <m:oMathPara>...</m:oMathPara>
            java.util.regex.Matcher mathMatcher = java.util.regex.Pattern.compile(
                "<m:oMathPara[ >].*?</m:oMathPara>|<m:oMath[ >].*?</m:oMath>",
                java.util.regex.Pattern.DOTALL).matcher(xml);

            int lastEnd = 0;
            while (mathMatcher.find()) {
                // 添加公式前的普通文本
                String before = xml.substring(lastEnd, mathMatcher.start());
                sb.append(cleanXmlText(before));
                // 提取公式文本，用 $ 包裹
                String mathXml = mathMatcher.group();
                String mathText = extractOMMLText(mathXml);
                if (!mathText.isEmpty()) {
                    sb.append(" $").append(mathText).append("$ ");
                }
                lastEnd = mathMatcher.end();
            }
            // 添加剩余文本
            sb.append(cleanXmlText(xml.substring(lastEnd)));
        } catch (Exception e) {
            return para.getText();
        }
        return sb.toString();
    }

    /** 从 OMML XML 中提取公式纯文本 */
    private String extractOMMLText(String mathXml) {
        StringBuilder sb = new StringBuilder();
        java.util.regex.Matcher tMatcher = java.util.regex.Pattern.compile(
            "<m:t[^>]*>(.*?)</m:t>", java.util.regex.Pattern.DOTALL).matcher(mathXml);
        while (tMatcher.find()) {
            String t = tMatcher.group(1);
            if (t != null && !t.trim().isEmpty()) {
                sb.append(t.trim());
            }
        }
        return sb.toString();
    }

    /** 清理 XML 中的标签，只保留文本 */
    private String cleanXmlText(String xml) {
        // 去掉 XML 标签
        String text = xml.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        return text;
    }

    /** DOC 文本提取（Office 97-2003） */
    private String extractFromDoc(byte[] fileBytes) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (HWPFDocument doc = new HWPFDocument(new ByteArrayInputStream(fileBytes))) {
            Range range = doc.getRange();
            sb.append(range.text().trim());
        }
        return sb.toString().trim();
    }

    /** PDF 文本提取（含清洗） */
    private String extractFromPdf(byte[] fileBytes) throws Exception {
        try (PDDocument doc = PDDocument.load(new ByteArrayInputStream(fileBytes))) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String text = stripper.getText(doc);
            // PDF 常见问题：多空格、断行连字符、页码杂讯
            text = text.replaceAll("[ \\t]{2,}", " ");       // 多个空格→单个
            text = text.replaceAll("(\\w)-\\n(\\w)", "$1$2"); // 断行连字符合并 如 proba-\nbility → probability
            text = text.replaceAll("\\n{4,}", "\n\n");       // 过多空行合并
            text = text.replaceAll("(?m)^\\s*\\d+\\s*$", ""); // 单独数字行（页码）去除
            return text.trim();
        }
    }

    /** XLSX 文本提取（Excel 2007+） */
    private String extractFromXlsx(byte[] fileBytes) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(fileBytes))) {
            extractExcelSheets(wb, sb);
        }
        return sb.toString().trim();
    }

    /** XLS 文本提取（Excel 97-2003） */
    private String extractFromXls(byte[] fileBytes) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (HSSFWorkbook wb = new HSSFWorkbook(new ByteArrayInputStream(fileBytes))) {
            extractExcelSheets(wb, sb);
        }
        return sb.toString().trim();
    }

    /**
     * 遍历 Excel 所有 Sheet 的行和单元格，提取为结构化文本
     * 智能检测标题行（第一行）作为列名，后续行按"列名: 值"格式输出
     */
    private void extractExcelSheets(Workbook wb, StringBuilder sb) {
        int sheetCount = wb.getNumberOfSheets();
        for (int i = 0; i < sheetCount; i++) {
            Sheet sheet = wb.getSheetAt(i);
            String sheetName = sheet.getSheetName();
            sb.append("=== ").append(sheetName).append(" ===\n");

            int rowCount = 0;
            String[] headers = null;

            for (Row row : sheet) {
                rowCount++;
                // 跳过完全空行
                if (isEmptyRow(row)) continue;

                // 第一行作为表头
                if (headers == null && rowCount == 1) {
                    headers = readRowAsArray(row);
                    // 输出表头信息
                    sb.append("[表头] ");
                    for (int j = 0; j < headers.length; j++) {
                        if (j > 0) sb.append(" | ");
                        sb.append(headers[j]);
                    }
                    sb.append("\n");
                    continue;
                }

                // 数据行：按 "列名: 值" 格式输出
                String[] values = readRowAsArray(row);
                if (headers != null && headers.length > 0) {
                    for (int j = 0; j < values.length && j < headers.length; j++) {
                        String v = values[j].trim();
                        if (!v.isEmpty()) {
                            sb.append(headers[j]).append(": ").append(v).append("\n");
                        }
                    }
                } else {
                    // 无表头时直接输出
                    for (int j = 0; j < values.length; j++) {
                        if (j > 0) sb.append(" | ");
                        sb.append(values[j]);
                    }
                    sb.append("\n");
                }
                // 行之间空行分隔，便于 AI 区分题目
                sb.append("\n");
            }
            sb.append("\n");
        }
    }

    /** 读取一行所有单元格内容，返回字符串数组 */
    private String[] readRowAsArray(Row row) {
        int lastCol = row.getLastCellNum();
        if (lastCol < 0) lastCol = 0;
        String[] values = new String[lastCol];
        for (int c = 0; c < lastCol; c++) {
            values[c] = getCellText(row.getCell(c));
        }
        return values;
    }

    /** 判断一行是否完全为空（所有单元格都无内容） */
    private boolean isEmptyRow(Row row) {
        if (row == null) return true;
        int lastCol = row.getLastCellNum();
        for (int c = 0; c < lastCol; c++) {
            Cell cell = row.getCell(c);
            if (cell != null && !getCellText(cell).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** 获取单元格文本值 */
    private String getCellText(Cell cell) {
        if (cell == null) return "";
        try {
            switch (cell.getCellType()) {
                case STRING:
                    return cell.getStringCellValue();
                case NUMERIC:
                    if (DateUtil.isCellDateFormatted(cell)) {
                        return new java.text.SimpleDateFormat("yyyy-MM-dd").format(cell.getDateCellValue());
                    }
                    // 整数不显示小数点
                    double num = cell.getNumericCellValue();
                    if (num == Math.floor(num) && !Double.isInfinite(num)) {
                        return String.valueOf((long) num);
                    }
                    return String.valueOf(num);
                case BOOLEAN:
                    return String.valueOf(cell.getBooleanCellValue());
                case FORMULA:
                    try {
                        return cell.getStringCellValue();
                    } catch (Exception e) {
                        return String.valueOf(cell.getNumericCellValue());
                    }
                case BLANK:
                    return "";
                default:
                    return "";
            }
        } catch (Exception e) {
            return "";
        }
    }

    /** PDF OCR：Tesseract 识别扫描图片 */
    private String ocrFromPdf(byte[] fileBytes) {
        try {
            PDDocument doc = PDDocument.load(new ByteArrayInputStream(fileBytes));
            int pages = doc.getNumberOfPages();

            // 检查 Tesseract 可用性
            net.sourceforge.tess4j.Tesseract tess = new net.sourceforge.tess4j.Tesseract();
            String tessData = getServletContext().getRealPath("/WEB-INF/tessdata");
            System.out.println("[OCR] tessdata路径: " + tessData + " 存在: " +
                (tessData != null && new java.io.File(tessData).exists()));
            if (tessData != null && new java.io.File(tessData).exists()) {
                tess.setDatapath(tessData);
            }
            // 先测 Tesseract 能不能用
            try {
                String test = tess.doOCR(new java.awt.image.BufferedImage(100, 30, java.awt.image.BufferedImage.TYPE_BYTE_GRAY));
                System.out.println("[OCR] Tesseract自检: " + (test != null ? "OK" : "null"));
            } catch (Exception e) {
                System.err.println("[OCR] Tesseract初始化失败: " + e.getMessage());
                doc.close();
                return "";
            }

            tess.setLanguage("chi_sim");
            tess.setPageSegMode(6); // 按均匀文本块识别
            org.apache.pdfbox.rendering.PDFRenderer renderer = new org.apache.pdfbox.rendering.PDFRenderer(doc);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(pages, 10); i++) {
                java.awt.image.BufferedImage src = renderer.renderImageWithDPI(i, 400);
                java.awt.image.BufferedImage gray = new java.awt.image.BufferedImage(
                    src.getWidth(), src.getHeight(), java.awt.image.BufferedImage.TYPE_BYTE_GRAY);
                gray.getGraphics().drawImage(src, 0, 0, null);
                // 对比度增强让文字更清晰
                java.awt.image.RescaleOp rescale = new java.awt.image.RescaleOp(1.5f, -30, null);
                rescale.filter(gray, gray);
                String pageText = tess.doOCR(gray);
                if (pageText != null && !pageText.trim().isEmpty()) {
                    sb.append(pageText).append("\n");
                }
                System.out.println("[OCR] 第" + (i+1) + "页识别: " +
                    (pageText != null ? pageText.trim().length() : 0) + "字符");
            }
            doc.close();
            String result = sb.toString().trim();
            System.out.println("[OCR] 总计" + result.length() + "字符, 前200: " +
                result.substring(0, Math.min(200, result.length())).replace("\n","\\n"));
            return result;
        } catch (Exception e) {
            System.err.println("[OCR] 异常: " + e.getClass().getName() + ": " + e.getMessage());
            return "";
        }
    }

    // ==================== 辅助方法 ====================

    /** 读取 Part 的全部字节，支持多次读取 */
    private byte[] readPartBytes(Part part) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (InputStream is = part.getInputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private boolean isSupportedFormat(String ext) {
        return "pptx".equals(ext) || "ppt".equals(ext)
            || "docx".equals(ext) || "doc".equals(ext) || "txt".equals(ext) || "pdf".equals(ext)
            || "xlsx".equals(ext) || "xls".equals(ext);
    }

    private String getFileExtension(String fileName) {
        if (fileName == null) return "";
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(dot + 1) : "";
    }

    /** 从 Part 头中获取原始文件名 */
    private String getSubmittedFileName(Part part) {
        String header = part.getHeader("content-disposition");
        if (header == null) return "unknown";
        for (String token : header.split(";")) {
            token = token.trim();
            if (token.startsWith("filename")) {
                String name = token.substring(token.indexOf('=') + 1).trim();
                return name.replaceAll("^\"|\"$", "");
            }
        }
        return "unknown";
    }

    /** 转义 JSON 字符串中的特殊字符 */
    private String escapeJson(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':  sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n");  break;
                case '\r': sb.append("\\r");  break;
                case '\t': sb.append("\\t");  break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    private int parseInt(String s, int defaultVal) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return defaultVal; }
    }
}
