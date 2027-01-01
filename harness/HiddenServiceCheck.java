// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccsbue.engine.*;
import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.table.Identity;
import ccue.vassal.DiceService;
import ccue.vassal.HandService;
import java.util.*;
import javax.swing.SwingUtilities;

/**
 * Hidden hands with the module's own part ({@link HiddenPlay}) on two computers and the real service (fairplay-service
 * on its local dev server, with a high ROLL_LIMITER): seats claimed before the start, the opening, draws, reveals and
 * reshuffles through the service, a finished game published, and the watch's warning when the opponent has a card shown
 * that no rule called for. No Vassal and no art needed.
 * Ported from CCA UE (itself from Neptune UE; every CCSB game with hidden hands signs its deals with their place, so there is no "old" mode).
 *   java -Dccue.diceUrl=http://127.0.0.1:8787 -Dccsbue.diceUrl=http://127.0.0.1:8787 -cp "build/mod:out:$V/*" ccsbue.vassal.HiddenServiceCheck steps scenario files...
 */
public final class HiddenServiceCheck {
  static int fails, oks;
  static void check(boolean ok, String what) { if (ok) oks++; else { fails++; System.out.println("FAIL  " + what); } }

  /** One player's computer. */
  static final class Client implements HiddenPlay.Host {
    final Side side; final Identity id; final HiddenPlay hidden; volatile Game game; Client other;
    volatile boolean busy, waiting; volatile String trouble; final List<String> warned = new ArrayList<>();
    Client(Side s) throws Exception { this(s, Identity.fresh()); }
    Client(Side s, Identity id) { side = s; this.id = id; hidden = new HiddenPlay(this); }
    /** The player has left the seat (Choose side). */ volatile boolean gone;
    @Override public Side mySide() { return gone ? null : side; }
    @Override public Game game() { return game; }
    @Override public List<Identity> identities() { return Collections.singletonList(id); }
    @Override public void busy(boolean on) { busy = on; }
    @Override public void flash(String s) { }
    @Override public void warn(String s) { warned.add(s); }
    @Override public void refresh() { if (game.hiddenHands()) hidden.attach(game, side); }
    /** As CCSBUEModule.startWith. */
    void start(Action a) {
      waiting = true;
      try { game.applyRecorded(a); } catch (HiddenHands.Need n) { hidden.resolve(game, gidOf(a), a, n, () -> start(a), e -> { trouble = "start: " + e; waiting = false; }); return; }
      sent(a);
    }
    /** As CCSBUEModule.actLocal. */
    @Override public void act(Action a) {
      waiting = true;
      try {
        hidden.attach(game, side); HiddenHands.prepare(game, a);
        game.applyRecorded(a);
      } catch (HiddenHands.Need n) { hidden.resolve(game, game.hiddenGame(), a, n, () -> act(a), e -> { trouble = a.type + ": " + e; waiting = false; }); return; }
      catch (RuntimeException e) { waiting = false; refused = String.valueOf(e.getMessage()); return; }
      sent(a);
    }
    volatile String refused;
    void sent(Action a) { other.game.applyRecorded(Action.decode(a.encode())); refresh(); other.refresh(); waiting = false; }
  }
  /** The deals the game used, or the cards it gave back, as the module tells the service. */
  @SuppressWarnings("unchecked") static String numbers(Game g, String field) throws Exception {
    java.lang.reflect.Field h = Game.class.getDeclaredField("hh"); h.setAccessible(true); java.lang.reflect.Field f = HiddenHands.class.getDeclaredField(field); f.setAccessible(true);
    return Hands.numberText((Collection<Integer>) f.get(h.get(g)));
  }
  static int rollsOf(Game g) throws Exception {
    java.lang.reflect.Field h = Game.class.getDeclaredField("hh"); h.setAccessible(true); java.lang.reflect.Field f = HiddenHands.class.getDeclaredField("rolls"); f.setAccessible(true); return f.getInt(h.get(g));
  }
  static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }
  static void settle(Client c) throws Exception { for (int i = 0; i < 6000 && (c.waiting || c.busy); i++) Thread.sleep(5); if (c.trouble != null) throw new IllegalStateException(c.trouble); if (c.waiting) throw new IllegalStateException("still waiting"); }

  static String gidOf(Action start) { for (String o : start.args) if (o.startsWith("DICE:")) return o.substring(5); return null; }
  static final Random R = new Random(9); static final RandomPlayer RP = new RandomPlayer(R);
  /** Varrobot plays (-Dplayer=bot; else random legal choices): from the player's own copy, with only the cards it holds. */
  static final boolean BOT = "bot".equals(System.getProperty("player"));
  static final HeuristicBot HB = new HeuristicBot();
  static long slowest; static int trials, trialFails, dragonViews;
  static Action choose(Client me) { for (int i = 0; i < 20; i++) { Action x = BOT ? HB.choose(me.game, R) : RP.choose(me.game); if (x == null) return null; if (x.type != Action.Type.CONCEDE && x.type != Action.Type.OVERRIDE) return x; } return null; }

  public static void main(String[] args) throws Exception {
    Fair.SERVICE_MODULE = "CCSBue"; HiddenPlay.WATCH_MS = 0; ccue.vassal.HandWatch.QUIET_MS = 0; HiddenPlay.FINISH_MS = 500;
    int steps = Integer.parseInt(args[0]); boolean old = false;
    for (int i = 1; i < args.length; i++) game(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[i])), "UTF-8"), steps, old);
    System.out.println("trials " + trials + ", refused " + trialFails + ", slowest step " + slowest + " ms, Dragon views checked " + dragonViews); if (trialFails > 0) fails++;
    System.out.println(fails == 0 ? "HiddenServiceCheck ALL OK (" + oks + ")" : "HiddenServiceCheck FAILURES: " + fails); System.exit(fails == 0 ? 0 : 1);
  }
  static String view(Game g) { StringBuilder b = new StringBuilder(); b.append(g.phase()).append(g.turn()).append(g.active()).append(g.hiddenPlace()).append(g.hiddenLastDeal()); for (Side s : Side.values()) b.append(g.banners(s)).append(g.hiddenHeld(s)); for (Piece p : g.pieces()) b.append(p.id).append('@').append(p.hex).append('#').append(p.blocks); return b.toString(); }
  static void game(String t, int steps, boolean old) throws Exception {
    Scenario sc = Scenario.parse(t); Set<String> o = new TreeSet<>();
    { Game probe = new Game(Scenario.parse(t)); probe.start(); if (!HiddenHands.supported(probe)) { System.out.println(sc.code + ": skipped (hidden hands not supported)"); return; } }
    Client A = new Client(Side.TOP), B = new Client(Side.BOTTOM); A.other = B; B.other = A;
    A.game = new Game(Scenario.parse(t), new Random(1)); B.game = new Game(Scenario.parse(t), new Random(2));
    String gid = DiceService.newGame("hidden hands check"); o.add("DICE:" + gid); o.add(HiddenHands.OPTION); if (!old) o.add(HiddenHands.PROOF);
    List<String> extras = HiddenPlay.register(gid, sc, o, "hidden hands check"); final boolean tied = HiddenPlay.tied(gid); if (tied) o.add(HiddenHands.ROLLS);   // each card tied to the dice (service 0.6.72)
    o.addAll(extras); final boolean dragons = !extras.isEmpty();   // the Dragon cards: a second service game tied to the first (-Dccsbue.hiddenDragons=false: not)
    int high = 1;   // (the start may use roll 1)
    if (old) {   // as 0.0.13 registered it, before the service asked for proof: the local database's row set back (-Dservice=folder of the dev server)
      Process p = new ProcessBuilder("npx", "wrangler", "d1", "execute", "commandsandcolors-dice", "--local", "--command", "UPDATE hand_games SET proof = 0, starter = NULL WHERE game_id = '" + gid + "'").directory(new java.io.File(System.getProperty("service"))).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
      if (p.waitFor() != 0) throw new IllegalStateException("the row was not set back");
    }
    Map<Character, Hands.SeatKey> k = A.hidden.claimNew(gid, extras, Side.TOP);
    edt(() -> { A.hidden.starting(gid, extras, Side.TOP, k); A.start(Game.startAction(o)); }); settle(A);
    check(A.game.hiddenDragons() == dragons && B.game.hiddenDragons() == dragons, sc.code + ": Dragon cards dealt by the service: " + dragons);
    int n = 0, refused = 0; long t0 = System.currentTimeMillis();
    for (; n < steps && A.game.phase() != Game.Phase.OVER; n++) {
      Decision d = A.game.decision(); if (d == null || d.side == null) break;
      Client me = d.side == Side.TOP ? A : B; Action[] a = new Action[1];
      for (int i = 0; i < 400; i++) { boolean[] ok = { true }; edt(() -> { me.refresh(); for (Card c : me.game.hand(me.side)) if (c.isHidden()) ok[0] = false; for (Dragon c : me.game.dragonHand(me.side)) if (c.isHidden()) ok[0] = false; }); if (ok[0]) break; Thread.sleep(10); }
      edt(() -> { for (Card c : me.game.hand(me.side)) check(!c.isHidden(), sc.code + ": own hand seen"); for (Card c : me.other.game.hand(me.side)) check(c.isHidden() || me.other.game.hiddenShown().values().stream().anyMatch(x -> x[0].equals(c.name())), sc.code + ": the other computer does not see it");
        if (dragons) { for (Dragon c : me.game.dragonHand(me.side)) check(!c.isHidden(), sc.code + ": own Dragon cards seen"); for (Dragon c : me.other.game.dragonHand(me.side)) check(c.isHidden() || me.other.game.hiddenShown('D').values().stream().anyMatch(x -> x[0].equals(c.name())), sc.code + ": the other computer does not see a Dragon card"); dragonViews++; }
        a[0] = choose(me); });
      if (a[0] == null) break;
      edt(() -> {   // the screen's trial of this move, on this computer's own view (Game.again): never refused when legal
        Decision md = me.game.decision();
        if (md != null && md.kind == Decision.Kind.RESPOND && md.options.contains("FIRST_STRIKE")) { boolean held = me.game.hand(me.side).contains(Card.FIRST_STRIKE); check(held, sc.code + ": First Strike offered only when held"); if (!held) System.out.println("  offered in " + md.kind + " side " + md.side + " me " + me.side + " opts " + md.options + " hand " + me.game.hand(me.side) + " solo " + me.game.options()); }
        trials++; try { me.game.trial(Action.decode(a[0].core())); } catch (HiddenHands.Need nd) { } catch (RuntimeException e) { trialFails++; System.out.println("TRIAL REFUSED " + a[0].core() + ": " + e.getMessage()); }
      });
      if (n % 3 == 0) { edt(() -> HiddenHands.prepare(me.game, a[0])); DiceService.Roll roll = DiceService.roll(gid, ++high, Fair.actionHash(a[0].core())); a[0].withSeed('S', roll.seed, roll.n + ":" + roll.sig); }   // the service's dice, as the module asks for them
      me.refused = null; long ts = System.nanoTime(); edt(() -> me.act(a[0])); settle(me); slowest = Math.max(slowest, (System.nanoTime() - ts) / 1000000);
      if (me.refused != null) { n--; if (++refused > 3000) throw new IllegalStateException("stuck at " + d + ": " + me.refused); continue; }
      check(view(A.game).equals(view(B.game)), sc.code + " step " + n + ": both computers agree");
    }
    for (int i = 0; i < 20; i++) { edt(() -> { A.refresh(); B.refresh(); }); Thread.sleep(25); }
    check(A.warned.isEmpty() && B.warned.isEmpty(), sc.code + ": no warning in an honest game " + A.warned + B.warned);
    System.out.println(sc.code + ": " + n + " steps, " + A.game.hiddenLastDeal() + " deals, "  + refused + " refused, " + (System.currentTimeMillis() - t0) / 1000 + " s, " + A.game.phase());
    if (A.game.phase() == Game.Phase.OVER) {
      for (int i = 0; i < 1200 && !(A.game.hiddenPublished() && B.game.hiddenPublished() && (!dragons || A.game.hiddenPublished('D') && B.game.hiddenPublished('D'))); i++) { edt(() -> { A.refresh(); B.refresh(); }); Thread.sleep(25); }
      check(A.game.hiddenPublished() && B.game.hiddenPublished(), sc.code + ": the finished game shows every card");
      if (dragons) { check(A.game.hiddenPublished('D') && B.game.hiddenPublished('D'), sc.code + ": and every Dragon card"); boolean any = false; for (Side sd : Side.values()) for (Dragon x : Game.replay(A.game.scenario, A.game.encodedHistory()).dragonHand(sd)) any |= x.isHidden(); check(!any, sc.code + ": the saved game shows every Dragon card"); }
      if (!A.game.hiddenPublished()) {   // why not: asked again here, the service's answers shown
        String gid2 = A.game.hiddenGame();
        try { System.out.println("  before: published " + HandService.published(gid2).size() + ", A " + A.game.hiddenPublished() + " B " + B.game.hiddenPublished() + " A refused " + A.refused + " B refused " + B.refused + " last " + A.game.encodedHistory().get(A.game.historySize() - 1).substring(0, 40)); } catch (Exception e) { System.out.println("  before: " + e); }
        for (Client c : new Client[] { A, B }) try { HandService.finish(gid2, Game.hiddenSeat(c.side), Hands.seatKey(c.id.secret(Hands.VERSION), Fair.SERVICE_MODULE, gid2)); } catch (Exception e) { System.out.println("  finish " + c.side + ": " + e); }
        try {
          Map<Integer, String[]> pubd = new TreeMap<>(); for (Hands.Card c : HandService.published(gid2)) pubd.put(c.k, new String[] { c.card, c.salt });
          System.out.println("  published: " + pubd.size() + " cards");
          Game g2 = Game.replay(A.game.scenario, A.game.encodedHistory());
          g2.applyRecorded(new Action(Action.Type.NOTE, HiddenHands.PUBLISH, "TOP", HiddenHands.publishText(pubd)));
          System.out.println("  applied here: " + g2.hiddenPublished());
        } catch (Exception e) { System.out.println("  publish: " + e); e.printStackTrace(System.out); }
      }
      return;
    }
    if (old) return;
    Hands.Slot s = A.game.hiddenHeld(Side.TOP).get(0);   // the opponent has the service show one of this player's cards: this player is told
    HandService.reveal(gid, s.k, Fair.actionHash("PEEK"), "a look", HandService.Caller.seat("BOTTOM", Hands.seatKey(B.id.secret(Hands.VERSION), Fair.SERVICE_MODULE, gid)));
    for (int j = 0; j < 60 && A.warned.isEmpty() && A.game.phase() != Game.Phase.OVER; j++) {
      Client me = A.game.decision().side == Side.TOP ? A : B; edt(() -> { Action x = choose(me); if (x != null) me.act(x); }); settle(me);
      for (int i = 0; i < 4; i++) { Thread.sleep(25); edt(A::refresh); }
    }
    check(A.warned.size() == 1 && B.warned.isEmpty(), sc.code + ": the player is warned of the card shown " + A.warned);
    // a player asks for their next card early (a changed module could): the real draw then leaves a gap, and both are told
    if (A.game.phase() == Game.Phase.OVER) return;
    int had = A.warned.size(); boolean top = A.game.decision().side == Side.TOP; Client asker = top ? A : B;
    try { HandService.deal(gid, Fair.actionHash("another place"), Fair.actionHash("EARLY"), top ? "TOP" : "BOTTOM", 1, numbers(A.game, "used"), numbers(A.game, "back"), rollsOf(A.game), -1, HandService.Caller.seat(top ? "TOP" : "BOTTOM", Hands.seatKey(asker.id.secret(Hands.VERSION), Fair.SERVICE_MODULE, gid))); } catch (ccue.vassal.DiceService.Refused e) { if (String.valueOf(e.getMessage()).contains("left in the deck")) return; throw e; }   // (the deck happens to be empty)
    for (int j = 0; j < 600 && (A.warned.size() == had || B.warned.isEmpty()) && A.game.phase() != Game.Phase.OVER; j++) {
      Client me = A.game.decision().side == Side.TOP ? A : B; edt(() -> { Action x = choose(me); if (x != null) me.act(x); }); settle(me); edt(A::refresh); edt(B::refresh); edt(() -> { });
    }
    check(A.warned.size() == had + 1 && B.warned.size() == 1 || A.game.phase() == Game.Phase.OVER && B.warned.isEmpty(), sc.code + ": both players are told of a card asked for early " + A.warned + B.warned + " " + A.game.phase());
    left(sc, gid, A, B);
  }
  /** Seats left by their players' own choice: the next player gets the cards, and learns that the other side has seen them. */
  static void left(Scenario sc, String gid, Client A, Client B) throws Exception {
    if (!HiddenPlay.tied(gid) || A.game.phase() == Game.Phase.OVER) return;
    Client c = new Client(Side.TOP); c.other = B;
    c.game = Game.replayHidden(A.game.scenario, new ArrayList<>(A.game.encodedHistory()), c.hidden::opener, k -> c.hidden.opener('D', k), Side.TOP, false);
    for (int i = 0; i < 30; i++) { edt(c::refresh); Thread.sleep(20); }
    boolean[] sees = new boolean[1]; edt(() -> sees[0] = c.game.hand(Side.TOP).stream().anyMatch(x -> !x.isHidden() && !B.game.hand(Side.TOP).contains(x)));   // (a card every player has seen aside)
    check(!sees[0], sc.code + ": a seat whose player is there can't be taken");
    leave(A); leave(B);   // both leave, and TOP's old player takes the other side
    Client d = new Client(Side.TOP); d.other = B; d.game = Game.replayHidden(A.game.scenario, new ArrayList<>(A.game.encodedHistory()), d.hidden::opener, k -> d.hidden.opener('D', k), Side.TOP, false);
    Client a2 = new Client(Side.BOTTOM, A.id); a2.other = d; a2.game = Game.replayHidden(A.game.scenario, new ArrayList<>(A.game.encodedHistory()), a2.hidden::opener, k -> a2.hidden.opener('D', k), Side.BOTTOM, false);
    for (int i = 0; i < 60; i++) { edt(a2::refresh); if (i > 20) edt(d::refresh); Thread.sleep(20); }
    edt(() -> { for (Card x : d.game.hand(Side.TOP)) check(!x.isHidden(), sc.code + ": the next player has the seat's cards"); for (Card x : a2.game.hand(Side.BOTTOM)) check(!x.isHidden(), sc.code + ": and so has the other seat's"); });
    check(d.warned.size() == 1 && a2.warned.isEmpty(), sc.code + ": and is told that the other side held it before " + d.warned + a2.warned);
  }
  static void leave(Client c) throws Exception {
    Runnable[] l = new Runnable[1]; edt(() -> { l[0] = c.hidden.leaving(); c.gone = true; l[0].run(); });
    Thread.sleep(400);
  }
}
