"""towerjobs25.py REPLAY TEAM : per-ruin tower-job episodes of TEAM soldiers (first/last round, soldier-turns,
who owns the tower and when, top reasons)."""
import sys, collections
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
rp, team = sys.argv[1], sys.argv[2]
names, rteam, rtype, pos = {}, {}, {}, {}
built = {}  # (x,y) -> round tower appeared
ep = collections.defaultdict(list)  # ruin -> list of rounds a soldier of ours had tower job there
reasons = collections.defaultdict(collections.Counter)
for line in open(dump(rp)):
    p = line.split()
    if not p: continue
    if p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
    elif p[0] == 'TYPE':
        rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
        if int(p[3]) <= 3 and len(p) >= 6: built.setdefault((int(p[4]), int(p[5])), None)
    elif p[0] == 'E' and p[3] == 'BUILD':
        tid = int(p[4])
    elif p[0] == 'T':
        i = int(p[2])
        if rtype.get(i, 9) <= 3 and built.get((int(p[3]), int(p[4])), 'x') is None:
            built[(int(p[3]), int(p[4]))] = (int(p[1]), rteam[i])
    elif p[0] == 'E' and p[3] == 'IND':
        i = int(p[2])
        if rteam.get(i) != names[team] or rtype.get(i) != 4: continue
        f = line.split(' IND ', 1)[1].strip().split('|')
        if len(f) >= 4 and f[1] == 'tower' and f[2] != '-':
            x, y = map(int, f[2].split(','))
            ep[(x, y)].append(int(p[1]))
            import re
            reasons[(x, y)][re.sub(r'-?\d+', 'N', f[3].split('|')[0])] += 1
t = names[team]
tot = 0
for r in sorted(ep, key=lambda r: min(ep[r])):
    b = built.get(r)
    who = '-' if not b else ('ours r%d' % b[0] if b[1] == t else 'THEIRS r%d' % b[0])
    tot += len(ep[r])
    print('%s first r%d last r%d soldier-turns %d  tower: %s   %s' % (r, min(ep[r]), max(ep[r]), len(ep[r]), who, dict(reasons[r].most_common(3))))
print('total tower soldier-turns', tot)
