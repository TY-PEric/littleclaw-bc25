"""race25.py TEAM BATCH... : the paint race and what feeds it, per game and as medians.
cov r100/r150/r200 = painted share x10 (ours/theirs, from TEAM lines); units = SPAWN events of each side by r100/r200;
twr = tower units created (rebuilds included) / distinct tower tiles; rb = rebuilds in place = units - tiles."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

def one(rp, team):
    names = {}; typ = {}; cov = {}; spawn = collections.Counter(); tiles = collections.defaultdict(set); units = collections.Counter()
    end = None
    for line in open(dump(rp), encoding='utf-8', errors='replace'):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME': names[p[2]] = p[1]
        elif k == 'TYPE':
            typ[p[1]] = p[2]
            if p[3] in ('1', '2', '3'): units[p[2]] += 1; tiles[p[2]].add((p[4], p[5]))
        elif k == 'TEAM':
            r = int(p[1])
            if r in (100, 150, 200, 300): cov[(r, p[2])] = int(p[4])
        elif k == 'E' and len(p) > 3 and p[3] == 'SPAWN':
            r = int(p[1]); t = typ.get(p[2])
            if t is not None:
                if r <= 100: spawn[(100, t)] += 1
                if r <= 200: spawn[(200, t)] += 1
        elif k == 'END': end = p[1:]
    me = names.get(team); them = '2' if me == '1' else '1'
    return dict(win=end is not None and end[0] == me, rounds=int(end[2]) if end else 0,
                cov=[(cov.get((r, me)), cov.get((r, them))) for r in (100, 150, 200, 300)],
                sp=[(spawn[(r, me)], spawn[(r, them)]) for r in (100, 200)],
                twr=(units[me], len(tiles[me]), units[them], len(tiles[them])))

def fmt(a):
    return '-' if a[0] is None else '%d/%d' % (a[0], a[1] if a[1] is not None else -1)

if __name__ == '__main__':
    team = sys.argv[1]; rows = []
    for b in sys.argv[2:]:
        for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
            g = one(rp, team); rows.append(g)
            nm = os.path.basename(rp).replace('.bc25', '').split('-on-')[-1]
            side = 'A' if os.path.basename(rp).startswith(team) else 'B'
            print('%-6s %-16s %s %s r%-4d cov100 %-8s cov150 %-8s cov200 %-8s spawn100 %-6s spawn200 %-7s towers %d/%d rb %d | theirs %d/%d rb %d' % (
                b, nm, side, 'W' if g['win'] else 'L', g['rounds'], fmt(g['cov'][0]), fmt(g['cov'][1]), fmt(g['cov'][2]),
                '%d/%d' % g['sp'][0], '%d/%d' % g['sp'][1], g['twr'][0], g['twr'][1], g['twr'][0] - g['twr'][1], g['twr'][2], g['twr'][3], g['twr'][2] - g['twr'][3]))
    def med(xs): xs = [x for x in xs if x is not None]; return statistics.median(xs) if xs else None
    print('MEDIAN cov100 %s/%s cov200 %s/%s spawn100 %s/%s spawn200 %s/%s rebuilds %s/%s  wins %d/%d' % (
        med([g['cov'][0][0] for g in rows]), med([g['cov'][0][1] for g in rows]), med([g['cov'][2][0] for g in rows]), med([g['cov'][2][1] for g in rows]),
        med([g['sp'][0][0] for g in rows]), med([g['sp'][0][1] for g in rows]), med([g['sp'][1][0] for g in rows]), med([g['sp'][1][1] for g in rows]),
        med([g['twr'][0] - g['twr'][1] for g in rows]), med([g['twr'][2] - g['twr'][3] for g in rows]), sum(g['win'] for g in rows), len(rows)))
