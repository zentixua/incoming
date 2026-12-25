"""Excluded mods never reach a launched copy: python3 -m unittest discover -s tools -p 'test_headless_mods.py'."""
import os
import re
import tempfile
import unittest
import zipfile
from unittest import mock

import headless_mods

TOOLS = os.path.dirname(os.path.abspath(__file__))


def jar(path, mod_id, kind="toml"):
    with zipfile.ZipFile(path, "w") as z:
        if kind == "toml":
            z.writestr("META-INF/neoforge.mods.toml", f'modLoader="javafml"\n[[mods]]\nmodId="{mod_id}"\n')
        else:
            z.writestr("fabric.mod.json", f'{{"id": "{mod_id}"}}')


class PruneTest(unittest.TestCase):
    def test_excluded_by_id_not_by_file_name(self):
        with tempfile.TemporaryDirectory() as d:
            jar(os.path.join(d, "innocent-name.jar"), "essential")
            jar(os.path.join(d, "Essential-fabric.jar"), "sodium")  # named like it, not it
            jar(os.path.join(d, "loader.jar"), "essential-loader")
            jar(os.path.join(d, "fab.jar"), "essential", kind="fabric")
            with open(os.path.join(d, "broken.jar"), "wb") as f:
                f.write(b"not a zip")
            with mock.patch.object(headless_mods.paths, "MODS", "/elsewhere"):
                removed = headless_mods.prune(d)
            self.assertEqual(removed, ["fab.jar", "innocent-name.jar", "loader.jar"])
            self.assertEqual(sorted(os.listdir(d)), ["Essential-fabric.jar", "broken.jar"])

    def test_refuses_the_players_mods(self):
        with tempfile.TemporaryDirectory() as d:
            jar(os.path.join(d, "e.jar"), "essential")
            with mock.patch.object(headless_mods.paths, "MODS", d):
                with self.assertRaises(ValueError):
                    headless_mods.prune(d)
            self.assertTrue(os.path.exists(os.path.join(d, "e.jar")))

    def test_every_excluded_mod_has_a_reason(self):
        for mod_id, reason in headless_mods.EXCLUDED.items():
            self.assertTrue(reason.strip(), mod_id)


class CopyTest(unittest.TestCase):
    def test_prod_client_copy_has_no_excluded_mod(self):
        import prod_client
        with tempfile.TemporaryDirectory() as mc, tempfile.TemporaryDirectory() as out:
            os.makedirs(os.path.join(mc, "mods"))
            with open(os.path.join(mc, "options.txt"), "w") as f:
                f.write("lang:en_us\n")
            jar(os.path.join(mc, "mods", "essential.jar"), "essential")
            jar(os.path.join(mc, "mods", "sodium.jar"), "sodium")
            dest = os.path.join(out, "copy")
            with mock.patch.object(prod_client.paths, "MC", mc):
                prod_client.copy_instance(dest, None)
            self.assertEqual(os.listdir(os.path.join(dest, "mods")), ["sodium.jar"])
            self.assertEqual(os.listdir(os.path.join(mc, "mods")).count("essential.jar"), 1)  # instance untouched

    def test_prod_client_prunes_copy_and_no_copy(self):
        with open(os.path.join(TOOLS, "prod_client.py"), encoding="utf-8") as f:
            self.assertEqual(len(re.findall(r"(?m)^\s*headless_mods\.prune\(", f.read())), 2)  # copy and --no-copy

    def test_voice_chat_never_opens_the_microphone(self):
        import prod_client
        with tempfile.TemporaryDirectory() as mc, tempfile.TemporaryDirectory() as dest:
            with mock.patch.object(prod_client.paths, "MC", mc):
                prod_client.no_microphone(dest)  # no config yet
                path = os.path.join(dest, "config", "voicechat", "voicechat-client.properties")
                with open(path, encoding="utf-8") as f:
                    self.assertEqual(f.read(), "disabled=true\n")
                with open(path, "w", encoding="utf-8") as f:
                    f.write("# off?\ndisabled=false\nvoice_chat_volume=1.0\n")
                prod_client.no_microphone(dest)
                with open(path, encoding="utf-8") as f:
                    self.assertEqual(f.read(), "# off?\nvoice_chat_volume=1.0\ndisabled=true\n")
                with self.assertRaises(ValueError):
                    prod_client.no_microphone(mc)

    def test_every_launch_closes_the_microphone(self):
        with open(os.path.join(TOOLS, "prod_client.py"), encoding="utf-8") as f:
            self.assertRegex(f.read(), r"(?m)^    no_microphone\(dest\)")


if __name__ == "__main__":
    unittest.main()
