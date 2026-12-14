package com.qiuxin.oj.judge.sandbox;
/*
 * 执行边界：判题器只依赖这个接口，不认识 ProcessBuilder，也不认识 docker。
 * 实现可以是本机进程（local），也可以是容器（docker）。
 */
public interface SandboxExecutor {
    ExecResult run(ExecRequest request) throws Exception;
}
