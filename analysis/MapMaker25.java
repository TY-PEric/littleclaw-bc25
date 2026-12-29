import battlecode.common.*;
import battlecode.world.*;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * MapMaker25 SPEC OUTDIR: write scenario maps (.map25) from a text spec with the BC25 engine's own LiveMap and
 * GameMapIO (the engine's MapBuilder is out of date). The arena runs games with map validation off, so a scenario does
 * not have to follow the real map rules (tower count, wall distance to ruins, symmetry).
 *
 * Spec: a line "map NAME ROUNDS" starts a map; the rows follow, top row (y = H-1) first; a blank line ends it.
 *   '.' floor painted with team A's primary colour (no paint upkeep for A)   ',' floor, no paint
 *   ';' floor painted with team B's primary colour
 *   '#' wall   'R' ruin   'P' / 'M' team A paint / money tower   'p' / 'm' team B paint / money tower
 * Towers start at level 2 with the engine's starting paint, like on real maps.
 */
public class MapMaker25 {
    public static void main(String[] args) throws Exception {
        List<String> lines = Files.readAllLines(new File(args[0]).toPath());
        File out = new File(args[1]);
        String name = null;
        int rounds = 0;
        List<String> rows = new ArrayList<>();
        for (String l : lines) {
            if (l.startsWith("map ")) {
                String[] p = l.trim().split("\\s+");
                name = p[1];
                rounds = Integer.parseInt(p[2]);
                rows.clear();
            } else if (l.trim().isEmpty()) {
                if (name != null) write(name, rounds, rows, out);
                name = null;
            } else if (name != null) rows.add(l.trim());
        }
        if (name != null) write(name, rounds, rows, out);
    }

    static void write(String name, int rounds, List<String> rows, File out) throws Exception {
        int h = rows.size(), w = rows.get(0).length();
        boolean[] wall = new boolean[w * h], ruin = new boolean[w * h];
        byte[] paint = new byte[w * h];
        List<RobotInfo> bodies = new ArrayList<>();
        int id = 1;
        for (int r = 0; r < h; r++) {
            String s = rows.get(r);
            if (s.length() != w) throw new RuntimeException(name + ": row " + r + " has " + s.length() + " chars, want " + w);
            int y = h - 1 - r;
            for (int x = 0; x < w; x++) {
                int i = x + y * w;
                char c = s.charAt(x);
                UnitType t = null;
                Team team = null;
                switch (c) {
                    case '#': wall[i] = true; break;
                    case '.': paint[i] = 1; break;
                    case ',': break;
                    case ';': paint[i] = 3; break;
                    case 'R': ruin[i] = true; break;
                    case 'P': t = UnitType.LEVEL_ONE_PAINT_TOWER; team = Team.A; break;
                    case 'M': t = UnitType.LEVEL_ONE_MONEY_TOWER; team = Team.A; break;
                    case 'p': t = UnitType.LEVEL_ONE_PAINT_TOWER; team = Team.B; break;
                    case 'm': t = UnitType.LEVEL_ONE_MONEY_TOWER; team = Team.B; break;
                    default: throw new RuntimeException(name + ": unknown char '" + c + "'");
                }
                if (t != null) {
                    ruin[i] = true;
                    bodies.add(new RobotInfo(id++, team, t, t.health, new MapLocation(x, y), GameConstants.INITIAL_TOWER_PAINT_AMOUNT));
                }
            }
        }
        LiveMap m = new LiveMap(w, h, new MapLocation(0, 0), 7, rounds, name, MapSymmetry.ROTATIONAL, wall, paint, ruin,
                new int[4], bodies.toArray(new RobotInfo[0]));
        GameMapIO.writeMap(m, out);
        System.out.println(name + " " + w + "x" + h + " rounds " + rounds + " towers " + bodies.size());
    }
}
