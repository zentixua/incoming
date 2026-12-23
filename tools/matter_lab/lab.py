import moderngl,numpy as np,re,time,os
D=os.path.dirname(os.path.abspath(__file__))
def src(n):
    s=open(f'{D}/shaders/{n}').read(); return s.replace('#include common',open(f'{D}/shaders/common.glsl').read())
class Sim:
    def __init__(s,n,h,wind=(3,0,0),conf=2.,open_cells=None,openf=None):
        s.c=moderngl.create_standalone_context(backend='egl',require=430); s.n=np.array(n); s.h=h; s.wind=wind; s.conf=conf
        s.p={k:s.c.compute_shader(src(k+'.csh')) for k in 'adv_u force curl src adv_s div mg coarsen proj'.split()}
        n1=tuple(int(x)+1 for x in n); s.n1=n1; n=tuple(int(x) for x in n); s.nn=n
        T=lambda sz,c,dt='f2',lin=True:s.T(sz,c,dt,lin)
        s.U=T(n1,4);s.U2=T(n1,4);s.U3=T(n1,4);s.U4=T(n1,4);s.S=T(n,4);s.S2=T(n,4);s.W=T(n,4)
        # openness: cells solid array [z,y,x] bool
        sol=np.zeros(n[::-1],bool) if open_cells is None else ~open_cells
        s.solid=sol; pad=np.pad(sol,1); pad[:,0,:]=True; o=~pad
        F=np.zeros((n1[2],n1[1],n1[0],4),'f4')
        a=o[1:,1:,1:]
        F[...,0]=a&o[1:,1:,:-1];F[...,1]=a&o[1:,:-1,1:];F[...,2]=a&o[:-1,1:,1:]
        F[...,3]=a
        # outer high faces open (cell beyond domain is air)
        s.F=T(n1,4,'f2',False); s.F.write(F.astype('f2').tobytes())
        s.lv=[]; m=n; fl=s.F
        s.D=T(n,1,'f4',False)
        while True:
            m1=tuple(x+1 for x in m); L=dict(m=m,F=fl,P=T(m,1,'f4'),Q=T(m,1,'f4'),R=(s.D if not s.lv else T(m,1,'f4',False)),E=T(m,1,'f4',False)); s.lv.append(L)
            if min(m)<=6 or any(x%2 for x in m): break
            m2=tuple(x//2 for x in m); f2=T(tuple(x+1 for x in m2),4,'f2',False); fl.use(1); f2.bind_to_image(0,False,True); s.run('coarsen',tuple(x+1 for x in m2)); fl=f2; m=m2
        s.gas=None; s.time=0; ys=(np.arange(n1[1])+.5)*h; prof=(np.clip(ys,.5,None)/10)**.15
        u=np.zeros((n1[2],n1[1],n1[0],4),'f4'); u[...,0]=wind[0]*prof[None,:,None];u[...,2]=wind[2]*prof[None,:,None]; u[...,:3]*=(F[...,:3]>0); s.U.write(u.astype('f2').tobytes())
        s.sb=s.c.buffer(reserve=16+64*64)
    def T(s,sz,c,dt,lin):
        t=s.c.texture3d(sz,c,dtype=dt); t.filter=(moderngl.LINEAR,)*2 if lin else (moderngl.NEAREST,)*2; t.repeat_x=t.repeat_y=t.repeat_z=False
        t.write(bytes(int(np.prod(sz))*c*(2 if dt=='f2' else 4))); return t
    def run(s,k,sz=None,**u):
        p=s.p[k]; sz=sz or s.n1
        for a,b in dict(N=s.nn,H=s.h,DT=getattr(s,'dt',0),**u).items():
            if a in p: p[a].value=b
        p.run((sz[0]+7)//8,(sz[1]+7)//8,(sz[2]+3)//4); s.c.memory_barrier()
    def img(s,t,i=0): t.bind_to_image(i,False,True)
    def smooth(s,L,k):
        for _ in range(k):
            for col in (0,1):
                L['P'].use(0);L['F'].use(1);L['R'].use(2);s.img(L['Q']);s.run('mg',L['m'],M=L['m'],OP=0,COL=col,OM=1.0 if L is not s.lv[-1] else 1.3);L['P'],L['Q']=L['Q'],L['P']
    def vcyc(s,i=0,pre=2,post=2):
        L=s.lv[i]
        if i==len(s.lv)-1: s.smooth(L,12);return
        s.smooth(L,pre)
        L['P'].use(0);L['F'].use(1);L['R'].use(2);s.img(L['E']);s.run('mg',L['m'],M=L['m'],OP=1)
        C=s.lv[i+1]; L['E'].use(2);L['F'].use(1);L['P'].use(0);s.img(C['R']);s.run('mg',C['m'],M=C['m'],OP=3)
        C['P'].write(bytes(int(np.prod(C['m']))*4)); s.vcyc(i+1,pre,post)
        L['P'].use(0);L['F'].use(1);C['P'].use(3);s.img(L['Q']);s.run('mg',L['m'],M=L['m'],OP=2);L['P'],L['Q']=L['Q'],L['P']
        s.smooth(L,post)
    def project(s,cyc=1):
        s.U.use(0);s.F.use(1);s.S.use(2);s.img(s.D);s.run('div',s.nn)
        if s.gas is not None: s.D.write((np.frombuffer(s.D.read(),'f4')-(s.gas*s.h).ravel()).astype('f4').tobytes()); s.gas=None # gas born here: 1/s per cell (z,y,x)
        for _ in range(cyc): s.vcyc()
        s.U.use(0);s.F.use(1);s.lv[0]['P'].use(3);s.img(s.U2);s.run('proj');s.U,s.U2=s.U2,s.U
    def step(s,dt,sources=(),mac=True,vc=.3,N2=1e-4,cool=0.,wave=None,deposit=None):
        s.dt=dt; b=lambda:(s.U.use(0),s.F.use(1),s.S.use(2))
        # advect velocity
        b();s.img(s.U2);s.run('adv_u',MODE=0)
        if mac:
            s.U2.use(3);s.img(s.U3);s.run('adv_u',MODE=1);s.U3.use(4);s.img(s.U4);s.run('adv_u',MODE=2);s.Un=s.U4;
        else: s.Un=s.U2
        # scalars by the projected field
        for a in range(3): b();s.img(s.S2);s.run('adv_s',s.nn,AX=a,N2=N2,VC=vc,COOL=cool,SEED=int(s.time*1000)+a);s.S,s.S2=s.S2,s.S
        if mac: s.U,s.U4=s.U4,s.U
        else: s.U,s.U2=s.U2,s.U
        if deposit: deposit(s,dt)
        if sources or wave:
            d=np.array(sources or [0]*16,'f4').reshape(-1,16); s.sb.write(np.array([len(d),0,0,0],'i4').tobytes()+d.tobytes()); s.sb.bind_to_storage_buffer(0)
            b();s.img(s.S2,0);s.img(s.U2,1);s.run('src',**(dict(WAVE=wave[0],WQ=wave[1]) if wave else dict(WAVE=(0,0,0,1),WQ=(0,0,1,0))));s.S,s.S2=s.S2,s.S;s.U,s.U2=s.U2,s.U
        b();s.img(s.W);s.run('curl',s.nn);b();s.W.use(3);s.img(s.U2);s.run('force',CONF=s.conf,WIND=s.wind,WREF=10.,KDUST=0.02);s.U,s.U2=s.U2,s.U
        s.project(); s.time+=dt
    def rd(s,t): return np.frombuffer(t.read(),'f2' ).reshape(t.size[2],t.size[1],t.size[0],-1).astype('f4')
    def stats(s):
        a=s.rd(s.S);u=s.rd(s.U);F=s.rd(s.F); q=u[...,:3]*F[...,:3]; dv=(q[:-1,:-1,1:,0]-q[:-1,:-1,:-1,0]+q[:-1,1:,:-1,1]-q[:-1,:-1,:-1,1]+q[1:,:-1,:-1,2]-q[:-1,:-1,:-1,2])
        m=a[...,:3].sum(-1); y=(np.arange(a.shape[1])+.5)*s.h; pr=m.sum((0,2)); 
        return dict(t=round(s.time,2),sum=(a.sum((0,1,2))*s.h**3).round(0).tolist(),umax=float(np.abs(u).max()),div=float(np.abs(dv).max()),cy=float((pr*y).sum()/(pr.sum()+1e-9)),top=float(y[pr>pr.max()*.02].max()) if pr.max()>0 else 0)
def view(s,fn,eye,at,res=(640,400),fov=60,sun=(.55,.6,-.58),sunc=(2.6,2.4,2.1),skyc=(.9,.9,.9),dust=(.60,.49,.37),detail=0,gnd=0.):
    from PIL import Image
    if not hasattr(s,'L'):
        s.L=s.T(tuple(x//2 for x in s.nn),4,'f2',True); s.im={}
        for k in('light','view'): s.p[k]=s.c.compute_shader(src(k+'.csh'))
    su=np.array(sun);su=tuple(su/np.linalg.norm(su)); s.U.use(0);s.F.use(1);s.S.use(2);s.img(s.L);s.run('light',tuple(x//2 for x in s.nn),SUN=su)
    o=s.im.setdefault(res,s.c.texture(res,4)); o.bind_to_image(0,False,True); s.L.use(3); f=np.array(at,float)-eye; f/=np.linalg.norm(f)
    p=s.p['view']
    for a,b in dict(N=s.nn,H=s.h,EYE=tuple(eye),FWD=tuple(f),FOV=fov,SUN=su,SUNC=sunc,SKYC=skyc,DUSTC=dust,DETAIL=detail,GND=gnd).items():
        if a in p:p[a].value=b
    p.run((res[0]+7)//8,(res[1]+7)//8,1); s.c.memory_barrier(); im=Image.frombytes('RGBA',res,o.read()).convert('RGB').transpose(1); 
    if fn: im.save(fn)
    return im
def sheet(ims,cols,fn):
    from PIL import Image
    w,h=ims[0].size; r=(len(ims)+cols-1)//cols; o=Image.new('RGB',(w*cols,h*r))
    for i,m in enumerate(ims):o.paste(m,(w*(i%cols),h*(i//cols)))
    o.save(fn,quality=88)
