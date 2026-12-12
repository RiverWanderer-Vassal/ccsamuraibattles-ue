// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

/**
 * Seats at the table. CCSB has no team play (no Epic format): one player holds each side, at the single position O
 * (the Overall Commander, in CCA UE's terms). The class keeps CCA UE's interface (its Epic Ancients II seats) so the
 * shared table code (Starter, seat notes, the scenario browser's seat choice) works unchanged: every question has the
 * two-player answer.
 */
public final class Seats {
  private Seats() {}
  /** Every seat a side has. */
  public static final String ALL = "O";
  public static int players(Game g) { return 2; }
  /** The positions open at a side's table for n players. */
  public static String positions(int n) { return ALL; }
  /** The seats held by the player at position pos. */
  public static String held(int n, char pos) { return ALL; }
  public static char positionOf(int n, char seat) { return 'O'; }
  public static boolean meets(String a, String b) { for (char ch : a.toCharArray()) if (b.indexOf(ch) >= 0) return true; return false; }
  public static String ofPiece(Game g, Piece p) { return ALL; }
  public static String forDecision(Game g, Decision d) { return ALL; }
  public static String toFinish(Game g, Decision d) { return ALL; }
  public static boolean pieceOk(Game g, Decision d, Piece p, String seats) { return seats.indexOf('O') >= 0; }
  public static String effective(int n, char pos, String emptyPositions) { return ALL; }
}
