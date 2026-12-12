// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccue.results.TimelineRecorder;
import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import ccsbue.ui.I18n;
import ccsbue.ui.ViewOptions;
import java.io.File;
import java.lang.reflect.Field;
import java.util.List;

/**
 * Every game is logged without asking: Documents/CCSBUE Logs/&lt;scenario&gt;/Game NNN/Game NNN.vlog, a standard VASSAL log file
 * (open it with File › Load Saved Game to step through it). The file is rewritten after each action, so it is
 * always complete, even if VASSAL is closed without ending the log. On by default (Preferences › CCA Ultimate Edition).
 *
 * VASSAL's logger has no API to start a log on a given file without a file chooser, so this sets the logger's own
 * fields as its "Begin logfile" does (VASSAL 3.8 BasicLogger.beginOutput), with the file chosen here.
 */
final class AutoLog {
  private AutoLog() {}
  static File current;
  /** The game as the log began, encoded: VASSAL's write() appends the moves to its starting state each time it runs, so
   *  a fresh copy is put back before every save (otherwise the moves would be written again and again). */
  private static String startState;
  private static int retries;

  static boolean on() { return ViewOptions.on(ViewOptions.Opt.AUTO_LOG); }

  /** No "Start new logfile?" question at the start of a session while automatic logging is on. */
  static void quietPrompts() {
    try {
      if (on()) { GameModule.getGameModule().getPrefs().setValue("PromptNewLogAtStart", Boolean.FALSE); GameModule.getGameModule().getPrefs().setValue("PromptNewLogEnd", Boolean.FALSE); }
    } catch (RuntimeException ignored) { }
  }

  /** The logs folder for a scenario: Documents/CCSBUE Logs/&lt;scenario name&gt;. */
  static File folder(String scenario) {
    String safe = scenario == null ? "Unknown" : scenario.replace("\u2014", "-").replace("\u2013", "-").replaceAll("[\\\\/:*?\"<>|]", "-").trim();
    if (safe.length() > 80) safe = safe.substring(0, 80).trim();
    return new File(new File(new File(System.getProperty("user.home"), "Documents"), "CCSBUE Logs"), safe);
  }
  /** The next free game in the folder (standards, "Games logged one folder each"): "Game NNN/Game NNN.vlog", with the
   *  log's companions (timeline, seats) beside it. Earlier logs ("Game NNN.vlog" loose in the folder) stay where they
   *  are and keep their numbers. */
  static File nextFile(File dir) {
    int n = 1;
    String[] names = dir.list();
    if (names != null) for (String s : names) if (s.matches("Game \\d+(\\..*)?")) n = Math.max(n, Integer.parseInt(s.replaceAll("\\D", "")) + 1);
    String name = String.format("Game %03d", n);
    File game = new File(dir, name);
    if (!game.isDirectory() && !game.mkdirs()) return new File(dir, name + ".vlog");   // cannot make the folder: beside the others
    return new File(game, name + ".vlog");
  }

  /** Start logging this game (a new game, or a saved game opened to continue it). Not while a log is being replayed. */
  /** Called when a log file begins (results recording). */
  static Runnable onBegin;
  static void begin(String scenario) { begin(scenario, true); }
  /** @param resumed a saved game or log opened to continue it (else a new game, its START just applied here) */
  static void begin(String scenario, boolean resumed) {
    if (Boolean.getBoolean("ccsbue.debugLog")) System.err.println("AUTOLOG begin on=" + on() + " scen=" + scenario);
    if (!on()) return;
    GameModule gm = GameModule.getGameModule(); if (gm == null) return;
    BasicLogger bl = gm.getBasicLogger();
    if (Boolean.getBoolean("ccsbue.debugLog")) System.err.println("AUTOLOG logger=" + bl + " logging=" + (bl != null && bl.isLogging()) + " replaying=" + (bl != null && bl.isReplaying()));
    if (bl == null || bl.isLogging() || bl.isReplaying()) return;
    try {
      File dir = folder(scenario);
      if (!dir.isDirectory() && !dir.mkdirs()) return;
      File f = nextFile(dir);
      VASSAL.command.Command start = gm.getGameState().isGameStarted() ? gm.getGameState().getRestoreCommand() : null;
      if (start == null) {   // a saved game still loading: try again when it has finished
        if (retries++ < 20) { javax.swing.Timer t = new javax.swing.Timer(500, e -> begin(scenario, resumed)); t.setRepeats(false); t.start(); }
        return;
      }
      retries = 0;
      set(bl, "outputFile", f);
      ((List<?>) get(bl, "logOutput")).clear();
      set(bl, "nextUndo", -1);
      startState = gm.encode(start);
      set(bl, "beginningState", start);
      set(bl, "dontUndoPast", 0);
      action(bl, "undoAction", false);
      action(bl, "endLogAction", false);   // the log ends and is saved by itself; no "save the log?" question on closing
      action(bl, "newLogAction", false);
      gm.setGameFile(f.getName(), GameModule.GameFileMode.LOGGING_GAME);
      Object prompt = gm.getPrefs().getValue("promptLogComment");
      try { gm.getPrefs().setValue("promptLogComment", Boolean.FALSE); } catch (RuntimeException ignored) { }
      set(bl, "metadata", new VASSAL.build.module.metadata.SaveMetaData());
      try { if (prompt != null) gm.getPrefs().setValue("promptLogComment", prompt); } catch (RuntimeException ignored) { }
      current = f;
      ccue.vassal.ChatLog.saveTo(ccue.vassal.LogNames.beside(f, " chat.txt").toPath());   // the chat, indexed, beside the log
      startTimeline(f, resumed);
      if (onBegin != null) try { onBegin.run(); } catch (RuntimeException ignored) { }
      gm.warn(I18n.t("ui.module.autoLog", "Documents/CCSBUE Logs/" + dir.getName() + "/" + (f.getParentFile().equals(dir) ? "" : f.getParentFile().getName() + "/") + f.getName()));
      bl.write();
    } catch (Exception | LinkageError e) {
      current = null;
      if (Boolean.getBoolean("ccsbue.debugLog")) e.printStackTrace();
      gm.warn(I18n.t("ui.module.autoLogFailed", String.valueOf(e.getMessage())));
    }
  }

  // ---- results: the game's timeline and seats beside its log (cc-ue-core docs/results-format.md)
  /** The timeline of the game being logged ("Game NNN.times" / "Game NNN.seats"), or null. */
  static TimelineRecorder timeline;
  static void startTimeline(File f, boolean resumed) {
    CCSBUEModule m = CCSBUEModule.getInstance();
    ccsbue.engine.Game g = m == null ? null : m.game;
    timeline = new TimelineRecorder(f.toPath());
    if (g == null) return;
    if (resumed) timeline.resume(g.historySize()); else timeline.action(g.historySize() - 1, true);
    seats(m, g.historySize() - 1);
  }
  /** An action was applied here: made on this computer (local) or received. */
  static void actionApplied(ccsbue.engine.Game g, boolean local) {
    if (timeline != null && g != null && current != null) timeline.action(g.historySize() - 1, local);
  }
  /** This computer's player holds these sides from this action on (both in hot seat or solo; none as observer). */
  static void seats(CCSBUEModule m, int from) {
    if (timeline == null || m == null) return;
    ccue.engine.Side mine = m.mySide();
    if (mine != null) timeline.seats(Math.max(0, from), mine.name(), "*");
    else if (m.isHotSeat()) for (ccue.engine.Side s : ccue.engine.Side.values()) timeline.seats(Math.max(0, from), s.name(), "*");
  }
  /** This game's log is finished (a restart): the next game is logged in a file of its own. */
  static void end() {
    File f = current;
    ccue.vassal.ChatLog.saveTo(null);
    if (f == null) return;
    flush();
    GameModule gm = GameModule.getGameModule();
    BasicLogger bl = gm == null ? null : gm.getBasicLogger();
    try {
      if (bl != null && f.equals(get(bl, "outputFile"))) {
        ((List<?>) get(bl, "logOutput")).clear();
        set(bl, "outputFile", null); set(bl, "beginningState", null); set(bl, "nextUndo", -1);
        action(bl, "newLogAction", true);
      }
    } catch (Exception ignored) { }
    current = null; startState = null; timeline = null;
  }

  /**
   * Save the log after an action, so it is complete whenever the game is closed: compressed and written in the
   * background by core's LogSaver (as CCA and CCN). VASSAL's own write, made here after every action until now, also
   * started a new Java process each time to tell its Module Manager (Mark's iMac, 3 Dec 2026: one every 1 to 3 seconds);
   * the background write does not (core v0.73.1). The Module Manager is told when the log is written at once
   * ({@link #flush()}: a report, the game closing or restarting).
   */
  static void flushSoon() { flush(true); }
  /** Save the log now (a report, the game closing or restarting). */
  static void flush() { flush(false); }
  static void flush(boolean background) {
    if (background && !javax.swing.SwingUtilities.isEventDispatchThread()) { javax.swing.SwingUtilities.invokeLater(() -> flush(true)); return; }
    GameModule gm = GameModule.getGameModule(); if (gm == null || current == null) return;
    BasicLogger bl = gm.getBasicLogger();
    try {
      if (bl == null || !current.equals(get(bl, "outputFile"))) { current = null; return; }   // the game was closed or another log begun
      if (startState != null) set(bl, "beginningState", gm.decode(startState));
      if (background) ccue.vassal.LogSaver.write(bl, null, null); else ccue.vassal.LogSaver.writeNow(bl);
    } catch (Exception e) { /* try again after the next action */ }
  }

  private static Field field(String n) throws NoSuchFieldException { Field f = BasicLogger.class.getDeclaredField(n); f.setAccessible(true); return f; }
  private static void set(BasicLogger bl, String n, Object v) throws Exception { field(n).set(bl, v); }
  private static Object get(BasicLogger bl, String n) throws Exception { return field(n).get(bl); }
  private static void action(BasicLogger bl, String n, boolean on) throws Exception { Object a = get(bl, n); if (a instanceof javax.swing.Action) ((javax.swing.Action) a).setEnabled(on); }
}
