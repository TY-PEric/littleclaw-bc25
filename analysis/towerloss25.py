#!/usr/bin/env python3
"""towerloss25.py TEAM BATCH... (run from the arena folder): how TEAM's towers are lost to the enemy.
For each TEAM tower the enemy destroyed (DIE with an enemy actor): round, tower type, damage it took in the 40 rounds
before by enemy unit type, distinct enemy attackers, rounds from the first hit of that siege to the death, TEAM units
within r^2 20 of it over the last 10 rounds (mean per round), shots the tower fired in the siege (ATTACK events by
it), and whether TEAM or the enemy rebuilt on that ruin within 100 rounds. Also the same damage split for towers that
took 200+ damage in a siege and survived."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
TN = {1: 'paint', 2: 'money', 3: 'defense', 4: 'sol', 5: 'spl', 6: 'mop'}
deaths = []; survived = collections.Counter(); nsurv = 0; games = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; tpos = {}; upos = collections.defaultdict(list)
        dmg = collections.defaultdict(list); shots = collections.defaultdict(list); dies = []; spawns = []; last = 0
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'E' and len(p) > 4:
                r = int(p[1]); a = int(p[2]); kind = p[3]
                if kind == 'DMG': dmg[int(p[4])].append((r, a, int(p[5])))
                elif kind == 'ATTACK': shots[a].append(r)
                elif kind == 'DIE': dies.append((r, a, int(p[4])))
                elif kind == 'SPAWN' and len(p) > 8: spawns.append((r, int(p[4]), int(p[5]), int(p[6]), int(p[7]), int(p[8])))
            elif k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                r = int(p[1]); i = int(p[2]); x, y = int(p[3]), int(p[4]); last = max(last, r)
                if rtype.get(i, 9) <= 3: tpos[i] = (x, y)
                else: upos[r].append((i, x, y))
        if team not in names: continue
        me = names[team]; games += 1
        killed = set()
        for r, a, v in dies:
            if rteam.get(v) != me or rtype.get(v, 9) > 3 or a == v: continue
            killed.add(v)
            hits = [h for h in dmg[v] if r - 40 <= h[0] <= r]
            # siege start: walk back while hits are no more than 10 rounds apart
            allh = sorted(h[0] for h in dmg[v] if h[0] <= r)
            s0 = r
            for t in reversed(allh):
                if s0 - t <= 10: s0 = t
                else: break
            by = collections.Counter()
            for t, att, d in hits: by[TN.get(rtype.get(att), '?')] += d
            att = {h[1] for h in hits}
            x, y = tpos.get(v, (0, 0))
            near = [sum(1 for i, ux, uy in upos[t] if rteam.get(i) == me and (ux - x) ** 2 + (uy - y) ** 2 <= 20) for t in range(r - 9, r + 1)]
            fired = sum(1 for t in shots[v] if s0 <= t <= r)
            reb = next((('ours' if tm == me else 'theirs', t - r) for t, i, tm, ty, sx, sy in spawns
                        if r < t <= r + 100 and (sx, sy) == (x, y) and ty <= 3), None)
            deaths.append(dict(r=r, typ=TN.get(rtype[v]), by=by, natt=len(att), siege=r - s0, near=statistics.mean(near),
                               fired=fired, reb=reb, enemy={TN.get(rtype.get(i), '?') for i in att}))
        for v, hs in dmg.items():
            if rteam.get(v) != me or rtype.get(v, 9) > 3 or v in killed: continue
            if sum(d for t, a, d in hs if rteam.get(a) != me) >= 200:
                nsurv += 1
                for t, a, d in hs: survived[TN.get(rtype.get(a), '?')] += d
print('%s: %d games, %d towers destroyed by the enemy (%.2f per game)' % (team, games, len(deaths), len(deaths) / max(games, 1)))
for lo, hi in ((1, 100), (101, 200), (201, 300), (301, 2000)):
    ds = [d for d in deaths if lo <= d['r'] <= hi]
    if not ds: continue
    tot = collections.Counter()
    for d in ds: tot.update(d['by'])
    s = sum(tot.values()) or 1
    print('r%d-%d: %d lost (%s) | damage in last 40 rounds: %s | attackers median %.0f | siege rounds median %.0f | our units '
          'within r2 20 %.1f | tower shots in siege median %.0f | rebuilt in 100 rounds: ours %d theirs %d' % (
        lo, hi, len(ds), ' '.join('%s %d' % (t, sum(1 for d in ds if d['typ'] == t)) for t in ('paint', 'money', 'defense')),
        ' '.join('%s %.0f%%' % (k, 100.0 * v / s) for k, v in tot.most_common()),
        statistics.median(d['natt'] for d in ds), statistics.median(d['siege'] for d in ds),
        statistics.mean(d['near'] for d in ds), statistics.median(d['fired'] for d in ds),
        sum(1 for d in ds if d['reb'] and d['reb'][0] == 'ours'), sum(1 for d in ds if d['reb'] and d['reb'][0] == 'theirs')))
s = sum(survived.values()) or 1
print('towers that took 200+ enemy damage and survived: %d; damage by %s' % (nsurv, ' '.join('%s %.0f%%' % (k, 100.0 * v / s) for k, v in survived.most_common())))
