package com.qiuxin.oj.judge.sandbox;
/*
 * exitCode = -1 且 timedOut = true 表示被超时杀掉，此时没有真实退出码。
 * 它等价于原来的 ProcessResult，只是放到了沙箱边界上。
 */
public record ExecResult(
        int exitCode,
        boolean timedOut,
        String output,
        String stderr,
        boolean outputLimitExceeded
) {
}
