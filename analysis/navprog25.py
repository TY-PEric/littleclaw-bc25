#!/usr/bin/env python3
"""navprog25.py TEAM BATCH... [--rmax R] [--far F] [--samples FILE] : did our units' moves bring them closer to their targets?

Game-agnostic way to see wall trouble and crowding in real games (needs only positions, cooldowns, walls and the target
each unit writes in its WHY string as field 3, "x,y").

For every turn of one of TEAM's mobile units (soldier, splasher, mopper) with a target in its WHY:
  D       = shortest walk (8 ways, walls and ruins blocked, units ignored) to the target, from the tile it stood on at the
            start of the turn (d0) and at the end (d1). Turns with d0 <= F (default 3) are left out: near the target a unit
            stops on purpose (painting a pattern, waiting for paint, in range of a tower).
  ready   = it moved, or its move cooldown at the end of the turn was under 10 (it could have moved and did not).
  waste   = 1 - (d0 - d1) on a ready turn: 0 for a step that is as good as the best, 1 for standing or a sideways step,
            2 for a step back. Ready turns minus progress = waste, so waste / ready turns is the share of usable turns
            that did not bring the unit closer.
Why a wasted turn was wasted (positions of the other units at the moment of the turn: the replay keeps turn order):
  ally    every tile one step closer was taken, at least one of them by an ally (crowding)
  enemy   every tile one step closer was taken, by enemy units or towers only
  tower   the free tiles one step closer were all inside an enemy tower's attack range (avoided on purpose)
  stay    a tile one step closer was free and the unit stood still
  short   the same, but its WHY bytecode trail (|BC ... end N) shows it had used over 15,500 bytecodes: no budget left to walk
  side    a tile one step closer was free and the unit stepped elsewhere (detour, sidestep, step back)
  act     it attacked, mopped or splashed this turn and did not move (not counted as waste)
Not ready (left out of waste): move cooldown 10+ at the end of a turn it did not move (low paint slows moving), 0 paint at
the start of the turn (the engine refuses moves at 0 paint), or the turn ran over the bytecode limit.
Columns per build: far turns, ready share, waste per 100 far ready turns by reason, and the nav char (diag builds write
|N<char><blocked> into the WHY) of the wasted turns.
"""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

args = sys.argv[1:]
RMAX, FAR = 100000, 3
if '--rmax' in args:
    i = args.index('--rmax'); RMAX = int(args[i + 1]); del args[i:i + 2]
if '--far' in args:
    i = args.index('--far'); FAR = int(args[i + 1]); del args[i:i + 2]
SAMP = None
if '--samples' in args:
    i = args.index('--samples'); SAMP = open(args[i + 1], 'w'); del args[i:i + 2]
team = args[0]
D8 = [(1, 0), (1, 1), (0, 1), (-1, 1), (-1, 0), (-1, -1), (0, -1), (1, -1)]


def bfs(W, H, block, tx, ty):
    """distance to (tx,ty) over tiles not in block (the target itself counts as free)"""
    dist = [-1] * (W * H)
    dist[ty * W + tx] = 0
    q = [ty * W + tx]
    for c in q:
        x, y, d = c % W, c // W, dist[c] + 1
        for dx, dy in D8:
            nx, ny = x + dx, y + dy
            if 0 <= nx < W and 0 <= ny < H:
                n = ny * W + nx
                if dist[n] < 0 and not block[n]:
                    dist[n] = d
                    q.append(n)
    return dist


tot = collections.Counter()
navc = collections.Counter()
task = collections.Counter()
maps = collections.Counter()
games = 0
for b in args[1:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names, tteam, ttype = {}, {}, {}
        W = H = 0
        rows = {}
        order = collections.defaultdict(list)       # round -> [(id, x, y, mcd)] in turn order
        why = {}
        acted = set()
        mname = '?'
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            if line.startswith('T '):
                p = line.split()
                r = int(p[1])
                if r <= RMAX + 1:
                    order[r].append((p[2], int(p[3]), int(p[4]), int(p[7]), int(p[6]), int(p[9])))
            elif line.startswith('E '):
                p = line.split(maxsplit=4)
                if len(p) < 4: continue
                if p[3] == 'IND':
                    why[(p[2], int(p[1]))] = p[4].strip() if len(p) > 4 else ''
                elif p[3] in ('ATTACK', 'MOP', 'SPLASH'):
                    acted.add((p[2], int(p[1])))
            elif line.startswith('TYPE '):
                p = line.split(); tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
            elif line.startswith('ROW '):
                p = line.split(); rows[int(p[1])] = p[2] if len(p) > 2 else ''
            elif line.startswith('MAP '):
                p = line.split(); mname = p[1]; W, H = int(p[2]), int(p[3])
            elif line.startswith('TEAMNAME '):
                p = line.split(); names[p[2]] = p[1]
        if team not in names: continue
        me = names[team]
        games += 1
        block = [False] * (W * H)
        for y, s in rows.items():
            for x, ch in enumerate(s[:W]):
                if ch in '#R': block[y * W + x] = True
        dcache = {}
        prev = {}                                    # id -> (x, y, round) after its last turn
        ppaint = {}                                  # id -> paint after its last turn (0 paint: it cannot move)
        for r in sorted(order):
            if r > RMAX: break
            turns = order[r]
            etw = [(x, y, 16 if ttype.get(i) == '3' else 9) for i, (x, y, rr) in prev.items()
                   if rr >= r - 1 and ttype.get(i) in ('1', '2', '3') and tteam.get(i) != me]
            occ = {}                                 # tile -> team of the unit standing there at this moment
            for i, (x, y, rr) in list(prev.items()):
                if rr < r - 1: del prev[i]; continue  # no turn last round: dead
                occ[(x, y)] = tteam.get(i)
            for i, x, y, mcd, paint, bc in turns:
                p0 = prev.get(i)
                paint0 = ppaint.get(i, 1)
                ppaint[i] = paint
                if p0 is not None:
                    p0 = (p0[0], p0[1])
                    if occ.get(p0) == tteam.get(i): del occ[p0]
                occ[(x, y)] = tteam.get(i)
                prev[i] = (x, y, r)
                if p0 is None or tteam.get(i) != me or ttype.get(i) not in ('4', '5', '6'): continue
                w = why.get((i, r))
                if not w: continue
                f = w.split('|')
                if len(f) < 3 or ',' not in f[2]: continue
                try:
                    tx, ty = map(int, f[2].split(','))
                except ValueError:
                    continue
                if not (0 <= tx < W and 0 <= ty < H): continue
                dm = dcache.get((tx, ty))
                if dm is None:
                    dm = dcache[(tx, ty)] = bfs(W, H, block, tx, ty)
                d0 = dm[p0[1] * W + p0[0]]
                d1 = dm[y * W + x]
                if d0 < 0:
                    tot['unreachable'] += 1; continue
                if d0 <= FAR: continue
                tot['far'] += 1
                moved = (x, y) != p0
                if not moved and mcd >= 10:
                    tot['cooldown'] += 1; continue
                if not moved and paint0 == 0:
                    tot['nopaint'] += 1; continue
                if not moved and bc >= 17500:
                    tot['overrun'] += 1; continue
                if not moved and (i, r) in acted:
                    tot['act'] += 1; continue
                tot['ready'] += 1
                waste = 1 - (d0 - d1) if d1 >= 0 else 1
                tot['progress'] += d0 - d1 if d1 >= 0 else 0
                if waste <= 0: continue
                # was a closer tile free at the moment of the turn? (the unit's own old tile is free for this test)
                closer = []
                for dx, dy in D8:
                    nx, ny = p0[0] + dx, p0[1] + dy
                    if 0 <= nx < W and 0 <= ny < H and dm[ny * W + nx] == d0 - 1 and not block[ny * W + nx]:
                        closer.append((nx, ny))
                who = [occ.get(c) if c != (x, y) else None for c in closer]
                if moved:
                    # the unit now stands on (x,y): judge by the others; a closer tile that only it holds was free
                    who = [occ.get(c) if c != (x, y) else None for c in closer]
                if closer and all(wv is not None for wv in who):
                    why_c = 'ally' if me in who else 'enemy'
                elif closer and etw and all(wv is not None or any((c[0] - ex) ** 2 + (c[1] - ey) ** 2 <= er
                                                                  for ex, ey, er in etw) for c, wv in zip(closer, who)):
                    why_c = 'tower'                  # the free closer tiles are all in an enemy tower's range
                else:
                    why_c = 'side' if moved else 'stay'
                if why_c == 'stay' and '|BC ' in w:
                    try:
                        if int(w.split(' end ')[1].split('|')[0].split()[0]) > 15500: why_c = 'short'
                    except (IndexError, ValueError):
                        pass
                tot[why_c] += waste
                tot['waste'] += waste
                nf = next((g for g in f if g.startswith('N') and len(g) > 1), None)
                navc[(why_c, nf[1] if nf else '?')] += waste
                task[(why_c, f[1])] += waste
                maps[(why_c, mname)] += waste
                if SAMP:
                    SAMP.write('%s %s %s %s r%d u%s %d,%d -> %d,%d tgt %d,%d d %d->%d | %s\n' % (
                        why_c, nf[1] if nf else '?', f[1], mname, r, i, p0[0], p0[1], x, y, tx, ty, d0, d1, w))

print('games %d   turns with a target more than %d steps away: %d   unreachable target: %d' % (
    games, FAR, tot['far'], tot['unreachable']))
far = max(1, tot['far']); rd = max(1, tot['ready'])
print('of those: ready %.1f%%   move cooldown %.1f%%   0 paint %.1f%%   ran over the bytecode limit %.1f%%   '
      'attacked/mopped/splashed in place %.1f%%' % (100.0 * tot['ready'] / far, 100.0 * tot['cooldown'] / far,
      100.0 * tot['nopaint'] / far, 100.0 * tot['overrun'] / far, 100.0 * tot['act'] / far))
print('progress per ready turn %.3f   waste per 100 ready turns %.1f:  ally %.1f  enemy %.1f  tower %.1f  stay %.1f  '
      'short %.1f  side %.1f' % (tot['progress'] / rd, 100.0 * tot['waste'] / rd, 100.0 * tot['ally'] / rd,
      100.0 * tot['enemy'] / rd, 100.0 * tot['tower'] / rd, 100.0 * tot['stay'] / rd, 100.0 * tot['short'] / rd,
      100.0 * tot['side'] / rd))
for c in ('ally', 'stay', 'side'):
    print('  %-5s nav char: %s' % (c, ', '.join(['%s %d' % (k[1], v) for k, v in navc.most_common() if k[0] == c][:8])))
    print('  %-5s task:     %s' % (c, ', '.join(['%s %d' % (k[1], v) for k, v in task.most_common() if k[0] == c][:6])))
    print('  %-5s maps:     %s' % (c, ', '.join(['%s %d' % (k[1], v) for k, v in maps.most_common() if k[0] == c][:6])))
