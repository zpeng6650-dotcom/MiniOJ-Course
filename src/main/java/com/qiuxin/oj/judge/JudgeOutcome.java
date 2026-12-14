package com.qiuxin.oj.judge;

// 判题结果。result 取值：AC / WA / CE / RE / TLE。
public record JudgeOutcome(
        String result,
        Integer failedCaseIndex,
        String expectedOutput,
        String actualOutput,
        Long timeUsedMs,
        Long memoryUsedKb
) {
}
