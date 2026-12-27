"""Runs RD_SCRIPT inside RenderDoc's own Python (tools/renderdoc.sh) and leaves before its window works: its output to RD_OUT, its exit code to RD_RC."""
import os
import runpy
import sys
import traceback

sys.stdout = sys.stderr = open(os.environ["RD_OUT"], "a", buffering=1)
code = 0
try:
    runpy.run_path(os.environ["RD_SCRIPT"], run_name="__main__")
except SystemExit as e:
    code = e.code if isinstance(e.code, int) else 0 if e.code is None else 1
    if isinstance(e.code, str):
        print(e.code)
except BaseException:
    traceback.print_exc()
    code = 1
sys.stdout.flush()
with open(os.environ["RD_RC"], "w") as f:
    f.write(str(code))
os._exit(0)
