import glob,sys
from PIL import Image
d=sys.argv[1]; f=sorted(glob.glob(d+'/'+sys.argv[2]+'/*.png')); w,h,c=480,270,4
s=Image.new('RGB',(w*c,h*((len(f)+c-1)//c)))
for i,n in enumerate(f): s.paste(Image.open(n).convert('RGB').resize((w,h)),(w*(i%c),h*(i//c)))
s.save(d+'/sheet_'+sys.argv[2]+'.png'); print(len(f), [n[-7:-4] for n in f])
