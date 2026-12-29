// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
import VASSAL.build.GameModule;
import java.io.*;
import java.lang.reflect.*;

/**
 * Loads a .vmod in VASSAL exactly as a player does (the module's classes from the module file, through VASSAL's own
 * class loader; nothing of the module on the classpath) and reports which edition it took itself for and how many
 * scenarios its chooser has, plus ERROR lines in the errorLog. Compile against VASSAL only:
 *   javac -cp "$V/*" -d build/loadcheck harness/loadcheck/LoadCheck.java
 *   xvfb-run -a java -Duser.home=<home> -cp "$V/*:build/loadcheck" LoadCheck <module.vmod>
 * (0.1.38: the full module took itself for the Guest only under VASSAL's loader; tests with the module on the
 * classpath could not see it.)
 */
public class LoadCheck {
  public static void main(String[] a) throws Exception {
    if (System.getProperty("ccsbue.testReports") == null) System.setProperty("ccsbue.testReports", "off");   // no alpha notice or reports from the harness
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { System.out.println("LOADCHECK TIMEOUT"); Runtime.getRuntime().halt(2); }
    }
    Thread.sleep(3000);
    Object comp = null; for (Object o : GameModule.getGameModule().getComponentsOf(Object.class)) if (o.getClass().getName().equals("ccsbue.vassal.CCSBUEModule")) comp = o;
    if (comp == null) { System.out.println("LOADCHECK no CCSBUE component"); Runtime.getRuntime().halt(1); }
    ClassLoader cl = comp.getClass().getClassLoader();
    boolean guest = Class.forName("ccsbue.ui.Edition", true, cl).getField("GUEST").getBoolean(null);
    int scen = ((java.util.Map<?, ?>) Class.forName("ccsbue.ui.Scenarios", true, cl).getMethod("all").invoke(null)).size();
    String text001 = (String) Class.forName("ccsbue.ui.Scenarios", true, cl).getMethod("text", String.class).invoke(null, "001");
    System.out.println("LOADCHECK " + GameModule.getGameModule().getGameName() + " " + GameModule.getGameModule().getGameVersion()
        + " | loader " + cl.getClass().getSimpleName() + " | GUEST " + guest + " | scenarios " + scen + " | playable 001 " + (text001 != null));
    {   // core standard "Art outside images/": images/ holds only ue_tile.png (and about.png), the About picture and the art load
      java.util.List<String> img = new java.util.ArrayList<>(); int art = 0;
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(a[0])) {
        for (java.util.Enumeration<? extends java.util.zip.ZipEntry> e = z.entries(); e.hasMoreElements(); ) { String n = e.nextElement().getName();
          if (n.startsWith("images/") && n.length() > 7) img.add(n.substring(7)); if (n.startsWith("art/") && n.length() > 4) art++; }
      }
      img.remove("ue_tile.png"); img.remove("about.png");
      Method ap = comp.getClass().getDeclaredMethod("aboutPicture"); ap.setAccessible(true);
      boolean about = ap.invoke(comp) != null;
      Object cover = Class.forName("ccsbue.ui.Art", true, cl).getMethod("get", String.class).invoke(null, "box cover.JPG");
      boolean coverOk = cover instanceof java.awt.image.BufferedImage && ((java.awt.image.BufferedImage) cover).getWidth() > 1;
      System.out.println("LOADCHECK ART " + (img.isEmpty() && about && coverOk && art > 0 ? "OK" : "FAIL") + " | art/ " + art + " | other images/ " + img.size() + " | about picture " + about + " | box cover " + coverOk);
    }
    if (Boolean.getBoolean("menus")) javax.swing.SwingUtilities.invokeAndWait(() -> {   // the Help menu as the player sees it
      javax.swing.JMenuBar mb = GameModule.getGameModule().getPlayerWindow().getJMenuBar();
      for (int i = 0; i < mb.getMenuCount(); i++) { javax.swing.JMenu mm = mb.getMenu(i); if (mm == null || !mm.getText().equals("Help")) continue;
        for (java.awt.Component c : mm.getMenuComponents()) print(c, "  "); }
    });
    Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  static void print(java.awt.Component c, String in) {
    if (c instanceof javax.swing.JMenu) { javax.swing.JMenu m = (javax.swing.JMenu) c; System.out.println("MENU" + in + m.getText() + " ›"); for (java.awt.Component k : m.getMenuComponents()) print(k, in + "    "); }
    else if (c instanceof javax.swing.JMenuItem) { javax.swing.JMenuItem m = (javax.swing.JMenuItem) c; System.out.println("MENU" + in + m.getText() + (m.isEnabled() ? "" : "  (greyed)")); }
    else if (c instanceof javax.swing.JSeparator) System.out.println("MENU" + in + "—");
  }
}
