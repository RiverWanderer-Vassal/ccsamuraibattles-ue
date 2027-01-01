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
import java.awt.Window;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Hidden hands between two real copies of the module (ported from Napoleonics' harness/HiddenOnlineCheck, 31 Dec 2026;
 * Mark: "can we use the bot to test it ?"): two Vassal players, each with its own home (so its own identity and hand
 * keys), in one game room on a local Vassal server, the cards dealt by a local copy of the dice service. Varrobot plays
 * each side on its own computer through the module's own act(), from that computer's copy of the game only.
 *   java -cp "$V/*" VASSAL.chat.node.Server -port 5070 -URL null
 *   xvfb-run -a java -Duser.home=H1 -Dccue.diceUrl=.. -Dccsbue.diceUrl=.. -Dccue.diceKey=..
 *       -cp "build/harness:build/mod:$V/*" ccsbue.vassal.HiddenOnlineCheck host <vmod> <out> 5070 <code> <options,-> <stop>
 *   xvfb-run -a java ... -Duser.home=H2 ... join <vmod> <out> 5070 <code> <options,-> <stop>
 * stop > 0: after so many actions each writes what its whole memory holds (a heap dump), saves the game and quits. Run
 * again with stop 0 and -Dresume=true: the host opens its save in the room, the other joins, and they play to the end,
 * where both must show every card. Then every card a player could not see at the stop is looked for, by its salt (16
 * random bytes known only with the card), in that player's memory and save of that moment: none may be there, while the
 * player's own cards must be (so the search is known to work).
 * -Dmail=true: by email (Turn-based), one visit of one player at a time, the other's copy shut (a shell loop runs host and
 * join in turn on the same out folder; "over" is written once a visit finds the game over).
 */
public final class HiddenOnlineCheck {
  static PrintStream log; static String out, role; static int fails;
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static boolean on(String f) { return new File(out, f).exists(); }
  static void mark(String f) throws IOException { new File(out, f).createNewFile(); }
  static void both(String f, int secs) throws Exception { mark(f + "-" + role); for (int i = 0; i < secs * 4 && !(on(f + "-host") && on(f + "-join")); i++) Thread.sleep(250); }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }

  public static void main(String[] a) throws Exception {
    if (System.getProperty("ccsbue.testReports") == null) System.setProperty("ccsbue.testReports", "off");
    role = a[0]; String vmod = a[1]; out = a[2]; int port = Integer.parseInt(a[3]); String code = a[4]; int stop = Integer.parseInt(a[6]);
    Set<String> opts = new TreeSet<>(Arrays.asList(a[5].split(","))); opts.remove("-"); opts.add("SECURE_DICE");
    boolean resume = Boolean.getBoolean("resume"), host = role.equals("host"), mail = Boolean.getBoolean("mail");
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/" + role + (mail ? "-mail" : resume ? "-2" : "-1") + ".log", mail), true, "UTF-8");
    HiddenPlay.WATCH_MS = 3000;
    try { run(vmod, port, code, opts, stop, resume, host, mail); } catch (Throwable t) { t.printStackTrace(log); fails++; }
    log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); Thread.sleep(500); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }

  /** Dialogs a player would answer: OK, Yes, Close, Continue (as CCSBHarness). */
  static void dialogs() {
    Thread t = new Thread(() -> {
      while (true) {
        try {
          Thread.sleep(300);
          for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible() && ((JDialog) w).isModal()) {
            JDialog d = (JDialog) w; List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
            JButton pick = null; for (JButton b : bs) if (String.valueOf(b.getText()).matches("(?i)ok|yes|close|continue|finish")) { pick = b; break; }
            log.println("DIALOG '" + d.getTitle() + "' " + (pick == null ? "closed" : "[" + pick.getText() + "]") + " " + texts(d.getContentPane()));
            final JButton p = pick; SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); }); Thread.sleep(500);
          }
        } catch (Throwable e) { }
      }
    });
    t.setDaemon(true); t.start();
  }
  static String texts(java.awt.Container c) { StringBuilder sb = new StringBuilder(); for (java.awt.Component x : c.getComponents()) { if (x instanceof JLabel) sb.append(((JLabel) x).getText()).append(" | "); if (x instanceof javax.swing.text.JTextComponent) sb.append(((javax.swing.text.JTextComponent) x).getText()).append(" | "); if (x instanceof java.awt.Container) sb.append(texts((java.awt.Container) x)); } return sb.toString(); }
  static void buttons(java.awt.Container c, List<JButton> l) { for (java.awt.Component x : c.getComponents()) { if (x instanceof JButton) l.add((JButton) x); if (x instanceof java.awt.Container) buttons((java.awt.Container) x, l); } }
  static Object call(Object on, Class<?> cls, String name, Class<?>[] types, Object... args) throws Exception { Method mt = cls.getDeclaredMethod(name, types); mt.setAccessible(true); return mt.invoke(on, args); }
  static Room room(GameModule gm) { return gm.getServer() instanceof ChatServerConnection ? ((ChatServerConnection) gm.getServer()).getRoom() : null; }
  static int seatedOthers(CCSBUEModule m) { try { return ((Set<?>) call(m, CCSBUEModule.class, "takenChoices", new Class<?>[0])).size(); } catch (Exception e) { return 0; } }

  /** Signed in with Discord, the service's stand-in for it (-Ddiscord=its code), as if in the browser (as Napoleonics). */
  static void signIn() throws Exception {
    String url = ccue.vassal.DiceService.url, state = ccue.vassal.RoomLink.Notes.linkUrl(url, ccue.vassal.ServerPlay.playerSecret()).replaceAll(".*[?&]state=([0-9a-f]+).*", "$1");
    int sc = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url + "/discord/callback?code=" + System.getProperty("discord") + "&state=" + state)).build(), java.net.http.HttpResponse.BodyHandlers.ofString()).statusCode();
    ccue.vassal.AccountIdentity.get().refresh(url);
    check(sc == 200 && ccue.vassal.AccountIdentity.get().signedIn(), "signed in with Discord");
  }
  static void run(String vmod, int port, String code, Set<String> opts, int stop, boolean resume, boolean host, boolean mail) throws Exception {
    dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) throw new IllegalStateException("the module did not open"); }
    GameModule gm = GameModule.getGameModule(); CCSBUEModule m = CCSBUEModule.getInstance();
    String who = host ? "Hideyoshi" : "Katsuie";
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, who); gm.getPrefs().setValue(GameModule.SECRET_NAME, who + "-pw"); GameModule.setUserId(who + "-pw");
      JFrame f = gm.getPlayerWindow(); f.setExtendedState(java.awt.Frame.NORMAL); f.setSize(1440, 875); f.setLocation(0, 0);
      Properties p = new Properties(); p.setProperty(ChatServerFactory.TYPE_KEY, VASSAL.chat.node.PrivateNodeClientFactory.PRIVATE_TYPE);
      p.setProperty(NodeClientFactory.NODE_HOST, "localhost"); p.setProperty(NodeClientFactory.NODE_PORT, String.valueOf(port));
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p); });
    Thread.sleep(2500); idle();
    if (System.getProperty("discord") != null && !ccue.vassal.AccountIdentity.get().signedIn()) signIn();   // two-player games need Discord (0.0.95)
    File save = new File(out, role + ".vsav");
    if (mail) { mail(gm, m, code, opts, host); return; }
    String hostSide = ccsbue.ui.ScenarioBrowser.BOTTOM, joinSide = ccsbue.ui.ScenarioBrowser.TOP;
    if (host) {
      if (resume) {
        SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInBackground(save)); for (int i = 0; i < 240 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(250);
        idle(); SwingUtilities.invokeAndWait(() -> { try { call(m, CCSBUEModule.class, "whereNext", new Class<?>[] { String.class }, "ONLINE"); } catch (Exception e) { e.printStackTrace(log); } });
      } else {
        SwingUtilities.invokeAndWait(() -> { try { call(m, CCSBUEModule.class, "newGame", new Class<?>[0]); } catch (Exception e) { e.printStackTrace(log); } });
        Thread.sleep(1500); idle();
        SwingUtilities.invokeAndWait(() -> { try { m.claimSide(hostSide); m.startNew(code, opts); m.whereNext("ONLINE"); } catch (Exception e) { e.printStackTrace(log); } });
      }
      long tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000) { Room r = room(gm); if (r != null && r.getName().startsWith("CCSBUE ")) break; Thread.sleep(300); }
      log.println("hosted in room " + (room(gm) == null ? null : room(gm).getName()));
      for (int i = 0; i < 360 && !on((resume ? "again-" : "") + "seated"); i++) { Thread.sleep(500); if (i % 20 == 19) log.println("waiting: room " + room(gm) + ", seated " + seatedOthers(m)); }
      Thread.sleep(2500);
      if (!resume) { for (int i = 0; i < 20 && !m.mayStart(); i++) Thread.sleep(500); log.println("host may start " + m.mayStart() + (m.mayStart() ? "" : ": " + m.startHint())); if (m.mayStart()) SwingUtilities.invokeAndWait(m::startGame); }
    } else {
      List<Room> rooms = new ArrayList<>(); long tw = System.currentTimeMillis();
      Class<?> lobby = Class.forName("ccsbue.vassal.Lobby");
      SwingUtilities.invokeAndWait(() -> { try { call(null, lobby, "connect", new Class<?>[] { Runnable.class }, (Runnable) () -> { }); } catch (Exception e) { e.printStackTrace(log); } });
      while (System.currentTimeMillis() - tw < 90000) {
        @SuppressWarnings("unchecked") final List<Room>[] got = new List[1];
        SwingUtilities.invokeAndWait(() -> { try { @SuppressWarnings("unchecked") List<Room> l = (List<Room>) call(null, lobby, "rooms", new Class<?>[0]); got[0] = l; } catch (Exception e) { e.printStackTrace(log); } });
        rooms = got[0]; if (rooms != null && !rooms.isEmpty()) break; Thread.sleep(500);
      }
      check(rooms != null && !rooms.isEmpty(), "the host's room is found"); if (rooms == null || rooms.isEmpty()) return;
      Room r0 = rooms.get(0);
      SwingUtilities.invokeAndWait(() -> { m.skipVassalSidePrompt(); m.seatOffer = true; ((ChatServerConnection) gm.getServer()).setRoom(r0); });
      for (int i = 0; i < 120 && m.game == null; i++) Thread.sleep(250);
      Thread.sleep(3000); SwingUtilities.invokeAndWait(() -> { if (m.mySide() == null) m.claimSide(joinSide); });
      Thread.sleep(1500); mark((resume ? "again-" : "") + "seated");
      if (!resume) { Thread.sleep(4000); log.println("joiner may start " + m.mayStart()); if (m.mayStart() && m.game.historySize() == 0) SwingUtilities.invokeAndWait(m::startGame); }   // the joiner's side moves first: it presses Start
    }
    for (int i = 0; i < 400 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(250);
    Thread.sleep(2000);
    check(m.game != null && m.game.hiddenHands(), "the game uses hidden hands (" + (m.game == null ? null : m.game.historySize() + " actions, my side " + m.mySide()) + ")");
    if (m.game == null || !m.game.hiddenHands()) return;
    Side me = m.mySide();
    int[] n = new int[4]; play(m, me, new Random(host ? 1 : 2), stop, n, Integer.getInteger("secs", 600));
    Thread.sleep(3000);
    log.println("PLAYED " + n[0] + " actions here, " + n[1] + " refused, " + m.game.historySize() + " in the game, " + m.game.phase());
    check(n[1] == 0, "no step refused"); check(n[2] == 0, "the other side's hand never seen here (" + n[3] + " looks)");
    String gid = m.game.hiddenGame();
    if (stop > 0) {   // quit part-way: what this computer holds now
      StringBuilder un = new StringBuilder(), own = new StringBuilder();
      SwingUtilities.invokeAndWait(() -> { for (Side s : Side.values()) for (Hands.Slot x : m.game.hiddenHeld(s)) (s == me ? own : un).append(x.k).append('\n'); });
      write("unseen-" + role, un); write("own-" + role, own); write("game-" + role, new StringBuilder(m.stateDigest() + "\n" + String.join("\n", m.game.encodedHistory())));
      File hp = new File(out, role + ".hprof"); hp.delete();
      java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class).dumpHeap(hp.getPath(), false);
      SwingUtilities.invokeAndWait(() -> { try { gm.getGameState().saveGame(save); } catch (Exception e) { e.printStackTrace(log); } }); Thread.sleep(3000);
      check(save.length() > 1000, "saved (" + save.length() + " bytes)"); both("stopped", 60); String o = read("game-" + (host ? "join" : "host"));
      check(o.substring(o.indexOf('\n')).equals(read("game-" + role).substring(read("game-" + role).indexOf('\n'))), "both computers hold the same game (each sees only its own hand)"); return;
    }
    check(m.game.phase() == Game.Phase.OVER, "the game was played to its end");
    for (int i = 0; i < 160 && !m.game.hiddenPublished(); i++) { SwingUtilities.invokeAndWait(() -> { if (m.panel != null) m.panel.refresh(); }); Thread.sleep(250); }
    check(m.game.hiddenPublished(), "at the end every card is shown"); both("over", 90); Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> { try { write("end-" + role, new StringBuilder(m.stateDigest())); } catch (IOException e) { } }); both("ended", 60);
    check(read("end-host").equals(read("end-join")), "both computers end with the same game");
    if (!on(role + ".hprof")) return;
    Map<String, String> salt = new HashMap<>(); if (gid != null) for (Hands.Card c : HandService.published(gid)) salt.put(String.valueOf(c.k), c.salt);
    Set<String> unseen = lines("unseen-" + role), mine = lines("own-" + role);
    Set<String> want = new HashSet<>(); for (String k : unseen) if (salt.get(k) != null) want.add(salt.get(k)); for (String k : mine) if (salt.get(k) != null) want.add(salt.get(k));
    check(!want.isEmpty(), "the cards' salts are known after the end (" + want.size() + ")"); if (want.isEmpty()) return;
    Set<String> held = scan(new File(out, role + ".hprof"), want); int leaks = 0, own = 0;
    for (String k : unseen) if (held.contains(salt.get(k))) { leaks++; log.println("LEAK " + k); } for (String k : mine) if (held.contains(salt.get(k))) own++;
    check(leaks == 0, "none of the " + unseen.size() + " cards unseen at the stop was in this computer's memory"); check(own == mine.size(), "its own " + own + " of " + mine.size() + " were (the search works)");
    String saved = read("game-" + role); int inSave = 0; for (String k : unseen) if (salt.get(k) != null && saved.contains(salt.get(k))) inSave++; for (String k : mine) if (salt.get(k) != null && saved.contains(salt.get(k))) inSave++;
    check(inSave == 0, "no card still in a hand was in the saved game");
  }

  /** Varrobot plays this side on this computer, from its own copy only, until the game ends, stop actions, or secs. */
  static void play(CCSBUEModule m, Side me, Random r, int stop, int[] n, int secs) throws Exception {
    HeuristicBot bot = new HeuristicBot(); RandomPlayer rp = new RandomPlayer(r); long quiet = System.currentTimeMillis(); int seen = -1;
    long end = System.currentTimeMillis() + secs * 1000L;
    while (System.currentTimeMillis() < end) {
      int[] st = { 0 };
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game; if (g.phase() == Game.Phase.OVER || stop > 0 && g.historySize() >= stop) { st[0] = 9; return; }
        looks(g, me, n);
        Decision d = g.decision(); if (d == null || !m.canAct(d.side) || m.serviceBusy || !m.rollPending.isEmpty() || !m.awaitingCommit.isEmpty() || m.server.playingBack()) return;
        for (Card c : g.hand(me)) if (c.isHidden()) return;   // still being opened
        Action x = null; for (int i = 0; i < 20 && x == null; i++) { Action y = i < 3 ? bot.choose(g, r) : rp.choose(g); if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x == null) return;
        try { m.act(x); n[0]++; st[0] = 1; } catch (IllegalArgumentException e) { n[1]++; log.println("REFUSED " + x.core() + " at " + d + ": " + e.getMessage()); }
      });
      if (st[0] == 9) break;
      int h = m.game.historySize(); if (h != seen) { if (h / 50 != seen / 50) log.println("at " + h + " actions, " + m.game.phase() + " " + new java.util.Date()); seen = h; quiet = System.currentTimeMillis(); }
      if (System.currentTimeMillis() - quiet > 60000) { check(false, "stuck at " + h + " actions: " + m.game.decision() + ", busy " + m.serviceBusy + ", claim " + m.hidden.claimRefused); break; }
      Thread.sleep(st[0] == 1 ? 25 : 60);
    }
  }
  /** The other side's hand as this computer holds it: only stand-ins, or cards already shown to everyone. */
  static void looks(Game g, Side me, int[] n) {
    for (Card c : g.hand(me.other())) if (!c.isHidden() && g.hiddenShown().values().stream().noneMatch(x -> x[0].equals(c.name()))) n[2]++;
    n[3]++;
  }

  /** By email: one visit of one player, on their own. The host's first visit sets the game out; each visit opens it from
   *  the room, plays while it is this side's move, and quits. */
  static void mail(GameModule gm, CCSBUEModule m, String code, Set<String> opts, boolean host) throws Exception {
    boolean first = !on("room");
    if (first) {
      SwingUtilities.invokeAndWait(() -> { if (!gm.getGameState().isGameStarted()) gm.getGameState().setup(true); }); idle(); Thread.sleep(800);
      SwingUtilities.invokeAndWait(() -> { m.claimSide(ccsbue.ui.ScenarioBrowser.BOTTOM); m.startNew(code, opts); m.server.wanted = true; });
      idle(); SwingUtilities.invokeAndWait(m::startGame);
    } else { String id = read("room").trim(); SwingUtilities.invokeLater(() -> m.server.open(id, gm.getPlayerWindow(), host ? "BOTTOM" : "TOP", false)); }
    for (int i = 0; i < 300 && (m.game == null || m.game.historySize() == 0 || m.server.link() == null); i++) Thread.sleep(200);
    check(m.game != null && m.server.link() != null && m.game.hiddenHands(), "the by-email game is open, with hidden hands"); if (m.game == null || m.server.link() == null) return;
    if (first) write("room", new StringBuilder(m.server.link().game));
    for (int i = 0; i < 600 && m.server.playingBack(); i++) Thread.sleep(200);   // the moves since the last visit
    Thread.sleep(2500);
    Side me = m.mySide(); int from = m.game.historySize(); String opened = String.join("\n", m.game.encodedHistory());
    if (Boolean.getBoolean("concede") && m.game.phase() != Game.Phase.OVER) SwingUtilities.invokeAndWait(() -> m.act(new Action(Action.Type.CONCEDE, me.name())));   // to see the end by email
    int[] n = new int[4]; Random r = new Random(m.game.historySize());
    HeuristicBot bot = new HeuristicBot(); RandomPlayer rp = new RandomPlayer(r); long quiet = System.currentTimeMillis();
    while (System.currentTimeMillis() - quiet < 6000 && m.game.phase() != Game.Phase.OVER) {
      boolean[] did = { false };
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game; looks(g, me, n);
        Decision d = g.decision(); if (d == null || !m.canAct(d.side) || m.serviceBusy || !m.rollPending.isEmpty() || !m.awaitingCommit.isEmpty() || m.server.playingBack()) return;
        for (Card c : g.hand(me)) if (c.isHidden()) return;
        Action x = null; for (int i = 0; i < 20 && x == null; i++) { Action y = i < 3 ? bot.choose(g, r) : rp.choose(g); if (y != null && y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x != null) try { m.act(x); n[0]++; did[0] = true; } catch (IllegalArgumentException e) { n[1]++; log.println("REFUSED " + x.core() + " at " + d + ": " + e.getMessage()); }
      });
      if (did[0]) quiet = System.currentTimeMillis(); Thread.sleep(60);
    }
    Thread.sleep(2500); String mine = String.join("\n", m.game.encodedHistory()); int size = m.game.historySize();
    log.println("VISIT " + role + " me " + me + ", from " + from + " to " + size + ", " + n[0] + " played here, now " + m.game.decision() + ", published " + m.game.hiddenPublished());
    check(n[1] == 0 && n[2] == 0, "nothing refused, the other hand never seen");
    boolean stuck = m.game.decision() != null && m.game.decision().side == me && m.game.phase() != Game.Phase.OVER; check(!stuck, "waiting for the other player, not stuck");
    if (!first && on("at-" + from)) check(read("at-" + from).equals(opened), "opened where the other player left it");
    if (m.game.phase() == Game.Phase.OVER) {
      for (int i = 0; i < 80 && !m.game.hiddenPublished(); i++) { SwingUtilities.invokeAndWait(() -> { if (m.panel != null) m.panel.refresh(); }); Thread.sleep(250); }
      if (on("over")) check(m.game.hiddenPublished(), "both have seen the end: every card is shown"); mark("over");
    } else write("at-" + size, new StringBuilder(mine));
  }

  static Set<String> lines(String f) throws IOException { Set<String> s = new TreeSet<>(); for (String l : read(f).split("\n")) if (!l.trim().isEmpty()) s.add(l.trim()); return s; }
  static void write(String f, StringBuilder s) throws IOException { Files.write(Paths.get(out, f), s.toString().getBytes(StandardCharsets.UTF_8)); }
  static String read(String f) throws IOException { return new String(Files.readAllBytes(Paths.get(out, f)), StandardCharsets.UTF_8); }
  /** Which of the words (all of one length, plain ASCII) the file holds, as one-byte or two-byte text. */
  static Set<String> scan(File f, Set<String> words) throws IOException {
    Set<String> got = new HashSet<>(); int len = words.iterator().next().length(); Map<Integer, List<String>> first = new HashMap<>();
    for (String w : words) first.computeIfAbsent(w.charAt(0) << 16 | w.charAt(1) << 8 | w.charAt(2), k -> new ArrayList<>()).add(w);
    byte[] b = new byte[1 << 24]; int keep = 0, r; int over = len * 2;
    try (InputStream in = new FileInputStream(f)) {
      while ((r = in.read(b, keep, b.length - keep)) > 0) {
        int n = keep + r;
        for (int i = 0; i + over <= n; i++) for (int step = 1; step <= 2; step++) {
          List<String> l = first.get((b[i] & 255) << 16 | (b[i + step] & 255) << 8 | (b[i + 2 * step] & 255)); if (l == null) continue;
          for (String w : l) { boolean ok = true; for (int j = 3; j < len && ok; j++) ok = b[i + j * step] == w.charAt(j); if (ok) got.add(w); }
        }
        keep = Math.min(over, n); System.arraycopy(b, n - keep, b, 0, keep);
      }
    }
    return got;
  }
}
