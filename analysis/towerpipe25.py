"""towerpipe25.py TEAM BATCH... : for TEAM's k-th new tower (k=3 is the first after the two we start with; a ruin held
before is left out), median round it was first in sight of one of TEAM's units (r2 20), first targeted by a tower job
(WHY 'tower|x,y', our bots only), first painted in its 5x5 by TEAM, and stood. Games that never reach k are left out
of that k."""
import sys, glob, os, statistics, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
acc = collections.defaultdict(lambda: collections.defaultdict(list))
for bt in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', bt, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; started = False; held = set(); ruins = []
        seen = {}; job = {}; paint1 = {}; built = []
        W = H = 0
        lines = open(dump(rp), encoding='utf-8', errors='replace').read().split('\n')
        for line in lines:
            p = line.split()
            if not p: continue
            if p[0] == 'E': started = True
            elif p[0] == 'MAP': W, H = int(p[2]), int(p[3])
            elif p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
            elif p[0] == 'ROW':
                y = int(p[1]); row = p[2] if len(p) > 2 else ''
                for x, ch in enumerate(row):
                    if ch in 'R': ruins.append((x, y))
            elif p[0] == 'TYPE':
                i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
                if not started and rtype[i] in (1, 2, 3): ruins.append((int(p[4]), int(p[5])))
                if not started and rtype[i] in (1, 2, 3) and rteam[i] == names.get(team): held.add((int(p[4]), int(p[5])))
        ruins = list(set(ruins))
        started = False
        us = names.get(team)
        rset = set(ruins)
        near = collections.defaultdict(list)   # tile -> ruins whose 5x5 holds it
        for (rx, ry) in ruins:
            for dx in range(-2, 3):
                for dy in range(-2, 3):
                    near[(rx + dx, ry + dy)].append((rx, ry))
        for line in lines:
            p = line.split()
            if not p: continue
            if p[0] == 'T':
                r = int(p[1]); i = int(p[2])
                if rteam.get(i) != us or rtype.get(i, 0) < 4: continue
                x, y = int(p[3]), int(p[4])
                for (rx, ry) in ruins:
                    if (rx, ry) not in seen and (rx - x) ** 2 + (ry - y) ** 2 <= 20: seen[(rx, ry)] = r
            elif p[0] == 'E' and len(p) > 3:
                started = True
                r = int(p[1]); a = int(p[2]); kind = p[3]
                if kind == 'SPAWN' and len(p) > 8:
                    rteam[int(p[4])] = int(p[5]); rtype[int(p[4])] = int(p[6])
                    if int(p[5]) == us and int(p[6]) in (1, 2, 3) and r > 1:
                        xy = (int(p[7]), int(p[8]))
                        if xy not in held:
                            held.add(xy); built.append((xy, r))
                elif kind == 'PAINT' and rteam.get(a) == us and len(p) > 5:
                    for ru in near.get((int(p[4]), int(p[5])), []):
                        if ru not in paint1: paint1[ru] = r
                elif kind == 'IND' and rteam.get(a) == us:
                    f = line.split(None, 4)[4].split('|')
                    if len(f) > 2 and f[1] == 'tower':
                        try:
                            xy = tuple(map(int, f[2].split(',')))
                            if xy not in job: job[xy] = r
                        except Exception: pass
        for k, (xy, r) in enumerate(built, start=3):
            if k > 9: break
            d = acc[k]
            d['seen'].append(seen.get(xy, r)); d['job'].append(job.get(xy, r)); d['paint'].append(paint1.get(xy, r)); d['stood'].append(r)
print('%s %s' % (team, ' '.join(sys.argv[2:])))
print('  k   n   seen   job(ours)  first paint  stood')
for k in sorted(acc):
    d = acc[k]
    md = lambda v: statistics.median(v)
    print(' %2d %3d  %5d   %5d     %5d     %5d' % (k, len(d['stood']), md(d['seen']), md(d['job']), md(d['paint']), md(d['stood'])))
