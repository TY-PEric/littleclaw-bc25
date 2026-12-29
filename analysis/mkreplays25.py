#!/usr/bin/env python3
"""Package hand-picked replays for a viewing round: copy them under new names and write their data sections.

usage (from the arena folder):
  python3 tools/mkreplays25.py PICKS.txt OUTDIR OURS [STEP=50]

PICKS.txt: one replay per line, "NEWNAME  path/to/replay.bc25" (NEWNAME without .bc25; # starts a comment).
OUTDIR gets NEWNAME.bc25 (a byte copy, md5 checked) and data.md: for each replay its md5, the round table
(tools/datatable25.py), the tower timeline and what OURS did window by window (tools/phases25.py). The viewing
checklist (what to look at, which round) is written by hand on top of data.md.
"""
import os, sys, shutil, hashlib, subprocess

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def md5(p):
    h = hashlib.md5()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def run(args):
    return subprocess.run([sys.executable] + args, capture_output=True, text=True, cwd=HERE).stdout


def main():
    if len(sys.argv) < 4:
        print(__doc__); return
    picks, out, ours = sys.argv[1], sys.argv[2], sys.argv[3]
    step = sys.argv[4] if len(sys.argv) > 4 else '50'
    os.makedirs(out, exist_ok=True)
    parts = []
    for line in open(picks, encoding='utf-8'):
        line = line.split('#')[0].strip()
        if not line:
            continue
        name, src = line.split(None, 1)
        src = os.path.join(HERE, src.strip())
        dst = os.path.join(out, name + '.bc25')
        shutil.copyfile(src, dst)
        m = md5(src)
        assert md5(dst) == m, 'copy differs: ' + dst
        table = run(['tools/datatable25.py', src, step])
        phases = run(['tools/phases25.py', src, ours, step])
        parts.append('## %s\n\nfrom `%s`, md5 `%s`\n\n%s\n%s' % (
            name, os.path.relpath(src, HERE), m, table.split('\n', 2)[2] if table.count('\n') > 2 else table,
            '```\n' + phases.split('\n', 2)[2].rstrip() + '\n```\n' if phases.count('\n') > 2 else ''))
        print('%-40s %s' % (name, m))
    with open(os.path.join(out, 'data.md'), 'w', encoding='utf-8') as f:
        f.write('# Data for the picked replays (made by tools/mkreplays25.py)\n\n' + '\n'.join(parts))


if __name__ == '__main__':
    main()
