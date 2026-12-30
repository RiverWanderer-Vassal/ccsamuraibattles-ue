package ccsbue.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

/**
 * A Leader's symbol as GMT's Reference Card prints it: a white circle (foot Leader), star (mounted Leader) or diamond
 * (Army Commander) with a clear black outline. The module's Leader stickers carry the symbol small and plain white, hard
 * to see on the sky (Mark, 30 Dec 2026: "CCSB Inf leader circle, cav leader star - thus"), so it is drawn again, larger
 * and outlined, over the sticker's own, everywhere the sticker is shown.
 */
final class LeaderMarks {
  private LeaderMarks() {}
  enum Mark { CIRCLE, STAR, DIAMOND }

  static Mark of(String file) {
    switch (file) {
      case "FootLeader.png": case "Red-ArmyLeader.png": return Mark.CIRCLE;
      case "MountedLeader.png": case "Red-MountedLeader.png": return Mark.STAR;
      case "Army Leader.png": case "Army Leader Blue.png": return Mark.DIAMOND;
      default: return null;
    }
  }

  /** The sticker with its symbol drawn again, larger and outlined; other pictures unchanged. */
  static BufferedImage mark(String file, BufferedImage im) {
    Mark m = of(file);
    if (m == null) return im;
    int w = im.getWidth(), h = im.getHeight();
    // the sticker's own symbol: the near-white pixels in the upper right
    int x0 = w, x1 = -1, y0 = h, y1 = -1;
    for (int y = 0; y < h * 45 / 100; y++)
      for (int x = w / 2; x < w; x++) {
        int c = im.getRGB(x, y), r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        if (Math.min(r, Math.min(g, b)) > 230) { x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
      }
    if (x1 < 0) return im;
    double cx = (x0 + x1 + 1) / 2.0, cy = (y0 + y1 + 1) / 2.0, d = w * 0.2;
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.drawImage(im, 0, 0, null);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    Shape s = shape(m, cx, cy, d);
    g.setColor(Color.WHITE); g.fill(s);
    g.setColor(Color.BLACK); g.setStroke(new BasicStroke((float) (d * 0.09), BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER)); g.draw(s);
    g.dispose();
    return out;
  }

  static Shape shape(Mark m, double cx, double cy, double d) {
    double r = d / 2;
    switch (m) {
      case CIRCLE: return new Ellipse2D.Double(cx - r, cy - r, d, d);
      case DIAMOND: {
        Path2D p = new Path2D.Double();
        p.moveTo(cx, cy - r * 1.2); p.lineTo(cx + r * 0.72, cy); p.lineTo(cx, cy + r * 1.2); p.lineTo(cx - r * 0.72, cy); p.closePath();
        return p;
      }
      default: {
        Path2D p = new Path2D.Double();
        double ro = r * 1.15, ri = ro * 0.42, oy = r * 0.1;
        for (int i = 0; i < 10; i++) {
          double a = -Math.PI / 2 + i * Math.PI / 5, rr = i % 2 == 0 ? ro : ri;
          double x = cx + rr * Math.cos(a), y = cy + oy + rr * Math.sin(a);
          if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.closePath();
        return p;
      }
    }
  }
}
