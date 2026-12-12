// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccue.engine.Side;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.ImageOutputStream;

/**
 * Build tool (tools/package.sh --guest; never in a module): the Guest Module's browse catalogue (ccancients-ue #20,
 * Mark 14 Nov 2026). For each scenario: a browse text with its header (code, collection, names, sides, commanders, cards,
 * banners, special-rule text, open TODOs and unit counts) and no units, Leaders or terrain; its battle notes; and a
 * 640-pixel preview picture. Args: scenarios-dir art-dir out-dir.
 */
public final class BrowseCatalogue {
  static final Set<String> KEEP = new HashSet<>(Arrays.asList("code", "collection", "name", "date", "board", "side", "banners", "rule"));
  public static void main(String[] a) throws Exception {
    Path src = Paths.get(a[0]), out = Paths.get(a[2]); Files.createDirectories(out);
    Standalone.setArt(a[1]);
    // a[3] (optional): the codes the Guest lists, as a pattern (CCSB: the first scenario, G01)
    java.util.regex.Pattern only = a.length > 3 ? java.util.regex.Pattern.compile(a[3]) : null;
    for (String f : new String[] { "catalogue.tsv", "pages.tsv", "links.tsv" }) if (Files.exists(src.resolve(f))) {
      List<String> rows = Files.readAllLines(src.resolve(f), StandardCharsets.UTF_8), kept = new ArrayList<>();
      for (int i = 0; i < rows.size(); i++) if (i == 0 || only == null || only.matcher(rows.get(i).split("\t", 2)[0]).matches()) kept.add(rows.get(i));
      Files.write(out.resolve(f), (String.join("\n", kept) + "\n").getBytes(StandardCharsets.UTF_8));
    }
    int n = 0; long bytes = 0;
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(src, "*.txt")) {
      for (Path p : ds) {
        String fn = p.getFileName().toString();
        if (only != null && !only.matcher(fn.replaceAll("(\\.notes)?\\.txt$", "")).matches()) continue;
        if (fn.endsWith(".notes.txt")) { Files.copy(p, out.resolve(fn), StandardCopyOption.REPLACE_EXISTING); continue; }
        String text = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
        Scenario sc; try { sc = Scenario.parse(text); } catch (RuntimeException e) { continue; }
        StringBuilder b = new StringBuilder();
        for (String line : text.split("\n")) {
          String k = line.contains(":") ? line.substring(0, line.indexOf(':')).trim() : "";
          if (KEEP.contains(k) || line.startsWith("# TODO")) b.append(line).append('\n');
        }
        Set<String> todo = new HashSet<>(); for (String line : text.split("\n")) if (line.startsWith("# TODO")) todo.add(line.substring(7).trim());
        for (String pr : sc.problems) if (!todo.contains(pr)) b.append("# TODO ").append(pr).append('\n');   // problems found in the layout
        for (Side s : Side.values()) { int u = 0; for (Scenario.UnitDef d : sc.units) if (d.side == s) u++; b.append("#units ").append(s.name()).append(' ').append(u).append('\n'); }
        Files.write(out.resolve(fn), b.toString().getBytes(StandardCharsets.UTF_8));
        // no preview pictures in the module: the Guest fetches each map from commandsandcolors.net and caches it (Mark, 15 Nov 2026)
        n++;
      }
    }
    System.out.println("browse catalogue: " + n + " scenarios");
  }
}
