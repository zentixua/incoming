import sys; from PIL import Image,ImageDraw
M=sys.argv[3].split(','); S=int(sys.argv[2]); R=sys.argv[4:]; o=Image.new('RGB',(S*len(M),int(S*1.15)*len(R)))
for y,c in enumerate(R):
    for x,m in enumerate(M):
        try: i=Image.open(f'{c}-{m}.png').convert('RGB').resize((S,int(S*1.15)))
        except OSError: continue
        ImageDraw.Draw(i).text((3,3),f'{c} {float(m)*.582:.0f}s',fill=(255,0,0)); o.paste(i,(x*S,y*int(S*1.15)))
o.save(sys.argv[1])
