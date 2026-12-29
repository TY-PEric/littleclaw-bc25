#!/usr/bin/env python3
"""spend25.py TEAM BATCH... [--win 100] [--upto 300] (run from the arena folder): where each side's chips and paint
go, mean per game per window of rounds, ours | theirs.
  chips: units (soldier 250, splasher 400, mopper 300), new towers (1000; BUILD on a tile that never held a tower of
         that team), rebuilds (1000; BUILD where that team's tower stood before), upgrades (2500 to level 2, 5000 to
         level 3; level from the max health in the UPGRADE line; round-1 upgrades of the starting towers left out),
         resource patterns (200; XFER x 0 = completeResourcePattern)
  paint: units built (soldier 200, splasher 300, mopper 100), paint units took out of towers (XFER to a tower < 0),
         paint units put into towers (XFER to a tower > 0)
Type codes in dumps: 1 paint tower, 2 money, 3 defense, 4 soldier, 5 splasher, 6 mopper."""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

args = sys.argv[1:]
WIN, UPTO = 100, 300
if '--win' in args: i = args.index('--win'); WIN = int(args[i + 1]); del args[i:i + 2]
if '--upto' in args: i = args.index('--upto'); UPTO = int(args[i + 1]); del args[i:i + 2]
team, batches = args[0], args[1:]
UCH = {4: 250, 5: 400, 6: 300}
UPA = {4: 200, 5: 300, 6: 100}
LV = {1500: 2, 2000: 3, 2500: 2, 3000: 3}   # max health after an upgrade: paint/money 1500/2000, defense 2500/3000
KEYS = ['units', 'newT', 'rebuild', 'upg', 'srp', 'pUnits', 'pOut', 'pIn', 'nSol', 'nSpl', 'nMop', 'nNewT', 'nReb', 'nUpg',
        'nSrp', 'nP', 'nM', 'nD']
acc = {s: collections.defaultdict(float) for s in ('us', 'them')}
games = 0
for b in batches:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; loc = {}; towerAt = collections.defaultdict(set)
        rows = []
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2]] = int(p[1]); continue
            if p[0] == 'TYPE':
                i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3]); loc[i] = (int(p[4]), int(p[5]))
                continue
            if p[0] == 'E' and len(p) > 3 and p[3] in ('SPAWN', 'BUILD', 'UPGRADE', 'XFER'): rows.append(p)
        if team not in names: continue
        us = names[team]
        games += 1
        for t, (x, y) in loc.items():
            pass
        seenTower = {1: set(), 2: set()}
        for i, tt in rtype.items():
            if tt <= 3 and i in loc and i < 10000: seenTower[rteam[i]].add(loc[i])   # starting towers
        for p in rows:
            r = int(p[1])
            if r > UPTO: continue
            w = (r - 1) // WIN
            k = p[3]
            if k == 'SPAWN':
                i, tm, tt = int(p[4]), int(p[5]), int(p[6])
                if tt not in UCH: continue
                a = acc['us' if tm == us else 'them']
                a[(w, 'units')] += UCH[tt]; a[(w, 'pUnits')] += UPA[tt]
                a[(w, {4: 'nSol', 5: 'nSpl', 6: 'nMop'}[tt])] += 1
            elif k == 'BUILD':
                i = int(p[4])
                if i not in rteam: continue
                tm = rteam[i]; a = acc['us' if tm == us else 'them']
                l = loc.get(i)
                if l in seenTower[tm]: a[(w, 'rebuild')] += 1000; a[(w, 'nReb')] += 1
                else:
                    a[(w, 'newT')] += 1000; a[(w, 'nNewT')] += 1
                    a[(w, {1: 'nP', 2: 'nM', 3: 'nD'}.get(rtype.get(i), 'nD'))] += 1
                seenTower[tm].add(l)
            elif k == 'UPGRADE':
                if r <= 1: continue
                i = int(p[4])
                if i not in rteam: continue
                a = acc['us' if rteam[i] == us else 'them']
                lv = LV.get(int(p[6]), 2)
                a[(w, 'upg')] += 2500 if lv == 2 else 5000; a[(w, 'nUpg')] += 1
            elif k == 'XFER':
                actor, tgt, amt = int(p[2]), int(p[4]), int(p[5])
                if actor not in rteam: continue
                a = acc['us' if rteam[actor] == us else 'them']
                if amt == 0: a[(w, 'srp')] += 200; a[(w, 'nSrp')] += 1; continue
                if rtype.get(tgt, 0) <= 3:
                    if amt < 0: a[(w, 'pOut')] += -amt
                    else: a[(w, 'pIn')] += amt
print('%s: %d games, mean per game per window (ours | theirs)' % (team, games))
nw = (UPTO + WIN - 1) // WIN
for w in range(nw):
    out = []
    for s in ('us', 'them'):
        a = acc[s]; g = max(games, 1)
        v = {k: a[(w, k)] / g for k in KEYS}
        out.append('chips units %5.0f newT %5.0f reb %5.0f upg %5.0f srp %4.0f | paint units %5.0f out %5.0f in %4.0f | '
                   'S/W/O %4.1f %4.1f %4.1f newT %3.1f (P%3.1f M%3.1f D%3.1f) reb %3.1f upg %3.1f srp %3.1f'
                   % (v['units'], v['newT'], v['rebuild'], v['upg'], v['srp'], v['pUnits'], v['pOut'], v['pIn'], v['nSol'],
                      v['nSpl'], v['nMop'], v['nNewT'], v['nP'], v['nM'], v['nD'], v['nReb'], v['nUpg'], v['nSrp']))
    print('r%4d-%4d  us   %s' % (w * WIN + 1, (w + 1) * WIN, out[0]))
    print('            them %s' % out[1])
