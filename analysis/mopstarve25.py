#!/usr/bin/env python3
"""mopstarve25.py TEAM BATCH [N] (run from the arena folder): for starved moppers (died, paint 0 at the end, no tower hit), the last 14 turns:
paint, and the WHY job|reason; plus a summary of paint 10 turns before death and the job then"""
import sys, os, glob, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team, batch = sys.argv[1], sys.argv[2]
N = int(sys.argv[3]) if len(sys.argv) > 3 else 6
shown = 0; p10 = []; job10 = collections.Counter(); lifes = []; maxp = []
for rp in sorted(glob.glob(os.path.join('out', batch, '*.bc25'))):
    names = {}; rteam = {}; rtype = {}; hist = collections.defaultdict(list); why = {}; hit = collections.defaultdict(list); spawn = {}
    for line in open(dump(rp)):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME': names[p[2]] = int(p[1])
        elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
        elif k == 'T':
            i = int(p[2])
            if rtype.get(i) == 6 and rteam.get(i) == names.get(team): hist[i].append((int(p[1]), int(p[6]), why.get(i, '')))
        elif k == 'E' and len(p) > 4:
            r = int(p[1]); a = int(p[2]); kind = p[3]
            if kind == 'IND':
                f = line.split(' IND ', 1)[1].split('|')
                if len(f) > 3: why[a] = f[1] + '|' + f[3][:28]
            elif kind == 'SPAWN': spawn[int(p[4])] = r
            elif kind == 'DMG': hit[int(p[4])].append(r)
            elif kind == 'DIE':
                v = int(p[4])
                if rtype.get(v) != 6 or rteam.get(v) != names.get(team) or r > 300: continue
                h = hist[v]
                if not h or h[-1][1] != 0 or any(rr >= r - 3 for rr in hit[v]): continue
                lifes.append(r - spawn.get(v, r)); maxp.append(max(x[1] for x in h))
                if len(h) >= 10: p10.append(h[-10][1]); job10[h[-10][2].split('|')[0]] += 1
                if shown < N:
                    shown += 1
                    print('%s mopper %d died r%d (born r%d):' % (rp.split('/')[-1][:30], v, r, spawn.get(v, -1)))
                    for (rr, pp, w) in h[-14:]: print('   r%d paint %3d  %s' % (rr, pp, w))
print('starved moppers', len(p10), ' life median', statistics.median(lifes), ' paint 10 turns before death median', statistics.median(p10), ' job then', job10.most_common(6))
