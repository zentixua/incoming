import sys; from PIL import Image
c=[q.split(':') for q in sys.argv[2].split(',')]; T=sys.argv[3:]; o=Image.new('RGB',(260*len(c),len(T)*440))
for y,t in enumerate(T):
    for x,(k,m) in enumerate(c): o.paste(Image.open(f'{t}/{k}-{m}.png').convert('RGB').crop((90,0,470,640)).resize((260,437)),(x*260,y*440))
o.save(sys.argv[1])
