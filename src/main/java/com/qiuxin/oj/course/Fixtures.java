package com.qiuxin.oj.course;

import java.sql.SQLException;
import java.util.List;

import com.qiuxin.oj.course.Models.Role;
import com.qiuxin.oj.course.Models.TestCase;

final class Fixtures {
    private Fixtures() {}

    static void seed(Accounts accounts, Problems problems, String password) throws SQLException {
        if (password == null || password.isBlank()) {
            return;
        }
        if (password.length() < 12 || password.length() > 128) {
            throw new IllegalArgumentException("MINIOJ_DEMO_PASSWORD 必须包含 12 到 128 个字符");
        }
        accounts.ensure("student", password, Role.STUDENT);
        accounts.ensure("student2", password, Role.STUDENT);
        long author = accounts.ensure("author", password, Role.AUTHOR);
        long reviewer = accounts.ensure("reviewer", password, Role.REVIEWER);
        problems.seed(author, reviewer, "两数之和",
                "读取两个整数 a、b，输出它们的和。\n\n输入示例\n2 3\n\n输出示例\n5",
                List.of(new TestCase(1, "2 3\n", "5\n"), new TestCase(2, "-2 3\n", "1\n")));
    }
}
