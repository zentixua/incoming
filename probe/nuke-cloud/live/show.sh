cd /root/solve
P="uv run -q --with warp-lang --with numpy --with scipy --with pillow python live2.py --nx 160 --nz 128 --h0 10 --fine 2 --start 1 --first c.02 --dlump .5 --surge .2 --rough .03 --stir 5 --back .6 --times 14,22,60,120,150"
g(){ n=$1; shift; $P --out r/$n "$@" > r/$n.txt 2>&1; echo "== $n $*"; grep -hE "^ .*step|Error|error|memory" r/$n.txt | sed "s/views.*//"; }
ST="--stills 3,6,10,14,22,60,150"
rm -rf r/L1 r/L2 r/L3 r/LW r/T1 r/T0
g L1 --film 1 $ST; g L2 --seed 2 $ST; g L3 --seed 3 $ST
g LW --wind 5 --wind5 20 --px 14 --stills 60,150 --nx 224
g T1; g T0 --fine 0
echo ALLDONE
