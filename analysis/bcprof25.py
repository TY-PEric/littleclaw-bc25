"""bcprof25.py TEAM BATCH... : soldiers' spawn-turn bytecode checkpoints from the |BC field (medians):
checkpoints are cumulative Clock.getBytecodeNum() values: start, after scan, ..., end"""
import sys, glob, collections, statistics, re
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
team = sys.argv[1]
rows = collections.defaultdict(list); n = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % b)):
        names = {}; rteam = {}; rtype = {}; spawn = {}; seen = set()
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'E' and len(p) > 4 and p[3] == 'SPAWN': spawn[int(p[4])] = int(p[1])
            elif k == 'E' and len(p) > 3 and p[3] == 'IND':
                i = int(p[2]); r = int(p[1])
                if rteam.get(i) != names.get(team) or rtype.get(i) != 4 or i in seen: continue
                seen.add(i)
                m = re.search(r'\|BC ([\d ]+) end (\d+)', line)
                if not m: continue
                v = [int(x) for x in m.group(1).split()] + [int(m.group(2))]
                rows[len(v)].append(v); n += 1
for L, vs in sorted(rows.items()):
    med = [statistics.median(c) for c in zip(*vs)]
    print('checkpoints %d (n %d): %s' % (L, len(vs), '  '.join('%5d' % x for x in med)))
    print('   deltas: %s' % '  '.join('%5d' % (med[i] - (med[i - 1] if i else 0)) for i in range(len(med))))
