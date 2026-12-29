#!/usr/bin/env python3
"""bcstep25.py TEAM BATCH... (run from the arena folder): soldiers' spawn-turn checkpoint deltas, unwrapped turns only, by job"""
import sys, os, glob, collections, statistics, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
rows = collections.defaultdict(list); nwrap = collections.Counter(); ntot = collections.Counter()
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; seen = set()
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'E' and len(p) > 3 and p[3] == 'IND':
                i = int(p[2])
                if rteam.get(i) != names.get(team) or rtype.get(i) != 4 or i in seen: continue
                seen.add(i)
                m = re.search(r'\|BC ([\d ]+) end (\d+)', line)
                if not m: continue
                v = [int(x) for x in m.group(1).split()] + [int(m.group(2))]
                if len(v) != 9: continue
                job = line.split('IND ', 1)[1].split('|')[1]
                ntot[job] += 1
                if any(v[j] < v[j - 1] for j in range(1, 9)): nwrap[job] += 1; continue
                rows[job].append([v[0]] + [v[j] - v[j - 1] for j in range(1, 9)])
                rows['ALL'].append(rows[job][-1])
print('             init   Mem.init  Ustart  scan  sense  startrest  pick   job   report | total (unwrapped)')
for job in ['ALL', 'explore', 'tower', 'paint']:
    vs = rows[job]
    if not vs: continue
    med = [statistics.median(c) for c in zip(*vs)]
    print('%-8s n%4d %s | %6d' % (job, len(vs), ' '.join('%6d' % x for x in med), sum(med)))
