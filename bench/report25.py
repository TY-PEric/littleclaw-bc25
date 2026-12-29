#!/usr/bin/env python3
"""One command for a whole batch: build, play, dump, compare with the previous version, look for trouble, write one page.
No model needed; the page is meant to be the only thing anyone has to read afterwards.

usage (from the arena folder):
  python3 report25.py NEW OPPONENT BATCH SET [--base OLDPKG:OLDBATCH] [-j N] [--no-play]
    NEW, OPPONENT   packages in src/ (built first)
    BATCH, SET      as in "arena.py batch"; a batch whose results.txt is finished is not played again
    --base          an earlier batch of another version against the same opponent; only games in both are compared
    --no-play       use the replays already in out/BATCH, build and play nothing
Writes out/BATCH/report.md and prints the same text. Exit code 1 if a game has no winner, a replay is missing or a unit
reported an exception.

The numbers come from tools/mech25.py (same definitions). Means are over the games that reached that round.
"""
import argparse, concurrent.futures, contextlib, io, os, statistics, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.join(HERE, 'tools')]
import arena, mech25


def finished(batch):
    p = os.path.join(HERE, 'out', batch, 'results.txt')
    return os.path.exists(p) and open(p, encoding='utf-8').read().rstrip().endswith('done')


def one(job):
    """(key, row of NEW, row of the opponent) for one game, or (key, None, None) without a usable replay"""
    key, path, us, them = job
    try:
        d = mech25.dump(path)
        return key, mech25.analyse(d, us), mech25.analyse(d, them)
    except (OSError, ValueError, KeyError, IndexError):
        return key, None, None


def games(batch, us, jobs):
    """{(map, side): (result line fields, our row, their row)}"""
    lines = [l.split() for l in open(os.path.join(HERE, 'out', batch, 'results.txt'), encoding='utf-8')]
    lines = [p for p in lines if len(p) >= 5]
    todo, res = [], {}
    for p in lines:
        if us not in p[:2]:
            sys.exit('%s did not play in out/%s (line: %s)' % (us, batch, ' '.join(p)))
        side = 'A' if p[0] == us else 'B'
        res[(p[2], side)] = p
        todo.append(((p[2], side), os.path.join(HERE, 'out', batch, '%s-vs-%s-on-%s.bc25' % tuple(p[:3])), us, p[1] if side == 'A' else p[0]))
    with concurrent.futures.ProcessPoolExecutor(jobs) as ex:
        return {k: (res[k], a, b) for k, a, b in ex.map(one, todo)}


def num(row, col):
    if row is None:
        return None
    if col.startswith('cov'):
        s = row['cov'].split()[int(col[3]) - 1]
    elif col.startswith('tw'):
        s = row['tw'].split()[int(col[2]) - 1]
    elif col in ('sol', 'spl', 'mop'):
        s = row['built'].split('/')[('sol', 'spl', 'mop').index(col)]
    else:
        s = row[col]
    return None if s == '-' else float(s)


COLS = [('cov1', 'cover % r100'), ('cov2', 'cover % r200'), ('cov3', 'cover % r300'), ('tw1', 'towers r100'), ('tw2', 'towers r200'),
        ('sol', 'soldiers built'), ('spl', 'splashers built'), ('mop', 'moppers built'), ('died', 'units died'),
        ('p0', '% unit-turns at 0 paint'), ('ref', '% unit-turns refilling'), ('idle', 'stood still 30+ rounds'), ('over', 'bytecode overruns')]


def mean(rows, col):
    v = [x for x in (num(r, col) for r in rows) if x is not None]
    return statistics.mean(v) if v else None


def fmt(x, sign=False):
    return '-' if x is None else ('%+.1f' if sign else '%.1f') % x


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('new'); ap.add_argument('opponent'); ap.add_argument('batch'); ap.add_argument('set')
    ap.add_argument('--base', default=''); ap.add_argument('-j', type=int, default=0); ap.add_argument('--no-play', action='store_true')
    a = ap.parse_args()
    jobs = a.j or arena.default_jobs()
    if not a.no_play and not finished(a.batch):
        log = io.StringIO()
        with contextlib.redirect_stdout(log):
            arena.build([a.new, a.opponent])
            arena.batch(a.new, a.opponent, a.batch, a.set, jobs)
        with open(os.path.join(HERE, 'out', a.batch, 'play.log'), 'w', encoding='utf-8') as f:
            f.write(log.getvalue())
    if not finished(a.batch):
        sys.exit('out/%s is not finished' % a.batch)
    G = games(a.batch, a.new, jobs)
    old_pkg, _, old_batch = a.base.partition(':')
    B = games(old_batch, old_pkg, jobs) if old_batch else {}
    mt = arena.map_tags()
    won = lambda g, k: g[0][3] == k[1]
    size = lambda k: arena.tag_of(k[0], mt)[:1]
    out = ['# %s vs %s, batch %s, set %s' % (a.new, a.opponent, a.batch, a.set), '']
    w = sum(won(g, k) for k, g in G.items())
    out.append('**%d/%d won**  ' % (w, len(G)) + '  '.join('%s %d/%d' % (t, sum(won(g, k) for k, g in G.items() if size(k) == t), n)
               for t in 'SML' for n in [sum(size(k) == t for k in G)] if n))

    if B:
        log = io.StringIO()
        with contextlib.redirect_stdout(log):
            arena.compare(a.batch, a.new, old_batch, old_pkg)
        out += ['', '## Against %s (%s)' % (old_pkg, old_batch), '```', log.getvalue().rstrip(), '```']

    both = [k for k in G if k in B] if B else list(G)
    mine, theirs, base = [G[k][1] for k in both], [G[k][2] for k in both], [B[k][1] for k in both] if B else []
    out += ['', '## Means per game (%d games%s)' % (len(both), ' in both batches' if B else ''),
            '| | %s | %s%s |' % (a.new, a.opponent, ' | %s | change | games up/down' % old_pkg if B else ''),
            '|---|---|---%s|' % ('|---|---|---' if B else '')]
    for c, label in COLS:
        m = mean(mine, c)
        row = '| %s | %s | %s |' % (label, fmt(m), '-' if c == 'ref' else fmt(mean(theirs, c)))  # refill is read from our own WHY strings
        if B:
            pairs = [(x, y) for x, y in ((num(p, c), num(q, c)) for p, q in zip(mine, base)) if x is not None and y is not None]
            # the change is over games where both versions reached that round, so a game that ended early cannot fake one
            d = statistics.mean(x - y for x, y in pairs) if pairs else None
            row += ' %s | %s | %d/%d |' % (fmt(mean(base, c)), fmt(d, True), sum(x > y for x, y in pairs), sum(x < y for x, y in pairs))
        out.append(row)

    bad = ['%s:%s has no winner' % k for k, g in sorted(G.items()) if g[0][3] == '?']
    bad += ['%s:%s has no readable replay' % k for k, g in sorted(G.items()) if g[1] is None]
    bad += ['%s:%s exceptions in %d units' % (k + (g[1]['ex'],)) for k, g in sorted(G.items()) if g[1] and g[1]['ex']]
    warn = []
    top = sorted(((g[1]['over'], k) for k, g in G.items() if g[1]), reverse=True)[:3]
    if top and top[0][0]:
        warn.append('most overruns: ' + ', '.join('%s:%s %d' % (k + (n,)) for n, k in top if n))
    if B:
        for k in both:
            n, o = G[k][1], B[k][1]
            if n and o and n['over'] >= 100 and n['over'] > 3 * max(o['over'], 1):
                warn.append('%s:%s overruns %d, was %d' % (k + (n['over'], o['over'])))
    fast = sorted((int(g[0][4]), k) for k, g in G.items() if not won(g, k) and g[0][4].isdigit())[:3]
    if fast:
        warn.append('fastest losses: ' + ', '.join('%s:%s r%d' % (k + (r,)) for r, k in fast))
    out += ['', '## Trouble'] + ['- **%s**' % s for s in bad] + (['- no exceptions, no missing games'] if not bad else []) + ['- ' + s for s in warn]
    text = '\n'.join(out) + '\n'
    with open(os.path.join(HERE, 'out', a.batch, 'report.md'), 'w', encoding='utf-8') as f:
        f.write(text)
    print(text)
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main())
