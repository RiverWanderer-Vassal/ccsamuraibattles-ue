import VASSAL.build.GameModule;
import ccsbue.vassal.CCSBUEModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.lang.reflect.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** The scenario browser at a MacBook's window sizes (Ancients 0.1.367 showed a tiny map and an empty band at ~1283 points,
 *  30 Dec 2026). Args: vmod, out dir, then sizes WxH. Logs the map split's divider and the map area's size. */
public class BrowserSizeShots extends CCSBHarness {
  public static void main(String[] a) throws Exception {
    System.setProperty("ccsbue.testReports", "off");
    String vmod = a[0], out = a[1]; new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/browser-sizes.log"), true, "UTF-8");
    killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule(); CCSBUEModule m = CCSBUEModule.getInstance();
    idle(); Thread.sleep(2500); idle();
    try {
      for (int i = 2; i < a.length; i++) {
        String[] wh = a[i].split("x"); int w = Integer.parseInt(wh[0]), h = Integer.parseInt(wh[1]);
        SwingUtilities.invokeAndWait(() -> { JFrame f = gm.getPlayerWindow(); f.setExtendedState(Frame.NORMAL); f.setBounds(0, 0, w, h); f.validate(); });
        idle(); Thread.sleep(400);
        if (i == 2) { SwingUtilities.invokeAndWait(() -> { try { Method ss0 = CCSBUEModule.class.getDeclaredMethod("showStart"); ss0.setAccessible(true); ss0.invoke(m); } catch (Exception e) { e.printStackTrace(log); } }); idle(); Thread.sleep(1500); idle(); }
        Component sb = find(gm.getPlayerWindow(), ccsbue.ui.ScenarioBrowser.class);
        JSplitPane sp = null;
        if (sb != null) for (Field f : sb.getClass().getDeclaredFields()) if (f.getName().equals("split")) { f.setAccessible(true); sp = (JSplitPane) f.get(sb); }
        String md = System.getProperty("mode");   // press a "How do you want to play?" tile first (COMPUTER, TWO, SOLO, WATCH)
        if (md != null && sb != null) { final Component sbf = sb; SwingUtilities.invokeAndWait(() -> { try { Field mf = sbf.getClass().getDeclaredField("modes"); mf.setAccessible(true);
          ((ccue.ui.PlayModes) mf.get(sbf)).tile(ccue.ui.PlayModes.Mode.valueOf(md)).doClick(); } catch (Exception e) { e.printStackTrace(log); } }); }
        Thread.sleep(800); idle();
        final JSplitPane s2 = sp;
        log.println("SIZE " + w + "x" + h + " browser=" + (sb == null ? null : sb.getSize()) + " split=" + (s2 == null ? null : s2.getSize() + " divider=" + s2.getDividerLocation() + " top=" + s2.getTopComponent().getSize() + " bottom=" + s2.getBottomComponent().getSize()));
        BufferedImage[] r = new BufferedImage[1];
        SwingUtilities.invokeAndWait(() -> { JRootPane rp = gm.getPlayerWindow().getRootPane(); BufferedImage im = new BufferedImage(rp.getWidth(), rp.getHeight(), BufferedImage.TYPE_INT_RGB);
          Graphics2D g = im.createGraphics(); rp.paint(g); g.dispose(); r[0] = im; });
        ImageIO.write(r[0], "png", new File(out + "/browser-" + w + "x" + h + (System.getProperty("mode") == null ? "" : "-" + System.getProperty("mode")) + ".png"));
      }
    } catch (Throwable t) { t.printStackTrace(log); }
    log.println("DONE"); Runtime.getRuntime().halt(0);
  }
}
