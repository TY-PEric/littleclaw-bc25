"""agg25.py TEAM BATCH... : add up data-only problem numbers over every replay of the batches (tower-job reasons,
idle soldiers, refill, tower waits, spawns, rich rounds, overruns by unit type, first tower and towers at r100)."""
# agg.py TEAM BATCH... : aggregate data-only problem numbers over the batches' dumps
import sys, os, re, glob, collections
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
team = sys.argv[1]
tot = collections.Counter(); per = []
over_task = collections.Counter()
for b in sys.argv[2:]:
    for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % b)):
        d = dump(rp)
        names, rteam, rtype = {}, {}, {}
        c = collections.Counter()
        task_at = {}
        overs = []
        maxchips = (0, 0); rich = 0; nteam = 0
        first_build = {}
        towers_at = collections.Counter()
        end = None
        for line in open(d):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'END': end = (int(p[1]), int(p[2]), int(p[3]))
            elif k == 'TEAM':
                if int(p[2]) == names.get(team):
                    ch = int(p[3]); nteam += 1
                    if ch > maxchips[0]: maxchips = (ch, int(p[1]))
                    if ch >= 2000: rich += 1
            elif k == 'T':
                r, i = int(p[1]), int(p[2])
                if r == 100 and rtype.get(i, 9) <= 3: towers_at[rteam.get(i)] += 1
                if rteam.get(i) == names.get(team) and rtype.get(i, 0) >= 4 and int(p[9]) >= 17500:
                    overs.append((r, i))
            elif k == 'E':
                r, i, kind = int(p[1]), int(p[2]), p[3]
                if kind == 'BUILD':
                    tm = rteam.get(i)
                    if r > 1: first_build.setdefault(tm, r)
                elif kind == 'SPAWN' and rteam.get(i) == names.get(team):
                    c['spawn%d' % int(p[6])] += 1
                elif kind == 'IND' and rteam.get(i) == names.get(team):
                    s = line.split(' IND ', 1)[1].strip()
                    f = s.split('|')
                    task_at[(r, i)] = f[0] + ' ' + (f[1] if len(f) > 1 else '?')
                    if f[0] == 'SOL':
                        c['sol'] += 1
                        if len(f) > 3 and f[1] == 'tower':
                            c['sol_tower'] += 1
                            if 'enemy' in f[3]: c['sol_tower_enemy'] += 1
                            if f[3].startswith('going to mark') or f[3].startswith('going to re-mark'): c['sol_tower_goto'] += 1
                            if f[3].startswith('wait chips'): c['sol_tower_waitchips'] += 1
                        if len(f) > 3 and f[1] == 'explore' and f[3].startswith('nothing better'): c['sol_idle'] += 1
                    if f[0] in ('SOL', 'SPL', 'MOP'):
                        c['unit'] += 1
                        if len(f) > 1 and f[1] == 'refill': c['refill'] += 1
                    if f[0] == 'TWR':
                        c['twr'] += 1
                        if len(f) > 3 and f[1] == 'wait' and f[3].startswith('paint'): c['twr_waitpaint'] += 1
                        if len(f) > 3 and f[1] == 'wait' and f[3].startswith('chips'): c['twr_waitchips'] += 1
                        if len(f) > 1 and f[1] == 'spawn': c['twr_spawn'] += 1
        me = names[team]
        for o in overs: over_task[{4: 'soldier', 5: 'splasher', 6: 'mopper'}.get(rtype.get(o[1]), '?') + ' ' + ('big' if os.path.basename(rp).find('DefaultHuge') >= 0 else 'other')] += 1
        res = ('W' if end[0] == me else 'L') + {0: 'R', 1: 'P', 2: 'K'}.get(end[1], 'T')
        c['games'] += 1; c['wins'] += res[0] == 'W'; c['K'] += res == 'LK'
        c['rich_rounds'] += rich; c['team_rounds'] += nteam
        c['over'] += len(overs)
        them = 3 - me
        per.append((os.path.basename(rp)[:60], res, end[2], first_build.get(me), first_build.get(them), towers_at[me], towers_at[them], maxchips))
        tot.update(c)
t = tot
print('games', t['games'], 'wins', t['wins'], 'lost by all-destroyed', t['K'])
print('soldier-turns %d; tower job %d (%.0f%%); of tower job: enemy paint in reason %d (%.0f%%), going to mark %d (%.0f%%), wait chips %d (%.0f%%)' % (
    t['sol'], t['sol_tower'], 100.0 * t['sol_tower'] / t['sol'], t['sol_tower_enemy'], 100.0 * t['sol_tower_enemy'] / t['sol_tower'],
    t['sol_tower_goto'], 100.0 * t['sol_tower_goto'] / t['sol_tower'], t['sol_tower_waitchips'], 100.0 * t['sol_tower_waitchips'] / t['sol_tower']))
print('soldier "explore: nothing better" %d (%.0f%% of soldier-turns)' % (t['sol_idle'], 100.0 * t['sol_idle'] / t['sol']))
print('unit-turns %d, refill %.0f%%' % (t['unit'], 100.0 * t['refill'] / t['unit']))
print('tower-turns %d: wait paint %.0f%%, wait chips %.0f%%, spawn %.0f%%' % (t['twr'], 100.0 * t['twr_waitpaint'] / t['twr'], 100.0 * t['twr_waitchips'] / t['twr'], 100.0 * t['twr_spawn'] / t['twr']))
print('spawned soldiers/splashers/moppers per game: %.1f / %.1f / %.1f' % (t['spawn4'] / t['games'], t['spawn5'] / t['games'], t['spawn6'] / t['games']))
print('rounds with chips >= 2000: %.0f%%' % (100.0 * t['rich_rounds'] / t['team_rounds']))
print('unit overrun turns %d by task:' % t['over'], over_task.most_common(8))
fb = [x for x in per]
import statistics
def med(v): v = [a for a in v if a is not None]; return statistics.median(v) if v else None
print('median first new tower round: ours %s, theirs %s; median towers at r100: ours %s, theirs %s' % (
    med([x[3] for x in per]), med([x[4] for x in per]), med([x[5] for x in per]), med([x[6] for x in per])))
