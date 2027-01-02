from PIL import Image,ImageDraw
M=(2,3,5,7,9,12,16,24,60,120); S=250; R=[("stem","ps/15-0"),("fire","pf/15-0"),("JOIN","s1/15-0"),("stem","ps/15-592"),("fire","pf/15-592"),("JOIN","s2/15-592"),("JOIN 1kt","s2/1-0"),("JOIN 1Mt","s2/1000-0"),("JOIN 50kt 400m","s1/50-400")]
o=Image.new("RGB",(S*len(M),S*len(R)))
for y,(n,p) in enumerate(R):
    for x,m in enumerate(M):
        try: i=Image.open(f"{p}-{m}{'-close' if m<=24 else ''}.png").convert("RGB")
        except Exception as e: continue
        i.thumbnail((S,S)); ImageDraw.Draw(i).text((3,3),f"{n} {m}",fill=(255,0,255)); o.paste(i,(x*S,y*S))
o.save("join.png")
