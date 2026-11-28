#!/usr/bin/env python3
"""After a release: the host's Prism instance is back on the pack's auto-update and plays the released jar.

A release candidate tested in the host's instance needs the pack's auto-update (Prism PreLaunchCommand running
packwiz-installer-bootstrap) disabled and a test jar in mods/. Left that way, the host keeps playing the candidate:
he judges a build that is not the release and never gets pack updates. A release is reported done only when

  python3 tools/host_sync_check.py v<version>            # on the laptop, right after the release

passes: the PreLaunchCommand runs packwiz again and, once the host has launched the game since the release, the
instance's incoming jar is byte-identical to the released one (until that launch it reports the jar as pending).
Exit 0 pass, 1 fail, 2 pending (auto-update on, jar not yet replaced).
"""
import argparse
import hashlib
import os
import re
import subprocess
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import paths  # noqa: E402

PACKWIZ = "packwiz-installer-bootstrap.jar"
# The whole command must be the bootstrap's own run (a prefix like `true ||` or `#` disables it)
RUN = re.compile(r'^\\?"\$INST_JAVA\\?"\s+-jar\s+' + re.escape(PACKWIZ) + r'\s+https://\S+$')


def setting(cfg_text, key):
    """An instance.cfg value ('' when absent)."""
    for line in cfg_text.splitlines():
        if line.startswith(key + "="):
            return line.split("=", 1)[1].strip()
    return ""


def auto_update(cfg_text):
    """Prism runs the instance's PreLaunchCommand only with OverrideCommands=true (unticked: the old line stays)."""
    return setting(cfg_text, "OverrideCommands") == "true" and bool(RUN.match(setting(cfg_text, "PreLaunchCommand")))


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def incoming_jars(mods_dir):
    return sorted(os.path.join(mods_dir, n) for n in os.listdir(mods_dir)
                  if n.startswith("incoming-") and n.endswith(".jar"))


def judge(cfg_text, jar_shas, release_sha):
    """(code, lines): 0 pass, 1 fail, 2 pending. Pure: tested without Prism or GitHub."""
    lines, code = [], 0
    if not auto_update(cfg_text):
        lines.append(f"FAIL pack auto-update is off: OverrideCommands {setting(cfg_text, 'OverrideCommands')!r}, "
                     f"PreLaunchCommand {setting(cfg_text, 'PreLaunchCommand')!r}; it must run {PACKWIZ}")
        code = 1
    else:
        lines.append("ok   pack auto-update is on")
    if not jar_shas and code == 0:
        lines.append("WAIT mods/ holds no incoming jar: the next launch installs it")
        return 2, lines
    if len(jar_shas) != 1:
        lines.append(f"FAIL mods/ holds {len(jar_shas)} incoming jars: {', '.join(jar_shas) or 'none'}")
        return 1, lines
    (name, sha), = jar_shas.items()
    if sha == release_sha:
        lines.append(f"ok   {name} is the released jar")
    elif code == 0:
        lines.append(f"WAIT {name} is not the released jar yet (sha {sha[:12]} vs {release_sha[:12]}): the next launch updates it")
        code = 2
    else:
        lines.append(f"FAIL {name} is not the released jar (sha {sha[:12]} vs {release_sha[:12]}) and nothing will update it")
    return code, lines


def release_sha(tag):
    with tempfile.TemporaryDirectory() as d:
        subprocess.run(["gh", "release", "download", tag, "-R", "zentixua/incoming", "-p", "incoming-*.jar", "-D", d],
                       check=True, capture_output=True)
        (jar,) = [os.path.join(d, n) for n in os.listdir(d)]
        return sha256(jar)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("tag", help="released tag, e.g. v3.14.1")
    a = p.parse_args()
    cfg = os.path.join(os.path.dirname(paths.MC), "instance.cfg")
    with open(cfg, encoding="utf-8") as f:
        text = f.read()
    shas = {os.path.basename(j): sha256(j) for j in incoming_jars(paths.MODS)}
    code, lines = judge(text, shas, release_sha(a.tag))
    print("\n".join(lines))
    return code


if __name__ == "__main__":
    sys.exit(main())
