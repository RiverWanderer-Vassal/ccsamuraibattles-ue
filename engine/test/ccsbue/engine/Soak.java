// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/** Random-game soak: every scenario given, N games each; invariants checked after every action; replays must match. */
public final class Soak {
  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]); int fails = 0, total = 0, skipped = 0;
    Map<String, int[]> results = new TreeMap<>();
    Map<String, Integer> hits = new TreeMap<>();
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready() && !"1".equals(System.getProperty("all"))) { skipped++; continue; }
      for (int k = 0; k < games; k++) {
        total++;
        Random r = new Random(k * 7919L + i);
        Game g = new Game(sc, r);
        RandomPlayer pl = new RandomPlayer(r);
        try {
          String op = System.getProperty("opts");   // e.g. -Dopts=CONFIRM_ROLLS or SOLO:CDG
          if (op != null && !op.isEmpty()) g.start(new TreeSet<>(Arrays.asList(op.split(",")))); else g.start();
          int steps = 0, rejects = 0;
          while (g.phase() != Game.Phase.OVER && steps < 30000) {   // one more step a turn since End turn before the draw (0.0.58)
            Action x = pl.choose(g);
            try { g.apply(x); rejects = 0; }
            catch (IllegalArgumentException e) {   // a random choice the engine rejects: try another
              if (++rejects > 200) throw new IllegalStateException("stuck at " + g.decision() + " last " + x + ": " + e.getMessage() + " procs=" + g.procs);
              continue;
            }
            steps++;
            check(g);
          }
          if (g.phase() != Game.Phase.OVER) throw new IllegalStateException("did not finish in " + steps + " steps (turn " + g.turn() + ", " + g.decision() + ")");
          String gp = System.getProperty("grep");
          if (gp != null) for (String l : g.log()) for (String kw : gp.split(",")) if (l.contains(kw)) hits.merge(sc.code + " '" + kw + "'", 1, Integer::sum);
          Game rep = Game.replay(sc, g.encodedHistory());
          if (!rep.log().equals(g.log())) throw new IllegalStateException("replay differs");
          int[] res = results.computeIfAbsent(sc.code, x -> new int[3]);
          res[g.isDraw() ? 2 : g.winner() == Side.TOP ? 0 : 1]++;
        } catch (Throwable e) {
          fails++;
          System.out.println("FAIL " + sc.code + " game " + k + ": " + e);
          if (fails <= 3) { e.printStackTrace(System.out); List<String> l = g.log(); for (int j = Math.max(0, l.size() - 25); j < l.size(); j++) System.out.println("   " + l.get(j)); System.out.println("   decision: " + g.decision()); }
        }
      }
    }
    for (Map.Entry<String, int[]> e : results.entrySet()) System.out.println(e.getKey() + ": top " + e.getValue()[0] + ", bottom " + e.getValue()[1] + ", draw " + e.getValue()[2]);
    for (Map.Entry<String, Integer> e : hits.entrySet()) System.out.println("  log " + e.getKey() + ": " + e.getValue());
    System.out.println("Scenarios not yet ready (TODOs): " + skipped);
    System.out.println("routes checked " + routes + " (" + bent + " not straight)");
    System.out.println(fails == 0 ? "ALL " + total + " GAMES OK" : fails + " of " + total + " FAILED");
    if (fails == 0) System.out.println("ALL OK");
    if (fails > 0) System.exit(1);
  }
  static long routes, bent;
  static void check(Game g) {
    int tokens = g.pool() + g.honor(Side.TOP) + g.honor(Side.BOTTOM) + g.tokensOnCards();
    if (tokens != Game.TOKENS) throw new IllegalStateException("H&F tokens " + tokens);
    if (g.honor(Side.TOP) < 0 || g.honor(Side.BOTTOM) < 0 || g.pool() < 0) throw new IllegalStateException("negative H&F");
    for (Piece p : g.pieces()) {   // each way this turn goes hex by hex (a move's legal route, ground taken, retreats) to where the piece is
      List<Board.Hex> w = g.route(p.id); if (w == null) continue;
      for (int j = 1; j < w.size(); j++) if (Board.distance(w.get(j - 1), w.get(j)) != 1) throw new IllegalStateException("route not hex by hex: " + p + " " + w);
      if (!p.gone && p.hex != null && !w.get(w.size() - 1).equals(p.hex)) throw new IllegalStateException("route does not end where " + p + " is: " + w);
      for (int j = 1; j < w.size() - 1; j++) if (g.board.terrain(w.get(j)).impassable()) throw new IllegalStateException("route through impassable ground: " + p + " " + w);
      routes++; if (w.size() - 1 > Board.distance(w.get(0), w.get(w.size() - 1))) bent++;
    }
    Set<Board.Hex> units = new HashSet<>(), leaders = new HashSet<>();
    for (Piece p : g.pieces()) {
      if (p.gone || (p.hex == null && p.reserve != null)) continue;
      if (p.hex == null || !g.board.onBoard(p.hex)) throw new IllegalStateException("off board " + p);
      if (g.board.impassable(p.hex)) throw new IllegalStateException("on impassable " + p);
      if (p.isLeader()) { if (!leaders.add(p.hex)) throw new IllegalStateException("two leaders " + p.hex); }
      else { if (!units.add(p.hex)) throw new IllegalStateException("two units " + p.hex); if (p.blocks < 1 || p.blocks > p.startBlocks) throw new IllegalStateException("blocks " + p); }
    }
  }
}
