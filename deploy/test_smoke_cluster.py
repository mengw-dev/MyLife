"""Offline checks only: never start Compose or contact a running service."""
import hashlib
import io
import json
import unittest
import zipfile

from smoke_cluster import PNG, assert_archive_contents


def fixture(*, media_ids=("p",), digest=None, image=PNG):
    records = {
        "diaries": [{"id": "d", "mediaIds": media_ids}],
        "photos": [{
            "metadata": {"id": "p"},
            "sha256": digest or hashlib.sha256(PNG).hexdigest(),
            "path": "photos/example.png",
        }],
    }
    output = io.BytesIO()
    with zipfile.ZipFile(output, "w") as archive:
        archive.writestr("records.json", json.dumps(records))
        archive.writestr("photos/example.png", image)
    return output.getvalue()


class ArchiveSmokeTest(unittest.TestCase):
    def test_complete_archive(self):
        assert_archive_contents(fixture(), "d", "p")

    def test_inconsistent_archive_fails_even_in_optimized_mode(self):
        for changes in ({"media_ids": []}, {"digest": "wrong"}, {"image": b"wrong"}):
            with self.subTest(changes=changes), self.assertRaises(AssertionError):
                assert_archive_contents(fixture(**changes), "d", "p")
