package com.qiuxin.oj.judge.sandbox;

import java.nio.file.Path;
import java.util.List;

/*
 * 一次沙箱执行的完整输入。
 * command 用逻辑命令（javac / java），具体实现决定怎么落到宿主机或容器里。
 * workDir 既是本地实现的进程工作目录，也是容器实现挂到 /box 的宿主目录。
 */
public record ExecRequest(
        List<String> command,
        String stdin,
        long timeoutMs,
        int outputLimitBytes,
        Path workDir,
        int memoryLimitKb
) {
}
