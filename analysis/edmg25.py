# edmg25.py (run from the arena folder) TEAM BATCH...: damage to the enemy's towers on our half (r1-300): by whom, how spread out, and what it cost us
import sys, glob, collections
team = sys.argv[1]; R = 300
TN = {1: 'paint', 2: 'money', 3: 'defense', 4: 'soldier', 5: 'splasher', 6: 'mopper'}
G = 0; agg = collections.Counter(); rows = []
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
        rteam = {}; rtype = {}; et = {}; cur = 0; started = False
        for l in lines:
            p = l.split()
            if not p: continue
            if p[0] == 'T':
                cur = int(p[1])
                if cur > R: break
                continue
            if p[0] == 'TYPE':
                i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
                if started and rtype[i] in (1, 2, 3) and rteam[i] == O:
                    c = (int(p[4]), int(p[5]))
                    if ours(c): et[i] = {'c': c, 'ty': rtype[i], 'built': cur, 'gone': None, 'dmg': collections.Counter(), 'by': set(), 'first': None, 'last': None, 'back': 0, 'rounds': set()}
                continue
            if p[0] == 'DIED':
                i = int(p[2])
                if i in et and et[i]['gone'] is None: et[i]['gone'] = (int(p[1]), 'self')
                continue
            if p[0] != 'E': continue
            started = True
            if len(p) > 5 and p[3] == 'DMG':
                a = int(p[2]); v = int(p[4]); dm = int(p[5])
                if v in et and rteam.get(a) == T:
                    e = et[v]; e['dmg'][TN.get(rtype.get(a))] += dm; e['by'].add(a); e['rounds'].add(cur)
                    if e['first'] is None: e['first'] = cur
                    e['last'] = cur
                elif a in et and rteam.get(v) == T: et[a]['back'] += dm
            elif len(p) > 4 and p[3] == 'DIE':
                v = int(p[4])
                if v in et and et[v]['gone'] is None: et[v]['gone'] = (int(p[1]), 'killed')
        for i, e in et.items():
            hpmax = 2000 if e['ty'] == 3 else 1000
            tot = sum(e['dmg'].values())
            k = 'killed' if e['gone'] and e['gone'][1] == 'killed' else ('self' if e['gone'] else 'alive')
            agg[('towers', k)] += 1
            agg['dmg'] += tot
            for u, v in e['dmg'].items(): agg[('dmg by', u)] += v
            agg['back'] += e['back']
            agg['attackers'] += len(e['by'])
            agg['dmg rounds'] += len(e['rounds'])
            if tot > 0: agg['towers hit'] += 1
            rows.append((mp, e['c'], TN[e['ty']], e['built'], e['gone'], tot, dict(e['dmg']), len(e['by']), len(e['rounds']), e['first'], e['last'], e['back']))
print(G, 'games, enemy towers on our half built by r%d; per game:' % R)
for k, v in sorted(agg.items(), key=str): print('  %-26s %.2f' % (k, v / G))
for r in sorted(rows): print(' ', r)
