#!/usr/bin/env python3
"""splashtiles25.py TEAM BATCH... (run from the arena folder): splasher splashes (rounds where a splasher made PAINT events) per alive splasher per 50
rounds, and tiles changed per splash (empty->mine, theirs->mine), both sides, r101-300"""
import sys, os, glob, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
sp = collections.Counter(); ch = collections.Counter(); over = collections.Counter(); alive = collections.Counter(); ng = collections.Counter()
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; grid = {}; maxr = 0; acts = set()
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'ROW':
                yy = int(p[1]); s = p[2] if len(p) > 2 else ''
                for x, c in enumerate(s): grid[(x, yy)] = 'a' if c in 'aA' else ('b' if c in 'bB' else '.')
            elif k == 'T':
                r = int(p[1]); maxr = max(maxr, r)
                i = int(p[2])
                if 101 <= r <= 300 and rtype.get(i) == 5: alive['us' if rteam.get(i) == names.get(team) else 'them'] += 1
            elif k == 'E' and len(p) > 5 and p[3] in ('PAINT', 'UNPAINT'):
                r = int(p[1]); a = int(p[2]); x, yy = int(p[4]), int(p[5])
                old = grid.get((x, yy), '.')
                if p[3] == 'UNPAINT': grid[(x, yy)] = '.'; continue
                col = 'a' if rteam.get(a) == 1 else 'b'
                grid[(x, yy)] = col
                if rtype.get(a) != 5 or not (101 <= r <= 300): continue
                side = 'us' if rteam.get(a) == names.get(team) else 'them'
                if (r, a) not in acts: acts.add((r, a)); sp[side] += 1
                if old != col: ch[side] += 1
                if old not in ('.', col): over[side] += 1
for side in ('us', 'them'):
    n = alive[side] / 50.0
    print('%-4s splashes per splasher per 50 rounds %.1f   tiles changed per splash %.1f (of which overwrote enemy %.1f)   splasher-rounds %d' % (
        side, sp[side] / n if n else 0, ch[side] / sp[side] if sp[side] else 0, over[side] / sp[side] if sp[side] else 0, alive[side]))
