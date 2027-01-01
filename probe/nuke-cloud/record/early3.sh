cd /root/solve
for s in 1 2 3; do uv run -q early.py --out src/g$s --cell 12 --till 3 --film 0 --cfl 0.45 --nz 144 --small 0.9 --seed $s --show 1 > src/g$s.log 2>&1; mkdir -p src/Q$s; /root/v/bin/python joint.py src/g$s src/Q$s > /dev/null; done
