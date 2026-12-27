"""Project and game paths — the only place they are defined.

Overridden by environment variables:
  PRISM_DIR  Prism Launcher data folder
  MC_DIR     .minecraft folder of the instance

From shell:  python3 tools/paths.py MC
"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MOD = os.path.join(ROOT, "mod")
DIST = os.path.join(ROOT, "dist")

INSTANCE = "Open-Skies"  # the host's pack instance folder under Prism instances/
PRISM = os.path.expanduser(os.environ.get("PRISM_DIR", "~/.var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher"))
MC = os.environ.get("MC_DIR", os.path.join(PRISM, "instances", INSTANCE, "minecraft"))
MODS = os.path.join(MC, "mods")
JAVA = os.path.join(PRISM, "java", "java-runtime-delta")

if __name__ == "__main__":
    print(globals()[sys.argv[1]])
