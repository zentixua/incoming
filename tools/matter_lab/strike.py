from lab import *
OUT=os.environ.get("MATTER_LAB_OUT",".")
import sys
def missile(s,c,t,dust=1.,soot=1.,W=450.):
    """source of a strike: what, how much, where, how hard"""
    k=(W/450)**(1/3); so=[]; wave=None
    if t<.35: so=[[c[0],c[1]+4*k,c[2],12*k, 9*soot,26*dust,10*dust,230/k, 0,18*k**.5,0,62*k**.5, .7,.85,c[0]*.37,9]]
    elif t<4: so=[[c[0],c[1]+1,c[2],11*k, .3*soot*(1-t/4),2.5*dust*(1-t/4),1*dust*(1-t/4),0, 0,0,0,0, .3,.6,3.1,0]]
    if t<1.2*k:
        R=8*k+60*k*(t/(1.2*k))**.7; a=(1-R/(75*k)); wave=((c[0],c[2],R,7.),(9*dust*max(a,0)**1.5,160*max(a,0)**1.5,1.4,.4))
    return so,wave
if __name__=='__main__':
    n=(112,96,96);h=1.25; s=Sim(n,h,wind=(3,0,1),conf=.25); ims=[];t0=time.time(); T=[.5,1,2,4,6,9]; k=0
    while k<len(T):
        so,w=missile(s,(62,0,60),s.time); s.step(.05,so,wave=w)
        if s.time>=T[k]-1e-6:
            ims.append(view(s,None,(62,2,-30),(66,36,60),res=(560,420),fov=75)); print(round(time.time()-t0),s.stats(),flush=True);k+=1; sheet(ims,3,OUT+'/strike.jpg')
