// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccsbue.engine.Board.Hex;
import java.util.*;

/** Plays random legal actions (soak tests; a stand-in opponent until the AI exists). */
public final class RandomPlayer {
  private final Random r;
  public RandomPlayer(Random r) { this.r = r; }

  public Action choose(Game g) {
    Decision d = g.decision();
    switch (d.kind) {
      case PLAY_CARD: return new Action(Action.Type.PLAY_CARD, d.cards.get(r.nextInt(d.cards.size())).name());
      case ORDER:
        if (d.pieces.isEmpty() || r.nextInt(6) == 0) return new Action(Action.Type.ORDERS_DONE);
        return new Action(Action.Type.ORDER, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      case MOVE: {
        if (r.nextInt(12) == 0) for (Piece q : g.pieces()) if (g.canUnorder(q)) return new Action(Action.Type.UNORDER, String.valueOf(q.id));   // take an order back now and then
        if (!d.options.isEmpty() && r.nextInt(6) == 0) {
          String o = d.options.get(r.nextInt(d.options.size())); Dragon x = Dragon.valueOf(o.substring(7));
          List<Piece> t = new ArrayList<>(); for (int id : d.pieces) { Piece q = g.piece(id); if (!q.isLeader() && q.ordered && !q.moveDone && (x != Dragon.KATCHU_KEIBA_VICTOR || q.kind.cavalry())) t.add(q); }
          if (!t.isEmpty()) return new Action(Action.Type.DRAGON, x.name(), String.valueOf(t.get(r.nextInt(t.size())).id));
        }
        if (d.pieces.isEmpty() || r.nextInt(5) == 0) return new Action(Action.Type.MOVES_DONE);
        Piece p = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
        if (g.canExit(p) && r.nextInt(2) == 0) return new Action(Action.Type.MOVE, String.valueOf(p.id), "OFF");
        List<Hex> hs = new ArrayList<>(g.destinations(p).keySet());
        if (hs.isEmpty()) return new Action(Action.Type.MOVES_DONE);
        return new Action(Action.Type.MOVE, String.valueOf(p.id), hs.get(r.nextInt(hs.size())).toString());
      }
      case COMBAT: {
        if (d.pieces.isEmpty() || r.nextInt(8) == 0) return new Action(Action.Type.COMBAT_DONE);
        Piece p = g.piece(d.pieces.get(r.nextInt(d.pieces.size())));
        List<Hex> ts = g.targets(p);
        return new Action(Action.Type.ATTACK, String.valueOf(p.id), ts.get(r.nextInt(ts.size())).toString());
      }
      case RESPOND: case CHOOSE: case END_CHOICE: case PREROLL: return new Action(Action.Type.RESPOND, d.options.get(d.options.size() == 1 ? 0 : r.nextInt(d.options.size())));   // one option: no draw, so End turn (draw) leaves the random games as they were
      case IGNORE_FLAGS: return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(r.nextInt(d.max + 1)));
      case RETREAT: return new Action(Action.Type.RETREAT, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case SELECT_HEX: return new Action(Action.Type.SELECT_HEX, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case LEADER_RETREAT: {
        int n = d.hexes.size() + d.options.size(); int i = r.nextInt(n);
        return new Action(Action.Type.LEADER_RETREAT, i < d.hexes.size() ? d.hexes.get(i).toString() : d.options.get(i - d.hexes.size()));
      }
      case ADVANCE:
        if (r.nextInt(4) == 0) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.ADVANCE, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case BONUS_ATTACK:
        if (r.nextInt(4) == 0) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.BONUS_ATTACK, d.hexes.get(r.nextInt(d.hexes.size())).toString());
      case LEADER_CHECK: return new Action(Action.Type.ROLL);
      case SELECT_PIECE:
        if (d.pieces.isEmpty() || (d.canDecline && r.nextInt(5) == 0)) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size()))));
      case DRAGON: case DRAGON_DISCARD:
        if (d.options.isEmpty() || r.nextInt(3) == 0) return new Action(Action.Type.DECLINE);
        return new Action(Action.Type.DRAGON, d.options.get(r.nextInt(d.options.size())));
      case SOLO_FLIP: return new Action(Action.Type.CHOOSE_CARD, d.options.get(r.nextInt(d.options.size())));
      case CHOOSE_CARD: case SOLO_KEEP: return new Action(Action.Type.CHOOSE_CARD, d.cards.get(r.nextInt(d.cards.size())).name());
      default: return null;
    }
  }
}
