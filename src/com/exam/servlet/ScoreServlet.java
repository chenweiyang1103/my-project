package com.exam.servlet;

import com.exam.dao.ScoreDAO;
import com.exam.model.Question;
import com.exam.model.Score;
import com.exam.model.User;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 成绩查询 Servlet
 */
@WebServlet("/score")
public class ScoreServlet extends HttpServlet {

    private final ScoreDAO scoreDAO = new ScoreDAO();
    private static final int PAGE_SIZE = 8;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String action = req.getParameter("action");

        HttpSession session = req.getSession(false);
        User currentUser = (User) (session != null ? session.getAttribute("user") : null);

        // 查看试卷详情
        if ("detail".equals(action)) {
            int id = Integer.parseInt(req.getParameter("id"));
            Score score = scoreDAO.findById(id);
            if (score == null) {
                resp.sendRedirect("score");
                return;
            }
            if (currentUser == null || (!currentUser.isAdmin() && score.getUserId() != currentUser.getId())) {
                resp.sendRedirect("score");
                return;
            }
            List<Question> questions = new ArrayList<>();
            int correctCount = 0;
            if (score.getExamDetail() != null && !score.getExamDetail().isEmpty()) {
                JSONArray arr = new JSONArray(score.getExamDetail());
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.getJSONObject(i);
                    Question q = new Question();
                    q.setId(i + 1);
                    q.setType(item.getInt("type"));
                    q.setTitle(item.getString("title"));
                    q.setOptionA(item.optString("optionA", ""));
                    q.setOptionB(item.optString("optionB", ""));
                    q.setOptionC(item.optString("optionC", ""));
                    q.setOptionD(item.optString("optionD", ""));
                    q.setAnswer(item.getString("answer"));
                    q.setScore(item.getInt("score"));
                    q.setUserAnswer(item.optString("userAnswer", ""));
                    q.setExplanation(item.optString("explanation", ""));
                    q.setAiJudgment(item.optString("aiJudgment", ""));
                    q.setAwardedScore(item.optInt("awardedScore", 0));
                    q.setLanguage(item.optString("language", ""));
                    q.setReferenceCode(item.optString("referenceCode", ""));
                    boolean isCorrect = item.optBoolean("correct", false);
                    q.setCorrect(isCorrect);
                    if (isCorrect) correctCount++;
                    questions.add(q);
                }
            }
            req.setAttribute("score", score);
            req.setAttribute("questions", questions);
            req.setAttribute("totalCount", questions.size());
            req.setAttribute("correctCount", correctCount);
            req.getRequestDispatcher("/examDetail.jsp").forward(req, resp);
            return;
        }

        // 分页列表
        int page = pageParam(req);
        List<Score> list;
        int total, totalPages;

        if (currentUser != null && currentUser.isAdmin()) {
            total = scoreDAO.countAll();
            totalPages = (int) Math.ceil(total / (double) PAGE_SIZE);
            if (page < 1) page = 1;
            if (page > totalPages && totalPages > 0) page = totalPages;
            list = scoreDAO.findPage(page, PAGE_SIZE);
        } else if (currentUser != null) {
            total = scoreDAO.countByUserId(currentUser.getId());
            totalPages = (int) Math.ceil(total / (double) PAGE_SIZE);
            if (page < 1) page = 1;
            if (page > totalPages && totalPages > 0) page = totalPages;
            list = scoreDAO.findPageByUserId(currentUser.getId(), page, PAGE_SIZE);
        } else {
            total = 0;
            totalPages = 0;
            list = new ArrayList<>();
        }

        req.setAttribute("scores", list);
        req.setAttribute("currentUser", currentUser);
        req.setAttribute("page", page);
        req.setAttribute("totalPages", totalPages);
        req.setAttribute("total", total);
        req.getRequestDispatcher("/scoreList.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (User) (session != null ? session.getAttribute("user") : null);

        String action = req.getParameter("action");

        // 删除成绩（仅管理员，从 GET 改为 POST，CSRF 由 AuthFilter 校验）
        if ("delete".equals(action)) {
            if (currentUser == null || !currentUser.isAdmin()) {
                resp.sendRedirect("score");
                return;
            }
            int id = Integer.parseInt(req.getParameter("id"));
            scoreDAO.delete(id);
        }
        resp.sendRedirect("score?page=" + pageParam(req));
    }

    private static int pageParam(HttpServletRequest req) {
        try { return Integer.parseInt(req.getParameter("page")); }
        catch (NumberFormatException e) { return 1; }
    }
}
