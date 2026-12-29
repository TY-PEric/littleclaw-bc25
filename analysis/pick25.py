"""pick25.py PKG:BATCH,BATCH,... ... : side-by-side medians for candidate versions on the same games:
painted share x10 at r150/r200 (ours), units spawned by r200 (ours), wins, per batch and summed."""
import sys, os, glob, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import race25
def med(xs):
    xs = [x for x in xs if x is not None]
    return statistics.median(xs) if xs else float('nan')
for arg in sys.argv[1:]:
    pkg, bs = arg.split(':')
    cells = []; tw = tg = 0
    for b in bs.split(','):
        rows = [race25.one(rp, pkg) for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25')))]
        w = sum(r['win'] for r in rows); tw += w; tg += len(rows)
        cells.append('%s: cov150 %5.1f cov200 %5.1f units200 %4.1f wins %2d/%-2d' % (
            b, med([r['cov'][1][0] for r in rows]) / 10, med([r['cov'][2][0] for r in rows]) / 10,
            med([r['sp'][1][0] for r in rows]), w, len(rows)))
    print('%-6s %s | total wins %d/%d' % (pkg, ' | '.join(cells), tw, tg))
