package com.exam.servlet;

import com.exam.service.AIService;
import org.json.JSONObject;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 点读笔查词接口：GET /translate?word=xxx&context=xxx
 * 返回 JSON：{"ok":true,"word":"...","meaning":"..."} 或 {"ok":false,...}
 * 结果在进程内按小写单词缓存，避免重复调用 AI。
 */
@WebServlet("/translate")
public class TranslateServlet extends HttpServlet {

    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        resp.setCharacterEncoding("UTF-8");
        resp.setContentType("application/json;charset=UTF-8");

        String word = req.getParameter("word");
        String context = req.getParameter("context");
        if (word == null) word = "";
        word = word.trim();

        JSONObject out = new JSONObject();
        if (word.isEmpty()) {
            out.put("ok", false);
            out.put("meaning", "");
            resp.getWriter().write(out.toString());
            return;
        }

        String key = word.toLowerCase();
        String meaning = CACHE.get(key);
        if (meaning == null) {
            try {
                meaning = new AIService().translateWord(word, context);
            } catch (IOException e) {
                meaning = "";
            }
            if (meaning == null || meaning.isEmpty()) {
                out.put("ok", false);
                out.put("meaning", "");
                resp.getWriter().write(out.toString());
                return;
            }
            CACHE.put(key, meaning);
        }

        out.put("ok", true);
        out.put("word", word);
        out.put("meaning", meaning);
        resp.getWriter().write(out.toString());
    }
}
