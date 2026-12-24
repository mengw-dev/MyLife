"""Test the Windows release switch without touching GitHub."""
from contextlib import chdir
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from windows import replace_release as release


class WindowsReleaseTest(unittest.TestCase):
    def setUp(self):
        folder = self.enterContext(TemporaryDirectory())
        self.enterContext(chdir(folder))
        with ZipFile(release.ARCHIVE, "w") as archive:
            archive.writestr("version.txt", "v1.0.2 (abc)")
        Path(release.FILES[1]).write_text("checksum")
        self.assets = {1: release.FILES[0], 2: release.FILES[1],
                       3: "mysql-8.4.13.1.tar.gz", 4: "OpenJDK21U-jdk-sources_21.0.13.1_2.tar.gz"}
        self.enterContext(patch.object(release, "api", self.request))
        self.enterContext(patch.object(release, "run", self.upload))
        self.promote = self.enterContext(patch.object(release, "promote"))
        self.fail_digest = False
        self.main = "abc"

    def request(self, route, *options):
        if route == "releases/latest":
            return dict(id=12, tag_name="v1.0.2", draft=False, prerelease=False,
                        assets=[dict(id=i, name=n) for i, n in self.assets.items()])
        if route.startswith("git/ref/"):
            return {"object": {"sha": self.main if route.endswith("/main") else "old"}}
        if route == "releases/12/assets":
            return [dict(id=i, name=n, state="uploaded",
                         digest="bad" if self.fail_digest else release.digest(Path(n)))
                    for i, n in self.assets.items() if n.startswith("upload-")]
        self.assertTrue(route.startswith("releases/assets/"))
        key = int(route.split("/")[-1])
        if options == ("-X", "DELETE"):
            del self.assets[key]
        else:
            self.assertEqual(options[:3], ("-X", "PATCH", "-f"))
            name = options[3].removeprefix("name=")
            self.assertNotIn(name, self.assets.values())
            self.assets[key] = name

    def upload(self, *args):
        self.assertEqual(args[:4], ("gh", "release", "upload", "v1.0.2"))
        self.assets[max(self.assets) + 1] = args[-1]

    def test_replace_keeps_names_and_runtime_sources(self):
        release.replace("v1.0.2", "abc", "7")
        self.assertEqual(self.assets, {3: "mysql-8.4.13.1.tar.gz",
                                      4: "OpenJDK21U-jdk-sources_21.0.13.1_2.tar.gz",
                                      5: release.FILES[0], 6: release.FILES[1]})
        self.promote.assert_called_once_with("v1.0.2", "abc", "old")

    def test_digest_mismatch_leaves_old_files(self):
        original = self.assets.copy()
        self.fail_digest = True
        with self.assertRaisesRegex(ValueError, "校验失败"):
            release.replace("v1.0.2", "abc", "7")
        self.assertEqual(self.assets, original)
        self.promote.assert_not_called()

    def test_tag_rejected_restores_both_downloads(self):
        original = self.assets.copy()
        self.promote.side_effect = RuntimeError("tag changed")
        with self.assertRaisesRegex(RuntimeError, "tag changed"):
            release.replace("v1.0.2", "abc", "7")
        self.assertEqual(self.assets, original)

    def test_outdated_build_and_wrong_version_cannot_publish(self):
        self.main = "new"
        with self.assertRaisesRegex(ValueError, "main"):
            release.replace("v1.0.2", "abc", "7")
        for version in ("v1.0.3", "v1.0.2-rc", "--help"):
            with self.assertRaises(ValueError):
                release.replace(version, "abc", "7")
        self.promote.assert_not_called()
