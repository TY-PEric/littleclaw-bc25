# afterkill25.py (run from the arena folder) TEAM BATCH... : enemy towers on our half that we killed (r1-300): who built next on that ruin, and when
import sys, glob, collections, statistics
team = sys.argv[1]; R = 400
out = collections.Counter(); waits = collections.defaultdict(list); G = 0; rows = []
for bt in sys.argv[2:]:
    for d in sorted(glob.glob('out/%s/*.dump' % bt)):
        G += 1; mp = d.split('-on-')[1].split('.bc25')[0]
        lines = open(d).read().split('\n')
        names = {}; st = {1: [], 2: []}
        for l in lines:
            p = l.split()
            if not p: continue
            if p[0] == 'E': break
            if p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
            elif p[0] == 'TYPE' and int(p[3]) in (1, 2, 3): st[int(p[2])].append((int(p[4]), int(p[5])))
        T = names[team]; O = 3 - T
        def ours(c):
            a = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[T]); b = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[O])
            return a < b
        rteam = {}; rtype = {}; loc = {}; cur = 0; started = False
        killed = []   # (round, c)
        builds = collections.defaultdict(list)  # c -> [(round, team)]
        last = 0
        for l in lines:
            p = l.split()
            if not p: continue
            if p[0] == 'T':
                cur = int(p[1]); last = cur
                continue
            if p[0] == 'TYPE':
                i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3]); c = (int(p[4]), int(p[5])); loc[i] = c
                if started and rtype[i] in (1, 2, 3): builds[c].append((cur, rteam[i]))
                continue
            if p[0] != 'E': continue
            started = True
            if len(p) > 4 and p[3] == 'DIE':
                v = int(p[4])
                if rtype.get(v) in (1, 2, 3) and rteam.get(v) == O and ours(loc[v]) and cur <= 300:
                    killed.append((cur, loc[v]))
        for (r, c) in killed:
            nxt = [(rr, tt) for rr, tt in builds[c] if rr >= r]
            if not nxt:
                k = 'free to end' ; w = last - r
            else:
                rr, tt = nxt[0]; k = 'we built' if tt == T else 'they rebuilt'; w = rr - r
            out[k] += 1; waits[k].append(w)
            rows.append((mp, c, r, k, w))
print(G, 'games; enemy towers on our half killed by r300: %d (%.2f a game)' % (len(rows), len(rows) / G))
for k in out: print('  %-14s %2d  rounds after the kill: median %s  %s' % (k, out[k], statistics.median(waits[k]), sorted(waits[k])))
for r in rows: print(' ', r)
