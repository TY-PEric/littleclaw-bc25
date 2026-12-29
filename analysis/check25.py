#!/usr/bin/env python3
"""check25.py TEAM BATCH... [--ex N] [--rmax R]  (run from the arena folder)

Health check of TEAM's units from replay dumps: scans every unit-turn for symptoms of bugs instead of waiting to run
into them. Prints, per class, how often it happens per game, split by unit type and task, and a few examples
(game round id) to check turn by turn with unit25.py.

  EXC     exceptions the bot recorded in its indicator string (|EX count error)
  BC      bytecodes per unit-turn by type, ours against theirs; heavy turns (>= 15000) by type and task, and where the
          bytecodes went on them (the |BC checkpoints: scan, sense, ruins+comms, pick, act+nav, report)
  STUCK   on one tile for >= 10 / >= 30 turns in which it could move (move cooldown < 20 at the end of the turn before,
          paint > 0); 'idle' when it did no action in those turns, 'working' otherwise
  SWAY    back and forth: >= 10 moves within 16 turns over <= 3 tiles
  STALE   working toward a target that is no longer valid, while the target is in sight (r2 <= 20), >= 3 turns:
          tower job on a ruin that has a tower; refill at a spot with no tower of ours; attack on a spot with no
          enemy tower; clean on a ruin that has an enemy tower
  NOPROG  same task and target for >= 40 turns, and the last 20 of them with no action and no step closer
  STARVE  units that died at 0 paint without a tower hit: their task in the last turns, distance to the nearest tower
          of ours that had >= 50 paint, and the paint of the refill target
  WASTE   a splash that painted no tile (50 paint), a mop swing that hit nobody, a transfer of 0
  REBUILD our tower that destroyed itself (rebuild) and no tower of ours stood there again within 50 rounds
  NOMOVE  units alive >= 20 turns that never moved
"""
import sys, os, glob, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

args = sys.argv[1:]
EXN = 3
RMAX = 10 ** 9
if '--ex' in args:
    i = args.index('--ex'); EXN = int(args[i + 1]); del args[i:i + 2]
if '--rmax' in args:
    i = args.index('--rmax'); RMAX = int(args[i + 1]); del args[i:i + 2]
team = args[0]
batches = args[1:]

ACT = {'PAINT', 'UNPAINT', 'MARK', 'UNMARK', 'ATTACK', 'SPLASH', 'MOP', 'BUILD', 'XFER', 'UPGRADE'}
TN = {1: 'paintT', 2: 'moneyT', 3: 'defT', 4: 'soldier', 5: 'splasher', 6: 'mopper'}
STAGES = ('scan', 'sense', 'ruins+comms', 'pick', 'act+nav', 'report')

cnt = collections.Counter()          # (class, key...) -> count
ex = collections.defaultdict(list)   # class -> examples
bcsum = collections.Counter(); bcn = collections.Counter(); bc15 = collections.Counter(); bcover = collections.Counter()
stage = collections.defaultdict(lambda: [0] * 6); stagen = collections.Counter()
heavy_task = collections.Counter(); turns_task = collections.Counter()
games = 0


def example(cls, s):
    if len(ex[cls]) < 400:
        ex[cls].append(s)


def parse_why(t):
    p = t.split('|')
    role = p[0]
    task = p[1] if len(p) > 1 else '?'
    tg = None
    if len(p) > 2 and ',' in p[2]:
        try:
            a, b = p[2].split(',')
            tg = (int(a), int(b))
        except ValueError:
            tg = None
    reason = p[3] if len(p) > 3 else ''
    bc = None; exc = None
    for q in p[4:]:
        if q.startswith('BC '):
            v = q.split()
            try:
                bc = [int(x) for x in v[1:] if x != 'end']
            except ValueError:
                bc = None
        elif q.startswith('EX'):
            exc = q
    return role, task, tg, reason, bc, exc


for b in batches:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        games += 1
        g = os.path.basename(rp).replace('.bc25', '')
        gm = g.split('-on-')[-1]
        names = {}; rteam = {}; rtype = {}
        ruins = set()
        tower_at = {}            # loc -> [id, team, type, since]
        tower_loc = {}           # id -> loc
        tower_paint = {}         # id -> paint
        recs = {}                # our unit id -> list of [r, x, y, paint, mcd, bc, why, acts, bcinfo]
        last_why = {}
        hit = collections.defaultdict(list)
        deaths = {}              # id -> (round, actor)
        self_kill = []           # (round, loc, tower id) of our towers that destroyed themselves
        built = collections.defaultdict(list)   # loc -> rounds a tower of ours appeared there
        splash_open = None       # [round, actor, painted]
        mop_open = None          # [round, actor, hits]
        ourid = None
        rnd = 0
        for line in open(dump(rp)):
            p = line.split()
            if not p:
                continue
            k = p[0]
            if k == 'T':
                r = int(p[1])
                if r > RMAX:
                    break
                rnd = r
                i = int(p[2])
                ty = rtype.get(i, 0)
                if ty <= 3:
                    tower_paint[i] = int(p[6])
                    continue
                bcv = int(p[9])
                side = 'us' if rteam.get(i) == ourid else 'them'
                bcsum[(side, ty)] += bcv; bcn[(side, ty)] += 1
                if bcv >= 15000: bc15[(side, ty)] += 1
                if bcv >= 17500: bcover[(side, ty)] += 1
                if side != 'us':
                    continue
                L = recs.get(i)
                if L is None:
                    L = recs[i] = []
                L.append([r, int(p[3]), int(p[4]), int(p[6]), int(p[7]), bcv, last_why.get(i), 0, None])
            elif k == 'E':
                if len(p) < 4:
                    continue
                r = int(p[1]); a = int(p[2]); kind = p[3]
                if r > RMAX:
                    break
                if kind == 'IND':
                    if rteam.get(a) != ourid or rtype.get(a, 0) <= 3:
                        continue
                    w = parse_why(line.split(' IND ', 1)[1].rstrip('\n'))
                    last_why[a] = w[:4]
                    L = recs.get(a)
                    if L and L[-1][0] == r:
                        L[-1][6] = w[:4]
                        L[-1][8] = w[4]
                    if w[5]:
                        cnt[('EXC', TN.get(rtype.get(a, 0)), w[5].split(' ', 1)[-1])] += 1
                        example('EXC', '%s r%d u%d %s' % (gm, r, a, w[5]))
                    continue
                if kind == 'SPLASH':
                    if splash_open and splash_open[2] == 0 and rteam.get(splash_open[1]) == ourid:
                        cnt[('WASTE', 'splash')] += 1
                        example('WASTE', '%s r%d u%d splash at %s painted nothing' % (gm, splash_open[0], splash_open[1], splash_open[3]))
                    splash_open = [r, a, 0, p[4] + ',' + p[5]]
                elif kind == 'PAINT' and splash_open and splash_open[0] == r and splash_open[1] == a:
                    splash_open[2] += 1
                if kind == 'MOP':
                    ids = [int(x) for x in p[4:7]]
                    if mop_open and mop_open[0] == r and mop_open[1] == a:
                        mop_open[2] += sum(1 for x in ids if x)
                    else:
                        if mop_open and mop_open[2] == 0 and rteam.get(mop_open[1]) == ourid:
                            cnt[('WASTE', 'mop swing')] += 1
                            example('WASTE', '%s r%d u%d mop swing hit nobody' % (gm, mop_open[0], mop_open[1]))
                        mop_open = [r, a, sum(1 for x in ids if x)]
                if kind == 'XFER' and rteam.get(a) == ourid and int(p[5]) == 0:
                    # not a transfer: the engine overloads TransferAction(location, 0) for a completed resource pattern
                    cnt[('SRP', 'completed')] += 1
                if kind in ACT and rteam.get(a) == ourid:
                    L = recs.get(a)
                    if L and L[-1][0] == r:
                        L[-1][7] += 1
                if kind == 'DMG':
                    hit[int(p[4])].append((r, rtype.get(a, 0)))
                elif kind == 'DIE':
                    v = int(p[4])
                    deaths[v] = (r, a)
                    if v in tower_loc:
                        loc = tower_loc[v]
                        if a == v and rteam.get(v) == ourid:
                            self_kill.append((r, loc, v))
                        tw = tower_at.get(loc)
                        if tw and tw[0] == v:
                            del tower_at[loc]
            elif k == 'DIED':
                # no attributable cause: for a tower this is disintegrate(), i.e. Tower.rebuild blowing itself up
                r = int(p[1]); v = int(p[2])
                deaths.setdefault(v, (r, 0))
                cnt[('DIED', TN.get(rtype.get(v, 0), '?'), 'us' if rteam.get(v) == ourid else 'them')] += 1
                if v in tower_loc:
                    loc = tower_loc[v]
                    if rteam.get(v) == ourid:
                        self_kill.append((r, loc, v))
                    tw = tower_at.get(loc)
                    if tw and tw[0] == v:
                        del tower_at[loc]
            elif k == 'TYPE':
                i = int(p[1]); t = int(p[2]); ty = int(p[3])
                rteam[i] = t; rtype[i] = ty
                if ty <= 3 and len(p) >= 6:
                    loc = (int(p[4]), int(p[5]))
                    tower_at[loc] = [i, t, ty, rnd]
                    tower_loc[i] = loc
                    if t == ourid:
                        built[loc].append(rnd)
            elif k == 'TEAMNAME':
                names[p[2]] = int(p[1])
                if p[2] == team:
                    ourid = int(p[1])
            elif k == 'ROW':
                y = int(p[1])
                if len(p) > 2:
                    for x, c in enumerate(p[2]):
                        if c == 'R':
                            ruins.add((x, y))
            # tower state is needed per turn for STALE: snapshot it into the unit records lazily below
            if k == 'T' or k == 'E':
                pass
        # ---------------------------------------------------------------- per unit analysis
        # tower snapshots: rebuild a timeline of (round, loc) -> owner from the TYPE/DIE order is costly; instead
        # replay the dump once more only for tower lines (cheap: they are few)
        tl = collections.defaultdict(list)      # loc -> list of (from_round, to_round, team, type)
        open_t = {}
        rnd = 0
        for line in open(dump(rp)):
            c = line[:2]
            if c == 'T ':
                rnd = int(line.split(' ', 2)[1])
                if rnd > RMAX:
                    break
                continue
            if c == 'TY':
                p = line.split()
                ty = int(p[3])
                if ty <= 3 and len(p) >= 6:
                    open_t[int(p[1])] = ((int(p[4]), int(p[5])), rnd, int(p[2]), ty)
            elif c == 'E ' and (' DIE ' in line):
                p = line.split()
                v = int(p[4])
                if v in open_t:
                    loc, r0, t, ty = open_t.pop(v)
                    tl[loc].append((r0, int(p[1]), t, ty))
            elif c == 'DI':
                p = line.split()
                v = int(p[2])
                if v in open_t:
                    loc, r0, t, ty = open_t.pop(v)
                    tl[loc].append((r0, int(p[1]), t, ty))
        for v, (loc, r0, t, ty) in open_t.items():
            tl[loc].append((r0, 10 ** 9, t, ty))

        def tower_on(loc, r):
            """(team, type) of the tower standing at loc during round r (for at least one round before), else None"""
            for r0, r1, t, ty in tl.get(loc, ()):
                if r0 < r <= r1:
                    return t, ty
            return None

        # towers of ours with paint, per round: approximate with the T lines' last paint (good enough for STARVE)
        for i, L in recs.items():
            ty = rtype.get(i, 0)
            tn = TN.get(ty, '?')
            # fill whys forward
            cur = None
            for rec in L:
                if rec[6] is None:
                    rec[6] = cur
                else:
                    cur = rec[6]
            n = len(L)
            # BC by task, stage split of heavy turns
            for j in range(n):
                rec = L[j]
                w = rec[6]
                task = w[1] if w else '?'
                turns_task[(tn, task)] += 1
                if rec[5] >= 15000:
                    heavy_task[(tn, task)] += 1
                    bi = rec[8]
                    if bi and len(bi) == 7:
                        d = [bi[1] - bi[0], bi[2] - bi[1], bi[3] - bi[2], bi[4] - bi[3], bi[5] - bi[4], bi[6] - bi[5]]
                        s = stage[tn]
                        for q in range(6):
                            s[q] += d[q]
                        stagen[tn] += 1
            # NOMOVE
            if n >= 20 and all(L[j][1] == L[0][1] and L[j][2] == L[0][2] for j in range(n)):
                cnt[('NOMOVE', tn)] += 1
                example('NOMOVE', '%s r%d u%d %s at %d,%d never moved (%d turns) %s' % (gm, L[0][0], i, tn, L[0][1], L[0][2], n, L[-1][6]))
            # STUCK
            j = 1
            while j < n:
                if (L[j][1], L[j][2]) != (L[j - 1][1], L[j - 1][2]):
                    j += 1
                    continue
                s0 = j - 1
                while j < n and (L[j][1], L[j][2]) == (L[s0][1], L[s0][2]):
                    j += 1
                could = 0; acts = 0
                tasks = collections.Counter()
                for q in range(s0 + 1, j):
                    if L[q - 1][4] < 20 and L[q - 1][3] > 0:
                        could += 1
                        acts += 1 if L[q][7] else 0
                        w = L[q][6]
                        tasks[(w[1], w[3]) if w else ('?', '')] += 1
                if could >= 10:
                    (tk, rs), _ = tasks.most_common(1)[0]
                    kind = 'working' if acts * 5 >= could else 'idle'
                    lvl = '30+' if could >= 30 else '10-29'
                    cnt[('STUCK', lvl, kind, tn, tk)] += 1
                    cnt[('STUCKN', lvl)] += 1
                    if kind == 'idle' and lvl == '30+':
                        cnt[('STUCKMAP', gm)] += 1
                    if kind == 'idle':
                        example('STUCK' + lvl, '%s r%d-%d u%d %s at %d,%d could move %d acted %d: %s|%s' % (
                            gm, L[s0][0], L[j - 1][0], i, tn, L[s0][1], L[s0][2], could, acts, tk, rs))
            # SWAY
            j = 0
            while j + 16 <= n:
                pos = set(); mv = 0
                for q in range(j, j + 16):
                    pos.add((L[q][1], L[q][2]))
                    if q > j and (L[q][1], L[q][2]) != (L[q - 1][1], L[q - 1][2]):
                        mv += 1
                if mv >= 10 and len(pos) <= 3:
                    w = L[j + 8][6]
                    tk = (w[1], w[3]) if w else ('?', '')
                    cnt[('SWAY', tn, tk[0])] += 1
                    example('SWAY', '%s r%d-%d u%d %s tiles %s: %s|%s' % (gm, L[j][0], L[j + 15][0], i, tn, sorted(pos), tk[0], tk[1]))
                    j += 16
                else:
                    j += 1
            # STALE
            run = None
            for j in range(n):
                rec = L[j]
                w = rec[6]
                bad = None
                if w and w[2] is not None:
                    task, tg = w[1], w[2]
                    d2 = (rec[1] - tg[0]) ** 2 + (rec[2] - tg[1]) ** 2
                    if d2 <= 20:
                        tw = tower_on(tg, rec[0])
                        if task == 'tower' and tw is not None:
                            bad = 'tower job, ruin has a %s tower' % ('own' if tw[0] == ourid else 'enemy')
                        elif task == 'refill' and (tw is None or tw[0] != ourid):
                            bad = 'refill, no tower of ours there' if tw is None else 'refill at an enemy tower'
                        elif task == 'attack' and ty != 5 and (tw is None or tw[0] == ourid):
                            bad = 'attack, no enemy tower there'
                        elif task == 'clean' and tw is not None and tw[0] != ourid:
                            bad = 'clean, ruin has an enemy tower'
                if bad:
                    if run and run[1] == bad and run[3] == j - 1:
                        run[3] = j; run[4] += 1
                    else:
                        if run and run[4] >= 3:
                            cnt[('STALE', tn, run[1])] += run[4]
                            cnt[('STALEN', tn, run[1])] += 1
                            example('STALE', '%s r%d-%d u%d %s %s (%s)' % (gm, L[run[2]][0], L[run[3]][0], i, tn, run[1], run[5]))
                        run = [j, bad, j, j, 1, '%s|%s|%s' % (w[1], w[2], w[3])]
            if run and run[4] >= 3:
                cnt[('STALE', tn, run[1])] += run[4]
                cnt[('STALEN', tn, run[1])] += 1
                example('STALE', '%s r%d-%d u%d %s %s (%s)' % (gm, L[run[2]][0], L[run[3]][0], i, tn, run[1], run[5]))
            # NOPROG: runs of the same (task, target)
            j = 0
            while j < n:
                w = L[j][6]
                key = (w[1], w[2]) if w else None
                q = j
                while q + 1 < n and L[q + 1][6] and (L[q + 1][6][1], L[q + 1][6][2]) == key:
                    q += 1
                if key and key[1] is not None and q - j + 1 >= 40:
                    tg = key[1]
                    a0 = q - 19
                    d0 = (L[a0][1] - tg[0]) ** 2 + (L[a0][2] - tg[1]) ** 2
                    acts = sum(1 for z in range(a0, q + 1) if L[z][7])
                    dmin = min((L[z][1] - tg[0]) ** 2 + (L[z][2] - tg[1]) ** 2 for z in range(a0, q + 1))
                    if acts == 0 and dmin >= d0:
                        cnt[('NOPROG', tn, key[0])] += 1
                        example('NOPROG', '%s r%d-%d u%d %s %s|%s|%s at %d,%d d2 %d' % (
                            gm, L[j][0], L[q][0], i, tn, w[1], tg, L[q][6][3], L[q][1], L[q][2], d0))
                j = q + 1
            # STARVE
            if i in deaths and L:
                r, a = deaths[i]
                last = L[-1]
                th = any(rr >= r - 3 and t <= 3 for rr, t in hit[i])
                if not th and last[3] == 0 and r <= RMAX:
                    tasks = collections.Counter((x[6][1] if x[6] else '?') for x in L[-15:])
                    w = last[6]
                    # nearest own tower now standing, and nearest with >= 50 paint (paint from its last T line)
                    best = None; bestp = None
                    for loc, lst in tl.items():
                        for r0, r1, t, tty in lst:
                            if t == ourid and r0 < r <= r1:
                                d2 = (last[1] - loc[0]) ** 2 + (last[2] - loc[1]) ** 2
                                if best is None or d2 < best:
                                    best = d2
                    tgp = None
                    if w and w[1] == 'refill' and w[2] is not None:
                        tw = tower_at.get(w[2])
                    cnt[('STARVE', tn, w[1] if w else '?')] += 1
                    cnt[('STARVEN', tn)] += 1
                    near = '-' if best is None else '%.0f' % (best ** 0.5)
                    cnt[('STARVED', tn, 'near<=4' if best is not None and best <= 16 else ('near5-9' if best is not None and best <= 81 else 'far10+'))] += 1
                    example('STARVE', '%s r%d u%d %s last %s nearest own tower %s tasks %s' % (
                        gm, r, i, tn, '|'.join(str(x) for x in w) if w else '?', near, dict(tasks.most_common(3))))
        # REBUILD
        for r, loc, v in self_kill:
            ok = any(r <= rr <= r + 50 for rr in built.get(loc, ()))
            cnt[('REBUILD', 'ok' if ok else 'fail')] += 1
            if not ok:
                after = [(r0, t, ty) for r0, r1, t, ty in tl.get(loc, ()) if r0 >= r]
                example('REBUILD', '%s r%d tower %d at %s destroyed itself, next tower there: %s' % (gm, r, v, loc, after[:1]))
        # leftover open splash/mop
        if splash_open and splash_open[2] == 0 and rteam.get(splash_open[1]) == ourid:
            cnt[('WASTE', 'splash')] += 1
        if mop_open and mop_open[2] == 0 and rteam.get(mop_open[1]) == ourid:
            cnt[('WASTE', 'mop swing')] += 1

G = max(games, 1)
print('check25 %s  games %d%s' % (team, games, '' if RMAX > 10 ** 8 else '  rounds <= %d' % RMAX))


def show(cls, title):
    rows = sorted(((v, k) for k, v in cnt.items() if k[0] == cls), reverse=True)
    if not rows:
        print('%s: none' % title)
        return
    tot = sum(v for v, k in rows)
    print('%s: %.2f per game' % (title, tot / G))
    for v, k in rows[:12]:
        print('   %6.2f  %s' % (v / G, '  '.join(str(x) for x in k[1:])))


print('\n== EXC'); show('EXC', 'exception turns')
for s in ex['EXC'][:EXN]: print('   e.g.', s)
print('\n== BC  mean / >=15k / >=17.5k per unit-turn')
for ty in (4, 5, 6):
    a = []
    for side in ('us', 'them'):
        nn = max(bcn[(side, ty)], 1)
        a.append('%s %5.1fk %4.1f%% %4.1f%%' % (side, bcsum[(side, ty)] / nn / 1000, 100 * bc15[(side, ty)] / nn, 100 * bcover[(side, ty)] / nn))
    print('   %-8s  %s' % (TN[ty], '   '.join(a)))
print('   heavy (>=15k) turns by type and task: share of that task\'s turns, and its count per game')
rows = sorted(((v, k) for k, v in heavy_task.items()), reverse=True)[:12]
for v, k in rows:
    print('   %-8s %-8s %5.1f%% of %6d turns  %5.1f per game' % (k[0], k[1], 100 * v / turns_task[k], turns_task[k], v / G))
print('   where the bytecodes of heavy turns went (mean per turn): ' + ', '.join(STAGES))
for tn in ('soldier', 'splasher', 'mopper'):
    if stagen[tn]:
        print('   %-8s n %5d  %s' % (tn, stagen[tn], '  '.join('%s %d' % (STAGES[q], stage[tn][q] / stagen[tn]) for q in range(6))))
for cls, title in (('STUCKN', 'STUCK'),):
    pass
print('\n== STUCK on one tile while it could move')
for lvl in ('30+', '10-29'):
    print('  %s turns: %.2f per game' % (lvl, cnt[('STUCKN', lvl)] / G))
    rows = sorted(((v, k) for k, v in cnt.items() if k[0] == 'STUCK' and k[1] == lvl), reverse=True)[:10]
    for v, k in rows:
        print('   %6.2f  %s %s %s' % (v / G, k[2], k[3], k[4]))
    for s in ex['STUCK' + lvl][:EXN]: print('   e.g.', s)
show('STUCKMAP', '  idle 30+ by map')
print('\n== SWAY'); show('SWAY', 'back-and-forth episodes')
for s in ex['SWAY'][:EXN]: print('   e.g.', s)
print('\n== STALE (target in sight but no longer valid): turns per game, then episodes')
show('STALE', 'stale turns'); show('STALEN', 'stale episodes')
for s in ex['STALE'][:EXN * 2]: print('   e.g.', s)
print('\n== NOPROG'); show('NOPROG', 'no-progress episodes')
for s in ex['NOPROG'][:EXN * 2]: print('   e.g.', s)
print('\n== STARVE'); show('STARVEN', 'starved'); show('STARVE', 'by last task'); show('STARVED', 'by distance to the nearest own tower')
for s in ex['STARVE'][:EXN]: print('   e.g.', s)
print('\n== WASTE'); show('WASTE', 'wasted actions')
for s in ex['WASTE'][:EXN]: print('   e.g.', s)
print('\n== SRP'); show('SRP', 'resource patterns completed')
print('\n== DIED (no attributable cause; towers: disintegrate)'); show('DIED', 'per game')
print('\n== REBUILD'); show('REBUILD', 'self-destroyed towers')
for s in ex['REBUILD'][:EXN]: print('   e.g.', s)
print('\n== NOMOVE'); show('NOMOVE', 'units that never moved')
for s in ex['NOMOVE'][:EXN]: print('   e.g.', s)
