#!/usr/bin/env python3
"""overjob25.py TEAM TYPE BATCH... (run from the arena folder): for TEAM's units of TYPE (4 sol, 5 spl, 6 mop), later turns (not the spawn turn) that hit
the bytecode limit: the job|reason written at the end of the continuation (the unit's IND one round later), against all
later turns with that job; and, where |BC is present and wraps, the checkpoint after which it wrapped"""
import sys, glob, os, collections, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]; TY = int(sys.argv[2])
over = collections.Counter(); alljob = collections.Counter(); wrapat = collections.Counter(); nover = 0; nfound = 0
for b in sys.argv[3:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; first = set(); pend = {}
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                i = int(p[2])
                if rteam.get(i) != names.get(team) or rtype.get(i) != TY: continue
                if i not in first: first.add(i); continue
                if int(p[9]) >= 17500: pend[i] = int(p[1]); nover += 1
            elif k == 'E' and len(p) > 3 and p[3] == 'IND':
                i = int(p[2])
                if rteam.get(i) != names.get(team) or rtype.get(i) != TY: continue
                f = line.split(' IND ', 1)[1].rstrip('\n').split('|')
                job = f[1] if len(f) > 1 else '?'
                rs = re.sub(r'\d+', 'N', f[3])[:40] if len(f) > 3 else ''
                alljob[job] += 1
                r = int(p[1])
                if i in pend and pend[i] == r - 1:
                    del pend[i]; nfound += 1
                    over[(job, rs)] += 1
                    m = re.search(r'\|BC ([\d ]+) end (\d+)', line)
                    if m:
                        v = [int(x) for x in m.group(1).split()] + [int(m.group(2))]
                        at = next((j for j in range(len(v) - 1) if v[j + 1] < v[j]), None)
                        wrapat[(len(v), at)] += 1
print('overrun later turns %d, continuation WHY found %d' % (nover, nfound))
jt = collections.Counter()
for (j, r), n in over.items(): jt[j] += n
for j, n in jt.most_common(10):
    print('  %-10s %5d overruns  (%.1f%% of its %d turns)' % (j, n, 100.0 * n / max(1, alljob[j]), alljob[j]))
print('top job|reason:')
for (j, r), n in over.most_common(12): print('  %5d  %s|%s' % (n, j, r))
print('wrap after checkpoint (n checkpoints, index):', dict(wrapat.most_common(8)))
