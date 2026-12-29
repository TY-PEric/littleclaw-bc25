#!/usr/bin/env python3
"""ruinstate25.py TEAM BATCH [rounds]: at given rounds, ruins on our half / their half by state: our tower, their tower,
free clean, free with enemy paint in the 5x5, free with our paint only; plus towers each side lost so far."""
import sys, glob, collections, statistics
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
team, batch = sys.argv[1], sys.argv[2]
at = [int(x) for x in sys.argv[3:]] or [100, 150, 200]
agg = collections.defaultdict(list)
for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % batch)):
    names, rteam, rtype = {}, {}, {}
    grid = {}; ruins = []; W = H = 0
    start = {1: [], 2: []}; towerAt = {}; lost = collections.Counter(); pos = {}
    todo = list(at)
    def snap(r):
        me = names[team]
        def mine(x, y):
            return min((x - a) ** 2 + (y - b) ** 2 for a, b in start[me]) < min((x - a) ** 2 + (y - b) ** 2 for a, b in start[3 - me])
        c = collections.Counter()
        for (x, y) in ruins:
            half = 'ours' if mine(x, y) else 'theirs'
            tw = towerAt.get((x, y))
            if tw is not None: st = 'our tower' if tw == me else 'their tower'
            else:
                ps = [grid.get((x + dx, y + dy)) for dx in range(-2, 3) for dy in range(-2, 3) if dx or dy]
                if any(p and p[0] == 3 - me for p in ps): st = 'free, enemy paint'
                elif any(p and p[0] == me for p in ps): st = 'free, our paint'
                else: st = 'free, clean'
            c[(half, st)] += 1
        for k in [(h, s) for h in ('ours', 'theirs') for s in ('our tower', 'their tower', 'free, clean', 'free, our paint', 'free, enemy paint')]:
            agg[(r,) + k].append(c[k])
        agg[(r, 'lost', 'ours')].append(lost[me]); agg[(r, 'lost', 'theirs')].append(lost[3 - me])
    for line in open(dump(rp)):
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
        elif k in ('T', 'E', 'TEAM'):
            r = int(p[1])
            while todo and r > todo[0]: snap(todo.pop(0))
            if k == 'T':
                i = int(p[2])
                if rtype.get(i, 9) <= 3:
                    loc = (int(p[3]), int(p[4]))
                    if r == 1 and loc not in pos.values(): start[rteam[i]].append(loc)
                    pos[i] = loc; towerAt[loc] = rteam[i]
            elif k == 'E' and len(p) > 4:
                if p[3] == 'PAINT': grid[(int(p[4]), int(p[5]))] = (rteam.get(int(p[2]), 0), p[6] == '1')
                elif p[3] == 'UNPAINT': grid.pop((int(p[4]), int(p[5])), None)
                elif p[3] == 'DIE':
                    i = int(p[4])
                    if i in pos and rtype.get(i, 9) <= 3:
                        towerAt.pop(pos[i], None); lost[rteam[i]] += 1
for r in at:
    print('round %d (median per game, mean in brackets, n=%d)' % (r, len(agg[(r, 'lost', 'ours')])))
    for half in ('ours', 'theirs'):
        print('  %-6s half: ' % half + '  '.join('%s %.1f (%.1f)' % (s, statistics.median(agg[(r, half, s)]), statistics.mean(agg[(r, half, s)])) for s in ('our tower', 'their tower', 'free, clean', 'free, our paint', 'free, enemy paint')))
    print('  towers lost so far: ours %.1f theirs %.1f' % (statistics.median(agg[(r, 'lost', 'ours')]), statistics.median(agg[(r, 'lost', 'theirs')])))
