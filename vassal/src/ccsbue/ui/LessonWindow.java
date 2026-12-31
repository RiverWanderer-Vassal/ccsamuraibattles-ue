// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import ccsbue.engine.Action;
import ccsbue.lessons.Lesson;
import ccue.engine.Side;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.border.*;

/**
 * A lesson of the tutorial in its own window, ported from CCA UE's (Mark, 31 Dec 2026: lessons for Samurai Battles): the
 * battlefield as in a game, with the coach beside it. The coach gives each step; the player's actions are checked against
 * it (anything else is refused with the step's text); the other side answers by a fixed policy. Then "Try it yourself"
 * with a goal. Nothing is logged or saved, and the lesson ends with its try: there is no going on with it as a game, so
 * the Guest Module has it too (Guest Module rules, #20). A step's text may hold "{unit x,y}" and "{terrain x,y}" (the
 * hover card of that hex) and a step may show a Command card's face ("card: NAME") or a Dragon card's ("card: DRAGON:NAME").
 */
public final class LessonWindow implements Controller {
  final LessonGame lg; final Consumer<String> onFinished;
  final JDialog win; final GamePanel panel;
  final JLabel head = new JLabel(), stepNo = new JLabel(), cardFace = new JLabel();
  final JEditorPane text = new JEditorPane("text/html", "");
  final JButton next = button(I18n.t("ui.lessons.next")), restartStep = button(I18n.t("ui.lessons.restartStep")), restartLesson = button(I18n.t("ui.lessons.restartLesson")),
    tryAgain = button(I18n.t("ui.lessons.tryAgain")), finish = button(I18n.t("ui.lessons.finish")), close = button(I18n.t("ui.lessons.close"));
  /** The try's outcome on show: 0 under way, 1 the goal met, 2 the turn over without it. */
  int outcome;
  /** Back a step (a lesson whose steps only show things: they change nothing). */
  final JButton back = button(I18n.t("ui.lessons.back"));

  static JButton button(String t) { JButton b = new ccue.ui.ReadableButton(t); b.setFocusable(true); return b; }
  /** What the module shows when a step asks for it ("open: front", "browser"...): set by the module. */
  public static Consumer<String> opener;
  /** Stops listening to the module's signals (the window closed). */
  Runnable unlisten;
  /** A key's words for the coach: its text, with any "{0}" and what follows matched as "anything" (as CCN UE). */
  static String words(String key) {
    java.util.function.BiFunction<String, Object[], String> own = (k, x) -> I18n.has(k) ? I18n.t(k, x) : null;
    String t = I18n.has(key) ? I18n.t(key) : key.startsWith("start.") ? ccue.ui.StartStrings.t(own, key) : key.startsWith("setup.") ? ccue.setup.SetupStrings.t(own, key) : I18n.t(key);
    int b = t.indexOf('{');
    return b < 0 ? t : t.substring(0, b).trim() + "*";
  }
  /** A wait pattern's words: "click:key:ui.x" -> "click:" + the words of ui.x; "key:F5" (a key) is left as it is. */
  static String waitWords(String p) {
    int k = -1; for (String pre : new String[] { "key:ui.", "key:start.", "key:setup.", "key:intro." }) { k = p.indexOf(pre); if (k >= 0) break; }
    if (k < 0) return p;
    return p.substring(0, k) + words(p.substring(k + 4));
  }
  static { LessonGame.resolveWait = LessonWindow::waitWords; }
  static boolean usable(JButton b) { return b.isEnabled() && !ccue.ui.FrontDoor.suppressed(b); }

  public LessonWindow(Window owner, Lesson l, Consumer<String> onFinished) {
    this.lg = new LessonGame(l); this.onFinished = onFinished;
    win = new JDialog(owner, I18n.t("ui.lessons.title") + " — " + l.title, Dialog.ModalityType.MODELESS);
    win.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);   // the close button ends the lesson (core v0.206.0, from the 12 Days work)
    panel = l.inModule() ? null : new GamePanel(this);
    JPanel coach = new JPanel(new BorderLayout(0, 8));
    coach.setBackground(new Color(0xfbf6e8)); coach.setBorder(new CompoundBorder(new MatteBorder(0, 2, 0, 0, new Color(0xc9a640)), new EmptyBorder(12, 14, 12, 14)));
    coach.setPreferredSize(new Dimension(360, 600));
    head.setText("<html><b style='font-size:15px'>" + l.title + "</b><br><span style='color:#6b5a37'>" + l.rules + "</span></html>");
    JPanel top = new JPanel(new BorderLayout(0, 6)); top.setOpaque(false); top.add(head, BorderLayout.NORTH); top.add(stepNo, BorderLayout.CENTER);
    cardFace.setHorizontalAlignment(SwingConstants.CENTER); top.add(cardFace, BorderLayout.SOUTH);
    stepNo.setForeground(new Color(0x6b5a37));
    text.setEditable(false); text.setOpaque(false); text.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    text.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
    JScrollPane sp = new JScrollPane(text); sp.setBorder(null); sp.setOpaque(false); sp.getViewport().setOpaque(false);
    JPanel buttons = new JPanel(); buttons.setLayout(new BoxLayout(buttons, BoxLayout.Y_AXIS)); buttons.setOpaque(false);   // hidden buttons take no room
    // Feedback… (cc-ue-core Feedback; Mark, 23 Nov 2026: "in tutorials ... have the comment button for feedback - via github issues")
    JButton feedback = ccue.vassal.Feedback.button(ccue.vassal.Feedback.TUTORIAL, this::where);
    for (JButton b : new JButton[] { next, back, tryAgain, finish, restartStep, restartLesson, close, feedback }) {
      b.setAlignmentX(Component.LEFT_ALIGNMENT); b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30)); buttons.add(b); buttons.add(Box.createVerticalStrut(6));
    }
    coach.add(top, BorderLayout.NORTH); coach.add(sp, BorderLayout.CENTER); coach.add(buttons, BorderLayout.SOUTH);
    next.addActionListener(e -> { lg.next(); outcome = 0; refresh(); });
    back.addActionListener(e -> { if (readOnly() && lg.step > 0) { int to = lg.step - 1; lg.restartLesson(); for (int i = 0; i < to; i++) lg.next(); outcome = 0; refresh(); } });
    restartStep.addActionListener(e -> { lg.restartStep(); outcome = 0; refresh(); });
    restartLesson.addActionListener(e -> { lg.restartLesson(); outcome = 0; refresh(); });
    tryAgain.addActionListener(e -> { lg.startTry(); outcome = 0; refresh(); });
    finish.addActionListener(e -> { if (onFinished != null) onFinished.accept(l.id); win.dispose(); });
    close.addActionListener(e -> win.dispose());
    JPanel root = new JPanel(new BorderLayout()); if (panel != null) root.add(panel, BorderLayout.CENTER); root.add(coach, panel != null ? BorderLayout.EAST : BorderLayout.CENTER);
    win.setContentPane(root);
    Rectangle scr = owner != null && owner.getGraphicsConfiguration() != null ? owner.getGraphicsConfiguration().getBounds() : new Rectangle(0, 0, 1440, 875);
    if (panel != null) { win.setSize(Math.min(1440, scr.width - 40), Math.min(875, scr.height - 60)); win.setLocationRelativeTo(owner); }
    else {   // the module course: the coach stands at the right of the screen, beside the module's own windows (as CCN UE)
      win.setSize(380, Math.min(620, scr.height - 80)); win.setLocation(scr.x + scr.width - 380 - 12, scr.y + 60);
      win.setAlwaysOnTop(true);
    }
    // what the player does in the module comes back as signals (core Coach); the lit anchors follow the steps
    unlisten = ccue.ui.Coach.listen(sig -> SwingUtilities.invokeLater(() -> {
      if (!win.isDisplayable()) return;
      LessonGame.Result r = lg.signal(sig);
      if (r == LessonGame.Result.TRY_SUCCESS) outcome = 1;
      if (r != LessonGame.Result.REFUSED) refresh();
    }));
    if (panel == null) ccue.ui.Coach.coachWindow = win;   // the module course: the coach steps aside from what it points at
    win.addWindowListener(new java.awt.event.WindowAdapter() {
      @Override public void windowClosed(java.awt.event.WindowEvent e) { if (unlisten != null) unlisten.run(); unlisten = null; ccue.ui.Coach.clear(); if (ccue.ui.Coach.coachWindow == win) ccue.ui.Coach.coachWindow = null; }
    });
    // keys: Right arrow or Page Down is Next, Left arrow or Page Up is Back (the reference sections)
    JRootPane rp = win.getRootPane();
    rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("RIGHT"), "lessonNext"); rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("PAGE_DOWN"), "lessonNext");
    rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("LEFT"), "lessonBack"); rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("PAGE_UP"), "lessonBack");
    rp.getActionMap().put("lessonNext", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { if (next.isVisible() && usable(next)) next.doClick(); else if (finish.isVisible() && usable(finish)) finish.doClick(); } });
    rp.getActionMap().put("lessonBack", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { if (back.isVisible() && usable(back)) back.doClick(); } });
    refresh();
  }
  /** (tests) Next, as the button would, when it is offered. */
  public void nextForTest() { if (lg.canNext()) { lg.next(); outcome = 0; refresh(); } }
  public void show() { ccue.ui.OneWindow.track("ccsb.lesson", win); win.setVisible(true); }
  /** A lesson with nothing to do but read (the reference sections): Back is offered, Restart is not. */
  boolean readOnly() { for (Lesson.Step s : lg.lesson.steps) if (!s.isRead()) return false; return lg.lesson.tryIt == null || "none".equals(lg.lesson.tryIt.goal); }

  /** Where the player is, for feedback: "L2 Infantry: step 4 of 9", or "…: try it yourself". */
  String where() {
    String at = lg.inTry() ? "try it yourself" : "step " + (lg.step + 1) + " of " + lg.lesson.steps.size();
    return lg.lesson.id + " " + lg.lesson.title + ": " + at;
  }

  void refresh() {
    Lesson.Step st = lg.current();
    boolean tryShown = lg.inTry();
    StringBuilder b = new StringBuilder("<html><body style='font-family:sans-serif;font-size:13px'>");
    String card = "";
    if (!tryShown) {
      stepNo.setText(I18n.t("ui.lessons.step", lg.step + 1, lg.lesson.steps.size()));
      b.append(expand(st.say));
      if (!lg.stepDone && !st.todo.isEmpty()) b.append("<p style='color:#2e6b2e'><b>").append(st.todo).append("</b></p>");   // what to do, and where
      if (lg.stepDone && !st.done.isEmpty()) b.append("<p style='color:#2e6b2e'><b>").append(expand(st.done)).append("</b></p>");
      if (panel != null) panel.lessonSpec = st.light; card = st.card;
    } else {
      Lesson.Try t = lg.lesson.tryIt;
      stepNo.setText(I18n.t("ui.lessons.try"));
      if (t != null) b.append(expand(t.say));
      if (outcome == 1 && t != null && !t.success.isEmpty()) b.append("<p style='color:#2e6b2e'><b>").append(t.success).append("</b></p>");
      if (outcome == 2) b.append("<p style='color:#9a3412'><b>").append(I18n.t("ui.lessons.notThisTime")).append("</b></p>");
      if (panel != null) panel.lessonSpec = null;
    }
    showCard(card);
    text.setText(b.append("</body></html>").toString()); text.setCaretPosition(0);
    boolean noGoal = tryShown && (lg.lesson.tryIt == null || "none".equals(lg.lesson.tryIt.goal));
    boolean ro = readOnly();
    next.setVisible(!tryShown); ccue.ui.FrontDoor.available(next, lg.canNext(), null);
    back.setVisible(ro); ccue.ui.FrontDoor.available(back, lg.step > 0, null);
    restartStep.setVisible(!tryShown && !ro);
    restartLesson.setVisible(!ro);
    tryAgain.setVisible(tryShown && !noGoal); ccue.ui.FrontDoor.available(tryAgain, outcome != 0 || lg.trying, null);
    finish.setVisible(tryShown); ccue.ui.FrontDoor.available(finish, noGoal || outcome != 0, null);
    if (panel != null) panel.refresh();
    coachModule(st, tryShown);
    SwingUtilities.invokeLater(() -> { if (next.isVisible() && usable(next)) next.requestFocusInWindow(); else if (finish.isVisible() && usable(finish)) finish.requestFocusInWindow(); });
  }
  /** The step whose "open:" was last done (each step, and the try, opens its window once, as it begins). */
  int openedFor = -2;
  /** The module course: the step's window opened as it begins, and what it points at lit (core Coach). */
  void coachModule(Lesson.Step st, boolean tryShown) {
    int at = tryShown ? -1 : lg.step;
    String open = tryShown ? (lg.lesson.tryIt == null ? "" : lg.lesson.tryIt.open) : st.open;
    if (openedFor != at) { openedFor = at; if (!open.isEmpty() && opener != null) { String o = open; SwingUtilities.invokeLater(() -> opener.accept(o)); } }
    String point = tryShown ? (lg.lesson.tryIt == null || outcome != 0 ? "" : lg.lesson.tryIt.point) : (lg.stepDone && !st.waits.isEmpty() ? "" : st.point);
    String p = point;
    // lit a moment later, once a window the step opens is on screen
    javax.swing.Timer t = new javax.swing.Timer(open.isEmpty() ? 50 : 600, e -> { if (win.isDisplayable()) ccue.ui.Coach.light(p.isEmpty() ? null : p, LessonWindow::words); });
    t.setRepeats(false); t.start();
  }
  /** The card face a step shows (the Cards sections), at a size that leaves room for the text. */
  void showCard(String card) {
    if (card == null || card.isEmpty()) { cardFace.setIcon(null); cardFace.setVisible(false); return; }
    String file;
    try { file = card.startsWith("DRAGON:") ? CardFaces.file(Dragon.valueOf(card.substring(7))) : CardFaces.file(Card.valueOf(card)); }
    catch (IllegalArgumentException e) { cardFace.setVisible(false); return; }
    BufferedImage im = file == null ? null : Art.get(file);
    if (im == null) { cardFace.setIcon(null); cardFace.setVisible(false); return; }
    int h = 260, w = Math.max(1, im.getWidth() * h / Math.max(1, im.getHeight()));
    cardFace.setIcon(ccue.ui.SharpIcon.of(im, w, h)); cardFace.setVisible(true);
  }
  /** "{unit x,y}" and "{terrain x,y}" in a step's text: that hex's hover card (MiniAid), as the battlefield shows it. */
  String expand(String s) {
    if (s == null || s.indexOf('{') < 0 || lg.game == null) return s;
    Matcher m = Pattern.compile("\\{(unit|terrain) (\\d+,\\d+)\\}").matcher(s); StringBuffer out = new StringBuffer();
    while (m.find()) {
      Board.Hex h = Board.parse(m.group(2)); String r = "";
      Game g = lg.game;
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
  javax.swing.Timer refusedLater;
  @Override public void act(Action a) {
    LessonGame.Result r = lg.act(a);
    switch (r) {
      case REFUSED: {
        // said a moment later, and not if an action is taken meanwhile (the first click of a double-click)
        String say = "next".equals(lg.hint) ? I18n.t("ui.lessons.pressNext") : I18n.t("ui.lessons.notNow", plain(lg.hint));
        int at = lg.game.historySize();
        if (refusedLater != null) refusedLater.stop();
        boolean blank = !"next".equals(lg.hint) && plain(lg.hint).isEmpty();   // a try met or over: nothing to say
        refusedLater = new javax.swing.Timer(450, e -> { if (lg.game.historySize() == at && !blank) panel.flash(say); });
        refusedLater.setRepeats(false); refusedLater.start();
        break;
      }
      case TRY_SUCCESS: outcome = 1; break;
      case TRY_OVER: outcome = 2; break;
      default:
    }
    refresh();
  }
  static String plain(String html) { return html == null ? "" : html.replaceAll("\\{(unit|terrain) [0-9,]+\\}", "").replaceAll("<[^>]+>", "").replaceAll("\\s+", " ").trim(); }
  /** Undo: the step (or the try) starts again. */
  @Override public void requestUndo() { lg.restartStep(); outcome = 0; refresh(); }
  @Override public void requestOverride(Action a) { }

  // ---------------------------------------------------------------- the course list

  /**
   * The Tutorial (the Start Screen's Learn and Help): the module course, then the rule book's lessons, each ticked once
   * finished.
   */
  public static void showCourses(Window owner, Set<String> done, Consumer<String> markDone) { showCourses(owner, done, markDone, null); }
  /** startAmong: the first of these lessons not done is chosen and started at once (Start here). */
  public static void showCourses(Window owner, Set<String> done, Consumer<String> markDone, List<String> startAmong) {
    if (ccue.ui.OneWindow.front("ccsb.lessons")) return;   // one window of each kind (core standards)
    List<Lesson> rules = LessonGame.library();
    JDialog d = new JDialog(owner, I18n.t("ui.lessons.title"), Dialog.ModalityType.MODELESS);
    DefaultListModel<Object> m = new DefaultListModel<>();
    String course = null;   // a heading for each course: the basics on Section cards, then the other cards (Mark, 22 Nov 2026)
    for (Lesson l : rules) {
      if (!l.course.equals(course)) { course = l.course; m.addElement(I18n.t("dragons".equals(course) ? "ui.lessons.courseDragons" : "module".equals(course) ? "ui.lessons.courseModule" : "ui.lessons.courseRules")); }
      m.addElement(l);
    }
    JList<Object> list = new JList<>(m);
    list.setCellRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> li, Object v, int i, boolean sel, boolean f) {
        if (v instanceof Lesson) {
          Lesson l = (Lesson) v; int k = 0; for (int j = i; j >= 0 && li.getModel().getElementAt(j) instanceof Lesson; j--) k++;
          JLabel c = (JLabel) super.getListCellRendererComponent(li, (done.contains(l.id) ? "✓  " : "     ") + k + ".  " + l.title, i, sel, f);
          c.setBorder(new EmptyBorder(4, 18, 4, 8)); return c;
        }
        JLabel c = (JLabel) super.getListCellRendererComponent(li, v, i, false, false);
        c.setFont(c.getFont().deriveFont(Font.BOLD)); c.setForeground(new Color(0x2b2418));
        c.setBorder(new EmptyBorder(8, 6, 2, 6)); return c;
      }
    });
    list.setSelectionModel(new DefaultListSelectionModel() {
      @Override public void setSelectionInterval(int a, int b) { if (m.getElementAt(b) instanceof Lesson) super.setSelectionInterval(a, b); }
    });
    for (int i = 0; i < m.size(); i++) if (m.get(i) instanceof Lesson && !done.contains(((Lesson) m.get(i)).id)) { list.setSelectedIndex(i); break; }
    if (list.getSelectedIndex() < 0) for (int i = 0; i < m.size(); i++) if (m.get(i) instanceof Lesson) { list.setSelectedIndex(i); break; }
    JButton start = new ccue.ui.ReadableButton(I18n.t("ui.lessons.start")), close = new ccue.ui.ReadableButton(I18n.t("ui.lessons.close"));
    Runnable go = () -> {
      Object v = list.getSelectedValue(); if (!(v instanceof Lesson)) return;
      if (ccue.ui.OneWindow.front("ccsb.lesson")) return;   // one lesson at a time: the open one comes to the front
      new LessonWindow(owner, (Lesson) v, id -> {
        done.add(id); if (markDone != null) markDone.accept(id);
        int at = -1; for (int i = 0; i < m.size(); i++) if (m.get(i) instanceof Lesson && ((Lesson) m.get(i)).id.equals(id)) at = i;
        for (int i = at + 1; at >= 0 && i < m.size(); i++) if (m.get(i) instanceof Lesson) { list.setSelectedIndex(i); list.ensureIndexIsVisible(i); break; }
        list.repaint(); d.toFront(); start.requestFocusInWindow();
      }).show();
    };
    start.addActionListener(e -> go.run()); close.addActionListener(e -> d.dispose());
    if (startAmong != null) {   // Start here: its lessons, the first not yet done
      String want = null; for (String id : startAmong) if (!done.contains(id)) { want = id; break; }
      if (want == null && !startAmong.isEmpty()) want = startAmong.get(0);
      for (int i = 0; want != null && i < m.size(); i++) if (m.get(i) instanceof Lesson && ((Lesson) m.get(i)).id.equals(want)) { list.setSelectedIndex(i); list.ensureIndexIsVisible(i); break; }
      SwingUtilities.invokeLater(go);
    }
    list.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) go.run(); } });
    JPanel bs = new JPanel(new FlowLayout(FlowLayout.RIGHT)); bs.add(ccue.vassal.Feedback.button(ccue.vassal.Feedback.TUTORIAL, () -> "the list of lessons")); bs.add(start); bs.add(close);
    JPanel p = new JPanel(new BorderLayout(0, 8)); p.setBorder(new EmptyBorder(10, 10, 10, 10));
    JLabel intro = new JLabel("<html><body style='width:350px'>" + I18n.t("ui.lessons.intro") + "</body></html>");
    p.add(intro, BorderLayout.NORTH); p.add(new JScrollPane(list), BorderLayout.CENTER); p.add(bs, BorderLayout.SOUTH);
    d.setContentPane(p); d.setSize(520, 640); d.setLocationRelativeTo(owner); ccue.ui.OneWindow.track("ccsb.lessons", d); d.setVisible(true);
    SwingUtilities.invokeLater(start::requestFocusInWindow);
  }
}
