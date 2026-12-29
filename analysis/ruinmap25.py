"""Per map: ruins on TEAM's half at round R (start towers excluded), with initial map paint counted:
 ours = TEAM towers there, enem = enemy towers there, then free ruins by state:
 cU clean never seen by TEAM, cS clean seen not worked, cW clean worked;
 oI our paint only, not worked; oW our paint worked;  eI enemy paint, not worked; eW enemy paint worked
 (worked = a TEAM unit's WHY target in the last 5 rounds). Totals per game at the end."""
import sys, glob, collections
sys.path.insert(0, 'tools')
from mech25 import dump
team, bt, R = sys.argv[1], sys.argv[2], int(sys.argv[3])
tot = collections.Counter(); ng = 0; rows = []
for rp in sorted(glob.glob('out/%s/*.bc25' % bt)):
    ng += 1; mp = rp.split('-on-')[1][:-5]
    names = {}; rteam = {}; rtype = {}; ruins = set(); st = collections.defaultdict(list); tile = {}; W = H = 0
    lines = open(dump(rp), encoding='utf-8', errors='replace').read().split('\n')
    for line in lines:
        p = line.split()
        if not p: continue
        if p[0] == 'E': break
        if p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
        elif p[0] == 'MAP': W, H = int(p[2]), int(p[3])
        elif p[0] == 'ROW':
            for x, ch in enumerate(p[2] if len(p) > 2 else ''):
                c = (x, int(p[1]))
                if ch == 'R': ruins.add(c)
                elif ch in 'aA': tile[c] = 1
                elif ch in 'bB': tile[c] = 2
        elif p[0] == 'TYPE' and int(p[3]) in (1, 2, 3): st[int(p[2])].append((int(p[4]), int(p[5])))
    T = names[team]
    def ourhalf(c):
        a = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[T]); b = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[3-T])
        return a < b
    start = set(st[1]) | set(st[2])
    half = [c for c in ruins if ourhalf(c) and c not in start]
    tower = {}; tid = {}; cid = {}
    for t in (1, 2):
        for c in st[t]: tower[c] = t
    seen = set(); target = {}; started = False; done = False
    def snap():
        k = collections.Counter()
        for c in half:
            if c in tower: k['ours' if tower[c] == T else 'enem'] += 1; continue
            own = sum(1 for dx in range(-2, 3) for dy in range(-2, 3) if tile.get((c[0]+dx, c[1]+dy)) == T)
            en = sum(1 for dx in range(-2, 3) for dy in range(-2, 3) if tile.get((c[0]+dx, c[1]+dy)) == 3 - T)
            tg = target.get(c); w = tg is not None and R - tg <= 5
            if en: k['eW' if w else 'eI'] += 1
            elif own: k['oW' if w else 'oI'] += 1
            else: k['cW' if w else ('cS' if c in seen else 'cU')] += 1
        return k
    for line in lines:
        p = line.split()
        if not p: continue
        if p[0] == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
            if started and rtype[i] in (1, 2, 3): c = (int(p[4]), int(p[5])); tower[c] = rteam[i]; tid[i] = c; cid[c] = i
            elif rtype[i] in (1, 2, 3): tid[i] = (int(p[4]), int(p[5])); cid[tid[i]] = i
            continue
        if p[0] == 'DIED':
            c = tid.pop(int(p[2]), None)
            if c and cid.get(c) == int(p[2]): tower.pop(c, None); cid.pop(c, None)
            continue
        if p[0] == 'T':
            r = int(p[1])
            if r > R: done = True; break
            a = int(p[2])
            if rteam.get(a) == T:
                x, y = int(p[3]), int(p[4])
                for c in half:
                    if (c[0]-x)**2 + (c[1]-y)**2 <= 20: seen.add(c)
            continue
        if p[0] != 'E': continue
        started = True; r = int(p[1]); a = int(p[2]); kk = p[3]
        if kk == 'PAINT': tile[(int(p[4]), int(p[5]))] = rteam.get(a)
        elif kk == 'UNPAINT': tile.pop((int(p[4]), int(p[5])), None)
        elif kk == 'DIE':
            c = tid.pop(int(p[4]), None)
            if c and cid.get(c) == int(p[4]): tower.pop(c, None); cid.pop(c, None)
        elif kk == 'IND' and rteam.get(a) == T and rtype.get(a) in (4, 5, 6):
            f = line.split(None, 4)[4].split('|')
            if len(f) > 2 and ',' in f[2] and f[1] in ('tower', 'clean'):
                try:
                    tx, ty = f[2].split(','); target[(int(tx), int(ty))] = r
                except ValueError: pass
    k = snap(); tot.update(k); tot['half'] += len(half)
    rows.append((W * H, mp, len(half), k))
keys = ['ours', 'enem', 'cU', 'cS', 'cW', 'oI', 'oW', 'eI', 'eW']
print('%s %s round %d' % (team, bt, R))
print('%-16s %4s %4s ' % ('map', 'area', 'half') + ' '.join('%4s' % k for k in keys))
for area, mp, n, k in sorted(rows):
    print('%-16s %4d %4d ' % (mp, area, n) + ' '.join('%4d' % k[x] for x in keys))
print('%-16s %4s %4.1f ' % ('per game', '', tot['half'] / ng) + ' '.join('%4.2f' % (tot[x] / ng) for x in keys))
