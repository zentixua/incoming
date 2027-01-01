import glob,numpy as np
from PIL import Image
from scipy import ndimage as ni
def det(g):  # share of light-dark that lies in small billows, 1/25 to 1/8 of the ball, inside the disc of the ball
    n=g.shape[0]; y,x=np.mgrid[:n,:n]; m=((x-n/2)**2+(y-n/2)**2)<(.42*n)**2
    b=ni.gaussian_filter(g,n/50)-ni.gaussian_filter(g,n/16); return b[m].std()/max(g[m].std(),4), b[m].std()
def ball(im,box): return np.asarray(im.convert('L').crop(box).resize((200,200),Image.LANCZOS),float)
# films: ball boxes by hand in rent/f2 crops (400 px)
F={'p03':(50,60,290,300),'p04':(50,40,290,280),'n04':(90,90,330,330),'n05':(90,80,330,320),'n06':(90,80,330,320),'c02':(40,50,290,300),'c03':(50,30,300,280)}
for k,b in F.items():
    f=f'rent/f2/{k}.png'; print('film',k,'%.2f %.0f'%det(ball(Image.open(f),b)))
def box(im):  # the cloud above its stem: what differs from the sky, widest part
    a=np.asarray(im.convert('RGB'),float); sky=a[:,3:4]; d=np.abs(a-sky).sum(2)>40; d[696:]=0
    ys=np.where(d.sum(1)>4)[0]; t=ys[0]; w=max(d[r].sum() for r in range(t,min(t+90,690))); xs=np.where(d[t:t+int(w)].any(0))[0]; c=(xs[0]+xs[-1])/2; return (int(c-w/2),t,int(c+w/2),t+int(w))
for v in ('joined','joined2','joined3'):
    A=sorted(glob.glob(f'ways/show/{v}/a-*.png')); r=[]
    for s in (3,4,5,6,7,8,10):
        im=Image.open(A[(s-1)*12]); r.append('%.2f'%det(ball(im,box(im)))[0])
    L=[]
    for s in np.arange(6,26,.5):
        im=Image.open(A[int((s-1)*12)]); L.append(ball(im,box(im))[40:160,40:160].mean())
    L=np.array(L); q=np.abs(L[4:]-L[:-4])/2; print(v,'small billows 3,4,5,6,7,8,10 s:',*r,'| fastest change of the cap, grey levels a second, 6-26 s: %.0f at %.1f s'%(q.max(),6+.5*q.argmax()+1))
