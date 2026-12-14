package com.qiuxin.oj.course;

import com.qiuxin.oj.course.Models.Problem;
import com.qiuxin.oj.course.Models.ProblemStatus;
import com.qiuxin.oj.course.Models.TestCase;
import com.qiuxin.oj.course.Models.User;
import jakarta.servlet.http.HttpServletRequest;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;

final class Workflow {
    private Workflow() {}

    static Problem published(Problems repository, long id) throws SQLException {
        Problem problem = repository.find(id);
        if (problem == null || problem.status() != ProblemStatus.PUBLISHED) {
            throw new Invalid(404, "题目不存在或尚未发布。");
        }
        return problem;
    }

    static Problem owned(Problems repository, long id, User user) throws SQLException {
        Problem problem = repository.find(id);
        if (problem == null || problem.authorId() != user.id()) {
            throw new Invalid(404, "找不到这道题目。");
        }
        return problem;
    }

    static Problem reviewable(Problems repository, long id) throws SQLException {
        Problem problem = repository.find(id);
        if (problem == null || problem.status() == ProblemStatus.DRAFT) {
            throw new Invalid(404, "找不到这道待审或已处理题目。");
        }
        return problem;
    }

    static Problems.ProblemInput problemInput(HttpServletRequest request) {
        String title = text(request.getParameter("title"), "题目名称", 120, false).strip();
        String content = text(request.getParameter("content"), "题面", 6000, false);
        int difficulty = number(request.getParameter("difficulty"), "难度", 1, 3);
        int time = number(request.getParameter("time"), "时限", 1000, 10000);
        int memory = number(request.getParameter("memory"), "内存", 32, 256);
        String[] inputs = request.getParameterValues("input");
        String[] expected = request.getParameterValues("expected");
        if (inputs == null || expected == null || expected.length != inputs.length || inputs.length > 8) {
            throw new Invalid(400, "请提供 1 到 8 组有效的测试用例。");
        }
        var cases = new ArrayList<TestCase>();
        for (int index = 0; index < inputs.length; index++) {
            String input = text(inputs[index], "用例输入", 1000, true);
            String output = text(expected[index], "预期输出", 1000, true);
            cases.add(new TestCase(index + 1, input, output));
        }
        return new Problems.ProblemInput(title, content, difficulty, time, memory * 1024, cases);
    }

    static String source(String source) {
        String value = text(source, "Java 源码", 20_000, false);
        if (value.getBytes(StandardCharsets.UTF_8).length > 60_000) {
            throw new Invalid(400, "Java 源码过长。");
        }
        return value;
    }

    static String text(String value, String label, int max, boolean optional) {
        if (value == null) {
            value = "";
        }
        if (value.length() > max || (!optional && value.isBlank())) {
            throw new Invalid(400, label + "格式无效，请检查是否为空或超过 " + max + " 字符。");
        }
        return value;
    }

    static int number(String value, String label, int min, int max) {
        long number = positive(value, label);
        if (number < min || number > max) {
            throw new Invalid(400, label + "超出允许范围。");
        }
        return (int) number;
    }

    static long positive(String value, String label) {
        try {
            long result = Long.parseLong(value);
            if (result > 0) {
                return result;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new Invalid(400, label + "必须为正整数。");
    }

    static int page(HttpServletRequest request) {
        String value = request.getParameter("page");
        return value == null ? 1 : number(value, "页码", 1, 10_000);
    }

    static final class Invalid extends RuntimeException {
        final int status;

        Invalid(int status, String message) {
            super(message);
            this.status = status;
        }
    }
}
