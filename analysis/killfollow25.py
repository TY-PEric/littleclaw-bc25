# killfollow25.py (run from the arena folder) TEAM BATCH... : each enemy tower on our half that we killed (r1-300): who hit it, enemy paint left in its
# 5x5, our splashers/moppers near, when one of ours first took it as clean/tower job, when the enemy paint was gone,
# who built next and when
import sys, glob, collections, statistics
sys.path.insert(0, 'tools')
from mech25 import dump
team = sys.argv[1]; R = 2000
rows = []; G = 0
for bt in sys.argv[2:]:
    for rp in sorted(glob.glob('out/%s/*.bc25' % bt)):
        G += 1; mp = rp.split('-on-')[1][:-5]
        names = {}; rteam = {}; rtype = {}; st = collections.defaultdict(list); tile = {}; loc = {}
        lines = open(dump(rp), encoding='utf-8', errors='replace').read().split('\n')
        for line in lines:
            p = line.split()
            if not p: continue
            if p[0] == 'E': break
            if p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
            elif p[0] == 'ROW':
                for x, ch in enumerate(p[2] if len(p) > 2 else ''):
                    c = (x, int(p[1]))
                    if ch in 'aA': tile[c] = 1
                    elif ch in 'bB': tile[c] = 2
            elif p[0] == 'TYPE' and int(p[3]) in (1, 2, 3): st[int(p[2])].append((int(p[4]), int(p[5])))
        T = names[team]; O = 3 - T
        def ourhalf(c):
            a = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[T]); b = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[O])
            return a < b
        def cnt(c, tm):
            return sum(1 for dx in range(-2, 3) for dy in range(-2, 3) if (dx or dy) and tile.get((c[0]+dx, c[1]+dy)) == tm)
        pos = {}; hits = collections.defaultdict(list); cur = 0; started = False
        open_ = []   # dicts being followed
        for line in lines:
            p = line.split()
            if not p: continue
            if p[0] == 'T':
                cur = int(p[1]); pos[int(p[2])] = (int(p[3]), int(p[4]))
                continue
            if p[0] == 'TYPE':
                i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3]); loc[i] = (int(p[4]), int(p[5]))
                if started and rtype[i] in (1, 2, 3):
                    for f in open_:
                        if f['c'] == loc[i] and f['next'] is None: f['next'] = ('us' if rteam[i] == T else 'them', cur - f['k'])
                continue
            if p[0] != 'E': continue
            started = True; a = int(p[2]); k = p[3]
            if k in ('PAINT', 'UNPAINT'):
                c0 = (int(p[4]), int(p[5]))
                if k == 'PAINT': tile[c0] = rteam.get(a)
                else: tile.pop(c0, None)
                for f in open_:
                    c = f['c']
                    if f['next'] is None and abs(c[0]-c0[0]) <= 2 and abs(c[1]-c0[1]) <= 2:
                        e = cnt(c, O)
                        if e < f['e0'] and f['first_less'] is None: f['first_less'] = cur - f['k']
                        if e == 0 and f['zero'] is None: f['zero'] = cur - f['k']
            elif k == 'DMG' and len(p) > 5:
                v = int(p[4])
                if rteam.get(v) == O and rtype.get(v) in (1, 2, 3) and rteam.get(a) == T: hits[v].append((cur, rtype.get(a)))
            elif k == 'DIE' and len(p) > 4:
                v = int(p[4])
                if rtype.get(v) in (1, 2, 3) and rteam.get(v) == O and cur <= 300 and ourhalf(loc[v]):
                    c = loc[v]
                    by = collections.Counter(t for r, t in hits[v] if r > cur - 15)
                    near = collections.Counter()
                    for i, q in pos.items():
                        if rteam.get(i) == T and rtype.get(i) in (5, 6) and max(abs(q[0]-c[0]), abs(q[1]-c[1])) <= 10: near[rtype[i]] += 1
                    open_.append({'mp': mp, 'c': c, 'k': cur, 'by': dict(by), 'e0': cnt(c, O), 'o0': cnt(c, T),
                                  'near': (near[5], near[6]), 'job': None, 'first_less': None, 'zero': None, 'next': None})
            elif k == 'IND' and rteam.get(a) == T:
                f2 = line.split(None, 4)[4].split('|') if len(line.split(None, 4)) > 4 else []
                if len(f2) > 2 and f2[1] in ('clean', 'tower') and ',' in f2[2]:
                    try: tx, ty = f2[2].split(','); c = (int(tx), int(ty))
                    except ValueError: continue
                    for f in open_:
                        if f['c'] == c and f['job'] is None and f['next'] is None and cur >= f['k']:
                            f['job'] = (f2[1], {4: 'sol', 5: 'spl', 6: 'mop'}.get(rtype.get(a)), cur - f['k'])
        rows += open_
print(G, 'games;', len(rows), 'kills of enemy towers on our half by r300')
print('  map c kill-round | hit by (last 15 r) | enemy/our tiles in 5x5 at kill | our splashers/moppers within 10 |'
      ' first clean/tower job of ours (+rounds) | enemy paint first less (+r) / gone (+r) | next tower (+r)')
for f in rows: print('  %-14s %-9s r%-4d %-28s e%-2d o%-2d near %s  job %-22s less %-4s zero %-4s next %s' % (
    f['mp'], f['c'], f['k'], f['by'], f['e0'], f['o0'], f['near'], f['job'], f['first_less'], f['zero'], f['next']))
