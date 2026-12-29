#!/usr/bin/env python3
"""paintall25.py TEAM BATCH... [--win 50] [--upto 300] (run from the arena folder): paint each side actually made per
round, from the books: change in paint held by its towers (T lines) + paint into new units (SPAWN: soldier 200,
splasher 300, mopper 100) + paint units took from towers (XFER < 0) - paint units put back (XFER > 0). This counts
tower output, patterns, the 500 a new or rebuilt tower comes with, everything. Also units spawned and coverage at
the window's end. Mean over all games still running at the window's end (won and lost together: medians over lost games alone swing by 20 a round between versions). ours | theirs."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
args = sys.argv[1:]
WIN, UPTO = 50, 300
if '--win' in args: i = args.index('--win'); WIN = int(args[i + 1]); del args[i:i + 2]
if '--upto' in args: i = args.index('--upto'); UPTO = int(args[i + 1]); del args[i:i + 2]
team, batches = args[0], args[1:]
UPA = {4: 200, 5: 300, 6: 100}
cuts = list(range(0, UPTO + 1, WIN))
rows = collections.defaultdict(list)
for b in batches:
    res = {}
    for line in open(os.path.join('out', b, 'results.txt'), encoding='utf-8'):
        p = line.split()
        if len(p) >= 4: res[p[2]] = p[0] if p[3] == 'A' else p[1]
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; held = collections.Counter(); flow = collections.Counter()
        spawn = collections.Counter(); cov = {}; last = 0; mp = None
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'MAP': mp = p[1]; continue
            if k == 'TEAMNAME': names[p[2]] = int(p[1]); continue
            if k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
            if k == 'TEAM':
                r = int(p[1])
                if r in cuts: cov[(r, int(p[2]))] = int(p[4]) / 10
                continue
            if k == 'T':
                r = int(p[1]); last = max(last, r)
                if r in cuts and rtype.get(int(p[2]), 9) <= 3: held[(r, rteam[int(p[2])])] += int(p[6])
                continue
            if k == 'E' and len(p) > 5:
                r = int(p[1])
                if r > UPTO or r < 1: continue
                w = (r - 1) // WIN
                if p[3] == 'SPAWN' and int(p[6]) in UPA:
                    flow[(w, int(p[5]))] += UPA[int(p[6])]; spawn[(w, int(p[5]), int(p[6]))] += 1
                elif p[3] == 'XFER' and p[5] != '0':
                    a, t, amt = int(p[2]), int(p[4]), int(p[5])
                    if rtype.get(t, 9) <= 3 and a in rteam: flow[(w, rteam[a])] += -amt
        if team not in names: continue
        me = names[team]; won = res.get(mp) == team
        for w in range(len(cuts) - 1):
            r0, r1 = cuts[w], cuts[w + 1]
            if last < r1: continue
            row = []
            for tm in (me, 3 - me):
                h0 = held[(r0, tm)] if r0 > 0 else held[(1, tm)]
                made = held[(r1, tm)] - h0 + flow[(w, tm)]
                row.append((made / WIN, spawn[(w, tm, 4)], spawn[(w, tm, 5)], spawn[(w, tm, 6)], cov.get((r1, tm), 0)))
            rows[(w, None)].append(row)
print('%s: paint made per round (books), units spawned S/W/O, coverage at window end; mean per game, ours | theirs' % team)
for won in (None,):
    print('all games')
    for w in range(len(cuts) - 1):
        rr = rows[(w, won)]
        if not rr: continue
        def med(side, k): return statistics.mean([x[side][k] for x in rr])
        print('  r%4d-%4d n%2d  us %5.1f/rd  S/W/O %3.0f %3.0f %3.0f  cov %4.1f  |  them %5.1f/rd  S/W/O %3.0f %3.0f %3.0f  cov %4.1f'
              % (cuts[w] + 1, cuts[w + 1], len(rr), med(0, 0), med(0, 1), med(0, 2), med(0, 3), med(0, 4),
                 med(1, 0), med(1, 1), med(1, 2), med(1, 3), med(1, 4)))
