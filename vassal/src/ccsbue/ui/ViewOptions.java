// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import java.util.*;
import java.util.function.BiConsumer;

/** Optional display aids. The host may persist them (VASSAL: File > Preferences > CCA Ultimate Edition). */
public final class ViewOptions {
  public enum Opt {
    QUICK_START(true),
    FIGURES(false),
    /** Pieces as Labels (core PieceLook, v0.130.0; standard "Piece display options"): one counter for each unit, its block
     *  sticker in a frame of the army's colour, the unit type's letters on a tag above and the strength on a white disc.
     *  With FIGURES, the one Pieces choice (Blocks, Figures, Labels). */
    LABELS(false),
    /** Pieces as One block (as the other games; core PieceSizes): each unit one block at GMT's size, its label 1 mm in
     *  with no outline, Medieval's numeral, the Leader's block behind at the upper right. A fourth Pieces answer, kept as
     *  its own tick (off with FIGURES and LABELS). */
    ONE_BLOCK(false),
    /** Labels: the strength as block icons up the counter's side (v0.137.0). No longer shown or used: Labels always show
     *  the number (core v0.210.0 "Pieces choices"); kept so the stored setting reads. */
    STRENGTH_ICONS(false),
    /** With ONE_BLOCK: the strength as small blocks up the block's side, not a number: the Pieces answer "One block, with
     *  strength icons" (core v0.210.0 "Pieces choices"; Mark, 31 Dec 2026). */
    BLOCK_ICONS(false),
    /** Figures: the army-coloured base under each unit's figures. */
    FIGURE_BASES(true),
    /** Figures: each unit's type symbol with its strength inside (Mark 31 Dec 2026, the default); off: the strength as in the Blocks view. */
    FIGURE_ICONS(true),
    /** Figures: the game's Leader symbols beside the Leader figures (circle, star, diamond; off by default, Mark 31 Dec 2026). */
    FIGURE_LEADER_ICONS(false),
    /** Battle close-up: each attack zoomed in on, with figures and animation (Mark, 17 Nov 2026, as CCN UE). Off by default
     *  and never switched on by the Quick setup: by hand only (Mark, 16 Dec 2026: "these settings should only be enabled manually in a kind of expert mode"; core standard "Zoom and figures are switched on by hand"). */
    BATTLE_CLOSEUP(false),
    STRENGTH(true),
    ORDER_HINTS(true),
    /** Choices beside the unit (core ChoiceBubble, v0.140.0; standard, from CCN #130): for a decision about one unit (a
     *  reaction, flags to ignore, taking ground, a bonus attack, a leader check) its buttons go in a bubble beside it on
     *  the battlefield. Off by default, as CCN. */
    CHOICE_BUBBLE(false),
    DICE_PREVIEW(true),
    /** Click to Roll (Mark, 7 Dec 2026; core RollPreview v0.82.0): before an attack is sent, the dice and the symbols that
     *  hit are shown by the target, with Roll and Cancel. The player's own: nothing changes in the game. On at Hands on. */
    CLICK_TO_ROLL(false),
    COMBAT_WINDOW(true),
    DICE_ON_BOARD(true),
    RING_DICE(false),
    ARROWS(true),
    /** Movement signs (core MoveSigns): Stop and No Battle on the hexes a picked unit may reach. */
    MOVE_SIGNS(true),
    /** Clicks move on to the next step (core PlayFlow, v0.143.0; from CCN): with every order given, a click on an ordered
     *  unit starts movement and picks it up; in movement, a click on an enemy ends movement and battles it, once no
     *  ordered unit still to move would lose its move (those are outlined first; a second click goes on anyway). */
    CLICK_THROUGH(true),
    /** Only ask when I hold a reaction card (core standard "Reactions: asked only when there is a real choice", v0.202.2;
     *  Mark, 31 Dec 2026: "just follow the memoir 44 pattern"): a side holding no card that could answer a reaction pause is
     *  never asked; one holding such a card always is. Off: every pause is asked. */
    REACT_ONLY_HOLDING(false),
    MOVE_ANIM(true),
    SOLO_SHOW_HANDS(false),
    /** Pass and play (core HandOver; Mark, 6 Dec 2026): two people, both sides, one computer; each side's cards hidden
     *  until its player takes the computer. Off by default. */
    PASS_AND_PLAY(false),
    SOLO_RANDOM_FIRST_STRIKE(false),
    /** Leader names on a cream plate above the Leader (core LeaderName, v0.199.0). Off by default (Mark 30 Dec 2026);
     *  named LEADER_NAME_PLATES since then (LEADER_NAMES before), as Vassal keeps every setting from its first save. */
    LEADER_NAME_PLATES(false),
    /** Leaders shown as a standard (his head in a medal on a staff) rather than his block (core LeaderMark; Mark 30 Dec 2026). */
    LEADER_STANDARD(false),
    AUTO_LOG(true),
    PLACE_LABELS(true),
    /** Victory Banners along the board's edge (core EdgeBanners, v0.134.0; core standard, from CCN UE): each side's
     *  banners won lie beyond its home row, the block of each unit or leader, objectives as their tile; hover for details,
     *  click for the side's Banner track. */
    EDGE_BANNERS(true),
    EDGE_BANNER_STRENGTH(true),
    HEX_COORDS(false),
    TOOLTIPS(true),
    /** Hover over pieces: Summary (name and strength only) rather than Full; with TOOLTIPS, the one Hover choice (Full,
     *  Summary, None; core PieceLook.Hover). */
    HOVER_SUMMARY(false),
    SOUND(true),
    ANIMATION(true),
    WHEEL_ZOOM(true),
    /** The battlefield tilted, as seen from the player's chair at the table, the pieces standing up (core TiltView, as CCA
     *  UE and CCN UE). Alt/Option + wheel turns the camera. A heavy option: off on light graphics. */
    TILT(false),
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
    // Mark, 30 Dec 2026: total banners over both games, then blocks lost, are the accepted defaults; the others offered, off, under review
    // named MATCH_BY_ since 30 Dec 2026 (MATCH_TB_ before): Vassal saves every setting at its first save, so new defaults need a new name
    MATCH_BY_BLOCKS(ccue.results.MatchScore.Tie.BLOCKS.standard()),
    MATCH_BY_LUCK(ccue.results.MatchScore.Tie.LUCK.standard()),
    MATCH_BY_OBJECTIVES(ccue.results.MatchScore.Tie.OBJECTIVES.standard()),
    MATCH_BY_LEADERS(ccue.results.MatchScore.Tie.LEADERS.standard());
    public final boolean def;
    Opt(boolean d) { def = d; }
    /** The label in the UI language. */
    public String text() {   // a tie-break says that it is one: "Match tie-break 1. Blocks lost: fewer wins" (core)
      return setupOnly(this) ? ccue.ui.GameOver.tieLabel(I18n::t, ccue.results.MatchScore.Tie.valueOf(name().substring("MATCH_BY_".length())), false) : I18n.t("ui.opt." + name());
    }
  }
  private static final EnumMap<Opt, Boolean> vals = new EnumMap<>(Opt.class);
  private static BiConsumer<Opt, Boolean> saver;
  private static final List<Runnable> listeners = new ArrayList<>();
  private ViewOptions() {}

  /** Is the option in effect now: the player's choice, unless light graphics has it off ({@link #heavyOff}). */
  public static boolean on(Opt o) { return !heavyOff(o) && raw(o); }
  /** The player's own choice (saved, or the default), whatever light graphics says. */
  public static boolean raw(Opt o) { return vals.getOrDefault(o, o.def); }
  public static void set(Opt o, boolean v) { setQuiet(o, v); if (saver != null) saver.accept(o, v); }
  /** Set without saving (used when the host's own preference changes). */
  public static void setQuiet(Opt o, boolean v) { if (raw(o) == v && vals.containsKey(o)) return; vals.put(o, v); for (Runnable r : listeners) r.run(); }

  // ---- light graphics on slow computers (core v0.97.0 GraphicsPower; standard "Light graphics on slow computers")

  /** The heavy options (Mark, 17 Dec 2026: "not just allow - actually turn off and grey out the option to switch it on"):
   *  off and greyed while this computer is judged too slow, or Settings › Graphics is Light. The lighter way takes their
   *  place: blocks, dice in the tray, moves straight there, no combat animation. The player's saved choice is kept. As
   *  CCA's and CCN's. */
  public static final Set<Opt> HEAVY = EnumSet.of(Opt.TILT, Opt.FIGURES, Opt.BATTLE_CLOSEUP, Opt.DICE_ON_BOARD, Opt.MOVE_ANIM, Opt.ANIMATION);
  /** Is this heavy option off for light graphics just now (greyed, with {@link #lightTip()} as its hover)? */
  public static boolean heavyOff(Opt o) { return HEAVY.contains(o) && ccue.ui.GraphicsPower.light(); }
  /** The hover of an option greyed for light graphics. */
  public static String lightTip() { return I18n.t(ccue.ui.GraphicsPower.mode() == ccue.ui.GraphicsPower.Mode.LIGHT ? "ui.light.tipSet" : "ui.light.tipSlow"); }
  /** Tell the listeners (menus, the battlefield) that light graphics came or went. */
  public static void lightChanged() { for (Runnable r : new ArrayList<>(listeners)) r.run(); }

  // ---- sub-options under their parent (core standard of 14 Dec 2026, "Sub-options marked under their parent; no
  // contradictory ticks"; Mark: "make it core"). No preference key changes.

  /** Sub-options and the option they hang under: shown under it with the └ mark, greyed while it is off. Where the dice
   *  go and their rings need the dice shown at all (the combat window). */
  public static final Map<Opt, Opt> PARENT = new EnumMap<>(Opt.class);
  static { PARENT.put(Opt.DICE_ON_BOARD, Opt.COMBAT_WINDOW); PARENT.put(Opt.RING_DICE, Opt.COMBAT_WINDOW); PARENT.put(Opt.EDGE_BANNER_STRENGTH, Opt.EDGE_BANNERS); }
  /** The ticks shown only as part of a three-way choice (Pieces, Hover over pieces) or under one of its answers. */
  public static final Set<Opt> CHOICE_PARTS = EnumSet.of(Opt.LABELS, Opt.ONE_BLOCK, Opt.HOVER_SUMMARY, Opt.STRENGTH_ICONS, Opt.BLOCK_ICONS, Opt.FIGURE_BASES, Opt.FIGURE_ICONS, Opt.FIGURE_LEADER_ICONS);
  /** Sub-options of one answer of a three-way choice: shown under it, greyed unless that answer is chosen. */
  public static boolean subOn(Opt o) { return o == Opt.STRENGTH_ICONS || o == Opt.BLOCK_ICONS ? false : o == Opt.FIGURE_BASES || o == Opt.FIGURE_ICONS || o == Opt.FIGURE_LEADER_ICONS ? pieces() == ccue.ui.PieceLook.Style.FIGURES : parentOn(o); }

  // ---- Pieces and Hover over pieces (core PieceLook, v0.130.0): one choice each, kept as the ticks they replace

  /** The Pieces choices this game's art allows (no Counters: the classic Samurai Battles module's pieces are these blocks). */
  public static final ccue.ui.PieceLook.Style[] PIECES = { ccue.ui.PieceLook.Style.BLOCKS, ccue.ui.PieceLook.Style.FIGURES, ccue.ui.PieceLook.Style.LABELS };
  /** The pieces drawn now (Figures fall back to Blocks on light graphics). */
  public static ccue.ui.PieceLook.Style pieces() { return on(Opt.FIGURES) ? ccue.ui.PieceLook.Style.FIGURES : (raw(Opt.LABELS) || raw(Opt.ONE_BLOCK)) && !raw(Opt.FIGURES) ? ccue.ui.PieceLook.Style.LABELS : ccue.ui.PieceLook.Style.BLOCKS; }
  /** One block: the Labels places and sizes, each piece drawn as its block (pieces() answers LABELS for it). */
  public static boolean oneBlock() { return raw(Opt.ONE_BLOCK) && !raw(Opt.LABELS) && !on(Opt.FIGURES); }
  /** The Pieces answers by key, in the core order (v0.210.0 "Pieces choices"): Blocks, Figures, One block with a number,
   *  One block with strength icons, Labels. */
  public static final String[] PIECE_KEYS = { "BLOCKS", "FIGURES", "ONE_BLOCK", "BLOCK_ICONS", "LABELS" };
  public static String keyOf(boolean figures, boolean labels, boolean one, boolean icons) { return figures ? "FIGURES" : labels ? "LABELS" : one ? (icons ? "BLOCK_ICONS" : "ONE_BLOCK") : "BLOCKS"; }
  public static String pieceKeyRaw() { return keyOf(raw(Opt.FIGURES), raw(Opt.LABELS), raw(Opt.ONE_BLOCK), raw(Opt.BLOCK_ICONS)); }
  public static void setPieceKey(String k) { set(Opt.FIGURES, k.equals("FIGURES")); set(Opt.LABELS, k.equals("LABELS")); set(Opt.ONE_BLOCK, k.equals("ONE_BLOCK") || k.equals("BLOCK_ICONS")); set(Opt.BLOCK_ICONS, k.equals("BLOCK_ICONS")); }
  /** One block with its strength as small blocks up its side. */
  public static boolean blockIcons() { return oneBlock() && raw(Opt.BLOCK_ICONS); }
  /** The player's own Pieces choice. */
  public static ccue.ui.PieceLook.Style piecesRaw() { return raw(Opt.FIGURES) ? ccue.ui.PieceLook.Style.FIGURES : raw(Opt.LABELS) ? ccue.ui.PieceLook.Style.LABELS : ccue.ui.PieceLook.Style.BLOCKS; }
  public static void setPieces(ccue.ui.PieceLook.Style st) { set(Opt.FIGURES, st == ccue.ui.PieceLook.Style.FIGURES); set(Opt.LABELS, st == ccue.ui.PieceLook.Style.LABELS); set(Opt.ONE_BLOCK, false); }
  /** The hover now, by Unit details (core v0.208.0): None when Off, Full when the full details show, else Summary. */
  public static ccue.ui.HoverLevel hover() { return !ccue.ui.UnitDetails.any() ? ccue.ui.HoverLevel.NONE : ccue.ui.UnitDetails.full() ? ccue.ui.HoverLevel.FULL : ccue.ui.HoverLevel.SUMMARY; }
  /** The old hover ticks (TOOLTIPS, HOVER_SUMMARY) as a Full / Summary / None word, for the one-time move to Unit details. */
  public static String oldHover() { return !raw(Opt.TOOLTIPS) ? "NONE" : raw(Opt.HOVER_SUMMARY) ? "SUMMARY" : "FULL"; }
  /** Unit details (core UnitDetails, v0.208.0) set from Quick setup or the menu, kept in the module's settings. */
  static java.util.function.Consumer<ccue.ui.UnitDetails.Mode> unitDetailsSaver;
  public static void setUnitDetailsSaver(java.util.function.Consumer<ccue.ui.UnitDetails.Mode> s) { unitDetailsSaver = s; }
  public static void setUnitDetails(ccue.ui.UnitDetails.Mode m) { ccue.ui.UnitDetails.set(m); if (unitDetailsSaver != null) unitDetailsSaver.accept(ccue.ui.UnitDetails.mode()); }
  /** Is this sub-option's parent on (so it may be changed)? True for an option with no parent. */
  public static boolean parentOn(Opt o) { Opt p = PARENT.get(o); return p == null || on(p); }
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
  /** The solo card system last chosen (OPEN, CDG or PO3): the scenario chooser's Solo cards, and the Quick setup's answer. */
  private static String soloSystem = "OPEN";
  private static java.util.function.Consumer<String> soloSaver;
  public static String soloSystem() { return soloSystem; }
  public static void setSoloSystem(String m, boolean save) { soloSystem = m == null || m.isEmpty() ? "OPEN" : m; if (save && soloSaver != null) soloSaver.accept(soloSystem); }
  public static void setSoloSaver(java.util.function.Consumer<String> s) { soloSaver = s; }
  public static void addListener(Runnable r) { listeners.add(r); }
  /** Game set-up settings: in Preferences and the windows that use them, not in the in-game Display menu. */
  public static boolean setupOnly(Opt o) { return o.name().startsWith("MATCH_BY_"); }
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
  /** How the battle close-up shows the fight with the blocks view (kept on this computer): PAIR (two pictures, each
   *  beside its own unit), DUEL (one panel), VIGNETTE (a circle) or ZOOM (the map zooms in). Figures always zoom the map. */
  public static final String[] CLOSEUP_STYLES = { "PAIR", "DUEL", "VIGNETTE", "ZOOM" };
  public static String closeUpStyle() { try { return java.util.prefs.Preferences.userRoot().node("ccsbue/closeUp").get("style", "PAIR"); } catch (RuntimeException e) { return "PAIR"; } }
  public static void setCloseUpStyle(String m) { try { java.util.prefs.Preferences.userRoot().node("ccsbue/closeUp").put("style", m); } catch (RuntimeException e) { } }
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
