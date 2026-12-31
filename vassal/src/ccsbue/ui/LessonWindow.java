// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccsbue.engine.Action;
import ccue.engine.Side;
import ccue.lesson.Lesson;
import ccue.ui.LessonCoach;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.*;

/**
 * A lesson of the tutorial in its own window: the battlefield as in a game, with core's coach beside it (ccue.ui.LessonCoach,
 * the Napoleonics tutorial's window; Mark, 31 Dec 2026: "generic stuff should be core"), or the coach alone beside the
 * module's own windows (the "Using the module" course). Nothing is logged or saved, and the lesson ends with its try, so
 * the Guest Module has it too. A step's text may hold "{unit x,y}" and "{terrain x,y}" (the hover card of that hex) and a
 * step may show a Command card's face ("card: NAME") or a Dragon card's ("card: DRAGON:NAME").
 */
public final class LessonWindow implements Controller, LessonCoach.Host {
  final LessonGame lg;
  final GamePanel panel;
  final LessonCoach<Game, Action> coach;
  public final Window win;
  /** What the module shows when a step asks for it ("open: front", "browser"...): set by the module. */
  public static Consumer<String> opener;
  /** Keeps a step's "keep:" display option as the player's own setting: set by the module (else ViewOptions.set). */
  public static java.util.function.BiConsumer<ViewOptions.Opt, Boolean> keeper;

  public LessonWindow(Window owner, Lesson l, Consumer<String> onFinished) {
    lg = new LessonGame(l);
    panel = l.inModule() ? null : new GamePanel(this);
    coach = new LessonCoach<>(owner, lg, this, "ccsbue/lessonWindows", "ccsb.lesson", onFinished);
    win = coach.win;
  }
  public void show() { coach.show(); }
  /** (tests) Next, as the button would, when it is offered. */
  public void nextForTest() { coach.nextForTest(); }

  /** A key's words for the coach: its text, with any "{0}" and what follows matched as "anything" (as CCN UE). */
  static String words(String key) {
    java.util.function.BiFunction<String, Object[], String> own = (k, x) -> I18n.has(k) ? I18n.t(k, x) : null;
    String t = I18n.has(key) ? I18n.t(key) : key.startsWith("start.") ? ccue.ui.StartStrings.t(own, key) : key.startsWith("setup.") ? ccue.setup.SetupStrings.t(own, key) : I18n.t(key);
    int b = t.indexOf('{');
    return b < 0 ? t : t.substring(0, b).trim() + "*";
  }

  // ---------------------------------------------------------------- core LessonCoach.Host
  @Override public ccue.ui.Strings strings() { return I18n::t; }
  @Override public JComponent board() { return panel; }
  @Override public void boardChanged(String light) { if (panel != null) { panel.lessonSpec = light; panel.refresh(); } }
  @Override public void flash(String text) { if (panel != null) panel.flash(text); }
  @Override public Icon card(String card) { return cardIcon(card); }
  @Override public String expand(String html) { return expand(lg.game, html); }
  @Override public String anchorWords(String key) { return words(key); }
  @Override public void open(String what) { if (opener != null) opener.accept(what); }
  ViewOptions.Opt opt(String option) { try { return ViewOptions.Opt.valueOf(option); } catch (IllegalArgumentException e) { return null; } }
  @Override public String keepLabel(String option) { ViewOptions.Opt o = opt(option); return o == null || !I18n.has("ui.opt." + o.name()) ? null : I18n.t("ui.opt." + o.name()); }
  @Override public boolean keepOn(String option) { ViewOptions.Opt o = opt(option); return o != null && ViewOptions.on(o); }
  @Override public void keep(String option, boolean on) {
    ViewOptions.Opt o = opt(option); if (o == null) return;
    if (keeper != null) { ViewOptions.setQuiet(o, on); keeper.accept(o, on); } else ViewOptions.set(o, on);
  }
  @Override public JButton feedback(java.util.function.Supplier<String> where) { return ccue.vassal.Feedback.button(ccue.vassal.Feedback.TUTORIAL, where); }

  /** The card face a step shows (the Cards sections), at a size that leaves room for the text. */
  static Icon cardIcon(String card) {
    if (card == null || card.isEmpty()) return null;
    String file;
    try { file = card.startsWith("DRAGON:") ? CardFaces.file(Dragon.valueOf(card.substring(7))) : CardFaces.file(Card.valueOf(card)); }
    catch (IllegalArgumentException e) { return null; }
    BufferedImage im = file == null ? null : Art.get(file);
    if (im == null) return null;
    int h = 260, w = Math.max(1, im.getWidth() * h / Math.max(1, im.getHeight()));
    return ccue.ui.SharpIcon.of(im, w, h);
  }
  /** "{unit x,y}" and "{terrain x,y}" in a step's text: that hex's hover card (MiniAid), as the battlefield shows it. */
  static String expand(Game g0, String s) {
    if (s == null || s.indexOf('{') < 0 || g0 == null) return s;
    Matcher m = Pattern.compile("\\{(unit|terrain) (\\d+,\\d+)\\}").matcher(s); StringBuffer out = new StringBuffer();
    while (m.find()) {
      Board.Hex h = Board.parse(m.group(2)); String r = "";
      Game g = g0;
      if (m.group(1).equals("unit")) { Piece u = g.unitAt(h); if (u != null) r = MiniAid.unit(g, u); }
      else r = MiniAid.terrain(g, h);
      m.appendReplacement(out, Matcher.quoteReplacement(r));
    }
    m.appendTail(out); return out.toString();
  }

  // ---------------------------------------------------------------- Controller
  @Override public Game game() { return lg.game; }
  @Override public boolean canAct(Side s) { return s == lg.player; }
  @Override public Side viewSide() { return lg.player; }
  @Override public boolean isHotSeat() { return false; }
  @Override public boolean tourWanted() { return false; }
  @Override public boolean mayStart() { return false; }
  @Override public boolean landCards() { return false; }
  @Override public Boolean canUndoNow() { return lg.canUndo(); }
  @Override public void act(Action a) { coach.act(a); }
  /** Undo (the Undo arrow, Ctrl/Cmd+Z): the player's last action in this step or try is taken back, as in a game. */
  @Override public void requestUndo() { coach.requestUndo(); }
  @Override public void requestOverride(Action a) { }

  // ---------------------------------------------------------------- the course list (core LessonList)

  static final List<String[]> COURSES = Arrays.asList(new String[] { "module", "ui.lessons.courseModule" }, new String[] { "rules", "ui.lessons.courseRules" }, new String[] { "dragons", "ui.lessons.courseDragons" });
  /** The Tutorial (the Start Screen's Learn and Help): the module course, then the rule book's lessons, each ticked once finished. */
  public static void showCourses(Window owner, Set<String> done, Consumer<String> markDone) { showCourses(owner, done, markDone, null); }
  /** startAmong: the first of these lessons not done is chosen and started at once (Start here). */
  public static void showCourses(Window owner, Set<String> done, Consumer<String> markDone, List<String> startAmong) {
    ccue.ui.LessonList.show(owner, I18n::t, LessonGame.library(), COURSES, done, markDone,
        (l, onDone) -> new LessonWindow(owner, l, onDone).show(), startAmong,
        () -> ccue.vassal.Feedback.button(ccue.vassal.Feedback.TUTORIAL, () -> "the list of lessons"), "ccsb.lessons", "ccsb.lesson");
  }
}
