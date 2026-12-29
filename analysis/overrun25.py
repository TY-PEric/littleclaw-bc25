#!/usr/bin/env python3
"""overrun25.py TEAM BATCH... (run from the arena folder): our overrun unit-turns by unit type, round window, and whether it was the unit's first turn"""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
c = collections.Counter(); turns = collections.Counter()
TN = {1: 'ptower', 2: 'mtower', 3: 'dtower', 4: 'sol', 5: 'spl', 6: 'mop'}
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; first = {}
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                i = int(p[2])
                if rteam.get(i) != names.get(team): continue
                r = int(p[1]); ty = rtype.get(i, 0); bc = int(p[9])
                lim = 20000 if ty <= 3 else 17500
                fr = i not in first
                if fr: first[i] = r
                w = (r - 1) // 100
                key = (TN.get(ty, '?'), 'first' if fr else 'later', w)
                turns[key] += 1
                if bc >= lim: c[key] += 1
tot = sum(c.values())
print('overrun unit-turns', tot)
for key in sorted(c, key=lambda k: -c[k])[:14]:
    print('%-7s %-5s r%3d-%3d  %5d  (%.1f%% of those turns)' % (key[0], key[1], key[2] * 100 + 1, key[2] * 100 + 100, c[key], 100.0 * c[key] / turns[key]))
print('by type, whole game:')
for ty in ('sol', 'spl', 'mop'):
    for f in ('first', 'later'):
        o = sum(v for k, v in c.items() if k[0] == ty and k[1] == f); t = sum(v for k, v in turns.items() if k[0] == ty and k[1] == f)
        if t: print('  %-4s %-5s %5d / %6d  %.1f%%' % (ty, f, o, t, 100.0 * o / t))
    o = sum(v for k, v in c.items() if k[0] == ty and k[1] == 'first' and k[2] >= 1); t = sum(v for k, v in turns.items() if k[0] == ty and k[1] == 'first' and k[2] >= 1)
    if t: print('  %-4s first after r100: %d / %d  %.1f%%' % (ty, o, t, 100.0 * o / t))
