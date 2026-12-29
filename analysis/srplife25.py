import sys, glob, os, collections
sys.path.insert(0, 'tools')
from mech25 import dump
RP = 28873275
def col(dx, dy): return (RP >> ((dx + 2) * 5 + (dy + 2))) & 1
team = sys.argv[1]
for b in sys.argv[2:]:
    acc = collections.Counter(); n = 0
    for rp in sorted(glob.glob('out/%s/*.bc25' % b)):
        names = {}; rteam = {}; rtype = {}; W = 0; done = []; paints = collections.defaultdict(list); last = 0
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            if p[0] == 'MAP': W = int(p[2])
            elif p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
            elif p[0] == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif p[0] == 'T': last = max(last, int(p[1]))
            elif p[0] == 'E' and len(p) > 5:
                r = int(p[1])
                if p[3] == 'XFER' and p[5] == '0': done.append((r, int(p[2]), int(p[4])))
                elif p[3] == 'PAINT' and len(p) > 6: paints[(int(p[4]), int(p[5]))].append((r, int(p[2]), p[6]))
                elif p[3] == 'UNPAINT': paints[(int(p[4]), int(p[5]))].append((r, int(p[2]), None))
        if team not in names: continue
        me = names[team]
        for r0, a, c in done:
            if rteam.get(a) != me or r0 > 250: continue
            cx, cy = c % W, c // W
            off = (cx % 4, cy % 4) != (2, 2)
            # first change to any of the 25 tiles after completion that breaks it
            brk = None
            for dx in range(-2, 3):
                for dy in range(-2, 3):
                    want = col(dx, dy)
                    for r, actor, s in paints.get((cx + dx, cy + dy), []):
                        if r <= r0: continue
                        ok = s is not None and rteam.get(actor) == me and (1 if s in ('1', 'true', 'True') else 0) == want
                        if not ok:
                            if brk is None or r < brk[0]: brk = (r, 'us' if rteam.get(actor) == me else 'enemy')
                            break
            k = 'off' if off else 'grid'
            acc[(k, 'n')] += 1
            life = (brk[0] if brk else min(last, 300)) - r0
            if brk and brk[0] - r0 < 50: acc[(k, 'died<50 ' + brk[1])] += 1
            elif brk is None or brk[0] - r0 >= 50: acc[(k, 'lived50')] += 1
    for k in ('grid', 'off'):
        nn = acc[(k, 'n')]
        if nn: print('%-6s %-4s patterns done by r250 %3d: paid (50 rounds intact) %3d, broken within 50 by us %3d, by enemy %3d' % (b, k, nn, acc[(k, 'lived50')], acc[(k, 'died<50 us')], acc[(k, 'died<50 enemy')]))
