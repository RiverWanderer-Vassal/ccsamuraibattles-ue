// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccsbue.engine.Action;
import ccsbue.engine.Game;
import ccsbue.engine.HiddenHands;
import ccsbue.engine.Scenario;
import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.table.Identity;
import ccue.vassal.AccountIdentity;
import ccue.vassal.HandService;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

/**
 * This computer's part in hidden hands (engine: ccsbue.engine.HiddenHands; cc-ue-core docs/fair-play.md rule 13; ported
 * from Neptune UE's HiddenPlay 0.0.14, itself from CCN UE's, ccnapoleonics-ue PR 262). The
 * fair play service deals each Command card locked to its seat; this class holds the seat's key, opens this player's
 * own cards (kept in memory only, never in a save or log), asks the service for what an action needs (a deal, a card a
 * rule shows, cards back for a reshuffle), and at the end of the game asks for every card to be published so replays,
 * films and reports show them.
 *
 * <p>Games started with {@link HiddenHands#DRAGONS} have their Dragon cards dealt the same way, from a second service game
 * tied to the first (Mark, 31 Dec 2026: "Core standard should be to protect all cards"; as the Napoleonics Tactician
 * pile). Everything here is kept pile by pile ('H' the Command cards, 'D' the Dragon cards), and the extra decks are a
 * list ({@link #EXTRA}) with no card type in it: each is registered, claimed, dealt and published like the main one.
 *
 * <p>The seat's key comes from the player's table identity ({@link AccountIdentity}: the account's when signed in with
 * Discord, so the same on every computer; else this computer's own), never from Vassal's password. Every network call is
 * made off the event thread.
 */
final class HiddenPlay {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(HiddenPlay.class);
  /** What this class needs of the module (a harness plays two of these against the real service: HiddenServiceCheck). */
  interface Host {
    Game game();
    /** The identities this player may hold a seat with, the current one first. */
    List<Identity> identities();
    void busy(boolean on);
    void flash(String s);
    /** Something the player must see (a window of its own). */
    void warn(String s);
    /** The same, with a line for both players in the chat and the log. */
    default void warn(String s, String line) { warn(s); }
    /** This player's name, for such a line. */
    default String me() { return ""; }
    /** The service gives this seat only to a signed-in player: offers to sign in, then runs once this player has. */
    default void signIn(Runnable then) { }
    void refresh();
    /** This computer's side now (the roster), or null. */
    default Side mySide() { return null; }
    /** Applies an action here and sends it to everyone. */
    void act(Action a);
  }
  private final Host m;
  HiddenPlay(Host m) { this.m = m; }
  /** The module as the host. */
  static Host of(CCSBUEModule m) {
    return new Host() {
      @Override public Game game() { return m.game; }
      @Override public List<Identity> identities() {
        AccountIdentity ai = AccountIdentity.get(); List<Identity> ids = new ArrayList<>(); ids.add(ai.current());
        if (ai.current() != ai.local()) ids.add(ai.local()); else if (ai.account() != null) ids.add(ai.account());
        return ids;
      }
      @Override public void busy(boolean on) { m.serviceBusy = on; }
      @Override public void flash(String s) { m.panelFlash(s); }
      @Override public void warn(String s) {
        m.panelFlash(s);
        ccue.vassal.HandWarning.window(m.holder, ccsbue.ui.I18n.t("ui.browser.hiddenHands"), s);
      }
      @Override public void warn(String s, String line) { ccue.vassal.HandWarning.line(line); warn(s); }
      @Override public String me() { return CCSBUEModule.localName(); }
      @Override public void signIn(Runnable then) { ccue.vassal.FairPlaySignIn.offer(m.holder, ccsbue.ui.I18n::t, then, null); }
      @Override public void refresh() { if (m.panel != null) m.panel.refresh(); }
      @Override public Side mySide() { return m.mySide(); }
      @Override public void act(Action a) { m.actLocal(a); }
    };
  }

  /** The game, seat and key this computer holds now (the main pile's: the Command cards). */
  private String gid; private Side side; private volatile Hands.SeatKey key;
  /** Each pile's service game and this seat's key in it ('H' the main game and key above; an extra deck's own). */
  private final Map<Character, String> games = new ConcurrentHashMap<>();
  private final Map<Character, Hands.SeatKey> keys = new ConcurrentHashMap<>();
  private Hands.SeatKey keyOf(char pile) { return pile == 'H' ? key : keys.get(pile); }
  private String gameOf(char pile) { return pile == 'H' ? gid : games.get(pile); }
  /** The piles of the game shown, the main one first. */
  private final List<Character> piles = new ArrayList<>(Collections.singletonList('H'));
  /** This player's cards opened so far (and every card once published): pile+":"+k to {card, salt}. Memory only. */
  private final Map<String, String[]> open = new ConcurrentHashMap<>();
  private static String at(char pile, int k) { return pile + ":" + k; }
  private volatile boolean published, claiming, leaving, fetching, finishing, reseating;
  /** Why the seat could not be claimed (another computer has it), or null. */
  volatile String claimRefused;
  /** The seat is refused until this player signs in with Discord (docs/fair-play.md rule 14). */
  private static final String SIGN_IN = "sign in";
  /** Whether this computer was signed in when the seat was refused: a sign-in since then claims it again. */
  private volatile boolean refusedSignedIn;
  /** Refused for want of a sign-in: offered (once), and the seat claimed again when it is done. */
  private void signInFirst(String game) {
    m.flash(ccsbue.ui.I18n.t("ui.hidden.signIn"));
    m.signIn(() -> { if (game.equals(gid)) { claimRefused = null; refresh(); } });
  }
  /** The deals this game never used, as last seen (-1: the game has just come up), and whether the deck was found wrong. */
  private int unusedSeen = -1; private boolean deckTold;
  /** A card was asked for and never dealt since this was last looked at: both players see it (Mark, 31 Dec 2026; the
   *  battle log has the line). */
  private void unusedLook(Game g) {
    int n = g.hiddenUnused(); boolean more = unusedSeen >= 0 && n > unusedSeen; unusedSeen = n;
    if (more && !seatless()) SwingUtilities.invokeLater(() -> m.warn(ccsbue.ui.I18n.t("ui.hidden.early")));
  }

  // ---------------------------------------------------------------- start

  /** Whether a new game with these options would use hidden hands: two sides, the service, not against the computer,
   *  not switched off for a casual game, and a format the engine supports. */
  static boolean wanted(Scenario sc, Set<String> options, boolean sides) {
    if (!OFFERED) return false;
    if (!sides || options.contains(NO_OPTION)) return false;
    for (String o : options) if (o.startsWith("AI:") || o.equals("SOLO")) return false;
    try {
      Set<String> o = new TreeSet<>(options); o.removeIf(x -> x.startsWith("DICE:") || x.equals(HiddenHands.OPTION) || x.startsWith(HiddenHands.DRAGONS + ":"));
      Game probe = new Game(sc); probe.start(o);
      return HiddenHands.supported(probe);
    } catch (RuntimeException e) { return false; }
  }
  /** Whether hidden hands are offered (the browser's tick box, ticked) and used: on for new games between two players
   *  from 0.0.94, as Napoleonics from 31 Dec 2026, once two real copies of the module had played them through in one
   *  room and by email (harness/HiddenOnlineCheck against a local copy of the dice service: whole games, quit and
   *  reopened, no card found in the other computer's memory or save). Never in the Guest build, which starts no games;
   *  {@code -Dccsbue.hiddenHands=false} turns them off for a test. */
  static final boolean OFFERED = !"false".equals(System.getProperty("ccsbue.hiddenHands")) && !ccsbue.ui.Edition.GUEST;
  /** The start option a player ticks off for a casual game (Mark, 22 Nov 2026: on by default with the service's dice). */
  static final String NO_OPTION = "NO_HIDDEN_HANDS";

  /** A deck dealt by the service besides the main one, as a second service game tied to the first (its room, invitations
   *  and seats count for it): its pile letter, the start option naming its game ("OPTION:gameId") and the cards a game
   *  with these options deals from. No card type here: the extra deck parts of this class are a core candidate (core
   *  docs/seeding.md, "Hidden hands: extra decks"). */
  static final class ExtraDeck<S> {
    final char pile; final String option; final java.util.function.BiFunction<S, Set<String>, List<String>> cards;
    ExtraDeck(char pile, String option, java.util.function.BiFunction<S, Set<String>, List<String>> cards) { this.pile = pile; this.option = option; this.cards = cards; }
    /** This deck's service game in a game's start options, or null. */
    String gameIn(Collection<String> options) { for (String o : options) if (o.startsWith(option + ":")) return o.substring(option.length() + 1); return null; }
  }
  /** Samurai Battles' extra decks: the Dragon cards (pile 'D'). {@code -Dccsbue.hiddenDragons=false} leaves them out of
   *  new games (a test). */
  static final List<ExtraDeck<Scenario>> EXTRA = "false".equals(System.getProperty("ccsbue.hiddenDragons")) ? Collections.emptyList()
      : Collections.singletonList(new ExtraDeck<>('D', HiddenHands.DRAGONS, HiddenHands::dragonDeckOf));
  static ExtraDeck<Scenario> extra(char pile) { for (ExtraDeck<Scenario> x : EXTRA) if (x.pile == pile) return x; return null; }

  /** Registers a new game for hidden hands (blocks: call off the event thread): its deck and the two seats, and each
   *  extra deck as a game of its own tied to it. Returns the start options naming the extra decks' games. */
  static List<String> register(String gid, Scenario sc, Set<String> options, String label) throws Exception {
    String starter = HandService.newStarter();
    List<HandService.Seat> seats = new ArrayList<>();
    for (Side s : Side.values()) seats.add(new HandService.Seat(Game.hiddenSeat(s), s.name(), false));
    if (HandService.registerByRoll(gid, HiddenHands.deckOf(sc, options), seats, starter, null)) TIED.add(gid);
    STARTERS.put(gid, starter);
    List<String> more = new ArrayList<>();
    for (ExtraDeck<Scenario> x : EXTRA) {
      List<String> cards = x.cards.apply(sc, options); if (cards.isEmpty()) continue;
      String g = ccue.vassal.DiceService.newGame(label);
      String st = HandService.newStarter();
      if (HandService.registerByRoll(g, cards, seats, st, gid) != tied(gid)) throw new IllegalStateException("the decks are not dealt alike");
      STARTERS.put(g, st); more.add(x.option + ":" + g);
    }
    return more;
  }
  private static final Set<String> TIED = ConcurrentHashMap.newKeySet();
  /** Whether the service ties the cards of a game just registered here to the dice: the start option to add then. */
  static boolean tied(String gid) { return TIED.contains(gid); }
  /** The token of the computer that starts a game, until it is dealt (memory only). */
  private static final Map<String, String> STARTERS = new ConcurrentHashMap<>();
  /** This player's seat of a game just registered, claimed before it is dealt (blocks: off the event thread), so nobody
   *  gets to their hand first. Throws when the service refuses. */
  Hands.SeatKey claimNew(String gid, Side me) throws Exception { return claimNew(gid, Collections.emptyList(), me).get('H'); }
  /** The same for the main game and its extra decks' games (start options "OPTION:gameId"): pile to key. */
  Map<Character, Hands.SeatKey> claimNew(String gid, List<String> extraOptions, Side me) throws Exception {
    Map<Character, Hands.SeatKey> got = new HashMap<>(); Identity id = m.identities().get(0);
    Map<Character, String> gs = new LinkedHashMap<>(); gs.put('H', gid);
    for (ExtraDeck<Scenario> x : EXTRA) { String g = x.gameIn(extraOptions); if (g != null) gs.put(x.pile, g); }
    for (Map.Entry<Character, String> e : gs.entrySet()) {
      Hands.SeatKey sk = keyOf(id, Fair.SERVICE_MODULE, e.getValue()); HandService.Claim c = null;
      for (long wait = ccue.vassal.ClaimRetry.FIRST_GAP_MS; c == null; wait *= 2) {   // a busy site is asked again (core ClaimRetry), a refusal is not
        try { c = HandService.claim(e.getValue(), Game.hiddenSeat(me), sk); }
        catch (Exception x) { if (ccue.vassal.ClaimRetry.of(x) != ccue.vassal.ClaimRetry.Kind.TRY_AGAIN || wait > 12_000) throw x; LOG.info("CCSBUE: hidden hands: new game's claim asked again (" + x + ")"); Thread.sleep(wait); }
      }
      if (!Hands.claimSigned(Fair.SERVICE_MODULE, e.getValue(), c.seat, c.pub, c.sig)) throw new IllegalStateException("the service's answer does not check out");
      got.put(e.getKey(), sk);
    }
    return got;
  }
  /** The new game's key taken over before its opening is dealt (event thread). */
  void starting(String game, Side me, Hands.SeatKey got) { switchTo(game, me); key = got; }
  /** The same with its extra decks (their start options) and every pile's key. */
  void starting(String game, List<String> extraOptions, Side me, Map<Character, Hands.SeatKey> got) {
    switchTo(game, me); key = got.get('H');
    for (ExtraDeck<Scenario> x : EXTRA) { String g = x.gameIn(extraOptions); if (g == null) continue; games.put(x.pile, g); piles.add(x.pile); if (got.get(x.pile) != null) keys.put(x.pile, got.get(x.pile)); }
  }
  /** Another game on this computer: nothing of the last one is kept. */
  private void switchTo(String game, Side me) {
    gid = game; side = me; key = null; retry = new ccue.vassal.ClaimRetry(); open.clear(); unusedSeen = -1; deckTold = false; published = false; claimRefused = null; lastDeal = 0; watcher = new ccue.vassal.HandWatch(); lastWatch = 0; watchedAt = -1;
    games.clear(); keys.clear(); piles.clear(); piles.add('H'); lastDeals.clear(); watchers.clear(); pilesPublished.clear(); deckToldPiles.clear();
  }
  /** The extra piles of the game shown, with their games (event thread). */
  private void pilesOf(Game g) {
    for (char p : g.hiddenPiles()) if (p != 'H' && !piles.contains(p)) { piles.add(p); games.put(p, g.hiddenGame(p)); }
  }

  // ---------------------------------------------------------------- the game shown

  /** Called whenever the game shown changes or this player's side does: installs this computer's view, and claims
   *  the seat (once) and fetches its cards in the background. */
  private boolean seatless() { return side == null; }
  void attach(Game g, Side me) {
    if (g == null || !g.hiddenHands()) return;
    String id = g.hiddenGame();
    if (!id.equals(gid) || me != side) switchTo(id, me);
    pilesOf(g);
    view(g, me, published);
    if (SIGN_IN.equals(claimRefused) && !refusedSignedIn && ccue.vassal.AccountIdentity.get().signedIn()) claimRefused = null;
    if (me != null && !allKeyed() && !claiming && !leaving && claimRefused == null && retry.due()) claim(g.hiddenModule(), id, me);
    unusedLook(g); watch(g);
    for (char p : piles) if (!pilesPublished.contains(p) && g.hiddenPublished(p)) {   // the other computer recorded every card: they are in the game itself
      for (Map.Entry<Integer, String[]> e : g.hiddenShown(p).entrySet()) open.put(at(p, e.getKey()), e.getValue());
      pilesPublished.add(p);
    }
    if (!published && pilesPublished.containsAll(piles)) { published = true; view(g, me, true); }
    if (!published && g.phase() == Game.Phase.OVER && !finishing && System.currentTimeMillis() - finishTried >= FINISH_MS) finish(id, me);
  }
  /** Before this player changes seat by their own choice (another side, or to watch): run what it returns afterwards, and
   *  the seat they left is given up, for the next signed-in player who takes it (Mark, 31 Dec 2026: "that's ok"). */
  Runnable leaving() {
    final String game = gid; final Side was = side; final Hands.SeatKey sk = key;
    final Map<String, Hands.SeatKey> more = new HashMap<>(); for (char p : piles) if (p != 'H' && keys.get(p) != null) more.put(games.get(p), keys.get(p));
    if (game == null || was == null || sk == null || published) return () -> { };
    return () -> {
      Game g = m.game();
      if (m.mySide() == was || g == null || !g.hiddenHands() || !game.equals(g.hiddenGame()) || g.phase() == Game.Phase.OVER) return;
      leaving = true;
      new Thread(() -> {
        try { HandService.release(game, Game.hiddenSeat(was), sk); for (Map.Entry<String, Hands.SeatKey> e : more.entrySet()) HandService.release(e.getKey(), Game.hiddenSeat(was), e.getValue()); }
        catch (Exception e) { LOG.info("CCSBUE: hidden hands: seat not given up (" + e + ")"); }
        SwingUtilities.invokeLater(() -> { leaving = false; refresh(); });
      }, "ccsbue-hands-leave").start();
    };
  }
  /** This computer's view of every pile: its own cards, or every card once published. */
  private void view(Game g, Side me, boolean all) { g.hiddenView(this::opener, piles.contains('D') ? k -> opener('D', k) : null, me, all); }
  private boolean allKeyed() { for (char p : piles) if (keyOf(p) == null) return false; return true; }
  /** This computer's card k, opened with the seat's key (or published), or null. */
  String[] opener(int k) { return opener('H', k); }
  /** The same for card k of a pile. */
  String[] opener(char pile, int k) {
    String[] o = open.get(at(pile, k));
    if (o != null) return o;
    Game g = m.game(); Hands.SeatKey sk = keyOf(pile); String game = gameOf(pile);
    Side now = m.mySide();
    if (now != null && now != side && g != null && !reseating) {   // the seat was taken since the last refresh (Vassal's own Choose side when joining a room, or a seat changed): take it up, claim and refresh (Medieval's two-copy test, 31 Dec 2026)
      reseating = true; SwingUtilities.invokeLater(() -> { reseating = false; Game gg = m.game(); if (gg != null) { attach(gg, m.mySide()); m.refresh(); } });
      return null;
    }
    if (g == null || sk == null || game == null || !g.hiddenHands() || g.hiddenOwner(pile, k) != side) return null;
    Hands.Slot s = g.hiddenSlot(pile, k);
    if (s == null) return null;
    if (s.locked == null) { fetchHeld(pile); return null; }   // dealt before this seat was claimed: the service sends it now
    try {
      Hands.Card c = Hands.unlock(sk, s, Hands.context(g.hiddenModule(), game, k, Game.hiddenSeat(side)));
      o = new String[] { c.card, c.salt }; open.put(at(pile, k), o); return o;
    } catch (java.security.GeneralSecurityException e) { LOG.warn("CCSBUE: hidden hands: card " + pile + k + " does not open: " + e.getMessage()); return null; }
  }

  private static Hands.SeatKey keyOf(Identity id, String module, String game) { return Hands.seatKey(id.secret(Hands.VERSION), module, game); }

  /** Claims this seat in every pile's game not yet claimed, with the identity the seat was claimed with (signing in
   *  mid-game changes the current one; every pile is claimed with the same one). */
  /** Claims of this game that the site could not answer now (busy, failing, no answer) are asked again later, never taken
   *  for a refusal (core ClaimRetry, v0.247.0: a 429 once left the hand face down for good, with an untrue line about
   *  another computer). */
  private ccue.vassal.ClaimRetry retry = new ccue.vassal.ClaimRetry();
  private void claim(String module, String game, Side me) {
    claiming = true;
    final Map<Character, String> gs = new LinkedHashMap<>(); for (char p : piles) if (keyOf(p) == null && gameOf(p) != null) gs.put(p, gameOf(p));
    new Thread(() -> {
      String refused = null; boolean later = false; Map<Character, Hands.SeatKey> got = new HashMap<>(); Map<Character, List<Hands.Slot>> held = new HashMap<>();
      List<Identity> ids = m.identities();
      outer:
      for (Identity id : ids) {
        got.clear(); held.clear(); refused = null; boolean stop = false;
        for (Map.Entry<Character, String> e : gs.entrySet()) {
          Hands.SeatKey sk = keyOf(id, module, e.getValue());
          try {
            HandService.Claim c = HandService.claim(e.getValue(), Game.hiddenSeat(me), sk);
            if (!Hands.claimSigned(module, e.getValue(), c.seat, c.pub, c.sig)) { refused = "the service's answer does not check out"; break; }
            got.put(e.getKey(), sk); held.put(e.getKey(), c.held);
          } catch (Exception x) {
            ccue.vassal.ClaimRetry.Kind k = ccue.vassal.ClaimRetry.of(x);
            if (k == ccue.vassal.ClaimRetry.Kind.TRY_AGAIN) { refused = null; later = true; LOG.info("CCSBUE: hidden hands: claim not made now, asked again shortly (" + x + ")"); break outer; }   // no other identity, no refusal
            refused = k == ccue.vassal.ClaimRetry.Kind.SIGN_IN ? SIGN_IN : k == ccue.vassal.ClaimRetry.Kind.TAKEN ? "taken" : String.valueOf(x.getMessage()); break;
          }
        }
        if (stop || refused == null && got.size() == gs.size()) break;
      }
      final boolean all = got.size() == gs.size(); final String why = refused; final boolean again = later;
      SwingUtilities.invokeLater(() -> {
        claiming = false;
        if (!game.equals(gid) || me != side) return;
        if (again) {   // the site was busy: the same claim once the wait is over, the hand then shown with nothing for the player to do
          javax.swing.Timer t = new javax.swing.Timer((int) Math.min(Integer.MAX_VALUE, retry.tryAgainLater() + 50), ev -> { if (game.equals(gid) && me == side) { Game gg = m.game(); if (gg != null) attach(gg, side); m.refresh(); } });
          t.setRepeats(false); t.start(); return;
        }
        retry.answered();
        if (!all) { if (why != null) { claimRefused = why; if (SIGN_IN.equals(why)) { refusedSignedIn = ccue.vassal.AccountIdentity.get().signedIn(); signInFirst(game); } else m.flash(ccsbue.ui.I18n.t("ui.hidden.claimRefused")); } return; }
        for (Map.Entry<Character, Hands.SeatKey> e : got.entrySet()) { if (e.getKey() == 'H') key = e.getValue(); else keys.put(e.getKey(), e.getValue()); openHeld(e.getKey(), held.get(e.getKey())); }
        refresh();
      });
    }, "ccsbue-hands-claim").start();
  }
  private void openHeld(char pile, List<Hands.Slot> held) {
    Hands.SeatKey sk = keyOf(pile); String game = gameOf(pile); if (sk == null || game == null || held == null) return;
    for (Hands.Slot s : held) if (s.locked != null && !open.containsKey(at(pile, s.k))) {
      try { Hands.Card c = Hands.unlock(sk, s, Hands.context(Fair.SERVICE_MODULE, game, s.k, Game.hiddenSeat(side))); open.put(at(pile, s.k), new String[] { c.card, c.salt }); }
      catch (java.security.GeneralSecurityException e) { LOG.warn("CCSBUE: hidden hands: held card " + pile + s.k + " does not open"); }
    }
  }
  private final Set<Character> fetchingPiles = ConcurrentHashMap.newKeySet();
  private void fetchHeld(char pile) {
    if (keyOf(pile) == null || !fetchingPiles.add(pile)) return;
    final String game = gameOf(pile); final Side me = side;
    new Thread(() -> {
      List<Hands.Slot> h = null; try { h = HandService.held(game, Game.hiddenSeat(me)); } catch (Exception e) { LOG.info("CCSBUE: hidden hands: cards not fetched (" + e + ")"); }
      final List<Hands.Slot> got = h;
      SwingUtilities.invokeLater(() -> { fetchingPiles.remove(pile); if (got != null && game.equals(gameOf(pile)) && me == side) { openHeld(pile, got); refresh(); } });
    }, "ccsbue-hands-held").start();
  }
  /** The game is over: this seat votes to publish every card; once both have, every card is shown here too. */
  /** The last time this computer asked for the game's cards to be published, and how often it asks again until they are
   *  (the other computer may not have ended the game yet, or both votes came at once and the service kept one). */
  private volatile long finishTried; static long FINISH_MS = 15_000;
  private void finish(String game, Side me) {
    finishing = true; finishTried = System.currentTimeMillis();
    final Map<Character, String> gs = new LinkedHashMap<>(); final Map<Character, Hands.SeatKey> ks = new HashMap<>();
    for (char p : piles) if (!pilesPublished.contains(p) && gameOf(p) != null) { gs.put(p, gameOf(p)); if (keyOf(p) != null) ks.put(p, keyOf(p)); }
    new Thread(() -> {
      Map<Character, List<Hands.Card>> all = new LinkedHashMap<>();
      for (Map.Entry<Character, String> e : gs.entrySet()) {   // pile by pile, the main pile first
        try {
          // every card only once the service says the game is over: its record shows the cards already shown during the game
          // too, so a list fetched before then is not the whole game (CCA UE 0.1.321; core HandService.published says otherwise)
          Hands.SeatKey sk = ks.get(e.getKey());
          // every pile gets this seat's vote, though an earlier one is not over yet: by email the other player ends the
          // game on another day, and a vote not cast now would leave that pile closed (HiddenCardsCheck by email, 1 Jan 2027)
          boolean done = me != null && sk != null ? HandService.finish(e.getValue(), Game.hiddenSeat(me), sk) : HandService.record(e.getValue()).matches("(?s).*\"finished\":\"[^\"]+\".*");
          if (done) all.put(e.getKey(), HandService.published(e.getValue()));
        } catch (Exception x) { LOG.info("CCSBUE: hidden hands: not published yet (" + x + ")"); }
      }
      SwingUtilities.invokeLater(() -> {
        finishing = false;
        if (!game.equals(gid)) return;
        Game g = m.game();
        for (char p : gs.keySet()) {   // in order, the main pile first
          List<Hands.Card> got = all.get(p);
          if (got == null || got.isEmpty()) break;
          Map<Integer, String[]> pubd = new TreeMap<>();
          for (Hands.Card c : got) { open.put(at(p, c.k), new String[] { c.card, c.salt }); pubd.put(c.k, new String[] { c.card, c.salt }); }
          pilesPublished.add(p);
          // every card recorded in the game itself (checked against the deal on both computers): saves, logs, films and
          // reports of the finished game then show them without asking the service (as CCN UE)
          if (g != null && g.hiddenHands() && !g.hiddenPublished(p)) {
            Side by = me != null ? me : Side.values()[0];
            try { m.act(new Action(Action.Type.NOTE, Game.hiddenPublishNote(p), by.name(), HiddenHands.publishText(pubd))); }
            catch (RuntimeException ex) { LOG.info("CCSBUE: hidden hands: published cards not recorded (" + ex + ")"); break; }
          }
        }
        if (pilesPublished.containsAll(piles)) { published = true; if (m.game() != null) view(m.game(), side, true); }
        refresh();
      });
    }, "ccsbue-hands-finish").start();
  }
  /** Every card of a game, once published (blocks: off the event thread): for replays, films and reports of other games. */
  /** Each pile's cards published so far (a pile's note is recorded after the main pile's). */
  private final Set<Character> pilesPublished = ConcurrentHashMap.newKeySet();
  static Map<Integer, String[]> publishedCards(String game) {
    Map<Integer, String[]> out = new HashMap<>();
    try { for (Hands.Card c : HandService.published(game)) out.put(c.k, new String[] { c.card, c.salt }); } catch (Exception e) { }
    return out;
  }
  private void refresh() { m.refresh(); }

  // ---------------------------------------------------------------- an action that needs the service

  /** True when this computer's own action needs the service: it is asked in the background, the action is completed,
   *  and then retried. fail gets anything the service refused. */
  boolean resolve(Game g, String game, Action a, HiddenHands.Need n, Runnable retry, Consumer<Exception> fail) {
    if (n instanceof HiddenHands.NeedReveal && HiddenHands.revealOwn(g, a, (HiddenHands.NeedReveal) n)) { SwingUtilities.invokeLater(retry); return true; }
    if (game == null) { fail.accept(new IllegalStateException("no game id")); return false; }
    if (!game.equals(gid)) { fail.accept(new IllegalStateException("another game is on this computer")); return false; }   // (a new game's was taken over before its start: starting)
    final char pile = n.pile;
    if (pile != 'H') {   // an extra deck: its own service game (named by the game, or by the start options at the opening)
      String pg = g.hiddenGame(pile); ExtraDeck<Scenario> x = extra(pile);
      if (pg == null && x != null) pg = x.gameIn(a.args);
      if (pg == null || !pg.equals(gameOf(pile))) { fail.accept(new IllegalStateException("another game is on this computer")); return false; }
      game = pg;
    }
    final String pileGame = game;
    final boolean proof = pile != 'H' || (g.hiddenHands() ? g.hiddenProof() : a.args.contains(HiddenHands.PROOF));
    final int next = g.hiddenLastDeal(pile) + 1; final String hash = Fair.actionHash(a.core());
    m.busy(true); m.flash(ccsbue.ui.I18n.t("ui.module.serviceWaiting"));
    new Thread(() -> {
      Exception err = null;
      try {
        if (n instanceof HiddenHands.NeedDeal) {
          HiddenHands.NeedDeal nd = (HiddenHands.NeedDeal) n; final ccue.vassal.HandWatch w = watcher(pile);
          String st = nd.place.equals(Hands.OPENING) ? STARTERS.get(pileGame) : null;
          HandService.Deal d = proof ? HandService.deal(pileGame, nd.place, hash, Game.hiddenSeat(nd.side), nd.count, nd.used, nd.back, nd.rolls, w.since(), st != null ? HandService.Caller.starter(st) : me(true, pile))
              : HandService.deal(pileGame, Math.max(next, lastDeal + 1), hash, Game.hiddenSeat(nd.side), nd.count);   // (a game started before 0.0.14)
          if (pile == 'H') lastDeal = Math.max(lastDeal, d.d); else lastDeals.merge(pile, d.d, Math::max);
          if (d.news != null) SwingUtilities.invokeLater(() -> heard(pile, w, d.news));
          a.withDeal(pile, HiddenHands.dealText(d.d, d.seat, d.cards, d.sig));
          if (nd.side == side && keyOf(pile) != null) openHeld(pile, d.cards);
        } else if (n instanceof HiddenHands.NeedReveal) {
          HiddenHands.NeedReveal nr = (HiddenHands.NeedReveal) n;
          for (int i = 0; i < nr.ks.size(); i++) {
            int k = nr.ks.get(i);
            String[] own = nr.owners.get(i) == side ? opener(pile, k) : null;
            if (own != null) { a.withReveal(pile, HiddenHands.revealText(k, own[0], own[1])); continue; }   // (also one this very action deals)
            Hands.Card c = HandService.reveal(pileGame, k, hash, nr.reason, me(proof, pile));
            a.withReveal(pile, HiddenHands.revealText(c.k, c.card, c.salt));
          }
        } else if (n instanceof HiddenHands.NeedBack) {
          List<Hands.Card> back = new ArrayList<>(); StringBuilder ks = new StringBuilder();
          for (String[] c : ((HiddenHands.NeedBack) n).cards) { back.add(new Hands.Card(Integer.parseInt(c[0]), c[1], c[2])); if (ks.length() > 0) ks.append(','); ks.append(c[0]); }
          HandService.giveBack(pileGame, hash, back, me(proof, pile));
          a.withBack(pile, ks.toString());
        }
      } catch (Exception e) { err = e; }
      final Exception fault = err;
      SwingUtilities.invokeLater(() -> {
        m.busy(false);
        if (fault != null) { LOG.warn("CCSBUE: hidden hands: " + n.getMessage() + " not done (" + fault + ")"); fail.accept(fault); return; }
        retry.run();
      });
    }, "ccsbue-hands").start();
    return true;
  }
  /** Who this computer is to the service: its seat with its token (null in a game started before 0.0.14, which asks none). */
  private HandService.Caller me(boolean proof) { return me(proof, 'H'); }
  private HandService.Caller me(boolean proof, char pile) {
    if (!proof) return null; Hands.SeatKey sk = keyOf(pile);
    if (sk == null || side == null) throw new IllegalStateException(claimRefused != null ? "this computer holds no hand in this game" : "this computer's hand is not claimed yet");
    return HandService.Caller.seat(Game.hiddenSeat(side), sk);
  }

  // ---------------------------------------------------------------- the service's record, watched for this player (as CCN UE)

  private ccue.vassal.HandWatch watcher = new ccue.vassal.HandWatch(); private long lastWatch; private int watchedAt = -1; private volatile boolean watching;
  /** Asked again no sooner than this (after a failure; HandWatch.due says when it is needed at all). */
  static long WATCH_MS = 60_000;
  /** The deck the service deals from against the one this battle should have, worked out here from the scenario and the
   *  start options (Mark, 31 Dec 2026): a computer that starts a game with another deck is found out by the other one. */
  private final Set<Character> deckToldPiles = ConcurrentHashMap.newKeySet();
  private void deckLook(char pile, String record) {
    if (deckToldPiles.contains(pile)) return;
    Game g = m.game(); Set<String> o = new TreeSet<>(startOptions(g)); ExtraDeck<Scenario> x = extra(pile);
    if (ccue.vassal.HandWatch.deckMatches(record, pile == 'H' || x == null ? HiddenHands.deckOf(g.scenario, o) : x.cards.apply(g.scenario, o))) return;
    deckToldPiles.add(pile); deckTold = true; LOG.warn("hidden hands: the registered deck " + pile + " is not this battle's");
    m.warn(ccsbue.ui.I18n.t("ui.hidden.deck"), ccsbue.ui.I18n.t("ui.hidden.deckLine"));
  }
  /** The options the game was started with, as recorded. */
  private static List<String> startOptions(Game g) {
    for (String h : g.encodedHistory()) { Action a = Action.decode(h); if (a.args.contains("START")) { List<String> l = new ArrayList<>(a.args); l.remove("START"); return l; } }
    return new ArrayList<>(g.options());
  }
  /** Follows the service's record for this player and warns of a card of theirs shown at the other computer's asking that
   *  the game does not show, of their hand held by another computer, and of an opponent who held this seat before. What is
   *  new comes with each deal's reply; it is asked for only when the game comes up, or has gone on long without a deal
   *  (Mark, 31 Dec 2026: "I do want it"; before, the whole record was read every minute). */
  private void watch(Game g) {
    if (published || key == null || side == null || !g.hiddenProof()) return;
    final int at = g.historySize();
    if (at != watchedAt) {
      watchedAt = at;
      for (char p : piles) {
        Hands.SeatKey sk = keyOf(p); if (sk == null) continue;
        List<ccue.vassal.HandWatch.Finding> f = watcher(p).look(mine(sk), k -> g.hiddenWasShown(p, k), at);
        if (!f.isEmpty()) SwingUtilities.invokeLater(() -> tell(p, f));
      }
    }
    long now = System.currentTimeMillis();
    if (watching || now - lastWatch < WATCH_MS && lastWatch > 0) return;
    final Map<Character, ccue.vassal.HandWatch> ask = new LinkedHashMap<>(); final Map<Character, String> gs = new HashMap<>();
    for (char p : piles) if (keyOf(p) != null && gameOf(p) != null && watcher(p).due(now, at)) { ask.put(p, watcher(p)); gs.put(p, gameOf(p)); }
    if (ask.isEmpty()) return;
    watching = true; lastWatch = now;
    new Thread(() -> {
      Map<Character, String> got = new HashMap<>();
      for (Map.Entry<Character, ccue.vassal.HandWatch> e : ask.entrySet()) try { got.put(e.getKey(), HandService.news(gs.get(e.getKey()), e.getValue().since())); } catch (Exception x) { LOG.info("CCSBUE: hidden hands: record not read (" + x + ")"); }
      SwingUtilities.invokeLater(() -> { watching = false; for (Map.Entry<Character, String> e : got.entrySet()) heard(e.getKey(), ask.get(e.getKey()), e.getValue()); });
    }, "ccsbue-hands-watch").start();
  }
  /** Each extra pile's record watcher (the main pile's is {@link #watcher}). */
  private final Map<Character, ccue.vassal.HandWatch> watchers = new ConcurrentHashMap<>();
  private ccue.vassal.HandWatch watcher(char pile) { return pile == 'H' ? watcher : watchers.computeIfAbsent(pile, p -> new ccue.vassal.HandWatch()); }
  private Map<String, String> mine(Hands.SeatKey sk) { return Collections.singletonMap(Game.hiddenSeat(side), sk.pub); }
  /** News of a pile's record, asked for or with a deal's reply (event thread; w: the watcher it was asked for). */
  private void heard(char pile, ccue.vassal.HandWatch w, String news) {
    Game g = m.game(); Hands.SeatKey sk = keyOf(pile);
    if (news == null || w != watcher(pile) || g == null || !g.hiddenHands() || sk == null || side == null) return;
    deckLook(pile, news); tell(pile, w.hear(news, mine(sk), k -> g.hiddenWasShown(pile, k), g.historySize(), System.currentTimeMillis()));
  }
  private void tell(char pile, List<ccue.vassal.HandWatch.Finding> found) {
    for (ccue.vassal.HandWatch.Finding f : found) {
      LOG.warn("CCSBUE: hidden hands: " + f + " in game " + gameOf(pile));
      if (f.kind != ccue.vassal.HandWatch.Kind.REVEALED && !toldKinds.add(f.kind + "@" + gid)) continue;   // (each pile's record says it: told once)
      if (f.kind == ccue.vassal.HandWatch.Kind.SEAT_TAKEN) m.warn(ccsbue.ui.I18n.t("ui.hidden.seatTaken"), ccsbue.ui.I18n.t("ui.hidden.seatLine", m.me()));
      else if (f.kind == ccue.vassal.HandWatch.Kind.SEEN) m.warn(ccsbue.ui.I18n.t("ui.hidden.seen"), ccsbue.ui.I18n.t("ui.hidden.seenLine", m.me()));
      else { String[] c = open.get(at(pile, f.k)); String card = c == null ? "?" : pile == 'D' ? ccsbue.ui.I18n.dragon(ccsbue.engine.Dragon.valueOf(c[0])) : ccsbue.ui.I18n.card(ccsbue.engine.Card.valueOf(c[0])); m.warn(ccsbue.ui.I18n.t("ui.hidden.shownEarly", card), ccsbue.ui.I18n.t("ui.hidden.shownLine", m.me(), card)); }
    }
  }
  /** Seat findings already told for a game (each pile's record has them). */
  private final Set<String> toldKinds = ConcurrentHashMap.newKeySet();
  /** The highest deal number the service gave this computer in each extra pile. */
  private final Map<Character, Integer> lastDeals = new ConcurrentHashMap<>();
  /** The highest deal number the service gave this computer (numbers used by undone actions stay used). */
  private volatile int lastDeal;
}
