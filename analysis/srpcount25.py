import sys, glob, os, collections
sys.path.insert(0, 'tools')
from mech25 import dump
team = sys.argv[1]
for b in sys.argv[2:]:
    tot = collections.Counter(); g = 0
    for rp in sorted(glob.glob('out/%s/*.bc25' % b)):
        names = {}; rteam = {}; rtype = {}; W = 0; srp = []; upg = 0; pt = collections.Counter(); S = {}
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            if p[0] == 'MAP': W = int(p[2])
            elif p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
            elif p[0] == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif p[0] == 'TEAM': S[(int(p[1]), int(p[2]))] = int(p[5])
            elif p[0] == 'T' and p[1] in ('150', '200', '250') and rtype.get(int(p[2])) == 1: pt[(p[1], rteam[int(p[2])])] += 1
            elif p[0] == 'E' and len(p) > 4 and int(p[1]) <= 300:
                if p[3] == 'XFER' and len(p) > 5 and p[5] == '0': srp.append((int(p[1]), int(p[2]), int(p[4])))
                elif p[3] == 'UPGRADE' and int(p[1]) > 1 and rteam.get(int(p[4])) == names.get(team): upg += 1
        if team not in names: continue
        me = names[team]; g += 1
        sr = [(r, c % W, c // W) for r, a, c in srp if rteam.get(a) == me]
        tot['srp'] += len(sr); tot['off'] += sum(1 for r, x, y in sr if (x % 4, y % 4) != (2, 2))
        tot['r101'] += sum(1 for r, x, y in sr if r > 100)
        tot['upg'] += upg
        for R in ('150', '200', '250'): tot['pt' + R] += pt[(R, me)]; tot['S' + R] += S.get((int(R), me), 0)
    print('%-8s %2d games: patterns done by r300 %.1f (after r100 %.1f, off-grid %.1f), active r150/200/250 %.1f/%.1f/%.1f, paint towers r150/200/250 %.1f/%.1f/%.1f, upgrades %.1f' % (
        b, g, tot['srp'] / g, tot['r101'] / g, tot['off'] / g, tot['S150'] / g, tot['S200'] / g, tot['S250'] / g, tot['pt150'] / g, tot['pt200'] / g, tot['pt250'] / g, tot['upg'] / g))
