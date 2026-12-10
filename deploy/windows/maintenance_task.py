"""Run one scheduled MyLife maintenance task under the Docker Desktop user."""

import argparse
from contextlib import contextmanager
import errno
import json
import logging
from logging.handlers import RotatingFileHandler
import msvcrt
import os
from pathlib import Path
import subprocess
import sys
import time
from urllib.parse import urlsplit


MAINTENANCE = Path(__file__).resolve().parents[1] / "maintenance.py"


@contextmanager
def maintenance_lock(file, wait_seconds):
    deadline = time.monotonic() + wait_seconds
    with file.open("a+b") as handle:
        while True:
            handle.seek(0)
            try:
                msvcrt.locking(handle.fileno(), msvcrt.LK_NBLCK, 1)
                acquired = True
                break
            except OSError as error:
                if error.errno not in (errno.EACCES, errno.EAGAIN, errno.EDEADLK):
                    raise
                if time.monotonic() >= deadline:
                    acquired = False
                    break
                time.sleep(1)
        yield acquired


def read_settings(config):
    settings = json.loads(config.read_text(encoding="utf-8-sig"))
    for key in ("composeEnvFile", "backupDirectory", "replicaDirectory", "logDirectory", "caCertificate"):
        if key == "caCertificate" and not settings.get(key):
            continue
        path = Path(settings[key])
        if not path.is_absolute():
            raise ValueError(f"{key} must be an absolute path")
        settings[key] = path.resolve()
    if settings["backupDirectory"] == settings["replicaDirectory"]:
        raise ValueError("Backup and replica directories must be different")
    health_url = urlsplit(settings["healthUrl"])
    if health_url.scheme not in ("http", "https") or not health_url.hostname:
        raise ValueError("healthUrl must be an HTTP or HTTPS URL")
    return settings


def run_maintenance(arguments, env, logger):
    python = Path(sys.executable).with_name("python.exe")
    result = subprocess.run(
        [str(python), str(MAINTENANCE), *map(str, arguments)],
        env=env,
        capture_output=True,
        encoding="utf-8",
        errors="replace",
        creationflags=subprocess.CREATE_NO_WINDOW,
    )
    if result.stdout.strip():
        logger.info("%s", result.stdout.strip())
    if result.stderr.strip():
        logger.log(logging.ERROR if result.returncode else logging.INFO, "%s", result.stderr.strip())
    return result.returncode


def run_task(task, settings, docker_directory):
    logs = settings["logDirectory"]
    logs.mkdir(parents=True, exist_ok=True)
    handler = RotatingFileHandler(logs / f"{task}.log", maxBytes=1024 * 1024, backupCount=2, encoding="utf-8")
    handler.setFormatter(logging.Formatter("%(asctime)s %(levelname)s %(message)s"))
    logger = logging.getLogger(task)
    logger.setLevel(logging.INFO)
    logger.addHandler(handler)

    env = os.environ.copy()
    env["PATH"] = str(docker_directory) + os.pathsep + env.get("PATH", "")
    env["PYTHONUTF8"] = "1"
    monitor = task == "monitor"
    if monitor:
        command = ["monitor", settings["healthUrl"], settings["replicaDirectory"],
                   "--maximum-age-hours", settings.get("maximumBackupAgeHours", 18)]
        task_env = env.copy()
        if settings.get("caCertificate"):
            task_env["SSL_CERT_FILE"] = str(settings["caCertificate"])
    else:
        command = ["--env-file", settings["composeEnvFile"], "backup",
                   settings["backupDirectory"], "--offsite", settings["replicaDirectory"]]
        if settings.get("retentionDays") is not None:
            command.extend(["--retention-days", settings["retentionDays"]])
        task_env = env

    try:
        with maintenance_lock(logs / "maintenance.lock", 0 if monitor else 120) as locked:
            if locked:
                result = run_maintenance(command, task_env, logger)
            elif monitor:
                logger.info("Check deferred while maintenance is running.")
                return 0
            else:
                raise RuntimeError("Another MyLife maintenance task held the lock for two minutes")
    except (OSError, RuntimeError) as error:
        logger.error("%s", error)
        result = 1
    if result:
        logger.error("Scheduled %s failed (exit %s).", task, result)
        if settings.get("alertWebhook"):
            env["MYLIFE_ALERT_WEBHOOK"] = settings["alertWebhook"]
            try:
                run_maintenance(["notify-failure", f"Windows MyLife {task}"], env, logger)
            except OSError as error:
                logger.error("Could not launch alert delivery: %s", error)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("task", choices=("check", "backup", "monitor"))
    parser.add_argument("config", type=Path)
    parser.add_argument("docker_directory", type=Path)
    args = parser.parse_args()
    try:
        settings = read_settings(args.config)
        if args.task == "check":
            if not settings["composeEnvFile"].is_file():
                raise ValueError("composeEnvFile does not exist")
            if not settings["replicaDirectory"].is_dir():
                raise ValueError("replicaDirectory does not exist")
            if settings.get("caCertificate") and not settings["caCertificate"].is_file():
                raise ValueError("caCertificate does not exist")
            return 0
        return run_task(args.task, settings, args.docker_directory)
    except (OSError, TypeError, ValueError, KeyError) as error:
        parser.exit(1, f"MyLife maintenance configuration error: {error}\n")


if __name__ == "__main__":
    raise SystemExit(main())
