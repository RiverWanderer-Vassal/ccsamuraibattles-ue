// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.regex.*;
import javax.imageio.ImageIO;

/**
 * The Guest Module's scenario maps (Mark, 15 Nov 2026): not carried in the module (it would be far too large) but
 * fetched from the scenario's page on commandsandcolors.net the first time it is browsed, and kept in
 * <logs folder>/cache/<code>.png (or .jpg). The page's map is its largest picture (at least 400 pixels wide). A page with
 * no map is remembered (<code>.none) for a week so it is not asked again on every visit. Offline: no picture, the
 * scenario's details still show.
 */
public final class MapCache {
  private MapCache() { }
  /** The cache folder (set by the module: the logs folder's cache). */
  public static File dir = new File(ccue.vassal.LogFolders.forGame("Samurai Battles", "CCSBUE Logs"), "cache");
  private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "ccsbue-maps"); t.setDaemon(true); return t; });
  private static final Set<String> asking = ConcurrentHashMap.newKeySet();

  /** The cached map, or null (and, given a page, a fetch in the background that calls back on the screen's thread). */
  public static BufferedImage get(String code, String pageUrl, Consumer<BufferedImage> whenFetched) {
    for (String ext : new String[] { ".png", ".jpg" }) {
      File f = new File(dir, code + ext);
      if (f.isFile()) try { BufferedImage im = ImageIO.read(f); if (im != null) return im; } catch (IOException e) { }
    }
    File none = new File(dir, code + ".none");
    if (none.isFile() && System.currentTimeMillis() - none.lastModified() < 7L * 24 * 3600 * 1000) return null;
    if (pageUrl != null && asking.add(code)) POOL.submit(() -> {
      try {
        BufferedImage im = fetch(code, pageUrl);
        if (im != null && whenFetched != null) javax.swing.SwingUtilities.invokeLater(() -> whenFetched.accept(im));
      } finally { asking.remove(code); }
    });
    return null;
  }

  /** Fetch the page, find its map, keep it. */
  static BufferedImage fetch(String code, String pageUrl) {
    try {
      String html = read(pageUrl);
      BufferedImage best = null; byte[] bestBytes = null; String bestExt = ".jpg";
      for (String src : images(html, pageUrl)) {
        byte[] b; try { b = bytes(src); } catch (IOException e) { continue; }
        BufferedImage im = ImageIO.read(new ByteArrayInputStream(b));
        if (im == null || im.getWidth() < 400) continue;
        if (best == null || (long) im.getWidth() * im.getHeight() > (long) best.getWidth() * best.getHeight()) { best = im; bestBytes = b; bestExt = src.toLowerCase(Locale.ROOT).contains(".png") ? ".png" : ".jpg"; }
      }
      dir.mkdirs();
      if (best == null) { new File(dir, code + ".none").createNewFile(); return null; }
      try (OutputStream o = new FileOutputStream(new File(dir, code + bestExt))) { o.write(bestBytes); }
      return best;
    } catch (IOException | RuntimeException e) { return null; }   // offline, or the site down: try again next time
  }

  /** The pictures on a page, as absolute addresses, in page order (img src, and links straight to a picture). */
  static List<String> images(String html, String base) {
    List<String> l = new ArrayList<>();
    Matcher m = Pattern.compile("(?i)<img[^>]+src\\s*=\\s*[\"']([^\"']+)[\"']|<a[^>]+href\\s*=\\s*[\"']([^\"']+\\.(?:jpe?g|png|gif))[\"']").matcher(html);
    while (m.find()) {
      String s = m.group(1) != null ? m.group(1) : m.group(2);
      try { String abs = new URL(new URL(base), s.replace("&amp;", "&")).toString(); if (!l.contains(abs) && !abs.toLowerCase(Locale.ROOT).matches(".*\\.(svg|ico)(\\?.*)?$")) l.add(abs); } catch (MalformedURLException e) { }
    }
    return l;
  }
  static String read(String url) throws IOException { return new String(bytes(url), StandardCharsets.UTF_8); }
  static byte[] bytes(String url) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setConnectTimeout(8000); c.setReadTimeout(15000); c.setRequestProperty("User-Agent", "CCSBue Guest Module");
    c.setInstanceFollowRedirects(true);
    try (InputStream in = c.getInputStream()) { return in.readAllBytes(); }
  }
}
