"""(BC25 rehearsal, economy block 4) for each new tower of TEAM (not a rebuild on a ruin we held before), what stood at its build: towers standing (all),
paint / money / defense standing, and the type built. usage: ttwhy25.py TEAM BATCH"""
import sys, glob, collections
team, batch = sys.argv[1], sys.argv[2]
TN = {1: 'P', 2: 'M', 3: 'D'}
tab = collections.Counter()
for rp in sorted(glob.glob('out/%s/*.bc25.dump' % batch)):
    rteam = {}; rtype = {}; loc = {}; us = None
    standing = {}     # id -> type letter
    held = set()      # ruin locations we held before
    for line in open(rp):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME':
            if p[2] == team: us = int(p[1])
        elif k == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3]); loc[i] = (int(p[4]), int(p[5]))
            if rteam[i] == us and rtype[i] in TN and i not in standing and len(standing) < 2 and int(p[1]) < 10:
                pass
        elif k == 'T':
            r = int(p[1])
            if r > 300: break
            i = int(p[2])
            if r == 1 and rteam.get(i) == us and rtype.get(i) in TN and i not in standing:
                standing[i] = TN[rtype[i]]; held.add(loc[i])
        elif k == 'E':
            r = int(p[1]); ev = p[3]
            if r > 300: break
            if ev == 'BUILD':
                t = int(p[4])
                if rteam.get(t) != us or rtype.get(t) not in TN: continue
                ty = TN[rtype[t]]
                if loc[t] not in held:
                    c = collections.Counter(standing.values())
                    key = (len(standing), c['P'], c['M'], c['D'])
                    tab[(key, ty)] += 1
                held.add(loc[t]); standing[t] = ty
            elif ev == 'DIE':
                standing.pop(int(p[4]), None)
rows = collections.defaultdict(collections.Counter)
for (key, ty), n in tab.items(): rows[key][ty] += n
print('%s %s: new towers by what stood at the build (all P M D) -> built P/M/D' % (team, batch))
for key in sorted(rows):
    if key[0] < 4: continue
    c = rows[key]
    print(' stood %2d (P%d M%d D%d)  built P %2d  M %2d  D %2d' % (key + (c['P'], c['M'], c['D'])))
