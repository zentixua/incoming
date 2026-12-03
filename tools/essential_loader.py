#!/usr/bin/env python3
"""Essential's update prompt hangs windowless clients: every game directory a tool prepares or launches gets
essential/essential-loader.properties with autoUpdate=false (other keys and comments stay).

Python: essential_loader.disable_auto_update(game_dir); shell: python3 tools/essential_loader.py <game_dir>...
Never pass Artem's own instance (tools/paths.py MC_DIR): only copies and directories the tools create."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import paths  # noqa: E402

KEY = "autoUpdate"
VALUE = "false"


def disable_auto_update(game_dir):
    """Set autoUpdate=false in <game_dir>/essential/essential-loader.properties, creating file and directory."""
    if os.path.realpath(game_dir) == os.path.realpath(paths.MC):
        raise ValueError(f"{game_dir} is the player's own instance: only copies are prepared")
    folder = os.path.join(game_dir, "essential")
    path = os.path.join(folder, "essential-loader.properties")
    os.makedirs(folder, exist_ok=True)
    lines = []
    if os.path.exists(path):
        with open(path, encoding="utf-8", errors="surrogateescape") as f:
            lines = f.read().splitlines()
    out, seen = [], False
    for ln in lines:
        s = ln.strip()
        if s and not s.startswith(("#", "!")) and re.split(r"[=:\s]", s, 1)[0] == KEY:
            if not seen:
                out.append(f"{KEY}={VALUE}")
            seen = True  # a duplicate of the key is dropped
        else:
            out.append(ln)
    if not seen:
        out.append(f"{KEY}={VALUE}")
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8", errors="surrogateescape") as f:
        f.write("\n".join(out) + "\n")
    os.replace(tmp, path)
    return path


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit("usage: essential_loader.py <game_dir>...")
    for d in sys.argv[1:]:
        disable_auto_update(d)
