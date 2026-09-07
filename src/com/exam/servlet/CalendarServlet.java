package com.exam.servlet;

import com.exam.dao.CalendarEventDAO;
import com.exam.dao.GoalDAO;
import com.exam.model.CalendarEvent;
import com.exam.model.LearningGoal;
import com.exam.model.User;
import com.exam.service.KaoyanCalendarService;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 考研日历 Servlet
 *
 * URL 映射：
 *   /calendar                     → 日历页面（GET）
 *   /calendar?action=...          → 勾选 / 备注 / 自定义日程（POST）
 */
@WebServlet("/calendar")
public class CalendarServlet extends HttpServlet {

    private final GoalDAO goalDAO = new GoalDAO();
    private final CalendarEventDAO eventDAO = new CalendarEventDAO();
    private final KaoyanCalendarService service = new KaoyanCalendarService();

    @Override
    public void init() throws ServletException {
        eventDAO.ensureTable();
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");
        if (currentUser == null) {
            resp.sendRedirect(req.getContextPath() + "/user?action=login");
            return;
        }
        int userId = currentUser.getId();

        LearningGoal activeGoal = goalDAO.findActive(userId);
        int examYear = resolveExamYear(req, activeGoal);

        // 官方时间轴 + 自定义节点合并
        List<KaoyanCalendarService.Node> nodes = service.generate(examYear);
        List<CalendarEvent> customs = eventDAO.findCustom(userId);
        Map<String, CalendarEvent> checkedMap = eventDAO.findChecked(userId);

        // 勾选状态、备注回填
        for (KaoyanCalendarService.Node n : nodes) {
            CalendarEvent e = checkedMap.get(n.eventKey);
            if (e != null) {
                n.checked = e.getChecked() == 1;
                n.note = e.getNote();
                if (n.checked) {
                    n.status = "done";
                    n.expired = false;
                }
            }
        }
        for (CalendarEvent c : customs) {
            KaoyanCalendarService.Node n = service.customNode(c.getId(), c.getTitle(), c.getEventDate());
            n.note = c.getNote();
            nodes.add(n);
        }
        nodes.sort(Comparator.comparing(n -> n.effective));

        req.setAttribute("activeGoal", activeGoal);
        req.setAttribute("examYear", examYear);
        req.setAttribute("examDate", service.computeExamDate(examYear).toString());
        req.setAttribute("examDayOfWeek", dayOfWeekCn(service.computeExamDate(examYear)));
        req.setAttribute("nodes", nodes);
        req.setAttribute("phases", KaoyanCalendarService.PHASES);
        req.setAttribute("today", LocalDate.now().toString());

        req.getRequestDispatcher("/calendar.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        HttpSession session = req.getSession();
        User currentUser = (User) session.getAttribute("user");
        if (currentUser == null) {
            resp.sendRedirect(req.getContextPath() + "/user?action=login");
            return;
        }
        int userId = currentUser.getId();

        String action = req.getParameter("action");
        if ("setYear".equals(action)) {
            // 切换考试年份：仅允许 27 或 28 考研
            int year = parseInt(req.getParameter("examYear"), 0);
            if (year == 27 || year == 28) {
                session.setAttribute("examYear", year);
            }
        } else if ("toggle".equals(action)) {
            String key = trim(req.getParameter("eventKey"));
            String title = trim(req.getParameter("title"));
            int checked = "1".equals(req.getParameter("checked")) ? 1 : 0;
            if (!key.isEmpty()) {
                eventDAO.upsertChecked(userId, key, title, checked);
            }
        } else if ("note".equals(action)) {
            String key = trim(req.getParameter("eventKey"));
            String note = trim(req.getParameter("note"));
            if (!key.isEmpty()) {
                eventDAO.setNote(userId, key, note);
            }
        } else if ("addCustom".equals(action)) {
            String title = trim(req.getParameter("title"));
            String date = trim(req.getParameter("eventDate"));
            if (!title.isEmpty()) {
                eventDAO.createCustom(userId, title, date);
            }
        } else if ("deleteCustom".equals(action)) {
            int id = parseInt(req.getParameter("id"), -1);
            if (id > 0) {
                eventDAO.deleteCustom(userId, id);
            }
        }
        resp.sendRedirect(req.getContextPath() + "/calendar");
    }

    /**
     * 考试年份（仅 27 或 28）：
     *   1) 用户在日历页手动切换的年份（存 session）
     *   2) 激活目标的考试日期年份（如 2027 / 2028）
     *   3) 默认 27 考研（26 考研已经结束，不再自动推导）
     */
    private int resolveExamYear(HttpServletRequest req, LearningGoal goal) {
        HttpSession session = req.getSession(false);
        if (session != null) {
            Object saved = session.getAttribute("examYear");
            if (saved instanceof Integer) {
                int v = (Integer) saved;
                if (v == 27 || v == 28) return v;
            }
        }
        if (goal != null && goal.getTargetDate() != null && goal.getTargetDate().length() >= 4) {
            try {
                int y = Integer.parseInt(goal.getTargetDate().substring(0, 4));
                if (y >= 2000) y -= 2000;   // 统一为两位数（27/28）
                if (y == 27 || y == 28) return y;
            } catch (NumberFormatException ignored) {}
        }
        return 27;
    }

    private String dayOfWeekCn(LocalDate d) {
        switch (d.getDayOfWeek()) {
            case SATURDAY: return "周六";
            case SUNDAY:   return "周日";
            default:       return "";
        }
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return def;
        }
    }
}
