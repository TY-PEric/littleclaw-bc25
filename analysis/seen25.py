#!/usr/bin/env python3
"""seen25.py TEAM BATCH... (run from the arena folder): share of ruins each team has had in sight (any of its robots
within r2 20) by rounds 25/50/75/100/150/200, split by half (nearer TEAM's starting towers or the enemy's).
Means over games. Also where TEAM's never-seen ruins on its own half lie at round 100."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
CUTS = (25, 50, 75, 100, 150, 200)
acc = collections.defaultdict(list)   # (who, half, cut) -> list of shares
where = collections.Counter(); whereN = 0; dists = []
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; start = {1: [], 2: []}; ruins = []; seen = {1: {}, 2: {}}; tpos = {}
        W = H = 0; towers = {1: set(), 2: set()}
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1]); continue
            if k == 'ROW':
                y = int(p[1]); row = p[2] if len(p) > 2 else ''
                H = max(H, y + 1); W = max(W, len(row))
                for x, ch in enumerate(row):
                    if ch == 'R': ruins.append((x, y))
                continue
            if k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
            if k != 'T': continue
            r = int(p[1])
            if r > 200: break
            i = int(p[2]); loc = (int(p[3]), int(p[4])); t = rteam.get(i)
            if t is None: continue
            if rtype.get(i, 9) <= 3 and r == 1 and loc not in start[t]: start[t].append(loc)
            sd = seen[t]
            for l in ruins:
                if l not in sd and (l[0] - loc[0]) ** 2 + (l[1] - loc[1]) ** 2 <= 20: sd[l] = r
        if team not in names or not start[1] or not start[2]: continue
        me = names[team]
        def half(l):
            a = min((l[0] - x) ** 2 + (l[1] - y) ** 2 for x, y in start[me]); c = min((l[0] - x) ** 2 + (l[1] - y) ** 2 for x, y in start[3 - me])
            return 'our half' if a < c else ('their half' if c < a else 'middle')
        for who, t in (('us', me), ('them', 3 - me)):
            for h in ('our half', 'their half'):
                rs = [l for l in ruins if half(l) == h]
                if not rs: continue
                for c in CUTS:
                    acc[(who, h, c)].append(sum(1 for l in rs if seen[t].get(l, 999) <= c) / len(rs))
        for l in ruins:
            if half(l) != 'our half' or seen[me].get(l, 999) <= 100: continue
            whereN += 1
            a = min(max(abs(l[0] - x), abs(l[1] - y)) for x, y in start[me])
            dists.append(a)
            edge = min(l[0], l[1], W - 1 - l[0], H - 1 - l[1])
            m = min((l[0] - x) ** 2 + (l[1] - y) ** 2 for x, y in start[me]) ** .5 / max(1e-9, min((l[0] - x) ** 2 + (l[1] - y) ** 2 for x, y in start[3 - me]) ** .5)
            where[('near an edge (<=4)' if edge <= 4 else 'inland') + (', near the middle' if m > 0.8 else ', our side')] += 1
            where[('seen by them by r100' if seen[3 - me].get(l, 999) <= 100 else 'unseen by them too')] += 1
print('%s: share of ruins in sight by round (mean over games)' % team)
print('  %-5s %-10s ' % ('', '') + ' '.join('r%-5d' % c for c in CUTS))
for who in ('us', 'them'):
    for h in ('our half', 'their half'):
        v = [acc[(who, h, c)] for c in CUTS]
        if v[0]: print('  %-5s %-10s ' % (who, h) + ' '.join('%5.0f%%' % (100 * statistics.mean(x)) for x in v) + '   (%d games)' % len(v[0]))
print('our-half ruins we had not seen by r100: %d, %.1f per game; steps from our nearest starting tower median %d' % (whereN, whereN / max(1, len(acc[('us', 'our half', 25)])), statistics.median(dists) if dists else -1))
for k, v in where.most_common(): print('   %-40s %d' % (k, v))
