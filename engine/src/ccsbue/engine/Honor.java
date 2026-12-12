// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Game.Phase;
import ccsbue.engine.Types.*;
import java.util.*;

/** Honor & Fortune losses and the Lack of Honor roll (rule book, Retreat & Loss of Honor; Lack of Honor). */
final class Honor {
  private Honor() {}

  enum Cause { UNIT, LEADER, DRAGON }

  /** H&F a retreat costs: per hex for the unit's symbol (levies 2 in total), +1 per hex with an attached leader; a lone leader 3. */
  static int retreatCost(Piece p, int hexes, boolean withLeader) {
    if (hexes <= 0) return 0;
    if (p.isLeader()) return 3;
    int n = p.kind == Kind.LI ? 2 : p.kind.honorPerHex() * hexes;
    if (withLeader) n += hexes;
    return n;
  }

  /** Pay a retreat's H&F; if the reserve cannot cover it, the Lack of Honor roll follows. */
  static void payRetreat(Game g, Piece p, int hexes, boolean withLeader) {
    int cost = retreatCost(p, hexes, withLeader);
    if (cost <= 0) return;
    int unpaid = g.loseHonor(p.side, cost);
    if (unpaid > 0) lackOfHonor(g, p.side, unpaid, p, p.isLeader() ? Cause.LEADER : Cause.UNIT);
  }

  /** The Lack of Honor roll: 4 dice plus 1 per token that could not be paid, rolled by the opponent. */
  static void lackOfHonor(Game g, Side s, int unpaid, Piece subject, Cause cause) {
    if (g.phase == Phase.OVER) return;
    g.push(new LackOfHonor(s, unpaid, subject == null ? 0 : subject.id, cause));
  }

  static final class LackOfHonor implements Game.Proc {
    final Side side; final int unpaid, subject; final Cause cause;
    boolean rolled; final Deque<Symbol> hits = new ArrayDeque<>(); Symbol pending;
    LackOfHonor(Side s, int unpaid, int subject, Cause c) { side = s; this.unpaid = unpaid; this.subject = subject; cause = c; }

    @Override public Decision run(Game g) {
      if (!rolled) {
        rolled = true;
        List<Face> f = g.rollDice(4 + unpaid);
        Game.Roll r = g.showRoll(side.other(), Msg.of("roll.lackOfHonor", side), f, subject);
        g.log("log.lackOfHonor", side, Msg.dice(f));
        Piece sub = subject == 0 ? null : g.piece(subject);
        int swords = 0;
        for (Face x : f) { if (x.symbol() != null) hits.add(x.symbol()); else if (x == Face.SWORD) swords++; }
        if (cause == Cause.LEADER && swords > 0 && sub != null && !sub.gone) { r.result = Msg.of("result.leaderHit"); g.eliminate(sub, null); }
        else r.result = Msg.of("result.hits", hits.size(), 0);
      }
      while (!hits.isEmpty() && g.phase != Phase.OVER) {
        Symbol sym = hits.peek();
        List<Piece> c = candidates(g, sym);
        if (c.isEmpty()) { hits.poll(); continue; }
        if (c.size() == 1) { hits.poll(); hit(g, c.get(0)); continue; }
        pending = sym;
        Decision d = g.dec(Decision.Kind.SELECT_PIECE, side, "prompt.lackOfHonorPick", Msg.k("symbol." + sym.name().toLowerCase(Locale.ROOT)));
        for (Piece p : c) d.pieces.add(p.id);
        return d;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.SELECT_PIECE || pending == null) return false;
      Piece p = g.piece(a.intArg(0));
      if (!candidates(g, pending).contains(p)) return false;
      hits.poll(); pending = null; hit(g, p);
      return true;
    }
    private void hit(Game g, Piece u) { g.removeBlocks(u, 1, null); }   // no leader casualty check for these losses
    /** The units that take a block for this symbol: the retreating unit itself, else the nearest units with it (Dragon card: any). */
    private List<Piece> candidates(Game g, Symbol sym) {
      List<Piece> l = new ArrayList<>();
      Piece sub = subject == 0 ? null : g.piece(subject);
      if (cause == Cause.UNIT && sub != null && !sub.gone && sub.kind.symbol == sym) { l.add(sub); return l; }
      Hex from = sub != null && sub.hex != null ? sub.hex : null;
      int best = Integer.MAX_VALUE;
      for (Piece u : g.units(side)) {
        if (u.kind.symbol != sym) continue;
        if (cause == Cause.DRAGON || from == null) { l.add(u); continue; }
        int d = Board.distance(from, u.hex);
        if (d < best) { best = d; l.clear(); }
        if (d == best) l.add(u);
      }
      return l;
    }
  }
}
