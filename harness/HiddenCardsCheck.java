// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.ChatServerFactory;
import VASSAL.chat.Room;
import VASSAL.chat.node.NodeClientFactory;
import ccsbue.engine.*;
import ccsbue.engine.Action;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.vassal.HandService;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.swing.*;

/**
 * Hidden hands protect every card (core standards row "Hidden hands protect every card", register hands.allCards; Mark,
 * 31 Dec 2026, 23:00: "Yes, protect dragon cards. Core standard should be to protect all cards."). Real copies of the
 * module, each with its own home, play games with hidden hands on through both decks the game has (the Command cards and
 * the Dragon cards, each dealt locked by a local copy of the dice service), and at many points each copy writes what it
 * holds: its saved game (.vsav), its automatic log (.vlog, which also holds every command it was sent), the texts of
 * every window on its screen, and once a dump of its whole memory. Once the game is over and the service has published
 * every card, {@code verify} looks in each of them for every card that copy could not see at that point: its salt (16
 * random bytes known only with the card) must not be there, and on the screen its name may show only where the card is
 * one everyone can see or the player's own. The player's own cards must be found (so the search is known to work).
 * <ul>
 * <li>live: two players and an observer in one game room on a local Vassal server
 *     ({@code host}, {@code join}, {@code watch} at once);</li>
 * <li>by email ({@code -Dmail=true}): one visit of one player at a time, the other's copy shut (a shell loop runs host
 *     and join in turn on the same out folder), and after each visit an observer opens that visit's save
 *     ({@code watch}).</li>
 * </ul>
 * A game begun before this rule (without {@link HiddenHands#DRAGONS}: {@code -Dccsbue.hiddenDragons=false}) plays on as
 * it was: run the same with that and both piles' parts still pass for the Command cards.
 *   java -cp "$V/*" VASSAL.chat.node.Server -port 5071 -URL null
 *   xvfb-run -a java -Duser.home=H1 -Dccue.diceUrl=.. -Dccsbue.diceUrl=.. -Dccue.diceKey=..
 *       -cp "build/harness:build/mod:$V/*" ccsbue.vassal.HiddenCardsCheck host|join|watch|verify <vmod> <out> 5071 <code> <options,-> <every>
 * every: a snapshot every so many actions (live). verify reads the out folder only (and the published cards).
 */
public final class HiddenCardsCheck {
  static PrintStream log; static String out, role; static int fails, oks;
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (ok) oks++; else fails++; }
  static boolean on(String f) { return new File(out, f).exists(); }
  static void mark(String f) throws IOException { new File(out, f).createNewFile(); }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }

  public static void main(String[] a) throws Exception {
    if (System.getProperty("ccsbue.testReports") == null) System.setProperty("ccsbue.testReports", "off");
    role = a[0]; out = a[2]; new File(out).mkdirs();
    boolean mail = Boolean.getBoolean("mail");
    log = new PrintStream(new FileOutputStream(out + "/" + role + (mail ? "-mail" : "") + ".log", true), true, "UTF-8");
    HiddenOnlineCheck.log = log; HiddenOnlineCheck.out = out; HiddenOnlineCheck.role = role;
    HiddenPlay.WATCH_MS = 3000;
    try {
      if (role.equals("verify")) verify();
      else run(a[1], Integer.parseInt(a[3]), a[4], a[5], Integer.parseInt(a[6]), mail);
    } catch (Throwable t) { t.printStackTrace(log); fails++; }
    log.println(fails == 0 ? "ALL OK (" + oks + ")" : "FAILURES " + fails); Thread.sleep(500); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }

  // ---------------------------------------------------------------- a copy of the module

  static void run(String vmod, int port, String code, String options, int every, boolean mail) throws Exception {
    Set<String> opts = new TreeSet<>(Arrays.asList(options.split(","))); opts.remove("-"); opts.add("SECURE_DICE");
    boolean host = role.equals("host"), watch = role.equals("watch");
    HiddenOnlineCheck.dialogs();
    String load = mail && watch ? latestVisitSave() : null;
    if (mail && watch && load == null) { log.println("no visit saved yet"); return; }
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) throw new IllegalStateException("the module did not open"); }
    GameModule gm = GameModule.getGameModule(); CCSBUEModule m = CCSBUEModule.getInstance();
    String who = host ? "Hideyoshi" : watch ? "Ieyasu" : "Katsuie";
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, who); gm.getPrefs().setValue(GameModule.SECRET_NAME, who + "-pw"); GameModule.setUserId(who + "-pw");
      JFrame f = gm.getPlayerWindow(); f.setExtendedState(java.awt.Frame.NORMAL); f.setSize(1440, 875); f.setLocation(0, 0);
      Properties p = new Properties(); p.setProperty(ChatServerFactory.TYPE_KEY, VASSAL.chat.node.PrivateNodeClientFactory.PRIVATE_TYPE);
      p.setProperty(NodeClientFactory.NODE_HOST, "localhost"); p.setProperty(NodeClientFactory.NODE_PORT, String.valueOf(port));
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p); });
    Thread.sleep(2500); idle();
    if (System.getProperty("discord") != null && !ccue.vassal.AccountIdentity.get().signedIn()) HiddenOnlineCheck.signIn();   // two-player games need Discord (0.0.95)
    if (mail) { if (watch) watchSave(gm, m, load); else mailVisit(gm, m, code, opts, host); return; }
    if (host) {
      SwingUtilities.invokeAndWait(() -> { try { HiddenOnlineCheck.call(m, CCSBUEModule.class, "newGame", new Class<?>[0]); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(1500); idle();
      SwingUtilities.invokeAndWait(() -> { try { m.claimSide(ccsbue.ui.ScenarioBrowser.BOTTOM); m.startNew(code, opts); m.whereNext("ONLINE"); } catch (Exception e) { e.printStackTrace(log); } });
      long tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000) { Room r = HiddenOnlineCheck.room(gm); if (r != null && r.getName().startsWith("CCSBUE ")) break; Thread.sleep(300); }
      log.println("hosted in room " + (HiddenOnlineCheck.room(gm) == null ? null : HiddenOnlineCheck.room(gm).getName()));
      for (int i = 0; i < 360 && !(on("seated") && on("watching")); i++) Thread.sleep(500);
      Thread.sleep(2500);
      for (int i = 0; i < 20 && !m.mayStart(); i++) Thread.sleep(500); log.println("host may start " + m.mayStart() + (m.mayStart() ? "" : ": " + m.startHint())); if (m.mayStart()) SwingUtilities.invokeAndWait(m::startGame);
    } else {
      List<Room> rooms = null; long tw = System.currentTimeMillis(); Class<?> lobby = Class.forName("ccsbue.vassal.Lobby");
      if (watch) for (int i = 0; i < 240 && !on("seated"); i++) Thread.sleep(500);   // the observer comes in after the second player has sat down
      SwingUtilities.invokeAndWait(() -> { try { HiddenOnlineCheck.call(null, lobby, "connect", new Class<?>[] { Runnable.class }, (Runnable) () -> { }); } catch (Exception e) { e.printStackTrace(log); } });
      while (System.currentTimeMillis() - tw < 90000) {
        @SuppressWarnings("unchecked") final List<Room>[] got = new List[1];
        SwingUtilities.invokeAndWait(() -> { try { @SuppressWarnings("unchecked") List<Room> l = (List<Room>) HiddenOnlineCheck.call(null, lobby, "rooms", new Class<?>[0]); got[0] = l; } catch (Exception e) { e.printStackTrace(log); } });
        rooms = got[0]; if (rooms != null && !rooms.isEmpty()) break; Thread.sleep(500);
      }
      check(rooms != null && !rooms.isEmpty(), "the host's room is found"); if (rooms == null || rooms.isEmpty()) return;
      Room r0 = rooms.get(0);
      SwingUtilities.invokeAndWait(() -> { m.skipVassalSidePrompt(); if (watch) m.watchNext = true; else m.seatOffer = true; ((ChatServerConnection) gm.getServer()).setRoom(r0); });
      for (int i = 0; i < 120 && m.game == null; i++) Thread.sleep(250);
      Thread.sleep(3000);
      if (!watch) { SwingUtilities.invokeAndWait(() -> { if (m.mySide() == null) m.claimSide(ccsbue.ui.ScenarioBrowser.TOP); }); Thread.sleep(1500); mark("seated");
        for (int i = 0; i < 240 && !on("watching"); i++) Thread.sleep(500);
        Thread.sleep(6000); log.println("joiner may start " + m.mayStart()); if (m.mayStart() && m.game.historySize() == 0) SwingUtilities.invokeAndWait(m::startGame); }   // the joiner's side moves first: it presses Start
      else { Thread.sleep(1500); mark("watching"); check(m.mySide() == null, "the observer holds no side"); }
    }
    for (int i = 0; i < 400 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(250);
    Thread.sleep(2000);
    check(m.game != null && m.game.hiddenHands() && m.game.hiddenDragons() == !HiddenPlay.EXTRA.isEmpty(), "hidden hands, Dragon cards too: " + (m.game == null ? null : m.game.hiddenDragons()));
    if (m.game == null || !m.game.hiddenHands()) return;
    if (!watch) {   // the seat's hand opens here, also when the site answered the claim "busy" first (core ClaimRetry, v0.247.0)
      long th = System.currentTimeMillis(); boolean keyed = false; Object refused = null;
      for (int i = 0; i < 240 && !keyed; i++) {
        final Object[] r = new Object[2];
        SwingUtilities.invokeAndWait(() -> { try { r[0] = HiddenOnlineCheck.call(m.hidden, HiddenPlay.class, "allKeyed", new Class<?>[0]); java.lang.reflect.Field f = HiddenPlay.class.getDeclaredField("claimRefused"); f.setAccessible(true); r[1] = f.get(m.hidden); } catch (Exception e) { e.printStackTrace(log); } });
        keyed = Boolean.TRUE.equals(r[0]); refused = r[1]; if (refused != null) break; if (!keyed) Thread.sleep(250);
      }
      log.println("HAND OPEN " + role + ": " + keyed + " after " + (System.currentTimeMillis() - th) + " ms, refused " + refused);
      if (Boolean.getBoolean("expectRefused")) { check(!keyed && refused != null, "a real refusal is kept: " + refused); return; }
      check(keyed && refused == null, "this seat's hand opened with no refusal");
    }
    write("games", new StringBuilder(m.game.hiddenGame() + "\n" + (m.game.hiddenGame('D') == null ? "" : m.game.hiddenGame('D'))));
    Side me = m.mySide(); int[] n = new int[2]; int next = every, dumpAt = Integer.getInteger("dumpAt", 3 * every);
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(role.hashCode()); RandomPlayer rp = new RandomPlayer(r);
    long quiet = System.currentTimeMillis(), end = System.currentTimeMillis() + Integer.getInteger("secs", 900) * 1000L; int seen = -1; boolean dumped = false;
    while (System.currentTimeMillis() < end && m.game.phase() != Game.Phase.OVER) {
      int h = m.game.historySize();
      if (h >= next) { Thread.sleep(watch ? 200 : 0); snap(gm, m, "at" + h, !dumped && h >= dumpAt); dumped |= h >= dumpAt; next = h + every; }
      boolean[] did = { false };
      if (!watch) SwingUtilities.invokeAndWait(() -> {
        Game g = m.game; Decision d = g.decision(); if (d == null || !m.canAct(d.side) || m.serviceBusy || !m.rollPending.isEmpty() || !m.awaitingCommit.isEmpty() || m.server.playingBack()) return;
        for (Card c : g.hand(me)) if (c.isHidden()) return; for (Dragon c : g.dragonHand(me)) if (c.isHidden()) return;   // still being opened
        Action x = null; for (int i = 0; i < 20 && x == null; i++) { Action y = i < 3 ? bot.choose(g, r) : rp.choose(g); if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x == null) return;
        try { m.act(x); n[0]++; did[0] = true; } catch (IllegalArgumentException e) { n[1]++; log.println("REFUSED " + x.core() + " at " + d + ": " + e.getMessage()); }
      });
      SwingUtilities.invokeAndWait(() -> { Card e = m.game.effectiveCard(); if (e != null) everPublic.add(ccsbue.ui.I18n.card(e)); });   // a card played as another section's (Tactical Wisdom) is named so in the log
      if (h != seen) { seen = h; quiet = System.currentTimeMillis(); }
      if (System.currentTimeMillis() - quiet > 90000) { check(false, "stuck at " + h + " actions: " + m.game.decision()); break; }
      Thread.sleep(did[0] ? 25 : 60);
    }
    log.println("PLAYED " + n[0] + " here, " + n[1] + " refused, " + m.game.historySize() + " in the game, " + m.game.phase());
    // the table check (fingerprints sent every move): the two copies' games must never differ (0.0.107: with hidden hands
    // the fingerprint held this computer's own cards, so every game reported "a bug" and the host's copy was sent round)
    Thread.sleep(9000);   // a last round of fingerprints (heartbeat every 5 s, sent again after 8 s quiet)
    log.println("RECOVERIES " + role + ": " + m.recoveries);
    check(!m.recoveries.containsKey("bug"), "the table check found no difference between the copies (" + m.recoveries + ")");
    check(n[1] == 0, "no step refused");
    check(m.game.phase() == Game.Phase.OVER, "the game was played to its end");
    for (int i = 0; i < 240 && !(m.game.hiddenPublished() && m.game.hiddenPublished('D') == m.game.hiddenDragons()); i++) { SwingUtilities.invokeAndWait(() -> { if (m.panel != null) m.panel.refresh(); }); Thread.sleep(250); }
    check(m.game.hiddenPublished() && (!m.game.hiddenDragons() || m.game.hiddenPublished('D')), "at the end every card is shown, Dragon cards too");
    write("end-" + role, new StringBuilder(m.stateDigest()));
    mark("done-" + role);
  }

  /** What this copy holds now: its save, its log, its screen's texts, and (once) its memory; with the cards it can't
   *  see and its own, by pile and number. */
  static final Set<String> everPublic = Collections.synchronizedSet(new HashSet<>());
  static void snap(GameModule gm, CCSBUEModule m, String tag, boolean heap) throws Exception {
    File d = new File(out, "snap-" + role + "-" + tag); d.mkdirs();
    StringBuilder un = new StringBuilder(), own = new StringBuilder(), names = new StringBuilder(), pub = new StringBuilder(), screen = new StringBuilder();
    String[] hist = { null }; boolean[] steady = { false };
    for (int tries = 0; tries < 20 && !steady[0]; tries++) {   // the game can take a step from the network meanwhile: snapshots only from a game that stood still
    un.setLength(0); own.setLength(0); names.setLength(0); pub.setLength(0); screen.setLength(0); if (tries > 0) Thread.sleep(150);
    SwingUtilities.invokeAndWait(() -> {
      Game g = m.game; Side me = m.mySide(); int h0 = g.historySize();
      for (char p : g.hiddenPiles()) for (Side s : Side.values()) for (Hands.Slot x : g.hiddenHeld(p, s)) if (s == me || !g.hiddenWasShown(p, x.k)) (s == me ? own : un).append(p).append(':').append(x.k).append('\n');
      if (me != null) { for (Card c : g.hand(me)) names.append(ccsbue.ui.I18n.card(c)).append('\n'); for (Dragon c : g.dragonHand(me)) names.append(ccsbue.ui.I18n.dragon(c)).append('\n'); }
      for (Side s : Side.values()) { for (Card c : g.hand(s)) if (!c.isHidden() && (s != me || true)) pub.append(s == me ? "" : ccsbue.ui.I18n.card(c) + "\n"); for (Dragon c : g.dragonHand(s)) if (!c.isHidden() && s != me) pub.append(ccsbue.ui.I18n.dragon(c)).append('\n'); }
      for (Card c : g.discardPile()) pub.append(ccsbue.ui.I18n.card(c)).append('\n');
      for (Dragon c : g.dragonDiscardPile()) pub.append(ccsbue.ui.I18n.dragon(c)).append('\n');
      for (Side s : Side.values()) { Dragon x = g.dragonPlayed(s); if (x != null) pub.append(ccsbue.ui.I18n.dragon(x)).append('\n'); }
      if (g.played() != null) pub.append(ccsbue.ui.I18n.card(g.played())).append('\n');
      if (g.effectiveCard() != null) everPublic.add(ccsbue.ui.I18n.card(g.effectiveCard())); synchronized (everPublic) { for (String x : everPublic) pub.append(x).append('\n'); }
      for (Map.Entry<Integer, String[]> e : g.hiddenShown().entrySet()) pub.append(ccsbue.ui.I18n.card(Card.valueOf(e.getValue()[0]))).append('\n');
      for (Map.Entry<Integer, String[]> e : g.hiddenShown('D').entrySet()) pub.append(ccsbue.ui.I18n.dragon(Dragon.valueOf(e.getValue()[0]))).append('\n');
      for (Window w : Window.getWindows()) if (w.isShowing()) texts(w, screen);
      try { gm.getGameState().saveGame(new File(d, "game.vsav")); } catch (Exception e) { e.printStackTrace(log); }
      hist[0] = String.join("\n", g.encodedHistory()); steady[0] = m.game == g && g.historySize() == h0;
    });
    }
    if (!steady[0]) log.println("snapshot " + tag + ": the game never stood still");
    write(d.getName() + "/unseen", un); write(d.getName() + "/own", own); write(d.getName() + "/names", names); write(d.getName() + "/public", pub); write(d.getName() + "/screen", screen);
    write(d.getName() + "/history", new StringBuilder(hist[0]));
    File lg = AutoLog.current; if (lg != null && lg.exists()) Files.copy(lg.toPath(), new File(d, "game.vlog").toPath(), StandardCopyOption.REPLACE_EXISTING);
    if (heap) {
      java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class).dumpHeap(new File(d, "memory.hprof").getPath(), false);
      // A card the opponent plays can arrive between the look above and the dump: what the dump may not hold is what
      // was unseen both before and after it (seen once, a card stays seen).
      Set<String> after = new HashSet<>();
      SwingUtilities.invokeAndWait(() -> { Game g = m.game; Side me = m.mySide();
        for (char p : g.hiddenPiles()) for (Side s : Side.values()) for (Hands.Slot x : g.hiddenHeld(p, s)) if (s != me && !g.hiddenWasShown(p, x.k)) after.add(p + ":" + x.k); });
      StringBuilder both = new StringBuilder(); for (String k : un.toString().split("\n")) if (!k.isEmpty() && after.contains(k)) both.append(k).append('\n');
      if (both.length() != un.length()) log.println("snapshot " + tag + ": a card was shown while memory was written");
      write(d.getName() + "/unseen", both);
    }
    log.println("snapshot " + d.getName() + (heap ? " with memory" : "") + (lg == null ? ", no log file" : ""));
  }
  /** Every text a window shows or holds for a hover: labels, buttons, text fields, lists, trees, tables, tool tips. */
  static void texts(Component c, StringBuilder b) {
    if (c instanceof JComponent) { String t = ((JComponent) c).getToolTipText(); if (t != null) b.append(t).append('\n'); }
    if (c instanceof JLabel) b.append(((JLabel) c).getText()).append('\n');
    if (c instanceof AbstractButton) b.append(((AbstractButton) c).getText()).append('\n');
    if (c instanceof javax.swing.text.JTextComponent) b.append(((javax.swing.text.JTextComponent) c).getText()).append('\n');
    if (c instanceof JList) { ListModel<?> lm = ((JList<?>) c).getModel(); for (int i = 0; i < lm.getSize(); i++) b.append(lm.getElementAt(i)).append('\n'); }
    if (c instanceof JTree) { JTree t = (JTree) c; javax.swing.tree.TreeModel tm = t.getModel(); if (tm != null) tree(tm, tm.getRoot(), b); }
    if (c instanceof JTable) { JTable t = (JTable) c; for (int i = 0; i < t.getRowCount(); i++) for (int j = 0; j < t.getColumnCount(); j++) b.append(t.getValueAt(i, j)).append('\t'); b.append('\n'); }
    if (c instanceof Window) { String t = c instanceof java.awt.Frame ? ((java.awt.Frame) c).getTitle() : c instanceof java.awt.Dialog ? ((java.awt.Dialog) c).getTitle() : null; if (t != null) b.append(t).append('\n'); }
    if (c instanceof Container) for (Component x : ((Container) c).getComponents()) texts(x, b);
  }
  static void tree(javax.swing.tree.TreeModel m, Object n, StringBuilder b) { b.append(n).append('\n'); for (int i = 0; i < m.getChildCount(n); i++) tree(m, m.getChild(n, i), b); }

  // ---------------------------------------------------------------- by email

  /** One visit of one player: as HiddenOnlineCheck.mail, with a snapshot (and a memory dump on every other visit) at the
   *  end of the visit, its save kept for the observer. */
  static void mailVisit(GameModule gm, CCSBUEModule m, String code, Set<String> opts, boolean host) throws Exception {
    boolean first = !on("room");
    if (first) {
      SwingUtilities.invokeAndWait(() -> { if (!gm.getGameState().isGameStarted()) gm.getGameState().setup(true); }); idle(); Thread.sleep(800);
      SwingUtilities.invokeAndWait(() -> { m.claimSide(ccsbue.ui.ScenarioBrowser.BOTTOM); m.startNew(code, opts); m.server.wanted = true; });
      idle(); SwingUtilities.invokeAndWait(m::startGame);
    } else { String id = read("room").trim(); SwingUtilities.invokeLater(() -> m.server.open(id, gm.getPlayerWindow(), host ? "BOTTOM" : "TOP", false)); }
    for (int i = 0; i < 300 && (m.game == null || m.game.historySize() == 0 || m.server.link() == null); i++) Thread.sleep(200);
    check(m.game != null && m.server.link() != null && m.game.hiddenHands() && m.game.hiddenDragons() == !HiddenPlay.EXTRA.isEmpty(), "the by-email game is open, with hidden hands (Dragon cards too)");
    if (m.game == null || m.server.link() == null) return;
    if (first) { write("room", new StringBuilder(m.server.link().game)); write("games", new StringBuilder(m.game.hiddenGame() + "\n" + (m.game.hiddenGame('D') == null ? "" : m.game.hiddenGame('D')))); }
    for (int i = 0; i < 600 && m.server.playingBack(); i++) Thread.sleep(200);
    Thread.sleep(2500);
    Side me = m.mySide(); int[] n = new int[2]; Random r = new Random(m.game.historySize());
    if (Boolean.getBoolean("concede") && m.game.phase() != Game.Phase.OVER) SwingUtilities.invokeAndWait(() -> m.act(new Action(Action.Type.CONCEDE, me.name())));   // to see the end by email
    HeuristicBot bot = new HeuristicBot(); RandomPlayer rp = new RandomPlayer(r); long quiet = System.currentTimeMillis();
    while (System.currentTimeMillis() - quiet < 6000 && m.game.phase() != Game.Phase.OVER) {
      boolean[] did = { false };
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game; Decision d = g.decision(); if (d == null || !m.canAct(d.side) || m.serviceBusy || !m.rollPending.isEmpty() || !m.awaitingCommit.isEmpty() || m.server.playingBack()) return;
        for (Card c : g.hand(me)) if (c.isHidden()) return; for (Dragon c : g.dragonHand(me)) if (c.isHidden()) return;
        Action x = null; for (int i = 0; i < 20 && x == null; i++) { Action y = i < 3 ? bot.choose(g, r) : rp.choose(g); if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x != null) try { m.act(x); n[0]++; did[0] = true; } catch (IllegalArgumentException e) { n[1]++; log.println("REFUSED " + x.core() + " at " + d + ": " + e.getMessage()); }
      });
      if (did[0]) quiet = System.currentTimeMillis(); Thread.sleep(60);
    }
    Thread.sleep(2500);
    int visit = new File(out).list((dd, f) -> f.startsWith("snap-host-visit") || f.startsWith("snap-join-visit")).length + 1;
    log.println("VISIT " + visit + " " + role + " me " + me + ": " + n[0] + " played, now " + m.game.historySize() + " actions, " + m.game.phase());
    check(n[1] == 0, "nothing refused");
    boolean over = m.game.phase() == Game.Phase.OVER;
    if (over) for (int i = 0; i < 120 && !(m.game.hiddenPublished() && m.game.hiddenPublished('D') == m.game.hiddenDragons()); i++) { SwingUtilities.invokeAndWait(() -> { if (m.panel != null) m.panel.refresh(); }); Thread.sleep(250); }
    if (!over) snap(gm, m, String.format("visit%03d", visit), visit % 2 == 1);
    if (over) log.println("published: Command cards " + m.game.hiddenPublished() + ", Dragon cards " + m.game.hiddenPublished('D') + " (Dragon pile " + m.game.hiddenDragons() + ")");
    if (over) { if (on("over")) check(m.game.hiddenPublished() && (!m.game.hiddenDragons() || m.game.hiddenPublished('D')), "both have seen the end: every card is shown"); mark("over"); }
  }
  /** The save of the latest visit, for the observer. */
  static String latestVisitSave() {
    String[] l = new File(out).list((d, f) -> f.matches("snap-(host|join)-visit\\d+"));
    if (l == null || l.length == 0) return null;
    Arrays.sort(l, Comparator.comparing(f -> f.replaceAll(".*visit", "")));
    File f = new File(new File(out, l[l.length - 1]), "game.vsav"); return f.exists() ? f.getPath() : null;
  }
  /** An observer opens a player's save (by email: the file a player passes on), and writes what it holds. */
  static void watchSave(GameModule gm, CCSBUEModule m, String save) throws Exception {
    SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInBackground(new File(save)));
    for (int i = 0; i < 240 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(250);
    idle(); Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { if (m.mySide() != null) { try { HiddenOnlineCheck.call(m, CCSBUEModule.class, "watchOnly", new Class<?>[0]); } catch (Exception e) { log.println("no watchOnly: " + e); } } });
    check(m.game != null && m.game.hiddenHands(), "the observer opened the save " + save);
    if (m.game == null) return;
    log.println("observer side " + m.mySide());
    String tag = new File(save).getParentFile().getName().replaceAll(".*-(visit\\d+)", "$1");
    snap(gm, m, tag, true);
  }

  // ---------------------------------------------------------------- the check, once every card is published

  static void verify() throws Exception {
    String[] g = read("games").split("\n"); String hg = g[0].trim(), dg = g.length > 1 ? g[1].trim() : "";
    Map<String, String[]> card = new HashMap<>();   // "H:k" / "D:k" -> {name, salt}
    for (Hands.Card c : HandService.published(hg)) card.put("H:" + c.k, new String[] { ccsbue.ui.I18n.card(Card.valueOf(c.card)), c.salt });
    if (!dg.isEmpty()) for (Hands.Card c : HandService.published(dg)) card.put("D:" + c.k, new String[] { ccsbue.ui.I18n.dragon(Dragon.valueOf(c.card)), c.salt });
    check(!card.isEmpty(), "the service has published the game's cards (" + card.size() + ", Dragon game " + (dg.isEmpty() ? "none" : dg) + ")");
    String[] snaps = new File(out).list((d, f) -> f.startsWith("snap-")); Arrays.sort(snaps);
    int places = 0, dragonsUnseen = 0, heaps = 0;
    for (String s : snaps) {
      File d = new File(out, s);
      Set<String> unseen = lines(s + "/unseen"), own = lines(s + "/own");
      for (String k : unseen) if (k.startsWith("D:") && card.get(k) != null) dragonsUnseen++;
      { int unknown = 0; for (String k : unseen) if (card.get(k) == null) unknown++; for (String k : own) if (card.get(k) == null) unknown++;
        check(unknown == 0, s + ": every card it holds or can't see was published at the end (" + unknown + " not)"); }
      Map<String, String> where = new LinkedHashMap<>();
      where.put("save", unzipped(new File(d, "game.vsav")));
      if (new File(d, "game.vlog").exists()) where.put("log and commands received", unzipped(new File(d, "game.vlog")));
      where.put("screen", read(s + "/screen"));
      where.put("history", read(s + "/history"));
      for (Map.Entry<String, String> e : where.entrySet()) {
        int leaks = 0; for (String k : unseen) { String[] c = card.get(k); if (c != null && e.getValue().contains(c[1])) { leaks++; log.println("LEAK " + s + " " + e.getKey() + ": " + k + " " + c[0]); } }
        check(leaks == 0, s + ": no unseen card in the " + e.getKey() + " (" + unseen.size() + " unseen)"); places++;
      }
      // the screen names an unseen card only where everyone may see one of that name, or the player holds one
      Set<String> allowed = new HashSet<>(lines(s + "/public")); allowed.addAll(lines(s + "/names"));
      for (String k : own) if (card.get(k) != null) allowed.add(card.get(k)[0]);   // its own cards by name too, those drawn and not yet kept included (Order One Unit: two drawn, one kept; the deck has several copies of one name)
      Set<String> base = baseline();
      String screen = read(s + "/screen"); int named = 0;
      for (String k : unseen) { String[] c = card.get(k); if (c == null || allowed.contains(c[0]) || base.contains(c[0])) continue; if (Arrays.asList(screen.split("\n")).stream().anyMatch(l -> unfixed(l).contains(c[0]))) { named++; log.println("NAMED " + s + ": " + k + " " + c[0]); } }
      check(named == 0, s + ": the screen names no card it can't see");
      File hp = new File(d, "memory.hprof");
      if (hp.exists()) {
        heaps++;
        Set<String> want = new HashSet<>(); for (String k : unseen) if (card.get(k) != null) want.add(card.get(k)[1]); for (String k : own) if (card.get(k) != null) want.add(card.get(k)[1]);
        if (want.isEmpty()) continue;
        Set<String> held = HiddenOnlineCheck.scan(hp, want); int leaks = 0, mine = 0;
        for (String k : unseen) if (card.get(k) != null && held.contains(card.get(k)[1])) { leaks++; log.println("LEAK " + s + " memory: " + k + " " + card.get(k)[0]); }
        for (String k : own) if (card.get(k) != null && held.contains(card.get(k)[1])) mine++; else if (card.get(k) != null) log.println("own card not in memory " + s + ": " + k + " " + (card.get(k) == null ? "?" : card.get(k)[0]));
        check(leaks == 0, s + ": none of the " + unseen.size() + " unseen cards in this copy's memory");
        if (!s.contains("-watch-")) check(mine == own.size(), s + ": its own " + mine + " of " + own.size() + " were (the search works)");
      }
    }
    check(snaps.length > 0 && heaps > 0, snaps.length + " snapshots, " + heaps + " memory dumps, " + places + " places looked at, " + dragonsUnseen + " unseen Dragon cards looked for");
    if (!dg.isEmpty()) check(dragonsUnseen > 0, "unseen Dragon cards were looked for");
  }
  /** Card names the screen shows whatever the cards (help texts, settings): the observer's first snapshot's names that
   *  no card of the game explains are not counted. Kept empty: any name needs a reason. */
  static Set<String> baseline() { return Collections.emptySet(); }
  static List<String> fixed;
  static String plain(String t) { return t.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim(); }
  /** A screen line less the module's fixed texts (those with no blanks to fill: they name a card's kind, never one held). */
  static String unfixed(String line) {
    if (fixed == null) {
      fixed = new ArrayList<>(); Properties p = new Properties();
      try (InputStream in = HiddenCardsCheck.class.getResourceAsStream("/ccsbue/i18n/ccsbue_en.properties")) { p.load(new InputStreamReader(in, StandardCharsets.UTF_8)); } catch (Exception e) { e.printStackTrace(log); }
      for (String v : p.stringPropertyNames()) { String t = plain(p.getProperty(v)); if (!t.contains("{") && t.length() > 25) fixed.add(t); }
      fixed.sort((a, b) -> b.length() - a.length());
    }
    String l = plain(line); for (String t : fixed) l = l.replace(t, " "); return l;
  }
  /** Every entry of a Vassal file (a save or log: a zip, its game obfuscated), as text. */
  static String unzipped(File f) throws IOException {
    StringBuilder b = new StringBuilder();
    try (ZipInputStream z = new ZipInputStream(new FileInputStream(f))) {
      for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
        byte[] raw = z.readAllBytes();
        b.append(new String(raw, StandardCharsets.ISO_8859_1)).append('\n');
        try (InputStream in = new VASSAL.tools.io.DeobfuscatingInputStream(new ByteArrayInputStream(raw))) { b.append(new String(in.readAllBytes(), StandardCharsets.UTF_8)).append('\n'); } catch (Exception x) { }
      }
    }
    return b.toString();
  }
  static Set<String> lines(String f) throws IOException { Set<String> s = new TreeSet<>(); if (!new File(out, f).exists()) return s; for (String l : read(f).split("\n")) if (!l.trim().isEmpty()) s.add(l.trim()); return s; }
  static void write(String f, StringBuilder s) throws IOException { Files.write(Paths.get(out, f), s.toString().getBytes(StandardCharsets.UTF_8)); }
  static String read(String f) throws IOException { return new String(Files.readAllBytes(Paths.get(out, f)), StandardCharsets.UTF_8); }
}
