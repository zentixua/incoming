import sys; from PIL import Image, ImageDraw
# pk.py OUT M dir/case... : close pictures
M=sys.argv[2].split(','); R=sys.argv[3:]; S=230; o=Image.new('RGB',(S*len(M),S*len(R)))
for y,c in enumerate(R):
    for x,m in enumerate(M):
        try: i=Image.open(f'{c}-{m}-close.png').convert('RGB')
        except OSError: continue
        k=S/max(i.size); i=i.resize((round(i.width*k),round(i.height*k))); o.paste(i,(x*S+(S-i.width)//2,y*S)); ImageDraw.Draw(o).text((x*S+4,y*S+4),f'{c} {m}',fill=(255,0,255))
o.save(sys.argv[1])
