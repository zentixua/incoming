"""strips.py OUT TAG/CASE... : a film as 36 pictures: 1..12 each s, 13..28, 30..150"""
import sys; from PIL import Image,ImageDraw
T=[1,2,3,4,5,6,7,8,9,10,11,12, 13,14,15,16,17,18,20,22,24,26,28,29.9, 30.25,32,35,40,45,50,60,75,90,110,130,150]; S=190; P=sys.argv[2:]
o=Image.new('RGB',(S*12,S*3*len(P)))
for y,p in enumerate(P):
    for i,t in enumerate(T):
        k=round((t-1)*24) if t<30 else 696+round((t-30)*4)
        try: im=Image.open(f'{p}-film/f-{k:04d}.png').convert('RGB').resize((S,S))
        except OSError: continue
        ImageDraw.Draw(im).text((3,3),f'{t:g}',fill=(255,0,255)); o.paste(im,(i%12*S,(3*y+i//12)*S))
o.save(sys.argv[1])
