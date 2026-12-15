import tempfile
import unittest
from pathlib import Path

import check_bom_versions as check


def pom(properties):
    body = "".join(f"<{k}>{v}</{k}>" for k, v in properties.items())
    return f'<project xmlns="http://maven.apache.org/POM/4.0.0"><properties>{body}</properties></project>'


class CheckBomVersionsTest(unittest.TestCase):
    def run_check(self, bom, root):
        with tempfile.TemporaryDirectory() as d:
            Path(d, "bom.xml").write_text(pom(bom))
            Path(d, "root.xml").write_text(pom(root))
            return check.mismatches(Path(d, "bom.xml"), Path(d, "root.xml"))

    def test_equal_versions_pass(self):
        self.assertEqual([], self.run_check(
            {"jackson.version": "2.23.1", "slf4j-api.version": "2.0.20", "hamcrest.version": "3.0"},
            {"jackson.version": "2.23.1", "slf4j.version": "2.0.20"}))

    def test_different_version_fails(self):
        problems = self.run_check({"jackson.version": "2.23.1"}, {"jackson.version": "2.23.0"})
        self.assertEqual(1, len(problems))
        self.assertIn("jackson.version", problems[0])

    def test_renamed_property_is_compared(self):
        self.assertEqual(1, len(self.run_check({"mockito.version": "5.25.0"}, {"mockito-core.version": "5.24.0"})))

    def test_property_missing_from_root_fails(self):
        self.assertEqual(1, len(self.run_check({"guava.version": "33.8.0-jre"}, {})))


if __name__ == "__main__":
    unittest.main()
