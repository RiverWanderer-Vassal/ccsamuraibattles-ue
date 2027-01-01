// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import java.util.*;

/**
 * One player input. Encoded as {@code TYPE|arg|arg...|~r1,r2,...} where the optional {@code ~} part carries the
 * random numbers (dice faces, card draws) the originating client generated, so every client and every replay
 * reaches the same state. Games started from 0.1.20 carry a seed instead ({@code |~S<prov>:<seed>[:<proof>]}): every
 * random number of the action is drawn from it, and its provenance says who made it (L: this client alone, P: both
 * players' clients together, S: the dice service), so a roll can be shown as secured or not.
 */
public final class Action {
  public enum Type {
    PLAY_CARD, ORDER, UNORDER, ORDER_SECTION, ORDERS_DONE,
    MOVE, MOVES_DONE,
    ATTACK, COMBAT_DONE,
    RESPOND, IGNORE_FLAGS, RETREAT, LEADER_RETREAT, ADVANCE, DECLINE, BONUS_ATTACK, DRAGON, INSPIRE,
    CHOOSE_CARD, SELECT_PIECE, SELECT_HEX,
    ROLL,
    OVERRIDE, CONCEDE,
    /** A table note (core TableNotes: READY, SEAT): logged, changes nothing in the game. */
    NOTE
  }

  public final Type type;
  public final List<String> args;
  final List<Integer> rolls;        // recorded randomness
  int rollCursor;
  /** The action's random seed (hex), its provenance (L, P, S) and proof (P: the requester's value, the responder's chain link, its commitment). */
  String seed, proof; char prov;
  /** This application drew random numbers (from the seed). */
  boolean drew;
  private ccue.engine.Draws draws;
  /** Hidden hands (HiddenHands): the service's deals made for this action ("d!seat!slots!sig"), the hidden cards it
   *  reveals ("k!card!salt") and the played cards it gave back to the service's deck for a reshuffle ("k,k,..."). Carried
   *  after the seed as {@code |~HD..}, {@code |~HR..} and {@code |~HB..}; not part of core(), which the deals are bound to
   *  (as CCA UE, CCN UE and Neptune UE). */
  final List<String> hdeals = new ArrayList<>(), hreveals = new ArrayList<>(); String hback;
  /** The same for the Dragon deck, a second service game (HiddenHands.DRAGONS; Mark 31 Dec 2026, "protect all cards"):
   *  carried after the Command deck's parts as {@code |~DD..}, {@code |~DR..} and {@code |~DB..}. */
  final List<String> ddeals = new ArrayList<>(), dreveals = new ArrayList<>(); String dback;
  /** Not sent: the place in the game the parts above were asked for (HiddenHands.askAgain). */
  transient String askedAt;

  public Action(Type t, String... a) { type = t; args = new ArrayList<>(Arrays.asList(a)); rolls = new ArrayList<>(); }
  private Action(Type t, List<String> a, List<Integer> r) { type = t; args = a; rolls = r; }

  public String arg(int i) { return i < args.size() ? args.get(i) : null; }
  public int intArg(int i) { return Integer.parseInt(args.get(i)); }

  public String encode() {
    String w = ccue.engine.Wire.encode(type.name(), args, rolls, seed, prov, proof);
    if (!hiddenParts()) return w;
    StringBuilder b = new StringBuilder(w);
    for (String d : hdeals) b.append("|~HD").append(d);
    for (String r : hreveals) b.append("|~HR").append(r);
    if (hback != null) b.append("|~HB").append(hback);
    for (String d : ddeals) b.append("|~DD").append(d);
    for (String r : dreveals) b.append("|~DR").append(r);
    if (dback != null) b.append("|~DB").append(dback);
    return b.toString();
  }
  /** Applied, it drew random numbers (rolls recorded, or a seed): a secure game asks the service for its seed. */
  public boolean random() { return seed != null || !rolls.isEmpty(); }
  /** Hidden hands: this action carries deals, reveals or cards given back. */
  public boolean hiddenParts() { return !hdeals.isEmpty() || !hreveals.isEmpty() || hback != null || !ddeals.isEmpty() || !dreveals.isEmpty() || dback != null; }
  public List<String> hiddenDeals() { return Collections.unmodifiableList(hdeals); }
  public List<String> hiddenReveals() { return Collections.unmodifiableList(hreveals); }
  public String hiddenBack() { return hback; }
  /** Adds a deal the service made for this action (HiddenHands.dealText). */
  public Action withDeal(String d) { hdeals.add(d); return this; }
  /** Adds a revealed hidden card (HiddenHands.revealText). */
  public Action withReveal(String r) { if (!hreveals.contains(r)) hreveals.add(r); return this; }
  /** Records the cards given back to the service's deck (their k, comma-separated). */
  public Action withBack(String ks) { hback = ks; return this; }
  /** The Dragon deck's parts (pile 'D'): the same as the Command deck's above. */
  public List<String> hiddenDeals(char pile) { return Collections.unmodifiableList(pile == 'D' ? ddeals : hdeals); }
  public List<String> hiddenReveals(char pile) { return Collections.unmodifiableList(pile == 'D' ? dreveals : hreveals); }
  public String hiddenBack(char pile) { return pile == 'D' ? dback : hback; }
  public Action withDeal(char pile, String d) { if (pile == 'D') ddeals.add(d); else hdeals.add(d); return this; }
  public Action withReveal(char pile, String r) { List<String> l = pile == 'D' ? dreveals : hreveals; if (!l.contains(r)) l.add(r); return this; }
  public Action withBack(char pile, String ks) { if (pile == 'D') dback = ks; else hback = ks; return this; }
  /** The action itself, without its randomness (what a secure seed is bound to). */
  public String core() { return ccue.engine.Wire.core(type.name(), args); }
  public String seed() { return seed; }
  public char provenance() { return prov; }
  public String proof() { return proof; }
  /** Attach a seed made outside the engine (both clients together, or the service). */
  public Action withSeed(char prov, String seed, String proof) { this.prov = prov; this.seed = seed; this.proof = proof; draws = null; return this; }
  /** The dice-service number of a secured action (proof "n:signature"), or 0. */
  public int serviceN() { return ccue.engine.Wire.serviceN(prov, proof); }
  /** Secured: made by both clients together or by the service (and checked when applied). */
  public boolean secured() { return seed != null && (prov == 'P' || prov == 'S'); }

  void resetDraws() { rollCursor = 0; draws = null; drew = false; }
  /** The next random number below n from the seed (core's Draws: SHA-256 counter mode, rejection sampling). */
  int next(int n) { if (draws == null) draws = new ccue.engine.Draws(seed); return draws.next(n); }
  public static Action decode(String s) {
    List<String> hd = new ArrayList<>(), hr = new ArrayList<>(), dd = new ArrayList<>(), dr = new ArrayList<>(); String hb = null, db = null;
    int at = s.indexOf("|~H"), atD = s.indexOf("|~D");
    if (atD >= 0 && (at < 0 || atD < at)) at = atD;
    if (at >= 0) {   // hidden hands' parts come last
      for (String q : s.substring(at + 1).split("\\|")) {
        if (q.startsWith("~HD")) hd.add(q.substring(3)); else if (q.startsWith("~HR")) hr.add(q.substring(3)); else if (q.startsWith("~HB")) hb = q.substring(3);
        else if (q.startsWith("~DD")) dd.add(q.substring(3)); else if (q.startsWith("~DR")) dr.add(q.substring(3)); else if (q.startsWith("~DB")) db = q.substring(3);
        else throw new IllegalArgumentException("bad action: " + s);
      }
      s = s.substring(0, at);
    }
    ccue.engine.Wire.Parts w = ccue.engine.Wire.decode(s);
    Action x = new Action(Type.valueOf(w.type), w.args, w.rolls);
    if (w.seed != null) x.withSeed(w.prov, w.seed, w.proof);
    x.hdeals.addAll(hd); x.hreveals.addAll(hr); x.hback = hb; x.ddeals.addAll(dd); x.dreveals.addAll(dr); x.dback = db;
    return x;
  }
  /** A copy without recorded randomness (for re-validation). */
  public Action fresh() { return new Action(type, new ArrayList<>(args), new ArrayList<>()); }   // (no seed either)
  @Override public String toString() { return encode(); }
}
