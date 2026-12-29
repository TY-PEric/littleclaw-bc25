# bench

`arena.py` plays headless games with the engine jar, keeps the results in `out/NAME/results.txt` and never plays the same game twice (the cache
key is the hash of the engine, the map and both bots). All commands are listed at the top of the file.

| file | use |
|---|---|
| `arena.py` | check, build, match, batch, summary, compare |
| `report25.py` | one page per version: wins by map size, towers, paint, deaths, exceptions, bytecode overruns, next to the base version |
| `fastcheck.py`, `expected_smoke.txt` | compares the replays of a patched engine with the official one byte by byte |
| `maptags.txt` | size, symmetry, walls and tower distance of the 75 official maps |
| `sets/` | map lists. `f25` and `f25x` are all maps, one side each; endings S, M, L are the map sizes; `q25w` are the map-sides that flip between versions |

A difference of two versions means something from about 12 wins in 300 games on, or 8 in 75.
