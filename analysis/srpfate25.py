#!/usr/bin/env python3
"""srpfate25.py TEAM BATCH...: for every pattern TEAM completed ("srp done x,y" in its indicator strings), what happened
next: first change to any of its 25 tiles that breaks it (round offset, who: own soldier/splasher/mopper or enemy kind),
and whether it lived the 50 rounds. Also where the sites are: Chebyshev distance to the nearest ruin."""
import sys, glob, re, collections
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
team, batches = sys.argv[1], sys.argv[2:]
TY = {1: 'ptow', 2: 'mtow', 3: 'dtow', 4: 'sol', 5: 'spl', 6: 'mop'}
def sec(dx, dy):
    return (abs(dy) == 2 and dx != 0) or (abs(dy) == 1 and abs(dx) == 2) or (dx == 0 and dy == 0)
fate = collections.Counter(); per_game = []; dist = collections.Counter(); offs = collections.Counter(); rounds = []
done_late = 0
for b in batches:
    for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % b)):
        names, rteam, rtype = {}, {}, {}
        grid = {}; ruins = []; W = H = 0; last = 0
        live = {}   # center -> (round done)
        n = 0
        lines = open(dump(rp)).read().split('\n')
        for line in lines:
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'MAP': W, H = int(p[2]), int(p[3])
            elif k == 'ROW':
                y = int(p[1]); row = p[2] if len(p) > 2 else ''
                for x, ch in enumerate(row):
                    if ch == 'R': ruins.append((x, y))
                    elif ch in 'aA': grid[(x, y)] = (1, ch == 'A')
                    elif ch in 'bB': grid[(x, y)] = (2, ch == 'B')
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'END': last = int(p[3])
            elif k == 'E' and len(p) > 3:
                r, actor, kind = int(p[1]), int(p[2]), p[3]
                me = names.get(team)
                if kind == 'PAINT' or kind == 'UNPAINT':
                    x, y = int(p[4]), int(p[5])
                    if kind == 'PAINT': new = (rteam.get(actor, 0), p[6] == '1')
                    else: new = None
                    old = grid.get((x, y))
                    if new is None: grid.pop((x, y), None)
                    else: grid[(x, y)] = new
                    if new == old: continue
                    for c, r0 in list(live.items()):
                        dx, dy = x - c[0], y - c[1]
                        if abs(dx) > 2 or abs(dy) > 2: continue
                        if new == (me, sec(dx, dy)): continue
                        who = ('own ' if rteam.get(actor) == me else 'enemy ') + TY.get(rtype.get(actor, 0), '?')
                        age = r - r0
                        fate[(who, 'before 50' if age < 50 else 'after 50')] += 1
                        del live[c]
                elif kind == 'IND' and rteam.get(actor) == me:
                    m = re.search(r'srp done (\d+),(\d+)', line)
                    if m:
                        c = (int(m.group(1)), int(m.group(2)))
                        if c in live: continue
                        live[c] = r; n += 1; rounds.append(r)
                        d = min([max(abs(c[0] - a), abs(c[1] - bb)) for a, bb in ruins] or [99])
                        dist[min(d, 12)] += 1
                        offs[(c[0] % 4, c[1] % 4)] += 1
        for c, r0 in live.items():
            fate[('intact at end', 'lived 50' if last - r0 >= 50 else 'game ended <50')] += 1
        per_game.append(n)
print('patterns done per game', sorted(per_game), 'total', sum(per_game))
print('round done: ', sorted(rounds))
for k, v in sorted(fate.items(), key=lambda t: -t[1]): print('  %-22s %-16s %3d' % (k[0], k[1], v))
print('nearest ruin (cheb):', sorted(dist.items()))
