# idlewhy25.py US_PREFIX RMAX BATCH...: our idle turns (ready to move, did not move) by WHY task|reason, near/far (3 Chebyshev) from the WHY target, ally adjacent. Run from the arena folder.
import sys, glob, os, collections, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
pref, RMAX = sys.argv[1], int(sys.argv[2])
D8 = [(1,0),(1,1),(0,1),(-1,1),(-1,0),(-1,-1),(0,-1),(1,-1)]
c = collections.Counter(); ca = collections.Counter(); tot = 0; idle = 0
for b in sys.argv[3:]:
    for rp in sorted(glob.glob('out/%s/*.bc25' % b)):
        names, tteam, ttype = {}, {}, {}; order = collections.defaultdict(list); why = {}
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            if line.startswith('T '):
                p = line.split(); r = int(p[1])
                if r <= RMAX: order[r].append((p[2], int(p[3]), int(p[4]), int(p[6]), int(p[7])))
            elif line.startswith('E '):
                p = line.split(maxsplit=4)
                if len(p) > 4 and p[3] == 'IND': why[(p[2], int(p[1]))] = p[4].strip()
            elif line.startswith('TYPE '):
                p = line.split(); tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
            elif line.startswith('TEAMNAME '):
                p = line.split(); names[p[1]] = p[2]
        us = next((k for k, v in names.items() if v.startswith(pref)), None)
        prev = {}
        for r in sorted(order):
            occ = {}
            for i, (x, y, rr, pt) in list(prev.items()):
                if rr < r - 1: del prev[i]; continue
                occ[(x, y)] = tteam.get(i)
            for i, x, y, paint, mcd in order[r]:
                p0 = prev.get(i)
                if p0 is not None and occ.get((p0[0], p0[1])) == tteam.get(i): del occ[(p0[0], p0[1])]
                occ[(x, y)] = tteam.get(i); prev[i] = (x, y, r, paint)
                if tteam.get(i) != us or ttype.get(i) not in ('4', '5', '6') or p0 is None: continue
                tot += 1
                if (x, y) != (p0[0], p0[1]) or mcd >= 10 or p0[3] == 0: continue
                idle += 1
                w = why.get((i, r), '')
                f = w.split('|')
                if len(f) < 4: key = 'no WHY (over the limit)'; near = '?'
                else:
                    rs = re.sub(r'\d+', '#', f[3])[:28]
                    key = f[0] + ' ' + f[1] + '|' + rs
                    near = '?'
                    if ',' in f[2]:
                        try:
                            tx, ty = map(int, f[2].split(',')); d = max(abs(tx - x), abs(ty - y)); near = 'near' if d <= 3 else 'far'
                        except ValueError: pass
                c[(near, key)] += 1
                if any(occ.get((p0[0] + dx, p0[1] + dy)) == us for dx, dy in D8): ca[(near, key)] += 1
print('our unit-turns %d, idle %d (%.1f%%), idle with ally adjacent %d (%.1f%%)' % (tot, idle, 100.0 * idle / tot, sum(ca.values()), 100.0 * sum(ca.values()) / tot))
nn = collections.Counter(); na = collections.Counter()
for (n, k), v in c.items(): nn[n] += v
for (n, k), v in ca.items(): na[n] += v
print('by distance to the WHY target:', ', '.join('%s %.1f%% (ally %.1f%%)' % (n, 100.0 * v / tot, 100.0 * na[n] / tot) for n, v in nn.most_common()))
print('top idle reasons (% of all our unit-turns; ally adjacent):')
for (n, k), v in c.most_common(22): print('  %5.2f%%  %5.2f%%  %-4s %s' % (100.0 * v / tot, 100.0 * ca[(n, k)] / tot, n, k))
