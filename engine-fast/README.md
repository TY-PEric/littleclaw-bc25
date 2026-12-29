# Fast engine for Battlecode 2025 local testing

Same games, less time. Every replay the fast engine writes is byte-identical to the official engine's
(checked with `fastcheck.py`), so results from either can be mixed.

## What it changes

| Change | How | Why it is safe |
|---|---|---|
| `RobotControllerImpl.canSenseLocation` no longer builds and throws a `GameActionException` | `PatchRCI.java` rewrites the method with ASM to do the same checks without the exception | Same return value; the bytecode charged to bots comes from `MethodCosts.txt`, not from engine internals |
| `GameActionException.fillInStackTrace()` returns `this` | `PatchGAE.java` adds the override with ASM | The engine builds one of these on every failed `can*()` check and catches it at once; nobody reads the stack trace. The 500-bytecode penalty for a bot catching an exception is fixed when bot code is instrumented |
| `-XX:+UnlockDiagnosticVMOptions -XX:-BytecodeVerificationRemote` | JVM flags in `arena.py` | Skips verifying the instrumented bot classes that javac and the engine's instrumenter produce |

The patched classes go in `fasteng/` and `arena.py` puts that folder ahead of the engine jar on the classpath.
`ARENA_STOCK=1` runs the official engine as shipped. `ARENA_FASTJVM='...'` replaces the JVM flags.

## Build

```
bash fasteng_src/build.sh [engine.jar]
```

Needs `javac`/`java` 21 and the two ASM jars in `fasteng_src/lib/` (asm 9.8 and asm-tree 9.8, BSD licence,
from Maven Central `org.ow2.asm`). For a new year's engine: check that the field and method names the two patch
programs touch still exist (`javap -p -c` on the classes), rebuild, then run the replay check below.

## Check

```
ARENA_STOCK=1 ARENA_NOCACHE=1 python3 arena.py batch A B check_stock MAPS -j 3
ARENA_NOCACHE=1 python3 arena.py batch A B check_fast MAPS -j 3
python3 fastcheck.py check_fast check_stock
```

The last line must say `VERDICT: fast engine gives the same games as the official one`.

## Measured (cloud container, 4 cores, 2026-12-26)

Profile (async-profiler, CPU): about 44% of the time is JIT compilation, because every robot gets its own copy
of the bot classes and the JIT compiles each copy; class loading and verification about 11% on short games;
building `GameActionException`s about 3% (two thirds from `canSenseLocation`).

| Test | Official | Fast |
|---|---|---|
| 12 games at `-j 3` (v57_Optimaler vs finals, 6 maps both sides, mostly 250 to 450 rounds), two runs | 67.8 s, 70.7 s | 64.7 s, 66.9 s |
| One 1163-round game (finals vs TSPAARKHS on maze), wall | 71 to 77 s | 65.6 to 68.5 s |

72 replays from the fast configurations matched the official ones byte for byte (`fastcheck.py`).

Tried and left out of the default:

- C1 only (`-XX:TieredStopAtLevel=1`): the 12 short games took 57.9 s and 54.6 s (about 20% faster), but a
  2000-round game took 652 s instead of 259 s. Use it only for batches of short games:
  `ARENA_FASTJVM='-XX:+UnlockDiagnosticVMOptions -XX:-BytecodeVerificationRemote -XX:TieredStopAtLevel=1'`.
- `-Xms256m`: no clear change (the default initial heap is already about that size on a 16 GB machine).
