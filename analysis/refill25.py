"""refill25.py TEAM BATCH... : where TEAM's soldiers spend their refill turns (r1-300): walking (more than 2 steps
from the target tower), next to it, and how much paint they hold; plus the paint they leave with.
Uses T lines (round id x y hp paint) and the WHY strings (role|task|x,y|reason)."""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
for b in sys.argv[2:]:
    c = collections.Counter(); hold = collections.Counter()
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; typ = {}; pos = {}; tw = {}
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split(None, 4)
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2].strip()] = p[1]
            elif k == 'TYPE':
                q = line.split(); typ[q[1]] = (q[2], q[3])
            elif k == 'T':
                q = line.split()
                if int(q[1]) > 300: break
                pos[q[2]] = (int(q[1]), int(q[3]), int(q[4]), int(q[6]) if len(q) > 6 else -1)
            elif k == 'E' and len(p) > 4 and p[3] == 'IND':
                r = int(p[1])
                if r > 300: break
                t = typ.get(p[2])
                if not t or t[0] != names[team] or t[1] != '4': continue
                f = p[4].split('|')
                if len(f) < 3: continue
                c['soldier turns'] += 1
                if f[1] != 'refill': continue
                c['refill'] += 1
                ps = pos.get(p[2])
                try: tx, ty = map(int, f[2].split(','))
                except ValueError: continue
                if not ps: continue
                d = max(abs(ps[1] - tx), abs(ps[2] - ty))
                c['walking' if d > 1 else 'next to tower'] += 1
                if d <= 1: hold[min(ps[3] // 25 * 25, 200)] += 1
    n = c['soldier turns']
    print('%-7s soldier turns %d: refill %.1f%% = walking %.1f%% + next to the tower %.1f%%' % (b, n, 100 * c['refill'] / n, 100 * c['walking'] / n, 100 * c['next to tower'] / n))
    tot = sum(hold.values())
    print('        paint held while next to the tower:', '  '.join('%d-%d %.0f%%' % (k, k + 24, 100 * v / tot) for k, v in sorted(hold.items())))
