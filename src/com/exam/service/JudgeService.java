package com.exam.service;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * 本地编译运行判题服务（方案 A：本地进程沙箱）
 *
 * 支持 Java / Python / C++ 三种语言：把学生代码写入临时目录 → 编译（Java/C++）
 * → 逐条用例运行 → 宽松比对 stdout 与期望输出 → 汇总得分。
 *
 * 安全说明：仅面向单用户自托管环境，串行判题（Semaphore）防止资源耗尽，
 * Java 用 -Xmx 限堆、waitFor(timeout) 兜底超时。不面向公网开放。
 */
public class JudgeService {

    /** 串行判题，防止并发判题耗尽 CPU / 内存 */
    private static final Semaphore JUDGE_LOCK = new Semaphore(1);

    /** 版本标记：类加载时打印一次，用于确认新的编码修复版本已生效 */
    static {
        System.err.println("[JudgeService] loaded encoding-fix v2 (javac 英文诊断 + 自适应解码)");
    }

    /** 单个进程 stdout/stderr 读取上限，防止异常程序刷爆内存 */
    private static final int MAX_OUTPUT = 256 * 1024;

    private static final boolean IS_WINDOWS =
            System.getProperty("os.name").toLowerCase().contains("win");

    /** 判题结果 */
    public static class JudgeResult {
        public boolean compiled = true;
        public String compileError = "";
        public String status = "AC";   // AC / CE / WA / TLE / RE
        public int passedCount = 0;
        public int totalCount = 0;
        public int score = 0;          // 通过用例得分之和
        public int totalScore = 0;     // 全部用例得分之和
        public String summary = "";
    }

    /** 单次运行结果（供答题页“▶ 运行”按钮使用，不做判分） */
    public static class RunOutput {
        public boolean compiled = true;
        public String compileError = "";
        public String stdout = "";
        public String stderr = "";
        public String status = "OK";   // OK / CE / TLE / RE
        public boolean timeout = false;
        public String summary = "";
    }

    /** 单条测试用例 */
    private static class TestCase {
        String input = "";
        String output = "";
        int score = 0;
    }

    /** 进程运行结果 */
    private static class RunResult {
        String stdout = "";
        String stderr = "";
        int exitCode = 0;
        boolean timeout = false;
    }

    /**
     * 判题入口
     * @param language      java / python / cpp
     * @param code          学生提交的代码
     * @param testCasesJson 测试用例 JSON: [{"input":"...","output":"...","score":5}, ...]
     * @param timeLimitMs   每个用例的运行时限（毫秒）
     * @param memoryLimitMb 内存上限（MB，仅 Java 生效）
     * @param totalScore    题目总分（用于无单条分值时均分用例）
     */
    public JudgeResult judge(String language, String code, String testCasesJson,
                             int timeLimitMs, int memoryLimitMb, int totalScore) {
        JudgeResult result = new JudgeResult();
        String lang = normalizeLang(language);

        if (lang == null) {
            result.compiled = false;
            result.status = "CE";
            result.compileError = "不支持的编程语言：" + language;
            result.summary = "❌ 不支持的编程语言：" + language;
            return result;
        }
        if (code == null || code.trim().isEmpty()) {
            result.compiled = false;
            result.status = "CE";
            result.compileError = "代码为空";
            result.summary = "❌ 代码为空";
            return result;
        }

        String toolErr = toolchainError(lang);
        if (toolErr != null) {
            result.compiled = false;
            result.status = "CE";
            result.compileError = toolErr;
            result.summary = "❌ " + toolErr;
            return result;
        }

        List<TestCase> cases = parseTestCases(testCasesJson, totalScore);
        if (cases.isEmpty()) {
            result.compiled = false;
            result.status = "CE";
            result.compileError = "测试用例为空";
            result.summary = "❌ 测试用例为空";
            return result;
        }
        result.totalCount = cases.size();
        for (TestCase tc : cases) result.totalScore += tc.score;

        if (timeLimitMs <= 0) timeLimitMs = 2000;
        if (memoryLimitMb <= 0) memoryLimitMb = 256;

        try {
            JUDGE_LOCK.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            result.status = "RE";
            result.summary = "❌ 判题被中断";
            return result;
        }
        try {
            return judgeLocked(lang, code, cases, timeLimitMs, memoryLimitMb, result);
        } finally {
            JUDGE_LOCK.release();
        }
    }

    /**
     * 单次运行（不判分）：编译后以给定 stdin 运行一次，返回 stdout/stderr。
     * 供答题页“▶ 运行”按钮使用，让学生先自行编译运行看输出，再交卷判分。
     *
     * @param input 运行时的标准输入（可为空）
     */
    public RunOutput run(String language, String code, String input,
                         int timeLimitMs, int memoryLimitMb) {
        RunOutput out = new RunOutput();
        String lang = normalizeLang(language);
        if (lang == null) {
            out.compiled = false;
            out.status = "CE";
            out.compileError = "不支持的编程语言：" + language;
            out.summary = "❌ 不支持的编程语言：" + language;
            return out;
        }
        if (code == null || code.trim().isEmpty()) {
            out.compiled = false;
            out.status = "CE";
            out.compileError = "代码为空";
            out.summary = "❌ 代码为空";
            return out;
        }
        String toolErr = toolchainError(lang);
        if (toolErr != null) {
            out.compiled = false;
            out.status = "CE";
            out.compileError = toolErr;
            out.summary = "❌ " + toolErr;
            return out;
        }
        if (timeLimitMs <= 0) timeLimitMs = 2000;
        if (memoryLimitMb <= 0) memoryLimitMb = 256;

        try {
            JUDGE_LOCK.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            out.status = "RE";
            out.summary = "❌ 运行被中断";
            return out;
        }
        try {
            return runLocked(lang, code, input, timeLimitMs, memoryLimitMb, out);
        } finally {
            JUDGE_LOCK.release();
        }
    }

    private RunOutput runLocked(String lang, String code, String input,
                                int timeLimitMs, int memoryLimitMb, RunOutput out) {
        Path workDir = null;
        try {
            workDir = Files.createTempDirectory("exam-judge-");
            if (IS_WINDOWS) workDir.toFile().setWritable(true, false);

            String srcName = lang.equals("java") ? "Main.java"
                    : lang.equals("python") ? "main.py"
                    : lang.equals("c") ? "main.c" : "main.cpp";
            Files.write(workDir.resolve(srcName), code.getBytes(StandardCharsets.UTF_8));

            List<String> compileCmd = buildCompileCommand(lang, workDir, srcName);
            if (compileCmd != null) {
                RunResult cr = runProcess(compileCmd, null, workDir, 30000);
                if (cr.timeout) {
                    out.compiled = false;
                    out.status = "CE";
                    out.compileError = "编译超时";
                    out.summary = "❌ 编译超时";
                    return out;
                }
                if (cr.exitCode != 0) {
                    out.compiled = false;
                    out.status = "CE";
                    out.compileError = cr.stderr != null && !cr.stderr.isEmpty()
                            ? cr.stderr : cr.stdout;
                    out.summary = "❌ 编译错误\n" + out.compileError;
                    return out;
                }
            }

            List<String> runCmd = buildRunCommand(lang, workDir, memoryLimitMb);
            RunResult rr = runProcess(runCmd, input, workDir, timeLimitMs);
            out.stdout = rr.stdout;
            out.stderr = rr.stderr;
            if (rr.timeout) {
                out.timeout = true;
                out.status = "TLE";
                out.summary = "⏱️ 运行超时（>" + timeLimitMs + "ms）";
                return out;
            }
            if (rr.exitCode != 0) {
                out.status = "RE";
                out.summary = "❌ 运行错误（退出码 " + rr.exitCode + "）\n"
                        + (rr.stderr != null ? rr.stderr : "");
                return out;
            }
            out.status = "OK";
            out.summary = "✅ 运行完成";
            return out;
        } catch (IOException e) {
            out.status = "RE";
            out.summary = "❌ 运行 IO 异常：" + e.getMessage();
            return out;
        } finally {
            deleteRecursively(workDir);
        }
    }

    private JudgeResult judgeLocked(String lang, String code, List<TestCase> cases,
                                    int timeLimitMs, int memoryLimitMb, JudgeResult result) {
        Path workDir = null;
        try {
            workDir = Files.createTempDirectory("exam-judge-");
            if (IS_WINDOWS) workDir.toFile().setWritable(true, false);

            // 写源码
            String srcName = lang.equals("java") ? "Main.java"
                    : lang.equals("python") ? "main.py"
                    : lang.equals("c") ? "main.c" : "main.cpp";
            Files.write(workDir.resolve(srcName), code.getBytes(StandardCharsets.UTF_8));

            // 编译（Java / C++）
            List<String> compileCmd = buildCompileCommand(lang, workDir, srcName);
            if (compileCmd != null) {
                RunResult cr = runProcess(compileCmd, null, workDir, 30000);
                if (cr.timeout) {
                    result.compiled = false;
                    result.status = "CE";
                    result.compileError = "编译超时";
                    result.summary = "❌ 编译超时";
                    return result;
                }
                if (cr.exitCode != 0) {
                    result.compiled = false;
                    result.status = "CE";
                    result.compileError = cr.stderr != null && !cr.stderr.isEmpty()
                            ? cr.stderr : cr.stdout;
                    result.summary = "❌ 编译错误\n" + result.compileError;
                    return result;
                }
            }

            // 逐条用例运行
            List<String> runCmd = buildRunCommand(lang, workDir, memoryLimitMb);
            int passed = 0;
            for (int i = 0; i < cases.size(); i++) {
                TestCase tc = cases.get(i);
                RunResult rr;
                try {
                    rr = runProcess(runCmd, tc.input, workDir, timeLimitMs);
                } catch (Exception e) {
                    result.status = "RE";
                    result.summary = "❌ 运行异常：" + e.getMessage();
                    return result;
                }

                if (rr.timeout) {
                    result.status = "TLE";
                    result.summary = "⏱️ 运行超时（第 " + (i + 1) + " 个用例超过 "
                            + timeLimitMs + "ms）\n已通过 " + passed + "/" + cases.size() + " 用例，得分 "
                            + result.score + "/" + result.totalScore;
                    return result;
                }
                if (rr.exitCode != 0) {
                    result.status = "RE";
                    result.summary = "❌ 运行错误（第 " + (i + 1) + " 个用例非零退出码 "
                            + rr.exitCode + "）\n" + (rr.stderr != null ? rr.stderr : "");
                    return result;
                }
                if (outputMatches(rr.stdout, tc.output)) {
                    passed++;
                    result.score += tc.score;
                } else {
                    result.status = "WA";
                    result.summary = "❌ 答案错误（第 " + (i + 1) + " 个用例输出不符）\n"
                            + describeDiff(tc.output, rr.stdout);
                    return result;
                }
            }

            result.passedCount = passed;
            result.status = passed == cases.size() ? "AC" : "WA";
            result.summary = "编译通过 ✅ 通过 " + passed + "/" + cases.size() + " 用例，得分 "
                    + result.score + "/" + result.totalScore;
            return result;
        } catch (IOException e) {
            result.status = "RE";
            result.summary = "❌ 判题 IO 异常：" + e.getMessage();
            return result;
        } finally {
            deleteRecursively(workDir);
        }
    }

    private static String normalizeLang(String language) {
        if (language == null) return null;
        String l = language.trim().toLowerCase();
        if (l.equals("java")) return "java";
        if (l.equals("python") || l.equals("py") || l.equals("python3")) return "python";
        if (l.equals("c") || l.equals("gcc")) return "c";
        if (l.equals("cpp") || l.equals("c++") || l.equals("cplusplus") || l.equals("g++")) return "cpp";
        return null;
    }

    private static List<String> buildCompileCommand(String lang, Path workDir, String srcName) {
        List<String> cmd = new ArrayList<>();
        if (lang.equals("java")) {
            cmd.add("javac");
            cmd.add("-encoding");
            cmd.add("UTF-8");
            // 强制 javac 输出英文诊断信息：本机 PATH 里 javac 可能解析到 JDK8，而 JDK8
            // 在中文 Windows 下默认 charset 是 Cp1252，中文报错会被替换成问号“??”。
            // 英文报错是纯 ASCII，任何 JDK 版本 / 任何 locale 下都不会乱码。
            cmd.add("-J-Duser.language=en");
            cmd.add("-J-Duser.country=US");
            cmd.add("-J-Dfile.encoding=UTF-8");
            cmd.add(srcName);
        } else if (lang.equals("cpp") || lang.equals("c")) {
            cmd.add(lang.equals("c") ? "gcc" : "g++");
            cmd.add("-O2");
            cmd.add("-o");
            cmd.add(IS_WINDOWS ? "main.exe" : "main");
            cmd.add(srcName);
        } else {
            return null; // python 无需编译
        }
        return cmd;
    }

    private static List<String> buildRunCommand(String lang, Path workDir, int memoryLimitMb) {
        List<String> cmd = new ArrayList<>();
        if (lang.equals("java")) {
            cmd.add("java");
            cmd.add("-cp");
            cmd.add(workDir.toString());
            cmd.add("-Xmx" + memoryLimitMb + "m");
            cmd.add("-Dfile.encoding=UTF-8");
            cmd.add("Main");
        } else if (lang.equals("python")) {
            cmd.addAll(pythonCommand());
            cmd.add("main.py");
        } else {
            cmd.add(IS_WINDOWS ? workDir.resolve("main.exe").toString() : "./main");
        }
        return cmd;
    }

    /**
     * 探测可用的 Python 解释器，返回“程序名 + 参数”列表。
     *
     * 关键点：Windows 上 PATH 里的 python/python3 很可能是微软商店的重定向
     * 占位程序（App Installer Redirector），它不会真的运行脚本，只会打印
     * “Python was not found ...”。因此必须实际跑一次 --version 并校验输出。
     */
    private static List<String> pythonCommand() {
        String[][] candidates = {
                {"py", "-3"},
                {"python3"},
                {"python"},
        };
        for (String[] cand : candidates) {
            if (pythonWorks(cand)) return new ArrayList<>(java.util.Arrays.asList(cand));
        }
        // 兜底：常见绝对路径（本机 D:\develop\python\python.exe 等）
        String[] absPaths = {
                "D:\\develop\\python\\python.exe",
                "C:\\Python311\\python.exe",
                "C:\\Python39\\python.exe",
        };
        for (String p : absPaths) {
            if (new java.io.File(p).exists()) {
                return new ArrayList<>(java.util.Arrays.asList(p));
            }
        }
        // 最终兜底：仍返回 python，运行时会得到明确的错误信息
        return new ArrayList<>(java.util.Arrays.asList("python"));
    }

    /** 实际运行一次 --version，确认是真实解释器而非商店占位程序 */
    private static boolean pythonWorks(String[] cmd) {
        List<String> full = new ArrayList<>(java.util.Arrays.asList(cmd));
        full.add("--version");
        try {
            ProcessBuilder pb = new ProcessBuilder(full);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String out = readAll(p.getInputStream());
            if (!p.waitFor(8, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0
                    && out.toLowerCase().contains("python")
                    && !out.toLowerCase().contains("not found");
        } catch (Exception e) {
            return false;
        }
    }

    /** 预检编译/运行工具链是否可用，返回 null 表示可用，否则返回中文错误提示 */
    private static String toolchainError(String lang) {
        if (lang.equals("java")) {
            if (!probeCommand(java.util.Arrays.asList("javac", "-version"))) {
                return "未找到 javac 编译器，请安装 JDK 并加入 PATH";
            }
        } else if (lang.equals("cpp")) {
            if (!probeCommand(java.util.Arrays.asList("g++", "--version"))) {
                return "未找到 g++ 编译器（C++ 需要 MinGW-w64）。安装方法：以管理员身份打开 PowerShell，执行 choco install mingw -y，装完后重启 Tomcat";
            }
        } else if (lang.equals("c")) {
            if (!probeCommand(java.util.Arrays.asList("gcc", "--version"))) {
                return "未找到 gcc 编译器（C 需要 MinGW-w64）。安装方法：以管理员身份打开 PowerShell，执行 choco install mingw -y，装完后重启 Tomcat";
            }
        } else if (lang.equals("python")) {
            List<String> py = pythonCommand();
            if (py.size() == 1 && "python".equals(py.get(0)) && !pythonWorks(new String[]{"python"})) {
                return "未找到可用的 Python 解释器（PATH 中的 python 是微软商店占位程序）";
            }
        }
        return null;
    }

    private static boolean probeCommand(List<String> cmd) {
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            readAll(p.getInputStream());
            if (!p.waitFor(8, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static RunResult runProcess(List<String> command, String stdin, Path workDir, long timeoutMs)
            throws IOException {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.directory(workDir.toFile());
        Process p = pb.start();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<String> outF = pool.submit(() -> readAll(p.getInputStream()));
        Future<String> errF = pool.submit(() -> readAll(p.getErrorStream()));

        // 写 stdin（可能为空）
        try (OutputStream os = p.getOutputStream()) {
            if (stdin != null && !stdin.isEmpty()) {
                os.write(stdin.getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException e) { /* 进程可能已退出，忽略 broken pipe */ }

        RunResult rr = new RunResult();
        try {
            boolean finished = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            if (!finished) {
                p.destroyForcibly();
                rr.timeout = true;
                rr.exitCode = -1;
            } else {
                rr.exitCode = p.exitValue();
            }
        } catch (InterruptedException e) {
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            rr.exitCode = -1;
        }

        rr.stdout = getQuietly(outF);
        rr.stderr = cleanOutput(getQuietly(errF));
        pool.shutdownNow();
        return rr;
    }

    private static String getQuietly(Future<String> f) {
        try {
            return f.get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            return "";
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        int total = 0;
        while ((n = in.read(b)) != -1) {
            if (total < MAX_OUTPUT) {
                int toWrite = Math.min(n, MAX_OUTPUT - total);
                buf.write(b, 0, toWrite);
                total += toWrite;
            }
        }
        return decodeOutput(buf.toByteArray());
    }

    /**
     * 自适应解码子进程输出，兼容多种编码。
     * javac / gcc / 学生程序在不同平台、不同 locale 下的输出编码不一致：
     * 中文 Windows 下 javac 报错常是 GBK，Python/Java 程序可能是 UTF-8 或 GBK。
     * 策略：先用「严格 UTF-8」解码——UTF-8 自识别，合法即按 UTF-8 返回；不合法再
     * 回退 GBK（中文系统最常见）；仍失败才宽容 UTF-8（替换非法序列），尽量保证中文不乱码。
     */
    private static String decodeOutput(byte[] bytes) {
        // 1) 严格 UTF-8：遇到任何非法字节序列立即抛错
        try {
            CharsetDecoder utf8 = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            return utf8.decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            // 2) 不是合法 UTF-8，回退 GBK（中文 Windows 最常见的本地编码）
            try {
                return new String(bytes, Charset.forName("GBK"));
            } catch (Exception e2) {
                // 3) 兜底：宽容 UTF-8，把非法序列替换为 U+FFFD
                return new String(bytes, StandardCharsets.UTF_8);
            }
        }
    }

    /** 过滤 JVM 因 JDK_JAVA_OPTIONS / _JAVA_OPTIONS 环境变量打印的无用提示行 */
    private static String cleanOutput(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        String[] lines = s.replace("\r\n", "\n").replace("\r", "\n").split("\n", -1);
        for (String line : lines) {
            String t = line.trim();
            if (t.startsWith("NOTE: Picked up JDK_JAVA_OPTIONS")
                    || t.startsWith("Picked up JDK_JAVA_OPTIONS")
                    || t.startsWith("NOTE: Picked up _JAVA_OPTIONS")
                    || t.startsWith("Picked up _JAVA_OPTIONS")) {
                continue;
            }
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

    /** 严格比对：仅统一换行符、容忍末尾换行；空格、大小写等一律严格一致 */
    private static boolean outputMatches(String actual, String expected) {
        return normalizeOutput(actual).equals(normalizeOutput(expected));
    }

    private static String normalizeOutput(String s) {
        if (s == null) return "";
        String[] lines = s.replace("\r\n", "\n").replace("\r", "\n").split("\n", -1);
        List<String> kept = new ArrayList<>();
        // 不再 trim 每行：行内/行首尾空格、字母大小写都必须一模一样
        for (String line : lines) kept.add(line);
        // 仅去掉末尾空行，容忍程序打印的末尾换行
        while (!kept.isEmpty() && kept.get(kept.size() - 1).isEmpty()) {
            kept.remove(kept.size() - 1);
        }
        return String.join("\n", kept);
    }

    /** 生成输出差异的可见化说明：把空格/制表符/换行显式标出，并指出首个不同字符 */
    private static String describeDiff(String expected, String actual) {
        String e = expected == null ? "" : expected;
        String a = actual == null ? "" : actual;
        int first = -1;
        int max = Math.max(e.length(), a.length());
        for (int i = 0; i < max; i++) {
            char ce = i < e.length() ? e.charAt(i) : ' ';
            char ca = i < a.length() ? a.charAt(i) : ' ';
            if (ce != ca) { first = i; break; }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("期望输出（空格=· 制表符=→ 换行=↵）：\n").append(visualize(e)).append("\n");
        sb.append("实际输出（空格=· 制表符=→ 换行=↵）：\n").append(visualize(a)).append("\n");
        if (first >= 0) {
            sb.append("首个差异在第 ").append(first + 1).append(" 个字符：期望是")
              .append(charDesc(e, first)).append("，实际是").append(charDesc(a, first)).append("。");
        } else {
            sb.append("内容一致，仅末尾换行不同。");
        }
        return sb.toString();
    }

    private static String visualize(String s) {
        if (s == null) return "（空）";
        if (s.isEmpty()) return "（空）";
        return s.replace("\r\n", "↵").replace("\r", "↵").replace("\n", "↵")
                .replace("\t", "→").replace(" ", "·");
    }

    private static String charDesc(String s, int idx) {
        if (idx >= s.length()) return "（内容已结束）";
        char c = s.charAt(idx);
        if (c == ' ') return "空格";
        if (c == '\t') return "制表符";
        if (c == '\n') return "换行";
        if (c == '\r') return "回车";
        return "'" + c + "'";
    }

    private static List<TestCase> parseTestCases(String json, int totalScore) {
        List<TestCase> list = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return list;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                TestCase tc = new TestCase();
                tc.input = o.optString("input", "");
                tc.output = o.optString("output", "");
                tc.score = o.optInt("score", -1);
                list.add(tc);
            }
        } catch (Exception e) {
            return list;
        }
        // 归一化分值：任一条例缺失 score 时按题目总分均分
        boolean anyMissing = false;
        for (TestCase tc : list) if (tc.score < 0) { anyMissing = true; break; }
        if (anyMissing && !list.isEmpty()) {
            if (totalScore <= 0) totalScore = list.size();
            int base = totalScore / list.size();
            int rem = totalScore % list.size();
            for (int i = 0; i < list.size(); i++) {
                list.get(i).score = base + (i < rem ? 1 : 0);
            }
        }
        return list;
    }

    private static void deleteRecursively(Path dir) {
        if (dir == null) return;
        try {
            Files.walk(dir)
                 .sorted((a, b) -> b.getNameCount() - a.getNameCount())
                 .forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException e) { /* ignore */ } });
        } catch (IOException e) { /* ignore */ }
    }
}
