// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccsbue.engine.Board.*;
import ccsbue.engine.Game.Phase;
import ccsbue.engine.Types.*;
import java.util.*;

/**
 * Battle (rule book Phase 4): Ranged and Close Combat, Leader inspiration, hits and Honor & Fortune, leader casualty checks,
 * flags and bolster morale, retreats with their H&F cost, gaining ground, bonus Close Combat and battle back; the Army
 * Commander's Bodyguard; lone leaders and seppuku; and the Dragon card windows around a combat.
 */
final class Combat {
  private Combat() {}

  // =============================================================== the combat phase

  static void begin(Game g) {
    g.phase = Phase.COMBAT;
    decision(g);
  }

  static void decision(Game g) {
    g.decision = g.dec(Decision.Kind.COMBAT, g.active, "prompt.combat", g.active);
    for (Piece p : g.units(g.active)) if (!targets(g, p).isEmpty()) g.decision.pieces.add(p.id);
    // no (more) battles: the turn ends at once only if there was no battle; after one the player ends the turn (Done).
    // With COMBAT_ENDS (games from 0.0.94) the phase ends at once after a battle too, but only where the turn then waits
    // at End turn (END_CONFIRM): arriving there never draws or ends the turn by itself (core combat.endsItself)
    if (g.decision.pieces.isEmpty() && (!anyBattled(g) || g.option(Game.COMBAT_ENDS) && g.option(Game.END_CONFIRM))) finish(g);
  }
  static boolean anyBattled(Game g) { for (Piece p : g.units(g.active)) if (p.battled) return true; return false; }

  static void finish(Game g) { g.endTurn(); }

  // =============================================================== eligibility

  static boolean holdAndShoot(Game g) { return g.effective == Card.HOLD_AND_SHOOT && !g.oneUnitChoice; }

  static boolean canBattle(Game g, Piece p) {
    if (p.isLeader() || p.gone || !p.ordered || p.noBattle || p.side != g.active) return false;
    if (p.kind.cavalry() && g.board.terrain(p.hex) == Terrain.CASTLE) return false;   // cavalry on a castle may not combat
    if (p.battled) return holdAndShoot(g) && p.fires < 2;
    return true;
  }
  static boolean rangedAllowed(Game g, Piece p) {
    if (!p.missile()) return false;
    if (p.kind.arquebus() && p.moved > 0) return false;   // arquebusiers may not battle after moving
    if (g.oneUnitChoice) return true;
    Card c = g.effective;
    return c != Card.CAVALRY_CHARGE && c != Card.INFANTRY_ONSLAUGHT;
  }
  static boolean closeAllowed(Game g, Piece p) {
    if (p.kind.arquebus() && p.moved > 0) return false;
    if (g.oneUnitChoice) return true;
    if (holdAndShoot(g)) return false;
    if (g.effective == Card.INFANTRY_ONSLAUGHT && p.missile()) return false;   // ranged units ordered by it may not battle
    return true;
  }

  /** Legal target hexes for an ordered unit: adjacent enemies (Close Combat), or enemies in range and sight (Ranged). */
  static List<Hex> targets(Game g, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (!canBattle(g, p)) return l;
    boolean adjUnit = g.adjacentEnemyUnit(p.hex, p.side);
    if (closeAllowed(g, p) && !(p.battled)) for (Hex n : g.board.neighbours(p.hex)) {
      Piece e = enemyAt(g, n, p.side);
      if (e == null) continue;
      if (p.kind.cavalry() && g.board.terrain(n) == Terrain.CASTLE) continue;   // cavalry may not attack a castle in close combat
      l.add(n);
    }
    if (adjUnit || !rangedAllowed(g, p)) return l;   // next to an enemy unit: Close Combat only
    for (Piece e : g.pieces) {
      if (e.gone || e.hex == null || e.side == p.side || (e.isLeader() && !g.isLoneLeader(e))) continue;
      if (!e.isLeader() && e.kind.bodyguard()) continue;   // Bodyguards cannot be targeted by ranged combat
      int d = Board.distance(p.hex, e.hex);
      if (d >= 2 && d <= p.range() && los(g, p.hex, e.hex)) l.add(e.hex);
    }
    return l;
  }
  /** Why the rules refuse this unit an attack on that hex, as a rule key for a rules note ("why.range:2"), or null when
   *  they allow it, there is no enemy there, or no reason is known (the plain refusal stays). Quick: no replay (core
   *  RulesNote; Mark, 30 Nov 2026: "rules commentary as a general service"). */
  static String whyNoAttack(Game g, Piece p, Hex h) {
    if (p == null || p.hex == null || h == null || p.isLeader() || p.side != g.active) return null;
    Piece e = enemyAt(g, h, p.side); if (e == null || targets(g, p).contains(h)) return null;
    if (!p.ordered) return "why.notOrdered";
    if (p.battled && !(holdAndShoot(g) && p.fires < 2)) return "why.battled";
    if (p.noBattle) {
      if (p.moved > Moves.battleAllowance(g, p)) return "why.movedFar:" + Moves.battleAllowance(g, p);
      Terrain t = g.board.terrain(p.hex);
      if (p.moved > 0 && (t == Terrain.BUILDING || t == Terrain.RAVINE || t == Terrain.CASTLE)) return "why.enteredNoBattle";
      if (p.moved > 0 && (t == Terrain.FENCE || t == Terrain.PALISADE) && p.kind.cavalry()) return "why.cavFenceNoBattle";
      return null;
    }
    if (p.kind.cavalry() && g.board.terrain(p.hex) == Terrain.CASTLE) return "why.cavOnCastle";
    if (p.kind.arquebus() && p.moved > 0) return "why.arquebusMoved";
    int d = Board.distance(p.hex, h);
    if (d == 1) {
      if (p.kind.cavalry() && g.board.terrain(h) == Terrain.CASTLE) return "why.cavAttackCastle";
      if (holdAndShoot(g)) return "why.holdAndShoot";
      if (g.effective == Card.INFANTRY_ONSLAUGHT && p.missile()) return "why.onslaughtMissile";
      return null;
    }
    if (!p.missile()) return "why.noMissile";
    if (g.adjacentEnemyUnit(p.hex, p.side)) return "why.adjFire";
    if (!rangedAllowed(g, p)) return "why.noFireCard";
    if (!e.isLeader() && e.kind.bodyguard()) return "why.bodyguard";
    if (e.isLeader() && !g.isLoneLeader(e)) return null;
    if (d > p.range()) return "why.range:" + p.range();
    if (!los(g, p.hex, h)) return "why.los";
    return null;
  }
  /** Why an ordered unit of the active side can battle nothing now, as a rule key ("why.movedFar:2"), or null when it
   *  has a target (core standard "A unit that can't battle says why", v0.206.0; CCN #195). */
  static String whyNoBattle(Game g, Piece p) {
    if (p == null || p.hex == null || p.isLeader() || p.side != g.active || !p.ordered || !targets(g, p).isEmpty()) return null;
    if (p.battled && !(holdAndShoot(g) && p.fires < 2)) return "why.battled";
    if (p.noBattle) {
      if (p.efficient) return "why.efficient";
      if (p.moved > Moves.battleAllowance(g, p)) return "why.movedFar:" + Moves.battleAllowance(g, p);
      Terrain t = g.board.terrain(p.hex);
      if (p.moved > 0 && (t == Terrain.BUILDING || t == Terrain.RAVINE || t == Terrain.CASTLE)) return "why.enteredNoBattle";
      if (p.moved > 0 && (t == Terrain.FENCE || t == Terrain.PALISADE) && p.kind.cavalry()) return "why.cavFenceNoBattle";
      return "why.noBattleOrder";
    }
    if (p.kind.cavalry() && g.board.terrain(p.hex) == Terrain.CASTLE) return "why.cavOnCastle";
    if (p.kind.arquebus() && p.moved > 0) return "why.arquebusMoved";
    return p.missile() ? "why.noTargetRanged:" + p.range() : "why.noTargetClose";
  }
  /** The enemy piece a battle in this hex would strike: a unit, or a lone leader. */
  static Piece enemyAt(Game g, Hex h, Side s) {
    Piece u = g.unitAt(h); if (u != null) return u.side != s ? u : null;
    Piece l = g.leaderAt(h); return l != null && l.side != s ? l : null;
  }

  // =============================================================== line of sight

  /** Line of sight between hex centres: units, leaders, forests, buildings, castles, command tents, fields and hills block. */
  static boolean los(Game g, Hex from, Hex to) {   // the same answer as losBlockers(...) == null, from kept sight lines
    if (Board.distance(from, to) <= 1) return true;
    double[] a = Board.centre(from), b = Board.centre(to);
    double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
    double nx = -dy / len * 1e-4, ny = dx / len * 1e-4;
    return !blocked(g, from, to, path(g, from, to, 0, a[0] + nx, a[1] + ny, b[0] + nx, b[1] + ny))
        || !blocked(g, from, to, path(g, from, to, 1, a[0] - nx, a[1] - ny, b[0] - nx, b[1] - ny));
  }
  /** The hexes a sight line crosses depend only on the board's size and the two hexes: worked out once and kept (the
   *  turn planner asks thousands of times a turn). A null in the list: the line leaves the battlefield. */
  private static final java.util.concurrent.ConcurrentHashMap<Long, Hex[]> PATHS = new java.util.concurrent.ConcurrentHashMap<>();
  private static Hex[] path(Game g, Hex from, Hex to, int side, double x0, double y0, double x1, double y1) {
    boolean small = from.c >= 0 && from.c < 256 && from.r >= 0 && from.r < 256 && to.c >= 0 && to.c < 256 && to.r >= 0 && to.r < 256;
    if (!small) return linePath(g, from, to, x0, y0, x1, y1);
    long key = ((((((((long) (g.board.cols & 0xff) << 8 | (g.board.rows & 0xff)) << 8 | (from.c & 0xff)) << 8 | (from.r & 0xff)) << 8 | (to.c & 0xff)) << 8 | (to.r & 0xff)) << 1) | side);
    return PATHS.computeIfAbsent(key, k -> linePath(g, from, to, x0, y0, x1, y1));
  }
  private static Hex[] linePath(Game g, Hex from, Hex to, double x0, double y0, double x1, double y1) {
    List<Hex> seen = new ArrayList<>(); boolean edge = false;
    for (int i = 1; i < 200; i++) {
      double t = i / 200.0;
      Hex h = g.board.hexAt(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t);
      if (h == null) { edge = true; continue; }
      if (!h.equals(from) && !h.equals(to) && !seen.contains(h)) seen.add(h);
    }
    if (edge) seen.add(null);
    return seen.toArray(new Hex[0]);
  }
  private static boolean blocked(Game g, Hex from, Hex to, Hex[] seen) {
    boolean fromHill = g.board.terrain(from) == Terrain.HILL, toHill = g.board.terrain(to) == Terrain.HILL;
    for (Hex h : seen) {
      if (h == null) return true;   // the half-hexes at the side of the battlefield
      Terrain t = g.board.terrain(h);
      if (t == Terrain.FOREST || t == Terrain.BUILDING || t == Terrain.CASTLE || t == Terrain.TENT) return true;
      if (t == Terrain.HILL && !(fromHill && toHill)) return true;
      if (g.occupied(h)) return true;
    }
    return false;
  }
  /** The line of sight thread (as CCA UE): null when from sees to, else the hexes in the way (on both of the lines just
   *  either side of the centre line, as a line along a hexside is clear if either side is). */
  public static Set<Hex> losBlockers(Game g, Hex from, Hex to) {
    if (Board.distance(from, to) <= 1) return null;
    double[] a = Board.centre(from), b = Board.centre(to);
    double dx = b[0] - a[0], dy = b[1] - a[1], len = Math.hypot(dx, dy);
    double nx = -dy / len * 1e-4, ny = dx / len * 1e-4;
    Set<Hex> one = blockers(g, from, to, a[0] + nx, a[1] + ny, b[0] + nx, b[1] + ny);
    if (one.isEmpty()) return null;
    Set<Hex> two = blockers(g, from, to, a[0] - nx, a[1] - ny, b[0] - nx, b[1] - ny);
    if (two.isEmpty()) return null;
    one.addAll(two); one.remove(from);   // "from" stood for the edge of the battlefield
    return one;
  }
  private static Set<Hex> blockers(Game g, Hex from, Hex to, double x0, double y0, double x1, double y1) {
    int steps = 200;
    Set<Hex> seen = new LinkedHashSet<>(), out = new LinkedHashSet<>();
    for (int i = 1; i < steps; i++) {
      double t = (double) i / steps;
      Hex h = g.board.hexAt(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t);
      if (h == null) { out.add(from); continue; }   // the half-hexes at the side of the battlefield
      if (!h.equals(from) && !h.equals(to)) seen.add(h);
    }
    boolean fromHill = g.board.terrain(from) == Terrain.HILL, toHill = g.board.terrain(to) == Terrain.HILL;
    for (Hex h : seen) {
      Terrain t = g.board.terrain(h);
      if (t == Terrain.FOREST || t == Terrain.BUILDING || t == Terrain.CASTLE || t == Terrain.TENT) out.add(h);   // fields do not block (rule book p. 26; the TEC says they do)
      else if (t == Terrain.HILL && !(fromHill && toHill)) out.add(h);   // a hill blocks, except across a plateau
      else if (g.occupied(h)) out.add(h);
    }
    return out;
  }

  // =============================================================== declaring a battle

  static void declare(Game g, Piece a, Hex t) {
    g.need(a.side == g.active && !a.isLeader(), "err.notYours");
    g.need(targets(g, a).contains(t), "err.badTarget", Msg.p(a), t);
    g.battleRollStart = g.rolls.size();
    g.push(new Battle(a, t, 0));
  }

  /** Shared by the steps of one combat sequence. */
  static final class Seq implements java.io.Serializable {
    final Set<Integer> checked = new HashSet<>();
    /** Units inspired in this combat (each may be inspired once). */
    final Set<Integer> inspired = new HashSet<>();
    /** Tokens spent inspiring each unit in this combat (2 with a scenario "inspire2" Leader, else 1). */
    final Map<Integer, Integer> inspireN = new HashMap<>();
    /** Dice added by inspiration to each unit (2 a token with a scenario "inspireplus" Leader: MY09 Takeda Motoshige). */
    final Map<Integer, Integer> inspireDice = new HashMap<>();
    /** Dragon effects for this combat: STRIKE_FEAR:id (flags x2 on id), BRAVE:id (ignore all flags), COWARDS:id, AIKIDO:id
     *  (max 2 dice), DESPERATE:id (+2), HEAD:id (+2 H&F a block), KISHIJOTEN (re-roll), REVENGE:id. */
    final Set<String> fx = new HashSet<>();
    int lastDice;
  }

  // =============================================================== one battle by an ordered unit

  /** A battle: Ranged Combat, or Close Combat with its responses, gaining ground, bonus combat and battle back. */
  static final class Battle implements Game.Proc {
    final int att; final Hex target; final int bonus; final Seq seq = new Seq();
    int stage; Strike strike, first, back; int defId; boolean ranged, ambush;
    Hex vacated, attHex;
    /** Levy Infantry Swarm: the other Levy units combining with this attack, with the hexes they attack from; the lead
     *  (the unit striking, gaining ground and taking a bonus combat) is the announced unit while it stands, else the next. */
    final List<Integer> swarm = new ArrayList<>(); final Map<Integer, Hex> swarmHex = new HashMap<>();
    int lead, backTo; String pendingFirst;

    Battle(Piece a, Hex t, int bonus) { att = a.id; lead = a.id; target = t; this.bonus = bonus; }

    /** The swarm's units still in the hexes they attack from, the lead first. */
    List<Piece> attackers(Game g) {
      List<Piece> l = new ArrayList<>();
      Piece a = g.piece(att);
      if (!a.gone && attHex != null && attHex.equals(a.hex)) l.add(a);
      for (int id : swarm) { Piece m = g.piece(id); if (!m.gone && swarmHex.get(id).equals(m.hex)) l.add(m); }
      return l;
    }
    /** Ordered Levy units that could swarm with this announced Levy attack: adjacent to the target, free to close combat. */
    static List<Integer> swarmPartners(Game g, Piece a, Hex t) {
      List<Integer> l = new ArrayList<>();
      if (!g.option(Game.SWARM) || a.kind != Kind.LI) return l;
      for (Piece u : g.units(a.side)) {
        if (u == a || u.gone || u.kind != Kind.LI || !u.ordered || u.battled || u.hex == null) continue;
        if (Board.distance(u.hex, t) != 1 || !canBattle(g, u) || !closeAllowed(g, u)) continue;
        if (!targets(g, u).contains(t)) continue;
        l.add(u.id);
      }
      return l;
    }
    private Strike attack(Game g, Piece a, Piece d, Strike.Type t) {
      Strike st = new Strike(seq, a, d, t);
      for (Piece m : attackers(g)) if (m != a) st.with.add(m.id);
      return st;
    }

    @Override public Decision run(Game g) {
      Piece a = g.piece(lead);
      switch (stage) {
        case 0: {
          Piece d = enemyAt(g, target, a.side);
          if (d == null) return null;
          defId = d.id; attHex = a.hex;
          ranged = Board.distance(a.hex, target) > 1;
          a.battled = true;
          if (ranged) { a.fires++; g.log("log.fires", Msg.p(a), Msg.p(d)); strike = new Strike(seq, a, d, Strike.Type.RANGED); stage = 9; g.push(strike); return null; }
          g.log(bonus > 0 ? "log.bonusCombat" : "log.closeCombat", Msg.p(a), Msg.p(d));
          if (d.isLeader()) { strike = new Strike(seq, a, d, Strike.Type.CLOSE); stage = 3; g.push(strike); return null; }
          if (bonus == 0) {   // Levy Infantry Swarm: the attacker may combine the other Levy units adjacent to the target
            List<Integer> ps = swarmPartners(g, a, target);
            if (!ps.isEmpty()) {
              stage = 11;
              Decision dd = g.dec(Decision.Kind.CHOOSE, a.side, "prompt.swarm", Msg.p(a), Msg.p(d), ps.size());
              dd.options.add("SWARM"); dd.options.add("ALONE"); dd.subject = a.id; dd.pieces.addAll(ps); dd.hexes.add(target);
              return dd;
            }
          }
          return respondStage(g, a, d);
        }
        case 12: return respondStage(g, a, g.piece(defId));
        case 15: return askBack(g, g.piece(defId), g.piece(backTo));
        case 13: return pickFirstTarget(g, g.piece(defId));   // the defender picks the swarm unit its First Strike or Ambush strikes
        case 2: {   // the attack
          Piece d = g.piece(defId);
          strike = attack(g, a, d, bonus > 0 ? Strike.Type.BONUS : Strike.Type.CLOSE);
          stage = 3; g.push(strike); return null;
        }
        case 10: {  // after the defender's First Strike or Ambush: the attacker, if still in place, attacks as ordered
          List<Piece> left = attackers(g);
          if (left.isEmpty()) { g.log("log.firstStrikeStops", Msg.p(a)); return null; }
          lead = left.get(0).id;
          Piece d = g.piece(defId);
          if (d.gone || !target.equals(d.hex)) return null;
          stage = 2; return run(g);
        }
        case 3: {   // after the attack: gain ground, or battle back
          Piece d = g.piece(defId);
          if (a.gone || g.phase == Phase.OVER) return null;
          if (d.gone || !target.equals(d.hex)) {   // eliminated or retreated: a successful Close Combat
            if (!canAdvance(g, a, target)) return null;
            stage = 4; vacated = target;
            Decision dd = g.dec(Decision.Kind.ADVANCE, a.side, "prompt.advance", Msg.p(a), target);
            dd.hexes.add(target); dd.canDecline = true; dd.subject = a.id;
            return dd;
          }
          if (first != null) return null;   // the defender battled first: no battle back
          if (d.isLeader() || !canBattleBack(g, d)) return null;
          List<Piece> at = attackers(g);
          if (at.size() > 1) {   // a swarm: the defender battles back against one of its units, of its choice (Richard Borg: yes)
            stage = 14;
            Decision dd = g.dec(Decision.Kind.SELECT_PIECE, d.side, "prompt.swarmBack", Msg.p(d));
            for (Piece m : at) dd.pieces.add(m.id);
            dd.subject = d.id; dd.canDecline = g.option(Game.BB_ASK); return dd;
          }
          if (!at.isEmpty()) a = at.get(0);
          if (g.option(Game.BB_ASK)) { backTo = a.id; return askBack(g, d, a); }
          stage = 8;
          back = new Strike(seq, d, a, Strike.Type.BATTLE_BACK);
          g.log("log.battleBack", Msg.p(d), Msg.p(a));
          g.push(back); return null;
        }
        case 5: {   // gained ground: the defender may answer with Timid Success
          stage = 6;
          if (Dragons.offer(g, a.side.other(), Dragon.Window.OPP_GAIN_GROUND, this)) return null;
          return run(g);
        }
        case 6: {   // bonus Close Combat (or Legendary Combat)
          if (a.gone || seq.fx.contains("TIMID") || vacated == null || !a.hex.equals(vacated)) return null;
          if (!seq.fx.contains("LEGENDARY_ASKED")) {
            seq.fx.add("LEGENDARY_ASKED");
            if (Dragons.offer(g, a.side, Dragon.Window.AFTER_SUCCESS, this)) return null;
          }
          boolean legendary = seq.fx.contains("LEGENDARY") || g.turnEffects.contains("LEGENDARY:" + a.id);
          int maxBonus = legendary ? 2 : 1;
          if (bonus >= maxBonus || !bonusAllowed(g, a, legendary)) return null;
          List<Hex> hs = new ArrayList<>();
          for (Hex n : g.board.neighbours(a.hex)) { Piece e = enemyAt(g, n, a.side); if (e != null && !(a.kind.cavalry() && g.board.terrain(n) == Terrain.CASTLE)) hs.add(n); }
          if (hs.isEmpty()) return null;
          stage = 7;
          Decision dd = g.dec(Decision.Kind.BONUS_ATTACK, a.side, "prompt.bonus", Msg.p(a));
          dd.hexes.addAll(hs); dd.canDecline = true; dd.subject = a.id;
          return dd;
        }
        default: return null;   // 1, 4, 7, 11, 14: waiting for input; 8, 9: done (15: asked above)
      }
    }

    @Override public boolean accept(Game g, Action a) {
      Piece at = g.piece(lead);
      switch (stage) {
        case 11: {
          if (a.type != Action.Type.RESPOND) return false;
          String o = a.arg(0);
          if ("ALONE".equals(o)) { stage = 12; return true; }
          if (!"SWARM".equals(o)) return false;
          for (int id : swarmPartners(g, at, target)) { Piece m = g.piece(id); swarm.add(id); swarmHex.put(id, m.hex); m.battled = true; }
          g.log("log.swarm", Msg.p(at), swarm.size(), Msg.p(g.piece(defId)));
          stage = 12; return true;
        }
        case 13: {
          if (a.type != Action.Type.SELECT_PIECE) return false;
          Piece m = g.piece(a.intArg(0));
          if (!attackers(g).contains(m)) return false;
          return strikeFirst(g, g.piece(defId), m, pendingFirst);
        }
        case 14: {
          Piece d = g.piece(defId);
          if (a.type == Action.Type.DECLINE && g.option(Game.BB_ASK)) { g.log("log.noBattleBack", Msg.p(d)); stage = 8; return true; }
          if (a.type != Action.Type.SELECT_PIECE) return false;
          Piece m = g.piece(a.intArg(0));
          if (!attackers(g).contains(m)) return false;
          if (g.option(Game.BB_ASK)) { backTo = m.id; stage = 15; return true; }   // then asked how (or whether) to battle back
          return battleBack(g, d, m);
        }
        case 15: {
          if (a.type != Action.Type.RESPOND) return false;
          Piece d = g.piece(defId), to = g.piece(backTo); String o = a.arg(0);
          if ("NO_BATTLE_BACK".equals(o)) { g.log("log.noBattleBack", Msg.p(d)); stage = 8; return true; }
          if ("BB_INSPIRE".equals(o)) { if (!canInspire(g, seq, d)) return false; Strike.inspire(g, seq, d); return battleBack(g, d, to); }
          if ("BATTLE_BACK".equals(o)) return battleBack(g, d, to);
          return false;
        }
        case 1: {
          if (a.type != Action.Type.RESPOND) return false;
          Piece d = g.piece(defId);
          String o = a.arg(0);
          if (!responses(g, at, d).contains(o)) return false;
          if (o.equals("FIRST_STRIKE")) {
            if (g.solo != null) { g.need(g.solo.mayPlayOutOfTurn(g, d.side, Card.FIRST_STRIKE), "err.cardNotInHand"); g.solo.playOutOfTurn(g, d.side, Card.FIRST_STRIKE); g.discard.add(Card.FIRST_STRIKE); }   // CDG: face up only, its slot refilled at the end of the turn
            else { g.need(g.hands.get(d.side).contains(Card.FIRST_STRIKE), "err.cardNotInHand"); g.hands.get(d.side).remove(Card.FIRST_STRIKE); g.discard.add(Card.FIRST_STRIKE); g.firstStrikeDraws.add(d.side); }
            g.log("log.firstStrike", d.side, Msg.p(d));
            if (!swarm.isEmpty()) { pendingFirst = o; stage = 13; return true; }
            return strikeFirst(g, d, at, o);
          }
          if (o.equals("STAND")) { stage = 2; return true; }
          Dragon dr = Dragon.valueOf(o);
          Dragons.pay(g, d.side, dr);
          switch (dr) {
            case AMBUSH:
              if (!swarm.isEmpty()) { pendingFirst = o; stage = 13; return true; }
              return strikeFirst(g, d, at, o);
            case PRACTICE_OF_AIKIDO: seq.fx.add("AIKIDO:" + at.id); break;
            case BRAVERY: seq.fx.add("BRAVE:" + d.id); break;
            case PERSONAL_CHALLENGE: Dragons.personalChallenge(g, d.side, at, d); break;
            default: return false;
          }
          stage = 2; return true;
        }
        case 4: {
          if (a.type == Action.Type.DECLINE) { stage = 6; vacated = null; return true; }
          if (a.type != Action.Type.ADVANCE || !Board.parse(a.arg(0)).equals(vacated)) return false;
          advance(g, at, vacated);
          stage = 5; return true;
        }
        case 7: {
          if (a.type == Action.Type.DECLINE) { stage = 8; return true; }
          if (a.type != Action.Type.BONUS_ATTACK) return false;
          Hex h = Board.parse(a.arg(0));
          if (!g.decision.hexes.contains(h)) return false;
          stage = 8;
          g.procs.pop();   // this battle is over; the bonus battle is its own
          Battle b = new Battle(at, h, bonus + 1);
          b.seq.fx.addAll(seq.fx); b.seq.fx.removeIf(x -> x.startsWith("STRIKE_FEAR") || x.startsWith("BRAVE") || x.startsWith("COWARDS") || x.startsWith("AIKIDO") || x.startsWith("DESPERATE") || x.equals("TIMID") || x.equals("LEGENDARY_ASKED"));
          if (seq.fx.contains("LEGENDARY")) g.turnEffects.add("LEGENDARY:" + at.id);
          g.push(b);
          return true;
        }
        default: return false;
      }
    }

    /** Battle Back asked (BB_ASK): Battle Back (+1 die) when a Leader could inspire the defender, Battle Back, Decline. */
    private Decision askBack(Game g, Piece d, Piece to) {
      stage = 15;
      Decision dd = g.dec(Decision.Kind.CHOOSE, d.side, "prompt.battleBackAsk", Msg.p(d), Msg.p(to));
      if (canInspire(g, seq, d)) dd.options.add("BB_INSPIRE");
      dd.options.add("BATTLE_BACK"); dd.options.add("NO_BATTLE_BACK");
      dd.subject = d.id; dd.pieces.add(to.id); return dd;
    }
    private boolean battleBack(Game g, Piece d, Piece to) {
      stage = 8;
      back = new Strike(seq, d, to, Strike.Type.BATTLE_BACK);
      g.log("log.battleBack", Msg.p(d), Msg.p(to));
      g.push(back); return true;
    }
    private Decision respondStage(Game g, Piece a, Piece d) {
      stage = 1;
      List<String> opts = responses(g, a, d);
      if (opts.size() > 1 || respondPossible(g, a, d) || g.confirmRolls()) {   // pause whenever a response could be held (hidden hands); Confirmed rolls: the defender always answers
        Decision dd = g.dec(Decision.Kind.RESPOND, d.side, "prompt.respond", Msg.p(d), Msg.p(a));
        dd.options.addAll(opts); dd.subject = d.id;
        return dd;
      }
      stage = 2;
      return run(g);
    }
    /** First Strike or Ambush against a swarm: the defender picks the Levy unit it strikes (Richard Borg: yes). */
    private boolean strikeFirst(Game g, Piece d, Piece at, String o) {
      if (o.equals("AMBUSH")) seq.fx.add("AMBUSH:" + d.id);
      first = new Strike(seq, d, at, Strike.Type.FIRST_STRIKE);
      stage = 10; g.push(first); return true;
    }
    private Decision pickFirstTarget(Game g, Piece d) {
      stage = 13;
      Decision dd = g.dec(Decision.Kind.SELECT_PIECE, d.side, "prompt.swarmFirst", Msg.p(d));
      for (Piece m : attackers(g)) dd.pieces.add(m.id);
      dd.subject = d.id; return dd;
    }

    /** The defender's choices: stand, First Strike (if in hand), Dragon cards played before the opponent's roll. */
    private List<String> responses(Game g, Piece a, Piece d) {
      List<String> o = new ArrayList<>(); o.add("STAND");
      if (g.mayHold(d.side, Card.FIRST_STRIKE)) o.add("FIRST_STRIKE");   // (hidden hands: while a hidden card may be one)
      for (Dragon x : Dragons.eligible(g, d.side, Dragon.Window.RESPOND)) {
        if (x == Dragon.AMBUSH && g.hands.get(d.side).contains(Card.FIRST_STRIKE) && false) continue;
        o.add(x.name());
      }
      if (Dragons.canChallenge(g, d.side, a, d)) o.add(Dragon.PERSONAL_CHALLENGE.name());
      return o;
    }
    /** As far as the attacker can tell, the defender might answer: a First Strike copy unaccounted for, or a Dragon card. */
    private boolean respondPossible(Game g, Piece a, Piece d) {
      int fs = Card.FIRST_STRIKE.count;
      for (Card c : g.discard) if (c == Card.FIRST_STRIKE) fs--;
      if (!g.option(Game.REACT_SEEN)) for (Card c : g.hands.get(a.side)) if (c == Card.FIRST_STRIKE) fs--;   // (new games: never the attacker's hand)
      if (g.played == Card.FIRST_STRIKE) fs--;
      if (fs > 0) return true;
      if (Dragons.anyPossible(g, d.side, Dragon.Window.RESPOND)) return true;
      Piece la = g.attachedLeader(a), ld = g.attachedLeader(d);
      return la != null && ld != null && Dragons.possible(g, d.side, Dragon.PERSONAL_CHALLENGE);
    }
    private boolean canAdvance(Game g, Piece a, Hex to) {
      if (a.kind.bodyguard()) return false;
      if (g.occupied(to) || !Moves.enterable(g, a, to)) return false;
      if (a.kind.cavalry() && g.board.terrain(to) == Terrain.CASTLE) return false;
      return true;
    }
    private boolean bonusAllowed(Game g, Piece a, boolean legendary) {
      if (a.gone) return false;
      boolean ok = a.kind.cavalry() || (a.kind.infantry() && (g.attachedLeader(a) != null || legendary));
      if (!ok) return false;
      Terrain t = g.board.terrain(a.hex);
      if (t == Terrain.BUILDING || t == Terrain.RAVINE || t == Terrain.CASTLE) return false;   // prohibits combat upon entry
      if ((t == Terrain.FENCE || t == Terrain.PALISADE) && a.kind.cavalry()) return false;
      return true;
    }
    private void advance(Game g, Piece a, Hex to) {
      Piece l = g.attachedLeader(a);
      Hex from = a.hex;
      a.hex = to; if (l != null) l.hex = to;
      g.routed(a, from, Collections.singletonList(to)); g.routed(l, from, Collections.singletonList(to));
      g.log("log.gainsGround", Msg.p(a), from, to);
      Piece lone = g.leaderAt(to);
      if (lone != null && lone != l) g.log("log.leaderAttaches", Msg.p(lone), Msg.p(a));
      Moves.capture(g, a);
    }
  }

  /** A defender battles back if it kept its hex and has blocks left (rule book, Battle Back). */
  static boolean canBattleBack(Game g, Piece d) {
    if (d.gone || d.isLeader()) return false;
    if (d.kind.cavalry() && g.board.terrain(d.hex) == Terrain.CASTLE) return false;
    return true;
  }

  // =============================================================== inspiration

  /** Leaders that could inspire this unit's close combat now (attached leader; adjacent mounted leaders; an adjacent Army Commander). */
  static boolean canInspire(Game g, Seq seq, Piece u) {
    if (u.isLeader() || g.honor.get(u.side) < 1) return false;
    if (g.board.terrain(u.hex) == Terrain.BUILDING) return false;
    List<Piece> by = inspirers(g, u);
    if (by.isEmpty()) return u.is(Piece.MONKS) && !seq.inspired.contains(u.id);   // Monks may inspire themselves
    if (!seq.inspired.contains(u.id)) return true;
    if (seq.inspireN.getOrDefault(u.id, 1) >= 2) return false;
    for (Piece l : by) if (g.scenario.leaderRule(l, "inspire2")) return true;   // scenario Leader (MY08: Kumagai Motonao)
    return false;
  }
  /** The Leaders who could inspire this unit: its attached Leader; adjacent mounted Leaders; an adjacent Army Commander in his tent. */
  static List<Piece> inspirers(Game g, Piece u) {
    List<Piece> l = new ArrayList<>();
    if (g.attachedLeader(u) != null) l.add(g.attachedLeader(u));
    for (Hex n : g.board.neighbours(u.hex)) {
      Piece x = g.leaderAt(n);
      if (x != null && x.side == u.side && (x.mountedLeader() || (x.isCommander() && Moves.inTent(g, x)))) l.add(x);
    }
    return l;
  }

  // =============================================================== a strike: one roll of battle dice

  static final class Strike implements Game.Proc {
    enum Type { RANGED, CLOSE, BONUS, BATTLE_BACK, FIRST_STRIKE }
    final Seq seq; final int att, def; final Type type;
    /** Levy Infantry Swarm: the other Levy units rolling their dice with this close combat (all at the same time). */
    final List<Integer> with = new ArrayList<>();
    int stage, flags, ignored, maxIgnore, hitsDone, hits, honorSyms, swordsRolled; boolean ignoreAll, shockAsked;
    /** Confirmed rolls: the target's side has been shown this roll coming (Ranged Combat, Battle Back, First Strike). */
    boolean seenAsked, seen;
    List<Face> faces;
    Hex defHex;

    Strike(Seq seq, Piece a, Piece d, Type t) { this.seq = seq; att = a.id; def = d.id; type = t; }
    /** The faces that would hit (Click to Roll's preview; the same set as the roll's results, hitting). */
    List<Face> hitFaces(Game g) {
      Piece a = g.piece(att), d = g.piece(def);
      List<Face> r = new ArrayList<>();
      if (d.isLeader()) { r.add(Face.SWORD); return r; }
      if (!d.kind.bodyguard()) for (Face x : Face.values()) if (x.symbol() != null && x.symbol() == d.kind.symbol) r.add(x);
      if (close() || (a.kind.arquebus() && !d.kind.bodyguard())) r.add(Face.SWORD);
      return r;
    }
    boolean close() { return type != Type.RANGED; }

    @Override public Decision run(Game g) {
      Piece a = g.piece(att), d = g.piece(def);
      switch (stage) {
        case 0: {   // before the roll: inspiration and the roller's Dragon cards
          if (a.gone || d.gone) { stage = 9; return null; }
          if (g.confirmRolls() && !seen && type != Type.CLOSE && type != Type.BONUS) {   // Confirmed rolls: the other side sees it coming
            seenAsked = true;
            String key = type == Type.RANGED ? "prompt.seeFire" : type == Type.BATTLE_BACK ? "prompt.seeBattleBack" : "prompt.seeFirstStrike";
            Decision dd = g.dec(Decision.Kind.CHOOSE, d.side, key, Msg.p(a), Msg.p(d), dice(g, a, d));
            dd.options.add("SEEN"); dd.subject = a.id; dd.pieces.add(a.id); if (d.hex != null) dd.hexes.add(d.hex);
            return dd;
          }
          defHex = d.hex;
          stage = 1;
          Decision pre = preRoll(g, a, d);
          if (pre != null) return pre;
          return run(g);
        }
        case 1: {   // the roll
          int n = dice(g, a, d);
          seq.lastDice = n;
          if (n <= 0) { g.log("log.noDice", Msg.p(a)); stage = 9; return null; }
          faces = g.rollDice(n);
          if (close() && a.kind.bodyguard()) {   // Bodyguards re-roll all swords one time for additional results
            int s = 0; for (Face f : faces) if (f == Face.SWORD) s++;
            if (s > 0) { List<Face> more = g.rollDice(s); faces = new ArrayList<>(faces); faces.addAll(more); }
          }
          if (!close() && a.kind.arquebus() && g.turnEffects.contains("FIRE_BY_RANK") && a.ordered && a.side == g.active) {
            int s = 0; for (Face f : faces) if (f == Face.SWORD) s++;
            if (s > 0) { List<Face> more = g.rollDice(s); faces = new ArrayList<>(faces); faces.addAll(more); }
          }
          stage = 2;
          // after the roll: the roller may re-roll (Spirit of Kishijoten), the target may hold (Brave Leader, Shot Proof Armor)
          if (close() && !d.isLeader() && Dragons.offer(g, a.side, Dragon.Window.AFTER_OWN_CLOSE_ROLL, this)) return null;
          return run(g);
        }
        case 2: {
          stage = 3;
          if (!d.isLeader() && d.hex != null) {
            if (close() && Dragons.offer(g, d.side, Dragon.Window.AFTER_OPP_CLOSE_ROLL, this)) return null;
            if (!close() && Dragons.offer(g, d.side, Dragon.Window.AFTER_OPP_RANGED_ROLL, this)) return null;
          }
          return run(g);
        }
        case 3: {
          // Akazonae shock attack (MY03): after a close combat roll (not battle back), swords may become flags
          int sw = 0; for (Face f : faces) if (f == Face.SWORD) sw++;
          if (close() && type != Type.BATTLE_BACK && a.is(Piece.AKAZONAE) && sw > 0 && !d.isLeader() && !shockAsked) {
            shockAsked = true; stage = 4;
            Decision dd = g.dec(Decision.Kind.CHOOSE, a.side, "prompt.shock", Msg.p(a), sw);
            for (int i = 0; i <= sw; i++) dd.options.add("SHOCK" + i);
            dd.subject = a.id; return dd;
          }
          return resolve(g, a, d);
        }
        case 5: {
          if (g.phase == Phase.OVER || d.gone) { stage = 9; return null; }
          if (flags == 0) { stage = 9; return null; }
          if (d.kind.bodyguard()) { stage = 9; if (flags > 0) g.log("log.ignoresAllFlags", Msg.p(d)); return null; }   // Bodyguards ignore all flags
          if (seq.fx.contains("STRIKE_FEAR:" + d.id) && close()) flags *= 2;
          boolean cowards = seq.fx.contains("COWARDS:" + d.id) || g.turnEffects.contains("PANIC:" + d.side);
          ignoreAll = !cowards && (seq.fx.contains("BRAVE:" + d.id) || g.turnEffects.contains("BISHAMON:" + d.side));
          maxIgnore = cowards ? 0 : ignoreAll ? flags : Math.min(flags, Math.min(2, bolster(g, a, d)));
          if (close() && a.is(Piece.NINJA) && seq.inspired.contains(a.id)) maxIgnore = 0;   // an inspired Ninja's flags cannot be ignored
          stage = 6;
          if (maxIgnore > 0) {
            Decision dd = g.dec(Decision.Kind.IGNORE_FLAGS, d.side, "prompt.ignoreFlags", Msg.p(d), flags, maxIgnore);
            dd.max = maxIgnore; dd.subject = d.id;
            dd.freeMax = ignoreAll ? Math.min(maxIgnore, Math.min(flags, Math.min(2, bolster(g, a, d)))) : maxIgnore;   // a Dragon card's "ignore all" is spent: the player's choice
            return dd;
          }
          ignored = 0; stage = 7; return run(g);
        }
        case 7: {
          int accepted = flags - ignored;
          stage = 9;
          if (ignored > 0) g.log("log.ignoresFlags", Msg.p(d), ignored);
          if (accepted <= 0) return null;
          if (g.board.terrain(d.hex) == Terrain.CASTLE) {   // a unit on a castle does not retreat: a hit for each flag not ignored
            g.log("log.castleHolds", Msg.p(d), accepted);
            Piece led = g.attachedLeader(d);
            g.removeBlocks(d, accepted, null);
            if (led != null && d.gone && !led.gone && g.phase != Phase.OVER) g.push(new LeaderRetreat(led.id, true));
            return null;
          }
          g.push(new Retreat(seq, d.id, accepted * d.kind.retreat));
          return null;
        }
        default: return null;
      }
    }
    @Override public boolean accept(Game g, Action a) {
      Piece at = g.piece(att), d = g.piece(def);
      if (stage == 0 && seenAsked && !seen && a.type == Action.Type.RESPOND && "SEEN".equals(a.arg(0))) { seen = true; g.decision = null; return true; }
      if (stage == 1 && (a.type == Action.Type.RESPOND || a.type == Action.Type.INSPIRE)) {   // the pre-roll decision
        String o = a.type == Action.Type.INSPIRE ? "INSPIRE" : a.arg(0);
        if ("ROLL".equals(o)) return true;
        Decision pre = preRoll(g, at, d);
        if (pre == null || !pre.options.contains(o)) return false;
        if ("INSPIRE".equals(o)) {
          Piece swarmLead = at; at = toInspire(g, at, d); if (at == null) at = swarmLead;
          inspire(g, seq, at);
        } else Dragons.playBeforeRoll(g, at.side, Dragon.valueOf(o), seq, at, d);
        stage = 0; g.decision = null;   // offer again (another card, inspiration) until ROLL
        return true;
      }
      if (stage == 4 && a.type == Action.Type.RESPOND && a.arg(0) != null && a.arg(0).startsWith("SHOCK")) {
        int k = Integer.parseInt(a.arg(0).substring(5)), sw = 0;
        for (Face f : faces) if (f == Face.SWORD) sw++;
        if (k < 0 || k > sw) return false;
        if (k > 0) {
          List<Face> nf = new ArrayList<>(faces);
          for (int i = 0; i < nf.size() && k > 0; i++) if (nf.get(i) == Face.SWORD) { nf.set(i, Face.FLAG); k--; }
          faces = nf; g.log("log.shock", Msg.p(at), Integer.parseInt(a.arg(0).substring(5)));
        }
        stage = 3; g.decision = null; return true;
      }
      if (stage == 6 && a.type == Action.Type.IGNORE_FLAGS) {
        int n = a.intArg(0);
        if (n < 0 || n > maxIgnore) return false;
        ignored = n; stage = 7; return true;
      }
      return false;
    }
    /** A unit inspired for this combat: 1 token spent, its dice added (2 with an "inspireplus" Leader). */
    static void inspire(Game g, Seq seq, Piece at) {
      g.spendHonor(at.side, 1); if (!seq.inspired.add(at.id)) seq.inspireN.merge(at.id, 1, Integer::sum); else seq.inspireN.put(at.id, 1);
      boolean plus = false; for (Piece l : inspirers(g, at)) if (g.scenario.leaderRule(l, "inspireplus")) plus = true;
      seq.inspireDice.merge(at.id, plus ? 2 : 1, Integer::sum);
      g.log("log.inspires", Msg.p(at));
    }
    /** The roller's pre-roll choices (close combat: inspire; Dragon cards before the roll); null if there is no choice. */
    Decision preRoll(Game g, Piece a, Piece d) {
      List<String> o = new ArrayList<>();
      if (close() && !d.isLeader() && toInspire(g, a, d) != null) o.add("INSPIRE");
      if (close() && !d.isLeader()) for (Dragon x : Dragons.eligibleBeforeRoll(g, a.side, seq, a, d, type)) o.add(x.name());
      if (!close() && !d.isLeader()) for (Dragon x : Dragons.eligibleBeforeRoll(g, a.side, seq, a, d, type)) o.add(x.name());
      if (o.isEmpty() && !g.confirmRolls()) return null;   // Confirmed rolls: the roller always presses Roll
      o.add(0, "ROLL");
      Decision dd = g.dec(Decision.Kind.PREROLL, a.side, "prompt.preRoll", Msg.p(a), Msg.p(d), dice(g, a, d));
      dd.options.addAll(o); dd.subject = a.id;
      dd.dice = dice(g, a, d);
      dd.bonusDice = close() && seq.inspired.contains(a.id) ? seq.inspireDice.getOrDefault(a.id, 1) : 0;
      if (close()) for (Piece m : swarmers(g, d)) if (seq.inspired.contains(m.id)) dd.bonusDice += seq.inspireDice.getOrDefault(m.id, 1);
      Piece ti = close() && !d.isLeader() ? toInspire(g, a, d) : null;
      boolean plus = false; for (Piece l : inspirers(g, ti == null ? a : ti)) if (g.scenario.leaderRule(l, "inspireplus")) plus = true;
      dd.inspireGain = plus ? 2 : 1;
      return dd;
    }

    /** Apply the roll: hits, H&F, leader casualty checks; then flags. */
    private Decision resolve(Game g, Piece a, Piece d) {
      stage = 9;
      int swordIgnore = !d.isLeader() && close() ? swordIgnores(a, d) : 0;
      int symbolHits = 0, swordHits = 0, honor = 0; flags = 0; boolean leaderHit = false;
      for (Face f : faces) {
        if (d.isLeader()) { if (f == Face.SWORD) leaderHit = true; continue; }   // any sword hits a lone leader (bows too)
        if (f.symbol() != null) { if (!d.kind.bodyguard() && f.symbol() == d.kind.symbol) symbolHits++; }
        else if (f == Face.SWORD) {
          if (close()) { if (swordIgnore > 0) { swordIgnore--; continue; } swordHits++; }
          else if (a.kind.arquebus() && !d.kind.bodyguard()) swordHits++;
        } else if (f == Face.FLAG) flags++;
        else if (f == Face.HONOR) honor++;
      }
      Game.Roll r = g.showRoll(a.side, Msg.of(rollTitle(), Msg.p(a), Msg.p(d)), faces, d.id);
      // results: the faces that could hit this target, as the rules decide here (the target's symbol, except a
      // Bodyguard; swords in close combat, and at range for an arquebus; any sword against a lone leader)
      EnumSet<Face> could = EnumSet.noneOf(Face.class);
      if (d.isLeader()) could.add(Face.SWORD);
      else {
        if (!d.kind.bodyguard()) for (Face x : Face.values()) if (x.symbol() != null && x.symbol() == d.kind.symbol) could.add(x);
        if (close() || (a.kind.arquebus() && !d.kind.bodyguard())) could.add(Face.SWORD);
      }
      if (d.isLeader()) {
        r.hitting(could, leaderHit ? 1 : 0, 0);
        g.log("log.rollLeader", Msg.p(a), Msg.dice(faces), Msg.p(d));
        if (leaderHit) { r.result = Msg.of("result.leaderHit"); g.eliminate(d, null); return null; }
        r.result = Msg.of("result.leaderMissed");
        g.push(new LeaderRetreat(d.id, true)); return null;
      }
      int hits = symbolHits + swordHits;
      if (seq.fx.contains("SHOT_PROOF:" + d.id) && !close()) { if (hits > 0) g.log("log.shotProof", Msg.p(d)); hits = 0; }
      r.result = Msg.of("result.hits", hits, flags);
      r.hitting(could, hits, flags);
      g.log("log.roll", Msg.p(a), Msg.dice(faces), hits, flags);
      // Honor & Fortune collected for the honor symbols rolled
      int gain = 0;
      if (close()) {
        gain = honor;
        if (seq.inspired.contains(a.id) && gain > 0) gain--;
        for (Piece m : swarmers(g, d)) if (seq.inspired.contains(m.id) && gain > 0) gain--;   // each inspired Levy of a swarm
        if (a.kind.cavalry() && a.kind.samurai() && (d.kind.symbol == Symbol.TRIANGLE || d.kind.symbol == Symbol.CIRCLE)) gain = 0;
        if (d.kind == Kind.LI) gain = 0;
      } else if (a.kind.bow()) gain = honor;
      // Oni-Genba's Rampage (scenario Leader "rampage", MY04–MY06): no tokens; a flag a token symbol on every adjacent
      // enemy unit, after this strike (not in battle back)
      if (close() && type != Type.BATTLE_BACK && honor > 0 && g.scenario.leaderRule(g.attachedLeader(a), "rampage")) {
        gain = 0;
        List<Integer> around = new ArrayList<>();
        for (Hex h : g.board.neighbours(a.hex)) { Piece u = g.unitAt(h); if (u != null && u.side != a.side) around.add(u.id); }
        if (!around.isEmpty()) {
          g.log("log.rampage", Msg.p(a), honor);
          Game.Proc me = g.procs.pop(); g.push(new Rampage(a.id, honor, around)); g.push(me);   // runs when this strike is done
        }
      }
      Piece led = g.attachedLeader(d);
      int lost = g.removeBlocks(d, hits, null);
      hitsDone = lost;
      if (seq.fx.contains("HEAD:" + a.id) && lost > 0) gain += 2 * lost;
      if (gain > 0) g.gainHonor(a.side, gain);
      if (d.gone && !a.isLeader() && (a.kind.noDachi() || d.kind.noDachi())) g.transferHonor(d.side, a.side, 2);   // No-Dachi
      if (g.phase == Phase.OVER) return null;
      if (d.kind.bodyguard()) {   // the Army Commander's check (2 dice) when Bodyguard blocks are lost
        if (lost > 0 && led != null) { leaderCheck(g, seq, led, d.gone, true); }
        return null;   // Bodyguards ignore all flags and never retreat
      }
      if (d.gone) { if (led != null) leaderCheck(g, seq, led, true, !close()); return null; }
      stage = 5;
      if (lost > 0 && led != null) { int before = g.procs.size(); leaderCheck(g, seq, led, false, !close()); if (g.procs.size() > before) return null; }
      return run(g);
    }

    private String rollTitle() {
      switch (type) {
        case RANGED: return "roll.ranged"; case BATTLE_BACK: return "roll.battleBack"; case FIRST_STRIKE: return "roll.firstStrike";
        case BONUS: return "roll.bonus"; default: return "roll.close";
      }
    }

    /** Battle dice for this strike (Reference Card, Terrain Effects Chart; card and Dragon bonuses after the terrain maximum). */
    int dice(Game g, Piece a, Piece d) {
      int n = diceOf(g, a, d);
      for (Piece m : swarmers(g, d)) n += Math.max(0, diceOf(g, m, d));
      return n;
    }
    /** The swarm's other units still next to the target (each rolls its own dice: terrain, inspiration). */
    List<Piece> swarmers(Game g, Piece d) {
      List<Piece> l = new ArrayList<>();
      if (!close() || d.hex == null) return l;
      for (int id : with) { Piece m = g.piece(id); if (!m.gone && m.hex != null && Board.distance(m.hex, d.hex) == 1) l.add(m); }
      return l;
    }
    /** The swarm unit (the lead first) the next Inspire goes to, or null. */
    Piece toInspire(Game g, Piece a, Piece d) {
      if (canInspire(g, seq, a) && !seq.inspired.contains(a.id)) return a;
      for (Piece m : swarmers(g, d)) if (canInspire(g, seq, m) && !seq.inspired.contains(m.id)) return m;
      return canInspire(g, seq, a) ? a : null;
    }
    int diceOf(Game g, Piece a, Piece d) {
      Terrain ta = g.board.terrain(a.hex), td = exposed(g, d) ? Terrain.CLEAR : g.board.terrain(d.hex);
      Kind k = a.kind;
      int n;
      if (!close()) {
        if (k.arquebus()) n = a.moved > 0 ? 0 : Board.distance(a.hex, d.hex) >= 4 ? 1 : 2;
        else n = a.moved > 0 ? k.moved : k.hold;
      } else n = k.bodyguard() ? a.blocks : k.cc;
      if (seq.fx.contains("REVENGE:" + a.id)) n = seq.lastDice;
      int cap = 99;
      boolean cav = k.cavalry();
      if (close()) {
        switch (ta) {   // battle out
          case FOREST: case FORD: case FENCE: case PALISADE: cap = Math.min(cap, 2); break;
          case HILL: cap = Math.min(cap, 3); break;
          case BUILDING: cap = Math.min(cap, cav ? 1 : 2); break;
          case FIELD: if (cav) cap = Math.min(cap, 2); break;
          case RAVINE: cap = Math.min(cap, 1); break;
          case CASTLE: cap = Math.min(cap, cav ? 0 : 3); break;
          default: break;
        }
        switch (td) {   // battle into
          case FOREST: case FORD: case BUILDING: case FENCE: case PALISADE: cap = Math.min(cap, 2); break;
          case HILL: if (ta != Terrain.HILL) cap = Math.min(cap, 2); break;
          case FIELD: if (cav) cap = Math.min(cap, 2); break;
          case RAVINE: cap = Math.min(cap, cav ? 1 : 2); break;
          case CASTLE: cap = Math.min(cap, cav ? 0 : 2); break;
          default: break;
        }
      } else {
        switch (ta) {   // ranged out
          case FOREST: case FENCE: case PALISADE: cap = Math.min(cap, 2); break;
          case FORD: case BUILDING: case RAVINE: cap = Math.min(cap, 1); break;
          case CASTLE: cap = Math.min(cap, cav ? 0 : 3); break;
          case FIELD: if (cav && g.option(Game.CAV_FIELD_RANGED)) cap = Math.min(cap, 2); break;   // cavalry "battles" from a field with at most 2
          default: break;
        }
        switch (td) {   // ranged into
          case FOREST: case BUILDING: case RAVINE: case CASTLE: cap = Math.min(cap, 1); break;
          case FORD: case FENCE: case PALISADE: cap = Math.min(cap, 2); break;
          case FIELD: if (cav && g.option(Game.CAV_FIELD_RANGED)) cap = Math.min(cap, 2); break;
          default: break;
        }
      }
      n = Math.min(n, cap);
      if (n <= 0 && cap == 0) return 0;
      // bonuses add to the terrain maximum
      boolean ownTurn = a.side == g.active && (type == Type.CLOSE || type == Type.BONUS || type == Type.RANGED);
      if (ownTurn && a.ordered && !g.oneUnitChoice) {
        if (g.effective == Card.CAVALRY_CHARGE && close() && cav) n += 1;
        n += a.extraDice;   // Shogun
      }
      if (ownTurn && a.ordered) {
        if (close() && k == Kind.ASP && a.special == null && g.turnEffects.contains("ASHIGARU_ATTACK")) n += 1;
        if (!close() && k.bow() && g.turnEffects.contains("FIRE_ARROWS")) n += 1;
        if (!close() && k.arquebus() && g.turnEffects.contains("FIRE_BY_RANK")) n += 1;
      }
      if (close() && seq.inspired.contains(a.id)) n += seq.inspireDice.getOrDefault(a.id, 1);
      if (close() && seq.fx.contains("DESPERATE:" + a.id)) n += 2;
      if (type == Type.FIRST_STRIKE && seq.fx.contains("AMBUSH:" + a.id)) n += 1;
      if (close() && seq.fx.contains("AIKIDO:" + a.id)) n = Math.min(n, 2);
      return n;
    }

    private int swordIgnores(Piece a, Piece d) { return d.isLeader() ? 0 : Types.swordIgnores(a.kind, d.kind); }

    /** Flags the target may ignore (rule book, Bolster Morale; at most 2). */
    private int bolster(Game g, Piece a, Piece d) { return bolsterAgainst(g, a, d); }
  }

  // =============================================================== leader casualty checks

  /**
   * Attached leader: close combat 1 die (a sword), ranged combat 2 dice (2 swords); his unit eliminated: 1 die (a sword),
   * then he retreats or commits seppuku. The Army Commander: 2 dice when Bodyguard blocks are lost.
   */
  static void leaderCheck(Game g, Seq seq, Piece l, boolean unitEliminated, boolean twoDice) {
    if (l == null || l.gone || g.phase == Phase.OVER) return;
    if (seq != null && !seq.checked.add(l.id)) { if (unitEliminated) g.push(new LeaderRetreat(l.id, true)); return; }
    g.push(new LeaderCheck(l.id, unitEliminated, twoDice));
  }
  /** A leader casualty check waits for its roll, made by the other side (by a button or a click on the leader). */
  static final class LeaderCheck implements Game.Proc {
    final int leader; final boolean unitEliminated, twoDice; boolean asked;
    LeaderCheck(int leader, boolean unitEliminated, boolean twoDice) { this.leader = leader; this.unitEliminated = unitEliminated; this.twoDice = twoDice; }
    @Override public Decision run(Game g) {
      Piece l = g.piece(leader);
      if (asked || l.gone) return null;
      Decision d = g.dec(Decision.Kind.LEADER_CHECK, l.side.other(), twoDice ? "prompt.leaderCheck2" : "prompt.leaderCheck1", Msg.p(l));
      d.subject = l.id; d.pieces.add(l.id);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.ROLL) return false;
      asked = true;
      rollLeaderCheck(g, g.piece(leader), unitEliminated, twoDice);
      return true;
    }
  }
  static void rollLeaderCheck(Game g, Piece l, boolean unitEliminated, boolean twoDice) {
    boolean commander = l.isCommander();
    List<Face> f = g.rollDice(twoDice ? 2 : 1);
    int swords = 0; for (Face x : f) if (x == Face.SWORD) swords++;
    boolean hit = twoDice ? swords >= 2 : swords >= 1;
    Game.Roll r = g.showRoll(l.side.other(), Msg.of("roll.leaderCheck", Msg.p(l)), f, l.id);
    r.result = Msg.of(hit ? "result.leaderHit" : "result.leaderMissed");
    r.hitting(EnumSet.of(Face.SWORD), hit ? 1 : 0, 0);
    g.log("log.leaderCheck", Msg.p(l), Msg.dice(f));
    if (hit) {
      g.eliminate(l, null);   // an Army Commander killed: any remaining Bodyguard blocks stay in the tent (C&C.net FAQ, RB)
      return;
    }
    if (g.phase == Phase.OVER) return;
    if (unitEliminated) {
      if (commander) { l.leaderKind = LeaderKind.FOOT; g.log("log.commanderAlone", Msg.p(l)); }
      g.push(new LeaderRetreat(l.id, true));
    }
  }

  // =============================================================== retreat

  /** A unit retreats hex by hex toward its own side; unfulfilled hexes cost a block each; then the H&F cost is paid. */
  /** Oni-Genba's Rampage: n flags on each listed enemy unit, in the order their owner chooses. */
  static final class Rampage implements Game.Proc {
    final int att, flags; final List<Integer> left; int current, maxIgnore, chosen;
    Rampage(int att, int flags, List<Integer> units) { this.att = att; this.flags = flags; left = new ArrayList<>(units); }
    @Override public Decision run(Game g) {
      while (true) {
        if (g.phase == Phase.OVER) return null;
        left.removeIf(id -> g.piece(id).gone || g.piece(id).hex == null);
        int next;
        if (chosen != 0 && left.contains(chosen)) { next = chosen; chosen = 0; }
        else {
          chosen = 0;
          if (left.isEmpty()) return null;
          if (left.size() > 1) {   // the owner chooses the order
            Decision d = g.dec(Decision.Kind.SELECT_PIECE, g.piece(left.get(0)).side, "prompt.rampageOrder", flags);
            d.pieces.addAll(left); return d;
          }
          next = left.get(0);
        }
        left.remove((Integer) next);
        Piece d = g.piece(next), a = g.piece(att);
        if (d.kind.bodyguard()) { g.log("log.ignoresAllFlags", Msg.p(d)); continue; }
        maxIgnore = Math.min(flags, Math.min(2, bolsterAgainst(g, a, d)));
        if (maxIgnore > 0) {
          current = next;
          Decision dd = g.dec(Decision.Kind.IGNORE_FLAGS, d.side, "prompt.ignoreFlags", Msg.p(d), flags, maxIgnore);
          dd.max = maxIgnore; dd.subject = d.id; return dd;
        }
        int before = g.procs.size();
        apply(g, d, flags);
        if (g.procs.size() > before) return null;   // its retreat first; then the next unit
      }
    }
    private void apply(Game g, Piece d, int accepted) {
      if (accepted <= 0) return;
      if (g.board.terrain(d.hex) == Terrain.CASTLE) { g.log("log.castleHolds", Msg.p(d), accepted); g.removeBlocks(d, accepted, null); return; }
      g.push(new Retreat(null, d.id, accepted * d.kind.retreat));
    }
    @Override public boolean accept(Game g, Action a) {
      if (current == 0 && a.type == Action.Type.SELECT_PIECE && left.contains(a.intArg(0))) { chosen = a.intArg(0); g.decision = null; return true; }
      if (current != 0 && a.type == Action.Type.IGNORE_FLAGS) {
        int n = a.intArg(0); if (n < 0 || n > maxIgnore) return false;
        Piece d = g.piece(current); current = 0; g.decision = null;
        if (n > 0) g.log("log.ignoresFlags", Msg.p(d), n);
        apply(g, d, flags - n); return true;
      }
      return false;
    }
  }
  /** Flags a unit may ignore when attacked by a (the Strike's rule, for flags from outside a strike). */
  static int bolsterAgainst(Game g, Piece a, Piece d) {
    int n = 0;
    if (g.attachedLeader(d) != null) n++;
    if (d.kind.symbol == Symbol.SQUARE || d.is(Piece.MONKS)) n++;   // Monks may ignore 1 flag
    int sup = 0;
    for (Hex h : g.board.neighbours(d.hex)) { Piece u = g.unitAt(h), l = g.leaderAt(h); if ((u != null && u.side == d.side) || (u == null && l != null && l.side == d.side)) sup++; }
    if (sup >= 2) n++;
    Terrain t = exposed(g, d) ? Terrain.CLEAR : g.board.terrain(d.hex);   // next to an enemy Ninja: no terrain help
    if (t == Terrain.BRIDGE) n++;
    if (t == Terrain.FENCE && d.kind.infantry() && a.kind.cavalry()) n++;
    if (t == Terrain.PALISADE && d.kind.infantry()) n++;
    if (t == Terrain.CASTLE && d.kind.infantry()) n++;
    return n;
  }
  /** A unit next to an enemy Ninja Trooper unit loses all terrain protection (MY10). */
  static boolean exposed(Game g, Piece d) {
    if (d.hex == null) return false;
    for (Hex h : g.board.neighbours(d.hex)) { Piece u = g.unitAt(h); if (u != null && u.side != d.side && u.is(Piece.NINJA)) return true; }
    return false;
  }

  static final class Retreat implements Game.Proc {
    final Seq seq; final int unit; int left, done, ninjaFlags; boolean started, paid, withLeader;
    Retreat(Seq seq, int unit, int hexes) { this.seq = seq; this.unit = unit; left = hexes; }
    @Override public Decision run(Game g) {
      Piece u = g.piece(unit);
      if (!started && u.is(Piece.NINJA) && ninjaFlags == 0 && left > 0) {   // Ninja Troopers retreat 1-3 hexes a flag (MY10)
        ninjaFlags = left / Math.max(1, u.kind.retreat);
        Decision d = g.dec(Decision.Kind.CHOOSE, u.side, "prompt.ninjaRetreat", Msg.p(u), ninjaFlags);
        for (int i = ninjaFlags; i <= 3 * ninjaFlags; i++) d.options.add("NRET" + i);
        d.subject = u.id; return d;
      }
      if (!started) { started = true; withLeader = g.attachedLeader(u) != null; g.log("log.mustRetreat", Msg.p(u), left); }
      while (left > 0 && !u.gone && g.phase != Phase.OVER) {
        List<Hex> opts = bestSteps(g, u, u.hex, left);
        if (opts.isEmpty()) {
          Piece l = g.attachedLeader(u);
          g.log("log.retreatBlocked", Msg.p(u), left);
          int lost = g.removeBlocks(u, left, null);
          left = 0;
          if (g.phase == Phase.OVER) return null;
          if (l != null && u.gone && !l.gone) g.push(new LeaderRetreat(l.id, true));   // no casualty check for these losses
          break;
        }
        if (opts.size() > 1) {
          Decision d = g.dec(Decision.Kind.RETREAT, u.side, "prompt.retreat", Msg.p(u), left);
          d.hexes.addAll(opts); d.subject = u.id;
          return d;
        }
        step(g, u, opts.get(0));
      }
      if (!paid) { paid = true; if (done > 0 && g.phase != Phase.OVER) Honor.payRetreat(g, u, ninjaFlags > 0 ? Math.min(done, ninjaFlags) : done, withLeader); }   // a Ninja pays 1 a flag
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (!started && ninjaFlags > 0 && a.type == Action.Type.RESPOND && a.arg(0) != null && a.arg(0).startsWith("NRET")) {
        int n = Integer.parseInt(a.arg(0).substring(4));
        if (n < ninjaFlags || n > 3 * ninjaFlags) return false;
        left = n; g.decision = null; return true;
      }
      if (a.type != Action.Type.RETREAT) return false;
      Piece u = g.piece(unit);
      Hex h = Board.parse(a.arg(0));
      if (!bestSteps(g, u, u.hex, left).contains(h)) return false;
      step(g, u, h);
      return true;
    }
    private void step(Game g, Piece u, Hex h) {
      Piece l = g.attachedLeader(u), lone = g.leaderAt(h);
      Hex from = u.hex;
      u.hex = h; if (l != null) l.hex = h;
      g.routed(u, from, Collections.singletonList(h)); g.routed(l, from, Collections.singletonList(h));
      left--; done++;
      g.log("log.retreats", Msg.p(u), from, h);
      if (lone != null && lone != l) { g.log("log.leaderAttachesStop", Msg.p(lone), Msg.p(u)); left = 0; }
    }
  }
  /** Hexes a retreating unit may step to from h: one row nearer its own side, empty or a lone friendly leader it may join. */
  static List<Hex> retreatSteps(Game g, Piece u, Hex h) {
    List<Hex> l = new ArrayList<>();
    Piece led = g.attachedLeader(u);
    for (Hex n : g.board.rearNeighbours(h, u.side)) {
      if (!Moves.enterable(g, u, n) || g.unitAt(n) != null) continue;
      Piece ld = g.leaderAt(n);
      if (ld != null && (ld.side != u.side || led != null || !Moves.canJoin(u, ld))) continue;
      l.add(n);
    }
    return l;
  }
  /** Retreat steps that fulfil as much of the retreat as possible (a path without losses must be taken when there is one). */
  static List<Hex> bestSteps(Game g, Piece u, Hex from, int left) {
    List<Hex> steps = retreatSteps(g, u, from);
    int best = -1; List<Hex> out = new ArrayList<>();
    for (Hex h : steps) {
      int v = reach(g, u, h, left - 1) + 1;
      if (v > best) { best = v; out.clear(); }
      if (v == best) out.add(h);
    }
    return out;
  }
  private static int reach(Game g, Piece u, Hex h, int left) {
    if (left <= 0) return 0;
    Piece l = g.leaderAt(h); if (l != null && l.side == u.side && l != g.attachedLeader(u)) return left;
    int best = 0;
    for (Hex n : retreatSteps(g, u, h)) best = Math.max(best, 1 + reach(g, u, n, left - 1));
    return best;
  }

  // =============================================================== lone leaders: retreat or seppuku

  /** A lone leader retreats 1, 2 or 3 hexes toward his own side (3 H&F), or commits seppuku. */
  static final class LeaderRetreat implements Game.Proc {
    final int leader; final boolean afterCombat; boolean done;
    LeaderRetreat(int leader, boolean afterCombat) { this.leader = leader; this.afterCombat = afterCombat; }
    @Override public Decision run(Game g) {
      Piece l = g.piece(leader);
      if (done || l.gone || l.hex == null) return null;
      Map<Hex, Integer> dests = dests(g, l);
      if (dests.isEmpty() || g.board.isBaseline(l.hex, l.side)) { done = true; g.log("log.mustSeppuku", Msg.p(l)); seppuku(g, l); return null; }
      Decision d = g.dec(Decision.Kind.LEADER_RETREAT, l.side, "prompt.leaderRetreat", Msg.p(l));
      d.hexes.addAll(dests.keySet()); d.options.add("SEPPUKU"); d.subject = l.id;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.LEADER_RETREAT) return false;
      Piece l = g.piece(leader);
      if ("SEPPUKU".equals(a.arg(0))) { done = true; seppuku(g, l); return true; }
      Hex h = Board.parse(a.arg(0));
      Map<Hex, Integer> dests = dests(g, l);
      if (!dests.containsKey(h)) return false;
      done = true;
      Hex from = l.hex;
      Map<Hex, Hex> prev = new HashMap<>(); dests(g, l, prev); LinkedList<Hex> way = new LinkedList<>();   // the way back, hex by hex
      for (Hex x = h; x != null && !x.equals(from); x = prev.get(x)) way.addFirst(x);
      l.hex = h;
      g.routed(l, from, way);
      g.log("log.leaderRetreats", Msg.p(l), from, h);
      Piece u = g.unitAt(h);
      if (u != null) g.log("log.leaderAttaches", Msg.p(l), Msg.p(u));
      Honor.payRetreat(g, l, 1, false);
      return true;
    }
    /** Destinations 1-3 hexes back: through friendly units and leaders, never through enemies; not onto another leader. */
    static Map<Hex, Integer> dests(Game g, Piece l) { return dests(g, l, null); }
    /** prev (when given) gets each hex's hex before it on the way back. */
    static Map<Hex, Integer> dests(Game g, Piece l, Map<Hex, Hex> prev) {
      Map<Hex, Integer> out = new LinkedHashMap<>();
      Deque<Hex> q = new ArrayDeque<>(); Map<Hex, Integer> dist = new HashMap<>();
      q.add(l.hex); dist.put(l.hex, 0);
      while (!q.isEmpty()) {
        Hex h = q.poll(); int d = dist.get(h);
        if (d >= 3) continue;
        for (Hex n : g.board.rearNeighbours(h, l.side)) {
          if (dist.containsKey(n) || g.board.impassable(n)) continue;
          Piece u = g.unitAt(n), ld = g.leaderAt(n);
          if ((u != null && u.side != l.side) || (ld != null && ld.side != l.side)) continue;
          dist.put(n, d + 1); q.add(n); if (prev != null) prev.put(n, h);
          if (ld == null && (u == null || (g.attachedLeader(u) == null && Moves.leaderMayJoin(l, u)))) out.put(n, d + 1);
        }
      }
      return out;
    }
  }
  /** Seppuku: the leader is removed; his side gains 5 H&F and loses a Command card at random; the opponent draws a Dragon card. */
  static void seppuku(Game g, Piece l) {
    Side s = l.side;
    g.removeNoBanner(l, "log.seppuku");
    g.gainHonor(s, 5);
    g.discardRandomCommand(s);
    Dragon d = g.drawDragon(s.other());
    if (d != null) { g.dragonHands.get(s.other()).add(d); g.log("log.drawsDragon", s.other()); }
  }
}
