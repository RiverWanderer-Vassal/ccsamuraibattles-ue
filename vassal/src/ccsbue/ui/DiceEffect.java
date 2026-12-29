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
 * The window search and the arithmetic are core's ({@code ccue.engine.DiceEffect}, v0.125.0); the log keys are this game's.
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
    return ccue.engine.DiceEffect.settle(hits, flags, lost, wiped, ignored, w != null, t.gone, t.blocks);
  }

  /** The battle log's lines for roll i: {its own line, the line of the next roll (or the log's end)}, or null (core). */
  static int[] window(Game g, int i) {
    return ccue.engine.DiceEffect.window(g.logMsgs(), g.rolls.size(), i, j -> { Game.Roll r = g.rolls.get(j); int id = r.title == null || r.title.args.length == 0 ? -1 : pid(r.title.args[0]); return m -> ccue.engine.DiceEffect.rollLine(m, r.faces, id); }, 400);
  }
  /** A piece reference's id, or -1. */
  static int pid(Object a) { return ccue.engine.DiceEffect.pid(a); }
}
