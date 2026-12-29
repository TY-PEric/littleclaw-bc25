#!/usr/bin/env python3
"""upgrade25.py TEAM BATCH... (run from the arena folder): upgrades per side (rounds 2-300): count per game by tower type, median round of the 1st/2nd/3rd;
then every game TEAM won: map, towers alive r100/r150 (us/them), coverage r150/r200, end round."""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
up = {'us': [], 'them': []}; nth = {'us': collections.defaultdict(list), 'them': collections.defaultdict(list)}
bytype = {'us': collections.Counter(), 'them': collections.Counter()}
wins = []; games = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; ups = collections.defaultdict(list); cnt = collections.defaultdict(collections.Counter)
        tl = {}; end = None; last = 0
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                r = int(p[1]); last = max(last, r); u = int(p[2])
                if r in (100, 150) and rtype.get(u, 9) <= 3: cnt[r][rteam[u]] += 1
            elif k == 'TEAM': tl[(int(p[1]), int(p[2]))] = int(p[4]) / 10.0
            elif k == 'E' and len(p) > 4 and p[3] == 'UPGRADE':
                r = int(p[1])
                if 2 <= r <= 300:
                    t = int(p[4]); ups[rteam.get(t, 0)].append((r, rtype.get(t, 0)))
            elif k == 'END': end = int(p[1])
        if team not in names: continue
        games += 1; me = names[team]; op = 3 - me
        for side, t in (('us', me), ('them', op)):
            v = sorted(ups[t]); up[side].append(len(v))
            for i, (r, ty) in enumerate(v[:3]): nth[side][i + 1].append(r)
            for r, ty in v: bytype[side][ty] += 1
        if end == me:
            m = os.path.basename(rp).split('-on-')[-1].replace('.bc25', '')
            wins.append((b, m, cnt[100][me], cnt[100][op], cnt[150][me], cnt[150][op], tl.get((150, me), 0), tl.get((150, op), 0), tl.get((200, me), 0), tl.get((200, op), 0), last))
def med(v):
    v = sorted(v); return v[(len(v) - 1) // 2] if v else '-'
print('games', games)
for side in ('us', 'them'):
    print('%-4s upgrades/game %.1f  by type paint %d money %d defense %d  1st/2nd/3rd median round %s/%s/%s (games with one: %d)' % (
        side, sum(up[side]) / max(1, games), bytype[side][1], bytype[side][2], bytype[side][3], med(nth[side][1]), med(nth[side][2]), med(nth[side][3]), len(nth[side][1])))
print('our wins: batch map towers r100 us/them r150 us/them cov r150 us/them r200 us/them end')
for w in wins: print('  %-12s %-22s %2d/%-2d %2d/%-2d  %4.1f/%-4.1f %4.1f/%-4.1f %d' % w)
