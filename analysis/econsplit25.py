#!/usr/bin/env python3
"""econsplit25.py TEAM BATCH [--win 50] [--upto 300]: per window, median per game of where each side's income comes from:
paint towers (count, mean level), money towers, active patterns S, paint from tower levels vs from patterns, chips likewise."""
import sys, glob, collections, statistics
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
a = sys.argv[1:]
win, upto = 50, 300
if '--win' in a: i = a.index('--win'); win = int(a[i + 1]); del a[i:i + 2]
if '--upto' in a: i = a.index('--upto'); upto = int(a[i + 1]); del a[i:i + 2]
team, batches = a[0], a[1:]
rows = collections.defaultdict(list)
for b in batches:
    for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % b)):
        names, rteam, rtype = {}, {}, {}
        level = collections.Counter()
        srp = collections.defaultdict(int)
        acc = collections.defaultdict(float)
        seen = collections.defaultdict(set)   # (w, team, kind) -> tower ids that took a turn
        last = 0
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'TEAM':
                srp[int(p[2])] = int(p[5])
                r = int(p[1])
                if r <= upto: acc[((r - 1) // win, int(p[2]), 'S')] += int(p[5]) / win
            elif k == 'END': last = int(p[3])
            elif k == 'T':
                r, i = int(p[1]), int(p[2])
                ty = rtype.get(i, 9)
                if ty > 2 or r > upto: continue
                t, w = rteam[i], (r - 1) // win
                lv = 1 + level[i]
                if ty == 1:
                    acc[(w, t, 'pBase')] += 5 * lv; acc[(w, t, 'pSrp')] += 3 * srp[t]
                    acc[(w, t, 'nP')] += 1.0 / win; acc[(w, t, 'lvP')] += lv
                else:
                    acc[(w, t, 'cBase')] += 20 + 10 * (lv - 1); acc[(w, t, 'cSrp')] += 3 * srp[t]
                    acc[(w, t, 'nM')] += 1.0 / win; acc[(w, t, 'lvM')] += lv
            elif k == 'E' and len(p) > 4 and p[3] == 'UPGRADE':
                level[int(p[4])] += 1
                r = int(p[1])
                if r <= upto and r > 1: acc[((r - 1) // win, rteam.get(int(p[4])), 'upg')] += 1
        me = names[team]
        for w in range(upto // win):
            if last < (w + 1) * win: continue
            row = []
            for t in (me, 3 - me):
                nP = acc[(w, t, 'nP')]; nM = acc[(w, t, 'nM')]
                row += [nP, acc[(w, t, 'lvP')] / max(1, nP * win), nM, acc[(w, t, 'lvM')] / max(1, nM * win), acc[(w, t, 'S')],
                        acc[(w, t, 'pBase')] / win, acc[(w, t, 'pSrp')] / win, acc[(w, t, 'cBase')] / win, acc[(w, t, 'cSrp')] / win,
                        acc[(w, t, 'upg')]]
            rows[w].append(row)
print('median per game (per round), ours | theirs:  paintTowers lvl  moneyTowers lvl  S  | paint: towers + patterns | chips: towers + patterns | upgrades in window')
for w in sorted(rows):
    v = rows[w]
    m = [statistics.median(x[j] for x in v) for j in range(20)]
    f = lambda o: 'P %.1f L%.1f  M %.1f L%.1f  S %4.1f | paint %4.1f + %4.1f | chips %5.1f + %5.1f | upg %.0f' % tuple(m[o:o + 10])
    print('r%3d-%3d n%2d  %s  ||  %s' % (w * win + 1, (w + 1) * win, len(v), f(0), f(10)))
