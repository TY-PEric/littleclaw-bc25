"""towerphase25.py TEAM BATCH... : where the time goes for TEAM's k-th new tower (k=3 is the first after the two
starting towers; ruins held at the start are left out). Per tower, from the paint events in its 5x5:
  first = first TEAM paint in the 5x5 (passers-by count too)
  half  = first round with 12 of the 24 tiles already right for the type that was built
  full  = start of the last stretch in which all 24 tiles were right (pattern ready)
  cash  = first round at or after `full` with TEAM chips >= 1000 (from the TEAM lines)
  built = round the tower appeared
Medians per k, then the split of the ready-to-built wait: chips short at `full` (and how long), or chips there but
nobody completing. The last block is per-game paint actions of TEAM inside the 5x5 between first and full, and the
tiles the enemy painted there in that time."""
import sys, glob, os, statistics, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

PAT = {1: 18157905, 2: 15583086, 3: 4685252}          # paint, money, defense tower patterns (GameConstants)
def bit(p, dx, dy): return (p >> (5 * (dx + 2) + dy + 2)) & 1

team = sys.argv[1]
rows = collections.defaultdict(list)
for bt in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', bt, '*.bc25'))):
        names = {}; rteam = {}; started = False; held = set(); ruins = set()
        tile = {}                                        # (x,y) -> (team, sec) or absent
        chips = {}                                       # round -> TEAM chips
        order = []
        lines = open(dump(rp), encoding='utf-8', errors='replace').read().split('\n')
        for line in lines:
            p = line.split()
            if not p: continue
            k0 = p[0]
            if k0 == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k0 == 'ROW':
                y = int(p[1]); row = p[2] if len(p) > 2 else ''
                for x, ch in enumerate(row):
                    if ch == 'R': ruins.add((x, y))
            elif k0 == 'TYPE':
                i = int(p[1]); rteam[i] = int(p[2]); ty = int(p[3])
                if ty in (1, 2, 3):
                    c = (int(p[4]), int(p[5])); ruins.add(c)
                    if not started: held.add(c)
            elif k0 == 'E': break
        T = names.get(team)
        if T is None: continue
        near = collections.defaultdict(list)            # tile -> ruins whose 5x5 holds it
        for (rx, ry) in ruins:
            if (rx, ry) in held: continue
            for dx in range(-2, 3):
                for dy in range(-2, 3):
                    if dx or dy: near[(rx + dx, ry + dy)].append((rx, ry))
        good = {r: [0, 0, 0, 0] for r in ruins}          # matching tiles per type 1..3
        since = {r: [None, None, None, None] for r in ruins}
        half = {r: [None, None, None, None] for r in ruins}
        first = {}
        acts = collections.Counter(); foe = collections.Counter()
        built = {}; btype = {}
        def setile(t, new, rnd):
            old = tile.get(t)
            for r in near.get(t, ()):
                if r in built: continue
                dx, dy = t[0] - r[0], t[1] - r[1]
                for ty in (1, 2, 3):
                    want = bit(PAT[ty], dx, dy)
                    o = 1 if (old is not None and old[0] == T and old[1] == want) else 0
                    n = 1 if (new is not None and new[0] == T and new[1] == want) else 0
                    if o != n:
                        good[r][ty] += n - o
                        if good[r][ty] == 24: since[r][ty] = rnd
                        elif o and good[r][ty] == 23: since[r][ty] = None
                        if good[r][ty] >= 12 and half[r][ty] is None: half[r][ty] = rnd
            if new is None: tile.pop(t, None)
            else: tile[t] = new
        started = False
        for line in lines:
            p = line.split()
            if not p: continue
            k0 = p[0]
            if k0 == 'TYPE':
                i = int(p[1]); rteam[i] = int(p[2]); ty = int(p[3])
                if started and ty in (1, 2, 3) and rteam[i] == T:
                    c = (int(p[4]), int(p[5]))
                    if c not in held and c not in built:
                        built[c] = rnd; btype[c] = ty; order.append(c)
                continue
            if k0 == 'TEAM':
                if int(p[2]) == T: chips[int(p[1])] = int(p[3])
                continue
            if k0 != 'E': continue
            started = True
            rnd = int(p[1]); a = int(p[2]); kind = p[3]
            if kind == 'PAINT':
                t = (int(p[4]), int(p[5])); tm = rteam.get(a)
                sec = 1 if p[6] in ('1', 'true') else 0
                for r in near.get(t, ()):
                    if r in built: continue
                    if tm == T:
                        first.setdefault(r, rnd); acts[r] += 1
                    else: foe[r] += 1
                setile(t, (tm, sec), rnd)
            elif kind == 'UNPAINT':
                setile((int(p[4]), int(p[5])), None, rnd)
        maxr = max(chips) if chips else 0
        for k, c in enumerate(order, start=3):
            ty = btype[c]; b = built[c]
            f = first.get(c); h = half[c][ty]; s = since[c][ty]
            cash = None
            if s is not None:
                for q in range(s, b + 1):
                    if chips.get(q, 0) >= 1000: cash = q; break
            rows[k].append(dict(map=rp, ty=ty, first=f, half=h, full=s, cash=cash, built=b,
                                acts=acts[c], foe=foe[c], chips_full=chips.get(s) if s is not None else None))

def med(v):
    v = [x for x in v if x is not None]
    return ('%5.0f' % statistics.median(v)) if v else '    -'
print(team, ' '.join(sys.argv[2:]))
print('  k   n  first  half  full  cash  built | full->built wait: short of chips (n, med wait)  chips there (n, med wait)')
for k in sorted(rows):
    if k > 10: break
    R = rows[k]
    shortw = [r['built'] - r['full'] for r in R if r['full'] is not None and (r['chips_full'] or 0) < 1000]
    therew = [r['built'] - r['full'] for r in R if r['full'] is not None and (r['chips_full'] or 0) >= 1000]
    print('%3d %3d %s %s %s %s %s |   %2d %5s   %2d %5s' % (k, len(R), med([r['first'] for r in R]), med([r['half'] for r in R]),
          med([r['full'] for r in R]), med([r['cash'] for r in R]), med([r['built'] for r in R]),
          len(shortw), med(shortw), len(therew), med(therew)))
print('  k  paint acts first->built (med)  enemy paints in 5x5 (med)  types P/M/D')
for k in sorted(rows):
    if k > 10: break
    R = rows[k]
    c = collections.Counter(r['ty'] for r in R)
    print('%3d %10s %22s %12d/%d/%d' % (k, med([r['acts'] for r in R]), med([r['foe'] for r in R]), c[1], c[2], c[3]))
