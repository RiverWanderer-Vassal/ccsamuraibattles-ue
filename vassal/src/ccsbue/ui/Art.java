// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import javax.imageio.ImageIO;

/** Image cache. The loader maps a file name (e.g. "car_inf_hv.png") to a stream: VASSAL's archive, or a folder. */
public final class Art {
  private static Function<String, InputStream> loader = n -> { InputStream in = Art.class.getResourceAsStream("/art/" + n); return in != null ? in : Art.class.getResourceAsStream("/images/" + n); };
  private static final Map<String, BufferedImage> cache = new HashMap<>();
  private static final BufferedImage MISSING = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

  private Art() {}
  public static void setLoader(Function<String, InputStream> l) { loader = l; cache.clear(); }

  /** A raw resource stream (caller closes), or null. */
  public static InputStream stream(String name) { try { return loader.apply(name); } catch (Exception e) { return null; } }

  /** A text resource (e.g. card_layout.json), or null. */
  public static String text(String name) {
    try (InputStream in = loader.apply(name)) {
      return in == null ? null : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    } catch (Exception e) { return null; }
  }

  /** A picture read afresh and not kept (a big player aid sheet: only while its viewer shows it), or null. */
  public static BufferedImage fresh(String name) {
    try (InputStream in = loader.apply(name)) { return in == null ? null : ImageIO.read(in); } catch (Exception e) { return null; }
  }
  /** A picture's size without reading its pixels, or null when it is not in the module. */
  public static java.awt.Dimension size(String name) {
    try (InputStream in = loader.apply(name)) {
      if (in == null) return null;
      try (javax.imageio.stream.ImageInputStream ii = ImageIO.createImageInputStream(in)) {
        java.util.Iterator<javax.imageio.ImageReader> rs = ImageIO.getImageReaders(ii); if (!rs.hasNext()) return null;
        javax.imageio.ImageReader r = rs.next();
        try { r.setInput(ii); return new java.awt.Dimension(r.getWidth(0), r.getHeight(0)); } finally { r.dispose(); }
      }
    } catch (Exception e) { return null; }
  }

  public static BufferedImage get(String name) {
    BufferedImage b = cache.get(name);
    if (b != null) return b == MISSING ? null : b;
    try (InputStream in = loader.apply(name)) {
      b = in == null ? null : ImageIO.read(in);
    } catch (Exception e) { b = null; }
    if (b != null) b = LeaderMarks.mark(name, b);
    cache.put(name, b == null ? MISSING : b);
    return b;
  }
}
