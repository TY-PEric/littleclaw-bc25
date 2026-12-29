#!/usr/bin/env python3
"""What one team's units were doing, window by window, in one Battlecode 2025 replay.

usage (from the arena folder):
  python3 tools/phases25.py REPLAY.bc25 TEAM [WINDOW=50]

For each window of rounds: unit-turns of TEAM by WHY task (share in percent, from the IND events), the most common
WHY reasons, towers TEAM lost and units TEAM lost in the window, and TEAM's coverage at the window's end.
Only works for bots that write the 'role|task|x,y|reason' WHY string (lc25a, lc25b and their copies).
"""
import os, sys, collections, re

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(HERE, 'tools'))
from mech25 import dump  # noqa: E402

NUM = re.compile(r'-?\d+')


def main():
    if len(sys.argv) < 3:
        print(__doc__); return
    rp, team_name = sys.argv[1], sys.argv[2]
    win = int(sys.argv[3]) if len(sys.argv) > 3 else 50
    names, rtype, rteam, last, pos = {}, {}, {}, {}, {}
    cov = {}
    tasks = collections.defaultdict(collections.Counter)
    reasons = collections.defaultdict(collections.Counter)
    died = collections.Counter()
    end = None
    for line in open(dump(rp)):
        p = line.split()
        if not p:
            continue
        k = p[0]
        if k == 'TEAMNAME':
            names[p[2]] = int(p[1])
        elif k == 'TYPE':
            rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            if len(p) >= 6:
                pos[int(p[1])] = (int(p[4]), int(p[5]))
        elif k == 'T':
            last[int(p[2])] = int(p[1])
        elif k == 'TEAM':
            cov[(int(p[2]), int(p[1]))] = int(p[4]) / 10.0
        elif k == 'END':
            end = (int(p[1]), int(p[2]), int(p[3]))
        elif k == 'E' and p[3] == 'IND':
            rid = int(p[2])
            if rtype.get(rid, 0) < 4:
                continue
            s = line.split(' IND ', 1)[1].strip()
            f = s.split('|')
            if len(f) < 4:
                continue
            w = (int(p[1]) - 1) // win
            tasks[(rteam.get(rid), w)][f[1]] += 1
            reasons[(rteam.get(rid), w)][f[0] + ' ' + f[1] + ': ' + NUM.sub('N', f[3])] += 1
        elif k == 'E' and p[3] == 'DIE':
            v = int(p[4])
            if rtype.get(v, 0) >= 4:  # units only; towers are listed under 'towers lost'
                died[(rteam.get(v), (int(p[1]) - 1) // win)] += 1
    if team_name not in names or end is None:
        print('team not in replay or no END line'); return
    t = names[team_name]
    rounds = end[2]
    lost = collections.defaultdict(list)
    for i in rtype:
        if rtype[i] <= 3 and rteam[i] == t and last.get(i, rounds) < rounds:
            lost[(last[i] - 1) // win].append('%d,%d' % pos.get(i, (-1, -1)))
    print('# %s in %s (%s won, round %d)' % (team_name, os.path.basename(rp),
                                             [n for n in names if names[n] == end[0]][0], rounds))
    print()
    for w in range((rounds - 1) // win + 1):
        r0, r1 = w * win + 1, min(rounds, (w + 1) * win)
        c = tasks[(t, w)]
        n = sum(c.values())
        share = ', '.join('%s %d%%' % (k, round(100.0 * v / n)) for k, v in c.most_common(6)) if n else '-'
        top = '; '.join('%s (%d)' % (k, v) for k, v in reasons[(t, w)].most_common(3))
        extra = []
        if lost.get(w):
            extra.append('towers lost at ' + ' '.join(lost[w]))
        if died[(t, w)]:
            extra.append('%d units died' % died[(t, w)])
        print('r%d-%d  cover %.1f%%  unit-turns %d: %s' % (r0, r1, cov.get((t, r1), 0), n, share))
        print('    top reasons: ' + top)
        if extra:
            print('    ' + ', '.join(extra))


if __name__ == '__main__':
    try:
        main()
    except BrokenPipeError:
        pass
