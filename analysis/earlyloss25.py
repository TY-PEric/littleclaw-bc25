#!/usr/bin/env python3
"""earlyloss25.py TEAM R BATCH... (run from the arena folder): TEAM towers the enemy destroyed by round R: count, type, age (rounds since the tower
first appeared), and whether it stood nearer the enemy's starting towers than ours (enemy half)."""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]; R = int(sys.argv[2]); ages = []; types = collections.Counter(); far = 0; games = 0; n = 0
for b in sys.argv[3:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; born = {}; pos = {}; start = collections.defaultdict(list)
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE':
                u = int(p[1]); rteam[u] = int(p[2]); rtype[u] = int(p[3])
            elif k == 'T':
                u = int(p[2])
                if rtype.get(u, 9) <= 3 and u not in born:
                    born[u] = int(p[1]); pos[u] = (int(p[3]), int(p[4]))
                    if int(p[1]) <= 1: start[rteam[u]].append(pos[u])
            elif k == 'E' and len(p) > 4 and p[3] == 'DIE':
                r = int(p[1]); u = int(p[4])   # E round ACTOR DIE VICTIM: u is the victim
                if r > R or rtype.get(u, 9) > 3 or team not in names or rteam.get(u) != names[team]: continue
                try: a = int(p[2])
                except ValueError: continue
                if a not in rteam or rteam[a] == rteam[u]: continue
                n += 1; ages.append(r - born.get(u, r)); types[rtype[u]] += 1
                me = names[team]; x, y = pos[u]
                dm = min((x - sx) ** 2 + (y - sy) ** 2 for sx, sy in start[me]); do = min((x - sx) ** 2 + (y - sy) ** 2 for sx, sy in start[3 - me])
                if do < dm: far += 1
        if team in names: games += 1
ages.sort()
print('games %d  towers lost by r%d: %d (%.2f/game)  paint %d money %d defense %d  on the enemy half %d' % (games, R, n, n / max(1, games), types[1], types[2], types[3], far))
if ages: print('age at death: median %d, quartiles %d-%d, under 50 rounds %d' % (ages[len(ages) // 2], ages[len(ages) // 4], ages[3 * len(ages) // 4], sum(1 for a in ages if a < 50)))
