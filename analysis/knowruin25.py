#!/usr/bin/env python3
"""knowruin25.py TEAM BATCH [R0 R1 [TASK]] (run from the arena folder; needs a package that logs |KR, like lc25dbg4):
for every free ruin on TEAM's half (nearer TEAM's starting towers) and every KR sample of a TEAM soldier between R0
and R1, what the soldier believed about that ruin: f free and usable, d dirty, b blocked, e enemy tower, u not in its
list (never heard of it, or thinks it is ours). Split by the ruin's real state (clean / enemy paint in its 5x5).
Then, for samples where the soldier knew the ruin as usable, within 30 steps and no closer soldier of ours in its
sight, what the soldier was doing."""
import sys, glob, os, collections, statistics, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team, batch = sys.argv[1], sys.argv[2]
R0, R1 = (int(sys.argv[3]), int(sys.argv[4])) if len(sys.argv) > 4 else (100, 200)
TASK = sys.argv[5] if len(sys.argv) > 5 else None   # only samples of soldiers on this task (e.g. explore)
pairs = collections.Counter()          # (real state, flag) -> n
anyKnow = collections.Counter()        # (real state, best flag over soldiers) -> ruin-samples
freeTask = collections.Counter()
freeTaskWhy = collections.Counter()
freeD = []
nSamples = 0; nGames = 0
perGameRuins = []
unk = collections.Counter(); unkAge = []
FLAGORDER = 'fbdeu'
for rp in sorted(glob.glob(os.path.join('out', batch, '*.bc25'))):
    names = {}; rteam = {}; rtype = {}; start = {1: [], 2: []}; ruins = []; grid = {}; towerAt = {}; tpos = {}
    pos = {}; alive = set(); seenT1 = False; seen = {}
    samples = []   # (round, id, x, y, task, why, {loc: flag})
    for line in open(dump(rp), encoding='utf-8', errors='replace'):
        if line.startswith('E ') and ' IND ' in line:
            p = line.split(maxsplit=4)
            r = int(p[1])
            if r < R0 or r > R1: continue
            i = int(p[2])
            if rteam.get(i) != names.get(team) or rtype.get(i) != 4: continue
            f = p[4].rstrip('\n').split('|')
            kr = [x for x in f if x.startswith('KR')]
            if not kr: continue
            know = {}
            for tok in kr[0][2:].split():
                m = re.match(r'(\d+),(\d+)([a-z])$', tok)
                if m: know[(int(m.group(1)), int(m.group(2)))] = m.group(3)
            if i not in pos: continue
            samples.append((r, i, pos[i][0], pos[i][1], f[1] if len(f) > 1 else '', re.sub(r'-?\d+', '#', f[3])[:30] if len(f) > 3 else '', know,
                            frozenset(l for l, t in towerAt.items()), dict(grid) if False else None))
            # real state of ruins at this moment
            st = {}
            for (x, y) in ruins:
                if (x, y) in towerAt: continue
                ps = [grid.get((x + dx, y + dy)) for dx in range(-2, 3) for dy in range(-2, 3) if dx or dy]
                st[(x, y)] = 'enemy paint' if any(q == 3 - names[team] for q in ps) else 'clean'
            samples[-1] = samples[-1][:7] + (st, {k: v for k, v in pos.items() if k in alive and rtype.get(k) == 4 and rteam.get(k) == names[team]})
            continue
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME': names[p[2]] = int(p[1]); continue
        if k == 'ROW':
            y = int(p[1]); row = p[2] if len(p) > 2 else ''
            for x, ch in enumerate(row):
                if ch == 'R': ruins.append((x, y))
                elif ch in 'aA': grid[(x, y)] = 1
                elif ch in 'bB': grid[(x, y)] = 2
            continue
        if k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
        if k == 'T':
            r = int(p[1]); i = int(p[2]); loc = (int(p[3]), int(p[4]))
            if r > R1: break
            pos[i] = loc; alive.add(i)
            if rteam.get(i) == names.get(team):
                for l in ruins:
                    if l not in seen and (l[0] - loc[0]) ** 2 + (l[1] - loc[1]) ** 2 <= 20: seen[l] = r
            if rtype.get(i, 9) <= 3:
                if r == 1 and loc not in tpos.values(): start[rteam[i]].append(loc)
                tpos[i] = loc; towerAt[loc] = rteam[i]
            continue
        if k == 'E' and len(p) > 4:
            if p[3] == 'PAINT': grid[(int(p[4]), int(p[5]))] = rteam.get(int(p[2]), 0)
            elif p[3] == 'UNPAINT': grid.pop((int(p[4]), int(p[5])), None)
            elif p[3] == 'DIE':
                i = int(p[4]); alive.discard(i)
                if i in tpos: towerAt.pop(tpos[i], None); tpos.pop(i, None)
    if not samples or names.get(team) is None: continue
    me = names[team]
    def mine(x, y):
        return min((x - a) ** 2 + (y - b) ** 2 for a, b in start[me]) < min((x - a) ** 2 + (y - b) ** 2 for a, b in start[3 - me])
    nGames += 1
    byRound = collections.defaultdict(list)
    for smp in samples: byRound[smp[0]].append(smp)
    for r, lst in byRound.items():
        st = lst[0][7]
        for l, real in st.items():
            if not mine(*l): continue
            best = 'u'
            for (rr, i, x, y, task, why, know, st2, sold) in lst:
                if TASK and task != TASK: continue
                fl = know.get(l, 'u')
                pairs[(real, fl)] += 1
                if FLAGORDER.index(fl) < FLAGORDER.index(best): best = fl
                if fl == 'f':
                    d = max(abs(x - l[0]), abs(y - l[1]))
                    freeD.append(d)
                    closer = any(j != i and (ox - x) ** 2 + (oy - y) ** 2 <= 20 and max(abs(ox - l[0]), abs(oy - l[1])) < d for j, (ox, oy) in sold.items())
                    if d <= 30 and not closer:
                        freeTask[task] += 1; freeTaskWhy[(task, why)] += 1
            anyKnow[(real, best)] += 1
            if best == 'u':
                sr = seen.get(l)
                unk[(real, 'team saw it' if sr is not None and sr <= r else 'team never saw it')] += 1
                if sr is not None and sr <= r: unkAge.append(r - sr)
print('%s %s: %d games, rounds %d-%d, KR samples of our soldiers vs free ruins on our half' % (team, batch, nGames, R0, R1))
for real in ('clean', 'enemy paint'):
    tot = sum(v for (a, b), v in pairs.items() if a == real)
    if not tot: continue
    print('  %-11s soldier-ruin pairs %6d: ' % (real, tot) + '  '.join('%s %4.1f%%' % (fl, 100 * pairs[(real, fl)] / tot) for fl in FLAGORDER))
    tot2 = sum(v for (a, b), v in anyKnow.items() if a == real)
    print('  %-11s ruin-samples %5d, best any soldier had: ' % ('', tot2) + '  '.join('%s %4.1f%%' % (fl, 100 * anyKnow[(real, fl)] / tot2) for fl in FLAGORDER))
for real in ('clean', 'enemy paint'):
    t = unk[(real, 'team saw it')] + unk[(real, 'team never saw it')]
    if t: print('  %-11s nobody knows it (%d ruin-samples): our team saw it before %4.1f%%, never %4.1f%%' % (real, t, 100 * unk[(real, 'team saw it')] / t, 100 * unk[(real, 'team never saw it')] / t))
if unkAge: print('  ... of those seen: rounds since first seen median %d' % statistics.median(unkAge))
if freeD:
    print('  known usable: distance median %d mean %.1f' % (statistics.median(freeD), statistics.mean(freeD)))
n = sum(freeTask.values())
if n:
    print('  known usable, <=30 steps, no closer soldier of ours in sight (%d samples): what the soldier did' % n)
    for (t, w), v in freeTaskWhy.most_common(12): print('     %5.1f%%  %-8s %s' % (100 * v / n, t, w))
