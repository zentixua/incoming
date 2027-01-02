# strip.py OUT dir first step n crop(x0,y0,x1,y1) : motion, frames in a row
import sys
from PIL import Image
o,d,f,st,n=sys.argv[1],sys.argv[2],int(sys.argv[3]),int(sys.argv[4]),int(sys.argv[5]); box=tuple(int(v) for v in sys.argv[6].split(",")); p=sys.argv[7] if len(sys.argv)>7 else "a"
S=330; w=box[2]-box[0]; h=(box[3]-box[1])*S//w; im=Image.new("RGB",(S*min(n,7),h*-(-n//7)))
for i in range(n): im.paste(Image.open(f"{d}/{p}-{f+i*st:04d}.png").convert("RGB").crop(box).resize((S,h)),(S*(i%7),h*(i//7)))
im.save(o)
