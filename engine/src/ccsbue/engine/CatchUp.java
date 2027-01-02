// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Types.*;
import java.util.*;

/**
 * Catch-up (core InGameRules, v0.225.0; rulings as Napoleonics UE, Mark 3 Nov 2026): the side whose turn has just ended
 * completes what its last Command card still allowed, from the end of its turn until the other side plays its card.
 * Orders left on the card may still be given (limits included; nothing ordered twice, no order taken back), units that
 * did not move may move, units that did not battle may battle, and Dragon cards may be played in its battles as the
 * rules allow (still one a turn). The other side's start-of-turn checks are undone and made again when the catch-up ends.
 * The draw, the Dragon card or Honor & Fortune choice and the rest of the end of the turn are not repeated.
 *
 * <p>Not offered (Samurai Battles only) when the other side's start of turn did something that can't be put back: a roll
 * (Lack of Honor), a captured command tent (its random discard), a card drawn for banners, or terrain razed. Nor in solo
 * play, nor while an army plays with the rules off.
 */
final class CatchUp {
  private CatchUp() {}

  /** A piece's turn flags. */
  static final class Flags implements java.io.Serializable {
    final boolean ordered, moveDone, battled, noBattle, detached, leaderJoined, efficient, through;
    final int moved, fires, extraDice, extraMove; final Hex startHex;
    Flags(Piece p) {
      ordered = p.ordered; moveDone = p.moveDone; battled = p.battled; noBattle = p.noBattle; detached = p.detached; leaderJoined = p.leaderJoined;
      efficient = p.efficient; through = p.through; moved = p.moved; fires = p.fires; extraDice = p.extraDice; extraMove = p.extraMove; startHex = p.startHex;
    }
    void into(Piece p) {
      p.ordered = ordered; p.moveDone = moveDone; p.battled = battled; p.noBattle = noBattle; p.detached = detached; p.leaderJoined = leaderJoined;
      p.efficient = efficient; p.through = through; p.moved = moved; p.fires = fires; p.extraDice = extraDice; p.extraMove = extraMove; p.startHex = startHex;
    }
  }

  /** What a side's turn left, as it ended. */
  static final class Turn implements java.io.Serializable {
    final Side side; final int turn, command, leadershipLeader, extraOrders;
    final Card played, effective; final int[] symbolsLeft; final List<Face> cardDice; final boolean oneUnitChoice;
    final List<Integer> orderSeq; final Set<String> turnEffects; final EnumMap<Side, Dragon> dragonPlayed;
    final Map<Integer, Flags> flags = new TreeMap<>();
    Turn(Game g) {
      side = g.active; turn = g.turn; command = g.command; leadershipLeader = g.leadershipLeader; extraOrders = g.extraOrders;
      played = g.played; effective = g.effective; symbolsLeft = g.symbolsLeft == null ? null : g.symbolsLeft.clone();
      cardDice = new ArrayList<>(g.cardDice); oneUnitChoice = g.oneUnitChoice;
      orderSeq = new ArrayList<>(g.orderSeq); turnEffects = new TreeSet<>(g.turnEffects); dragonPlayed = new EnumMap<>(g.dragonPlayed);
      for (Piece p : g.pieces) flags.put(p.id, new Flags(p));
    }
  }

  /** The battlefield's scoring as a side's turn began, before its start-of-turn checks. */
  static final class Start implements java.io.Serializable {
    final EnumMap<Side, Integer> banners, honor, hands, dragonHands; final EnumMap<Side, List<Msg>> bannerLog; final EnumMap<Side, List<int[]>> bannerInfo;
    final Map<String, Integer> objectiveHeld; final Set<String> scored; final Set<Side> tentGone;
    final int pool, deck, discard, dragonDeck, rolls, terrain; final Side winner; final boolean draw, objectiveBanner; final String endReason;
    boolean overAtStart;   // set once, as the start-of-turn checks end
    Start(Game g) {
      banners = new EnumMap<>(g.banners); honor = new EnumMap<>(g.honor);
      hands = new EnumMap<>(Side.class); dragonHands = new EnumMap<>(Side.class);
      for (Side s : Side.values()) { hands.put(s, g.hands.get(s).size()); dragonHands.put(s, g.dragonHands.get(s).size()); }
      bannerLog = new EnumMap<>(Side.class); for (Map.Entry<Side, List<Msg>> e : g.bannerLog.entrySet()) bannerLog.put(e.getKey(), new ArrayList<>(e.getValue()));
      bannerInfo = new EnumMap<>(Side.class);
      for (Map.Entry<Side, List<int[]>> e : g.bannerInfo.entrySet()) { List<int[]> l = new ArrayList<>(); for (int[] x : e.getValue()) l.add(x.clone()); bannerInfo.put(e.getKey(), l); }
      objectiveHeld = new TreeMap<>(g.objectiveHeld); scored = new TreeSet<>(g.scored); tentGone = EnumSet.noneOf(Side.class); tentGone.addAll(g.tentGone);
      pool = g.pool; deck = g.deck.size(); discard = g.discard.size(); dragonDeck = g.dragonDeck.size(); rolls = g.rolls.size(); terrain = g.board.terrainSig();
      winner = g.winner; draw = g.draw; objectiveBanner = g.objectiveBanner; endReason = g.endReason;
    }
    /** Nothing was done that can't be put back. */
    boolean clean(Game g) {
      if (!tentGone.equals(g.tentGone) || deck != g.deck.size() || discard != g.discard.size() || dragonDeck != g.dragonDeck.size() || rolls != g.rolls.size() || terrain != g.board.terrainSig()) return false;
      for (Side s : Side.values()) if (hands.get(s) != g.hands.get(s).size() || dragonHands.get(s) != g.dragonHands.get(s).size()) return false;
      return true;
    }
    void restore(Game g) {
      g.banners.clear(); g.banners.putAll(banners); g.honor.clear(); g.honor.putAll(honor);
      for (Side s : Side.values()) { g.bannerLog.get(s).clear(); g.bannerLog.get(s).addAll(bannerLog.get(s)); g.bannerInfo.get(s).clear(); for (int[] x : bannerInfo.get(s)) g.bannerInfo.get(s).add(x.clone()); }
      g.objectiveHeld.clear(); g.objectiveHeld.putAll(objectiveHeld); g.scored.clear(); g.scored.addAll(scored);
      g.pool = pool; g.winner = winner; g.draw = draw; g.objectiveBanner = objectiveBanner; g.endReason = endReason;
    }
  }

  /** Possible now: from the end of a side's turn until the other side plays its card (also when the other side's
   *  start-of-turn checks have just won it the game). */
  static boolean available(Game g) {
    Turn r = g.lastTurn; Start st = g.startRec;
    if (!g.option(Game.CATCH_UP) || g.catchUp || r == null || st == null || g.solo != null || g.anyManual() || g.active == null || r.side != g.active.other() || r.turn != g.turn - 1 || !g.procs.isEmpty() || r.effective == null) return false;
    if (!st.clean(g)) return false;
    if (g.phase == Game.Phase.OVER) return st.overAtStart && g.winner != r.side;
    return g.phase == Game.Phase.CARD && g.decision != null && g.decision.kind == Decision.Kind.PLAY_CARD;
  }

  static void start(Game g) {
    Turn r = g.lastTurn;
    g.startRec.restore(g);   // the other side's start-of-turn banners are undone (made again when the catch-up ends)
    g.catchUp = true; g.procs.clear(); g.cardPending = false;
    g.active = r.side; g.turn = r.turn;
    g.played = r.played; g.effective = r.effective; g.command = r.command; g.leadershipLeader = r.leadershipLeader; g.extraOrders = r.extraOrders;
    g.symbolsLeft = r.symbolsLeft == null ? null : r.symbolsLeft.clone(); g.cardDice.clear(); g.cardDice.addAll(r.cardDice); g.oneUnitChoice = r.oneUnitChoice;
    g.orderSeq.clear(); g.orderSeq.addAll(r.orderSeq); g.turnEffects.clear(); g.turnEffects.addAll(r.turnEffects);
    g.dragonPlayed.clear(); g.dragonPlayed.putAll(r.dragonPlayed);   // still one Dragon card a turn (those played are in the discards)
    g.endStep = 0; g.quickEnd = null; g.drawChoice.clear(); g.routes.clear(); g.onCards = 0;
    g.turnRollStart = g.battleRollStart = g.rolls.size(); g.rollsAtOrders = g.rolls.size();   // no order taken back past a roll
    g.catchUpLocked.clear();
    for (Piece p : g.pieces) {
      Flags f = r.flags.get(p.id);
      if (f != null) f.into(p); else p.resetTurn();
      if (p.moved > 0) p.moveDone = true;   // a piece that moved does not move again
      if (p.ordered || p.detached) g.catchUpLocked.add(p.id);   // nor is an ordered piece ordered again (or un-ordered)
    }
    g.log("log.catchUpStart", g.active, g.played);
    if (freeOrders(g.effective) && Orders.remaining(g) != 0) { g.phase = Game.Phase.ORDER; Orders.orderDecision(g); }
    else Moves.begin(g);
  }

  /** Cards whose orders are not a free choice of units now (Shogun's rolled symbols are, while any are left). */
  static boolean freeOrders(Card c) { return c != null && c != Card.FIRST_STRIKE && c != Card.COUNTER_ATTACK; }

  /** The catch-up ends (its last battle fought, or nothing more to do): the other side's start-of-turn checks are made
   *  again on the battlefield as it is now. */
  static void end(Game g) {
    Turn r = g.lastTurn;
    g.catchUp = false; g.catchUpLocked.clear(); g.procs.clear();
    for (Map.Entry<Side, Dragon> e : g.dragonPlayed.entrySet()) if (e.getValue() != null && (r == null || r.dragonPlayed.get(e.getKey()) != e.getValue())) g.dragonDiscard.add(e.getValue());
    g.pool += g.onCards; g.onCards = 0;
    for (Side s : new ArrayList<>(g.firstStrikeDraws)) { g.hands.get(s).add(g.drawCard(s)); g.log("log.firstStrikeDraw", s); }
    g.firstStrikeDraws.clear();
    g.lastTurn = new Turn(g);   // a further catch-up starts from here
    g.log("log.catchUpEnd", g.active);
    g.active = g.active.other(); g.turn++;
    g.turnStart();
  }
}
