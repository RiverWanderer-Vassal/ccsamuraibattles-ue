// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccsbue.engine.Board.Hex;

/**
 * Umpire overrides: anything the rules engine would not allow, logged as an override (with a connected opponent's
 * agreement, handled by the client). OVERRIDE|BLOCKS|id|n, OVERRIDE|PLACE|id|c,r, OVERRIDE|REMOVE|id, OVERRIDE|BANNERS|SIDE|n.
 */
final class Overrides {
  private Overrides() {}
  static void apply(Game g, Action a) {
    String k = a.arg(0);
    g.overrides++;
    switch (k) {
      case "BLOCKS": { Piece p = g.piece(Integer.parseInt(a.arg(1))); int n = Integer.parseInt(a.arg(2)); g.need(!p.isLeader() && n >= 1 && n <= Math.max(p.kind.blocks, p.startBlocks), "err.override"); p.blocks = n; g.log("log.overrideBlocks", Msg.p(p), n); break; }
      case "PLACE": { Piece p = g.piece(Integer.parseInt(a.arg(1))); Hex h = Board.parse(a.arg(2)); g.need(g.board.onBoard(h), "err.override"); p.hex = h; p.gone = false; g.log("log.overridePlace", Msg.p(p), h); break; }
      case "KILL": {   // classic import: a unit the classic game destroyed, with the banners the rules give for it
        Piece p = g.piece(Integer.parseInt(a.arg(1))); g.need(!p.gone && p.hex != null, "err.override");
        if (!p.isLeader() && p.kind != null && p.kind.bodyguard()) g.removeNoBanner(p, "log.bodyguardEliminated"); else g.eliminate(p, null);
        break; }
      case "REMOVE": { Piece p = g.piece(Integer.parseInt(a.arg(1))); g.removeNoBanner(p, "log.overrideRemove"); break; }
      case "BANNERS": { Side s = Side.valueOf(a.arg(1)); int n = Integer.parseInt(a.arg(2)); g.banners.put(s, n); g.log("log.overrideBanners", s, n); g.checkVictory(); break; }
      case "MANUAL": {   // a side plays in Manual (as CCA UE #32): its moves are its own, each a logged override
        Side s = Side.valueOf(a.arg(1)); String mode = a.arg(2); boolean on = !"0".equals(mode);
        g.need(on != g.manual.contains(s), "err.notLegalNow");
        if (on) { g.manual.add(s); if ("2".equals(mode)) g.supervised.add(s); g.manualFrom.put(s, g.historySize() + 1); }
        else {
          java.util.List<Msg> bad = g.returnCheck(s); g.need(bad.isEmpty(), "err.returnCheck");   // put right first
          Integer from = g.manualFrom.remove(s); g.manual.remove(s); g.supervised.remove(s);
          if (from != null) { g.manualSpans.add(new int[] { from, g.historySize() + 1 }); g.log("log.manualSpan", s, from, g.historySize() + 1); }
          String at = a.args.size() > 4 ? a.arg(4) : "STAND";   // where play goes on: TURN:<side> or STAND (as it stands)
          if (at.startsWith("TURN:")) { g.need(g.manual.isEmpty(), "err.notLegalNow"); g.resumeTurn(Side.valueOf(at.substring(5))); }
          else g.need(g.procs.isEmpty() || g.manual.size() > 0, "err.halfBattle");   // as it stands: not with a battle half-fought
        }
        g.overrides--;   // switching is not itself a change to the game
        String why = a.args.size() > 3 ? a.arg(3) : "";
        g.log(on ? ("2".equals(mode) ? "log.manualOnSupervised" : "log.manualOn") : "log.manualOff", s, why);
        break;
      }
      case "ORDER": { Piece p = g.piece(Integer.parseInt(a.arg(1))); boolean on = "1".equals(a.arg(2)); p.ordered = on; g.log(on ? "log.manualOrder" : "log.manualUnorder", Msg.p(p)); break; }
      case "BACK": {   // a lost piece brought back to a hex, a unit at full strength
        Piece p = g.piece(Integer.parseInt(a.arg(1))); Hex h = Board.parse(a.arg(2)); g.need(p.gone && g.board.onBoard(h) && !g.occupied(h) || p.isLeader() && p.gone && g.board.onBoard(h) && g.leaderAt(h) == null, "err.override");
        p.gone = false; p.hex = h; if (!p.isLeader()) p.blocks = Math.max(p.kind.blocks, p.startBlocks); g.log("log.manualBack", Msg.p(p), h); break;
      }
      case "ROLL": {   // n dice by hand, through the module's dice (secured as any roll); at a target: its hits and flags counted
        int n = Integer.parseInt(a.arg(1)); g.need(n >= 1 && n <= 16, "err.override");
        Piece at = a.args.size() > 3 && !a.arg(2).equals("-") ? g.piece(Integer.parseInt(a.arg(2))) : null, d = at != null ? g.piece(Integer.parseInt(a.arg(3))) : null;
        java.util.List<Types.Face> faces = g.rollDice(n);
        Game.Roll r = g.showRoll(at != null ? at.side : g.active(), Msg.of("ov.manualRoll"), faces, d == null ? -1 : d.id);
        if (d != null) {
          boolean close = at.hex != null && d.hex != null && Board.distance(at.hex, d.hex) <= 1;
          int hits = 0, flags = 0;
          for (Types.Face f : faces) {   // a unit: its symbol, and swords in Close Combat; a leader: swords
            if (f == Types.Face.FLAG) flags++;
            else if (d.isLeader() ? f == Types.Face.SWORD : (f.symbol() != null && f.symbol() == d.kind.symbol) || (close && f == Types.Face.SWORD)) hits++;
          }
          r.hits = hits; r.flags = flags;
          if (g.supervised(at.side)) { int rules = g.diceByRules(at, d); g.log(rules == n ? "log.monitorDiceOk" : "log.monitorDiceNo", n, rules); }
          g.log("log.manualRollAt", Msg.p(at), Msg.dice(faces), Msg.p(d), hits, flags);
        } else g.log("log.manualRoll", n, Msg.dice(faces));
        break;
      }
      case "DRAWC": { Side s = Side.valueOf(a.arg(1)); g.need(g.solo == null, "err.override"); g.hands.get(s).add(g.drawCard(s)); g.log("log.manualDraw", s); break; }
      case "TAKEDISC": { Side s = Side.valueOf(a.arg(1)); g.need(g.solo == null, "err.override"); Card c = Card.valueOf(a.arg(2)); g.need(g.discard.remove(c), "err.override"); g.hands.get(s).add(c); g.log("log.manualTake", s, c); break; }
      case "DISCARDC": { Side s = Side.valueOf(a.arg(1)); g.need(g.solo == null, "err.override"); Card c = Card.valueOf(a.arg(2)); g.need(g.hands.get(s).remove(c), "err.override"); g.discard.add(c); g.log("log.manualDiscard", s, c); break; }
      case "DISCARDR": { Side s = Side.valueOf(a.arg(1)); g.need(g.solo == null, "err.override"); java.util.List<Card> h = g.hands.get(s); g.need(!h.isEmpty() && !g.hiddenHands(), "err.override");   /* hidden hands: a correction never has a hidden card shown */ Card c = h.remove(g.rand(h.size())); g.discard.add(c); g.log("log.manualDiscardRandom", s, c); break; }
      case "NOTE": {   // why the corrections after it were needed, nothing changed (a classic game imported): OVERRIDE|NOTE|why|id
        g.overrides--;
        String why = a.arg(1); Piece p = a.arg(2) == null || a.arg(2).equals("-") ? null : g.piece(Integer.parseInt(a.arg(2)));
        Msg rule;
        if (why == null || !why.startsWith("why.")) rule = Msg.of("note.classicUnknown");
        else { String[] f = why.split(":"); Object[] n = new Object[f.length - 1]; for (int i = 1; i < f.length; i++) n[i - 1] = Integer.parseInt(f[i]); rule = Msg.of(f[0], n); }
        if (p == null) g.log("log.classicNoteAll"); else g.log("log.classicNote", rule, Msg.p(p));
        break;
      }
      case "SWAPC": {   // a Command card put in a hand in place of another, which goes back to the deck: OVERRIDE|SWAPC|side|out|in
        Side s = Side.valueOf(a.arg(1)); g.need(g.solo == null, "err.override"); Card out = Card.valueOf(a.arg(2)), in = Card.valueOf(a.arg(3));
        g.need(!g.hiddenHands() && g.hands.get(s).contains(out) && (g.deck.contains(in) || g.discard.contains(in)), "err.override");
        if (!g.deck.remove(in)) g.discard.remove(in);
        g.hands.get(s).remove(out); g.hands.get(s).add(in); g.deck.add(out);
        g.log("log.overrideSwapCard", s, out, in); break;
      }
      case "CATCHUP": {   // OVERRIDE|CATCHUP|side|reason: the side whose turn has just ended completes what its card still allowed
        g.need(g.catchUpAvailable() && g.lastTurn.side == Side.valueOf(a.arg(1)), "err.notLegalNow");
        g.overrides--;   // not itself a change to the battlefield
        g.log("log.catchUpWhy", g.lastTurn.side, a.args.size() > 2 ? a.arg(2) : "");
        CatchUp.start(g);
        break;
      }
      default: throw g.err("err.override");
    }
  }
}
