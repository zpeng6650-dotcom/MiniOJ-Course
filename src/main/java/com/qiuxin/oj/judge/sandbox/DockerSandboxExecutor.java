package com.qiuxin.oj.judge.sandbox;


import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/*
 * Docker 沙箱：每次执行起一个一次性容器。
 * 隔离手段：无网络、内存/CPU/PID 上限、只读根、只挂载本次提交目录。
 * 注意：杀 docker CLI 不会杀容器，超时必须 docker kill <name>。
 */
public class DockerSandboxExecutor implements SandboxExecutor {

    private static final System.Logger LOG = System.getLogger(DockerSandboxExecutor.class.getName());

    private final SandboxProperties properties;

    public DockerSandboxExecutor(SandboxProperties properties) {
        this.properties = properties;
    }

    @Override
    public ExecResult run(ExecRequest request) throws Exception {
        String containerName = "oj-sandbox-" + UUID.randomUUID().toString().substring(0,8);
        ProcessBuilder builder = new ProcessBuilder(buildCommand(containerName, request));
        Process process = builder.start();

        AtomicReference<CapturedOutput> stdout = new AtomicReference<>(new CapturedOutput("", false));
        AtomicReference<CapturedOutput> stderr = new AtomicReference<>(new CapturedOutput("", false));
        Thread outputReader = readAsync(process.getInputStream(), request.outputLimitBytes(), stdout, "judge-stdout");
        Thread errorReader = readAsync(process.getErrorStream(), request.outputLimitBytes(), stderr, "judge-stderr");

        try (OutputStream input = process.getOutputStream()) {
            input.write(request.stdin() == null ? new byte[0] : request.stdin().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // 容器可能未读取输入就退出。
        }

        boolean finished;
        try {
            finished = process.waitFor(request.timeoutMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            killQuietly(containerName);
            throw new IllegalStateException("等待沙箱进程被中断", e);
        }

        if (!finished) {
            // 关键：杀容器，而不是只杀 docker 客户端
            killQuietly(containerName);
            try {
                process.waitFor(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        try {
            outputReader.join(2_000);
            errorReader.join(2_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        int exitCode = finished ? process.exitValue() : -1;

        // 125 是 docker run 自己失败（镜像不存在、参数不合法），不是用户代码的 CE/RE
        if (finished && exitCode == 125) {
            throw new IllegalStateException("Docker 沙箱启动失败：" + stderr.get().text());
        }
        CapturedOutput captured = stdout.get();
        return new ExecResult(exitCode, !finished, captured.text(), stderr.get().text(), captured.truncated());
    }

    /*
     * 包级可见：单元测试直接调它，不需要真的起容器。
     */
    List<String> buildCommand(String containerName, ExecRequest request) {
        long memoryMb = request.memoryLimitKb() / 1024L + properties.getMemoryOverheadMb();

        String mountMode = request.command().get(0).equals("javac") ? "" : ",readonly";

        List<String> command = new ArrayList<>(List.of(
                properties.getDockerBinary(), "run", "--rm", "-i",
                "--name", containerName,
                "--network", "none",
                "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
                "--memory", memoryMb + "m",
                "--memory-swap", memoryMb + "m",
                "--cpus", String.valueOf(properties.getCpus()),
                "--pids-limit", String.valueOf(properties.getPidsLimit()),
                "--read-only",
                "--tmpfs", "/tmp:rw,size=" + properties.getTmpfsSizeMb() + "m",
                "--pull", "never",
                // 用 --mount 而不是 -v：Windows 盘符里的冒号不会和分隔符冲突
                "--mount", "type=bind,source=" + request.workDir().toAbsolutePath() + ",target=/box" + mountMode,
                "-w", "/box",
                properties.getImage()
        ));
        // 镜像名之后才是容器里真正执行的命令
        command.addAll(request.command());
        return command;
    }

    private void killQuietly(String containerName) {
        dockerQuietly("kill", containerName);
    }

    private void dockerQuietly(String... args) {
        List<String> command = new ArrayList<>();
        command.add(properties.getDockerBinary());
        command.addAll(List.of(args));

        try {
            Process process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start();
            process.waitFor(3, TimeUnit.SECONDS);
        } catch (Exception e) {
            // 容器可能已经退出并被 --rm 删除，这里失败不影响判题结果
            LOG.log(System.Logger.Level.DEBUG, "停止沙箱容器失败", e);
        }
    }


    private Thread readAsync(InputStream input, int limit, AtomicReference<CapturedOutput> result, String name) {
        Thread reader = new Thread(() -> result.set(readLimited(input, limit)), name);
        reader.setDaemon(true);
        reader.start();
        return reader;
    }

    private CapturedOutput readLimited(InputStream input, int limit) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        boolean truncated = false;

        try {
            int read;
            while ((read = input.read(chunk)) != -1) {
                int remain = limit - buffer.size();
                truncated |= read > remain;
                if (remain > 0) {
                    buffer.write(chunk, 0, Math.min(remain, read));
                }
            }
        } catch (IOException ignored) {
            // 容器被杀时管道关闭，属于预期情况
        }
        return new CapturedOutput(buffer.toString(StandardCharsets.UTF_8), truncated);
    }

    private record CapturedOutput(String text, boolean truncated) {}
}
