// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import java.nio.file.*;
import java.util.*;

/**
 * Point-and-click retreats: random games; at each flags or retreat decision the plan's ends are worked out, each end's
 * actions are applied to a copy and must leave the unit on that hex with its retreat over, and the way the game then
 * actually goes must end on one of the plan's hexes (or lose the unit). Args: games per scenario, scenario files.
 */
public final class RetreatPlanTest {
  public static void main(String[] a) throws Exception {
    long worst = 0; int worstAt = 0;
    int games = Integer.parseInt(a[0]), plans = 0, ends = 0, choices = 0, fails = 0, followed = 0;
    for (int i = 1; i < a.length; i++) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(a[i])), "UTF-8"));
      if (!sc.ready()) continue;
      for (int k = 0; k < games; k++) {
        Random r = new Random(k * 104729L + i);
        Game g = new Game(sc, r);
        RandomPlayer pl = new RandomPlayer(r);
        g.start();
        int steps = 0, rejects = 0, watch = -1, watchLog = 0; Board.Hex watchFrom = null; Set<Board.Hex> want = null; List<String> trace = new ArrayList<>();
        while (g.phase() != Game.Phase.OVER && steps < 20000) {
          Decision d = g.decision();
          if (watch < 0 && RetreatPlan.applies(d) && plans < 400) {
            long t0 = System.nanoTime();
            Map<Board.Hex, RetreatPlan.End> p = RetreatPlan.of(g);
            long ms = (System.nanoTime() - t0) / 1000000; if (ms > worst) { worst = ms; worstAt = g.historySize(); }
            plans++; ends += p.size(); if (p.size() > 1) choices++;
            for (RetreatPlan.End e : p.values()) {
              Game cp = Game.replay(sc, g.encodedHistory());
              int from = cp.logMsgs().size();
              for (Action x : e.actions) cp.apply(new Action(x.type, x.args.toArray(new String[0])));
              Piece u = cp.piece(d.subject);
              Board.Hex last = g.piece(d.subject).hex;
              for (int j = from; j < cp.logMsgs().size(); j++) { ccue.engine.Msg m = cp.logMsgs().get(j); if (m.key.equals("log.retreats") && ((ccue.engine.Msg.P) m.args[0]).id == d.subject) last = (Board.Hex) m.args[2]; }
              Decision nd = cp.decision();
              boolean over = !(nd != null && nd.subject == d.subject && RetreatPlan.applies(nd) && nd.kind != Decision.Kind.IGNORE_FLAGS);
              if (!e.hex.equals(last) || !over || !e.path.get(0).equals(g.piece(d.subject).hex) || !e.path.get(e.path.size() - 1).equals(e.hex)) {
                fails++; System.out.println("FAIL " + sc.code + " game " + k + " step " + steps + ": " + e + " -> " + u.hex + (u.gone ? " gone" : "") + " next " + nd);
              }
            }
            watch = d.subject; want = p.keySet(); watchLog = g.logMsgs().size(); watchFrom = g.piece(d.subject).hex; trace.clear(); trace.add(d + " plan " + p.values());
          }
          Action x = pl.choose(g);
          try { g.apply(x); rejects = 0; }
          catch (IllegalArgumentException e) { if (++rejects > 200) throw new IllegalStateException("stuck"); continue; }
          steps++;
          if (watch >= 0) trace.add(x.encode() + " -> " + g.decision());
          if (watch >= 0) {
            Decision nd = g.decision();
            boolean still = nd != null && nd.subject == watch && RetreatPlan.applies(nd) && nd.kind != Decision.Kind.IGNORE_FLAGS;
            if (!still) {
              Piece u = g.piece(watch);
              Board.Hex last = watchFrom;
              for (int j = watchLog; j < g.logMsgs().size(); j++) { ccue.engine.Msg m = g.logMsgs().get(j); if (m.key.equals("log.retreats") && ((ccue.engine.Msg.P) m.args[0]).id == watch) last = (Board.Hex) m.args[2]; }
              boolean blockedOut = false;
              for (int j = watchLog; j < g.logMsgs().size(); j++) { ccue.engine.Msg m = g.logMsgs().get(j); if (m.key.equals("log.retreatBlocked") && ((ccue.engine.Msg.P) m.args[0]).id == watch && u.gone) blockedOut = true; }
              if (!blockedOut && !want.contains(last)) { fails++; System.out.println("FAIL " + sc.code + " game " + k + ": ended on " + last + ", plan " + want); for (String t : trace) System.out.println("   " + t); }
              else followed++;
              watch = -1;
            }
          }
        }
      }
    }
    System.out.println("plans " + plans + ", ends " + ends + ", with a choice " + choices + ", games followed " + followed + "; slowest plan " + worst + " ms at " + worstAt + " steps");
    if (plans == 0) { System.out.println("FAIL no retreat seen"); fails++; }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}
