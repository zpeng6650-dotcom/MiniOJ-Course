"""Run end-to-end tests and measure the deployed MiniOJ course application."""

import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from html import unescape
from http.cookiejar import CookieJar
from http.client import HTTPConnection
import json
import os
from pathlib import Path
import re
import statistics
from threading import Barrier
from time import perf_counter, sleep
from urllib.error import HTTPError
from urllib.parse import urlencode, urlsplit
from urllib.request import HTTPCookieProcessor, HTTPRedirectHandler, Request, build_opener


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class Site:
    def __init__(self, base):
        self.base = base
        self.cookies = CookieJar()
        self.opener = build_opener(NoRedirect(), HTTPCookieProcessor(self.cookies))
        self.csrf = ""

    def call(self, path, fields=None):
        payload = None
        if fields is not None:
            params = {"csrf": self.csrf}
            params.update(fields)
            payload = urlencode(params, doseq=True).encode()
        request = Request(self.base + path, data=payload)
        try:
            response = self.opener.open(request, timeout=15)
        except HTTPError as error:
            response = error
        with response:
            body = response.read().decode("utf-8", errors="replace")
            token = re.search(r'name="csrf" value="([^"]+)"', body)
            if token:
                self.csrf = unescape(token.group(1))
            return response.code, body, response.headers.get("Location", "")

    def login(self, username, password):
        check(self.call("/login"), 200, "登录 MiniOJ")
        response = self.call("/login", {"username": username, "password": password})
        check(response, 303)
        path = response[2].removeprefix(urlsplit(self.base).path)
        check(self.call(path), 200)
        return path

    def cookie_header(self):
        return "; ".join(f"{cookie.name}={cookie.value}" for cookie in self.cookies)


def check(response, status, text=None):
    actual, body, location = response
    if actual != status:
        title = re.search(r"<(?:h1|title)[^>]*>(.*?)</(?:h1|title)>", body, re.S)
        label = unescape(title.group(1)).strip() if title else ""
        raise AssertionError(f"预期 HTTP {status}，实际 HTTP {actual} {label}")
    if text is not None and text not in body:
        raise AssertionError(f"HTTP {actual} 的页面没有预期文本 {text}")
    return location


def load_until_done(student, location):
    path = location.removeprefix(urlsplit(student.base).path)
    for _ in range(36):
        response = student.call(path)
        check(response, 200)
        marks = re.findall(r"result-(AC|WA|CE|RE|TLE|SE)\b", response[1])
        if marks:
            return marks[0]
        sleep(0.7)
    return "超时仍无结果"


def performance(client, base):
    parsed = urlsplit(base)
    path = parsed.path + "/problems"
    cookie = client.cookie_header()
    headers = {"Cookie": cookie}
    samples = []
    for concurrency in (1, 10, 30):
        sample_seconds = 5
        start = Barrier(concurrency + 1)

        def requests():
            connection = HTTPConnection(parsed.hostname, parsed.port, timeout=10)
            latencies = []
            errors = 0
            start.wait()
            try:
                while perf_counter() < deadline:
                    sent = perf_counter()
                    try:
                        connection.request("GET", path, headers=headers)
                        response = connection.getresponse()
                        body = response.read()
                        if response.status != 200 or b"<table>" not in body:
                            errors += 1
                    except OSError:
                        errors += 1
                        connection.close()
                    latencies.append((perf_counter() - sent) * 1000)
                return latencies, errors
            finally:
                connection.close()

        with ThreadPoolExecutor(max_workers=concurrency) as pool:
            futures = [pool.submit(requests) for _ in range(concurrency)]
            before = perf_counter()
            deadline = before + sample_seconds
            start.wait()
            measurements = [future.result() for future in futures]
            elapsed = perf_counter() - before
        values = sorted(item for latencies, _ in measurements for item in latencies)
        errors = sum(error for _, error in measurements)
        samples.append({
            "concurrency": concurrency, "requests": len(values), "seconds": round(elapsed, 2),
            "average_ms": round(statistics.fmean(values), 2),
            "p95_ms": round(values[(95 * len(values) + 99) // 100 - 1], 2),
            "rps": round(len(values) / elapsed, 2),
            "error_percent": round(errors * 100 / len(values), 2),
        })
    return samples


def run(base, password, allow_unavailable):
    author = Site(base)
    reviewer = Site(base)
    student = Site(base)
    second = Site(base)
    anonymous = Site(base)
    results = []
    stamp = datetime.now().strftime("%H%M%S%f")
    title = "练习题：两数求和 " + stamp
    problem = None
    submissions = {}

    def record(name, expected, operation):
        try:
            actual = operation()
            results.append({"case": name, "expected": expected, "actual": actual, "passed": True})
        except AssertionError as error:
            results.append({"case": name, "expected": expected, "actual": str(error), "passed": False})
            raise

    def guest():
        location = check(anonymous.call("/problems"), 303)
        assert location.endswith("/login"), "游客未跳转至登录页"
        return "HTTP 303，跳转登录"

    def login():
        actual = [student.login("student", password), author.login("author", password),
                  reviewer.login("reviewer", password)]
        assert actual == ["/problems", "/author", "/review"], "各角色落地页有误"
        second.login("student2", password)
        return "学生→题库，出题人→出题工作台，审核员→审核工作台"

    def wrong_login():
        check(anonymous.call("/login"), 200)
        check(anonymous.call("/login", {"username": "student", "password": "incorrect-fixture-value"}),
              401, "用户名或密码有误")
        return "HTTP 401，显示登录失败"

    def create():
        nonlocal problem
        location = check(author.call("/author/save", {
            "title": title, "content": "读取并输出两个整数的和。\n\n输入样例\n2 3\n\n输出样例\n5",
            "difficulty": "1", "time": "3500", "memory": "64",
            "input": ["2 3\n", "-2 3\n"], "expected": ["5\n", "1\n"],
        }), 303)
        problem = int(location.rsplit("=", 1)[1])
        check(author.call(f"/author/edit?id={problem}"), 200, "草稿")
        return "草稿建立，题面和两组测试用例可查看"

    def blocked_draft():
        check(student.call(f"/problem?id={problem}"), 404, "尚未发布")
        check(student.call("/submit", {"id": problem, "source": "public class Main{}"}), 404, "尚未发布")
        return "草稿详情和提交接口均返回 HTTP 404"

    def send():
        check(author.call("/author/send", {"id": problem}), 303)
        check(reviewer.call(f"/review/detail?id={problem}"), 200, "待审核")
        return "送审成功，审核工作台显示待审核"

    def repeated_send():
        check(author.call("/author/send", {"id": problem}), 409, "无法重复送审")
        return "HTTP 409，原状态保留"

    def blank_rejection():
        check(reviewer.call("/review/decide", {"id": problem, "decision": "reject", "reason": "   "}),
              400, "审核意见格式无效")
        return "HTTP 400，拒绝空理由"

    def reject():
        check(reviewer.call("/review/decide", {
            "id": problem, "decision": "reject", "reason": "请在题面写明整数范围。",
        }), 303)
        check(author.call(f"/author/edit?id={problem}"), 200, "请在题面写明整数范围")
        return "已驳回，出题人能看到具体理由"

    def resubmit():
        check(author.call("/author/save", {
            "id": problem, "title": title, "content": "读取两个 [-1000, 1000] 的整数并输出和。\n\n输入样例\n2 3\n\n输出样例\n5",
            "difficulty": "1", "time": "3500", "memory": "64",
            "input": ["2 3\n", "-2 3\n"], "expected": ["5\n", "1\n"],
        }), 303)
        check(author.call("/author/send", {"id": problem}), 303)
        check(reviewer.call(f"/review/detail?id={problem}"), 200, "[-1000, 1000]")
        return "题面修改已保存，审核员看到待审的新内容"

    def concurrent_approval():
        reviewer2 = Site(base)
        reviewer2.login("reviewer", password)

        def approve(client):
            return client.call("/review/decide", {
                "id": problem, "decision": "approve", "reason": "题面和样例已核对。",
            })[0]
        with ThreadPoolExecutor(max_workers=2) as pool:
            status = sorted(pool.map(approve, (reviewer, reviewer2)))
        assert status == [303, 409], f"并发审核返回 {status}"
        check(student.call(f"/problem?id={problem}"), 200, title)
        return "两次并发审核分别返回 303、409，题目正常发布"

    def search():
        found = student.call("/problems?" + urlencode({"q": stamp}))
        check(found, 200, title)
        assert "请在题面写明整数范围" not in found[1], "学生页出现内部审核意见"
        check(student.call("/problems?page=0"), 400, "页码")
        return "可按题名筛选；非法页码返回 HTTP 400"

    def restricted_role():
        check(student.call("/review"), 403, "没有权限")
        check(author.call("/review/decide", {"id": problem, "decision": "approve"}), 403, "没有权限")
        return "学生与出题人越权请求均返回 HTTP 403"

    def immutable_release():
        check(author.call("/author/save", {
            "id": problem, "title": title, "content": "修改已发布题目", "difficulty": "1",
            "time": "3500", "memory": "64", "input": "1 1", "expected": "2",
        }), 409, "草稿和已驳回")
        return "HTTP 409，已发布题面和用例未被更新"

    def submit_case(key, source, expectation):
        location = check(student.call("/submit", {"id": problem, "source": source}), 303)
        submissions[key] = int(location.rsplit("=", 1)[1])
        actual = load_until_done(student, location)
        if actual == "SE" and allow_unavailable:
            return actual
        assert actual == expectation, f"实际判题结果为 {actual}，预期 {expectation}"
        return actual

    def foreign_record():
        check(second.call(f"/submission?id={submissions['correct']}"), 404, "找不到这条提交")
        check(student.call("/submissions"), 200, title)
        return "本人可查历史，其他学生查询同一提交返回 HTTP 404"

    def logout():
        check(second.call("/logout", {}), 303)
        location = check(second.call("/problems"), 303)
        assert location.endswith("/login"), "退出后会话仍有效"
        return "退出会话后 HTTP 303 跳转登录"

    record("游客访问", "跳转登录", guest)
    record("密码错误", "显示登录错误", wrong_login)
    record("三类角色登录", "跳转各自首页", login)
    record("保存题目和用例", "创建草稿及两组用例", create)
    record("草稿访问和提交", "拒绝学生读取或提交", blocked_draft)
    record("出题人送审", "草稿进入待审", send)
    record("重复送审", "拒绝重复请求", repeated_send)
    record("空理由驳回", "拒绝请求", blank_rejection)
    record("填写理由驳回", "出题人可见理由", reject)
    record("修改后重新送审", "审核员可见新题面", resubmit)
    record("两次并发审核", "只通过一次并发布", concurrent_approval)
    record("题名筛选和非法页码", "筛选成功，并拒绝页码 0", search)
    record("管理页越权", "拒绝非审核员请求", restricted_role)
    record("已发布题不可编辑", "拒绝修改以保护判题依据", immutable_release)
    check(student.call("/submit", {"id": problem, "source": " "}), 400, "Java 源码格式无效")
    results.append({"case": "空白源码", "expected": "拒绝空白提交", "actual": "HTTP 400", "passed": True})
    cases = (
        ("correct", "正确 Java 源码", "AC", "import java.util.Scanner; public class Main { public static void main(String[] args) { Scanner in = new Scanner(System.in); System.out.println(in.nextInt() + in.nextInt()); }}"),
        ("wrong", "错误答案", "WA", "public class Main { public static void main(String[] args) { System.out.println(0); }}"),
        ("compile", "Java 编译错误", "CE", "public class Main { syntax error }"),
        ("runtime", "Java 运行异常", "RE", "public class Main { public static void main(String[] args) { throw new IllegalStateException(); }}"),
        ("timeout", "Java 运行超时", "TLE", "public class Main { public static void main(String[] args) throws Exception { Thread.sleep(9000); }}"),
        ("stderr", "标准错误与标准输出分流", "AC", "import java.util.Scanner; public class Main { public static void main(String[] args) { Scanner in = new Scanner(System.in); System.err.println(42); System.out.println(in.nextInt() + in.nextInt()); }}"),
    )
    for key, label, expected, source in cases:
        actual = submit_case(key, source, expected)
        results.append({"case": label, "expected": expected, "actual": actual, "passed": actual == expected})
    record("提交记录归属", "其他学生不可读提交源码", foreign_record)
    record("退出登录", "退出后取消授权", logout)
    for _ in range(6):
        check(student.call("/problems"), 200)
    return {"tested_at": datetime.now().isoformat(timespec="seconds"), "base": base,
            "problem": problem, "submissions": submissions, "cases": results, "performance": performance(student, base)}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", required=True)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--allow-unavailable", action="store_true",
                        help="Record unavailable Docker cases as failed while finishing web checks.")
    arguments = parser.parse_args()
    password = os.environ["MINIOJ_DEMO_PASSWORD"]
    result = run(arguments.base.rstrip("/"), password, arguments.allow_unavailable)
    arguments.out.parent.mkdir(parents=True, exist_ok=True)
    arguments.out.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
    passed = sum(item["passed"] for item in result["cases"])
    print(f"Functional tests {passed}/{len(result['cases'])} passed.")
    for sample in result["performance"]:
        print(json.dumps(sample))


if __name__ == "__main__":
    main()
