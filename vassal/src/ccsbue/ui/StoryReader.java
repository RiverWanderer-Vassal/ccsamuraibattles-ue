// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccue.engine.Msg;
import ccue.engine.Side;
import ccue.film.Story;
import ccue.film.Story.Event;
import ccue.film.Story.Kind;
import java.util.*;

/**
 * Reads a CCSB game's record into its {@link Story} for the film (as CCN's and CCA's StoryReader): the events that make a
 * highlights film (banners won, leaders lost, the win, First Strikes), the headlines shown over the battlefield as each
 * happens, and the short story of a stretch the film leaves out, told while it skips ahead (the interlude). Everything
 * comes from the game's own log messages; the words are the ui.film.head.* and ui.film.tale.* keys.
 */
public final class StoryReader {
  public final Story story;
  /** The action's headlines, by history step: the main one first, the score under it when it changed. */
  public final Map<Integer, List<String>> headlines = new HashMap<>();
  /** The step each turn starts at, in order. */
  public final List<Integer> turnStarts = new ArrayList<>();
  final Scenario sc; final List<String> hist;
  final Map<Integer, List<String[]>> cardsAt = new HashMap<>();
  final Map<Integer, Integer> attacksAt = new HashMap<>();
  final Map<Integer, List<String[]>> lostAt = new HashMap<>();
  final Map<Integer, Set<Integer>> attackersAt = new HashMap<>(), movedAt = new HashMap<>();
  /** The turn's label at each step. */
  final Map<Integer, String> turnAt = new HashMap<>();

  static final Set<String> END = ccsbue.results.BattleReport.END;
  static final Set<String> ATTACKS = new HashSet<>(Arrays.asList("log.closeCombat", "log.bonusCombat", "log.fires"));
  /** A unit battling first: a film never skips the turn of one (core film standard). */
  static final Set<String> FIRST_STRIKES = new HashSet<>(Arrays.asList("log.firstStrike"));
  static final Set<String> MOVES = new HashSet<>(Arrays.asList("log.moves", "log.gainsGround"));

  public StoryReader(Scenario sc, List<String> hist) {
    this.sc = sc; this.hist = hist;
    Game g0 = new Game(sc, new Random(0));
    long seed = 0; for (String h : hist) seed = seed * 131 + h.hashCode();
    story = new Story(Side.TOP.name(), Side.BOTTOM.name(), Math.max(g0.bannersNeeded(Side.TOP), g0.bannersNeeded(Side.BOTTOM)), hist.size(), seed);
    read();
  }

  private void read() {
    Game g = new Game(sc, new Random(0)); int turn = 0; String label = "1", nextLabel = null;
    for (int i = 0; i < hist.size(); i++) {
      int m0 = g.logMsgs().size();
      Map<Side, Integer> b0 = new EnumMap<>(Side.class); for (Side s : Side.values()) b0.put(s, g.banners(s));
      try { g.applyRecorded(Action.decode(hist.get(i))); } catch (RuntimeException e) { continue; }   // a step sent twice: dropped, as the film drops it
      List<Msg> msgs = g.logMsgs();
      String unitLost = null, leaderLost = null, won = null;
      for (int k = m0; k < msgs.size(); k++) {
        Msg m = msgs.get(k);
        if (m.key.equals("log.turn")) {
          // a turn that begins at the end of a step (the last battle ends the turn) starts at the next step
          turn++; boolean atEnd = k > m0; turnStarts.add(atEnd ? i + 1 : i);
          if (m.args.length > 1) { if (atEnd) nextLabel = String.valueOf(m.args[1]); else label = String.valueOf(m.args[1]); }
          story.add(new Event(i, turn, side(m.args[0]), Kind.TURN, null, null, turn));
        } else if ((m.key.equals("log.plays") || m.key.equals("log.playsDragon")) && m.args.length > 1) {
          if (m.args[1] instanceof Card || m.args[1] instanceof Dragon) {
            String c = m.args[1] instanceof Card ? I18n.card((Card) m.args[1]) : I18n.dragon((Dragon) m.args[1]);
            story.add(new Event(i, turn, side(m.args[0]), Kind.CARD, c, null, 0));
            cardsAt.computeIfAbsent(i, z -> new ArrayList<>()).add(new String[] { side(m.args[0]), c });
          }
        } else if (FIRST_STRIKES.contains(m.key)) {
          story.add(new Event(i, turn, side(m.args[0]), Kind.FIRST_STRIKE, null, null, 0));
        } else if (ATTACKS.contains(m.key)) {
          Piece a = piece(g, m.args[0]);
          story.add(new Event(i, turn, a == null ? "" : a.side.name(), Kind.ATTACK, a == null ? null : name(g, a), null, 0));
          attacksAt.merge(i, 1, Integer::sum);
          if (a != null) attackersAt.computeIfAbsent(i, z -> new HashSet<>()).add(a.id);
          Piece d = m.args.length > 1 ? piece(g, m.args[1]) : null; if (d != null) attackersAt.computeIfAbsent(i, z -> new HashSet<>()).add(d.id);
        } else if (MOVES.contains(m.key)) {
          Piece p = piece(g, m.args[0]); if (p != null) movedAt.computeIfAbsent(i, z -> new HashSet<>()).add(p.id);
        } else if (m.key.equals("log.eliminated")) {
          Piece p = piece(g, m.args[0]);
          if (p != null) {
            story.add(new Event(i, turn, p.side.name(), Kind.UNIT_LOST, name(g, p), null, 0));
            lostAt.computeIfAbsent(i, z -> new ArrayList<>()).add(new String[] { p.side.name(), name(g, p) });
            if (unitLost == null) unitLost = name(g, p);
          }
        } else if (m.key.equals("log.leaderEliminated")) {
          Piece p = piece(g, m.args[0]);
          if (p != null) { story.add(new Event(i, turn, p.side.name(), Kind.LEADER_LOST, name(g, p), null, 0)); if (leaderLost == null) leaderLost = name(g, p); }
        } else if (END.contains(m.key) && g.winner() != null) {
          won = g.winner().name();
        }
      }
      turnAt.put(i, label); if (nextLabel != null) { label = nextLabel; nextLabel = null; }
      List<Side> gained = new ArrayList<>();
      for (Side s : Side.values()) { int b = g.banners(s); if (b != b0.get(s)) { story.add(new Event(i, turn, s.name(), Kind.BANNER, null, null, b)); if (b > b0.get(s)) gained.add(s); } }
      if (won != null) story.add(new Event(i, turn, won, Kind.WIN, null, null, 0));
      // the headline: the win, a leader lost, a unit eliminated, else a banner won; the score under it when it changed
      List<String> head = new ArrayList<>();
      if (won != null) head.add(I18n.t("ui.film.head.win", I18n.side(g, Side.valueOf(won))));
      else if (leaderLost != null) head.add(I18n.t("ui.film.head.leaderLost", leaderLost));
      else if (unitLost != null) head.add(I18n.t("ui.film.head.unitLost", unitLost));
      else if (!gained.isEmpty()) head.add(I18n.t("ui.film.head.banner", I18n.side(g, gained.get(0))));
      if (!head.isEmpty() && (!gained.isEmpty() || won != null)) head.add(score(g));
      if (!head.isEmpty()) headlines.put(i, head);
    }
  }
  static String score(Game g) {
    return I18n.t("ui.film.head.score", I18n.side(g, Side.TOP), g.banners(Side.TOP), I18n.side(g, Side.BOTTOM), g.banners(Side.BOTTOM));
  }
  static String side(Object o) { return o instanceof Side ? ((Side) o).name() : String.valueOf(o); }
  static Piece piece(Game g, Object o) { try { return o instanceof Msg.P ? g.piece(((Msg.P) o).id) : null; } catch (IllegalArgumentException e) { return null; } }
  /** A unit's name for the film: its army and kind; a leader by name. */
  static String name(Game g, Piece p) { return I18n.piece(g, p).replaceAll("\\s+", " ").trim().replaceAll("\\s+unit$", ""); }

  // ---------------------------------------------------------------- what the film shows

  /**
   * The stretches a highlights film shows, as history steps {from, to} (to exclusive), each a whole turn from its card
   * (CCN's and CCA's rule): the opening turns, every turn in which a Victory Banner was won, a leader lost or a unit
   * struck first, the turn that won and the last turn; Extended adds the turn before each banner and the approach of a
   * key fight's units. Turns next to one another join up.
   */
  static final int OPENING_TURNS = 4;
  public List<int[]> stretches(boolean overview) {
    int n = hist.size(); if (turnStarts.isEmpty()) return Collections.singletonList(new int[] { 0, n });
    TreeSet<Integer> turns = new TreeSet<>();
    for (int t = 0; t < Math.min(OPENING_TURNS, turnStarts.size()); t++) turns.add(t);
    for (Event e : story.events) {
      boolean key = e.kind == Kind.BANNER && e.n > story.score(e.side, e.step - 1) || e.kind == Kind.LEADER_LOST || e.kind == Kind.WIN || e.kind == Kind.FIRST_STRIKE;
      if (!key) continue;
      int t = turnOf(e.step); turns.add(t);
      if (!overview && e.kind == Kind.BANNER && t > 0) turns.add(t - 1);
    }
    turns.add(turnStarts.size() - 1);
    List<int[]> parts = new ArrayList<>();
    for (int t : turns) {
      int a = t == 0 ? 0 : turnStarts.get(t), b = t + 1 < turnStarts.size() ? turnStarts.get(t + 1) : n;
      Set<Integer> in = new HashSet<>(); for (int i = a; i < b; i++) in.addAll(attackersAt.getOrDefault(i, Collections.emptySet()));
      for (int back = 1; back <= 2; back++) {   // the approach: the moves that brought a key turn's fighters into contact
        int u = t - back; if (u < 0 || turns.contains(u)) continue;
        int p0 = u == 0 ? 0 : turnStarts.get(u), p1 = turnStarts.get(u + 1), last = -1;
        for (int i = p0; i < p1; i++) for (int id : movedAt.getOrDefault(i, Collections.emptySet())) if (in.contains(id)) last = i;
        if (last < 0) continue;
        int end = last + 1;
        for (int i = p0; i < end; i++) if (attacksAt.containsKey(i)) end = p1;   // a turn with any battle shown is shown whole
        if (back == 1 && (!overview || t == turnStarts.size() - 1)) for (int i = end; i < p1; i++) if (!Collections.disjoint(in, attackersAt.getOrDefault(i, Collections.emptySet()))) end = p1;
        parts.add(new int[] { p0, end });
      }
      parts.add(new int[] { a, b });
    }
    parts.sort(Comparator.comparingInt(x -> x[0]));
    List<int[]> out = new ArrayList<>();
    for (int[] r : parts) {
      if (!out.isEmpty() && out.get(out.size() - 1)[1] + 3 >= r[0]) out.get(out.size() - 1)[1] = Math.max(out.get(out.size() - 1)[1], r[1]);
      else out.add(r);
    }
    return out;
  }
  int turnOf(int s) { int t = 0; for (int k = 0; k < turnStarts.size(); k++) if (turnStarts.get(k) <= s) t = k; return t; }

  /**
   * A stretch left out [{@code a}, {@code b}), told in a few lines while the film skips it: the cards each army played,
   * how many attacks, the units each lost; and its headline (the turns it covers and the score after it).
   * @return {headline lines, the story's lines}
   */
  public List<List<String>> interlude(int a, int b, Game after) {
    List<String> head = new ArrayList<>(), tale = new ArrayList<>();
    String t0 = turnAt.getOrDefault(a, "1"), t1 = turnAt.getOrDefault(b - 1, t0);
    head.add(t0.equals(t1) ? I18n.t("ui.film.tale.headTurn", t0) : I18n.t("ui.film.tale.headTurns", t0, t1));
    head.add(score(after));
    for (Side s : GameFilm.SIDES) {
      List<String> cards = new ArrayList<>();
      for (int i = a; i < b; i++) for (String[] c : cardsAt.getOrDefault(i, Collections.emptyList())) if (c[0].equals(s.name())) cards.add(c[1]);
      if (!cards.isEmpty()) tale.add(I18n.t("ui.film.tale.cards", I18n.side(after, s), String.join(", ", cards)));
    }
    int attacks = 0; for (int i = a; i < b; i++) attacks += attacksAt.getOrDefault(i, 0);
    Map<Side, List<String>> lost = new EnumMap<>(Side.class);
    for (int i = a; i < b; i++) for (String[] l : lostAt.getOrDefault(i, Collections.emptyList())) lost.computeIfAbsent(Side.valueOf(l[0]), z -> new ArrayList<>()).add(l[1]);
    if (attacks == 0 && lost.isEmpty()) tale.add(I18n.t("ui.film.tale.quiet"));
    else {
      if (attacks > 0) tale.add(I18n.t("ui.film.tale.attacks", attacks));
      for (Side s : GameFilm.SIDES) { List<String> l = lost.get(s); if (l != null) tale.add(I18n.t("ui.film.tale.lost", I18n.side(after, s), l.size(), String.join(", ", l))); }
    }
    return Arrays.asList(head, tale);
  }
}
