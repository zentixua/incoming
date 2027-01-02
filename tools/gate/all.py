import glob,sys
from PIL import Image
d=sys.argv[1]
a=Image.open(f'/tmp/g/{d}/gate/sheet_mp-gate-a.png'); a=a.resize((960,a.height//2)); f=sorted(glob.glob(f'/tmp/g/{d}w/*.png'))
s=Image.new('RGB',(1920,max(a.height,270*((len(f)+1)//2)))); s.paste(a,(0,0))
for i,p in enumerate(f): s.paste(Image.open(p).convert('RGB').resize((480,270)),(960+480*(i%2),270*(i//2)))
s.save(f'/tmp/g/{d}all.png'); print([x[-20:-4] for x in f])
