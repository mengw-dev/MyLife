"""Exercise sessions, storage and failover in the loopback Compose fixture."""
import base64
import hashlib
import http.cookiejar
import io
import json
import pathlib
import subprocess
import time
import urllib.error
import urllib.request
import uuid
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
COMPOSE = ["docker", "compose", "-p", "mylife-cluster-test", "-f", str(HERE / "compose.cluster.yaml")]
A, B, PROXY = (f"http://127.0.0.1:{port}" for port in (18081, 18082, 18080))
INVITE_CODE = "cluster-local-fixture-invite"
PNG = base64.b64decode(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8"
    "/x8AAwMCAO+a38sAAAAASUVORK5CYII="
)


def client():
    return urllib.request.build_opener(
        urllib.request.ProxyHandler({}),
        urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()),
    )


def request(opener, site, path, *, method="GET", body=None, headers=None, expected=200):
    request_headers = dict(headers or {})
    if isinstance(body, dict):
        body = json.dumps(body, ensure_ascii=False).encode("utf-8")
        request_headers["Content-Type"] = "application/json"
    if method not in ("GET", "HEAD"):
        csrf, _ = request(opener, site, "/api/v1/auth/csrf")
        request_headers["X-XSRF-TOKEN"] = csrf["token"]
    req = urllib.request.Request(site + path, method=method, data=body, headers=request_headers)
    try:
        response = opener.open(req, timeout=15)
    except urllib.error.HTTPError as failure:
        response = failure
    with response:
        content = response.read()
        if response.status != expected:
            detail = ""
            if response.headers.get_content_type() == "application/json":
                error = json.loads(content)
                detail = f" ({error.get('code')}: {error.get('message')})"
            raise AssertionError(f"{site} {method} {path}: expected {expected}, got {response.status}{detail}")
        if response.headers.get_content_type() == "application/json":
            data = json.loads(content)
            return data.get("data") if expected < 400 else data, response.headers
        return content, response.headers


def api(opener, site, path, **options):
    return request(opener, site, "/api/v1" + path, **options)[0]


def health_upstream(opener, site):
    _, headers = request(opener, site, "/actuator/health")
    return headers["X-MyLife-Upstream"].split(",")[-1].strip()


def register(opener, site, username, password):
    api(opener, site, "/auth/register", method="POST", expected=201,
        body={"username": username, "nickname": username, "password": password, "inviteCode": INVITE_CODE})
    login(opener, site, username, password)


def login(opener, site, username, password, expected=200):
    return api(opener, site, "/auth/login", method="POST", expected=expected,
               body={"username": username, "password": password})


def wait_archive(owner, queued_id):
    for _ in range(35):
        job = api(owner, B, "/exports/archive/jobs/latest")
        if job and job["id"] == queued_id:
            if job["status"] == "ready":
                return
            if job["status"] == "failed":
                raise AssertionError(job.get("error", "archive generation failed"))
        time.sleep(2)
    raise AssertionError("archive did not complete after stopping A")


def upload_photo(owner, site):
    boundary = "mylife-cluster-" + uuid.uuid4().hex
    multipart = (
        f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="cluster.png"\r\n'
        "Content-Type: image/png\r\n\r\n"
    ).encode("ascii") + PNG + f"\r\n--{boundary}--\r\n".encode("ascii")
    return api(owner, site, "/media", method="POST", body=multipart, expected=201,
               headers={"Content-Type": f"multipart/form-data; boundary={boundary}"})


def require(condition, message):
    # 冒烟条件在 python -O 下也必须执行，尤其不能省略条件中的实际读取。
    if not condition:
        raise AssertionError(message)


def assert_archive_contents(content, diary_id, photo_id):
    with zipfile.ZipFile(io.BytesIO(content)) as archive:
        records = json.loads(archive.read("records.json"))
        diary = next(row for row in records["diaries"] if row["id"] == diary_id)
        require(photo_id in diary["mediaIds"], "archive lost the diary-photo association")
        photo = next(row for row in records["photos"] if row["metadata"]["id"] == photo_id)
        require(photo["sha256"] == hashlib.sha256(PNG).hexdigest(), "archive photo digest mismatch")
        require(archive.read(photo["path"]) == PNG, "archive photo bytes mismatch")


def run():
    subprocess.run([*COMPOSE, "ps", "--status", "running"], check=True)
    probe = client()
    upstream_a, upstream_b = (health_upstream(probe, site) for site in (A, B))
    require(upstream_a != upstream_b, "A and B did not report distinct upstreams")
    observed = {health_upstream(probe, PROXY) for _ in range(6)}
    require(observed == {upstream_a, upstream_b}, f"unexpected upstreams: {observed}")
    print("PASS Nginx 主入口向 A/B 分发请求。", flush=True)
    name = "cluster_" + uuid.uuid4().hex[:10]
    password = "cluster-fixture-pass-123"
    owner, phone, other = client(), client(), client()
    register(owner, A, name, password)
    login(phone, B, name, password)
    register(other, B, name + "x", password)

    me = api(owner, B, "/auth/me")
    require(me["username"] == name, "session mismatch on B")
    media = upload_photo(owner, A)
    photo = f"/media/{media['id']}/content"
    require(api(owner, B, photo) == PNG, "photo bytes mismatch on B")
    api(other, B, photo, expected=404)

    payload = {"title": "双实例验收", "content": "重复请求只有一篇", "recordDate": "2026-12-10",
               "mediaIds": [media["id"]]}
    headers = {"Idempotency-Key": str(uuid.uuid4())}
    created = api(owner, A, "/diaries", method="POST", body=payload, headers=headers, expected=201)
    replayed = api(owner, B, "/diaries", method="POST", body=payload, headers=headers, expected=201)
    require(created["id"] == replayed["id"], "replayed diary ID mismatch")
    print("PASS A 登录、B 读取会话；原图跨实例可读且隔离；日记重试返回同一 ID。", flush=True)

    for index in range(5):
        login(other, (A, B)[index % 2], name + "_z", "incorrect-pass", expected=401)
    blocked = login(other, B, name + "_z", "incorrect-pass", expected=401)
    require("尝试次数过多" in blocked["message"], "shared login limit not observed")
    api(phone, B, "/auth/sessions/others", method="DELETE")
    api(owner, A, "/auth/me", expected=401)

    job = api(phone, A, "/exports/archive/jobs", method="POST", body={})["id"]
    try:
        subprocess.run([*COMPOSE, "stop", "backend-a"], check=True)
        require(api(phone, PROXY, "/auth/me")["username"] == name, "session mismatch after stopping A")
        require(health_upstream(probe, PROXY) == upstream_b, "proxy did not route to B")
        wait_archive(phone, job)
        content = api(phone, B, f"/exports/archive/jobs/{job}/file")
        assert_archive_contents(content, created["id"], media["id"])
        api(other, B, f"/exports/archive/jobs/{job}/file", expected=404)
        print("PASS Redis 登录限流和跨实例撤销；停 A 后保留会话，经 B 下载并核验同一任务的 ZIP。", flush=True)
    finally:
        subprocess.run([*COMPOSE, "up", "-d", "--no-deps", "--no-build", "--wait", "--wait-timeout", "120",
                        "backend-a"], check=True)


if __name__ == "__main__":
    run()
