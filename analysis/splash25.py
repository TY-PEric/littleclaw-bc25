"""splash25.py TEAM BATCH... : our splashers per window: splasher turns, splashes, splashes per 100 turns,
and the share of splasher turns with >=50 paint and action ready (could splash) - approximated by paint >= 50"""
import sys, glob, collections
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
team = sys.argv[1]
W = [(1, 100), (101, 200), (201, 300), (301, 500)]
turns = collections.Counter(); spl = collections.Counter(); rich = collections.Counter()
for b in sys.argv[2:]:
    for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % b)):
        names = {}; rteam = {}; rtype = {}
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                i = int(p[2])
                if rteam.get(i) != names.get(team) or rtype.get(i) != 5: continue
                r = int(p[1])
                for a, z in W:
                    if a <= r <= z: turns[(a, z)] += 1; rich[(a, z)] += int(p[6]) >= 50; break
            elif k == 'E' and len(p) > 3 and p[3] == 'SPLASH':
                i = int(p[2])
                if rteam.get(i) != names.get(team): continue
                r = int(p[1])
                for a, z in W:
                    if a <= r <= z: spl[(a, z)] += 1; break
for a, z in W:
    t = turns[(a, z)]
    if t: print('r%3d-%3d splasher turns %6d  with >=50 paint %5.1f%%  splashes %5d  per 100 turns %5.1f' % (a, z, t, 100.0 * rich[(a, z)] / t, spl[(a, z)], 100.0 * spl[(a, z)] / t))
