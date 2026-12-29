"""(BC25 rehearsal, economy block 4) our towers by type: damage taken, kills, deaths, life (to r300), and distance to the nearest enemy tower at build.
usage: towerlife25.py TEAM BATCH [UPTO]"""
import sys, glob, collections
sys.path.insert(0, 'tools')
team, batch = sys.argv[1], sys.argv[2]
upto = int(sys.argv[3]) if len(sys.argv) > 3 else 300
TN = {1: 'P', 2: 'M', 3: 'D'}
agg = collections.defaultdict(lambda: collections.Counter())
dmgs = collections.defaultdict(list)
ng = 0
for rp in sorted(glob.glob('out/%s/*.bc25.dump' % batch)):
    names = {}; rteam = {}; rtype = {}; loc = {}; born = {}
    us = None; ng += 1
    dmg = collections.Counter(); kills = collections.Counter(); died = {}
    for line in open(rp):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME':
            names[int(p[1])] = p[2]
            if p[2] == team: us = int(p[1])
        elif k == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3]); loc[i] = (int(p[4]), int(p[5]))
        elif k == 'T':
            r, i = int(p[1]), int(p[2])
            if r > upto: break
            if i not in born: born[i] = r
        elif k == 'E':
            r = int(p[1])
            if r > upto: break
            a, ev, t = int(p[2]), p[3], int(p[4]) if len(p) > 4 and p[4].lstrip('-').isdigit() else None
            if ev == 'DMG' and t is not None: dmg[t] += int(p[5])
            elif ev == 'DIE' and t is not None:
                died[t] = r
                if a != t: kills[a] += 1
    for i, ty in rtype.items():
        if rteam.get(i) != us or ty not in TN or born.get(i, 0) <= 1: continue
        life = died.get(i, upto) - born[i]
        c = agg[TN[ty]]
        c['n'] += 1; c['dmg'] += dmg[i]; c['kills'] += kills[i]; c['life'] += life
        if i in died and died[i] != None: c['died'] += 1
        dmgs[TN[ty]].append(dmg[i])
print('%s %s: %d games, towers built r2-%d' % (team, batch, ng, upto))
for ty in 'PMD':
    c = agg[ty]
    if not c['n']: continue
    d = sorted(dmgs[ty]); n = c['n']
    over = sum(1 for x in d if x >= 1000)
    print(' %s n %3d (%.2f/game) died %3d  dmg mean %5.0f median %5.0f  >=1000 %3d  kills %.2f/tower  life %.0f' % (
        ty, n, n / ng, c['died'], c['dmg'] / n, d[n // 2], over, c['kills'] / n, c['life'] / n))
