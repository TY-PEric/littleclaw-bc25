"""refilltrip25.py TEAM R1 BATCH... : soldier refill trips of TEAM that start by round R1.
A trip is a run of soldier turns whose WHY task is refill. For each: steps (Chebyshev) to the nearest ally tower at the
start, paint at the start, turns, how it ended (paint went up = refilled, died, or gave up), paint gained. Also tower
turns with 250+ chips but under 200 paint (cannot build a soldier), r1-R1."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]; R1 = int(sys.argv[2])
bins = [(0, 3), (4, 6), (7, 9), (10, 14), (15, 99)]
acc = {b: collections.Counter() for b in bins}
turns_in = {b: 0 for b in bins}
paint0 = {b: [] for b in bins}
tw_dry = tw_all = 0
ng = 0
for bt in sys.argv[3:]:
    for rp in sorted(glob.glob(os.path.join('out', bt, '*.bc25'))):
        ng += 1
        names = {}; rteam = {}; rtype = {}; started = False
        towers = {}          # id -> (x, y) of our towers standing
        cur = {}             # soldier id -> trip dict
        last = {}            # soldier id -> (round, x, y, paint)
        chips = {}
        whyr = {}
        dead = set()
        def close(i, how):
            t = cur.pop(i)
            b = t['bin']
            acc[b][how] += 1
            turns_in[b] += t['turns']
            paint0[b].append(t['p0'])
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            if line.startswith('E ') and ' IND ' in line:
                q = line.split(None, 4)
                f = q[4].split('|')
                if len(f) > 1: whyr[(int(q[1]), int(q[2]))] = f[1]
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE':
                i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
                if not started and rtype[i] in (1, 2, 3) and rteam[i] == names.get(team): towers[i] = (int(p[4]), int(p[5]))
            elif k == 'TEAM':
                if int(p[2]) == names.get(team): chips[int(p[1])] = int(p[3])
            elif k == 'T':
                r = int(p[1])
                if r > R1 + 60: break
                i = int(p[2])
                if rteam.get(i) != names.get(team): continue
                x, y, pa = int(p[3]), int(p[4]), int(p[6])
                if rtype.get(i) in (1, 2, 3):
                    if r <= R1:
                        tw_all += 1
                        if chips.get(r - 1, chips.get(r, 0)) >= 250 and pa < 200: tw_dry += 1
                    continue
                if rtype.get(i) != 4: continue
                w = whyr.get((r, i))
                if i in cur:
                    t = cur[i]
                    if pa > t['plast']: close(i, 'refilled')
                    elif w is not None and w != 'refill': close(i, 'gave up')
                    else:
                        t['turns'] += 1; t['plast'] = pa
                if i not in cur and w == 'refill' and r <= R1:
                    if towers:
                        d = min(max(abs(x - a), abs(y - b)) for a, b in towers.values())
                    else: d = 99
                    b = next(bb for bb in bins if bb[0] <= d <= bb[1])
                    cur[i] = {'bin': b, 'turns': 1, 'p0': pa, 'plast': pa}
            elif k == 'E' and len(p) > 3:
                started = True
                r = int(p[1]); a = int(p[2]); kind = p[3]
                if kind == 'SPAWN' and len(p) > 8:
                    nid = int(p[4]); rteam[nid] = int(p[5]); rtype[nid] = int(p[6])
                    if int(p[5]) == names.get(team) and int(p[6]) in (1, 2, 3): towers[nid] = (int(p[7]), int(p[8]))
                elif kind == 'DIE':
                    v = int(p[4]); towers.pop(v, None)
                    if v in cur: close(v, 'died')
        for i in list(cur): close(i, 'open at end')
print('%s r1-%d, %d games' % (team, R1, ng))
print(' steps to nearest tower at start | trips/game  refilled gave-up died | turns/trip  paint at start (median)')
for b in bins:
    n = sum(acc[b].values())
    if not n: continue
    print('  %2d-%2d  %6.1f   %4.0f%% %4.0f%% %4.0f%%   %5.1f   %4d' % (b[0], b[1], n / ng, 100 * acc[b]['refilled'] / n, 100 * acc[b]['gave up'] / n, 100 * acc[b]['died'] / n, turns_in[b] / n, statistics.median(paint0[b])))
tot = sum(turns_in.values())
print(' refill turns per game %.0f; from 10+ steps %.0f%%' % (tot / ng, 100 * (turns_in[(10, 14)] + turns_in[(15, 99)]) / max(1, tot)))
print(' tower turns with 250+ chips and under 200 paint: %.0f%%' % (100 * tw_dry / max(1, tw_all)))
