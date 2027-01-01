# caps beside the film at 22, 45, 60 s, grey, one size: cmp.sh "sheets with marks 22,45,60"
uv run --with pillow --with numpy python - $1 2>/dev/null <<'P'
import sys,subprocess
from PIL import Image,ImageOps
S=420
def film(t,box):
    subprocess.run(['ffmpeg','-y','-v','error','-ss',str(t-2),'-i','../../../etalon/etalon-long.mp4','-frames:v','1','l.png'])
    return Image.open('l.png').convert('L').crop(box).resize((S,S),3)
rows=[[film(22,(139,330,299,490)),film(47,(90,190,336,436)),film(62,(80,142,330,392))]]
for f in sys.argv[1:]:
    i=Image.open(f).convert('L'); n=3; w=i.width//n; r=[]
    import numpy as np
    for k in range(3):
        p=i.crop((k*w,0,(k+1)*w,i.height)); a=np.asarray(p).astype(int)
        # top of the cloud: first row unlike its edge column
        d=np.abs(a-a[:,:1])>12; top=np.argmax(d.sum(1)>4); rr=d[top:top+int(.25*w)].any(0); x=np.nonzero(rr)[0]; c=(x[0]+x[-1])//2; h=int((x[-1]-x[0])*.56)
        r.append(p.crop((c-h,top-10,c+h,top-10+2*h)).resize((S,S),3))
    rows.append(r)
o=Image.new('L',(3*S,len(rows)*S))
for y,r in enumerate(rows):
    for x,p in enumerate(r): o.paste(ImageOps.autocontrast(p,2),(x*S,y*S))
o.save('cmp.png')
P
