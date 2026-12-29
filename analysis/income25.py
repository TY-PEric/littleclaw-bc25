#!/usr/bin/env python3
"""income25.py TEAM BATCH... [--win 100] [--upto 300] : both teams' paint and chip income per window of rounds,
worked out from the rulebook formula (not measured from tower paint), median over the batches' games, ours / theirs:
  paint made   every paint tower each round: 5 x level + 3 x S   (S = the team's active resource patterns, TEAM line
               of the round before)
  new towers   500 paint for every tower the team built in the window (new towers come with 500 paint)
  chips made   every money tower each round: 20 + 10 x (level - 1) + 3 x S
Levels come from UPGRADE events (the starting towers get one in round 1). A game counts for a window only if it
lasted to the window's end.
"""
import sys, glob, collections, statistics
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump

def game(rp, team, win, upto):
    names, rteam, rtype = {}, {}, {}
    level = collections.Counter()
    srp = collections.defaultdict(int)       # team -> S as of the last TEAM line read
    acc = collections.defaultdict(int)       # (window, team, kind) -> amount
    last = 0
    for line in open(dump(rp)):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME': names[p[2]] = int(p[1])
        elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
        elif k == 'TEAM': srp[int(p[2])] = int(p[5])
        elif k == 'END': last = int(p[3])
        elif k == 'T':
            r, i = int(p[1]), int(p[2])
            ty = rtype.get(i, 9)
            if ty > 2 or r > upto: continue
            t, w = rteam[i], (r - 1) // win
            lv = 1 + level[i]
            if ty == 1: acc[(w, t, 'paint')] += 5 * lv + 3 * srp[t]
            else: acc[(w, t, 'chips')] += 20 + 10 * (lv - 1) + 3 * srp[t]
        elif k == 'E' and len(p) > 4:
            if p[3] == 'UPGRADE': level[int(p[4])] += 1
            elif p[3] == 'BUILD':
                r = int(p[1])
                if r <= upto: acc[((r - 1) // win, rteam.get(int(p[2])), 'built')] += 500
    me = names[team]
    return acc, me, last

def main():
    a = sys.argv[1:]
    win, upto = 100, 300
    if '--win' in a: i = a.index('--win'); win = int(a[i + 1]); del a[i:i + 2]
    if '--upto' in a: i = a.index('--upto'); upto = int(a[i + 1]); del a[i:i + 2]
    team, batches = a[0], a[1:]
    rows = collections.defaultdict(list)
    for b in batches:
        for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % b)):
            acc, me, last = game(rp, team, win, upto)
            for w in range(upto // win):
                if last < (w + 1) * win: continue
                rows[w].append(tuple(acc[(w, t, kd)] for t in (me, 3 - me) for kd in ('paint', 'built', 'chips')))
    print('median per game, ours / theirs')
    for w in sorted(rows):
        v = rows[w]
        m = [statistics.median(x[j] for x in v) for j in range(6)]
        print('r%d-%d  games %2d   paint made %5.0f / %5.0f   new-tower paint %5.0f / %5.0f   chips made %6.0f / %6.0f' % (
            w * win + 1, (w + 1) * win, len(v), m[0], m[3], m[1], m[4], m[2], m[5]))

main()
