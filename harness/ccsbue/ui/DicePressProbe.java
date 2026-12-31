package ccsbue.ui;

import java.awt.Point;
import java.awt.geom.Rectangle2D;

/** For CCSBHarness -DdicePress: dice on the battlefield take a press only on a die or the caption (core DiceLanding.pressed,
 *  v0.202.0), so a unit inside the dice's outer box but off the dice keeps its press. Run on the Swing thread after a paint. */
public final class DicePressProbe {
  /** {parts, points in the outer box off the parts, of those on a unit, wrong (a gap point taken by the dice or a part refused)}, or null with no dice. */
  public static int[] probe(BoardCanvas b, ccsbue.engine.Game g) {
    if (b.cwBounds == null || b.cwParts == null || b.cwParts.size() < 2) return null;
    int gap = 0, onUnit = 0, bad = 0;
    for (int x = 0; x < b.getWidth(); x += 4) for (int y = 0; y < b.getHeight(); y += 4) {
      if (!b.hitsUpright(b.cwBounds, x, y)) continue;
      Point p = new Point(x, y);
      boolean onPart = false; for (Rectangle2D r : b.cwParts) if (b.hitsUpright(r, x, y)) onPart = true;
      if (onPart) { if (!b.cwHit(p)) bad++; continue; }
      gap++;
      if (b.cwHit(p)) bad++;
      ccsbue.engine.Board.Hex h = b.hexAt(p);
      if (h != null && (g.unitAt(h) != null || g.leaderAt(h) != null)) onUnit++;
    }
    return new int[] { b.cwParts.size(), gap, onUnit, bad };
  }
}
