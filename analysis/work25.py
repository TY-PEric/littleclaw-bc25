#!/usr/bin/env python3
"""work25.py US_PREFIX BATCH... [--rmax R] : do the units work while they move, and what crowding costs in paint.
Both teams measured the same way from the replay (no WHY needed), rounds <= R (default 300).

Per team and unit type (soldier, splasher, mopper), share of unit-turns:
  MA  moved and acted          M  moved only          A  stood and acted (painted, attacked, mopped, splashed,
  I   stood, did nothing, could have moved (move cooldown under 10, paint left)       transferred paint, built)
  S   stood and could not move (move cooldown 10+ or 0 paint)
  adjI / adjA   of the I and A turns, share with an ally (unit or tower) within r^2 2 at the end of the turn
Paint lost at the end of each turn (engine InternalRobot.processEndOfTurn): 1 per ally within r^2 2 (2 on enemy
paint), plus 1 on neutral and 2 on enemy paint (moppers twice that). Printed per unit-turn: ally part, ground part.
US_PREFIX picks our team by package name (e.g. lc25). Run from the arena folder.
"""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

args = sys.argv[1:]
RMAX = 300
if '--rmax' in args:
    i = args.index('--rmax'); RMAX = int(args[i + 1]); del args[i:i + 2]
pref = args[0]
ACTS = {'PAINT', 'ATTACK', 'MOP', 'SPLASH', 'XFER', 'UNPAINT', 'BUILD'}
TN = {'4': 'soldier', '5': 'splasher', '6': 'mopper'}
st = collections.defaultdict(collections.Counter)   # (side, type) -> counters
games = 0

for b in args[1:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names, tteam, ttype = {}, {}, {}
        W = H = 0
        paint = None
        rows = {}
        pos = {}          # id -> (x, y)
        seen = {}         # id -> last round with a T line
        occ = collections.defaultdict(set)   # team -> set of (x, y) of its robots and towers
        prev = {}         # id -> (x, y, paint, mcd, acd)
        us = None
        pend = None       # the turn being read: [id, r, x, y, paint, mcd, acd, acted]
        lastr = 0

        def finish(p):
            i, r, x, y, pt, mcd, acd, acted = p
            ty = ttype.get(i)
            if ty not in TN or r > RMAX: return
            t = tteam.get(i)
            side = 'us' if t == us else 'them'
            S = st[(side, TN[ty])]
            S['turns'] += 1
            # paint lost at the end of this turn
            own = paint[y * W + x]
            allies = 0
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    if (dx or dy) and (x + dx, y + dy) in occ[t]: allies += 1
            mm = 2 if ty == '6' else 1
            if own == 0:
                S['drain_ground'] += mm; S['drain_ally'] += allies
            elif own != t:
                S['drain_ground'] += 2 * mm; S['drain_ally'] += 2 * allies
            else:
                S['drain_ally'] += allies
            S['allies'] += allies
            p0 = prev.get(i)
            prev[i] = (x, y, pt, mcd, acd)
            if p0 is None: return
            moved = (x, y) != (p0[0], p0[1])
            if moved and acted: S['MA'] += 1
            elif moved: S['M'] += 1
            elif acted:
                S['A'] += 1
                if allies: S['adjA'] += 1
            elif mcd >= 10 or p0[2] == 0: S['S'] += 1
            else:
                S['I'] += 1
                if allies: S['adjI'] += 1

        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            c = line[:2]
            if c == 'T ':
                if pend is not None: finish(pend); pend = None
                p = line.split()
                r, i, x, y = int(p[1]), p[2], int(p[3]), int(p[4])
                if r != lastr:
                    # robots without a T line last round are gone
                    for j in [j for j, rr in seen.items() if rr < r - 1]:
                        q = pos.pop(j, None)
                        if q is not None: occ[tteam.get(j)].discard(q)
                        del seen[j]
                    lastr = r
                t = tteam.get(i)
                q = pos.get(i)
                if q is not None and q != (x, y): occ[t].discard(q)
                pos[i] = (x, y); occ[t].add((x, y)); seen[i] = r
                pend = [i, r, x, y, int(p[6]), int(p[7]), int(p[8]), False]
            elif c == 'E ':
                p = line.split()
                ev = p[3]
                if ev == 'PAINT' or ev == 'UNPAINT':
                    x, y = int(p[4]), int(p[5])
                    paint[y * W + x] = tteam.get(p[2], 0) if ev == 'PAINT' else 0
                if pend is not None and ev in ACTS and p[2] == pend[0]: pend[7] = True
            elif line.startswith('TYPE '):
                p = line.split(); tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
            elif line.startswith('ROW '):
                p = line.split(); y = int(p[1]); s = p[2] if len(p) > 2 else ''
                for x, ch in enumerate(s[:W]):
                    paint[y * W + x] = '1' if ch == 'a' else '2' if ch == 'b' else 0
            elif line.startswith('MAP '):
                p = line.split(); W, H = int(p[2]), int(p[3]); paint = [0] * (W * H)
            elif line.startswith('TEAMNAME '):
                p = line.split(); names[p[1]] = p[2]
                if p[2].startswith(pref): us = p[1]
        if pend is not None: finish(pend)
        games += 1

print('games', games, ' rounds <=', RMAX)
print('%-4s %-8s %7s  %5s %5s %5s %5s %5s   %5s %5s   %5s  %6s %6s' % (
    'side', 'type', 'turns', 'MA%', 'M%', 'A%', 'I%', 'S%', 'adjA', 'adjI', 'ally', 'dAlly', 'dGrnd'))
for side in ('us', 'them'):
    tot = collections.Counter()
    for ty in ('soldier', 'splasher', 'mopper', 'all'):
        S = tot if ty == 'all' else st[(side, ty)]
        if ty != 'all': tot.update(S)
        n = max(1, S['turns'])
        print('%-4s %-8s %7d  %5.1f %5.1f %5.1f %5.1f %5.1f   %5.1f %5.1f   %5.2f  %6.3f %6.3f' % (
            side, ty, S['turns'], 100.0 * S['MA'] / n, 100.0 * S['M'] / n, 100.0 * S['A'] / n, 100.0 * S['I'] / n,
            100.0 * S['S'] / n, 100.0 * S['adjA'] / max(1, S['A']), 100.0 * S['adjI'] / max(1, S['I']),
            S['allies'] / n, S['drain_ally'] / n, S['drain_ground'] / n))
