"""(BC25 rehearsal, economy block 4) context of each new tower at build (enemy units and enemy paint within r^2 20 of it) and whether the enemy destroyed
it within 100 rounds. usage: towerctx25.py TEAM BATCH [UPTO]"""
import sys, glob, collections
team, batch = sys.argv[1], sys.argv[2]
upto = int(sys.argv[3]) if len(sys.argv) > 3 else 300
TN = {1: 'P', 2: 'M', 3: 'D'}
rows = []
for rp in sorted(glob.glob('out/%s/*.bc25.dump' % batch)):
    rteam = {}; rtype = {}; loc = {}; us = None; W = H = 0; sym = 0
    pos = {}            # id -> (x, y) as of the latest T line
    paint = {}          # (x, y) -> team
    pending = []        # (round, towerId) built this round, evaluated at the first T line of the next round
    died = {}; killer = {}
    built = []
    cur = 0
    def evaluate():
        for (r, t) in pending:
            if t not in loc: continue
            tx, ty = loc[t]
            eu = sum(1 for i, (x, y) in pos.items() if rteam.get(i) not in (None, us) and rtype.get(i, 0) >= 4
                     and (x - tx) ** 2 + (y - ty) ** 2 <= 20)
            ep = sum(1 for (x, y), tm in paint.items() if tm != us and (x - tx) ** 2 + (y - ty) ** 2 <= 20)
            if sym == 0: f = ((W - 1 - 2 * tx) ** 2 + (H - 1 - 2 * ty) ** 2) ** 0.5 / ((W - 1) ** 2 + (H - 1) ** 2) ** 0.5
            elif sym == 1: f = abs(H - 1 - 2 * ty) / (H - 1)
            else: f = abs(W - 1 - 2 * tx) / (W - 1)
            built.append((r, t, eu, ep, f))
        pending.clear()
    for line in open(rp):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'MAP':
            W, H, sym = int(p[2]), int(p[3]), int(p[4])
        elif k == 'TEAMNAME':
            if p[2] == team: us = int(p[1])
        elif k == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3]); loc[i] = (int(p[4]), int(p[5]))
        elif k == 'T':
            r = int(p[1])
            if r != cur:
                cur = r
                if pending: evaluate()
            if r > upto + 100: break
            pos[int(p[2])] = (int(p[3]), int(p[4]))
        elif k == 'E':
            r = int(p[1]); a = int(p[2]); ev = p[3]
            if ev == 'PAINT':
                paint[(int(p[4]), int(p[5]))] = rteam.get(a)
            elif ev == 'UNPAINT':
                paint.pop((int(p[4]), int(p[5])), None)
            elif ev == 'BUILD':
                if r <= upto: pending.append((r, int(p[4])))
            elif ev == 'DIE':
                t = int(p[4]); died[t] = r; killer[t] = a
                pos.pop(t, None)
    for (r, t, eu, ep, f) in built:
        if rteam.get(t) != us or rtype.get(t) not in TN: continue
        lost = t in died and died[t] - r <= 100 and killer[t] != t and rteam.get(killer[t]) != us
        rows.append((TN[rtype[t]], eu, ep, lost, f))
def band(eu, ep):
    if eu >= 2: return '2+ units'
    if ep >= 10: return '10+ paint'
    if eu == 1: return '1 unit'
    if ep >= 4: return '4-9 paint'
    return 'quiet'
print('%s %s: towers built r2-%d by context at build (enemy within r^2 20), lost = destroyed by the enemy within 100' % (team, batch, upto))
for b in ['quiet', '4-9 paint', '1 unit', '10+ paint', '2+ units']:
    line = ' %-10s' % b
    for ty in 'PMD':
        sel = [x for x in rows if x[0] == ty and band(x[1], x[2]) == b]
        line += '   %s %3d lost %3d' % (ty, len(sel), sum(1 for x in sel if x[3]))
    print(line)

print(' by front measure f = |P - mirror(P)| / max (true symmetry), all contexts:')
for lo, hi in [(0, .2), (.2, .4), (.4, .6), (.6, 1.01)]:
    line = ' f %.1f-%.1f ' % (lo, min(hi, 1))
    for ty in 'PMD':
        sel = [x for x in rows if x[0] == ty and lo <= x[4] < hi]
        line += '   %s %3d lost %3d' % (ty, len(sel), sum(1 for x in sel if x[3]))
    print(line)
print(' quiet only:')
for lo, hi in [(0, .4), (.4, 1.01)]:
    line = ' f %.1f-%.1f ' % (lo, min(hi, 1))
    for ty in 'PMD':
        sel = [x for x in rows if x[0] == ty and lo <= x[4] < hi and band(x[1], x[2]) == 'quiet']
        line += '   %s %3d lost %3d' % (ty, len(sel), sum(1 for x in sel if x[3]))
    print(line)
