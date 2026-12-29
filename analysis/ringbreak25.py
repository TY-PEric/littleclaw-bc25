#!/usr/bin/env python3
"""ringbreak25.py TEAM BATCH... (run from the arena folder): towers refusing a rebuild for a wrong tile ('rebuild|x,y|no: tile P'): who last changed
that tile before the refusal (our/their soldier/splasher/mopper, or never changed since the start), counted once per
(tower, tile) episode"""
import sys, os, glob, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
c = collections.Counter(); ng = 0; st = collections.Counter()
TN = {1: 'ptower', 2: 'mtower', 3: 'dtower', 4: 'sol', 5: 'spl', 6: 'mop'}
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        ng += 1; names = {}; rteam = {}; rtype = {}; last = {}; seen = set()
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1]); continue
            if k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
            if k != 'E' or len(p) < 5: continue
            r = int(p[1]); a = int(p[2]); kind = p[3]
            if kind in ('PAINT', 'UNPAINT'):
                last[(int(p[4]), int(p[5]))] = (r, a, kind)
            elif kind == 'IND' and rteam.get(a) == names.get(team) and rtype.get(a, 0) <= 3:
                f = line.split(' IND ', 1)[1].rstrip('\n').split('|')
                if len(f) > 3 and f[1] == 'rebuild' and f[3].startswith('no: tile'):
                    try: x, y = map(int, f[2].split(','))
                    except ValueError: continue
                    if (a, x, y) in seen: continue
                    seen.add((a, x, y))
                    st[f[3].split()[-1]] += 1
                    l = last.get((x, y))
                    if l is None: c['never changed (still as at start / map)'] += 1
                    else:
                        side = 'our' if rteam.get(l[1]) == names.get(team) else 'their'
                        c['%s %s %s' % (side, TN.get(rtype.get(l[1], 0), '?'), l[2])] += 1
print('episodes per game', round(sum(c.values()) / ng, 1), ' wrong tile is', dict(st))
for k, v in c.most_common(): print('  %5.2f  %s' % (v / ng, k))
