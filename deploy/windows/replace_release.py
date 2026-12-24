"""Replace only the Windows download and its checksum on the current stable release."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
from zipfile import ZipFile


ARCHIVE = "MyLife-Windows-x64.zip"
FILES = (ARCHIVE, ARCHIVE + ".sha256")
API = "repos/{owner}/{repo}"


def run(*args):
    return subprocess.check_output(args, text=True).strip()


def api(path, *options):
    output = run("gh", "api", f"{API}/{path}", *options)
    return json.loads(output) if output else None


def digest(path):
    with path.open("rb") as stream:
        return "sha256:" + hashlib.file_digest(stream, "sha256").hexdigest()


def current_release(tag, commit):
    release = api("releases/latest")
    if (release["tag_name"] != tag or release["draft"] or release["prerelease"]
            or release.get("immutable")):
        raise ValueError("只允许更新当前可修改的最新正式版")
    if api("git/ref/heads/main")["object"]["sha"] != commit:
        raise ValueError("main 已更新，请从最新提交重新运行")
    ref = api(f"git/ref/tags/{tag}")["object"]["sha"]
    return release, ref


def rename(asset_id, name):
    api(f"releases/assets/{asset_id}", "-X", "PATCH", "-f", f"name={name}")


def promote(tag, commit, old_ref):
    # 保留带说明的标签，只有远端标签仍指向上传前核对的对象时才允许移动。
    if api(f"commits/{tag}")["sha"] == commit:
        return
    run("git", "-c", "user.name=github-actions[bot]", "-c",
        "user.email=41898282+github-actions[bot]@users.noreply.github.com",
        "tag", "-f", "-a", tag, commit, "-m", f"MyLife {tag}")
    run("git", "push", f"--force-with-lease=refs/tags/{tag}:{old_ref}",
        "origin", f"refs/tags/{tag}:refs/tags/{tag}")


def replace(tag, commit, run_id):
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+", tag):
        raise ValueError("请填写正式版本号，例如 v1.0.2")
    with ZipFile(ARCHIVE) as package:
        if package.read("version.txt").decode().strip() != f"{tag} ({commit})":
            raise ValueError("安装包版本或提交号不符")

    release, old_ref = current_release(tag, commit)
    assets = {asset["name"]: asset for asset in release["assets"]}
    # 同版更新只更换应用。运行环境升级时要随新版本一同发布对应源码。
    required_sources = {"mysql-8.4.13.1.tar.gz", "OpenJDK21U-jdk-sources_21.0.13.1_2.tar.gz"}
    if not required_sources.issubset(assets):
        raise ValueError("当前发布缺少对应的 MySQL 或 JDK 源码，请按新版本发布")
    original = {name: assets[name]["id"] for name in FILES}
    staged = {}
    undo = []
    try:
        for name in FILES:
            path = Path(name)
            temp = path.with_name(f"upload-{run_id}-{name}")
            shutil.copyfile(path, temp)
            run("gh", "release", "upload", tag, str(temp))
            uploaded = api(f"releases/{release['id']}/assets")
            asset = next(item for item in uploaded if item["name"] == temp.name)
            staged[name] = asset["id"]
            if asset["state"] != "uploaded" or asset.get("digest") != digest(path):
                raise ValueError(f"{name} 上传校验失败")

        latest, ref = current_release(tag, commit)
        ids = {asset["name"]: asset["id"] for asset in latest["assets"]}
        if (latest["id"] != release["id"] or ref != old_ref
                or any(ids.get(name) != original[name] for name in FILES)):
            raise ValueError("发布内容已变化，已停止替换")
        for name in FILES:
            rename(original[name], f"previous-{run_id}-{name}")
            undo.append((original[name], name))
            rename(staged[name], name)
            undo.append((staged[name], f"upload-{run_id}-{name}"))
        promote(tag, commit, old_ref)
    except Exception:
        for asset_id, name in reversed(undo):
            rename(asset_id, name)
        for asset_id in staged.values():
            api(f"releases/assets/{asset_id}", "-X", "DELETE")
        raise

    for asset_id in original.values():
        api(f"releases/assets/{asset_id}", "-X", "DELETE")
    print(f"已更新 {tag} ({commit})，下载地址不变。")


if __name__ == "__main__":
    replace(sys.argv[1], os.environ["GITHUB_SHA"],
            os.environ["GITHUB_RUN_ID"] + "-" + os.environ["GITHUB_RUN_ATTEMPT"])
