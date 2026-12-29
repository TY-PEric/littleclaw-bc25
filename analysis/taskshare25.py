# taskshare25.py (run from the arena folder) TEAM R0 R1 BATCH...: share of our soldier/splasher turns by task in rounds R0-R1
import sys, glob, collections
team, R0, R1 = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
c = {4: collections.Counter(), 5: collections.Counter()}
for bt in sys.argv[4:]:
    for d in sorted(glob.glob('out/%s/*.dump' % bt)):
        names = {}; rteam = {}; rtype = {}
        for line in open(d):
            if line.startswith('TEAMNAME'): p = line.split(); names[p[2]] = int(p[1]); continue
            if line.startswith('TYPE'): p = line.split(); rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
            if line.startswith('E ') and ' IND ' in line:
                p = line.split(None, 4); r = int(p[1])
                if r < R0 or r > R1: continue
                a = int(p[2])
                if rteam.get(a) != names.get(team) or rtype.get(a) not in (4, 5): continue
                f = p[4].split('|')
                c[rtype[a]][f[1] if len(f) > 1 else '?'] += 1
for ty in (4, 5):
    n = sum(c[ty].values())
    print({4: 'soldier', 5: 'splasher'}[ty], n, ' '.join('%s %.1f%%' % (k, 100 * v / n) for k, v in c[ty].most_common(9)))
