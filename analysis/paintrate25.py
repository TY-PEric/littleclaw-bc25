#!/usr/bin/env python3
"""paintrate25.py US_PREFIX BATCH... [--rmax R] : how much ground each unit type turns, per unit-turn, both teams.
Rounds <= R (default 300). Per team and unit type:
  turns            unit-turns
  acts/100         paint actions (soldier PAINT, splasher SPLASH, mopper UNPAINT/MOP) per 100 unit-turns
  tiles/100        tiles that changed to this team's paint per 100 unit-turns (from neutral + from the enemy)
  fromE/100        of those, tiles taken from the enemy
  same/100         paint events on a tile that was already this team's (colour change only or wasted)
  unpaint/100      enemy tiles cleaned to neutral (moppers)
Run from the arena folder.
"""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

args = sys.argv[1:]
RMAX = 300
if '--rmax' in args:
    i = args.index('--rmax'); RMAX = int(args[i + 1]); del args[i:i + 2]
pref = args[0]
TN = {'4': 'soldier', '5': 'splasher', '6': 'mopper'}
st = collections.defaultdict(collections.Counter)
games = 0
for b in args[1:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        tteam, ttype = {}, {}
        us = None; W = 0; paint = None
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            c = line[:2]
            if c == 'T ':
                p = line.split(); r = int(p[1])
                if r > RMAX: break
                ty = ttype.get(p[2])
                if ty in TN: st[('us' if tteam.get(p[2]) == us else 'them', TN[ty])]['turns'] += 1
            elif c == 'E ':
                p = line.split(); ev = p[3]
                if int(p[1]) > RMAX: break
                a = p[2]; ty = ttype.get(a); t = tteam.get(a)
                key = ('us' if t == us else 'them', TN.get(ty, 'tower'))
                S = st[key]
                if ev == 'PAINT':
                    x, y = int(p[4]), int(p[5]); old = paint[y * W + x]
                    if old == t: S['same'] += 1
                    else:
                        S['tiles'] += 1
                        if old != 0: S['fromE'] += 1
                    paint[y * W + x] = t
                    if ty == '4': S['acts'] += 1
                elif ev == 'UNPAINT':
                    x, y = int(p[4]), int(p[5])
                    if paint[y * W + x] not in (0, t): S['unpaint'] += 1
                    paint[y * W + x] = 0
                    if ty == '6': S['acts'] += 1
                elif ev == 'SPLASH' and ty == '5': S['acts'] += 1
                elif ev == 'MOP' and ty == '6' and p[4] != '0': S['swing'] += 1
            elif line.startswith('TYPE '):
                p = line.split(); tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
            elif line.startswith('ROW '):
                p = line.split(); y = int(p[1]); s = p[2] if len(p) > 2 else ''
                for x, ch in enumerate(s[:W]): paint[y * W + x] = '1' if ch == 'a' else '2' if ch == 'b' else 0
            elif line.startswith('MAP '):
                p = line.split(); W, H = int(p[2]), int(p[3]); paint = [0] * (W * H)
            elif line.startswith('TEAMNAME '):
                p = line.split()
                if p[2].startswith(pref): us = p[1]
        games += 1
print('games', games, ' rounds <=', RMAX)
print('%-4s %-8s %7s %9s %9s %9s %9s %10s %8s' % ('side', 'type', 'turns', 'acts/100', 'tiles/100', 'fromE/100',
                                                  'same/100', 'unpnt/100', 'tiles/g'))
for side in ('us', 'them'):
    for ty in ('soldier', 'splasher', 'mopper', 'tower'):
        S = st[(side, ty)]; n = max(1, S['turns'])
        if ty == 'tower':
            print('%-4s %-8s %7s %9s %9s %9s %9s %10s %8.0f' % (side, ty, '-', '-', '-', '-', '-', '-', S['tiles'] / max(1, games)))
            continue
        print('%-4s %-8s %7d %9.1f %9.1f %9.1f %9.1f %10.1f %8.0f' % (side, ty, S['turns'], 100.0 * S['acts'] / n,
              100.0 * S['tiles'] / n, 100.0 * S['fromE'] / n, 100.0 * S['same'] / n, 100.0 * S['unpaint'] / n,
              S['tiles'] / max(1, games)))
