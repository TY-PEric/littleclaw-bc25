"""bcfirst25.py TEAM BATCH... : soldier bytecodes on the 1st, 2nd-5th and later turns of each soldier (rounds 1-60)"""
import sys, glob, collections, statistics
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
team = sys.argv[1]
acc = collections.defaultdict(list)
for b in sys.argv[2:]:
    for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % b)):
        names = {}; rteam = {}; rtype = {}; nturn = collections.Counter()
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                i = int(p[2]); r = int(p[1])
                if rteam.get(i) != names.get(team) or rtype.get(i) != 4: continue
                nturn[i] += 1
                if r > 60: continue
                n = nturn[i]
                acc['1st' if n == 1 else ('2-5' if n <= 5 else '6+')].append(int(p[9]))
for key in ('1st', '2-5', '6+'):
    v = acc[key]
    print('%-4s turns %5d  median %5d  p90 %5d  >=17000 %5.1f%%' % (key, len(v), statistics.median(v), sorted(v)[int(len(v) * 0.9)],
          100.0 * sum(1 for x in v if x >= 17000) / len(v)))
