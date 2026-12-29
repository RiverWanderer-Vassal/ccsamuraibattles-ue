// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Msg;
import ccsbue.engine.Board.Hex;
import java.util.*;

/**
 * Point-and-click retreats (core standard "Point-and-click retreats", v0.67.0; CCA's {@code flagEnds} the model): every
 * hex a unit's retreat can end on, worked out from the flags decision (each number of flags it may ignore, Stay on its
 * own hex when all are ignored), a Ninja's choice of retreat length, or a retreat step, with the actions that take it
 * there. Worked on copies of the game (replays of its history), never on the game itself; slow for a long game, so the
 * board calls it off the event thread.
 */
public final class RetreatPlan {
  private RetreatPlan() {}

  /** One end of a retreat. */
  public static final class End {
    /** Where the unit ends. */
    public final Hex hex;
    /** Flags ignored on the way there (-1: not asked at this step). */
    public final int ignored;
    /** The actions that make this retreat, in order (each a fresh action: type and arguments). */
    public final List<Action> actions;
    /** The hexes it passes through, start first. */
    public final List<Hex> path;
    /** Blocks it loses (flags that cannot be retreated). */
    public final int lost;
    /** It ends where it stands; it joins a lone leader and must stop there. */
    public final boolean stay, joins;
    End(Hex hex, int ignored, List<Action> actions, List<Hex> path, int lost, boolean joins) {
      this.hex = hex; this.ignored = ignored; this.actions = actions; this.path = path; this.lost = lost; this.joins = joins;
      stay = path.size() <= 1;
    }
    /** Hexes moved. */
    public int distance() { return Math.max(0, path.size() - 1); }
    @Override public String toString() { return hex + (stay ? " stay" : " +" + distance()) + (lost > 0 ? " -" + lost : "") + (joins ? " joins" : "") + " " + actions; }
  }

  /** The decision is a step of a retreat that this plan can answer. */
  public static boolean applies(Decision d) {
    if (d == null || d.subject <= 0) return false;
    return d.kind == Decision.Kind.IGNORE_FLAGS || d.kind == Decision.Kind.RETREAT || ninja(d);
  }
  static boolean ninja(Decision d) {
    if (d.kind != Decision.Kind.CHOOSE || d.options.isEmpty()) return false;
    for (String o : d.options) if (!o.startsWith("NRET")) return false;
    return true;
  }

  /** The ends of the retreat the game's decision asks about (empty when it asks about none), by hex. When two ways end
   *  on one hex the one losing fewer blocks, then ignoring more flags (fewer hexes, less Honor), is kept. */
  public static Map<Hex, End> of(Game g) { return of(g, g.scenario, g.encodedHistory()); }
  /** The same from a snapshot of a game's history (taken on the event thread; worked out on another). */
  public static Map<Hex, End> of(Scenario s, List<String> history) { return of(s, history, 0); }
  /** The same with at least {@code floor} flags ignored at the question now open (the automatic flags: core FlagIgnore.askForMore). */
  public static Map<Hex, End> of(Scenario s, List<String> history, int floor) {
    try { return of(Game.replay(s, history), s, history, floor); } catch (RuntimeException ex) { return new LinkedHashMap<>(); }
  }
  static Map<Hex, End> of(Game g, Scenario s, List<String> base) { return of(g, s, base, 0); }
  static Map<Hex, End> of(Game g, Scenario s, List<String> base, int floor) {
    Map<Hex, End> out = new LinkedHashMap<>();
    Decision d = g.decision();
    if (!applies(d)) return out;
    Piece u = g.piece(d.subject);
    if (u == null || u.hex == null) return out;
    explore(s, base, u.id, u.hex, u.blocks, new ArrayList<>(), d, -1, out, new int[] { 0 }, floor);
    return out;
  }

  static final int MAX_LEAVES = 64;
  static boolean DEBUG = Boolean.getBoolean("ccsb.planDebug");

  private static void explore(Scenario s, List<String> base, int unit, Hex start, int blocks, List<String[]> prefix, Decision d, int ignored, Map<Hex, End> out, int[] leaves, int floor) {
    List<String[]> steps = new ArrayList<>();
    if (d.kind == Decision.Kind.IGNORE_FLAGS) for (int k = prefix.isEmpty() ? Math.min(floor, d.max) : 0; k <= d.max; k++) steps.add(new String[] { "IGNORE_FLAGS", String.valueOf(k) });
    else if (d.kind == Decision.Kind.RETREAT) for (Hex h : d.hexes) steps.add(new String[] { "RETREAT", h.toString() });
    else for (String o : d.options) steps.add(new String[] { "RESPOND", o });
    for (String[] st : steps) {
      if (leaves[0] >= MAX_LEAVES) return;
      List<String[]> p = new ArrayList<>(prefix); p.add(st);
      int ign = st[0].equals("IGNORE_FLAGS") ? Integer.parseInt(st[1]) : ignored;
      Game cp;
      int logFrom;
      try {
        cp = Game.replay(s, base);
        logFrom = cp.logMsgs().size();
        for (String[] a : p) cp.apply(action(a));
      } catch (RuntimeException ex) { if (DEBUG) System.out.println("plan: " + p.size() + " " + ex); continue; }   // not a legal way (should not happen): leave it out
      Decision nd = cp.decision();
      if (nd != null && nd.subject == unit && (nd.kind == Decision.Kind.RETREAT || ninja(nd))) { explore(s, base, unit, start, blocks, p, nd, ign, out, leaves, 0); continue; }
      leaves[0]++;
      Piece cu = cp.piece(unit);
      if (cu == null) continue;
      List<Hex> path = new ArrayList<>(); path.add(start);
      boolean joins = false; int lost = 0;
      List<Msg> log = cp.logMsgs();
      for (int i = logFrom; i < log.size(); i++) {
        Msg m = log.get(i);
        if (m.key.equals("log.retreats") && m.args.length >= 3 && m.args[0] instanceof Msg.P && ((Msg.P) m.args[0]).id == unit && m.args[2] instanceof Hex) path.add((Hex) m.args[2]);
        if (m.key.equals("log.leaderAttachesStop") && m.args.length >= 2 && m.args[1] instanceof Msg.P && ((Msg.P) m.args[1]).id == unit) joins = true;
        if (m.key.equals("log.retreatBlocked") && m.args.length >= 2 && m.args[0] instanceof Msg.P && ((Msg.P) m.args[0]).id == unit && m.args[1] instanceof Number) lost += ((Number) m.args[1]).intValue();
      }
      // where the retreat ends: its last step (what follows it, such as a roll for Honor it cannot pay, is not the
      // retreat and may go another way in the real game)
      Hex end = path.get(path.size() - 1);
      if (lost >= blocks) continue;   // the unit is lost on this way: nothing to click
      if (path.size() == 1 && (cu.gone || cu.hex == null || !cu.hex.equals(start))) continue;
      List<Action> acts = new ArrayList<>(); for (String[] a : p) acts.add(action(a));
      End e = new End(end, ign, acts, path, lost, joins);
      End was = out.get(end);
      if (was == null || e.lost < was.lost || (e.lost == was.lost && e.ignored > was.ignored)) out.put(end, e);
    }
  }
  static Action action(String[] a) { return new Action(Action.Type.valueOf(a[0]), Arrays.copyOfRange(a, 1, a.length)); }
}
