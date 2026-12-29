#!/usr/bin/env python3
"""Mechanism table for Battlecode 2025: one row per game for one team, from the replays of a batch.

usage (from the arena folder):
  python3 tools/mech25.py BATCH TEAM            table for TEAM in out/BATCH (dumps are cached as .dump next to each replay)
  python3 tools/mech25.py BATCH TEAM --why      also count WHY task|reason pairs over all games (numbers blanked)

Columns (definitions are the ones the numbers mean; checked by hand on one game, see bots/lc25/量数说明.md):
  res      W/L and how it ended: P = painted 70%, K = all units destroyed, T = tiebreak at round 2000, R = resigned
  rnd      last round
  cov      our coverage in percent at rounds 100, 200, 300 and at the end ('-' = game over); them = their end coverage
  tw       our towers alive at rounds 100 and 200, and the most we had at once
  srp      our active resource patterns at the end (TEAM line)
  built    soldiers/splashers/moppers we spawned
  died     our units that died (DIE events)
  p0%      share of our unit-turns that ended with 0 paint (they lose HP)
  idle     our units that stood on the same tile 30+ rounds in a row (count of episodes)
  ref%     share of our unit-turns whose WHY task was refill
  ex       our units that reported an exception in their WHY string
  over     our unit-turns at or above the bytecode limit (17500 robots, 20000 towers)
"""
import os, sys, glob, subprocess, re, collections

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ENGINE = os.path.join(HERE, 'engine', 'battlecode25-java-3.1.0.jar')
TOOLS = os.path.join(HERE, 'tools')


def dump(replay):
    d = replay + '.dump'
    if not os.path.exists(d) or os.path.getmtime(d) < os.path.getmtime(replay):
        with open(d, 'w') as f:
            subprocess.run(['java', '-cp', TOOLS + os.pathsep + ENGINE, 'ReplayDump25', replay], stdout=f, stderr=subprocess.DEVNULL)
    return d


def analyse(path, team_name, why=None):
    names, rtype, rteam = {}, {}, {}
    first, last, pos, still, idle = {}, {}, {}, {}, 0
    cov, chips, srp = {}, {}, {}
    died = 0
    turns = p0 = ref = over = 0
    ex_units = set()
    end = None
    built = collections.Counter()
    for line in open(path):
        p = line.split()
        if not p:
            continue
        k = p[0]
        if k == 'TEAMNAME':
            names[int(p[1])] = p[2]
        elif k == 'TYPE':
            rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
        elif k == 'T':
            r, i = int(p[1]), int(p[2])
            if i not in first:
                first[i] = r
            last[i] = r
            if rteam.get(i) != us:
                continue
            ty = rtype.get(i, 0)
            b = int(p[9])
            if ty >= 4:
                turns += 1
                if int(p[6]) == 0:
                    p0 += 1
                if b >= 17500:
                    over += 1
                xy = (p[3], p[4])
                if pos.get(i) == xy:
                    still[i] = still.get(i, 0) + 1
                    if still[i] == 30:
                        idle += 1
                else:
                    pos[i] = xy; still[i] = 0
            elif b >= 20000:
                over += 1
        elif k == 'E':
            r, i, kind = int(p[1]), int(p[2]), p[3]
            if kind == 'DIE':
                v = int(p[4])
                if rteam.get(v) == us and rtype.get(v, 0) >= 4:
                    died += 1
                last[v] = min(last.get(v, r), r)
            elif kind == 'SPAWN':
                if int(p[5]) == us and int(p[6]) >= 4 and r > 0:
                    built[int(p[6])] += 1
            elif kind == 'IND' and rteam.get(i) == us:
                s = line.split(' IND ', 1)[1].rstrip('\n')
                f = s.split('|')
                if rtype.get(i, 0) >= 4 and len(f) > 1 and f[1] == 'refill':
                    ref += 1
                if '|EX' in s:
                    ex_units.add(i)
                if why is not None and len(f) >= 4:
                    why[re.sub(r'\d+', 'N', f[0] + '|' + f[1] + '|' + f[3])] += 1
        elif k == 'TEAM':
            r, t = int(p[1]), int(p[2])
            if t == us:
                cov[r] = int(p[4]) / 10.0; chips[r] = int(p[3]); srp[r] = int(p[5])
            else:
                cov[('them', r)] = int(p[4]) / 10.0
        elif k == 'END':
            end = (int(p[1]), int(p[2]), int(p[3]))
        if k == 'TEAMNAME' and len(names) == 2:
            us = [t for t, n in names.items() if n == team_name]
            us = us[0] if us else 1
    if end is None:
        return None
    winner, wtype, rounds = end
    # towers alive over time
    towers = [i for i in rtype if rteam.get(i) == us and rtype[i] <= 3]

    def alive_at(r):
        return sum(1 for i in towers if first.get(i, 99999) <= r and last.get(i, -1) >= r)
    tmax = max((alive_at(r) for r in range(1, rounds + 1, 10)), default=0)
    res = ('W' if winner == us else 'L') + {0: 'R', 1: 'P', 2: 'K'}.get(wtype, 'T')

    def c(r):
        return '%4.1f' % cov[r] if r in cov else '   -'
    them = cov.get(('them', rounds), 0.0)
    return dict(res=res, rnd=rounds, cov='%s %s %s %4.1f' % (c(100), c(200), c(300), cov.get(rounds, 0.0)), them='%4.1f' % them,
                tw='%2s %2s %2d' % (alive_at(100) if rounds >= 100 else '-', alive_at(200) if rounds >= 200 else '-', tmax), srp=srp.get(rounds, 0),
                built='%d/%d/%d' % (built[4], built[5], built[6]), died=died,
                p0='%4.1f' % (100.0 * p0 / max(1, turns)), idle=idle, ref='%4.1f' % (100.0 * ref / max(1, turns)),
                ex=len(ex_units), over=over, win=winner == us)


def main():
    if len(sys.argv) < 3:
        print(__doc__); return
    batch, team = sys.argv[1], sys.argv[2]
    why = collections.Counter() if '--why' in sys.argv else None
    rows = []
    for rp in sorted(glob.glob(os.path.join(HERE, 'out', batch, '*.bc25'))):
        a = analyse(dump(rp), team, why)
        if a is None:
            continue
        name = os.path.basename(rp)[:-5]
        m = re.match(r'(.+)-vs-(.+)-on-(.+)', name)
        side = 'A' if m and m.group(1) == team else 'B'
        opp = m.group(2) if side == 'A' else m.group(1)
        rows.append((m.group(3) if m else name, side, opp, a))
    print('%-16s %s %-14s %-3s %4s  %-19s %4s  %-8s %3s %-8s %4s %4s %4s %4s %2s %4s' % (
        'map', 's', 'opponent', 'res', 'rnd', 'cov 100/200/300/end', 'them', 'tw 1/2/max', 'srp', 'built', 'died', 'p0%', 'idle', 'ref%', 'ex', 'over'))
    for m, side, opp, a in rows:
        print('%-16s %s %-14s %-3s %4d  %-19s %4s  %-10s %3d %-8s %4d %4s %4d %4s %2d %4d' % (
            m[:16], side, opp[:14], a['res'], a['rnd'], a['cov'], a['them'], a['tw'], a['srp'], a['built'], a['died'], a['p0'],
            a['idle'], a['ref'], a['ex'], a['over']))
    n = len(rows)
    if n:
        w = sum(1 for r in rows if r[3]['win'])
        print('games %d, wins %d, exceptions in %d games, bytecode overruns %d unit-turns' % (
            n, w, sum(1 for r in rows if r[3]['ex']), sum(r[3]['over'] for r in rows)))
    if why is not None:
        print('--- WHY task|reason over all games')
        for k, v in why.most_common(40):
            print('%7d %s' % (v, k))


if __name__ == '__main__':
    main()
