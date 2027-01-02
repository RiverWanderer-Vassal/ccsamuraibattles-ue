// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccsbue.engine.Board.Hex;
import ccsbue.engine.ClassicLog.Event;
import ccsbue.engine.ClassicLog.Type;
import ccsbue.engine.Decision.Kind;
import ccue.engine.Side;
import java.util.*;

/**
 * Plays a classic Samurai Battles game (ClassicLog) through this module's rules, turn by turn, so it becomes a game of
 * this module: films, reports and the battle log as for any other (core standards: "Classic logs import and film").
 * Each decision is answered as the classic players played it: the card they played, the units that moved or attacked
 * and where they went, their targets, retreats and advances; every roll and draw is steered to the faces and cards the
 * classic log shows (Game.Steer). The classic module enforced no rules, so where its end of a turn differs from what
 * the rules gave, the turn ends with corrections (overrides), each told in the battle log as "Rules note: the rule"
 * where a rule refused the move or attack, as CCN UE's v4 replay does (cc-ue-core seeding.md, "Legacy log replay").
 * The game is judged by end results: a piece moved twice or a die rolled again within a phase is not an error
 * (Mark, 30 Nov 2026).
 */
public final class ClassicReplay {

  // ---------------------------------------------------------------- matching the scenario

  /** A scenario that fits the classic set-up: how its pieces map (classic id to this module's id) and the colours' sides. */
  public static final class Match {
    public String ref; public Scenario scenario; public int score, missing;
    public final Map<String, Side> colourSide = new HashMap<>();
    public final Map<String, Integer> ids = new HashMap<>();
    /** Share of pieces placed alike (1.0: every piece on both sides). */
    public double fit() { return score == 0 ? 0 : score / (double) (score + missing); }
  }

  /** The scenario whose set-up fits the classic one best, or null when none fits even half its pieces. */
  public static Match match(ClassicLog log, Map<String, Scenario> scenarios) {
    Match best = null;
    for (Map.Entry<String, Scenario> e : scenarios.entrySet()) {
      Game g;
      try { g = new Game(e.getValue(), new Random(0)); } catch (RuntimeException x) { continue; }
      for (int flip = 0; flip < 2; flip++) {
        Match m = new Match(); m.ref = e.getKey(); m.scenario = e.getValue();
        m.colourSide.put("Blue", Side.values()[flip]); m.colourSide.put("Red", Side.values()[1 - flip]);
        Set<Integer> used = new HashSet<>();
        for (ClassicLog.Unit u : log.units) {
          Piece p = find(g, m.colourSide.get(u.colour), u, used);
          if (p != null) { used.add(p.id); m.ids.put(u.id, p.id); m.score++; } else m.missing++;
        }
        for (Piece p : g.pieces) if (p.hex != null && !used.contains(p.id)) m.missing++;
        if (best == null || m.score - m.missing > best.score - best.missing) best = m;
      }
    }
    return best == null || best.fit() < 0.5 ? null : best;
  }
  static Piece find(Game g, Side s, ClassicLog.Unit u, Set<Integer> used) {
    Hex h = g.board.onBoard(Board.hex(u.c, u.r)) ? Board.hex(u.c, u.r) : null; if (h == null) return null;
    for (Piece p : g.pieces) {
      if (used.contains(p.id) || p.side != s || !h.equals(p.hex)) continue;
      if (u.isLeader() ? p.isLeader() && leaderFits(p, u) : !p.isLeader() && kindFits(p.kind, u.kind)) return p;
    }
    return null;
  }
  static boolean leaderFits(Piece p, ClassicLog.Unit u) { return !u.kind.contains("Mounted") || p.leaderKind != Types.LeaderKind.FOOT; }
  /** A name to compare: letters only, singular "-man" as plural (the classic module says "Samurai Bowman Cavalry"). */
  static String key(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "").replace("man", "men").replace("menmen", "men"); }
  static boolean kindFits(Types.Kind k, String classic) {
    String c = key(classic);
    if (c.contains("bodyguard")) return k == Types.Kind.BG;
    if (c.contains("lev")) return k == Types.Kind.LI;
    return key(k.name).equals(c);
  }

  // ---------------------------------------------------------------- the replay

  /** The game made, and how its turns went. */
  public static final class Result {
    public Game game; public Match match;
    public int turns, correctedTurns, corrections, notes;
    /** One line per turn that needed corrections (English, for checks and the import's summary). */
    public final List<String> report = new ArrayList<>();
    /** The classic log ran on after this module's game ended (its banners won first). */
    public boolean endedEarly;
  }

  /** The rules applied to the classic game: fresh actions, each roll and draw steered; never throws for a bad log. */
  public static Result run(ClassicLog log, Match m) {
    ClassicReplay r = new ClassicReplay(log, m);
    r.play();
    return r.res;
  }

  static final boolean TRACE = Boolean.getBoolean("ccsbue.classicTrace");
  final ClassicLog log; final Match m; final Game g; final Result res = new Result();
  final Map<Integer, String> classicOf = new HashMap<>();
  /** Each classic piece's place now: column, row, figures, 1 when gone. */
  final Map<String, int[]> cls = new HashMap<>();
  final Map<String, ClassicLog.Unit> unit = new HashMap<>();
  final Map<String, Deque<String>> drawsC = new HashMap<>(), drawsD = new HashMap<>();
  /** A classic roll: who rolled, the faces, and the Honor & Fortune spent on it first (Inspire). */
  static final class Roll { final String colour; final List<Types.Face> faces; int inspire; Roll(String c, List<Types.Face> f, int i) { colour = c; faces = f; inspire = i; } Roll copy() { return new Roll(colour, new ArrayList<>(faces), inspire); } }
  final Deque<Roll> rolls = new ArrayDeque<>();
  /** Command cards a classic player took into the hand as the one kept of two (Order One Unit). */
  final Set<Event> kept = new HashSet<>();
  /** Each colour's Honor & Fortune as the classic log last showed it. */
  final Map<String, Integer> honorNow = new HashMap<>();
  /** Each colour's banners as the classic log last reported them (logs that report them). */
  final Map<String, Integer> bannersNow = new HashMap<>();
  List<Types.Face> rolling = new ArrayList<>();

  ClassicReplay(ClassicLog log, Match m) {
    this.log = log; this.m = m;
    g = new Game(m.scenario, new Random(1));
    res.game = g; res.match = m;
    for (Map.Entry<String, Integer> e : m.ids.entrySet()) classicOf.put(e.getValue(), e.getKey());
    for (ClassicLog.Unit u : log.units) { unit.put(u.id, u); cls.put(u.id, new int[] { u.c, u.r, u.figures, 0 }); }
    for (String c : new String[] { "Blue", "Red" }) { drawsC.put(c, new ArrayDeque<>()); drawsD.put(c, new ArrayDeque<>()); Integer h = m.scenario.honor.get(m.colourSide.get(c)); if (h != null) honorNow.put(c, h); }
    String turnColour = null; List<String> aside = new ArrayList<>();
    for (Event e : log.events) {
      if (e.type == Type.PLAY_COMMAND) { turnColour = e.colour; aside.clear(); }
      if (e.type == Type.DRAW_ASIDE && turnColour != null) { drawsC.get(turnColour).add(e.card); aside.add(e.card); }
      // the card kept of the two drawn aside, dragged to the hand from wherever it lay: kept, not drawn again
      if (e.type == Type.DRAW_COMMAND && e.colour != null && e.colour.equals(turnColour) && aside.remove(e.card)) { kept.add(e); continue; }
      if (e.type == Type.DRAW_COMMAND && e.colour != null) drawsC.get(e.colour).add(e.card);
      if (e.type == Type.DRAW_DRAGON && e.colour != null) drawsD.get(e.colour).add(e.card);
    }
    g.steer = new Game.Steer() {
      @Override public void rollStarts(int n) { rolling = rolls.isEmpty() ? new ArrayList<>() : new ArrayList<>(rolls.poll().faces); }
      @Override public int die() { if (rolling.isEmpty()) return -1; return Arrays.asList(Types.Face.DIE).indexOf(rolling.remove(0)); }
      @Override public int card(Side s, List<Card> deck) {
        Deque<String> q = drawsC.get(colour(s));
        while (!q.isEmpty()) { int i = deck.indexOf(Card.valueOf(q.poll())); if (i >= 0) return i; }
        return -1;
      }
      @Override public int dragon(Side s, List<Dragon> deck) {
        Deque<String> q = drawsD.get(colour(s));
        while (!q.isEmpty()) { int i = deck.indexOf(Dragon.valueOf(q.poll())); if (i >= 0) return i; }
        return -1;
      }
    };
  }
  String colour(Side s) { for (Map.Entry<String, Side> e : m.colourSide.entrySet()) if (e.getValue() == s) return e.getKey(); return "Blue"; }
  Side side(String colour) { return m.colourSide.get(colour); }
  Piece ue(String classicId) { Integer id = m.ids.get(classicId); return id == null ? null : g.piece(id); }

  /** The turns: each the events up to and with its END_TURN. */
  List<List<Event>> turns() {
    List<List<Event>> t = new ArrayList<>(); List<Event> cur = new ArrayList<>();
    for (Event e : log.events) { cur.add(e); if (e.type == Type.END_TURN) { t.add(cur); cur = new ArrayList<>(); } }
    if (!cur.isEmpty()) t.add(cur);
    return t;
  }

  void play() {
    // a game of today's rules, but with its rolls and draws recorded in each action, not drawn from a seed: the steer
    // can then give each the classic log's value
    Action start = Game.startAction(new TreeSet<>()); start.args.remove(Game.SEEDED); start.args.remove(Game.BB_ASK); start.args.remove(Game.SWARM); start.args.remove(Game.COMBAT_ENDS); start.args.remove(Game.OOU_DRAGON);   // the classic module battled back as played, swarms rolled as one unit's dice
    try { g.apply(start); } catch (RuntimeException e) { res.report.add("start refused: " + e.getMessage()); return; }
    List<List<Event>> ts = turns();
    int last = -1;
    for (int i = 0; i < ts.size(); i++) { Turn x = new Turn(ts.get(i)); if (x.colour != null && !(x.card == null && x.idle())) last = i; }
    for (int i = 0; i < ts.size(); i++) {
      List<Event> t = ts.get(i); finalTurn = i == last;
      if (g.phase() == Game.Phase.OVER) { res.endedEarly = true; break; }
      Turn turn = new Turn(t);
      if (TRACE) { System.out.println("== classic turn " + (res.turns + 1)); for (Event e : t) System.out.println("   . " + e); }
      if (turn.colour == null || turn.card == null && turn.idle()) { follow(t); continue; }   // set-up draws only, or End Turn clicked again
      res.turns++;
      playTurn(turn);
      follow(t);
      correct(turn);
    }
    g.steer = null;
  }

  /** The classic pieces' places after these events. */
  void follow(List<Event> t) { for (Event e : t) follow(e); }
  void follow(Event e) {
    if (e.type == Type.HONOR) honorNow.put(e.colour, e.n);
    if (e.type == Type.BANNERS) bannersNow.put(e.colour, e.n);
    int[] s = e.id == null ? null : cls.get(e.id);
    if (s == null) return;
    switch (e.type) {
      case MOVE: s[0] = e.c; s[1] = e.r; s[3] = 0; break;
      case FIGURES: s[2] = e.n; if (e.n <= 0) s[3] = 1; break;
      case GONE: s[3] = 1; break;
      default: break;
    }
  }

  // ---------------------------------------------------------------- one turn

  /** A classic turn read for the decisions it answers. */
  final class Turn {
    final List<Event> ev; String colour; Card card; final List<Dragon> dragons = new ArrayList<>();
    /** Where each of the side's moved pieces stood when movement ended (classic id to column, row). */
    final Map<String, int[]> moveTo = new LinkedHashMap<>();
    final Set<String> fromNames = new LinkedHashSet<>();
    final List<Attack> attacks = new ArrayList<>(); int nextAttack;
    final List<String[]> notes = new ArrayList<>(); final Set<String> noted = new HashSet<>();
    boolean drewDragonAtEnd;
    /** The attack being fought (its Inspire spends). */
    Attack current;
    /** Nothing played: no card, move, attack or roll (End Turn clicked again). */
    boolean idle() { for (Event e : ev) if (e.type == Type.MOVE || e.type == Type.ATTACK_FROM || e.type == Type.ROLL || e.type == Type.PLAY_DRAGON) return false; return true; }
    Turn(List<Event> ev) {
      this.ev = ev;
      for (Event e : ev) if (e.type == Type.PLAY_COMMAND) { colour = e.colour; card = Card.valueOf(e.card); break; }
      if (colour == null) for (Event e : ev) if (e.type == Type.END_TURN) colour = e.colour;
      boolean moving = true; Attack a = null; Event play = null;
      for (Event e : ev) {
        if (e.type == Type.PLAY_COMMAND && play == null) play = e;
        if (e.type == Type.PLAY_DRAGON) { if (a != null) a.dragons.add(Dragon.valueOf(e.card)); else dragons.add(Dragon.valueOf(e.card)); }
        if (e.type == Type.ATTACK_FROM || e.type == Type.ROLL && colour != null && colour.equals(e.colour)) moving = false;
        if (moving && e.type == Type.MOVE && unit.containsKey(e.id) && unit.get(e.id).colour.equals(colour)) moveTo.put(e.id, new int[] { e.c, e.r });
        if (e.type == Type.ATTACK_FROM) {
          if (a == null || !a.vs.isEmpty() || a.rolled) { a = new Attack(); attacks.add(a); }
          a.from.add(e.name); fromNames.add(e.name);
        } else if (e.type == Type.ATTACK_VS && a != null) a.vs.add(e.name);
        else if (a != null && (e.type == Type.ROLL)) { a.rolled = true; a.after.add(e); }
        else if (a != null) a.after.add(e);
        if (e.type == Type.DRAW_DRAGON && play != null && colour != null && colour.equals(e.colour)) drewDragonAtEnd = true;
      }
    }
  }
  static final class Attack {
    final List<String> from = new ArrayList<>(), vs = new ArrayList<>(); final List<Event> after = new ArrayList<>(); boolean rolled;
    /** Dragon cards played during this attack (by either side). */
    final List<Dragon> dragons = new ArrayList<>();
    /** The classic unit that made it (classicAttacker), or null. */
    String attacker;
  }

  void playTurn(Turn t) {
    Side s = side(t.colour);
    rolls.clear();
    Map<String, Integer> was = new HashMap<>(honorNow); int[] spent = new int[2];
    for (Event e : t.ev) {
      if (e.type == Type.HONOR) { Integer w = was.get(e.colour); if (w != null && e.n < w) spent[e.colour.equals("Blue") ? 0 : 1] += w - e.n; was.put(e.colour, e.n); }
      if (e.type == Type.ROLL) { int k = e.colour.equals("Blue") ? 0 : 1; rolls.add(new Roll(e.colour, new ArrayList<>(e.faces), spent[k])); spent[k] = 0; }
    }
    if (s != g.active() && g.decision() != null && g.decision().kind == Kind.PLAY_CARD) {   // the classic players took the turns in another order
      tryApply(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "1"));
      tryApply(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "0", "", "TURN:" + s.name()));
      if (s != g.active()) { res.report.add("turn " + res.turns + ": the classic " + t.colour + " turn could not be given its side"); }
    }
    Set<String> used = new HashSet<>();
    for (Attack a : t.attacks) { a.attacker = classicAttacker(t, a, used); if (a.attacker != null) used.add(a.attacker); }
    int startTurn = g.turn(); Side startSide = g.active();
    Map<String, Integer> tries = new HashMap<>();
    for (int guard = 0; guard < 400; guard++) {
      Decision d = g.decision();
      if (d == null || d.kind == Kind.GAME_OVER || g.phase() == Game.Phase.OVER) return;
      if (g.turn() != startTurn || g.active() != startSide) return;   // the next turn began
      Action a = answer(d, t);
      if (TRACE && (d.kind == Kind.IGNORE_FLAGS || d.kind == Kind.RETREAT)) System.out.println("    ? " + d + " subject " + d.subject + " classic " + classicOf.get(d.subject));
      String k = g.historySize() + ":" + d.kind + ":" + (a == null ? "" : a.encode());   // the same answer refused again at the same step
      if (a == null || tries.merge(k, 1, Integer::sum) > 2) a = fallback(d);
      if (a == null) return;
      if (!tryApply(a)) { Action f = fallback(d); if (f == null || !tryApply(f)) { res.report.add("turn " + res.turns + ": stuck at " + d.kind); return; } }
    }
  }

  /** Applies a fresh action; false when the rules refuse it (the game and the steer's rolls are as they were). */
  boolean tryApply(Action a) {
    Deque<Roll> keepRolls = new ArrayDeque<>(); for (Roll r : rolls) keepRolls.add(r.copy()); List<Types.Face> keepRolling = new ArrayList<>(rolling);
    Map<String, Deque<String>> keepC = copy(drawsC), keepD = copy(drawsD);
    try { g.apply(a); if (TRACE) System.out.println("    + " + a.encode()); return true; }
    catch (RuntimeException e) {
      if (TRACE) System.out.println("    x " + a.encode() + " refused: " + e.getMessage());
      rolls.clear(); rolls.addAll(keepRolls); rolling = keepRolling;
      for (String c : keepC.keySet()) { drawsC.put(c, keepC.get(c)); drawsD.put(c, keepD.get(c)); }
      return false;
    }
  }
  static Map<String, Deque<String>> copy(Map<String, Deque<String>> m) { Map<String, Deque<String>> o = new HashMap<>(); for (Map.Entry<String, Deque<String>> e : m.entrySet()) o.put(e.getKey(), new ArrayDeque<>(e.getValue())); return o; }

  /** The classic players' answer to this decision, or null to take the plain default. */
  Action answer(Decision d, Turn t) {
    switch (d.kind) {
      case PLAY_CARD: {
        if (t.card == null) return null;
        if (d.cards.contains(t.card)) return new Action(Action.Type.PLAY_CARD, t.card.name());
        // not in the hand the rules dealt: the classic hand had it, so it is swapped in (a correction)
        if (!d.cards.isEmpty() && (g.deck.contains(t.card) || g.discard.contains(t.card))) {
          Card out = d.cards.get(d.cards.size() - 1);
          if (tryApply(new Action(Action.Type.OVERRIDE, "SWAPC", d.side.name(), out.name(), t.card.name()))) { res.corrections++; res.report.add("turn " + res.turns + ": " + t.card.title + " swapped into the hand"); return new Action(Action.Type.PLAY_CARD, t.card.name()); }
        }
        return null;
      }
      case CHOOSE_CARD: {
        for (Event e : t.ev) if ((e.type == Type.KEEP || kept.contains(e)) && d.cards.contains(Card.valueOf(e.card))) return new Action(Action.Type.CHOOSE_CARD, e.card);
        return d.cards.isEmpty() ? null : new Action(Action.Type.CHOOSE_CARD, d.cards.get(0).name());
      }
      case ORDER: {
        for (String id : wantedOrders(t)) {
          Piece p = ue(id); if (p == null || p.ordered || p.detached || !d.pieces.contains(p.id)) continue;
          if (p.isLeader() && !g.isLoneLeader(p) && !t.moveTo.containsKey(id)) continue;   // an attached leader goes with his unit
          return new Action(Action.Type.ORDER, String.valueOf(p.id));
        }
        return new Action(Action.Type.ORDERS_DONE);
      }
      case MOVE: {
        for (Map.Entry<String, int[]> e : t.moveTo.entrySet()) {
          Piece p = ue(e.getKey()); if (p == null || p.gone || p.hex == null || !d.pieces.contains(p.id)) continue;
          Hex to = Board.hex(e.getValue()[0], e.getValue()[1]);
          if (to.equals(p.hex) || p.moveDone) continue;
          if (g.destinations(p).containsKey(to)) return new Action(Action.Type.MOVE, String.valueOf(p.id), to.toString());
          // the rules refuse the classic move: told, then the piece put where the classic player put it, so the turn
          // plays on as it was played (Mark, 30 Nov 2026: the film shows the action end to end)
          String why = g.whyNot(p, to);
          if (g.unitAt(to) != null && !p.isLeader()) continue;   // another piece must leave first (end of turn)
          note(t, why, p.id);
          Hex from = p.hex;
          if (tryApply(new Action(Action.Type.OVERRIDE, "PLACE", String.valueOf(p.id), to.toString()))) {
            res.corrections++; p.moveDone = true;
            for (Piece l : g.pieces) {   // his leader went with him in the classic game
              String lid = classicOf.get(l.id); int[] lt = lid == null ? null : t.moveTo.get(lid);
              if (l.isLeader() && !l.gone && from.equals(l.hex) && lt != null && lt[0] == to.c && lt[1] == to.r && tryApply(new Action(Action.Type.OVERRIDE, "PLACE", String.valueOf(l.id), to.toString()))) res.corrections++;
            }
          }
        }
        return new Action(Action.Type.MOVES_DONE);
      }
      case COMBAT: {
        while (t.nextAttack < t.attacks.size()) {
          Attack a = t.attacks.get(t.nextAttack++);
          Action x = attack(d, t, a, false); if (x != null) return x;
        }
        return new Action(Action.Type.COMBAT_DONE);
      }
      case BONUS_ATTACK: {
        if (t.nextAttack < t.attacks.size()) {
          Attack a = t.attacks.get(t.nextAttack);
          Action x = attack(d, t, a, true); if (x != null) { t.nextAttack++; return x; }
        }
        return new Action(Action.Type.DECLINE);
      }
      case RESPOND: case PREROLL: case CHOOSE: case DRAGON: case DRAGON_DISCARD: {
        List<Dragon> now = t.current != null && g.phase() == Game.Phase.COMBAT ? t.current.dragons : t.dragons;
        for (String o : d.options) {   // a Dragon card the classic player played here (in this attack, or this turn outside the attacks)
          Dragon x = dragonOf(o);
          if (x != null && now.contains(x)) { now.remove(x); return d.kind == Kind.DRAGON || d.kind == Kind.DRAGON_DISCARD ? new Action(Action.Type.DRAGON, o) : new Action(Action.Type.RESPOND, o); }
        }
        if (d.kind == Kind.DRAGON || d.kind == Kind.DRAGON_DISCARD) return new Action(Action.Type.DECLINE);
        Roll next = rolls.peek();
        if (d.kind == Kind.PREROLL && d.options.contains("INSPIRE") && next != null && next.inspire > 0 && next.colour.equals(colour(d.side))) { next.inspire--; return new Action(Action.Type.INSPIRE); }
        for (String o : d.options) if (o.equals("STAND") || o.equals("ROLL") || o.equals("SHOCK0")) return new Action(Action.Type.RESPOND, o);
        return d.options.isEmpty() ? null : new Action(Action.Type.RESPOND, d.options.get(0));
      }
      case END_CHOICE: return new Action(Action.Type.RESPOND, t.drewDragonAtEnd && d.options.contains("DRAGON") ? "DRAGON" : "HONOR");
      case IGNORE_FLAGS: {
        Piece p = d.subject > 0 ? g.piece(d.subject) : null; String id = p == null ? null : classicOf.get(p.id);
        boolean stayed = id == null || stays(t, id);
        if (TRACE) System.out.println("    stays " + id + " now " + Arrays.toString(cls.get(id)) + " end " + Arrays.toString(end(t, id)) + " mv " + Arrays.toString(t.moveTo.get(id)));
        return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(stayed ? d.max : 0));
      }
      case RETREAT: case SELECT_HEX: {
        Hex h = nearest(d, t); return h == null ? null : new Action(d.kind == Kind.RETREAT ? Action.Type.RETREAT : Action.Type.SELECT_HEX, h.toString());
      }
      case LEADER_RETREAT: {
        Piece p = d.subject > 0 ? g.piece(d.subject) : null; String id = p == null ? null : classicOf.get(p.id);
        if (id != null && cls.get(id)[3] == 1 && end(t, id)[3] == 1 && d.options.contains("SEPPUKU") && d.hexes.isEmpty()) return new Action(Action.Type.LEADER_RETREAT, "SEPPUKU");
        Hex h = nearest(d, t); return h == null ? null : new Action(Action.Type.LEADER_RETREAT, h.toString());
      }
      case ADVANCE: {
        Piece p = d.subject > 0 ? g.piece(d.subject) : null; String id = p == null ? null : classicOf.get(p.id);
        if (id == null) return new Action(Action.Type.DECLINE);
        int[] e = end(t, id); Hex to = Board.hex(e[0], e[1]);
        if (d.hexes.contains(to)) return new Action(Action.Type.ADVANCE, to.toString());
        return new Action(Action.Type.DECLINE);
      }
      case SELECT_PIECE: return d.pieces.isEmpty() ? (d.canDecline ? new Action(Action.Type.DECLINE) : null) : new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(0)));
      case LEADER_CHECK: return new Action(Action.Type.ROLL);
      default: return null;
    }
  }

  static Dragon dragonOf(String o) {
    String n = o.startsWith("DRAGON:") ? o.substring(7) : o;
    try { return Dragon.valueOf(n); } catch (IllegalArgumentException e) { return null; }
  }

  /** The classic pieces this turn ordered: those that moved or attacked, then those the module reported ordered. */
  List<String> wantedOrders(Turn t) {
    List<String> out = new ArrayList<>(t.moveTo.keySet());
    for (Attack a : t.attacks) if (a.attacker != null && !out.contains(a.attacker)) out.add(a.attacker);
    List<String> units = new ArrayList<>(), leaders = new ArrayList<>();
    for (String id : out) (unit.get(id).isLeader() ? leaders : units).add(id);
    units.addAll(leaders); return units;
  }
  /** The classic unit that made this attack: of the name reported, the one nearest a target of the reported name (or
   *  the enemy unit that lost figures), where the pieces stood when movement ended; null when unknown. */
  String classicAttacker(Turn t, Attack a, Set<String> used) {
    String from = null; for (String n : a.from) if (!n.contains("Leader")) from = n;
    if (from == null) return null;
    String vsName = null; for (String n : a.vs) if (!n.contains("Leader")) { vsName = n; break; }
    String enemy = t.colour.equals("Blue") ? "Red" : "Blue", hit = null;
    for (Event e : a.after) if ((e.type == Type.FIGURES || e.type == Type.GONE) && unit.containsKey(e.id) && unit.get(e.id).colour.equals(enemy)) { hit = e.id; break; }
    String best = null; int bd = Integer.MAX_VALUE;
    for (ClassicLog.Unit u : log.units) {
      if (!u.colour.equals(t.colour) || u.isLeader() || cls.get(u.id)[3] == 1 || !kindKey(u.kind).equals(kindKey(from))) continue;
      int[] pu = placeAfterMoves(t, u.id);
      int extra = used.contains(u.id) ? 50 : 0;   // a unit battles once: another of the name first
      for (ClassicLog.Unit v : log.units) {
        if (!v.colour.equals(enemy) || v.isLeader() || cls.get(v.id)[3] == 1) continue;
        if (vsName != null ? !kindKey(v.kind).equals(kindKey(vsName)) : hit != null && !v.id.equals(hit)) continue;
        int[] pv = placeAfterMoves(t, v.id);
        int dd = Board.distance(Board.hex(pu[0], pu[1]), Board.hex(pv[0], pv[1])) + extra;
        if (dd < bd) { bd = dd; best = u.id; }
      }
    }
    return best;
  }
  int[] placeAfterMoves(Turn t, String id) { int[] m = t.moveTo.get(id); return m != null ? m : cls.get(id); }
  /** A classic piece of this colour with this name: one in the list if any, else the nearest to a hex (or any). */
  String byName(String colour, String name, int[] near, Collection<String> prefer) {
    String best = null; int bd = Integer.MAX_VALUE;
    for (ClassicLog.Unit u : log.units) {
      if (!u.colour.equals(colour) || cls.get(u.id)[3] == 1) continue;
      boolean fits = u.isLeader() ? name.contains("Leader") || key(name).equals(key(u.leader)) : key(u.kind).equals(key(name)) || kindKey(u.kind).equals(kindKey(name));
      if (!fits) continue;
      int[] s = cls.get(u.id);
      int dist = (prefer != null && prefer.contains(u.id) ? 0 : 1000) + (near == null ? 0 : Board.distance(Board.hex(s[0], s[1]), Board.hex(near[0], near[1])));
      if (dist < bd) { bd = dist; best = u.id; }
    }
    return best;
  }
  static String kindKey(String s) { String k = key(s); return k.contains("bodyguard") ? "bodyguard" : k.contains("lev") ? "levy" : k; }

  /** The attack the classic players made, as this module's ATTACK (or BONUS_ATTACK) on the hex, or null (its rolls
   *  then leave the steer). The attacker is the last unit the classic module reported attacking from (a player who
   *  clicked one unit, then another, attacked with the second); without a reported target, the enemy unit that lost
   *  figures after the roll, or else any target the rules allow. */
  Action attack(Decision d, Turn t, Attack a, boolean bonus) {
    String from = null;
    for (String n : a.from) if (!n.contains("Leader")) from = n;
    if (from == null) { if (!bonus) skipRolls(a); return null; }
    Set<String> ordered = new HashSet<>(wantedOrders(t));
    String vsName = null; for (String n : a.vs) if (!n.contains("Leader")) { vsName = n; break; }
    String enemy = t.colour.equals("Blue") ? "Red" : "Blue";
    String hitId = null;
    if (vsName == null) for (Event e : a.after) if ((e.type == Type.FIGURES || e.type == Type.GONE) && unit.containsKey(e.id) && unit.get(e.id).colour.equals(enemy) && !unit.get(e.id).isLeader()) { hitId = e.id; break; }
    // every pairing of a classic attacker of that name with a target (of that name; or the one hit; or any), nearest first
    List<String[]> pairs = new ArrayList<>();
    for (ClassicLog.Unit u : log.units) {
      if (!u.colour.equals(t.colour) || u.isLeader() || cls.get(u.id)[3] == 1 || !kindKey(u.kind).equals(kindKey(from))) continue;
      if (vsName == null && hitId == null) { pairs.add(new String[] { u.id, null }); continue; }
      for (ClassicLog.Unit v : log.units) {
        if (!v.colour.equals(enemy) || v.isLeader() || cls.get(v.id)[3] == 1) continue;
        if (vsName != null ? !kindKey(v.kind).equals(kindKey(vsName)) : !v.id.equals(hitId)) continue;
        pairs.add(new String[] { u.id, v.id });
      }
    }
    pairs.sort(Comparator.comparingInt((String[] p) -> p[0].equals(a.attacker) ? 0 : ordered.contains(p[0]) ? 1 : 2).thenComparingInt(p -> {
      Piece x = ue(p[0]), y = p[1] == null ? null : ue(p[1]); return x == null || y == null || x.hex == null || y.hex == null ? 99 : Board.distance(x.hex, y.hex); }));
    String[] firstRefused = null;
    for (String[] p : pairs) {
      Piece x = ue(p[0]); if (x == null || x.gone || x.hex == null) continue;
      if (p[1] == null) {   // no target known: any the rules allow
        if (bonus) { if (d.subject == x.id && !d.hexes.isEmpty()) { t.current = a; return new Action(Action.Type.BONUS_ATTACK, d.hexes.get(0).toString()); } continue; }
        if (d.pieces.contains(x.id) && !g.targets(x).isEmpty()) { t.current = a; return new Action(Action.Type.ATTACK, String.valueOf(x.id), g.targets(x).get(0).toString()); }
        continue;
      }
      Piece y = ue(p[1]); if (y == null || y.gone || y.hex == null) continue;
      if (bonus) { if (d.subject == x.id && d.hexes.contains(y.hex)) { t.current = a; return new Action(Action.Type.BONUS_ATTACK, y.hex.toString()); } continue; }
      if (d.pieces.contains(x.id) && g.targets(x).contains(y.hex)) { t.current = a; return new Action(Action.Type.ATTACK, String.valueOf(x.id), y.hex.toString()); }
      if (firstRefused == null) firstRefused = new String[] { String.valueOf(x.id), y.hex.toString() };
    }
    if (bonus) return null;
    if (firstRefused != null) {   // the rules refuse the attack: told, and its dice rolled as the classic player rolled them (no hits taken here: the turn's end puts the blocks right)
      Piece x = g.piece(Integer.parseInt(firstRefused[0])); Piece y = g.unitAt(Board.parse(firstRefused[1]));
      note(t, g.whyNoAttack(x, Board.parse(firstRefused[1])), x.id);
      Roll r = rolls.peek();
      if (r != null && r.colour.equals(t.colour) && y != null && tryApply(new Action(Action.Type.OVERRIDE, "ROLL", String.valueOf(r.faces.size()), String.valueOf(x.id), String.valueOf(y.id)))) {
        Event first = null; for (Event e : a.after) if (e.type == Type.ROLL) { first = e; break; }
        for (Event e : a.after) if (e.type == Type.ROLL && e != first && !rolls.isEmpty()) rolls.poll();   // its battle back with it
        return null;
      }
    }
    skipRolls(a);
    return null;
  }
  /** A rules note in the battle log now (once a turn for each rule and piece): why the correction after it is made. */
  void note(Turn t, String why, int pieceId) {
    String w = why == null ? "-" : why, k = w + "|" + pieceId;
    if (t.noted.contains(k)) return;
    if (tryApply(new Action(Action.Type.OVERRIDE, "NOTE", w, String.valueOf(pieceId)))) { t.noted.add(k); res.notes++; t.notes.add(new String[] { w, String.valueOf(pieceId) }); }
  }
  /** An attack the rules refuse: its rolls are not this module's, so they leave the steer. */
  void skipRolls(Attack a) { for (Event e : a.after) if (e.type == Type.ROLL && !rolls.isEmpty()) rolls.poll(); }

  /** The classic piece did not move in the rest of this turn. */
  boolean stays(Turn t, String id) { int[] now = cls.get(id), e = end(t, id), mv = t.moveTo.get(id); int c = mv != null ? mv[0] : now[0], r = mv != null ? mv[1] : now[1]; return e[3] == 0 && e[0] == c && e[1] == r; }
  /** The classic piece's place at the end of this turn. */
  int[] end(Turn t, String id) {
    int[] s = cls.get(id).clone();
    for (Event e : t.ev) if (id.equals(e.id)) { if (e.type == Type.MOVE) { s[0] = e.c; s[1] = e.r; } else if (e.type == Type.GONE) s[3] = 1; else if (e.type == Type.FIGURES) s[2] = e.n; }
    return s;
  }
  /** Of the decision's hexes, the one nearest where its piece ended in the classic turn. */
  Hex nearest(Decision d, Turn t) {
    if (d.hexes.isEmpty()) return null;
    Piece p = d.subject > 0 ? g.piece(d.subject) : null; String id = p == null ? null : classicOf.get(p.id);
    if (id == null) return d.hexes.get(0);
    int[] e = end(t, id); Hex want = Board.hex(e[0], e[1]);
    Hex best = d.hexes.get(0); int bd = Integer.MAX_VALUE;
    for (Hex h : d.hexes) { int dd = Board.distance(h, want); if (dd < bd) { bd = dd; best = h; } }
    return best;
  }

  /** The plain answer when the classic game gives none: finish the step, decline, or the first choice. */
  Action fallback(Decision d) {
    switch (d.kind) {
      case PLAY_CARD: return d.cards.isEmpty() ? null : new Action(Action.Type.PLAY_CARD, d.cards.get(0).name());
      case ORDER: return new Action(Action.Type.ORDERS_DONE);
      case MOVE: return new Action(Action.Type.MOVES_DONE);
      case COMBAT: return new Action(Action.Type.COMBAT_DONE);
      case ADVANCE: case BONUS_ATTACK: return new Action(Action.Type.DECLINE);
      case DRAGON: case DRAGON_DISCARD: return new Action(Action.Type.DECLINE);
      case SELECT_PIECE: return d.canDecline ? new Action(Action.Type.DECLINE) : d.pieces.isEmpty() ? null : new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(0)));
      case IGNORE_FLAGS: return new Action(Action.Type.IGNORE_FLAGS, "0");
      case LEADER_CHECK: return new Action(Action.Type.ROLL);
      case CHOOSE_CARD: return d.cards.isEmpty() ? null : new Action(Action.Type.CHOOSE_CARD, d.cards.get(0).name());
      default: {
        Action a = new RandomPlayer(new Random(0)).choose(g);
        return a;
      }
    }
  }

  // ---------------------------------------------------------------- end of turn: the board as the classic game had it

  String summary(Turn t, int fixes) {
    StringBuilder b = new StringBuilder("turn " + res.turns + " (" + t.colour + ", " + (t.card == null ? "no card" : t.card.title) + "): " + fixes + " end corrections");
    for (String[] n : t.notes) b.append("; ").append(n[0]).append(n[1].equals("-") ? "" : " #" + n[1]);
    return b.toString();
  }
  /** The classic game's last turn: its players stopped there, often without setting the winning banner. */
  boolean finalTurn;
  void correct(Turn t) {
    List<Action> fixes = new ArrayList<>();
    for (ClassicLog.Unit u : log.units) {
      Piece p = ue(u.id); if (p == null) continue;
      int[] s = cls.get(u.id);
      boolean goneC = s[3] == 1, goneU = p.gone || p.hex == null;
      if (goneC && !goneU) {   // destroyed in the classic game's last turn: the rules' banners (its players often stopped without setting the winning one), unless they set them
        boolean set = !finalTurn; for (Event e : t.ev) if (e.type == Type.BANNERS && side(e.colour) == p.side.other()) set = true;
        fixes.add(new Action(Action.Type.OVERRIDE, set ? "REMOVE" : "KILL", String.valueOf(p.id))); continue; }
      if (goneC) continue;
      Hex h = Board.hex(s[0], s[1]);
      if (!g.board.onBoard(h)) continue;
      if (goneU) { fixes.add(new Action(Action.Type.OVERRIDE, "BACK", String.valueOf(p.id), h.toString())); if (!p.isLeader() && s[2] > 0 && s[2] != Math.max(p.kind.blocks, p.startBlocks)) fixes.add(new Action(Action.Type.OVERRIDE, "BLOCKS", String.valueOf(p.id), String.valueOf(s[2]))); continue; }
      if (!h.equals(p.hex)) fixes.add(new Action(Action.Type.OVERRIDE, "PLACE", String.valueOf(p.id), h.toString()));
      if (!p.isLeader() && s[2] > 0 && s[2] != p.blocks) fixes.add(new Action(Action.Type.OVERRIDE, "BLOCKS", String.valueOf(p.id), String.valueOf(s[2])));
    }
    Set<String> reported = new HashSet<>(); for (Event e : t.ev) if (e.type == Type.BANNERS) reported.add(e.colour);
    for (Map.Entry<String, Integer> e : bannersNow.entrySet()) {   // banners: in a turn the classic module reported them (players clicked the banner)
      if (!reported.contains(e.getKey())) continue;
      Side sd = side(e.getKey());
      if (sd != null && e.getValue() != g.banners(sd)) fixes.add(new Action(Action.Type.OVERRIDE, "BANNERS", sd.name(), String.valueOf(e.getValue())));
    }
    if (fixes.isEmpty()) { if (!t.notes.isEmpty()) { res.correctedTurns++; res.report.add(summary(t, 0)); } return; }
    res.correctedTurns++;
    if (tryApply(new Action(Action.Type.OVERRIDE, "NOTE", "-", "-"))) res.notes++;   // the turn's end as the classic game had it
    // places first, one piece at a time: a piece may have to wait for another to leave its hex
    List<Action> left = new ArrayList<>(fixes);
    for (int pass = 0; pass < 4 && !left.isEmpty(); pass++)
      for (Iterator<Action> it = left.iterator(); it.hasNext(); ) if (tryApply(it.next())) { it.remove(); res.corrections++; }
    StringBuilder b = new StringBuilder(summary(t, fixes.size() - left.size()));
    if (!left.isEmpty()) b.append("; not made: ").append(left);
    if (Boolean.getBoolean("ccsbue.classicDebug")) for (Action f : fixes) { if (f.arg(0).equals("BANNERS")) { b.append("\n     ").append(f.encode()); continue; } Piece p = g.piece(Integer.parseInt(f.arg(1))); b.append("\n     ").append(f.encode()).append("  ").append(p.isLeader() ? p.name : p.kind.name()).append(" ").append(p.side); }
    res.report.add(b.toString());
  }
}
