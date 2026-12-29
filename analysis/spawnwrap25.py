#!/usr/bin/env python3
"""spawnwrap25.py TEAM TYPE BATCH... (run from the arena folder): spawn turns of TEAM's TYPE units: mean step costs on unwrapped turns, and where wrapped
turns wrapped (checkpoint index; 0 before Mem.init, 1 after Mem.init, 2 Unit.start, 3 after scan, 4 after sense,
5 end of start, 6 after Jobs.pick or mopper/splasher equivalent, 7 after job)"""
import sys, glob, os, collections, re, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]; TY = int(sys.argv[2])
rows = []; wraps = collections.Counter(); n = 0; byround = collections.Counter(); wr = collections.Counter(); lens = collections.Counter()
for b in sys.argv[3:]:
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
                if rteam.get(i) != names.get(team) or rtype.get(i) != TY or i in seen: continue
                seen.add(i)
                m = re.search(r'\|BC ([\d ]+) end (\d+)', line)
                if not m: continue
                v = [int(x) for x in m.group(1).split()] + [int(m.group(2))]
                lens[len(v)] += 1
                n += 1; w = (int(p[1]) - 1) // 100; byround[w] += 1
                at = next((j for j in range(len(v) - 1) if v[j + 1] < v[j]), None)
                if at is None: rows.append([v[j + 1] - v[j] for j in range(len(v) - 1)])
                else: wraps[at] += 1; wr[w] += 1
print('spawn turns with |BC %d, wrapped %d (%.1f%%); checkpoint counts %s' % (n, sum(wraps.values()), 100.0 * sum(wraps.values()) / max(1, n), dict(lens)))
print('  wrapped after checkpoint:', sorted(wraps.items()))
print('  by round window (wrapped/all):', ' '.join('r%d-%d %d/%d' % (w * 100 + 1, w * 100 + 100, wr[w], byround[w]) for w in sorted(byround)))
if rows:
    L = max(len(r) for r in rows); rows = [r for r in rows if len(r) == L]
    print('  unwrapped mean step costs:', [int(statistics.mean(r[j] for r in rows)) for j in range(L)])
