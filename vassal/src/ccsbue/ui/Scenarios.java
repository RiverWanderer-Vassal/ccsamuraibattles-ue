// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.Scenario;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

/**
 * The built-in scenarios: ccsbue/scenarios/catalogue.tsv lists them; each has &lt;code&gt;.txt (the set-up) and
 * &lt;code&gt;.notes.txt (the historical background from the scenario page on commandsandcolors.net; tools/scen/ccanet_history.py). Read from the class path, or from the module archive (VASSAL).
 */
public final class Scenarios {
  private Scenarios() {}
  private static Function<String, InputStream> loader = n -> Scenarios.class.getResourceAsStream("/" + n);
  private static Map<String, String> texts;
  private static final Map<String, String> notes = new HashMap<>();

  public static synchronized void setLoader(Function<String, InputStream> l) { loader = l; texts = null; notes.clear(); }

  static String read(String name) {
    try (InputStream in = loader.apply(name)) { return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8); }
    catch (Exception e) { return null; }
  }

  /** code -> scenario text, in catalogue order. */
  public static synchronized Map<String, String> all() {
    if (texts != null) return texts;
    texts = new LinkedHashMap<>();
    String cat = read(DIR + "catalogue.tsv");
    if (cat == null) return texts;
    for (String line : cat.split("\n")) {
      String[] f = line.split("\t", -1);
      if (f.length < 2 || f[0].equals("code") || (f.length > 10 && !f[10].isEmpty())) continue;   // header, skipped set-ups
      String t = read(DIR + f[0] + ".txt");
      if (t != null) texts.put(f[0], t);
    }
    for (String t : userTexts.get()) {   // the player's own (Save scenario, New scenario; Full module only), after the module's
      try { Scenario sc = Scenario.parse(t); if (!sc.code.isEmpty() && !texts.containsKey(sc.code)) texts.put(sc.code, t); } catch (RuntimeException e) { }
    }
    return texts;
  }
  private static java.util.function.Supplier<List<String>> userTexts = Collections::emptyList;
  /** Where the player's own scenarios come from (core standards scenario.save / scenario.new). */
  public static synchronized void setUserTexts(java.util.function.Supplier<List<String>> s) { userTexts = s; texts = null; }
  /** Reads the scenarios again (after one is saved). */
  public static synchronized void reload() { texts = null; }
  /** Where the scenarios are read from: the library, or in the Guest Module its browse catalogue (#20). */
  static final String DIR = Edition.GUEST ? "ccsbue/browse/" : "ccsbue/scenarios/";
  /** The scenario's playable text by its code, or null (always null in the Guest Module: it has browse texts only). */
  public static String text(String code) { return Edition.GUEST ? null : all().get(code); }
  private static Map<String, String> pages;
  /** The scenario's page on commandsandcolors.net when its short address (maps/<code>.html) does not reach it: the
   *  numbered base game and expansion scenarios (ccsbue/scenarios/pages.tsv, from the site's official scenario lists). */
  public static synchronized String page(String code) {
    if (pages == null) {
      pages = new HashMap<>();
      String t = read(DIR + "pages.tsv");
      if (t != null) for (String line : t.split("\n")) { String[] f = line.trim().split("\t"); if (f.length == 2 && !f[0].equals("code")) pages.put(f[0], f[1]); }
    }
    return pages.get(code);
  }
  /** Battle notes carried by a game (#20): they stand in for the library's while that game is open, so every client shows
   *  the notes the game was set out with. */
  public static synchronized void carryNotes(String code, String text) { if (code != null && text != null) notes.put(code, text.trim()); }
  private static Map<String, String> links;
  /** The scenario's page on commandsandcolors.net (links.tsv), or null. */
  public static synchronized String link(String code) {
    if (links == null) {
      links = new HashMap<>();
      String t = read(DIR + "links.tsv");
      if (t != null) for (String l : t.split("\n")) { String[] f = l.split("\t"); if (f.length == 2) links.put(f[0], f[1]); }
    }
    return links.get(code);
  }
  /** The published battle notes of a scenario ("" if none). */
  public static synchronized String notes(String code) {
    if (code == null || code.isEmpty()) return "";
    return notes.computeIfAbsent(code, c -> { String n = read(DIR + c + ".notes.txt"); return n == null ? "" : n.trim(); });
  }
  /** The year of a date such as "406 BC" or "AD 9" (BC years negative), or 0. */
  public static int year(Scenario s) {
    // the year, never a day of the month: a 3- or 4-digit number first ("12 June 1582" is 1582), else the only number
    // (Medieval's browser showed the day for a date that starts with it; Mark, 30 Dec 2026)
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?<!\\d)(\\d{3,4})(?!\\d)").matcher(s.date);
    if (!m.find()) { m = java.util.regex.Pattern.compile("(\\d{1,4})").matcher(s.date); if (!m.find()) return 0; }
    int y = Integer.parseInt(m.group(1));
    return s.date.toUpperCase(Locale.ROOT).contains("BC") ? -y : y;
  }
  /** "406 BC" / "AD 9" for a year. */
  public static String yearText(int y) { return y < 0 ? (-y) + " BC" : "AD " + y; }
}
