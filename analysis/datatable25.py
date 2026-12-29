#!/usr/bin/env python3
"""Data table for one Battlecode 2025 replay: one row every N rounds for both teams.

usage (from the arena folder):
  python3 tools/datatable25.py REPLAY.bc25 [N=20] > table.md

Columns per team: coverage % (TEAM line), towers alive, soldiers / splashers / moppers alive, chips, active
resource patterns. Towers and units alive = first T line seen <= round <= last T line or death.
"""
import os, sys, subprocess, collections

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(HERE, 'tools'))
from mech25 import dump  # noqa: E402


def main():
    if len(sys.argv) < 2:
        print(__doc__); return
    rp = sys.argv[1]
    step = int(sys.argv[2]) if len(sys.argv) > 2 else 20
    names, rtype, rteam, first, last = {}, {}, {}, {}, {}
    team = collections.defaultdict(dict)
    events, pos = [], {}
    end = None
    mapline = ''
    for line in open(dump(rp)):
        p = line.split()
        if not p:
            continue
        k = p[0]
        if k == 'TEAMNAME':
            names[int(p[1])] = p[2]
        elif k == 'MAP':
            mapline = ' '.join(p[1:])
        elif k == 'TYPE':
            rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            if len(p) >= 6:
                pos[int(p[1])] = (int(p[4]), int(p[5]))
        elif k == 'T':
            r, i = int(p[1]), int(p[2])
            first.setdefault(i, r)
            last[i] = r
        elif k == 'E' and p[3] == 'DIE':
            v = int(p[4]); last[v] = min(last.get(v, int(p[1])), int(p[1]))
        elif k == 'TEAM':
            team[int(p[2])][int(p[1])] = (int(p[4]) / 10.0, int(p[3]), int(p[5]))
        elif k == 'END':
            end = (int(p[1]), int(p[2]), int(p[3]))
        elif k == 'E' and p[3] == 'BUILD':
            events.append((int(p[1]), 'build', int(p[4])))

    if end is None:
        print('no END line'); return
    rounds = end[2]

    def alive(t, r, kinds):
        return sum(1 for i in rtype if rteam[i] == t and rtype[i] in kinds and first.get(i, 1 << 30) <= r <= last.get(i, -1))
    print('# %s vs %s on %s' % (names.get(1, '?'), names.get(2, '?'), mapline.split()[0] if mapline else '?'))
    print()
    print('Winner: %s, round %d. A = %s, B = %s. Towers alive are paint/money/defense, units alive soldiers/splashers/moppers.' % (
        names.get(end[0], '?'), rounds, names.get(1, '?'), names.get(2, '?')))
    print()
    print('| round | A cover % | B cover % | A towers | B towers | A units | B units | A chips | B chips | A SRP | B SRP |')
    print('|---|---|---|---|---|---|---|---|---|---|---|')
    rs = list(range(step, rounds + 1, step))
    if not rs or rs[-1] != rounds:
        rs.append(rounds)
    for r in rs:
        row = [str(r)]
        ta = team[1].get(r) or team[1].get(max([x for x in team[1] if x <= r], default=0), (0, 0, 0))
        tb = team[2].get(r) or team[2].get(max([x for x in team[2] if x <= r], default=0), (0, 0, 0))
        row += ['%.1f' % ta[0], '%.1f' % tb[0]]
        row += ['%d/%d/%d' % (alive(1, r, (1,)), alive(1, r, (2,)), alive(1, r, (3,))),
                '%d/%d/%d' % (alive(2, r, (1,)), alive(2, r, (2,)), alive(2, r, (3,)))]
        row += ['%d/%d/%d' % (alive(1, r, (4,)), alive(1, r, (5,)), alive(1, r, (6,))),
                '%d/%d/%d' % (alive(2, r, (4,)), alive(2, r, (5,)), alive(2, r, (6,)))]
        row += [str(ta[1]), str(tb[1]), str(ta[2]), str(tb[2])]
        print('| ' + ' | '.join(row) + ' |')
    # tower timeline: builds (BUILD events) and losses (last round a tower was seen alive, if before the end)
    tname = {1: 'paint', 2: 'money', 3: 'defense'}
    tl = []
    for r, kind, tid in events:
        if tid in rtype and rtype[tid] <= 3:
            tl.append((r, 'A' if rteam[tid] == 1 else 'B', 'builds', tid))
    for tid in rtype:
        if rtype[tid] <= 3 and last.get(tid, rounds) < rounds:
            tl.append((last[tid], 'A' if rteam[tid] == 1 else 'B', 'loses', tid))
    tl.sort()
    if tl:
        print()
        print('Towers (round, team, what, type, x,y):')
        print()
        print('; '.join('r%d %s %s %s %d,%d' % (r, t, w, tname[rtype[i]], pos.get(i, (-1, -1))[0], pos.get(i, (-1, -1))[1])
                        for r, t, w, i in tl))


if __name__ == '__main__':
    try:
        main()
    except BrokenPipeError:
        pass
