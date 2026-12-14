package com.qiuxin.oj.judge;


public class JudgeProperties {

    private long compileTimeoutMs = 10_000;
    private int outputLimitBytes = 65536;

    // 为空时用系统临时目录；测试里指向 @TempDir，方便断言目录被清理干净。
    private String workDir;

    private int storeLimitChars = 2_000;

    public int getStoreLimitChars() {
        return storeLimitChars;
    }

    public void setStoreLimitChars(int storeLimitChars) {
        this.storeLimitChars = storeLimitChars;
    }

    public long getCompileTimeoutMs() {
        return compileTimeoutMs;
    }

    public void setCompileTimeoutMs(long compileTimeoutMs) {
        this.compileTimeoutMs = compileTimeoutMs;
    }

    public int getOutputLimitBytes() {
        return outputLimitBytes;
    }

    public String getWorkDir() {
        return workDir;
    }

    public void setWorkDir(String workDir) {
        this.workDir = workDir;
    }

    public void setOutputLimitBytes(int outputLimitBytes) {
        this.outputLimitBytes = outputLimitBytes;


    }
}
