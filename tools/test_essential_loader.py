"""Essential's auto-update is off in every game directory the tools launch: python3 -m unittest discover -s tools -p 'test_essential_loader.py'."""
import os
import re
import tempfile
import unittest

import essential_loader

TOOLS = os.path.dirname(os.path.abspath(__file__))
# every launcher that prepares or starts a client game directory, and the way it calls the helper
LAUNCHERS = {
    "prod_client.py": r"essential_loader\.disable_auto_update\(",  # look gate and other pack copies
    "stand/client.py": r"essential_loader\.disable_auto_update\(",
    "stress.sh": r'(?m)^\s*python3 "\$ROOT/tools/essential_loader\.py"',
    "client_scenario.sh": r"essential_loader\.py",
    "dev_client.sh": r"essential_loader\.py",
    "sandbox.sh": r"essential_loader\.py",
    "mp_scenario.sh": r"essential_loader\.py",
    "trailer/record.sh": r"essential_loader\.py",
}


class HelperTest(unittest.TestCase):
    def props(self, d):
        with open(os.path.join(d, "essential", "essential-loader.properties")) as f:
            return f.read()

    def test_creates_file_and_directory(self):
        with tempfile.TemporaryDirectory() as d:
            essential_loader.disable_auto_update(d)
            self.assertEqual(self.props(d), "autoUpdate=false\n")

    def test_keeps_other_keys_and_comments(self):
        with tempfile.TemporaryDirectory() as d:
            os.makedirs(os.path.join(d, "essential"))
            with open(os.path.join(d, "essential", "essential-loader.properties"), "w") as f:
                f.write("# note\nstage=stable\nautoUpdate=true\nother = 1\nautoUpdate=true\n")
            essential_loader.disable_auto_update(d)
            self.assertEqual(self.props(d), "# note\nstage=stable\nautoUpdate=false\nother = 1\n")
            essential_loader.disable_auto_update(d)  # idempotent
            self.assertEqual(self.props(d).count("autoUpdate"), 1)

    def test_appends_when_key_missing(self):
        with tempfile.TemporaryDirectory() as d:
            os.makedirs(os.path.join(d, "essential"))
            with open(os.path.join(d, "essential", "essential-loader.properties"), "w") as f:
                f.write("stage=stable")
            essential_loader.disable_auto_update(d)
            self.assertEqual(self.props(d), "stage=stable\nautoUpdate=false\n")


    def test_refuses_the_players_instance(self):
        with tempfile.TemporaryDirectory() as d:
            real = essential_loader.paths.MC
            essential_loader.paths.MC = d
            try:
                with self.assertRaises(ValueError):
                    essential_loader.disable_auto_update(d)
            finally:
                essential_loader.paths.MC = real
            self.assertFalse(os.path.exists(os.path.join(d, "essential")))

    def test_whitespace_separator_and_latin1(self):
        with tempfile.TemporaryDirectory() as d:
            os.makedirs(os.path.join(d, "essential"))
            with open(os.path.join(d, "essential", "essential-loader.properties"), "wb") as f:
                f.write(b"#autoUpdate=true\nautoUpdate true\nname=caf\xe9\n")
            essential_loader.disable_auto_update(d)
            with open(os.path.join(d, "essential", "essential-loader.properties"), "rb") as f:
                self.assertEqual(f.read(), b"#autoUpdate=true\nautoUpdate=false\nname=caf\xe9\n")


class LauncherTest(unittest.TestCase):
    def test_every_launcher_calls_helper(self):
        for name, pattern in LAUNCHERS.items():
            with self.subTest(launcher=name):
                with open(os.path.join(TOOLS, name), encoding="utf-8") as f:
                    self.assertTrue(re.search(pattern, f.read()), f"{name} no longer calls essential_loader")


if __name__ == "__main__":
    unittest.main()
