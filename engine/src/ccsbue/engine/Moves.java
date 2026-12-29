// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Msg;
import ccsbue.engine.Board.*;
import ccsbue.engine.Game.Phase;
import ccsbue.engine.Types.*;
import java.util.*;

/** Movement (rule book Phase 3, Battlefield Terrain). Each ordered unit or leader makes one move, chosen by its destination. */
final class Moves {
  private Moves() {}

  static void begin(Game g) {
    g.phase = Phase.MOVE;
    decision(g);
  }

  static void decision(Game g) {
    g.decision = g.dec(Decision.Kind.MOVE, g.active, "prompt.move", g.active);
    for (Piece p : g.pieces) if (!p.gone && p.side == g.active && canMove(g, p) && (!destinations(g, p).isEmpty() || canExit(g, p))) g.decision.pieces.add(p.id);
    // Katchu Keiba Victor / Spirit of Haya-Ji may be played during movement (on an ordered unit not yet moved)
    if (!Dragons.movementCards(g).isEmpty()) g.decision.options.addAll(Dragons.movementCards(g));
    // nothing (more) to move: on at once only if nothing has moved yet; after a move the player ends the phase (Done)
    if (g.decision.pieces.isEmpty() && !anyMoved(g) && g.decision.options.isEmpty()) done(g);
  }
  static boolean anyMoved(Game g) {
    for (Piece p : g.pieces) if (p.side == g.active && p.moveDone) return true;
    return false;
  }

  static void done(Game g) { Combat.begin(g); }

  /** Ordered and still free to move (an attached leader moves with his unit; a leader ordered to split moves alone). */
  static boolean canMove(Game g, Piece p) {
    if (p.gone || p.side != g.active || p.moveDone || p.leaderJoined) return false;
    if (g.effective == Card.HOLD_AND_SHOOT && !g.oneUnitChoice && !p.efficient) return false;   // units may not move before or after firing
    if (p.isLeader()) {
      if (p.isCommander() && inTent(g, p)) return false;
      return (p.ordered && (p.hex == null || g.isLoneLeader(p))) || p.detached;
    }
    if (p.kind.bodyguard()) return false;
    return p.ordered;
  }
  /** An Army Commander still in his command tent with Bodyguard blocks. */
  static boolean inTent(Game g, Piece l) {
    Piece u = g.unitAt(l.hex);
    return u != null && u.kind.bodyguard() && u.side == l.side;
  }

  /** Movement allowance for this move. */
  static int allowance(Game g, Piece p) {
    if (p.isLeader()) return p.leaderKind == LeaderKind.COMMANDER ? LeaderKind.FOOT.move : p.leaderKind.move;
    Card c = g.effective; Kind k = p.kind;
    int m = k.move;
    if (!g.oneUnitChoice && !p.efficient) {
      if (c == Card.SERPENT_COMMAND) m = 1;
      if (c == Card.CAVALRY_CHARGE && k.cavalry() && k.symbol == Symbol.SQUARE) m = 3;
      if (c == Card.INFANTRY_ONSLAUGHT && k.infantry() && (k.symbol == Symbol.SQUARE || k.symbol == Symbol.TRIANGLE)) m = Math.max(m, 2);
    }
    if (k.infantry() && k.samurai() && g.scenario.leaderRule(g.attachedLeader(p), "move2")) m = Math.max(m, 2);
    if (p.is(Piece.MONKS)) m = Math.min(m, 1);   // Monks: 1 hex and may battle (MY02)   // scenario Leader (MY08: Aiou Mototsuna)
    if (g.turnEffects.contains("WIND") && k.infantry() && !p.efficient) m++;
    return m + p.extraMove;
  }
  /** Hexes a unit may move and still battle. */
  static int battleAllowance(Game g, Piece p) {
    Card c = g.effective; Kind k = p.kind;
    int b = k.moveBattle;
    if (!g.oneUnitChoice && !p.efficient) {
      if (c == Card.CAVALRY_CHARGE && k.cavalry() && k.symbol == Symbol.SQUARE) b = 3;
      if (c == Card.INFANTRY_ONSLAUGHT && k.infantry() && (k.symbol == Symbol.SQUARE || k.symbol == Symbol.TRIANGLE)) b = 2;
    }
    if (g.turnEffects.contains("WIND") && k.infantry() && !p.efficient) b++;   // Move as the Wind: one more hex and still battle (FAQ: ASp move 2 and battle)
    return b + p.extraMove;
  }

  /** Movement stops on entering this hex. */
  static boolean stops(Game g, Piece p, Hex h) {
    switch (g.board.terrain(h)) {
      case FOREST: case FORD: case BUILDING: case FIELD: case RAVINE: case FENCE: case PALISADE: case CASTLE: return true;
      case TENT: return true;   // an unoccupied command tent: stop
      default: return false;
    }
  }
  static boolean enterable(Game g, Piece p, Hex h) {
    return g.board.onBoard(h) && !g.board.impassable(h);
  }
  /** A unit may join a lone friendly leader here: infantry any leader, cavalry only a mounted leader. */
  static boolean canJoin(Piece unit, Piece leader) {
    if (leader == null || leader.side != unit.side || unit.kind.bodyguard()) return false;
    return unit.kind.infantry() || leader.mountedLeader();
  }
  /** A leader may end his move in this friendly unit's hex (it has no leader): foot leaders join infantry only. */
  static boolean leaderMayJoin(Piece leader, Piece unit) {
    if (unit == null || unit.side != leader.side || unit.kind.bodyguard()) return false;
    return unit.kind.infantry() || leader.mountedLeader();
  }

  /** Legal destinations, with the number of hexes moved to reach each. */
  static Map<Hex, Integer> destinations(Game g, Piece p) { return destinations(g, p, null); }
  /** The legal way to {@code to}, hex by hex from where p stands (the search the move itself makes), or null. */
  static List<Hex> route(Game g, Piece p, Hex to) {
    Map<Hex, Hex> prev = new HashMap<>();
    if (!destinations(g, p, prev).containsKey(to)) return null;
    LinkedList<Hex> way = new LinkedList<>();
    for (Hex h = to; h != null; h = prev.get(h)) { way.addFirst(h); if (h.equals(p.hex)) break; }
    return way.getFirst().equals(p.hex) ? way : null;
  }
  /** prev (when given) gets each hex's hex before it on a shortest legal way. */
  static Map<Hex, Integer> destinations(Game g, Piece p, Map<Hex, Hex> prev) {
    Map<Hex, Integer> out = new LinkedHashMap<>();
    int max = allowance(g, p);
    if (max <= 0) return out;
    boolean leader = p.isLeader(), through = p.through;
    Piece myLeader = leader ? null : g.attachedLeader(p);
    if (myLeader != null && myLeader.detached && g.option(Game.LEADER_SPLIT)) myLeader = null;   // he stays behind
    Map<Hex, Integer> dist = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>();
    dist.put(p.hex, 0); q.add(p.hex);
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (d >= max) continue;
      if (d > 0 && stops(g, p, h) && !through) continue;
      for (Hex n : g.board.neighbours(h)) {
        if (dist.containsKey(n) || !enterable(g, p, n)) continue;
        if (prev != null) prev.put(n, h);   // (kept only for hexes reached: see below)
        Piece u = g.unitAt(n), l = g.leaderAt(n);
        if (leader) {
          if (u != null && u.side != p.side) continue;
          if (u == null && l != null && l.side != p.side) continue;
          dist.put(n, d + 1);
          boolean end = (l == null || l == p) && (u == null || leaderMayJoin(p, u));
          if (end) out.put(n, d + 1);
          q.add(n);   // leaders move through friendly units and leaders
          continue;
        }
        if (u != null || (l != null && l.side != p.side)) {
          if (through && d + 1 < max) { dist.put(n, d + 1); q.add(n); }   // Spirit of Haya-Ji: through units, friend or foe
          continue;
        }
        if (l != null) {
          if (myLeader == null && canJoin(p, l)) { dist.put(n, d + 1); out.put(n, d + 1); }   // joins a lone friendly leader and stops
          else if (through && d + 1 < max) { dist.put(n, d + 1); q.add(n); }
          continue;
        }
        dist.put(n, d + 1); out.put(n, d + 1); q.add(n);
      }
    }
    out.remove(p.hex);
    if (prev != null) prev.keySet().retainAll(dist.keySet());
    return out;
  }

  /** Scenario exits, or a lone leader leaving over his own baseline (3 H&F, no banner). */
  static Scenario.Exit exitRule(Game g, Piece p) {
    if (p.isLeader()) return null;
    for (Scenario.Exit x : g.scenario.exits) if (x.side == p.side) return x;
    return null;
  }
  static boolean canExit(Game g, Piece p) {
    if (p.hex == null || g.phase != Phase.MOVE || !canMove(g, p)) return false;
    int max = allowance(g, p);
    if (p.isLeader()) {
      if (!g.isLoneLeader(p) && !p.detached) return false;
      int own = g.board.baselineRow(p.side);
      Map<Hex, Integer> d = new HashMap<>(destinations(g, p)); d.put(p.hex, 0);
      for (Map.Entry<Hex, Integer> e : d.entrySet()) if (e.getKey().r == own && e.getValue() < max && (e.getValue() == 0 || !stops(g, p, e.getKey())) && g.unitAt(e.getKey()) == null) return true;
      return false;
    }
    Scenario.Exit x = exitRule(g, p);
    if (x == null) return false;
    int enemyBase = g.board.baselineRow(p.side.other());
    Map<Hex, Integer> d = new HashMap<>(destinations(g, p)); d.put(p.hex, 0);
    for (Map.Entry<Hex, Integer> e : d.entrySet()) {
      Hex h = e.getKey();
      if (h.r != enemyBase || e.getValue() >= max || (e.getValue() > 0 && stops(g, p, h)) || g.leaderAt(h) != null && !h.equals(p.hex)) continue;
      for (Flank f : g.board.flanks(h, p.side)) if (x.flanks.contains(f)) return true;
    }
    return false;
  }
  static void exit(Game g, Piece p) {
    g.need(p.side == g.active && canExit(g, p), "err.cannotExit", Msg.p(p));
    p.moveDone = true;
    if (p.isLeader()) {
      g.removeNoBanner(p, "log.leaderLeaves");
      int unpaid = g.loseHonor(p.side, 3);
      if (unpaid > 0) Honor.lackOfHonor(g, p.side, unpaid, null, Honor.Cause.DRAGON);
      return;
    }
    Scenario.Exit x = exitRule(g, p);
    Piece led = g.attachedLeader(p);
    if (led != null && led.detached && g.option(Game.LEADER_SPLIT)) led = null;
    g.log("log.exits", Msg.p(p));
    p.gone = true; p.hex = null;
    if (led != null) { led.hex = null; led.gone = true; g.log("log.exits", Msg.p(led)); }
    for (int i = 0; i < x.banners && g.phase != Phase.OVER; i++) g.gainBanner(p.side, Msg.of("banner.exit", Msg.p(p)));
  }

  /** The rule that bars a picked piece's move to a hex, as a rule key for a rules note ("why.far:2"), or null when it
   *  may go there or no reason is known (core RulesNote). */
  static String whyNot(Game g, Piece p, Hex to) {
    if (p == null || p.hex == null || to == null || to.equals(p.hex) || destinations(g, p).containsKey(to)) return null;
    if (!g.board.onBoard(to)) return null;
    if (g.board.impassable(to)) return "why.terrain";
    Piece u = g.unitAt(to);
    if (!p.isLeader() && u != null) return "why.occupied";
    if (p.isLeader() && u != null && u.side != p.side) return "why.enemyHex";
    int max = allowance(g, p);
    if (Board.distance(p.hex, to) > max) return "why.far:" + max;
    return p.isLeader() ? null : "why.blocked";
  }
  /** Movement signs (core standards, MoveSigns; Mark, 20 Nov 2026): {stop, noBattle} for moving {@code p} to {@code to},
   *  one of its destinations {@code n} hexes away: the terrain stops its movement there; it could not battle after
   *  moving there. Read as {@link #move} reads it; nothing changed. A Leader never battles, so never a No Battle sign. */
  static boolean[] signs(Game g, Piece p, Hex to, int n) {
    boolean stop = n > 0 && !p.through && stops(g, p, to);
    if (p.isLeader()) return new boolean[] { stop, false };
    Terrain t = g.board.terrain(to);
    boolean bar = p.noBattle || n > battleAllowance(g, p)
        || n > 0 && (t == Terrain.BUILDING || t == Terrain.RAVINE || t == Terrain.CASTLE || (t == Terrain.FENCE || t == Terrain.PALISADE) && p.kind.cavalry());
    return new boolean[] { stop, bar };
  }

  static List<Hex> entryHexes(Game g, Piece p) { return new ArrayList<>(); }

  static void move(Game g, Piece p, Hex to) {
    g.need(p.side == g.active && canMove(g, p), "err.cannotMove", Msg.p(p));
    Map<Hex, Integer> d = destinations(g, p);
    g.need(d.containsKey(to), "err.badDestination", Msg.p(p), to);
    int n = d.get(to);
    Hex from = p.hex;
    List<Hex> way = route(g, p, to);   // the legal way, as the board and films draw it
    if (way == null) way = Arrays.asList(from, to);
    p.moveDone = true;
    g.routed(p, from, way);
    if (p.isLeader()) { moveLeader(g, p, from, to, n); return; }
    Piece led = g.attachedLeader(p);
    if (led != null && led.detached && g.option(Game.LEADER_SPLIT)) led = null;   // ordered separately: he stays
    p.hex = to; p.moved += n;
    if (led != null) { led.hex = to; led.moveDone = true; led.detached = false; g.routed(led, from, way); }
    g.log("log.moves", Msg.p(p), from, to);
    Kind k = p.kind;
    if (n > battleAllowance(g, p)) p.noBattle = true;
    Terrain t = g.board.terrain(to);
    if (t == Terrain.BUILDING || t == Terrain.RAVINE || t == Terrain.CASTLE) p.noBattle = true;   // entering: may not battle this turn
    if ((t == Terrain.FENCE || t == Terrain.PALISADE) && k.cavalry()) p.noBattle = true;
    Piece lone = g.leaderAt(to);
    if (lone != null && lone != led) g.log("log.leaderAttaches", Msg.p(lone), Msg.p(p));
    capture(g, p);
  }

  /** Scenario captures: a unit that stops on (or advances onto) an objective tile gains banners, once per hex. */
  static void capture(Game g, Piece p) {
    if (p.gone || p.isLeader() || p.hex == null) return;
    Objectives.moved(g, p);
    if (p.gone) return;
    for (Scenario.Capture c : g.scenario.captures) {
      if (c.side != p.side || g.board.terrain(p.hex) != c.terrain || !g.scored.add("capture:" + p.hex)) continue;
      g.log("log.captures", Msg.p(p), p.hex);
      for (int i = 0; i < c.banners && g.phase != Game.Phase.OVER; i++) g.gainBanner(p.side, Msg.of("banner.capture", p.hex));
    }
  }

  private static void moveLeader(Game g, Piece l, Hex from, Hex to, int n) {
    l.hex = to; l.moved += n;
    if (l.isCommander()) l.leaderKind = LeaderKind.FOOT;   // out of his tent he is a foot leader in all respects
    g.log("log.moves", Msg.p(l), from, to);
    Piece u = g.unitAt(to);
    if (u != null) {
      g.log("log.leaderAttaches", Msg.p(l), Msg.p(u));
      u.leaderJoined = true; if (!u.moveDone) u.moveDone = true;
    }
    Dragons.afterLeaderMove(g, l, from);
  }
}
