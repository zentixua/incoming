"""tools/rc_instance.py: a candidate never touches the playing instance, and its test instance stops after the release."""
import hashlib
import http.server
import os
import shutil
import subprocess
import sys
import tempfile
import threading
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import rc_instance  # noqa: E402

PACKWIZ = 'PreLaunchCommand="$INST_JAVA" -jar packwiz-installer-bootstrap.jar https://raw.githubusercontent.com/zentixua/open-skies-friends/main/pack/pack.toml'


def tree_digest(root):
    h = hashlib.sha256()
    for p in sorted(Path(root).rglob("*")):
        h.update(str(p.relative_to(root)).encode())
        if p.is_file():
            h.update(p.read_bytes())
    return h.hexdigest()


def mod_jar(path, version):
    with zipfile.ZipFile(path, "w") as z:
        z.writestr("META-INF/neoforge.mods.toml", f'modLoader="javafml"\n[[mods]]\nmodId="incoming"\nversion="{version}"\n')
    return path


@unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "needs a JDK")
class RcInstanceTest(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp)
        self.main = self.tmp / "instances" / "Open-Skies"
        mc = self.main / "minecraft"
        for d in ("mods", "saves/World", "config", "shaderpacks", ".voxy"):
            (mc / d).mkdir(parents=True)
        (self.main / "instance.cfg").write_text(f"[General]\nname=Open Skies\nOverrideCommands=true\n{PACKWIZ}\nMaxMemAlloc=6144\n")
        (self.main / "mmc-pack.json").write_text("{}")
        mod_jar(mc / "mods" / "incoming-3.14.0.jar", "3.14.0")
        (mc / "mods" / "create-6.0.10.jar").write_bytes(b"create")
        (mc / "saves" / "World" / "level.dat").write_bytes(b"world")
        (mc / "options.txt").write_text("fov:0.0\n")
        (mc / "servers.dat").write_bytes(b"servers")
        (mc / "packwiz.json").write_text("{}")
        self.rc = mod_jar(self.tmp / "incoming-3.14.1.jar", "3.14.1")

    def test_playing_instance_untouched_and_test_instance_made(self):
        before = tree_digest(self.main)
        target = rc_instance.make(self.rc, main=self.main)
        self.assertEqual(before, tree_digest(self.main), "the playing instance changed")
        self.assertTrue(rc_instance.auto_updates(self.main))
        self.assertFalse(rc_instance.auto_updates(target))
        cfg = (target / "instance.cfg").read_text()
        self.assertIn('PreLaunchCommand=\\"$INST_JAVA\\" -jar rc-guard.jar 3.14.1', cfg)
        self.assertIn("name=Open Skies RC 3.14.1 (test)", cfg)
        self.assertIn("MaxMemAlloc=6144", cfg)
        mc = target / "minecraft"
        self.assertEqual(sorted(p.name for p in (mc / "mods").iterdir()), ["create-6.0.10.jar", "incoming-3.14.1.jar"])
        for absent in ("saves", ".voxy", "packwiz.json"):
            self.assertFalse((mc / absent).exists(), absent)
        self.assertTrue((mc / "options.txt").is_file() and (mc / "servers.dat").is_file())
        self.assertTrue((mc / "rc-guard.jar").is_file())
        # a newer candidate refreshes the test instance only
        rc2 = mod_jar(self.tmp / "incoming-3.14.2.jar", "3.14.2")
        rc_instance.make(rc2, main=self.main)
        self.assertEqual(before, tree_digest(self.main))
        self.assertEqual(sorted(p.name for p in (mc / "mods").iterdir()), ["create-6.0.10.jar", "incoming-3.14.2.jar"])
        self.assertTrue(any((mc / "incoming-backup").rglob("incoming-3.14.1.jar")))

    def test_refuses_the_playing_instance(self):
        before = tree_digest(self.main)
        with self.assertRaises(SystemExit):
            rc_instance.make(self.rc, main=self.main, name="Open-Skies")
        self.assertEqual(before, tree_digest(self.main))

    def guard(self, target, url):
        return subprocess.run(["java", "-jar", str(target / "minecraft" / "rc-guard.jar"), "3.14.1", url],
                              capture_output=True, text=True, timeout=60)

    def test_guard_stops_the_test_build_once_the_pack_has_it(self):
        target = rc_instance.make(self.rc, main=self.main)
        served = {"body": b""}

        class Handler(http.server.BaseHTTPRequestHandler):
            def do_GET(self):
                self.send_response(200)
                self.end_headers()
                self.wfile.write(served["body"])

            def log_message(self, *args):
                pass

        server = http.server.HTTPServer(("127.0.0.1", 0), Handler)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.shutdown)
        url = f"http://127.0.0.1:{server.server_port}/incoming.pw.toml"
        for pack, code in (("3.14.0", 0), ("3.14.1", 1), ("3.15.0", 1)):
            served["body"] = f'name = "Incoming"\nfilename = "incoming-{pack}.jar"\nside = "both"\n'.encode()
            r = self.guard(target, url)
            self.assertEqual(code, r.returncode, (pack, r.stdout, r.stderr))
        # offline: the test build starts
        self.assertEqual(0, self.guard(target, "http://127.0.0.1:9/none").returncode)


if __name__ == "__main__":
    unittest.main()
