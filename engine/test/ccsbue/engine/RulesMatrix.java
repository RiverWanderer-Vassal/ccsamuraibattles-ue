// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccsbue.engine.Board.Terrain;
import ccue.engine.Side;
import ccsbue.engine.Types.Kind;
import java.util.*;

/**
 * Rules matrix (UE common elements item 10): the engine's battle dice checked against an oracle typed in from the
 * module's own reference charts (art ChartUnit1Base950.png, the Reference Card: close combat dice and ranged "Hold"
 * dice; ChartTerrainBase950.png, the Terrain Effects Chart: the maximum dice out of and into each terrain), kept apart
 * from the engine's rules. Every unit type x the attacker's terrain x the target's terrain x close or ranged combat.
 *   java -cp <engine classes> ccsbue.engine.RulesMatrix        (prints ALL n CASES AGREE, or each disagreement)
 */
public final class RulesMatrix {
  // ---- the oracle (typed from the charts; do not derive from the engine) ----
  static final Map<String, Integer> CLOSE = new HashMap<>(), HOLD = new HashMap<>();
  static {
    CLOSE.put("SSPC", 4); CLOSE.put("SBC", 3); CLOSE.put("SSP", 4); CLOSE.put("SB", 3); CLOSE.put("ASP", 3); CLOSE.put("AB", 2); CLOSE.put("AA", 2); CLOSE.put("LI", 2);
    HOLD.put("SBC", 3); HOLD.put("SB", 3); HOLD.put("AB", 2); HOLD.put("AA", 2);   // AA: 2 at range 2-3 (tested at 2)
  }
  static final int NA = 0, ANY = 99;
  /** Maximum dice battling OUT of terrain t: cav = cavalry attacker, close = close combat. */
  static int out(Terrain t, boolean cav, boolean close) {
    switch (t) {
      case FOREST: return 2;
      case HILL: return close ? 3 : ANY;
      case FORD: return close ? 2 : 1;
      case BUILDING: return cav ? 1 : close ? 2 : 1;
      case FIELD: return cav ? 2 : ANY;
      case RAVINE: return 1;
      case FENCE: case PALISADE: return 2;
      case CASTLE: return cav ? NA : 3;
      default: return ANY;   // countryside, bridge
    }
  }
  /** Maximum dice battling INTO terrain t (attacker on terrain from). */
  static int into(Terrain t, Terrain from, boolean cav, boolean close) {
    switch (t) {
      case FOREST: return close ? 2 : 1;
      case HILL: return close && from != Terrain.HILL ? 2 : ANY;   // close combat into a hill from below
      case FORD: return 2;
      case BUILDING: return close ? 2 : 1;
      case FIELD: return cav ? 2 : ANY;
      case RAVINE: return close ? (cav ? 1 : 2) : 1;
      case FENCE: case PALISADE: return 2;
      case CASTLE: return close ? (cav ? NA : 2) : 1;
      default: return ANY;
    }
  }

  /** The rules as new games play them (every new-games option). */
  static final String NEW = "|" + String.join("|", Arrays.copyOfRange(Game.NEW_GAMES, 1, Game.NEW_GAMES.length));
  // ---- movement (Reference Card: Move column; Terrain Effects Chart: Movement Effects) ----
  static final Map<String, Integer> MOVE = new HashMap<>();
  static {
    MOVE.put("SSPC", 2); MOVE.put("SBC", 2); MOVE.put("SSP", 1); MOVE.put("SB", 1); MOVE.put("ASP", 2); MOVE.put("AB", 2); MOVE.put("AA", 2); MOVE.put("LI", 2);
  }
  /** A unit or Leader entering it must stop. */
  static boolean stops(Terrain t) { return t == Terrain.FOREST || t == Terrain.FORD || t == Terrain.BUILDING || t == Terrain.FIELD || t == Terrain.RAVINE || t == Terrain.FENCE || t == Terrain.PALISADE || t == Terrain.CASTLE; }
  /** May still battle after moving onto it (1 hex). */
  static boolean battleAfterEntering(String k, Terrain t) {
    boolean cav = k.endsWith("C");
    if (k.equals("AA")) return false;   // no battle if it moves
    if (t == Terrain.BUILDING || t == Terrain.RAVINE || t == Terrain.CASTLE) return false;
    if (cav && (t == Terrain.FENCE || t == Terrain.PALISADE)) return false;
    return true;
  }
  /** Each unit type onto each terrain: can it go on through, and may it battle after entering? */
  static int[] movement(Terrain[] ts) {
    int cases = 0, bad = 0;
    for (String k : MOVE.keySet().stream().sorted().toArray(String[]::new)) for (Terrain t : ts) {
      if (t == Terrain.CLEAR) continue;
      // reach: 6,8 -> 6,7 (terrain t) -> 6,6 (clear)
      // the only way to 6,6 in 2 hexes is through 6,7: the other shared neighbours are river (impassable)
      List<String> l = new ArrayList<>(Arrays.asList("unit: BOTTOM " + k + " 6,8", "unit: TOP ASP 1,1", "terrain: " + t + " 6,7"));
      Game probe = ScriptedRules.game("unit: TOP ASP 1,1", "unit: BOTTOM ASP 1,11");
      for (Board.Hex n : probe.board.neighbours(Board.parse("6,8"))) if (probe.board.neighbours(Board.parse("6,6")).contains(n) && !n.equals(Board.parse("6,7"))) l.add("terrain: RIVER " + n);
      Game g = ScriptedRules.gameO(NEW, 0, 0, l.toArray(new String[0]));
      Piece u = ScriptedRules.at(g, "6,8");
      ScriptedRules.play(g, Card.ORDER_2_CENTER); ScriptedRules.order(g, u);
      Map<Board.Hex, Integer> d = g.destinations(u);
      boolean want1 = true, want2 = MOVE.get(k) >= 2 && !stops(t);
      boolean got1 = d.containsKey(Board.parse("6,7")), got2 = d.containsKey(Board.parse("6,6"));
      cases += 2;
      if (got1 != want1) { bad++; System.out.println("DIFF move " + k + " onto " + t + ": chart " + want1 + ", engine " + got1); }
      if (got2 != want2) { bad++; System.out.println("DIFF move " + k + " through " + t + ": chart " + want2 + ", engine " + got2); }
      // battle after entering: enemy adjacent to the terrain hex
      Game b = ScriptedRules.gameO(NEW, 0, 0, "unit: BOTTOM " + k + " 6,8", "unit: TOP ASP 6,6", "unit: TOP ASP 1,1", "terrain: " + t + " 6,7");
      Piece v = ScriptedRules.at(b, "6,8");
      ScriptedRules.play(b, Card.ORDER_2_CENTER); ScriptedRules.order(b, v);
      ScriptedRules.move(b, v, "6,7"); ScriptedRules.movesDone(b);
      boolean wantB = battleAfterEntering(k, t), gotB = b.phase() == Game.Phase.COMBAT && b.targets(v).contains(Board.parse("6,6"));
      cases++;
      if (gotB != wantB) { bad++; System.out.println("DIFF battle " + k + " after entering " + t + ": chart " + wantB + ", engine " + gotB); }
    }
    return new int[] { cases, bad };
  }

  // ---- cards: every Command card played on the first turn of every ready scenario, both sides ----
  static int[] cards() {
    int cases = 0, bad = 0, notOffered = 0;
    java.io.File dir = new java.io.File(System.getProperty("scenarios", "engine/src/ccsbue/scenarios"));
    String[] files = dir.list((x, n) -> n.endsWith(".txt") && !n.contains("notes"));
    Arrays.sort(files);
    for (String f : files) {
      Scenario sc;
      try { sc = Scenario.parse(new String(java.nio.file.Files.readAllBytes(new java.io.File(dir, f).toPath()), "UTF-8")); } catch (java.io.IOException e) { throw new RuntimeException(e); }
      if (!sc.ready()) continue;
      for (Card c : Card.values()) {
        if (c.isHidden()) continue;   // hidden hands' stand-ins
        Random r = new Random(c.ordinal() * 31L + f.hashCode());
        Game g = new Game(sc, r); g.start();
        RandomPlayer p = new RandomPlayer(r);
        int guard = 0;
        while (g.phase() != Game.Phase.OVER && (g.decision() == null || g.decision().kind != Decision.Kind.PLAY_CARD) && guard++ < 200) try { g.apply(p.choose(g)); } catch (IllegalArgumentException e) { }
        if (g.decision() == null || g.decision().kind != Decision.Kind.PLAY_CARD) continue;
        Side s = g.active();
        List<Card> h = g.hands.get(s); h.set(0, c);
        g.decision().cards.clear(); g.decision().cards.addAll(h);   // (as dealt: the engine decides what may be played)
        cases++;
        try {
          g.apply(new Action(Action.Type.PLAY_CARD, c.name()));
        } catch (IllegalArgumentException e) { notOffered++; continue; }   // e.g. First Strike: not for one's own turn
        int steps = 0, rejects = 0;
        try {
          while (g.phase() != Game.Phase.OVER && g.active() == s && steps < 3000 && rejects < 300) {
            try { g.apply(p.choose(g)); steps++; rejects = 0; } catch (IllegalArgumentException e) { rejects++; }
          }
          if (g.phase() != Game.Phase.OVER && g.active() == s) { bad++; System.out.println("DIFF card " + c + " in " + f + ": the turn did not end (" + g.decision() + ")"); }
        } catch (RuntimeException e) { bad++; System.out.println("DIFF card " + c + " in " + f + ": " + e); }
      }
    }
    System.out.println("cards: " + cases + " played on turn 1 (" + notOffered + " not playable then, as First Strike)");
    return new int[] { cases, bad };
  }

  public static void main(String[] a) {
    Terrain[] ts = { Terrain.CLEAR, Terrain.FOREST, Terrain.HILL, Terrain.FORD, Terrain.BRIDGE, Terrain.BUILDING, Terrain.FIELD, Terrain.RAVINE, Terrain.FENCE, Terrain.PALISADE, Terrain.CASTLE };
    int cases = 0, bad = 0;
    for (String k : CLOSE.keySet().stream().sorted().toArray(String[]::new)) for (Terrain ta : ts) for (Terrain tt : ts) for (boolean close : new boolean[] { true, false }) {
      if (!close && !HOLD.containsKey(k)) continue;
      boolean cav = Kind.valueOf(k).cavalry();
      int base = close ? CLOSE.get(k) : HOLD.get(k);
      int want = Math.min(base, Math.min(out(ta, cav, close), into(tt, ta, cav, close)));
      String th = close ? "6,5" : "6,4";
      List<String> lines = new ArrayList<>(Arrays.asList("unit: BOTTOM " + k + " 6,6", "unit: TOP ASP " + th, "unit: TOP ASP 1,1"));
      if (ta != Terrain.CLEAR) lines.add("terrain: " + ta + " 6,6");
      if (tt != Terrain.CLEAR) lines.add("terrain: " + tt + " " + th);
      Game g = ScriptedRules.gameO(NEW, 0, 0, lines.toArray(new String[0]));
      Piece u = ScriptedRules.at(g, "6,6");
      ScriptedRules.play(g, Card.ORDER_2_CENTER); ScriptedRules.order(g, u); ScriptedRules.movesDone(g);
      Board.Hex t = Board.parse(th);
      int got = g.phase() == Game.Phase.COMBAT && g.targets(u).contains(t) ? g.previewDice(u, t) : 0;
      cases++;
      if (got != want) { bad++; System.out.println("DIFF " + k + " " + (close ? "close" : "ranged") + " from " + ta + " into " + tt + ": chart " + want + ", engine " + got); }
    }
    int[] mv = movement(ts); cases += mv[0]; bad += mv[1];
    int[] cd = cards(); cases += cd[0]; bad += cd[1];
    System.out.println(bad == 0 ? "ALL " + cases + " CASES AGREE" : bad + " of " + cases + " cases differ");
    if (bad > 0) System.exit(1);
  }
}
