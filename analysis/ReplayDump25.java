import battlecode.schema.*;
import com.google.flatbuffers.Table;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.zip.GZIPInputStream;

/**
 * Dump a .bc25 replay into a line based log (BC25 rehearsal; same line idea as the BC26 ReplayDump so the scripts carry over).
 * Usage: java -cp engine.jar:tools ReplayDump25 replay.bc25 [matchIndex] > out.dump
 * Lines (x y are map coordinates, origin bottom-left; team is 1 = A, 2 = B as in the replay):
 *   TEAMNAME teamId package
 *   MAP name w h symmetry seed            symmetry 0 rotation, 1 horizontal, 2 vertical
 *   ROW y chars                            # wall, R ruin, a/A team A paint (primary/secondary), b/B team B paint, . empty
 *   PAT i value                            paint patterns: 0 resource, 1 defense, 2 money, 3 paint tower (25-bit masks)
 *   TYPE id team type                      every robot or tower, when first seen (type: 1 paint tower 2 money 3 defense
 *                                          4 soldier 5 splasher 6 mopper)
 *   T round id x y hp paint mcd acd bytecodes
 *   E round actorId KIND args...           PAINT x y sec | UNPAINT x y | MARK x y sec | UNMARK x y | ATTACK target |
 *                                          SPLASH x y | MOP id0 id1 id2 | BUILD towerId | XFER target amount |
 *                                          MSG target data | SPAWN id team type x y | DIE id dieType | DMG id dmg |
 *                                          UPGRADE id hp maxhp paint maxpaint | IND text
 *   DIED round id                          died at the end of the round with no attributable cause
 *   TEAM round teamId chips coverage10 srps
 *   END winner winType rounds              winType: 0 resign 1 majority painted 2 all destroyed 3 area painted
 *                                          4 more towers 5 more money 6 more stored paint 7 more robots 8 coin flip
 */
public class ReplayDump25 {
    static final java.lang.reflect.Field BB_POS;
    static { try { BB_POS = Table.class.getDeclaredField("bb_pos"); BB_POS.setAccessible(true); } catch (Exception e) { throw new RuntimeException(e); } }
    /** position of the j-th element of Turn.actions (a union vector holding offsets to structs or tables) */
    static class G extends Table {
        int structPos(Table t, int j) throws Exception {
            __reset(BB_POS.getInt(t), BB);
            int o = __offset(22); int p = __vector(o) + j * 4; return p + bb.getInt(p);
        }
    }
    static final G GG = new G();
    static ByteBuffer BB;

    public static void main(String[] args) throws Exception {
        byte[] raw;
        try (InputStream in = new GZIPInputStream(new FileInputStream(args[0]))) { raw = in.readAllBytes(); }
        int want = args.length > 1 ? Integer.parseInt(args[1]) : 0;
        ByteBuffer bb = ByteBuffer.wrap(raw); BB = bb;
        GameWrapper gw = GameWrapper.getRootAsGameWrapper(bb);
        PrintStream o = new PrintStream(new BufferedOutputStream(new FileOutputStream(FileDescriptor.out), 1 << 16), false, "UTF-8");
        int match = -1, W = 0;
        boolean[] seen = new boolean[1 << 16];
        Turn tu = new Turn();
        for (int e = 0; e < gw.eventsLength(); e++) {
            EventWrapper ew = gw.events(e);
            byte t = ew.eType();
            if (t == Event.GameHeader) {
                GameHeader gh = (GameHeader) ew.e(new GameHeader());
                for (int i = 0; i < gh.teamsLength(); i++) { TeamData td = gh.teams(i); o.println("TEAMNAME " + td.teamId() + " " + td.packageName()); }
            } else if (t == Event.MatchHeader) {
                match++;
                if (match != want) continue;
                MatchHeader mh = (MatchHeader) ew.e(new MatchHeader());
                GameMap m = mh.map();
                W = m.size().x(); int H = m.size().y();
                o.println("MAP " + m.name() + " " + W + " " + H + " " + m.symmetry() + " " + m.randomSeed());
                boolean[] ruin = new boolean[W * H];
                VecTable rv = m.ruins();
                for (int i = 0; rv != null && i < rv.xsLength(); i++) ruin[rv.ys(i) * W + rv.xs(i)] = true;
                for (int y = H - 1; y >= 0; y--) {
                    StringBuilder sb = new StringBuilder();
                    for (int x = 0; x < W; x++) {
                        int i = y * W + x; int p = m.paint(i);
                        sb.append(m.walls(i) ? '#' : ruin[i] ? 'R' : p == 1 ? 'a' : p == 2 ? 'A' : p == 3 ? 'b' : p == 4 ? 'B' : '.');
                    }
                    o.println("ROW " + y + " " + sb);
                }
                for (int i = 0; i < m.paintPatternsLength(); i++) o.println("PAT " + i + " " + m.paintPatterns(i));
                InitialBodyTable ib = m.initialBodies();
                for (int i = 0; ib != null && i < ib.spawnActionsLength(); i++) {
                    SpawnAction s = ib.spawnActions(i);
                    seen[s.id()] = true;
                    o.println("TYPE " + s.id() + " " + s.team() + " " + s.robotType() + " " + s.x() + " " + s.y());
                }
            } else if (t == Event.Round && match == want) {
                Round r = (Round) ew.e(new Round());
                int rid = r.roundId();
                for (int j = 0; j < r.turnsLength(); j++) {
                    r.turns(tu, j);
                    int id = tu.robotId();
                    o.println("T " + rid + " " + id + " " + tu.x() + " " + tu.y() + " " + tu.health() + " " + tu.paint() + " "
                            + tu.moveCooldown() + " " + tu.actionCooldown() + " " + tu.bytecodesUsed());
                    for (int a = 0; a < tu.actionsLength(); a++) {
                        byte at = tu.actionsType(a);
                        int p = GG.structPos(tu, a);
                        String s = null;
                        switch (at) {
                            case Action.DamageAction: { DamageAction x = new DamageAction().__assign(p, BB); s = "DMG " + x.id() + " " + x.damage(); break; }
                            case Action.PaintAction: { PaintAction x = new PaintAction().__assign(p, BB); s = "PAINT " + (x.loc() % W) + " " + (x.loc() / W) + " " + x.isSecondary(); break; }
                            case Action.UnpaintAction: { UnpaintAction x = new UnpaintAction().__assign(p, BB); s = "UNPAINT " + (x.loc() % W) + " " + (x.loc() / W); break; }
                            case Action.MarkAction: { MarkAction x = new MarkAction().__assign(p, BB); s = "MARK " + (x.loc() % W) + " " + (x.loc() / W) + " " + x.isSecondary(); break; }
                            case Action.UnmarkAction: { UnmarkAction x = new UnmarkAction().__assign(p, BB); s = "UNMARK " + (x.loc() % W) + " " + (x.loc() / W); break; }
                            case Action.AttackAction: { AttackAction x = new AttackAction().__assign(p, BB); s = "ATTACK " + x.id(); break; }
                            case Action.SplashAction: { SplashAction x = new SplashAction().__assign(p, BB); s = "SPLASH " + (x.loc() % W) + " " + (x.loc() / W); break; }
                            case Action.MopAction: { MopAction x = new MopAction().__assign(p, BB); s = "MOP " + x.id0() + " " + x.id1() + " " + x.id2(); break; }
                            case Action.BuildAction: { BuildAction x = new BuildAction().__assign(p, BB); s = "BUILD " + x.id(); break; }
                            case Action.TransferAction: { TransferAction x = new TransferAction().__assign(p, BB); s = "XFER " + x.id() + " " + x.amount(); break; }
                            case Action.MessageAction: { MessageAction x = new MessageAction().__assign(p, BB); s = "MSG " + x.id() + " " + x.data(); break; }
                            case Action.SpawnAction: {
                                SpawnAction x = new SpawnAction().__assign(p, BB);
                                s = "SPAWN " + x.id() + " " + x.team() + " " + x.robotType() + " " + x.x() + " " + x.y();
                                if (!seen[x.id()]) { seen[x.id()] = true; o.println("TYPE " + x.id() + " " + x.team() + " " + x.robotType() + " " + x.x() + " " + x.y()); }
                                break;
                            }
                            case Action.DieAction: { DieAction x = new DieAction().__assign(p, BB); s = "DIE " + x.id() + " " + x.dieType(); break; }
                            case Action.UpgradeAction: { UpgradeAction x = new UpgradeAction().__assign(p, BB); s = "UPGRADE " + x.id() + " " + x.newHealth() + " " + x.newMaxHealth() + " " + x.newPaint() + " " + x.newMaxPaint(); break; }
                            case Action.IndicatorStringAction: { IndicatorStringAction x = new IndicatorStringAction().__assign(p, BB); s = "IND " + x.value(); break; }
                            default: break;   // indicator dots and lines are left out
                        }
                        if (s != null) o.println("E " + rid + " " + id + " " + s);
                    }
                }
                for (int d = 0; d < r.diedIdsLength(); d++) o.println("DIED " + rid + " " + r.diedIds(d));
                for (int k = 0; k < r.teamIdsLength(); k++) {
                    o.println("TEAM " + rid + " " + r.teamIds(k) + " " + r.teamResourceAmounts(k) + " " + r.teamCoverageAmounts(k) + " " + r.teamResourcePatternAmounts(k));
                }
            } else if (t == Event.MatchFooter && match == want) {
                MatchFooter mf = (MatchFooter) ew.e(new MatchFooter());
                o.println("END " + mf.winner() + " " + mf.winType() + " " + mf.totalRounds());
                break;
            }
        }
        o.flush();
    }
}
