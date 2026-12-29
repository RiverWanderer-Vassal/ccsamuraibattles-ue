// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import java.util.*;

/**
 * A game played in the classic Samurai Battles module (no rules enforced), as its log tells it: the pieces at the
 * start and the events in order, with the steps a player took back (Vassal's Undo) already left out. Read from the log
 * by the module (ccsbue.vassal.ClassicReader) and played through the rules by ClassicReplay. Sides are the classic
 * module's colours, "Blue" and "Red"; hexes are this module's columns and rows.
 */
public final class ClassicLog {
  public String module = "", version = "";
  /** The classic module's names for the sides ("Blue-ALLIES", "Red-DATE"), by colour, where the log shows them. */
  public final Map<String, String> sideLabel = new LinkedHashMap<>();

  /** A piece on the battlefield at the start: a unit (kind = its English name) or a leader (leader = his name). */
  public static final class Unit {
    public final String id, colour, kind, leader; public final int c, r, figures;
    public Unit(String id, String colour, String kind, String leader, int c, int r, int figures) { this.id = id; this.colour = colour; this.kind = kind; this.leader = leader; this.c = c; this.r = r; this.figures = figures; }
    public boolean isLeader() { return leader != null; }
    @Override public String toString() { return (leader != null ? kind + "/" + leader : kind) + " " + colour + " @" + c + "," + r + " F" + figures; }
  }
  public final List<Unit> units = new ArrayList<>();

  public enum Type {
    /** colour drew a Command card (card), or a Dragon card (dragon). */
    DRAW_COMMAND, DRAW_DRAGON,
    /** a Command card drawn onto the side board (Order One Unit: draw two, keep one), and the card kept from there. */
    DRAW_ASIDE, KEEP,
    /** colour played a Command card (card), or a Dragon card (dragon). */
    PLAY_COMMAND, PLAY_DRAGON,
    /** colour's unit or leader (name) was ordered. */
    ORDERED,
    /** a piece (id) moved from hex to hex (c0,r0 -> c,r). */
    MOVE,
    /** a piece (id) now has n figures. */
    FIGURES,
    /** a piece (id) left the battlefield (eliminated, or off a scenario exit). */
    GONE,
    /** colour attacks from its unit (name), or against the enemy's (name). */
    ATTACK_FROM, ATTACK_VS,
    /** colour rolled the faces (this module's Face names). */
    ROLL,
    /** colour's banners now number n. */
    BANNERS,
    /** colour's Honor & Fortune now numbers n. */
    HONOR,
    /** colour ended its turn. */
    END_TURN
  }
  public static final class Event {
    public final Type type; public final int step; public String colour, card, name, id; public int c0 = -1, r0 = -1, c = -1, r = -1, n = -1;
    public final List<Types.Face> faces = new ArrayList<>();
    public Event(Type t, int step) { type = t; this.step = step; }
    @Override public String toString() {
      return step + " " + type + (colour != null ? " " + colour : "") + (card != null ? " " + card : "") + (name != null ? " " + name : "") + (id != null ? " #" + id : "")
          + (c >= 0 ? " " + (c0 >= 0 ? c0 + "," + r0 + "->" : "@") + c + "," + r : "") + (n >= 0 ? " n=" + n : "") + (faces.isEmpty() ? "" : " " + faces);
    }
  }
  public final List<Event> events = new ArrayList<>();
}
