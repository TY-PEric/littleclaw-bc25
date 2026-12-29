"""types of our new towers by order k (k=3 is the first tower after the two we start with; rebuilds on a ruin we held
before are left out), and paint towers standing at r150/200/250.
usage: ttype25.py TEAM BATCH..."""
import sys, glob, collections
sys.path.insert(0, 'tools')
from mech25 import dump
team = sys.argv[1]
byk = collections.defaultdict(collections.Counter)
alive = collections.defaultdict(list)
ng = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob('out/%s/*.bc25' % b)):
        names = {}; rteam = {}; rtype = {}; loc = {}; seen = set(); k = 2; ng += 1
        standing = {}   # id -> type for our towers
        started = False
        snap = {150: None, 200: None, 250: None}
        last_r = 0
        def take(r):
            for s in snap:
                if snap[s] is None and r > s:
                    snap[s] = sum(1 for t in standing.values() if t == 1)
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
            elif p[0] == 'TYPE':
                i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
                if not started and rtype[i] in (1, 2, 3) and rteam[i] == names.get(team):
                    standing[i] = rtype[i]; seen.add((int(p[4]), int(p[5])))
            elif p[0] == 'E' and len(p) > 3:
                started = True
                r = int(p[1]); take(r)
                if p[3] == 'SPAWN' and len(p) > 8:
                    nid, tm, ty, x, y = int(p[4]), int(p[5]), int(p[6]), int(p[7]), int(p[8])
                    rteam[nid] = tm; rtype[nid] = ty
                    if tm == names.get(team) and ty in (1, 2, 3):
                        standing[nid] = ty
                        if r > 1 and (x, y) not in seen:
                            k += 1
                            byk[min(k, 12)]['PMD'[ty - 1]] += 1
                        seen.add((x, y))
                    elif tm == names.get(team) and r <= 1 and ty in (1, 2, 3):
                        seen.add((x, y))
                elif p[3] == 'DIE':
                    standing.pop(int(p[4]), None)
                elif p[3] == 'UPGRADE':
                    pass
        take(10 ** 9)
        for s in snap: alive[s].append(snap[s] or 0)
print('games', ng)
for k in sorted(byk): print(' k=%2d%s' % (k, '+' if k == 12 else ' '), ' '.join('%s %3d' % (t, byk[k][t]) for t in 'PMD'))
for s in sorted(alive): print(' paint towers standing r%d: %.2f' % (s, sum(alive[s]) / max(1, len(alive[s]))))
