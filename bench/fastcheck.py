#!/usr/bin/env python3
"""Check the fast engine against the official one: same games, byte-identical replays.
usage (from the arena folder):
  python3 fastcheck.py NEW OLD      compare every replay in out/NEW with the same-named one in out/OLD (md5, winner, round)
Typical check after a change: run a batch already run on the official engine (ARENA_STOCK=1) under a new name, then compare."""
import os, sys, hashlib, glob

HERE = os.path.dirname(os.path.abspath(__file__))


def md5(p):
    h = hashlib.md5()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def main():
    if len(sys.argv) < 3:
        print(__doc__); return
    new, old = sys.argv[1], sys.argv[2]
    same = diff = 0
    for p in sorted(glob.glob(os.path.join(HERE, 'out', new, '*.bc25'))):
        name = os.path.basename(p)
        q = os.path.join(HERE, 'out', old, name)
        if not os.path.exists(q):
            print('ONLY IN %s: %s' % (new, name)); continue
        ok = md5(p) == md5(q)
        same += ok; diff += not ok
        print('%-9s %s' % ('IDENTICAL' if ok else 'DIFFERENT', name))
    print('identical %d, different %d' % (same, diff))
    print('VERDICT: fast engine gives the same games as the official one' if diff == 0 and same else 'VERDICT: NOT the same, do not use the fast engine')


if __name__ == '__main__':
    main()
