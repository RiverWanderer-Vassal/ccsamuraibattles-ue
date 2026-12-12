// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import javax.swing.*;

/**
 * The pointer (Mark, 17 Nov 2026: "like on BGA ... a free-form indicator that can point to any window"). Alt + click
 * (Option + click on a Mac) anywhere in the module's windows turns your pointer on; it follows your mouse on the other
 * players' screens as a pointing finger with your name, starting with a flash. Holding Alt / Option flashes it (and keeps
 * it flashing while held); Alt / Option + click again turns it off. On the battlefield it follows the board (whatever the
 * other player's zoom, pan or view side); elsewhere it goes to the same place in the same kind of window.
 * Each flash is also written into the game's log (by email: shown when the log is stepped through, a display option, on
 * by default). From CCN UE (Mark, 17 Nov 2026), made game-neutral for core: the module supplies {@link Link} (sending,
 * the log mark, its player's name), {@link Board} (board fractions) and {@link #mainPanel} / {@link #ownPackages}.
 */
public final class Pointer {
  private Pointer() {}

  /** What the module supplies: sending (never logged), the log mark, and this player's name. */
  public interface Link {
    void send(String where, double x, double y, boolean flash, boolean on);
    void mark(String where, double x, double y);
    String me();
  }

  /** The battlefield, as the pointer needs it: fractions of the whole board, whatever the zoom, pan or view side. */
  public interface Board {
    JComponent component();
    /** The fraction of the battlefield under a point on the component, or null. */
    double[] toFraction(Point p);
    /** The point on the component for a fraction of the battlefield, or null. */
    Point fromFraction(double fx, double fy);
  }
  /** The game's main panel class (its window is "the main window" wherever its other parts are). */
  public static Class<?> mainPanel;
  /** The packages whose components name a window's kind (the game's ui and core's). */
  public static String[] ownPackages = { "ccue.ui." };

  static Link link;
  /** Told when this player turns his pointer on or off (the panel says so). */
  public static java.util.function.Consumer<Boolean> onToggle;
  static boolean on, alt;
  static long lastSend;
  static String where; static double px, py;
  /** The battlefield (board positions go by the board, not the screen). */
  public static Board board;

  public static void install(Link l) {
    if (link != null) { link = l; return; }
    link = l;
    Toolkit.getDefaultToolkit().addAWTEventListener(Pointer::safeEvent, AWTEvent.MOUSE_EVENT_MASK | AWTEvent.MOUSE_MOTION_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
  }
  public static boolean isOn() { return on; }

  /** The pointer is a courtesy: whatever goes wrong in it must never reach the player as an error. */
  static void safeEvent(AWTEvent ev) { try { event(ev); } catch (RuntimeException | Error x) { if (x instanceof VirtualMachineError) throw (Error) x; } }
  static void event(AWTEvent ev) {
    if (link == null) return;
    if (ev instanceof MouseEvent) {
      MouseEvent e = (MouseEvent) ev;
      if (!(e.getComponent() instanceof Component) || e.getComponent() instanceof JWindow && ((JWindow) e.getComponent()).getName() != null && ((JWindow) e.getComponent()).getName().equals(View.NAME)) return;
      if (e.getID() == MouseEvent.MOUSE_CLICKED && SwingUtilities.isLeftMouseButton(e) && e.isAltDown() && e.getClickCount() == 1) {
        on = !on; alt = false;
        if (onToggle != null) onToggle.accept(on);
        // your own cue: the pointing-hand cursor over the module's windows while it is on (Mark, 17 Nov 2026, Czarnowo
        // [t4.3.110]: "no sign of the pointer" in a test alone; the finger itself shows only on the other players' screens)
        for (Window w : Window.getWindows()) if (w.isShowing() && !View.NAME.equals(w.getName())) w.setCursor(on ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
        if (!locate(e)) return;
        link.send(where, px, py, on, on);   // starting with a flash
        if (on) link.mark(where, px, py);
        return;
      }
      if (on && (e.getID() == MouseEvent.MOUSE_MOVED || e.getID() == MouseEvent.MOUSE_DRAGGED)) {
        long now = System.currentTimeMillis();
        if (now - lastSend < 90) return;   // about ten a second
        if (!locate(e)) return;
        lastSend = now;
        link.send(where, px, py, alt || e.isAltDown(), true);
      }
      return;
    }
    if (ev instanceof KeyEvent && on) {
      KeyEvent k = (KeyEvent) ev;
      if (k.getKeyCode() != KeyEvent.VK_ALT) return;
      if (k.getID() == KeyEvent.KEY_PRESSED && !alt) { alt = true; if (where != null) { link.send(where, px, py, true, true); link.mark(where, px, py); } }
      if (k.getID() == KeyEvent.KEY_RELEASED && alt) { alt = false; if (where != null) link.send(where, px, py, false, true); }
    }
  }

  /** Where the mouse is, as the other players' screens can find it: on the board, or in a kind of window. */
  static boolean locate(MouseEvent e) {
    Component c = e.getComponent();
    // (Nick Parry, 17 Nov 2026, 0.1.170: a click on a window being closed at the game's end threw "Destination
    // component not connected to component tree hierarchy": only components still on screen are located)
    if (c == null || !c.isShowing()) return false;
    Point sp = e.getLocationOnScreen();
    JComponent b = board == null ? null : board.component();
    if (b != null && b.isShowing()) {
      Point bp = new Point(sp); SwingUtilities.convertPointFromScreen(bp, b);
      if (bp.x >= 0 && bp.y >= 0 && bp.x < b.getWidth() && bp.y < b.getHeight() && SwingUtilities.getWindowAncestor(c) == SwingUtilities.getWindowAncestor(b)) {
        double[] f = board.toFraction(bp);
        if (f != null) { where = "B"; px = f[0]; py = f[1]; return true; }
      }
    }
    Window w = c instanceof Window ? (Window) c : SwingUtilities.getWindowAncestor(c);
    if (w == null) return false;
    JRootPane rp = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getRootPane() : null;
    Component base = rp != null ? rp : w;
    Point q = new Point(sp); SwingUtilities.convertPointFromScreen(q, base);
    if (base.getWidth() <= 0 || base.getHeight() <= 0) return false;
    where = "W:" + key(w); px = q.x / (double) base.getWidth(); py = q.y / (double) base.getHeight();
    return true;
  }

  /** A window's kind, the same on every player's screen: the module's own panel in it, or the window's class. */
  static String key(Window w) {
    if (holds(w, 0)) return "GamePanel";   // the main window: wherever its other parts are
    String k = firstOwn(w, 0);
    return k != null ? k : w.getClass().getSimpleName();
  }
  static boolean holds(Component c, int depth) {
    if (mainPanel != null && mainPanel.isInstance(c)) return true;
    if (depth > 10 || !(c instanceof Container)) return false;
    for (Component ch : ((Container) c).getComponents()) if (holds(ch, depth + 1)) return true;
    return false;
  }
  static String firstOwn(Component c, int depth) {
    if (depth > 0) {
      String n = c.getClass().getName();
      for (String pk : ownPackages) if (n.startsWith(pk)) return c.getClass().getSimpleName();
      if (n.endsWith(".Chatter")) return "Chatter";
    }
    if (depth > 8 || !(c instanceof Container)) return null;
    if (mainPanel != null && mainPanel.isInstance(c)) return "GamePanel";
    for (Component ch : ((Container) c).getComponents()) { String k = firstOwn(ch, depth + 1); if (k != null) return k; }
    return null;
  }

  // ---------------------------------------------------------------- the other players' pointers, shown here

  /** Shows another player's pointer: a pointing finger with his name, in a small window of its own over any window. */
  public static void show(String who, String where, double x, double y, boolean flash, boolean visible) {
    SwingUtilities.invokeLater(() -> View.show(who, where, x, y, flash, visible));
  }
  /** A flash from the log (stepping through a game sent by email): shown for a few seconds, then gone. */
  public static void markFromLog(String who, String where, double x, double y) {
    SwingUtilities.invokeLater(() -> { View v = View.show(who, where, x, y, true, true); if (v != null) v.hideAfter(3200); });
  }

  /** Where on this screen a place sent by another player is, or null when it has no such window here. */
  /** The module's window the last place found is in (the pointer's window is owned by it, so it never floats over
   *  another program's windows: Mark, 17 Nov 2026, "the pointer floats even above windows that have nothing to do with
   *  the module (e.g. Discord)"). */
  static Window placeWindow;
  static Point screenPoint(String where, double x, double y) {
    placeWindow = null;
    if ("B".equals(where)) {
      JComponent b = board == null ? null : board.component(); if (b == null || !b.isShowing()) return null;
      Point p = board.fromFraction(x, y); if (p == null) return null;
      SwingUtilities.convertPointToScreen(p, b); placeWindow = SwingUtilities.getWindowAncestor(b); return p;
    }
    if (where == null || !where.startsWith("W:")) return null;
    String k = where.substring(2);
    Window main = null;
    for (Window w : Window.getWindows()) {
      if (!w.isShowing() || View.NAME.equals(w.getName())) continue;
      String wk = key(w);
      if (wk.equals("GamePanel") && main == null) main = w;
      if (wk.equals(k)) {
        Component base = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getRootPane() : w;
        Point p = new Point((int) Math.round(x * base.getWidth()), (int) Math.round(y * base.getHeight()));
        SwingUtilities.convertPointToScreen(p, base); placeWindow = w; return p;
      }
    }
    if (main != null) {   // that window is not open here: the main window, at the same place
      Component base = main instanceof RootPaneContainer ? ((RootPaneContainer) main).getRootPane() : main;
      Point p = new Point((int) Math.round(x * base.getWidth()), (int) Math.round(y * base.getHeight()));
      SwingUtilities.convertPointToScreen(p, base); placeWindow = main; return p;
    }
    return null;
  }

  static final class View extends JWindow {
    static final String NAME = "ccue.pointer";
    /** One window per player and per module window it is shown over (an owned window stays just above its owner, and
     *  goes behind another program's windows with it; it is never on top of everything). */
    static final java.util.Map<String, java.util.Map<Window, View>> views = new java.util.HashMap<>();
    static View show(String who, String where, double x, double y, boolean flash, boolean visible) {
      String k = who == null ? "" : who;
      java.util.Map<Window, View> mine = views.computeIfAbsent(k, z -> new java.util.WeakHashMap<>());
      Point p = visible ? screenPoint(where, x, y) : null; Window owner = p == null ? null : placeWindow;
      View use = null;
      for (java.util.Iterator<java.util.Map.Entry<Window, View>> it = mine.entrySet().iterator(); it.hasNext(); ) {
        java.util.Map.Entry<Window, View> e = it.next();
        if (e.getKey() == owner) { use = e.getValue(); continue; }
        e.getValue().setVisible(false);
        if (!e.getKey().isDisplayable()) { e.getValue().dispose(); it.remove(); }   // its window closed
      }
      if (owner == null) return null;
      if (use == null) { use = new View(k, owner); mine.put(owner, use); }
      use.update(p, flash);
      return use;
    }
    final String who; boolean flash; long flashFrom, last;
    final javax.swing.Timer tick = new javax.swing.Timer(40, e -> { if (System.currentTimeMillis() - last > 90_000) setVisible(false); repaint(); if (!isVisible()) ((javax.swing.Timer) e.getSource()).stop(); });
    javax.swing.Timer hideTimer;
    static final int W = 190, H = 110, TIPX = 40, TIPY = 40;   // the fingertip's place in the window
    View(String who, Window owner) {
      super(owner);
      this.who = who; setName(NAME);
      setFocusableWindowState(false);
      try { setBackground(new Color(0, 0, 0, 0)); } catch (UnsupportedOperationException e) { }
      setSize(W, H);
      setContentPane(new JComponent() { @Override protected void paintComponent(Graphics g) { paintPointer((Graphics2D) g); } });
      // shaped to the finger, its rings and the name: on a screen without translucent windows nothing else is covered
      try {
        Area a = new Area(new Ellipse2D.Double(TIPX - 40, TIPY - 40, 80, 80));
        AffineTransform t = new AffineTransform(); t.translate(TIPX, TIPY); t.rotate(-Math.PI / 5);
        a.add(new Area(t.createTransformedShape(finger()).getBounds2D()));
        if (!who.isEmpty()) {
          java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
          Graphics2D g = im.createGraphics(); g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13)); FontMetrics fm = g.getFontMetrics();
          int lw = Math.min(W - TIPX - 28, fm.stringWidth(who) + 14), y = TIPY + 58 - fm.getAscent() - 3; g.dispose();
          a.add(new Area(new Rectangle(TIPX + 28, y, lw, fm.getHeight() + 6)));
        }
        setShape(a);
      } catch (UnsupportedOperationException | IllegalComponentStateException e) { }
    }
    static Path2D finger() {
      Path2D f = new Path2D.Double();
      f.moveTo(-4, 0); f.quadTo(0, -4, 4, 0); f.lineTo(4, 22);                 // the index finger
      f.quadTo(9, 18, 13, 22); f.quadTo(18, 19, 21, 24); f.quadTo(26, 22, 28, 28);   // the folded fingers' knuckles
      f.lineTo(28, 40); f.quadTo(24, 52, 12, 52); f.lineTo(2, 52); f.quadTo(-10, 50, -12, 38);
      f.lineTo(-14, 30); f.quadTo(-14, 25, -9, 26); f.lineTo(-4, 31); f.closePath();   // the thumb, and back to the finger
      return f;
    }
    void update(Point p, boolean fl) {
      if (hideTimer != null) { hideTimer.stop(); hideTimer = null; }
      if (fl && !flash) flashFrom = System.currentTimeMillis();
      flash = fl; last = System.currentTimeMillis();
      setLocation(p.x - TIPX, p.y - TIPY);
      if (!isVisible()) setVisible(true);
      tick.start(); repaint();
    }
    void hideAfter(int ms) { hideTimer = new javax.swing.Timer(ms, e -> setVisible(false)); hideTimer.setRepeats(false); hideTimer.start(); }
    void paintPointer(Graphics2D g) {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      long now = System.currentTimeMillis();
      if (flash) {   // rings pulsing out from the fingertip
        for (int k = 0; k < 2; k++) {
          double ph = (((now - flashFrom) / 700.0) + k * 0.5) % 1.0, rr = 8 + 30 * ph;
          g.setStroke(new BasicStroke(4f)); g.setColor(new Color(235, 30, 30, (int) (220 * (1 - ph))));
          g.draw(new Ellipse2D.Double(TIPX - rr, TIPY - rr, rr * 2, rr * 2));
        }
      }
      // the finger: a hand pointing up and to the left, its tip at (TIPX, TIPY)
      AffineTransform at = g.getTransform();
      g.translate(TIPX, TIPY); g.rotate(-Math.PI / 5);
      Path2D f = finger();
      g.setColor(new Color(0, 0, 0, 70)); g.translate(2, 2); g.fill(f); g.translate(-2, -2);
      g.setColor(new Color(255, 236, 214)); g.fill(f);
      g.setStroke(new BasicStroke(2f)); g.setColor(new Color(150, 40, 30)); g.draw(f);
      g.setTransform(at);
      if (!who.isEmpty()) {
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13)); FontMetrics fm = g.getFontMetrics();
        int w = fm.stringWidth(who), x = TIPX + 34, y = TIPY + 58;
        g.setColor(new Color(150, 30, 25, 225)); g.fill(new RoundRectangle2D.Double(x - 6, y - fm.getAscent() - 2, w + 12, fm.getHeight() + 4, 10, 10));
        g.setColor(Color.WHITE); g.drawString(who, x, y);
      }
    }
  }
}
