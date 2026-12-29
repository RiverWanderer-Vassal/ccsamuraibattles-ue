// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccsbue.engine.Board.Flank;

/** The 60 Samurai Command cards (rule book, Command Cards). Section orders are {left, center, right}. */
public enum Card {
  //                                              n  L  C  R
  ORDER_1_LEFT("Order One Unit Left",             2, 1, 0, 0, Group.SECTION),
  ORDER_1_CENTER("Order One Unit Center",         2, 0, 1, 0, Group.SECTION),
  ORDER_1_RIGHT("Order One Unit Right",           2, 0, 0, 1, Group.SECTION),
  ORDER_2_LEFT("Order Two Units Left",            3, 2, 0, 0, Group.SECTION),
  ORDER_2_CENTER("Order Two Units Center",        4, 0, 2, 0, Group.SECTION),
  ORDER_2_RIGHT("Order Two Units Right",          3, 0, 0, 2, Group.SECTION),
  ORDER_3_LEFT("Order Three Units Left",          3, 3, 0, 0, Group.SECTION),
  ORDER_3_CENTER("Order Three Units Center",      3, 0, 3, 0, Group.SECTION),
  ORDER_3_RIGHT("Order Three Units Right",        3, 0, 0, 3, Group.SECTION),
  CRANES_WING("Crane's Wing",                     2, 1, 1, 1, Group.SECTION),
  FLYING_GEESE("Flying Geese",                    2, 2, 2, 2, Group.SECTION),
  OUT_FLANKED("Out Flanked",                      2, 2, 0, 2, Group.SECTION),
  TIGER_TAIL_LEFT("Tiger Tail Left",              1, 1, 2, 0, Group.SECTION),
  TIGER_TAIL_RIGHT("Tiger Tail Right",            1, 0, 2, 1, Group.SECTION),
  // Advance cards: orders equal to Command, in one section
  ADVANCE_LEFT("Advance Left",                    2, Group.ADVANCE),
  ADVANCE_CENTER("Advance Center",                2, Group.ADVANCE),
  ADVANCE_RIGHT("Advance Right",                  2, Group.ADVANCE),
  // Tactic cards
  ORDER_CIRCLE("Order Units with a Green Circle", 2, Group.SYMBOL),
  ORDER_TRIANGLE("Order Units with a Blue Triangle", 2, Group.SYMBOL),
  ORDER_SQUARE("Order Units with a Red Square",   2, Group.SYMBOL),
  CAVALRY_CHARGE("Cavalry Charge",                2, Group.TACTIC),
  COUNTER_ATTACK("Counter Attack",                2, Group.TACTIC),
  FIRST_STRIKE("First Strike",                    2, Group.TACTIC),
  HOLD_AND_SHOOT("Hold and Shoot",                2, Group.TACTIC),
  INFANTRY_ONSLAUGHT("Infantry Onslaught",        2, Group.TACTIC),
  LEADERSHIP("Leadership",                        2, Group.LEADERSHIP),
  SERPENT_COMMAND("Serpent Command",              2, Group.TACTIC),
  SHOGUN("Shogun",                                1, Group.TACTIC),
  // Hidden hands (cc-ue-core docs/fair-play.md rule 13; as CCA UE, CCN UE and Neptune UE): a card the fair play service
  // dealt locked to its seat, as every computer's game holds it until it is played or revealed. Never in a deck (counts
  // 0); HiddenHands binds each to a dealt card. 64: as many as the deck.
  H01("Hidden card", 0, Group.HIDDEN), H02("Hidden card", 0, Group.HIDDEN), H03("Hidden card", 0, Group.HIDDEN), H04("Hidden card", 0, Group.HIDDEN), H05("Hidden card", 0, Group.HIDDEN), H06("Hidden card", 0, Group.HIDDEN), H07("Hidden card", 0, Group.HIDDEN), H08("Hidden card", 0, Group.HIDDEN), H09("Hidden card", 0, Group.HIDDEN), H10("Hidden card", 0, Group.HIDDEN), H11("Hidden card", 0, Group.HIDDEN), H12("Hidden card", 0, Group.HIDDEN), H13("Hidden card", 0, Group.HIDDEN), H14("Hidden card", 0, Group.HIDDEN), H15("Hidden card", 0, Group.HIDDEN), H16("Hidden card", 0, Group.HIDDEN), H17("Hidden card", 0, Group.HIDDEN), H18("Hidden card", 0, Group.HIDDEN), H19("Hidden card", 0, Group.HIDDEN), H20("Hidden card", 0, Group.HIDDEN), H21("Hidden card", 0, Group.HIDDEN), H22("Hidden card", 0, Group.HIDDEN), H23("Hidden card", 0, Group.HIDDEN), H24("Hidden card", 0, Group.HIDDEN), H25("Hidden card", 0, Group.HIDDEN), H26("Hidden card", 0, Group.HIDDEN), H27("Hidden card", 0, Group.HIDDEN), H28("Hidden card", 0, Group.HIDDEN), H29("Hidden card", 0, Group.HIDDEN), H30("Hidden card", 0, Group.HIDDEN), H31("Hidden card", 0, Group.HIDDEN), H32("Hidden card", 0, Group.HIDDEN), H33("Hidden card", 0, Group.HIDDEN), H34("Hidden card", 0, Group.HIDDEN), H35("Hidden card", 0, Group.HIDDEN), H36("Hidden card", 0, Group.HIDDEN), H37("Hidden card", 0, Group.HIDDEN), H38("Hidden card", 0, Group.HIDDEN), H39("Hidden card", 0, Group.HIDDEN), H40("Hidden card", 0, Group.HIDDEN), H41("Hidden card", 0, Group.HIDDEN), H42("Hidden card", 0, Group.HIDDEN), H43("Hidden card", 0, Group.HIDDEN), H44("Hidden card", 0, Group.HIDDEN), H45("Hidden card", 0, Group.HIDDEN), H46("Hidden card", 0, Group.HIDDEN), H47("Hidden card", 0, Group.HIDDEN), H48("Hidden card", 0, Group.HIDDEN), H49("Hidden card", 0, Group.HIDDEN), H50("Hidden card", 0, Group.HIDDEN), H51("Hidden card", 0, Group.HIDDEN), H52("Hidden card", 0, Group.HIDDEN), H53("Hidden card", 0, Group.HIDDEN), H54("Hidden card", 0, Group.HIDDEN), H55("Hidden card", 0, Group.HIDDEN), H56("Hidden card", 0, Group.HIDDEN), H57("Hidden card", 0, Group.HIDDEN), H58("Hidden card", 0, Group.HIDDEN), H59("Hidden card", 0, Group.HIDDEN), H60("Hidden card", 0, Group.HIDDEN), H61("Hidden card", 0, Group.HIDDEN), H62("Hidden card", 0, Group.HIDDEN), H63("Hidden card", 0, Group.HIDDEN), H64("Hidden card", 0, Group.HIDDEN);

  public enum Group { SECTION, ADVANCE, SYMBOL, LEADERSHIP, TACTIC, HIDDEN }
  /** A hidden card's stand-in (hidden hands): its identity is known only to its owner's computer. */
  public boolean isHidden() { return group == Group.HIDDEN; }

  public final String title; public final int count; public final Group group;
  private final int left, center, right;
  Card(String t, int n, int l, int c, int r, Group g) { title = t; count = n; left = l; center = c; right = r; group = g; }
  Card(String t, int n, Group g) { this(t, n, 0, 0, 0, g); }

  public boolean section() { return group == Group.SECTION || group == Group.ADVANCE; }
  public int orders(Flank f) { return f == Flank.LEFT ? left : f == Flank.CENTER ? center : right; }
  /** The section an Advance card orders in (null otherwise). */
  public Flank advanceFlank() { return this == ADVANCE_LEFT ? Flank.LEFT : this == ADVANCE_CENTER ? Flank.CENTER : this == ADVANCE_RIGHT ? Flank.RIGHT : null; }
  /** Helmet symbol: an attached leader may be ordered to split from his unit (section cards and Shogun). */
  public boolean allowsDetach() { return section() || this == SHOGUN; }
  /** Order One Unit: at the end of the turn draw 2, keep 1. */
  public boolean drawTwo() { return this == ORDER_1_LEFT || this == ORDER_1_CENTER || this == ORDER_1_RIGHT; }
  public Types.Symbol symbol() { return this == ORDER_CIRCLE ? Types.Symbol.CIRCLE : this == ORDER_TRIANGLE ? Types.Symbol.TRIANGLE : this == ORDER_SQUARE ? Types.Symbol.SQUARE : null; }
  /** Linked hexes a Leadership card orders besides the leader's own hex (GMT rule book: up to 4). */
  public int linkedHexes() { return 4; }

  /** The one section a card orders in (a section card ordering in a single section, or an Advance card), else null:
   *  where the played card lands on the battlefield (CCA UE's card landing). */
  public Flank namedFlank() {
    if (advanceFlank() != null) return advanceFlank();
    if (group != Group.SECTION) return null;
    Flank only = null;
    for (Flank f : Flank.values()) if (orders(f) > 0) { if (only != null) return null; only = f; }
    return only;
  }
  /** CCA's Inspired Leadership section: none in CCSB. */
  public Flank inspiredFlank() { return null; }
  /** The mirror card used by Counter Attack: left and right swap. */
  public Card mirrored() {
    switch (this) {
      case ORDER_1_LEFT: return ORDER_1_RIGHT; case ORDER_1_RIGHT: return ORDER_1_LEFT;
      case ORDER_2_LEFT: return ORDER_2_RIGHT; case ORDER_2_RIGHT: return ORDER_2_LEFT;
      case ORDER_3_LEFT: return ORDER_3_RIGHT; case ORDER_3_RIGHT: return ORDER_3_LEFT;
      case ADVANCE_LEFT: return ADVANCE_RIGHT; case ADVANCE_RIGHT: return ADVANCE_LEFT;
      case TIGER_TAIL_LEFT: return TIGER_TAIL_RIGHT; case TIGER_TAIL_RIGHT: return TIGER_TAIL_LEFT;
      default: return this;
    }
  }
  @Override public String toString() { return title; }
}
