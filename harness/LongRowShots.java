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
public class LongRowShots extends CCSBHarness {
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
    log = new PrintStream(new FileOutputStream(out + "/longrow-shots.log"), true, "UTF-8");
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
      RandomPlayer rp = new RandomPlayer(new Random(11));
      Field dh = Game.class.getDeclaredField("dragonHands"); dh.setAccessible(true);
      Field hon = Game.class.getDeclaredField("honor"); hon.setAccessible(true);
      boolean shot = false;
      for (int i = 0; i < 4000 && !shot && m.game().phase() != Game.Phase.OVER; i++) {
        Game g = m.game(); Decision d = g.decision();
        if (d != null && d.side != null) { List<Dragon> hand = ((EnumMap<Side, List<Dragon>>) dh.get(g)).get(d.side);
          for (Dragon x : new Dragon[] { Dragon.BRAVERY, Dragon.PHYSICIAN, Dragon.TEA_CEREMONY, Dragon.FIRE_ARROWS, Dragon.WHITE_DRAGON }) if (!hand.contains(x)) hand.add(x);
          ((Map<Side, Integer>) hon.get(g)).put(d.side, 9); }
        if (d != null && (d.kind == Decision.Kind.DRAGON || d.kind == Decision.Kind.DRAGON_DISCARD) && d.options.size() > 3) {
          log.println("AT " + d.kind + " options " + d.options);
          SwingUtilities.invokeAndWait(() -> gp.refresh()); idle(); Thread.sleep(600); idle();
          buttons(prompt, "S "); part(gm, prompt, out + "/strip-" + d.kind + ".png");
          JButton[] bt = new JButton[1];
          SwingUtilities.invokeAndWait(() -> { java.util.function.Consumer<Container>[] f = new java.util.function.Consumer[1]; f[0] = c -> { for (Component x : c.getComponents()) { if (x instanceof JButton && String.valueOf(ccue.ui.PromptKit.text((JButton) x)).endsWith("\u2026") || x instanceof JButton && String.valueOf(ccue.ui.PromptKit.text((JButton) x)).contains("\u2026 (")) bt[0] = (JButton) x; if (x instanceof Container) f[0].accept((Container) x); } }; f[0].accept(prompt); });
          if (bt[0] != null) { SwingUtilities.invokeAndWait(() -> bt[0].doClick()); Thread.sleep(1500); for (Window w : Window.getWindows()) if (w.isShowing()) log.println("WIN " + w.getClass().getSimpleName() + " " + w.getBounds() + " " + (w instanceof Dialog ? ((Dialog) w).getTitle() : ""));
            BufferedImage sc = new Robot().createScreenCapture(new Rectangle(0, 0, 1920, 1200)); ImageIO.write(sc, "png", new File(out + "/chooser-" + d.kind + ".png")); log.println("CHOOSER shot"); }
          shot = true; break;
        }
        SwingUtilities.invokeAndWait(() -> { try { m.act(rp.choose(m.game())); } catch (IllegalArgumentException e) { } });
      }
      log.println("SHOT " + shot);
    } catch (Throwable t) { t.printStackTrace(log); }
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }
}
