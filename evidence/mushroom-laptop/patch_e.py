p='e/src/Mushroom.java'; s=open(p).read()
def r(a,b,n=1):
    global s
    assert s.count(a)==n,(s.count(a),a[:80]); s=s.replace(a,b)
r('SLATE = {.52f, .52f, .53f}','SLATE = {.46f, .44f, .435f}')
r('end = Math.max(until * 1.01,','from2 = WIDENS * roll, end = Math.max(until * 1.01,')
r('until + (end - until) * (i - 1) / m','from2 + (end - from2) * (i - 1) / m')
r('until + (end - until) * i / m','from2 + (end - from2) * i / m')
r('until + (end - until) * (i - n - 1) / m','from2 + (end - from2) * (i - n - 1) / m')
r('CARRIED = 2.5,','CARRIED = 2.5, WIDENS = 1,')
r('int m = 40;','int m = 60;')
r('smooth(1.5, 4, t / roll)','smooth(1, 2.5, t / roll)')
open(p,'w').write(s)
