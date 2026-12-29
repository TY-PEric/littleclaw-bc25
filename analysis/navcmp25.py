#!/usr/bin/env python3
"""navcmp25.py US_PREFIX BATCH... [--rmax R] : movement and bytecode numbers for both teams of each game, no WHY needed,
so the other team's bots can be measured the same way as ours (same maps, same sides).

Per team, over the mobile units' turns (soldier, splasher, mopper), rounds <= R (default all):
  bytecodes   mean / median / 90th percentile per turn, and the share of turns at or over the 17,500 limit
              (towers: share of tower turns at or over 20,000)
  moved       share of turns the unit changed tile
  idle        ready to move (move cooldown under 10 at the end of the turn, paint left) and did not move
  idle+ally   of those, with an ally unit on a touching tile at the start of the turn
  stuck       idle 5+ turns in a row: episodes per 100 unit-turns and the share of turns spent in them
  slow        did not move because the move cooldown was 10+ (low paint makes moves cost more) or paint was 0
  b&f         stepped back to the tile of two turns ago, twice in a row (A B A B)
  straight    over 10-turn windows with 8+ moves: shortest walk (walls and ruins blocked) from where the unit
              stood to where it ended, divided by the moves it made (1.0 = every move counted). Mean and share
              of windows at or under 0.5 (walking in circles or back and forth, or dancing on purpose)
US_PREFIX picks our team by package name (e.g. lc25).
"""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

args = sys.argv[1:]
RMAX = 100000
if '--rmax' in args:
    i = args.index('--rmax'); RMAX = int(args[i + 1]); del args[i:i + 2]
pref = args[0]
D8 = [(1, 0), (1, 1), (0, 1), (-1, 1), (-1, 0), (-1, -1), (0, -1), (1, -1)]
st = {'us': collections.Counter(), 'them': collections.Counter()}
bcs = {'us': [], 'them': []}
effs = {'us': [], 'them': []}
names_seen = collections.Counter()


def bfs_lim(W, H, block, sx, sy, lim):
    dist = {(sx, sy): 0}
    q = [(sx, sy)]
    for c in q:
        d = dist[c]
        if d >= lim: continue
        for dx, dy in D8:
            n = (c[0] + dx, c[1] + dy)
            if 0 <= n[0] < W and 0 <= n[1] < H and n not in dist and not block[n[1] * W + n[0]]:
                dist[n] = d + 1
                q.append(n)
    return dist


for b in args[1:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names, tteam, ttype, rows = {}, {}, {}, {}
        W = H = 0
        order = collections.defaultdict(list)
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            if line.startswith('T '):
                p = line.split()
                r = int(p[1])
                if r <= RMAX: order[r].append((p[2], int(p[3]), int(p[4]), int(p[6]), int(p[7]), int(p[9])))
            elif line.startswith('TYPE '):
                p = line.split(); tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
            elif line.startswith('ROW '):
                p = line.split(); rows[int(p[1])] = p[2] if len(p) > 2 else ''
            elif line.startswith('MAP '):
                p = line.split(); W, H = int(p[2]), int(p[3])
            elif line.startswith('TEAMNAME '):
                p = line.split(); names[p[1]] = p[2]
        us = next((k for k, v in names.items() if v.startswith(pref)), None)
        if us is None: continue
        for k, v in names.items():
            if k != us: names_seen[v] += 1
        block = [False] * (W * H)
        for y, s in rows.items():
            for x, ch in enumerate(s[:W]):
                if ch in '#R': block[y * W + x] = True
        bcache = {}
        prev = {}        # id -> (x, y, round, paint)
        hist = collections.defaultdict(list)   # id -> [(round, x, y)]
        run = collections.Counter()            # id -> idle streak
        for r in sorted(order):
            occ = {}
            for i, (x, y, rr, pt) in list(prev.items()):
                if rr < r - 1: del prev[i]; continue
                occ[(x, y)] = tteam.get(i)
            for i, x, y, paint, mcd, bc in order[r]:
                side = 'us' if tteam.get(i) == us else 'them'
                ty = ttype.get(i)
                p0 = prev.get(i)
                if p0 is not None and occ.get((p0[0], p0[1])) == tteam.get(i): del occ[(p0[0], p0[1])]
                occ[(x, y)] = tteam.get(i)
                prev[i] = (x, y, r, paint)
                S = st[side]
                if ty in ('1', '2', '3'):
                    S['tower_turns'] += 1
                    if bc >= 20000: S['tower_over'] += 1
                    continue
                if ty not in ('4', '5', '6'): continue
                S['turns'] += 1
                bcs[side].append(bc)
                if bc >= 17500: S['over'] += 1
                hist[i].append((r, x, y))
                if p0 is None: continue
                moved = (x, y) != (p0[0], p0[1])
                if moved:
                    S['moved'] += 1
                    if run[i] >= 5: S['stuck_ep'] += 1; S['stuck_turns'] += run[i]
                    run[i] = 0
                    h = hist[i]
                    if len(h) >= 4 and (h[-1][1], h[-1][2]) == (h[-3][1], h[-3][2]) and (h[-2][1], h[-2][2]) == (h[-4][1], h[-4][2]) \
                            and (h[-1][1], h[-1][2]) != (h[-2][1], h[-2][2]) and h[-1][0] - h[-4][0] == 3:
                        S['bf'] += 1
                elif mcd >= 10 or p0[3] == 0:
                    S['slow'] += 1
                else:
                    S['idle'] += 1
                    run[i] += 1
                    t = tteam.get(i)
                    if any(occ.get((p0[0] + dx, p0[1] + dy)) == t for dx, dy in D8): S['idle_ally'] += 1
        for i, rn in run.items():
            if rn >= 5:
                side = 'us' if tteam.get(i) == us else 'them'
                st[side]['stuck_ep'] += 1; st[side]['stuck_turns'] += rn
        # straightness over 10-turn windows
        for i, h in hist.items():
            side = 'us' if tteam.get(i) == us else 'them'
            for k in range(0, len(h) - 10, 10):
                w = h[k:k + 11]
                if w[-1][0] - w[0][0] != 10: continue
                moves = sum(1 for a, c in zip(w, w[1:]) if (a[1], a[2]) != (c[1], c[2]))
                if moves < 8: continue
                key = (w[0][1], w[0][2])
                dm = bcache.get(key)
                if dm is None: dm = bcache[key] = bfs_lim(W, H, block, key[0], key[1], 10)
                d = dm.get((w[-1][1], w[-1][2]))
                if d is None: continue
                effs[side].append(d / moves)

print('opponents:', dict(names_seen))
for side in ('us', 'them'):
    S = st[side]; n = max(1, S['turns']); bb = sorted(bcs[side]) or [0]
    e = effs[side]
    print('%-4s unit-turns %d  bytecodes mean %.0f median %d p90 %d  over limit %.2f%%  (towers over %.2f%%)' % (
        side, S['turns'], statistics.mean(bb), bb[len(bb) // 2], bb[int(len(bb) * 0.9)], 100.0 * S['over'] / n,
        100.0 * S['tower_over'] / max(1, S['tower_turns'])))
    print('     moved %.1f%%  idle %.1f%% (ally next to it %.1f%%)  stuck %.2f episodes/100 turns, %.1f%% of turns  '
          'slow %.1f%%  b&f %.2f%%' % (100.0 * S['moved'] / n, 100.0 * S['idle'] / n, 100.0 * S['idle_ally'] / n,
          100.0 * S['stuck_ep'] / n, 100.0 * S['stuck_turns'] / n, 100.0 * S['slow'] / n, 100.0 * S['bf'] / n))
    if e:
        print('     straight %.3f over %d windows, %.1f%% at or under 0.5' % (statistics.mean(e), len(e),
              100.0 * sum(1 for v in e if v <= 0.5) / len(e)))
