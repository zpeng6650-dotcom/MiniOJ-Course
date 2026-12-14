package com.qiuxin.oj.course;

import com.qiuxin.oj.course.Models.Role;
import com.qiuxin.oj.course.Models.User;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;

@WebFilter(urlPatterns = "/*", dispatcherTypes = DispatcherType.REQUEST)
public final class AccessFilter implements Filter {
    private static final SecureRandom RANDOM = new SecureRandom();

    @Override
    public void doFilter(ServletRequest raw, ServletResponse rawResponse, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) raw;
        HttpServletResponse response = (HttpServletResponse) rawResponse;
        request.setCharacterEncoding("UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("X-Content-Type-Options", "nosniff");
        String path = request.getServletPath();
        if (path.startsWith("/assets/")) {
            chain.doFilter(request, response);
            return;
        }

        response.setHeader("Cache-Control", "no-store");
        var session = request.getSession(false);
        User user = session == null ? null : (User) session.getAttribute("user");
        if (!path.equals("/login") && user == null) {
            Web.redirect(request, response, "/login");
            return;
        }
        request.setAttribute("user", user);
        Role role = requiredRole(path);
        if (role != null && (user == null || user.role() != role)) {
            Web.error(request, response, 403, "当前身份没有权限访问这个页面。");
            return;
        }

        if (request.getMethod().equals("POST")) {
            String expected = session == null ? null : (String) session.getAttribute("csrf");
            if (expected == null || !expected.equals(request.getParameter("csrf"))) {
                Web.error(request, response, 403, "页面会话已失效，请刷新后重试。");
                return;
            }
        }
        var active = request.getSession();
        String token = (String) active.getAttribute("csrf");
        if (token == null) {
            byte[] bytes = new byte[24];
            RANDOM.nextBytes(bytes);
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            active.setAttribute("csrf", token);
        }
        request.setAttribute("csrf", token);
        chain.doFilter(request, response);
    }

    private static Role requiredRole(String path) {
        if (path.equals("/author") || path.startsWith("/author/")) {
            return Role.AUTHOR;
        }
        if (path.equals("/review") || path.startsWith("/review/")) {
            return Role.REVIEWER;
        }
        if (path.equals("/submit") || path.equals("/submissions") || path.equals("/submission")) {
            return Role.STUDENT;
        }
        return null;
    }
}
