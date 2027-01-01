import os
from PIL import Image
K='/root/keep/'; src='/root/solve/src/'
for o,n,w in (('A','R','Rw'),('B','L2','Lw'),('C','N3','Nw'),('source','A2','A2w')):
    fs=[f'{(K if n!="C2" else src)}{n}/p{t}.png' for t in ('014','022','060','150')]+[(K if os.path.exists(K+w) else src)+w+'/p150.png']
    im=[Image.open(f).convert('RGB').crop((0,250,600,780)) if os.path.exists(f) else Image.new('RGB',(600,530)) for f in fs]
    s=Image.new('RGB',(3000,530)); [s.paste(x,(600*i,0)) for i,x in enumerate(im)]; s.save(f'/root/sheet-{o}.png')
