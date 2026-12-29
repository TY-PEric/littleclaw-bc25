"""(BC25 rehearsal, economy block 4) defense markings of TEAM: what the marker saw (true): enemy units within r^2 20 of the marker, enemy paint within r^2 20
of the ruin. usage: markd25.py TEAM BATCH"""
import sys, glob, collections, re
team, batch = sys.argv[1], sys.argv[2]
tab = collections.Counter(); tot = collections.Counter()
for rp in sorted(glob.glob('out/%s/*.bc25.dump' % batch)):
    rteam = {}; rtype = {}; us = None; pos = {}; paint = {}
    for line in open(rp):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME':
            if p[2] == team: us = int(p[1])
        elif k == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
        elif k == 'T':
            if int(p[1]) > 300: break
            pos[int(p[2])] = (int(p[3]), int(p[4]))
        elif k == 'E':
            r = int(p[1]); a = int(p[2]); ev = p[3]
            if r > 300: break
            if ev == 'PAINT': paint[(int(p[4]), int(p[5]))] = rteam.get(a)
            elif ev == 'UNPAINT': paint.pop((int(p[4]), int(p[5])), None)
            elif ev == 'DIE': pos.pop(int(p[4]), None)
            elif ev == 'IND' and rteam.get(a) == us:
                m = re.search(r'SOL\|tower\|(\d+),(\d+)\|(re-)?marked tower(\d)', line)
                if not m: continue
                rx, ry, code = int(m.group(1)), int(m.group(2)), m.group(4)
                mx, my = pos.get(a, (rx, ry))
                eu = sum(1 for i, (x, y) in pos.items() if rteam.get(i) not in (None, us) and rtype.get(i, 0) >= 4
                         and (x - mx) ** 2 + (y - my) ** 2 <= 20)
                ep = sum(1 for (x, y), tm in paint.items() if tm != us and tm is not None and (x - rx) ** 2 + (y - ry) ** 2 <= 20)
                ub = '0u' if eu == 0 else ('1u' if eu == 1 else '2u+')
                pb = 'p<4' if ep < 4 else ('p4-9' if ep < 10 else 'p10+')
                tot[code] += 1
                tab[(code, ub, pb)] += 1
print('%s %s: markings by type and what the marker saw (true)' % (team, batch))
for code, name in [('2', 'defense'), ('0', 'paint'), ('1', 'money')]:
    print(' %s %d:' % (name, tot[code]), '  '.join('%s/%s %d' % (ub, pb, tab[(code, ub, pb)]) for ub in ['0u', '1u', '2u+'] for pb in ['p<4', 'p4-9', 'p10+'] if tab[(code, ub, pb)]))
