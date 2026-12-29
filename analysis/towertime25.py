"""towertime25.py TEAM BATCH... : round at which each side's 3rd, 4th, 5th, 6th, 8th, 10th, 12th, 15th distinct tower
tile first holds a tower (median over the games that got there; count in brackets), and the types of towers 3-8."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
NS = (3, 4, 5, 6, 8, 10, 12, 15)
team = sys.argv[1]
res = collections.defaultdict(list)
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; typ = {}; seen = set(); order = {'us': [], 'them': []}; kinds = {'us': [], 'them': []}
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2]] = p[1]
            elif p[0] == 'TYPE': typ[p[1]] = (p[2], p[3], p[4], p[5])
            elif p[0] == 'T':
                t = typ.get(p[2])
                if t and t[1] in ('1', '2', '3'):
                    key = (t[0], t[2], t[3])
                    if key not in seen:
                        seen.add(key); side = 'us' if t[0] == names[team] else 'them'
                        order[side].append(int(p[1])); kinds[side].append({'1': 'P', '2': 'M', '3': 'D'}[t[1]])
        for side in ('us', 'them'):
            for n in NS:
                if len(order[side]) >= n: res[(side, n)].append(order[side][n - 1])
            res[(side, 'k')].append(''.join(kinds[side][2:8]) or '-')
for side in ('us', 'them'):
    print('%-4s' % side, '  '.join('%d:%s(%d)' % (n, int(statistics.median(res[(side, n)])) if res[(side, n)] else '-', len(res[(side, n)])) for n in NS))
    print('     towers 3-8:', ' '.join(res[(side, 'k')]))
