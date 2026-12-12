// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Msg;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Board.Section;
import ccsbue.engine.Board.Terrain;
import ccue.engine.Side;
import java.util.*;

/**
 * Scenario victory objectives (the "objective:" lines), checked at the start of each turn and after a unit moves:
 *   temp      1 temporary banner per unit of the side in the zone; gained at the start of the side's turn, lost as soon
 *             as a turn starts with fewer units there
 *   perm      1 permanent banner the first time a unit of the side is on each hex of the zone (start of its turn)
 *   exit      a unit (of kind=) that ends a move in the zone is removed from the battlefield for 1 banner
 *   majority  1 temporary banner while the side has more units in the zone than the enemy (BOTH: either side)
 *   sections  1 banner at the start of the side's turn for each section with no enemy unit (line hexes are centre)
 *   presence  1 banner at the start of the side's turn when it has at least min= units in the zone
 *   absent    1 banner at the start of the side's turn when the enemy has no unit in the zone
 *   draw      the side draws a Command card at the end of its turn only with at least min= units in the zone
 * Zones: hexes=c,r;c,r…  or  zone=SIDE (land hexes joined to that side's baseline without crossing water)  or
 * terrain=HILL. Options: kind=ASP, min=N, from=N (the side's turn from which it counts), banners=N.
 */
final class Objectives {
  private Objectives() {}

  static boolean water(Terrain t) { return t == Terrain.RIVER || t == Terrain.FORD || t == Terrain.BRIDGE; }
  /** A river hex for a zone's edge: also a ford that SHALLOW_FORDS made clear ground (G04: "across the river" must
   *  not run over the fords). */
  static boolean water(Game g, Hex h) { return water(g.board.terrain(h)) || g.options().contains(Game.HELD_START) && g.scenario.terrain.get(h) == Terrain.FORD; }   // older games replay as played

  /** The zone of an objective (computed once from the starting board, for the game's own rules: see water(Game, Hex)). */
  static Set<Hex> zone(Game g, Scenario.Objective o) {
    boolean fords = g.options().contains(Game.HELD_START);
    if (o.cached != null && o.cachedFords == fords) return o.cached;
    o.cachedFords = fords;
    Set<Hex> z = new LinkedHashSet<>(o.hexes);
    if (o.terrain != null) for (Hex h : g.board.allHexes()) if (g.board.terrain(h) == o.terrain) z.add(h);
    if (o.zoneSide != null) {
      Deque<Hex> q = new ArrayDeque<>();
      for (Hex h : g.board.allHexes()) if (g.board.isBaseline(h, o.zoneSide) && !water(g, h) && !g.board.blocked(h)) { z.add(h); q.add(h); }
      while (!q.isEmpty()) for (Hex n : g.board.neighbours(q.poll())) if (!water(g, n) && !g.board.blocked(n) && z.add(n)) q.add(n);
    }
    return o.cached = z;
  }

  static int count(Game g, Scenario.Objective o, Side s) {
    Set<Hex> z = zone(g, o); int n = 0;
    for (Piece p : g.pieces()) if (!p.gone && p.hex != null && !p.isLeader() && p.side == s && z.contains(p.hex) && (o.kind == null || p.kind == o.kind)) n++;
    return n;
  }

  /** Start of a turn: the active side scores; temporary banners are recounted for both sides. */
  static void turnStart(Game g) {
    List<Scenario.Objective> os = g.scenario.objectives;
    for (int i = 0; i < os.size() && g.phase != Game.Phase.OVER; i++) {
      Scenario.Objective o = os.get(i);
      for (Side s : Side.values()) {
        if (o.side != null && o.side != s) continue;
        boolean mine = s == g.active, counts = g.sideTurns.getOrDefault(s, 0) + 1 >= o.from;
        switch (o.mode) {
          case "temp": { int n = counts ? count(g, o, s) * o.banners : 0; setHeld(g, i, s, mine ? n : Math.min(n, held(g, i, s))); break; }
          case "majority": { int n = counts && count(g, o, s) > count(g, o, s.other()) ? o.banners : 0; setHeld(g, i, s, mine ? n : Math.min(n, held(g, i, s))); break; }
          case "perm":
            if (mine && counts) for (Hex h : zone(g, o)) {
              Piece u = g.unitAt(h);
              if (u != null && u.side == s && (o.kind == null || u.kind == o.kind) && g.scored.add("obj" + i + ":" + h)) {
                if (o.remove) { g.board.setTerrain(h, Terrain.CLEAR); g.log("log.razed", h); }
                gain(g, s, o.banners, Msg.of("banner.objective", h));
              }
            }
            break;
          case "sections":
            if (mine && counts) for (Section sec : Section.values()) {
              boolean empty = true;
              for (Piece p : g.pieces()) if (!p.gone && p.hex != null && !p.isLeader() && p.side == s.other() && home(g, p.hex) == sec) { empty = false; break; }
              if (empty) gain(g, s, o.banners, Msg.of("banner.section", Msg.k("section." + sec.name())));
            }
            break;
          case "presence": if (mine && counts && count(g, o, s) >= o.min) gain(g, s, o.banners, Msg.of("banner.zone")); break;
          case "absent": if (mine && counts && count(g, o, s.other()) == 0) gain(g, s, o.banners, Msg.of("banner.zone")); break;
          case "drain":   // the enemy loses banners= H&F at the start of the side's turn while it has min= units in the zone (MY01)
            if (mine && counts && count(g, o, s) >= o.min) { g.log("log.drain", s.other(), o.banners); g.loseHonor(s.other(), o.banners); }
            break;
          default:
        }
      }
    }
  }
  /** The set-up (core standard "The set-up shows the banners held at the start"): every "at turn start" objective that
   *  gives temporary banners (temp, majority) is evaluated for both sides on the set-up itself, so a side occupying one
   *  holds it before the battle begins and keeps it into its first turn, instead of waiting for that turn. */
  static void setupHeld(Game g) {
    List<Scenario.Objective> os = g.scenario.objectives;
    for (int i = 0; i < os.size() && g.phase != Game.Phase.OVER; i++) {
      Scenario.Objective o = os.get(i);
      if (!o.mode.equals("temp") && !o.mode.equals("majority")) continue;
      for (Side s : Side.values()) {
        if ((o.side != null && o.side != s) || g.sideTurns.getOrDefault(s, 0) + 1 < o.from) continue;
        int n = o.mode.equals("temp") ? count(g, o, s) * o.banners : count(g, o, s) > count(g, o, s.other()) ? o.banners : 0;
        setHeld(g, i, s, n, "log.heldStart");
      }
    }
  }
  /** A side with "required" objectives wins only once it has scored every hex of them (MY07). */
  static boolean requiredMet(Game g, Side s) {
    List<Scenario.Objective> os = g.scenario.objectives;
    for (int i = 0; i < os.size(); i++) {
      Scenario.Objective o = os.get(i);
      if (!o.required || (o.side != null && o.side != s)) continue;
      for (Hex h : zone(g, o)) if (!g.scored.contains("obj" + i + ":" + h)) return false;
    }
    return true;
  }
  /** Scenario rule ("draw" objective): the side draws its Command card only with at least min= units in the zone. */
  static boolean mayDraw(Game g, Side s) {
    for (Scenario.Objective o : g.scenario.objectives) if (o.mode.equals("draw") && (o.side == null || o.side == s) && count(g, o, s) < o.min) return false;
    return true;
  }
  /** A unit ended a move: exit objectives remove it for a banner. */
  static void moved(Game g, Piece p) {
    if (p.gone || p.isLeader() || p.hex == null) return;
    Scenario sc = g.scenario;
    if (sc.winTent == p.side && g.tentDeployed(p.side.other()) && p.hex.equals(sc.tent.get(p.side.other()))) { g.suddenWin(p.side, "log.winTent"); return; }   // MY03
    if (sc.tentRushMove && sc.tentRushSide == p.side) g.tentRush();
    for (Scenario.Objective o : g.scenario.objectives) {
      if (!o.mode.equals("exit") || (o.side != null && o.side != p.side) || (o.kind != null && p.kind != o.kind) || !zone(g, o).contains(p.hex)) continue;
      Piece led = g.attachedLeader(p);
      g.log("log.objectiveExit", Msg.p(p));
      p.gone = true; p.hex = null;
      if (led != null) { led.gone = true; led.hex = null; }
      gain(g, p.side, o.banners, Msg.of("banner.exit", Msg.p(p)));
      return;
    }
  }
  /** Line hexes count as centre for these objectives. */
  static Section home(Game g, Hex h) { EnumSet<Section> s = g.board.screenSections(h); return s.contains(Section.CENTRE) ? Section.CENTRE : s.iterator().next(); }

  static void gain(Game g, Side s, int n, Msg why) {
    g.objectiveBanner = true;
    try { for (int k = 0; k < n && g.phase != Game.Phase.OVER; k++) g.gainBanner(s, why); } finally { g.objectiveBanner = false; }
  }
  static int held(Game g, int i, Side s) { return g.objectiveHeld.getOrDefault(i + ":" + s, 0); }
  static void setHeld(Game g, int i, Side s, int n) { setHeld(g, i, s, n, "log.tempBanners"); }
  static void setHeld(Game g, int i, Side s, int n, String key) {
    int was = held(g, i, s);
    if (n == was) return;
    g.objectiveHeld.put(i + ":" + s, n);
    g.banners.put(s, g.banners.get(s) + n - was);
    g.log(key, s, n, g.banners.get(s), g.scenario.banners);
    g.objectiveBanner = true;
    try { g.checkVictory(); } finally { g.objectiveBanner = false; }
  }
}
