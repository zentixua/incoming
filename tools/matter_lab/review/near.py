"""What 1 m cells look like from 25 m, with no detail below the cell: MATTER_LAB_OUT/near.jpg (2 s and 4 s)."""
import _path, lab, strike
s = lab.Sim((96, 72, 96), 1., wind=(3, 0, 1), conf=.25); ims = []; T = [2, 4]
while T:
    so, w = strike.missile(s, (52, 0, 50), s.time); s.step(.05, so, wave=w)
    if s.time >= T[0] - 1e-6: T.pop(0); ims.append(lab.view(s, None, (52, 2, 24), (52, 14, 50), res=(800, 600), fov=70))
lab.sheet(ims, 2, strike.OUT + '/near.jpg')
