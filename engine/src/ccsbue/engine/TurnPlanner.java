// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.*;

/**
 * Varrobot's turn planner, ported from Medieval's (30 Dec 2026; Mark: every game gets quality bot support): the card to
 * play, and the style of the turn, are chosen by playing the turn out. For each card in hand and each of the
 * {@link HeuristicBot#stance stances}, the planner plays the game on private copies ({@link GameCopy}) for three turns:
 * its own turn with that card in that stance, the enemy's reply, and its own next turn. It plays every pair several
 * times with different dice, with the enemy's hand and the deck dealt again each time from the cards the bot has not
 * seen (it never peeks), scores where each ends (banners, blocks, Honor &amp; Fortune tokens, and how close the
 * close-combat units are to the enemy) and plays the card and stance with the best average. The rest of the turn (orders, moves,
 * battles, Dragon cards) is the first-level bot's ({@link HeuristicBot}) in the stance chosen.
 *
 * <ul>
 * <li>Replays: every random number comes from the Random it is given (the computer seat makes it from the game
 *     record), and each rollout has its own seed, so the same position and Random give the same choice on one thread or
 *     several.</li>
 * <li>The stance chosen is kept until its next card (through the enemy's reply). A game reloaded mid-turn carries on in
 *     the plain stance.</li>
 * <li>A card choice with options, or a game the copier cannot copy, is the first-level bot's as before.</li>
 * </ul>
 * Settings (system properties, for tests): {@code ai.plan.samples} (6), {@code ai.plan.plies} (3), {@code ai.plan.threads}
 * (cores - 1, at most 4), {@code ai.plan.extra} (24: more play-outs for the top two lines when one ends the game),
 * {@code ai.plan.off} (true: the plain bot).
 */
public final class TurnPlanner implements ccue.ai.Bot<Game, Action> {
  static int prop(String k, int d) { String v = System.getProperty("ai.plan." + k); return v == null ? d : Integer.parseInt(v); }
  static double dprop(String k, double d) { String v = System.getProperty("ai.plan." + k); return v == null ? d : Double.parseDouble(v); }
  static final int SAMPLES = prop("samples", 6), PLIES = prop("plies", 3), OPP = prop("opp", 1),
    THREADS = prop("threads", Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1)));
  static final boolean OFF = Boolean.getBoolean("ai.plan.off");
  static final double E_BANNER = dprop("banner", 4.0), E_ADV = dprop("adv", 0.08), E_TOKEN = dprop("token", 0.5);

  /** Play-outs per card and stance (the noise check compares 6 with 48). */
  final int samples;
  public TurnPlanner() { this(SAMPLES); }
  TurnPlanner(int samples) { this.samples = samples; }
  /** The last choice searched, as card index x stances + stance (for the noise check). */
  int lastChoice = -1;
  private final HeuristicBot[] bots = new HeuristicBot[HeuristicBot.STANCES];
  { for (int i = 0; i < bots.length; i++) bots[i] = HeuristicBot.stance(i); }
  /** The stance of the last card choice (kept through the enemy's reply, for its defensive answers). */
  private int stance;
  private String reason = "";
  /** For tests: card choices searched, rollouts played, time spent. */
  public long searched, rollouts, nanos;
  /** When any play-out ends the game, the two best lines each get this many more play-outs and the better of the two by
   *  all its play-outs is chosen ({@code ai.plan.extra}, 0 off; 24 passed the strength bar, 30 Dec 2026). */
  int extra = prop("extra", 24);
  /** For tests: card choices that took the extra play-outs. */
  public long extraUsed;

  public String reason() { return reason; }

  public Action choose(Game g, Random r) {
    Decision d = g.decision();
    if (!OFF && d != null && d.kind == Decision.Kind.PLAY_CARD && d.options.isEmpty() && !d.cards.isEmpty()) {
      stance = 0;
      try { Action a = search(g, d, r); if (a != null) return a; } catch (RuntimeException e) { /* the plain bot below */ }
    }
    HeuristicBot b = bots[stance];
    Action a = b.choose(g, r); reason = b.reason(); return a;
  }
  private static final String[] STANCE_NAMES = { "steady", "assault", "advance together" };

  Action search(Game g, Decision d, Random r) {
    long t0 = System.nanoTime();
    Side me = d.side;
    List<Card> cards = new ArrayList<>(new LinkedHashSet<>(d.cards));
    int ns = HeuristicBot.STANCES, n = cards.size() * ns;
    long base = r.nextLong();
    if (cards.size() == 1 && ns == 1) return null;
    // the copies are made here, one thread; the rollouts may run on several (each has its own copy and seed)
    Game[][] copies = new Game[n][samples];
    for (int k = 0; k < samples; k++) for (int i = 0; i < n; i++) {
      Game c = GameCopy.of(g, new Random(base + 7919L * k));
      if (c == null) return null;
      redeal(c, me, new Random(base * 31 + k));
      copies[i][k] = c;
    }
    double[][] v = new double[n][samples];
    if (THREADS > 1) {
      List<Future<?>> fs = new ArrayList<>();
      for (int i = 0; i < n; i++) for (int k = 0; k < samples; k++) {
        final int ii = i, kk = k;
        fs.add(pool().submit(() -> { v[ii][kk] = rollout(copies[ii][kk], me, cards.get(ii / ns), ii % ns, new Random(base + 13L * kk)); }));
      }
      for (Future<?> f : fs) try { f.get(); } catch (Exception e) { throw new RuntimeException(e); }
    } else {
      for (int i = 0; i < n; i++) for (int k = 0; k < samples; k++) v[i][k] = rollout(copies[i][k], me, cards.get(i / ns), i % ns, new Random(base + 13L * k));
    }
    int best = -1; double bv = -1e18;
    for (int i = 0; i < n; i++) {
      double t = 0; int m = 0; for (double x : v[i]) if (!Double.isNaN(x)) { t += x; m++; }
      if (m == 0) continue;
      if (t / m > bv) { bv = t / m; best = i; }
    }
    if (best >= 0 && extra > 0) {   // a game-ending play-out makes the means noisy: look harder at the top two
      boolean ends = false; for (double[] row : v) for (double x : row) if (Math.abs(x) >= 500) ends = true;
      int sec = -1; double sv = -1e18;
      for (int i = 0; i < n; i++) if (i != best) { double t = 0; int m = 0; for (double x : v[i]) if (!Double.isNaN(x)) { t += x; m++; } if (m > 0 && t / m > sv) { sv = t / m; sec = i; } }
      if (ends && sec >= 0) {
        extraUsed++; rollouts += 2L * extra;
        double ba = more(g, me, cards, ns, best, base, v[best]), sa = more(g, me, cards, ns, sec, base, v[sec]);
        if (sa > ba) { best = sec; bv = sa; } else bv = ba;
      }
    }
    searched++; rollouts += (long) n * samples; nanos += System.nanoTime() - t0;
    if (best < 0) return null;
    lastChoice = best;
    Card card = cards.get(best / ns); int st = best % ns;
    stance = st;
    reason = String.format(Locale.ROOT, "plays %s for a turn of %s: it played each card out for this turn, the reply and the next (look-ahead %.1f)", card.title, STANCE_NAMES[st], bv);
    return new Action(Action.Type.PLAY_CARD, card.name());
  }

  /** One rollout: the card, then each side's bot to the horizon; NaN if the engine refused the card. */
  /** The mean over the line's first play-outs and {@code extra} more (samples on from the first, with the seeds they would have had). */
  private double more(Game g, Side me, List<Card> cards, int ns, int i, long base, double[] first) {
    double[] w = new double[extra];
    List<Future<?>> fs = new ArrayList<>();
    for (int j = 0; j < extra; j++) {
      final int k = samples + j, jj = j;
      Game c = GameCopy.of(g, new Random(base + 7919L * k)); if (c == null) { w[j] = Double.NaN; continue; }
      redeal(c, me, new Random(base * 31 + k));
      Runnable job = () -> { w[jj] = rollout(c, me, cards.get(i / ns), i % ns, new Random(base + 13L * k)); };
      if (THREADS > 1) fs.add(pool().submit(job)); else job.run();
    }
    for (Future<?> f : fs) try { f.get(); } catch (Exception e) { throw new RuntimeException(e); }
    double t = 0; int m = 0;
    for (double x : first) if (!Double.isNaN(x)) { t += x; m++; }
    for (double x : w) if (!Double.isNaN(x)) { t += x; m++; }
    return m == 0 ? -1e18 : t / m;
  }

  static double rollout(Game c, Side me, Card card, int st, Random r) {
    try { c.apply(new Action(Action.Type.PLAY_CARD, card.name())); } catch (RuntimeException e) { return Double.NaN; }
    HeuristicBot mine = HeuristicBot.stance(st), opp = HeuristicBot.stance(OPP);
    RandomPlayer rp = new RandomPlayer(r);
    Side act = me; int changes = 0, steps = 0; String lastKey = null; int lastH = -1;
    while (c.phase() != Game.Phase.OVER && steps++ < 900) {
      Decision d = c.decision(); if (d == null) break;
      if (c.active() != act) { act = c.active(); if (++changes >= PLIES) break; }
      String k = String.valueOf(d); int h = c.historySize();
      boolean again = k.equals(lastKey) && h == lastH; lastKey = k; lastH = h;   // refused: answer at random
      Action a = again ? rp.choose(c) : (d.side == me ? mine : opp).choose(c, r);
      try { c.apply(a); } catch (RuntimeException e) { /* asked again below */ }
    }
    return eval(c, me);
  }

  /** The position for {@code me}: a won or lost game, else banners x4, blocks and Honor &amp; Fortune tokens, less a little
   *  for close-combat units far from the enemy. */
  static double eval(Game g, Side me) {
    if (g.phase() == Game.Phase.OVER) return g.winner() == me ? 1000 : g.winner() == null ? 0 : -1000;
    double v = E_BANNER * (g.banners(me) - g.banners(me.other())) + E_TOKEN * (g.honor(me) - g.honor(me.other())), adv = 0; int nn = 0;
    List<Piece> enemy = new ArrayList<>();
    for (Piece p : g.pieces()) if (!p.gone && p.hex != null && !p.isLeader() && p.side != me) enemy.add(p);
    for (Piece p : g.pieces()) {
      if (p.gone || p.hex == null || p.isLeader()) continue;
      if (p.side != me) { v -= p.blocks; continue; }
      v += p.blocks;
      if (p.kind.range == 0 && p.kind.move > 0) { int de = 99; for (Piece e : enemy) de = Math.min(de, Board.distance(e.hex, p.hex)); adv += Math.min(8, de); nn++; }
    }
    return nn > 0 ? v - E_ADV * adv : v;
  }

  /** No peeking: the other hand and the deck are dealt again from the cards {@code me} has not seen. */
  static void redeal(Game c, Side me, Random r) {
    List<Card> oh = c.hands.get(me.other()); int k = oh.size();
    List<Card> pool = new ArrayList<>(oh); pool.addAll(c.deck); Collections.shuffle(pool, r);
    oh.clear(); c.deck.clear(); oh.addAll(pool.subList(0, k)); c.deck.addAll(pool.subList(k, pool.size()));
    List<Dragon> od = c.dragonHands.get(me.other()); int kd = od.size();   // Dragon cards too
    List<Dragon> dp = new ArrayList<>(od); dp.addAll(c.dragonDeck); Collections.shuffle(dp, r);
    od.clear(); c.dragonDeck.clear(); od.addAll(dp.subList(0, kd)); c.dragonDeck.addAll(dp.subList(kd, dp.size()));
  }

  private static ExecutorService POOL;
  static synchronized ExecutorService pool() {
    if (POOL == null) POOL = Executors.newFixedThreadPool(THREADS, rr -> { Thread t = new Thread(rr, "turn-planner"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
    return POOL;
  }
}
