// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import java.util.*;
import java.util.function.BiConsumer;

/** Optional display aids. The host may persist them (VASSAL: File > Preferences > CCA Ultimate Edition). */
public final class ViewOptions {
  public enum Opt {
    QUICK_START(true),
    FIGURES(false),
    /** Battle close-up: each attack zoomed in on, with figures and animation (Mark, 17 Nov 2026, as CCN UE). Off by default
     *  and never switched on by the Quick setup: by hand only (Mark, 16 Dec 2026: "these settings should only be enabled manually in a kind of expert mode"; core standard "Zoom and figures are switched on by hand"). */
    BATTLE_CLOSEUP(false),
    STRENGTH(true),
    ORDER_HINTS(true),
    DICE_PREVIEW(true),
    /** Click to Roll (Mark, 7 Dec 2026; core RollPreview v0.82.0): before an attack is sent, the dice and the symbols that
     *  hit are shown by the target, with Roll and Cancel. The player's own: nothing changes in the game. On at Hands on. */
    CLICK_TO_ROLL(false),
    COMBAT_WINDOW(true),
    DICE_ON_BOARD(true),
    RING_DICE(false),
    ARROWS(true),
    MOVE_ANIM(true),
    SOLO_SHOW_HANDS(false),
    SOLO_RANDOM_FIRST_STRIKE(false),
    LEADER_NAMES(true),
    AUTO_LOG(true),
    PLACE_LABELS(true),
    HEX_COORDS(false),
    TOOLTIPS(true),
    CARD_ZOOM(true),
    SOUND(true),
    ANIMATION(true),
    WHEEL_ZOOM(true),
    /** The other players' pointer flashes shown while a log is stepped through (Pointer.java; from CCN UE, Mark 17 Nov 2026). */
    LOG_POINTERS(true),
    YUKI_DRAGON_DECK(false),
    ACCESSIBLE_TEXT(HighContrast.on()),
    /** Manual (#32): Click-o-Matic, the order hints and the hover card while playing in Manual. */
    MANUAL_CLICKOMATIC(true),
    MANUAL_HINTS(true),
    MANUAL_HOVER(false),
    /** Flags that may be ignored but would cost blocks if taken are ignored by themselves (Mark, 16 Nov 2026). */
    AUTO_FLAGS(true),
    /** The alpha's test reports: at each game's end, one report to the issue tracker (Mark, 16 Nov 2026, as CCN UE). */
    TEST_REPORTS(true),
    /** The Match tie-breaks used (Game set-up; core standards, "Game over and what next"), in the Match's order. */
    MATCH_TB_LUCK(true),
    MATCH_TB_LEADERS(true),
    MATCH_TB_BLOCKS(true);
    public final boolean def;
    Opt(boolean d) { def = d; }
    /** The label in the UI language. */
    public String text() { return I18n.t("ui.opt." + name()); }
  }
  private static final EnumMap<Opt, Boolean> vals = new EnumMap<>(Opt.class);
  private static BiConsumer<Opt, Boolean> saver;
  private static final List<Runnable> listeners = new ArrayList<>();
  private ViewOptions() {}

  public static boolean on(Opt o) { return vals.getOrDefault(o, o.def); }
  public static void set(Opt o, boolean v) { setQuiet(o, v); if (saver != null) saver.accept(o, v); }
  /** Set without saving (used when the host's own preference changes). */
  public static void setQuiet(Opt o, boolean v) { if (on(o) == v && vals.containsKey(o)) return; vals.put(o, v); for (Runnable r : listeners) r.run(); }
  public static void setSaver(BiConsumer<Opt, Boolean> s) { saver = s; }
  /** Hover delay before the enlarged piece and details appear (ms); the host may set it (VASSAL: its stack-viewer delay setting). */
  private static int hoverDelay = 450;
  public static int hoverDelay() { return hoverDelay; }
  public static void setHoverDelay(int ms) { hoverDelay = Math.max(0, Math.min(5000, ms)); }
  /** Double-click on a piece: NONE (no effect), ALWAYS (skip to the next phase) or UNDOABLE (skip only when the skip can
   *  be undone, i.e. nothing hidden is revealed: no dice, no cards drawn). */
  public static final String[] DOUBLE_CLICK_MODES = { "NONE", "ALWAYS", "UNDOABLE" };
  private static String doubleClick = "UNDOABLE";
  private static java.util.function.Consumer<String> dcSaver;
  public static String doubleClick() { return doubleClick; }
  public static void setDoubleClick(String m, boolean save) { doubleClick = m; if (save && dcSaver != null) dcSaver.accept(m); }
  public static void setDoubleClickSaver(java.util.function.Consumer<String> s) { dcSaver = s; }
  public static void addListener(Runnable r) { listeners.add(r); }
  /** Game set-up settings: in Preferences and the windows that use them, not in the in-game Display menu. */
  public static boolean setupOnly(Opt o) { return o.name().startsWith("MATCH_TB_"); }
  /** Options offered as a choice of two, not a tick (standards, "The same option, the same words"): the option, its
   *  label key, and the keys of its on and off choices. */
  public static final Object[][] CHOICES = {
    { Opt.DICE_ON_BOARD, "ui.diceAnim", "ui.diceAnim.TABLE", "ui.diceAnim.TRAY" },
    { Opt.PLACE_LABELS, "ui.placeNames", "ui.placeNames.SHOW", "ui.placeNames.HIDE" },
  };
  /** The choice row for an option, or null when it is a tick. */
  public static Object[] choice(Opt o) { for (Object[] c : CHOICES) if (c[0] == o) return c; return null; }
  static { listeners.add(() -> ccsbue.engine.Text.showCoords = on(Opt.HEX_COORDS)); }
  /** Where the hand goes (a display choice, kept on this computer): AUTO (Epic: a band across the top; otherwise the
   *  column down the left), BAND or COLUMN. A hand window is opened from the same menu. */
  public static final String[] HAND_LAYOUTS = { "AUTO", "BAND", "COLUMN", "ROW" };
  public static String handLayout() { try { return java.util.prefs.Preferences.userRoot().node("ccsbue/hand").get("layout", "AUTO"); } catch (RuntimeException e) { return "AUTO"; } }
  public static void setHandLayout(String m) { try { java.util.prefs.Preferences.userRoot().node("ccsbue/hand").put("layout", m); } catch (RuntimeException e) { } }

  /** Accessibility defaults follow the operating system's high-contrast setting. */
  static final class HighContrast {
    static boolean on() {
      try { return Boolean.TRUE.equals(java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("win.highContrast.on")); } catch (Throwable t) { return false; }
    }
  }
  /** Manual's correction mode (this session only): a click selects only; no hints, hover card or Click-o-Matic. */
  public static boolean correction;
}
