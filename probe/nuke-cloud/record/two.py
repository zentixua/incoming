import sys
from PIL import Image
a=[Image.open(f) for f in sys.argv[2:]]; o=Image.new("RGB",(max(x.width for x in a),530*len(a)))
for i,x in enumerate(a): o.paste(x.crop((0,250,x.width,780)),(0,530*i))
o.save(sys.argv[1])
