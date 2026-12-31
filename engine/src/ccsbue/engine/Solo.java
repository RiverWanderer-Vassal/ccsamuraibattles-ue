// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccsbue.engine.Board.*;
import ccsbue.engine.Decision.Kind;
import java.util.*;

/**
 * Solitaire card systems for one person playing both sides, chosen at the start (game options SOLO:CDG or SOLO:PO3).
 * Ported from CCM UE's Solo (itself from CCA UE's), with Samurai Battles' own playsheet.
 *
 * <p><b>CDG Solo System</b> (GMT; CDG Solo System Pack 1, "Commands &amp; Colors: Samurai Battles" playsheet, original
 * by Ken Kuhn). Each side's hand is a Card Display of five slots A-E, one card each, dealt face down; A and B are turned
 * face up. The Max Hand Size marker stands at the side's Command; the difference adds second (face-down) cards: 1 = A;
 * 2 = A, D; 3 = A, B, D; 4+ = A, B, D, E. At the start of a turn the Fate Die is rolled (A or B; A, B or C; C or the
 * lowest order-count face-up card in A, B, D, E; C, D or E; D or E; a face-up Tactic card or the lowest order-count
 * face-up card, turning cards up until two are), the named slots are turned up and one of the allowed cards is played;
 * its slot is refilled face down at the end of the turn. A result that allows no card is rolled again; with five
 * face-up cards none of which can be played, slot A's card is discarded and cards are drawn until one can be played.
 * "Lowest order-count": Section and Leadership cards by the units they would order now (Tactic cards, including the
 * coloured-symbol cards, have none). The !! has no effect in this game.
 * <br>Samurai Battles: Dragon cards stay face up beside the display (the game's own Dragon hand). A First Strike face
 * up on the inactive side's display answers a Close Combat without the Fate Die; its slot is refilled face down.
 * Seppuku, a lost Personal Challenge, a captured command tent (and other card losses): a random face-up card leaves
 * the display (the Random Card Selection chart), the Max Hand Size drops by 1 and the display is adjusted by the
 * Variable Hand Size rules. A side that may not draw (Tedorigawa) lowers its Max Hand Size the same way, on the
 * played slot. Shogun (and every reshuffle): the face-down display cards go back into the deck too and are replaced.
 * Order One Unit: one card refills the played slot, face up. End of turn: with 2 or fewer Honor &amp; Fortune tokens
 * the side takes the 2 tokens.
 *
 * <p><b>Power of Three</b> (Richard Borg's solo method, published for C&amp;C Napoleonics; offered by Mark's own Samurai
 * Battles module). Each side holds three cards, unseen until its turn. On its turn a side plays one; at the end of the
 * turn it keeps one of the others (known to it), discards the rest and draws back up to three (after Order One Unit,
 * up to four), the new cards unseen until its next turn. A First Strike may be played out of turn from any card the
 * side holds, and is replaced at the end of the turn. "Equal to Command" is the scenario's Command.
 */
public final class Solo implements java.io.Serializable {
  private static final long serialVersionUID = 1L;
  public enum Mode { CDG, PO3 }
  public static final String[] FATE = { "AB", "ABC", "C", "CDE", "DE", "T" };
  public static final String SLOTS = "ABCDE";

  /** A card on a CDG display. */
  public static final class Slotted implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public final Card card; public boolean up;
    Slotted(Card c, boolean up) { card = c; this.up = up; }
  }

  public final Mode mode;
  /** CDG: each side's five slots (A-E); a slot may hold a second card for a larger Command. */
  public final EnumMap<Side, List<List<Slotted>>> display = new EnumMap<>(Side.class);
  /** CDG: slots that keep a second card when refilled (from the Command difference). */
  public final EnumMap<Side, Set<Integer>> doubled = new EnumMap<>(Side.class);
  /** The side's Command (the Max Hand Size marker). */
  public final EnumMap<Side, Integer> level = new EnumMap<>(Side.class);
  /** CDG: this turn's Fate Die face (index into FATE), or -1; the game turn it was rolled in. */
  public int fate = -1, fateTurn = -1;
  /** CDG: slots the current Fate result allows. */
  public final Set<Integer> allowed = new TreeSet<>();
  /** CDG: slot of the card played this turn; slots emptied by a First Strike played out of turn. */
  public int playedSlot = -1;
  public final List<int[]> outSlots = new ArrayList<>();   // {side ordinal, slot}
  /** CDG: face-up cards still to be turned for the Tactic result (the player picks the slots). */
  public int flipsNeeded;
  /** CDG: the forced play when the whole display is face up and unplayable. */
  public Card forced;
  /** CDG: a known card that refills the played slot face up (Wise Advisor's card from the discard). */
  public Card refillUp;
  /** PO3: the card each side kept (known to it); the rest of its hand is unseen until its turn. */
  public final EnumMap<Side, Card> kept = new EnumMap<>(Side.class);
  /** PO3: the side has looked at its hand (its turn has begun). */
  public final EnumMap<Side, Boolean> seen = new EnumMap<>(Side.class);

  Solo(Mode m) { mode = m; }

  static Solo of(Game g) {
    Mode m = g.options.contains("SOLO:CDG") ? Mode.CDG : g.options.contains("SOLO:PO3") ? Mode.PO3 : null;
    return m == null ? null : new Solo(m);
  }

  // ================================================================== set-up

  /** Deals the solo hands in place of the opening Command hands. */
  void deal(Game g) {
    for (Side s : Side.values()) { level.put(s, g.scenario.cards.get(s)); seen.put(s, false); }
    if (mode == Mode.PO3) {
      for (Side s : Side.values()) { List<Card> h = g.hands.get(s); while (h.size() < 3) h.add(g.drawCard(s, 3 - h.size())); }
      g.log("log.po3Deal");
      return;
    }
    for (Side s : Side.values()) {
      List<List<Slotted>> d = new ArrayList<>();
      for (int i = 0; i < 5; i++) d.add(new ArrayList<>());
      display.put(s, d); doubled.put(s, new TreeSet<>());
    }
    for (int i = 0; i < 5; i++) for (Side s : Side.values()) display.get(s).get(i).add(new Slotted(g.drawCard(s), false));
    Side big = level.get(Side.TOP) > level.get(Side.BOTTOM) ? Side.TOP : Side.BOTTOM;
    int diff = Math.abs(level.get(Side.TOP) - level.get(Side.BOTTOM));
    for (int slot : extraSlots(diff)) { display.get(big).get(slot).add(new Slotted(g.drawCard(big), false)); doubled.get(big).add(slot); }
    for (Side s : Side.values()) for (int slot = 0; slot < 2; slot++) display.get(s).get(slot).get(0).up = true;   // A and B face up
    sync(g);
    g.log("log.cdgDeal", Side.TOP, level.get(Side.TOP), Side.BOTTOM, level.get(Side.BOTTOM));
  }
  /** The variable hand size table: slots that take a second card for a Command difference. */
  static int[] extraSlots(int diff) {
    switch (Math.min(diff, 4)) {
      case 1: return new int[] { 0 };
      case 2: return new int[] { 0, 3 };
      case 3: return new int[] { 0, 1, 3 };
      case 4: return new int[] { 0, 1, 3, 4 };
      default: return new int[0];
    }
  }
  /** The slot the table adds going from a difference of diff - 1 to diff (A, D, B, E), or -1 past 4. */
  static int addedSlot(int diff) { return diff >= 1 && diff <= 4 ? new int[] { 0, 3, 1, 4 }[diff - 1] : -1; }
  /** CDG: the cards on a side's display. */
  public int displayCount(Side s) { int n = 0; for (List<Slotted> sl : display.get(s)) n += sl.size(); return n; }
  /** The engine's hand list mirrors the display (every card on it). */
  void sync(Game g) {
    if (mode != Mode.CDG) return;
    for (Side s : Side.values()) { List<Card> h = g.hands.get(s); h.clear(); for (List<Slotted> sl : display.get(s)) for (Slotted c : sl) h.add(c.card); }
  }

  // ================================================================== a turn

  /** The card decision at the start of a turn (also rebuilt after a procedure before the card): the Fate Die once a turn. */
  void cardDecision(Game g) {
    Side s = g.active;
    if (mode == Mode.PO3) {
      seen.put(s, true);
      Decision d = g.dec(Kind.PLAY_CARD, s, "prompt.playCard", s);
      for (Card c : g.hands.get(s)) if (g.playable(c) && !d.cards.contains(c)) d.cards.add(c);
      g.decision = d;
      return;
    }
    if (fateTurn != g.turn) {
      fateTurn = g.turn; fate = -1; allowed.clear(); playedSlot = -1; forced = null; flipsNeeded = 0; refillUp = null;
      rollFate(g);
      return;
    }
    if (forced != null) { Decision d = g.dec(Kind.PLAY_CARD, s, "prompt.soloForced", s, forced); d.cards.add(forced); g.decision = d; return; }
    if (flipsNeeded > 0) { askFlip(g); return; }
    offer(g);
  }

  private void rollFate(Game g) {
    Side s = g.active;
    for (int tries = 0; ; tries++) {
      if (tries >= 200) { forcedDraw(g); return; }   // a guard: rerolls that never find a card
      fate = g.rand(6);
      g.log("log.fate", s, Msg.k("fate." + FATE[fate]));
      allowed.clear(); flipsNeeded = 0;
      switch (FATE[fate]) {
        case "AB": flip(s, 0, 1); allowed.addAll(Arrays.asList(0, 1)); break;
        case "ABC": flip(s, 0, 1, 2); allowed.addAll(Arrays.asList(0, 1, 2)); break;
        case "C": flip(s, 2); allowed.add(2); break;
        case "CDE": flip(s, 2, 3, 4); allowed.addAll(Arrays.asList(2, 3, 4)); break;
        case "DE": flip(s, 3, 4); allowed.addAll(Arrays.asList(3, 4)); break;
        case "T": flipsNeeded = Math.min(Math.max(0, 2 - faceUpCount(s)), faceDownCount(s)); break;
      }
      sync(g);
      if (flipsNeeded > 0) { askFlip(g); return; }
      if (!playableCards(g).isEmpty()) { offer(g); return; }
      if (allFaceUp(s) && noneUsable(g, s)) { forcedDraw(g); return; }
      g.log("log.fateReroll", s);
    }
  }

  private void askFlip(Game g) {
    Decision d = g.dec(Kind.SOLO_FLIP, g.active, "prompt.soloFlip", g.active, flipsNeeded);
    for (int i = 0; i < 5; i++) for (Slotted c : display.get(g.active).get(i)) if (!c.up) { d.options.add(String.valueOf(SLOTS.charAt(i))); break; }
    g.decision = d;
  }
  /** SOLO_FLIP: turn the face-down card in the chosen slot. */
  void acceptFlip(Game g, Action a) {
    g.need(a.type == Action.Type.CHOOSE_CARD && g.decision.options.contains(a.arg(0)), "err.notLegalNow");
    int slot = SLOTS.indexOf(a.arg(0));
    Slotted turned = null;
    for (Slotted c : display.get(g.active).get(slot)) if (!c.up) { c.up = true; turned = c; break; }   // one card at a time
    flipsNeeded--;
    g.log("log.soloFlipped", g.active, a.arg(0), turned.card);
    sync(g);
    if (flipsNeeded > 0 && faceDownCount(g.active) > 0) { askFlip(g); return; }
    flipsNeeded = 0;
    if (!playableCards(g).isEmpty()) { offer(g); return; }
    if (allFaceUp(g.active) && noneUsable(g, g.active)) { forcedDraw(g); return; }
    g.log("log.fateReroll", g.active);
    rollFate(g);
  }

  /** The cards the Fate result allows, as a PLAY_CARD decision. */
  private void offer(Game g) {
    Decision d = g.dec(Kind.PLAY_CARD, g.active, "prompt.soloPlay", g.active, Msg.k("fate." + FATE[fate]));
    for (Card c : playableCards(g)) if (!d.cards.contains(c)) d.cards.add(c);
    g.decision = d;
  }
  /** Five face-up unplayable cards: discard slot A, draw until a playable card shows; it is played. */
  private void forcedDraw(Game g) {
    Side s = g.active;
    List<Slotted> a = display.get(s).get(0);
    if (!a.isEmpty()) { Slotted gone = a.remove(0); g.discard.add(gone.card); g.log("log.cdgForced", s, gone.card); }
    Card c;
    for (int n = 0; ; n++) {
      c = g.drawCard(s);
      if (usable(c) || n >= 60) break;
      g.discard.add(c); g.log("log.cdgDiscardDrawn", c);
    }
    a.add(0, new Slotted(c, true));
    sync(g);
    forced = c; allowed.clear(); allowed.add(0); fate = -1;
    Decision d = g.dec(Kind.PLAY_CARD, s, "prompt.soloForced", s, c);
    d.cards.add(c);
    g.decision = d;
  }

  /** Tactic cards for the playsheet (the coloured-symbol cards are Tactic cards in this game). */
  static boolean tactic(Card c) { return c.group == Card.Group.TACTIC || c.group == Card.Group.SYMBOL; }

  /** Cards the active side may play now. */
  public List<Card> playableCards(Game g) {
    Side s = g.active;
    List<Card> out = new ArrayList<>();
    if (mode == Mode.PO3) { for (Card c : g.hands.get(s)) if (g.playable(c)) out.add(c); return out; }
    if (forced != null) { out.add(forced); return out; }
    List<List<Slotted>> d = display.get(s);
    String f = fate >= 0 ? FATE[fate] : "";
    for (int i : allowed) for (Slotted c : d.get(i)) if (c.up && usable(c.card)) out.add(c.card);
    if (f.equals("C") || f.equals("T")) {
      // ... or the lowest order-count face-up card (slots A, B, D, E for the C result; the whole display for T)
      List<Card> cand = new ArrayList<>();
      for (int i = 0; i < 5; i++) {
        if (f.equals("C") && i == 2) continue;
        for (Slotted c : d.get(i)) if (c.up && !tactic(c.card)) cand.add(c.card);
      }
      int low = Integer.MAX_VALUE;
      for (Card c : cand) low = Math.min(low, orderCount(g, c));
      for (Card c : cand) if (orderCount(g, c) == low) out.add(c);
      if (f.equals("T")) for (int i = 0; i < 5; i++) for (Slotted c : d.get(i)) if (c.up && tactic(c.card) && usable(c.card)) out.add(c.card);
    }
    return out;
  }
  /** First Strike orders nothing on one's own turn (it answers a Close Combat). */
  private static boolean usable(Card c) { return c != Card.FIRST_STRIKE; }

  /** The playsheet's "order count": units the card can order with the battlefield as it is now. */
  public int orderCount(Game g, Card c) {
    Side s = g.active;
    List<Piece> units = g.units(s);
    int cmd = level.get(s);
    switch (c.group) {
      case SECTION: case ADVANCE: {
        int[] cap = new int[3];
        Flank adv = c.advanceFlank();
        for (Flank f : Flank.values()) cap[f.ordinal()] = c.group == Card.Group.ADVANCE ? (f == adv ? cmd : 0) : c.orders(f);
        List<EnumSet<Flank>> need = new ArrayList<>();   // units on one section first, then those on a dotted line
        for (Piece p : units) need.add(g.board.flanks(p.hex, s));
        need.sort(Comparator.comparingInt(EnumSet::size));
        int n = 0;
        for (EnumSet<Flank> fs : need) for (Flank f : fs) if (cap[f.ordinal()] > 0) { cap[f.ordinal()]--; n++; break; }
        return n;
      }
      case LEADERSHIP: {
        int best = 0;
        for (Piece l : g.own(s)) {
          if (!l.isLeader()) continue;
          Piece here = g.unitAt(l.hex);
          int n = here != null && here.side == s ? 1 : 0;
          Set<Hex> seenHex = new HashSet<>(); seenHex.add(l.hex); Deque<Hex> q = new ArrayDeque<>(); q.add(l.hex); int linked = 0;
          while (!q.isEmpty() && linked < c.linkedHexes()) {
            Hex h = q.poll();
            for (Hex nb : g.board.neighbours(h)) {
              if (linked >= c.linkedHexes() || !seenHex.add(nb)) continue;
              Piece u = g.unitAt(nb);
              if (u != null && u.side == s) { linked++; q.add(nb); }
            }
          }
          best = Math.max(best, n + linked);
        }
        return best;
      }
      default: return Integer.MAX_VALUE;
    }
  }

  /** PLAY_CARD: take the card off the display (from an allowed slot) or out of the hand. */
  void played(Game g, Card c) {
    if (mode == Mode.PO3) { g.hands.get(g.active).remove(c); if (kept.get(g.active) == c) kept.remove(g.active); return; }
    List<List<Slotted>> d = display.get(g.active);
    int slot = -1;
    if (forced != null) slot = 0;
    else {
      for (int i : allowed) if (slot < 0) for (Slotted x : d.get(i)) if (x.up && x.card == c) { slot = i; break; }
      if (slot < 0) for (int i = 0; i < 5 && slot < 0; i++) for (Slotted x : d.get(i)) if (x.up && x.card == c) { slot = i; break; }
    }
    g.need(slot >= 0, "err.cardNotInHand");
    List<Slotted> sl = d.get(slot);
    for (Iterator<Slotted> it = sl.iterator(); it.hasNext(); ) { Slotted x = it.next(); if (x.up && x.card == c) { it.remove(); break; } }
    playedSlot = slot; forced = null;
    sync(g);
  }

  // ================================================================== out of turn, Dragon cards, losses

  /** Whether side s may play card c out of turn now (First Strike): CDG only face up; PO3 any card it holds. */
  boolean mayPlayOutOfTurn(Game g, Side s, Card c) {
    if (mode == Mode.PO3) return g.hands.get(s).contains(c);
    return faceUp(s, c) != null;
  }
  /** First Strike played out of turn: off the display (its slot refilled face down at the end of the turn) or out of
   *  the hand (PO3: one card drawn at the end of the turn). */
  void playOutOfTurn(Game g, Side s, Card c) {
    if (mode == Mode.PO3) { g.hands.get(s).remove(c); if (kept.get(s) == c) kept.remove(s); g.firstStrikeDraws.add(s); return; }
    int[] at = faceUp(s, c);
    g.need(at != null, "err.cardNotInHand");
    display.get(s).get(at[0]).remove(at[1]);
    outSlots.add(new int[] { s.ordinal(), at[0] });
    sync(g);
  }
  /** A card lost at random (seppuku, a lost Personal Challenge, a captured tent, scenario losses): CDG a random face-up
   *  card (all cards when none is up) leaves the display and the Max Hand Size drops by 1; PO3 a random card. */
  Card loseRandom(Game g, Side s) {
    if (mode == Mode.PO3) {
      List<Card> h = g.hands.get(s);
      level.put(s, Math.max(1, level.get(s) - 1));
      if (h.isEmpty()) return null;
      Card c = h.remove(g.rand(h.size())); if (kept.get(s) == c) kept.remove(s);
      return c;
    }
    List<int[]> up = new ArrayList<>(), all = new ArrayList<>();
    List<List<Slotted>> d = display.get(s);
    for (int i = 0; i < 5; i++) for (int j = 0; j < d.get(i).size(); j++) { all.add(new int[] { i, j }); if (d.get(i).get(j).up) up.add(new int[] { i, j }); }
    List<int[]> from = up.isEmpty() ? all : up;
    if (from.isEmpty()) return null;
    int[] at = from.get(g.rand(from.size()));
    Card c = d.get(at[0]).remove(at[1]).card;
    shrink(g, s, at[0]);
    sync(g);
    return c;
  }
  /** The Max Hand Size drops by 1 and the emptied slot is filled by the playsheet: while still the larger by 1/2/3 the
   *  second card of slot D/B/E moves into it (facing kept); equal: the second card of slot A; the smaller: a card from
   *  the deck, and the other side gains a second card by the table. */
  void shrink(Game g, Side s, int slot) {
    Side o = s.other();
    int before = level.get(s) - level.get(o);
    level.put(s, Math.max(1, level.get(s) - 1));
    int after = level.get(s) - level.get(o);
    if (after == before) { if (slot >= 0) refillSlot(g, s, slot, null); return; }   // at the floor
    List<List<Slotted>> d = display.get(s);
    if (before > 0) {
      int from = addedSlot(before);   // the slot whose second card goes (A for 1, D for 2, B for 3, E for 4; none past 4)
      if (from < 0) { if (slot >= 0) refillSlot(g, s, slot, null); return; }
      doubled.get(s).remove(from);
      if (slot < 0 || slot == from) return;   // the slot just loses its second card
      List<Slotted> src = d.get(from);
      if (src.size() > 1) d.get(slot).add(src.remove(src.size() - 1));
      else if (from == playedSlot && d.get(slot).isEmpty()) playedSlot = slot;   // that second card was the one played: no card now; the end of turn refills this slot instead
    } else {
      if (slot >= 0) refillSlot(g, s, slot, null);
      int add = addedSlot(-after);
      if (add >= 0 && doubled.get(o).add(add) && display.get(o).get(add).size() < 2) display.get(o).get(add).add(new Slotted(g.drawCard(o), false));   // (a leftover second card already fills it)
    }
  }
  /** A known card into the hand (Wise Advisor's card from the discard): CDG it refills the played slot face up; PO3 it
   *  joins the hand. */
  void addKnown(Game g, Side s, Card c) {
    if (mode == Mode.PO3) { g.hands.get(s).add(c); return; }
    refillUp = c;
  }
  /** A card drawn outside the end of turn (White Dragon): CDG the Max Hand Size rises by 1 (a second card by the table);
   *  PO3 it joins the hand. */
  void extraCard(Game g, Side s) {
    if (mode == Mode.PO3) { g.hands.get(s).add(g.drawCard(s)); return; }
    levelChanged(g, s, level.get(s) + 1);
  }
  /** Wild Winds: the enemy's random card (CDG a face-up card, all when none is up) swaps with the card played, which
   *  takes its place face up. Returns the card taken. */
  Card swapRandom(Game g, Side e, Card played) {
    if (mode == Mode.PO3) { List<Card> h = g.hands.get(e); Card c = h.remove(g.rand(h.size())); if (kept.get(e) == c) kept.remove(e); h.add(played); return c; }
    List<int[]> up = new ArrayList<>(), all = new ArrayList<>();
    List<List<Slotted>> d = display.get(e);
    for (int i = 0; i < 5; i++) for (int j = 0; j < d.get(i).size(); j++) { all.add(new int[] { i, j }); if (d.get(i).get(j).up) up.add(new int[] { i, j }); }
    List<int[]> from = up.isEmpty() ? all : up;
    int[] at = from.get(g.rand(from.size()));
    Card c = d.get(at[0]).get(at[1]).card;
    d.get(at[0]).set(at[1], new Slotted(played, true));
    sync(g);
    return c;
  }

  // ================================================================== end of turn

  /** End of turn (CDG): the played slot refilled face down (Order One Unit: one card face up; Wise Advisor: its card
   *  face up), or, when the side may not draw, its Max Hand Size lowered on that slot; the slots of out-of-turn plays
   *  refilled. */
  void refill(Game g, boolean mayDraw, boolean orderOne) {
    for (int[] f : outSlots) refillSlot(g, Side.values()[f[0]], f[1], null);
    outSlots.clear();
    Side s = g.active;
    if (playedSlot >= 0) {
      if (refillUp != null) { refillSlot(g, s, playedSlot, refillUp, true); refillUp = null; }
      else if (!mayDraw) { g.log("log.cardFewer", s, level.get(s) - 1); shrink(g, s, playedSlot); }
      else if (orderOne) refillSlot(g, s, playedSlot, g.drawCard(s), true);
      else refillSlot(g, s, playedSlot, null);
    }
    playedSlot = -1;
    sync(g);
  }
  private void refillSlot(Game g, Side s, int slot, Card first) { refillSlot(g, s, slot, first, false); }
  private void refillSlot(Game g, Side s, int slot, Card first, boolean up) {
    List<Slotted> sl = display.get(s).get(slot);
    int want = doubled.get(s).contains(slot) ? 2 : 1;
    if (first != null && sl.size() < want) { sl.add(new Slotted(first, up)); first = null; }
    if (first != null) g.discard.add(first);
    while (sl.size() < want) sl.add(new Slotted(g.drawCard(s), false));
  }

  /** PO3, end of turn: keep one of the cards left (if more than one). */
  boolean needsKeep(Game g) { return mode == Mode.PO3 && g.hands.get(g.active).size() > 1; }
  Decision askKeep(Game g) {
    Decision d = g.dec(Kind.SOLO_KEEP, g.active, "prompt.po3Keep", g.active);
    for (Card c : g.hands.get(g.active)) if (!d.cards.contains(c)) d.cards.add(c);
    return d;
  }
  void acceptKeep(Game g, Card k) {
    List<Card> h = g.hands.get(g.active);
    g.need(h.contains(k), "err.cardNotInHand");
    List<Card> rest = new ArrayList<>(h); rest.remove(k);
    g.discard.addAll(rest); h.clear(); h.add(k); kept.put(g.active, k);
    g.log("log.po3Kept", g.active, rest.size());
  }
  /** PO3: draw back up to three (four after Order One Unit); the new cards are unseen until the side's next turn. */
  void po3Draw(Game g, Side s, boolean more) {
    List<Card> h = g.hands.get(s);
    int want = more ? 4 : 3;
    while (h.size() < want) h.add(g.drawCard(s, want - h.size()));
    seen.put(s, false);
  }

  /** A reshuffle (Shogun, an empty deck): the displays' face-down cards go back into the deck too and are replaced
   *  face down (the Samurai playsheet's Shogun note). */
  void reshuffle(Game g) {
    if (mode != Mode.CDG) return;
    List<int[]> holes = new ArrayList<>();
    for (Side s : Side.values()) {
      List<List<Slotted>> d = display.get(s);
      for (int i = 0; i < 5; i++) for (Iterator<Slotted> it = d.get(i).iterator(); it.hasNext(); ) { Slotted c = it.next(); if (!c.up) { g.deck.add(c.card); it.remove(); holes.add(new int[] { s.ordinal(), i }); } }
    }
    for (int[] h : holes) display.get(Side.values()[h[0]]).get(h[1]).add(new Slotted(g.deck.remove(g.rand(g.deck.size())), false));
    if (!holes.isEmpty()) g.log("log.cdgReshuffle", holes.size());
    sync(g);
  }

  /** The side's Command rose or fell (scenario hand growth, banner cards, White Dragon): CDG adds a second card to the
   *  next slot of the table for an increase; for a decrease the doubled slot is not refilled. PO3: only the Command. */
  void levelChanged(Game g, Side s, int newLevel) {
    level.put(s, Math.max(1, newLevel));
    if (mode != Mode.CDG) return;
    int diff = level.get(s) - level.get(s.other());
    Set<Integer> want = new TreeSet<>(); for (int i : extraSlots(Math.max(0, diff))) want.add(i);
    Set<Integer> other = new TreeSet<>(); for (int i : extraSlots(Math.max(0, -diff))) other.add(i);
    for (int i : want) if (doubled.get(s).add(i) && display.get(s).get(i).size() < 2) display.get(s).get(i).add(new Slotted(g.drawCard(s), false));   // a second card left over from before already fills it
    doubled.get(s).retainAll(want);
    doubled.get(s.other()).retainAll(other);
    sync(g);
  }

  // ================================================================== helpers

  private void flip(Side s, int... slots) { for (int i : slots) for (Slotted c : display.get(s).get(i)) c.up = true; }
  public int faceUpCount(Side s) { int n = 0; for (List<Slotted> sl : display.get(s)) for (Slotted c : sl) if (c.up) n++; return n; }
  public int faceDownCount(Side s) { int n = 0; for (List<Slotted> sl : display.get(s)) for (Slotted c : sl) if (!c.up) n++; return n; }
  private boolean allFaceUp(Side s) { return faceDownCount(s) == 0; }
  /** No card on the display can be played for any purpose (only First Strikes). */
  private boolean noneUsable(Game g, Side s) { for (List<Slotted> sl : display.get(s)) for (Slotted c : sl) if (usable(c.card)) return false; return true; }
  private int[] faceUp(Side s, Card card) { List<List<Slotted>> d = display.get(s); for (int i = 0; i < 5; i++) for (int j = 0; j < d.get(i).size(); j++) if (d.get(i).get(j).up && d.get(i).get(j).card == card) return new int[] { i, j }; return null; }
  /** Whether a card in side s's hand is face up (CDG: on the display; PO3: seen, or the card kept). */
  public boolean shownUp(Side s, Card c, int index) {
    if (mode == Mode.PO3) return Boolean.TRUE.equals(seen.get(s)) || (index == 0 && kept.get(s) == c);
    return false;
  }
}
