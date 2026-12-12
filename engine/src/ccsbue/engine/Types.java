// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

/** Core enums and unit data, from the Commands & Colors: Samurai Battles rule book (GMT 2020) and Reference Card. */
public final class Types {
  private Types() {}

  /** TOP = the army whose baseline is row 1 (red blocks in the published maps); BOTTOM = baseline is the last row. */
  /** A unit's rank symbol: green circle, blue triangle, red square; crossed swords for an Army Commander's Bodyguard. */
  public enum Symbol { CIRCLE, TRIANGLE, SQUARE, SWORDS }

  /** Battle die faces: one of each (rule book, Battle Dice). */
  public enum Face {
    CIRCLE, TRIANGLE, SQUARE, FLAG, HONOR, SWORD;
    public static final Face[] DIE = { CIRCLE, TRIANGLE, SQUARE, FLAG, HONOR, SWORD };
    public Symbol symbol() { return this == CIRCLE ? Symbol.CIRCLE : this == TRIANGLE ? Symbol.TRIANGLE : this == SQUARE ? Symbol.SQUARE : null; }
    public static Face of(Symbol s) { return s == Symbol.CIRCLE ? CIRCLE : s == Symbol.TRIANGLE ? TRIANGLE : s == Symbol.SQUARE ? SQUARE : null; }
  }

  /**
   * A unit type (Reference Card). move = hexes; moveBattle = hexes it may move and still battle; cc = Close Combat dice;
   * range = fire range (0: no ranged weapons); hold/moved = ranged dice when it did not / did move; retreat = hexes per flag.
   */
  public enum Kind {
    //                                       foot   symbol           blk mv mvB cc rng hold moved retreat
    SSPC("Samurai Spearmen Cavalry",         false, Symbol.SQUARE,   4, 2, 2,  4, 0,  0,   0,   1),
    SBC("Samurai Bowmen Cavalry",            false, Symbol.SQUARE,   4, 2, 2,  3, 3,  3,   1,   1),
    SSP("Samurai Infantry Spearmen",         true,  Symbol.SQUARE,   4, 1, 1,  4, 0,  0,   0,   1),
    SB("Samurai Infantry Bowmen",            true,  Symbol.SQUARE,   4, 1, 1,  3, 3,  3,   1,   1),
    ASP("Ashigaru Infantry Spearmen",        true,  Symbol.TRIANGLE, 4, 2, 1,  3, 0,  0,   0,   1),
    AB("Ashigaru Infantry Bowmen",           true,  Symbol.CIRCLE,   4, 2, 2,  2, 3,  2,   1,   1),
    AA("Ashigaru Infantry Arquebusiers",     true,  Symbol.CIRCLE,   4, 2, 0,  2, 4,  2,   0,   1),
    LI("Levy Irregular Infantry",            true,  Symbol.CIRCLE,   4, 2, 2,  2, 0,  0,   0,   2),
    // community units (commandsandcolors.net "GMT Edition (custom)" unit pages): as Samurai Infantry Spearmen
    SN("Samurai Naginata",                   true,  Symbol.SQUARE,   4, 1, 1,  4, 0,  0,   0,   1),
    SND("Samurai No-Dachi",                  true,  Symbol.SQUARE,   4, 1, 1,  4, 0,  0,   0,   1),
    BG("Army Commander's Bodyguard",         true,  Symbol.SWORDS,   4, 0, 0,  0, 0,  0,   0,   0);

    public final String name; public final boolean foot; public final Symbol symbol;
    public final int blocks, move, moveBattle, cc, range, hold, moved, retreat;
    Kind(String n, boolean foot, Symbol s, int blocks, int move, int moveBattle, int cc, int range, int hold, int moved, int retreat) {
      name = n; this.foot = foot; symbol = s; this.blocks = blocks; this.move = move; this.moveBattle = moveBattle;
      this.cc = cc; this.range = range; this.hold = hold; this.moved = moved; this.retreat = retreat;
    }
    public boolean cavalry() { return !foot; }
    public boolean infantry() { return foot && this != BG; }
    public boolean missile() { return range > 0; }
    /** Bow units: a sword never hits in ranged combat (except a lone leader); they collect H&F in ranged combat. */
    public boolean bow() { return this == SBC || this == SB || this == AB; }
    public boolean arquebus() { return this == AA; }
    /** Samurai units (red square). */
    public boolean samurai() { return symbol == Symbol.SQUARE; }
    public boolean bodyguard() { return this == BG; }
    /** No-Dachi: eliminating an enemy unit takes 2 H&F from the opponent; when eliminated the opponent takes 2 H&F from you. */
    public boolean noDachi() { return this == SND; }
    /** H&F lost per hex retreated (LI: 2 in total, see Retreat). */
    public int honorPerHex() { return symbol == Symbol.SQUARE ? 2 : 1; }
  }

  /** Leader types: foot (white circle), mounted (white star), Army Commander (white diamond). */
  public enum LeaderKind {
    FOOT(2), MOUNTED(3), COMMANDER(0);
    public final int move;
    LeaderKind(int m) { move = m; }
  }

  /** Swords a defender ignores in Close Combat for superior stature and rank (cumulative; not with Bodyguards). */
  public static int swordIgnores(Kind attacker, Kind defender) {
    if (attacker.bodyguard() || defender.bodyguard()) return 0;
    int n = 0;
    if (defender.cavalry() && attacker.foot) n++;                                                   // stature
    if (defender.symbol == Symbol.SQUARE) n += attacker.symbol == Symbol.TRIANGLE ? 1 : attacker.symbol == Symbol.CIRCLE ? 2 : 0;
    if (defender.symbol == Symbol.TRIANGLE && attacker.symbol == Symbol.CIRCLE) n++;
    return n;
  }
}
