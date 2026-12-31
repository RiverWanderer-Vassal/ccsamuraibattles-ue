// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.LessonDice;
import ccue.engine.Side;
import ccue.lesson.Lesson;
import ccue.lesson.LessonRun;
import ccue.lesson.LessonText;
import java.util.*;

/**
 * A lesson being played: Samurai Battles' battlefield, actions and goals on core's step machine (ccue.lesson.LessonRun,
 * the Napoleonics tutorial's lessons learned; Mark, 31 Dec 2026: "generic stuff should be core"). The other side answers
 * by a fixed policy (never a computer player: the Guest Module has none; it plays no Dragon card). Game lines:
 * "dragons: SIDE CARD..." (the Dragon cards a side holds at the start, none unless given) and "honor: SIDE N".
 */
public final class LessonGame extends LessonRun<Game, Action> {
  public final Side player;

  /** The lessons in the module (ccsbue/lessons/index.txt, in order), in the module's language (core LessonText). */
  public static final LessonText TEXT = new LessonText("ccsbue/lessons/", Text::resource);
  public static List<Lesson> library() { return TEXT.library(); }

  public LessonGame(Lesson l) { super(l); player = Side.valueOf(l.player); begin(); }

  @Override protected Game fresh(LessonDice dice) {
    Game g = new Game(Scenario.parse(lesson.scenario), dice);
    g.noRestore = true;
    Action st = Game.startAction(new TreeSet<>(lesson.options));
    // written before these: the steps press Finish combat ("if it is shown") and then End turn, and a unit that stays
    // battles back by itself; a lesson that names the option in its options gets it
    for (String o : new String[] { Game.COMBAT_ENDS, Game.BB_ASK }) if (!lesson.options.contains(o)) st.args.remove(o);
    g.apply(st);
    for (Map.Entry<String, List<String>> e : lesson.hands.entrySet()) {
      Side s = Side.valueOf(e.getKey()); List<Card> h = g.hands.get(s);
      g.deck.addAll(h); h.clear();
      for (String c : e.getValue()) { Card k = Card.valueOf(c); g.deck.remove(k); h.add(k); }
    }
    Map<String, List<String>> dragons = lesson.sideLists("dragons");
    for (Side s : Side.values()) {   // Dragon cards: only those the lesson gives (none unless it says)
      List<Dragon> h = g.dragonHands.get(s); g.dragonDeck.addAll(h); h.clear();
      for (String c : dragons.getOrDefault(s.name(), Collections.emptyList())) { Dragon k = Dragon.valueOf(c); g.dragonDeck.remove(k); h.add(k); }
    }
    for (Map.Entry<String, List<String>> e : lesson.sideLists("honor").entrySet()) if (!e.getValue().isEmpty()) g.honor.put(Side.valueOf(e.getKey()), Integer.parseInt(e.getValue().get(0)));
    Decision d = g.decision();
    if (d != null && d.kind == Decision.Kind.PLAY_CARD) { d.cards.clear(); for (Card c : g.hands.get(d.side)) if (g.playable(c)) d.cards.add(c); }   // the hand offered is the lesson's
    return g;
  }
  @Override protected void startIds(Game g, Map<String, Integer> into) { for (Piece p : g.pieces()) if (p.hex != null) into.put((p.isLeader() ? "L " : "") + p.hex, p.id); }
  @Override protected Action decode(String a) { return Action.decode(a); }
  @Override protected String core(Action a) { return a.core(); }
  @Override protected void play(Game g, Action a) { g.apply(a); }
  @Override protected int historySize(Game g) { return g.historySize(); }
  @Override protected boolean playerAsked(Game g) { Decision d = g.decision(); return d != null && d.side == player && g.phase() != Game.Phase.OVER; }
  @Override protected boolean othersAsked(Game g) { Decision d = g.decision(); return d != null && d.side != null && d.side != player && g.phase() != Game.Phase.OVER; }
  @Override protected boolean over(Game g) { return g.phase() == Game.Phase.OVER; }
  @Override protected Object active(Game g) { return g.active(); }
  @Override protected boolean playerActive(Game g) { return g.active() == player; }
  /** The player's Dragon window with no card to play (a reaction pauses even then, so a hand is never given away): passed. */
  @Override protected Action playerAuto(Game g) {
    Decision d = g.decision();
    return (d.kind == Decision.Kind.DRAGON || d.kind == Decision.Kind.DRAGON_DISCARD) && d.options.isEmpty() ? new Action(Action.Type.DECLINE) : null;
  }
  @Override protected boolean leftForLesson(Game g) {
    Decision.Kind k = g.decision().kind;
    return k == Decision.Kind.PLAY_CARD || k == Decision.Kind.ORDER || k == Decision.Kind.MOVE || k == Decision.Kind.COMBAT;
  }
  /** The lesson's own next action answers the decision on show (a reply such as First Strike), not a card, order, move or attack. */
  @Override protected boolean answersDecision(String a) {
    return !(a.startsWith("PLAY_CARD|") || a.startsWith("ORDER|") || a.startsWith("MOVE|") || a.startsWith("ATTACK|") || a.startsWith("ORDERS_DONE") || a.startsWith("MOVES_DONE") || a.startsWith("COMBAT_DONE"));
  }
  @Override protected boolean otherTurnStarts(Game g) { return g.decision().kind == Decision.Kind.PLAY_CARD; }
  /** A lesson's own "Done" for a phase the game has already left (its orders were all given for it, say): nothing to do. */
  @Override protected boolean phaseOver(Game g, Action a) {
    Decision d = g.decision(); Decision.Kind k = d == null ? null : d.kind;
    switch (a.type) {
      case ORDERS_DONE: return k != Decision.Kind.ORDER;
      case MOVES_DONE: return k != Decision.Kind.MOVE;
      case COMBAT_DONE: return k != Decision.Kind.COMBAT;
      default: return false;
    }
  }
  /** The try is over: a turn has ended (the next card is to be played), or the game; a try may be the other side's turn,
   *  the player answering its attack. In combat with nothing left to battle (a flag took the target away): over too. */
  @Override protected boolean tryOver() {
    if (game == null) return false;
    Decision d = game.decision();
    if (game.phase() == Game.Phase.OVER || d == null || d.side != player) return true;
    if (d.kind == Decision.Kind.PLAY_CARD) return turnsLeft <= 1;
    if (d.kind == Decision.Kind.COMBAT && game.active() == player && turnsLeft <= 1) { for (int id : d.pieces) if (!game.targets(game.piece(id)).isEmpty()) return false; return true; }
    return false;
  }
  public Piece startPiece(String at) { Integer id = startId(at); return id == null ? null : game.piece(id); }

  /** The fixed policy: play the first card, order and move nothing, no Dragon card, no Inspire, stand, ignore every flag it
   *  may, the first hex, Honor &amp; Fortune at the end of the turn. */
  @Override protected Action answer(Game g) { return policy(g); }
  static Action policy(Game g) {
    Decision d = g.decision();
    switch (d.kind) {
      case PLAY_CARD: return new Action(Action.Type.PLAY_CARD, d.cards.get(0).name());
      case ORDER: return new Action(Action.Type.ORDERS_DONE);
      case MOVE: return new Action(Action.Type.MOVES_DONE);
      case COMBAT: return new Action(Action.Type.COMBAT_DONE);
      case RESPOND: return new Action(Action.Type.RESPOND, d.options.contains("STAND") ? "STAND" : d.options.get(0));
      case CHOOSE: return new Action(Action.Type.RESPOND, d.options.contains("BATTLE_BACK") ? "BATTLE_BACK" : d.options.get(0));   // the lesson's other side battles back, no token spent
      case PREROLL: return new Action(Action.Type.RESPOND, "ROLL");
      case END_CHOICE: return new Action(Action.Type.RESPOND, d.options.contains("HONOR") ? "HONOR" : d.options.get(0));
      case DRAGON: case DRAGON_DISCARD: return new Action(Action.Type.DECLINE);
      case IGNORE_FLAGS: return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max));
      case RETREAT: return new Action(Action.Type.RETREAT, d.hexes.get(0).toString());
      case LEADER_RETREAT: return new Action(Action.Type.LEADER_RETREAT, d.hexes.isEmpty() ? d.options.get(0) : d.hexes.get(0).toString());
      case ADVANCE: return d.canDecline ? new Action(Action.Type.DECLINE) : new Action(Action.Type.ADVANCE, d.hexes.get(0).toString());
      case BONUS_ATTACK: return new Action(Action.Type.DECLINE);
      case LEADER_CHECK: return new Action(Action.Type.ROLL);
      case SELECT_PIECE: return d.canDecline || d.pieces.isEmpty() ? new Action(Action.Type.DECLINE) : new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(0)));
      case SELECT_HEX: return new Action(Action.Type.SELECT_HEX, d.hexes.get(0).toString());
      case CHOOSE_CARD: return new Action(Action.Type.CHOOSE_CARD, d.cards.get(0).name());
      default: throw new IllegalStateException("No answer for " + d);
    }
  }

  // ---------------------------------------------------------------- goals and checks
  /**
   * The game's goals and checks (core adds "none", "seen", "did", "not", "and", "or"): "played CARD [CARD...]";
   * "ordered @x,y [@x,y...]"; "eliminated @x,y"; "lost @x,y N" (N blocks or more lost, or gone); "occupy x,y"; "inrange N"
   * (N of the player's ordered units could battle an enemy now); "banners N"; "orders N"; "honor N" (Honor &amp; Fortune
   * tokens); "dragons N" (Dragon cards held); "dragonplayed [CARD...]"; "at @x,y HEX"; "moved @x,y"; "retreated @x,y";
   * "intact @x,y"; "battled @x,y" (the unit has battled this turn, or is gone); "full @x,y" (back to full strength); "turn" (the player's turn is over); "ended" (the turn under way
   * when the try began is over); "enemylost N"; "deciding KIND" (the player is asked for a decision of that kind).
   */
  @Override protected boolean holdsGame(String c, String[] w) {
    switch (w[0]) {
      case "deciding": { Decision d = game.decision(); return d != null && d.side == player && d.kind.name().equals(w[1]); }
      case "played": { Card p = game.played(); if (p == null) return false; for (int i = 1; i < w.length; i++) if (p.name().equals(w[i])) return true; return false; }
      case "ordered": { for (int i = 1; i < w.length; i++) { Piece p = startPiece(w[i]); if (p == null || !p.ordered) return false; } return true; }
      case "eliminated": { Piece p = startPiece(w[1]); return p != null && (p.gone || p.hex == null); }
      case "lost": { Piece p = startPiece(w[1]); if (p == null) return false; return p.gone || p.hex == null || p.startBlocks - p.blocks >= Integer.parseInt(w[2]); }
      case "occupy": { Piece u = game.unitAt(Board.parse(w[1])); return u != null && u.side == player; }
      case "inrange": {
        int n = 0;
        for (Piece p : game.pieces()) if (p.side == player && !p.gone && p.hex != null && !p.isLeader() && p.ordered && !Combat.targets(game, p).isEmpty()) n++;
        return n >= Integer.parseInt(w[1]);
      }
      case "banners": return game.banners(player) >= Integer.parseInt(w[1]);
      case "honor": return game.honor(player) >= Integer.parseInt(w[1]);
      case "dragons": return game.dragonHand(player).size() >= Integer.parseInt(w[1]);
      case "dragonplayed": { Dragon p = game.dragonPlayed(player); if (p == null) return false; if (w.length == 1) return true; for (int i = 1; i < w.length; i++) if (p.name().equals(w[i])) return true; return false; }
      case "at": { Piece p = startPiece(w[1]); return p != null && !p.gone && p.hex != null && p.hex.equals(Board.parse(w[2])); }
      case "moved": { Piece p = startPiece(w[1]); return p != null && (p.gone || p.hex == null || !p.hex.equals(Board.parse(w[1].replace("@L", "").replace("@", "")))); }
      case "retreated": { Piece p = startPiece(w[1]); return p != null && !p.gone && p.hex != null && !p.hex.equals(Board.parse(w[1].replace("@L", "").replace("@", ""))); }
      case "battled": { Piece p = startPiece(w[1]); return p != null && (p.gone || p.hex == null || p.battled); }
      case "intact": { Piece p = startPiece(w[1]); return p != null && !p.gone && p.hex != null && p.blocks >= p.startBlocks; }
      case "full": { Piece p = startPiece(w[1]); return p != null && !p.gone && p.hex != null && p.blocks >= p.kind.blocks; }
      case "turn": return game.active() != player;
      case "ended": { Decision d = game.decision(); return game.phase() == Game.Phase.OVER || d != null && d.kind == Decision.Kind.PLAY_CARD && game.historySize() > tryStart; }
      case "enemylost": { int n = 0; for (Piece p : game.pieces()) if (p.side != player && !p.isLeader()) n += p.gone || p.hex == null ? p.startBlocks : Math.max(0, p.startBlocks - p.blocks); return n >= Integer.parseInt(w[1]); }
      case "orders": { int n = 0; for (Piece p : game.pieces()) if (p.side == player && !p.gone && p.ordered) n++; return n >= Integer.parseInt(w[1]); }
      default: throw new IllegalArgumentException("unknown condition: " + c);
    }
  }

  // ---------------------------------------------------------------- tests: playing a lesson through
  /** The player's possible actions now (for the tests, which play each step through with the first that fits). */
  @Override   public List<Action> candidates() {
    List<Action> l = new ArrayList<>(); Decision d = game.decision(); if (d == null) return l;
    switch (d.kind) {
      case PLAY_CARD: for (Card c : d.cards) l.add(new Action(Action.Type.PLAY_CARD, c.name())); break;
      case ORDER:
        for (int id : d.pieces) l.add(new Action(Action.Type.ORDER, String.valueOf(id)));
        for (Piece p : game.pieces()) if (p.ordered && game.canUnorder(p)) l.add(new Action(Action.Type.UNORDER, String.valueOf(p.id)));
        l.add(new Action(Action.Type.ORDERS_DONE)); break;
      case MOVE: for (int id : d.pieces) for (Board.Hex h : game.destinations(game.piece(id)).keySet()) l.add(new Action(Action.Type.MOVE, String.valueOf(id), h.toString())); l.add(new Action(Action.Type.MOVES_DONE)); break;
      case COMBAT: for (int id : d.pieces) for (Board.Hex h : game.targets(game.piece(id))) l.add(new Action(Action.Type.ATTACK, String.valueOf(id), h.toString())); l.add(new Action(Action.Type.COMBAT_DONE)); break;
      case RESPOND: case CHOOSE: case PREROLL: case END_CHOICE:
        for (String o : d.options) l.add(o.equals("INSPIRE") ? new Action(Action.Type.INSPIRE) : new Action(Action.Type.RESPOND, o)); break;
      case DRAGON: case DRAGON_DISCARD: for (String o : d.options) l.add(new Action(Action.Type.DRAGON, o)); l.add(new Action(Action.Type.DECLINE)); break;
      case IGNORE_FLAGS: for (int i = 0; i <= d.max; i++) l.add(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(i))); break;
      case RETREAT: for (Board.Hex h : d.hexes) l.add(new Action(Action.Type.RETREAT, h.toString())); break;
      case LEADER_RETREAT: for (Board.Hex h : d.hexes) l.add(new Action(Action.Type.LEADER_RETREAT, h.toString())); for (String o : d.options) l.add(new Action(Action.Type.LEADER_RETREAT, o)); break;
      case ADVANCE: for (Board.Hex h : d.hexes) l.add(new Action(Action.Type.ADVANCE, h.toString())); if (d.canDecline) l.add(new Action(Action.Type.DECLINE)); break;
      case BONUS_ATTACK: for (Board.Hex h : d.hexes) l.add(new Action(Action.Type.BONUS_ATTACK, h.toString())); l.add(new Action(Action.Type.DECLINE)); break;
      case SELECT_PIECE: for (int id : d.pieces) l.add(new Action(Action.Type.SELECT_PIECE, String.valueOf(id))); if (d.canDecline) l.add(new Action(Action.Type.DECLINE)); break;
      case SELECT_HEX: for (Board.Hex h : d.hexes) l.add(new Action(Action.Type.SELECT_HEX, h.toString())); break;
      case CHOOSE_CARD: for (Card c : d.cards) l.add(new Action(Action.Type.CHOOSE_CARD, c.name())); break;
      case LEADER_CHECK: l.add(new Action(Action.Type.ROLL)); break;
      default: l.add(policy(game));
    }
    return l;
  }
}
