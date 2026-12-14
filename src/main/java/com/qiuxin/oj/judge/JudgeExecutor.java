package com.qiuxin.oj.judge;


import com.qiuxin.oj.course.Models.Problem;
import com.qiuxin.oj.course.Models.TestCase;

import java.util.List;

// 判题能力的边界。JUDGE-01 会换成真实编译 + 运行实现，Worker 不用改。
public interface JudgeExecutor {
    JudgeOutcome execute(String sourceCode, Problem problem, List<TestCase> testCases) throws Exception;
}
