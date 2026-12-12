// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.results;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccsbue.engine.*;
import ccsbue.engine.Types.*;
import ccue.results.ResultsHooks;
import ccue.results.RollInfo;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * CCSB UE's answers to the core results summariser (cc-ue-core docs/results-hooks.md). Game-only: every rules
 * question (which faces hit, why the game ended, why a banner was gained) is answered from the engine's own records
 * (Game.Roll.hitFaces, Game.endReason, the banner log), never re-derived here.
 *
 * Built only for the results tools (tools/results.sh), against cc-ue-core's ccue.results; it is not in the module.
 */
public final class CCSBResults implements ResultsHooks<Game> {
  public CCSBResults() {}

  @Override public String module() { return "CCSBue"; }
  @Override public String version() { return ccsbue.vassal.CCSBUEModule.VERSION; }
  @Override public String stateTag() { return "CCSBUES"; }
  @Override public String actionTag() { return "CCSBUEA"; }

  /** The state line names the scenario by its code (G15, MY03 ...): the built-in set-up of that code. */
  @Override public Game newGame(String scenarioRef) {
    String text = read("ccsbue/scenarios/" + scenarioRef.trim() + ".txt");
    if (text == null) throw new IllegalArgumentException("Unknown CCSB scenario: " + scenarioRef);
    return new Game(Scenario.parse(text), new Random(0));
  }
  static String read(String name) {
    try (InputStream in = CCSBResults.class.getResourceAsStream("/" + name)) { return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8); }
    catch (Exception e) { return null; }
  }

  @Override public void apply(Game g, String encodedAction) { g.applyRecorded(Action.decode(encodedAction)); }

  @Override public List<String> die() { List<String> l = new ArrayList<>(); for (Face f : Face.DIE) l.add(f.name()); return l; }

  @Override public Map<String, Object> scenario(Game g) {
    Map<String, Object> m = new LinkedHashMap<>();
    Scenario s = g.scenario;
    m.put("code", s.code); m.put("name", s.name); m.put("date", s.date.isEmpty() ? null : s.date);
    m.put("collection", s.collection); m.put("official", s.official);
    return m;
  }
  @Override public Map<String, Object> format(Game g) { Map<String, Object> m = new LinkedHashMap<>(); m.put("format", "standard"); m.put("players", 2); return m; }

  @Override public Map<String, Object> options(Game g) {
    Map<String, Object> m = new LinkedHashMap<>();
    List<String> o = new ArrayList<>();
    for (String x : g.options()) if (!x.startsWith("DICE:") && !x.equals("SEEDED")) o.add(x);
    m.put("options", o);
    Map<String, String> opp = new LinkedHashMap<>(); for (Side s : Side.values()) opp.put(s.name(), "human");
    m.put("opponents", opp);
    return m;
  }

  @Override public List<String> sides() { return Arrays.asList(Side.TOP.name(), Side.BOTTOM.name()); }
  @Override public String sideName(Game g, String side) { return g.sideName(Side.valueOf(side)); }

  /** On the battlefield now: units (not reserves, not eliminated), their blocks, and leaders. */
  @Override public Forces forces(Game g, String side) {
    Side s = Side.valueOf(side); int units = 0, blocks = 0, leaders = 0;
    for (Piece p : g.pieces()) {
      if (p.side != s || p.gone || p.hex == null) continue;
      if (p.isLeader()) leaders++; else { units++; blocks += p.blocks; }
    }
    return new Forces(units, blocks, leaders);
  }

  @Override public int rollCount(Game g) { return g.rolls().size(); }

  /** Roll title keys onto the shared purposes; a key not here is "unmapped" (listed by the summariser). */
  static final Map<String, String> PURPOSE = new HashMap<>();
  static {
    PURPOSE.put("roll.ranged", "ranged"); PURPOSE.put("roll.close", "melee"); PURPOSE.put("roll.battleBack", "battle-back");
    PURPOSE.put("roll.firstStrike", "first-strike"); PURPOSE.put("roll.bonus", "bonus");
    PURPOSE.put("roll.leaderCheck", "leader-check"); PURPOSE.put("roll.challenge", "leader-check");
    PURPOSE.put("roll.first", "initiative");
    PURPOSE.put("roll.shogun", "card"); PURPOSE.put("roll.dragon", "card");
    PURPOSE.put("roll.turncoat", "card");   // a Dragon card
    PURPOSE.put("roll.lackOfHonor", "special");   // no shared purpose fits (core v0.1.0: known specials stay special)
  }

  /**
   * Hits are the hitting faces as rolled (Roll.hitsRolled): before sword ignores, Shot Proof Armor or the target's
   * remaining blocks, so the luck figure (hits − dice × hit faces ÷ 6) compares like with like. The hits the game
   * applied are in the game's own log. Rolls that are not for hits (Dragon cards, Shogun, the first-player roll,
   * Turncoat, Lack of Honor) have hits −1 and stay out of the luck figure.
   */
  @Override public RollInfo roll(Game g, int i) {
    Game.Roll r = g.rolls().get(i);
    String key = r.title.key;
    String purpose = PURPOSE.getOrDefault(key, "unmapped");
    List<String> faces = new ArrayList<>(); for (Face f : r.faces) faces.add(f.name());
    Set<String> hit = null; int hits = -1, flags = -1;
    if (r.hitFaces != null) {
      hit = new LinkedHashSet<>(); for (Face f : r.hitFaces) hit.add(f.name());
      hits = "leader-check".equals(purpose) ? r.hits : r.hitsRolled;
      flags = r.flags;
    } else if ("roll.challenge".equals(key)) {   // Personal Challenge: the most swords eliminates the other leader
      hit = Collections.singleton(Face.SWORD.name());
      int sw = 0; for (Face f : r.faces) if (f == Face.SWORD) sw++;
      hits = sw;
    } else hit = Collections.emptySet();
    return new RollInfo(r.side == null ? null : r.side.name(), purpose, key, faces, hit, hits, flags);
  }

  @Override public int sideTurn(Game g) { return Math.max(1, g.turn()); }
  @Override public String sideOnTurn(Game g) { return g.active().name(); }

  @Override public String cardPlayed(Game g, String encodedAction) {
    Action a = Action.decode(encodedAction);
    return a.type == Action.Type.PLAY_CARD ? a.arg(0) : null;
  }

  @Override public Outcome outcome(Game g) {
    if (g.phase() != Game.Phase.OVER) return null;
    List<Msg> log = g.logMsgs();
    String key = null;
    for (int i = log.size() - 1; i >= 0 && key == null; i--) {
      String k = log.get(i).key;
      if (k.equals("log.wins") || k.equals("log.draw") || k.equals("log.surrenders") || k.equals("log.leaderLostBattle") || k.equals("log.concedes")) key = k;
    }
    String reason = g.endReason();
    if (reason == null) reason = key == null ? "abandoned" : key.equals("log.draw") ? "draw" : key.equals("log.surrenders") ? "surrender"
      : key.equals("log.leaderLostBattle") ? "sudden-death" : key.equals("log.concedes") ? "concession" : "banners";
    return new Outcome(g.isDraw() || g.winner() == null ? null : g.winner().name(), g.isDraw(), reason, key);
  }

  @Override public int banners(Game g, String side) { return g.banners(Side.valueOf(side)); }
  @Override public int target(Game g) { return g.bannersNeeded(); }

  /** unit, leader, tent (a captured command tent), objective (scenario objectives, temporary ones included). */
  @Override public Map<String, Integer> bannerReasons(Game g, String side) {
    Side s = Side.valueOf(side);
    Map<String, Integer> m = new LinkedHashMap<>();
    for (Msg why : g.bannerLog(s)) {
      String r;
      switch (why.key) {
        case "banner.piece": {
          Object a = why.args.length > 0 ? why.args[0] : null;
          r = a instanceof Msg.P && g.piece(((Msg.P) a).id).isLeader() ? "leader" : "unit"; break;
        }
        case "banner.tent": r = "tent"; break;
        default: r = "objective";
      }
      m.merge(r, 1, Integer::sum);
    }
    int held = g.heldObjectiveBanners(s);
    if (held > 0) m.merge("objective", held, Integer::sum);
    return m;
  }

  /** Honor & Fortune at the end and the Dragon cards played, per side. */
  @Override public Map<String, Object> extra(Game g) {
    Map<String, Object> m = new LinkedHashMap<>();
    Map<String, Object> hf = new LinkedHashMap<>(); for (Side s : Side.values()) hf.put(s.name(), g.honor(s));
    hf.put("pool", g.pool());
    m.put("honorAndFortune", hf);
    Map<String, Map<String, Integer>> dragons = new LinkedHashMap<>();
    for (Side s : Side.values()) dragons.put(s.name(), new TreeMap<>());
    for (Msg x : g.logMsgs()) if (x.key.equals("log.playsDragon") && x.args.length > 1 && x.args[0] instanceof Side && x.args[1] instanceof Dragon)
      dragons.get(((Side) x.args[0]).name()).merge(((Dragon) x.args[1]).name(), 1, Integer::sum);
    m.put("dragonCardsPlayed", dragons);
    return m;
  }
}
