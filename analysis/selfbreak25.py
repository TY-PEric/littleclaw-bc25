"""who breaks our own new resource patterns within 50 rounds, and the tile's mark at that moment.
usage: selfbreak.py TEAM BATCH..."""
import sys, glob, collections
sys.path.insert(0, 'tools')
from mech25 import dump
RP = 28873275
def col(dx, dy): return (RP >> ((dx + 2) * 5 + (dy + 2))) & 1
team = sys.argv[1]
acc = collections.Counter(); ex = []
nbr = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob('out/%s/*.bc25' % b)):
        names = {}; rteam = {}; rtype = {}; W = 0; done = []; paints = collections.defaultdict(list); why = {}; mp = None
        mark = {}
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            if p[0] == 'MAP': W = int(p[2]); mp = p[1]
            elif p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
            elif p[0] == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif p[0] == 'E' and len(p) > 4:
                r = int(p[1]); a = int(p[2]); k = p[3]
                if k == 'XFER' and len(p) > 5 and p[5] == '0': done.append((r, a, int(p[4])))
                elif k == 'PAINT' and len(p) > 6:
                    xy = (int(p[4]), int(p[5]))
                    paints[xy].append((r, a, 1 if p[6] in ('1', 'true', 'True') else 0, mark.get((xy, rteam.get(a)))))
                elif k == 'UNPAINT': paints[(int(p[4]), int(p[5]))].append((r, a, None, None))
                elif k == 'MARK' and len(p) > 6:
                    xy = (int(p[4]), int(p[5]))
                    mark[(xy, rteam.get(a))] = (1 if p[6] in ('1', 'true', 'True') else 0, a, r, None)
                elif k == 'UNMARK':
                    xy = (int(p[4]), int(p[5])); mark.pop((xy, rteam.get(a)), None)
                elif k == 'IND': why[(r, a)] = line.split(None, 4)[4].strip().split('|')
        me = names[team]
        for r0, a, c in done:
            if rteam.get(a) != me or r0 > 250: continue
            cx, cy = c % W, c // W
            off = (cx % 4, cy % 4) != (2, 2)
            brk = None
            for dx in range(-2, 3):
                for dy in range(-2, 3):
                    want = col(dx, dy)
                    for ev in paints.get((cx + dx, cy + dy), []):
                        r, actor, s, mk = ev
                        if r <= r0: continue
                        if not (s is not None and rteam.get(actor) == me and s == want):
                            if brk is None or r < brk[0]: brk = (r, actor, cx + dx, cy + dy, s, mk, want)
                            break
            if brk and brk[0] - r0 < 50 and rteam.get(brk[1]) == me:
                nbr += 1
                r, actor, x, y, s, mk, want = brk
                w = why.get((r, actor), ['?', '?', '?', '?'])
                mw = why.get((mk[2], mk[1]), ['?', '?', '?']) if mk else None
                if mk is None: mclass = 'no mark'
                elif mk[0] == s: mclass = 'to mark by ' + mw[1] + (' old' if mk[2] < r0 else ' new')
                else: mclass = 'against mark'
                tgt = ''
                if mk is not None:
                    tgt = 'marked r%d by %s' % (mk[2], '|'.join(mw[1:4]))
                    try:
                        tx, ty = map(int, mw[2].split(','))
                        tgt += ' target off (%d,%d)' % (tx - cx, ty - cy)
                    except Exception: pass
                key = ('off' if off else 'grid', {4: 'S', 5: 'SPL', 6: 'MOP'}.get(rtype.get(actor), 'T'), w[1] if len(w) > 1 else '?', mclass)
                acc[key] += 1
                ex.append((mp, r0, cx, cy, r, key, '|'.join(w[1:4]), tgt))
print('self-broken within 50:', nbr)
for k, v in acc.most_common(): print(v, k)
for e in ex[:40]: print(e)
