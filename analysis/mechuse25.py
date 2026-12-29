#!/usr/bin/env python3
"""mechuse25.py TEAM BATCH... (run from the arena folder): which mechanics each side uses, mean per game over r1-300: transfers by actor->target type
(and sign), mop swings and units hit, attacks by actor type -> target kind, upgrades, defense towers built, splashes,
marks, own tower self-destructs (DIED), enemy units starved within r^2 8 of our moppers"""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
TN = {1: 'P', 2: 'M', 3: 'D', 4: 'sol', 5: 'spl', 6: 'mop'}
acc = collections.Counter(); ng = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        ng += 1; names = {}; rteam = {}; rtype = {}
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1]); continue
            if k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
            if k == 'DIED':
                r = int(p[1]); i = int(p[2])
                if r <= 300 and rtype.get(i, 9) <= 3: acc[('us' if rteam.get(i) == names.get(team) else 'them', 'tower self-destruct')] += 1
                continue
            if k != 'E' or len(p) < 4: continue
            r = int(p[1])
            if r > 300: continue
            a = int(p[2]); kind = p[3]
            side = 'us' if rteam.get(a) == names.get(team) else 'them'
            at = TN.get(rtype.get(a), '?')
            if kind == 'XFER':
                t = int(p[4]); amt = int(p[5])
                tt = TN.get(rtype.get(t), '?')
                tk = 'tower' if tt in 'PMD' else 'unit'
                ak = 'tower' if at in 'PMD' else at
                acc[(side, 'xfer %s->%s %s' % (ak, tk, 'give' if amt > 0 else 'take'))] += 1
            elif kind == 'MOP':
                hit = sum(1 for x in p[4:7] if int(x) != 0)
                acc[(side, 'mop swing')] += 1; acc[(side, 'mop swing units hit')] += hit
            elif kind == 'ATTACK':
                t = int(p[4]); tt = TN.get(rtype.get(t), '?')
                acc[(side, 'attack %s->%s' % ('tower' if at in 'PMD' else at, 'tower' if tt in 'PMD' else 'unit'))] += 1
            elif kind == 'UPGRADE': acc[(side, 'upgrade')] += 1
            elif kind == 'BUILD':
                t = int(p[4]); acc[(side, 'build ' + TN.get(rtype.get(t), '?'))] += 1
            elif kind == 'SPLASH': acc[(side, 'splash')] += 1
            elif kind == 'MARK': acc[(side, 'mark')] += 1
            elif kind == 'SPAWN':
                t = int(p[4]) if len(p) > 4 else 0
keys = sorted(set(k for s, k in acc))
print('%-28s %8s %8s   (mean per game r1-300, %d games)' % ('', 'us', 'them', ng))
for k in keys: print('%-28s %8.1f %8.1f' % (k, acc[('us', k)] / ng, acc[('them', k)] / ng))
