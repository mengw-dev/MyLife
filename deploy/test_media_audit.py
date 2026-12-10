import io
import json
from contextlib import redirect_stderr, redirect_stdout
import subprocess
import unittest
from unittest.mock import patch

import maintenance


class MediaAuditTest(unittest.TestCase):
    def audit(self, before, files, after, *arguments):
        def database_rows(entries):
            return b"".join(
                (source + "\t" + key.encode().hex() + "\n").encode("ascii")
                for source, key in entries
            )

        file_rows = b"".join(f"{mtime} {key}\0".encode() for key, mtime in files)
        results = [
            subprocess.CompletedProcess([], 0, stdout=rows)
            for rows in (database_rows(before), file_rows, database_rows(after))
        ]
        output = io.StringIO()
        with patch.object(maintenance, "run", side_effect=results), \
                patch("sys.argv", ["maintenance.py", "audit-media", *arguments]), \
                patch("time.time", return_value=100000), redirect_stdout(output):
            try:
                maintenance.main()
            except SystemExit as error:
                return error.code, json.loads(output.getvalue())
        return 0, json.loads(output.getvalue())

    def test_reports_missing_original_and_old_unregistered_files(self):
        keys = [("registered", "1/photo.png"), ("registered", "2/missing.jpg"), ("pending", "2/deleting.gif")]
        files = [("1/photo.png", 1), ("2/deleting.gif", 1), ("1/old.png.part", 1),
                 ("1/space and\nnewline.png", 1), ("1/writing.png", 99999)]
        code, report = self.audit(keys, files, keys)
        self.assertEqual(code, 2)
        self.assertEqual(report["missingOriginals"], ["2/missing.jpg"])
        self.assertEqual(report["unregisteredFiles"], ["1/old.png.part", "1/space and\nnewline.png"])
        self.assertEqual(report["filesWithinGracePeriod"], 1)

    def test_concurrent_upload_and_deletion_can_finish_during_scan(self):
        before = [("registered", "1/removed"), ("pending", "1/queued")]
        after = [("registered", "1/uploaded"), ("registered", "1/created-after-scan"), ("pending", "1/removed")]
        code, report = self.audit(before, [("1/uploaded", 1), ("1/queued", 1)], after)
        self.assertEqual(code, 0)
        self.assertEqual(report["missingOriginals"], [])
        self.assertEqual(report["unregisteredFiles"], [])

    def test_configured_grace_period_includes_boundary(self):
        code, report = self.audit([], [("1/old", 96400), ("1/new", 96401)], [], "--grace-hours", "1")
        self.assertEqual(code, 2)
        self.assertEqual(report["unregisteredFiles"], ["1/old"])
        self.assertEqual(report["filesWithinGracePeriod"], 1)

    def test_reports_original_queued_for_deletion_if_both_snapshots_agree(self):
        keys = [("registered", "1/live.png"), ("pending", "1/live.png")]
        code, report = self.audit(keys, [("1/live.png", 1)], keys)
        self.assertEqual(code, 2)
        self.assertEqual(report["pendingDeletionConflicts"], ["1/live.png"])

    def test_s3_inventory_reuses_database_and_pending_deletion_checks(self):
        snapshots = [({"1/registered", "1/missing"}, {"1/pending"})] * 2
        inventory = {"1/registered": 1, "1/pending": 1, "1/unregistered": 1}
        with patch.object(maintenance, "read_media_storage_keys", side_effect=snapshots), \
                patch.object(maintenance, "read_s3_object_times", return_value=inventory) as read_s3, \
                patch.object(maintenance, "read_media_file_times") as read_local, \
                patch("time.time", return_value=100000):
            report = maintenance.audit_media([], 24, bucket="private", endpoint="http://127.0.0.1:8333", path_style=True)
        read_s3.assert_called_once_with("private", "http://127.0.0.1:8333", True)
        read_local.assert_not_called()
        self.assertEqual(report["missingOriginals"], ["1/missing"])
        self.assertEqual(report["unregisteredFiles"], ["1/unregistered"])

    def test_incomplete_inventory_exits_with_error_without_a_report(self):
        failure = subprocess.CalledProcessError(1, ["find"])
        with patch.object(maintenance, "read_media_storage_keys", return_value=(set(), set())), \
                patch.object(maintenance, "read_media_file_times", side_effect=failure), \
                patch("sys.argv", ["maintenance.py", "audit-media"]), \
                redirect_stderr(io.StringIO()), redirect_stdout(io.StringIO()) as output, \
                self.assertRaises(SystemExit) as error:
            maintenance.main()
        self.assertEqual(error.exception.code, 1)
        self.assertEqual(output.getvalue(), "")
