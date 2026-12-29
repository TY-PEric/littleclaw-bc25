"""Owner history of every ruin, rounds 1..R (default 200), per side of the map: the sequence of holders (A = TEAM,
B = other) with the round each tower came and went (enemy kill vs own rebuild-disintegrate). Summaries per game:
how the enemy got each tower it holds on TEAM's half at R, and what happened after TEAM lost a tower on its half."""
import sys, glob, collections
sys.path.insert(0, 'tools')
from mech25 import dump
team, bt = sys.argv[1], sys.argv[2]; R = int(sys.argv[3]) if len(sys.argv) > 3 else 150
acc = collections.Counter(); ng = 0; ex = []
for rp in sorted(glob.glob('out/%s/*.bc25' % bt)):
    ng += 1; mp = rp.split('-on-')[1][:-5]
    names = {}; rteam = {}; rtype = {}; st = collections.defaultdict(list)
    lines = open(dump(rp), encoding='utf-8', errors='replace').read().split('\n')
    for line in lines:
        p = line.split()
        if not p: continue
        if p[0] == 'E': break
        if p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
        elif p[0] == 'TYPE' and int(p[3]) in (1, 2, 3): st[int(p[2])].append((int(p[4]), int(p[5])))
    T = names[team]
    def half(c):
        a = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[T]); b = min((c[0]-x)**2 + (c[1]-y)**2 for x, y in st[3-T])
        return 'A' if a < b else 'B'
    hist = collections.defaultdict(list)   # ruin -> [(round, event)]
    tid = {}; cid = {}
    for line in lines:
        p = line.split()
        if not p: continue
        if p[0] == 'T' and int(p[1]) > R: break
        if p[0] == 'TYPE':
            i = int(p[1]); rteam[i] = int(p[2]); rtype[i] = int(p[3])
            if rtype[i] in (1, 2, 3):
                c = (int(p[4]), int(p[5])); tid[i] = c; cid[c] = i
                hist[c].append((0, '+' + ('A' if rteam[i] == T else 'B')))
            continue
        if p[0] == 'DIED':
            i = int(p[2]); c = tid.get(i)
            if c:
                ev = (int(p[1]), 'self' + ('A' if rteam[i] == T else 'B'))
                h = hist[c]
                if cid.get(c) != i:   # rebuilt in the same round: the new tower's TYPE line came first
                    k = max(j for j in range(len(h)) if h[j][1][0] == '+'); h.insert(k, ev)
                else: h.append(ev)
            continue
        if p[0] == 'E' and len(p) > 4 and p[3] == 'DIE':
            v = int(p[4]); c = tid.get(v)
            if c and rtype.get(v) in (1, 2, 3): hist[c].append((int(p[1]), 'kill' + ('A' if rteam[v] == T else 'B')))
    # fix +events rounds: use the line order (TYPE lines have no round); approximate by the previous event round
    for c, h in hist.items():
        hf = half(c)
        seq = [e for _, e in h]
        # skip start towers' initial '+'
        acc[(hf, 'ruins with towers')] += 1
        kills = [e for e in seq if e.startswith('kill')]
        for i, e in enumerate(seq):
            if e == 'killA':
                nxt = seq[i + 1] if i + 1 < len(seq) else 'free at end'
                acc[(hf, 'ours killed -> ' + nxt)] += 1
            if e == 'killB':
                nxt = seq[i + 1] if i + 1 < len(seq) else 'free at end'
                acc[(hf, 'theirs killed -> ' + nxt)] += 1
        last = seq[-1]
        if last == '+B':
            prior = [e for e in seq[:-1] if e in ('+A', '+B')]
            how = 'first tower there' if not prior else ('after ours' if 'killA' in seq else 'rebuilt theirs')
            acc[(hf, 'theirs at end: ' + how)] += 1
        if last == '+A':
            prior = [e for e in seq[:-1] if e in ('+A', '+B')]
            how = 'first tower there' if not prior else ('after theirs' if 'killB' in seq else 'rebuilt ours')
            acc[(hf, 'ours at end: ' + how)] += 1
print('%s %s up to round %d, per game (A = %s half, B = other half)' % (team, bt, R, team))
for hf in 'AB':
    for k in sorted(k for (h, k) in acc if h == hf):
        print('  %s  %-36s %.2f' % (hf, k, acc[(hf, k)] / ng))
