import re,math,numpy as np,os
src=open('j.py').read(); i=src.index('class Law:'); j=src.index('def given(t)'); NZ=264;NX=288
pre=src[src.index('FDEEP, FDRAW'):src.index('HX =')]
ns=dict(np=np,math=math,os=os,NZ=264,NX=288,B=8); exec(src[:src.index('@wp.struct')].split('import look')[0].replace('import numpy as np, warp as wp','import numpy as np').replace('sys.path.insert(0, "/root/solve")','')+ "\n".join(l for l in src.split('\n')[6:40] if not l.startswith(('from form','wp.','import look','from PIL'))) ,ns) if 0 else None
