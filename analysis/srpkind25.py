"""our completed patterns (IND 'srp done x,y') by kind: grid or off-grid, and the towers of ours within 4 of the centre
(money towers at an offset that breaks their ring or not). usage: srpkind25.py TEAM BATCH [UPTO]"""
import sys, glob, collections, re
team, batch = sys.argv[1], sys.argv[2]
upto = int(sys.argv[3]) if len(sys.argv) > 3 else 300
RING_OK = [[257, 0, 0, 0, 0, 0, 0, 0, 257], [68, 130, 257, 0, 0, 0, 257, 130, 68], [0, 68, 130, 0, 0, 0, 130, 68, 0]]
TN = {1: 0, 2: 1, 3: 2}   # dump type -> ring table index (paint, money, defense)
tab = collections.Counter(); ng = 0
for rp in sorted(glob.glob('out/%s/*.bc25.dump' % batch)):
    ng += 1
    rteam = {}; rtype = {}; loc = {}; us = None; alive = set()
    seen = set()
    for line in open(rp):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME':
            if p[2] == team: us = int(p[1])
        elif k == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3]); loc[i] = (int(p[4]), int(p[5]))
        elif k == 'T':
            r = int(p[1])
            if r > upto: break
            i = int(p[2])
            if rteam.get(i) == us and rtype.get(i) in TN: alive.add(i)
        elif k == 'E':
            r = int(p[1]); ev = p[3]
            if r > upto: break
            if ev == 'DIE': alive.discard(int(p[4]))
            elif ev == 'IND' and rteam.get(int(p[2])) == us and 'srp done' in line:
                m = re.search(r'srp done (\d+),(\d+)', line)
                if not m: continue
                cx, cy = int(m.group(1)), int(m.group(2))
                if (cx, cy, r // 50) in seen: continue
                seen.add((cx, cy, r // 50))
                grid = (cx & 3) == 2 and (cy & 3) == 2
                near = []
                for t in alive:
                    tx, ty = loc[t]
                    ox, oy = cx - tx, cy - ty
                    if max(abs(ox), abs(oy)) > 4: continue
                    ti = TN[rtype[t]]
                    ok = ((RING_OK[ti][oy + 4] >> (ox + 4)) & 1) != 0
                    near.append(('PMD'[ti], ok))
                if not near: kind = 'no tower within 4'
                elif any(t == 'M' and not ok for t, ok in near): kind = 'breaks a money ring'
                elif any(not ok for t, ok in near): kind = 'breaks a paint/defense ring only'
                else: kind = 'near towers, rings kept'
                tab[('grid' if grid else 'off', kind)] += 1
                tab[('all', 'r%d-%d' % (r // 100 * 100 + 1, r // 100 * 100 + 100))] += 1
print('%s %s: %d games, patterns completed r1-%d, per game' % (team, batch, ng, upto))
for g in ['grid', 'off']:
    for kind in ['no tower within 4', 'near towers, rings kept', 'breaks a paint/defense ring only', 'breaks a money ring']:
        print(' %-4s %-34s %5.2f' % (g, kind, tab[(g, kind)] / ng))
print(' by window:', '  '.join('%s %.2f' % (w, tab[('all', w)] / ng) for w in ['r1-100', 'r101-200', 'r201-300']))
