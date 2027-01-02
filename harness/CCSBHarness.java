// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
import ccue.engine.Side;
import VASSAL.build.GameModule;
import ccsbue.engine.*;
import ccsbue.engine.Action;
import ccsbue.vassal.CCSBUEModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Headless check of the CCSB UE module inside the real VASSAL Player: open the scenario browser, set out and start a
 * scenario, play random legal actions through the module's command path (CCSBUEModule.act, as the interface does), save,
 * close, reload and compare. Screenshots of the browser, the opening, a battle with its dice and the reloaded game.
 *   xvfb-run java -cp <VASSAL lib>/*:build/harness CCSBHarness <vmod> <out dir> <steps>   (-Dscen=G15 -Dw=1440 -Dh=810)
 */
public class CCSBHarness {
  @SuppressWarnings("unchecked") static <T extends Component> List<T> findAll(Container c, Class<T> k) { List<T> l = new ArrayList<>(); if (c == null) return l; for (Component x : c.getComponents()) { if (k.isInstance(x)) l.add((T) x); if (x instanceof Container) l.addAll(findAll((Container) x, k)); } return l; }
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    if (System.getProperty("ccsbue.testReports") == null) System.setProperty("ccsbue.testReports", "off");   // no alpha notice or reports from the harness
    String vmod = a[0], out = a[1]; int steps = Integer.parseInt(a[2]);
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/harness.log"), true, "UTF-8");
    killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    log.println("MODULE LOADED in " + (System.currentTimeMillis() - t0) + "ms: " + gm.getGameName() + " " + gm.getGameVersion());
    log.println("CCSBUE component present: " + (CCSBUEModule.getInstance() != null));
    CCSBUEModule m = CCSBUEModule.getInstance();
    int w = Integer.getInteger("w", 1440), h = Integer.getInteger("h", 810);
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(w, h); f.setLocation(0, 0); });
    for (int i = 0; i < 30 && m.game() == null && !browserShown(gm); i++) Thread.sleep(300);   // quick start opens the chooser by itself
    if (!browserShown(gm)) SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
    idle(); Thread.sleep(1500); idle();
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(w, h); f.validate(); });
    idle();
    snap(gm, out + "/1_scenario_browser.png");
    if (Boolean.getBoolean("menuDump")) { idle(); Thread.sleep(1500); menuDump(gm, out); log.println("RESULT OK menus"); return; }
    if (Boolean.getBoolean("prefsTabs")) {   // -DprefsTabs: the Settings tabs in order (core SettingsTabs: Game Display, Game Manual, Game Setup, Game System)
      String[] t = new String[1];
      SwingUtilities.invokeAndWait(() -> { VASSAL.preferences.PrefsEditor ed = gm.getPrefs().getEditor(); ed.initDialog(gm.getPlayerWindow());
        JTabbedPane tp = (JTabbedPane) find(ed.getDialog(), JTabbedPane.class); StringBuilder b0 = new StringBuilder();
        for (int i = 0; tp != null && i < tp.getTabCount(); i++) b0.append(i == 0 ? "" : " | ").append(tp.getTitleAt(i)); t[0] = b0.toString(); });
      log.println("PREFS tabs: " + t[0]);
      String[] pk = new String[1];   // the Pieces choice offers One block and sets the view
      SwingUtilities.invokeAndWait(() -> { StringBuilder b1 = new StringBuilder();
        for (JComboBox<?> cb : findAll(gm.getPrefs().getEditor().getDialog(), JComboBox.class)) {
          int n = cb.getItemCount(); int ob = -1; for (int i = 0; i < n; i++) if (String.valueOf(cb.getItemAt(i)).startsWith("One block")) ob = i;
          if (ob < 0) continue;
          b1.append(n).append(" answers; ");
          cb.setSelectedIndex(ob); b1.append("oneBlock=").append(ccsbue.ui.ViewOptions.oneBlock()).append(" pieces=").append(ccsbue.ui.ViewOptions.pieces());
          cb.setSelectedIndex(0); b1.append("; back oneBlock=").append(ccsbue.ui.ViewOptions.oneBlock()).append(" pieces=").append(ccsbue.ui.ViewOptions.pieces());
        }
        pk[0] = b1.toString(); });
      log.println("PREFS pieces: " + pk[0]);
      String[] us = new String[1];   // core v0.224.0: one tick, Unit summary on hover, on by default; the summary follows it
      SwingUtilities.invokeAndWait(() -> { StringBuilder b2 = new StringBuilder();
        for (JCheckBox cb : findAll(gm.getPrefs().getEditor().getDialog(), JCheckBox.class)) {   // the tick whose click turns the summary off
          boolean was = cb.isSelected(), sum = ccue.ui.UnitDetails.summary();
          cb.doClick(); boolean moved = ccue.ui.UnitDetails.summary() != sum; String after = "tick " + cb.isSelected() + " summary " + ccue.ui.UnitDetails.summary();
          cb.doClick();
          if (moved) { b2.append("tick ").append(was).append(" summary ").append(sum).append(" -> ").append(after).append(" -> tick ").append(cb.isSelected()).append(" summary ").append(ccue.ui.UnitDetails.summary()); break; }
        }
        if (b2.length() == 0) for (JLabel jl : findAll(gm.getPrefs().getEditor().getDialog(), JLabel.class)) if (String.valueOf(jl.getText()).contains("nit summary")) b2.append("label only: ").append(jl.getText()).append(" in ").append(jl.getParent().getClass().getSimpleName()).append(' ');
        us[0] = b2.toString(); });
      log.println("PREFS unit summary: " + us[0]);
      log.println(t[0].contains("Game Display | Game Manual | Game Setup | Game System") && !t[0].contains("CCSB") ? "RESULT OK tabs" : "RESULT FAIL tabs");
      return;
    }
    if (Boolean.getBoolean("moduleCourse")) { ModuleCourseCheck.run(gm, m, out, log); Runtime.getRuntime().halt(0); }
    if (Boolean.getBoolean("fixedCheck")) { fixedCheck(gm, m, out); return; }
    if (Boolean.getBoolean("mapCheck")) {
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method ss = CCSBUEModule.class.getDeclaredMethod("showStart"); ss.setAccessible(true); ss.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
      idle(); Thread.sleep(1500); idle(); snap(gm, out + "/m_browser.png"); mapCheck(gm, out); return; }
    String code = System.getProperty("scen", "G15");
    SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        TreeSet<String> o0 = new TreeSet<>(); String go = System.getProperty("gameOpts"); if (go != null) o0.addAll(Arrays.asList(go.split(",")));   // -DgameOpts=SOLO:CDG : game options (solo card display shots)
        s.invoke(m, code, o0); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(800); idle();
    log.println("SET OUT: " + m.game().scenario.name + " history " + m.game().historySize());
    snap(gm, out + "/2_set_out.png");
    if (Boolean.getBoolean("saveScenario")) {   // -DsaveScenario: More… › Manual › Save scenario… on the set-out battle (core standards scenario.save); the dialogs are answered OK
      java.io.File dir = new java.io.File(new java.io.File(System.getProperty("user.home"), "Documents"), "CCSBUE Scenarios");
      int before = dir.list() == null ? 0 : dir.list().length;
      boolean offered = m.canSaveScenario() && m.game().beforeFirstCard();
      Thread t = new Thread(() -> { try { SwingUtilities.invokeAndWait(m::saveScenario); } catch (Exception e) { e.printStackTrace(log); } }); t.start();
      t.join(20000);
      int after = dir.list() == null ? 0 : dir.list().length;
      long mine = ccsbue.ui.Scenarios.all().values().stream().filter(x -> ccsbue.engine.ScenarioWriter.saved(ccsbue.engine.Scenario.parse(x))).count();
      log.println("RESULT " + (offered && after == before + 1 && mine >= 1 ? "OK" : "FAIL") + " save scenario: offered " + offered + ", files " + before + " -> " + after + ", listed " + mine);
      return;
    }
    if (Boolean.getBoolean("tiltShot")) {   // -DtiltShot: the tilted battlefield, blocks standing on the ground (core StandingBlocks)
      SwingUtilities.invokeAndWait(() -> ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.TILT, true));
      idle(); Thread.sleep(3000); idle(); snap(gm, out + "/t_tilted.png");
      java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
      ccsbue.ui.BoardCanvas bc = ((ccsbue.ui.GamePanel) pf.get(m)).board();
      String[] tr = new String[1]; SwingUtilities.invokeAndWait(() -> tr[0] = bc.tiltCheckForTest());
      log.println("TILT on: " + tr[0]);
      BufferedImage big = new BufferedImage(bc.getWidth() * 2, bc.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
      SwingUtilities.invokeAndWait(() -> { Graphics2D g2 = big.createGraphics(); g2.scale(2, 2); bc.paint(g2); g2.dispose(); });
      javax.imageio.ImageIO.write(big, "png", new File(out + "/t_tilted_2x.png"));
      log.println(tr[0] != null && tr[0].contains("hits") ? "RESULT OK tilt" : "RESULT CHECK tilt " + tr[0]);
      return;
    }
    if (Boolean.getBoolean("scrubCheck")) { scrubCheck(gm, m); return; }
    if (Boolean.getBoolean("botCheck")) { botCheck(gm, m, code); return; }
    if (Boolean.getBoolean("edgeCheck")) { edgeCheck(gm, m, out); return; }
    if (Boolean.getBoolean("skipCheck")) { skipCheck(gm, m, out); return; }
    if (Boolean.getBoolean("dicePress")) { dicePress(gm, m, out); return; }
    if (Boolean.getBoolean("diceFlight")) { diceFlight(gm, m, out); return; }
    if (Boolean.getBoolean("landCheck")) { landCheck(gm, m, out); return; }
    if (Boolean.getBoolean("classicShot")) { classicShot(gm, m, out); return; }
    if (Boolean.getBoolean("tourCheck")) { tourCheck(gm, m, out); return; }
    if (Boolean.getBoolean("rollCheck")) { rollCheck(gm, m, out); return; }
    if (System.getProperty("closeup") != null) SwingUtilities.invokeAndWait(() -> {   // -Dcloseup=PAIR|DUEL|VIGNETTE|ZOOM: the battle close-up on, in that style
      ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.BATTLE_CLOSEUP, true); ccsbue.ui.ViewOptions.setCloseUpStyle(System.getProperty("closeup")); });
    SwingUtilities.invokeAndWait(() -> m.startGame());
    idle(); Thread.sleep(800); idle();
    log.println("STARTED: decision " + m.game().decision());
    snap(gm, out + "/3_opening.png");
    { // What I've changed (core ChangedSettings): none at first; one after a setting changes; Reset all puts it back
      java.lang.reflect.Field rf = CCSBUEModule.class.getDeclaredField("restorable"); rf.setAccessible(true);
      @SuppressWarnings("unchecked") List<Object[]> rest = (List<Object[]>) rf.get(m);
      java.lang.reflect.Field af = CCSBUEModule.class.getDeclaredField("prefsApply"); af.setAccessible(true);
      @SuppressWarnings("unchecked") List<Runnable> app = (List<Runnable>) af.get(m);
      int before = ccue.vassal.ChangedSettings.changed(rest).size();
      VASSAL.configure.Configurer c0 = null; for (Object[] d : rest) if (d[1] instanceof Boolean) { c0 = (VASSAL.configure.Configurer) d[0]; c0.setValue(!(Boolean) d[1]); break; }
      int one = ccue.vassal.ChangedSettings.changed(rest).size();
      ccue.vassal.ChangedSettings.reset(gm, ccue.vassal.ChangedSettings.changed(rest), app);
      int after = ccue.vassal.ChangedSettings.changed(rest).size();
      log.println("CHANGED settings " + rest.size() + " changed before " + before + " after one " + one + " after reset " + after + (c0 == null ? "" : " (" + c0.getKey() + ")"));
      changedOk = rest.size() > 20 && one == before + 1 && after == 0;
    }
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    { // a card played lands over its section (core CardLanding, v0.122.0), and a click puts it away
      java.lang.reflect.Field pfL = CCSBUEModule.class.getDeclaredField("panel"); pfL.setAccessible(true);
      ccsbue.ui.BoardCanvas bcL = ((ccsbue.ui.GamePanel) pfL.get(m)).board();
      java.lang.reflect.Field lf = ccsbue.ui.BoardCanvas.class.getDeclaredField("landing"); lf.setAccessible(true);
      ccue.ui.CardLanding<?, ?> land = (ccue.ui.CardLanding<?, ?>) lf.get(bcL);
      for (int i = 0; i < 6 && m.game().decision() != null && m.game().decision().kind != Decision.Kind.PLAY_CARD; i++) SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } });
      SwingUtilities.invokeAndWait(() -> { Action pa = rp.choose(m.game()); try { m.act(pa); } catch (IllegalArgumentException e) { log.println("LANDING play refused " + pa); } });
      Thread.sleep(1200); idle();
      int[] seen = new int[2]; SwingUtilities.invokeAndWait(() -> { seen[0] = land.plays.size(); seen[1] = land.rects.size(); });
      snap(gm, out + "/3b_card_landed.png");
      java.awt.geom.Rectangle2D rr = seen[1] > 0 ? land.rects.values().iterator().next() : null;
      if (rr != null) {
        java.awt.geom.Point2D sp = bcL.toScreenForTest(rr.getCenterX(), rr.getCenterY());
        Point at = new Point((int) sp.getX(), (int) sp.getY());
        SwingUtilities.invokeAndWait(() -> {
          bcL.dispatchEvent(new java.awt.event.MouseEvent(bcL, java.awt.event.MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), java.awt.event.InputEvent.BUTTON1_DOWN_MASK, at.x, at.y, 1, false, java.awt.event.MouseEvent.BUTTON1));
          bcL.dispatchEvent(new java.awt.event.MouseEvent(bcL, java.awt.event.MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, at.x, at.y, 1, false, java.awt.event.MouseEvent.BUTTON1)); });
      }
      Thread.sleep(1200); idle();
      int[] after = new int[1]; SwingUtilities.invokeAndWait(() -> after[0] = land.plays.size());
      log.println("LANDING last " + m.game().encodedHistory().get(m.game().historySize() - 1) + " landed " + seen[0] + " drawn " + seen[1] + " after click " + after[0]);
      landingOk = seen[1] > 0 && after[0] == 0;
    }
    int done = 0; boolean battleShot = false; int[] trail = new int[3];
    java.lang.reflect.Field pf0 = CCSBUEModule.class.getDeclaredField("panel"); pf0.setAccessible(true);
    for (int i = 0; i < steps && m.game().phase() != Game.Phase.OVER; i++) {
      clickThrough(m, pf0);
      SwingUtilities.invokeAndWait(() -> {
        Action act = rp.choose(m.game());
        try { m.act(act); } catch (IllegalArgumentException e) { log.println("REJECTED " + act + ": " + e.getMessage()); }
      });
      done++;
      Game g = m.game();
      { int[][] tc = new int[1][]; SwingUtilities.invokeAndWait(() -> { try { tc[0] = ((ccsbue.ui.GamePanel) pf0.get(m)).board().trailCheckForTest(); } catch (IllegalAccessException e) { tc[0] = new int[3]; } });
        for (int k = 0; k < 3; k++) trail[k] += tc[0][k]; }
      // a battle on screen: its dice and result in the combat window, after a few turns
      if (!battleShot && g.turn() >= 4 && g.rolls.size() > g.turnRollStart && g.decision() != null && g.decision().kind == Decision.Kind.COMBAT) {
        Game.Roll last = g.rolls.get(g.rolls.size() - 1);
        boolean hits = last.result != null && last.result.args.length > 0 && last.result.args[0] instanceof Integer && (Integer) last.result.args[0] > 0;
        if (last.targetId > 0 && last.faces.size() >= 2 && hits) {
          Thread.sleep(Long.getLong("shotWait", 2500)); idle();   // let the combat animation finish
          snap(gm, out + "/4_battle_dice.png"); battleShot = true;
          log.println("BATTLE SHOT at turn " + g.turnLabel() + ": " + last);
        }
      }
    }
    idle(); Thread.sleep(1500); idle();
    log.println("TRAIL checked " + trail[0] + " (" + trail[1] + " not straight), wrong " + trail[2]);
    final boolean trailBad = trail[2] > 0 || !landingOk || !changedOk;
    snap(gm, out + "/5_after_play.png");
    if (m.game().phase() != Game.Phase.OVER) { // Rules OFF (core RulesOff): the strip with the reason while a side plays in Manual
      java.lang.reflect.Field pfR = CCSBUEModule.class.getDeclaredField("panel"); pfR.setAccessible(true);
      ccsbue.ui.BoardCanvas bcR = ((ccsbue.ui.GamePanel) pfR.get(m)).board();
      Side ms = m.game().active();
      SwingUtilities.invokeAndWait(() -> { try { m.act(new Action(Action.Type.OVERRIDE, "MANUAL", ms.name(), "1", "harness check")); } catch (RuntimeException e) { log.println("RULESOFF refused " + e); } });
      idle(); Thread.sleep(500); SwingUtilities.invokeAndWait(() -> bcR.paintImmediately(0, 0, bcR.getWidth(), bcR.getHeight()));
      java.lang.reflect.Field rs = ccsbue.ui.BoardCanvas.class.getDeclaredField("rulesStrip"); rs.setAccessible(true);
      Object strip = rs.get(bcR);
      snap(gm, out + "/5c_rules_off.png");
      SwingUtilities.invokeAndWait(() -> { try { m.act(new Action(Action.Type.OVERRIDE, "MANUAL", ms.name(), "0", "-", "STAND")); } catch (RuntimeException e) { log.println("RULESOFF back refused " + e); } });
      idle();
      log.println("RULESOFF manual " + ms + " strip " + strip + " back " + !m.game().manual(ms));
    }
    { // the banner track (core BannerTrack) and the dice tray window (core DiceTrayWindow), drawn on their own
      java.lang.reflect.Field pfW = CCSBUEModule.class.getDeclaredField("panel"); pfW.setAccessible(true);
      ccsbue.ui.GamePanel gp = (ccsbue.ui.GamePanel) pfW.get(m);
      SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Method bt = Class.forName("ccsbue.ui.BannerTrack").getDeclaredMethod("toggle", Component.class, ccsbue.ui.GamePanel.class, Side.class); bt.setAccessible(true);
        log.println("WINDOWS before " + ccue.ui.BannerTrack.isOpen(Side.TOP)); bt.invoke(null, gp, gp, Side.TOP); log.println("WINDOWS after " + ccue.ui.BannerTrack.isOpen(Side.TOP)); gp.toggleDiceTray(); } catch (Throwable e) { log.println("WINDOWS failed " + e); e.printStackTrace(log); } });
      Thread.sleep(900);   // no idle(): it closes the dialogs it finds
      log.println("WINDOWS track open " + ccue.ui.BannerTrack.isOpen(Side.TOP) + " game " + (m.game() != null) + " panel showing " + gp.isShowing());
      int[] k = { 0 };
      SwingUtilities.invokeAndWait(() -> { for (Window ww : Window.getWindows()) if (ww.isShowing() && ww instanceof JDialog) { try {
        BufferedImage im = new BufferedImage(ww.getWidth(), ww.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); ww.paint(g2); g2.dispose();
        javax.imageio.ImageIO.write(im, "png", new File(out + "/5b_window_" + (k[0]++) + ".png")); log.println("WINDOW " + ((JDialog) ww).getTitle() + " " + ww.getWidth() + "x" + ww.getHeight()); } catch (Exception e) { } } });
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method ca = Class.forName("ccsbue.ui.BannerTrack").getDeclaredMethod("closeAll"); ca.setAccessible(true); ca.invoke(null); } catch (Exception e) { } gp.toggleDiceTray(); });
    }
    { // the tilted battlefield (core TiltView): a picture, and clicks on the standing pieces find their hexes
      java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
      ccsbue.ui.BoardCanvas bc = ((ccsbue.ui.GamePanel) pf.get(m)).board();
      log.println("TILT flat: " + bc.tiltCheckForTest());
      SwingUtilities.invokeAndWait(() -> ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.TILT, true));
      idle(); Thread.sleep(2500); idle();   // the warped board picture is made in the background
      snap(gm, out + "/5b_tilted.png");
      String[] tr = new String[1]; SwingUtilities.invokeAndWait(() -> tr[0] = bc.tiltCheckForTest());
      log.println("TILT on: " + tr[0]);
      SwingUtilities.invokeAndWait(() -> ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.TILT, false));
      idle();
    }
    List<String> before = m.game().encodedHistory(); List<String> logBefore = new ArrayList<>(m.game().log());
    log.println("PLAYED " + done + " actions; history " + before.size() + "; turn " + m.game().turnLabel() + "; banners "
        + m.game().banners(Side.TOP) + "-" + m.game().banners(Side.BOTTOM) + "; phase " + m.game().phase());
    if (Boolean.getBoolean("report")) reportTest(gm, out);
    { // Preferences: two tabs; an in-game change is for this game only (nothing written back)
      Object pBefore = gm.getPrefs().getValue("ccsbue.STRENGTH");
      boolean was = ccsbue.ui.ViewOptions.on(ccsbue.ui.ViewOptions.Opt.STRENGTH);
      SwingUtilities.invokeAndWait(() -> ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.STRENGTH, !was));
      Object pAfter = gm.getPrefs().getValue("ccsbue.STRENGTH");
      log.println("PREFS display option in prefs: " + (gm.getPrefs().getOption("ccsbue.STRENGTH") != null) + "; in-game change written back: " + !java.util.Objects.equals(pBefore, pAfter)
        + "; tabs " + tabs());
      SwingUtilities.invokeAndWait(() -> ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.STRENGTH, was));
    }
    File save = new File(out + "/" + code + "_test.vsav");
    SwingUtilities.invokeAndWait(() -> { try { gm.getGameState().saveGame(save); } catch (Exception e) { e.printStackTrace(log); } });
    log.println("SAVED " + save.length() + " bytes");
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(false));
    idle();
    log.println("CLOSED: game is " + (m.game() == null ? "null" : "still present"));
    SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInForeground(save));
    idle(); Thread.sleep(1500); idle();
    List<String> after = m.game() == null ? null : m.game().encodedHistory();
    boolean same = before.equals(after), logSame = m.game() != null && logBefore.equals(m.game().log());
    log.println("RELOADED history " + (after == null ? "null" : after.size()) + " equal=" + same + " logEqual=" + logSame);
    snap(gm, out + "/6_reloaded.png");
    // results timeline: play on after the reload, undo once, then check the .times and .seats files
    for (int i = 0; i < 12 && m.game() != null && m.game().phase() != Game.Phase.OVER; i++)
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { } });
    // a Back that takes (one that a die or a card drawn refuses is tried again after the next action)
    boolean undoTook = false;
    for (int tries = 0; tries < 12 && !undoTook && m.game() != null && m.game().phase() != Game.Phase.OVER; tries++) {
      int before0 = m.game().historySize();
      SwingUtilities.invokeAndWait(() -> m.requestUndo()); idle();
      undoTook = m.game() != null && m.game().historySize() < before0;
      if (!undoTook) SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { } });
    }
    log.println("UNDO took=" + undoTook);
    if (undoTook) {   // Redo puts the step back (core UndoRedo / Undo.Redo)
      int b0 = m.game().historySize(); int[] can = new int[1];
      SwingUtilities.invokeAndWait(() -> { can[0] = m.redoSteps(); m.requestRedo(); }); idle();
      log.println("REDO offered=" + can[0] + " took=" + (m.game().historySize() == b0 + 1));
    }
    for (int i = 0; i < 3 && m.game() != null && m.game().phase() != Game.Phase.OVER; i++)
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { } });
    idle();
    File logs = ccue.vassal.LogFolders.of("Samurai Battles");
    timelineCheck(logs);
    List<String> lf = new ArrayList<>(); listFiles(logs, lf);
    log.println("AUTO LOGS " + lf);
    // the log file holds the game as played, the step taken back included (a logged compound lost its parts on the
    // second write: a Back reached the file as its version line alone)
    Thread.sleep(2500); idle();
    List<File> all = new ArrayList<>(); collectAll(logs, all);
    File newest = null; for (File fl : all) if (fl.getName().endsWith(".vlog") && (newest == null || fl.lastModified() > newest.lastModified())) newest = fl;
    boolean logHist = false;
    if (newest != null && m.game() != null) {
      ccue.results.GameLog gl = ccue.results.GameLog.read(newest.toPath(), "CCSBUES", "CCSBUEA");
      ccsbue.ui.LogRead lr = ccsbue.ui.LogRead.read(newest.toPath());   // as films and reports read it
      logHist = gl != null && gl.history.equals(m.game().encodedHistory()) && lr != null && lr.history.equals(m.game().encodedHistory()) && lr.dropped == 0;
      log.println("LOGHISTORY " + newest.getName() + " file " + (gl == null ? "none" : gl.history.size() + " undos " + gl.undos) + " game " + m.game().historySize() + " equal=" + logHist);
    } else log.println("LOGHISTORY no log file");
    boolean timesOk = false;   // the game's times in its log (core GameTimes, v0.154.0; tag CCSB6T)
    if (newest != null && m.game() != null) {
      String txt = ccue.results.GameLog.decode(newest.toPath());
      String key = ccue.results.GameTimes.keyOf(m.game().encodedHistory().get(0));
      String times = ccue.results.LogTimes.collect(txt, "CCSB6T", key);
      int entries = times.isEmpty() ? 0 : times.split(",").length;
      timesOk = entries >= Math.min(20, m.game().historySize() / 2);
      log.println("TIMES log entries " + entries + " of " + m.game().historySize() + " actions ok=" + timesOk);
    }
    log.println("CLICKTHROUGH order " + ctOrder + " battle " + ctBattle);
    log.println(same && logSame && !trailBad && logHist && undoTook && ctOrder && ctBattle && timesOk ? "RESULT OK" : "RESULT MISMATCH");
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }
  /** Each "Game NNN.times": one line per action index (no repeats), RESUME lines; each ".seats": its sides. */
  static void timelineCheck(File logs) throws Exception {
    List<File> fs = new ArrayList<>(); collect(logs, fs);
    for (File f : fs) {
      if (!f.getName().endsWith(".times")) continue;
      List<String> lines = java.nio.file.Files.readAllLines(f.toPath());
      int resumes = 0; Set<String> idx = new HashSet<>(); int dup = 0, lastIdx = -1; boolean ordered = true;
      for (String l : lines) {
        if (l.equals("RESUME")) { resumes++; continue; }
        String[] p = l.split("\t"); if (!idx.add(p[0])) dup++;
        int k = Integer.parseInt(p[0]); if (k <= lastIdx) ordered = false; lastIdx = k;
      }
      File seats = new File(f.getParentFile(), f.getName().replace(".times", ".seats"));
      String st = seats.isFile() ? String.join(" | ", java.nio.file.Files.readAllLines(seats.toPath())) : "(none)";
      log.println("TIMES " + f.getName() + ": " + (lines.size() - resumes) + " actions, first " + (lines.isEmpty() ? "-" : lines.get(0)) + ", RESUME " + resumes
        + ", duplicates " + dup + ", in order " + ordered + "; SEATS " + st);
    }
  }
  static void collect(File d, List<File> out) { File[] k = d.listFiles(); if (k == null) return; for (File f : k) if (f.isDirectory()) collect(f, out); else out.add(f); }
  /** Help › Report an issue…: the dialog (no GitHub button, no Add…), then a report sent to a stand-in relay: its zip (log, save, debug details) and picture (core v0.93.0). */
  static void reportTest(GameModule gm, String out) throws Exception {
    Class<?> br = Class.forName("ccsbue.vassal.BugReports"), ir = Class.forName("ccue.vassal.IssueReporter");
    java.lang.reflect.Field hf = br.getDeclaredField("HOST"); hf.setAccessible(true); Object host = hf.get(null);
    java.lang.reflect.Field ls = VASSAL.build.module.GameState.class.getDeclaredField("lastSave"); ls.setAccessible(true);
    Object lastBefore = ls.get(gm.getGameState());
    java.lang.reflect.Method rm = br.getDeclaredMethod("reportManually"); rm.setAccessible(true);
    new Thread(() -> SwingUtilities.invokeLater(() -> { try { rm.invoke(null); } catch (Exception e) { e.printStackTrace(log); } })).start();
    Thread.sleep(2500);
    Window dlg = null; for (Window w : Window.getWindows()) if (w instanceof javax.swing.JDialog && w.isShowing() && "Report an issue".equals(((javax.swing.JDialog) w).getTitle())) dlg = w;
    log.println("REPORT DIALOG " + (dlg == null ? "not shown" : ((javax.swing.JDialog) dlg).getTitle() + " " + dlg.getWidth() + "x" + dlg.getHeight()));
    if (dlg != null) {
      BufferedImage im = new BufferedImage(dlg.getWidth(), dlg.getHeight(), BufferedImage.TYPE_INT_RGB);
      final Window d2 = dlg; SwingUtilities.invokeAndWait(() -> { Graphics2D g = im.createGraphics(); d2.paint(g); g.dispose(); });
      ImageIO.write(im, "png", new File(out + "/7_report_dialog.png"));
      List<JButton> rb = new ArrayList<>(); buttons(((javax.swing.JDialog) d2).getContentPane(), rb);
      StringBuilder rs = new StringBuilder(); for (JButton b : rb) rs.append("[").append(b.getText()).append("] ");
      log.println("REPORT BUTTONS " + rs + "; GitHub or Add… offered: " + rs.toString().matches("(?s).*(GitHub|Add…).*"));
      SwingUtilities.invokeAndWait(d2::dispose);
    }
    // a stand-in relay: the report goes there, as it would to the fairplay service
    List<String> sent = java.util.Collections.synchronizedList(new ArrayList<>());
    com.sun.net.httpserver.HttpServer relay = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    relay.createContext("/", ex -> {
      byte[] body = ex.getRequestBody().readAllBytes(); String path = ex.getRequestURI().getPath(), reply; int port = ex.getLocalAddress().getPort();
      if (path.equals("/reports")) {
        java.util.regex.Matcher mm = java.util.regex.Pattern.compile("\"name\":\"([^\"]+)\"").matcher(new String(body, java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder up = new StringBuilder();
        while (mm.find()) up.append(up.length() == 0 ? "" : ",").append("{\"name\":\"").append(mm.group(1)).append("\",\"url\":\"http://127.0.0.1:").append(port).append("/reports/r/files/").append(mm.group(1).replace(" ", "%20")).append("\"}");
        reply = "{\"reportId\":\"r\",\"uploadToken\":\"t\",\"uploads\":[" + up + "]}";
      } else { if (path.contains("/files/")) sent.add(path.substring(path.lastIndexOf('/') + 1).replace("%20", " ") + " " + body.length); reply = path.endsWith("/submit") ? "{\"issue\":1,\"url\":\"https://example.invalid/1\"}" : "{}"; }
      byte[] o = reply.getBytes(java.nio.charset.StandardCharsets.UTF_8); ex.sendResponseHeaders(path.equals("/reports") ? 201 : 200, o.length); ex.getResponseBody().write(o); ex.close();
    });
    relay.start(); String relayWas = System.getProperty("ccue.reportRelay");
    System.setProperty("ccue.reportRelay", "http://127.0.0.1:" + relay.getAddress().getPort());
    java.lang.reflect.Method snd = null; for (java.lang.reflect.Method mm : ir.getDeclaredMethods()) if (mm.getName().equals("send") && mm.getParameterCount() == 11) snd = mm;
    snd.setAccessible(true);
    java.lang.reflect.Method cap = ir.getDeclaredMethod("capture", Window.class); cap.setAccessible(true);
    java.lang.reflect.Method glog = host.getClass().getMethod("gameLog"); glog.setAccessible(true);
    final java.lang.reflect.Method fs = snd; final Runnable fell = () -> log.println("REPORT RELAY failed");
    SwingUtilities.invokeAndWait(() -> { try { fs.invoke(null, host, false, null, "harness", "", "Harness report", "", glog.invoke(host), true, cap.invoke(null, gm.getPlayerWindow()), fell); } catch (Exception e) { e.printStackTrace(log); } });
    for (int i = 0; i < 60 && sent.size() < 2; i++) Thread.sleep(250);
    log.println("REPORT RELAY files " + sent);
    relay.stop(0); if (relayWas == null) System.clearProperty("ccue.reportRelay"); else System.setProperty("ccue.reportRelay", relayWas);
    File rep = new File(ccue.vassal.LogFolders.of("Samurai Battles"), "Reports");
    List<String> lf = new ArrayList<>(); listFiles(rep, lf); log.println("REPORT FILES " + lf);
    File[] dirs = rep.listFiles(); if (dirs != null) Arrays.sort(dirs); File last = dirs == null || dirs.length == 0 ? null : dirs[dirs.length - 1];
    if (last != null) for (File f : last.listFiles()) if (f.getName().endsWith(".zip")) {
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
        List<String> names = new ArrayList<>(); z.stream().forEach(e -> names.add(e.getName() + " " + e.getSize()));
        log.println("ZIP " + f.getName() + " " + names);
        java.util.zip.ZipEntry ve = z.stream().filter(e -> e.getName().endsWith(".vsav")).findFirst().orElse(null);
        if (ve != null) {
          File tmp = new File(out, "from_report.vsav"); java.nio.file.Files.copy(z.getInputStream(ve), tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
          VASSAL.command.Command c = gm.getGameState().decodeSavedGame(tmp);
          log.println("REPORT VSAV decodes: " + (c != null) + "; game still marked unsaved as before: " + java.util.Objects.equals(lastBefore, ls.get(gm.getGameState())));
        }
      }
    }
    // debug details (CCN UE 0.1.69): in the form (or a clipboard note), in the folder, and the actions replay the game
    File dt = last == null ? null : new File(last, "Debug details.txt");
    log.println("Debug details.txt: " + (dt != null && dt.isFile() ? dt.length() + " bytes" : "missing"));
    if (dt != null && dt.isFile()) {
      List<String> lines = java.nio.file.Files.readAllLines(dt.toPath()); List<String> acts = new ArrayList<>(); boolean on = false;
      for (String l : lines) { if (on && !l.isEmpty()) acts.add(l); if (l.startsWith("Actions (")) on = true; }
      Class<?> mc = Class.forName("ccsbue.vassal.CCSBUEModule"); Object m = mc.getMethod("getInstance").invoke(null);
      java.lang.reflect.Field gf = mc.getDeclaredField("game"); gf.setAccessible(true); ccsbue.engine.Game g = (ccsbue.engine.Game) gf.get(m);
      ccsbue.engine.Game r = ccsbue.engine.Game.replay(g.scenario, acts);
      log.println("DEBUG replay: " + acts.size() + " actions; identical log: " + r.log().equals(g.log()));
    }
  }
  static String tabs() throws Exception {
    java.lang.reflect.Field a = CCSBUEModule.class.getDeclaredField("PREFS_TAB"), b = CCSBUEModule.class.getDeclaredField("UI_TAB");
    a.setAccessible(true); b.setAccessible(true); return a.get(null) + " | " + b.get(null);
  }
  /** -DscrubCheck=true: a game played to its end with a Vassal password set; the finished log (after the game is
   *  closed too) must hold no password (core RosterScrub). */
  /** -DbotCheck=true: the computer plays Top, random moves play Bottom; its reasons reach the .why file beside the log
   *  (core ComputerSeat.Host.reasoned, v0.123.0). */
  static void botCheck(GameModule gm, CCSBUEModule m, String code) throws Exception {
    String level = ccue.seat.SeatPlayers.levels().get(0);
    Set<String> opts = new TreeSet<>(); opts.add(ccue.seat.SeatPlayers.option("TOP", level, CCSBUEModule.VERSION, ccue.seat.SeatPlayers.find(level)));
    SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        s.invoke(m, code, opts); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    SwingUtilities.invokeAndWait(() -> m.startGame()); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Bottom"); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    log.println("BOT level " + level + " side " + VASSAL.build.module.PlayerRoster.getMySide() + " options " + m.game().options());
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r); Set<Integer> byBottom = new HashSet<>();
    long until = System.currentTimeMillis() + Long.getLong("botSecs", 150) * 1000; int mine = 0, start = m.game().historySize();
    while (System.currentTimeMillis() < until && m.game().phase() != Game.Phase.OVER && m.game().historySize() - start < Integer.getInteger("botSteps", 60)) {
      Decision d = m.game().decision();
      if (d != null && d.side == Side.BOTTOM) { int at = m.game().historySize(); SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } }); for (int k = at; k < m.game().historySize(); k++) byBottom.add(k); mine++; }
      else Thread.sleep(300);
      idle();
    }
    int total = m.game().historySize() - start;
    // the dice of the computer's steps (Napoleonics 0.1.545: every roll set off by a bot step came out the same, from a
    // trial copy's fixed dice left on the action): each roll listed, and how many repeat the first one
    java.util.List<String> hist = m.game().encodedHistory(); java.util.Map<String, Integer> seqs = new java.util.LinkedHashMap<>(); int botRolls = 0;
    for (int k = 1; k < hist.size(); k++) {
      String hk = hist.get(k); int hx = Math.max(hk.indexOf("|~H"), hk.indexOf("|~D")); ccue.engine.Wire.Parts x = ccue.engine.Wire.decode(hx < 0 ? hk : hk.substring(0, hx)); if (x.rolls.isEmpty() && x.seed == null) continue;
      boolean bot = !byBottom.contains(k); String seq = x.seed != null ? x.prov + ":" + x.seed.substring(0, Math.min(12, x.seed.length())) : String.valueOf(x.rolls.subList(0, Math.min(4, x.rolls.size())));
      log.println("BOT ROLL " + k + (bot ? " computer " : " player   ") + x.type + " " + seq);
      if (bot) { botRolls++; seqs.merge(seq, 1, Integer::sum); }
    }
    int top = seqs.values().stream().mapToInt(Integer::intValue).max().orElse(0);
    log.println("BOT DICE computer steps with dice " + botRolls + ", distinct first dice " + seqs.size() + ", most repeated " + top + " " + seqs);
    boolean sameDice = botRolls >= 4 && top * 2 > botRolls; if (sameDice) log.println("FAIL the computer's dice repeat (" + top + " of " + botRolls + " alike)");
    java.util.List<File> whys = new java.util.ArrayList<>();
    java.nio.file.Files.walk(new File(System.getProperty("user.home")).toPath()).filter(q -> q.toString().endsWith(".why")).forEach(q -> whys.add(q.toFile()));
    long lines = 0; for (File f : whys) lines += java.nio.file.Files.readAllLines(f.toPath()).size();
    log.println("BOT steps " + total + " (Bottom " + mine + ", computer " + (total - mine) + ") why files " + whys.size() + " lines " + lines);
    if (!whys.isEmpty()) { java.util.List<String> w0 = java.nio.file.Files.readAllLines(whys.get(0).toPath()); for (String l : w0.subList(0, Math.min(3, w0.size()))) log.println("BOT why: " + l); }
    log.println("RESULT BOT " + (total - mine > 0 && lines > 0 && !sameDice ? "OK" : "FAIL"));
  }

  /** -DedgeCheck=true: Victory Banners along the board's edge (core EdgeBanners, v0.134.0): random play until both sides
   *  hold banners; a shot flat and tilted, and every banner won has its place and hover. */
  /** -DtourCheck (with -Dscen=G03 or another battle whose rule names a river on a field with fords or bridges): the river
   *  step's two phases (core TourPhases): river alone, then fords and bridges added and flashing, second line in. */
  /** -DrollCheck: a close combat's pre-roll question: "Roll N dice" with Inspire's extra dice counted on the button, and
   *  a card button's whole card on hover (Mark 29 Dec 2026). */
  static void rollCheck(GameModule gm, CCSBUEModule m, String out) throws Exception {
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue("SecretName", "roll"); GameModule.getGameModule().setUserId("roll"); });
    SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); Thread.sleep(800); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    boolean found = false;
    for (int i = 0; i < 6000 && m.game().phase() != Game.Phase.OVER; i++) {
      Decision d = m.game().decision();
      if (d != null && d.kind == Decision.Kind.PREROLL && d.options.contains("INSPIRE")) { found = true; break; }
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); if (act.type == Action.Type.INSPIRE) act = new Action(Action.Type.RESPOND, "ROLL"); try { m.act(act); } catch (IllegalArgumentException e) { } });
    }
    if (!found) { log.println("RESULT FAIL roll: no inspire question"); return; }
    idle(); Thread.sleep(1500); idle();
    java.util.List<String> before = buttonTexts(gm.getPlayerWindow());
    snap(gm, out + "/r1_preroll.png");
    int d0 = m.game().decision().dice;
    SwingUtilities.invokeAndWait(() -> m.act(new Action(Action.Type.INSPIRE))); idle();
    for (int i = 0; i < 6 && m.game().decision() != null && m.game().decision().kind != Decision.Kind.PREROLL; i++) { log.println("ROLL between: " + m.game().decision().kind); SwingUtilities.invokeAndWait(() -> { try { m.act(new Action(Action.Type.DECLINE)); } catch (IllegalArgumentException e) { } }); idle(); }   // a Dragon card window between
    Thread.sleep(1200); idle();
    Decision d1 = m.game().decision();
    java.util.List<String> after = buttonTexts(gm.getPlayerWindow());
    snap(gm, out + "/r2_inspired.png");
    log.println("ROLL before " + before + " dice " + d0 + " | after " + after + " dice " + (d1 == null ? -1 : d1.dice) + " bonus " + (d1 == null ? -1 : d1.bonusDice));
    boolean ok = d1 != null && d1.kind == Decision.Kind.PREROLL && d1.dice > d0 && d1.bonusDice > 0
        && before.stream().anyMatch(t -> t.startsWith("Roll " + d0)) && after.stream().anyMatch(t -> t.startsWith("Roll " + d1.dice) && t.contains("Inspire"));
    log.println(ok ? "RESULT OK roll" : "RESULT FAIL roll");
  }
  static java.util.List<String> buttonTexts(Container c) {
    java.util.List<String> l = new java.util.ArrayList<>();
    for (Component k : c.getComponents()) { if (k instanceof AbstractButton && k.isShowing() && ((AbstractButton) k).getText() != null && !((AbstractButton) k).getText().isEmpty()) l.add(((AbstractButton) k).getText()); if (k instanceof Container) l.addAll(buttonTexts((Container) k)); }
    return l;
  }
  /** -DmenuDump: every menu line the player sees (text, greyed, tooltip, submenus), to <out>/menus.txt: core ModuleMenus
   *  before and after compared line for line. */
  static void menuDump(GameModule gm, String out) throws Exception {
    StringBuilder b = new StringBuilder();
    SwingUtilities.invokeAndWait(() -> {
      JMenuBar mb = gm.getPlayerWindow().getJMenuBar();
      for (int i = 0; mb != null && i < mb.getMenuCount(); i++) { JMenu mm = mb.getMenu(i); if (mm != null) dumpMenu(b, mm, ""); }
    });
    java.nio.file.Files.write(new File(out, "menus.txt").toPath(), b.toString().getBytes("UTF-8"));
  }
  static void dumpMenu(StringBuilder b, JMenu m, String ind) {
    // a menu's listeners run as if it opened (Tools hides Vassal's entries then)
    for (javax.swing.event.MenuListener l : m.getMenuListeners()) l.menuSelected(new javax.swing.event.MenuEvent(m));
    b.append(ind).append(m.getText()).append(" ›\n");
    for (Component c : m.getMenuComponents()) {
      if (!c.isVisible()) continue;
      if (c instanceof JSeparator) { b.append(ind).append("  ----\n"); continue; }
      if (c instanceof JMenu) { dumpMenu(b, (JMenu) c, ind + "  "); continue; }
      if (c instanceof JMenuItem) { JMenuItem it = (JMenuItem) c; b.append(ind).append("  ").append(it.getText()).append(it.isEnabled() ? "" : " (greyed)").append(it.getToolTipText() == null ? "" : "  [tip: " + it.getToolTipText().replaceAll("<[^>]+>", "").replaceAll("\\s+", " ").trim() + "]").append("\n"); }
    }
  }
  /** -DfixedCheck: fixed buttons (core FixedButtons, v0.173.0): FixedButtons.moved over every browser tour and the
   *  battle's set-out tour, page by page; then a played game, where no answer may move while one dialogue lasts. */
  static void fixedCheck(GameModule gm, CCSBUEModule m, String out) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method ss = CCSBUEModule.class.getDeclaredMethod("showStart"); ss.setAccessible(true); ss.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(1500); idle();
    ccsbue.ui.ScenarioBrowser sb = (ccsbue.ui.ScenarioBrowser) find(gm.getPlayerWindow(), ccsbue.ui.ScenarioBrowser.class);
    if (sb == null) { log.println("RESULT FAIL fixed: no browser"); return; }
    java.lang.reflect.Method st = ccsbue.ui.ScenarioBrowser.class.getDeclaredMethod("startTour", int.class); st.setAccessible(true);
    java.lang.reflect.Method go = ccsbue.ui.ScenarioBrowser.class.getDeclaredMethod("tourGo", int.class); go.setAccessible(true);
    java.lang.reflect.Method et = ccsbue.ui.ScenarioBrowser.class.getDeclaredMethod("endTour"); et.setAccessible(true);
    java.lang.reflect.Field ss = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("tourSteps"); ss.setAccessible(true);
    java.lang.reflect.Field tpf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("tourPlaces"); tpf.setAccessible(true);
    ccue.ui.FixedButtons tb = (ccue.ui.FixedButtons) tpf.get(sb);
    boolean ok = true; int pages = 0;
    for (int left = 0; left < 2; left++) for (int mode = 0; mode < 4; mode++) { final int m0 = mode, l0 = left;
      List<String> moved = new ArrayList<>(); int[] n = new int[1];
      SwingUtilities.invokeAndWait(() -> { try {
        ccsbue.ui.GamePanel.setAnswersLeft(l0 == 1);
        st.invoke(sb, m0); @SuppressWarnings("unchecked") List<?> steps = (List<?>) ss.get(sb); n[0] = steps.size();
        List<Runnable> rs = new ArrayList<>(); for (int i = 0; i < steps.size(); i++) { final int k = i; rs.add(() -> { try { go.invoke(sb, k); } catch (Exception e) { throw new RuntimeException(e); } }); }
        for (int i = steps.size() - 2; i >= 0; i--) { final int k = i; rs.add(() -> { try { go.invoke(sb, k); } catch (Exception e) { throw new RuntimeException(e); } }); }   // and back again
        moved.addAll(ccue.ui.FixedButtons.moved(tb, Math.max(400, tb.getParent().getWidth()), rs));
      } catch (Exception e) { e.printStackTrace(log); moved.add("error " + e); } });
      pages += n[0];
      if (mode == 3 && left == 0) { idle(); snap(gm, out + "/f_browser_objectives.png"); }
      log.println("FIXED browser tour " + ccsbue.ui.Tour.NAMES[mode] + (left == 1 ? " (left-handed)" : "") + ": " + n[0] + " pages, moved " + moved);
      ok &= moved.isEmpty() && n[0] > 0;
    }
    SwingUtilities.invokeAndWait(() -> { try { et.invoke(sb); ccsbue.ui.GamePanel.setAnswersLeft(false); } catch (Exception e) { e.printStackTrace(log); } }); idle();
    // the battle's own tour, set out and not started
    String code = System.getProperty("scen", "G15");
    SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        s.invoke(m, code, new TreeSet<String>()); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(800); idle();
    java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    ccsbue.ui.GamePanel gp = (ccsbue.ui.GamePanel) pf.get(m);
    java.lang.reflect.Method ts = ccsbue.ui.GamePanel.class.getDeclaredMethod("tourSteps", Game.class); ts.setAccessible(true);
    java.lang.reflect.Field tsf = ccsbue.ui.GamePanel.class.getDeclaredField("tourStep"); tsf.setAccessible(true);
    java.lang.reflect.Field ff = ccsbue.ui.GamePanel.class.getDeclaredField("fixed"); ff.setAccessible(true);
    ccue.ui.FixedButtons fb = (ccue.ui.FixedButtons) ff.get(gp);
    @SuppressWarnings("unchecked") List<String[]> gsteps = (List<String[]>) ts.invoke(gp, m.game());
    for (int left = 0; left < 2; left++) { final int l0 = left;
      List<String> moved = new ArrayList<>();
      SwingUtilities.invokeAndWait(() -> { try {
        ccsbue.ui.GamePanel.setAnswersLeft(l0 == 1);
        List<Runnable> rs = new ArrayList<>();
        for (int i = 0; i < gsteps.size(); i++) { final int k = i; rs.add(() -> { try { tsf.setInt(gp, k); } catch (Exception e) { } gp.refresh(); }); }
        for (int i = gsteps.size() - 2; i >= 0; i--) { final int k = i; rs.add(() -> { try { tsf.setInt(gp, k); } catch (Exception e) { } gp.refresh(); }); }
        moved.addAll(ccue.ui.FixedButtons.moved(fb, Math.max(400, fb.getParent().getWidth()), rs));
      } catch (Exception e) { e.printStackTrace(log); moved.add("error " + e); } });
      log.println("FIXED battle tour" + (left == 1 ? " (left-handed)" : "") + ": " + gsteps.size() + " pages, places " + fb.places().keySet() + ", moved " + moved);
      ok &= moved.isEmpty() && gsteps.size() > 1;
    }
    SwingUtilities.invokeAndWait(() -> { ccsbue.ui.GamePanel.setAnswersLeft(false); try { tsf.setInt(gp, 0); } catch (Exception e) { } gp.refresh(); }); idle(); Thread.sleep(400);
    snap(gm, out + "/f_tour_first.png");
    SwingUtilities.invokeAndWait(() -> { try { tsf.setInt(gp, gsteps.size() - 1); } catch (Exception e) { } gp.refresh(); }); idle(); Thread.sleep(400);
    snap(gm, out + "/f_tour_last.png");
    String[] lastPage = new String[1]; SwingUtilities.invokeAndWait(() -> { StringBuilder b = new StringBuilder(); for (Component c : fb.getComponents()) if (c instanceof JButton) b.append('[').append(ccue.ui.PromptKit.text((JButton) c)).append(c.isEnabled() ? "" : " greyed").append(']'); lastPage[0] = b.toString(); });
    log.println("FIXED tour last page: " + lastPage[0]);
    ok &= lastPage[0].contains("greyed");
    // a played game: within one dialogue (the same name) no place may move
    SwingUtilities.invokeAndWait(() -> { try { tsf.setInt(gp, -1); } catch (Exception e) { } m.startGame(); });
    idle(); Thread.sleep(800); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    int steps = 0, kept = 0, moves = 0, relaid = 0; String lastName = null; java.util.Map<String, Rectangle> lastPlaces = null; String lastKind = null; List<String> bad = new ArrayList<>();
    for (int i = 0; i < Integer.getInteger("fixedSteps", 400) && m.game().phase() != Game.Phase.OVER; i++) {
      Object[] snapNow = new Object[3];
      SwingUtilities.invokeAndWait(gp::refresh);   // let the relayout the refresh queued finish before measuring (one-off 16 px 'moves' were harness timing)
      SwingUtilities.invokeAndWait(() -> { java.awt.Container top = SwingUtilities.getRootPane(fb); if (top != null) top.validate(); fb.setSize(Math.max(400, fb.getParent().getWidth()), Math.max(40, fb.getPreferredSize().height)); fb.doLayout();
        snapNow[0] = fb.dialogue(); snapNow[1] = fb.places(); Decision d = m.game().decision(); snapNow[2] = d == null ? "none" : d.kind + ":" + d.side; });
      String name = (String) snapNow[0]; @SuppressWarnings("unchecked") java.util.Map<String, Rectangle> pl = (java.util.Map<String, Rectangle>) snapNow[1];
      if (name != null && name.equals(lastName) && lastPlaces != null) {
        for (java.util.Map.Entry<String, Rectangle> e : pl.entrySet()) { Rectangle was = lastPlaces.get(e.getKey());
          if (was != null && (was.x != e.getValue().x || was.width != e.getValue().width)) { moves++; if (bad.size() < 5) bad.add(name + " " + e.getKey() + " " + was.x + "->" + e.getValue().x); } }
        kept++;
      } else if (snapNow[2].equals(lastKind)) { relaid++; if (relaid <= 8 && lastPlaces != null) log.println("FIXED relaid " + snapNow[2] + ": " + lastPlaces.keySet() + " -> " + pl.keySet()); }
      lastName = name; lastPlaces = pl; lastKind = (String) snapNow[2]; steps++;
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { } });
      if (i % 40 == 0) idle();
    }
    log.println("FIXED game: " + steps + " steps, " + kept + " in the same dialogue as the step before, " + moves + " moves " + bad + ", laid out afresh within one kind " + relaid + " times");
    ok &= moves == 0;
    List<String> drift = ccue.ui.FixedButtons.drift();
    log.println("FIXED drift (core watch): " + drift.size() + (drift.isEmpty() ? "" : " " + drift.subList(0, Math.min(5, drift.size()))));
    ok &= drift.isEmpty();
    if (Boolean.getBoolean("overCheck")) {   // play on to the end: the game-over window's Log result button and lead-in (core v0.177.0)
      for (int i = 0; i < 20000 && m.game().phase() != Game.Phase.OVER; i++) SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { } });
      for (int i = 0; i < 40; i++) { idle(); Thread.sleep(500); if (findButton("Log result") != null) break; }
      JButton lr = findButton("Log result");
      String lead = "";
      if (lr != null) { Window w = SwingUtilities.getWindowAncestor(lr); StringBuilder sb2 = new StringBuilder(); texts(w, sb2); lead = sb2.toString(); BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB); SwingUtilities.invokeAndWait(() -> { Graphics2D g2 = im.createGraphics(); w.paint(g2); g2.dispose(); }); javax.imageio.ImageIO.write(im, "png", new File(out + "/f_over.png")); }
      log.println("OVER phase " + m.game().phase() + " | Log result " + (lr == null ? "none" : (lr.isEnabled() ? "on" : "greyed") + " tip " + lr.getToolTipText()) + " | " + lead.replaceAll("\\s+", " "));
      ok &= lr != null;
    }
    log.println(ok ? "RESULT OK fixed (" + pages + " browser tour pages)" : "RESULT FAIL fixed");
  }
  /** -DmapCheck: the browser's map switches (core MapButtons) and the Game pieces list (core PiecesList). */
  static void mapCheck(GameModule gm, String out) throws Exception {
    ccsbue.ui.ScenarioBrowser sb = (ccsbue.ui.ScenarioBrowser) find(gm.getPlayerWindow(), ccsbue.ui.ScenarioBrowser.class);
    if (sb == null) { log.println("RESULT FAIL map: no browser"); return; }
    java.lang.reflect.Field hf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("mapHost"); hf.setAccessible(true);
    ccue.ui.MapButtons.Host h = (ccue.ui.MapButtons.Host) hf.get(sb);
    String[] names = { "SWAP", "VIEW", "TILT", "TERRAIN_ONLY", "LIST" }; StringBuilder res = new StringBuilder(); boolean ok = true;
    for (String nm : names) {
      ccue.ui.MapButtons.Kind k = ccue.ui.MapButtons.Kind.valueOf(nm);
      boolean en = h.enabled(k); ok &= en;
      SwingUtilities.invokeAndWait(() -> h.press(k)); idle(); Thread.sleep(900); idle();
      snap(gm, out + "/m_" + nm.toLowerCase() + ".png");
      res.append(nm).append(en ? " on " : " OFF ");
      if (!nm.equals("LIST")) { SwingUtilities.invokeAndWait(() -> h.press(k)); idle(); }
    }
    java.lang.reflect.Field pf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("pieces"); pf.setAccessible(true);
    ccue.ui.PiecesList pl = (ccue.ui.PiecesList) pf.get(sb);
    int entries = 0; for (ccue.ui.PiecesList.Group gr : pl.groups) entries += gr.entries.size();
    java.lang.reflect.Method tx = Class.forName("ccsbue.ui.ScenarioPieces").getDeclaredMethod("text", Game.class); tx.setAccessible(true);
    java.lang.reflect.Field sf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("selected"); sf.setAccessible(true);
    Scenario sel = (Scenario) sf.get(sb);
    String text = (String) tx.invoke(null, new Game(Scenario.parse(sel.source)));
    log.println("MAP " + res + "| list groups " + pl.groups.size() + " entries " + entries + " save enabled " + h.enabled(ccue.ui.MapButtons.Kind.SAVE_LIST));
    log.println("MAP text:\n" + text);
    SwingUtilities.invokeAndWait(() -> h.press(ccue.ui.MapButtons.Kind.LIST)); idle();
    SwingUtilities.invokeAndWait(() -> h.press(ccue.ui.MapButtons.Kind.WINDOW)); idle(); Thread.sleep(1200); idle();
    boolean win = ccue.ui.BattlefieldWindow.isOpen();
    if (win) { BufferedImage im = new BufferedImage(1200, 800, BufferedImage.TYPE_INT_RGB); SwingUtilities.invokeAndWait(() -> { JFrame f = ccue.ui.BattlefieldWindow.frame(); f.setSize(1200, 800); f.validate(); f.paint(im.getGraphics()); }); javax.imageio.ImageIO.write(im, "png", new File(out + "/m_window.png")); }
    SwingUtilities.invokeAndWait(() -> h.press(ccue.ui.MapButtons.Kind.WINDOW)); idle();
    log.println("MAP window opened " + win + " closed " + !ccue.ui.BattlefieldWindow.isOpen());
    log.println(ok && entries > 3 && text.contains(sel.code) && win && !ccue.ui.BattlefieldWindow.isOpen() ? "RESULT OK map" : "RESULT FAIL map");
    toursCheck(gm, sb, out);
    sheetCheck(gm, sb, h, out);
  }
  /** The GMT view (core SheetMap): the sheet shown, tilt greyed, the hover card over a unit on it, a tour step lit on it. */
  static void sheetCheck(GameModule gm, ccsbue.ui.ScenarioBrowser sb, ccue.ui.MapButtons.Host h, String out) throws Exception {
    SwingUtilities.invokeAndWait(() -> h.press(ccue.ui.MapButtons.Kind.VIEW)); idle(); Thread.sleep(900); idle();
    boolean shown = h.sheetShown(), tiltOff = !h.enabled(ccue.ui.MapButtons.Kind.TILT);
    String tip = h.tip(ccue.ui.MapButtons.Kind.VIEW);
    snap(gm, out + "/s_sheet.png");
    java.lang.reflect.Field pv = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("preview"); pv.setAccessible(true);
    Object fi = pv.get(sb); Class<?> fc = fi.getClass();
    java.lang.reflect.Field prf = fc.getDeclaredField("probe"); prf.setAccessible(true);
    ccsbue.ui.BoardCanvas probe = (ccsbue.ui.BoardCanvas) prf.get(fi);
    java.lang.reflect.Method ti = fc.getDeclaredMethod("toImage", int.class, int.class); ti.setAccessible(true);
    JComponent pane = (JComponent) fi; int units = 0; Board.Hex first = null; Point at = null;
    java.lang.reflect.Field sf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("selected"); sf.setAccessible(true);
    Game g = new Game(Scenario.parse(((Scenario) sf.get(sb)).source));
    java.util.Set<Board.Hex> seen = new java.util.HashSet<>();
    for (int y = 10; y < pane.getHeight() - 10; y += 5) for (int x = 10; x < pane.getWidth() - 50; x += 5) {
      Point ip = (Point) ti.invoke(fi, x, y); Board.Hex hx = probe == null ? null : probe.previewHexAt(ip);
      if (hx != null && g.unitAt(hx) != null && seen.add(hx)) { units++; if (first == null) { first = hx; at = new Point(x, y); } }
    }
    int want = 0; for (Piece p : g.pieces()) if (!p.isLeader() && p.hex != null && g.board.onBoard(p.hex)) want++;
    boolean card = false;
    if (at != null) { final Point fh = at;
      java.lang.reflect.Method pa = fc.getDeclaredMethod("probeAt", Point.class); pa.setAccessible(true);
      java.lang.reflect.Method sc = fc.getDeclaredMethod("showCard"); sc.setAccessible(true);
      java.lang.reflect.Field lm = fc.getDeclaredField("lastMouse"); lm.setAccessible(true);
      java.lang.reflect.Field mk = ccue.ui.Magnifier.class.getDeclaredField("key"); mk.setAccessible(true);
      SwingUtilities.invokeAndWait(() -> { try { lm.set(fi, fh); pa.invoke(fi, fh); sc.invoke(fi); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(400); card = mk.get(null) != null;
      BufferedImage shot = new java.awt.Robot().createScreenCapture(new Rectangle(0, 0, 1440, 810)); javax.imageio.ImageIO.write(shot, "png", new File(out + "/s_hover.png"));
      SwingUtilities.invokeAndWait(ccue.ui.Magnifier::hide);
    }
    java.lang.reflect.Method st = ccsbue.ui.ScenarioBrowser.class.getDeclaredMethod("startTour", int.class); st.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { st.invoke(sb, 0); } catch (Exception e) { e.printStackTrace(log); } }); idle(); Thread.sleep(600);
    snap(gm, out + "/s_tour.png");
    java.lang.reflect.Method et = ccsbue.ui.ScenarioBrowser.class.getDeclaredMethod("endTour"); et.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { et.invoke(sb); } catch (Exception e) { e.printStackTrace(log); } }); idle();
    SwingUtilities.invokeAndWait(() -> h.press(ccue.ui.MapButtons.Kind.VIEW)); idle();
    log.println("SHEET shown " + shown + " tilt greyed " + tiltOff + " tip " + tip + " | units found under the pointer " + units + "/" + want + " card " + card + " | back " + !h.sheetShown());
    log.println(shown && tiltOff && units == want && card && !h.sheetShown() ? "RESULT OK sheet" : "RESULT FAIL sheet");
  }
  /** The browser's hover cards on the preview, its four map tours (lit hexes, card, text), and the sharp player aids. */
  static void toursCheck(GameModule gm, ccsbue.ui.ScenarioBrowser sb, String out) throws Exception {
    java.lang.reflect.Field pv = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("preview"); pv.setAccessible(true);
    Object fi = pv.get(sb); Class<?> fc = fi.getClass();
    java.lang.reflect.Field prf = fc.getDeclaredField("probe"); prf.setAccessible(true);
    ccsbue.ui.BoardCanvas probe = (ccsbue.ui.BoardCanvas) prf.get(fi);
    // hover: find a pane point over a unit (the picture's point mapped back), move there, show the card
    boolean card = false;
    if (probe != null) {
      java.lang.reflect.Method ti = fc.getDeclaredMethod("toImage", int.class, int.class); ti.setAccessible(true);
      java.lang.reflect.Method pa = fc.getDeclaredMethod("probeAt", Point.class); pa.setAccessible(true);
      java.lang.reflect.Method sc = fc.getDeclaredMethod("showCard"); sc.setAccessible(true);
      java.lang.reflect.Field lm = fc.getDeclaredField("lastMouse"); lm.setAccessible(true);
      java.lang.reflect.Field hh = fc.getDeclaredField("hoverHex"); hh.setAccessible(true);
      java.lang.reflect.Field mk = ccue.ui.Magnifier.class.getDeclaredField("key"); mk.setAccessible(true);
      JComponent pane = (JComponent) fi; Point hit = null;
      for (int y = 20; y < pane.getHeight() - 20 && hit == null; y += 6) for (int x = 20; x < pane.getWidth() - 60 && hit == null; x += 6) {
        Point ip = (Point) ti.invoke(fi, x, y); Board.Hex h = probe.previewHexAt(ip);
        if (h != null && probe.previewCard(h) instanceof JComponent && !(probe.previewCard(h) instanceof JLabel)) hit = new Point(x, y);
      }
      if (hit != null) { final Point fh = hit;
        SwingUtilities.invokeAndWait(() -> { try { lm.set(fi, fh); pa.invoke(fi, fh); sc.invoke(fi); } catch (Exception e) { e.printStackTrace(log); } });
        Thread.sleep(400); card = mk.get(null) != null;
        log.println("TOURS hover at " + hit + " hex " + hh.get(fi) + " card shown " + card);
        BufferedImage shot = new java.awt.Robot().createScreenCapture(new Rectangle(0, 0, 1440, 810)); javax.imageio.ImageIO.write(shot, "png", new File(out + "/t_hover.png"));
        SwingUtilities.invokeAndWait(ccue.ui.Magnifier::hide);
      } else log.println("TOURS hover: no unit found on the preview");
    }
    java.lang.reflect.Method st = ccsbue.ui.ScenarioBrowser.class.getDeclaredMethod("startTour", int.class); st.setAccessible(true);
    java.lang.reflect.Method go = ccsbue.ui.ScenarioBrowser.class.getDeclaredMethod("tourGo", int.class); go.setAccessible(true);
    java.lang.reflect.Field ss = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("tourSteps"); ss.setAccessible(true);
    boolean tours = true;
    for (int mode = 0; mode < 4; mode++) { final int m0 = mode;
      SwingUtilities.invokeAndWait(() -> { try { st.invoke(sb, m0); } catch (Exception e) { e.printStackTrace(log); } }); idle(); Thread.sleep(500);
      @SuppressWarnings("unchecked") List<ccsbue.ui.Tour.Step> steps = (List<ccsbue.ui.Tour.Step>) ss.get(sb);
      int lit = steps.isEmpty() ? 0 : steps.get(0).lit.size();
      snap(gm, out + "/t_" + ccsbue.ui.Tour.NAMES[mode] + "_1.png");
      if (steps.size() > 1) { SwingUtilities.invokeAndWait(() -> { try { go.invoke(sb, 1); } catch (Exception e) { e.printStackTrace(log); } }); idle(); Thread.sleep(300); snap(gm, out + "/t_" + ccsbue.ui.Tour.NAMES[mode] + "_2.png"); }
      log.println("TOURS " + ccsbue.ui.Tour.NAMES[mode] + ": " + steps.size() + " steps, first lights " + lit + " | " + (steps.isEmpty() ? "" : steps.get(0).text.replaceAll("<[^>]+>", "")));
      tours &= !steps.isEmpty() && (mode == 3 || lit > 0);
    }
    java.lang.reflect.Method et = ccsbue.ui.ScenarioBrowser.class.getDeclaredMethod("endTour"); et.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { et.invoke(sb); } catch (Exception e) { e.printStackTrace(log); } }); idle();
    // the player aids: the sharp sheets in the viewer
    SwingUtilities.invokeAndWait(() -> ccsbue.ui.PlayerAids.show(gm.getPlayerWindow())); Thread.sleep(1500);
    java.awt.Dimension d = ccsbue.ui.Art.size("ChartUnit1.jpg");
    BufferedImage shot = new java.awt.Robot().createScreenCapture(new Rectangle(0, 0, 1440, 1000)); javax.imageio.ImageIO.write(shot, "png", new File(out + "/t_aids.png"));
    log.println("TOURS aids sheet " + d);
    JMenuBar mb = gm.getPlayerWindow().getJMenuBar(); String win = "";
    for (int i = 0; mb != null && i < mb.getMenuCount(); i++) { JMenu mm = mb.getMenu(i); if (mm != null && mm.getText().startsWith("Window")) { mm.getPopupMenu(); for (Component c : mm.getMenuComponents()) if (c instanceof JMenuItem) { win += ((JMenuItem) c).getText() + (((JMenuItem) c).isEnabled() ? "" : "(off)") + "; "; } } }
    log.println("TOURS window menu: " + win);
    log.println(card && tours && d != null && d.width == 3300 ? "RESULT OK tours" : "RESULT FAIL tours");
  }
  static void tourCheck(GameModule gm, CCSBUEModule m, String out) throws Exception {
    java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    ccsbue.ui.GamePanel gp = (ccsbue.ui.GamePanel) pf.get(m);
    ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.ANIMATION, true);
    java.lang.reflect.Method ts = ccsbue.ui.GamePanel.class.getDeclaredMethod("tourSteps", Game.class); ts.setAccessible(true);
    java.lang.reflect.Field st = ccsbue.ui.GamePanel.class.getDeclaredField("tourStep"); st.setAccessible(true);
    java.lang.reflect.Field ph = ccsbue.ui.GamePanel.class.getDeclaredField("tourPhases"); ph.setAccessible(true);
    ccue.ui.TourPhases tp = (ccue.ui.TourPhases) ph.get(gp);
    @SuppressWarnings("unchecked") java.util.List<String[]> steps = (java.util.List<String[]>) ts.invoke(gp, m.game());
    int river = -1; for (int i = 0; i < steps.size(); i++) if (java.util.Arrays.asList(steps.get(i)[0].split("\\s+")).contains("RIVER")) { river = i; break; }
    if (river < 0) { log.println("RESULT FAIL tour: no river step"); return; }
    final int ri = river; tp.clock = 1000L;
    SwingUtilities.invokeAndWait(() -> { try { st.setInt(gp, ri); } catch (Exception e) { } gp.refresh(); });
    idle(); Thread.sleep(300);
    int[] n1 = new int[1], ph1 = new int[1]; SwingUtilities.invokeAndWait(() -> { n1[0] = gp.tourHexes().size(); ph1[0] = gp.tourPhase(); });
    snap(gm, out + "/t1_river.png");
    tp.clock = 1000L + ccue.ui.TourPhases.PHASE1_MS + 10; SwingUtilities.invokeAndWait(tp::toPhase2);
    tp.clock = tp.clock + 200;   // part-way through the flash and the second line's rise
    int[] n2 = new int[1], ph2 = new int[1]; double[] pu = new double[1]; SwingUtilities.invokeAndWait(() -> { gp.repaint(); n2[0] = gp.tourHexes().size(); ph2[0] = gp.tourPhase(); pu[0] = gp.tourPulse(); });
    idle(); Thread.sleep(200); snap(gm, out + "/t2_crossings.png");
    log.println("TOUR river step " + (ri + 1) + " phase " + ph1[0] + " hexes " + n1[0] + " -> phase " + ph2[0] + " hexes " + n2[0] + " pulse " + String.format("%.2f", pu[0]));
    log.println(ph1[0] == 1 && ph2[0] == 2 && n2[0] > n1[0] && pu[0] > 0 ? "RESULT OK tour" : "RESULT FAIL tour");
  }
  /** -DskipCheck: reactions follow Memoir '44's pattern (core v0.202.2, "Reactions: asked only when there is a real choice"):
   *  with "Only ask when I hold a reaction card" on, a pause with a card in hand is asked (with the setting's tick, no skip
   *  buttons) and one without is passed at once; with it off (second half of the game), every pause is asked. */
  static void skipCheck(GameModule gm, CCSBUEModule m, String out) throws Exception {
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue("SecretName", "skip"); GameModule.getGameModule().setUserId("skip"); });
    SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); Thread.sleep(800); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    java.lang.reflect.Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    ccsbue.ui.GamePanel gp = (ccsbue.ui.GamePanel) pf.get(m);
    java.lang.reflect.Method rp0 = ccsbue.ui.GamePanel.class.getDeclaredMethod("reactionPause", Game.class, ccsbue.engine.Decision.class); rp0.setAccessible(true);
    String tickLbl = ccsbue.ui.I18n.t("ui.opt.REACT_ONLY_HOLDING");
    SwingUtilities.invokeAndWait(() -> ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.REACT_ONLY_HOLDING, true));
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    int asked = 0, passed = 0, askedOff = 0, bad = 0, activeSide = 0; boolean shot = false, on = true;
    for (int i = 0; i < 6000 && m.game().phase() != Game.Phase.OVER; i++) {
      if (on && passed >= 40 && asked >= 3) { on = false; SwingUtilities.invokeAndWait(() -> ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.REACT_ONLY_HOLDING, false)); idle(); Thread.sleep(300); idle(); continue; }   // (let a pass already under way finish)
      Game g = m.game(); ccsbue.engine.Decision d = g.decision();
      if (d != null && (Boolean) rp0.invoke(null, g, d)) {
        boolean holds = false; for (String o : d.options) if (!"STAND".equals(o)) holds = true;
        if (d.side == g.active()) activeSide++;
        int before = g.historySize();
        SwingUtilities.invokeAndWait(gp::refresh); idle(); Thread.sleep(150); idle();
        boolean moved = m.game().historySize() != before;
        boolean[] tick = new boolean[1], skipBtn = new boolean[1];
        SwingUtilities.invokeAndWait(() -> { for (Component c : findAll(gm.getPlayerWindow().getContentPane(), JComponent.class)) { if (!c.isShowing()) continue;
          if (c instanceof JCheckBox && tickLbl.equals(((JCheckBox) c).getText())) tick[0] = true;
          if (c instanceof JButton && ((JButton) c).getText() != null && ((JButton) c).getText().toLowerCase().contains("skip")) skipBtn[0] = true; } });
        if (!on) { askedOff++; if (moved || !tick[0] || skipBtn[0]) { bad++; log.println("REACT BAD (off) " + d.kind + " " + d.options + " moved " + moved + " tick " + tick[0] + " skip " + skipBtn[0]); } }
        else if (holds) { asked++; if (moved || !tick[0] || skipBtn[0]) { bad++; log.println("REACT BAD held " + d.kind + " " + d.options + " moved " + moved + " tick " + tick[0] + " skip " + skipBtn[0]); }
          if (!shot && !moved) { snap(gm, out + "/react_held.png"); shot = true; } }
        else { passed++; if (!moved) { bad++; log.println("REACT BAD not passed " + d.kind + " " + d.options); } }
        if (moved) continue;
      }
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); if (act == null) return; try { m.act(act); } catch (IllegalArgumentException e) { } });
    }
    SwingUtilities.invokeAndWait(() -> ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.REACT_ONLY_HOLDING, false));   // (the saved default again)
    log.println("REACT on: asked with a card " + asked + ", passed without " + passed + "; off: asked " + askedOff + "; attacker's own answers " + activeSide + "; wrong " + bad + ", phase " + m.game().phase());
    log.println(bad == 0 && asked > 0 && passed > 0 && askedOff > 0 ? "RESULT OK skip" : "RESULT FAIL skip");
  }
  /** -DdicePress: dice on the battlefield take a press only on a die or the caption (core v0.202.0, DiceLanding.pressed):
   *  every point inside the dice's outer box but off them, units included, goes to the board. */
  static void dicePress(GameModule gm, CCSBUEModule m, String out) throws Exception {
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue("SecretName", "dice"); GameModule.getGameModule().setUserId("dice"); });
    SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); Thread.sleep(800); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.DICE_ON_BOARD, true); ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.ANIMATION, false);
    ccsbue.ui.BoardCanvas bc = (ccsbue.ui.BoardCanvas) find(gm.getPlayerWindow(), ccsbue.ui.BoardCanvas.class);
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    int rolls = 0, gap = 0, onUnit = 0, bad = 0, lastRolls = 0; boolean shot = false;
    for (int i = 0; i < 6000 && m.game().phase() != Game.Phase.OVER && (onUnit == 0 || rolls < 20); i++) {
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); if (act == null) return; try { m.act(act); } catch (IllegalArgumentException e) { } });
      if (m.game().rolls.size() == lastRolls) continue;
      lastRolls = m.game().rolls.size();
      idle(); Thread.sleep(120);
      int[][] res = new int[1][];
      SwingUtilities.invokeAndWait(() -> { bc.paintImmediately(0, 0, bc.getWidth(), bc.getHeight()); res[0] = ccsbue.ui.DicePressProbe.probe(bc, m.game()); });
      if (res[0] == null) continue;
      rolls++; gap += res[0][1]; onUnit += res[0][2]; bad += res[0][3];
      if (!shot && res[0][2] > 0) { snap(gm, out + "/dice_press.png"); shot = true; }
    }
    log.println("DICEPRESS rolls " + rolls + ", points off the dice in their box " + gap + ", of them on units " + onUnit + ", wrong " + bad);
    log.println(rolls > 0 && gap > 0 && onUnit > 0 && bad == 0 ? "RESULT OK dicePress" : "RESULT FAIL dicePress");
  }
  /** -DdiceFlight (core DiceFlight, v0.245.0): a throw painted once is in the air and its repaint timer runs; with the dice
   *  then no longer drawn on the battlefield (as when light graphics come on in mid-throw), "in the air" ends by itself at
   *  the landing time and the timer stops, with no more dice painted. */
  static void diceFlight(GameModule gm, CCSBUEModule m, String out) throws Exception {
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue("SecretName", "dice"); GameModule.getGameModule().setUserId("dice"); });
    SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); Thread.sleep(800); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    ccsbue.ui.BoardCanvas bc = (ccsbue.ui.BoardCanvas) find(gm.getPlayerWindow(), ccsbue.ui.BoardCanvas.class);
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    int tries = 0, ok = 0, bad = 0, lastRolls = 0;
    for (int i = 0; i < 6000 && m.game().phase() != Game.Phase.OVER && tries < 5; i++) {
      ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.DICE_ON_BOARD, true); ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.ANIMATION, true);
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); if (act == null) return; try { m.act(act); } catch (IllegalArgumentException e) { } });
      if (m.game().rolls.size() == lastRolls) continue;
      lastRolls = m.game().rolls.size();
      int[][] a = new int[1][];
      SwingUtilities.invokeAndWait(() -> { bc.paintImmediately(0, 0, bc.getWidth(), bc.getHeight()); a[0] = ccsbue.ui.DiceFlightProbe.probe(bc); });
      if (a[0][0] == 0) continue;   // not thrown with animation (a roll of the same step, or no dice drawn)
      tries++;
      ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.DICE_ON_BOARD, false);   // the dice stop being drawn in mid-throw
      boolean down = false; long t0 = System.currentTimeMillis();
      while (System.currentTimeMillis() - t0 < 8000) { Thread.sleep(100); int[][] b = new int[1][]; SwingUtilities.invokeAndWait(() -> b[0] = ccsbue.ui.DiceFlightProbe.probe(bc)); if (b[0][0] == 0 && b[0][1] == 0) { down = true; break; } }
      log.println("DICEFLIGHT throw " + tries + ": in the air " + a[0][0] + ", timer " + a[0][1] + " -> down and stopped " + down + " after " + (System.currentTimeMillis() - t0) + " ms");
      if (down && a[0][1] == 1) ok++; else bad++;
      idle();
    }
    log.println(tries > 0 && bad == 0 ? "RESULT OK diceFlight " + ok : "RESULT FAIL diceFlight " + ok + "/" + tries);
  }
  /** -DlandCheck: a played card lands at the new size (core v0.204.0: 7.56 hex radii, never under 284 px) and every card
   *  is cleared when the turn ends. */
  /** The Classic Vassal look (ccsbue.vassal.ClassicToolbar): the look switched on as the Quick setup's classic answer does,
   *  a battle started; its toolbar, the card manifest, Card counts and a roll under the rules. RESULT CLASSIC OK|FAIL. */
  static void collect(Container c, List<Component> out) { for (Component k : c.getComponents()) { out.add(k); if (k instanceof Container) collect((Container) k, out); } }
  static void classicShot(GameModule gm, CCSBUEModule m, String out) throws Exception {
    { // the settings list this opening (decided as the module opened): every tab's labels, the classic few when the look was saved before
      java.lang.reflect.Field cpf = CCSBUEModule.class.getDeclaredField("look"); cpf.setAccessible(true);
      int[] total = new int[1]; List<String> shown = new ArrayList<>();
      SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Field otf = VASSAL.preferences.PrefsEditor.class.getDeclaredField("optionsTab"); otf.setAccessible(true);
        JTabbedPane tabs = (JTabbedPane) otf.get(gm.getPrefs().getEditor());
        for (int i = 0; i < tabs.getTabCount(); i++) if (tabs.getTitleAt(i).startsWith("Game")) {
          List<Component> all = new ArrayList<>(); collect((Container) tabs.getComponentAt(i), all);
          for (Component x : all) if (x instanceof JLabel && ((JLabel) x).getText() != null && !((JLabel) x).getText().trim().isEmpty()) { total[0]++; shown.add(tabs.getTitleAt(i) + ": " + ((JLabel) x).getText().trim()); }
            else if (x instanceof JCheckBox && ((JCheckBox) x).getText() != null && !((JCheckBox) x).getText().isEmpty()) { total[0]++; shown.add(tabs.getTitleAt(i) + ": " + ((JCheckBox) x).getText().trim()); }
        }
      } catch (Exception e) { e.printStackTrace(log); } });
      log.println("CLASSIC settings this opening: classic " + ((ccue.vassal.ClassicLook) cpf.get(m)).classicSettings() + ", " + total[0] + " shown" + (total[0] < 40 ? " " + shown : ""));
    }
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method lf = CCSBUEModule.class.getDeclaredMethod("lookFromQuickSetup", boolean.class); lf.setAccessible(true); lf.invoke(m, true); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(500); idle();
    SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); Thread.sleep(800); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
    idle(); Thread.sleep(800); idle();
    int[] n = new int[3]; List<String> tips = new ArrayList<>();
    SwingUtilities.invokeAndWait(() -> { try {
      Class<?> ct = Class.forName("ccsbue.vassal.ClassicToolbar"); java.lang.reflect.Field mf = ct.getDeclaredField("made"); mf.setAccessible(true);
      List<?> made = (List<?>) mf.get(null); n[0] = made.size();
      for (Object o : made) if (o instanceof JButton) { JButton b = (JButton) o; if (b.isShowing()) n[1]++; if (b.getIcon() != null) n[2]++; tips.add(b.getToolTipText()); }
    } catch (Exception e) { e.printStackTrace(log); } });
    log.println("CLASSIC toolbar parts " + n[0] + " buttons showing " + n[1] + " with their icons " + n[2] + ": " + tips);
    boolean aidsHidden = true; for (Component c : gm.getToolBar().getComponents()) if (c instanceof JButton && c.isShowing() && ccsbue.ui.I18n.t("ui.panel.playerAids").equals(((JButton) c).getText())) aidsHidden = false;
    log.println("CLASSIC Player Aids button hidden: " + aidsHidden);
    snap(gm, out + "/classic_battlefield.png");
    ccsbue.ui.GamePanel gp = (ccsbue.ui.GamePanel) find(gm.getPlayerWindow(), ccsbue.ui.GamePanel.class);
    int[] steps = new int[2];
    SwingUtilities.invokeAndWait(() -> { gp.classicManifest(); steps[0] = m.game().historySize(); gp.classicRoll(3); steps[1] = m.game().historySize(); gp.classicCounts(); });
    log.println("CLASSIC roll under the rules: steps " + steps[0] + "->" + steps[1] + " canRoll " + gp.classicCanRoll() + " | counts " + ccsbue.ui.CardManifest.counts(m.game()));
    Thread.sleep(1500); idle();
    int[] rows = new int[1];
    SwingUtilities.invokeAndWait(() -> { for (Window tw : Window.getWindows()) if (tw instanceof RootPaneContainer && tw.isVisible() && "ccue.cardManifest".equals(tw.getName())) {   // a window of its own since core v0.214.0
      JTree t = (JTree) findIn(((RootPaneContainer) tw).getContentPane(), JTree.class);
      if (t != null) { for (int i = 0; i < t.getRowCount() && i < 12; i++) t.expandRow(i); rows[0] = t.getRowCount(); List<String> rs = new ArrayList<>(); for (int i = 0; i < Math.min(14, t.getRowCount()); i++) rs.add(String.valueOf(t.getPathForRow(i).getLastPathComponent())); log.println("CLASSIC manifest first rows " + rs); }
      try { BufferedImage im = new BufferedImage(tw.getWidth(), tw.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); ((RootPaneContainer) tw).getRootPane().paint(g2); g2.dispose(); ImageIO.write(im, "png", new File(out + "/classic_manifest.png")); } catch (Exception e) { e.printStackTrace(log); }
    } });
    log.println("CLASSIC manifest rows " + rows[0]);
    // the card table's own manifest button (core v0.214.0): showing, and it closes and opens the same window
    boolean[] btn = new boolean[3];
    SwingUtilities.invokeAndWait(() -> {
      JComponent b = gp.manifestButton(); btn[0] = b.isShowing();
      ((AbstractButton) b).doClick(); btn[1] = !ccue.ui.CardManifest.isOpen("ccsbue/cardManifest");
      ((AbstractButton) b).doClick(); btn[2] = ccue.ui.CardManifest.isOpen("ccsbue/cardManifest");
      try { java.awt.Component tb = gp.cardTable(); BufferedImage im = new BufferedImage(tb.getWidth() * 2, tb.getHeight() * 2, BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); g2.scale(2, 2); tb.paint(g2); g2.dispose(); ImageIO.write(im, "png", new File(out + "/card_table_button.png")); } catch (Exception e) { e.printStackTrace(log); }
    });
    log.println("CLASSIC manifest button showing " + btn[0] + ", closes " + btn[1] + ", opens " + btn[2]);
    boolean ok = n[0] > 15 && n[1] == n[2] && n[1] >= 18 && aidsHidden && rows[0] > 10 && steps[0] == steps[1] && btn[0] && btn[1] && btn[2];
    if (!Boolean.getBoolean("classicKeep")) SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method lf = CCSBUEModule.class.getDeclaredMethod("lookFromQuickSetup", boolean.class); lf.setAccessible(true); lf.invoke(m, false); } catch (Exception e) { e.printStackTrace(log); } });   // the test home back to the Ultimate Edition look (-DclassicKeep keeps it, to check the next opening's settings)
    SwingUtilities.invokeAndWait(() -> { try { GameModule.getGameModule().getPrefs().save(); } catch (Exception e) { e.printStackTrace(log); } });
    log.println("RESULT CLASSIC " + (ok ? "OK" : "FAIL"));
  }

  static void landCheck(GameModule gm, CCSBUEModule m, String out) throws Exception {
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue("SecretName", "land"); GameModule.getGameModule().setUserId("land"); });
    SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); Thread.sleep(800); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    ccsbue.ui.BoardCanvas bc = (ccsbue.ui.BoardCanvas) find(gm.getPlayerWindow(), ccsbue.ui.BoardCanvas.class);
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    int shown = 0, cleared = 0, stuck = 0; boolean shot = false;
    for (int i = 0; i < 3000 && m.game().phase() != Game.Phase.OVER && shown < 6; i++) {
      Side act0 = m.game().active(); int turn0 = m.game().turn(); int hist0 = m.game().historySize();
      boolean played = m.game().decision() != null && m.game().decision().kind == ccsbue.engine.Decision.Kind.PLAY_CARD;
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); if (act == null) return; try { m.act(act); } catch (IllegalArgumentException e) { } });
      if (played && m.game().historySize() > hist0) {
        idle(); Thread.sleep(900); idle(); SwingUtilities.invokeAndWait(() -> bc.paintImmediately(0, 0, bc.getWidth(), bc.getHeight()));
        boolean[] on = new boolean[1]; SwingUtilities.invokeAndWait(() -> on[0] = bc.cardShowing(act0));
        if (on[0]) { shown++; if (!shot) { snap(gm, out + "/land_card.png"); shot = true; } }
      }
      if (m.game().turn() != turn0) {
        idle(); Thread.sleep(400); SwingUtilities.invokeAndWait(() -> bc.paintImmediately(0, 0, bc.getWidth(), bc.getHeight())); idle();
        boolean[] any = new boolean[1]; SwingUtilities.invokeAndWait(() -> any[0] = bc.cardShowing(Side.TOP) || bc.cardShowing(Side.BOTTOM));
        if (any[0]) { stuck++; log.println("LAND card still showing after the turn ended (turn " + m.game().turn() + ")"); } else cleared++;
      }
    }
    log.println("LAND cards shown " + shown + ", turns ended with every card cleared " + cleared + ", still showing " + stuck);
    log.println(shown > 0 && cleared > 0 && stuck == 0 ? "RESULT OK land" : "RESULT FAIL land");
  }
  static void edgeCheck(GameModule gm, CCSBUEModule m, String out) throws Exception {
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue("SecretName", "edge"); GameModule.getGameModule().setUserId("edge"); });
    SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); Thread.sleep(800); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    for (int i = 0; i < 2000 && m.game().phase() != Game.Phase.OVER && (m.game().banners(Side.TOP) < 2 || m.game().banners(Side.BOTTOM) < 3); i++)
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); if (act == null) return; try { m.act(act); } catch (IllegalArgumentException e) { } });
    idle(); Thread.sleep(2500); idle();
    ccsbue.ui.BoardCanvas bc = (ccsbue.ui.BoardCanvas) find(gm.getPlayerWindow(), ccsbue.ui.BoardCanvas.class);
    snap(gm, out + "/8_edge_banners.png"); snapBoard(gm, out + "/8z_blocks_x3.png", 3);
    int won = m.game().banners(Side.TOP) + m.game().banners(Side.BOTTOM);
    int[] n = new int[1]; SwingUtilities.invokeAndWait(() -> n[0] = bc.edgeBannerCount());
    log.println("EDGE banners won " + m.game().banners(Side.TOP) + "+" + m.game().banners(Side.BOTTOM) + " drawn " + n[0] + " phase " + m.game().phase());
    ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.TILT, true); idle(); Thread.sleep(1500); idle();
    snap(gm, out + "/8b_edge_tilted.png");
    ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.TILT, false);
    // the Pieces choices (core PieceLook, v0.130.0): Labels with the number, Labels with block icons, Figures with one shadow each
    ccsbue.ui.ViewOptions.setPieces(ccue.ui.PieceLook.Style.LABELS); idle(); Thread.sleep(800); idle(); snap(gm, out + "/9_labels.png");
    snapBoard(gm, out + "/9z_labels_x3.png", 3);
    ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.LEADER_NAME_PLATES, true); idle(); Thread.sleep(500); snapBoard(gm, out + "/9n_names_x3.png", 3);
    ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.LEADER_STANDARD, true); idle(); Thread.sleep(500); snapBoard(gm, out + "/9s_standards_x3.png", 3);
    ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.LEADER_STANDARD, false); ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.LEADER_NAME_PLATES, false);
    ccsbue.ui.ViewOptions.setPieceKey("ONE_BLOCK"); idle(); Thread.sleep(800); idle(); snap(gm, out + "/9o_one_block.png"); snapBoard(gm, out + "/9o_one_block_x3.png", 3);
    log.println("ONE BLOCK pieces " + ccsbue.ui.ViewOptions.pieces() + " oneBlock " + ccsbue.ui.ViewOptions.oneBlock());
    ccsbue.ui.ViewOptions.setPieceKey("BLOCK_ICONS"); idle(); Thread.sleep(800); idle(); snap(gm, out + "/9b_block_icons.png"); snapBoard(gm, out + "/9b_block_icons_x3.png", 3);
    log.println("BLOCK ICONS key " + ccsbue.ui.ViewOptions.pieceKeyRaw() + " icons " + ccsbue.ui.ViewOptions.blockIcons());
    ccsbue.ui.ViewOptions.setPieceKey("LABELS"); ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.STRENGTH, false); idle(); Thread.sleep(800); idle();
    snapBoard(gm, out + "/9y_labels_tick_off_x3.png", 3); ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.STRENGTH, true);
    ccsbue.ui.ViewOptions.setPieces(ccue.ui.PieceLook.Style.FIGURES); idle(); Thread.sleep(800); idle(); snap(gm, out + "/9c_figures.png");
    log.println("PIECES now " + ccsbue.ui.ViewOptions.pieces() + " hover " + ccsbue.ui.ViewOptions.hover());
    log.println("UNIT DETAILS summary " + ccue.ui.UnitDetails.summary() + " hint " + ccue.ui.UnitDetails.hint() + " full " + ccue.ui.UnitDetails.full() + " card hint " + ccue.ui.CardLanding.hint + " seen " + ccue.ui.CardLanding.hintSeen.getAsInt());
    ccsbue.ui.ViewOptions.setPieces(ccue.ui.PieceLook.Style.BLOCKS);
    // choices beside the unit and the answers on the left (core v0.140.0); the Window menu
    { boolean[] menu = new boolean[1]; SwingUtilities.invokeAndWait(() -> { JMenuBar mb = gm.getPlayerWindow().getJMenuBar(); for (int i = 0; i < mb.getMenuCount(); i++) if (mb.getMenu(i) != null && "Window".equals(mb.getMenu(i).getText())) menu[0] = true; });
      log.println("WINDOW MENU " + menu[0]); }
    ccsbue.ui.ViewOptions.set(ccsbue.ui.ViewOptions.Opt.CHOICE_BUBBLE, true); ccsbue.ui.GamePanel.setAnswersLeft(true); idle();
    java.util.Set<String> kinds = new java.util.HashSet<>(java.util.Arrays.asList("RESPOND", "IGNORE_FLAGS", "ADVANCE", "BONUS_ATTACK"));
    for (int i = 0; i < 400 && m.game().phase() != Game.Phase.OVER && (m.game().decision() == null || !kinds.contains(m.game().decision().kind.name())); i++)
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { } });
    idle(); Thread.sleep(1500); idle();
    snap(gm, out + "/10_bubble.png");
    boolean[] bub = new boolean[1]; SwingUtilities.invokeAndWait(() -> bub[0] = bc.getComponentCount() > 0 && bc.getComponent(0).isShowing());
    log.println("BUBBLE decision " + (m.game().decision() == null ? null : m.game().decision().kind) + " on board " + bub[0]);
    log.println("RESULT EDGE " + (won > 0 && n[0] >= won ? "OK" : "FAIL"));
    Runtime.getRuntime().halt(0);
  }
  static JButton findButton(String start) {
    for (Window w : Window.getWindows()) if (w.isShowing()) { JButton b = findButton(w, start); if (b != null) return b; }
    return null;
  }
  static JButton findButton(Container c, String start) {
    for (Component x : c.getComponents()) { if (x instanceof JButton && String.valueOf(ccue.ui.PromptKit.text((JButton) x)).startsWith(start)) return (JButton) x;
      if (x instanceof Container) { JButton f = findButton((Container) x, start); if (f != null) return f; } }
    return null;
  }
  static void texts(Container c, StringBuilder sb) {
    for (Component x : c.getComponents()) { if (x instanceof JLabel) sb.append(((JLabel) x).getText()).append(" | "); else if (x instanceof javax.swing.text.JTextComponent) sb.append(((javax.swing.text.JTextComponent) x).getText()).append(" | ");
      if (x instanceof Container) texts((Container) x, sb); }
  }
  static Component find(Container c, Class<?> k) { for (Component x : c.getComponents()) { if (k.isInstance(x)) return x; if (x instanceof Container) { Component f = find((Container) x, k); if (f != null) return f; } } return null; }

  static boolean landingOk, changedOk, ctOrder, ctBattle;
  /** Clicks move on to the next step (core PlayFlow): with every order given, a click on an ordered unit starts
   *  movement with it picked up; in movement with every ordered unit moved or able to battle, a click on an enemy that
   *  one could battle ends movement and battles it. Each tried once, when the game offers the case. */
  static void clickThrough(CCSBUEModule m, java.lang.reflect.Field pf) throws Exception {
    if (ctOrder && ctBattle) return;
    SwingUtilities.invokeAndWait(() -> { try {
      ccsbue.ui.BoardCanvas bc = ((ccsbue.ui.GamePanel) pf.get(m)).board();
      Game g = m.game(); Decision d = g.decision(); if (d == null) return;
      if (!ctOrder && d.kind == Decision.Kind.ORDER && d.pieces.isEmpty()) {
        for (ccsbue.engine.Piece p : g.pieces()) if (p.side == d.side && !p.gone && p.ordered && !p.isLeader() && p.hex != null && g.leaderAt(p.hex) == null) {
          bc.clickForTest(p.hex); Decision nd = m.game().decision();
          ctOrder = nd != null && nd.kind == Decision.Kind.MOVE && Integer.valueOf(p.id).equals(bc.selectedForTest());
          System.out.println("CT order click " + p.id + " -> " + nd + " selected " + bc.selectedForTest()); return;
        }
      }
      if (!ctBattle && d.kind == Decision.Kind.MOVE) {
        for (int id : d.pieces) { ccsbue.engine.Piece q = g.piece(id); if (q != null && !q.isLeader() && q.moved == 0) return; }   // wait until all have moved
        Game t = Game.replay(g.scenario, g.encodedHistory()); t.apply(new Action(Action.Type.MOVES_DONE));
        Decision td = t.decision(); if (td == null || td.kind != Decision.Kind.COMBAT || t.lastStepRevealed()) return;
        for (int id : td.pieces) { ccsbue.engine.Piece a = t.piece(id); if (a == null || a.isLeader()) continue;
          for (ccsbue.engine.Board.Hex h : t.targets(a)) {
            int before = g.historySize(); bc.clickForTest(h);
            List<String> hist = m.game().encodedHistory();
            ctBattle = hist.size() >= before + 2 && hist.get(before).startsWith("MOVES_DONE") && hist.subList(before, hist.size()).stream().anyMatch(x -> x.startsWith("ATTACK"));
            System.out.println("CT battle click " + h + " -> " + hist.subList(before, hist.size())); return;
          } }
      }
    } catch (Exception e) { e.printStackTrace(); } });
  }
  static void scrubCheck(GameModule gm, CCSBUEModule m) throws Exception {
    String pw = "pw" + Long.toHexString(System.nanoTime());
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue("SecretName", pw); VASSAL.build.GameModule.getGameModule().setUserId(pw); });
    SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); Thread.sleep(800); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    log.println("SCRUB side taken: " + VASSAL.build.module.PlayerRoster.getMySide() + " uid=" + GameModule.getUserId().equals(pw));
    Random r = new Random(Long.getLong("seed", 42)); RandomPlayer rp = new RandomPlayer(r);
    for (int i = 0; i < 40 && m.game().phase() != Game.Phase.OVER; i++)
      SwingUtilities.invokeAndWait(() -> { Action act = rp.choose(m.game()); try { m.act(act); } catch (IllegalArgumentException e) { } });
    idle(); Thread.sleep(4000); idle();
    log.println("SCRUB in play (password expected): " + scrubState(ccue.vassal.LogFolders.of("Samurai Battles"), pw));
    // then the game ended at once: the bottom side given its victory banners (an override, as a player may)
    SwingUtilities.invokeAndWait(() -> { try { m.act(new Action(Action.Type.OVERRIDE, "BANNERS", "BOTTOM", String.valueOf(m.game().scenario.banners))); } catch (IllegalArgumentException e) { log.println("SCRUB override refused: " + e.getMessage()); } });
    log.println("SCRUB game phase " + m.game().phase() + " history " + m.game().historySize());
    idle(); Thread.sleep(4000); idle();
    File logs = ccue.vassal.LogFolders.of("Samurai Battles");
    Thread.sleep(8000); idle();
    log.println("SCRUB at end: " + scrubState(logs, pw));
    { java.util.List<String> ws = new java.util.ArrayList<>(); SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof Dialog) ws.add(((Dialog) w).getTitle()); });
      log.println("GAME OVER windows " + ws);
      try { java.lang.reflect.Field ff = CCSBUEModule.class.getDeclaredField("flow"); ff.setAccessible(true); Object fl = ff.get(m);
        java.lang.reflect.Field of = fl.getClass().getDeclaredField("over"); of.setAccessible(true); Object ov = of.get(fl);
        java.lang.reflect.Field sf = ov.getClass().getDeclaredField("shownFor"); sf.setAccessible(true); java.lang.reflect.Field op = ov.getClass().getDeclaredField("open"); op.setAccessible(true);
        log.println("GAME OVER shownFor " + sf.get(ov) + " open " + op.get(ov));
        SwingUtilities.invokeAndWait(() -> m.showGameOver()); idle();
        log.println("GAME OVER after showGameOver open " + op.get(ov));
      } catch (Exception e) { e.printStackTrace(log); }
      if (System.getProperty("shot") != null) { SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof Dialog) { try { BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); w.paint(g2); g2.dispose(); ImageIO.write(im, "png", new File(System.getProperty("shot"))); } catch (Exception e) { } } }); } }
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(false));
    idle(); Thread.sleep(4000); idle();
    String st = scrubState(logs, pw);
    log.println("SCRUB after close: " + st);
    log.println(st.startsWith("clean") ? "RESULT SCRUB OK" : "RESULT SCRUB FAIL");
    Runtime.getRuntime().halt(0);
  }
  static String scrubState(File logs, String pw) throws Exception {
    List<File> all = new ArrayList<>(); collectAll(logs, all);
    File newest = null; for (File fl : all) if (fl.getName().endsWith(".vlog") && (newest == null || fl.lastModified() > newest.lastModified())) newest = fl;
    if (newest == null) return "no log";
    byte[] b = java.nio.file.Files.readAllBytes(newest.toPath());
    String raw = new String(b, java.nio.charset.StandardCharsets.ISO_8859_1);
    boolean inZip = false; StringBuilder all2 = new StringBuilder();
    try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new ByteArrayInputStream(b))) {
      java.util.zip.ZipEntry e; while ((e = z.getNextEntry()) != null) { inZip = true; all2.append(new String(z.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1)); }
    }
    String text = inZip ? all2.toString() : raw;
    // the saved game is obfuscated: decode it as Vassal does
    String dec = text;
    try { java.io.InputStream in = new ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
          dec = new String(VASSAL.tools.io.ObfuscatingOutputStream.class.getName().isEmpty() ? new byte[0] : new VASSAL.tools.io.DeobfuscatingInputStream(in).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); } catch (Exception ex) { }
    java.util.Map<String, String> found = ccue.vassal.RosterScrub.passwords(dec);
    boolean has = dec.contains(pw);
    return (has ? "PASSWORD PRESENT" : "clean") + " in " + newest.getName() + " roster " + found.keySet();
  }
  static void collectAll(File d, List<File> out) { File[] k = d.listFiles(); if (k == null) return; for (File f : k) { if (f.isDirectory()) collectAll(f, out); else out.add(f); } }
  static void listFiles(File d, List<String> out) { File[] k = d.listFiles(); if (k == null) return; for (File f : k) { if (f.isDirectory()) listFiles(f, out); else out.add(d.getName() + "/" + f.getName() + " (" + f.length() + " bytes)"); } }
  static boolean browserShown(GameModule gm) { final boolean[] b = { false }; try { SwingUtilities.invokeAndWait(() -> b[0] = find(gm.getPlayerWindow(), "ScenarioBrowser")); } catch (Exception e) { } return b[0]; }
  static boolean find(Container c, String cls) { for (Component k : c.getComponents()) { if (k.getClass().getSimpleName().equals(cls) && k.isShowing()) return true; if (k instanceof Container && find((Container) k, cls)) return true; } return false; }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }
  /** The battlefield alone, painted at a larger scale, to see the pieces' edges. */
  static void snapBoard(GameModule gm, String f, double k) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      try {
        java.awt.Component b = findIn(gm.getPlayerWindow().getRootPane(), ccsbue.ui.BoardCanvas.class);
        if (b == null) return;
        BufferedImage im = new BufferedImage((int) (b.getWidth() * k), (int) (b.getHeight() * k), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics(); g.scale(k, k); b.paint(g); g.dispose();
        ImageIO.write(im, "png", new File(f));
      } catch (Exception e) { e.printStackTrace(); }
    });
  }
  static java.awt.Component findIn(java.awt.Container c, Class<?> t) {
    for (java.awt.Component x : c.getComponents()) { if (t.isInstance(x)) return x; if (x instanceof java.awt.Container) { java.awt.Component r = findIn((java.awt.Container) x, t); if (r != null) return r; } }
    return null;
  }
  static void snap(GameModule gm, String f) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      try {
        JFrame w = gm.getPlayerWindow(); w.validate();
        BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics(); w.getRootPane().paint(g); g.dispose();
        ImageIO.write(im, "png", new File(f));
      } catch (Exception e) { e.printStackTrace(log); }
    });
  }
  static void buttons(Container c, List<JButton> out) { for (Component k : c.getComponents()) { if (k instanceof JButton) out.add((JButton) k); if (k instanceof Container) buttons((Container) k, out); } }
  static String texts(Container c) { StringBuilder sb = new StringBuilder(); for (Component k : c.getComponents()) { if (k instanceof JLabel) sb.append(((JLabel) k).getText()).append(" | "); if (k instanceof Container) sb.append(texts((Container) k)); } return sb.toString(); }
  /** Answer VASSAL's dialogs (name, logs…) so the run never waits. */
  static void killDialogs() {
    Thread t = new Thread(() -> {
      while (true) {
        try {
          Thread.sleep(300);
          for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible() && !"ccue.cardManifest".equals(w.getName()) && !"Report an issue".equals(((JDialog) w).getTitle()) && !((JDialog) w).getTitle().equals(System.getProperty("keepDialog", "\u0000"))
              && !(Boolean.getBoolean("overCheck") && "Game over".equals(((JDialog) w).getTitle()))) {   // overCheck reads the game-over window itself
            JDialog d = (JDialog) w;
            List<JButton> bs = new ArrayList<>(); buttons(d.getContentPane(), bs);
            StringBuilder sb = new StringBuilder(); for (JButton b : bs) sb.append("[").append(b.getText()).append("] ");
            log.println("DIALOG: '" + d.getTitle() + "' " + sb + texts(d.getContentPane()));
            JButton pick = null;
            for (JButton b : bs) { String bt = String.valueOf(b.getText()); if (bt.matches("(?i)ok|finish|yes|close|continue")) { pick = b; break; } }
            final JButton p = pick;
            SwingUtilities.invokeLater(() -> { if (p != null) p.doClick(); else d.dispose(); });
            Thread.sleep(500);
          }
        } catch (Throwable e) { }
      }
    });
    t.setDaemon(true); t.start();
  }
}
