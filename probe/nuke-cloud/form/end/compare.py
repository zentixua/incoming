"""compare.py OUT.mp4 [DIR] : four ground bursts over four air bursts, true time, one scale, one sky: the eye is set for all eight at once"""
import subprocess, sys, numpy as np
from PIL import Image, ImageDraw, ImageFont
F=lambda n:ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",n); K=(20,26,40); one=sys.argv[2] if len(sys.argv)>2 else None
C=[("s1g/1-0","1 кт, у земли"),("s15g/15-0","15 кт, у земли"),("s100g/100-0","100 кт, у земли"),("s1000g/1000-0","1 Мт, у земли"),("s1a/1-240","1 кт, в воздухе, 240 м"),("s15a/15-592","15 кт, в воздухе, 590 м"),("s100a/100-1114","100 кт, в воздухе, 1,1 км"),("s1000a/1000-2400","1 Мт, в воздухе, 2,4 км")]
P=[(one+"/"+p.split("/")[1] if one else p)+"-film" for p,_ in C]
def dims(p):
    try: return dict((a,float(b)) for a,b in (l.split() for l in open(p+"/dim.txt")))
    except OSError: return {}
D=[dims(p) for p in P]
def sheet(k):
    t=1+k/24 if k<696 else 30+(k-696)/4; n=f"f-{k:04d}"; d=max(q.get(n,0) for q in D); im=np.zeros((1080,1920,3),np.float32)
    for i,p in enumerate(P):
        try: a=(np.asarray(Image.open(f"{p}/{n}.png"),np.float32)/255)**2
        except OSError: continue
        x,y=480*(i%4),540*(i//4); c,g,b=a[:540],a[540:1080],a[1080:]; im[y:y+540,x:x+480]=1-(1-np.clip(c*(1-d)+g,0,1))*(1-b)
    im=Image.fromarray((np.clip(im,0,1)**.8*255).round().astype(np.uint8)); q=ImageDraw.Draw(im); w=K if d<.25 else (235,240,245)
    for i,(_,l) in enumerate(C): q.text((480*(i%4)+12,540*(i//4)+10),l,font=F(21),fill=w)
    q.text((12,46),f"{t:.0f} с",font=F(34),fill=w)
    if k>=696: q.text((12,90),"вшестеро быстрее",font=F(18),fill=w)
    q.line((400,490,400+2000/34,490),fill=w,width=3); q.text((429,484),"2 км",font=F(20),fill=w,anchor="ms"); return im
if __name__=="__main__":
    if one:
        o=Image.new("RGB",(1920,1620)); [o.paste(sheet(k).resize((960,540)),(960*(j%2),540*(j//2))) for j,k in enumerate((60,180,300,480,816,1176))]; o.save(sys.argv[1]); sys.exit()
    p=subprocess.Popen(["ffmpeg","-y","-v","error","-f","rawvideo","-pix_fmt","rgb24","-s","1920x1080","-r","24","-i","-","-c:v","libx264","-crf","17","-pix_fmt","yuv420p","-movflags","+faststart",sys.argv[1]],stdin=subprocess.PIPE)
    for k in range(1177): p.stdin.write(sheet(k).tobytes())
    p.stdin.close(); p.wait(); o=Image.new("RGB",(1920,2160)); [o.paste(sheet(k).resize((960,540)),(960*(j%2),540*(j//2))) for j,k in enumerate((0,24,72,216,456,696,816,1176))]; o.save(sys.argv[1][:-4]+".png")
