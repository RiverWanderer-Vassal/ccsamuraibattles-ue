import VASSAL.build.GameModule;
import ccsbue.engine.*;
import ccsbue.engine.Action;
import ccue.engine.Side;
import ccsbue.vassal.CCSBUEModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/** The movement Dragon card button and the Dragon cards' "?" marks at 1440 x 810 (Mark 30 Dec 2026): the strip with no
 *  unit selected (greyed), then with a unit selected; the whole window; and the "?" hover. Args: vmod, out dir. */
public class DragonShots extends CCSBHarness {
  static void shoot(GameModule gm, String file) throws Exception {
    BufferedImage[] r = new BufferedImage[1];
    SwingUtilities.invokeAndWait(() -> {
      JRootPane rp = gm.getPlayerWindow().getRootPane();
      BufferedImage im = new BufferedImage(rp.getWidth() * 2, rp.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics(); g.scale(2, 2); rp.paint(g); g.dispose(); r[0] = im;
    });
    ImageIO.write(r[0], "png", new File(file)); log.println("SHOT " + file);
  }
  static void part(GameModule gm, Component c, String file) throws Exception {
    BufferedImage[] r = new BufferedImage[1];
    SwingUtilities.invokeAndWait(() -> {
      JRootPane rp = gm.getPlayerWindow().getRootPane();
      BufferedImage im = new BufferedImage(rp.getWidth() * 2, rp.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics(); g.scale(2, 2); rp.paint(g); g.dispose();
      Rectangle b = SwingUtilities.convertRectangle(c.getParent(), c.getBounds(), rp).intersection(new Rectangle(0, 0, rp.getWidth(), rp.getHeight()));
      r[0] = im.getSubimage(b.x * 2, b.y * 2, b.width * 2, b.height * 2);
    });
    ImageIO.write(r[0], "png", new File(file)); log.println("SHOT " + file);
  }
  static void buttons(Container c, String pre) {
    for (Component x : c.getComponents()) { if (x instanceof JButton && x.isShowing()) log.println(pre + "BUTTON [" + ccue.ui.PromptKit.text((JButton) x) + "] enabled-look=" + !ccue.ui.FrontDoor.suppressed((JButton) x) + " tip=" + ((JButton) x).getToolTipText());
      if (x instanceof Container) buttons((Container) x, pre); }
  }
  @SuppressWarnings("unchecked")
  public static void main(String[] a) throws Exception {
    System.setProperty("ccsbue.testReports", "off");
    String vmod = a[0], out = a[1]; new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/dragon-shots.log"), true, "UTF-8");
    killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule(); CCSBUEModule m = CCSBUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setSize(1440, 810); f.setLocation(0, 0); });
    for (int i = 0; i < 30 && m.game() == null && !browserShown(gm); i++) Thread.sleep(300);
    idle(); Thread.sleep(1500); idle();
    try {
      SwingUtilities.invokeAndWait(() -> { try { Method s = CCSBUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true); s.invoke(m, a.length > 2 ? a[2] : "G15", new TreeSet<String>()); } catch (Exception e) { e.printStackTrace(log); } });
      idle(); Thread.sleep(800); idle();
      SwingUtilities.invokeAndWait(() -> m.startGame()); idle(); Thread.sleep(800); idle();
      SwingUtilities.invokeAndWait(() -> { try { Method c = CCSBUEModule.class.getDeclaredMethod("claimSide", String.class); c.setAccessible(true); c.invoke(m, "Solo"); } catch (Exception e) { e.printStackTrace(log); } });
      SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setSize(1440, 810); f.validate(); }); idle();
      Field pf = CCSBUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
      ccsbue.ui.GamePanel gp = (ccsbue.ui.GamePanel) pf.get(m);
      Field prf = ccsbue.ui.GamePanel.class.getDeclaredField("prompt"); prf.setAccessible(true);
      JPanel prompt = (JPanel) prf.get(gp);
      ccsbue.ui.BoardCanvas bc = (ccsbue.ui.BoardCanvas) find(gm.getPlayerWindow(), ccsbue.ui.BoardCanvas.class);
      RandomPlayer rp = new RandomPlayer(new Random(7));
      Field dh = Game.class.getDeclaredField("dragonHands"); dh.setAccessible(true);
      Field hon = Game.class.getDeclaredField("honor"); hon.setAccessible(true);
      boolean got = false;
      for (int tries = 0; tries < 40 && !got && !Boolean.getBoolean("dbl"); tries++) {
        // on to a movement step with an ordered infantry and cavalry unit
        for (int i = 0; i < 3000 && m.game().phase() != Game.Phase.OVER && (m.game().decision() == null || m.game().decision().kind != Decision.Kind.MOVE); i++)
          SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } });
        Game g = m.game(); if (g.decision() == null || g.decision().kind != Decision.Kind.MOVE) break;
        Side s = g.decision().side;
        // put both movement cards in that side's Dragon hand, with Honor & Fortune to pay (a test picture only)
        List<Dragon> hand = ((EnumMap<Side, List<Dragon>>) dh.get(g)).get(s);
        for (Dragon x : new Dragon[] { Dragon.SPIRIT_OF_HAYA_JI, Dragon.KATCHU_KEIBA_VICTOR, Dragon.AMBUSH }) if (!hand.contains(x)) hand.add(x);
        ((Map<Side, Integer>) hon.get(g)).put(s, 5);
        Decision d = g.decision();
        log.println("MOVE side " + s + " options " + d.options + " targets haya " + g.dragonMoveTargets(Dragon.SPIRIT_OF_HAYA_JI).size() + " katchu " + g.dragonMoveTargets(Dragon.KATCHU_KEIBA_VICTOR).size());
        if (!d.options.contains("DRAGON:SPIRIT_OF_HAYA_JI")) {   // options were made before the cards came: step once so they are made again
          SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } });
          d = m.game().decision();
          log.println("  after a step: " + (d == null ? null : d.kind + " " + d.options));
          if (d == null || d.kind != Decision.Kind.MOVE || !d.options.contains("DRAGON:SPIRIT_OF_HAYA_JI")) continue;
        }
        got = true;
      }
      log.println("GOT " + got);
      if (got) {
        Game g = m.game();
        SwingUtilities.invokeAndWait(() -> { bc.repaint(); gp.refresh(); }); idle(); Thread.sleep(600); idle();
        buttons(prompt, "A "); part(gm, prompt, out + "/a-strip-no-unit.png"); shoot(gm, out + "/a-window-no-unit.png");
        // select an infantry unit that fits Spirit of Haya-Ji but not Katchu Keiba Victor, if there is one
        Piece pick = null;
        for (Piece u : g.dragonMoveTargets(Dragon.SPIRIT_OF_HAYA_JI)) if (!g.dragonMoveTargets(Dragon.KATCHU_KEIBA_VICTOR).contains(u)) { pick = u; break; }
        if (pick == null && !g.dragonMoveTargets(Dragon.SPIRIT_OF_HAYA_JI).isEmpty()) pick = g.dragonMoveTargets(Dragon.SPIRIT_OF_HAYA_JI).get(0);
        Field sf = ccsbue.ui.BoardCanvas.class.getDeclaredField("selected"); sf.setAccessible(true);
        final Piece p0 = pick;
        SwingUtilities.invokeAndWait(() -> { try { sf.set(bc, p0.id); } catch (Exception e) { } bc.repaint(); gp.refresh(); }); idle(); Thread.sleep(600); idle();
        log.println("SELECTED " + p0.kind + " cavalry=" + p0.kind.cavalry());
        buttons(prompt, "B "); part(gm, prompt, out + "/b-strip-unit.png"); shoot(gm, out + "/b-window-unit.png");
        // the "?" marks' hover, drawn as it shows (its own window on screen)
        Method dhm = ccsbue.ui.GamePanel.class.getDeclaredMethod("dragonHelp", Dragon.class); dhm.setAccessible(true);
        for (Dragon x : new Dragon[] { Dragon.SPIRIT_OF_HAYA_JI, Dragon.KATCHU_KEIBA_VICTOR, Dragon.AMBUSH }) {
          JComponent hc = (JComponent) dhm.invoke(null, x);
          BufferedImage[] im = new BufferedImage[1];
          SwingUtilities.invokeAndWait(() -> { Dimension d = hc.getPreferredSize(); hc.setSize(d); hc.doLayout();
            im[0] = new BufferedImage(d.width * 2, d.height * 2, BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im[0].createGraphics(); g2.scale(2, 2); hc.paint(g2); g2.dispose(); });
          ImageIO.write(im[0], "png", new File(out + "/c-help-" + x.name().toLowerCase() + ".png"));
        }
        // the unit's right-click menu: deselect, then right-click a fitting unit
        Piece q = g.dragonMoveTargets(Dragon.KATCHU_KEIBA_VICTOR).isEmpty() ? p0 : g.dragonMoveTargets(Dragon.KATCHU_KEIBA_VICTOR).get(0);
        SwingUtilities.invokeAndWait(() -> { try { sf.set(bc, null); } catch (Exception e) { } bc.repaint(); gp.refresh(); }); idle();
        Method cen = ccsbue.ui.BoardCanvas.class.getDeclaredMethod("centre", Board.Hex.class); cen.setAccessible(true);
        Method tos = ccsbue.ui.BoardCanvas.class.getDeclaredMethod("toScreen", double.class, double.class); tos.setAccessible(true);
        java.awt.geom.Point2D bp = (java.awt.geom.Point2D) cen.invoke(bc, q.hex), sp = (java.awt.geom.Point2D) tos.invoke(bc, bp.getX(), bp.getY());
        Method cm = ccsbue.ui.BoardCanvas.class.getDeclaredMethod("contextMenu", java.awt.event.MouseEvent.class, Board.Hex.class); cm.setAccessible(true);
        JPopupMenu[] got1 = new JPopupMenu[1];
        ccsbue.ui.BoardCanvas.testMenus = mm -> got1[0] = mm;
        java.awt.event.MouseEvent me = new java.awt.event.MouseEvent(bc, java.awt.event.MouseEvent.MOUSE_PRESSED, 0, java.awt.event.InputEvent.BUTTON3_DOWN_MASK, (int) sp.getX(), (int) sp.getY(), 1, true, java.awt.event.MouseEvent.BUTTON3);
        SwingUtilities.invokeAndWait(() -> { try { cm.invoke(bc, me, q.hex); } catch (Exception e) { e.printStackTrace(log); } });
        ccsbue.ui.BoardCanvas.testMenus = null;
        if (got1[0] != null) {
          for (Component k : got1[0].getComponents()) if (k instanceof JMenuItem) log.println("MENU [" + ((JMenuItem) k).getText() + "] enabled=" + k.isEnabled() + " tip=" + ((JMenuItem) k).getToolTipText());
          SwingUtilities.invokeAndWait(() -> got1[0].show(bc, (int) sp.getX(), (int) sp.getY())); idle(); Thread.sleep(500);
          shoot(gm, out + "/d-window-menu.png");
          Point o = bc.getLocationOnScreen();
          BufferedImage sc = new Robot().createScreenCapture(new Rectangle(0, 0, 1920, 1080)); ImageIO.write(sc, "png", new File(out + "/d-screen-menu.png"));
          log.println("MENU at " + (o.x + (int) sp.getX()) + "," + (o.y + (int) sp.getY()) + " unit " + q.kind);
          SwingUtilities.invokeAndWait(() -> got1[0].setVisible(false));
        }
      }
      // double-click (core DoubleClick v0.183.0, Mark "End movement anyway"): in a movement step, a double-click on one of the
      // side's units ends movement when the side can battle next, whether or not that unit can
      {
        ccsbue.ui.ViewOptions.setDoubleClick("ALWAYS", false);
        ccsbue.ui.BoardCanvas.class.getDeclaredField("irrevocableAnswer").setAccessible(true);
        Field ia = ccsbue.ui.BoardCanvas.class.getDeclaredField("irrevocableAnswer"); ia.setAccessible(true); ia.set(null, (java.util.function.BooleanSupplier) () -> true);
        Method sk = ccsbue.ui.BoardCanvas.class.getDeclaredMethod("skipToNextPhase", Game.class, Decision.class, Board.Hex.class, java.awt.event.MouseEvent.class); sk.setAccessible(true);
        int tried = 0, ended = 0, stayed = 0;
        for (int round = 0; round < 60 && tried < 6; round++) {
          for (int i = 0; i < 3000 && m.game().phase() != Game.Phase.OVER && (m.game().decision() == null || m.game().decision().kind != Decision.Kind.MOVE || !gp.isShowing()); i++)
            SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } });
          Game g = m.game(); Decision d = g.decision(); if (d == null || d.kind != Decision.Kind.MOVE) break;
          Piece u = null; for (Piece x : g.pieces()) if (!x.gone && x.hex != null && x.side == d.side && !x.isLeader()) { u = x; break; }
          if (u == null) { SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } }); continue; }
          final Piece uu = u; Object[] r = new Object[1]; int before = g.historySize();
          java.awt.event.MouseEvent me2 = new java.awt.event.MouseEvent(bc, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 10, 10, 2, false, java.awt.event.MouseEvent.BUTTON1);
          SwingUtilities.invokeAndWait(() -> { try { r[0] = sk.invoke(bc, m.game(), m.game().decision(), uu.hex, me2); } catch (Exception e) { e.printStackTrace(log); } });
          Decision nd = m.game().decision(); tried++;
          boolean moved = nd == null || nd.kind != Decision.Kind.MOVE;
          if (moved) ended++; else stayed++;
          String vline = "";
          log.println("DBLCLICK unit " + uu.kind + " ordered=" + uu.ordered + " -> " + (nd == null ? null : nd.kind) + " pieces " + (nd == null ? 0 : nd.pieces.size()) + " handled=" + r[0]);
          SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } });
        }
        log.println("DBLCLICK tried " + tried + " ended " + ended + " stayed " + stayed);
      }
    } catch (Throwable t) { t.printStackTrace(log); }
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }
}
