# exreal25.py (run from the arena folder) TEAM BATCH...: real exceptions = for each unit the highest EX number seen, with the round it first appeared and the WHY then
import sys, glob, re, collections
team = sys.argv[1]
tot = collections.Counter(); rows = []
for bt in sys.argv[2:]:
    for d in sorted(glob.glob('out/%s/*.dump' % bt)):
        mp = d.split('-on-')[1].split('.bc25')[0]
        names = {}; rteam = {}; rtype = {}; best = {}
        for line in open(d):
            if line.startswith('TEAMNAME'):
                p = line.split(); names[p[2]] = int(p[1]); continue
            if line.startswith('TYPE'):
                p = line.split(); rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
            if not line.startswith('E ') or ' IND ' not in line or '|EX' not in line: continue
            p = line.split(None, 4)
            a = int(p[2])
            if rteam.get(a) != names.get(team): continue
            m = re.search(r'\|EX(\d+) (\S+)', p[4])
            if not m: continue
            n = int(m.group(1))
            if n > best.get(a, (0,))[0]: best[a] = (n, int(p[1]), m.group(2), p[4][:70])
        for a, (n, r, err, why) in best.items():
            tot[(rtype.get(a), err)] += 1   # units
            rows.append((bt, mp, a, rtype.get(a), n, r, err, why))
print('units with exceptions by (type, last error):', dict(tot))
for r in rows: print(' ', r)
