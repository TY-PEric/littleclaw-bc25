# analysis

All scripts read the text dump of a replay through `mech25.py`; `ReplayDump25.java` writes that dump, one line per event. The first line of each
docstring shows the arguments. Good ones to start with:

| script | question |
|---|---|
| `towers25.py`, `tempo25.py`, `cov25.py` | when do the towers go up, who covers how much of the map |
| `refill25.py`, `waitq.py` | how many unit turns go into fetching paint |
| `deathwhy.py`, `starve25.py` | what the units die of |
| `overrun25.py`, `bcprof25.py` | which units run over the bytecode limit, and in which part of the turn |
| `jams.py`, `crowdbest.py` | what crowding costs |
| `splash25.py`, `srplife25.py` | splashes and resource patterns |
