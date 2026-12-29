// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
import VASSAL.build.GameModule;
import ccsbue.engine.*;
import ccsbue.engine.Action;
import ccsbue.vassal.CCSBUEModule;
import ccue.engine.Side;
import ccue.vassal.RoomLink;
import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Turn-based games held on the server (ServerPlay, from CCN UE), in the real Vassal Player: three runs, two players with
 * their own Vassal homes, against the fair play service's local dev server (fairplay-service: npm run dev, with a test
 * key in .dev.vars).
 *   xvfb-run java -Dccue.diceUrl=http://127.0.0.1:8787 -Dccsbue.diceUrl=http://127.0.0.1:8787 -Dccue.diceKey=<dev PUBLIC_KEY>
 *     -Dccsbue.moveDays=3 -Duser.home=<home A> -cp <VASSAL lib>/*:build/harness ServerPlayCheck send <vmod> <out>
 *   ... -Duser.home=<home B> ... ServerPlayCheck receive <vmod> <out>
 *   ... -Duser.home=<home A> ... ServerPlayCheck back <vmod> <out>
 * send: as the top side, start a battle Turn-based (secure dice, room opened), play to the other side's decision, take
 *   one move back and play it again; writes code.txt and the history. receive: open the game by its code (no file),
 *   check the history matches, play to the top side's decision. back: the first player opens it from their list and
 *   sees the other's moves played back; histories and the room agree.
 */
public class ServerPlayCheck {
  static PrintStream log; static int fails;
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }

  public static void main(String[] a) throws Exception {
    String mode = a[0], vmod = a[1], out = a[2];
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/server_" + mode + ".log"), true, "UTF-8");
    CCSBHarness.log = log;
    CCSBHarness.killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    log.println("MODULE LOADED " + gm.getGameVersion() + ", service " + ccue.vassal.DiceService.url);
    final String who = mode.equals("receive") ? "receiver" : "sender";
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, who); gm.getPrefs().setValue(GameModule.SECRET_NAME, who + "-pw"); GameModule.setUserId(who + "-pw"); });
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setSize(1440, 900));
    CCSBUEModule m = CCSBUEModule.getInstance();
    Object server = field(m, "server");
    CCSBHarness.idle(); Thread.sleep(1500); CCSBHarness.idle();
    Random r = new Random(Long.getLong("seed", 7)); RandomPlayer rp = new RandomPlayer(r);
    String scen = System.getProperty("scen", "G01");

    if (mode.equals("send")) {
      SwingUtilities.invokeAndWait(() -> { if (!gm.getGameState().isGameStarted()) gm.getGameState().setup(true); });
      CCSBHarness.idle(); Thread.sleep(800);
      SwingUtilities.invokeAndWait(() -> { try {
        Method cs = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); cs.setAccessible(true); cs.invoke(m, ccsbue.ui.ScenarioBrowser.TOP);
        Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        s.invoke(m, scen, new TreeSet<>(Collections.singleton("SECURE_DICE")));
        Field w = server.getClass().getDeclaredField("wanted"); w.setAccessible(true); w.setBoolean(server, true);
      } catch (Exception e) { e.printStackTrace(log); } });
      CCSBHarness.idle();
      SwingUtilities.invokeAndWait(m::startGame);
      for (int i = 0; i < 100 && (m.game() == null || m.game().historySize() == 0 || field(server, "link") == null); i++) Thread.sleep(200);
      CCSBHarness.idle(); Thread.sleep(1500);
      RoomLink link = (RoomLink) field(server, "link"); String code = (String) field(server, "game");
      check(link != null && code != null, "the game is held on the server, code " + code);
      check(m.game() != null && m.game().diceGame() != null && m.game().diceGame().equals(code), "its dice are the server's (same game)");
      if (link == null) finish(out, mode);
      Files.write(Paths.get(out, "code.txt"), code.getBytes("UTF-8"));
      int played = playWhile(m, rp, Side.TOP, 60);
      log.println("played " + played + " actions as the top side");
      // Back once (when the last action revealed nothing) and play again: the room takes it back too
      boolean triedUndo = false;
      if (m.game().historySize() > 2 && !m.game().lastStepRevealed() && m.game().decision() != null && m.game().decision().side == Side.TOP) {
        int before = m.game().historySize();
        SwingUtilities.invokeAndWait(m::requestUndo); waitQuiet(m);
        Thread.sleep(1500);
        check(m.game().historySize() == before - 1 && new RoomLink(code).state().count == before - 1, "Back takes one move back here and on the server");
        triedUndo = true;
        playWhile(m, rp, Side.TOP, 60);
      }
      log.println("undo tried: " + triedUndo);
      Thread.sleep(2500);
      List<String> h = m.game().encodedHistory();
      RoomLink.State st = new RoomLink(code).state();
      check(st.count == h.size(), "the server has every move (" + st.count + " of " + h.size() + ")");
      check(st.awaiting != null && "BOTTOM".equals(st.awaiting.seat), "the server says it is the bottom side's move (" + (st.awaiting == null ? null : st.awaiting.seat) + ")");
      Files.write(Paths.get(out, "history_send.txt"), h);
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(false));
      CCSBHarness.idle();
    } else {
      String code = new String(Files.readAllBytes(Paths.get(out, "code.txt")), "UTF-8").trim();
      List<String> expect = Files.readAllLines(Paths.get(out, mode.equals("receive") ? "history_send.txt" : "history_receive.txt"));
      SwingUtilities.invokeAndWait(() -> { try { Method o = server.getClass().getDeclaredMethod("open", String.class, java.awt.Component.class);
        o.setAccessible(true); o.invoke(server, code, gm.getPlayerWindow()); } catch (Exception e) { e.printStackTrace(log); } });
      for (int i = 0; i < 150 && (m.game() == null || field(server, "link") == null); i++) Thread.sleep(200);
      int playedBack = (Integer) field(server, "playedBack");
      for (int i = 0; i < 600 && m.game() != null && m.game().historySize() < expect.size(); i++) Thread.sleep(200);   // played back move by move
      CCSBHarness.idle(); Thread.sleep(1500);
      check(m.game() != null && expect.equals(m.game().encodedHistory()), "opened from the server: the same " + expect.size() + " moves");
      Side me = mode.equals("receive") ? Side.BOTTOM : Side.TOP;
      check(me.name().equals(field(server, "seat")), "this computer plays the " + me + " side");
      log.println("played back " + playedBack + " moves");
      if (mode.equals("back")) check(playedBack > 0, "the opponent's moves are played back (" + playedBack + ")");
      CCSBHarness.snap(gm, out + "/server_" + mode + ".png");
      if (mode.equals("receive")) {
        int played = playWhile(m, rp, Side.BOTTOM, 60);
        log.println("played " + played + " actions as the bottom side");
        Thread.sleep(2500);
        List<String> h = m.game().encodedHistory();
        RoomLink.State st = new RoomLink(code).state();
        check(st.count == h.size(), "the server has every move (" + st.count + " of " + h.size() + ")");
        Files.write(Paths.get(out, "history_receive.txt"), h);
      }
      if (mode.equals("receive")) { SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(false)); CCSBHarness.idle(); }   // closing: the server stops being followed
    }
    finish(out, mode);
  }

  static void finish(String out, String mode) {
    log.println(fails == 0 ? "RESULT OK" : "FAILURES " + fails);
    Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }

  /** Plays random legal moves while the decision is side's (and the game is on), waiting for each secure roll. */
  static int playWhile(CCSBUEModule m, RandomPlayer rp, Side side, int max) throws Exception {
    int n = 0;
    while (n < max && m.game() != null && m.game().phase() != Game.Phase.OVER && m.game().decision() != null && m.game().decision().side == side) {
      int before = m.game().historySize();
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { log.println("REJECTED " + act + ": " + e.getMessage()); } });
      for (int i = 0; i < 100 && m.game().historySize() == before; i++) Thread.sleep(100);
      waitQuiet(m);
      if (m.game().historySize() == before) { log.println("no progress at " + before); break; }
      n++;
    }
    return n;
  }
  static void waitQuiet(CCSBUEModule m) throws Exception {
    for (int i = 0; i < 100 && (Boolean) field(m, "serviceBusy"); i++) Thread.sleep(100);
    CCSBHarness.idle();
  }
  static Object field(Object o, String name) {
    for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
      try { Field f = c.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (NoSuchFieldException e) { } catch (IllegalAccessException e) { return null; }
    }
    return null;
  }
}
