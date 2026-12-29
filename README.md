# Little Claw 2025: a Battlecode 2025 bot

A bot for [MIT Battlecode 2025](https://battlecode.org/) ("Chromatic Conflict", engine 3.1.0) with its test bench and measuring scripts. It was
written in two days in December 2026, long after the 2025 season, as an exercise: how far does a new bot get when every change is measured?

In this game soldiers, splashers and moppers paint the map. Rings of the right pattern around ruins become towers, towers build units, and
the team that covers 70% of the map wins.

## Result

The final version `lc25fa` won **239 of 300 games against the 2025 champion** (all 75 official maps, both sides, two random seeds).

| map size | games | won |
|---|---|---|
| small (up to 1000 tiles) | 92 | 83 |
| medium | 124 | 96 |
| large (over 2100 tiles) | 84 | 60 |

## Is it only good against the champion?

From `lc25em` on, every version was picked by its games against the champion alone. So the last day was checked against three strong teams that had not been
played since: 75 maps, one side each, the same games for both versions.

| opponent | `lc25em` | `lc25fa` |
|---|---|---|
| runner-up (`finals`) | 33 of 75 | 50 of 75 |
| high school champion (`TSPAARKHS`) | 59 of 75 | 68 of 75 |
| 5th place (`caterpillow`) | 53 of 75 | 65 of 75 |
| all three | 64% | 81% |
| champion, both sides (150 and 300 games) | 62% | 80% |

The gain is about the same everywhere. Over the three teams: small maps 67% to 86%, medium 62% to 81%, large 65% to 78%.

The road there, version by version, is in [docs/results.md](docs/results.md) and in the git history of `bot/`: one commit per version that
became the base of the next one, dated when it was written.

## What is where

| folder | what it holds |
|---|---|
| `bot/src/lc25/` | the bot, 18 Java files, about 6,000 lines (`git log -- bot` for the earlier versions) |
| `bench/` | local games without gradle: batches, map sets, version comparison, result cache, one-page reports |
| `engine-fast/` | a patch of the official engine that plays the same games faster |
| `analysis/` | about 110 scripts that turn a replay into numbers |
| `docs/` | results by version, blocks that were tried and dropped, opponents |

## How the bot is built

Four layers, each in its own files:

1. **World model**: `Mem` (map memory as rows of bits, ruins, towers, symmetry), `Pat` (5x5 patterns), `Comms` (messages between units and towers).
2. **Tools**: `Nav` (wall following with both hands, allies as soft walls), `Aim` (splash targets), `Site` (places for resource patterns), `Scout`.
3. **Plan**: `Plan` (all numbers in one place) and `Jobs` (every unit picks the job with the best value minus distance minus crowding).
4. **Work**: `Soldier`, `Splasher`, `Mopper`, `Tower`, `Micro`, `Keep`, `Unit`.

## Running it

Needs Java 21 and Python 3.10 or later. Put `battlecode25-java-3.1.0.jar` into `bench/engine/`, the bot folder into `bench/src/`, then:

```
cd bench
python3 arena.py check
python3 arena.py build lc25 examplefuncsplayer
python3 arena.py batch lc25 examplefuncsplayer smoke DefaultSmall,Flower
```

The opponents are other teams' public repositories; see [docs/opponents.md](docs/opponents.md). None of their code is in this repository and
none of it was read: they were only compiled and played against. Many analysis scripts have the path `/home/user/bc25/arena` written in; change
it to where your `bench/` lies.

License: AGPL-3.0, like the engine that the patch in `engine-fast/` is based on.
