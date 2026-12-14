<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false"
    import="java.util.List,com.qiuxin.oj.course.Models.*,com.qiuxin.oj.course.Presentation" %>
<%
    String base = request.getContextPath();
    String view = (String) request.getAttribute("view");
    String title = (String) request.getAttribute("title");
    String csrf = Presentation.html(request.getAttribute("csrf"));
    User user = (User) request.getAttribute("user");
    Problem problem = (Problem) request.getAttribute("problem");
    Submission submission = (Submission) request.getAttribute("submission");
    List<TestCase> cases = (List<TestCase>) request.getAttribute("cases");
    if (cases == null) cases = List.of(new TestCase(1, "", ""));
    boolean canEdit = problem == null || problem.status() == ProblemStatus.DRAFT
            || problem.status() == ProblemStatus.REJECTED;
    boolean pendingSubmission = submission != null && submission.result() == null;
%>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><%=Presentation.html(title)%> · MiniOJ</title>
    <link rel="stylesheet" href="<%=base%>/assets/style.css">
    <script src="<%=base%>/assets/app.js" defer></script>
</head>
<body>
<header class="site-header">
    <div class="header-inner">
        <a class="brand" href="<%=base%>/problems">Mini<span>OJ</span></a>
        <% if (user != null) { %>
        <nav aria-label="主导航">
            <a href="<%=base%>/problems" <%=view.equals("problems") || view.equals("problem") ? "aria-current='page'" : ""%>>题库</a>
            <% if (user.role() == Role.STUDENT) { %><a href="<%=base%>/submissions" <%=view.startsWith("submission") ? "aria-current='page'" : ""%>>我的提交</a><% } %>
            <% if (user.role() == Role.AUTHOR) { %><a href="<%=base%>/author" <%=view.equals("author") || view.equals("edit") ? "aria-current='page'" : ""%>>出题工作台</a><% } %>
            <% if (user.role() == Role.REVIEWER) { %><a href="<%=base%>/review" <%=view.startsWith("review") ? "aria-current='page'" : ""%>>审核工作台</a><% } %>
        </nav>
        <div class="account">
            <span><%=Presentation.html(user.username())%></span>
            <form action="<%=base%>/logout" method="post">
                <input type="hidden" name="csrf" value="<%=csrf%>">
                <button class="quiet" type="submit">退出</button>
            </form>
        </div>
        <% } %>
    </div>
</header>
<main class="shell <%=view.equals("login") ? "login-shell" : ""%>">
    <% if (request.getAttribute("flash") != null) { %>
        <p class="notice success" role="status"><%=Presentation.html(request.getAttribute("flash"))%></p>
    <% } %>
    <% if (view.equals("login")) { %>
    <section class="login-panel">
        <h1>登录 MiniOJ</h1>
        <p class="intro">在线编程练习与题目审核</p>
        <% if (request.getAttribute("message") != null) { %><p class="notice warning" role="alert"><%=Presentation.html(request.getAttribute("message"))%></p><% } %>
        <form action="<%=base%>/login" method="post" class="form-stack">
            <input type="hidden" name="csrf" value="<%=csrf%>">
            <label>用户名<input name="username" required maxlength="32" autocomplete="username" autofocus></label>
            <label>密码<input name="password" type="password" required maxlength="128" autocomplete="current-password"></label>
            <button type="submit">登录</button>
        </form>
    </section>
    <% } else if (view.equals("problems")) { %>
    <div class="page-heading">
        <div><h1>题库</h1><p class="intro">浏览已审核发布的编程练习。</p></div>
        <form class="search" method="get" action="<%=base%>/problems" role="search">
            <input type="search" name="q" aria-label="搜索题目" value="<%=Presentation.html(request.getAttribute("q"))%>" maxlength="120" placeholder="搜索题名">
            <button type="submit">搜索</button>
        </form>
    </div>
    <% List<Problem> rows = (List<Problem>) request.getAttribute("rows"); %>
    <section class="panel table-wrap">
        <table><thead><tr><th>编号</th><th>题目</th><th>难度</th><th>时限</th><th>内存</th></tr></thead>
        <tbody>
        <% for (Problem item : rows) { %>
        <tr><td class="mono">#<%=item.id()%></td><td><a class="table-link" href="<%=base%>/problem?id=<%=item.id()%>"><%=Presentation.html(item.title())%></a></td>
            <td><span class="status difficulty-<%=item.difficulty()%>"><%=Presentation.difficulty(item.difficulty())%></span></td>
            <td><%=item.timeLimitMs()%> ms</td><td><%=item.memoryLimitKb()/1024%> MB</td></tr>
        <% } %>
        <% if (rows.isEmpty()) { %><tr><td colspan="5" class="empty">没有匹配的题目。</td></tr><% } %>
        </tbody></table>
    </section>
    <% } else if (view.equals("problem")) { %>
    <a class="back" href="<%=base%>/problems">← 返回题库</a>
    <h1><%=Presentation.html(problem.title())%></h1>
    <div class="meta"><span class="mono">#<%=problem.id()%></span><span class="status difficulty-<%=problem.difficulty()%>"><%=Presentation.difficulty(problem.difficulty())%></span><span>时限 <%=problem.timeLimitMs()%> ms</span><span>内存 <%=problem.memoryLimitKb()/1024%> MB</span></div>
    <div class="workspace">
        <section class="panel inset"><h2>题面</h2><p class="preserve"><%=Presentation.html(problem.content())%></p></section>
        <% if (user.role() == Role.STUDENT) { %>
        <section class="panel inset">
            <h2>提交 Java 代码</h2>
            <p class="hint">入口类使用 Main，从标准输入读取并将结果写到标准输出。</p>
            <form class="form-stack" action="<%=base%>/submit" method="post">
                <input type="hidden" name="csrf" value="<%=csrf%>">
                <input type="hidden" name="id" value="<%=problem.id()%>">
                <label>Java 源码<textarea class="code" name="source" rows="12" maxlength="20000" required spellcheck="false" placeholder="public class Main { ... }"></textarea></label>
                <button type="submit">提交判题</button>
            </form>
        </section>
        <% } %>
    </div>
    <% } else if (view.equals("author") || view.equals("reviews")) { %>
    <% boolean authorView = view.equals("author"); List<Problem> rows = (List<Problem>) request.getAttribute("problems"); %>
    <div class="page-heading">
        <div><h1><%=Presentation.html(title)%></h1><p class="intro"><%=authorView ? "新建题目、管理用例并跟进审核。" : "检查题面和用例，通过后题目进入学生题库。"%></p></div>
        <% if (authorView) { %><a class="button" href="<%=base%>/author/edit">新建题目</a><% } %>
    </div>
    <section class="panel table-wrap">
        <table><thead><tr><th>编号</th><th>题目</th><th>状态</th><th>审核意见</th><th>操作</th></tr></thead><tbody>
        <% for (Problem item : rows) { %>
        <tr><td class="mono">#<%=item.id()%></td><td><%=Presentation.html(item.title())%></td>
            <td><span class="status s-<%=item.status()%>"><%=Presentation.state(item.status())%></span></td>
            <td><%=item.reviewNote() == null ? "—" : Presentation.html(item.reviewNote())%></td>
            <td><a class="table-link" href="<%=base%><%=authorView ? "/author/edit" : "/review/detail"%>?id=<%=item.id()%>"><%=!authorView && item.status() == ProblemStatus.PENDING ? "审核" : "查看"%></a></td></tr>
        <% } %>
        <% if (rows.isEmpty()) { %><tr><td colspan="5" class="empty">暂无题目。</td></tr><% } %>
        </tbody></table>
    </section>
    <% } else if (view.equals("edit") || view.equals("review")) { %>
    <%
        boolean editing = view.equals("edit");
        String back = editing ? "/author" : "/review";
    %>
    <a class="back" href="<%=base%><%=back%>">← 返回工作台</a>
    <div class="page-heading"><div><h1><%=problem == null ? "新建题目" : Presentation.html(problem.title())%></h1>
    <% if (problem != null) { %><div class="meta"><span class="mono">#<%=problem.id()%></span><span class="status s-<%=problem.status()%>"><%=Presentation.state(problem.status())%></span>
        <% if (problem.reviewer() != null) { %><span>审核员 <%=Presentation.html(problem.reviewer())%></span><span><%=Presentation.html(problem.reviewedAt().toString().replace("T"," "))%></span><% } %>
    </div><% } %></div></div>
    <% if (problem != null && problem.reviewNote() != null) { %>
        <p class="notice <%=problem.status() == ProblemStatus.REJECTED ? "warning" : "success"%>">审核意见　<%=Presentation.html(problem.reviewNote())%></p>
    <% } %>
    <% if (editing && canEdit) { %>
    <form class="panel inset form-stack" action="<%=base%>/author/save" method="post">
        <input type="hidden" name="csrf" value="<%=csrf%>">
        <% if (problem != null) { %><input type="hidden" name="id" value="<%=problem.id()%>"><% } %>
        <label>题目名称<input name="title" required maxlength="120" value="<%=problem == null ? "" : Presentation.html(problem.title())%>"></label>
        <label>题面<textarea name="content" rows="5" required maxlength="6000" placeholder="写明题意、输入、输出和样例"><%=problem == null ? "" : Presentation.html(problem.content())%></textarea></label>
        <div class="form-grid">
            <label>难度<select name="difficulty"><% for(int n=1; n<=3; n++) { %><option value="<%=n%>" <%=problem != null && problem.difficulty() == n ? "selected" : ""%>><%=Presentation.difficulty(n)%></option><% } %></select></label>
            <label>时限（ms）<input type="number" name="time" min="1000" max="10000" required value="<%=problem == null ? 3000 : problem.timeLimitMs()%>"></label>
            <label>内存（MB）<input type="number" name="memory" min="32" max="256" required value="<%=problem == null ? 64 : problem.memoryLimitKb()/1024%>"></label>
        </div>
        <h2>测试用例</h2>
        <div id="cases">
            <% for (TestCase item : cases) { %>
            <div class="case-row"><label>标准输入<textarea name="input" rows="2" maxlength="1000"><%=Presentation.html(item.inputData())%></textarea></label>
                <label>预期输出<textarea name="expected" rows="2" maxlength="1000"><%=Presentation.html(item.expectedOutput())%></textarea></label>
                <button type="button" class="quiet" data-remove-case>移除</button></div>
            <% } %>
        </div>
        <template id="case-template"><div class="case-row"><label>标准输入<textarea name="input" rows="2" maxlength="1000"></textarea></label>
            <label>预期输出<textarea name="expected" rows="2" maxlength="1000"></textarea></label>
            <button type="button" class="quiet" data-remove-case>移除</button></div></template>
        <div class="actions"><button class="quiet" id="add-case" type="button">添加用例</button><button type="submit">保存题目</button></div>
    </form>
    <% if (problem != null) { %>
    <form action="<%=base%>/author/send" method="post" class="actions separated">
        <input type="hidden" name="csrf" value="<%=csrf%>"><input type="hidden" name="id" value="<%=problem.id()%>">
        <button type="submit">将已保存版本送审</button>
    </form>
    <% } %>
    <% } else { %>
    <div class="workspace">
        <section class="panel inset"><h2>题面</h2><p class="preserve"><%=Presentation.html(problem.content())%></p>
        <div class="meta"><span><%=Presentation.difficulty(problem.difficulty())%></span><span><%=problem.timeLimitMs()%> ms</span><span><%=problem.memoryLimitKb()/1024%> MB</span></div></section>
        <section class="panel inset"><h2>测试用例</h2>
            <% for (TestCase item : cases) { %>
            <div class="sample"><h3>用例 <%=item.orderNo()%></h3>
                <div><div><span>输入</span><pre><%=Presentation.html(item.inputData())%></pre></div><div><span>输出</span><pre><%=Presentation.html(item.expectedOutput())%></pre></div></div>
            </div>
            <% } %>
        </section>
    </div>
    <% if (!editing && problem.status() == ProblemStatus.PENDING) { %>
    <form class="panel inset form-stack separated" action="<%=base%>/review/decide" method="post" id="review-form">
        <input type="hidden" name="csrf" value="<%=csrf%>"><input type="hidden" name="id" value="<%=problem.id()%>">
        <label>审核意见<textarea name="reason" rows="3" maxlength="500" placeholder="驳回时必须填写具体原因"></textarea></label>
        <div class="actions"><button class="quiet reject" type="submit" name="decision" value="reject">驳回</button>
            <button type="submit" name="decision" value="approve" formnovalidate>通过并发布</button></div>
    </form>
    <% } %>
    <% } %>
    <% } else if (view.equals("submissions")) { %>
    <h1>我的提交</h1><p class="intro">查看个人提交和判题结果。</p>
    <% List<Submission> rows = (List<Submission>) request.getAttribute("rows"); %>
    <section class="panel table-wrap">
        <table><thead><tr><th>提交</th><th>题目</th><th>结果</th><th>耗时</th><th>提交时间</th></tr></thead><tbody>
        <% for (Submission item : rows) { %>
        <tr><td><a class="table-link mono" href="<%=base%>/submission?id=<%=item.id()%>">#<%=item.id()%></a></td>
            <td><%=Presentation.html(item.title())%></td><td><span class="status result-<%=Presentation.html(item.result())%>"><%=Presentation.verdict(item)%></span></td>
            <td><%=item.timeMs() == null ? "—" : item.timeMs() + " ms"%></td><td><%=Presentation.html(item.createdAt().toString().replace("T"," "))%></td></tr>
        <% } %>
        <% if (rows.isEmpty()) { %><tr><td colspan="5" class="empty">还没有判题提交。</td></tr><% } %>
        </tbody></table>
    </section>
    <% } else if (view.equals("submission")) { %>
    <a class="back" href="<%=base%>/submissions">← 返回我的提交</a>
    <h1>提交 #<%=submission.id()%></h1>
    <p class="intro"><a class="table-link" href="<%=base%>/problem?id=<%=submission.problemId()%>"><%=Presentation.html(submission.title())%></a>　Java 17</p>
    <div class="workspace" <%=pendingSubmission ? "data-refresh-submission" : ""%>>
        <section class="panel inset"><h2>判题结果</h2><p><span class="status result-<%=Presentation.html(submission.result())%>"><%=Presentation.verdict(submission)%></span></p>
            <% if (pendingSubmission) { %><p class="hint" role="status">正在等待判题，页面会自动更新。</p><% } %>
            <% if (submission.failedCase() != null) { %><p>首个失败用例　<%=submission.failedCase()%></p><% } %>
            <% if (submission.timeMs() != null) { %><p>用例耗时　<%=submission.timeMs()%> ms</p><% } %>
            <% if (submission.feedback() != null) { %><p class="hint"><%=Presentation.html(submission.feedback())%></p><% } %>
        </section>
        <section class="panel inset"><h2>提交源码</h2><pre class="source"><%=Presentation.html(submission.sourceCode())%></pre></section>
    </div>
    <% } else { %>
    <section class="panel inset error-panel"><h1>操作提示</h1>
        <p class="notice warning" role="alert"><%=Presentation.html(request.getAttribute("message"))%></p>
        <a class="button" href="<%=base%><%=user == null ? "/login" : "/problems"%>"><%=user == null ? "返回登录" : "返回题库"%></a>
    </section>
    <% } %>
    <% if (view.equals("problems") || view.equals("submissions")) {
        int currentPage = (Integer) request.getAttribute("pageNum");
        boolean nextPage = Boolean.TRUE.equals(request.getAttribute("nextPage"));
        String pageUrl = base + (view.equals("problems") ? "/problems?q=" + request.getAttribute("qEncoded") + "&amp;" : "/submissions?");
        if (currentPage > 1 || nextPage) {
    %>
    <nav class="pagination" aria-label="分页">
        <% if (currentPage > 1) { %><a href="<%=pageUrl%>page=<%=currentPage-1%>">上一页</a><% } %>
        <span>第 <%=currentPage%> 页</span>
        <% if (nextPage && currentPage < 10000) { %><a href="<%=pageUrl%>page=<%=currentPage+1%>">下一页</a><% } %>
    </nav>
    <% }} %>
</main>
</body>
</html>
