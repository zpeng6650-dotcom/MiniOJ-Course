package com.qiuxin.oj.course;

import com.qiuxin.oj.judge.JavaJudgeExecutor;
import com.qiuxin.oj.judge.JudgeProperties;
import com.qiuxin.oj.judge.sandbox.DockerSandboxExecutor;
import com.qiuxin.oj.judge.sandbox.SandboxProperties;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.sql.DriverManager;
import java.sql.SQLException;

@WebListener
public final class Application implements ServletContextListener {
    private JudgeWorker worker;
    private Database database;

    @Override
    public void contextInitialized(ServletContextEvent event) {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            database = new Database(setting("MINIOJ_DB_URL",
                    "jdbc:mysql://127.0.0.1:3306/minioj_course"), setting("MINIOJ_DB_USER", "minioj_course"),
                    setting("MINIOJ_DB_PASSWORD", ""));
            Accounts accounts = new Accounts(database);
            Problems problems = new Problems(database);
            Submissions submissions = new Submissions(database);
            Fixtures.seed(accounts, problems, setting("MINIOJ_DEMO_PASSWORD", ""));
            submissions.requeueInterrupted();
            event.getServletContext().setAttribute(Services.class.getName(), new Services(accounts, problems, submissions));

            SandboxProperties sandbox = new SandboxProperties();
            sandbox.setDockerBinary(setting("MINIOJ_DOCKER_BINARY", "docker"));
            sandbox.setImage(setting("MINIOJ_JUDGE_IMAGE", "eclipse-temurin:17-jdk"));
            JudgeProperties judge = new JudgeProperties();
            judge.setWorkDir(setting("MINIOJ_JUDGE_WORKDIR", null));
            worker = new JudgeWorker(problems, submissions, new JavaJudgeExecutor(judge, new DockerSandboxExecutor(sandbox)));
            worker.start();
        } catch (ReflectiveOperationException | SQLException exception) {
            throw new IllegalStateException("MiniOJ 启动失败，请核对 MySQL 连接、驱动与初始化脚本", exception);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        if (worker != null) {
            worker.close();
        }
        if (database != null) {
            database.close();
        }
        DriverManager.drivers()
                .filter(driver -> driver.getClass().getClassLoader() == getClass().getClassLoader())
                .forEach(driver -> {
                    try {
                        DriverManager.deregisterDriver(driver);
                    } catch (SQLException exception) {
                        event.getServletContext().log("清理 JDBC 驱动失败", exception);
                    }
                });
    }

    static Services services(ServletContext context) {
        return (Services) context.getAttribute(Services.class.getName());
    }

    private static String setting(String name, String fallback) {
        String value = System.getenv(name);
        return value == null ? System.getProperty(name, fallback) : value;
    }

    record Services(Accounts accounts, Problems problems, Submissions submissions) {}
}
