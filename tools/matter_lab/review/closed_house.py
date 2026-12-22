"""Where the dust in the lab's closed house comes from: the same scene with and without the wave source, 1.5 s."""
import _path, io, re, os, numpy as np, lab
code = open(os.path.join(lab.D, 'house.py')).read(); code = code.replace('T=[.5,1.5,3,6,9,14]', 'T=[.5,1.5]').replace("OUT+'/house.jpg'", "os.devnull,").replace('sheet(ims,3,os.devnull,)', 'pass')
print('as it is'); exec(code)
print('without the wave source'); exec(code.replace('s.step(.05,so,wave=w)', 's.step(.05,so,wave=None)'))
