#!/usr/bin/env python3
# trip25.py (run from the arena folder) -- usage: trip25.py TEAM BATCH...  For TEAM's starved units r1-200 whose task was refill when paint hit 0 for good: what happened on the refill trip.
# Paint at the start of the trip, distance to the first target, paint spent painting on the way, paint lost to drain,
# whether it got next to the target and the target tower's paint then, how many targets it went through.
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
rows = []
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; tteam = {}; ttype = {}; tpos = collections.defaultdict(dict); hist = collections.defaultdict(list)
        why = collections.defaultdict(dict); deaths = []; paints = collections.Counter()
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split(maxsplit=4) if line.startswith('E ') else line.split()
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2]] = p[1]
            elif p[0] == 'TYPE': tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
            elif p[0] == 'T':
                r = int(p[1]); i = p[2]
                if r > 200: continue
                if ttype.get(i) in ('1', '2', '3'): tpos[r][(int(p[3]), int(p[4]))] = (tteam.get(i), int(p[6]))
                else: hist[i].append((r, int(p[3]), int(p[4]), int(p[6])))
            elif p[0] == 'E' and p[3] == 'IND': why[p[2]][int(p[1])] = p[4].strip()
            elif p[0] == 'E' and p[3] in ('PAINT', 'SPLASH'): paints[(p[2], int(p[1]))] += 1
            elif p[0] == 'E' and p[3] == 'DIE': deaths.append((int(p[1]), p[2], p[4].split()[0]))
        me = names[team]
        for r, a, d in deaths:
            if r > 200 or tteam.get(d) != me or ttype.get(d) not in ('4', '5', '6'): continue
            if ttype.get(a) in ('1', '2', '3') and tteam.get(a) != me: continue
            h = hist[d]
            if not h: continue
            k = len(h) - 1
            while k > 0 and h[k - 1][3] == 0: k -= 1
            r0 = h[k][0]
            w = why[d]
            def task(rr):
                s = w.get(rr) or w.get(rr - 1)
                return s.split('|') if s else None
            t0 = task(r0)
            if not t0 or len(t0) < 3 or t0[1] != 'refill': continue
            # walk back while the task is refill
            idx = {v[0]: j for j, v in enumerate(h)}
            j = k; targets = []
            while j > 0:
                tt = task(h[j - 1][0])
                if not tt or len(tt) < 3 or tt[1] != 'refill': break
                j -= 1
            for jj in range(j, k + 1):
                tt = task(h[jj][0])
                if tt and len(tt) >= 3 and tt[2] not in targets: targets.append(tt[2])
            rs, xs, ys, ps = h[j]
            tx, ty = map(int, targets[0].split(','))
            dist = max(abs(xs - tx), abs(ys - ty))
            npaint = sum(paints[(d, h[jj][0])] for jj in range(j, k + 1))
            drop = ps - h[k][3]
            reached = None
            for jj in range(j, k + 1):
                rr, x, y, pa = h[jj]
                tt = task(rr)
                if not tt or len(tt) < 3: continue
                cx, cy = map(int, tt[2].split(','))
                if max(abs(x - cx), abs(y - cy)) <= 1:
                    tw = tpos[rr].get((cx, cy))
                    reached = tw[1] if tw and tw[0] == me else -1
                    break
            reason = (task(h[j][0]) or ['', '', '', ''])[3] if len(task(h[j][0]) or []) > 3 else ''
            rows.append((ttype[d], ps, dist, npaint, drop, k - j, len(targets), reached, reason[:18]))
by = collections.defaultdict(list)
for r in rows: by[r[0]].append(r)
for ty, rs in sorted(by.items()):
    n = len(rs)
    print('type', ty, 'n', n)
    print('  paint at trip start median', statistics.median(r[1] for r in rs), '; distance to first target median', statistics.median(r[2] for r in rs))
    print('  turns on the trip median', statistics.median(r[5] for r in rs), '; paint actions on the trip median', statistics.median(r[3] for r in rs), 'mean %.1f' % statistics.mean(r[3] for r in rs))
    print('  paint lost on the trip median', statistics.median(r[4] for r in rs))
    print('  targets on the trip', collections.Counter(r[6] for r in rs).most_common())
    print('  next to a target before 0: reached with tower paint', sorted([r[7] for r in rs if r[7] is not None]), '; never reached', sum(1 for r in rs if r[7] is None))
    print('  trip start reason', collections.Counter(r[8].split(' ')[0] for r in rs).most_common(6))
