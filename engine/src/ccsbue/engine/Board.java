// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * Hex battlefield. Coordinates are (col,row), 1-based, row 1 at the top. Odd rows hold {@code cols} hexes,
 * even rows {@code cols-1}, offset half a hex right (the CCSB board: 12 x 11).
 * Internally a "doubled" x is used: x = 2c-1 on odd rows, 2c on even rows.
 */
public final class Board {

  /** Terrain tiles (rule book, Battlefield Terrain; Terrain Effects Chart). */
  public enum Terrain {
    CLEAR, FOREST, HILL, RIVER, FORD, BRIDGE, BUILDING, FIELD, RAVINE, TENT, FENCE, PALISADE, CASTLE;
    /** Impassable for moving and retreating (rivers, except at fords and bridges). */
    public boolean impassable() { return this == RIVER; }
  }

  public static final class Hex implements Comparable<Hex> {
    public final int c, r;
    private Hex(int c, int r) { this.c = c; this.r = r; }
    public int x() { return (r % 2 == 1) ? 2 * c - 1 : 2 * c; }
    @Override public boolean equals(Object o) { return o instanceof Hex && ((Hex) o).c == c && ((Hex) o).r == r; }
    @Override public int hashCode() { return c * 131 + r; }
    @Override public String toString() { return c + "," + r; }
    @Override public int compareTo(Hex o) { return r != o.r ? Integer.compare(r, o.r) : Integer.compare(c, o.c); }
  }

  private static final Map<Long, Hex> HEXES = new HashMap<>();
  /** Hexes on and near any battlefield, made once: hex() is asked millions of times a turn by the turn planner, from
   *  several threads (a plain HashMap is not safe for that). Others (far off the board) are made on demand, under a lock. */
  private static final int GRID_MIN = -4, GRID_SIZE = 48;
  private static final Hex[][] GRID = new Hex[GRID_SIZE][GRID_SIZE];
  static { for (int c = 0; c < GRID_SIZE; c++) for (int r = 0; r < GRID_SIZE; r++) GRID[c][r] = new Hex(c + GRID_MIN, r + GRID_MIN); }
  public static Hex hex(int c, int r) {
    int gc = c - GRID_MIN, gr = r - GRID_MIN;
    if (gc >= 0 && gc < GRID_SIZE && gr >= 0 && gr < GRID_SIZE) return GRID[gc][gr];
    synchronized (HEXES) { return HEXES.computeIfAbsent(((long) c << 32) | (r & 0xffffffffL), k -> new Hex(c, r)); }
  }
  public static Hex parse(String s) { String[] p = s.trim().split(","); return hex(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim())); }

  public final int cols, rows;
  /** Section boundaries in doubled-x: left section x <= leftMax, centre leftMin..rightMax ... see sectionsOf. */
  private final int leftEdgeX, rightEdgeX;
  private final Map<Hex, Terrain> terrain = new HashMap<>();
  private final Map<Hex, String> labels = new HashMap<>();
  /** Hexes a scenario makes impassable whatever their tile (e.g. steep hills). */
  private final Set<Hex> blocked = new HashSet<>();
  public void block(Hex h) { blocked.add(h); }
  /** Impassable for moving, retreating, evading and escaping. */
  public boolean impassable(Hex h) { return terrain(h).impassable() || blocked.contains(h); }
  public boolean blocked(Hex h) { return blocked.contains(h); }
  /** Ramparts: hex -> set of neighbour hexes whose shared hexside is a forward-facing rampart side. */
  private final Map<Hex, Set<Hex>> ramparts = new HashMap<>();

  public Board(int cols, int rows) {
    this.cols = cols; this.rows = rows;
    // The CCSB board (12 x 11): odd rows 12 hexes, even rows 11 with a half-hex at each end (off the battlefield).
    // The dotted lines run through the short-row hexes 4 and 8 (doubled x 8 and 16), as printed on the GMT map.
    if (cols == 12) { leftEdgeX = 8; rightEdgeX = 16; return; }
    // The CCA board (13 x 9): the dotted lines run through the long-row hexes 5 and 9 (doubled x 9 and 17), as printed
    // on the GMT map; those hexes are in two sections, the short-row hexes either side of a line in one.
    int third = (cols - 1) / 3;       // 4 for 13
    leftEdgeX = 2 * third + 1;        // 9
    rightEdgeX = 2 * (cols - third) - 1;  // 17
  }
  /** Doubled x of the two dotted section lines. */
  public int[] sectionLines() { return new int[] { leftEdgeX, rightEdgeX }; }
  public boolean isEpic() { return false; }

  public boolean onBoard(Hex h) {
    if (h.r < 1 || h.r > rows || h.c < 1) return false;
    return h.c <= ((h.r % 2 == 1) ? cols : cols - 1);
  }
  /** The hex's coordinate (Memoir '44's scheme, A1 the bottom left hex; a lower-case letter on the short rows), as the
   *  log and the board's Hex coordinates option show it (cc-ue-core standards, "The battle log"). */
  public String coord(Hex h) {
    int i = h.c - 1; String col = "";
    do { col = (char) ('A' + i % 26) + col; i = i / 26 - 1; } while (i >= 0);
    return (h.r % 2 == 1 ? col : col.toLowerCase(java.util.Locale.ROOT)) + (rows - h.r + 1);
  }
  public List<Hex> allHexes() {
    List<Hex> l = new ArrayList<>();
    for (int r = 1; r <= rows; r++) for (int c = 1; c <= ((r % 2 == 1) ? cols : cols - 1); c++) l.add(hex(c, r));
    return l;
  }

  public Terrain terrain(Hex h) { return terrain.getOrDefault(h, Terrain.CLEAR); }
  /** A fingerprint of the terrain (catch-up: whether a start-of-turn check razed anything). */
  int terrainSig() { return terrain.hashCode(); }
  public void setTerrain(Hex h, Terrain t) { if (t == Terrain.CLEAR) terrain.remove(h); else terrain.put(h, t); }
  public String label(Hex h) { return labels.get(h); }
  public void setLabel(Hex h, String s) { labels.put(h, s); }
  public void addRampart(Hex h, Hex facing) { ramparts.computeIfAbsent(h, k -> new HashSet<>()).add(facing); }
  public boolean rampartsBetween(Hex h, Hex from) { Set<Hex> s = ramparts.get(h); return s != null && s.contains(from); }
  public boolean hasRamparts(Hex h) { return ramparts.containsKey(h); }

  /** The neighbour across a hexside named by screen direction (E, NE, NW, W, SW, SE); rows may run off the board. */
  public static Hex step(Hex h, String dir) {
    int x = h.x(), r = h.r;
    switch (dir) {
      case "E": x += 2; break; case "W": x -= 2; break;
      case "NE": x += 1; r -= 1; break; case "NW": x -= 1; r -= 1; break;
      case "SE": x += 1; r += 1; break; case "SW": x -= 1; r += 1; break;
      default: throw new IllegalArgumentException("Bad direction " + dir);
    }
    if (x < 1 && r % 2 == 1) return null;
    return fromX(x, r);
  }
  /** The turn planner's copies (GameCopy): the same tiles, labels, blocked hexes and ramparts as {@code o}. */
  void copyFrom(Board o) {
    terrain.clear(); terrain.putAll(o.terrain); labels.clear(); labels.putAll(o.labels);
    blocked.clear(); blocked.addAll(o.blocked); copyRamparts(o);
  }
  void copyRamparts(Board o) { ramparts.clear(); for (Map.Entry<Hex, Set<Hex>> e : o.ramparts.entrySet()) ramparts.put(e.getKey(), new HashSet<>(e.getValue())); }
  /** Fortified hexsides of a hex (the neighbours across them). */
  public Set<Hex> ramparts(Hex h) { return ramparts.getOrDefault(h, Collections.emptySet()); }
  public static Hex fromX(int x, int r) { return hex((r % 2 == 1) ? (x + 1) / 2 : x / 2, r); }

  public List<Hex> neighbours(Hex h) {
    int x = h.x(); List<Hex> l = new ArrayList<>(6);
    int[][] d = { {-2, 0}, {2, 0}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1} };
    for (int[] dd : d) {
      int nx = x + dd[0], nr = h.r + dd[1];
      if (nr < 1 || nr > rows || nx < 1) continue;
      if (((nr % 2 == 1) && nx % 2 == 0) || ((nr % 2 == 0) && nx % 2 == 1)) continue;
      Hex n = fromX(nx, nr);
      if (onBoard(n)) l.add(n);
    }
    return l;
  }
  public boolean adjacent(Hex a, Hex b) { return distance(a, b) == 1; }
  public static int distance(Hex a, Hex b) {
    int dy = Math.abs(a.r - b.r), dx = Math.abs(a.x() - b.x());
    return dy + Math.max(0, (dx - dy) / 2);
  }
  /** Neighbours one row nearer the given side's baseline. */
  public List<Hex> rearNeighbours(Hex h, Side side) {
    List<Hex> l = new ArrayList<>();
    for (Hex n : neighbours(h)) if (n.r == h.r + side.homeStep()) l.add(n);
    return l;
  }
  public boolean isBaseline(Hex h, Side side) { return side == Side.TOP ? h.r == 1 : h.r == rows; }
  public int baselineRow(Side side) { return side == Side.TOP ? 1 : rows; }

  /** Screen sections: 0 = screen-left, 1 = centre, 2 = screen-right. A hex cut by a dotted line is in two. */
  public EnumSet<Section> screenSections(Hex h) {
    int x = h.x(); EnumSet<Section> s = EnumSet.noneOf(Section.class);
    if (x <= leftEdgeX) s.add(Section.SCREEN_LEFT);
    if (x >= leftEdgeX && x <= rightEdgeX) s.add(Section.CENTRE);
    if (x >= rightEdgeX) s.add(Section.SCREEN_RIGHT);
    return s;
  }
  public enum Section { SCREEN_LEFT, CENTRE, SCREEN_RIGHT }
  public enum Flank { LEFT, CENTER, RIGHT }

  /** Sections of a hex from a player's point of view (TOP player faces down, so his left is screen right). */
  public EnumSet<Flank> flanks(Hex h, Side side) {
    EnumSet<Flank> f = EnumSet.noneOf(Flank.class);
    for (Section s : screenSections(h)) {
      if (s == Section.CENTRE) f.add(Flank.CENTER);
      else if ((s == Section.SCREEN_LEFT) == (side == Side.BOTTOM)) f.add(Flank.LEFT);
      else f.add(Flank.RIGHT);
    }
    return f;
  }

  // ---- geometry for line of sight (pointy-top hexes, unit size) ----
  public static double[] centre(Hex h) { return new double[] { h.x() * Math.sqrt(3) / 2.0, h.r * 1.5 }; }
  /** Hex containing a point, or null if off board. */
  public Hex hexAt(double px, double py) {
    // brute force over nearby candidates (boards are small)
    int r0 = (int) Math.round(py / 1.5);
    Hex best = null; double bd = 1e9;
    for (int r = r0 - 1; r <= r0 + 1; r++) {
      if (r < 1 || r > rows) continue;
      int maxc = (r % 2 == 1) ? cols : cols - 1;
      for (int c = 1; c <= maxc; c++) {
        double[] ce = centre(hex(c, r));
        double d = (ce[0] - px) * (ce[0] - px) + (ce[1] - py) * (ce[1] - py);
        if (d < bd) { bd = d; best = hex(c, r); }
      }
    }
    if (best == null) return null;
    // outside the board's outer hex boundary?  Nearest-centre test: if nearest centre is farther than hex radius, off-board.
    return bd <= 1.0 + 1e-9 ? best : null;
  }
}
