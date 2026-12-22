"""Counts the texture reads each lab shader really does, by an atomic counter around every fetch."""
import _path, re, numpy as np, lab, strike
raw = lab.src; tally = {}
def src(n):
    s = raw(n)
    if n in ('light.csh', 'view.csh'): return s
    s = s.replace('#version 430', '#version 430\nlayout(std430,binding=7) buffer CNT{uint CN[4];}; uint cnt=0u;', 1)
    s = re.sub(r'\b(texelFetch|textureLod)\(', r'(cnt+=1u,\1)(', s)
    # "(cnt+=1u,texelFetch)(" is not GLSL: use wrapper functions instead
    s = s.replace('(cnt+=1u,texelFetch)(', 'TF(').replace('(cnt+=1u,textureLod)(', 'TL(')
    w = 'vec4 TF(sampler3D t,ivec3 c,int l){cnt+=1u;return texelFetch(t,c,l);} vec4 TL(sampler3D t,vec3 c,float l){cnt+=1u;return textureLod(t,c,l);}\n'
    s = s.replace('uint cnt=0u;', 'uint cnt=0u;\n' + w, 1).replace('void main()', 'void main_()')
    return s + '\nvoid main(){main_(); atomicAdd(CN[0],cnt);}\n'
lab.src = src
n = (64, 64, 64); s = lab.Sim(n, 1., wind=(3, 0, 1), conf=.25)
cn = s.c.buffer(reserve=16); cn.bind_to_storage_buffer(7); run = s.run
def counted(k, sz=None, **u):
    cn.write(bytes(16)); run(k, sz, **u); s.c.finish(); tally[k] = tally.get(k, 0) + int(np.frombuffer(cn.read(), 'u4')[0])
s.run = counted
for i in range(10):
    tally.clear(); so, w = strike.missile(s, (32, 0, 32), s.time, W=50); s.step(.05, so, wave=w)
c = float(np.prod(n)); print('largest speed', s.stats()['umax'], 'm/s, CFL', s.stats()['umax'] * .05)
for k, v in tally.items(): print(f'{k:8s} {v / c:7.1f} reads a cell-step')
print(f'total    {sum(tally.values()) / c:7.1f}')
