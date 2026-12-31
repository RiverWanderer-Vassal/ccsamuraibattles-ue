// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccsbue.lessons.Lesson;
import ccue.engine.Side;
import java.util.*;

/**
 * A lesson being played (the interactive tutorial, ported from CCA UE's LessonGame; Mark, 31 Dec 2026): its own
 * battlefield and hands, the player's actions checked against the step, the other side answered by a fixed policy
 * (scripted, never a computer player: the Guest Module has none; it plays no Dragon card), and the Try it yourself's goal. The game is rebuilt
 * from the lesson and the actions so far for Restart and Try again; with the lesson's seed the dice of the steps come out
 * the same every time, and each Try it yourself rolls fresh dice when it is begun (core's LessonDice).
 */
public final class LessonGame {
  public enum Result { REFUSED, ACCEPTED, STEP_DONE, TRY_SUCCESS, TRY_OVER }

  public final Lesson lesson;
  public final Side player;
  public Game game;
  /** Every action applied after the lesson's set-up (the player's, the lesson's own and the other side's answers). */
  public final List<Action> applied = new ArrayList<>();
  /** The step on show (steps.size(): the try), the line of it reached and how many times that line has been made. */
  public int step, line, made;
  /** The step's actions are all made: its "done" text and Next are showing. */
  public boolean stepDone;
  /** The try: under way, and where it began (applied.size()). */
  public boolean trying; int tryFrom; boolean tryFixed;
  /** Pieces by the hex they start on ("x,y" -> id; leaders under "L x,y"). */
  final Map<String, Integer> startIds = new HashMap<>();
  /** Where each step began (applied.size()). */
  final List<Integer> stepFrom = new ArrayList<>();
  public String hint = "";

  /** The rule-book lessons in the module (ccsbue/lessons/index.txt, in order); none if the files are missing. */
  public static List<Lesson> library() {
    List<Lesson> l = new ArrayList<>();
    String idx = Text.resource("ccsbue/lessons/index.txt");
    for (String id : idx == null ? new String[0] : idx.split("\\s+")) {
      if (id.isEmpty() || id.startsWith("#")) continue;
      String t = Text.resource("ccsbue/lessons/" + id + ".txt"); if (t != null) l.add(Lesson.parse(localized(id, t)));
    }
    return l;
  }

  /** The language the lessons are shown in ("de", "ja"…; "en" or empty: English). The UI sets it with its own. */
  public static volatile String language = "en";
  /** The lines a lesson's translation replaces: what the player reads. Everything else (steps, actions, what a step
   *  lights or waits for) stays the English file's, so a translation can never change what a step asks for. */
  static final java.util.regex.Pattern READ = java.util.regex.Pattern.compile("^(\\s*(?:title|rules|say|done|todo|hint|success):\\s*)(.*?)\\s*$");
  /** A lesson in the player's language, as CCN UE's (LessonGame.localized; Mark, 22 Dec 2026: "lessons in the selected
   *  language are pretty important"): its translation, ccsbue/lessons/&lt;id&gt;_&lt;lang&gt;.txt, holds lines
   *  "&lt;key&gt;: &lt;text&gt;", the key being {@link #lineKey} of the English text it translates (tools/i18n/lessons.py).
   *  An English line with no key in it stays English; a lesson with no translation is the English one. */
  public static String localized(String id, String english) {
    String lang = language;
    if (english == null || lang == null || lang.isEmpty() || lang.startsWith("en")) return english;
    String tr = Text.resource("ccsbue/lessons/" + id + "_" + lang.toLowerCase(Locale.ROOT) + ".txt");
    if (tr == null) return english;
    Map<String, String> by = new HashMap<>();
    for (String raw : tr.split("\\r?\\n")) {
      String s = raw.trim(); if (s.isEmpty() || s.startsWith("#")) continue;
      int k = s.indexOf(':'); if (k != 8) continue;
      String v = s.substring(k + 1).trim(); if (!v.isEmpty()) by.put(s.substring(0, k).toLowerCase(Locale.ROOT), v);
    }
    if (by.isEmpty()) return english;
    StringBuilder out = new StringBuilder(); boolean scen = false;
    for (String raw : english.split("\\r?\\n", -1)) {
      String s = raw.trim();
      if (scen) { if (s.equals("end")) scen = false; out.append(raw).append('\n'); continue; }
      if (s.equals("scenario:")) { scen = true; out.append(raw).append('\n'); continue; }
      java.util.regex.Matcher m = READ.matcher(raw);
      String t = m.matches() ? by.get(lineKey(m.group(2))) : null;
      out.append(t == null ? raw : m.group(1) + t).append('\n');
    }
    return out.toString();
  }
  /** The key of an English line's text: the first 8 hex digits of its SHA-1 (tools/i18n/lessons.py makes the same). */
  public static String lineKey(String english) {
    try {
      byte[] h = java.security.MessageDigest.getInstance("SHA-1").digest(english.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder b = new StringBuilder(); for (int i = 0; i < 4; i++) b.append(String.format("%02x", h[i] & 0xff));
      return b.toString();
    } catch (java.security.NoSuchAlgorithmException e) { return ""; }
  }
  public LessonGame(Lesson l) {
    lesson = l; player = Side.valueOf(l.player);
    game = fresh();
    if (game != null) for (Piece p : game.pieces()) if (p.hex != null) startIds.put((p.isLeader() ? "L " : "") + p.hex, p.id);
    for (String a : l.pre) apply0(Action.decode(resolve(a)));   // part of the set-up: not undone by Restart
    stepFrom.add(0);
    enterStep();
  }

  /** The dice: the lesson's seed, then from the try's start a seed of the try's own (core's LessonDice). */
  ccue.engine.LessonDice dice;
  /** The game's history size when the try began (its "ended": a turn has ended since). */
  int tryStart;
  /** The seed of the try begun last (a new one each time it is begun). */
  long trySeed;
  /** The battlefield as the lesson sets it: the game started with the lesson's options, the hands dealt as written. */
  Game fresh() {
    dice = new ccue.engine.LessonDice(lesson.seed);
    if (lesson.inModule()) return null;   // the module course: no battlefield of its own
    Game g = new Game(Scenario.parse(lesson.scenario), dice);
    g.noRestore = true;
    g.start(new TreeSet<>(lesson.options));
    for (Map.Entry<String, List<String>> e : lesson.hands.entrySet()) {
      Side s = Side.valueOf(e.getKey()); List<Card> h = g.hands.get(s);
      g.deck.addAll(h); h.clear();
      for (String c : e.getValue()) { Card k = Card.valueOf(c); g.deck.remove(k); h.add(k); }
    }
    for (Side s : Side.values()) {   // Dragon cards: only those the lesson gives (none unless it says)
      List<Dragon> h = g.dragonHands.get(s); g.dragonDeck.addAll(h); h.clear();
      for (String c : lesson.dragons.getOrDefault(s.name(), Collections.emptyList())) { Dragon k = Dragon.valueOf(c); g.dragonDeck.remove(k); h.add(k); }
    }
    for (Map.Entry<String, Integer> e : lesson.honor.entrySet()) g.honor.put(Side.valueOf(e.getKey()), e.getValue());
    Decision d = g.decision();
    if (d != null && d.kind == Decision.Kind.PLAY_CARD) { d.cards.clear(); for (Card c : g.hands.get(d.side)) if (g.playable(c)) d.cards.add(c); }   // the hand offered is the lesson's
    return g;
  }
  /** A set-up action ("pre:"), with the other side's answers to it. */
  void apply0(Action a) { if (!phaseOver(a)) game.apply(a); }
  /** Rebuild the game with the first n applied actions (Restart, Try again, the step's own restart). */
  public void rebuild(int n) {
    List<Action> keep = new ArrayList<>(applied.subList(0, Math.min(n, applied.size())));
    applied.clear(); game = fresh();
    if (game == null) return;
    for (String a : lesson.pre) apply0(Action.decode(resolve(a)));
    for (Action a : keep) {
      if (inTry() && applied.size() == tryFrom) dice.switchTo(trySeed);
      game.apply(Action.decode(a.core())); applied.add(a);
    }
    if (inTry() && applied.size() <= tryFrom) dice.switchTo(trySeed);
  }
  /** "@x,y" (the unit that starts on x,y) and "@Lx,y" (the Leader) as piece numbers. */
  public String resolve(String pattern) {
    StringBuilder b = new StringBuilder();
    for (String f : pattern.split("\\|", -1)) {
      if (b.length() > 0) b.append('|');
      if (f.startsWith("@L")) { Integer id = startIds.get("L " + f.substring(2)); b.append(id == null ? f : String.valueOf(id)); }
      else if (f.startsWith("@")) { Integer id = startIds.get(f.substring(1)); b.append(id == null ? f : String.valueOf(id)); }
      else b.append(f);
    }
    return b.toString();
  }
  public Piece startPiece(String at) { Integer id = startIds.get(at.startsWith("@L") ? "L " + at.substring(2) : at.substring(1)); return id == null ? null : game.piece(id); }

  // ---------------------------------------------------------------- steps

  public boolean inTry() { return step >= lesson.steps.size(); }
  public Lesson.Step current() { return inTry() ? null : lesson.steps.get(step); }
  /** The lesson's own actions at the start of a line ("auto"), and the other side's answers, until the player is asked. */
  void enterStep() { stepDone = false; line = 0; made = 0; waitsSeen.clear(); advanceAutos(); }
  void advanceAutos() {
    Lesson.Step st = current(); if (st == null) return;
    if (game == null) { stepDone = st.lines.isEmpty() && waitsMet(); return; }
    answerOthers(autoNext(st));
    while (line < st.lines.size() && (st.lines.get(line).auto || (st.lines.get(line).count < 0 && !asked(st.lines.get(line))))) {
      Lesson.Line ln = st.lines.get(line);
      if (ln.auto) for (int i = 0; i < ln.count; i++) { Action a = Action.decode(resolve(ln.alternatives.get(0))); if (!phaseOver(a)) apply(a); }
      line++; made = 0;
      answerOthers(autoNext(st));
    }
    if (line >= st.lines.size()) stepDone = waitsMet();
  }

  // ---------------------------------------------------------------- the module course's signals (core Coach)

  /** A wait pattern in words ("click:key:ui.x" -> "click:" + its text): set by the UI, which has the words. */
  public static java.util.function.UnaryOperator<String> resolveWait = p -> p;
  /** The step's wait lines seen so far (by index), and every signal seen during the try. */
  public final Set<Integer> waitsSeen = new HashSet<>();
  public final Set<String> seenInTry = new LinkedHashSet<>();
  boolean waitsMet() { Lesson.Step st = current(); return st == null || waitsSeen.size() >= st.waits.size(); }
  /**
   * A signal from the module (a button pressed, a window opened, the battlefield zoomed...): a wait line it fits is seen,
   * and the step is done once every wait line is seen and its actions made. In the try, it counts for "seen" goals.
   */
  public Result signal(String sig) {
    if (inTry()) {
      if (!trying) return Result.REFUSED;
      seenInTry.add(sig);
      if (goalMet()) { trying = false; return Result.TRY_SUCCESS; }
      return Result.ACCEPTED;
    }
    Lesson.Step st = current(); if (st == null || stepDone) return Result.REFUSED;
    boolean hit = false;
    for (int i = 0; i < st.waits.size() && !hit; i++) {
      if (waitsSeen.contains(i)) continue;
      for (String p : st.waits.get(i)) if (Lesson.signalMatches(sig, resolveWait.apply(p))) { waitsSeen.add(i); hit = true; break; }
    }
    if (!hit) return Result.REFUSED;
    stepDone = line >= st.lines.size() && waitsMet();
    return stepDone ? Result.STEP_DONE : Result.ACCEPTED;
  }
  /** A lesson's own "Done" for a phase the game has already left (its orders were all given for it, say): nothing to do. */
  boolean phaseOver(Action a) {
    Decision d = game.decision(); Decision.Kind k = d == null ? null : d.kind;
    switch (a.type) {
      case ORDERS_DONE: return k != Decision.Kind.ORDER;
      case MOVES_DONE: return k != Decision.Kind.MOVE;
      case COMBAT_DONE: return k != Decision.Kind.COMBAT;
      default: return false;
    }
  }
  /** The game asks the player now for an action this line allows (its "x+" goes on while it does). */
  boolean asked(Lesson.Line ln) {
    Decision d = game.decision(); if (d == null || d.side != player) return false;
    for (Action a : candidates()) for (String p : ln.alternatives) if (Lesson.matches(a.core(), resolve(p))) return true;
    return false;
  }
  /** An action applied; one the engine refuses leaves the lesson as it was (rebuilt), and the refusal is passed on. */
  void apply(Action a) {
    try { game.apply(a); }
    catch (RuntimeException e) { rebuild(applied.size()); throw e instanceof IllegalArgumentException ? (IllegalArgumentException) e : new IllegalArgumentException(e.toString(), e); }
    applied.add(a);
  }

  /** The player's action: checked against the step (refused with the step's text as the hint), or free in the try. */
  public Result act(Action a) {
    if (game == null || game.decision() == null || game.decision().side != player) { hint = ""; return Result.REFUSED; }
    if (inTry()) {
      if (!trying) { hint = ""; return Result.REFUSED; }
      apply(a); answerOthers();
      if (goalMet()) { trying = false; return Result.TRY_SUCCESS; }
      if (tryOver()) { trying = false; return Result.TRY_OVER; }
      return Result.ACCEPTED;
    }
    Lesson.Step st = current();
    if (stepDone || st.isRead()) { hint = "next"; return Result.REFUSED; }
    if (line >= st.lines.size()) { hint = st.todo.isEmpty() ? st.say : st.todo; return Result.REFUSED; }   // its actions made: it waits for something in the module
    Lesson.Line ln = st.lines.get(line);
    String core = a.core(); boolean ok = false;
    for (String p : ln.alternatives) if (Lesson.matches(core, resolve(p))) ok = true;
    if (!ok) { hint = st.say; return Result.REFUSED; }
    apply(a);
    if (ln.count < 0 && !asked(ln)) answerOthers(true);   // an "x+" line goes on past the other side's replies in between (its Battle Back roll)
    if (ln.count < 0 ? !asked(ln) : ++made >= ln.count) { line++; made = 0; }
    advanceAutos();
    return stepDone ? Result.STEP_DONE : Result.ACCEPTED;
  }
  /** Next: on to the next step (or the try). */
  public void next() {
    if (inTry()) return;
    step++; stepFrom.add(applied.size());
    if (inTry()) startTry(); else enterStep();
  }
  /** A read-only step, or one whose actions are made: Next is offered. */
  public boolean canNext() { Lesson.Step st = current(); return st != null && (st.isRead() || stepDone); }
  /** Where each try's seed comes from; tests may set it to repeat a try. */
  public static Random TRY_SEEDS = new Random();
  /** Start (or start again) the try: from the start, the set-up, or where the steps left the battlefield. */
  public void startTry() {
    Lesson.Try t = lesson.tryIt;
    if (t == null) { trying = false; return; }
    if (!tryFixed) { tryFrom = "start".equals(t.from) || "pre".equals(t.from) ? 0 : applied.size(); tryFixed = true; }
    trySeed = TRY_SEEDS.nextLong();   // fresh dice each time the try is begun
    seenInTry.clear();
    if (game == null) { trying = !"none".equals(t.goal); return; }
    rebuild(tryFrom); answerOthers();
    tryStart = game.historySize();
    trying = !"none".equals(t.goal);
  }
  public void restartStep() { if (inTry()) { startTry(); return; } int from = stepFrom.get(step); rebuild(from); enterStep(); }
  public void restartLesson() { applied.clear(); step = 0; stepFrom.clear(); stepFrom.add(0); tryFrom = 0; tryFixed = false; trying = false; rebuild(0); enterStep(); }

  // ---------------------------------------------------------------- the other side

  void answerOthers() { answerOthers(false); }
  /** The next line to come is the lesson's own action: this step's next line, or the next step's first once this one's
   *  lines are made (the other side's card, orders, moves and attacks are then left for it). */
  boolean autoNext(Lesson.Step st) {
    if (line < st.lines.size()) return st.lines.get(line).auto;
    if (step + 1 < lesson.steps.size()) { Lesson.Step nx = lesson.steps.get(step + 1); return !nx.lines.isEmpty() && nx.lines.get(0).auto; }
    return false;
  }
  /** The lesson's next own action answers the decision on show (a reply such as Evade or First Strike): left for it. */
  boolean ownAnswerNext() {
    Lesson.Step st = current(); if (st == null) return false;
    Lesson.Line ln = line < st.lines.size() ? st.lines.get(line) : null;
    if (ln == null && step + 1 < lesson.steps.size() && !lesson.steps.get(step + 1).lines.isEmpty()) ln = lesson.steps.get(step + 1).lines.get(0);
    if (ln == null || !ln.auto) return false;
    String a = ln.alternatives.get(0);
    return !(a.startsWith("PLAY_CARD|") || a.startsWith("ORDER|") || a.startsWith("MOVE|") || a.startsWith("ATTACK|") || a.startsWith("ORDERS_DONE") || a.startsWith("MOVES_DONE") || a.startsWith("COMBAT_DONE"));
  }
  /** keepPhase: stop at the other side's card, order, move or combat decision (a lesson action follows). */
  void answerOthers(boolean keepPhase) {
    for (int guard = 0; guard < 200; guard++) {
      Decision d = game.decision();
      if (d == null || d.side == null || game.phase() == Game.Phase.OVER) return;
      // the player's Dragon window with no card to play (a reaction pauses even then, so a hand is never given away): passed
      if (d.side == player && (d.kind == Decision.Kind.DRAGON || d.kind == Decision.Kind.DRAGON_DISCARD) && d.options.isEmpty()) { apply(new Action(Action.Type.DECLINE)); continue; }
      if (d.side == player) return;
      if (keepPhase && (d.kind == Decision.Kind.PLAY_CARD || d.kind == Decision.Kind.ORDER || d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT)) return;
      if (keepPhase && ownAnswerNext()) return;   // the lesson plays the other side's reply itself
      if (inTry() && d.kind == Decision.Kind.PLAY_CARD) return;   // the other side's turn: the try's turn is over
      apply(answer(game));
    }
  }
  /** The fixed policy: play the first card, order and move nothing, no Dragon card, no Inspire, stand, ignore every flag it may, the
   *  first hex, Honor &amp; Fortune at the end of the turn. */
  static Action answer(Game g) {
    Decision d = g.decision();
    switch (d.kind) {
      case PLAY_CARD: return new Action(Action.Type.PLAY_CARD, d.cards.get(0).name());
      case ORDER: return new Action(Action.Type.ORDERS_DONE);
      case MOVE: return new Action(Action.Type.MOVES_DONE);
      case COMBAT: return new Action(Action.Type.COMBAT_DONE);
      case RESPOND: return new Action(Action.Type.RESPOND, d.options.contains("STAND") ? "STAND" : d.options.get(0));
      case CHOOSE: return new Action(Action.Type.RESPOND, d.options.get(0));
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

  /** The try is over: its turn has passed to the other side, or the game ended without the goal. */
  boolean tryOver() {
    Decision d = game.decision();
    // a turn has ended (the next card is to be played), or the game: the try is over; a try may be the other side's
    // turn, the player answering its attack (Evade, a retreat, Battle Back)
    if (game.phase() == Game.Phase.OVER || d == null || d.kind == Decision.Kind.PLAY_CARD || d.side != player) return true;
    // in combat with nothing left to battle (a flag took the target away): over, so Try again is offered
    if (d.kind == Decision.Kind.COMBAT && game.active() == player) { for (int id : d.pieces) if (!game.targets(game.piece(id)).isEmpty()) return false; return true; }
    return false;
  }
  public boolean goalMet() { return lesson.tryIt != null && holds(lesson.tryIt.goal); }
  /**
   * A goal or check: "none"; "played CARD [CARD...]"; "ordered @x,y [@x,y...]"; "eliminated @x,y"; "lost @x,y N" (N blocks
   * or more lost, or gone); "occupy x,y" (a unit of the player's); "inrange N" (N of the player's ordered units could
   * battle an enemy now); "banners N" (the player's); "orders N"; "honor N" (the player's Honor &amp; Fortune tokens); "dragons N" (Dragon cards held); "dragonplayed [CARD...]" (the player played a Dragon card this turn); "at @x,y HEX"; "moved @x,y"; "intact @x,y"; "retreated
   * @x,y" (left its hex and still on the battlefield); "turn" (the player's turn is over); "ended" (the turn under way
   * when the try began is over: a try in the other side's turn); "enemylost N" (the other side's
   * blocks lost, all told); "full @x,y" (back to full strength); conditions joined with " and " (each may be
   * alternatives joined with " or ").
   */
  public boolean holds(String cond) {
    for (String c : cond.split("\\s+and\\s+")) {
      boolean any = false; for (String o : c.split("\\s+or\\s+")) if (holds1(o.trim())) { any = true; break; }
      if (!any) return false;
    }
    return true;
  }
  boolean holds1(String c) {
    String[] w = c.split("\\s+");
    switch (w[0]) {
      case "none": return true;
      case "seen": { String want = resolveWait.apply(c.substring(5).trim()); for (String sg : seenInTry) if (Lesson.signalMatches(sg, want)) return true; return false; }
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
  public List<Action> candidates() {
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
      default: l.add(answer(game));
    }
    return l;
  }
}
