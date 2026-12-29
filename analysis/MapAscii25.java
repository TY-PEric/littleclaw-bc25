import battlecode.world.*;
import battlecode.common.*;
import java.io.File;

/** Print a Battlecode 2025 map as text: # wall, R ruin, A/B starting tower, . floor (row y = H-1 first).
 *  usage: java -cp tools:engine.jar MapAscii25 MAPDIR MAPNAME */
public class MapAscii25 {
    public static void main(String[] args) throws Exception {
        LiveMap m = GameMapIO.loadMap(args[1], new File(args[0]), false);
        int w = m.getWidth(), h = m.getHeight();
        boolean[] wall = m.getWallArray(), ruin = m.getRuinArray();
        char[][] g = new char[h][w];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            g[y][x] = wall[i] ? '#' : (ruin[i] ? 'R' : '.');
        }
        for (RobotInfo r : m.getInitialBodies()) g[r.getLocation().y][r.getLocation().x] = r.getTeam() == Team.A ? 'A' : 'B';
        StringBuilder sb = new StringBuilder();
        for (int y = h - 1; y >= 0; y--) { sb.append(String.format("%3d ", y)); sb.append(g[y]); sb.append('\n'); }
        System.out.print(sb);
    }
}
