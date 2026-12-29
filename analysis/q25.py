"""q25.py DUMP TEAM QUERY... : quick counts from one game's .dump, for checking each number before it goes into a
viewing list. TEAM is a package name. Queries (rounds inclusive, REGEX is matched against the WHY string):
  count=REGEX@R1-R2         WHY strings of TEAM's units/towers matching REGEX, and the share of unit-turns
  perwin=REGEX@R1-R2@W      the same count per window of W rounds
  died=R1-R2                TEAM's robots (not towers) that died
  maxalive=TYPE@R1-R2       most TEAM units of TYPE alive at once (4 soldier, 5 splasher, 6 mopper) and the round
  zero=TYPE@R1-R2           first round in the range with none of TYPE alive, and whether it stays at none
example: python3 tools/q25.py out/v14_v57/x.bc25.dump lc25f "count=^SOL\\|tower\\|.*going to mark@1-200" died=51-100
"""
# q.py DUMP TEAMNAME CMD...  quick counts for checking the viewing list
import sys, re, collections
d, tn = sys.argv[1], sys.argv[2]
cmds = sys.argv[3:]
names, rteam, rtype = {}, {}, {}
ind = []    # (round, id, string)
died = []   # (round, id)
alive = collections.defaultdict(lambda: collections.Counter())  # round -> Counter(type) for our team
for line in open(d):
    p = line.split()
    if not p: continue
    if p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
    elif p[0] == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
    elif p[0] == 'E' and len(p) > 4 and p[3] == 'DIE': died.append((int(p[1]), int(p[4])))
    elif p[0] == 'T':
        i = int(p[2])
        if rteam.get(i) == names.get(tn): alive[int(p[1])][rtype.get(i)] += 1
    elif p[0] == 'E' and len(p) > 4 and p[3] == 'IND':
        i = int(p[2])
        if rteam.get(i) == names.get(tn):
            ind.append((int(p[1]), i, line.split(' IND ', 1)[1].strip()))
me = names[tn]
for c in cmds:
    k, a = c.split('=', 1)
    if k == 'count':      # count=REGEX@r1-r2
        rx, rg = a.rsplit('@', 1); r1, r2 = map(int, rg.split('-'))
        n = sum(1 for r, i, s in ind if r1 <= r <= r2 and re.search(rx, s))
        tot = sum(1 for r, i, s in ind if r1 <= r <= r2 and rtype.get(i, 0) >= 4)
        print(c, '->', n, 'of', tot, 'unit-turns', '%.1f%%' % (100.0 * n / max(tot, 1)))
    elif k == 'died':     # died=r1-r2
        r1, r2 = map(int, a.split('-'))
        n = sum(1 for r, i in died if r1 <= r <= r2 and rteam.get(i) == me and rtype.get(i, 0) >= 4)
        print(c, '->', n, 'units of ours died')
    elif k == 'maxalive': # maxalive=TYPE@r1-r2
        t, rg = a.split('@'); r1, r2 = map(int, rg.split('-')); t = int(t)
        vals = [(alive[r][t], r) for r in range(r1, r2 + 1) if r in alive]
        print(c, '->', max(vals) if vals else None)
    elif k == 'zero':     # zero=TYPE@r1-r2 : first round in range with 0 alive of TYPE
        t, rg = a.split('@'); r1, r2 = map(int, rg.split('-')); t = int(t)
        z = [r for r in range(r1, r2 + 1) if r in alive and alive[r][t] == 0]
        print(c, '->', z[0] if z else None, '(and stays 0 after?)', all(alive[r][t] == 0 for r in range(z[0], r2 + 1) if r in alive) if z else '')
    elif k == 'perwin':   # perwin=REGEX@r1-r2@W
        rx, rg, w = a.split('@'); r1, r2 = map(int, rg.split('-')); w = int(w)
        out = []
        for s0 in range(r1, r2 + 1, w):
            s1 = min(s0 + w - 1, r2)
            n = sum(1 for r, i, s in ind if s0 <= r <= s1 and re.search(rx, s))
            out.append('r%d-%d:%d' % (s0, s1, n))
        print(c, '->', ' '.join(out))
