#!/usr/bin/env python3
"""Blind line-up: real clouds and ours, made alike, so that only the cloud can tell them apart.
  uv run --with numpy,scipy,pillow,opencv-python-headless python lineup.py [way ...]   [--foot]   (default: form live game)
--foot keeps the dust skirt. Without it the lowest 11 % of every cloud is cut off, because the skirt is lost on some films
and its presence alone would tell.
A way is a folder ways/show/<way>/ with a-*.png and b-*.png (ways/SHOW.md). Each way gives one cloud a phase.
Out: lineup/<phase>.png, lineup/<phase>/<number>.png, KEY.json (never show it to the judge)."""
import sys,os,json,random,subprocess,glob,shutil
import numpy as np,cv2
from scipy import ndimage as ni
H0=os.path.dirname(os.path.abspath(__file__));SH=os.path.join(H0,'..','ways','show')
SEED=20270101;OUT=400;SKY=.30;FOOT=.11   # FOOT: this share of the height is cut off below, see --foot
AB='AtomicBlastsOperationsG';UK='gov.doe.0800015';TP='wzc0BHmiWjA';CH='Red_Chin';SV='tmp4dvj'
# film pictures are taken 640 wide. Each: burst, film, film second, rough outline by hand (the cloud is cut out inside it)
R={
'early':[
('charlie',AB,281,[[(140,40),(400,40),(400,235),(140,235)],[(232,305),(320,305),(330,345),(560,350),(560,385),(30,385),(30,345),(225,345)]],1.1),
('dog',AB,342,[[(150,105),(370,105),(370,262),(150,262)],[(242,332),(300,332),(305,385),(480,390),(480,418),(50,418),(50,390),(240,385)]],1.1),
('tumbler','gov.doe.0800011',1545.5,[(195,60),(405,60),(400,232),(340,240),(325,350),(540,350),(540,412),(10,412),(10,370),(260,350),(262,240),(195,215)]),
('teapot',TP,1050.5,[(262,98),(365,98),(365,162),(490,182),(480,206),(160,206),(190,186),(270,172)],.35),
('owens','Owens',46.8,[(200,130),(395,130),(402,330),(350,345),(365,385),(610,385),(610,412),(240,412),(300,385),(315,340),(222,318),(200,240)]),
('china64',CH,553,[(125,112),(400,112),(412,260),(470,340),(580,375),(580,430),(30,430),(40,360),(120,290)]),
('priscilla','1_prisc',15,[(242,142),(380,142),(385,300),(338,340),(510,345),(510,398),(95,398),(95,360),(292,335),(245,290)]),
('grable',UK,2111,[(150,68),(388,68),(390,340),(345,385),(570,420),(570,478),(0,478),(0,420),(210,385),(148,335)]),
('mi','MI-578',18.5,[(160,95),(465,95),(475,260),(440,390),(640,395),(640,478),(0,478),(0,395),(165,395)]),
('teapot2',TP,1342,[(252,145),(405,145),(402,218),(385,268),(510,285),(500,305),(130,305),(130,285),(270,265),(252,212)])],
'young':[
('joshua','2_nevada',13,[(274,213),(372,213),(378,290),(358,340),(440,358),(430,372),(276,372),(286,330),(268,280)]),
('owens','Owens',54,[(178,83),(398,83),(400,318),(345,332),(355,408),(610,415),(610,460),(250,460),(250,400),(322,398),(213,312)]),
('grable','3_grable',15,[(72,178),(186,178),(186,300),(160,312),(250,335),(250,372),(5,372),(5,345),(112,340),(88,292)]),
('mi','MI-578',24.5,[(160,12),(540,12),(540,205),(462,300),(440,395),(560,415),(560,478),(90,478),(100,435),(250,425),(180,370)]),
('nutmeg','Nutmeg',34,[(272,182),(408,182),(408,262),(370,280),(402,318),(268,318),(302,280),(272,245)]),
('china64',CH,586,[(192,152),(408,152),(412,290),(360,350),(482,385),(482,438),(158,438),(158,385),(262,380),(230,320),(192,250)]),
('harry','Dirty_Harry',3.2,[(288,246),(388,246),(388,300),(356,322),(362,424),(300,424),(296,322)]),
('sugar','5_sugar',14,[(226,342),(298,342),(308,440),(288,464),(238,464),(232,400)]),
('simon',AB,1295.6,[(328,240),(408,240),(412,310),(400,345),(375,430),(325,430),(335,320)]),
('king','4_ivy',36,[(268,182),(408,182),(412,300),(360,326),(352,450),(320,450),(322,326),(272,312)]),
('dog',AB,369,[(118,20),(380,20),(378,180),(300,200),(298,360),(480,365),(480,405),(40,405),(40,368),(240,360),(236,195),(118,160)]),
('orient','atomi10m',13.2,[(150,12),(400,12),(400,185),(310,240),(312,368),(500,368),(500,430),(75,430),(75,380),(252,372),(250,240),(150,150)])],
'grown':[
('priscilla','1_prisc',28,[(238,26),(426,26),(426,172),(385,235),(355,250),(356,325),(535,325),(530,412),(105,412),(110,335),(290,325),(282,175),(240,165)]),
('joshua','2_nevada',30,[(262,112),(402,112),(402,200),(376,240),(382,350),(455,365),(450,402),(290,402),(305,350),(312,235),(262,215)]),
('china64',CH,610,[(226,218),(360,218),(360,318),(315,328),(318,410),(340,458),(232,458),(232,425),(270,405),(268,325),(226,250)]),
('sov53',SV,134,[(214,26),(408,26),(408,160),(345,178),(352,222),(325,232),(322,302),(282,302),(284,230),(262,220),(268,175),(214,150)]),
('nutmeg','Nutmeg',57,[(266,126),(430,126),(430,230),(365,255),(398,318),(292,318),(318,255),(268,245)]),
('king','4_ivy',46,[(240,118),(408,118),(408,290),(355,300),(340,455),(312,455),(318,295),(240,272)]),
('harry','Dirty_Harry',5,[(278,190),(432,190),(432,262),(372,275),(370,390),(350,436),(312,436),(284,395),(312,290),(278,262)]),
('sugar','5_sugar',30,[(198,272),(290,272),(292,345),(318,355),(318,410),(282,425),(288,466),(250,466),(252,420),(200,405)]),
('simon',AB,1298.3,[(312,164),(442,164),(440,245),(428,270),(420,350),(370,430),(318,430),(325,290),(345,250),(312,230)]),
('owens','Owens',61,[(165,70),(425,70),(425,210),(400,328),(350,345),(355,410),(262,410),(265,335),(222,325),(225,245),(165,240)]),
('desert','428-npc',80,[(266,208),(424,208),(424,300),(378,330),(360,414),(310,414),(318,330),(266,290)],.3),
('teaplean',TP,1211.5,[(332,78),(422,78),(420,130),(385,150),(372,228),(328,228),(330,140)],.35)],
'late':[
('joshua','2_nevada',58,[(220,8),(400,8),(425,120),(420,188),(392,200),(392,300),(360,330),(365,395),(455,415),(452,470),(262,470),(262,400),(325,395),(320,345),(278,330),(280,215),(292,150),(220,130)]),
('king','4_ivy',72,[(275,72),(478,72),(478,240),(440,290),(412,300),(415,410),(400,476),(352,476),(335,400),(330,300),(278,292)]),
('desert','428-npc',112,[(232,114),(444,114),(444,215),(375,250),(372,330),(340,422),(302,422),(300,250),(232,205)],.3),
('harry','Dirty_Harry',8.3,[(330,105),(486,105),(486,240),(440,262),(385,385),(365,428),(305,428),(308,375),(278,368),(282,300),(345,235)]),
('simon',AB,1301.5,[(320,64),(475,64),(472,135),(440,180),(440,290),(395,330),(368,434),(325,434),(318,300),(345,170),(320,160)]),
('china64',CH,627,[(218,140),(372,140),(372,250),(325,275),(330,380),(338,455),(225,455),(225,395),(262,385),(248,290),(250,258),(218,250)]),
('sov53',SV,136.8,[(203,3),(414,3),(414,140),(360,165),(362,225),(332,232),(326,302),(280,302),(282,228),(258,220),(270,165),(228,155)]),
('sugar','5_sugar',45,[(168,216),(268,216),(282,300),(322,330),(320,380),(280,398),(288,466),(248,466),(245,395),(170,360)]),
('teaplean',TP,1216,[(375,32),(490,32),(490,85),(440,130),(385,223),(345,223),(320,180),(375,105)],.35),
('buster2','gov.doe.0800010',1552,[(232,95),(432,95),(426,200),(400,300),(410,400),(405,466),(330,466),(325,390),(285,350),(290,262),(232,270)])]}
OURS={'early':6.5,'young':15,'grown':30,'late':68}      # second of ours in each phase
RES={'early':120,'young':130,'grown':145,'late':160}    # height of the cloud in points: the poorest film

def find(k):
    return [x for d in ('src','../etalon/src','../etalon/clips') for x in sorted(glob.glob(os.path.join(H0,d,'*'))) if k in os.path.basename(x)][0]
def film(f,t):
    """five neighbouring frames, their median: takes off the film's own grain and scratches"""
    r=subprocess.run(['ffmpeg','-v','quiet','-ss',f'{t:.3f}','-i',find(f),'-frames:v','5','-vf','scale=iw*sar:ih,scale=640:-2','-f','image2pipe','-c:v','bmp','-'],stdout=subprocess.PIPE).stdout
    o=[];p=0
    while p+6<len(r):
        n=int.from_bytes(r[p+2:p+6],'little');o.append(cv2.imdecode(np.frombuffer(r[p:p+n],np.uint8),1));p+=n
    return np.median(o,0).astype(np.uint8)
def polymask(a,poly):
    m=np.zeros(a.shape[:2],np.uint8);[cv2.fillPoly(m,[np.array(q,np.int32)],1) for q in (poly if isinstance(poly[0],list) else [poly])];return m
def ours(way,t):
    i=int(round((t-1)*12)) if t<30 else int(round((t-30)*2));p=os.path.join(SH,way,('a' if t<30 else 'b')+'-%04d.png'%i)
    q=p if os.path.exists(p) else sorted(glob.glob(os.path.join(SH,way,('a' if t<30 else 'b')+'-*.png')))[0 if t>=30 else -1]
    a=cv2.imread(q);h=int(a.shape[0]*700/720)-2;a=a[:h]
    d=np.abs(a.astype(float)-np.median(a[:,:12],1)[:,None]).max(2);m=ni.binary_opening(d>7,iterations=1);l,n=ni.label(ni.binary_dilation(m,iterations=3))
    s=ni.sum(m,l,range(1,n+1));m=np.isin(l,1+np.flatnonzero(s>.03*s.max()))
    return a,ni.binary_dilation(m,iterations=3).astype(np.uint8),os.path.basename(q)
def cut(a,m,thr=None):
    g=np.where(m>0,cv2.GC_PR_FGD,cv2.GC_BGD).astype(np.uint8)
    # a rim of the outline is sky more likely than cloud
    g[(m>0)&~ni.binary_erosion(m>0,iterations=4,border_value=1)]=cv2.GC_PR_BGD
    try: cv2.grabCut(cv2.GaussianBlur(a,(0,0),1),g,None,np.zeros((1,65)),np.zeros((1,65)),6,cv2.GC_INIT_WITH_MASK)
    except cv2.error: pass
    k=((g==1)|(g==3))
    if thr or k.sum()<.35*(m>0).sum():
        # no clear colours: what differs from the sky at the outline, carried inwards
        b=cv2.inpaint(cv2.GaussianBlur(a,(0,0),1.5),(ni.binary_dilation(m>0,iterations=1)).astype(np.uint8),5,cv2.INPAINT_TELEA)
        d=np.abs(cv2.GaussianBlur(a,(0,0),1).astype(float)-b).sum(2);u=np.clip(d[m>0],0,255).astype(np.uint8)
        k=(d>(thr or .7)*cv2.threshold(u,0,255,cv2.THRESH_OTSU)[0])&(m>0);pass
    k=ni.binary_opening(k,iterations=1);k=ni.binary_closing(np.pad(k,8),iterations=4)[8:-8,8:-8];k=ni.binary_fill_holes(k)
    l,n=ni.label(k);s=ni.sum(k,l,range(1,n+1));return np.isin(l,1+np.flatnonzero(s>.02*s.max()))
def place(a,k,res,more=0):
    """grey, cloud 'res' points high, in the middle of a square of 1.3 heights"""
    g=cv2.cvtColor(a,cv2.COLOR_BGR2GRAY).astype(np.float32)/255;y=np.nonzero(k.any(1))[0]
    k=k.copy();k[int(y.max()-FOOT*(y.max()-y.min())):]=False     # the skirt goes from all: by hand it is lost on some films
    y,x=np.nonzero(k);y0,y1=y.min(),y.max()+1;s=res/(y1-y0)
    top=y<y0+.5*(y1-y0);cx=np.median(x[top]) if top.any() else x.mean();cx=.5*(cx+np.median(x));N=int(res*1.3);M=np.float32([[s,0,N/2-cx*s],[0,s,N*.5-(y0+y1)/2*s]])
    e=ni.binary_erosion(k,iterations=more+max(2,int(round(1.3/s))));k2=e if e.sum()>.4*k.sum() else k
    i=ni.distance_transform_edt(~k2,return_distances=False,return_indices=True);g=g[i[0],i[1]];k=ni.binary_dilation(k2,iterations=1)
    if s<1: g=cv2.GaussianBlur(g,(0,0),.45/s)
    k=cv2.GaussianBlur(k.astype(np.float32),(0,0),max(.8,.6/s))
    w=lambda q,b:cv2.warpAffine(q,M,(N,N),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_CONSTANT,borderValue=b)
    return w(g,0),np.clip(w(k,0),0,1)
def fine(g,k):
    """share of the finest detail inside the cloud"""
    i=ni.binary_erosion(k>.9,iterations=4);G=lambda s:cv2.GaussianBlur(g,(0,0),s)
    return (g-G(1))[i].std()/max(1e-6,(G(1)-G(3))[i].std()) if i.sum()>50 else 0
def tone(g,k):
    i=k>.9;lo,hi=np.percentile(g[i],[2,98]);q=np.clip((g-lo)/max(hi-lo,.02),0,1)
    gm=np.clip(np.log(.5)/np.log(np.clip(np.median(q[i]),.05,.95)),.5,2);return .10+.84*q**gm
def main(ways):
    rnd=random.Random(SEED);key={};LD=os.path.join(H0,'lineup');shutil.rmtree(LD,ignore_errors=True);os.makedirs(LD)
    for ph in R:
        C=[]
        for n,f,t,poly,*thr in R[ph]:
            a=film(f,t);C.append((dict(real=True,burst=n,film=os.path.basename(find(f)),second=t),*place(a,cut(a,polymask(a,poly),*thr),RES[ph])))
        for w in ways:
            a,m,q=ours(w,OURS[ph]);C.append((dict(real=False,way=w,frame=q),*place(a,cut(a,m),RES[ph],1)))
        target=np.percentile([fine(g,k) for i,g,k in C if i['real']],25);rnd.shuffle(C);tiles=[];os.makedirs(f'{LD}/{ph}')
        for j,(info,g,k) in enumerate(C,1):
            s=0
            g0=g
            while fine(g,k)>target and s<2.2: s+=.1;g=cv2.GaussianBlur(g0,(0,0),s)
            if s: k=cv2.GaussianBlur(k,(0,0),max(s*.8,.3))
            N=g.shape[0];yy,xx=np.mgrid[:N,:N]/N
            # the foot, the sides: every cloud runs out alike, so no ground and no cut shows
            y=np.nonzero(k.max(1)>.5)[0];b=y.max()/N;k=k*np.clip((b-yy)/.07,0,1)*np.clip(np.minimum(xx,1-xx)/.12,0,1)
            g=tone(g,k);f=rnd.random()<.5;im=SKY*(1-k)+g*k;im=im[:,::-1] if f else im
            im=cv2.GaussianBlur(im.astype(np.float32),(0,0),.7)
            r=np.random.default_rng(rnd.randrange(1<<30));im=cv2.resize(im,(OUT,OUT),interpolation=cv2.INTER_CUBIC)
            n=cv2.GaussianBlur(r.normal(size=(OUT,OUT)).astype(np.float32),(0,0),1.1);im=im+.035*n/n.std()
            im=(np.clip(im,0,1)*255).astype(np.uint8);cv2.imwrite(f'{LD}/{ph}/{j:02d}.png',im)
            info.update(mirrored=f,blur=round(s,1));key[f'{ph}/{j:02d}']=info
            T=np.full((OUT+30,OUT+6),255,np.uint8);T[30:,3:-3]=im;cv2.putText(T,f'{j:02d}',(8,24),0,.8,0,2);tiles.append(T)
        c=5;
        while len(tiles)%c: tiles.append(np.full_like(tiles[0],255))
        cv2.imwrite(f'{LD}/{ph}.png',np.vstack([np.hstack(tiles[i:i+c]) for i in range(0,len(tiles),c)]))
        print(ph,len(C),'target',round(float(target),3))
    json.dump(key,open(f'{H0}/KEY.json','w'),indent=1)
if __name__=='__main__':
    if '--foot' in sys.argv: FOOT=0
    main([a for a in sys.argv[1:] if a[0]!='-'] or ['form','live','game'])
