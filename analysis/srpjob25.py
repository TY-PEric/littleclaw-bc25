#!/usr/bin/env python3
"""srpjob25.py BATCH PKG: soldier turns, bytecode overruns, task shares, and the pattern job's reasons for PKG."""
import glob, sys, re, collections
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
batch, me = sys.argv[1], sys.argv[2]
why = collections.Counter(); bc = collections.Counter(); tasks = collections.Counter(); nT = 0
for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % batch)):
    names, rteam, rtype = {}, {}, {}
    for line in open(dump(rp), errors='replace'):
        p = line.split()
        if not p: continue
        if p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
        elif p[0] == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
        elif p[0] == 'T':
            i = int(p[2])
            if rteam.get(i) == names[me] and rtype.get(i) == 4:
                nT += 1; b = int(p[9])
                bc['>=17000' if b >= 17000 else ('>=14000' if b >= 14000 else 'ok')] += 1
        elif p[0] == 'E' and len(p) > 4 and p[3] == 'IND' and rteam.get(int(p[2])) == names[me] and rtype.get(int(p[2])) == 4:
            f = ' '.join(p[4:]).split('|')
            if len(f) >= 4:
                tasks[f[1]] += 1
                if f[1] == 'srp' or 'srp' in f[3]: why[re.sub(r'[-\d,]+', 'N', f[1] + ': ' + f[3])] += 1
print(batch, me, 'soldier turns', nT, dict(bc))
print('  task share:', ', '.join('%s %.1f%%' % (k, 100.0 * v / max(1, sum(tasks.values()))) for k, v in tasks.most_common(9)))
for k, v in why.most_common(12): print('   %5d  %s' % (v, k))
