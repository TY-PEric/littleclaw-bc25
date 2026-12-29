"""front25.py TEAM BATCH... : where each side's units and paint are at r100 and r200, and how units are lost by r200.
Per side: alive = units (soldier/splasher/mopper) alive at that round, dry = of those with paint 0, towers alive,
paint held by units / by towers, lost r1-200 = units killed by an enemy tower + units that died
in their own or a teammate's turn or at the end of the round (out of paint: 0 paint costs 20 health a turn). Uses mech25.dump (T lines: round id x y hp paint ...)."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

ROUNDS = (100, 200)

def one(rp, team):
    names = {}; tteam = {}; ttype = {}
    alive = collections.Counter(); dry = collections.Counter(); towers = collections.Counter()
    upaint = collections.Counter(); tpaint = collections.Counter()
    killed = collections.Counter(); starved = collections.Counter(); end = None
    for line in open(dump(rp), encoding='utf-8', errors='replace'):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME': names[p[2]] = p[1]
        elif k == 'TYPE': tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
        elif k == 'T':
            r = int(p[1])
            if r in ROUNDS:
                i = p[2]; s = tteam.get(i); t = ttype.get(i)
                if s is None: continue
                pa = int(p[6])
                if t in ('4', '5', '6'):
                    alive[(r, s)] += 1; upaint[(r, s)] += pa
                    if pa == 0: dry[(r, s)] += 1
                else:
                    towers[(r, s)] += 1; tpaint[(r, s)] += pa
        elif k == 'E' and len(p) > 4 and p[3] == 'DIE':
            # the DIE action sits in the list of the robot whose turn it was: an enemy tower = killed by that tower;
            # the unit itself or a teammate = it ran out of paint and lost its health (0 paint costs 20 health a turn)
            r = int(p[1]); d = p[4]; a = p[2]
            if r <= 200 and ttype.get(d) in ('4', '5', '6'):
                if ttype.get(a) in ('1', '2', '3') and tteam.get(a) != tteam[d]: killed[tteam[d]] += 1
                else: starved[tteam[d]] += 1
        elif k == 'DIED':
            r = int(p[1]); d = p[2]
            if r <= 200 and ttype.get(d) in ('4', '5', '6'): starved[tteam[d]] += 1   # end-of-round, no cause
        elif k == 'END': end = p[1:]
    me = names.get(team); them = '2' if me == '1' else '1'
    g = dict(win=end is not None and end[0] == me, rounds=int(end[2]) if end else 0)
    for s, tag in ((me, 'us'), (them, 'them')):
        for r in ROUNDS:
            g[(tag, r)] = (alive[(r, s)], dry[(r, s)], towers[(r, s)], upaint[(r, s)], tpaint[(r, s)])
        g[(tag, 'lost')] = (killed[s], starved[s])
    return g

if __name__ == '__main__':
    team = sys.argv[1]; rows = []
    for b in sys.argv[2:]:
        for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
            g = one(rp, team); rows.append(g)
            nm = os.path.basename(rp).replace('.bc25', '').split('-on-')[-1]
            out = []
            for tag in ('us', 'them'):
                for r in ROUNDS:
                    a = g[(tag, r)]
                    out.append('%s r%d alive %d dry %d twr %d up %d tp %d' % (tag, r, *a) if a[0] or a[2] else '%s r%d -' % (tag, r))
                out.append('%s lost %d+%d' % (tag, *g[(tag, 'lost')]))
            print('%-6s %-16s %s r%-4d | %s' % (b, nm, 'W' if g['win'] else 'L', g['rounds'], ' | '.join(out)))
    def med(xs): xs = list(xs); return statistics.median(xs) if xs else None
    for tag in ('us', 'them'):
        for r in ROUNDS:
            ok = [g for g in rows if g['rounds'] >= r]
            vals = [med(g[(tag, r)][j] for g in ok) for j in range(5)]
            print('MEDIAN %-4s r%d (%d games) alive %s dry %s towers %s paint units %s towers %s' % (tag, r, len(ok), *vals))
        print('MEDIAN %-4s lost r1-200 killed by towers %s, starved %s' % (tag, med(g[(tag, 'lost')][0] for g in rows), med(g[(tag, 'lost')][1] for g in rows)))
