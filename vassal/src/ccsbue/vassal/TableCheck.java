// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/**
 * Game fingerprints for online play (ccancients-ue #51; core standards "Game fingerprints and recovery"). Game-neutral:
 * a possibly-core candidate (cc-ue-core docs/seeding.md). The game supplies its action list (the encoded history) and a
 * digest of its state; this class makes the short fingerprints, keeps the ones agreed so far, and compares a remote
 * client's fingerprints with this client's, saying what kind of difference it is.
 */
public final class TableCheck {
  /** What a comparison found. */
  public enum Result {
    /** The two agree (or this client is behind and cannot judge yet). */
    SAME,
    /** This client has not got the action yet: wait a moment; if it never comes, a message was lost. */
    BEHIND,
    /** The action lists differ (a lost or crossed message, two seats acting at once). */
    LISTS_DIFFER,
    /** The same actions built different games: a bug. */
    STATES_DIFFER
  }

  /** A short fingerprint (12 hex digits of SHA-256). */
  public static String print(String s) {
    try {
      byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
      StringBuilder b = new StringBuilder(); for (int i = 0; i < 6; i++) b.append(String.format("%02x", h[i] & 0xff)); return b.toString();
    } catch (Exception e) { return Integer.toHexString(s.hashCode()); }
  }
  /** The fingerprint of the first n actions. */
  public static String listPrint(List<String> history, int n) {
    StringBuilder b = new StringBuilder(); for (int i = 0; i < n && i < history.size(); i++) b.append(history.get(i)).append('\n');
    return print(b.toString());
  }

  /** The state fingerprints this client made, by action count (kept for the last few hundred actions). */
  private final NavigableMap<Integer, String> statePrints = new TreeMap<>();
  /** Record this client's state fingerprint after n actions. */
  public synchronized void recordState(int n, String statePrint) {
    statePrints.put(n, statePrint);
    while (statePrints.size() > 400) statePrints.pollFirstEntry();
  }
  /** Forget what follows n actions (an undo or a reload stepped back). */
  public synchronized void truncate(int n) { statePrints.tailMap(n, false).clear(); }

  /** Compare a remote client's fingerprints after n actions with this client's history. */
  public synchronized Result compare(List<String> history, int n, String remoteList, String remoteState) {
    if (history.size() < n) return Result.BEHIND;
    if (!listPrint(history, n).equals(remoteList)) return Result.LISTS_DIFFER;
    String mine = statePrints.get(n);
    if (mine != null && remoteState != null && !remoteState.isEmpty() && !mine.equals(remoteState)) return Result.STATES_DIFFER;
    return Result.SAME;
  }
  /** The number of leading actions two histories share. */
  public static int agreed(List<String> a, List<String> b) {
    int i = 0; while (i < a.size() && i < b.size() && a.get(i).equals(b.get(i))) i++; return i;
  }
}
