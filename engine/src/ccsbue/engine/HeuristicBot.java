// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import ccsbue.engine.Board.Flank;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Types.*;
import java.util.*;

/**
 * Varrobot, the computer opponent's first level for CCSB (cc-ue-core {@code docs/ai-opponent.md}; on core's
 * {@code ccue.ai.Bot} seam). Ported from CCA UE's HeuristicBot (the same judgement, CCSB's rules): a heuristic player
 * for the two-player game that answers every main decision:
 * <ul>
 * <li>cards by what they could order (units in the named sections, an Advance's whole Command in one section, the
 *     symbol cards, the tactics' troop types, the leader's group), each unit judged by the expected hits it could make
 *     this turn;</li>
 * <li>orders to the units with the most potential; moves weighing the best attack from a hex against what the enemy
 *     could put on it, support from friends, and ground gained;</li>
 * <li>battles by expected hits and the chance of a banner, less the battle back;</li>
 * <li>the defender's First Strike when its battle back would hurt; flags ignored where it may; retreats toward safety
 *     and friends; leaders onto friendly units (never Seppuku while a hex is open); gaining ground and bonus Close
 *     Combats when they gain.</li>
 * </ul>
 * Expected hits come from the engine's own dice count ({@code Combat.Strike.dice}) and the die's faces (rule book: the
 * target's symbol, unless a Bodyguard; swords in Close Combat, and at range for an arquebus; a sword on a lone leader).
 * It sees only its own hand. Dragon cards, Honor & Fortune spending and anything else it has no rule for get a random
 * legal answer, with an empty {@link #reason()} (the harness counts those).
 */
public final class HeuristicBot implements ccue.ai.Bot<Game, Action> {
  static double w(String k, double d) { String v = System.getProperty("ai." + k); return v == null ? d : Double.parseDouble(v); }
  double W_DANGER = w("danger", 0.6), W_SUPPORT = w("support", 0.15), W_CLOSER = w("closer", 0.08), W_BANNER = w("banner", 2.5),
    W_BACK = w("back", 0.9), MIN_ATTACK = w("minAttack", -0.3), W_URGE = w("urge", 0.03), URGE_FROM = w("urgeFrom", 8);
  /** Number of stances {@link TurnPlanner} weighs for each card. */
  static final int STANCES = 3;
  /** The bot in one of the turn's stances, as Medieval's: 0 the plain bot, 1 assault (close in, accept risk), 2 advance
   *  together (closer, supported). The weights above are per bot so a stance can vary them; the defaults are the plain bot's. */
  static HeuristicBot stance(int i) {
    HeuristicBot b = new HeuristicBot();
    if (i == 1) { b.W_DANGER = 0.25; b.W_BACK = 0.6; b.W_CLOSER = 0.25; b.MIN_ATTACK = -1.0; }
    if (i == 2) { b.W_DANGER = 0.35; b.W_CLOSER = 0.3; b.W_SUPPORT = 0.3; }
    return b;
  }

  private String reason = "";
  public String reason() { return reason; }

  public Action choose(Game g, Random r) {
    reason = "";
    try {
      Action a = decide(g, r);
      if (a != null) return a;
    } catch (RuntimeException e) { /* a rule it does not know: random below */ }
    reason = "";
    return new RandomPlayer(r).choose(g);
  }

  private Action decide(Game g, Random r) {
    Decision d = g.decision(); if (d == null) return null;
    switch (d.kind) {
      case PLAY_CARD: return playCard(g, d);
      case ORDER: return order(g, d);
      case MOVE: return move(g, d);
      case COMBAT: return combat(g, d);
      case RESPOND: return respond(g, d);
      case IGNORE_FLAGS: reason = "ignores " + d.max + " flag(s)"; return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max));
      case RETREAT: return retreat(g, d);
      case LEADER_RETREAT: return leaderRetreat(g, d);
      case ADVANCE: return advance(g, d);
      case BONUS_ATTACK: return bonus(g, d);
      case LEADER_CHECK: reason = "rolls the leader check"; return new Action(Action.Type.ROLL);
      case CHOOSE_CARD: return keepCard(g, d);
      case CHOOSE:
        if (d.options.contains("BATTLE_BACK")) {   // battle back: with a token when 3 or more are left; declined only with no dice to roll
          Piece me = g.piece(d.subject), to = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
          int n = me == null || to == null ? 1 : dice(g, me, me.hex, to, Combat.Strike.Type.BATTLE_BACK);
          if (n <= 0 && d.options.contains("NO_BATTLE_BACK")) { reason = "declines the battle back: no dice to roll"; return new Action(Action.Type.RESPOND, "NO_BATTLE_BACK"); }
          if (d.options.contains("BB_INSPIRE") && g.honor(d.side) >= 3) { reason = "battles back inspired (+1 die)"; return new Action(Action.Type.RESPOND, "BB_INSPIRE"); }
          reason = "battles back"; return new Action(Action.Type.RESPOND, "BATTLE_BACK");
        }
        if (d.options.contains("SWARM")) { reason = "swarms: all the Levy units roll together, one battle back"; return new Action(Action.Type.RESPOND, "SWARM"); }
        return null;
      case SELECT_PIECE:
        if (d.msg != null && ("prompt.swarmBack".equals(d.msg.key) || "prompt.swarmFirst".equals(d.msg.key)) && !d.pieces.isEmpty()) {
          int best = d.pieces.get(0);   // the Levy unit nearest elimination (a banner), else the first
          for (int id : d.pieces) if (g.piece(id).blocks < g.piece(best).blocks) best = id;
          reason = "strikes the weakest Levy unit of the swarm";
          return new Action(Action.Type.SELECT_PIECE, String.valueOf(best));
        }
        return null;
      default: return null;   // Dragon cards, Honor & Fortune, end-of-turn choices: random for now
    }
  }

  // ================================================================ dice and hits

  Combat.Strike.Type closeType(Hex from, Hex to) { return Board.distance(from, to) > 1 ? Combat.Strike.Type.RANGED : Combat.Strike.Type.CLOSE; }
  /** The engine's dice for a strike by {@code a} standing on {@code from} (moved there if it is not its hex) at {@code d}. */
  int dice(Game g, Piece a, Hex from, Piece d, Combat.Strike.Type type) {
    Hex ah = a.hex; int am = a.moved;
    try {
      if (!from.equals(ah)) { a.hex = from; a.moved = Math.max(1, am + Board.distance(ah, from)); }
      return Math.max(0, new Combat.Strike(new Combat.Seq(), a, d, type).dice(g, a, d));
    } finally { a.hex = ah; a.moved = am; }
  }
  /** Chance one die hits {@code d}: its symbol (not a Bodyguard); swords in Close Combat, or at range from an arquebus. */
  double hitP(Piece a, Piece d, boolean close) {
    if (d.isLeader()) return 1 / 6.0;
    double p = d.kind.bodyguard() ? 0 : 1 / 6.0;
    if (close || (a.kind != null && a.kind.arquebus() && !d.kind.bodyguard())) p += 1 / 6.0;
    return p;
  }
  /** Chance of at least k hits from n dice of probability p each. */
  double atLeast(int n, double p, int k) {
    if (k <= 0) return 1; if (k > n) return 0;
    double t = 0;
    for (int i = k; i <= n; i++) t += choose(n, i) * Math.pow(p, i) * Math.pow(1 - p, n - i);
    return t;
  }
  double choose(int n, int k) { double c = 1; for (int i = 1; i <= k; i++) c = c * (n - k + i) / i; return c; }

  /** A strike's worth to the attacker: hits (capped at the blocks), a banner's chance, less the battle back and its banner. */
  double attackValue(Game g, Piece a, Hex from, Piece d) {
    boolean close = Board.distance(from, d.hex) == 1;
    int n = dice(g, a, from, d, close ? Combat.Strike.Type.CLOSE : Combat.Strike.Type.RANGED);
    if (n == 0) return -0.5;
    double p = hitP(a, d, close);
    int blocks = d.isLeader() ? 1 : d.blocks;
    double kill = atLeast(n, p, blocks), hits = Math.min(n * p, blocks);
    double v = (d.isLeader() ? 0 : hits) + W_BANNER * kill + 0.15 * n / 6.0;   // flags push it back
    Piece lead = d.isLeader() ? null : g.attachedLeader(d);
    if (lead != null && (!close || kill >= 0.5)) { double any = 1 - Math.pow(1 - p, n); v += (W_BANNER + 0.5) * (kill / 6 + Math.max(0, any - kill) / 36); }
    if (close && !d.isLeader()) {
      int bb = dice(g, d, d.hex, a, Combat.Strike.Type.BATTLE_BACK);
      double bp = hitP(d, a, true), survive = 1 - kill;
      double back = survive * 0.65 * (Math.min(bb * bp, a.blocks) + W_BANNER * atLeast(bb, bp, a.blocks));
      v -= W_BACK * back;
    }
    return v;
  }

  /** The best strike a unit could make from a hex (Close Combat if an enemy is next to it, else ranged), and at whom. */
  double bestShot(Game g, Piece p, Hex h, boolean mayBattle) {
    if (!mayBattle || p.isLeader() || p.kind == null) return 0;
    double best = 0; boolean adj = false;
    for (Hex n : g.board.neighbours(h)) {
      Piece e = Combat.enemyAt(g, n, p.side); if (e == null) continue;
      if (!e.isLeader()) adj = true;
      double v = attackValue(g, p, h, e); if (v > best) best = v;
    }
    if (adj || !p.missile()) return best;
    for (Piece e : g.pieces()) {
      if (e.gone || e.hex == null || e.side == p.side || (e.isLeader() && !g.isLoneLeader(e))) continue;
      int dist = Board.distance(h, e.hex);
      if (dist < 2 || dist > p.range() || !Combat.los(g, h, e.hex)) continue;
      double v = attackValue(g, p, h, e); if (v > best) best = v;
    }
    return best;
  }

  /** What the enemy could put on this unit standing on {@code h} next turn (hits, and banner risk), roughly. */
  double danger(Game g, Piece p, Hex h) {
    if (p.isLeader()) return 0;
    Hex ph = p.hex; double t = 0;
    try {
      p.hex = h;
      for (Piece e : g.units(p.side.other())) {
        int dist = Board.distance(e.hex, h);
        if (dist == 1) { int n = dice(g, e, e.hex, p, Combat.Strike.Type.CLOSE); double hp = hitP(e, p, true); t += Math.min(n * hp, p.blocks) + W_BANNER * atLeast(n, hp, p.blocks); continue; }
        if (e.missile() && dist <= e.range() && Combat.los(g, e.hex, h)) { t += 0.8 * e.kind.hold * hitP(e, p, false) * 0.6; continue; }
        if (dist <= e.kind.moveBattle + 1 && e.kind.cc > 0) { double hp = hitP(e, p, true); t += 0.45 * (Math.min(e.kind.cc * hp, p.blocks) + W_BANNER * atLeast(e.kind.cc, hp, p.blocks)); }
      }
    } finally { p.hex = ph; }
    return 0.5 * t;   // the enemy orders only some of its units
  }
  int distEnemy(Game g, Hex h, Side s) { int d = 99; for (Piece e : g.units(s.other())) d = Math.min(d, Board.distance(e.hex, h)); return d; }
  int friends(Game g, Hex h, Side s, Piece self) { int n = 0; for (Hex x : g.board.neighbours(h)) { Piece u = g.unitAt(x); if (u != null && u.side == s && u != self) n++; } return n; }
  /** The pull toward the enemy grows after the opening, so two cautious players do not face each other for ever. */
  double closer(Game g, Side s) { return W_CLOSER + W_URGE * Math.max(0, g.sideTurns(s) - URGE_FROM); }
  /** A hex's worth to a unit: its best strike less the danger, with support and ground gained. */
  double hexValue(Game g, Piece p, Hex h, boolean mayBattle) {
    double v = bestShot(g, p, h, mayBattle) - W_DANGER * danger(g, p, h) + W_SUPPORT * Math.min(2, friends(g, h, p.side, p));
    int de = distEnemy(g, h, p.side);
    if (!(p.missile() && de >= 2 && de <= p.range())) v -= closer(g, p.side) * Math.min(8, de);
    if (p.blocks <= 1) v -= 0.3 * Math.max(0, 4 - de);   // a unit near its end keeps away
    return v;
  }

  // ================================================================ cards and orders

  /** A unit's worth to order this turn: the best strike it could reach, or getting a weak unit out of danger. */
  double unitPotential(Game g, Piece p) {
    if (p.isLeader() || p.hex == null || p.kind == null) return 0;
    double best = bestShot(g, p, p.hex, true);
    int move = Math.max(1, p.kind.moveBattle);
    for (Piece e : g.units(p.side.other())) {
      int dist = Board.distance(p.hex, e.hex);
      if (dist >= 2 && dist <= move + 1) {
        double hp = hitP(p, e, true);
        best = Math.max(best, 0.75 * p.kind.cc * hp + W_BANNER * 0.5 * atLeast(p.kind.cc, hp, e.blocks));
      }
      if (p.missile() && dist > p.range() && dist <= p.range() + p.kind.move) best = Math.max(best, 0.6 / 6.0);
    }
    double esc = p.blocks <= 2 ? 0.4 * danger(g, p, p.hex) : 0;
    return Math.max(best, esc) + 0.1;
  }
  double topSum(List<Double> vals, int n) { vals.sort(Collections.reverseOrder()); double t = 0; for (int i = 0; i < Math.min(n, vals.size()); i++) t += vals.get(i); return t; }

  double cardScore(Game g, Side s, Card c, Map<Piece, Double> pot) {
    List<Piece> us = g.units(s);
    int cmd = Math.max(1, g.command(s));
    List<Double> v = new ArrayList<>();
    switch (c.group) {
      case SECTION: {
        double t = 0; Set<Piece> used = new HashSet<>();
        for (Flank f : Flank.values()) {
          int n = c.orders(f); if (n == 0) continue;
          List<Piece> in = new ArrayList<>(); for (Piece p : us) if (!used.contains(p) && g.board.flanks(p.hex, s).contains(f)) in.add(p);
          in.sort((a, b) -> Double.compare(pot.get(b), pot.get(a)));
          for (int i = 0; i < Math.min(n, in.size()); i++) { t += pot.get(in.get(i)); used.add(in.get(i)); }
        }
        return t + (c.drawTwo() ? 0.2 : 0);
      }
      case ADVANCE: { Flank f = c.advanceFlank(); for (Piece p : us) if (g.board.flanks(p.hex, s).contains(f)) v.add(pot.get(p)); return topSum(v, cmd); }
      case SYMBOL: { Symbol y = c.symbol(); for (Piece p : us) if (p.kind.symbol == y) v.add(pot.get(p)); return topSum(v, cmd); }
      case LEADERSHIP: {
        double best = 0;
        for (Piece l : g.own(s)) {
          if (!l.isLeader() || l.hex == null) continue;
          List<Double> w = new ArrayList<>(); for (Piece p : us) if (Board.distance(p.hex, l.hex) <= 1) w.add(pot.get(p));
          best = Math.max(best, topSum(w, c.linkedHexes()));
        }
        return best;
      }
      default:
    }
    switch (c) {
      case CAVALRY_CHARGE: for (Piece p : us) if (p.kind.cavalry()) v.add(pot.get(p) * 1.3); return topSum(v, 4);
      case INFANTRY_ONSLAUGHT: for (Piece p : us) if (p.kind.foot) v.add(pot.get(p) * 1.1); return topSum(v, 4);
      case HOLD_AND_SHOOT: { double t = 0; int n = 0; for (Piece p : us) if (p.missile() && n < 4) { t += 1.5 * bestShot(g, p, p.hex, true); n++; } return t; }
      case SHOGUN: for (Piece p : us) v.add(pot.get(p) * 1.2); return topSum(v, 3);
      case COUNTER_ATTACK: { Card last = g.played(); return last == null || last == Card.COUNTER_ATTACK ? 0.5 : 0.9 * cardScore(g, s, last.mirrored(), pot); }
      case FIRST_STRIKE: return 0.05;   // kept for the reaction it is made for
      default: for (Piece p : us) v.add(pot.get(p) * 0.6); return topSum(v, 2);
    }
  }

  Action playCard(Game g, Decision d) {
    Side s = d.side; Map<Piece, Double> pot = new HashMap<>();
    for (Piece p : g.units(s)) pot.put(p, unitPotential(g, p));
    Card best = null; double bv = -1e9;
    for (Card c : d.cards) { double v = cardScore(g, s, c, pot); if (v > bv) { bv = v; best = c; } }
    if (best == null) return null;
    reason = String.format(Locale.ROOT, "plays %s (worth %.1f)", best.title, bv);
    return new Action(Action.Type.PLAY_CARD, best.name());
  }
  /** Order One Unit's draw (or Wise Advisor): keep the card worth most now. */
  Action keepCard(Game g, Decision d) {
    Side s = d.side; Map<Piece, Double> pot = new HashMap<>();
    for (Piece p : g.units(s)) pot.put(p, unitPotential(g, p));
    Card best = null; double bv = -1e9;
    for (Card c : d.cards) { double v = cardScore(g, s, c, pot); if (v > bv) { bv = v; best = c; } }
    if (best == null) return null;
    reason = "keeps " + best.title;
    return new Action(Action.Type.CHOOSE_CARD, best.name());
  }

  Action order(Game g, Decision d) {
    Piece best = null; double bv = -1e9;
    for (int id : d.pieces) {
      Piece p = g.piece(id); double v;
      if (p.hex == null) v = 0.4;   // a reserve called in
      else if (p.isLeader()) v = g.isLoneLeader(p) && distEnemy(g, p.hex, p.side) > 1 ? 0.15 : -1;
      else v = unitPotential(g, p);
      if (v > bv) { bv = v; best = p; }
    }
    if (best == null || bv < 0.05) { reason = "orders done"; return new Action(Action.Type.ORDERS_DONE); }
    reason = String.format(Locale.ROOT, "orders %s (potential %.1f)", label(best), bv);
    return new Action(Action.Type.ORDER, String.valueOf(best.id));
  }

  Action move(Game g, Decision d) {
    Piece bp = null; Hex bh = null; double gain = 0.05;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      if (p.hex == null) continue;
      if (!p.isLeader() && g.canExit(p) && Moves.exitRule(g, p) != null) { reason = "takes " + label(p) + " off the battlefield"; return new Action(Action.Type.MOVE, String.valueOf(p.id), "OFF"); }
      Map<Hex, Integer> dests = g.destinations(p);
      if (p.isLeader()) {   // a lone leader joins a unit nearer the fight
        Hex best = null; int bd = 99;
        for (Hex h : dests.keySet()) { Piece u = g.unitAt(h); if (u == null || u.side != p.side) continue; int v = distEnemy(g, h, p.side); if (v < bd) { bd = v; best = h; } }
        if (best != null && 1.0 > gain) { gain = 1.0; bp = p; bh = best; }
        continue;
      }
      int battle = Math.max(0, p.kind.moveBattle + p.extraMove);
      double here = hexValue(g, p, p.hex, true);
      for (Map.Entry<Hex, Integer> e : dests.entrySet()) {
        if (e.getKey().equals(p.hex)) continue;
        double v = hexValue(g, p, e.getKey(), e.getValue() <= battle) - here;
        if (v > gain) { gain = v; bp = p; bh = e.getKey(); }
      }
    }
    if (bp == null) { reason = "moves done"; return new Action(Action.Type.MOVES_DONE); }
    reason = String.format(Locale.ROOT, "moves %s to %s (gain %.1f)", label(bp), bh, gain);
    return new Action(Action.Type.MOVE, String.valueOf(bp.id), bh.toString());
  }

  Action combat(Game g, Decision d) {
    Piece ba = null; Hex bt = null; double bv = -1e9;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      for (Hex t : g.targets(p)) {
        Piece e = Combat.enemyAt(g, t, p.side); if (e == null) continue;
        double v = attackValue(g, p, p.hex, e);
        if (v > bv) { bv = v; ba = p; bt = t; }
      }
    }
    if (ba == null || bv < MIN_ATTACK) { reason = "combat done"; return new Action(Action.Type.COMBAT_DONE); }
    Piece e = Combat.enemyAt(g, bt, ba.side);
    reason = String.format(Locale.ROOT, "%s battles %s (worth %.1f)", label(ba), label(e), bv);
    return new Action(Action.Type.ATTACK, String.valueOf(ba.id), bt.toString());
  }

  // ================================================================ the defender

  Action respond(Game g, Decision d) {
    String stand = d.options.contains("STAND") ? "STAND" : null;
    Piece me = d.subject > 0 ? g.piece(d.subject) : null;
    Piece att = null;
    if (me != null && me.hex != null) for (Hex n : g.board.neighbours(me.hex)) { Piece u = g.unitAt(n); if (u != null && u.side != me.side && u.ordered) { att = u; break; } }
    if (me != null && att != null && !me.isLeader()) for (String o : d.options) if (o.startsWith("FIRST_STRIKE")) {
      int bb = dice(g, me, me.hex, att, Combat.Strike.Type.BATTLE_BACK); double bp = hitP(me, att, true);
      double gainFs = Math.min(bb * bp, att.blocks) + W_BANNER * atLeast(bb, bp, att.blocks);
      if (gainFs >= 1.0 || atLeast(bb, bp, att.blocks) >= 0.25) { reason = String.format(Locale.ROOT, "plays First Strike (%.1f hits first)", gainFs); return new Action(Action.Type.RESPOND, o); }
    }
    if (stand == null) return null;   // a Dragon card offered without Stand: random
    reason = "stands";
    return new Action(Action.Type.RESPOND, stand);
  }

  Action retreat(Game g, Decision d) {
    Piece u = d.subject > 0 ? g.piece(d.subject) : null;
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) {
      double v = u == null ? 0 : -danger(g, u, h) + 0.3 * friends(g, h, u.side, u) + 0.05 * distEnemy(g, h, u.side);
      if (v > bv) { bv = v; best = h; }
    }
    if (best == null) return null;
    reason = "retreats to " + best + " (the safest step)";
    return new Action(Action.Type.RETREAT, best.toString());
  }

  Action leaderRetreat(Game g, Decision d) {
    Piece l = d.subject > 0 ? g.piece(d.subject) : null; Side s = l != null ? l.side : d.side;
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) {
      Piece u = g.unitAt(h);
      double v = (u != null && u.side == s ? 3 : 0) + 0.2 * Math.min(6, distEnemy(g, h, s));
      if (v > bv) { bv = v; best = h; }
    }
    if (best == null) {
      for (String o : d.options) if (!o.equals("SEPPUKU")) { reason = "leader leaves the battlefield"; return new Action(Action.Type.LEADER_RETREAT, o); }
      return d.options.isEmpty() ? null : new Action(Action.Type.LEADER_RETREAT, d.options.get(0));
    }
    reason = "leader goes to " + best + (g.unitAt(best) != null ? " (joins a unit)" : "");
    return new Action(Action.Type.LEADER_RETREAT, best.toString());
  }

  Action advance(Game g, Decision d) {
    Piece u = d.subject > 0 ? g.piece(d.subject) : null;
    if (u == null || u.isLeader()) { reason = "declines to gain ground"; return new Action(Action.Type.DECLINE); }
    double here = hexValue(g, u, u.hex, true);
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) { double v = hexValue(g, u, h, true) + (g.attachedLeader(u) != null ? 0.6 : 0.2); if (v > bv) { bv = v; best = h; } }
    if (best == null || bv < here) { reason = "declines to gain ground (better where it stands)"; return new Action(Action.Type.DECLINE); }
    reason = String.format(Locale.ROOT, "gains ground to %s (%.1f against %.1f)", best, bv, here);
    return new Action(Action.Type.ADVANCE, best.toString());
  }

  Action bonus(Game g, Decision d) {
    Piece u = d.subject > 0 ? g.piece(d.subject) : null;
    Hex best = null; double bv = -1e9;
    for (Hex h : d.hexes) { Piece e = Combat.enemyAt(g, h, u == null ? d.side : u.side); if (e == null || u == null) continue; double v = attackValue(g, u, u.hex, e); if (v > bv) { bv = v; best = h; } }
    if (best == null || bv < MIN_ATTACK) { reason = "declines the bonus Close Combat"; return new Action(Action.Type.DECLINE); }
    reason = String.format(Locale.ROOT, "bonus Close Combat at %s (worth %.1f)", best, bv);
    return new Action(Action.Type.BONUS_ATTACK, best.toString());
  }

  String label(Piece p) { return p == null ? "?" : p.isLeader() ? p.name : p.kind.name + " [" + p.blocks + "] at " + p.hex; }
}
