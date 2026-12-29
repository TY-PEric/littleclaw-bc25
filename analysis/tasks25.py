# tasks25.py TEAM R0 R1 BATCH... TYPE (run from the arena folder): TEAM units of TYPE (4 soldier, 5 splasher, 6 mopper), WHY task|reason (numbers blanked) between rounds R0 and R1, share of turns
import sys, glob, os, collections, re
sys.path.insert(0, 'tools')
from mech25 import dump
team, r0, r1 = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
c = collections.Counter(); n = 0
for b in sys.argv[4:-1]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; tteam = {}; ttype = {}
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            if line.startswith('TEAMNAME'): p = line.split(); names[p[2]] = p[1]; continue
            if line.startswith('TYPE'): p = line.split(); tteam[p[1]] = p[2]; ttype[p[1]] = p[3]; continue
            if not line.startswith('E ') or ' IND ' not in line: continue
            p = line.split(maxsplit=4)
            r = int(p[1])
            if r < r0 or r > r1 or tteam.get(p[2]) != names[team] or ttype.get(p[2]) != sys.argv[-1]: continue
            f = p[4].strip().split('|')
            if len(f) < 4: continue
            why = re.sub(r'-?\d+', '#', f[3])[:40]
            c[(f[1], why)] += 1; n += 1
print('turns', n)
for (t, w), k in c.most_common(18): print('  %5.1f%%  %-8s %s' % (100 * k / n, t, w))
