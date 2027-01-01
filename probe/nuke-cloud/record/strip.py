import sys
from PIL import Image
rows=sys.argv[2].split(','); fr=[int(x) for x in sys.argv[3].split(',')]
o=Image.new('RGB',(300*len(fr),330*len(rows)))
for j,r in enumerate(rows):
    for i,f in enumerate(fr): o.paste(Image.open(f'/root/solve/src/{r}/f{f:03d}.png').convert('RGB').crop((150,450,450,780)),(300*i,330*j))
o.save(sys.argv[1])
