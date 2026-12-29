"""soldierturns25.py TEAM BATCH... : share of TEAM's soldier turns r1-300 by task (from the WHY strings), and the
refill turns split by the reason the refill started with (e.g. 'paint 38' = went at low paint, 'other' = second tower)."""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
for b in sys.argv[2:]:
    c = collections.Counter()
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; typ = {}
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split(None, 4)
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2].strip()] = p[1]
            elif p[0] == 'TYPE':
                q = line.split(); typ[q[1]] = (q[2], q[3])
            elif p[0] == 'E' and len(p) > 4 and p[3] == 'IND':
                if int(p[1]) > 300: continue
                t = typ.get(p[2])
                if not t or t[0] != names[team] or t[1] != '4': continue
                f = p[4].split('|'); task = f[1] if len(f) > 1 else '?'
                c['all'] += 1; c[task] += 1
                if task == 'refill': c['refill:' + (f[3].split()[0] if len(f) > 3 and f[3] else '')] += 1
    print('%-7s soldier turns r1-300 %6d  ' % (b, c['all']) + '  '.join('%s %.1f%%' % (k, 100 * v / c['all']) for k, v in c.most_common(10) if k != 'all'))
