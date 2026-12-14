"""Create or restore a paired MySQL and private-media snapshot."""

import argparse
from contextlib import contextmanager
from datetime import datetime, timedelta, timezone
import gzip
import hashlib
from http.client import HTTPException
import json
import os
import re
from pathlib import Path, PurePosixPath
import shutil
import stat
import subprocess
import tarfile
import tempfile
import time
import zlib
from urllib.parse import urlsplit
from urllib.request import Request, urlopen


DEPLOY = Path(__file__).resolve().parent
BACKUP_FILES = ("database.sql.gz", "media.tar.gz")
BACKUP_STAMP_FORMAT = "%Y%m%dT%H%M%S%fZ"
BACKUP_STAMP = re.compile(r"[0-9]{8}T[0-9]{12}Z")
DEFAULT_MAXIMUM_BACKUP_AGE_HOURS = 18
MYSQL_CLIENT = 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -h 127.0.0.1 -u "$MYSQL_USER" "$MYSQL_DATABASE"'
MYSQL_DUMP = (
    'MYSQL_PWD="$MYSQL_PASSWORD" mysqldump -h 127.0.0.1 -u "$MYSQL_USER" '
    '--single-transaction --quick --no-tablespaces --set-gtid-purged=OFF "$MYSQL_DATABASE"'
)


def compose(env_file, project=None, *, compose_file=DEPLOY / "compose.yaml"):
    command = [
        "docker", "compose", "--env-file", str(env_file), "-f", str(compose_file),
    ]
    return [*command, "--project-name", project] if project else command


def run(command, *arguments, **options):
    return subprocess.run([*command, *arguments], check=True, **options)


def digest(file):
    with file.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def checksums(folder):
    return "".join(f"{digest(folder / name)}  {name}\n" for name in BACKUP_FILES)


def start_backend(command, restart_marker):
    run(command, "start", "--wait", "--wait-timeout", "120", "backend", timeout=150)
    if restart_marker is not None:
        restart_marker.unlink()


def resume_backend(command, restart_marker):
    # systemd 在备份进程被终止后仍执行 ExecStopPost；只恢复本次暂停的同一容器。
    if not restart_marker.exists():
        return
    expected = restart_marker.read_bytes()
    current = run(command, "ps", "--all", "-q", "backend", capture_output=True, timeout=15).stdout.strip()
    if not expected or current != expected:
        raise RuntimeError("后端容器已变更，未自动启动，请人工确认")
    start_backend(command, restart_marker)


@contextmanager
def pause_backend(command, restart_marker=None):
    running = run(command, "ps", "--status", "running", "-q", "backend", capture_output=True).stdout.strip()
    if running and restart_marker is not None:
        with restart_marker.open("xb") as marker:
            marker.write(running)
    try:
        if running:
            run(command, "stop", "backend")
        yield
    finally:
        if running:
            start_backend(command, restart_marker)


def save_database(command, output):
    with subprocess.Popen(
        [*command, "exec", "-T", "mysql", "sh", "-ec", MYSQL_DUMP], stdout=subprocess.PIPE,
    ) as dump, gzip.open(output, "wb", compresslevel=1) as archive:
        shutil.copyfileobj(dump.stdout, archive)
        if dump.wait():
            raise RuntimeError("mysqldump 失败")


def require_offsite_mount(path):
    # systemd 配置要求真实挂载点，不能把故障后的同名普通目录当作异地盘。
    check = subprocess.run(["/usr/bin/mountpoint", "-q", "--", str(path)], check=False)
    if check.returncode:
        raise ValueError("异地存储未挂载")


def backup(command, destination, offsite, retention_days=None, *, require_mount=False, restart_marker=None):
    if require_mount and offsite is None:
        raise ValueError("启用挂载校验时必须指定异地目录")
    if retention_days is not None and retention_days < 1:
        raise ValueError("备份保留期至少为 1 天")
    destination.mkdir(parents=True, exist_ok=True, mode=0o700)
    stamp = datetime.now(timezone.utc).strftime(BACKUP_STAMP_FORMAT)
    restart_failure = None
    with tempfile.TemporaryDirectory(prefix=".mylife-", dir=destination) as temporary:
        folder = Path(temporary) / stamp
        folder.mkdir(mode=0o700)
        snapshot_saved = False
        try:
            with pause_backend(command, restart_marker):
                save_database(command, folder / BACKUP_FILES[0])
                with (folder / BACKUP_FILES[1]).open("wb") as media:
                    run(command, "run", "--pull", "never", "-T", "--rm", "--no-deps", "--entrypoint", "tar",
                        "backend", "-C", "/var/lib/mylife/media", "-I", "gzip -1", "-cf", "-", ".", stdout=media)
                snapshot_saved = True
        except (OSError, subprocess.SubprocessError) as error:
            if not snapshot_saved:
                raise
            restart_failure = error
        validate_archives(folder)
        (folder / "SHA256SUMS").write_text(checksums(folder), encoding="ascii", newline="\n")
        published = folder.rename(destination / stamp)
    print(published, flush=True)
    if offsite:
        if require_mount:
            require_offsite_mount(offsite)
        if not offsite.is_dir():
            raise ValueError("异地加密存储路径不可用")
        with tempfile.TemporaryDirectory(prefix=".mylife-", dir=offsite) as temporary:
            staged = Path(temporary) / stamp
            shutil.copytree(published, staged)
            validate_backup(staged)
            if require_mount:
                require_offsite_mount(offsite)
            staged.rename(offsite / stamp)
    if restart_failure:
        raise RuntimeError("备份已发布，后端未恢复健康") from restart_failure
    if retention_days is not None:
        if require_mount:
            require_offsite_mount(offsite)
        cutoff = datetime.now(timezone.utc) - timedelta(days=retention_days)
        remove_expired_backups(destination, cutoff)
        if offsite:
            remove_expired_backups(offsite, cutoff)


def is_regular_backup_path(path, expected_type):
    info = path.lstat()
    return (expected_type(info.st_mode)
            and not getattr(info, "st_file_attributes", 0) & stat.FILE_ATTRIBUTE_REPARSE_POINT)


def remove_expired_backups(root, cutoff):
    expected_files = {*BACKUP_FILES, "SHA256SUMS"}
    for folder in root.iterdir():
        if not BACKUP_STAMP.fullmatch(folder.name) or not is_regular_backup_path(folder, stat.S_ISDIR):
            continue
        try:
            published_at = datetime.strptime(folder.name, BACKUP_STAMP_FORMAT).replace(tzinfo=timezone.utc)
        except ValueError:
            continue
        if published_at >= cutoff:
            continue
        files = list(folder.iterdir())
        if {file.name for file in files} != expected_files:
            continue
        if all(is_regular_backup_path(file, stat.S_ISREG) for file in files):
            for file in files:
                file.unlink()
            folder.rmdir()
            print(f"已清理超过保留期的备份：{folder.name}", flush=True)


def verify_backup_checksums(folder):
    if any(not (folder / name).is_file() for name in (*BACKUP_FILES, "SHA256SUMS")):
        raise ValueError(f"备份文件不齐全：{folder.name}")
    if (folder / "SHA256SUMS").read_text(encoding="ascii") != checksums(folder):
        raise ValueError(f"备份 SHA-256 校验失败：{folder.name}")


def validate_archives(folder):
    # SHA-256 只能验证发布后是否变化，无法识别生成时就是空包或残缺包的情况。
    try:
        with gzip.open(folder / BACKUP_FILES[0], "rb") as source:
            has_users = False
            for block in iter(lambda: source.readline(65536), b""):
                # mysqldump 的 INSERT 可很长；限制单次读取，且读到 EOF 以核对 gzip 尾部。
                if block.startswith(b"CREATE TABLE `t_user` "):
                    has_users = True
            if not has_users:
                raise ValueError("数据库备份缺少 MyLife 用户表结构")
    except (gzip.BadGzipFile, EOFError, zlib.error) as error:
        raise ValueError("数据库备份损坏") from error

    try:
        with gzip.open(folder / BACKUP_FILES[1], "rb") as source:
            with tarfile.open(fileobj=source, mode="r|") as archive:
                for member in archive:
                    path = PurePosixPath(member.name)
                    if path.is_absolute() or ".." in path.parts or not (member.isfile() or member.isdir()):
                        raise ValueError("媒体备份包含不安全路径或文件类型")
            # tar 在结束块处停止；gzip 仍可能因截断或 CRC 不匹配而失败。
            while source.read(65536):
                pass
    except (gzip.BadGzipFile, EOFError, zlib.error, tarfile.TarError) as error:
        raise ValueError("媒体备份损坏") from error


def validate_backup(folder):
    verify_backup_checksums(folder)
    validate_archives(folder)


def restore(env_file, folder):
    validate_backup(folder)
    # 由程序分配独立项目名和新卷。恢复阶段只启动数据库，不对外暴露端口。
    project = datetime.now(timezone.utc).strftime("mylife-restore-%Y%m%d%H%M%S%f")
    command = compose(env_file, project)
    print(f"恢复项目 {project}", flush=True)
    run(command, "up", "-d", "--wait", "mysql")
    with gzip.open(folder / BACKUP_FILES[0], "rb") as source, subprocess.Popen(
        [*command, "exec", "-T", "mysql", "sh", "-ec", MYSQL_CLIENT], stdin=subprocess.PIPE,
    ) as client:
        with client.stdin:
            shutil.copyfileobj(source, client.stdin)
        if client.wait():
            raise RuntimeError("数据库恢复失败")
    run(command, "exec", "-T", "mysql", "sh", "-ec", MYSQL_CLIENT,
        input=b"SELECT 1 FROM t_user LIMIT 0; SELECT 1 FROM flyway_schema_history LIMIT 0;")
    with (folder / BACKUP_FILES[1]).open("rb") as source:
        run(command, "run", "--pull", "never", "-T", "--rm", "--no-deps", "--entrypoint", "tar",
            "backend", "-C", "/var/lib/mylife/media", "-xzf", "-", stdin=source)
    print("数据库和照片已恢复到独立项目。可以在该项目启动后端验证。")


def monitor(health_url, backup_directory, maximum_age_hours, *, require_mount=False, metadata_only=False):
    if maximum_age_hours < 1:
        raise ValueError("备份告警时限至少为 1 小时")
    health_error = None
    try:
        with urlopen(health_url, timeout=8) as response:
            result = json.load(response)
            if not isinstance(result, dict) or result.get("status") != "UP":
                raise RuntimeError("生产健康检查未通过")
    except (OSError, ValueError, RuntimeError, HTTPException) as error:
        health_error = error
    try:
        check_latest_backup(backup_directory, maximum_age_hours, require_mount, metadata_only)
    except (OSError, ValueError, RuntimeError) as error:
        if health_error:
            raise RuntimeError(f"生产健康检查未通过，备份检查也失败：{error}") from health_error
        raise
    if health_error:
        raise RuntimeError("生产健康检查未通过") from health_error
    print("服务健康")


def check_latest_backup(backup_directory, maximum_age_hours, require_mount, metadata_only):
    if require_mount:
        require_offsite_mount(backup_directory)
    # Published snapshots use UTC directory names. Temporary snapshots are dot-prefixed.
    # Include a published directory even if files went missing after publishing.
    newest = max(
        (folder for folder in backup_directory.iterdir() if folder.is_dir() and BACKUP_STAMP.fullmatch(folder.name)),
        key=lambda folder: folder.name,
        default=None,
    )
    if newest is None:
        raise RuntimeError("没有已发布备份，请检查备份任务")
    published_at = datetime.strptime(newest.name, BACKUP_STAMP_FORMAT).replace(tzinfo=timezone.utc)
    age = datetime.now(timezone.utc) - published_at
    if not timedelta(0) <= age <= timedelta(hours=maximum_age_hours):
        raise RuntimeError("最新备份时间超出预期范围，请检查备份任务")
    if metadata_only:
        for name in (*BACKUP_FILES, "SHA256SUMS"):
            file = newest / name
            if not file.is_file() or file.stat().st_size == 0:
                raise ValueError(f"备份文件缺失或为空：{newest.name}")
        print(f"最新备份时间及文件状态正常（未重算摘要）：{newest.name}")
    else:
        validate_backup(newest)
        print(f"最新备份通过 SHA-256 和归档格式校验：{newest.name}")


def read_media_storage_keys(command):
    # 单条查询读取同一数据库快照。内置体验配图随应用发布，没有私有文件。
    query = b"""
        SELECT 'registered', HEX(storage_key) FROM media_file WHERE storage_key IS NOT NULL
        UNION ALL
        SELECT 'pending', HEX(storage_key) FROM pending_media_deletion
    """
    result = run(command, "exec", "-T", "mysql", "sh", "-ec",
                 MYSQL_CLIENT + " --batch --skip-column-names", input=query, stdout=subprocess.PIPE)
    keys = {b"registered": set(), b"pending": set()}
    for row in result.stdout.splitlines():
        source, encoded_key = row.split(b"\t")
        keys[source].add(bytes.fromhex(encoded_key.decode("ascii")).decode("utf-8"))
    return keys[b"registered"], keys[b"pending"]


def read_media_file_times(command):
    # 从私有卷内列出普通文件，不跟随符号链接。NUL 分隔可容纳带空格和换行的文件名。
    result = run(command, "exec", "-T", "--workdir", "/var/lib/mylife/media", "backend",
                 "find", ".", "-ignore_readdir_race", "-type", "f", "-printf", "%T@ %P\\0",
                 stdout=subprocess.PIPE)
    modified = {}
    for entry in result.stdout.split(b"\0"):
        if entry:
            timestamp, path = entry.split(b" ", 1)
            modified[path.decode("utf-8", errors="surrogateescape")] = float(timestamp)
    return modified


def read_s3_object_times(bucket, endpoint, path_style):
    try:
        import boto3
        from botocore.config import Config
        from botocore.exceptions import BotoCoreError, ClientError
    except ImportError:
        raise RuntimeError("S3 照片对账需要在运维 Python 环境安装 boto3") from None

    config = Config(s3={"addressing_style": "path"}) if path_style else None
    try:
        client = boto3.client("s3", endpoint_url=endpoint, config=config)
        inventory = client.get_paginator("list_objects_v2")
        return {
            entry["Key"]: entry["LastModified"].timestamp()
            for page in inventory.paginate(Bucket=bucket)
            for entry in page.get("Contents", [])
            if not entry["Key"].startswith("_exports/")
        }
    except (BotoCoreError, ClientError) as error:
        error_code = error.response["Error"]["Code"] if isinstance(error, ClientError) else type(error).__name__
        raise RuntimeError(f"未能读取 S3 对象清单（{error_code}）") from None


def audit_media(command, grace_hours, *, bucket=None, endpoint=None, path_style=False):
    if grace_hours < 1:
        raise ValueError("照片对账宽限期至少为 1 小时")
    cutoff = time.time() - grace_hours * 3600
    registered_before, pending_before = read_media_storage_keys(command)
    modified = read_s3_object_times(bucket, endpoint, path_style) if bucket else read_media_file_times(command)
    registered_after, pending_after = read_media_storage_keys(command)

    # 只报告扫描前后都存在的缺失记录；跨过扫描时刻的正常上传和删除留给下次检查。
    missing = (registered_before & registered_after) - modified.keys()
    candidates = modified.keys() - registered_before - registered_after - pending_before - pending_after
    unregistered = sorted(key for key in candidates if modified[key] <= cutoff)
    pending_conflicts = registered_before & registered_after & pending_before & pending_after
    return {
        "missingOriginals": sorted(missing),
        "unregisteredFiles": unregistered,
        "filesWithinGracePeriod": len(candidates) - len(unregistered),
        "pendingDeletionConflicts": sorted(pending_conflicts),
        "graceHours": grace_hours,
    }


def notify_failure(unit):
    webhook = os.environ.get("MYLIFE_ALERT_WEBHOOK", "")
    if not webhook:
        print(f"{unit} 失败，请查阅 journalctl")
        return
    if urlsplit(webhook).scheme != "https":
        raise ValueError("告警地址必须使用 HTTPS")
    payload = json.dumps({"text": f"MyLife 运维任务失败：{unit}。请查看服务器日志。"}).encode("utf-8")
    request = Request(webhook, data=payload, headers={"Content-Type": "application/json"})
    try:
        with urlopen(request, timeout=8):
            pass
    except OSError:
        raise RuntimeError("告警投递失败，请检查监控配置") from None


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--env-file", type=Path, default=DEPLOY / ".env")
    subcommands = parser.add_subparsers(dest="command", required=True)
    backup_args = subcommands.add_parser("backup")
    backup_args.add_argument("destination", type=Path)
    backup_args.add_argument("--offsite", type=Path)
    backup_args.add_argument("--require-mount", action="store_true", help="本地备份发布后要求异地路径为挂载点")
    backup_args.add_argument(
        "--retention-days", type=int, default=os.getenv("MYLIFE_BACKUP_RETENTION_DAYS") or None,
        help="成功发布备份后清理超过指定天数的旧备份，默认不清理",
    )
    backup_args.add_argument("--restart-marker", type=Path, help="供 systemd 在异常退出后恢复本次暂停的容器")
    resume_args = subcommands.add_parser("resume-backend", help="仅供备份服务的 ExecStopPost 使用")
    resume_args.add_argument("restart_marker", type=Path)
    restore_args = subcommands.add_parser("restore")
    restore_args.add_argument("backup_folder", type=Path)
    monitor_args = subcommands.add_parser("monitor")
    monitor_args.add_argument("health_url")
    monitor_args.add_argument("backup_directory", type=Path)
    monitor_args.add_argument("--require-mount", action="store_true", help="检查服务健康后要求异地路径为挂载点")
    monitor_args.add_argument("--metadata-only", action="store_true", help="只核对发布时间与文件状态，不重算摘要")
    monitor_args.add_argument(
        "--maximum-age-hours", type=int,
        default=os.getenv("MYLIFE_MAXIMUM_BACKUP_AGE_HOURS") or DEFAULT_MAXIMUM_BACKUP_AGE_HOURS,
    )
    audit_args = subcommands.add_parser("audit-media", help="只读核对私有照片文件与数据库登记")
    audit_args.add_argument("--grace-hours", type=int, default=24, help="列出未登记文件前等待的小时数，默认 24")
    audit_args.add_argument("--compose-file", type=Path, default=DEPLOY / "compose.yaml")
    audit_args.add_argument("--s3-bucket", help="启用对象清单对账，使用运维环境的 S3 凭据")
    audit_args.add_argument("--s3-endpoint", help="兼容 S3 的服务地址")
    audit_args.add_argument("--s3-path-style", action="store_true", help="使用路径式桶地址")
    alert_args = subcommands.add_parser("notify-failure")
    alert_args.add_argument("unit")
    args = parser.parse_args()
    try:
        if args.command == "restore":
            restore(args.env_file, args.backup_folder)
        elif args.command == "resume-backend":
            resume_backend(compose(args.env_file), args.restart_marker)
        elif args.command == "monitor":
            monitor(args.health_url, args.backup_directory, args.maximum_age_hours,
                    require_mount=args.require_mount, metadata_only=args.metadata_only)
        elif args.command == "audit-media":
            if not args.s3_bucket and (args.s3_endpoint or args.s3_path_style):
                raise ValueError("设置 S3 地址或寻址方式时需要指定 S3 桶")
            report = audit_media(
                compose(args.env_file, compose_file=args.compose_file),
                args.grace_hours,
                bucket=args.s3_bucket,
                endpoint=args.s3_endpoint,
                path_style=args.s3_path_style,
            )
            print(json.dumps(report, indent=2))
            if report["missingOriginals"] or report["unregisteredFiles"] or report["pendingDeletionConflicts"]:
                parser.exit(2)
        elif args.command == "notify-failure":
            notify_failure(args.unit)
        else:
            backup(compose(args.env_file), args.destination, args.offsite, args.retention_days,
                   require_mount=args.require_mount, restart_marker=args.restart_marker)
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError) as error:
        parser.exit(1, f"维护失败：{error}\n")


if __name__ == "__main__":
    main()
