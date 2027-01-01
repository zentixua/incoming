#!/usr/bin/env bash
# The solve on a rented card (skill rented-gpu): gpubox up NAME --no-graphics --vram 12 --for "WHAT" --setup tools/nuke_solve/box.sh
# then: gpubox put NAME tools/nuke_solve/solve.py /root/solve/solve.py (look.py, measure.py too); gpubox run NAME 'cd /root/solve && uv run -q solve.py …' --bg
set -eu
curl -LsSf https://astral.sh/uv/install.sh | sh
ln -sf /root/.local/bin/uv /usr/local/bin/uv
mkdir -p /root/solve && cd /root/solve
# the same packages the solver names, so that its first start finds them here
uv run -q --with numpy --with scipy --with warp-lang --with cantera --with pillow python -c "import warp as wp; wp.init()"
