"""Why did a soldier explore ('explore|nothing better') while a free clean ruin on its half that it had itself seen was
near?  For each such turn (rounds R0..R1), the nearest own-seen candidate is classed:
  taken   - a TEAM soldier within r2 20 of the explorer is closer to the ruin (freeRuinFor's rule)
  etower  - an enemy tower within r2 16 of the ruin
  worked  - (excluded already) some TEAM soldier's WHY targets it
  far     - more than 30 steps
  other   - none of these"""
import sys, glob, collections, statistics
sys.path.insert(0, 'tools')
from mech25 import dump
team, bt = sys.argv[1], sys.argv[2]; R0, R1 = int(sys.argv[3]), int(sys.argv[4])
whyc = collections.Counter(); ex = []; cls = collections.Counter(); busy = collections.Counter(); nturn = 0
for rp in sorted(glob.glob('out/%s/*.bc25' % bt)):
    tile0 = {}; names = {}; rteam = {}; rtype = {}; ruins = set(); W = H = 0
    lines = open(dump(rp), encoding='utf-8', errors='replace').read().split('\n')
    st = collections.defaultdict(list)
    for line in lines:
        p = line.split()
        if not p: continue
        if p[0] == 'E': break
        if p[0] == 'MAP': W, H = int(p[2]), int(p[3])
        elif p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
        elif p[0] == 'ROW':
            for x, ch in enumerate(p[2] if len(p) > 2 else ''):
                if ch == 'R': ruins.add((x, int(p[1])))
                elif ch in 'aA': tile0[(x, int(p[1]))] = 1
                elif ch in 'bB': tile0[(x, int(p[1]))] = 2
        elif p[0] == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
            if rtype[i] in (1, 2, 3): ruins.add((int(p[4]), int(p[5]))); st[rteam[i]].append((int(p[4]), int(p[5])))
    T = names[team]
    def ourhalf(c):
        a = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[T]); b = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[3 - T])
        return a < b
    tower = {}; tid = {}; cid = {}
    for i in rteam:
        if rtype[i] in (1, 2, 3): pass
    for l in lines:
        q = l.split()
        if not q: continue
        if q[0] == 'E': break
        if q[0] == 'TYPE' and int(q[3]) in (1, 2, 3): tower[(int(q[4]), int(q[5]))] = int(q[2]); tid[int(q[1])] = (int(q[4]), int(q[5])); cid[(int(q[4]), int(q[5]))] = int(q[1])
    everEn = set(); leftR = {}; tile = dict(tile0); seen_by = collections.defaultdict(set); pos = {}; alive = set(rteam)
    work = collections.Counter(); work_next = collections.Counter(); target = {}; target_next = {}
    cur = -1; explorers = []; started = False
    def flush():
        global nturn
        for (a, x, y) in explorers:
            best = None
            for c in seen_by[a]:
                if c in tower or not ourhalf(c) or work[c] > 0: continue
                if any(tile.get((c[0]+dx, c[1]+dy)) == 3 - T for dx in range(-2, 3) for dy in range(-2, 3)): continue
                d = max(abs(c[0]-x), abs(c[1]-y))
                if best is None or d < best[0]: best = (d, c)
            nturn += 1
            if best is None: continue
            d, c = best
            if d > 30: cls['far'] += 1; continue
            if any(tower[t] == 3 - T and (t[0]-c[0])**2 + (t[1]-c[1])**2 <= 16 for t in tower): cls['etower'] += 1; continue
            tk = None
            for o in alive:
                if o == a or rteam.get(o) != T or rtype.get(o) != 4 or o not in pos: continue
                ox, oy = pos[o]
                if (ox-x)**2 + (oy-y)**2 > 20: continue
                e = max(abs(ox-c[0]), abs(oy-c[1]))
                if e < d or (e == d and o < a): tk = o; break
            if tk is not None:
                cls['taken'] += 1
                t = target.get(tk)
                busy[t[0] if t else 'none'] += 1
                if t and t[1] is not None and t[1] != c and t[0] == 'tower': busy['...on another ruin'] += 1
            else:
                cls['other'] += 1
                lv = leftR.get((a, c))
                why = 'left by me r-%d: %s' % (cur - lv[0], lv[1]) if lv else ('ever enemy paint' if c in everEn else 'no history')
                whyc[why if not lv else 'left by me: ' + lv[1][:22]] += 1
                if len(ex) < 400: ex.append((rp.split('-on-')[1][:-5], cur, a, c, d))
    for line in lines:
        p = line.split()
        if not p: continue
        if p[0] == 'TYPE' and started:
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3]); alive.add(i)
            if rtype[i] in (1, 2, 3): tower[(int(p[4]), int(p[5]))] = rteam[i]; tid[i] = (int(p[4]), int(p[5])); cid[tid[i]] = i
            continue
        if p[0] == 'T':
            r = int(p[1]); a = int(p[2])
            if r != cur:
                if R0 <= cur <= R1: flush()
                cur = r; explorers = []; work = work_next; work_next = collections.Counter(); target = target_next; target_next = {}
            x, y = int(p[3]), int(p[4]); pos[a] = (x, y)
            if rteam.get(a) == T:
                for c in ruins:
                    if (c[0]-x)**2 + (c[1]-y)**2 <= 20: seen_by[a].add(c)
            continue
        if p[0] == 'DIED':
            i = int(p[2]); alive.discard(i)
            if i in tid and cid.get(tid[i]) == i: tower.pop(tid[i], None)
            continue
        if p[0] != 'E': continue
        started = True
        r = int(p[1]); a = int(p[2]); k = p[3]
        if k == 'PAINT':
            tile[(int(p[4]), int(p[5]))] = rteam.get(a)
            if rteam.get(a) == 3 - T:
                for c in ruins:
                    if abs(c[0]-int(p[4])) <= 2 and abs(c[1]-int(p[5])) <= 2: everEn.add(c)
        elif k == 'UNPAINT': tile.pop((int(p[4]), int(p[5])), None)
        elif k == 'DIE':
            v = int(p[4]); alive.discard(v)
            if v in tid and cid.get(tid[v]) == v: tower.pop(tid[v], None)
        elif k == 'IND' and rteam.get(a) == T and rtype.get(a) == 4:
            f = line.split(None, 4)[4].split('|')
            tg = None
            if len(f) > 2 and ',' in f[2]:
                try: tx, ty = f[2].split(','); tg = (int(tx), int(ty))
                except ValueError: tg = None
            if len(f) > 1:
                pv = target_next.get(a) or target.get(a)
                if pv and pv[0] == 'tower' and pv[1] and (f[1] != 'tower' or tg != pv[1]): leftR[(a, pv[1])] = (r, f[3][:28] if len(f) > 3 else '')
                target_next[a] = (f[1], tg)
            if len(f) > 2 and f[1] in ('tower', 'clean') and tg: work_next[tg] += 1
            if R0 <= r <= R1 and len(f) > 3 and ((f[1] == 'explore' and f[3].startswith('nothing better')) or (f[1] == 'paint' and f[3].startswith('empty')) or f[1] == 'scout') and a in pos:
                explorers.append((a, pos[a][0], pos[a][1]))
print(team, bt, 'r%d-%d' % (R0, R1), 'explore turns', nturn)
for k, v in cls.most_common(): print('  %-8s %d' % (k, v))
print('  the closer soldier was doing:', dict(busy.most_common()))

import random
random.seed(1)
for e in random.sample(ex, min(25, len(ex))): print(' ', e)
print(collections.Counter(e[0] for e in ex))

for k, v in whyc.most_common(15): print('   ', v, k)
