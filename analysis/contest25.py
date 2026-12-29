#!/usr/bin/env python3
"""contest25.py TEAM BATCH... (run from the arena folder): towers fought over, median per game.
Halves: a tile is on TEAM's half when it is nearer (squared distance) to TEAM's nearest starting tower than to the
enemy's. Per window: TEAM damage dealt to enemy towers (by unit type), enemy towers TEAM destroyed, TEAM towers the
enemy destroyed, share of TEAM soldier/splasher turns spent on the enemy half, and TEAM soldiers' deaths by half and by
killer (tower or unit)."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
W = [(1, 100), (101, 200), (201, 300)]
agg = collections.defaultdict(list)
games = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; start = {1: [], 2: []}; pos = {}
        cnt = collections.Counter()
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE':
                i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
            elif k == 'T':
                r = int(p[1]); i = int(p[2]); x, y = int(p[3]), int(p[4]); pos[i] = (x, y)
                if r == 1 and rtype.get(i, 0) <= 3: start[rteam[i]].append((x, y))
                me = names.get(team)
                if rteam.get(i) == me and rtype.get(i) in (4, 5):
                    dm = min((x - a) ** 2 + (y - c) ** 2 for a, c in start[me]) if start[me] else 0
                    de = min((x - a) ** 2 + (y - c) ** 2 for a, c in start[3 - me]) if start[3 - me] else 1 << 30
                    for a, z in W:
                        if a <= r <= z:
                            cnt[('turns', rtype[i], a)] += 1
                            if de < dm: cnt[('enemyhalf', rtype[i], a)] += 1
                            break
            elif k == 'E' and len(p) > 4:
                r = int(p[1]); actor = int(p[2]); kind = p[3]
                me = names.get(team)
                win = next((a for a, z in W if a <= r <= z), None)
                if win is None: continue
                if kind == 'DMG':
                    tgt = int(p[4]); amt = int(p[5])
                    if rteam.get(actor) == me and rteam.get(tgt) != me and rtype.get(tgt, 0) <= 3:
                        cnt[('dmgTower', rtype.get(actor), win)] += amt
                elif kind == 'DIE':
                    v = int(p[4])
                    if rtype.get(v, 0) <= 3 and v != actor:
                        if rteam.get(v) == me: cnt[('lostTower', win)] += 1
                        elif rteam.get(actor) == me: cnt[('killTower', win)] += 1
                    if rteam.get(v) == me and rtype.get(v) == 4 and v != actor:
                        x, y = pos.get(v, (0, 0))
                        dm = min((x - a) ** 2 + (y - c) ** 2 for a, c in start[me]) if start[me] else 0
                        de = min((x - a) ** 2 + (y - c) ** 2 for a, c in start[3 - me]) if start[3 - me] else 1 << 30
                        killer = 'tower' if rtype.get(actor, 0) <= 3 else 'unit'
                        cnt[('solDied', 'enemy half' if de < dm else 'our half', killer, win)] += 1
        games += 1
        for a, z in W:
            for ty in (4, 5):
                t = cnt[('turns', ty, a)]
                agg[('share', ty, a)].append(100.0 * cnt[('enemyhalf', ty, a)] / t if t else 0)
                agg[('dmg', ty, a)].append(cnt[('dmgTower', ty, a)])
            agg[('kill', a)].append(cnt[('killTower', a)]); agg[('lost', a)].append(cnt[('lostTower', a)])
            for h in ('our half', 'enemy half'):
                for kl in ('tower', 'unit'):
                    agg[('died', h, kl, a)].append(cnt[('solDied', h, kl, a)])
med = lambda v: statistics.median(v) if v else 0
mean = lambda v: statistics.mean(v) if v else 0
print('%s: %d games (median per game; mean in brackets)' % (team, games))
for a, z in W:
    print('r%d-%d  enemy towers destroyed %.1f (%.2f)  ours lost %.1f (%.2f) | turns on enemy half: soldiers %.0f%% splashers %.0f%% | '
          'damage to enemy towers: soldiers %.0f (%.0f) splashers %.0f (%.0f)'
          % (a, z, med(agg[('kill', a)]), mean(agg[('kill', a)]), med(agg[('lost', a)]), mean(agg[('lost', a)]),
             med(agg[('share', 4, a)]), med(agg[('share', 5, a)]), med(agg[('dmg', 4, a)]), mean(agg[('dmg', 4, a)]),
             med(agg[('dmg', 5, a)]), mean(agg[('dmg', 5, a)])))
    print('          soldiers killed (mean): our half by towers %.1f, by units %.1f | enemy half by towers %.1f, by units %.1f'
          % (mean(agg[('died', 'our half', 'tower', a)]), mean(agg[('died', 'our half', 'unit', a)]),
             mean(agg[('died', 'enemy half', 'tower', a)]), mean(agg[('died', 'enemy half', 'unit', a)])))
