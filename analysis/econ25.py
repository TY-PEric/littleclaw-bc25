#!/usr/bin/env python3
"""econ25.py TEAM BATCH... : economy numbers per game and their medians for TEAM (one batch = one version):
wins, patterns completed ('srp done' WHY strings), active patterns (TEAM line, counts only patterns 50+ rounds intact)
max / at r300 / at r500, chips made r1-300 and r301-600 (rulebook formula, as income25), towers built by r300,
and 'not accepted' / 'wait chips' WHY counts on the pattern job. Rows with a game shorter than a window show '-'."""
import sys, glob, re, collections, statistics
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump

def game(rp, team):
    names, rteam, rtype, level = {}, {}, {}, collections.Counter()
    srp = collections.defaultdict(int); act = {}; chips = collections.Counter(); built = collections.Counter()
    done = notacc = waitc = 0; last = 0; winner = None
    for line in open(dump(rp)):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME': names[p[2]] = int(p[1])
        elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
        elif k == 'TEAM':
            r, t, s = int(p[1]), int(p[2]), int(p[5]); srp[t] = s
            if t == names.get(team): act[r] = s
        elif k == 'END': winner = int(p[1]) if p[1].isdigit() else p[1]; last = int(p[3])
        elif k == 'T':
            r, i = int(p[1]), int(p[2]); ty = rtype.get(i, 9)
            if ty != 2 or r > 600: continue
            t = rteam[i]
            if t != names.get(team): continue
            chips[0 if r <= 300 else 1] += 20 + 10 * level[i] + 3 * srp[t]
        elif k == 'E' and len(p) > 4:
            if p[3] == 'UPGRADE': level[int(p[4])] += 1
            elif p[3] == 'BUILD':
                if int(p[1]) <= 300 and rteam.get(int(p[2])) == names.get(team): built[0] += 1
            elif p[3] == 'IND' and rteam.get(int(p[2])) == names.get(team):
                if 'srp done' in line: done += 1
                elif '|srp|' in line and 'not accepted' in line: notacc += 1
                elif '|srp|' in line and 'wait chips' in line: waitc += 1
    me = names[team]
    win = (str(winner) == str(me)) or (winner == ('A' if me == 1 else 'B'))
    return dict(win=win, done=done, amax=max(act.values() or [0]), a300=act.get(300) if last >= 300 else None,
                a500=act.get(500) if last >= 500 else None, c300=chips[0] if last >= 300 else None,
                c600=chips[1] if last >= 600 else None, built=built[0] if last >= 300 else None, notacc=notacc,
                waitc=waitc, last=last)

def main():
    team, batches = sys.argv[1], sys.argv[2:]
    rows = []
    for b in batches:
        for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % b)):
            m = re.search(r'-on-(.+)\.bc25$', rp).group(1)
            side = 'A' if '/%s-vs-' % team in rp else 'B'
            g = game(rp, team); g['name'] = '%s %s:%s' % (b, m, side); rows.append(g)
    f = lambda v: '-' if v is None else str(v)
    for g in rows:
        print('%-30s %s r%-4d done %2d act max %2d r300 %2s r500 %2s  chips r1-300 %6s r301-600 %6s  built %3s  notacc %3d waitc %3d' % (
            g['name'], 'W' if g['win'] else 'L', g['last'], g['done'], g['amax'], f(g['a300']), f(g['a500']), f(g['c300']),
            f(g['c600']), f(g['built']), g['notacc'], g['waitc']))
    med = lambda k: statistics.median([g[k] for g in rows if g[k] is not None] or [0])
    print('TOTAL wins %d/%d  done %d  median: act max %.1f r300 %.1f r500 %.1f  chips r1-300 %.0f r301-600 %.0f  built %.1f  notacc %d waitc %d' % (
        sum(g['win'] for g in rows), len(rows), sum(g['done'] for g in rows), med('amax'), med('a300'), med('a500'),
        med('c300'), med('c600'), med('built'), sum(g['notacc'] for g in rows), sum(g['waitc'] for g in rows)))

main()
