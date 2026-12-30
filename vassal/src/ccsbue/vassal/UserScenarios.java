// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The player's own scenarios (core standards, "Save scenario and New scenario"; Full module only): plain scenario text
 * files in a folder beside the logs folder (Documents/CCSBUE Scenarios), listed in the scenario browser under "My
 * scenarios". A game started from one carries its text in the game (TextCmd), so other players need not have it.
 * As CCN UE 0.1.210's UserScenarios (a core candidate, cc-ue-core docs/seeding.md): no game types here.
 */
final class UserScenarios {
  private UserScenarios() { }
  /** The folder (made when first saved to). */
  static File folder() { return new File(new File(System.getProperty("user.home"), "Documents"), "CCSBUE Scenarios"); }
  /** The texts of the scenario files in the folder, oldest first; none if the folder is missing. */
  static List<String> texts() {
    List<String> l = new ArrayList<>();
    File[] fs = folder().listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".txt") && !n.toLowerCase(Locale.ROOT).endsWith(".notes.txt"));
    if (fs == null) return l;
    Arrays.sort(fs, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
    for (File f : fs) try { l.add(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); } catch (Exception e) { }
    return l;
  }
  /** Writes a scenario as &lt;code&gt;.txt; returns the file. */
  static File save(String code, String text) throws java.io.IOException {
    File d = folder();
    if (!d.isDirectory() && !d.mkdirs()) throw new java.io.IOException("Cannot make " + d);
    File f = new File(d, code.replaceAll("[^A-Za-z0-9_-]", "_") + ".txt");
    Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    return f;
  }
}
