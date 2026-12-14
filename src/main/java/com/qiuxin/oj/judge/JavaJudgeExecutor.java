package com.qiuxin.oj.judge;


import com.qiuxin.oj.judge.sandbox.ExecRequest;
import com.qiuxin.oj.judge.sandbox.ExecResult;
import com.qiuxin.oj.judge.sandbox.SandboxExecutor;
import com.qiuxin.oj.course.Models.Problem;
import com.qiuxin.oj.course.Models.TestCase;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;



/*
 * 真实判题执行器：一次提交对应一个临时目录。
 * 固定流程是 编译 -> 逐用例运行 -> 比较输出 -> 清理目录。
 * 判题结论（AC/WA/CE/RE/TLE）通过返回值给出；只有环境级故障才抛异常。
 */

public class JavaJudgeExecutor implements JudgeExecutor{

    private static final System.Logger LOG = System.getLogger(JavaJudgeExecutor.class.getName());

    private final JudgeProperties properties;
    private final SandboxExecutor sandbox;

    public JavaJudgeExecutor(JudgeProperties properties, SandboxExecutor sandbox) {
        this.properties = properties;
        this.sandbox = sandbox;
    }

    /*
     * 判题入口。process() 已经保证题目和用例都加载成功、用例非空。
     * 返回 null 字段的含义：AC 时没有失败用例，CE 时没有标准输出可比较。
     */
    @Override
    public JudgeOutcome execute(String sourceCode, Problem problem, List<TestCase> testCases) throws Exception {
        int storeLimit = properties.getStoreLimitChars();
        Path workDir = null;
        try {
            // 1. 每个提交一个独立目录，避免并发提交互相覆盖 Main.java
            workDir = createWorkDir();
            Path sourceFile = workDir.resolve("Main.java");
            Files.writeString(sourceFile,sourceCode, StandardCharsets.UTF_8);

            //2.先编译。编译不通过没必要运行，直接返回CE和编译日志
            ExecResult compile = sandbox.run(new ExecRequest(
                    List.of("javac", "-encoding", "UTF-8", "-d", ".", "Main.java"),
                    "",
                    properties.getCompileTimeoutMs(),
                    properties.getOutputLimitBytes(),
                    workDir,
                    256 * 1024
                    //256 * 1024` 是编译阶段的内存基准（256MB），
                    // 不是题目内存：javac 比运行更吃内存。运行阶段才传 `problem.memoryLimitKb()`。
            ));


            //编译超时宁可报CE，也不要让worker无限等待
            if(compile.timedOut()){
                return new JudgeOutcome("CE",null,null,"编译超时",0L,0L);
            }

            if(compile.exitCode() != 0){
                return new JudgeOutcome("CE",null,null,
                        JudgeTextPolicy.truncate(compile.stderr(),storeLimit), null,null);
            }

            //3.逐个用例运行。遇到第一个失败立即返回：后面的用例改变不了结论，只会浪费时间
            long maxTimeMs = 0L;
            for(TestCase testCase : testCases){
                long start = System.nanoTime();
               ExecResult execution = sandbox.run(new ExecRequest(
                        List.of(
                                "java",
                                "-Xmx" + problem.memoryLimitKb() + "k",
                                "-Dfile.encoding=UTF-8",
                                "-cp",".",
                                "Main"
                        ),
                        testCase.inputData(),
                        problem.timeLimitMs(),
                        properties.getOutputLimitBytes(),
                        workDir,
                        problem.memoryLimitKb()
                ));
                long elapsedMs = (System.nanoTime() - start)/1_000_000;

                // 沙箱负责在超时后停止容器。
                if(execution.timedOut()){
                    return new JudgeOutcome("TLE",testCase.orderNo(),
                            JudgeTextPolicy.truncate(testCase.expectedOutput(),storeLimit),
                            JudgeTextPolicy.truncate(execution.output(),storeLimit),elapsedMs,null
                    );
                }

                // 非零退出码：异常、OOM、System.exit(1) 都算 RE
                if(execution.exitCode() != 0){
                    return new JudgeOutcome("RE",testCase.orderNo(),
                            JudgeTextPolicy.truncate(testCase.expectedOutput(),storeLimit),
                            JudgeTextPolicy.truncate(execution.output(),storeLimit),elapsedMs,null);
                }

                //输出不一致。比较前只做最小归一化，规则集中在normalize()
                if (execution.outputLimitExceeded() || !JudgeTextPolicy.matches(testCase.expectedOutput(), execution.output())) {
                    return new JudgeOutcome("WA",testCase.orderNo(),
                            JudgeTextPolicy.truncate(testCase.expectedOutput(),storeLimit),
                            JudgeTextPolicy.truncate(execution.output(),storeLimit),elapsedMs,null
                            );
                }
                maxTimeMs = Math.max(maxTimeMs,elapsedMs);
            }

            // 4. 全部用例通过才是 AC；展示耗时取最慢的那个用例，而不是总和
            return new JudgeOutcome("AC", null, null, null, maxTimeMs, null);

        } catch (IOException e) {
            throw new IllegalStateException("判题环境准备失败",e);
        } finally {
            deleteQuietly(workDir);
        }

    }


    // 配置了 workDir（测试里指向 @TempDir）就用它，否则落到系统临时目录。
    private Path createWorkDir() throws IOException {

        String configured = properties.getWorkDir();
        if(configured != null && !configured.isBlank()){
            Path base = Path.of(configured);
            Files.createDirectories(base);
            return Files.createTempDirectory(base, "submit-");
        }
        return Files.createTempDirectory("oj-submit-");
    }

    //递归删除临时目录。清理失败只记日志，不能覆盖真正的判题结果
    private void deleteQuietly(Path dir){
        if(dir == null){
            return;
        }
        try(Stream<Path> paths = Files.walk(dir)){
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    LOG.log(System.Logger.Level.WARNING, "清理临时文件失败 " + path, e);
                }
            });
        }catch (IOException e){
            LOG.log(System.Logger.Level.WARNING, "遍历临时目录失败 " + dir, e);
        }
    }

}
