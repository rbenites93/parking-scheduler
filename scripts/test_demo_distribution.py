import tempfile
from pathlib import Path
import unittest

from demo_distribution import check_history, read_version


class DistributionTest(unittest.TestCase):
    def test_baseline_and_version_syntax(self):
        with tempfile.TemporaryDirectory() as folder:
            config = Path(folder) / "version"
            for version, code in [("0.1.5", 3), ("branch/x", 4), ("0.1.6", 2_100_000_001)]:
                config.write_text(f"versionName={version}\nversionCode={code}\n")
                with self.assertRaises(ValueError):
                    read_version(config)
            config.write_text("versionName=0.1.6\nversionCode=4\n")
            self.assertEqual(read_version(config), ("0.1.6", 4))

    def test_distribution_floor_requires_growing_codes_on_new_commits(self):
        cert = "a" * 64
        old_commit = "b" * 40
        new_commit = "c" * 40
        rows = [("demo-distribution/12", "tag", old_commit, f"cert-sha256={cert}")]
        check_history(12, old_commit, cert, rows)
        check_history(13, new_commit, cert, rows)
        for code in [4, 11, 12]:
            with self.assertRaises(ValueError):
                check_history(code, new_commit, cert, rows)
        with self.assertRaises(ValueError):
            check_history(13, new_commit, "f" * 64, rows)

    def test_invalid_pin_and_unannotated_tags_fail(self):
        with self.assertRaises(ValueError):
            check_history(4, "b" * 40, "", [])
        with self.assertRaises(ValueError):
            check_history(4, "b" * 40, "a" * 64, [("demo-distribution/3", "commit", "", "")])


if __name__ == "__main__":
    unittest.main()
