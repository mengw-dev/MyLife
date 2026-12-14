"""Regression tests for the published snapshots selected by the monitor."""

from contextlib import contextmanager
from datetime import datetime, timedelta, timezone
from io import BytesIO
from pathlib import Path
from subprocess import CalledProcessError, CompletedProcess
from tempfile import TemporaryDirectory
import gzip
import os
import tarfile
import unittest
from unittest.mock import patch

import maintenance


def write_database(_command, output):
    output.write_bytes(gzip.compress(b"CREATE TABLE `t_user` (id BIGINT);\n"))


def write_media(_command, *_args, stdout):
    with tarfile.open(fileobj=stdout, mode="w:gz"):
        pass


class BackupMonitorTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)

    def publish(self, hours_ago):
        stamp = datetime.now(timezone.utc) - timedelta(hours=hours_ago)
        folder = self.root / stamp.strftime(maintenance.BACKUP_STAMP_FORMAT)
        folder.mkdir()
        write_database(None, folder / "database.sql.gz")
        with (folder / "media.tar.gz").open("wb") as media:
            write_media(None, stdout=media)
        (folder / "SHA256SUMS").write_text(maintenance.checksums(folder), encoding="ascii")
        return folder

    def monitor(self):
        with patch.object(maintenance, "urlopen", return_value=BytesIO(b'{"status":"UP"}')):
            maintenance.monitor("http://localhost/health", self.root, 30)

    def test_ignores_unpublished_snapshot(self):
        self.publish(1)
        (self.root / ".mylife-in-progress").mkdir()
        self.monitor()

    def test_fails_if_either_archive_changes(self):
        folder = self.publish(1)
        for name in maintenance.BACKUP_FILES:
            with self.subTest(name=name):
                file = folder / name
                original = file.read_bytes()
                file.write_bytes(b"corrupt")
                with self.assertRaisesRegex(ValueError, "SHA-256"):
                    self.monitor()
                file.write_bytes(original)

    def test_incomplete_latest_is_not_hidden_by_older_healthy_backup(self):
        self.publish(2)
        (self.publish(1) / "SHA256SUMS").unlink()
        with self.assertRaisesRegex(ValueError, "不齐全"):
            self.monitor()

    def test_touching_old_snapshot_does_not_make_it_recent(self):
        folder = self.publish(48)
        os.utime(folder, None)
        with self.assertRaisesRegex(RuntimeError, "时间"):
            self.monitor()

    def test_monitor_command_uses_the_early_alert_threshold(self):
        self.publish(19)
        argv = ["maintenance.py", "monitor", "http://localhost/health", str(self.root)]
        with patch("sys.argv", argv), patch.dict(os.environ, {}, clear=True), \
                patch.object(maintenance, "urlopen", return_value=BytesIO(b'{"status":"UP"}')), \
                self.assertRaises(SystemExit) as result:
            maintenance.main()
        self.assertEqual(result.exception.code, 1)

    def test_monitor_can_take_the_maximum_age_from_the_environment(self):
        argv = ["maintenance.py", "monitor", "http://localhost/health", str(self.root)]
        with patch("sys.argv", argv), patch.dict(os.environ, {"MYLIFE_MAXIMUM_BACKUP_AGE_HOURS": "20"}), \
                patch.object(maintenance, "monitor") as monitor:
            maintenance.main()
        monitor.assert_called_once_with(
            "http://localhost/health", self.root, 20, require_mount=False, metadata_only=False,
        )

    def test_unmounted_target_does_not_skip_health_probe(self):
        with (
            patch.object(maintenance, "urlopen", return_value=BytesIO(b'{"status":"UP"}')) as probe,
            patch.object(maintenance.subprocess, "run", return_value=CompletedProcess([], 1)),
            self.assertRaisesRegex(ValueError, "未挂载"),
        ):
            maintenance.monitor("https://example.test/health", self.root, 18, require_mount=True)
        probe.assert_called_once_with("https://example.test/health", timeout=8)

    def test_quick_check_observes_files_without_reading_archive_contents(self):
        folder = self.publish(1)
        with (
            patch.object(maintenance, "urlopen", side_effect=lambda *_a, **_k: BytesIO(b'{"status":"UP"}')),
            patch.object(maintenance, "digest", side_effect=AssertionError("unexpected full scan")),
        ):
            maintenance.monitor("https://example.test/health", self.root, 18, metadata_only=True)
            (folder / "media.tar.gz").write_bytes(b"")
            with self.assertRaisesRegex(ValueError, "为空"):
                maintenance.monitor("https://example.test/health", self.root, 18, metadata_only=True)

    def test_restore_rejects_invalid_archives_even_with_matching_digests(self):
        folder = self.publish(1)
        for archive, content, error in (
            ("database.sql.gz", b"not gzip", "数据库"),
            ("database.sql.gz", gzip.compress(b""), "用户表"),
            ("database.sql.gz", gzip.compress(b"-- empty schema"), "用户表"),
            ("database.sql.gz", (folder / "database.sql.gz").read_bytes()[:-1], "数据库"),
            ("media.tar.gz", (folder / "media.tar.gz").read_bytes()[:-1], "媒体"),
            ("media.tar.gz", gzip.compress(b"not tar"), "媒体"),
        ):
            with self.subTest(archive=archive, error=error), patch.object(maintenance, "run") as run:
                path = folder / archive
                original = path.read_bytes()
                path.write_bytes(content)
                (folder / "SHA256SUMS").write_text(maintenance.checksums(folder), encoding="ascii")
                with self.assertRaisesRegex(ValueError, error):
                    maintenance.restore(self.root / "test.env", folder)
                run.assert_not_called()
                with self.assertRaisesRegex(ValueError, error):
                    self.monitor()
                path.write_bytes(original)

    def test_restore_uses_isolated_project_and_checks_schema_before_media(self):
        folder = self.publish(1)
        with (
            patch.object(maintenance, "run") as run,
            patch.object(maintenance.subprocess, "Popen") as client,
        ):
            process = client.return_value.__enter__.return_value
            process.stdin = BytesIO()
            process.wait.return_value = 0
            maintenance.restore(self.root / "test.env", folder)
        up, schema, media = run.call_args_list
        command = up.args[0]
        self.assertEqual(command[-2], "--project-name")
        self.assertTrue(command[-1].startswith("mylife-restore-"))
        self.assertEqual(up.args[1:], ("up", "-d", "--wait", "mysql"))
        self.assertEqual(client.call_args.args[0][:len(command)], command)
        self.assertEqual(schema.args[0], command)
        self.assertIn(b"flyway_schema_history", schema.kwargs["input"])
        self.assertEqual(media.args[0], command)
        self.assertIn("-xzf", media.args)

    def test_corrupt_local_backup_cannot_publish_or_trigger_retention(self):
        old = self.publish(31 * 24)
        with (
            patch.object(maintenance, "pause_backend"),
            patch.object(maintenance, "save_database", side_effect=lambda _, output: output.touch()),
            patch.object(maintenance, "run", write_media),
            self.assertRaisesRegex(ValueError, "用户表"),
        ):
            maintenance.backup(["docker"], self.root, None, 30)
        self.assertEqual(list(self.root.iterdir()), [old])

    def test_service_outage_does_not_hide_backup_failure(self):
        self.publish(48)
        with (
            patch.object(maintenance, "urlopen", side_effect=OSError("down")),
            self.assertRaisesRegex(RuntimeError, "健康检查.*备份.*时间"),
        ):
            maintenance.monitor("https://example.test/health", self.root, 18)

    def test_backup_retention_is_opt_in(self):
        argv = ["maintenance.py", "backup", str(self.root), "--offsite", str(self.root / "replica"), "--require-mount"]
        for setting, expected in (("", None), ("30", 30)):
            with (
                patch("sys.argv", argv),
                patch.dict(os.environ, {"MYLIFE_BACKUP_RETENTION_DAYS": setting}),
                patch.object(maintenance, "backup") as backup,
            ):
                maintenance.main()
                self.assertEqual(backup.call_args.args[3], expected)
                self.assertTrue(backup.call_args.kwargs["require_mount"])

    def test_unmounted_target_keeps_new_local_snapshot_and_old_copies(self):
        old = self.publish(31 * 24)
        replica = self.root / "unmounted"
        replica.mkdir()

        with (
            patch.object(maintenance, "pause_backend"),
            patch.object(maintenance, "save_database", side_effect=write_database),
            patch.object(maintenance, "run", write_media),
            patch.object(maintenance.subprocess, "run", return_value=CompletedProcess([], 1)),
            self.assertRaisesRegex(ValueError, "未挂载"),
        ):
            maintenance.backup(["docker"], self.root, replica, 30, require_mount=True)
        self.assertTrue(old.is_dir())
        self.assertEqual(list(replica.iterdir()), [])
        published, = (path for path in self.root.iterdir() if path not in (old, replica))
        maintenance.validate_backup(published)

    def test_retention_only_removes_expired_complete_backup_directories(self):
        cutoff = datetime.now(timezone.utc) - timedelta(days=30)
        expired_backup = self.publish(31 * 24)
        recent_backup = self.publish(29 * 24)
        incomplete_backup = self.publish(32 * 24)
        (incomplete_backup / "SHA256SUMS").unlink()
        custom_backup = self.publish(33 * 24)
        (custom_backup / "notes.txt").touch()
        other_directory = self.root / "manual-copy"
        other_directory.mkdir()
        invalid_stamp = self.root / "20261301T000000000000Z"
        invalid_stamp.mkdir()

        maintenance.remove_expired_backups(self.root, cutoff)

        self.assertFalse(expired_backup.exists())
        for retained in (recent_backup, incomplete_backup, custom_backup, other_directory, invalid_stamp):
            self.assertTrue(retained.exists())

    def test_replica_failure_leaves_older_backups_in_place(self):
        old_backup = self.publish(31 * 24)
        with (
            patch.object(maintenance, "pause_backend"),
            patch.object(maintenance, "save_database", side_effect=write_database),
            patch.object(maintenance, "run", write_media),
            self.assertRaisesRegex(ValueError, "异地加密存储"),
        ):
            maintenance.backup(["docker"], self.root, self.root / "unavailable", 30)
        self.assertTrue(old_backup.exists())

    def test_backend_restart_waits_for_health_after_a_failed_dump(self):
        command = ["docker", "compose"]
        with patch.object(maintenance, "run", return_value=CompletedProcess([], 0, stdout=b"backend-id")) as run:
            with self.assertRaisesRegex(RuntimeError, "test dump failure"):
                with maintenance.pause_backend(command):
                    raise RuntimeError("test dump failure")
            run.assert_called_with(command, "start", "--wait", "--wait-timeout", "120", "backend", timeout=150)

    def test_automatic_resume_only_for_initially_running_backend(self):
        marker = self.root / "backend.id"
        for running in (b"", b"backend-id\n"):
            with self.subTest(running=running), patch.object(
                maintenance, "run", return_value=CompletedProcess([], 0, stdout=running),
            ) as run:
                with maintenance.pause_backend(["docker"], marker):
                    self.assertEqual(marker.exists(), bool(running))
                self.assertFalse(marker.exists())
                maintenance.resume_backend(["docker"], marker)
                self.assertEqual(run.call_count, 3 if running else 1)

    def test_stop_post_retries_failed_restart_of_original_backend(self):
        marker = self.root / "backend.id"
        command = ["docker", "compose"]
        with patch.object(maintenance, "run", side_effect=[
            CompletedProcess([], 0, stdout=b"backend-id\n"), None, CalledProcessError(1, command),
        ]), self.assertRaises(CalledProcessError):
            with maintenance.pause_backend(command, marker):
                pass
        self.assertEqual(marker.read_bytes(), b"backend-id")
        with patch.object(maintenance, "run", return_value=CompletedProcess([], 0, stdout=b"backend-id\n")) as run:
            maintenance.resume_backend(command, marker)
            run.assert_called_with(command, "start", "--wait", "--wait-timeout", "120", "backend", timeout=150)
        self.assertFalse(marker.exists())

    def test_stop_post_refuses_replaced_backend(self):
        marker = self.root / "backend.id"
        marker.write_bytes(b"original")
        with (
            patch.object(maintenance, "run", return_value=CompletedProcess([], 0, stdout=b"other")) as run,
            self.assertRaisesRegex(RuntimeError, "容器已变更"),
        ):
            maintenance.resume_backend(["docker"], marker)
        self.assertEqual(run.call_count, 1)

    def test_backend_restart_failure_keeps_both_published_copies(self):
        old_backup = self.publish(31 * 24)
        replica = self.root / "replica"
        replica.mkdir()

        @contextmanager
        def fail_restart(command, restart_marker):
            yield
            raise CalledProcessError(1, command)

        with (
            patch.object(maintenance, "pause_backend", fail_restart),
            patch.object(maintenance, "save_database", side_effect=write_database),
            patch.object(maintenance, "run", write_media),
            self.assertRaisesRegex(RuntimeError, "备份已发布，后端未恢复健康"),
        ):
            maintenance.backup(["docker"], self.root, replica, 30)
        (published,) = replica.iterdir()
        maintenance.validate_backup(published)
        maintenance.validate_backup(self.root / published.name)
        self.assertTrue(old_backup.exists())
