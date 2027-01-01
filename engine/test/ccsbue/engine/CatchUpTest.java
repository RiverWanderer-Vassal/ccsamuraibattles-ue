// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/**
 * Catch-up (core InGameRules): random games over the scenarios given, taking every catch-up offered. Checks that it
 * starts for the side whose turn just ended, at its own turn number; that a piece which had moved does not move again,
 * one that had battled does not battle again and no order is taken back; that it ends at the other side's card play with
 * the turn number moved on once; the H&F total (Soak's invariants); and that the game replays to the same log.
 * Usage: CatchUpTest games scenario.txt...
 */
public final class CatchUpTest {
  public static void main(String[] a) throws Exception {
    int games = Integer.parseInt(a[0]); int empty = 0, fails = 0, started = 0, ended = 0, acted = 0, offered = 0;
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready()) continue;
      for (int k = 0; k < games; k++) {
        Random r = new Random(k * 104729L + i * 31);
        Game g = new Game(sc, r); RandomPlayer pl = new RandomPlayer(r);
        try {
          g.start();
          int steps = 0, rejects = 0; Side cuSide = null; int cuTurn = 0; Set<Integer> tried = new HashSet<>(), moved = new HashSet<>(), battled = new HashSet<>(), ordered = new HashSet<>();
          while (g.phase() != Game.Phase.OVER && steps < 30000) {
            if (cuSide == null && g.catchUpAvailable() && !tried.contains(g.historySize())) {
              tried.add(g.historySize());
              offered++;
              Side s = g.catchUpSide();
              if (r.nextInt(3) > 0) {
                int t = g.turn();
                g.apply(new Action(Action.Type.OVERRIDE, "CATCHUP", s.name(), "test"));
                if (!g.catchingUp()) {   // nothing was left to do: it ended at once (the module greys the item then)
                  need(g.phase() == Game.Phase.OVER || g.active() == s.other() && g.turn() == t, "empty catch-up: active " + g.active() + " turn " + g.turn());
                  empty++; steps++; Soak.check(g); continue;
                }
                need(g.active() == s && g.turn() == t - 1, "catch-up side/turn " + g.active() + " " + g.turn() + " wanted " + s + " " + (t - 1));
                started++; cuSide = s; cuTurn = t - 1; moved.clear(); battled.clear(); ordered.clear();
                for (Piece p : g.pieces()) { if (p.moved > 0) moved.add(p.id); if (p.battled) battled.add(p.id); if (p.ordered) ordered.add(p.id); }
                if (!g.catchingUp()) { ended++; cuSide = null; }
                steps++; Soak.check(g); continue;
              }
            }
            Action x = pl.choose(g);
            try { g.apply(x); rejects = 0; }
            catch (IllegalArgumentException e) { if (++rejects > 200) throw new IllegalStateException("stuck at " + g.decision() + " last " + x + ": " + e.getMessage()); continue; }
            steps++;
            if (cuSide != null) {
              if (g.catchingUp()) {
                acted++;
                for (Piece p : g.pieces()) {
                  need(!(moved.contains(p.id) && p.moved > 0 && p.hex != null && x.type == Action.Type.MOVE && x.intArg(0) == p.id), "moved twice: " + p);
                  if (battled.contains(p.id)) need(p.battled, "battled flag lost: " + p);
                  if (ordered.contains(p.id)) need(p.ordered || p.gone, "order taken back: " + p);
                }
              } else if (g.phase() != Game.Phase.OVER) {
                need(g.active() == cuSide.other(), "after catch-up: active " + g.active());
                need(g.turn() == cuTurn + 1, "after catch-up: turn " + g.turn() + " wanted " + (cuTurn + 1));
                ended++; cuSide = null;
              } else { ended++; cuSide = null; }
            }
            Soak.check(g);
          }
          if (g.phase() != Game.Phase.OVER) throw new IllegalStateException("did not finish (turn " + g.turn() + ")");
          Game rep = Game.replay(sc, g.encodedHistory());
          need(rep.log().equals(g.log()), "replay differs");
        } catch (Throwable e) {
          fails++; System.out.println("FAIL " + sc.code + " game " + k + ": " + e);
          if (fails <= 2) { e.printStackTrace(System.out); List<String> l = g.log(); for (int j = Math.max(0, l.size() - 20); j < l.size(); j++) System.out.println("   " + l.get(j)); }
        }
      }
    }
    System.out.println("catch-ups offered " + offered + ", started " + started + ", empty " + empty + ", ended " + ended + ", steps taken in them " + acted);
    if (started == 0 || acted == 0) { System.out.println("FAILED: no catch-up was played"); System.exit(1); }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
  static void need(boolean ok, String what) { if (!ok) throw new IllegalStateException(what); }
}
