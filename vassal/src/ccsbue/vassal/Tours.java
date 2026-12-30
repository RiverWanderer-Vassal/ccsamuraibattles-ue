// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import VASSAL.build.GameModule;
import VASSAL.configure.StringConfigurer;
import VASSAL.configure.StringEnumConfigurer;
import ccsbue.ui.I18n;
import java.util.*;

/**
 * When the scenario tour is shown before a game (Preferences › CCA Ultimate Edition): always, the first time a scenario
 * is played, or when it has not been played in the last month. The date each scenario was last started is kept in the
 * player's VASSAL preferences.
 */
final class Tours {
  private Tours() {}
  static final String[] MODES = { "ALWAYS", "FIRST", "MONTH", "OFF" };   // OFF: "Don't show these in future games" on a tour (as CCN UE)
  static final long MONTH = 30L * 24 * 3600 * 1000;
  private static StringEnumConfigurer mode;
  private static StringConfigurer played;

  static void register(GameModule gm) {
    String[] labels = new String[MODES.length];
    for (int i = 0; i < MODES.length; i++) labels[i] = I18n.t("ui.tour.mode." + MODES[i]);
    mode = new StringEnumConfigurer("ccsbue.TOUR_MODE", I18n.t("ui.tour.mode"), labels);
    mode.setValue(labels[2]);   // default: not played in the last month
    gm.getPrefs().addOption(CCSBUEModule.PREFS_TAB, mode);
    played = new StringConfigurer("ccsbue.TOUR_PLAYED", "", "");
    gm.getPrefs().addOption(null, played);   // hidden: when each scenario was last started
  }
  static String modeKey() {
    if (mode == null) return "MONTH";
    String v = mode.getValueString();
    for (int i = 0; i < MODES.length; i++) if (I18n.t("ui.tour.mode." + MODES[i]).equals(v) || MODES[i].equals(v)) return MODES[i];
    return "MONTH";
  }
  static Map<String, Long> playedMap() {
    Map<String, Long> m = new LinkedHashMap<>();
    String s = played == null ? "" : played.getValueString();
    if (s != null) for (String e : s.split("\n")) { int i = e.lastIndexOf('\t'); if (i > 0) try { m.put(e.substring(0, i), Long.parseLong(e.substring(i + 1))); } catch (NumberFormatException ignored) { } }
    return m;
  }
  /** Should the tour be shown before this scenario? */
  static boolean wanted(String scen) {
    Long last = playedMap().get(scen);
    switch (modeKey()) {
      case "OFF": return false;
      case "ALWAYS": return true;
      case "FIRST": return last == null;
      default: return last == null || System.currentTimeMillis() - last > MONTH;
    }
  }
  /** Turned off from a tour's "Don't show these in future games" (null before the settings are registered). */
  static Boolean off() { return mode == null ? null : "OFF".equals(modeKey()); }
  /** The tick on a tour: off for future games, or back to the usual (not played in the last month). */
  static void setOff(boolean off) {
    if (mode == null) return;
    mode.setValue(I18n.t("ui.tour.mode." + (off ? "OFF" : "MONTH")));
    try { GameModule.getGameModule().getPrefs().save(); } catch (Exception ignored) { }
  }
  /** A game of this scenario starts now. */
  static void played(String scen) {
    if (played == null || scen == null) return;
    Map<String, Long> m = playedMap(); m.remove(scen); m.put(scen, System.currentTimeMillis());
    StringBuilder sb = new StringBuilder();
    for (Map.Entry<String, Long> e : m.entrySet()) sb.append(e.getKey().replace('\t', ' ').replace('\n', ' ')).append('\t').append(e.getValue()).append('\n');
    played.setValue(sb.toString());
    try { GameModule.getGameModule().getPrefs().save(); } catch (Exception ignored) { }
  }
}
