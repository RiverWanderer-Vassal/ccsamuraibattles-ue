// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccsbue.ui.ViewOptions;
import ccsbue.ui.ViewOptions.Opt;
import ccue.setup.Profile;
import ccue.setup.QuickSetupGame;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * CCSB's answers to core's Quick setup (core QuickSetupGame, docs/quick-setup.md; core standards "Play levels are core"),
 * after CCA's CcaQuickSetup: each level turned into this module's own preferences, and its preferences read back into
 * levels. Module preferences only: never VASSAL's global settings, the log pointer flashes or the match tie-breaks.
 * Not in CCSB yet (left out of the questions or mapped to the nearest): Key moments sound, a phase that ends by itself
 * (Full auto plays as Assisted), CCA's v4 counters and the solo card systems.
 */
final class CcsbQuickSetup implements QuickSetupGame {
  final Supplier<Profile> stored;
  final Supplier<String> startChoice; final Consumer<String> setStartChoice;
  final BiConsumer<Opt, Boolean> save; final Consumer<String> saveDoubleClick;
  final boolean guest, computer;

  CcsbQuickSetup(Supplier<Profile> stored, Supplier<String> startChoice, Consumer<String> setStartChoice,
                 BiConsumer<Opt, Boolean> save, Consumer<String> saveDoubleClick, boolean guest, boolean computer) {
    this.stored = stored; this.startChoice = startChoice; this.setStartChoice = setStartChoice;
    this.save = save; this.saveDoubleClick = saveDoubleClick; this.guest = guest; this.computer = computer;
  }

  static boolean on(Opt o) { return ViewOptions.raw(o); }   // the player's own choices, whatever light graphics has off
  void set(Opt o, boolean v) { ViewOptions.setQuiet(o, v); save.accept(o, v); }

  @Override public Profile current() {
    Profile p = stored.get().copy();
    String dc = ViewOptions.doubleClick();
    p.automation = "NONE".equals(dc) ? Profile.Automation.HANDS_ON
        : "ALWAYS".equals(dc) ? Profile.Automation.FULL   // core v0.101.0: Assisted is gone, double-click always reads as Full auto
        : Profile.Automation.STANDARD;
    p.help = !on(Opt.ORDER_HINTS) && !ccue.ui.UnitDetails.any() ? Profile.BoardHelp.CLEAN : !on(Opt.ARROWS) ? Profile.BoardHelp.LIGHT : Profile.BoardHelp.FULL;
    // the battle close-up plays no part: switched on by hand only (Mark, 16 Dec 2026)
    p.show = on(Opt.DICE_ON_BOARD) && on(Opt.MOVE_ANIM) ? (on(Opt.RING_DICE) ? Profile.Show.CINEMATIC : Profile.Show.STANDARD)
        : Profile.Show.BRISK;   // core v0.101.0: None is gone, Brisk is the light one
    p.sound = on(Opt.SOUND) ? Profile.Sound.ON : Profile.Sound.OFF;
    p.units = on(Opt.FIGURES) ? Profile.Units.FIGURES : on(Opt.LABELS) ? Profile.Units.LABELS : Profile.Units.BLOCKS;
    String[] c = (startChoice.get() == null ? "" : startChoice.get()).split("\\|", -1);
    String mode = c[0], where = c.length > 3 ? c[3] : "";
    if (!mode.isEmpty())
      p.opponent = "COMPUTER".equals(mode) ? Profile.Opponent.COMPUTER : "SOLO".equals(mode) ? Profile.Opponent.SOLO
          : "EMAIL".equals(where) ? Profile.Opponent.EMAIL : Profile.Opponent.ONLINE;
    String solo = ViewOptions.soloSystem();   // the scenario chooser's Solo cards
    p.soloMode = "CDG".equals(solo) ? Profile.SoloMode.CDG : "PO3".equals(solo) ? Profile.SoloMode.POWER_OF_THREE : Profile.SoloMode.NORMAL;
    p.testReports = on(Opt.TEST_REPORTS);
    // at the board game's pace only while play is hands on with no dice worked out ahead
    if (p.style == Profile.Style.TABLE && (p.automation != Profile.Automation.HANDS_ON || on(Opt.DICE_PREVIEW))) p.style = Profile.Style.ADMIN;
    // where the player usually plays (core ScreenLayouts): the screens' look until it has been answered
    Object raw = VASSAL.build.GameModule.getGameModule() == null ? null : VASSAL.build.GameModule.getGameModule().getPrefs().getValue("ccsbue.QUICK_SETUP");
    if (raw == null || !String.valueOf(raw).contains("screen=")) p.screen = ccue.ui.ScreenLayouts.looksLikeLaptop() ? Profile.Screen.LAPTOP : Profile.Screen.DESKTOP;
    return p;
  }

  @Override public void apply(Profile p) {
    boolean table = p.style == Profile.Style.TABLE;   // the board game's pace: hands on, the sums the player's; rules always checked
    if (table) p.automation = Profile.Automation.HANDS_ON;
    if (table) ccue.ui.ChatPlace.suggest(ccue.ui.ChatPlace.Place.RIGHT);
    // Automation: double-click does nothing (Hands on), only where it can be undone (Standard) or ends the phase, asking first when that can't be undone (Full auto; core v0.101.0)
    boolean hands = p.automation == Profile.Automation.HANDS_ON, assisted = p.automation == Profile.Automation.FULL;
    String dc = hands ? "NONE" : assisted ? "ALWAYS" : "UNDOABLE";
    ViewOptions.setDoubleClick(dc, false); saveDoubleClick.accept(dc);
    ViewOptions.setSoloSystem(p.soloMode == Profile.SoloMode.CDG ? "CDG" : p.soloMode == Profile.SoloMode.POWER_OF_THREE ? "PO3" : "OPEN", true);
    // Board help
    boolean full = p.help == Profile.BoardHelp.FULL, clean = p.help == Profile.BoardHelp.CLEAN;
    set(Opt.ORDER_HINTS, !clean);
    set(Opt.DICE_PREVIEW, !clean && !table);
    set(Opt.CLICK_TO_ROLL, hands && !table);   // Click to Roll at Hands on (core v0.82.0); at the board game's pace the player does the sums
    set(Opt.ARROWS, full);
    set(Opt.MOVE_SIGNS, full);
    if (clean) ViewOptions.setUnitDetails(ccue.ui.UnitDetails.Mode.OFF);   // Unit details (core v0.208.0) in place of the hover tick
    else if (!ccue.ui.UnitDetails.any()) ViewOptions.setUnitDetails(ccue.ui.UnitDetails.Mode.SHIFT);
    // Show
    Profile.Show s = p.show;
    // never the battle close-up or the figures: those are switched on by hand only (Mark, 16 Dec 2026: "these settings should only be enabled manually in a kind of expert mode"; core standard "Zoom and figures are switched on by hand")
    // Brisk is light (core v0.101.0): dice in the tray, no combat animation, no march along the route; the results window stays
    boolean shown = s == Profile.Show.CINEMATIC || s == Profile.Show.STANDARD;
    set(Opt.DICE_ON_BOARD, shown);
    set(Opt.RING_DICE, s == Profile.Show.CINEMATIC);
    set(Opt.ANIMATION, shown);
    set(Opt.COMBAT_WINDOW, true);
    set(Opt.MOVE_ANIM, shown);
    // Sound (no Key moments level yet)
    set(Opt.SOUND, p.sound != Profile.Sound.OFF);
    // Units
    set(Opt.FIGURES, p.units == Profile.Units.FIGURES);
    set(Opt.LABELS, p.units == Profile.Units.LABELS);
    // Usual opponent: the scenario chooser's opening choice, the side and computer level kept
    if (!guest) {
      String[] c = (startChoice.get() == null ? "" : startChoice.get()).split("\\|", -1);
      String side = c.length > 1 ? c[1] : "", level = c.length > 2 ? c[2] : "";
      String mode = p.opponent == Profile.Opponent.COMPUTER ? "COMPUTER" : p.opponent == Profile.Opponent.SOLO ? "SOLO" : "TWO";
      String where = p.opponent == Profile.Opponent.EMAIL ? "EMAIL" : p.opponent == Profile.Opponent.ONLINE ? "ONLINE" : "HERE";
      setStartChoice.accept(mode + "|" + side + "|" + level + "|" + where + "|OPEN");
    }
    set(Opt.TEST_REPORTS, p.testReports);
    // where the player usually plays (core ScreenLayouts): the starting layout when the answer changes; kept per set of screens after
    Profile was = stored.get();
    if (CCSBUEModule.getInstance() != null && (was == null || p.screen != was.screen)) ScreenLayoutsCcsb.start(CCSBUEModule.getInstance(), p.screen);
    // the look chosen ("Like the classic Samurai Battles module"): the Classic Vassal look (the classic module's toolbar and a
    // short settings list), as Ancients; a change of look moves it, Custom leaves it as it is
    if (!guest && CCSBUEModule.getInstance() != null && p.look != Profile.Look.CUSTOM) {
      Profile.Look wasLook = was == null ? null : was.lookOf(ccue.ui.GraphicsPower.light(), this::offers);
      if (p.look != wasLook) CCSBUEModule.getInstance().lookFromQuickSetup(p.look == Profile.Look.V4);
    }
  }
  @Override public boolean offersScreen() { return true; }
  /** The earlier Vassal module (core v0.44.0): the classic Samurai Battles module, which plays without rules checks. */
  @Override public String earlierModule(Profile.Earlier e) { return e == Profile.Earlier.RULES_FREE ? ccsbue.ui.I18n.t("ui.classic.earlierModule") : null; }
  /** "Like the classic module" preselected when the classic module is on this computer and the Quick setup has never been
   *  answered here (as Ancients and Napoleonics; Mark, 19 Dec 2026: "keep the recommendation on UE"). */
  @Override public boolean prefersV4Look() {
    CCSBUEModule m = CCSBUEModule.getInstance();
    return !guest && m != null && (m.quickSetup == null || !m.quickSetup.answered()) && CCSBUEModule.EARLIER.found(1500);
  }
  /** Samurai Battles has lessons (the Tutorial: the module course and the rule book's lessons), so Quick setup may
   *  speak of them (core QuickSetupGame.hasLessons). */
  @Override public boolean hasLessons() { return !ccsbue.engine.LessonGame.library().isEmpty(); }

  @Override public boolean offers(Profile.Units u) { return true; }
  /** The solo card systems (CDG Solo System, Power of Three) as well as open hands. */
  @Override public boolean offers(Profile.SoloMode m) { return true; }   // Labels too (core PieceLook, v0.130.0)
  @Override public boolean offersOpponent() { return !guest; }
  @Override public boolean offersComputer() { return computer; }
}
