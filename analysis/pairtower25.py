"""pairtower25.py TEAM_A:BATCH_A TEAM_B:BATCH_B [N...] : per map, round of our Nth tower in A and B (paired), and how
many maps B is later / earlier / same, plus the median paired difference."""
import sys, glob, os, collections, statistics, re
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
def towers(team, batch):
    out = {}
    for rp in sorted(glob.glob(os.path.join('/home/user/bc25/arena/out', batch, '*.bc25'))):
        m = re.search(r'-on-(.+)\.bc25$', os.path.basename(rp)); mp = m.group(1)
        names = {}; typ = {}; seen = set(); order = []
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2]] = p[1]
            elif p[0] == 'TYPE': typ[p[1]] = (p[2], p[3], p[4], p[5])
            elif p[0] == 'T':
                t = typ.get(p[2])
                if t and t[1] in ('1', '2', '3') and t[0] == names.get(team):
                    key = (t[2], t[3])
                    if key not in seen: seen.add(key); order.append(int(p[1]))
        out[mp] = order
    return out
a, b = sys.argv[1].split(':'), sys.argv[2].split(':')
NS = [int(x) for x in sys.argv[3:]] or [4, 5, 6, 7, 8]
A, B = towers(*a), towers(*b)
for n in NS:
    diffs = []; later = earlier = same = 0; onlyA = onlyB = 0
    for mp in sorted(set(A) & set(B)):
        ra = A[mp][n - 1] if len(A[mp]) >= n else None
        rb = B[mp][n - 1] if len(B[mp]) >= n else None
        if ra is None and rb is None: continue
        if ra is None: onlyB += 1; continue
        if rb is None: onlyA += 1; continue
        d = rb - ra; diffs.append(d)
        if d > 2: later += 1
        elif d < -2: earlier += 1
        else: same += 1
    print('tower %d: maps %d  B later %d  earlier %d  same(+-2) %d  | only A got it %d, only B %d | median diff %+.0f  mean %+.1f'
          % (n, len(diffs), later, earlier, same, onlyA, onlyB, statistics.median(diffs) if diffs else 0, statistics.mean(diffs) if diffs else 0))
