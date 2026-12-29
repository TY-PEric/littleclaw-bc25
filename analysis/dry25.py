# dry25.py (run from the arena folder) TEAM BATCH...: our soldier/splasher turns with paint below one attack (soldier 5, splasher 50), by task, per game
import sys, glob, collections
team = sys.argv[1]
cnt = collections.Counter(); tot = collections.Counter(); games = 0; ex = collections.defaultdict(list)
for bt in sys.argv[2:]:
    for d in sorted(glob.glob('out/%s/*.dump' % bt)):
        games += 1
        mp = d.split('-on-')[1].split('.bc25')[0]
        names = {}; rteam = {}; rtype = {}; paint = {}; rnd = {}
        for line in open(d):
            if line[0] == 'T' and line[1] == ' ':
                p = line.split(); a = int(p[2])
                if rteam.get(a) == names.get(team) and rtype.get(a) in (4, 5):
                    paint[a] = int(p[6]); rnd[a] = int(p[1])
                continue
            if line.startswith('TEAMNAME'): p = line.split(); names[p[2]] = int(p[1]); continue
            if line.startswith('TYPE'): p = line.split(); rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
            if line.startswith('E ') and ' IND ' in line:
                p = line.split(None, 4); a = int(p[2])
                if a not in paint or rnd.get(a) != int(p[1]): continue
                ty = rtype[a]; lim = 5 if ty == 4 else 50
                f = p[4].split('|')
                tk = f[1] if len(f) > 1 else '?'
                tot[ty] += 1
                if paint[a] < lim:
                    rs = f[3][:18] if len(f) > 3 else ''
                    cnt[(ty, tk, rs.split(' ')[0])] += 1
                    if len(ex[(ty, tk)]) < 3: ex[(ty, tk)].append((mp, int(p[1]), a, paint[a], f[3][:30] if len(f) > 3 else ''))
print(games, 'games; turns per game with paint below one attack (all turns: soldier %.0f, splasher %.0f)' % (tot[4] / games, tot[5] / games))
for k, v in cnt.most_common(18): print('  %6.1f  %s' % (v / games, k))
for k, v in ex.items(): print(' ', k, v)
