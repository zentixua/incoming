mkdir -p /root/solve; cd /root/solve
[ -x /root/.local/bin/uv ] || curl -LsSf https://astral.sh/uv/install.sh | sh
/root/.local/bin/uv venv -q --python 3.12 /root/v && /root/.local/bin/uv pip install -q --python /root/v/bin/python warp-lang==1.20.1 numpy scipy pillow imageio-ffmpeg && echo ready
