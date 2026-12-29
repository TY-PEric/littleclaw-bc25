import battlecode.common.*;
import battlecode.world.*;

import java.io.File;

/**
 * One line of facts per map, for map tags and test-set drawing (BC25 rehearsal tool).
 * Usage: java -cp engine.jar:tools MapInfo25 MAPDIR NAME [NAME ...]
 *   (a name found as MAPDIR/NAME.map25 is read from there, otherwise from the maps built into the engine jar)
 * Line: name w h area symmetry walls wallPct ruins paintable towersA towerDistance nearestRuinToSpawn
 *   towerDistance = smallest distance (Chebyshev) between a team A tower and a team B tower
 *   nearestRuinToSpawn = smallest Chebyshev distance from a team A starting tower to a ruin that has no tower on it
 */
public class MapInfo25 {
    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        for (int k = 1; k < args.length; k++) {
            LiveMap m = GameMapIO.loadMap(args[k], dir, false);
            int w = m.getWidth(), h = m.getHeight();
            boolean[] wall = m.getWallArray();
            boolean[] ruin = m.getRuinArray();
            int walls = 0, ruins = 0;
            for (int i = 0; i < w * h; i++) { if (wall[i]) walls++; if (ruin[i]) ruins++; }
            RobotInfo[] bodies = m.getInitialBodies();
            int towersA = 0, best = 999, ruinNear = 999;
            for (RobotInfo a : bodies) {
                if (a.getTeam() != Team.A) continue;
                towersA++;
                for (RobotInfo b : bodies) {
                    if (b.getTeam() != Team.B) continue;
                    best = Math.min(best, Math.max(Math.abs(a.getLocation().x - b.getLocation().x), Math.abs(a.getLocation().y - b.getLocation().y)));
                }
                for (int i = 0; i < w * h; i++) {
                    if (!ruin[i]) continue;
                    int x = i % w, y = i / w;
                    boolean taken = false;
                    for (RobotInfo t : bodies) if (t.getLocation().x == x && t.getLocation().y == y) taken = true;
                    if (taken) continue;
                    ruinNear = Math.min(ruinNear, Math.max(Math.abs(a.getLocation().x - x), Math.abs(a.getLocation().y - y)));
                }
            }
            int paintable = w * h - walls - ruins;
            System.out.printf("%s %d %d %d %s %d %.1f %d %d %d %d %d%n", m.getMapName(), w, h, w * h, m.getSymmetry(), walls,
                    100.0 * walls / (w * h), ruins, paintable, towersA, best, ruinNear);
        }
    }
}
