import java.nio.file.*; import java.util.*; import java.util.regex.*;

/** The Privacy window (core PrivacyNotice, Help › Privacy…) in every language: each ui.privacy.* and ui.about.close key it
 *  can show must give words, never its own key name (Medieval showed ui.privacy.sum.dice and ui.about.close raw, 29 Dec
 *  2026). Keys are read from the sources; ui.privacy.alpha* belong to core AlphaDays, which this module does not use.
 *  Run from the repo: java -Djava.awt.headless=true -cp "<VASSAL lib>/*:build/mod:build/harness" PrivacyTextsCheck */
public class PrivacyTextsCheck {
  public static void main(String[] a) throws Exception {
    Set<String> keys = new TreeSet<>();
    Pattern p = Pattern.compile("\"(ui\\.(?:privacy\\.[A-Za-z0-9_.]+|about\\.close))\"");
    for (String root : new String[] { "core", "vassal/src" })
      try (java.util.stream.Stream<Path> s = Files.walk(Paths.get(root))) {
        for (Path f : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".java"))::iterator) {
          Matcher m = p.matcher(new String(Files.readAllBytes(f), "UTF-8"));
          while (m.find()) if (!m.group(1).startsWith("ui.privacy.alpha")) keys.add(m.group(1));
        }
      }
    int bad = 0;
    for (String l : new String[] { "en", "da", "de", "es", "fr", "it", "ja", "ko", "nl", "pl", "zh" }) {
      ccsbue.ui.I18n.setLanguage(l); List<String> raw = new ArrayList<>();
      for (String k : keys) { String v = ccsbue.ui.I18n.t(k); if (v == null || v.trim().isEmpty() || v.equals(k) || v.matches("ui\\.[A-Za-z0-9_.]+")) raw.add(k); }
      if (!raw.isEmpty()) { bad += raw.size(); System.out.println(l + " no words for: " + raw); }
    }
    System.out.println(bad == 0 ? "ALL OK (" + keys.size() + " keys x 11 languages)" : "FAIL " + bad);
    System.exit(bad == 0 ? 0 : 1);
  }
}
