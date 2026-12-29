// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.ChatServerFactory;
import VASSAL.chat.HybridClient;
import VASSAL.chat.Room;
import VASSAL.chat.node.NodeClientFactory;
import ccsbue.engine.*;
import ccsbue.vassal.CCSBUEModule;
import ccue.engine.Side;
import java.io.*;
import java.lang.reflect.Method;
import java.util.*;
import javax.swing.*;

/**
 * Two VASSAL clients on a local game server (ccnapoleonics-ue #352, built first in CCA): one hosts with New game ›
 * Online, the other uses Join. Checks the room is made and found, the joining client receives the set-out battle, takes
 * a seat, both see the same game once the host starts it, and each plays its own side's decisions until both have
 * played a number of steps; the records must stay equal.
 *   java VASSAL.chat.node.Server -port 5051 -URL null &amp;
 *   xvfb-run java -Drole=host -Dport=5051 -Duser.home=<a test home> -cp &lt;VASSAL lib&gt;/*:build/harness:&lt;vmod&gt; LobbyHarness &lt;vmod&gt; &lt;out&gt; &lt;steps&gt;
 *   xvfb-run java -Drole=join -Duser.home=&lt;other home&gt; ... (the same)
 */
public class LobbyHarness {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    if (System.getProperty("ccsbue.testReports") == null) System.setProperty("ccsbue.testReports", "off");   // no alpha notice or reports from the harness
    String vmod = a[0], out = a[1]; int steps = Integer.parseInt(a[2]);
    String role = System.getProperty("role", "host"); boolean host = role.equals("host"), watch = role.equals("watch");
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/lobby-" + role + ".log"), true, "UTF-8");
    CCSBHarness.log = log;
    CCSBHarness.killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule(); CCSBUEModule m = CCSBUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(java.awt.Frame.NORMAL); f.setSize(1440, 875); f.setLocation(0, 0); });
    // the local server, in place of the one VASSAL's preferences name (the test's own setting, nothing saved)
    Properties p = new Properties();
    boolean p2p = Boolean.getBoolean("p2p");   // Direct Connection: each client listens on its own port; the joiner types the host's address
    if (p2p) { p.setProperty(ChatServerFactory.TYPE_KEY, VASSAL.chat.peer2peer.P2PClientFactory.P2P_TYPE); p.setProperty(VASSAL.chat.peer2peer.P2PClientFactory.P2P_LISTEN_PORT, host ? "5060" : "5061"); }
    else {
      p.setProperty(ChatServerFactory.TYPE_KEY, VASSAL.chat.node.PrivateNodeClientFactory.PRIVATE_TYPE);
      p.setProperty(NodeClientFactory.NODE_HOST, "localhost"); p.setProperty(NodeClientFactory.NODE_PORT, System.getProperty("port", "5051"));
    }
    SwingUtilities.invokeAndWait(() -> VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p));   // this test's own home folder: nothing of the real settings changes
    Thread.sleep(2500); CCSBHarness.idle();
    if (host || ccsbue.ui.Edition.GUEST) CCSBHarness.snap(gm, out + "/1_front_page.png");
    if (ccsbue.ui.Edition.GUEST) SwingUtilities.invokeAndWait(() -> {   // the Guest start screen, a window of its own (opened here, painted at once)
      try { Method g = CCSBUEModule.class.getDeclaredMethod("showGuestScreen"); g.setAccessible(true); g.invoke(m); } catch (Exception e) { e.printStackTrace(log); }
      for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof JDialog && w.isShowing() && ((JDialog) w).getTitle().contains("Guest")) {
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w.getWidth(), w.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D gg = im.createGraphics(); ((JDialog) w).getContentPane().paint(gg); gg.dispose(); try { javax.imageio.ImageIO.write(im, "png", new File(out + "/1b_guest_screen.png")); } catch (Exception e) { }
        log.println("GUEST SCREEN: " + ((JDialog) w).getTitle() + " " + w.getWidth() + "x" + w.getHeight()); w.dispose();
      }
    });
    log.println("FRONT PAGE shown: " + CCSBHarness.find(gm.getPlayerWindow(), "StartPage") + (ccsbue.ui.Edition.GUEST ? " (Guest Module)" : ""));
    String code = System.getProperty("scen", "G15");
    String hostSide = System.getProperty("hostSide", "Bottom"), joinSide = System.getProperty("joinSeat", hostSide.equals("Bottom") ? "Top" : "Bottom");
    int others = Integer.getInteger("others", 1);   // players the host waits for, seated, before Start
    Set<String> startOpts = new TreeSet<>(); for (String o : System.getProperty("opts", "").split(",")) if (!o.isEmpty()) startOpts.add(o);   // #30: Akragas: Bottom moves first
    if (role.equals("manual")) {   // #32 stage 1: hot-seat Akragas; Manual on, a hit and an order from the piece menu, back to the rules
      SwingUtilities.invokeAndWait(() -> { try {
        Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true); s.invoke(m, code, new TreeSet<String>());
        m.startGame();
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(2000);
      Side side = m.game().decision().side;
      Piece u = null; for (Piece q : m.game().pieces()) if (q.side == side && !q.isLeader() && q.hex != null && q.blocks > 1) { u = q; break; }
      final Piece unit = u; int b = u.blocks;
      SwingUtilities.invokeAndWait(() -> m.requestOverride(new ccsbue.engine.Action(ccsbue.engine.Action.Type.OVERRIDE, "MANUAL", side.name(), "1", "harness")));
      java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true); Object panel = pf.get(m);
      Method bm = panel.getClass().getDeclaredMethod("board"); bm.setAccessible(true); Object board = bm.invoke(panel);
      Method mm = board.getClass().getDeclaredMethod("manual", String.class, String[].class); mm.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { mm.invoke(board, "BLOCKS", new String[] { String.valueOf(unit.id), String.valueOf(b - 1) }); mm.invoke(board, "ORDER", new String[] { String.valueOf(unit.id), "1" }); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(1500); CCSBHarness.idle();
      java.lang.reflect.Field tf = panel.getClass().getDeclaredField("promptText"); tf.setAccessible(true);
      String prompt = String.valueOf(((JLabel) tf.get(panel)).getText());
      CCSBHarness.snap(gm, out + "/manual.png");
      log.println("MANUAL on: " + m.game().manual(side) + "; blocks " + b + " -> " + unit.blocks + "; ordered " + unit.ordered + "; prompt " + prompt.replaceAll("<[^>]+>", "").substring(0, Math.min(60, prompt.length())));
      SwingUtilities.invokeAndWait(() -> m.act(new ccsbue.engine.Action(ccsbue.engine.Action.Type.OVERRIDE, "MANUAL", side.name(), "0", "-")));
      boolean same = Game.replay(m.game().scenario, m.game().encodedHistory()).log().equals(m.game().log());
      log.println("BACK to the rules: manual " + m.game().anyManual() + "; replay identical " + same);
      log.println(!m.game().anyManual() && same && unit.blocks == b - 1 ? "RESULT OK" : "RESULT FAIL"); Thread.sleep(500); Runtime.getRuntime().halt(0);
    }
    if (role.equals("manual2")) {   // #32 stage 2 in VASSAL: a real mouse drag, Attack… with its dialogs, cards and banners by hand
      SwingUtilities.invokeAndWait(() -> { try {
        Method st = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); st.setAccessible(true); st.invoke(m, code, new TreeSet<String>()); m.startGame();
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(2000);
      Side side = m.game().decision().side;
      SwingUtilities.invokeAndWait(() -> m.requestOverride(new ccsbue.engine.Action(ccsbue.engine.Action.Type.OVERRIDE, "MANUAL", side.name(), "1", "harness")));
      java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true); Object panel = pf.get(m);
      Method bm = panel.getClass().getDeclaredMethod("board"); bm.setAccessible(true); JComponent board = (JComponent) bm.invoke(panel);
      Piece u0 = null; for (Piece q : m.game().pieces()) if (q.side == side && !q.isLeader() && q.hex != null && m.game().leaderAt(q.hex) == null) { u0 = q; break; }
      final int uid = u0.id; final Board.Hex from = u0.hex; Board.Hex to = null;
      for (Board.Hex hx : m.game().board.allHexes()) if (!m.game().occupied(hx) && Board.distance(hx, from) == 2) { to = hx; break; }
      final Board.Hex dest = to;
      Method cm = board.getClass().getDeclaredMethod("centre", Board.Hex.class); cm.setAccessible(true);
      java.lang.reflect.Field fs = board.getClass().getDeclaredField("scale"), fx = board.getClass().getDeclaredField("ox"), fy = board.getClass().getDeclaredField("oy"); fs.setAccessible(true); fx.setAccessible(true); fy.setAccessible(true);
      java.util.function.Function<Board.Hex, java.awt.Point> scr = hx -> { try { java.awt.geom.Point2D c2 = (java.awt.geom.Point2D) cm.invoke(board, hx); double sc = fs.getDouble(board);
        return new java.awt.Point((int) (fx.getDouble(board) + c2.getX() * sc), (int) (fy.getDouble(board) + c2.getY() * sc)); } catch (Exception e) { return new java.awt.Point(0, 0); } };
      java.awt.Point a1 = scr.apply(from), b1 = scr.apply(dest);
      int before = m.game().historySize();
      SwingUtilities.invokeAndWait(() -> {
        long t = System.currentTimeMillis();
        for (java.awt.event.MouseListener ml : board.getMouseListeners()) ml.mousePressed(new java.awt.event.MouseEvent(board, java.awt.event.MouseEvent.MOUSE_PRESSED, t, java.awt.event.InputEvent.BUTTON1_DOWN_MASK, a1.x, a1.y, 1, false, java.awt.event.MouseEvent.BUTTON1));
        for (java.awt.event.MouseMotionListener ml : board.getMouseMotionListeners()) ml.mouseDragged(new java.awt.event.MouseEvent(board, java.awt.event.MouseEvent.MOUSE_DRAGGED, t + 50, java.awt.event.InputEvent.BUTTON1_DOWN_MASK, (a1.x + b1.x) / 2, (a1.y + b1.y) / 2, 0, false, java.awt.event.MouseEvent.BUTTON1));
        for (java.awt.event.MouseListener ml : board.getMouseListeners()) ml.mouseReleased(new java.awt.event.MouseEvent(board, java.awt.event.MouseEvent.MOUSE_RELEASED, t + 100, 0, b1.x, b1.y, 1, false, java.awt.event.MouseEvent.BUTTON1));
      });
      Thread.sleep(800);
      log.println("DRAG: " + from + " -> " + dest + "; now at " + m.game().piece(uid).hex + "; steps logged " + (m.game().historySize() - before));
      // Attack… against the nearest enemy: the dice dialog (OK) rolls the rules' count; the result dialog is closed
      Piece foe = null; for (Piece q : m.game().pieces()) if (q.side == side.other() && !q.isLeader() && q.hex != null && (foe == null || Board.distance(q.hex, dest) < Board.distance(foe.hex, dest))) foe = q;
      final Piece f = foe; int rolls = m.game().rolls.size();
      Method mc = panel.getClass().getDeclaredMethod("manualCombat", Piece.class, Piece.class); mc.setAccessible(true);
      SwingUtilities.invokeLater(() -> { try { mc.invoke(panel, m.game().piece(uid), f); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(4000);
      ccsbue.engine.Game.Roll r = m.game().rolls.size() > rolls ? m.game().rolls.get(m.game().rolls.size() - 1) : null;
      log.println("ATTACK: by the rules " + m.game().diceByRules(m.game().piece(uid), m.game().piece(f.id)) + " dice; rolled " + (r == null ? "nothing" : r.faces.size() + " (" + r.hits + " hits, " + r.flags + " flags)"));
      CCSBHarness.snap(gm, out + "/manual2.png");
      SwingUtilities.invokeAndWait(() -> m.act(new ccsbue.engine.Action(ccsbue.engine.Action.Type.OVERRIDE, "MANUAL", side.name(), "0", "-")));
      boolean same = Game.replay(m.game().scenario, m.game().encodedHistory()).log().equals(m.game().log());
      boolean ok = dest.equals(m.game().piece(uid).hex) && r != null && same;
      log.println("BACK: replay identical " + same); log.println(ok ? "RESULT OK" : "RESULT FAIL"); Thread.sleep(500); Runtime.getRuntime().halt(0);
    }
    if (role.equals("manual3")) {   // #32 stage 3 in VASSAL: start in Manual, Click-o-Matic, correction mode, back to the rules, marked
      SwingUtilities.invokeAndWait(() -> { try {
        Method st = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); st.setAccessible(true); st.invoke(m, code, new TreeSet<String>(Collections.singleton(ccsbue.ui.ScenarioBrowser.PLAY_MANUAL))); m.startGame();
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(2500);
      Side side = m.game().decision().side;
      log.println("STARTED in Manual: TOP " + m.game().manual(Side.TOP) + ", BOTTOM " + m.game().manual(Side.BOTTOM) + "; START options " + m.game().options().contains("PLAY_MANUAL"));
      java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true); Object panel = pf.get(m);
      Method bm = panel.getClass().getDeclaredMethod("board"); bm.setAccessible(true); Object board = bm.invoke(panel);
      Method click = board.getClass().getDeclaredMethod("click", Board.Hex.class, java.awt.event.MouseEvent.class); click.setAccessible(true);
      java.awt.event.MouseEvent me = new java.awt.event.MouseEvent((java.awt.Component) board, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false, java.awt.event.MouseEvent.BUTTON1);
      Piece u0 = null; for (Piece q : m.game().pieces()) if (q.side == side && !q.isLeader() && q.hex != null && m.game().leaderAt(q.hex) == null) { u0 = q; break; }
      final int uid = u0.id;
      Piece foe = null; for (Piece q : m.game().pieces()) if (q.side == side.other() && !q.isLeader() && q.hex != null && (foe == null || Board.distance(q.hex, u0.hex) < Board.distance(foe.hex, u0.hex))) foe = q;
      final Board.Hex uh = u0.hex, fh = foe.hex; int rolls = m.game().rolls.size();
      SwingUtilities.invokeAndWait(() -> { try { click.invoke(board, uh, me); } catch (Exception e) { e.printStackTrace(log); } });
      boolean ordered = m.game().piece(uid).ordered;
      SwingUtilities.invokeAndWait(() -> { try { click.invoke(board, uh, me); } catch (Exception e) { e.printStackTrace(log); } });
      java.lang.reflect.Field af = board.getClass().getDeclaredField("manualAttacker"); af.setAccessible(true);
      Object attacker = af.get(board);
      SwingUtilities.invokeLater(() -> { try { click.invoke(board, fh, me); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(4000);
      log.println("CLICK-O-MATIC: ordered " + ordered + "; marked attacker " + (attacker != null) + "; combat rolled " + (m.game().rolls.size() > rolls));
      ccsbue.ui.ViewOptions.correction = true; boolean before = m.game().piece(uid).ordered; int hs = m.game().historySize();
      SwingUtilities.invokeAndWait(() -> { try { click.invoke(board, uh, me); } catch (Exception e) { e.printStackTrace(log); } });
      java.lang.reflect.Field sf = board.getClass().getDeclaredField("selected"); sf.setAccessible(true);
      log.println("CORRECTION: selected " + uid + "=" + sf.get(board) + "; nothing logged " + (m.game().historySize() == hs && m.game().piece(uid).ordered == before));
      ccsbue.ui.ViewOptions.correction = false;
      CCSBHarness.snap(gm, out + "/manual3.png");
      for (Side sd : Side.values()) if (m.game().manual(sd)) { final Side x = sd; SwingUtilities.invokeAndWait(() -> { try { m.act(new ccsbue.engine.Action(ccsbue.engine.Action.Type.OVERRIDE, "MANUAL", x.name(), "0", "-", m.game().manual(x.other()) ? "STAND" : "TURN:" + side.name())); } catch (IllegalArgumentException e) { log.println("BACK refused: " + e.getMessage()); } }); }
      String last = ""; for (String t : m.game().log()) if (t.contains("played in Manual at actions") || t.contains("play resumes")) last += t + " | ";
      boolean same = Game.replay(m.game().scenario, m.game().encodedHistory()).log().equals(m.game().log());
      log.println("BACK: manual " + m.game().anyManual() + "; decision " + m.game().decision() + "; log: " + last + " replay identical " + same);
      log.println(!m.game().anyManual() && same && ordered && attacker != null ? "RESULT OK" : "RESULT FAIL"); Thread.sleep(500); Runtime.getRuntime().halt(0);
    }
    if (role.equals("mainroom")) {   // #43: Start greyed in the Main Room (not for Where: Online), enabled in a room or offline
      Method cn = Class.forName("ccsbue.vassal.Lobby").getDeclaredMethod("connect", Runnable.class); cn.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { cn.invoke(null, (Runnable) () -> { }); } catch (Exception e) { e.printStackTrace(log); } });
      long tc = System.currentTimeMillis(); while (!gm.getServer().isConnected() && System.currentTimeMillis() - tc < 20000) Thread.sleep(200);
      SwingUtilities.invokeAndWait(() -> { try { Method ng = CCSBUEModule.class.getDeclaredMethod("newGame"); ng.setAccessible(true); ng.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(2500);
      java.lang.reflect.Field bf = CCSBUEModule.class.getDeclaredField("browser"); bf.setAccessible(true);
      Object br = bf.get(m); java.lang.reflect.Field sf = br.getClass().getDeclaredField("start"); sf.setAccessible(true); JButton sb = (JButton) sf.get(br);
      java.lang.reflect.Field wf = br.getClass().getDeclaredField("whereButtons"); wf.setAccessible(true); Map<String, JRadioButton> wb = (Map<String, JRadioButton>) wf.get(br);
      java.util.function.Supplier<String> st = () -> (sb.isEnabled() ? "enabled" : "greyed") + (sb.getToolTipText() == null ? "" : " (" + sb.getToolTipText().substring(0, Math.min(40, sb.getToolTipText().length())) + "…)");
      log.println("MAIN ROOM, Here: room " + room(gm).getName() + "; Start " + st.get());
      CCSBHarness.snap(gm, out + "/mainroom.png");
      java.lang.reflect.Field sbf = br.getClass().getDeclaredField("sideButtons"); sbf.setAccessible(true); Map<String, JRadioButton> sides = (Map<String, JRadioButton>) sbf.get(br);
      SwingUtilities.invokeAndWait(() -> { sides.get("Bottom").doClick(); wb.get("ONLINE").doClick(); }); Thread.sleep(1000);
      log.println("MAIN ROOM, Online: Start " + st.get());
      SwingUtilities.invokeAndWait(() -> { wb.get("HERE").doClick(); ((ChatServerConnection) gm.getServer()).setRoom(new VASSAL.chat.SimpleRoom("Harness room")); }); Thread.sleep(2500);
      log.println("OWN ROOM (" + room(gm).getName() + "), Here: Start " + st.get());
      SwingUtilities.invokeAndWait(() -> gm.getServer().setConnected(false)); Thread.sleep(2500);
      log.println("OFFLINE, Here: Start " + st.get());
      log.println("RESULT OK"); Thread.sleep(500); Runtime.getRuntime().halt(0);
    }
    if (role.equals("browse")) {   // the Guest Module's Browse scenarios: the browser opens, Start game stays greyed and does nothing
      SwingUtilities.invokeAndWait(() -> { try { Method b = CCSBUEModule.class.getDeclaredMethod("showStart"); b.setAccessible(true); b.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(2500); CCSBHarness.idle();
      CCSBHarness.snap(gm, out + "/2_browse.png");
      if (Boolean.getBoolean("pickSide")) {   // a side chosen: Where offers Pass and play, Online by default
        SwingUtilities.invokeAndWait(() -> { try {
          java.lang.reflect.Field bf = CCSBUEModule.class.getDeclaredField("browser"); bf.setAccessible(true); Object br = bf.get(m);
          java.lang.reflect.Field sb = br.getClass().getDeclaredField("sideButtons"); sb.setAccessible(true);
          ((JRadioButton) ((Map<?, ?>) sb.get(br)).get("Bottom")).doClick();
        } catch (Exception e) { e.printStackTrace(log); } });
        Thread.sleep(800); CCSBHarness.idle(); CCSBHarness.snap(gm, out + "/2b_side_chosen.png");
      }
      final String[] st = new String[1];
      SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Field bf = CCSBUEModule.class.getDeclaredField("browser"); bf.setAccessible(true); Object br = bf.get(m);
        java.lang.reflect.Field sf = br.getClass().getDeclaredField("start"); sf.setAccessible(true); JButton sb = (JButton) sf.get(br);
        java.lang.reflect.Field sel = br.getClass().getDeclaredField("selected"); sel.setAccessible(true);
        st[0] = "browser shown " + CCSBHarness.find(gm.getPlayerWindow(), "ScenarioBrowser") + "; scenarios " + ccsbue.ui.Scenarios.all().size() + "; selected " + (sel.get(br) != null)
            + "; Start " + (!sb.isShowing() ? "not shown" : sb.isEnabled() ? "ENABLED" : "greyed (" + sb.getToolTipText() + ")");
        sb.setEnabled(true); sb.doClick();   // forced: still refused
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(1500);
      log.println("BROWSE " + (ccsbue.ui.Edition.GUEST ? "(Guest)" : "(full)") + ": " + st[0] + "; after a forced click: game " + (m.game() == null ? "none" : "SET OUT"));
      log.println(m.game() == null ? "RESULT OK" : "RESULT FAIL"); Thread.sleep(500); Runtime.getRuntime().halt(0);
    }
    if (role.equals("open")) {   // #20: open a save or email turn (-Dfile), take a side (-Dside), play its turn, save it (-Dsave)
      File f = new File(System.getProperty("file"));
      SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInForeground(f));
      long tw = System.currentTimeMillis(); while (m.game() == null && System.currentTimeMillis() - tw < 20000) Thread.sleep(200);
      try { java.lang.reflect.Field vf = CCSBUEModule.class.getDeclaredField("versionNoted"); } catch (Exception e) { }
      log.println("OPEN " + f.getName() + " in the " + (ccsbue.ui.Edition.GUEST ? "Guest Module" : "full module") + ": " + (m.game() == null ? "NOT OPENED" : m.game().scenario.name + ", history " + m.game().historySize()));
      if (m.game() == null) { log.println("RESULT FAIL"); Runtime.getRuntime().halt(1); }
      int before = m.game().historySize();
      String side = System.getProperty("side");
      if (side != null) {
        SwingUtilities.invokeAndWait(() -> { try { Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, side); } catch (Exception e) { e.printStackTrace(log); } });
        Side me = Side.valueOf(side.toUpperCase()); RandomPlayer rp = new RandomPlayer(new Random(3)); int n = 0, tries = 0;
        if (m.game().decision() == null || m.game().decision().side != me) log.println("NOT " + side + "'s turn: " + m.game().decision());
        while (m.game().phase() != Game.Phase.OVER && m.game().decision() != null && m.game().decision().side == me && tries++ < 400) {
          SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } });
          Thread.sleep(60); n = m.game().historySize() - before;
        }
        log.println("PLAYED " + side + "'s turn: " + n + " steps; history " + m.game().historySize() + "; now " + m.game().decision());
      }
      if (System.getProperty("save") != null) {
        File out2 = new File(System.getProperty("save"));
        SwingUtilities.invokeAndWait(() -> { try { gm.getGameState().saveGame(out2); } catch (Exception e) { e.printStackTrace(log); } });
        log.println("SAVED " + out2.getName() + " (" + out2.length() + " bytes)");
      }
      log.println("RESULT OK"); Thread.sleep(800); Runtime.getRuntime().halt(0);
    }
    if (role.equals("offer")) {   // Tools › Find an opponent (core Offer and Join): a battle here, offered in a room of its own; the first player in plays
      SwingUtilities.invokeAndWait(() -> { try {
        Method ng = CCSBUEModule.class.getDeclaredMethod("newGame"); ng.setAccessible(true); ng.invoke(m);
        Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Bottom");
        Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true); s.invoke(m, code, new TreeSet<String>());
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(2000); CCSBHarness.idle();
      final List<String> ev = java.util.Collections.synchronizedList(new ArrayList<>());
      Class<?> oc = Class.forName("ccsbue.vassal.OnlineOffer");
      SwingUtilities.invokeAndWait(() -> { try {
        Method ch = oc.getDeclaredMethod("channels"); ch.setAccessible(true);
        @SuppressWarnings("unchecked") List<ccue.vassal.OfferChannel<ccsbue.engine.Scenario>> l = (List<ccue.vassal.OfferChannel<ccsbue.engine.Scenario>>) ch.invoke(null);
        log.println("OFFER channels: " + l.size());
        l.get(0).offer(m.game().scenario, 0, new ccue.vassal.OfferChannel.Listener() {
          @Override public void opened(ccue.vassal.OfferChannel.Invitation i) { ev.add("opened"); log.println("OFFER opened room " + room(gm).getName()); }
          @Override public void seated(String who) { ev.add("seated"); log.println("OFFER seated " + who); }
          @Override public void begun() { ev.add("begun"); }
          @Override public void failed(String why) { ev.add("failed"); log.println("OFFER failed " + why); }
        });
      } catch (Exception e) { e.printStackTrace(log); } });
      long tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 90000 && !ev.contains("seated") && !ev.contains("failed")) Thread.sleep(300);
      log.println("OFFER events " + ev);
      log.println(ev.contains("opened") && ev.contains("seated") && !ev.contains("failed") ? "RESULT OK" : "RESULT FAIL");
      Thread.sleep(3000); Runtime.getRuntime().halt(0);
    }
    if (role.equals("offerjoin")) {   // the other player: connect, go into the offered room ("<name>'s Game: <battle>"), the battle arrives
      Method cn = Class.forName("ccsbue.vassal.Lobby").getDeclaredMethod("connect", Runnable.class); cn.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { cn.invoke(null, (Runnable) () -> { }); } catch (Exception e) { e.printStackTrace(log); } });
      Room got = null; long tw = System.currentTimeMillis();
      while (got == null && System.currentTimeMillis() - tw < 60000) {
        if (gm.getServer().isConnected()) for (Room r : ((ChatServerConnection) gm.getServer()).getAvailableRooms()) if (r != null && r.getName() != null && r.getName().contains("'s Game: ")) got = r;
        Thread.sleep(500);
      }
      log.println("OFFERJOIN sees room: " + (got == null ? null : got.getName()));
      if (got == null) { log.println("RESULT FAIL no room"); Runtime.getRuntime().halt(1); }
      final Room r0 = got;
      SwingUtilities.invokeAndWait(() -> { try { Method k = CCSBUEModule.class.getDeclaredMethod("skipVassalSidePrompt"); k.setAccessible(true); k.invoke(m); } catch (Exception e) { e.printStackTrace(log); } ((ChatServerConnection) gm.getServer()).setRoom(r0); });
      tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000 && m.game() == null) Thread.sleep(300);
      log.println("OFFERJOIN battle received " + (m.game() == null ? null : m.game().scenario.name));
      log.println(m.game() != null ? "RESULT OK" : "RESULT FAIL");
      Thread.sleep(3000); Runtime.getRuntime().halt(0);
    }
    if (role.equals("email")) {   // New game › By email: started, and the first turn saved to send
      long before = System.currentTimeMillis();
      SwingUtilities.invokeAndWait(() -> { try {
        Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Bottom");
        Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true); s.invoke(m, code, new TreeSet<String>());
        Method w = CCSBUEModule.class.getDeclaredMethod("whereNext", String.class); w.setAccessible(true); w.invoke(m, "EMAIL");
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(4000);
      File dir = new File(ccue.vassal.LogFolders.of("Samurai Battles"), m.game().scenario.name + " - " + m.game().scenario.date);
      File[] saved = dir.listFiles((d, n) -> n.endsWith(" - by email.vsav"));
      File f = null; if (saved != null) for (File x : saved) if (x.lastModified() >= before - 1000) f = x;
      log.println("EMAIL: started history " + m.game().historySize() + "; saved " + (f == null ? "none" : f.getName() + " (" + f.length() + " bytes)"));
      log.println(f != null && m.game().historySize() >= 1 ? "RESULT OK" : "RESULT FAIL");
      Thread.sleep(1000); Runtime.getRuntime().halt(0);
    }
    if (host) {
      // New game › (Bottom) › Where: Online › Host online
      SwingUtilities.invokeAndWait(() -> { try {
        Method ng = CCSBUEModule.class.getDeclaredMethod("newGame"); ng.setAccessible(true); ng.invoke(m);
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(1500); CCSBHarness.idle();
      CCSBHarness.snap(gm, out + "/2_chooser.png");
      SwingUtilities.invokeAndWait(() -> { try {
        Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, hostSide);
        Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true); s.invoke(m, code, startOpts);
        Method w = CCSBUEModule.class.getDeclaredMethod("whereNext", String.class); w.setAccessible(true); w.invoke(m, "ONLINE");
      } catch (Exception e) { e.printStackTrace(log); } });
      long tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000) { Room r = room(gm); if (r != null && (p2p ? gm.getServer().isConnected() : r.getName().startsWith("CCSBUE "))) break; Thread.sleep(300); }
      log.println("HOSTED in room: " + (room(gm) == null ? null : room(gm).getName()));
      Thread.sleep(1500); CCSBHarness.idle();
      CCSBHarness.snap(gm, out + "/3_waiting.png");
      // wait for the other player in the room, with a seat
      tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 90000) { Room r = room(gm); if (r != null && r.getPlayerList().size() >= 1 + others && seatedOthers(m) >= others) break; Thread.sleep(500); }
      log.println("OTHER PLAYER in: " + (room(gm) == null ? 0 : room(gm).getPlayerList().size()) + " players; seated " + otherSeated(m));
      Thread.sleep(1500);
      for (int i = 0; i < 20 && !m.mayStart(); i++) Thread.sleep(500);   // a Guest at the first seat says so every few seconds
      boolean may = m.mayStart();
      log.println("HOST may start: " + may + (may ? "" : "; hover: " + m.startHint()));
      CCSBHarness.snap(gm, out + "/3b_before_start.png");
      SwingUtilities.invokeAndWait(() -> m.startGame());   // refused when the other side moves first
      if (!may) {
        log.println(m.game().historySize() == 0 ? "HOST start refused: OK" : "HOST start NOT refused: FAIL");
        tw = System.currentTimeMillis();
        while (System.currentTimeMillis() - tw < 60000 && m.game().historySize() == 0) Thread.sleep(300);
      }
      log.println("STARTED history " + m.game().historySize() + "; " + startLine(m));
    } else {
      if (p2p) {   // Join on Direct Connection: the host's address
        Method cn = Class.forName("ccsbue.vassal.Lobby").getDeclaredMethod("connect", Runnable.class); cn.setAccessible(true);
        Method jd = Class.forName("ccsbue.vassal.Lobby").getDeclaredMethod("joinDirect", String.class); jd.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> { try { cn.invoke(null, (Runnable) () -> { }); } catch (Exception e) { e.printStackTrace(log); } });
        long tc = System.currentTimeMillis(); while (!gm.getServer().isConnected() && System.currentTimeMillis() - tc < 20000) Thread.sleep(200);
        final boolean[] sent = new boolean[1];
        SwingUtilities.invokeAndWait(() -> { try {
          Method k = CCSBUEModule.class.getDeclaredMethod("skipVassalSidePrompt"); k.setAccessible(true); k.invoke(m);
          java.lang.reflect.Field so = CCSBUEModule.class.getDeclaredField("seatOffer"); so.setAccessible(true); so.setBoolean(m, true);
          sent[0] = (Boolean) jd.invoke(null, System.getProperty("hostAddress", "127.0.0.1:5050"));
        } catch (Exception e) { e.printStackTrace(log); } });
        log.println("DIRECT join sent: " + sent[0]);
      }
      // Join: wait for a CCSB UE room, go in; the battle arrives; take the other seat
      List<Room> rooms = new ArrayList<>(); long tw = System.currentTimeMillis();
      if (!p2p) {
      Method rm = Class.forName("ccsbue.vassal.Lobby").getDeclaredMethod("rooms"); rm.setAccessible(true);
      Method cn = Class.forName("ccsbue.vassal.Lobby").getDeclaredMethod("connect", Runnable.class); cn.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { cn.invoke(null, (Runnable) () -> { }); } catch (Exception e) { e.printStackTrace(log); } });
      while (System.currentTimeMillis() - tw < 60000) {
        final List<Room>[] got = new List[1];
        SwingUtilities.invokeAndWait(() -> { try { got[0] = (List<Room>) rm.invoke(null); } catch (Exception e) { e.printStackTrace(log); } });
        rooms = got[0]; if (rooms != null && !rooms.isEmpty()) break; Thread.sleep(500);
      }
      log.println("JOIN sees rooms: " + (rooms == null ? null : rooms.size()) + (rooms == null || rooms.isEmpty() ? "" : " first " + rooms.get(0).getName()));
      if (rooms == null || rooms.isEmpty()) { log.println("RESULT FAIL no room"); Runtime.getRuntime().halt(1); }
      Room r0 = rooms.get(0);
      SwingUtilities.invokeAndWait(() -> { try { Method k = CCSBUEModule.class.getDeclaredMethod("skipVassalSidePrompt"); k.setAccessible(true); k.invoke(m);
          if (watch || System.getProperty("joinSeat") == null) { java.lang.reflect.Field so = CCSBUEModule.class.getDeclaredField(watch ? "watchNext" : "seatOffer"); so.setAccessible(true); so.setBoolean(m, true); }   // as the Join (or Watch) button; -DjoinSeat: the harness takes that seat itself
        } catch (Exception e) { e.printStackTrace(log); } ((ChatServerConnection) gm.getServer()).setRoom(r0); });
      }
      tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 30000 && (m.game() == null)) Thread.sleep(300);
      log.println("JOINED: battle received " + (m.game() == null ? null : m.game().scenario.name));
      SwingUtilities.invokeAndWait(() -> { try { Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); if (!watch) c.invoke(m, joinSide); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(3000);
 Thread.sleep(watch ? 2000 : 0);
      boolean may = m.mayStart();
      if (watch) log.println("WATCHER start button: " + (m.isObserver() ? "hidden" : "shown") + "; may start " + may);
      if (watch) may = false;
      log.println("JOINER may start: " + may + (may ? "" : "; hover: " + m.startHint()));
      if (may) {   // the joiner's side moves first: he presses Start
        CCSBHarness.snap(gm, out + "/4a_joiner_starts.png");
        SwingUtilities.invokeAndWait(() -> m.startGame());
        log.println("JOINER pressed Start: history " + m.game().historySize() + "; " + startLine(m));
      }
      tw = System.currentTimeMillis();
      while (System.currentTimeMillis() - tw < 90000 && (m.game() == null || m.game().historySize() == 0)) Thread.sleep(300);
      log.println("SAW START: history " + (m.game() == null ? -1 : m.game().historySize()));
      CCSBHarness.snap(gm, out + "/4_joined.png");
    }
    // each plays its own side
    Side me = watch ? null : Side.valueOf((host ? hostSide : joinSide).split(" ")[0].toUpperCase());
    RandomPlayer rp = new RandomPlayer(new Random(host ? 7 : 11));
    long tp = System.currentTimeMillis(); int mine = 0; final int[] rejected = { 0 };
    while (m.game() != null && m.game().historySize() < steps && m.game().phase() != Game.Phase.OVER && System.currentTimeMillis() - tp < 240000) {
      Decision d = m.game().decision();
      if (me != null && d != null && d.side == me && m.canActOn(d)) {   // team play: only this seat's decisions
        SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { if (rejected[0]++ < 5) log.println("REJECTED " + e.getMessage()); } });
        mine++; Thread.sleep(120);
      } else Thread.sleep(200);
    }
    // settle: keep listening until the table has been quiet for 8 s (a repair may still be on its way), at most 60 s
    { long s0 = System.currentTimeMillis(), quiet = s0; String last = "";
      while (System.currentTimeMillis() - s0 < 90000 && System.currentTimeMillis() - quiet < 20000) {
        String now = m.game() == null ? "" : TableCheckProbe.print(m); if (!now.equals(last)) { last = now; quiet = System.currentTimeMillis(); } Thread.sleep(250); } }
    if (Boolean.getBoolean("pullAtEnd") && m.game() != null) {   // #50: Get the game from… (the host, or the only other player)
      int before = m.game().historySize(); String was = m.game().encodedHistory().toString();
      SwingUtilities.invokeAndWait(() -> m.getGame()); Thread.sleep(6000);
      log.println("GOT THE GAME: history " + before + " -> " + m.game().historySize() + (was.equals(m.game().encodedHistory().toString()) ? " (unchanged)" : " (replaced)"));
    }
    List<String> h = m.game() == null ? Collections.emptyList() : m.game().encodedHistory();
    try (PrintWriter pw = new PrintWriter(out + "/history-" + role + ".txt", "UTF-8")) { for (String x : h) pw.println(x); }
    log.println("SEATS " + role + ": " + (m.game() == null ? "" : m.seats(me == null ? Side.TOP : me)) + "; players " + (m.game() == null ? 0 : Seats.players(m.game())));
    try { java.lang.reflect.Field rf = CCSBUEModule.class.getDeclaredField("recoveries"); rf.setAccessible(true); log.println("RECOVERIES " + role + ": " + rf.get(m)); java.lang.reflect.Field vn = CCSBUEModule.class.getDeclaredField("versionNoted"); vn.setAccessible(true); log.println("VERSION NOTES " + role + ": " + ((Set<?>) vn.get(m)).size()); } catch (Exception e) { log.println("RECOVERIES ? " + e); }
    if (m.game() != null) log.println("END " + role + ": decision " + m.game().decision() + "; mine " + (m.game().decision() != null && m.canActOn(m.game().decision())));
    try { for (String fn : new String[] { "serviceBusy" }) { java.lang.reflect.Field f = CCSBUEModule.class.getDeclaredField(fn); f.setAccessible(true); log.println("  " + fn + "=" + f.get(m)); }
      for (String fn : new String[] { "rollPending", "awaitingCommit" }) { java.lang.reflect.Field f = CCSBUEModule.class.getDeclaredField(fn); f.setAccessible(true); log.println("  " + fn + "=" + f.get(m)); } } catch (Exception e) { log.println("  ? " + e); }
    log.println("PLAYED " + mine + " own steps (" + rejected[0] + " refused); history " + h.size());
    SwingUtilities.invokeAndWait(() -> log.println("ROLES " + role + ": " + roles(m)));
    log.println("RESULT DONE");
    Thread.sleep(3000);
    Runtime.getRuntime().halt(0);
  }
  static Room room(GameModule gm) { return gm.getServer() instanceof ChatServerConnection ? ((ChatServerConnection) gm.getServer()).getRoom() : null; }
  static int seatedOthers(CCSBUEModule m) {
    try { Method t = CCSBUEModule.class.getDeclaredMethod("takenChoices"); t.setAccessible(true); return ((Set<?>) t.invoke(m)).size(); } catch (Exception e) { return 0; }
  }
  static boolean otherSeated(CCSBUEModule m) {
    try { Method t = CCSBUEModule.class.getDeclaredMethod("takenChoices"); t.setAccessible(true); return !((Set<?>) t.invoke(m)).isEmpty(); } catch (Exception e) { return false; }
  }
  static String startLine(CCSBUEModule m) {
    if (m.game() == null) return "";
    for (Object l : m.game().log()) { String t = String.valueOf(l); if (t.contains("Start pressed") || t.contains("startedBy")) return t; }
    return "no start line";
  }
  /** #30: what this seat's controls show: shown, greyed (with its hover) or hidden. */
  static String roles(CCSBUEModule m) {
    StringBuilder b = new StringBuilder();
    try {
      java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true); Object p = pf.get(m);
      for (String n : new String[] { "undo", "flip", "banner", "concede", "sideButton" }) {
        java.lang.reflect.Field f = p.getClass().getDeclaredField(n); f.setAccessible(true); javax.swing.JButton x = (javax.swing.JButton) f.get(p);
        b.append(n).append('=').append(!x.isVisible() ? "hidden" : x.isEnabled() ? "shown" : "greyed (" + x.getToolTipText() + ")").append("; ");
      }
    } catch (Exception e) { b.append(e); }
    return b.toString();
  }
  static final class TableCheckProbe { static String print(CCSBUEModule m) { List<String> h = m.game().encodedHistory(); return h.size() + ":" + (h.isEmpty() ? "" : h.get(h.size() - 1)); } }
}
