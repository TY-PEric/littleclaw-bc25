#!/usr/bin/env python3
# starve25.py (run from the arena folder) -- usage: starve25.py TEAM BATCH...  TEAM units that starved (died not by an enemy tower) r1-200: task when paint first hit 0 for good, the distance
# (Chebyshev) to the nearest ally tower and to the nearest ally tower holding >= 50 paint at that round, unit type
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]; task = collections.Counter(); dt = []; dtp = []; typ = collections.Counter(); zero_turns = []
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; tteam = {}; ttype = {}; trows = collections.defaultdict(list); hist = collections.defaultdict(list)
        why = {}; deaths = []
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split(maxsplit=4) if line.startswith('E ') else line.split()
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2]] = p[1]
            elif p[0] == 'TYPE': tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
            elif p[0] == 'T':
                r = int(p[1]); i = p[2]
                if r > 200: continue
                v = (r, int(p[3]), int(p[4]), int(p[6]))
                if ttype.get(i) in ('1', '2', '3'): trows[r].append((tteam.get(i), v[1], v[2], v[3]))
                else: hist[i].append(v)
            elif p[0] == 'E' and p[3] == 'IND': why[(int(p[1]), p[2])] = p[4].strip()
            elif p[0] == 'E' and p[3] == 'DIE':
                a = p[2]; d = p[4].split()[0]
                deaths.append((int(p[1]), a, d))
        me = names[team]
        for r, a, d in deaths:
            if r > 200 or tteam.get(d) != me or ttype.get(d) not in ('4', '5', '6'): continue
            if ttype.get(a) in ('1', '2', '3') and tteam.get(a) != me: continue   # killed by an enemy tower
            h = hist[d]
            if not h: continue
            k = len(h) - 1
            while k > 0 and h[k - 1][3] == 0: k -= 1
            r0, x, y, pa = h[k]
            zero_turns.append(len(h) - k)
            w = why.get((r0, d), why.get((r0 - 1, d), '?')).split('|')
            task[(w[0], w[1] if len(w) > 1 else '?')] += 1
            typ[ttype[d]] += 1
            tw = [(max(abs(x - tx), abs(y - ty)), tp) for s, tx, ty, tp in trows[r0] if s == me]
            if tw: dt.append(min(t[0] for t in tw))
            twp = [t[0] for t in tw if t[1] >= 50]
            dtp.append(min(twp) if twp else 99)
print('starved', len(dt), 'types', dict(typ), '; turns at 0 paint before death median', statistics.median(zero_turns))
print('task when paint hit 0:', task.most_common(8))
print('distance to nearest ally tower: median', statistics.median(dt), '; to one with >=50 paint: median', statistics.median(dtp), ', none such', sum(1 for v in dtp if v == 99))
