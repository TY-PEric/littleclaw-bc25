#!/usr/bin/env python3
"""rebuilds25.py TEAM BATCH: per game, towers TEAM built for the first time on a ruin vs rebuilt on a ruin where it had
a tower before (supply-module rebuilds), by window of 100 rounds."""
import sys, glob, collections, statistics
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
team, batch = sys.argv[1], sys.argv[2]
tot = collections.Counter(); games = 0; per = []
for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % batch)):
    names, rteam, rtype, pos = {}, {}, {}, {}
    had = set(); n = 0; games += 1
    for line in open(dump(rp)):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME': names[p[2]] = int(p[1])
        elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
        elif k == 'T':
            i = int(p[2])
            if rtype.get(i, 9) <= 3 and i not in pos: pos[i] = (int(p[3]), int(p[4]))
        elif k == 'E' and len(p) > 4 and p[3] == 'SPAWN' and int(p[6]) <= 3:
            i, t = int(p[4]), int(p[5]); loc = (int(p[7]), int(p[8]))
            if t != names[team]: continue
            r = int(p[1]); w = (r - 1) // 100
            if loc in had: tot[('rebuild', w)] += 1; n += 1
            else: tot[('first', w)] += 1
            had.add(loc)
    per.append(n)
print(batch, 'games', games, 'rebuilds per game', sorted(per))
for w in range(4):
    print('  r%d-%d  first builds %.2f  rebuilds %.2f per game' % (w * 100 + 1, w * 100 + 100, tot[('first', w)] / games, tot[('rebuild', w)] / games))
