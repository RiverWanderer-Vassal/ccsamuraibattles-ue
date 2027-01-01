package ccsbue.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * The block pictures of the Blocks view (flat and tilted) as GMT's blocks: the module's block art keeps its top and side,
 * but its face is refilled with the block's colour and the label drawn on it less 1 mm all round, with no outline (core
 * PieceSizes.onBlock / labelOnBlock, v0.198.1; Mark 30 Dec 2026: "labels should fill the block with a standard margin -
 * there is no required for the label outline"). A Leader's face is made GMT's height for its width, 16 x 21 mm or
 * 21 x 26 mm (Mark 30 Dec 2026: "confirms that the leader blocks comply"); the art's face stands 16 x 19.1 and 21 x 27.8.
 */
final class BlockFaces {
  private BlockFaces() {}
  private static final Map<String, BufferedImage> CACHE = new HashMap<>();
  private static final Map<BufferedImage, double[]> LABELS = new java.util.IdentityHashMap<>();
  /** Where the label lies on a picture made here (x, y, w, h in its pixels), its pixels a millimetre and the block's
   *  colour (ARGB, as a double); null if not made here. */
  static synchronized double[] label(BufferedImage im) { return LABELS.get(im); }

  /** The art file's block, relabelled for a face of wMm x hMm (the label's height follows hMm when hMm > 0). */
  static synchronized BufferedImage of(String file, BufferedImage art, double wMm, double hMm) {
    if (art == null) return null;
    return CACHE.computeIfAbsent(file + "|" + wMm + "|" + hMm, k -> make(art, wMm, hMm));
  }

  static boolean dark(int c, int ref) {
    int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255, R = (ref >> 16) & 255, G = (ref >> 8) & 255, B = ref & 255;
    return Math.abs(r - R) + Math.abs(g - G) + Math.abs(b - B) < 40;
  }

  static BufferedImage make(BufferedImage art, double wMm, double hMm) {
    int w = art.getWidth(), h = art.getHeight(), line = art.getRGB(0, h / 2);
    // the outline's width (left edge), the face's right edge and its top, from the art
    int f = 0; while (f < w / 4 && dark(art.getRGB(f, h / 2), line)) f++;
    int y6 = (int) (h * 0.6), xr = f; while (xr < w && !dark(art.getRGB(xr, y6), line)) xr++;
    int x4 = Math.max(f, (xr - f) / 4), yt = f; while (yt < h / 3 && dark(art.getRGB(x4, yt), line)) yt++;   // past the top outline
    while (yt < h / 3 && !dark(art.getRGB(x4, yt), line)) yt++;   // the block's top
    if (xr >= w || yt >= h / 3) return art;
    int fr = 0; while (xr + fr < w && dark(art.getRGB(xr + fr, y6), line)) fr++;   // the outline between face and side
    int ft = 0; while (yt + ft < h && dark(art.getRGB(x4, yt + ft), line)) ft++;   // the outline between top and face
    int fb0 = 0; while (fb0 < h / 4 && dark(art.getRGB(x4, h - 1 - fb0), line)) fb0++;   // the bottom outline
    int colour = art.getRGB(x4, (f + yt) / 2);   // the block's colour, from its top
    int outW = xr + fr, faceT = yt;
    BufferedImage sky = art.getSubimage(f, yt + ft, xr - f, h - fb0 - (yt + ft));
    // a Leader: the face made GMT's height for its width (rows repeated or left out at the middle of the face)
    int wantFaceH = hMm > 0 ? (int) Math.round(outW * hMm / wMm) : h - faceT;
    int dy = wantFaceH - (h - faceT), H = h + dy, mid = (faceT + h) / 2;
    BufferedImage out = new BufferedImage(w, H, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.drawImage(art, 0, 0, w, mid, 0, 0, w, mid, null);
    if (dy >= 0) {
      for (int i = 0; i < dy; i++) g.drawImage(art, 0, mid + i, w, mid + i + 1, 0, mid, w, mid + 1, null);
      g.drawImage(art, 0, mid + dy, w, H, 0, mid, w, h, null);
    } else g.drawImage(art, 0, mid, w, H, 0, mid - dy, w, h, null);
    // the face inside its outline in the block's colour; the label on it 1 mm in from the outline, no outline of its own
    int skyX = f, skyY = yt + ft, skyW = xr - f, skyH = H - fb0 - skyY;
    g.setColor(new Color(colour, true)); g.fillRect(skyX, skyY, skyW, skyH);
    double pxPerMm = outW / wMm;
    double[] r = ccue.ui.PieceSizes.labelOnBlock(skyX, skyY, skyW, skyH, pxPerMm);
    BufferedImage label = ccue.ui.PieceSizes.onBlock(sky, skyW / pxPerMm, skyH / pxPerMm);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.drawImage(label, (int) Math.round(r[0]), (int) Math.round(r[1]), (int) Math.round(r[2]), (int) Math.round(r[3]), null);
    g.dispose();
    LABELS.put(out, new double[] { r[0], r[1], r[2], r[3], pxPerMm, colour });
    return out;
  }
}
