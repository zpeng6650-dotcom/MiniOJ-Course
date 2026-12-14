package com.qiuxin.oj.course;

import com.qiuxin.oj.course.Models.Problem;
import com.qiuxin.oj.course.Models.User;
import com.qiuxin.oj.course.Workflow.Invalid;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;

@WebServlet(urlPatterns = {"", "/login", "/logout", "/problems", "/problem", "/author", "/author/edit",
        "/author/save", "/author/send", "/review", "/review/detail", "/review/decide",
        "/submit", "/submissions", "/submission"})
public final class Web extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        var services = Application.services(getServletContext());
        var problems = services.problems();
        User user = (User) request.getAttribute("user");
        try {
            switch (request.getServletPath()) {
                case "" -> redirect(request, response, "/problems");
                case "/login" -> {
                    if (user == null) {
                        render(request, response, "login", "登录");
                    } else {
                        redirect(request, response, "/problems");
                    }
                }
                case "/problems" -> {
                    String search = Workflow.text(request.getParameter("q"), "搜索词", 120, true).strip();
                    int page = Workflow.page(request);
                    request.setAttribute("q", search);
                    request.setAttribute("qEncoded", URLEncoder.encode(search, StandardCharsets.UTF_8));
                    setPage(request, problems.published(search, page), page);
                    render(request, response, "problems", "题库");
                }
                case "/problem" -> {
                    request.setAttribute("problem", Workflow.published(problems, id(request)));
                    render(request, response, "problem", "题目详情");
                }
                case "/author" -> {
                    request.setAttribute("problems", problems.forAuthor(user.id()));
                    render(request, response, "author", "出题工作台");
                }
                case "/author/edit" -> {
                    if (request.getParameter("id") != null) {
                        Problem problem = Workflow.owned(problems, id(request), user);
                        request.setAttribute("problem", problem);
                        request.setAttribute("cases", problems.cases(problem.id()));
                    }
                    render(request, response, "edit", "题目编辑");
                }
                case "/review" -> {
                    request.setAttribute("problems", problems.forReviewer());
                    render(request, response, "reviews", "审核工作台");
                }
                case "/review/detail" -> {
                    Problem problem = Workflow.reviewable(problems, id(request));
                    request.setAttribute("problem", problem);
                    request.setAttribute("cases", problems.cases(problem.id()));
                    render(request, response, "review", "题目审核");
                }
                case "/submissions" -> {
                    int page = Workflow.page(request);
                    setPage(request, services.submissions().history(user.id(), page), page);
                    render(request, response, "submissions", "我的提交");
                }
                case "/submission" -> {
                    var submission = services.submissions().find(id(request), user.id());
                    if (submission == null) {
                        throw new Invalid(404, "找不到这条提交。");
                    }
                    request.setAttribute("submission", submission);
                    render(request, response, "submission", "提交结果");
                }
                default -> error(request, response, 405, "本页面仅接受表单提交。");
            }
        } catch (Invalid exception) {
            error(request, response, exception.status, exception.getMessage());
        } catch (SQLException exception) {
            databaseError(request, response, exception);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
        var services = Application.services(getServletContext());
        var problems = services.problems();
        User user = (User) request.getAttribute("user");
        try {
            switch (request.getServletPath()) {
                case "/login" -> {
                    String name = Workflow.text(request.getParameter("username"), "用户名", 32, false).strip();
                    String password = Workflow.text(request.getParameter("password"), "密码", 128, false);
                    User authenticated = services.accounts().authenticate(name, password);
                    if (authenticated == null) {
                        response.setStatus(401);
                        request.setAttribute("message", "用户名或密码有误。");
                        render(request, response, "login", "登录");
                        return;
                    }
                    request.changeSessionId();
                    request.getSession().removeAttribute("csrf");
                    request.getSession().setAttribute("user", authenticated);
                    redirect(request, response, switch (authenticated.role()) {
                        case STUDENT -> "/problems";
                        case AUTHOR -> "/author";
                        case REVIEWER -> "/review";
                    });
                }
                case "/logout" -> {
                    request.getSession().invalidate();
                    redirect(request, response, "/login");
                }
                case "/author/save" -> {
                    var input = Workflow.problemInput(request);
                    String value = request.getParameter("id");
                    long problemId;
                    if (value == null || value.isBlank()) {
                        problemId = problems.create(user.id(), input);
                    } else {
                        problemId = Workflow.owned(problems, id(request), user).id();
                        if (!problems.update(problemId, user.id(), input)) {
                            throw new Invalid(409, "题目状态已变化，只有草稿和已驳回题目可以修改。");
                        }
                    }
                    flash(request, "题目与测试用例已保存。");
                    redirect(request, response, "/author/edit?id=" + problemId);
                }
                case "/author/send" -> {
                    long problemId = Workflow.owned(problems, id(request), user).id();
                    if (!problems.submitForReview(problemId, user.id())) {
                        throw new Invalid(409, "该题目无法重复送审，请检查当前状态和用例。");
                    }
                    flash(request, "题目已提交审核。");
                    redirect(request, response, "/author/edit?id=" + problemId);
                }
                case "/review/decide" -> {
                    Problem problem = Workflow.reviewable(problems, id(request));
                    String decision = request.getParameter("decision");
                    if (!"approve".equals(decision) && !"reject".equals(decision)) {
                        throw new Invalid(400, "请选择通过或驳回。");
                    }
                    boolean approved = "approve".equals(decision);
                    String reason = Workflow.text(request.getParameter("reason"), "审核意见", 500, approved).strip();
                    if (!problems.review(problem.id(), user.id(), approved, reason.isEmpty() ? null : reason)) {
                        throw new Invalid(409, "该题目已处理或不再处于待审状态。");
                    }
                    flash(request, approved ? "审核通过，题目已发布。" : "题目已驳回。");
                    redirect(request, response, "/review/detail?id=" + problem.id());
                }
                case "/submit" -> {
                    long problem = id(request);
                    String source = Workflow.source(request.getParameter("source"));
                    Long submission = services.submissions().create(user.id(), problem, source);
                    if (submission == null) {
                        throw new Invalid(404, "题目不存在或尚未发布。");
                    }
                    redirect(request, response, "/submission?id=" + submission);
                }
                default -> error(request, response, 405, "该页面不接受表单提交。");
            }
        } catch (Invalid exception) {
            error(request, response, exception.status, exception.getMessage());
        } catch (SQLException exception) {
            databaseError(request, response, exception);
        }
    }

    private long id(HttpServletRequest request) {
        return Workflow.positive(request.getParameter("id"), "记录编号");
    }

    private static void setPage(HttpServletRequest request, List<?> rows, int page) {
        request.setAttribute("rows", rows.subList(0, Math.min(20, rows.size())));
        request.setAttribute("pageNum", page);
        request.setAttribute("nextPage", rows.size() > 20);
    }

    private static void flash(HttpServletRequest request, String message) {
        request.getSession().setAttribute("flash", message);
    }

    private void databaseError(HttpServletRequest request, HttpServletResponse response, SQLException exception)
            throws IOException, ServletException {
        getServletContext().log("MiniOJ 数据库操作失败", exception);
        error(request, response, 503, "数据库暂时不可用，请稍后重试。");
    }

    static void error(HttpServletRequest request, HttpServletResponse response, int status, String message)
            throws IOException, ServletException {
        response.setStatus(status);
        request.setAttribute("message", message);
        render(request, response, "error", "操作提示");
    }

    static void redirect(HttpServletRequest request, HttpServletResponse response, String target) {
        response.setStatus(HttpServletResponse.SC_SEE_OTHER);
        response.setHeader("Location", request.getContextPath() + target);
    }

    static void render(HttpServletRequest request, HttpServletResponse response, String view, String title)
            throws IOException, ServletException {
        var session = request.getSession(false);
        if (session != null && request.getMethod().equals("GET") && !view.equals("error")) {
            request.setAttribute("flash", session.getAttribute("flash"));
            session.removeAttribute("flash");
        }
        request.setAttribute("view", view);
        request.setAttribute("title", title);
        response.setContentType("text/html;charset=UTF-8");
        request.getRequestDispatcher("/WEB-INF/layout.jsp").forward(request, response);
    }
}
