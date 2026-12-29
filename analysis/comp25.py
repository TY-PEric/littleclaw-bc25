#!/usr/bin/env python3
"""comp25.py TEAM BATCH... (run from the arena folder): mean alive units by type (soldier/splasher/mopper) for us and the opponent at given rounds,
and how many of each were built by r100/r200/r300"""
import sys, os, glob, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
RS = [50, 100, 150, 200, 250, 300]
alive = collections.defaultdict(float); built = collections.defaultdict(float); ng = collections.Counter()
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; last = collections.defaultdict(set); spawn = {}
        maxr = 0
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                r = int(p[1]); maxr = max(maxr, r)
                if r in RS: last[r].add(int(p[2]))
            elif k == 'E' and len(p) > 4 and p[3] == 'SPAWN': spawn[int(p[4])] = int(p[1])
        me = names.get(team)
        for r in RS:
            if r > maxr: continue
            ng[r] += 1
            for i in last[r]:
                ty = rtype.get(i)
                if ty is None or ty < 4: continue
                alive[(r, rteam[i] == me, ty)] += 1
        for i, r0 in spawn.items():
            ty = rtype.get(i)
            if ty is None or ty < 4: continue
            for R in (100, 200, 300):
                if r0 <= R and R <= maxr: built[(R, rteam.get(i) == me, ty)] += 1
        for R in (100, 200, 300):
            if R <= maxr: ng[('b', R)] += 1
nm = {4: 'sol', 5: 'spl', 6: 'mop'}
print('alive (mean over games still running)       us: sol spl mop |  them: sol spl mop')
for r in RS:
    if not ng[r]: continue
    u = ' '.join('%4.1f' % (alive[(r, True, t)] / ng[r]) for t in (4, 5, 6))
    th = ' '.join('%4.1f' % (alive[(r, False, t)] / ng[r]) for t in (4, 5, 6))
    print('r%3d (n %3d)                                    %s |        %s' % (r, ng[r], u, th))
for R in (100, 200, 300):
    n = ng[('b', R)]
    if not n: continue
    u = ' '.join('%4.1f' % (built[(R, True, t)] / n) for t in (4, 5, 6))
    th = ' '.join('%4.1f' % (built[(R, False, t)] / n) for t in (4, 5, 6))
    print('built by r%3d (n %3d)                           %s |        %s' % (R, n, u, th))
