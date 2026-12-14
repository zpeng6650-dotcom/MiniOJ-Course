package com.qiuxin.oj.course;

import com.qiuxin.oj.course.Models.ProblemStatus;
import com.qiuxin.oj.course.Models.Submission;

public final class Presentation {
    private Presentation() {}

    public static String html(Object value) {
        if (value == null) {
            return "";
        }
        return value.toString().replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    public static String difficulty(int value) {
        return switch (value) {
            case 1 -> "入门";
            case 2 -> "进阶";
            default -> "挑战";
        };
    }

    public static String state(ProblemStatus status) {
        return switch (status) {
            case DRAFT -> "草稿";
            case PENDING -> "待审核";
            case REJECTED -> "已驳回";
            case PUBLISHED -> "已发布";
        };
    }

    public static String verdict(Submission item) {
        if (item.result() == null) {
            return item.status().equals("PENDING") ? "待判题" : "判题中";
        }
        return switch (item.result()) {
            case "AC" -> "通过（AC）";
            case "WA" -> "答案错误（WA）";
            case "CE" -> "编译错误（CE）";
            case "RE" -> "运行错误（RE）";
            case "TLE" -> "运行超时（TLE）";
            default -> "系统错误（SE）";
        };
    }
}
