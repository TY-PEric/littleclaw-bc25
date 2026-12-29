#!/usr/bin/env python3
"""navrep25.py BATCH... (run from the arena folder): how the movement-test units did on the scenario maps
(tools/scen25.py, bots from tools/mknavt25.py). Per map and batch: units that reached their target, rounds from spawn
to arrival against the shortest 8-way path on the static map (walls and ruins block, units do not), the worst unit,
turns a unit could move but stood still, turns it stood where it stood 2 rounds before (back and forth), and the mean
and top bytecodes of a unit turn while travelling. Units that never arrived count with the map's last round."""
import sys, os, glob, collections
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__))))
from mech25 import dump

DIRS = [(dx, dy) for dx in (-1, 0, 1) for dy in (-1, 0, 1) if dx or dy]


def bfs(rows, s, t):
    H = len(rows); W = len(rows[0])
    if s == t:
        return 0
    seen = {s}; fr = [s]; d = 0
    while fr:
        d += 1; nx = []
        for x, y in fr:
            for dx, dy in DIRS:
                a, b = x + dx, y + dy
                if 0 <= a < W and 0 <= b < H and (a, b) not in seen and rows[b][a] not in '#R':
                    if (a, b) == t:
                        return d
                    seen.add((a, b)); nx.append((a, b))
        fr = nx
    return None


def one(rp):
    rows = {}; first = True; names = {}; rt = {}; pos = collections.defaultdict(dict); mv = {}; bc = {}; why = {}
    last = 0
    for line in open(dump(rp)):
        p = line.split()
        if not p:
            continue
        k = p[0]
        if k == 'ROW' and first:
            rows[int(p[1])] = p[2]
        elif k == 'TEAMNAME':
            names[p[2]] = int(p[1])
        elif k == 'TYPE':
            rt[int(p[1])] = (int(p[2]), int(p[3]))
        elif k == 'T':
            first = False
            r = int(p[1]); u = int(p[2]); last = max(last, r)
            if rt.get(u, (0, 0))[1] >= 4:
                pos[u][r] = (int(p[3]), int(p[4])); mv[(u, r)] = int(p[7]); bc[(u, r)] = int(p[9])
        elif k == 'E' and ' IND ' in line:
            q = line.split(None, 4); f = q[4].strip().split('|')
            if len(f) > 3 and f[1] == 'nav':
                try:
                    why[int(q[2])] = tuple(int(v) for v in f[2].split(','))
                except ValueError:
                    pass
    grid = [rows[y] for y in range(len(rows))]
    out = []
    for u, d in pos.items():
        if u not in why:
            continue
        t = why[u]; rs = sorted(d); r0 = rs[0]; s = d[r0]
        arr = next((r for r in rs if d[r] == t), None)
        sp = bfs(grid, s, t)
        idle = sum(1 for r in rs if r - 1 in d and d[r] == d[r - 1] and mv[(u, r)] < 10 and (arr is None or r < arr))
        back = sum(1 for r in rs if r - 2 in d and r - 1 in d and d[r] == d[r - 2] and d[r] != d[r - 1] and (arr is None or r < arr))
        trav = [bc[(u, r)] for r in rs if arr is None or r < arr]
        out.append(dict(u=u, t=t, s=s, r0=r0, arr=arr, sp=sp, idle=idle, back=back, last=last,
                        bmean=sum(trav) / max(1, len(trav)), bmax=max(trav) if trav else 0))
    return out


def main():
    res = collections.defaultdict(dict)
    for b in sys.argv[1:]:
        for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
            m = os.path.basename(rp).split('-on-')[-1][:-5]
            res[m].setdefault(b, []).extend(one(rp))   # several replays of a map (seed salts) pool
    for m in sorted(res):
        print('== %s' % m)
        for b in sys.argv[1:]:
            us = res[m].get(b)
            if us is None:
                continue
            n = len(us); a = [x for x in us if x['arr'] is not None]
            tr = [(x['arr'] if x['arr'] is not None else x['last']) - x['r0'] for x in us]
            sp = [x['sp'] or 0 for x in us]
            ex = [t - s for t, s in zip(tr, sp)]
            worst = max(range(n), key=lambda i: ex[i]) if n else None
            print('  %-10s arrived %d/%d  rounds %5.1f vs shortest %5.1f  extra mean %5.1f max %4d  idle %5.1f  back&forth %5.1f  bytecodes %5.0f max %5d'
                  % (b, len(a), n, sum(tr) / max(1, n), sum(sp) / max(1, n), sum(ex) / max(1, n), max(ex) if ex else 0,
                     sum(x['idle'] for x in us) / max(1, n), sum(x['back'] for x in us) / max(1, n),
                     sum(x['bmean'] for x in us) / max(1, n), max(x['bmax'] for x in us) if us else 0))
    print('== all maps (and without nv_maze, which swings on small changes)')
    for b in sys.argv[1:]:
        for skip in ((), ('nv_maze',)):
            us = [x for m in sorted(res) if m not in skip for x in res[m].get(b, [])]
            n = len(us)
            if not n:
                continue
            ex = [((x['arr'] if x['arr'] is not None else x['last']) - x['r0']) - (x['sp'] or 0) for x in us]
            print('  %-10s %-8s arrived %3d/%3d  extra mean %6.1f  idle %5.1f  back&forth %5.1f'
                  % (b, 'no maze' if skip else 'all', sum(1 for x in us if x['arr'] is not None), n, sum(ex) / n,
                     sum(x['idle'] for x in us) / n, sum(x['back'] for x in us) / n))


if __name__ == '__main__':
    main()
