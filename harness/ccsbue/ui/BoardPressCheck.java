// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccsbue.engine.Board.Hex;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Which hex a press means, against what is drawn there (core v0.252.0 PressCheck; Mark, 2 Jan 2027: "a pervasive issue
 * with associated mappings not aligning to the geometry of the tilted board"). Every pixel of the battlefield is pressed
 * through the board's own hexAt: on a drawn piece it must give that piece's hex, on open ground the ground's hex. Every
 * view (Blocks, One block, Labels, Figures), flat and tilted at 28, 45 and 70 degrees, on Nagashino's opening (Samurai
 * Battles has no Epic or Grand Battle boards); more than 1% wrong in either class fails (Figures tilted at 28 degrees:
 * 1.5% on pieces, the thin spears; see main).
 * Prints ALL OK.  xvfb-run java -Dccsbue.art=art -cp <classes>:engine/src:$V/* ccsbue.ui.BoardPressCheck [picture folder]
 * (-Dviews=BLOCKS,ONE,LABELS,FIGURES -Ddegs=0,28,45,70 to run some; -Dwhy=true / -Dwho=true say what the wrong presses met)
 */
public final class BoardPressCheck {
  /** The allowance for Figures tilted at 28 degrees, presses on pieces (see main). */
  static final double SPEARS = 0.015;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false); ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, false);
    String out = a.length > 0 ? a[0] : null;
    String scen = System.getProperty("scen", "G01");
    int fails = 0, runs = 0;
    for (String pk : System.getProperty("views", "BLOCKS,ONE,LABELS,FIGURES").split(",")) for (double deg : Arrays.stream(System.getProperty("degs", "0,28,45,70").split(",")).mapToDouble(Double::parseDouble).toArray()) {
      String tag = pk + (deg == 0 ? " flat" : " tilted " + (int) deg);
      Game g = new Game(Scenario.parse(Scenarios.text(scen)), new Random(1)); g.start();
      Object[] h = new Object[1];
      SwingUtilities.invokeAndWait(() -> h[0] = panel(pk, deg, g));
      BoardCanvas b = ((GamePanel) h[0]).board;
      if (deg > 0 && !b.tilting()) { System.out.println("n/a   " + tag + ": the Labels view always lies flat (core PieceSizes.tiltFor)"); continue; }
      GamePanel gp = (GamePanel) h[0];
      for (int q = 0; q < 300 && (q < 5 || gp.flipPending()); q++) { Thread.sleep(20); SwingUtilities.invokeAndWait(() -> { }); }   // hot seat: the battlefield turns for the side to play first
      settle(b);
      ccue.ui.PressCheck.Result r = ccue.ui.PressCheck.measure(new ccue.ui.PressCheck.Board<Hex>() {
        public BufferedImage paint() { return shot(b); }
        public List<Hex> occupied() {
          List<Hex> hs = new ArrayList<>();
          for (Hex x : g.board.allHexes()) if (g.unitAt(x) != null || g.leaderAt(x) != null) hs.add(x);
          hs.sort(Comparator.comparingDouble(x -> b.centre(x).getY()));   // the board's paint order (BoardCanvas.paintPieces)...
          Collections.reverse(hs);   // ...backwards: the last drawn first, so a piece under another's see-through base stays that one's
          return hs;
        }
        public void hide(Hex x, boolean hidden) { if (hidden) b.hiddenForTest.add(x); else b.hiddenForTest.remove(x); }
        public Hex ground(int x, int y) { return b.groundHex(x, y); }
        public Hex press(int x, int y) { return b.hexAt(new Point(x, y)); }
      });
      runs++;
      if (Boolean.getBoolean("who")) who(b, g);
      if (Boolean.getBoolean("why")) {   // what the wrong presses on pieces met: nothing recorded there, or another piece
        int none = 0, other = 0, onOpenPiece = 0, onOpenLeader = 0;
        for (int i = 0; i < r.wrong.length; i++) { if (r.wrong[i] == 0) continue; int x = i % r.width, y = i / r.width, id = b.hit.at(x, y);
          if (r.wrong[i] == 1) { if (id < 0) none++; else other++; } else { if (id >= 0 && g.piece(id).isLeader()) onOpenLeader++; else if (id >= 0) onOpenPiece++; } }
        System.out.println("      why: on a piece, nothing recorded " + none + ", another piece " + other + "; on open ground, a Leader " + onOpenLeader + ", a unit " + onOpenPiece);
      }
      // One stated allowance (core thread, 2 Jan 2027, option 1): Figures tilted at 28 degrees may get 1.5% of presses on
      // pieces wrong. There the soldiers' spears are about 20 px tall at 1x: dark on dark they change no pixel one can see,
      // light on dark they come out fainter than a pixel shows, so the measure and the press part by a pixel along them.
      // Every other view keeps core's 1%, and open ground keeps it here too.
      boolean spears = pk.equals("FIGURES") && deg == 28;
      boolean ok = spears ? r.pieceShare() <= SPEARS && r.openShare() <= ccue.ui.PressCheck.LIMIT : r.ok(); if (!ok) fails++;
      System.out.println((ok ? "ok    " : "FAIL  ") + tag + ": " + r);
      if (out != null) {
        BufferedImage base = shot(b);
        javax.imageio.ImageIO.write(ccue.ui.PressCheck.picture(base, r), "png", new java.io.File(out, "press-" + tag.replace(' ', '-') + ".png"));
        BufferedImage m = new BufferedImage(r.width, r.height, BufferedImage.TYPE_INT_RGB);   // the wrong pixels alone over a dimmed board
        for (int i = 0; i < r.wrong.length; i++) { int x = i % r.width, y = i / r.width, c = base.getRGB(x, y);
          m.setRGB(x, y, r.wrong[i] == 1 ? 0xff8000 : r.wrong[i] == 2 ? 0x00c0ff : ((c >> 2) & 0x3f3f3f)); }
        javax.imageio.ImageIO.write(m, "png", new java.io.File(out, "wrong-" + tag.replace(' ', '-') + ".png"));
      }
    }
    System.out.println(fails == 0 && runs > 0 ? "ALL OK (" + runs + " views)" : fails + " FAILED of " + runs);
    System.exit(fails == 0 && runs > 0 ? 0 : 1);
  }
  /** Debug: for presses on a piece that go to another piece, is the piece pressed in front of or behind the owner, and
   *  how did the owner's pixel change (darker only = its shadow). */
  static void who(BoardCanvas b, Game g) {
    BufferedImage base = shot(b); int w = base.getWidth(), h = base.getHeight(); int[] p0 = base.getRGB(0, 0, w, h, null, 0, w);
    List<Hex> occ = new ArrayList<>(); for (Hex x : g.board.allHexes()) if (g.unitAt(x) != null || g.leaderAt(x) != null) occ.add(x);
    occ.sort(Comparator.comparingDouble(x -> b.centre(x).getY())); Collections.reverse(occ);
    int[] owner = new int[w * h]; Arrays.fill(owner, -1); int[][] keep = new int[occ.size()][];
    for (int k = 0; k < occ.size(); k++) { b.hiddenForTest.add(occ.get(k)); int[] p1 = shot(b).getRGB(0, 0, w, h, null, 0, w); b.hiddenForTest.remove(occ.get(k));
      for (int i = 0; i < w * h; i++) if (owner[i] < 0 && p0[i] != p1[i] && pieceLike(p0[i], p1[i])) { owner[i] = k; } keep[k] = p1; }
    shot(b);
    int front = 0, behind = 0, darker = 0, noHit = 0;
    for (int i = 0; i < w * h; i++) { if (owner[i] < 0) continue; Hex got = b.hexAt(new Point(i % w, i / w)); Hex tr = occ.get(owner[i]); if (tr.equals(got)) continue;
      int id = b.hit.at(i % w, i / w); if (id < 0) { noHit++; continue; }
      int q = occ.indexOf(got); if (q >= 0 && q < owner[i]) front++; else behind++;
      int a = p0[i], c = keep[owner[i]][i]; if (((a >> 16) & 255) <= ((c >> 16) & 255) && ((a >> 8) & 255) <= ((c >> 8) & 255) && (a & 255) <= (c & 255)) darker++; }
    System.out.println("      who: pressed a piece drawn before the owner " + behind + " (of them the owner only darkened the pixel: " + darker + "), after it " + front + ", nothing recorded " + noHit);
  }
  static boolean pieceLike(int with, int without) {
    int r1 = (with >> 16) & 255, g1 = (with >> 8) & 255, b1 = with & 255, r0 = (without >> 16) & 255, g0 = (without >> 8) & 255, b0 = without & 255;
    if (Math.abs(r1 - r0) + Math.abs(g1 - g0) + Math.abs(b1 - b0) < 36) return false;
    if (r1 <= r0 && g1 <= g0 && b1 <= b0) { double qr = (r1 + 4.0) / (r0 + 4.0), qg = (g1 + 4.0) / (g0 + 4.0), qb = (b1 + 4.0) / (b0 + 4.0);
      if (Math.max(qr, Math.max(qg, qb)) - Math.min(qr, Math.min(qg, qb)) < 0.12) return false; }
    return true;
  }
  static GamePanel panel(String pk, double deg, Game g) {
    ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, pk.equals("FIGURES")); ViewOptions.setQuiet(ViewOptions.Opt.LABELS, pk.equals("LABELS"));
    ViewOptions.setQuiet(ViewOptions.Opt.ONE_BLOCK, pk.equals("ONE")); ViewOptions.setQuiet(ViewOptions.Opt.BLOCK_ICONS, false);
    ViewOptions.setQuiet(ViewOptions.Opt.TILT, deg > 0); ViewOptions.setQuiet(ViewOptions.Opt.LEADER_STANDARD, false);
    if (System.getProperty("bases") != null) ViewOptions.setQuiet(ViewOptions.Opt.FIGURE_BASES, Boolean.getBoolean("bases"));
    Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
    p.setSize(1440, 875); Standalone.layout(p); p.refresh();
    BoardCanvas b = p.board; b.userZoom = 1; b.panX = b.panY = 0;
    if (deg > 0) b.tilt.setElevation(deg);
    b.layoutView();
    return p;
  }
  /** Paint until two paints in a row are the same (the tilted board's sharp picture is made off the Swing thread after the
   *  first, and lands on a later paint). */
  static void settle(BoardCanvas b) throws Exception {
    BufferedImage last = shot(b);
    for (int q = 0; q < 40; q++) {
      for (int k = 0; k < 10; k++) { Thread.sleep(25); SwingUtilities.invokeAndWait(() -> { }); }
      BufferedImage now = shot(b);
      if (same(last, now)) return;
      last = now;
    }
    throw new IllegalStateException("the battlefield never settles");
  }
  static boolean same(BufferedImage a, BufferedImage b) {
    return java.util.Arrays.equals(a.getRGB(0, 0, a.getWidth(), a.getHeight(), null, 0, a.getWidth()), b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth()));
  }
  static BufferedImage shot(BoardCanvas b) {
    BufferedImage im = new BufferedImage(Math.max(1, b.getWidth()), Math.max(1, b.getHeight()), BufferedImage.TYPE_INT_RGB);
    Runnable r = () -> { Graphics2D gr = im.createGraphics(); b.paintComponent(gr); gr.dispose(); };
    try { if (SwingUtilities.isEventDispatchThread()) r.run(); else SwingUtilities.invokeAndWait(r); } catch (Exception e) { throw new RuntimeException(e); }
    return im;
  }
}
