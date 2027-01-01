uv run --with pillow python -c "
from PIL import Image
i=[Image.open(f) for f in '$1'.split()]
o=Image.new('RGB',(max(p.width for p in i),sum(p.height for p in i)));y=0
for p in i: o.paste(p,(0,y)); y+=p.height
o.save('ab.png')" 2>/dev/null
