import VASSAL.build.GameModule;
import ccsbue.vassal.CCSBUEModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import javax.swing.*;

/**
 * The "Using the module" course on the real module window (as CCA UE's -DmoduleCourse): module-02 in the scenario
 * browser (list, search, length filter, the Objectives tour pressed with the mouse) and module-04's battlefield anchors.
 * Called from CCSBHarness with -DmoduleCourse=true; lines start "COURSE".
 */
public class ModuleCourseCheck {
  static PrintStream log;
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }
  static java.util.List<Component> all(Container c) { java.util.List<Component> l = new ArrayList<>(); if (c == null) return l; for (Component x : c.getComponents()) { l.add(x); if (x instanceof Container) l.addAll(all((Container) x)); } return l; }
  static java.util.List<Component> everywhere() { java.util.List<Component> l = new ArrayList<>(); for (Window w : Window.getWindows()) if (w.isShowing()) l.addAll(all(w)); return l; }
  static Object get(java.lang.reflect.Field f, Object o) { try { return f.get(o); } catch (Exception e) { return null; } }

  static void run(GameModule gm, CCSBUEModule m, String out, PrintStream lg0) throws Exception {
    log = lg0;
    SwingUtilities.invokeAndWait(() -> { for (Window ww : Window.getWindows()) if (ww instanceof Dialog && ww.isShowing() && ((Dialog) ww).isModal()) ww.dispose(); });
    java.lang.reflect.Method open = CCSBUEModule.class.getDeclaredMethod("coachOpen", String.class); open.setAccessible(true);
    ccsbue.ui.LessonWindow.opener = w -> { try { open.invoke(m, w); } catch (Exception e) { e.printStackTrace(log); } };
    Map<String, ccsbue.lessons.Lesson> by = new HashMap<>();
    for (ccsbue.lessons.Lesson l : ccsbue.engine.LessonGame.library()) by.put(l.id, l);
    java.lang.reflect.Field lgf = ccsbue.ui.LessonWindow.class.getDeclaredField("lg"); lgf.setAccessible(true);
    java.lang.reflect.Field wf = ccsbue.ui.LessonWindow.class.getDeclaredField("win"); wf.setAccessible(true);
    final ccsbue.ui.LessonWindow[] lw = new ccsbue.ui.LessonWindow[1];
    java.awt.Robot robot = new java.awt.Robot();
    java.util.function.Consumer<String> shot = n -> { try { javax.imageio.ImageIO.write(robot.createScreenCapture(new Rectangle(Toolkit.getDefaultToolkit().getScreenSize())), "png", new File(out, n)); } catch (Exception e) { e.printStackTrace(log); } };
    int fails = 0;

    // module-01: the Start Screen's anchors
    SwingUtilities.invokeAndWait(() -> { lw[0] = new ccsbue.ui.LessonWindow(gm.getPlayerWindow(), by.get("module-01"), id -> log.println("COURSE finished " + id)); lw[0].show(); });
    idle(); Thread.sleep(1500); idle();
    ccsbue.engine.LessonGame l1 = (ccsbue.engine.LessonGame) lgf.get(lw[0]);
    for (int k = 0; k < 7; k++) {
      int n = ccue.ui.Coach.litNow().length;
      log.println("COURSE module-01 step " + (l1.step + 1) + (l1.inTry() ? " (try)" : "") + " lit " + n);
      if (k >= 1 && k <= 6 && n == 0) { fails++; log.println("COURSE FAIL module-01 step " + (l1.step + 1) + " lights nothing"); }
      if (k == 1) shot.accept("course_0_front.png");
      SwingUtilities.invokeAndWait(() -> lw[0].nextForTest()); Thread.sleep(900);
    }
    SwingUtilities.invokeAndWait(() -> ((Window) get(wf, lw[0])).dispose());

    // module-02: the scenario browser
    SwingUtilities.invokeAndWait(() -> { lw[0] = new ccsbue.ui.LessonWindow(gm.getPlayerWindow(), by.get("module-02"), id -> log.println("COURSE finished " + id)); lw[0].show(); });
    idle(); Thread.sleep(2500); idle();
    ccsbue.engine.LessonGame lg = (ccsbue.engine.LessonGame) lgf.get(lw[0]);
    log.println("COURSE module-02 step " + lg.step + " lit " + ccue.ui.Coach.litNow().length);
    shot.accept("course_1_list.png");
    SwingUtilities.invokeAndWait(() -> { for (Component c : everywhere()) if (c instanceof JTree && "coach.browser.list".equals(c.getName())) { JTree t = (JTree) c; for (int r = 0; r < t.getRowCount() && r < 40; r++) t.expandRow(r); for (int r = 0; r < t.getRowCount(); r++) if (t.getModel().isLeaf(t.getPathForRow(r).getLastPathComponent())) { t.setSelectionRow(r); break; } } });
    idle(); Thread.sleep(400);
    log.println("COURSE step 1 done " + lg.stepDone); if (!lg.stepDone) fails++;
    String[] texts = { "Arita", "" };
    for (int k = 0; k < 2; k++) {
      SwingUtilities.invokeAndWait(() -> lw[0].nextForTest());
      final String tx = texts[k];
      Thread.sleep(800); log.println("COURSE step " + (lg.step + 1) + " lit " + ccue.ui.Coach.litNow().length);
      if (k == 0) shot.accept("course_2_search.png");
      SwingUtilities.invokeAndWait(() -> { for (Component c : everywhere()) if (c instanceof JTextField && "coach.browser.search".equals(c.getName())) ((JTextField) c).setText(tx); });
      idle(); Thread.sleep(400); log.println("COURSE step " + (lg.step + 1) + " done " + lg.stepDone); if (!lg.stepDone) fails++;
    }
    for (int k = 0; k < 2; k++) {
      SwingUtilities.invokeAndWait(() -> lw[0].nextForTest());
      final int idx = k == 0 ? 2 : 0;
      Thread.sleep(800); log.println("COURSE step " + (lg.step + 1) + " lit " + ccue.ui.Coach.litNow().length);
      SwingUtilities.invokeAndWait(() -> { for (Component c : everywhere()) if (c instanceof JComboBox && "coach.browser.length".equals(c.getName())) ((JComboBox<?>) c).setSelectedIndex(idx); });
      idle(); Thread.sleep(400); log.println("COURSE step " + (lg.step + 1) + " done " + lg.stepDone); if (!lg.stepDone) fails++;
    }
    SwingUtilities.invokeAndWait(() -> lw[0].nextForTest());   // the Objectives tour: pressed as a click (Coach hears the mouse release)
    Thread.sleep(900); log.println("COURSE step " + (lg.step + 1) + " lit " + ccue.ui.Coach.litNow().length);
    shot.accept("course_3_tour.png");
    Rectangle[] lit = ccue.ui.Coach.litNow();
    if (lit.length > 0) { Rectangle r = lit[0]; robot.mouseMove(r.x + r.width / 2, r.y + r.height / 2); Thread.sleep(200); robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(80); robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); }
    idle(); Thread.sleep(800); log.println("COURSE step " + (lg.step + 1) + " done " + lg.stepDone); if (!lg.stepDone) fails++;
    for (int k = 0; k < 3; k++) { SwingUtilities.invokeAndWait(() -> lw[0].nextForTest()); Thread.sleep(600); int n = ccue.ui.Coach.litNow().length; log.println("COURSE step " + (lg.step + 1) + (lg.inTry() ? " (try)" : "") + " lit " + n); if (!lg.inTry() && n == 0) { fails++; log.println("COURSE FAIL module-02 step " + (lg.step + 1) + " lights nothing"); } }
    shot.accept("course_4_players.png");
    SwingUtilities.invokeAndWait(() -> ((Window) get(wf, lw[0])).dispose());

    // module-04: the battlefield anchors in the lesson's own game window
    SwingUtilities.invokeAndWait(() -> { lw[0] = new ccsbue.ui.LessonWindow(gm.getPlayerWindow(), by.get("module-04"), null); lw[0].show(); });
    idle(); Thread.sleep(2000); idle();
    ccsbue.engine.LessonGame lg4 = (ccsbue.engine.LessonGame) lgf.get(lw[0]);
    for (int k = 0; k < 6; k++) {
      Rectangle[] now = ccue.ui.Coach.litNow();
      log.println("COURSE module-04 step " + (lg4.step + 1) + " lit " + now.length + " " + Arrays.toString(now));
      if (now.length == 0) { fails++; log.println("COURSE FAIL module-04 step " + (lg4.step + 1) + " lights nothing"); }
      if (k == 0) shot.accept("course_5_game.png");
      if (k == 1) { ccue.ui.Coach.signal("hover"); idle(); Thread.sleep(300); log.println("COURSE module-04 hover done " + lg4.stepDone); if (!lg4.stepDone) fails++; }
      if (k == 2 && now.length > 0) { Rectangle r = now[0]; robot.mouseMove(r.x + r.width / 2, r.y + r.height / 2); robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); idle(); Thread.sleep(500); log.println("COURSE module-04 zoom done " + lg4.stepDone); if (!lg4.stepDone) fails++; shot.accept("course_6_zoom.png"); }
      if (k == 5) shot.accept("course_7_more.png");
      SwingUtilities.invokeAndWait(() -> lw[0].nextForTest()); Thread.sleep(800);
    }
    log.println(fails == 0 ? "COURSE RESULT OK" : "COURSE RESULT FAIL " + fails);
  }
}
