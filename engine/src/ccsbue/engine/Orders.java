// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccsbue.engine.Board.*;
import ccsbue.engine.Game.Phase;
import ccsbue.engine.Types.*;
import java.util.*;

/** Ordering units and leaders with the Command card played (rule book Phase 2 and Command Cards). */
final class Orders {
  private Orders() {}

  // ------------------------------------------------------------------ start of the order phase

  static void begin(Game g) {
    Card c = g.effective; Side s = g.active;
    g.oneUnitChoice = false;
    if (c == Card.SHOGUN) rollShogun(g);
    else if (needsFallback(g, c)) { g.oneUnitChoice = true; g.log("log.oneUnitChoice"); }
    g.phase = Phase.ORDER;
    autoOrder(g);
  }

  /**
   * As CCN UE: when every eligible unit (and lone leader) can be ordered together, they are ordered for the player. With
   * no attached leader that could be ordered to detach there is nothing to choose, so play moves on; otherwise the
   * orders stay open for the player to confirm or change. The 1-unit alternative and Leadership (a leader to choose)
   * are always left to the player.
   */
  static void autoOrder(Game g) {
    if (g.oneUnitChoice || g.effective.group == Card.Group.LEADERSHIP || g.effective == Card.SHOGUN) { orderDecision(g); return; }
    List<Piece> units = new ArrayList<>(); boolean attached = false;
    for (Piece p : g.own(g.active)) {
      if (p.ordered || p.detached || !canAdd(g, p)) continue;
      if (p.isLeader() && !g.isLoneLeader(p)) { attached = true; continue; }
      units.add(p);
    }
    if (units.isEmpty()) { orderDecision(g); return; }
    List<Piece> done = new ArrayList<>();
    for (Piece p : units) { if (!canAdd(g, p)) break; p.ordered = true; done.add(p); }
    boolean all = done.size() == units.size();
    if (all) for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && canAdd(g, p) && !(p.isLeader() && !g.isLoneLeader(p))) all = false;
    if (!all) { for (Piece p : done) p.ordered = false; orderDecision(g); return; }
    if (!attached) { g.log("log.autoOrdered", g.active, g.effective, done.size()); done(g); return; }
    g.log("log.preOrdered", g.active, g.effective, done.size());
    orderDecision(g);
  }

  /** Serpent Command and Infantry Onslaught order a group: a click orders the unit and the units linked to it (Onslaught: up to 4 infantry). */
  static void orderGroup(Game g, Piece first) {
    if (g.oneUnitChoice || (g.effective != Card.SERPENT_COMMAND && g.effective != Card.INFANTRY_ONSLAUGHT) || first.isLeader()) return;
    Deque<Piece> q = new ArrayDeque<>(); Set<Integer> seen = new HashSet<>(); q.add(first); seen.add(first.id);
    int added = 0;
    while (!q.isEmpty()) {
      Piece p = q.poll();
      for (Hex n : g.board.neighbours(p.hex)) {
        Piece u = g.unitAt(n);
        if (u == null || u.side != g.active || !seen.add(u.id)) continue;
        if (!u.ordered) { if (!canAdd(g, u)) continue; u.ordered = true; added++; }
        q.add(u);
      }
    }
    if (added > 0) g.log("log.groupOrdered", added);
  }

  /** Cards that order a kind of unit: if the side has none of them, it may order 1 unit of its choice. */
  private static boolean needsFallback(Game g, Card c) {
    if (c.symbol() != null) return none(g, u -> u.kind.symbol == c.symbol());
    switch (c) {
      case CAVALRY_CHARGE: return none(g, u -> u.kind.cavalry());
      case INFANTRY_ONSLAUGHT: return none(g, u -> u.kind.infantry());
      case HOLD_AND_SHOOT: return none(g, u -> u.missile());
      case LEADERSHIP: return leadershipLeaders(g).isEmpty();
      default: return false;
    }
  }
  private static boolean none(Game g, java.util.function.Predicate<Piece> f) { for (Piece u : g.units(g.active)) if (f.test(u)) return false; return true; }

  /** Shogun: one die per Command card; each unit symbol orders a unit with it, each flag a unit or leader; H&F symbols gain 1 each. */
  private static void rollShogun(Game g) {
    List<Face> f = g.rollDice(g.command);
    g.cardDice.clear(); g.cardDice.addAll(f);
    g.symbolsLeft = new int[4]; int hf = 0;
    for (Face x : f) { if (x.symbol() != null) g.symbolsLeft[x.symbol().ordinal()]++; else if (x == Face.FLAG) g.symbolsLeft[3]++; else if (x == Face.HONOR) hf++; }
    Game.Roll r = g.showRoll(g.active, Msg.of("roll.shogun"), f, -1);
    r.result = Msg.of("result.symbols", g.symbolsLeft[0], g.symbolsLeft[1], g.symbolsLeft[2], g.symbolsLeft[3]);
    g.log("log.cardRoll", g.active, g.effective, Msg.dice(f));
    if (hf > 0) g.gainHonor(g.active, hf);
  }

  // ------------------------------------------------------------------ the order decision

  static void orderDecision(Game g) {
    boolean pickLeader = g.effective.group == Card.Group.LEADERSHIP && !g.oneUnitChoice && g.leadershipLeader <= 0 && orderedCount(g) == 0;
    g.decision = pickLeader ? g.dec(Decision.Kind.ORDER, g.active, "prompt.orderLeadership", g.active, g.effective, g.effective.linkedHexes())
        : g.dec(Decision.Kind.ORDER, g.active, "prompt.order", g.active, g.effective, remainingText(g));
    for (Piece p : g.own(g.active)) if (!p.ordered && !p.detached && canAdd(g, p)) g.decision.pieces.add(p.id);
    if (orderedCount(g) == 0) for (Piece p : g.reserves(g.active)) if (reserveCallable(g, p)) g.decision.pieces.add(p.id);
    g.decision.max = remaining(g);
  }
  /** Orders still available (-1: unlimited within the card's rule). */
  static int remaining(Game g) {
    int r = remainingRaw(g);
    if (r == UNLIMITED) r = -1;
    else if (hillShort(g)) r = Math.max(orderedCount(g) == 0 ? 1 : 0, r - 1);
    else if (efficientNow(g)) {   // Efficient Command's extra units
      if (g.effective.group == Card.Group.LEADERSHIP && !g.oneUnitChoice) r += g.scenario.efficientN - extras(g).size();
      else r += g.scenario.efficientN;
    }
    if (g.turnEffects.contains("WHITE_FOX")) { int n = orderedCount(g); r = r < 0 ? 1 - n : Math.min(r, 1 - n); }
    return r;
  }
  private static final int UNLIMITED = Integer.MIN_VALUE / 2;
  private static int remainingRaw(Game g) {
    Card c = g.effective;
    int n = orderedCount(g);
    if (g.oneUnitChoice) return 1 - n;
    switch (c.group) {
      case SECTION: return c.orders(Flank.LEFT) + c.orders(Flank.CENTER) + c.orders(Flank.RIGHT) + g.extraOrders - n;
      case ADVANCE: return g.command + g.extraOrders - n;
      case SYMBOL: return g.command - n;
      case LEADERSHIP: return g.leadershipLeader > 0 ? c.linkedHexes() - linkedOrdered(g) : 1 - n;
      default:
        switch (c) {
          case CAVALRY_CHARGE: case HOLD_AND_SHOOT: case INFANTRY_ONSLAUGHT: return 4 - n;
          case SHOGUN: return g.symbolsLeft == null ? 0 : g.symbolsLeft[0] + g.symbolsLeft[1] + g.symbolsLeft[2] + g.symbolsLeft[3] - n;
          default: return UNLIMITED;   // Serpent Command
        }
    }
  }
  private static Object remainingText(Game g) { int r = remaining(g); return r < 0 ? Msg.of("orders.group") : (Object) Math.max(0, r); }

  /** Pieces carrying an order of their own: ordered units, ordered lone leaders, leaders ordered to detach. */
  static List<Piece> orderedPieces(Game g) {
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && (p.ordered || p.detached)) l.add(p);
    return l;
  }
  static int orderedCount(Game g) { return orderedPieces(g).size(); }

  static boolean canAdd(Game g, Piece p) {
    if (p.ordered || p.detached) return false;
    // try it: mark, validate, unmark
    if (p.isLeader() && !g.isLoneLeader(p)) { p.detached = true; } else { p.ordered = true; }
    boolean ok;
    int lead = g.leadershipLeader;
    try { ok = valid(g, p); } finally { p.ordered = false; p.detached = false; g.leadershipLeader = lead; }
    return ok;
  }

  /** Is the current set of orders (with p just added) legal for the card? May choose the Leadership leader. */
  private static boolean valid(Game g, Piece added) {
    List<Piece> ord = orderedPieces(g);
    if (hillShort(g)) {   // one order fewer than the card says, at least 1 (MY01)
      int raw = remainingRaw(g);
      if (raw != UNLIMITED && raw < 1 && ord.size() > 1) return false;
    }
    if (validCore(g, added, ord)) return true;
    return efficientNow(g) && extrasFor(g, added, ord) != null;
  }
  /** Scenario "hillcommand:": the side in play has fewer units on the terrain than the enemy. */
  static boolean hillShort(Game g) {
    Terrain t = g.scenario.hillCommand;
    if (t == null || g.oneUnitChoice) return false;
    int mine = 0, theirs = 0;
    for (Piece p : g.pieces) if (!p.gone && p.hex != null && !p.isLeader() && g.board.terrain(p.hex) == t) { if (p.side == g.active) mine++; else theirs++; }
    return mine < theirs;
  }

  // ---- Efficient Command (scenario "efficient:", MY07, MY09)
  /** The side in play may order Efficient Command's extra units now. */
  static boolean efficientNow(Game g) {
    Scenario sc = g.scenario;
    if (sc.efficientSide == null || sc.efficientSide != g.active || g.oneUnitChoice || g.effective == null) return false;
    for (Piece p : g.pieces) if (p.isLeader() && !p.gone && p.hex != null && p.side == sc.efficientSide && sc.efficientLeader.equals(p.name)) return true;
    return false;
  }
  /** Efficient Command's extra units among the orders (the card orders the rest), or null if no split fits. The extras are
   *  taken from the units ordered last. */
  static List<Piece> extrasFor(Game g, Piece added, List<Piece> ord) {
    List<Piece> cand = new ArrayList<>();
    for (Piece p : ord) if (!p.isLeader() && p.ordered && p.hex != null) cand.add(p);
    cand.sort((x, y) -> Integer.compare(seqOf(g, y, added), seqOf(g, x, added)));   // latest first
    int lead = g.leadershipLeader;
    for (int k = 1; k <= Math.min(g.scenario.efficientN, cand.size()); k++) {
      for (List<Piece> e : combos(cand, k)) {
        List<Piece> rest = new ArrayList<>(ord); rest.removeAll(e);
        if (validCore(g, rest.contains(added) ? added : null, rest)) return e;
        g.leadershipLeader = lead;
      }
    }
    return null;
  }
  private static int seqOf(Game g, Piece p, Piece added) { if (p == added && !g.orderSeq.contains(p.id)) return Integer.MAX_VALUE; return g.orderSeq.indexOf(p.id); }
  private static List<List<Piece>> combos(List<Piece> l, int k) {
    List<List<Piece>> out = new ArrayList<>();
    if (k == 1) { for (Piece p : l) out.add(Collections.singletonList(p)); return out; }
    for (int i = 0; i < l.size(); i++) for (int j = i + 1; j < l.size(); j++) out.add(Arrays.asList(l.get(i), l.get(j)));
    return out;
  }
  /** Efficient Command's extra units once the orders are done (empty when the card alone covers them). */
  static List<Piece> extras(Game g) {
    List<Piece> ord = orderedPieces(g);
    if (!efficientNow(g)) return Collections.emptyList();
    int lead = g.leadershipLeader;
    if (validCore(g, null, ord)) { g.leadershipLeader = lead; return Collections.emptyList(); }
    List<Piece> e = extrasFor(g, null, ord);
    return e == null ? Collections.emptyList() : e;
  }

  private static boolean validCore(Game g, Piece added, List<Piece> ord) {
    Card c = g.effective;
    if (g.turnEffects.contains("WHITE_FOX") && ord.size() > 1) return false;
    for (Piece p : ord) if (p.isCommander() && p.detached) return false;   // the Army Commander may not leave his tent
    for (Piece p : ord) { Card need = g.locked.get(p.id); if (need != null && c != need) return false; }   // scenario lock (G37)
    // An attached leader ordered to split needs a card with the helmet symbol; Leadership orders its leader whole.
    for (Piece p : ord) if (p.detached && !(c.allowsDetach() && !g.oneUnitChoice)) {
      if (c.group == Card.Group.LEADERSHIP && !g.oneUnitChoice) continue;
      return false;
    }
    if (g.oneUnitChoice) return ord.size() <= 1 && (ord.isEmpty() || !ord.get(0).isLeader() || g.isLoneLeader(ord.get(0)) || ord.get(0).detached);
    switch (c.group) {
      case SECTION: return sectionFit(g, ord, c);
      case ADVANCE: {
        Flank f = c.advanceFlank(); int out = 0;
        for (Piece p : ord) if (!g.board.flanks(p.hex, g.active).contains(f)) out++;
        return ord.size() <= g.command + g.extraOrders && out <= g.extraOrders;
      }
      case SYMBOL: {
        if (ord.size() > g.command) return false;
        for (Piece p : ord) if (p.isLeader() || p.kind.symbol != c.symbol()) return false;
        return true;
      }
      case LEADERSHIP: return leadershipValid(g, ord, added, c);
      default: break;
    }
    switch (c) {
      case CAVALRY_CHARGE: {
        if (ord.size() > 4) return false;
        for (Piece p : ord) if (p.isLeader() || !p.kind.cavalry()) return false;
        return true;
      }
      case HOLD_AND_SHOOT: {
        if (ord.size() > 4) return false;
        for (Piece p : ord) if (p.isLeader() || !p.missile() || g.adjacentEnemy(p.hex, p.side)) return false;
        return true;
      }
      case INFANTRY_ONSLAUGHT: {
        if (ord.size() > 4) return false;
        for (Piece p : ord) if (p.isLeader() || !p.kind.infantry()) return false;
        return linked(g, ord);
      }
      case SERPENT_COMMAND: {
        for (Piece p : ord) if (p.isLeader() && !g.isLoneLeader(p)) return false;
        return linked(g, ord);
      }
      case SHOGUN: return shogunFit(g, ord);
      default: return false;
    }
  }

  /** Section cards: every ordered piece fits one of its sections' allotments (a hex on a dotted line counts in either). */
  private static boolean sectionFit(Game g, List<Piece> ord, Card c) {
    int[] cap = { c.orders(Flank.LEFT), c.orders(Flank.CENTER), c.orders(Flank.RIGHT), g.extraOrders };
    List<EnumSet<Flank>> need = new ArrayList<>();
    for (Piece p : ord) need.add(g.board.flanks(p.hex, g.active));
    return assign(need, 0, cap);
  }
  /** cap[3]: Brave Messenger's orders, good in any section. */
  private static boolean assign(List<EnumSet<Flank>> need, int i, int[] cap) {
    if (i == need.size()) return true;
    for (Flank f : need.get(i)) if (cap[f.ordinal()] > 0) { cap[f.ordinal()]--; boolean ok = assign(need, i + 1, cap); cap[f.ordinal()]++; if (ok) return true; }
    if (cap[3] > 0) { cap[3]--; boolean ok = assign(need, i + 1, cap); cap[3]++; if (ok) return true; }
    return false;
  }

  /** Units (or lone leaders) in a chain of adjacent hexes. */
  static boolean linked(Game g, List<Piece> ord) {
    if (ord.size() <= 1) return true;
    Set<Hex> hs = new HashSet<>(); for (Piece p : ord) hs.add(p.hex);
    Deque<Hex> q = new ArrayDeque<>(); Set<Hex> seen = new HashSet<>();
    q.add(ord.get(0).hex); seen.add(ord.get(0).hex);
    while (!q.isEmpty()) { Hex h = q.poll(); for (Hex n : g.board.neighbours(h)) if (hs.contains(n) && seen.add(n)) q.add(n); }
    return seen.size() == hs.size();
  }
  /** Shogun: each unit takes a die of its symbol or a flag; leaders (lone, or split from a unit) take flags. */
  private static boolean shogunFit(Game g, List<Piece> ord) {
    if (g.symbolsLeft == null) return false;
    int[] n = new int[3]; int flags = 0;
    for (Piece p : ord) { if (p.isLeader() || p.kind.symbol == Symbol.SWORDS) flags++; else n[p.kind.symbol.ordinal()]++; }
    for (int w = 0; w < 3; w++) flags += Math.max(0, n[w] - g.symbolsLeft[w]);
    return flags <= g.symbolsLeft[3];
  }

  /** Leaders a Leadership card may be issued to (an Army Commander in his tent included). */
  static List<Piece> leadershipLeaders(Game g) {
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.own(g.active)) if (p.isLeader()) l.add(p);
    return l;
  }
  private static boolean counterSection(Game g, Hex h) { return true; }

  private static boolean leadershipValid(Game g, List<Piece> ord, Piece added, Card c) {
    // The card's leader: an ordered leader (lone or attached; a Leadership leader never detaches, he moves with his unit).
    Piece leader = null;
    for (Piece p : ord) if (p.isLeader()) { if (leader != null) { if (p.id != g.leadershipLeader && leader.id != g.leadershipLeader) return false; } if (leader == null || p.id == g.leadershipLeader) leader = p; }
    if (leader == null && g.leadershipLeader > 0) leader = g.piece(g.leadershipLeader);
    if (leader == null) {
      // a unit with an attached leader chooses that leader; otherwise the one-unit alternative
      // a unit chosen first takes the card's leader from its own hex, else from a neighbouring hex (the leader is then
      // ordered with it); only a unit with no eligible leader beside it is the "1 unit of your choice" alternative
      if (ord.size() == 1) {
        Piece u = ord.get(0); List<Piece> ls = leadershipLeaders(g);
        Piece l = g.attachedLeader(u);
        if (l == null || !ls.contains(l)) { l = null; for (Piece c2 : ls) if (g.board.adjacent(c2.hex, u.hex) && counterSection(g, u.hex)) { l = c2; break; } }
        if (l != null) g.leadershipLeader = l.id;
        return true;
      }
      return false;
    }
    if (!leadershipLeaders(g).contains(leader)) return false;
    g.leadershipLeader = leader.id;
    Hex lh = leader.hex;
    List<Piece> others = new ArrayList<>();
    for (Piece p : ord) if (p != leader && !p.hex.equals(lh)) others.add(p);
    if (others.size() > c.linkedHexes()) return false;
    // linked units may be in other sections (rule book 18, Leadership cards); only the leader is in the Inspired card's section
    for (Piece p : others) { if (!counterSection(g, p.hex)) return false; if (p.isLeader() && !g.isLoneLeader(p)) return false; }
    // linked: every hex joins the leader's hex through adjacent ordered hexes
    Set<Hex> hs = new HashSet<>(); for (Piece p : others) hs.add(p.hex);
    Deque<Hex> q = new ArrayDeque<>(); Set<Hex> seen = new HashSet<>(); q.add(lh);
    while (!q.isEmpty()) { Hex h = q.poll(); for (Hex n : g.board.neighbours(h)) if (hs.contains(n) && seen.add(n)) q.add(n); }
    return seen.size() == hs.size();
  }
  private static int linkedOrdered(Game g) {
    if (g.leadershipLeader <= 0) return 0;
    Hex lh = g.piece(g.leadershipLeader).hex; int n = 0;
    for (Piece p : orderedPieces(g)) if (p.id != g.leadershipLeader && !p.hex.equals(lh)) n++;
    return n;
  }

  // ------------------------------------------------------------------ input

  static void accept(Game g, Action a) {
    switch (a.type) {
      case ORDER: {
        Piece p = g.piece(a.intArg(0));
        g.need(p.side == g.active && !p.gone, "err.notYours");
        if (p.hex == null) {   // a reserve called in: the card orders its whole force
          g.need(orderedCount(g) == 0 && reserveCallable(g, p), "err.cannotOrder", Msg.p(p), g.effective);
          for (Piece q : g.reserves(g.active)) if (p.reserve.equals(q.reserve)) q.ordered = true;
          g.log("log.reserveCalled", g.active, p.reserve);
          Moves.begin(g); return;
        }
        g.need(canAdd(g, p), "err.cannotOrder", Msg.p(p), g.effective);
        Piece with = null;   // the unit an attached leader is ordered with: the log names it too (Mark, 8 Dec 2026)
        if (p.isLeader() && !g.isLoneLeader(p)) {
          if (g.effective.group == Card.Group.LEADERSHIP && !g.oneUnitChoice) { p.ordered = true; Piece u = g.unitAt(p.hex); if (u != null && u != p) { u.ordered = true; with = u; } }
          else p.detached = true;
        } else p.ordered = true;
        if (g.effective.group == Card.Group.LEADERSHIP && !g.oneUnitChoice) {
          valid(g, p);   // fixes the card's leader
          if (g.leadershipLeader > 0) { Piece l = g.piece(g.leadershipLeader); l.ordered = true; Piece u = g.unitAt(l.hex); if (u != null) u.ordered = true; }
        }
        g.orderSeq.remove((Integer) p.id); g.orderSeq.add(p.id);
        if (with != null) g.log("log.orderedWith", Msg.p(p), Msg.p(with)); else g.log("log.ordered", Msg.p(p));
        orderGroup(g, p);
        if (remaining(g) == 0) { done(g); return; }
        orderDecision(g);
        break;
      }
      case UNORDER: {
        Piece p = g.piece(a.intArg(0));
        g.need(p.ordered || p.detached, "err.notOrdered");
        g.need(canUnorder(g, p), "err.cannotUnorder", Msg.p(p));
        p.ordered = false; p.detached = false; g.orderSeq.remove((Integer) p.id);
        if (p.id == g.leadershipLeader) { g.leadershipLeader = 0; Piece u = g.unitAt(p.hex); if (u != null) u.ordered = false; }
        if (!orderedPieces(g).isEmpty() && g.effective.group == Card.Group.LEADERSHIP && g.leadershipLeader > 0) g.need(valid(g, null), "err.breaksChain");
        orderDecision(g);
        break;
      }
      case ORDERS_DONE: done(g); break;
      default: throw g.err("err.orderOrFinish");
    }
  }

  /**
   * Mark, 4 Nov 2026: an order may be taken back until the first battle or anything else that rolls dice (a marsh check,
   * say): from the movement or combat phase the orders re-open. A piece that has moved keeps its order; cards that order
   * by themselves (Clash of Shields, Darken the Sky, Rally) and called-in reserves are not re-opened.
   */
  static boolean canUnorder(Game g, Piece p) {
    if (!(p.ordered || p.detached) || p.side != g.active || p.gone || p.hex == null) return false;
    if (p.moved > 0 || p.moveDone || p.battled || g.catchUpLocked.contains(p.id)) return false;
    if (p.id == g.leadershipLeader) { Piece u = g.unitAt(p.hex); if (u != null && (u.moved > 0 || u.moveDone)) return false; }
    Card c = g.effective;
    if (c == null) return false;
    if (c.group == Card.Group.LEADERSHIP && !g.oneUnitChoice && g.leadershipLeader > 0 && !keepsChain(g, p)) return false;
    if (c.group == Card.Group.LEADERSHIP && !g.oneUnitChoice && g.leadershipLeader > 0 && g.option(Game.LEADER_UNIT) && !p.isLeader()
        && p.hex.equals(g.piece(g.leadershipLeader).hex) && linkedOrdered(g) > 0) return false;   // the Leader's own unit, while linked units rely on it
    if (g.phase == Phase.ORDER) return true;
    if (g.phase != Phase.MOVE && g.phase != Phase.COMBAT) return false;
    return g.rolls.size() == g.rollsAtOrders && !Combat.anyBattled(g) && g.procs.isEmpty();
  }
  /** Leadership: the remaining orders still form the leader's linked group without this piece. */
  private static boolean keepsChain(Game g, Piece p) {
    boolean o = p.ordered, d = p.detached; int lead = g.leadershipLeader;
    if (p.id == lead) { int others = 0; Hex lh = p.hex; for (Piece q : orderedPieces(g)) if (q != p && !q.hex.equals(lh)) others++; return others == 0; }
    p.ordered = false; p.detached = false;
    try { return orderedPieces(g).isEmpty() || valid(g, null); } finally { p.ordered = o; p.detached = d; g.leadershipLeader = lead; }
  }
  /** Take back an order from the movement or combat phase: the orders re-open. */
  static void reopen(Game g, Action a) {
    Piece p = g.piece(a.intArg(0));
    g.need(canUnorder(g, p), "err.cannotUnorder", Msg.p(p));
    g.phase = Phase.ORDER;
    g.log("log.ordersReopened", g.active);
    accept(g, a);
  }

  static void done(Game g) {
    g.rollsAtOrders = g.rolls.size();
    for (Piece p : orderedPieces(g)) if (g.locked.remove(p.id) != null) g.log("log.unlocked", Msg.p(p));
    for (Piece p : extras(g)) { p.efficient = true; p.noBattle = true; g.log("log.efficient", Msg.p(p)); }
    if (g.effective == Card.SHOGUN && !g.oneUnitChoice) for (Piece p : orderedPieces(g)) p.extraDice = 1;
    if (orderedPieces(g).isEmpty()) { g.noOrdersPossible(); return; }
    Moves.begin(g);
  }

  /** A reserve may be called in by one of its cards, after its side's first turns (e.g. Mago's ambush at the Trebbia). */
  static boolean reserveCallable(Game g, Piece p) {
    if (p.reserve == null || p.hex != null || g.oneUnitChoice) return false;
    Scenario.Reserve r = g.scenario.reserve(p.reserve);
    return r != null && r.side == p.side && r.cards.contains(g.effective) && g.sideTurns(p.side) >= r.afterTurns && !Moves.entryHexes(g, p).isEmpty();
  }

}
