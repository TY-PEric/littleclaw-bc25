"""Ruins on TEAM's half where the other team built the first tower (rounds 1..R): when TEAM first saw it, first
painted in its 5x5, first targeted it (WHY tower/clean), its own paint count there just before the enemy built,
enemy paint count, and the round the enemy built it; plus how near (Chebyshev) TEAM's nearest tower was then."""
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
    seen = {}; ptd = {}; tgt = {}; built = {}; ours = {}; towers = {}; tid = {}; cid = {}; cur = 0; started = False
    for c in st[1]: towers[c] = 1
    for c in st[2]: towers[c] = 2
    snapo = {}
    for line in lines:
        p = line.split()
        if not p: continue
        if p[0] == 'T':
            cur = int(p[1])
            if cur > R: break
            a = int(p[2])
            if rteam.get(a) == T:
                x, y = int(p[3]), int(p[4])
                for c in half:
                    if c not in seen and (c[0]-x)**2 + (c[1]-y)**2 <= 20: seen[c] = cur
            continue
        if p[0] == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
            if started and rtype[i] in (1, 2, 3):
                c = (int(p[4]), int(p[5])); tid[i] = c; towers[c] = rteam[i]; cid[c] = i
                if c in half and c not in built:
                    built[c] = (rteam[i], cur)
                    own = sum(1 for dx in range(-2, 3) for dy in range(-2, 3) if tile.get((c[0]+dx, c[1]+dy)) == T)
                    en = sum(1 for dx in range(-2, 3) for dy in range(-2, 3) if tile.get((c[0]+dx, c[1]+dy)) == 3 - T)
                    ot = [max(abs(d[0]-c[0]), abs(d[1]-c[1])) for d, tm in towers.items() if tm == T]
                    snapo[c] = (own, en, min(ot) if ot else 99)
            elif rtype[i] in (1, 2, 3): tid[i] = (int(p[4]), int(p[5])); cid[tid[i]] = i
            continue
        if p[0] == 'DIED':
            c = tid.get(int(p[2]))
            if c and cid.get(c) == int(p[2]): towers.pop(c, None)   # a same-round rebuild comes before the DIED line
            continue
        if p[0] != 'E': continue
        started = True
        a = int(p[2]); k = p[3]
        if k == 'PAINT':
            c0 = (int(p[4]), int(p[5])); tile[c0] = rteam.get(a)
            if rteam.get(a) == T:
                for c in half:
                    if c not in ptd and abs(c[0]-c0[0]) <= 2 and abs(c[1]-c0[1]) <= 2: ptd[c] = cur
        elif k == 'UNPAINT': tile.pop((int(p[4]), int(p[5])), None)
        elif k == 'DIE':
            c = tid.get(int(p[4]))
            if c and cid.get(c) == int(p[4]): towers.pop(c, None)
        elif k == 'IND' and rteam.get(a) == T:
            f = line.split(None, 4)[4].split('|')
            if len(f) > 2 and f[1] in ('tower', 'clean') and ',' in f[2]:
                try: tx, ty = f[2].split(','); c = (int(tx), int(ty))
                except ValueError: continue
                if c in half and c not in tgt: tgt[c] = cur
    for c, (tm, r) in built.items():
        if tm != T:
            rows.append((mp, c, r, seen.get(c), ptd.get(c), tgt.get(c)) + snapo[c])
print('%s %s: %d ruins on our half the enemy built first by round %d (%.2f a game)' % (team, bt, len(rows), R, len(rows) / 24))
print('%-15s %-8s %5s %5s %5s %5s %4s %4s %4s' % ('map', 'ruin', 'built', 'seen', 'ptd', 'tgt', 'own', 'en', 'tow'))
for r in sorted(rows, key=lambda r: r[2]):
    print('%-15s %-8s %5d %5s %5s %5s %4d %4d %4d' % (r[0], '%d,%d' % r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8]))
