#!/usr/bin/env python3
"""mapat25.py BATCH MAP ROUND [X0 Y0 X1 Y1] [--mark x,y ...]: the map at a round from a replay dump: walls #, ruins R,
towers (ours: P/M/D, theirs: p/m/d), units (ours s/w/o = soldier/splasher/mopper as S/W/O, theirs lower case after
a '~'), paint (a/A ours primary/secondary is shown only where nothing else stands: '+' ours, '-' theirs, '.' empty).
Our team is team 1 (A) or 2 (B) as TEAMNAME says; pass --us NAME."""
import sys, os, glob
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
a = sys.argv[1:]
us = None
marks = []
if '--us' in a:
    i = a.index('--us'); us = a[i + 1]; del a[i:i + 2]
while '--mark' in a:
    i = a.index('--mark'); marks.append(tuple(int(v) for v in a[i + 1].split(','))); del a[i:i + 2]
b, m, R = a[0], a[1], int(a[2])
box = [int(v) for v in a[3:7]] if len(a) >= 7 else None
rp = [x for x in glob.glob(os.path.join('out', b, '*.bc25')) if x.endswith('-on-%s.bc25' % m)][0]
W = H = 0
grid = {}
paint = {}
pos = {}
team = {}; typ = {}
names = {}
alive = set()
for line in open(dump(rp)):
    p = line.split()
    if not p: continue
    k = p[0]
    if k == 'MAP': W, H = int(p[2]), int(p[3])
    elif k == 'TEAMNAME': names[p[2]] = int(p[1])
    elif k == 'ROW':
        y = int(p[1])
        for x, c in enumerate(p[2] if len(p) > 2 else ''):
            if c in '#R': grid[(x, y)] = c
            elif c in 'aA': paint[(x, y)] = 1
            elif c in 'bB': paint[(x, y)] = 2
    elif k == 'TYPE':
        i = int(p[1]); team[i] = int(p[2]); typ[i] = int(p[3])
        if len(p) >= 6: pos[i] = (int(p[4]), int(p[5]))
        alive.add(i)
    elif k == 'T':
        r = int(p[1])
        if r > R: break
        i = int(p[2]); pos[i] = (int(p[3]), int(p[4])); alive.add(i)
    elif k == 'E' and len(p) > 4:
        r = int(p[1])
        if r > R: break
        kind = p[3]
        if kind == 'PAINT': paint[(int(p[4]), int(p[5]))] = team.get(int(p[2]), 0)
        elif kind == 'UNPAINT': paint.pop((int(p[4]), int(p[5])), None)
        elif kind == 'DIE': alive.discard(int(p[4]))
    elif k == 'DIED':
        if int(p[1]) > R: break
        alive.discard(int(p[2]))
me = names.get(us, 1) if us else 1
cell = {}
for i in alive:
    if i not in pos: continue
    t = typ.get(i, 0)
    c = 'PMDSWO'[t - 1] if 1 <= t <= 6 else '?'
    cell[pos[i]] = c if team.get(i) == me else c.lower()
x0, y0, x1, y1 = box if box else (0, 0, W - 1, H - 1)
print('%s r%d  (ours upper case: P M D towers, S W O units; theirs lower case)  x %d-%d' % (m, R, x0, x1))
for y in range(y1, y0 - 1, -1):
    s = ''
    for x in range(x0, x1 + 1):
        if (x, y) in marks: s += '@'
        elif (x, y) in cell: s += cell[(x, y)]
        elif (x, y) in grid: s += grid[(x, y)]
        else: s += {1: '+', 2: '-'}.get(paint.get((x, y)), '.') if me == 1 else {2: '+', 1: '-'}.get(paint.get((x, y)), '.')
    print('%3d %s' % (y, s))
