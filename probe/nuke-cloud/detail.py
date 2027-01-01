# Detail of a cap by size: contrast of light and dark in bands of lump size, as shares of the cap's width.
# uv run --with pillow --with numpy --with scipy python ways/detail.py name=file:x0,y0,x1,y1 ...   (a box inside the cap; cap width in px after '@')
import sys,numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter as G
bands=[(.03,.06),(.06,.12),(.12,.25)]
for a in sys.argv[1:]:
    n,r=a.split('=',1); f,b=r.rsplit(':',1); b,w=b.split('@'); b=[int(x) for x in b.split(',')]; w=float(w)
    i=Image.open(f).convert('L'); k=240/w; i=np.asarray(i.resize((round(i.width*k),round(i.height*k)),3),float); i=G(i,2.)      # one sharpness for all
    x0,y0,x1,y1=[round(v*k) for v in b]; m=i[y0:y1,x0:x1]; s=m.std()
    out=[(G(i,lo*240/2)-G(i,hi*240/2))[y0:y1,x0:x1].std()/m.mean() for lo,hi in bands]
    print(f'{n:10s}',' '.join(f'{o:.3f}' for o in out),' all %.3f'%(s/m.mean()))
