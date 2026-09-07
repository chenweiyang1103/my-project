package com.exam.servlet;

import com.exam.service.JudgeService;
import org.json.JSONObject;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 答题页“▶ 运行”按钮的后端：接收语言 + 代码 + 自定义输入，
 * 本地编译运行一次并返回 stdout / stderr / 编译错误。不判分、不入库。
 */
@WebServlet("/run-code")
public class RunCodeServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        resp.setContentType("application/json;charset=UTF-8");

        String language = req.getParameter("language");
        String code = req.getParameter("code");
        String input = req.getParameter("input");
        int timeLimitMs = parseInt(req.getParameter("timeLimitMs"), 2000);
        int memoryLimitMb = parseInt(req.getParameter("memoryLimitMb"), 256);

        JudgeService.RunOutput out = new JudgeService().run(
                language, code, input, timeLimitMs, memoryLimitMb);

        JSONObject json = new JSONObject();
        json.put("ok", true);
        json.put("compiled", out.compiled);
        json.put("status", out.status);
        json.put("stdout", out.stdout);
        json.put("stderr", out.stderr);
        json.put("compileError", out.compileError);
        json.put("summary", out.summary);
        resp.getWriter().write(json.toString());
    }

    private static int parseInt(String s, int d) {
        try { return Integer.parseInt(s); } catch (Exception e) { return d; }
    }
}
