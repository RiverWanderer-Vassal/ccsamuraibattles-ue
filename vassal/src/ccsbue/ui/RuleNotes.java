// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.Board.Hex;
import ccsbue.engine.Decision;
import ccsbue.engine.Game;
import ccsbue.engine.Piece;
import ccue.engine.RulesNote;

/**
 * CCSB's reasons for core's rules notes (as CCA; Mark, 30 Nov 2026: "will the module be able to provide such a detailed
 * rules commentary as a general service?" - "please"): why the rules refuse a picked unit the hex the player points at
 * or clicks, as "Rules note: <the rule>". Moves: Moves.whyNot; attacks: Combat.whyNoAttack. Null where the rules allow
 * it or give no reason (the plain refusal stays). Quick enough for the hover.
 */
final class RuleNotes implements RulesNote.Source<Game, Piece, Hex> {
  static final RuleNotes SOURCE = new RuleNotes();
  private RuleNotes() {}

  @Override public String why(Game g, Piece p, RulesNote.Kind kind, Hex h) {
    if (g == null || p == null || h == null || h.equals(p.hex)) return null;
    Decision d = g.decision(); if (d == null) return null;
    switch (kind) {
      case MOVE:
        if (d.kind != Decision.Kind.MOVE || !d.pieces.contains(p.id) || g.destinations(p).containsKey(h)) return null;
        return rule(g.whyNot(p, h));
      case ATTACK:
        if (d.kind != Decision.Kind.COMBAT || g.targets(p).contains(h)) return null;
        return rule(g.whyNoAttack(p, h));
      default: return null;
    }
  }

  /** "Rules note: <why this ordered unit can battle nothing now>", or null (core standard "A unit that can't battle
   *  says why", v0.206.0). */
  static String noBattle(Game g, Piece p) {
    String r = rule(g.whyNoBattle(p));
    return r == null ? null : RulesNote.text(r);
  }

  /** The kind of step a point on the board means for the picked piece now. */
  static RulesNote.Kind kindNow(Game g) {
    Decision d = g == null ? null : g.decision(); if (d == null) return RulesNote.Kind.OTHER;
    switch (d.kind) {
      case MOVE: return RulesNote.Kind.MOVE;
      case COMBAT: return RulesNote.Kind.ATTACK;
      default: return RulesNote.Kind.OTHER;
    }
  }

  /** A rule key ("why.range:2") in the player's words, or null. */
  static String rule(String why) {
    if (why == null || !why.startsWith("why.")) return null;
    String[] f = why.split(":"); Object[] n = new Object[f.length - 1];
    for (int i = 1; i < f.length; i++) n[i - 1] = Integer.parseInt(f[i]);
    if (!I18n.has(f[0])) return null;
    String t = I18n.t(f[0], n);
    return t == null || t.equals(why) || t.startsWith("why.") ? null : t;
  }
}
