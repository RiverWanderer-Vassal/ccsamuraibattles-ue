// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccsbue.engine.*;
import java.util.*;

/** Dice that repeat (2 Jan 2027). (1) Against Varrobot: the check whether its step ends its turn was made on a copy of the
 *  game with the real step, and the copy's fixed dice stayed on it, so every roll the computer made while its card showed
 *  was the same (22 of 22 in a bot game on 0.0.108). (2) A game rebuilt from its record (state arriving, save or log
 *  opened, Back, Reset) rolled with replay's fixed Random(0), so the rolls made here after it followed one fixed sequence.
 *    java -cp <build> ccsbue.vassal.LiveDiceCheck */
public class LiveDiceCheck {
  static int fails;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static String seedOf(String encoded) { int i = encoded.indexOf("~S"); return i < 0 ? null : encoded.substring(i, Math.min(encoded.length(), i + 20)); }
  public static void main(String[] a) throws Exception {
    Scenario sc = Scenario.parse(ccsbue.ui.Scenarios.text("G01"));
    Game g = new Game(sc); g.start(new TreeSet<>());
    RandomPlayer rp = new RandomPlayer(new Random(5));
    // (1) the computer's steps: tried on a copy for the end of its turn, then made for real
    int tried = 0, leaked = 0; Set<String> seeds = new HashSet<>(); int rolled = 0;
    for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER && rolled < 30; i++) {
      Action x = rp.choose(g);
      CCSBUEModule.endsTurnOn(g, x); tried++;
      if (seedOf(x.encode()) != null) leaked++;
      try { g.apply(x); } catch (IllegalArgumentException e) { continue; }
      String sd = seedOf(x.encode()); if (sd != null) { rolled++; seeds.add(sd); }
    }
    check(leaked == 0, "a step tried on a copy carries none of the copy's dice (" + leaked + " of " + tried + " did)");
    check(rolled >= 10 && seeds.size() == rolled, "each roll made after such a trial has its own dice (" + seeds.size() + " different of " + rolled + ")");
    // (2) a game rebuilt from its record: two rebuilds, the same next step rolled on each
    List<String> h = g.encodedHistory();
    Action next = null; for (int i = 0; i < 400 && next == null; i++) {
      Game probe = Game.replay(sc, h); Action x = rp.choose(probe);
      try { probe.apply(x); if (seedOf(x.encode()) != null) next = Action.decode(x.core()); } catch (IllegalArgumentException e) { }
      if (next == null) { try { g.apply(rp.choose(g)); } catch (IllegalArgumentException e) { } h = g.encodedHistory(); }
    }
    check(next != null, "a rolling step found to try on rebuilt games");
    if (next != null) {
      Game r1 = CCSBUEModule.rebuilt(sc, h), r2 = CCSBUEModule.rebuilt(sc, h);
      Action x1 = Action.decode(next.core()), x2 = Action.decode(next.core()); r1.apply(x1); r2.apply(x2);
      check(!Objects.equals(seedOf(x1.encode()), seedOf(x2.encode())), "two rebuilds of the same game roll the same step differently (" + seedOf(x1.encode()) + " v " + seedOf(x2.encode()) + ")");
      Game c1 = Game.replay(sc, h), c2 = Game.replay(sc, h); Action y1 = Action.decode(next.core()), y2 = Action.decode(next.core()); c1.apply(y1); c2.apply(y2);
      check(Objects.equals(seedOf(y1.encode()), seedOf(y2.encode())), "(the check can tell: plain replays still roll alike, as copies should)");
    }
    System.out.println(fails == 0 ? "ALL OK" : "FAILURES " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
}
