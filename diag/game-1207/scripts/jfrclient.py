# usage: jfr print --events jdk.ExecutionSample --stack-depth 200 X.jfr | python3 jfrserver.py windows...
import sys,re,collections
# windows in UTC HH:MM-HH:MM given as args name=HH:MM-HH:MM
W=[]
for a in sys.argv[1:]:
    n,r=a.split('='); s,e=r.split('-'); W.append((n,s,e))
CATS=[('flashback','com.moulberry.flashback'),('almighty','ua.zentix.almighty'),('incoming','ua.zentix.incoming'),('iris','net.irisshaders'),('sodium/embeddium','sodium'),('voxy','me.cortex.voxy'),('sable','dev.ryanhcode.sable'),('veil','foundry.veil'),('flywheel','flywheel'),('create','com.simibubi'),('xaero','xaero.'),('subtle effects','einstein.subtle'),('lss','dev.vox.lss'),('mapsyncer','com.mapsyncer'),('immersive aircraft','immersive_aircraft'),('GL driver/swap','org.lwjgl')]
VAN=[('vanilla particles','ParticleEngine'),('vanilla entity render','EntityRenderDispatcher'),('vanilla level render','LevelRenderer'),('vanilla client tick','Minecraft.tick'),('vanilla packet handling','ClientPacketListener'),('vanilla chunk rebuild','SectionRenderDispatcher')]
tot=collections.Counter(); inc=collections.defaultdict(collections.Counter); top=collections.defaultdict(collections.Counter); incm=collections.defaultdict(collections.Counter)
cur=None; th=None; stack=[]; inst=False
def flush():
    if th!='Render thread' or cur is None: return
    for n,s,e in W:
        if s<=cur<e:
            tot[n]+=1
            j=' '.join(stack)
            seen=set()
            for c,p in CATS+VAN:
                if p in j and c not in seen: inc[n][c]+=1; seen.add(c)
            if stack: top[n][re.sub(r'\(.*','',stack[0])]+=1
            for f in stack:
                if 'ua.zentix.incoming' in f:
                    incm[n][re.sub(r'\(.*','',f)]+=1
for l in sys.stdin:
    l=l.strip()
    if l.startswith('jdk.ExecutionSample'):
        cur=None; th=None; stack=[]; inst=False
    elif l.startswith('startTime ='):
        cur=l.split('=')[1].strip()[:8]
    elif l.startswith('sampledThread ='):
        m=re.search(r'"(.*?)"',l); th=m.group(1) if m else None
    elif l.startswith('stackTrace = ['): inst=True
    elif inst and l==']': inst=False
    elif inst and l and l!='...': stack.append(l)
    elif l=='}': flush(); cur=None
for n,s,e in W:
    print(f"== {n} {s}-{e} CET: Render thread samples {tot[n]}")
    for c,k in inc[n].most_common(20): print(f"   incl {c:30s} {k:6d} {100*k/max(1,tot[n]):5.1f}%")
    print("   top self frames:")
    for c,k in top[n].most_common(12): print(f"     {k:6d} {100*k/max(1,tot[n]):5.1f}% {c[:150]}")
    print("   incoming methods (inclusive):")
    seen=0
    for c,k in incm[n].most_common(12): print(f"     {k:6d} {100*k/max(1,tot[n]):5.1f}% {c[:150]}")
