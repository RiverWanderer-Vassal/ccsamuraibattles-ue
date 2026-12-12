// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.Msg;
import ccsbue.engine.*;
import ccsbue.engine.Types.*;
import java.util.*;

/**
 * Which dice of a roll took effect (from CCN UE via CCA UE 0.1.68, Mark's Eylau playtest 11 Nov 2026: "don't circle dice that have no effect
 * - e.g. overkills and flags for an eliminated unit. Uncircle flags that get ignored"). Display only: worked out from the
 * game's own record (the roll, the hits and flags it counted, and the battle log after it), never from the rules, and
 * nothing is changed.
 * <ul>
 * <li>hits: no more than the hits the roll counted, and no more than the blocks the target lost to them (an overkill
 *     beyond its last block is not a hit that counted);</li>
 * <li>flags: none on a unit the hits eliminated; less the flags the unit ignored (bolstered, a leader, a card), as soon
 *     as it ignores them (a Bodyguard ignores them all);</li>
 * <li>a roll at a lone Leader or a Leader casualty check: the roll's own count (its helmets only when the Leader fell);
 *     never its flags.</li>
 * </ul>
 * While the roll is still being resolved (the hits not yet taken) its hits count up to the target's blocks.
 * Possibly core: the log-window search is game-neutral; the log keys are this game's.
 */
final class DiceEffect {
  private DiceEffect() {}

  /** {hits, flags} of roll i that took effect (each at most the dice showing such a face). */
  static int[] of(Game g, int i) {
    Game.Roll r = g.rolls.get(i);
    if (r.hitFaces == null) return new int[] { 0, 0 };   // not a roll for hits (a card's roll, a rally)
    int hitDice = 0, flagDice = 0;
    for (Face f : r.faces) { if (r.hitFaces.contains(f)) hitDice++; else if (f == Face.FLAG) flagDice++; }
    int hits = r.hits < 0 ? hitDice : Math.min(hitDice, r.hits), flags = r.flags < 0 ? flagDice : Math.min(flagDice, r.flags);
    Piece t = null; try { t = r.targetId > 0 ? g.piece(r.targetId) : null; } catch (RuntimeException e) { t = null; }
    if (t == null || t.isLeader() || r.flags < 0) return new int[] { hits, t == null ? flags : 0 };
    // what the battle log says happened to the target after this roll (until the next roll)
    int[] w = window(g, i);
    List<Msg> log = g.logMsgs();
    int lost = -1, ignored = 0; boolean wiped = false;
    if (w != null) {
      for (int k = w[0] + 1; k < w[1]; k++) {
        Msg m = log.get(k);
        if (m.args.length < 1 || pid(m.args[0]) != t.id) continue;
        if (lost < 0 && hits > 0 && m.key.equals("log.loses") && m.args.length > 2 && m.args[1] instanceof Integer) {
          lost = (Integer) m.args[1]; wiped = Integer.valueOf(0).equals(m.args[2]);
        }
        if (lost < 0 && hits > 0 && (m.key.equals("log.eliminated") || m.key.equals("log.bodyguardEliminated"))) { int b = g.strengthBeforeLoss(t.id); lost = b > 0 ? b : hits; wiped = true; }
        if (m.key.equals("log.ignoresFlags") && m.args.length > 1 && m.args[1] instanceof Integer) ignored += (Integer) m.args[1];
        if (m.key.equals("log.ignoresAllFlags")) ignored = Integer.MAX_VALUE / 2;   // Bodyguards
      }
    }
    int effHits;
    if (lost >= 0) effHits = Math.min(hits, lost);
    else if (w != null && !t.gone) effHits = Math.min(hits, t.blocks);   // not taken yet (or nothing to take)
    else effHits = t.gone ? 0 : hits;
    int effFlags = wiped || (t.gone && lost < 0 && hits > 0) ? 0 : Math.max(0, flags - ignored);
    return new int[] { effHits, effFlags };
  }

  /**
   * The battle log's lines for roll i: {its own line, the line of the next roll (or the log's end)}, or null when its
   * line is not found. Found by its dice, from the end of the log back (the rolls of a step are the last lines).
   */
  static int[] window(Game g, int i) {
    List<Msg> log = g.logMsgs();
    int end = log.size(), at = -1;
    for (int j = g.rolls.size() - 1; j >= i; j--) {
      int m = find(log, g.rolls.get(j), end);
      if (m < 0) { if (j == i) return null; continue; }   // a roll with no line of its own: the next one's window stays
      if (j == i) { at = m; break; }
      end = m;
    }
    return at < 0 ? null : new int[] { at, end };
  }
  private static int find(List<Msg> log, Game.Roll r, int before) {
    for (int k = before - 1; k >= Math.max(0, before - 400); k--) {
      Msg m = log.get(k);
      for (Object a : m.args) if (a instanceof Msg.Dice && ((Msg.Dice) a).faces.equals(r.faces) && samePiece(m, r)) return k;
    }
    return -1;
  }
  /** The line names the piece that rolled (the roll's title names it first), when the title names one. */
  private static boolean samePiece(Msg m, Game.Roll r) {
    if (r.title == null || r.title.args.length == 0) return true;
    int id = pid(r.title.args[0]); if (id < 0) return true;
    for (Object a : m.args) if (pid(a) == id) return true;
    return false;
  }
  /** A piece reference's id, or -1. */
  static int pid(Object a) { return a instanceof Msg.P ? ((Msg.P) a).id : a instanceof Msg.Ref ? ((Msg.Ref) a).id() : -1; }
}
