// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * Who presses Start (ccancients-ue #30, core standards "Starting a game"). Game-neutral: a possibly-core candidate
 * (cc-ue-core docs/seeding.md). The side that moves first presses it: its player in a two-player game, its Overall
 * Commander in team play. If that seat is held by a Guest Module, Start passes to the first full module on the other
 * side; if the first-moving side has nobody seated (the opponent not here yet, or the computer), to the other side's
 * first full module. If no seat has a full module, nobody may start (null).
 */
public final class Starter {
  private Starter() { }
  /** Seat order at a side's table: Overall Commander first, then the Field Generals as seated (Seats.positions). */
  public static final String RANK = "OCLRF";

  /** A seated player. pos: his position (O in a two-player game); full: a full module (false: a Guest Module). */
  public static final class Seat {
    public final Side side; public final char pos; public final String id, name; public final boolean full;
    public Seat(Side side, char pos, String id, String name, boolean full) { this.side = side; this.pos = pos; this.id = id; this.name = name; this.full = full; }
    @Override public String toString() { return side + ":" + pos + ":" + name + (full ? "" : " (guest)"); }
  }

  /** The seat that presses Start, or null when no seat has a full module. */
  public static Seat pick(Side first, Collection<Seat> seated) {
    Seat top = best(first, seated, false);
    if (top != null && top.full) return top;
    return best(first.other(), seated, true);
  }
  private static Seat best(Side s, Collection<Seat> seated, boolean fullOnly) {
    Seat b = null;
    for (Seat x : seated) {
      if (x.side != s || (fullOnly && !x.full)) continue;
      if (b == null || rank(x) < rank(b) || rank(x) == rank(b) && x.id.compareTo(b.id) < 0) b = x;
    }
    return b;
  }
  private static int rank(Seat x) { int r = RANK.indexOf(x.pos); return r < 0 ? 9 : r; }

  /** The START option that records who pressed it: "BY:<side>:<pos>:<name>". */
  public static String byOption(Side s, char pos, String name) { return BY + s.name() + ":" + pos + ":" + (name == null ? "" : name.replace('\t', ' ')); }
  public static final String BY = "BY:";
}
