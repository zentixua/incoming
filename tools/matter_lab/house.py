from strike import *
# ground at y=6; house 11x8x5 with an open door toward the blast, a closed twin, a pit 7x7x5
n=(96,56,64);h=1.; o=np.ones(n[::-1],bool); g=6
o[:,:g,:]=False
def house(x,z,door):
    o[z:z+9,g:g+6,x:x+11]=False; o[z+1:z+8,g:g+5,x+1:x+10]=True
    if door: o[z+4:z+6,g:g+3,x]=True
house(52,12,True); house(52,40,False); o[28:35,1:g,52:59]=True
s=Sim(n,h,wind=(5,0,0),conf=.25,open_cells=o); ims=[];t0=time.time();T=[.5,1.5,3,6,9,14];k=0
while k<len(T):
    so,w=missile(s,(28,g,31),s.time,W=50.); s.step(.05,so,wave=w)
    if s.time>=T[k]-1e-6:
        a=s.rd(s.S)[...,:3].sum(-1); r=lambda z,y,x:round(float(a[z,y,x].mean()),4)
        print(round(time.time()-t0),s.stats()['sum'],'open',r(slice(13,20),slice(g,g+5),slice(53,62)),'closed',r(slice(41,48),slice(g,g+5),slice(53,62)),'pit',r(slice(28,35),slice(1,g),slice(52,59)),'street',r(slice(24,38),slice(g,g+4),slice(60,70)),'face',r(slice(41,48),slice(g,g+5),51),flush=True)
        ims.append(view(s,None,(14,g+16,-14),(54,g+4,30),res=(560,400),fov=65,gnd=g)); k+=1; sheet(ims,3,OUT+'/house.jpg')
