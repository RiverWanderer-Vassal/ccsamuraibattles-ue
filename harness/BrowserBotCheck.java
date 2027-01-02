import VASSAL.build.GameModule;
import ccsbue.engine.Game;
import ccsbue.vassal.CCSBUEModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.lang.reflect.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.util.List;
import java.util.ArrayList;

/** A game against Varrobot started as a player starts it: the scenario browser at a MacBook's window (-Dw, -Dh; 1288x715),
 *  the "Against Varrobot" tile pressed, Start the battle pressed; then Varrobot must make its first move (Mark, 2 Jan
 *  2027: 0.0.110 started the game without Varrobot). -Dframe=true: the browser frame in every play mode (core
 *  BrowserFrame.walkModes, at BrowserFrame.CHECK_SIZES, -DmacFonts=true for Mac-sized fonts). Args: vmod, out dir. Prints RESULT OK bot start or RESULT FAIL …. */
public class BrowserBotCheck extends CCSBHarness {
  public static void main(String[] a) throws Exception {
    System.setProperty("ccsbue.testReports", "off");
    String vmod = a[0], out = a[1]; new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/browser-bot.log"), true, "UTF-8");
    int w = Integer.getInteger("w", 1288), h = Integer.getInteger("h", 715);
    killDialogs();
    if (Boolean.getBoolean("macFonts")) SwingUtilities.invokeAndWait(ccue.ui.BrowserFrame::macFonts);   // Mac-sized fonts (core; before the browser is built)
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule(); CCSBUEModule m = CCSBUEModule.getInstance();
    idle(); Thread.sleep(2500); idle();
    String fail = null;
    try {
      SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setBounds(0, 0, w, h); f.validate(); });
      idle();
      if (!browserShown(gm)) { SwingUtilities.invokeAndWait(() -> { try { Method ss0 = CCSBUEModule.class.getDeclaredMethod("showStart"); ss0.setAccessible(true); ss0.invoke(m); } catch (Exception e) { e.printStackTrace(log); } }); }
      for (int i = 0; i < 40 && !browserShown(gm); i++) Thread.sleep(300);
      idle(); Thread.sleep(1200);
      for (int i = 0; i < 3; i++) {   // after the launch fit: the player's window size (the fit only grows a window once)
        SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setBounds(0, 0, w, h); f.validate(); });
        idle(); Thread.sleep(700);
      }
      { Dimension ws = gm.getPlayerWindow().getSize(); log.println("WINDOW " + ws.width + "x" + ws.height); if (ws.width != w || ws.height != h) { fail = "window is " + ws.width + "x" + ws.height; return; } }
      final ccsbue.ui.ScenarioBrowser sb = (ccsbue.ui.ScenarioBrowser) find(gm.getPlayerWindow(), ccsbue.ui.ScenarioBrowser.class);
      if (sb == null) throw new IllegalStateException("no scenario browser");
      if (Boolean.getBoolean("frame")) { frameCheck(gm, sb, out, w, h); Runtime.getRuntime().halt(0); }
      String tileMode = System.getProperty("mode", "COMPUTER");
      SwingUtilities.invokeAndWait(() -> { try { Field mf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("modes"); mf.setAccessible(true);
        ((ccue.ui.PlayModes) mf.get(sb)).tile(ccue.ui.PlayModes.Mode.valueOf(tileMode)).doClick(); } catch (Exception e) { e.printStackTrace(log); } });
      idle(); Thread.sleep(600);
      String pickSide = System.getProperty("side");
      if (pickSide != null) SwingUtilities.invokeAndWait(() -> { try { Field sf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("sideButtons"); sf.setAccessible(true);
        for (java.util.Map.Entry<?, ?> e : ((java.util.Map<?, ?>) sf.get(sb)).entrySet()) if (String.valueOf(e.getKey()).equalsIgnoreCase(pickSide)) ((JRadioButton) e.getValue()).doClick(); } catch (Exception e) { e.printStackTrace(log); } });
      idle(); Thread.sleep(600);
      String[] st = new String[1];
      SwingUtilities.invokeAndWait(() -> st[0] = state(sb));
      log.println("BEFORE START " + st[0]);
      shot(gm, out + "/browser-" + w + "x" + h + ".png");
      SwingUtilities.invokeAndWait(() -> { try { Field sf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("start"); sf.setAccessible(true); ((AbstractButton) sf.get(sb)).doClick(); } catch (Exception e) { e.printStackTrace(log); } });
      for (int i = 0; i < 100 && m.game() == null; i++) Thread.sleep(300);
      Game g = m.game();
      if (g == null) { fail = "no game after Start"; return; }
      idle(); Thread.sleep(1500); idle();
      { Object[] ms = new Object[3]; SwingUtilities.invokeAndWait(() -> { ms[0] = m.mayStart(); ms[1] = m.startHint(); ms[2] = m.setOutOptions(); });
        log.println("SET OUT history " + m.game().historySize() + " mayStart " + ms[0] + " hint " + ms[1] + " pending " + ms[2]); }
      shot(gm, out + "/set-out-" + w + "x" + h + ".png");
      if (m.game().historySize() == 0) { SwingUtilities.invokeAndWait(() -> m.startGame()); }   // the panel's Start game
      for (int i = 0; i < 100 && m.game().historySize() == 0; i++) { Thread.sleep(300); idle(); }
      g = m.game();
      log.println("GAME " + g.scenario.code + " history " + g.historySize() + " options " + g.options());
      boolean ai = false; for (String o : g.options()) if (o.startsWith("AI:")) ai = true;
      if (!ai) fail = "the game has no Varrobot (no AI: option)";
      // the player's own choices are made at random; Varrobot must move by itself
      String botSide = null; for (String o : g.options()) if (o.startsWith("AI:")) botSide = o.split(":")[1];
      ccue.engine.Side bot = botSide == null ? null : ccue.engine.Side.valueOf(botSide);
      log.println("SIDE mine " + VASSAL.build.module.PlayerRoster.getMySide() + " bot " + bot);
      ccsbue.engine.RandomPlayer rp = new ccsbue.engine.RandomPlayer(new java.util.Random(7)); int botSteps = 0; long until = System.currentTimeMillis() + 240_000;
      while (fail == null && bot != null && System.currentTimeMillis() < until && botSteps == 0) {
        g = m.game(); ccsbue.engine.Decision d = g.decision();
        if (d == null) { Thread.sleep(300); continue; }
        int at = g.historySize();
        if (d.side == bot) { Thread.sleep(1000); idle(); if (m.game().historySize() > at) botSteps = m.game().historySize() - at; else log.println("WAITING bot to act: " + d.kind); }
        else { SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } }); idle(); }
      }
      if (fail == null && botSteps == 0) fail = "Varrobot made no move in 4 minutes";
      log.println("BOT STEPS " + botSteps);
      shot(gm, out + "/game-" + w + "x" + h + ".png");
    } catch (Throwable t) { t.printStackTrace(log); fail = "error " + t; }
    finally {
      log.println(fail == null ? "RESULT OK bot start" : "RESULT FAIL " + fail);
      System.out.println(fail == null ? "RESULT OK bot start" : "RESULT FAIL " + fail);
      System.exit(0);
    }
  }
  /** The browser's frame in every play mode (core BrowserFrame.faults), and no row of the set-up groups cut: each row lies
   *  wholly inside its group, and the groups' column is as tall as its rows need (scrolling if the window is short). */
  static void frameCheck(GameModule gm, ccsbue.ui.ScenarioBrowser sb, String out, int w, int h) throws Exception {
    List<String> bad = new ArrayList<>();
    for (ccue.ui.PlayModes.Mode md : ccue.ui.PlayModes.Mode.values()) {
      SwingUtilities.invokeAndWait(() -> { try { Field mf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("modes"); mf.setAccessible(true);
        JToggleButton t = ((ccue.ui.PlayModes) mf.get(sb)).tile(md); if (t != null && t.isEnabled()) t.doClick(); } catch (Exception e) { e.printStackTrace(log); } });
      idle(); Thread.sleep(900); idle();
      List<String> f = new ArrayList<>();
      SwingUtilities.invokeAndWait(() -> { try {
        Field sf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("start"); sf.setAccessible(true);
        f.addAll(ccue.ui.BrowserFrame.faults(sb, (JButton) sf.get(sb)));
        Component g = findNamed(sb, "coach.browser.players");
        if (g instanceof Container) cut((Container) g, (Container) g, f);
        Component gs = findNamed(sb, ccue.ui.BrowserFrame.GROUPS);
        if (gs instanceof JScrollPane) { Component v = ((JScrollPane) gs).getViewport().getView();
          if (v.getHeight() + 1 < v.getPreferredSize().height) f.add("groups column " + v.getHeight() + " px, rows need " + v.getPreferredSize().height); }
      } catch (Exception e) { f.add(String.valueOf(e)); } });
      log.println("FRAME " + w + "x" + h + " " + md + (f.isEmpty() ? " OK" : " " + f));
      if (!f.isEmpty()) bad.add(md + " " + f);
      shot(gm, out + "/frame-" + w + "x" + h + "-" + md + ".png");
    }
    List<String> walk = new ArrayList<>();   // core's walk of every play mode (register browserFrame.check)
    SwingUtilities.invokeAndWait(() -> { try { Field sf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("start"); sf.setAccessible(true);
      walk.addAll(ccue.ui.BrowserFrame.walkModes(sb, (JButton) sf.get(sb))); } catch (Exception e) { walk.add(String.valueOf(e)); } });
    log.println("WALK " + w + "x" + h + (Boolean.getBoolean("macFonts") ? " mac fonts" : "") + (walk.isEmpty() ? " OK" : " " + walk));
    if (!walk.isEmpty()) bad.add("walkModes " + walk);
    String r = bad.isEmpty() ? "RESULT OK frame " + w + "x" + h : "RESULT FAIL frame " + w + "x" + h + " " + bad;
    log.println(r); System.out.println(r);
  }
  /** Visible rows of a group that stick out of it (cut off). */
  static void cut(Container group, Container c, List<String> f) {
    for (Component k : c.getComponents()) {
      if (!k.isVisible() || k.getWidth() == 0) continue;
      Rectangle r = SwingUtilities.convertRectangle(c, k.getBounds(), group);
      if (r.y + r.height > group.getHeight() + 1) f.add("cut: " + k.getClass().getSimpleName() + (k.getName() == null ? "" : " " + k.getName()) + " ends " + (r.y + r.height) + " > " + group.getHeight());
      else if (k instanceof Container && !(k instanceof JComboBox) && !(k instanceof AbstractButton)) cut(group, (Container) k, f);
    }
  }
  static Component findNamed(Container c, String name) {
    for (Component k : c.getComponents()) { if (name.equals(k.getName())) return k; if (k instanceof Container) { Component x = findNamed((Container) k, name); if (x != null) return x; } }
    return null;
  }
  static String state(ccsbue.ui.ScenarioBrowser sb) {
    StringBuilder s = new StringBuilder();
    try {
      for (String fn : new String[] { "opponent" }) { Field f = ccsbue.ui.ScenarioBrowser.class.getDeclaredField(fn); f.setAccessible(true); JComboBox<?> c = (JComboBox<?>) f.get(sb);
        s.append(fn).append(" enabled=").append(c.isEnabled()).append(" showing=").append(c.isShowing()).append(" index=").append(c.getSelectedIndex()).append(' '); }
      Field sf = ccsbue.ui.ScenarioBrowser.class.getDeclaredField("sideButtons"); sf.setAccessible(true);
      for (java.util.Map.Entry<?, ?> e : ((java.util.Map<?, ?>) sf.get(sb)).entrySet()) { JRadioButton b = (JRadioButton) e.getValue(); if (b.isSelected()) s.append("side=").append(e.getKey()).append(" showing=").append(b.isShowing()).append(' '); }
      s.append("where=").append(sb.where()).append(" options=").append(sb.chosenOptions());
    } catch (Exception e) { s.append(e); }
    return s.toString();
  }
  static void shot(GameModule gm, String f) throws Exception {
    BufferedImage[] r = new BufferedImage[1];
    SwingUtilities.invokeAndWait(() -> { JRootPane rp = gm.getPlayerWindow().getRootPane(); BufferedImage im = new BufferedImage(rp.getWidth(), rp.getHeight(), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics(); rp.paint(g); g.dispose(); r[0] = im; });
    ImageIO.write(r[0], "png", new File(f));
  }
}
