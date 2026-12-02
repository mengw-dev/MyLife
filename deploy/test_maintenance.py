"""Regression tests for the published snapshots selected by the monitor."""

from datetime import datetime, timedelta, timezone
from io import BytesIO
from pathlib import Path
from tempfile import TemporaryDirectory
import os
import unittest
from unittest.mock import patch

import maintenance


class BackupMonitorTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)

    def publish(self, hours_ago):
        stamp = datetime.now(timezone.utc) - timedelta(hours=hours_ago)
        folder = self.root / stamp.strftime(maintenance.BACKUP_STAMP_FORMAT)
        folder.mkdir()
        for name in maintenance.BACKUP_FILES:
            (folder / name).write_bytes(name.encode())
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
