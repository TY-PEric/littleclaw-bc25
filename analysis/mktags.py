#!/usr/bin/env python3
"""maptags.txt from tools/mapinfo25.txt (MapInfo25 output). Tags: size S/M/L, symmetry, close (towers <= 12 apart), walls
low/mid/high. Line: name size sym close walls area w h ruins dist
Usage: python3 tools/mktags.py tools/mapinfo25.txt > maptags.txt"""
import sys
rows = [l.split() for l in open(sys.argv[1]) if l.strip() and not l.startswith('Picked')]
print('# name size sym close walls area w h ruins towerdist   (size S <= 1000 cells < M <= 2100 < L; close = towers <= 12 apart;'
      ' walls low < 7% <= mid < 12% <= high)')
for p in rows:
    name, w, h, area, sym, nwall, wpct, ruins, paintable, ta, dist, rn = p
    area = int(area); wpct = float(wpct); dist = int(dist)
    size = 'S' if area <= 1000 else ('M' if area <= 2100 else 'L')
    close = 'close' if dist <= 12 else 'far'
    walls = 'low' if wpct < 7 else ('mid' if wpct < 12 else 'high')
    print(name, size, sym[:3].lower(), close, walls, area, w, h, ruins, dist)
