#!/usr/bin/env python3
"""unit25.py BATCH MAP ID R0 R1 (run from the arena folder): one unit's turns from a replay dump, for checking by hand.
Each turn: round, position, hp, paint, move/action cooldown, bytecodes, its events, and its WHY when it changed."""
import sys, os, glob
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
b, m, uid, r0, r1 = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4]), int(sys.argv[5])
rp = [x for x in glob.glob(os.path.join('out', b, '*.bc25')) if x.endswith('-on-%s.bc25' % m)][0]
cur = None
for line in open(dump(rp)):
    p = line.split()
    if not p:
        continue
    if p[0] in ('T', 'E') and len(p) > 2:
        r = int(p[1])
        if r > r1:
            break
        if r < r0 or p[2] != uid:
            continue
        if p[0] == 'T':
            if cur:
                print(cur)
            cur = 'r%d (%s,%s) hp %s paint %s cd %s/%s bc %s' % (r, p[3], p[4], p[5], p[6], p[7], p[8], p[9])
        else:
            cur += '  ' + ' '.join(p[3:])
    elif p[0] in ('TYPE', 'TEAMNAME') and len(p) > 1 and (p[1] == uid or p[0] == 'TEAMNAME'):
        print(line.rstrip())
if cur:
    print(cur)
