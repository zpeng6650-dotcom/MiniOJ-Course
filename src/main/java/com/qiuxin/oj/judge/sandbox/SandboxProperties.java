package com.qiuxin.oj.judge.sandbox;


public class SandboxProperties {

    private String image = "eclipse-temurin:17-jdk";
    private String dockerBinary = "docker";
    private double cpus = 1.0;
    private int pidsLimit = 64;
    private int tmpfsSizeMb = 16;
    // 容器内存 = 题目内存 + 这个余量，给元空间/线程栈/JIT 留空间
    private int memoryOverheadMb = 128;

    public String getImage() {
        return image;
    }

    public void setImage(String image) {
        this.image = image;
    }

    public String getDockerBinary() {
        return dockerBinary;
    }

    public void setDockerBinary(String dockerBinary) {
        this.dockerBinary = dockerBinary;
    }

    public double getCpus() {
        return cpus;
    }

    public void setCpus(double cpus) {
        this.cpus = cpus;
    }

    public int getPidsLimit() {
        return pidsLimit;
    }

    public void setPidsLimit(int pidsLimit) {
        this.pidsLimit = pidsLimit;
    }

    public int getTmpfsSizeMb() {
        return tmpfsSizeMb;
    }

    public void setTmpfsSizeMb(int tmpfsSizeMb) {
        this.tmpfsSizeMb = tmpfsSizeMb;
    }

    public int getMemoryOverheadMb() {
        return memoryOverheadMb;
    }

    public void setMemoryOverheadMb(int memoryOverheadMb) {
        this.memoryOverheadMb = memoryOverheadMb;
    }
}
