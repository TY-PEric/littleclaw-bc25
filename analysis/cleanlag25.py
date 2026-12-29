"""Ruins on TEAM's half that had enemy paint (map paint or painted) in their 5x5 while free: the round the 5x5 last
became free of enemy paint, the first round after that a TEAM soldier targeted it (WHY tower) and the round TEAM built
a tower there (or none by R). Per map rows and medians."""
import sys, glob, collections, statistics
sys.path.insert(0, 'tools')
from mech25 import dump
team, bt = sys.argv[1], sys.argv[2]; R = int(sys.argv[3]) if len(sys.argv) > 3 else 200
rows = []
for rp in sorted(glob.glob('out/%s/*.bc25' % bt)):
    mp = rp.split('-on-')[1][:-5]
    names = {}; rteam = {}; rtype = {}; st = collections.defaultdict(list); ruins = set(); tile = {}
    lines = open(dump(rp), encoding='utf-8', errors='replace').read().split('\n')
    for line in lines:
        p = line.split()
        if not p: continue
        if p[0] == 'E': break
        if p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
        elif p[0] == 'ROW':
            for x, ch in enumerate(p[2] if len(p) > 2 else ''):
                c = (x, int(p[1]))
                if ch == 'R': ruins.add(c)
                elif ch in 'aA': tile[c] = 1
                elif ch in 'bB': tile[c] = 2
        elif p[0] == 'TYPE' and int(p[3]) in (1, 2, 3): st[int(p[2])].append((int(p[4]), int(p[5])))
    T = names[team]
    def ourhalf(c):
        a = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[T]); b = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[3-T])
        return a < b
    half = set(c for c in ruins if ourhalf(c)) - set(st[1]) - set(st[2])
    en = {c: sum(1 for dx in range(-2, 3) for dy in range(-2, 3) if tile.get((c[0]+dx, c[1]+dy)) == 3 - T) for c in half}
    had = {c for c in half if en[c] > 0}; cleanAt = {c: (0 if en[c] == 0 else None) for c in half}
    built = {}; tgtAfter = {}; cur = 0; started = False; tower = set()
    for line in lines:
        p = line.split()
        if not p: continue
        if p[0] == 'T':
            cur = int(p[1])
            if cur > R: break
            continue
        if p[0] == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
            if started and rtype[i] in (1, 2, 3):
                c = (int(p[4]), int(p[5]))
                if c in half and c not in built: built[c] = (rteam[i], cur)
            continue
        if p[0] != 'E': continue
        started = True; a = int(p[2]); k = p[3]
        if k in ('PAINT', 'UNPAINT'):
            c0 = (int(p[4]), int(p[5])); old = tile.get(c0)
            new = rteam.get(a) if k == 'PAINT' else None
            if k == 'PAINT': tile[c0] = new
            else: tile.pop(c0, None)
            if (old == 3 - T) != (new == 3 - T):
                for c in half:
                    if c in built or abs(c[0]-c0[0]) > 2 or abs(c[1]-c0[1]) > 2: continue
                    en[c] += 1 if new == 3 - T else -1
                    if new == 3 - T: had.add(c); cleanAt[c] = None; tgtAfter.pop(c, None)
                    elif en[c] == 0: cleanAt[c] = cur
        elif k == 'IND' and rteam.get(a) == T:
            f = line.split(None, 4)[4].split('|')
            if len(f) > 2 and f[1] == 'tower' and ',' in f[2]:
                try: tx, ty = f[2].split(','); c = (int(tx), int(ty))
                except ValueError: continue
                if c in half and cleanAt.get(c) is not None and c not in tgtAfter and c not in built: tgtAfter[c] = cur
    for c in had:
        b = built.get(c)
        if cleanAt.get(c) is None and not b: continue          # still dirty at R
        if b and b[0] != T: continue
        ca = cleanAt.get(c)
        rows.append((mp, c, ca, tgtAfter.get(c), b[1] if b else None))
lag1 = [r[3] - r[2] for r in rows if r[2] is not None and r[3] is not None]
lag2 = [r[4] - r[2] for r in rows if r[2] is not None and r[4] is not None]
print('%s %s: %d ruins on our half had enemy paint, then were clean (built by us or still free at r%d)' % (team, bt, len(rows), R))
print('  clean -> first tower job: median %s (n %d), quartiles %s' % (statistics.median(lag1) if lag1 else '-', len(lag1), statistics.quantiles(lag1, n=4) if len(lag1) > 1 else ''))
print('  clean -> built: median %s (n %d), quartiles %s' % (statistics.median(lag2) if lag2 else '-', len(lag2), statistics.quantiles(lag2, n=4) if len(lag2) > 1 else ''))
print('  clean but never jobbed by r%d: %d' % (R, sum(1 for r in rows if r[3] is None and r[4] is None)))
for r in sorted(rows, key=lambda r: (r[0], r[2] or 0)): print('   ', r)
