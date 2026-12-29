# Results by version

Every row became the base of the next one. Opponents: Kragle on 75 maps, one side each; "375" is the champion on both sides (150) plus The Kragle, SPAARK and
caterpillow (75 each); "300" is the champion alone, all maps, both sides, two seeds. The noise is about 8 wins in 300 games for one version, 12 for a difference.

| version | what changed | result |
|---|---|---|
| lc25a | First playable version, no design written down | beats the example bot everywhere |
| lc25b | Four layers: world model, pure tools, plan (job values), micro | 9/16 vs lc25a |
| lc25c | Economy knobs: upgrade paint towers when rich, 3 paint towers to 1 money tower, splashers from the 5th unit | 9/16 vs Kragle, 0/16 vs champion |
| lc25f | Give up on ruins that stay out of reach, splashers clean dirty ruins, wait 3 rounds for enemy paint instead of 8 | 10/16 vs Kragle |
| lc25g | Bug fix: splasher target search ran over the bytecode limit (2,859 lost unit turns down to 154) | 22/75 vs Kragle |
| lc25j | Keep 1000 chips for the next tower from the first rounds on; empty level-one towers are rebuilt for their paint | 41/75 vs Kragle |
| lc25s | Refill at rebuildable towers too; repaint the ring of the starting money tower from round 60 | 44/75 vs Kragle, 1/24 vs champion |
| lc25w | Opening window: two units per starting tower, then every chip into towers; two ways out when it goes wrong | 52/75 vs Kragle, 2/24 vs champion |
| lc25ad | Shared map: ruins travel by message, symmetry from ruins, dirty flags from what is seen this round | 56/75 vs Kragle, 5/24 vs champion |
| lc25al | Resource patterns on the 4-grid, bit rows for the map | 61/75 vs Kragle |
| lc25av | Merge of the economy (al), exploration (ar) and tower type (at) branches | 59/75 vs Kragle, 9/75 vs champion |
| lc25az | Bytecode: the tower type is worked out only next to the ruin | 61/75 vs Kragle, 7/75 vs champion |
| lc25bk | Path finding v2: wall following with both hands, allies as soft walls, no timers | 72/75 vs Kragle, 7/75 vs champion |
| lc25ca | Work while walking, waiting units step out of the way, jobs avoid tower range | taken as the new base |
| lc25cc | Retake: clear the ring of a destroyed enemy tower and build there | taken |
| lc25db | Idle soldiers build resource patterns, broken patterns are mended | taken |
| lc25dd | Ruins on our half: who goes where, stale dirty flags | 174/375 vs four teams |
| lc25dn | Paint after round 150: fewer defense towers, patterns off the grid next to our towers | 182/375 |
| lc25do | Contested ruins near the middle line, first step | 187/375 |
| lc25dp | Contested ruins near the middle line: a mopper takes the one tile that blocks them | 191/375 |
| lc25dq | Health check 3: stand apart, do not wait right at the tower, go to paint towers when dry | 208/375 |
| lc25du | Among equally short steps take the one with fewer neighbours; top up at towers on the way | 211/375 |
| lc25dx | Refill trips: the nearest tower that really has paint, switch when a nearer one comes into sight | 216/375 |
| lc25ei | Health check 4: map memory as char[], lighter first turn of a new unit, opening not symmetric for the two starting towers | 227/375 |
| lc25el | From seeing a ruin to the first tile: claims, painting on the walk round the ruin, no paid marks at all | 259/375 |
| lc25em | Read the tower type from the tiles already painted; two patterns of ours no longer break each other | 278/375, 93/150 vs champion |
| fg2 | A bundle: earlier refill, painted birth places so that new units hear their tower, idle soldiers hit towers, splasher aim (Aim), rebuild money towers for paint (Keep), pattern site search (Site) | 192/300 vs champion |
| th1 | Fewer soldiers from round 200 on | 205/300 |
| sp1 | Units do not crowd on one job | 200/300 |
| wk1 | Cheaper splasher aim, the bytecodes go to path finding | 211/300 |
| fr1 | Idle splashers go to the front | 217/300 |
| fw1 | First walk of a splasher: change the target when it gets no nearer | 225/300 |
| ne01 | Refill targets, plain ground early, paint taken in passing (written by another AI in a hand-over trial) | 220/300 |
| ne05 | Bytecode savings (same trial) | 217/300 |
| nf2 | Three-way merge of fw1, ne01 and ne05 | 215/300 |
| fm1 | Enemy towers guessed by symmetry; looser rules for soldiers and splashers | 210/300 |
| pe3 | No moppers in the build order of the middle game, at most one in six later | 235/300 |
| **lc25fa** (pm2) | New units read their messages (a leftover rule made them deaf for two turns); no attack on unseen towers before the pattern search is done. Released as lc25fa | 239/300 |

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

## Tried and not adopted

| block | versions | result against the champion |
|---|---|---|
| Taking apart enemy resource patterns | ds, dt | wins down |
| Idle soldiers build patterns off the grid | dy, dz, ea | no gain |
| Soldiers fill up before they go to a ruin | eb, ec | no gain |
| Moppers clean our own ruins first, soldiers report them | ee, ef | no gain |
| Scouts to the middle line on large maps | eg | sees more, no more towers |
| Paint towers earlier, patterns over tower rings | ej | no gain |
| Turning money towers into paint towers when rich | ep | works as planned, income the same |
| Five blocks at once: one pattern search, clean own ground, messages, splasher tempo, pattern news | pn1 | 221 of 300, medium maps down |
| Patterns earlier on medium maps | ep1 to ep4 | 117, 115, 113, 112 of 150 (base 122) |
| Wait at a paint tower until full | wf1 | 236 of 300 (124 with the first seed, 112 with the second), base 239 |
| Paint towers at the front, money towers behind | dp1 | 121 of 150 |
| No refill when far from home | nr1, nr2 | 46, 47 of 62 medium games (base 48) |
| An early raider: one soldier puts one tile into every free ruin of the enemy half | ra1 to ra4 | 236 of 300 (124 and 112), base 239 |
| The raider on small and large maps only, with waiting at the tower | cb1 | 232 of 300 (118 and 114) |
| Moppers first to rings that lack one tile, a mopper as third unit, one waiter per full ring | rp1, hc1 | 46 of 62 medium games |