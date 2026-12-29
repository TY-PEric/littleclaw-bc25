#!/bin/sh
# mechs25.sh PKG BATCH (run from the arena folder): one-screen summary of a batch for PKG: wins, coverage and towers
# (cmp25), exceptions and overruns (mech25), own rebuilds and dry towers waiting on chips (rbgate25), deaths by cause
# (death25), and the share of soldier and splasher turns spent on refill in r100-300 (tasks25).
echo "######## $1 $2"
python3 tools/cmp25.py $1:$2 | tail -1
python3 tools/mech25.py $2 $1 2>&1 | tail -1
python3 tools/rbgate25.py $1 $2 | tail -3 | sed 's/dry tower.*//'
python3 tools/death25.py $1 $2 | sed -n 2,4p
python3 tools/tasks25.py $1 100 300 $2 4 2>&1 | awk 'NR==1{print "soldier turns r100-300", $2} /refill/{s+=$1} END{print "  soldier refill share", s"%"}'
python3 tools/tasks25.py $1 100 300 $2 5 2>&1 | awk '/refill/{s+=$1} END{print "  splasher refill share", s"%"}'
