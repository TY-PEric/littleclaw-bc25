"""bcwin25.py TEAM BATCH... : soldier bytecodes by round window: median, share >= 14000 and >= 17000"""
import sys, glob, collections, statistics
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
team = sys.argv[1]
W = [(1, 30), (31, 60), (61, 100), (101, 150), (151, 200), (201, 300)]
acc = collections.defaultdict(list)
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
                if rteam.get(i) != names.get(team) or rtype.get(i) != 4: continue
                r = int(p[1]); bc = int(p[9])
                for a, z in W:
                    if a <= r <= z: acc[(a, z)].append(bc); break
for a, z in W:
    v = acc[(a, z)]
    if not v: continue
    print('r%3d-%3d  turns %6d  median %5d  >=14000 %5.1f%%  >=17000 %4.1f%%' % (a, z, len(v), statistics.median(v),
          100.0 * sum(1 for x in v if x >= 14000) / len(v), 100.0 * sum(1 for x in v if x >= 17000) / len(v)))
