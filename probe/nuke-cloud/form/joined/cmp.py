# caps beside the film: cmp.py OUT film|sheet ... ; a sheet's first three marks are 22,45,60; then whole frames
import sys
from PIL import Image,ImageOps,ImageDraw
import numpy as np, subprocess
S=380
def film(t,box):
    subprocess.run(['ffmpeg','-y','-v','error','-ss',str(t-2),'-i','../../../etalon/etalon-long.mp4','-frames:v','1','l.png']); return Image.open('l.png').convert('L').crop(box).resize((S,S),3)
rows=[('film',[film(22,(139,330,299,490)),film(47,(90,190,336,436)),film(62,(80,142,330,392))])]
for f in sys.argv[2:]:
    n,q=f.split('=') if '=' in f else (f,'22,45,60'); q=q.split(',')
    i=Image.open(n).convert('L'); N=len(q); w=i.width//N; r=[]
    for k in range(N):
        if q[k] not in('22','45','60'): continue
        p=i.crop((k*w,0,(k+1)*w,i.height)); a=np.asarray(p).astype(int); d=np.abs(a-a[:,:1])>12; top=np.argmax(d.sum(1)>4); x=np.nonzero(d[top:top+int(.25*w)].any(0))[0]; c=(x[0]+x[-1])//2; h=int((x[-1]-x[0])*.56)
        r.append(p.crop((c-h,top-10,c+h,top-10+2*h)).resize((S,S),3))
    rows.append((n.split('/')[-1],r))
# films down the rows, or two sheets to a line
o=Image.new('L',(S*3*min(2,len(rows)),S*((len(rows)+1)//2))); dr=ImageDraw.Draw(o)
for m,(n,r) in enumerate(rows):
    for x,p in enumerate(r): o.paste(ImageOps.autocontrast(p,2),((m%2*3+x)*S,m//2*S))
    dr.text((m%2*3*S+6,m//2*S+6),n,fill=255)
o.save(sys.argv[1])
