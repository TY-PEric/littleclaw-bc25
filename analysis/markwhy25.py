"""(BC25 rehearsal, economy block 4) each tower marking of TEAM (IND 'marked towerN'): true standing towers then, and the choice.
usage: markwhy25.py TEAM BATCH"""
import sys, glob, collections, re
team, batch = sys.argv[1], sys.argv[2]
TN = {1: 'P', 2: 'M', 3: 'D'}
CODE = {'0': 'P', '1': 'M', '2': 'D'}
tab = collections.Counter()
for rp in sorted(glob.glob('out/%s/*.bc25.dump' % batch)):
    rteam = {}; rtype = {}; us = None
    standing = {}
    for line in open(rp):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME':
            if p[2] == team: us = int(p[1])
        elif k == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
        elif k == 'T':
            r = int(p[1])
            if r > 300: break
            i = int(p[2])
            if rteam.get(i) == us and rtype.get(i) in TN and i not in standing: standing[i] = TN[rtype[i]]
        elif k == 'E':
            r = int(p[1]); ev = p[3]
            if r > 300: break
            if ev == 'DIE': standing.pop(int(p[4]), None)
            elif ev == 'IND' and rteam.get(int(p[2])) == us:
                m = re.search(r'\|(re-)?marked tower(\d)', line)
                if not m: continue
                c = collections.Counter(standing.values())
                n = len(standing)
                rule = 'n>=6 & 3P<2M' if n >= 6 and 3 * c['P'] < 2 * c['M'] else ('n<6' if n < 6 else '3P>=2M')
                tab[(rule, CODE[m.group(2)])] += 1
print('%s %s: tower markings by the true standing counts then -> type marked' % (team, batch))
for rule in ['n<6', 'n>=6 & 3P<2M', '3P>=2M']:
    print(' %-14s P %3d  M %3d  D %3d' % (rule, tab[(rule, 'P')], tab[(rule, 'M')], tab[(rule, 'D')]))
