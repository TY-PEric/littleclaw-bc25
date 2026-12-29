#!/usr/bin/env python3
"""tempo25.py TEAM BATCH... (run from the arena folder): tower tempo per side, like an RTS build-order timing table.
For N = 3..12: median over games of the first round the side had N towers alive at once (games that never got there
count as never; '-' when more than half never did), and how many games got there. Then towers alive at rounds
50/100/150/200/250/300 (mean over games still running), and towers the side lost to the enemy by r150 / r300."""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
INF = 10 ** 9
first = {s: collections.defaultdict(list) for s in ('us', 'them')}
alive = {s: collections.defaultdict(list) for s in ('us', 'them')}
lost = {s: {150: [], 300: []} for s in ('us', 'them')}
teamat = {s: collections.defaultdict(list) for s in ('us', 'them')}
games = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; cnt = collections.defaultdict(collections.Counter); last = 0
        tl = {}
        died = collections.Counter(); diedby = {150: collections.Counter(), 300: collections.Counter()}
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                r = int(p[1]); last = max(last, r); u = int(p[2])
                if rtype.get(u, 9) <= 3: cnt[r][rteam[u]] += 1
            elif k == 'TEAM':
                tl[(int(p[1]), int(p[2]))] = (int(p[3]), int(p[4]) / 10.0, int(p[5]))
            elif k == 'E' and len(p) > 4 and p[3] == 'DIE':
                r = int(p[1]); u = int(p[4])   # E round ACTOR DIE VICTIM: u is the victim
                if rtype.get(u, 9) <= 3 and len(p) > 4:
                    try: a = int(p[2])
                    except ValueError: continue
                    if a in rteam and rteam[a] != rteam[u]:
                        for R in (150, 300):
                            if r <= R: diedby[R][rteam[u]] += 1
        if team not in names: continue
        games += 1
        me = names[team]; op = 3 - me
        for side, t in (('us', me), ('them', op)):
            for N in range(3, 13):
                rr = INF
                for r in range(0, last + 1):
                    if cnt[r][t] >= N: rr = r; break
                first[side][N].append(rr)
            for R in (50, 100, 150, 200, 250, 300):
                if last >= R: alive[side][R].append(cnt[R][t])
            for R in (150, 300): lost[side][R].append(diedby[R][t])
            for R in (50, 100, 150, 200, 250, 300):
                if (R, t) in tl: teamat[side][R].append(tl[(R, t)])
def med(v):
    v = sorted(v); m = v[len(v) // 2] if len(v) % 2 else v[len(v) // 2 - 1]
    return '-' if m >= INF else str(m)
print('games', games)
print('first round with N towers alive (median; reached/games)')
print('  N   ' + '  '.join('%5d' % N for N in range(3, 13)))
for side in ('us', 'them'):
    print('%-5s ' % side + '  '.join('%5s' % med(first[side][N]) for N in range(3, 13)))
    print('%-5s ' % '' + '  '.join('%5s' % ('%d' % sum(1 for x in first[side][N] if x < INF)) for N in range(3, 13)))
print('towers alive (mean over games still running)')
for side in ('us', 'them'):
    print('%-5s ' % side + '  '.join('r%d %4.1f' % (R, sum(alive[side][R]) / max(1, len(alive[side][R]))) for R in (50, 100, 150, 200, 250, 300)))
for side in ('us', 'them'):
    print('%-5s lost to the enemy by r150 %.2f  by r300 %.2f' % (side, sum(lost[side][150]) / max(1, games), sum(lost[side][300]) / max(1, games)))
print('coverage %, active patterns, chips (mean over games still running)')
for side in ('us', 'them'):
    print('%-5s ' % side + '  '.join('r%d %4.1f%% %4.1f %5.0f' % (R, sum(x[1] for x in teamat[side][R]) / max(1, len(teamat[side][R])), sum(x[2] for x in teamat[side][R]) / max(1, len(teamat[side][R])), sum(x[0] for x in teamat[side][R]) / max(1, len(teamat[side][R]))) for R in (50, 100, 150, 200, 250, 300)))
