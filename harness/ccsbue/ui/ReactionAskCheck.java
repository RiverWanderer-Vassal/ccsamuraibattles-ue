package ccsbue.ui;

import ccsbue.engine.*;
import java.util.*;

/** Reaction pauses are never asked when no person is across the table and the hand holds no card that can answer
 *  (coordinator's ruling, 2 Jan 2027, after Mark's 0.0.110 game against Varrobot waited on an answer to its card): against
 *  Varrobot, with a solo system, one person on both armies; asked as before against people and in pass and play, unless
 *  "Only ask when I hold a reaction card" is on. Prints ALL OK. */
public final class ReactionAskCheck {
  static int fails;
  static void yes(String what, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  public static void main(String[] a) {
    yes("a solo system: nobody to hide a tell from", GamePanel.noTellToHide(true, false, false));
    yes("one person on both armies: nobody to hide it from", GamePanel.noTellToHide(false, true, false));
    yes("pass and play: the other person is watching, asked", !GamePanel.noTellToHide(false, true, true));
    yes("against a person elsewhere: asked", !GamePanel.noTellToHide(false, false, false));
    // a game against Varrobot is known by its AI option, as GamePanel.noTellToHide reads it
    yes("Varrobot game recognised from its options", ccue.seat.SeatPlayers.choice(new TreeSet<>(Arrays.asList("AI:BOTTOM:STANDARD:0.0.111:ccsbue-bots@1", "SEEDED"))) != null);
    yes("two-player game not taken for Varrobot", ccue.seat.SeatPlayers.choice(new TreeSet<>(Arrays.asList("SEEDED", "SWARM"))) == null);
    // the pause offers only Stand when the hand holds no card that can answer
    Decision d = new Decision(Decision.Kind.DRAGON, ccue.engine.Side.TOP, null, "x"); d.options.add("STAND");
    yes("only Stand: no card to answer with", !GamePanel.holdsAnswer(d));
    d.options.add("SHINOBI");
    yes("a card offered: holds an answer", GamePanel.holdsAnswer(d));
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}
