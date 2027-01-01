package ccsbue.engine;

import ccue.engine.Side;
import java.nio.file.*;
import java.util.*;

/** CDG Solo System and Power of Three: deal and display invariants through random games.
 *  Run: SoloTest <scenario files> (leave out *.notes.txt and tournaments.txt). */
public final class SoloTest {
  static int fails;
  static Game cur;
  static void ok(boolean b, String what) {
    if (b) return;
    fails++; System.out.println("FAIL " + what);
    if (fails == 1 && cur != null && System.getProperty("dump") != null) { java.util.List<String> l = cur.log(); for (int i = Math.max(0, l.size() - 40); i < l.size(); i++) System.out.println("   | " + l.get(i)); }
  }

  public static void main(String[] a) throws Exception {
    int games = 0;
    for (String f : a) {
      Scenario sc = Scenario.parse(new String(Files.readAllBytes(Paths.get(f)), "UTF-8"));
      if (!sc.ready()) continue;
      for (String mode : new String[] { "SOLO:CDG", "SOLO:PO3" }) {
        Random r = new Random(f.hashCode() + mode.length());
        Game g = new Game(sc, r); cur = g;
        g.start(new TreeSet<>(Collections.singleton(mode)));
        ok(g.solo != null, sc.code + " " + mode + " no solo");
        if (g.solo == null) continue;
        games++;
        boolean cdg = mode.endsWith("CDG");
        for (Side s : Side.values()) {
          if (cdg) {
            ok(g.solo.display.get(s).size() == 5, sc.code + " five slots");
            ok(g.solo.displayCount(s) >= 5, sc.code + " " + s + " display " + g.solo.displayCount(s));
          } else ok(g.hands.get(s).size() >= 3, sc.code + " " + s + " PO3 deal " + g.hands.get(s).size());
        }
        RandomPlayer pl = new RandomPlayer(r);
        for (int step = 0; step < 400 && g.phase() != Game.Phase.OVER; step++) {
          Action x = pl.choose(g);
          if (x == null) break;
          try { g.apply(x); } catch (IllegalArgumentException e) { continue; }
          for (Side s : Side.values()) {
            if (cdg) {
              ok(g.hands.get(s).size() == g.solo.displayCount(s), sc.code + " hand mirrors display " + s + " " + g.hands.get(s).size() + "/" + g.solo.displayCount(s) + " after " + x + " turn " + g.turn());
              ok(g.solo.display.get(s).size() == 5, sc.code + " slots stay five");
              if (g.decision() != null && g.decision().kind == Decision.Kind.PLAY_CARD && g.solo.playedSlot < 0 && g.solo.outSlots.isEmpty()) {   // between turns: the Max Hand Size table holds
                int want = 5 + Solo.extraSlots(Math.max(0, g.solo.level.get(s) - g.solo.level.get(s.other()))).length;
                boolean shape = true;   // every slot holds a card; a doubled slot two (a second card no longer wanted stays until played)
                for (int i = 0; i < 5; i++) { int n = g.solo.display.get(s).get(i).size(); if (n < 1 || n > 2 || (g.solo.doubled.get(s).contains(i) && n != 2)) shape = false; }
                ok(shape && g.solo.displayCount(s) >= want, sc.code + " " + s + " display " + g.solo.displayCount(s) + " for Max Hand Size " + g.solo.level.get(s) + " v " + g.solo.level.get(s.other()) + " after " + x + " turn " + g.turn());
              }
              if (g.decision() != null && g.decision().kind == Decision.Kind.PLAY_CARD && g.decision().side == s)
                for (Card c : g.decision().cards) ok(g.hands.get(s).contains(c), sc.code + " offered card on display");
            } else ok(g.hands.get(s).size() <= 4, sc.code + " PO3 hand " + g.hands.get(s).size());
          }
          if (fails > 20) break;
        }
      }
    }
    System.out.println(fails == 0 ? "SOLO OK (" + games + " games)" : fails + " SOLO FAILURES");
    if (fails == 0) System.out.println("ALL OK");
    if (fails > 0) System.exit(1);
  }
}
