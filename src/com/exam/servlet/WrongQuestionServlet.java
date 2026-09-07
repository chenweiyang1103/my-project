package com.exam.servlet;

import com.exam.dao.QuestionDAO;
import com.exam.dao.WrongQuestionDAO;
import com.exam.model.Question;
import com.exam.model.User;
import com.exam.model.WrongQuestion;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@WebServlet("/wrong")
public class WrongQuestionServlet extends HttpServlet {

    private final WrongQuestionDAO wrongQuestionDAO = new WrongQuestionDAO();
    private static final int PAGE_SIZE = 10;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession(false);
        User currentUser = (User) (session != null ? session.getAttribute("user") : null);
        if (currentUser == null) {
            resp.sendRedirect("user?action=login");
            return;
        }

        String category = req.getParameter("category");
        String nocat = req.getParameter("nocat");
        int page = pageParam(req);

        // 加载所有分类（笔记本和列表视图共用）
        List<String> allCats = wrongQuestionDAO.getCategoriesForUser(currentUser.getId());
        java.util.Map<String, Integer> catCounts = new java.util.LinkedHashMap<>();
        int totalAll = wrongQuestionDAO.countByUserId(currentUser.getId());
        for (String c : allCats) {
            catCounts.put(c, wrongQuestionDAO.countByUserIdAndCategory(currentUser.getId(), c));
        }
        int uncategorized = totalAll;
        for (int cnt : catCounts.values()) uncategorized -= cnt;

        req.setAttribute("catCounts", catCounts);
        req.setAttribute("allCats", allCats);

        // 笔记本视图（无 category 且无 nocat 参数时显示分类卡片）
        if ((category == null || category.isEmpty()) && !"1".equals(nocat)) {
            req.setAttribute("viewMode", "notebook");
            req.setAttribute("uncategorized", uncategorized);
            req.setAttribute("total", totalAll);
            req.setAttribute("currentUser", currentUser);
            req.getRequestDispatcher("/wrongList.jsp").forward(req, resp);
            return;
        }
        req.setAttribute("viewMode", "list");

        // 列表视图
        int total;
        List<WrongQuestion> list;
        if ("1".equals(nocat)) {
            // 未分类：category IS NULL OR category = ''
            List<WrongQuestion> all = wrongQuestionDAO.findByUserId(currentUser.getId());
            list = new ArrayList<>();
            for (WrongQuestion wq : all) {
                if (wq.getCategory() == null || wq.getCategory().isEmpty()) list.add(wq);
            }
            total = list.size();
            int from = (page - 1) * PAGE_SIZE;
            int to = Math.min(from + PAGE_SIZE, list.size());
            list = from < list.size() ? list.subList(from, to) : new ArrayList<>();
            req.setAttribute("activeCategory", "未分类");
        } else if ("all".equals(category)) {
            total = wrongQuestionDAO.countByUserId(currentUser.getId());
            list = wrongQuestionDAO.findPageByUserId(currentUser.getId(), page, PAGE_SIZE);
        } else {
            total = wrongQuestionDAO.countByUserIdAndCategory(currentUser.getId(), category);
            list = wrongQuestionDAO.findPageByUserIdAndCategory(currentUser.getId(), category, page, PAGE_SIZE);
        }
        int totalPages = (int) Math.ceil(total / (double) PAGE_SIZE);
        if (page < 1) page = 1;
        if (page > totalPages && totalPages > 0) page = totalPages;

        req.setAttribute("wrongList", list);
        req.setAttribute("currentUser", currentUser);
        req.setAttribute("page", page);
        req.setAttribute("totalPages", totalPages);
        req.setAttribute("total", total);
        String active = (String) req.getAttribute("activeCategory");
        if (active == null) active = category;
        req.setAttribute("activeCategory", active);
        String bu = "1".equals(nocat) ? "wrong?nocat=1&" : "wrong?category=" + java.net.URLEncoder.encode(category, "UTF-8") + "&";
        req.setAttribute("baseUrl", bu);
        req.getRequestDispatcher("/wrongList.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        HttpSession session = req.getSession(false);
        User currentUser = (User) (session != null ? session.getAttribute("user") : null);
        if (currentUser == null) {
            resp.sendRedirect("user?action=login");
            return;
        }

        String action = req.getParameter("action");

        if ("delete".equals(action)) {
            int id = Integer.parseInt(req.getParameter("id"));
            wrongQuestionDAO.delete(id);
            resp.sendRedirect("wrong?page=" + pageParam(req));
        } else if ("clear".equals(action)) {
            wrongQuestionDAO.deleteByUserId(currentUser.getId());
            resp.sendRedirect("wrong");
        } else if ("deleteCategory".equals(action)) {
            String category = req.getParameter("category");
            if (category != null && !category.trim().isEmpty()) {
                wrongQuestionDAO.deleteByUserIdAndCategory(currentUser.getId(), category.trim());
            }
            resp.sendRedirect("wrong");
        } else if ("test".equals(action)) {
            int count = parseInt(req.getParameter("count"), 5);
            List<WrongQuestion> allWrongs = wrongQuestionDAO.findByUserId(currentUser.getId());
            if (allWrongs.isEmpty()) { resp.sendRedirect("wrong"); return; }
            Collections.shuffle(allWrongs);
            List<Question> examPaper = new ArrayList<>();
            int actualCount = Math.min(count, allWrongs.size());
            for (int i = 0; i < actualCount; i++) {
                Question q = allWrongs.get(i).getQuestion();
                if (q != null) { q.setUserAnswer(null); q.setCorrect(false); examPaper.add(q); }
            }
            if (examPaper.isEmpty()) { resp.sendRedirect("wrong"); return; }
            String examKey = UUID.randomUUID().toString().replace("-", "");
            int totalScore = examPaper.stream().mapToInt(Question::getScore).sum();
            session.setAttribute("examPaper", examPaper);
            session.setAttribute("studentName", currentUser.getUsername());
            session.setAttribute("examKey", examKey);
            session.setAttribute("totalScore", totalScore);
            session.setAttribute("examSource", "wrong");
            session.setAttribute("examReady", true);

            // 存入 ExamCache
            com.exam.util.ExamCache.put(examKey, examPaper, totalScore, null);

            resp.sendRedirect("exam");
        } else if ("add".equals(action)) {
            resp.setContentType("application/json;charset=UTF-8");
            try {
                int questionId = parseInt(req.getParameter("questionId"), 0);
                int type = parseInt(req.getParameter("type"), 0);
                String title = req.getParameter("title") != null ? req.getParameter("title") : "";
                String answer = req.getParameter("answer") != null ? req.getParameter("answer") : "";
                QuestionDAO questionDAO = new QuestionDAO();
                Question dbQ = questionId > 0 ? questionDAO.findById(questionId) : null;
                // ID 碰撞检测：questionId 可能是临时序号（试卷详情/材料卷），
                // 若按该 ID 查到的题目与提交的题干/题型不一致，则按提交内容另存为新题。
                boolean idMatches = dbQ != null && dbQ.getType() == type
                        && dbQ.getTitle() != null && dbQ.getTitle().equals(title);
                if (dbQ == null || !idMatches) {
                    Question q = new Question();
                    q.setType(type);
                    q.setTitle(title);
                    q.setOptionA(req.getParameter("optionA") != null ? req.getParameter("optionA") : "");
                    q.setOptionB(req.getParameter("optionB") != null ? req.getParameter("optionB") : "");
                    q.setOptionC(req.getParameter("optionC") != null ? req.getParameter("optionC") : "");
                    q.setOptionD(req.getParameter("optionD") != null ? req.getParameter("optionD") : "");
                    q.setAnswer(answer);
                    q.setExplanation(req.getParameter("explanation") != null ? req.getParameter("explanation") : "");
                    q.setReferenceAnswer(req.getParameter("referenceAnswer") != null ? req.getParameter("referenceAnswer") : "");
                    q.setScore(parseInt(req.getParameter("score"), 5));
                    questionId = questionDAO.add(q);
                    if (questionId < 0) { resp.getWriter().write("{\"ok\":false,\"error\":\"save failed\"}"); return; }
                }
                // 分类：优先使用前端手动选择的分类，否则按题型兜底
                String category = req.getParameter("category");
                if (category == null || category.trim().isEmpty()) {
                    category = type == 1 ? "单选题" : type == 2 ? "判断题" : type == 3 ? "填空题" : type == 4 ? "多选题" : type == 5 ? "解答题" : "编程题";
                } else {
                    category = category.trim();
                }
                WrongQuestion wq = new WrongQuestion();
                wq.setUserId(currentUser.getId());
                wq.setQuestionId(questionId);
                // userAnswer 置 null：若该题已在错题本（此前交卷已记录作答），保留原答案不覆盖
                wq.setUserAnswer(null);
                // 手动加入 = 固定错题：之后即使答对也不自动移除
                wq.setPinned(1);
                wq.setCategory(category);
                wrongQuestionDAO.save(wq);
                resp.getWriter().write("{\"ok\":true}");
            } catch (Exception e) {
                resp.getWriter().write("{\"ok\":false,\"error\":\"" + (e.getMessage() != null ? e.getMessage().replace("\"", "\\\"") : "") + "\"}");
            }
        } else if ("reclassify".equals(action)) {
            int id = parseInt(req.getParameter("id"), -1);
            String newCat = req.getParameter("category");
            if (id > 0 && newCat != null && !newCat.trim().isEmpty()) {
                try (java.sql.Connection conn = com.exam.util.DBUtil.getConnection();
                     java.sql.PreparedStatement ps = conn.prepareStatement(
                         "UPDATE wrong_question SET category = ? WHERE id = ? AND user_id = ?")) {
                    ps.setString(1, newCat.trim());
                    ps.setInt(2, id);
                    ps.setInt(3, currentUser.getId());
                    ps.executeUpdate();
                } catch (Exception e) { e.printStackTrace(); }
            }
            resp.sendRedirect("wrong?category=" + (newCat != null ? java.net.URLEncoder.encode(newCat, "UTF-8") : ""));
        } else {
            resp.sendRedirect("wrong");
        }
    }

    private static int parseInt(String s, int d) { try { return Integer.parseInt(s); } catch (Exception e) { return d; } }
    private static int pageParam(HttpServletRequest req) { try { return Integer.parseInt(req.getParameter("page")); } catch (Exception e) { return 1; } }
}
