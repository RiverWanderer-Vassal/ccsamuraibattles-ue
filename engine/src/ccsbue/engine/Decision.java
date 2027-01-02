// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Msg;
import ccsbue.engine.Board.Hex;
import ccue.engine.Side;
import java.util.*;

/** What the engine is waiting for: who must act, what kind of input, and the legal choices. */
public final class Decision implements java.io.Serializable {
  public enum Kind {
    PLAY_CARD,        // active player plays a Command card (cards = hand)
    ORDER,            // select units/leaders to order (pieces = orderable), ORDERS_DONE to finish
    MOVE,             // move ordered pieces, MOVES_DONE to finish
    COMBAT,           // pick an ordered unit and a target, COMBAT_DONE to finish
    RESPOND,          // defender's response to a declared Close Combat (options: STAND, FIRST_STRIKE, Dragon cards)
    IGNORE_FLAGS,     // owner chooses how many flags to ignore (0..max)
    RETREAT,          // owner chooses the next retreat hex (hexes)
    LEADER_RETREAT,   // owner chooses where a lone leader retreats to (hexes; "SEPPUKU" in options)
    ADVANCE,          // gain ground (hexes), or DECLINE
    BONUS_ATTACK,     // bonus Close Combat target (hexes), or DECLINE
    SELECT_PIECE,     // generic piece pick (a Dragon card's target), DECLINE to stop where allowed
    SELECT_HEX,       // generic hex pick
    CHOOSE,           // generic choice among options (RESPOND|option)
    DRAGON,           // a Dragon card may be played now (options: card names), or DECLINE
    PREROLL,          // before a combat roll: options ROLL, INSPIRE, Dragon card names
    CHOOSE_CARD,      // Order One Unit: keep one of the cards drawn (cards); Wise Advisor: pick from the discard
    DRAGON_DISCARD,   // end of turn: discard a Dragon card for 1 H&F (options), or DECLINE
    END_CHOICE,       // end of turn: draw a Dragon card or take 2 H&F (options DRAGON, HONOR)
    SOLO_FLIP,        // CDG Solo System: turn up a face-down card in one of the slots offered (options A-E; CHOOSE_CARD|slot)
    SOLO_KEEP,        // Power of Three: keep one of the cards left at the end of the turn (cards; CHOOSE_CARD|card)
    LEADER_CHECK,     // a leader casualty check waits for its roll (ROLL), made by the other side (subject = the leader)
    GAME_OVER
  }

  public final Kind kind;
  public final Side side;
  /** English prompt (logs, tests); the UI renders {@link #msg} in the reader's language. */
  public final String prompt;
  public final Msg msg;
  public final List<Hex> hexes = new ArrayList<>();
  public final List<Integer> pieces = new ArrayList<>();
  public final List<Card> cards = new ArrayList<>();
  public final List<String> options = new ArrayList<>();
  /** Answers a person may take as a shortcut, kept out of options so bots and random play never see them (the end of turn's
   *  "End turn, draw a Dragon card" and "End turn, take 2 Honor & Fortune": Mark, 2 Jan 2027). */
  public final List<String> quick = new ArrayList<>();
  public int max;             // IGNORE_FLAGS maximum, or remaining selections
  public int freeMax = -1;    // IGNORE_FLAGS: of max, those from support, a leader, the unit itself or terrain (not a Dragon card); -1 = all of max
  public int dice, bonusDice, inspireGain;   // PREROLL: the dice to roll now, of them those Inspire added, and what one more Inspire adds
  public boolean canDecline;  // DECLINE allowed
  /** The piece this decision is about (the retreating unit, the advancing unit, the defender...), or 0. */
  public int subject;

  public Decision(Kind k, Side s, Msg msg, String english) { kind = k; side = s; this.msg = msg; this.prompt = english; }
  /** A copy with these cards instead (hidden hands: this computer's view of its own cards). */
  public Decision copyWithCards(List<Card> cs) {
    Decision d = new Decision(kind, side, msg, prompt);
    d.hexes.addAll(hexes); d.pieces.addAll(pieces); d.options.addAll(options); d.cards.addAll(cs); d.max = max; d.canDecline = canDecline; d.subject = subject;
    return d;
  }
  @Override public String toString() {
    return kind + " (" + side + "): " + prompt + (hexes.isEmpty() ? "" : " hexes=" + hexes) + (pieces.isEmpty() ? "" : " pieces=" + pieces)
        + (options.isEmpty() ? "" : " options=" + options) + (cards.isEmpty() ? "" : " cards=" + cards) + (max > 0 ? " max=" + max : "");
  }
}
