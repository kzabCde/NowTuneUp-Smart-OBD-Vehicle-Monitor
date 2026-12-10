import importlib.util
import json
import tempfile
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location("sync_website", Path(__file__).with_name("sync-website-release.py"))
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class WebsitePublicationTest(unittest.TestCase):
    def test_metadata_is_direct_and_no_release_json_required(self):
        value = module.website_metadata("1.20.0", 39, 123, "a" * 64, "Notes", "2026-12-10T00:00:00Z")
        self.assertEqual(value["downloadUrl"], "https://nowtuneup.com/downloads/NowTuneUp.apk?version=1.20.0")
        self.assertEqual(value["versionCode"], 39)
        self.assertEqual(value["sha256"], "a" * 64)
        with self.assertRaises(ValueError):
            module.website_metadata("1.20.0", 39, 123, "a" * 64, "", "2026-12-10T00:00:00Z")

    def test_version_and_build_must_increase(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            (root / "web/lib").mkdir(parents=True)
            (root / "android-app/app").mkdir(parents=True)
            (root / "web/lib/local-release.ts").write_text("export const localRelease: ReleaseInfo = " + json.dumps({"version": "1.19.9", "versionCode": 38}) + ";")
            gradle = root / "android-app/app/build.gradle.kts"
            gradle.write_text('versionCode = 39\nversionName = "1.20.0"')
            self.assertEqual(module.next_version(root, "1.20.0"), 39)
            with self.assertRaises(ValueError):
                module.next_version(root, "1.19.9")
            gradle.write_text('versionCode = 38\nversionName = "1.20.0"')
            with self.assertRaises(ValueError):
                module.next_version(root, "1.20.0")
