#!/usr/bin/env python3
"""Little Claw test arena for Battlecode 2025 (Chromatic Conflict): headless games with the engine jar, no gradle.

Ported 2026-12-26 from the BC26 arena (local_arena/arena.py + the single-side changes of side1/mkside.py) for the
BC25 rehearsal. Same commands, same results.txt format, so the BC26 habits and scripts carry over.

Run from this folder:
  python3 arena.py check                                 java / javac / cores / memory / default parallel jobs
  python3 arena.py build PKG [PKG ...]                   compile src/PKG into classes/  (build all = every folder in src/)
  python3 arena.py match A B MAP [OUTDIR]                one game, A plays team A
  python3 arena.py batch OURS THEIRS NAME SET [-j N]     games of SET -> out/NAME/results.txt (+ .bc25 replays)
                                                         a map written MAP:A or MAP:B is played on that side only
                                                         (OURS is team A in MAP:A); a bare MAP is played both ways
  python3 arena.py summary NAME OURS                     wins by map tag
  python3 arena.py queue [-j N]                          run queue.txt lines "OURS THEIRS NAME SET" not yet in queue_done.txt
  python3 arena.py draw SETNAME N|all [--seed S] [--not X,Y] [--other X,Y] [--both]
                                                         N random maps stratified by size, walls and close (rush) tags:
                                                         each class gets its share of the pool (at least 2), the draw is
                                                         uniform among draws meeting every quota; one side each, A and B
                                                         half each -> sets/SETNAME.txt. --not leaves out the maps of sets
                                                         X,Y; --other plays the other side of maps sets X,Y played on one
                                                         side (for the final test); --both keeps both sides
  python3 arena.py save SETNAME MAP,MAP:B,...            hand-picked maps -> sets/SETNAME.txt (bare MAP = both sides)
  python3 arena.py sets                                  list the saved sets
  python3 arena.py compare NEW OURS_NEW OLD OURS_OLD     two batches on the same games: flips, and is it more than noise
  python3 arena.py cache                                 how many games the result cache holds

SET is ALL (every built-in map), the name of a saved set in sets/, or a comma separated list of maps (MAP or MAP:A / MAP:B).
A results.txt line is: teamA teamB map winner(A/B/?) round reason
Result cache: the engine is deterministic, so a game is decided by the engine jar, the map, the code of team A and the code
of team B (package name blanked out). A hit reuses the old result instead of starting a JVM. ARENA_NOCACHE=1 forces real runs.
maptags.txt (made by tools/MapInfo25.java + tools/mktags.py) gives each map its tags: size S/M/L and symmetry.
"""
import os, sys, re, glob, subprocess, concurrent.futures, platform, shutil, time, random, math, hashlib, threading

HERE = os.path.dirname(os.path.abspath(__file__))
ENGINE = os.path.join(HERE, 'engine', 'battlecode25-java-3.1.0.jar')
CLASSES = os.path.join(HERE, 'classes')
XMX = os.environ.get('ARENA_XMX', '1200m')
EXTRA_JVM = [x for x in os.environ.get('ARENA_JVM', '').split() if x]
# classes put ahead of the engine jar on the classpath (engine speed patches); empty = official jar only
# Fast engine (default): patched engine classes ahead of the jar plus JVM flags that do not change any game.
# Checked with fastcheck.py: replays byte-identical to the official engine. ARENA_STOCK=1 runs the official engine as shipped.
STOCK = os.environ.get('ARENA_STOCK', '') == '1'
_FASTDIR = os.path.join(HERE, 'fasteng')
CP_PREPEND = '' if STOCK else os.environ.get('ARENA_FASTENG', _FASTDIR if os.path.isdir(_FASTDIR) else '')
FAST_JVM = [] if STOCK else os.environ.get('ARENA_FASTJVM', '-XX:+UnlockDiagnosticVMOptions -XX:-BytecodeVerificationRemote').split()
CACHE_DIR = os.path.join(HERE, 'cache')
CACHE_FILE = os.path.join(CACHE_DIR, 'results.tsv')
NOCACHE = os.environ.get('ARENA_NOCACHE', '') not in ('', '0')
SHOW_INDICATORS = os.environ.get('ARENA_INDICATORS', '1') not in ('', '0')   # WHY strings live in the replay
_cache = None
_cache_hits = [0, 0]   # hits, real runs in this process
_cache_lock = threading.Lock()
_md5_memo = {}

BUILTIN = ('AlarmClock Barcode BatSignal Brat Bread Bunny BunnyGame Castle CastleDefense Circuit Crab DefaultHuge DefaultLarge '
           'DefaultMedium DefaultSmall Dominoes DonkeyKong Filter Flower Fossil FourCorners Gears HungerGames Jail Justice Leaf '
           'Mirage Money MoneyTower Oasis Paintball Parking_lot Piglets2 PlumberGame Portal Racetrack Restart Rose SMILE SaltyPepper '
           'SandyBeach Snowglobe Snowman TargetPractice Terminal TheBest Thirds UglySweater UnderTheSea box boxofchocolates catface '
           'defensetower fix galaxy gardenworld giver gridworld headphones leavemealone lighthouse maze memstore mit quack rain roads '
           'sayhi shell sierpinski starburst sunrise walalilongla windmill yearofthesnake').split()
SETS = {'ALL': ' '.join(BUILTIN), 'SMOKE': 'DefaultSmall DefaultMedium'}


def file_md5(path):
    if path not in _md5_memo:
        h = hashlib.md5()
        with open(path, 'rb') as f:
            for chunk in iter(lambda: f.read(1 << 20), b''): h.update(chunk)
        _md5_memo[path] = h.hexdigest()
    return _md5_memo[path]


_code_memo = {}


def java_files(pkg):
    out = []
    for root, _, files in os.walk(os.path.join(HERE, 'src', pkg)):
        out += [os.path.join(root, f) for f in files if f.endswith('.java')]
    return out


def code_hash_src(pkg):
    files = sorted(java_files(pkg))
    if not files: return None
    h = hashlib.md5()
    for fp in files:
        t = open(fp, encoding='utf-8', errors='replace').read()
        t = re.sub(r'\b' + re.escape(pkg) + r'\b', '@PKG@', t)
        h.update(os.path.relpath(fp, os.path.join(HERE, 'src', pkg)).replace('\\', '/').encode()); h.update(t.encode('utf-8'))
    return h.hexdigest()


def code_hash(pkg):
    """build() stores the hash in classes/PKG.codehash so the key follows what was compiled, not later edits to src/."""
    if pkg not in _code_memo:
        stored = os.path.join(CLASSES, pkg + '.codehash')
        _code_memo[pkg] = open(stored, encoding='utf-8').read().strip() if os.path.exists(stored) else code_hash_src(pkg)
    return _code_memo[pkg]


def map_key(m):
    f = os.path.join(HERE, 'maps', m + '.map25')
    return file_md5(f) if os.path.exists(f) else 'builtin:' + m


def game_key(a, b, m):
    ca, cb = code_hash(a), code_hash(b)
    if not ca or not cb: return None
    ek = file_md5(ENGINE)
    if CP_PREPEND and os.path.abspath(CP_PREPEND) != _FASTDIR:   # a rule-changing engine (naveng): its own results
        ek += '|' + os.path.basename(os.path.abspath(CP_PREPEND)) + ('|B' if a.startswith('v57') else '|A')
    return hashlib.md5(('%s|%s|%s|%s|%d' % (ek, map_key(m), ca, cb, SHOW_INDICATORS)).encode()).hexdigest()


def load_cache():
    global _cache
    if _cache is None:
        c = {}
        if os.path.exists(CACHE_FILE):
            for l in open(CACHE_FILE, encoding='utf-8'):
                p = l.rstrip('\n').split('\t')
                if len(p) >= 8 and p[4] in ('A', 'B'): c[p[0]] = p
        _cache = c
    return _cache


def cache_put(key, a, b, m, w, rnd, why, replay):
    with _cache_lock:
        c = load_cache()
        if key in c: return
        row = [key, a, b, m, w, rnd, why, replay, time.strftime('%Y-%m-%d %H:%M')]
        c[key] = row
        os.makedirs(CACHE_DIR, exist_ok=True)
        with open(CACHE_FILE, 'a', encoding='utf-8') as f: f.write('\t'.join(row) + '\n')


PER_GAME_GB = 1.0


def mem_info():
    """(total GB, available physical GB, available commit GB or None)"""
    try:
        if platform.system() == 'Windows':
            import ctypes
            class MS(ctypes.Structure):
                _fields_ = [('dwLength', ctypes.c_ulong), ('dwMemoryLoad', ctypes.c_ulong), ('ullTotalPhys', ctypes.c_ulonglong),
                            ('ullAvailPhys', ctypes.c_ulonglong), ('ullTotalPageFile', ctypes.c_ulonglong), ('ullAvailPageFile', ctypes.c_ulonglong),
                            ('ullTotalVirtual', ctypes.c_ulonglong), ('ullAvailVirtual', ctypes.c_ulonglong), ('ullAvailExtendedVirtual', ctypes.c_ulonglong)]
            m = MS(); m.dwLength = ctypes.sizeof(MS)
            ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(m))
            g = 2 ** 30
            return m.ullTotalPhys / g, m.ullAvailPhys / g, m.ullAvailPageFile / g
        info = {}
        for line in open('/proc/meminfo'):
            k, v = line.split(':', 1); info[k] = int(v.split()[0]) / 2 ** 20
        return info['MemTotal'], info.get('MemAvailable', info.get('MemFree', 4.0)), None
    except Exception:
        return 8.0, 4.0, None


def default_jobs():
    cpu = os.cpu_count() or 2
    total, avail, commit = mem_info()
    free = min(avail, commit) if commit is not None else avail
    by_mem = int((free - 0.5) // PER_GAME_GB)
    return max(1, min(cpu - 1, by_mem))


def playing():
    """packages of the batches that are running now (a batch touches its file after every game; older than an hour = it died)"""
    d = os.path.join(HERE, 'out', '_playing'); got = {}
    for f in (os.listdir(d) if os.path.isdir(d) else ()):
        p = os.path.join(d, f)
        try:
            if time.time() - os.path.getmtime(p) < 3600:
                for x in open(p, encoding='utf-8').read().split(): got[x] = f[:-4]
        except OSError: pass
    return got


def build(pkgs):
    if pkgs == ['all']:
        pkgs = sorted(d for d in os.listdir(os.path.join(HERE, 'src')) if os.path.isdir(os.path.join(HERE, 'src', d)))
    os.makedirs(CLASSES, exist_ok=True)
    ok = True
    for p in pkgs:
        files = java_files(p)
        if not files:
            print('no sources for', p); ok = False; continue
        stored = os.path.join(CLASSES, p + '.codehash')
        whole = all(os.path.exists(os.path.join(CLASSES, os.path.relpath(x, os.path.join(HERE, 'src'))[:-5] + '.class')) for x in files)
        if (whole and not os.environ.get('ARENA_REBUILD') and os.path.exists(stored)
                and open(stored, encoding='utf-8').read().strip() == code_hash_src(p)):
            print('%-28s ok (up to date)' % p); continue
        if p in playing():
            print('%-28s FAILED: batch %s is playing it now; copy it to a new name instead' % (p, playing()[p])); ok = False; continue
        argfile = os.path.join(HERE, 'out', '_javac_%s.txt' % p)
        os.makedirs(os.path.dirname(argfile), exist_ok=True)
        with open(argfile, 'w', encoding='utf-8') as f:
            f.write('\n'.join('"%s"' % x.replace('\\', '/') for x in files))
        shutil.rmtree(os.path.join(CLASSES, p), ignore_errors=True)   # no stale classes from an older build
        # javac prints notes in the OS locale (GBK on Chinese Windows): decode leniently so a note can't crash the build
        r = subprocess.run(['javac', '-J-Xmx2g', '-encoding', 'UTF-8', '-nowarn', '-cp', ENGINE, '-d', CLASSES, '@' + argfile],
                           capture_output=True, text=True, encoding='utf-8', errors='replace')
        errs = [l for l in (r.stdout + r.stderr).splitlines() if 'error' in l.lower()]
        print('%-28s %s' % (p, 'ok' if r.returncode == 0 else 'FAILED'))
        stored = os.path.join(CLASSES, p + '.codehash')
        if r.returncode != 0:
            ok = False; print('\n'.join(errs[:20]))
            if os.path.exists(stored): os.remove(stored)
        else:
            with open(stored, 'w', encoding='utf-8') as f: f.write(code_hash_src(p) + '\n')
            _code_memo.pop(p, None)
    return ok


def jvm_cmd(a, b, m, save_file):
    return (['java', '-Xmx' + XMX, '-XX:+UseSerialGC'] + FAST_JVM + EXTRA_JVM +
            ['--add-opens=java.base/jdk.internal.misc=ALL-UNNAMED', '--add-opens=java.base/jdk.internal.math=ALL-UNNAMED',
             '--add-opens=java.base/jdk.internal.util=ALL-UNNAMED', '--add-opens=java.base/jdk.internal.access=ALL-UNNAMED',
             '--add-opens=java.base/sun.security.action=ALL-UNNAMED',
             '-Dbc.server.wait-for-client=false', '-Dbc.server.mode=headless', '-Dbc.server.map-path=maps',
             '-Dbc.server.robot-player-to-system-out=false', '-Dbc.server.debug=false', '-Dbc.engine.debug-methods=false',
             '-Dbc.engine.enable-profiler=false', '-Dbc.engine.show-indicators=' + ('true' if SHOW_INDICATORS else 'false'),
             '-Dbc.server.websocket=false',
             '-Dbc.game.team-a=' + a, '-Dbc.game.team-b=' + b,
             '-Dbc.game.team-a.url=classes', '-Dbc.game.team-b.url=classes',
             '-Dbc.game.team-a.package=' + a, '-Dbc.game.team-b.package=' + b,
             '-Dbc.game.maps=' + m, '-Dbc.server.validate-maps=false', '-Dbc.server.alternate-order=false',
             '-Dbc.server.save-file=' + save_file,
             '-cp', (CP_PREPEND + os.pathsep + ENGINE) if CP_PREPEND else ENGINE, 'battlecode.server.Main', '-c=-'])


def match(a, b, m, outdir):
    os.makedirs(outdir, exist_ok=True)
    base = os.path.join(outdir, '%s-vs-%s-on-%s' % (a, b, m))
    key = None if NOCACHE else game_key(a, b, m)
    if key:
        hit = load_cache().get(key)
        if hit:
            _, ca, cb, _, w, rnd, why, replay = hit[:8]
            src = os.path.join(HERE, replay) if replay else ''
            note = 'CACHED: same code, map and sides as %s vs %s (%s)' % (ca, cb, replay or 'no replay kept')
            if src and os.path.exists(src) and os.path.abspath(src) != os.path.abspath(base + '.bc25'):
                shutil.copyfile(src, base + '.bc25')
                if (ca, cb) != (a, b): note += '; the replay still names the teams %s and %s' % (ca, cb)
            with open(base + '.log', 'w', encoding='utf-8') as log: log.write(note + '\n')
            with _cache_lock: _cache_hits[0] += 1
            return '%s %s %s %s %s %s' % (a, b, m, w, rnd, why)
    t0 = time.time()
    with open(base + '.log', 'w', encoding='utf-8', errors='replace') as log:
        subprocess.run(jvm_cmd(a, b, m, base + '.bc25'), cwd=HERE, stdout=log, stderr=subprocess.STDOUT)
    secs = time.time() - t0
    lines = open(base + '.log', encoding='utf-8', errors='replace').read().splitlines()
    w, rnd, why = '?', '?', ''
    if any(s in l for l in lines for s in NOT_LOADED):   # a team without code forfeits in round 1 or 2: no result
        lines = []; why = 'a team could not be loaded'
    for i, l in enumerate(lines):
        mm = re.search(r'\((A|B)\) wins \(round (\d+)\)', l)
        if mm:
            w, rnd = mm.group(1), mm.group(2)
            for l2 in lines[i + 1:i + 4]:
                if 'reason' in l2.lower():
                    why = re.sub(r'.*[Rr]eason: ?', '', l2).strip(); break
            break
    with open(base + '.log', 'a', encoding='utf-8') as log: log.write('ARENA wall seconds %.1f\n' % secs)
    with _cache_lock: _cache_hits[1] += 1
    if key and w in ('A', 'B'):
        cache_put(key, a, b, m, w, rnd, why, os.path.relpath(base + '.bc25', HERE).replace('\\', '/'))
    return '%s %s %s %s %s %s' % (a, b, m, w, rnd, why)


SETDIR = os.path.join(HERE, 'sets')
SIZE_TAGS = ('S', 'M', 'L')


def set_file(name):
    return os.path.join(SETDIR, name + '.txt')


def maps_of(s):
    """list of (map, side) with side in 'A', 'B' or '' (both)"""
    if s in SETS:
        items = SETS[s].split()
    elif re.fullmatch(r'[A-Za-z0-9_\-]+', s) and os.path.exists(set_file(s)):
        items = []
        for l in open(set_file(s), encoding='utf-8'):
            p = l.split()
            if not p or l.startswith('#'): continue
            side = p[2] if len(p) > 2 and p[2] in ('A', 'B') else ''
            items.append(p[0] + (':' + side if side else ''))
    else:
        items = [x for x in s.split(',') if x]
    out = []
    for it in items:
        m, _, side = it.partition(':')
        out.append((m, side if side in ('A', 'B') else ''))
    return out


def map_tags():
    """map -> dict(size=S/M/L, sym=..., area=...) from maptags.txt"""
    mt = {}
    f = os.path.join(HERE, 'maptags.txt')
    if os.path.exists(f):
        for l in open(f, encoding='utf-8'):
            if l.startswith('#'): continue
            p = l.split()
            if len(p) >= 3: mt[p[0]] = {'size': p[1], 'sym': p[2], 'rest': p[3:]}
    return mt


def tag_of(m, mt):
    return mt.get(m, {}).get('size', '?')


def check_set_name(name):
    if name in SETS or not re.fullmatch(r'[A-Za-z0-9_\-]+', name):
        raise SystemExit('a set name is letters, digits, _ or -, and not one of ' + ' '.join(SETS))
    if os.path.exists(set_file(name)):
        raise SystemExit('sets/%s.txt already exists. Every version of a round must run on the same maps, '
                         'so a new draw needs a new name (or delete the old file first).' % name)


def write_set(name, header, items, mt):
    os.makedirs(SETDIR, exist_ok=True)
    with open(set_file(name), 'w', encoding='utf-8') as f:
        for h in header: f.write('# ' + h + '\n')
        for m, side in items: f.write('%s %s %s\n' % (m, tag_of(m, mt), side or 'both'))
    n = sum(1 if side else 2 for _, side in items)
    print('sets/%s.txt: %d maps = %d games' % (name, len(items), n))
    for t in SIZE_TAGS + ('?',):
        ms = ['%s%s' % (m, ':' + s if s else '') for m, s in items if tag_of(m, mt) == t]
        if ms: print('  %-2s %s' % (t, ' '.join(ms)))


# draw stratifies on these tag columns of maptags.txt: size S/M/L, walls low/mid/high, close (rush maps, towers <= 12 apart)
STRATA = (('size', 1), ('walls', 4), ('close', 3))   # (name, column index in a maptags.txt line after the map name - 1)


def strata_of(m, mt):
    t = mt.get(m)
    if not t: return {}
    row = [t['size'], t['sym']] + t['rest']
    return {k: (row[i - 1] if i - 1 < len(row) else '?') for k, i in STRATA}


def strata_quota(pool, n, mt, least=2):
    """per stratum: class -> quota = share of the pool x n, largest remainder, at least `least` per class that has that many"""
    out = {}
    for k, _ in STRATA:
        groups = {}
        for m in pool: groups.setdefault(strata_of(m, mt).get(k, '?'), []).append(m)
        exact = {c: n * len(g) / len(pool) for c, g in groups.items()}
        q = {c: min(len(groups[c]), max(min(least, len(groups[c])), int(exact[c]))) for c in groups}
        while sum(q.values()) < n:
            c = max((c for c in groups if q[c] < len(groups[c])), key=lambda c: (exact[c] - q[c], len(groups[c])))
            q[c] += 1
        while sum(q.values()) > n:
            c = max((c for c in q if q[c] > min(least, len(groups[c]))), key=lambda c: q[c] - exact[c])
            q[c] -= 1
        out[k] = q
    return out


def draw(name, size, seed=None, leave_out='', both=False, other=''):
    """size: a number (stratified draw, uniform among the draws that meet every quota exactly) or 'all' / 'big' (every map)"""
    check_set_name(name)
    mt = map_tags()
    pool_all = [m for m in BUILTIN if m in mt] or list(BUILTIN)
    out = set()
    for x in [x for x in leave_out.split(',') if x]:
        out.update(m for m, _ in maps_of(x))
    pool = [m for m in pool_all if m not in out]
    n = len(pool) if size in ('all', 'big') else int(size)
    if seed is None:
        seed = int(time.time() * 1000) % 1000000
    rng = random.Random(seed)
    quota = strata_quota(pool, n, mt)
    if n >= len(pool):
        picked, tries = sorted(pool), 0
    else:
        # rejection sampling: draw n maps uniformly until every class of every stratum has exactly its quota
        for tries in range(1, 3000001):
            pick = rng.sample(pool, n)
            ok = True
            for k, q in quota.items():
                cnt = {}
                for m in pick:
                    c = strata_of(m, mt).get(k, '?'); cnt[c] = cnt.get(c, 0) + 1
                if cnt != {c: v for c, v in q.items() if v}: ok = False; break
            if ok: break
        else:
            raise SystemExit('no draw met every quota in 3M tries: use fewer strata or a bigger pool')
        picked = sorted(pick)
    # sides: the other side of any map that a set in `other` played on one side; the rest A and B half each at random
    used = {}
    for x in [x for x in other.split(',') if x]:
        for m, sd in maps_of(x):
            if sd: used[m] = sd
    free = [m for m in picked if m not in used]
    sides = ['A', 'B'] * (len(free) // 2 + 1)
    sides = sides[:len(free)]; rng.shuffle(sides)
    side_of = dict(zip(free, sides))
    for m in picked:
        if m in used: side_of[m] = 'B' if used[m] == 'A' else 'A'
    items = [(m, '') for m in picked] if both else [(m, side_of[m]) for m in picked]
    cmd = 'draw %s %s --seed %d' % (name, size, seed) + (' --not %s' % leave_out if leave_out else '') + \
          (' --other %s' % other if other else '') + (' --both' if both else '')
    qtxt = '; '.join('%s %s' % (k, ', '.join('%s %d' % (c, v) for c, v in sorted(q.items()))) for k, q in quota.items())
    write_set(name, [time.strftime('%Y-%m-%d %H:%M') + '   ' + cmd,
                     'pool %d maps (%d left out); quota %s; draw %d' % (len(pool), len(pool_all) - len(pool), qtxt, tries)
                     + ('; %d sides flipped from %s' % (sum(1 for m in picked if m in used), other) if other else '')],
              items, mt)


def save(name, maps):
    check_set_name(name)
    mt = map_tags()
    items = maps_of(maps)
    for m, _ in items:
        if m not in BUILTIN and not os.path.exists(os.path.join(HERE, 'maps', m + '.map25')):
            raise SystemExit('%s is neither a built-in map nor maps/%s.map25: typo?' % (m, m))
    write_set(name, [time.strftime('%Y-%m-%d %H:%M') + '   save (hand-picked)'], items, mt)


def list_sets():
    fs = sorted(glob.glob(os.path.join(SETDIR, '*.txt')))
    if not fs: print('no saved sets yet (draw / save make them)')
    for f in fs:
        lines = open(f, encoding='utf-8').read().splitlines()
        head = [l[2:] for l in lines if l.startswith('#')]
        n = sum(1 for l in lines if l.strip() and not l.startswith('#'))
        print('%-16s %2d maps   %s' % (os.path.basename(f)[:-4], n, head[0] if head else ''))


VM_FAIL = ('Error occurred during initialization of VM', 'Could not reserve enough space', 'insufficient memory',
           'Native memory allocation', 'OutOfMemoryError')


NOT_LOADED = ('known to have errors', "Couldn't load player class", 'InstrumentationException')


def did_not_run(line, outdir):
    p = line.split()
    if len(p) < 4 or p[3] != '?':
        return False
    log = os.path.join(outdir, '%s-vs-%s-on-%s.log' % (p[0], p[1], p[2]))
    try:
        txt = open(log, encoding='utf-8', errors='replace').read()
    except OSError:
        return True
    return any(s in txt for s in VM_FAIL + NOT_LOADED)


def is_stale(pkg):
    """src/PKG differs from what classes/PKG was compiled from (or was never built)"""
    if not java_files(pkg): return False   # only classes here: nothing to compare with
    stored = os.path.join(CLASSES, pkg + '.codehash')
    return not os.path.exists(stored) or open(stored, encoding='utf-8').read().strip() != code_hash_src(pkg)


def batch(ours, theirs, name, s, jobs=None):
    # an edit after the build used to play the old classes without a word (12-28: a what-if version that was not in its own games)
    stale = [p for p in (ours, theirs) if is_stale(p)]
    if stale and not build(stale):
        print('BATCH NOT PLAYED: %s changed after the last build' % ', '.join(stale)); sys.exit(1)
    if not jobs:
        jobs = default_jobs()
    outdir = os.path.join(HERE, 'out', name)
    os.makedirs(outdir, exist_ok=True)
    res = os.path.join(outdir, 'results.txt')
    items = maps_of(s)
    mt = map_tags()
    todo = []
    for m, side in items:
        if side in ('', 'A'): todo.append((ours, theirs, m))
        if side in ('', 'B'): todo.append((theirs, ours, m))
    with open(os.path.join(outdir, 'maps.txt'), 'w', encoding='utf-8') as f:
        f.write('# %s   %s vs %s   SET %s, %d maps, %d games\n' % (time.strftime('%Y-%m-%d %H:%M'), ours, theirs, s, len(items), len(todo)))
        if os.path.exists(set_file(s)):
            for l in open(set_file(s), encoding='utf-8'):
                if l.startswith('#'): f.write('# set: ' + l[1:].strip() + '\n')
        for m, side in items: f.write('%s %s %s\n' % (m, tag_of(m, mt), side or 'both'))
    t0 = time.time(); n = len(todo); j = jobs; tries = 0
    mark = os.path.join(HERE, 'out', '_playing', name + '.txt'); os.makedirs(os.path.dirname(mark), exist_ok=True)
    with open(mark, 'w', encoding='utf-8') as f: f.write(ours + ' ' + theirs + '\n')
    with open(res, 'w', encoding='utf-8') as f:
        while todo:
            retry = []
            with concurrent.futures.ThreadPoolExecutor(j) as ex:
                futs = {ex.submit(match, a, b, m, outdir): (a, b, m) for a, b, m in todo}
                for fu in concurrent.futures.as_completed(futs):
                    line = fu.result()
                    if did_not_run(line, outdir) and tries < 3:
                        retry.append(futs[fu]); continue
                    f.write(line + '\n'); f.flush(); print(line, flush=True)
                    try: os.utime(mark)
                    except OSError: pass
            if retry:
                tries += 1; j = max(1, j // 2)
                print('%d games could not start a JVM; retrying them with %d parallel games' % (len(retry), j), flush=True)
            todo = retry
        f.write('done\n')
    try: os.remove(mark)
    except OSError: pass
    print('%s: %d games in %.1f min with %d jobs (%d from the result cache, %d played)' % (
        name, n, (time.time() - t0) / 60, jobs, _cache_hits[0], _cache_hits[1]))
    _cache_hits[0] = _cache_hits[1] = 0
    summary(name, ours)


def summary(name, ours):
    mt = map_tags()
    W, N = {}, {}; bad = 0
    for l in open(os.path.join(HERE, 'out', name, 'results.txt'), encoding='utf-8'):
        p = l.split()
        if len(p) < 5: continue
        side = 'A' if p[0] == ours else 'B'
        st = strata_of(p[2], mt) or {k: '?' for k, _ in STRATA}
        for k, c in st.items():
            N[(k, c)] = N.get((k, c), 0) + 1; W[(k, c)] = W.get((k, c), 0) + (p[3] == side)
        bad += p[3] == '?'
    for k, _ in STRATA:
        cs = sorted(c for kk, c in N if kk == k)
        tot = sum(N[(k, c)] for c in cs)
        print('%-6s ' % k + '  '.join('%s %d/%d' % (c, W[(k, c)], N[(k, c)]) for c in cs)
              + ('   total %d/%d' % (sum(W[(k, c)] for c in cs), tot) if k == STRATA[0][0] else ''))
    if bad:
        print('WARNING: %d games have no winner (?): look at their .log files before trusting this total' % bad)


def read_results(name, ours):
    res = {}
    for l in open(os.path.join(HERE, 'out', name, 'results.txt'), encoding='utf-8'):
        p = l.split()
        if len(p) < 5: continue
        if ours not in (p[0], p[1]):
            raise SystemExit('%s is not one of the teams in out/%s/results.txt (line: %s)' % (ours, name, l.strip()))
        side = 'A' if p[0] == ours else 'B'
        how = 'paint70' if '70%' in l or 'painted' in l and 'tiebreak' not in l else ('tiebreak' if 'tiebreak' in l else 'kill')
        res[(p[2], side)] = (p[3], p[4], how)
    return res


def sign_p(gains, losses):
    n, k = gains + losses, min(gains, losses)
    if n == 0: return 1.0
    return min(1.0, 2 * sum(math.comb(n, i) for i in range(k + 1)) / 2 ** n)


def compare(new, ours_new, old, ours_old):
    mt = map_tags()
    N, O = read_results(new, ours_new), read_results(old, ours_old)
    only = sorted(set(N) ^ set(O))
    if only:
        print('WARNING: %d games are in only one batch, left out: %s%s' % (
            len(only), ' '.join('%s:%s' % k for k in only[:10]), ' ...' if len(only) > 10 else ''))
    keys = sorted(k for k in N if k in O)
    bad = [k for k in keys if '?' in (N[k][0], O[k][0])]
    if bad:
        print('WARNING: %d games have no winner (?), left out: %s' % (len(bad), ' '.join('%s:%s' % k for k in bad)))
    keys = [k for k in keys if k not in bad]
    won = lambda R, k: R[k][0] == k[1]
    gains = [k for k in keys if won(N, k) and not won(O, k)]
    losses = [k for k in keys if won(O, k) and not won(N, k)]
    same = sum(1 for k in keys if N[k][:2] == O[k][:2])
    for t in SIZE_TAGS + ('?',):
        ks = [k for k in keys if tag_of(k[0], mt) == t]
        if ks:
            print('  %-2s %s %d/%d   %s %d/%d' % (t, new, sum(won(N, k) for k in ks), len(ks), old, sum(won(O, k) for k in ks), len(ks)))
    print('total  %s %d/%d   %s %d/%d   (same winner and round in %d of %d games)' % (
        new, sum(won(N, k) for k in keys), len(keys), old, sum(won(O, k) for k in keys), len(keys), same, len(keys)))
    for tag, ks in (('GAIN', gains), ('LOSS', losses)):
        for k in ks:
            print('  %s %-22s %s  %s: r%s %s   %s: r%s %s' % (tag, k[0], k[1], new, N[k][1], N[k][2], old, O[k][1], O[k][2]))
    g, l = len(gains), len(losses); f = g + l
    p = sign_p(g, l)
    need = next((d for d in range(f % 2, f + 1, 2) if sign_p((f + d) // 2, (f - d) // 2) < 0.05), None)
    print('flips %d: +%d -%d, net %+d, sign test p = %.2f' % (f, g, l, g - l, p))
    if f == 0:
        print('verdict: no game changed winner')
    elif p < 0.05:
        print('verdict: REAL. net %+d is more than noise' % (g - l))
    elif p < 0.2:
        print('verdict: UNCLEAR. With %d flips the net has to reach %s. Draw a fresh set and run both versions on it.' % (
            f, '+-%d' % need if need is not None else 'more than the flips allow'))
    else:
        print('verdict: NOISE. With %d flips the net has to reach %s to count.' % (
            f, '+-%d' % need if need is not None else 'more than the flips allow'))


def queue(jobs=None):
    qf, df = os.path.join(HERE, 'queue.txt'), os.path.join(HERE, 'queue_done.txt')
    while True:
        done = set(l.strip() for l in open(df, encoding='utf-8')) if os.path.exists(df) else set()
        todo = [l.strip() for l in open(qf, encoding='utf-8') if l.strip() and not l.startswith('#') and l.strip() not in done] if os.path.exists(qf) else []
        if not todo:
            print('queue empty'); return
        line = todo[0]; p = line.split()
        print('== ' + line, flush=True)
        batch(p[0], p[1], p[2], p[3], jobs)
        with open(df, 'a', encoding='utf-8') as f: f.write(line + '\n')


def cache_stats():
    c = load_cache()
    print('%d games in %s' % (len(c), os.path.relpath(CACHE_FILE, HERE)))
    print('%d of them with the replay still on disk' % sum(1 for r in c.values() if r[7] and os.path.exists(os.path.join(HERE, r[7]))))


def main():
    a = sys.argv[1:]
    if not a: print(__doc__); return
    jobs = None
    if '-j' in a:
        i = a.index('-j'); jobs = int(a[i + 1]); a = a[:i] + a[i + 2:]
    seed, leave_out, both = None, '', False
    if '--seed' in a:
        i = a.index('--seed'); seed = int(a[i + 1]); a = a[:i] + a[i + 2:]
    if '--not' in a:
        i = a.index('--not'); leave_out = a[i + 1]; a = a[:i] + a[i + 2:]
    if '--both' in a:
        a.remove('--both'); both = True
    other = ''
    if '--other' in a:
        i = a.index('--other'); other = a[i + 1]; a = a[:i] + a[i + 2:]
    if not a: print(__doc__); return
    c = a[0]
    if c == 'check':
        for exe in ('java', 'javac'):
            path = shutil.which(exe)
            v = subprocess.run([exe, '-version'], capture_output=True, text=True, encoding='utf-8', errors='replace') if path else None
            lines = [l for l in (v.stdout + v.stderr).splitlines() if l.strip() and not l.startswith('Picked up')] if v else []
            print(exe, path, lines[0] if lines else 'NOT FOUND')
        total, avail, commit = mem_info()
        print('cores', os.cpu_count(), 'memory %.1f GB total, %.1f GB free' % (total, avail)
              + (', %.1f GB commit left' % commit if commit is not None else ''), '-> default jobs now', default_jobs())
        print('engine', ENGINE, 'found' if os.path.exists(ENGINE) else 'MISSING')
        print('custom maps', len(glob.glob(os.path.join(HERE, 'maps', '*.map25'))), ' tagged maps', len(map_tags()))
    elif c == 'build': sys.exit(0 if build(a[1:]) else 1)
    elif c == 'match': print(match(a[1], a[2], a[3], a[4] if len(a) > 4 else os.path.join(HERE, 'out', 'single')))
    elif c == 'batch': batch(a[1], a[2], a[3], a[4], jobs)
    elif c == 'summary': summary(a[1], a[2])
    elif c == 'queue': queue(jobs)
    elif c == 'draw': draw(a[1], a[2], seed, leave_out, both, other)
    elif c == 'save': save(a[1], a[2])
    elif c == 'sets': list_sets()
    elif c == 'compare': compare(a[1], a[2], a[3], a[4])
    elif c == 'cache': cache_stats()
    else: print(__doc__)


if __name__ == '__main__':
    main()
