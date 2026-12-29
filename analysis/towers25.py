"""towers25.py TEAM BATCH... : per game, tower units each side created (rebuilds included), how many of ours died
with no enemy attack logged that round (self-destruct), and how often a tower of ours stood again on the same tile
within 2 rounds. Uses mech25.dump (the cached ReplayDump25 text)."""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

def one(rp, team):
    names = {}; typ = {}; pos = {}; born = collections.Counter(); died = []; created_at = collections.defaultdict(list)
    first = {}
    for line in open(dump(rp), encoding='utf-8', errors='replace'):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME': names[p[2]] = p[1]
        elif k == 'TYPE': typ[p[1]] = (p[2], p[3])
        elif k == 'T':
            rid = p[2]
            if rid not in first:
                first[rid] = int(p[1]); pos[rid] = (p[3], p[4])
                if rid in typ and typ[rid][1] in ('1', '2', '3'): created_at[(typ[rid][0], pos[rid])].append(int(p[1]))
        elif k == 'E' and len(p) > 3 and p[3] == 'DIE':
            dead = p[4] if len(p) > 4 else None
            if dead in typ and typ[dead][1] in ('1', '2', '3'): died.append((int(p[1]), dead))
        elif k == 'END': end = p[1:]
    me = names.get(team)
    mine = [r for r, (t, ty) in typ.items() if t == me and ty in ('1', '2', '3')]
    theirs = [r for r, (t, ty) in typ.items() if t != me and ty in ('1', '2', '3')]
    re_up = 0
    for rnd, d in died:
        if typ[d][0] != me: continue
        later = [x for x in created_at[(me, pos.get(d))] if rnd <= x <= rnd + 2]
        if later: re_up += 1
    win = 'W' if end and end[0] == me else 'L'
    return win, len(mine), len(theirs), sum(1 for r, d in died if typ[d][0] == me), re_up, end[2] if end else '?'

if __name__ == '__main__':
    team = sys.argv[1]; tot = collections.Counter()
    for b in sys.argv[2:]:
        for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
            w, mine, theirs, dead, re_up, rounds = one(rp, team)
            tot['games'] += 1; tot['mine'] += mine; tot['theirs'] += theirs; tot['dead'] += dead; tot['re'] += re_up; tot['win'] += w == 'W'
            print('%-8s %-40s %s r%-5s towers ours %3d theirs %3d  ours died %3d  rebuilt in place %3d' % (b, os.path.basename(rp)[:40], w, rounds, mine, theirs, dead, re_up))
    print('TOTAL', dict(tot))
