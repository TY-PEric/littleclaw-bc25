#!/bin/bash
# Make the style sparring bots from one source package: copy it, rename the package, set Plan.STYLE.
# usage (from the arena folder): bash tools/mkstyle.sh [source package, default lc25b]
#   lc25s1 rush, lc25s2 pure economy, lc25s3 turtle, lc25s4 economy then push (see bots/lc25/设计.md)
set -e
cd "$(dirname "$0")/.."
SRC=${1:-lc25b}
for st in 1 2 3 4; do
  DST=lc25s$st
  rm -rf src/$DST
  cp -r src/$SRC src/$DST
  sed -i "s/^package $SRC;/package $DST;/" src/$DST/*.java
  sed -i "s/static final int STYLE = [0-9];/static final int STYLE = $st;/" src/$DST/Plan.java
  grep -q "STYLE = $st;" src/$DST/Plan.java || { echo "STYLE not set in $DST"; exit 1; }
done
python3 arena.py build lc25s1 lc25s2 lc25s3 lc25s4
