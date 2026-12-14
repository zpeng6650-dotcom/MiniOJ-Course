package com.qiuxin.oj.course;

import com.qiuxin.oj.course.Models.PendingSubmission;
import com.qiuxin.oj.judge.JudgeExecutor;
import com.qiuxin.oj.judge.JudgeOutcome;

import java.sql.SQLException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

final class JudgeWorker implements AutoCloseable {
    private static final System.Logger LOG = System.getLogger(JudgeWorker.class.getName());
    private final Problems problems;
    private final Submissions submissions;
    private final JudgeExecutor judge;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(
            runnable -> new Thread(runnable, "minioj-judge"));

    private PendingSubmission current;
    private JudgeOutcome outcome;

    JudgeWorker(Problems problems, Submissions submissions, JudgeExecutor judge) {
        this.problems = problems;
        this.submissions = submissions;
        this.judge = judge;
    }

    void start() {
        executor.scheduleWithFixedDelay(this::tick, 0, 500, TimeUnit.MILLISECONDS);
    }

    private void tick() {
        try {
            if (current == null) {
                current = submissions.claim();
                if (current == null) {
                    return;
                }
                outcome = evaluate(current);
            }
            if (outcome == null) {
                submissions.fail(current.id());
            } else {
                submissions.complete(current.id(), outcome);
            }
            current = null;
            outcome = null;
        } catch (SQLException exception) {
            LOG.log(System.Logger.Level.WARNING, "暂时无法读取或保存判题状态", exception);
        }
    }

    private JudgeOutcome evaluate(PendingSubmission submission) {
        try {
            var problem = problems.find(submission.problemId());
            var cases = problems.cases(submission.problemId());
            if (problem == null || cases.isEmpty()) {
                throw new IllegalStateException("判题缺少题目或用例");
            }
            return judge.execute(submission.sourceCode(), problem, cases);
        } catch (Exception exception) {
            LOG.log(System.Logger.Level.WARNING, "判题环境处理失败，提交编号 " + submission.id(), exception);
            return null;
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
        try {
            executor.awaitTermination(8, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
