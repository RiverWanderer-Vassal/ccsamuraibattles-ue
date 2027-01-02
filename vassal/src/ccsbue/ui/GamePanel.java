// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;
import ccue.ui.Magnifier;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccsbue.engine.*;
import ccsbue.engine.Action;
import ccsbue.engine.Decision.Kind;
import ccsbue.engine.Types.*;
import ccue.ui.FrontDoor;
import ccue.ui.PromptKit;
import ccue.ui.PromptKit.Role;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.text.*;

/**
 * Whole-screen layout (the CCN UE layout; a 13-inch laptop at 1440 × 810 is the benchmark): one strip for both sides
 * (army, commander, Victory Banners; the side deciding gets the larger part), a prompt bar with the current choice and
 * its buttons, the battlefield at a fixed position, the hand down the left, and a right column with the card table
 * (card in play, deck, discards, the I Am Spartacus / Rally dice), the battle log and the Undo / Player Aids /
 * Battle notes / More… buttons.
 */
public final class GamePanel extends JPanel {
  final Controller c;
  final BoardCanvas board;
  final StatusBar leftBar = new StatusBar(), rightBar = new StatusBar();
  { rightBar.mirror = true; }   // the right-hand bar mirrors the left: emblem at the outer edge
  final JPanel prompt = new JPanel(new BorderLayout(8, 0)) {
    // the gold edge while the game waits for this screen's answer (core v0.112.0 PromptAttention; Mark, 22 Dec 2026)
    @Override public void paint(Graphics g) { super.paint(g); if (attention != null) attention.paint(g); }
  };
  /** The prompt strip's gold edge while the game waits for this screen's answer (core standard "The game's question is hard
   *  to miss"; Mark, 22 Dec 2026, vassal-module-issues #158). Painted only: the strip never changes size. */
  final ccue.ui.PromptAttention attention = new ccue.ui.PromptAttention(prompt, "CCSB");
  /** The questions the gold edge is for: the game stops for an answer the player was not already on with (an answer to a
   *  close combat, flags and retreats, a lone Leader's retreat, gaining ground, a bonus attack, a Leader check). The other
   *  side's Dragon card windows and choices count too, and a card to play when the turn comes over from the other player. */
  static final java.util.EnumSet<Kind> ASK_KINDS = java.util.EnumSet.of(Kind.RESPOND, Kind.IGNORE_FLAGS, Kind.RETREAT,
      Kind.LEADER_RETREAT, Kind.ADVANCE, Kind.BONUS_ATTACK, Kind.LEADER_CHECK);
  /** This refresh's question for the gold edge (null: none), handed over in {@link #donePrompt}. */
  private Object ask; private Object askShown; private javax.swing.Timer askTimer;
  /** Shows the gold edge for {@code key} once the dice and moves before the question have been shown. */
  void attend(Object key) {
    askShown = key;
    if (key == null || !board.busy()) { attention.waiting(key); return; }
    attention.waiting(null);
    if (askTimer == null) askTimer = new javax.swing.Timer(150, e -> { if (!board.busy()) { askTimer.stop(); attention.waiting(askShown); } });
    askTimer.restart();
  }
  /** Stepping through the computer's turn (core BotStepBar), or null. */
  ccue.ui.BotStepBar botBar;
  /** The prompt; a two-phase tour step's second part slides in (core TourPhases, v0.154.0). */
  final ccue.ui.TourPhases.RevealLabel promptText = new ccue.ui.TourPhases.RevealLabel();
  /** The sentence (and a tour's tick box); the answers sit apart, in fixed places at the strip's end. */
  final JPanel promptLine = new JPanel(new WrapLayout());
  /** The strip's answers in fixed places (core FixedButtons, v0.173.0; standard "Fixed buttons", Mark, 30 Dec 2026: "a
   *  button does not alter it's position between presses"): at the right end, or the left for left-handed players. */
  final ccue.ui.FixedButtons fixed = new ccue.ui.FixedButtons();
  final JPanel promptRow = new JPanel(new BorderLayout(PromptKit.GAP, 0));
  /** The step tag before the sentence (YOUR MOVE, YOUR CHOICE, WAITING, NO CHOICE; the side's own name in hot seat). */
  final PromptKit.Tag tag = new PromptKit.Tag();
  /** This refresh's prompt buttons, placed in role order (Go first, Optional last) when the prompt is done. */
  final List<JButton> pending = new ArrayList<>();
  public final HandBar hand = new HandBar();
  /** A side whose hand was asked for by clicking its army in the strip (until the turn changes), or null. */
  Side pinnedHand; int pinnedTurn;
  final CardTable table = new CardTable();
  /** The card table and its manifest button (tests). */
  public JComponent cardTable() { return table; }
  public JComponent manifestButton() { return table.manifestButton; }
  final JTextPane log = new JTextPane() {   // wraps to the column: never wider than its viewport (no sideways scroll bar)
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
  };
  int logShown = 0;
  int turnSeen = -1;
  Card selectedCard;
  /** The selected card's position in the hand: only the clicked copy of a duplicate is selected (UE common elements item 8). */
  int selectedPos = -1;
  int tourStep = -1; boolean tourShown, wasSetOut;
  final JButton sideButton = new ccue.ui.ReadableButton(I18n.t("ui.panel.changeSide"));
  /** Undo and Redo as core's pair of turning arrows, their hovers saying what each would do (core UndoRedo; standards
   *  "Undo and Redo"). */
  final ccue.ui.UndoRedo undoRedo = new ccue.ui.UndoRedo(new ccue.ui.UndoRedo.Host() {
    public boolean canUndo() { Boolean o = c.canUndoNow(); if (o != null) return o; Game g = c.game(); return g != null && g.historySize() > 1 && !g.lastStepRevealed() && c.undoHint() == null; }
    public String undoWhyNot() { Game g = c.game(); return g == null ? null : g.lastStepRevealed() ? I18n.t("ui.panel.noUndo") : c.undoHint(); }
    public void requestUndo() { if (!FrontDoor.suppressed(undo)) c.requestUndo(); }
    public boolean canRedo() { return c.redoSteps() > 0; }
    public int redoSteps() { return c.redoSteps(); }
    public void requestRedo() { c.requestRedo(); }
  }, I18n::t);
  final JButton undo = undoRedo.undo;
  /** Reset, beside Undo (Back): this phase's steps, or the previous phase's when this one has just begun (core
   *  standards "Back and Reset"; Mark, 3 Dec 2026). */
  final JButton reset = new ccue.ui.ReadableButton(I18n.t("ui.reset.name"));
  /** Turn the battlefield by hand: observers only; players always see their own side at the bottom (solo: the side to play). */
  final JButton flip = new ccue.ui.ReadableButton(I18n.t("ui.panel.flip"));
  /** More… items kept as buttons so that refresh() can show, hide and grey them by role (#30). */
  final JButton banner = new ccue.ui.ReadableButton(I18n.t("ui.panel.overrideBanners")), concede = new ccue.ui.ReadableButton(I18n.t("ui.panel.concede"));
  String flashText; long flashUntil;
  int fsRolledAt = -1; boolean fsPlay;

  static final Color PARCH = new Color(0xf3ecd6), DARK = new Color(0x2b2a33), GOLD = new Color(0xd9a520);
  /** Width of the card table and log column. */
  static final int EAST_W = 232;

  public GamePanel(Controller c) {
    super(new BorderLayout());
    this.c = c;
    LIVE.add(this);
    board = new BoardCanvas(this, c);
    ccue.engine.RulesNote.prefix = I18n.t("ui.rulesNote.prefix");   // core rules notes in the game's words
    // the pointer goes by the battlefield (Pointer.java, from CCN/CCA UE)
    Pointer.board = new Pointer.Board() {
      public JComponent component() { return board; }
      public double[] toFraction(Point p) { return board.toBoardFraction(p); }
      public Point fromFraction(double fx, double fy) { return board.fromBoardFraction(fx, fy); }
    };
    Pointer.mainPanel = GamePanel.class; Pointer.ownPackages = new String[] { "ccsbue.ui.", "ccue.ui." };
    Pointer.onToggle = on -> note(I18n.t(on ? "ui.pointer.on" : "ui.pointer.off"));
    setBackground(DARK);

    promptText.setFont(new Font("SansSerif", Font.BOLD, 15)); promptText.setForeground(new Color(0x2a1d0a));
    prompt.setBackground(PARCH); promptLine.setOpaque(false);
    prompt.setBorder(new CompoundBorder(new MatteBorder(0, 0, 2, 0, new Color(0x8c7a52)), new EmptyBorder(5, 12, 5, 8)));
    JPanel tagBox = new JPanel(new GridBagLayout()); tagBox.setOpaque(false); tagBox.add(tag);
    promptRow.setOpaque(false); promptRow.add(promptLine, BorderLayout.CENTER); promptRow.add(fixed, BorderLayout.EAST);
    prompt.add(tagBox, BorderLayout.WEST); prompt.add(promptRow, BorderLayout.CENTER);
    if (c.botSteps() != null) { botBar = new ccue.ui.BotStepBar(ccue.seat.BotSteps.SHARED, c.botSteps()); prompt.add(botBar, BorderLayout.SOUTH); }   // Pause, Next move, Auto (core v0.82.0)
    promptLine.addComponentListener(new ComponentAdapter() {   // the sentence's real room known only once laid out
      @Override public void componentResized(ComponentEvent e) { SwingUtilities.invokeLater(() -> fitPromptToLine()); }
    });
    prompt.addComponentListener(new ComponentAdapter() {   // re-wrap when the window width changes
      int w = -1;
      @Override public void componentResized(ComponentEvent e) { if (prompt.getWidth() != w) { w = prompt.getWidth(); if (c.game() != null) SwingUtilities.invokeLater(() -> refreshPrompt()); } }
    });

    // both sides share one strip above the battlefield: the side deciding gets most of it, in full; the other is compact.
    // The strip's height never changes, so the battlefield does not move or rescale between turns.
    JPanel sides = new JPanel(null) {
      @Override public void doLayout() {
        int w = getWidth(), h = getHeight();
        double share = leftBar.compact == rightBar.compact ? 0.5 : leftBar.compact ? 0.38 : 0.62;
        int a = (int) Math.round(w * share);
        leftBar.setBounds(0, 0, a, h); rightBar.setBounds(a, 0, w - a, h);
      }
      @Override public Dimension getPreferredSize() { return new Dimension(800, StatusBar.H); }
    };
    sides.add(leftBar); sides.add(rightBar);
    sidesPanel = sides;
    // the prompt strip above the side bars, across the whole window (core standard "The two side bars share the width
    // half each"; Mark, 30 Dec 2026: "above for sure"); with the battlefield when that is in a window of its own
    JPanel north = new JPanel(new BorderLayout()); north.add(sides, BorderLayout.CENTER);
    JPanel centre = new JPanel(new BorderLayout()); centreHead.add(north, BorderLayout.CENTER); centre.add(centreHead, BorderLayout.NORTH); centre.add(board, BorderLayout.CENTER);
    add(prompt, BorderLayout.NORTH);

    log.setEditable(false); log.setBackground(PARCH); log.setFont(new Font("Serif", Font.PLAIN, 13));
    JScrollPane ls = new JScrollPane(log); ls.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER); ls.setBorder(new LineBorder(new Color(0x8c7a52)));
    logBox.add(logHeader(), BorderLayout.NORTH); logBox.add(ls, BorderLayout.CENTER); logBox.setBackground(PARCH);
    logBox.setPreferredSize(new Dimension(EAST_W - 10, 160));
    eastTop.setBackground(DARK);
    east.setBackground(DARK);
    logDock.setBackground(DARK); logDock.add(logBox, BorderLayout.CENTER);
    tools = toolStrip();
    east.setPreferredSize(new Dimension(EAST_W, 600));
    band.setBackground(DARK); band.setPreferredSize(new Dimension(800, BAND_H));
    bandRight.setBackground(DARK);
    this.north = north; this.centre = centre;
    centreSlot.setBackground(DARK); centreSlot.add(centre, BorderLayout.CENTER); centreSlot.setMinimumSize(new Dimension(200, 200));

    // the hand column and the card table / log are on draggable dividers with collapse arrows
    hand.setMinimumSize(new Dimension(0, 0)); east.setMinimumSize(new Dimension(0, 0)); centre.setMinimumSize(new Dimension(200, 200));
    right = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
    right.setResizeWeight(1.0); right.setOneTouchExpandable(true); right.setContinuousLayout(true); right.setBorder(null); right.setDividerSize(9);
    left = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
    left.setResizeWeight(0.0); left.setOneTouchExpandable(true); left.setContinuousLayout(true); left.setBorder(null); left.setDividerSize(9);
    if (left.getUI() instanceof javax.swing.plaf.basic.BasicSplitPaneUI)   // a drag of the hand column is kept on this computer (core CardSizes)
      ((javax.swing.plaf.basic.BasicSplitPaneUI) left.getUI()).getDivider().addMouseListener(new MouseAdapter() {
        @Override public void mouseReleased(MouseEvent e) { if (left.getLeftComponent() == hand && left.getDividerLocation() > 0) handPrefs().putInt("column", left.getDividerLocation()); } });
    right.addComponentListener(new ComponentAdapter() {   // the side panel at its natural width when it (re)appears
      @Override public void componentResized(ComponentEvent e) { if (!eastPlaced && right.getWidth() > 400) { eastPlaced = true; right.setDividerLocation(right.getWidth() - right.getDividerSize() - EAST_W); } }
    });
    placeHands();
    ViewOptions.addListener(() -> SwingUtilities.invokeLater(this::refresh));
    new javax.swing.Timer(1000, e -> { if (c.game() != null && c.clockText(Side.TOP) != null) { c.afterClockTick(); leftBar.repaint(); rightBar.repaint(); } }).start();   // the clocks tick
    new javax.swing.Timer(400, e -> { if (flashText != null && System.currentTimeMillis() > flashUntil) { flashText = null; if (c.game() != null) refreshPrompt(); } }).start();
  }

  /** Game set-up options kept under More… for this game (the rest are under Display…). */
  static final java.util.EnumSet<ViewOptions.Opt> GAME_VIEW_OPTS = java.util.EnumSet.of(ViewOptions.Opt.SOLO_SHOW_HANDS, ViewOptions.Opt.PASS_AND_PLAY,
    ViewOptions.Opt.SOLO_RANDOM_FIRST_STRIKE, ViewOptions.Opt.YUKI_DRAGON_DECK, ViewOptions.Opt.QUICK_START, ViewOptions.Opt.AUTO_LOG);
  /** Display…: every display option, a sub-option under its parent with the └ mark and greyed while the parent is off, a
   *  choice of two as its two answers (core standard of 14 Dec 2026, "Sub-options marked under their parent; no
   *  contradictory ticks"), and the heavy options greyed with the reason as their hover while light graphics is on (core
   *  v0.97.0, "Light graphics on slow computers"). Set-up settings stay in Settings. */
  void displayItems(JPopupMenu m) {
    if (ccue.ui.GraphicsPower.light()) {   // the top line says why some are greyed
      JMenuItem li = new JMenuItem(I18n.t("ui.light.menu")); li.setEnabled(false); li.setToolTipText(tipHtml(ViewOptions.lightTip())); m.add(li); m.addSeparator();
    }
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) {
      if (GAME_VIEW_OPTS.contains(o) || ViewOptions.setupOnly(o) || ViewOptions.PARENT.containsKey(o)) continue;   // sub-options come under their parent
      if (ViewOptions.CHOICE_PARTS.contains(o)) continue;   // with Pieces or Hover over pieces
      if (o == ViewOptions.Opt.FIGURES) {   // Pieces: Blocks, Figures or Labels (core PieceLook, v0.130.0), with their sub-options
        JMenu pm = new JMenu(I18n.t("ui.pieces")); ButtonGroup pg = new ButtonGroup();
        for (String st : ViewOptions.PIECE_KEYS) {   // with One block (as the other games)
          JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.pieces." + st), ViewOptions.pieceKeyRaw().equals(st));
          if (st.equals("FIGURES") && ViewOptions.heavyOff(o)) { it.setEnabled(false); it.setToolTipText(tipHtml(ViewOptions.lightTip())); }
          it.addActionListener(ev -> { ViewOptions.setPieceKey(st); refresh(); }); pg.add(it); pm.add(it);
        }
        m.add(pm); m.add(optionItem(ViewOptions.Opt.FIGURE_BASES, true)); m.add(optionItem(ViewOptions.Opt.FIGURE_ICONS, true)); m.add(optionItem(ViewOptions.Opt.FIGURE_LEADER_ICONS, true));
        continue;
      }
      if (o == ViewOptions.Opt.TOOLTIPS) {   // Unit summary on hover, on or off; Shift always gives the full details (core v0.224.0)
        JCheckBoxMenuItem it = new JCheckBoxMenuItem(I18n.t("ui.unitDetails.summary"), ccue.ui.UnitDetails.summary());
        it.setToolTipText(tipHtml(I18n.t("ui.unitDetails.summaryTip")));
        it.addActionListener(ev -> { ViewOptions.setUnitSummary(it.isSelected()); refresh(); });
        m.add(it);
        continue;
      }
      m.add(optionItem(o, false));
      for (java.util.Map.Entry<ViewOptions.Opt, ViewOptions.Opt> e : ViewOptions.PARENT.entrySet()) if (e.getValue() == o) m.add(optionItem(e.getKey(), true));
      if (o == ViewOptions.Opt.BATTLE_CLOSEUP) {   // its style, a sub-option (core CloseUpCamera, as CCA UE)
        JMenu cm = new JMenu(SUB_MARK + I18n.t("ui.closeUpStyle")); ButtonGroup cg = new ButtonGroup();
        for (String st : ViewOptions.CLOSEUP_STYLES) { JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.closeUpStyle." + st), st.equals(ViewOptions.closeUpStyle())); it.addActionListener(ev -> ViewOptions.setCloseUpStyle(st)); cg.add(it); cm.add(it); }
        cm.setToolTipText(tipHtml(I18n.t("ui.closeUpStyleTip")));
        cm.setEnabled(ViewOptions.on(o));
        m.add(cm);
      }
    }
  }
  static final String SUB_MARK = "\u2514 ";
  static String tipHtml(String t) { return "<html><body style='width:340px'>" + t + "</body></html>"; }
  /** One option: a tick, or a choice of two (standards, "The same option, the same words"); a sub-option marked. */
  JMenuItem optionItem(ViewOptions.Opt o, boolean sub) {
    boolean heavyOff = ViewOptions.heavyOff(o), enabled = !heavyOff && (!sub || ViewOptions.subOn(o));
    Object[] ch = ViewOptions.choice(o);
    JMenuItem item;
    if (ch != null) {
      JMenu mm = new JMenu((sub ? SUB_MARK : "") + I18n.t((String) ch[1])); ButtonGroup bg = new ButtonGroup();
      for (int k = 0; k < 2; k++) { boolean on = k == 0; JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t((String) ch[2 + k]), ViewOptions.raw(o) == on); it.addActionListener(ev -> { ViewOptions.set(o, on); refresh(); }); bg.add(it); mm.add(it); }
      if (I18n.has(ch[1] + "Tip")) mm.setToolTipText(tipHtml(I18n.t(ch[1] + "Tip")));
      item = mm;
    } else {
      JCheckBoxMenuItem it = new JCheckBoxMenuItem((sub ? SUB_MARK : "") + o.text(), ViewOptions.raw(o)); it.addActionListener(ev -> { ViewOptions.set(o, it.isSelected()); refresh(); });
      item = it;
    }
    item.setEnabled(enabled);
    if (heavyOff) item.setToolTipText(tipHtml(ViewOptions.lightTip()));
    return item;
  }

  JPanel toolStrip() {
    JPanel p = new JPanel(new GridLayout(4, 1, 4, 4)); p.setBackground(DARK); p.setBorder(new EmptyBorder(6, 6, 6, 6));
    JButton tour = new ccue.ui.ReadableButton(I18n.t("ui.panel.tour")); tour.addActionListener(e -> startTour());
    JButton notes = new ccue.ui.ReadableButton(I18n.t("ui.panel.battleNotes")); notes.addActionListener(e -> BattleNotes.show(this, c.game()));
    JButton aids = new ccue.ui.ReadableButton(I18n.t("ui.panel.playerAids")); aids.addActionListener(e -> PlayerAids.toggle(this));   // Battle Notes is its first tab
    sideButton.addActionListener(e -> { c.changeSide(); refresh(); });
    reset.addActionListener(e -> resetPhase());
    { // the keyboard standard (cc-ue-core v0.8.0, Mark 13 Nov 2026): Undo on Ctrl+Z (Cmd+Z on a Mac) and PgUp, Player
      // Aids on Esc; nothing else (PgDn is VASSAL's, stepping forward through a log)
      InputMap im = getInputMap(WHEN_IN_FOCUSED_WINDOW); ActionMap am = getActionMap();
      im.put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, (GraphicsEnvironment.isHeadless() ? InputEvent.CTRL_DOWN_MASK : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx())), "ccsbueUndo");
      im.put(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_UP, 0), "ccsbueUndo");
      am.put("ccsbueUndo", new AbstractAction() { @Override public void actionPerformed(ActionEvent e) { if (!FrontDoor.suppressed(undo)) undo.doClick(); } });
      int menu = GraphicsEnvironment.isHeadless() ? InputEvent.CTRL_DOWN_MASK : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();   // Redo: Ctrl+Y, Cmd+Shift+Z, PgDn while there is something to put back
      im.put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, menu | InputEvent.SHIFT_DOWN_MASK), "ccsbueRedo");
      if (menu != InputEvent.META_DOWN_MASK) im.put(KeyStroke.getKeyStroke(KeyEvent.VK_Y, menu), "ccsbueRedo");
      im.put(KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_DOWN, 0), "ccsbueRedo");
      am.put("ccsbueRedo", new AbstractAction() {
        @Override public void actionPerformed(ActionEvent e) { if (c.redoSteps() > 0) c.requestRedo(); }
        @Override public boolean isEnabled() { return c != null && c.redoSteps() > 0; }   // else Page Down stays Vassal's (the next step through a log)
      });
      // F8 holds the clocks (or resumes them), as in the classic modules; a comment on the last action is Ctrl/Cmd+J, or
      // Shift+F8 (core standard "F8 holds the clocks; Ctrl/Cmd+J comments", v0.206.0; F8 needs Fn on many keyboards)
      im.put(KeyStroke.getKeyStroke(KeyEvent.VK_F8, 0), "ccsbueClocks");
      am.put("ccsbueClocks", new AbstractAction() { @Override public void actionPerformed(ActionEvent e) { if (c.game() != null) { c.toggleClocks(); repaint(); } } });
      im.put(KeyStroke.getKeyStroke(KeyEvent.VK_F8, InputEvent.SHIFT_DOWN_MASK), "ccsbueComment");
      im.put(KeyStroke.getKeyStroke(KeyEvent.VK_J, menu), "ccsbueComment");
      am.put("ccsbueComment", new AbstractAction() { @Override public void actionPerformed(ActionEvent e) { if (comment != null) comment.run(); } });
    }
    // Function keys wherever the focus is (core KeyRouter, standards "Function keys work wherever the focus is"; Mark,
    // 20 Nov 2026; as CCA): F1 the player aids (again: closed), F4 the chat's typing line, F6 the battlefield in its own
    // window (open: the other window to the front), F12 the phase's finish button; Esc from the game's own windows: line
    // of sight off, a picked card put back, else the player aids.
    fnKeys = new ccue.ui.KeyRouter(this, () -> c.game() != null, GamePanel::gameWindow)
        .bind(KeyEvent.VK_F1, ccue.ui.KeyRouter.Scope.MODULE, () -> PlayerAids.toggle(this))
        .bind(KeyEvent.VK_F6, ccue.ui.KeyRouter.Scope.MODULE, () -> { Window w = SwingUtilities.getWindowAncestor(this); if (ccue.ui.BattlefieldWindow.isOpen()) ccue.ui.BattlefieldWindow.swap(w); else toggleBattleWindow(); })
        .bind(KeyEvent.VK_F12, ccue.ui.KeyRouter.Scope.MODULE, this::finishKey)
        .bind(KeyEvent.VK_F4, ccue.ui.KeyRouter.Scope.MODULE, ccue.ui.ChatPlace::focus)
        .bind(KeyEvent.VK_ESCAPE, ccue.ui.KeyRouter.Scope.GAME, () -> { if (board.losMode) { board.setLosMode(false); return; } if (selectedCard != null) { selectedCard = null; refresh(); return; } PlayerAids.show(GamePanel.this); });
    flip.addActionListener(e -> { if (c.isObserver()) { board.flipped = !board.flipped; refresh(); } });
    banner.addActionListener(e -> bannerOverride());
    concede.addActionListener(e -> concede());
    for (JButton b : new JButton[] { undo, reset, flip, banner, tour, sideButton, notes, aids, concede }) {   // long translations: smaller type, full text on hover
      b.setMargin(new Insets(2, 3, 2, 3));
      if (b.getFontMetrics(b.getFont()).stringWidth(b.getText()) > 100) b.setFont(b.getFont().deriveFont(10.5f));
      if (b.getToolTipText() == null) b.setToolTipText(b.getText());
    }
    // the four used most stay as buttons; the rest are under "More…"
    JButton more = new ccue.ui.ReadableButton(I18n.t("ui.panel.more"));
    more.setMargin(new Insets(2, 3, 2, 3));
    more.addActionListener(e -> {
      JPopupMenu m = new JPopupMenu();
      for (JButton b : new JButton[] { flip, tour, sideButton, banner, concede }) { JMenuItem it = new JMenuItem(b.getText()); it.setEnabled(b.isEnabled() && !FrontDoor.suppressed(b)); it.setToolTipText(b.getToolTipText()); it.addActionListener(ev -> b.doClick()); m.add(it); }
      for (ViewOptions.Opt o : GAME_VIEW_OPTS) { JCheckBoxMenuItem it = new JCheckBoxMenuItem(o.text(), ViewOptions.on(o)); it.addActionListener(ev -> ViewOptions.set(o, it.isSelected())); m.add(it); }   // this game only
      {   // Battlefield in its own window (F6) and Player Aids (F1), as Napoleonics' More… menu
        JCheckBoxMenuItem bw = new JCheckBoxMenuItem(I18n.t("ui.battleWin.menu"), ccue.ui.BattlefieldWindow.isOpen());
        bw.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0)); bw.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.battleWin.menuTip")));
        bw.addActionListener(ev -> toggleBattleWindow()); m.add(bw);
        JMenuItem pa = new JMenuItem(I18n.t("ui.panel.playerAids")); pa.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0));
        pa.addActionListener(ev -> PlayerAids.show(GamePanel.this)); m.add(pa);
      }
      Game gm = c.game();
      if (gm != null && gm.historySize() > 0 && gm.phase() != Game.Phase.OVER && !c.isObserver()) {   // Hand corrections (core PlayFlow, v0.143.0; standard "Hand corrections")
        JMenu hc = new JMenu(I18n.t("ui.handFix.menu"));
        // made at once, logged; in a game with online dice against someone elsewhere, a correction to your own hand is
        // your opponent's to make (so both agree)
        boolean ask = ccue.engine.PlayFlow.correction(gm.options().contains("SECURE_DICE"), c.online()) == ccue.engine.PlayFlow.Correction.OPPONENT_APPROVES;
        for (Side sd : Side.values()) {
          boolean mineOnly = ask && c.canAct(sd) && !c.canAct(sd.other());
          JMenuItem dr = new JMenuItem(I18n.t("ui.handFix.draw", I18n.side(gm, sd))); dr.addActionListener(ev -> act(new Action(Action.Type.OVERRIDE, "DRAWC", sd.name(), "Hand correction")));
          JMenuItem di = new JMenuItem(I18n.t("ui.handFix.discard", I18n.side(gm, sd))); di.addActionListener(ev -> act(new Action(Action.Type.OVERRIDE, "DISCARDR", sd.name(), "Hand correction")));
          di.setEnabled(!gm.hand(sd).isEmpty());
          for (JMenuItem it : new JMenuItem[] { dr, di }) {
            if (mineOnly || gm.hiddenHands()) { it.setEnabled(false); it.setToolTipText(I18n.t(gm.hiddenHands() ? "ui.handFix.hiddenTip" : "ui.handFix.askTip")); }
            hc.add(it);
          }
        }
        m.add(hc);
      }
      if (gm != null) {   // debug details and issue reports (CCN UE 0.1.69)
        m.addSeparator();
        JMenuItem dbg = new JMenuItem(I18n.t("ui.panel.copyDebug")); dbg.setToolTipText(I18n.t("ui.panel.copyDebugTip"));
        dbg.addActionListener(ev -> { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(debugText(gm)), null); flash(I18n.t("ui.panel.debugCopied")); });
        m.add(dbg);
        if (reportIssue != null) { JMenuItem rep = new JMenuItem(I18n.t("ui.module.menuReportIssue")); rep.setToolTipText(I18n.t("ui.panel.reportIssueTip")); rep.addActionListener(ev -> reportIssue.run()); m.add(rep); }
      }
      if (ccue.ui.ChatPlace.installed()) m.add(ccue.ui.ChatPlace.submenu());   // where the chat sits (core ChatPlace)
      if (comment != null && c.game() != null) { JMenuItem ci = new JMenuItem(I18n.t("ui.comment.menu")); ci.setToolTipText(I18n.t("ui.comment.menuTip")); ci.addActionListener(ev -> comment.run()); m.add(ci); }
      if (CommandersGuide.applies(c.game()) && !c.isObserver()) { JMenuItem si = new JMenuItem(I18n.t("ui.module.seats")); si.setToolTipText(I18n.t("ui.module.seatsTip")); si.addActionListener(ev -> c.seats()); m.add(si); }
      if (CommandersGuide.applies(c.game())) { JMenuItem gi = new JMenuItem(I18n.t("ui.panel.commandersGuide")); gi.addActionListener(ev -> CommandersGuide.show(this, c)); m.add(gi); }
      { Game rg = c.game(); boolean on = rg != null && rg.historySize() > 0 && c.canRestart();   // core standards, "Game over and what next"
        JMenuItem r1 = new JMenuItem(I18n.t("ui.flow.restart")); r1.setToolTipText(I18n.t("ui.flow.restartTip")); r1.setEnabled(on); r1.addActionListener(ev -> c.restartGame(false)); m.add(r1);
        JMenuItem r2 = new JMenuItem(I18n.t("ui.flow.restartSwap")); r2.setToolTipText(I18n.t("ui.flow.restartSwapTip")); r2.setEnabled(on); r2.addActionListener(ev -> c.restartGame(true)); m.add(r2);
        if (rg != null && rg.phase() == Game.Phase.OVER) { JMenuItem sc = new JMenuItem(I18n.t("ui.flow.over.title") + "…"); sc.addActionListener(ev -> c.showGameOver()); m.add(sc); }
      }
      JMenu hm = new JMenu(I18n.t("ui.hand.layout")); ButtonGroup hg = new ButtonGroup();
      for (String mode : ViewOptions.HAND_LAYOUTS) {
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.hand.layout." + mode), mode.equals(ViewOptions.handLayout()));
        it.addActionListener(ev -> { if (handWindow.isOpen()) handWindow.dock(mode); else { ViewOptions.setHandLayout(mode); placed = null; placeHands(); } }); hg.add(it); hm.add(it);
      }
      hm.addSeparator();
      JMenuItem hw = new JMenuItem(I18n.t("ui.hand.window")); hw.addActionListener(ev -> detachHand()); hm.add(hw);
      m.add(hm);
      FilmRecorder fr = c.recorder();
      if (gm != null && fr != null) {   // Record video: on and off as the game goes; the film follows the game's steps
        int n = gm.historySize(); boolean can = c.canMakeVideo();
        JCheckBoxMenuItem rec = new JCheckBoxMenuItem(I18n.t("ui.film.record"), fr.recording());
        rec.setEnabled(can || fr.recording()); rec.setToolTipText(I18n.t(can ? "ui.film.recordTip" : "ui.film.noFfmpeg"));
        rec.addActionListener(ev -> {
          if (rec.isSelected()) { fr.start(gm.historySize()); flash(I18n.t("ui.film.started")); }
          else { fr.stop(gm.historySize()); flash(I18n.t("ui.film.stopped", fr.steps(gm.historySize()))); }
          board.repaint();
        });
        m.add(rec);
        JMenuItem mk = new JMenuItem(I18n.t("ui.film.make", fr.steps(n))); mk.setToolTipText(I18n.t(can ? "ui.film.makeTip" : "ui.film.noFfmpeg"));
        mk.setEnabled(can && fr.hasFilm(n)); mk.addActionListener(ev -> c.makeVideo()); m.add(mk);
        JMenuItem fl = new JMenuItem(I18n.t("ui.film.fromLog")); fl.setToolTipText(I18n.t(can ? "ui.film.fromLogTip" : "ui.film.noFfmpeg"));
        fl.setEnabled(can); fl.addActionListener(ev -> c.videoFromLog()); m.add(fl);
      }
      if (gm != null && gm.historySize() > 0) {   // #32: Manual; while it is on, simply Back to the rules (Mark, 16 Nov 2026)
        List<Side> mine = new ArrayList<>(); for (Side sd : Side.values()) if (c.canAct(sd) && c.canSeeHand(sd) && gm.manual(sd)) mine.add(sd);
        if (!mine.isEmpty()) {
          JMenuItem back = item(I18n.t("ui.manual.backPlain"), () -> { for (Side sd : mine) backToRules(sd); });
          back.setToolTipText(I18n.t("ui.manual.backPlainTip")); m.add(back);
        }
        m.add(manualMenu(gm));
      } else if (gm != null && gm.historySize() == 0 && c.canSaveScenario()) {   // set out, not started: Save scenario on its own Manual sub-menu
        JMenu man = new JMenu(I18n.t("ui.manual.menu")); man.add(saveScenarioItem(gm)); m.add(man);
      }
      if (gm != null && gm.historySize() > 0) ccue.ui.InGameRules.addTo(m, inGameRules(gm));   // Optional rules ▸ (none may change in Samurai Battles) and Catch-up (core v0.225.0)
      { // online (#50): Get the game from… (a pull, replacing only this copy) and Join a game…
        JMenuItem gg = new JMenuItem(I18n.t("ui.module.getGame")); gg.setToolTipText(I18n.t("ui.module.getGameTip")); gg.setEnabled(c.online()); gg.addActionListener(ev -> c.getGame()); m.add(gg);
        JMenuItem jg = new JMenuItem(I18n.t("ui.module.joinGame")); jg.setToolTipText(I18n.t("ui.module.joinGameTip")); jg.addActionListener(ev -> c.joinGame()); m.add(jg);
      }
      if (gm != null && gm.historySize() > 0) { JMenuItem di = new JMenuItem(I18n.t("ui.dice.menu")); di.addActionListener(ev -> diceRecord()); m.add(di); }   // core standards "Dice record"
      if (gm != null && gm.diceGame() != null) { JMenuItem au = new JMenuItem(I18n.t("ui.panel.diceAudit")); au.addActionListener(ev -> c.openDiceAudit(gm.diceGame())); m.add(au); }
      m.show(more, 0, -m.getPreferredSize().height);
    });
    // Display…: look and handling for this game (Preferences give the starting values; nothing is written back)
    JButton display = new ccue.ui.ReadableButton(I18n.t("ui.panel.display")); display.setMargin(new Insets(2, 3, 2, 3));
    display.addActionListener(e -> {
      JPopupMenu m = new JPopupMenu();
      if (changedSettings != null) {   // What I've changed: the settings away from their defaults, each with Reset (core v0.128.0)
        JMenuItem ch = new JMenuItem(I18n.t("ui.changed.menu")); ch.setToolTipText(I18n.t("ui.changed.menuTip"));
        ch.addActionListener(ev -> changedSettings.accept(display)); m.add(ch); m.addSeparator();
      }
      displayItems(m);
      JMenu dbl = new JMenu(I18n.t("ui.dblclick")); dbl.setToolTipText(I18n.t("ui.dblclickTip"));
      ButtonGroup dg = new ButtonGroup();
      for (String mode : ViewOptions.DOUBLE_CLICK_MODES) {
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.dblclick." + mode), mode.equals(ViewOptions.doubleClick()));
        it.addActionListener(ev -> ViewOptions.setDoubleClick(mode, false)); dg.add(it); dbl.add(it);
      }
      m.add(dbl);
      m.show(display, 0, -m.getPreferredSize().height);
    });
    // three rows (as CCM): Undo | Reset, Player Aids | Display, More: each button at half width, so no label is cut
    JPanel ur = new JPanel(new GridLayout(1, 2, 4, 0)); ur.setOpaque(false); ur.add(undoRedo.pair()); ur.add(reset);
    JPanel ad = new JPanel(new GridLayout(1, 2, 4, 0)); ad.setOpaque(false); ad.add(aids); ad.add(display);
    rulesOff = makeRulesOff();   // Turn rules off… on its own row above the rest (core rulesOff.button, v0.225.0)
    p.add(rulesOff.button); p.add(ur); p.add(ad); p.add(more);   // no separate Battle Notes button: it is a tab of Player Aids
    return p;
  }

  // ---------------------------------------------------------------- where the hand goes (as CCN UE: Auto, Band, Column, a window)
  static final int BAND_H = 132;
  final JPanel eastTop = new JPanel(new BorderLayout()), east = new JPanel(new BorderLayout());
  final JPanel band = new JPanel(new BorderLayout()), bandRight = new JPanel(new BorderLayout());
  /** The battlefield's place in the game window: the battlefield and its prompt, or a note while they are in their own
   *  window (core BattlefieldWindow; standards "The battlefield in a window of its own", as CCA UE). */
  final JPanel centreSlot = new JPanel(new BorderLayout());
  /** The top of the battlefield's column: the prompt strip goes here while the battlefield is in its own window. */
  final JPanel centreHead = new JPanel(new BorderLayout());
  /** The prompt strip across the game window, or atop the battlefield in its own window. */
  void placePrompt(boolean withBattlefield) {
    if (prompt.getParent() != null) prompt.getParent().remove(prompt);
    if (withBattlefield) centreHead.add(prompt, BorderLayout.NORTH); else add(prompt, BorderLayout.NORTH);
    centreHead.revalidate(); revalidate(); repaint();
  }
  /** The battlefield (with its prompt) into a window of its own, or back (the map's window button, F6). */
  /** The dice tray in its own window (core DiceTrayWindow). */
  final DiceTrayWindow diceTray = new DiceTrayWindow(this);
  /** Opens What I've changed (set by the module). */
  public static java.util.function.Consumer<Component> changedSettings;
  public void toggleDiceTray() { diceTray.toggle(); board.repaint(); }
  public void toggleBattleWindow() {
    if (ccue.ui.BattlefieldWindow.isOpen()) { ccue.ui.BattlefieldWindow.close(true); return; }
    ccue.ui.BattlefieldWindow.setWanted(true);
    Window main = SwingUtilities.getWindowAncestor(this);
    centreSlot.removeAll();
    JPanel note = new JPanel(new GridBagLayout()); note.setBackground(DARK);
    JButton back = new ccue.ui.ReadableButton(I18n.t("ui.panel.battleWindowBack")); back.addActionListener(e -> ccue.ui.BattlefieldWindow.close(true));
    note.add(back); centreSlot.add(note, BorderLayout.CENTER);
    centreSlot.revalidate(); centreSlot.repaint();
    placePrompt(true);
    Game g = c.game();
    ccue.ui.BattlefieldWindow.show(main, centre, g == null ? "CCSB UE" : I18n.text().scenarioPart(g.scenario, "name"), this::battlefieldHome);
    if (getRootPane() != null) ccue.ui.BattlefieldWindow.swapKey(getRootPane(), main);
    board.repaint();
  }
  void battlefieldHome() {
    placePrompt(false);
    centreSlot.removeAll(); centreSlot.add(centre, BorderLayout.CENTER);
    centreSlot.revalidate(); centreSlot.repaint(); board.repaint();
  }
  JPanel tools, north, centre, sidesPanel; JSplitPane left, right; boolean eastPlaced; String placed;
  public Window handWin;
  /** The hand across the bottom (layout ROW). */
  final JPanel row = new JPanel(new BorderLayout());
  /** The layout in use: the player's choice (More… › Hand), Auto choosing the band across the top for Epic battles
   *  (Mark, 12 Nov 2026) and the column down the left otherwise; the CDG Solo display always in the column; a hand
   *  window of its own when the player has taken it out. */
  String handMode() {
    Game g = c.game();
    if (handWin != null) return "WINDOW";
    if (cdg(g)) return "COLUMN";   // the five slots, down the column
    if (handWindow.out(ccue.ui.HandWin.DEFAULT_OUT)) return "WINDOW";   // the hand's own window is the default: the board takes the strip's room from the start (core v0.248.0)
    String m = ViewOptions.handLayout();
    if (m.equals("AUTO")) return "COLUMN";
    return m;
  }
  /** Lays the screen out for the hand's place. BAND: the hand across the top under the side bars, with the card table
   *  and the buttons at its right end; the battle log alone on the right, and when the log is in its own window the
   *  battlefield takes the whole width. COLUMN: the hand down the left (as before). WINDOW: no hand on the screen. */
  /** The hand's layout put back for this set of screens (ScreenLayoutsCcsb): placed afresh. */
  public void handLayoutRestored() { placed = null; placeHands(); }
  void placeHands() {
    String mode = handMode() + (logWin != null ? "+L" : "");
    if (mode.equals(placed)) return;
    placed = mode;
    Game gm = c.game();
    // the band also holds the card table and buttons when the hand is in its window in an Epic battle, so the battlefield
    // keeps the whole width (the Epic board is limited by its width, not its height)
    boolean handOut = mode.startsWith("WINDOW"), bandMode = mode.startsWith("BAND"), logOut = logWin != null;
    boolean rowMode = !handOut && mode.startsWith("ROW");
    if (!handOut) { hand.horizontal = bandMode || rowMode; hand.band = bandMode; }
    table.k = 1;   // the card table at full size in every hand layout (core CardSizes: never drawn smaller to fit a band)
    table.setPreferredSize(new Dimension((int) Math.round(EAST_W * table.k), (int) Math.round(CardTable.H * table.k)));
    // the parts out of wherever they were
    for (JComponent k : new JComponent[] { table, tools, logDock, band }) if (k.getParent() != null) k.getParent().remove(k);
    if (!handOut && hand.getParent() != null) hand.getParent().remove(hand);
    north.remove(band); eastTop.removeAll(); east.removeAll(); bandRight.removeAll();
    remove(left); remove(right); remove(centreSlot); remove(row);
    band.setPreferredSize(new Dimension(800, BAND_H));
    if (bandMode) {
      if (!handOut) band.add(hand, BorderLayout.CENTER);
      north.remove(sidesPanel); north.add(sidesPanel, BorderLayout.NORTH); north.add(band, BorderLayout.CENTER);
      eastTop.add(table, BorderLayout.NORTH); east.add(eastTop, BorderLayout.NORTH);   // the card table at the top of the side column, as Napoleonics
      if (!logOut) east.add(logDock, BorderLayout.CENTER);
      east.add(tools, BorderLayout.SOUTH);   // core tools.underLog: the commands panel at the foot of the side column (Mark 30 Dec 2026)
      right.setLeftComponent(centreSlot); right.setRightComponent(east); eastPlaced = false; add(right, BorderLayout.CENTER);
    } else {
      north.remove(sidesPanel); north.add(sidesPanel, BorderLayout.CENTER);
      eastTop.add(table, BorderLayout.NORTH); east.add(eastTop, BorderLayout.NORTH);
      if (!logOut) east.add(logDock, BorderLayout.CENTER);
      east.add(tools, BorderLayout.SOUTH);
      right.setLeftComponent(centreSlot); right.setRightComponent(east); eastPlaced = false;
      if (mode.startsWith("COLUMN")) {
        left.setLeftComponent(hand); left.setRightComponent(right); left.setDividerLocation(handColumnWidth()); add(left, BorderLayout.CENTER);
        // the split kept its old size while out of the screen: after the window was resized in another layout its first
        // layout squeezed the hand to nothing (found by harness HandStripCheck), so the column's width is set again once laid out
        SwingUtilities.invokeLater(() -> { if (left.getLeftComponent() == hand && hand.getWidth() < ccue.ui.CardSizes.COLUMN_MIN_W) left.setDividerLocation(handColumnWidth()); });
      }
      else if (rowMode) {   // across the bottom, under the battlefield and the side column
        row.removeAll(); row.add(hand, BorderLayout.CENTER); row.setPreferredSize(new Dimension(800, BAND_H));
        add(right, BorderLayout.CENTER); add(row, BorderLayout.SOUTH);
      }
      else add(right, BorderLayout.CENTER);
    }
    revalidate(); repaint();
    if (right.getParent() != null) SwingUtilities.invokeLater(() -> {   // the side column back at its natural width
      if (right.getWidth() > 400) { eastPlaced = true; right.setDividerLocation(right.getWidth() - right.getDividerSize() - EAST_W); }
    });
  }
  /** The hand in a window of its own: core HandWin (v0.220.0; Mark, 1 Jan 2027: "do make the hand window / panel handling
   *  absolutely core for CCUE"): its place and size kept on this computer, fitted to the cards as it opens, back into the
   *  game by closing it or by a Shift-drag to an edge. Samurai Battles gives only its hand, words and army colour. */
  void detachHand() { handWindow.open(); handWin = handWindow.window(); }
  /** The window's contents: the hand, lying in its own window. */
  final JPanel handBox = new JPanel(new BorderLayout());
  final ccue.ui.HandWin handWindow = new ccue.ui.HandWin(migratedHandPrefs(), "hand", new ccue.ui.HandWin.Host() {
    @Override public Window owner() { return SwingUtilities.getWindowAncestor(GamePanel.this); }
    @Override public JComponent game() { return GamePanel.this; }
    @Override public JComponent content() {
      if (hand.getParent() != null) hand.getParent().remove(hand);
      handBox.removeAll(); handBox.add(hand, BorderLayout.CENTER); hand.horizontal = true; return handBox;
    }
    @Override public ccue.ui.Strings words() { return (k, a) -> I18n.t(k, a); }
    @Override public String army() { Game g = c.game(); return g == null ? null : I18n.side(g, hand.handSide()); }
    @Override public Color colour() { return board.sideColor(hand.handSide()); }
    @Override public String title() { String a = army(); return a == null ? null : ccue.ui.HandWindow.title((k, x) -> I18n.t(k, x), a); }   // "Uesugi hand" (core HandWindow)
    @Override public String layoutName(String layout) { return I18n.t("ui.hand.layout." + layout); }
    @Override public void docked(String layout) { ViewOptions.setHandLayout(layout); }
    @Override public void placed() { handWin = GamePanel.this.handWindow.window(); placed = null; placeHands(); hand.repaint(); }
    @Override public Object[] need() { return hand.need == null ? null : new Object[] { hand, hand.need }; }
    @Override public Dimension firstSize() { return new Dimension(620, 190); }
    @Override public void made(Window w) { ((RootPaneContainer) w).getRootPane().putClientProperty("ccsbue.keep", true); }
    @Override public int handSize() { return entitledHand(); }
    @Override public int otherRows() { Game g = c.game(); int hs = entitledHand(); return g == null ? 0 : ccue.ui.HandStrip.otherRows(java.util.Arrays.asList(hs, g.dragonHand(hand.handSide()).size()), hs); }
    @Override public Dimension cardShape() { return new Dimension(HandBar.CW, HandBar.CH); }
    @Override public java.util.List<Rectangle> ownPieces() { Game g = c.game(); return g == null ? java.util.Collections.emptyList() : c.isHotSeat() ? board.piecesOnScreen(g, hand.handSide(), g.active() == Side.TOP) : board.piecesOnScreen(g, hand.handSide()); }
    @Override public JComponent board() { return board; }
  });
  /** The hand's window is wanted once the cards are dealt to a hand this computer may see (Mark, 2 Jan 2027: "only be
   *  activated and appear once the game starts and cards are dealt"). */
  static boolean cdg(Game g) { return g != null && g.solo != null && g.solo.mode == Solo.Mode.CDG; }
  boolean handWanted(Game g) {
    if (g == null) return false;
    Side s = hand.handSide();
    return c.canSeeHand(s) && !(g.hand(s).isEmpty() && g.dragonHand(s).isEmpty());
  }
  /** The Command hand the side is entitled to (the scenario's cards; in solo the cards held, as its hand size varies). */
  int entitledHand() {
    Game g = c.game(); if (g == null) return 0;
    Side s = hand.handSide();
    Integer n = g.scenario.cards.get(s);
    return g.solo != null || n == null ? Math.max(1, g.hand(s).size()) : Math.max(n, g.hand(s).size());
  }
  /** The window's place and size as HandWin keeps them (key "hand"): a window placed before 0.0.101 keeps its place. */
  static java.util.prefs.Preferences migratedHandPrefs() {
    java.util.prefs.Preferences p = handPrefs();
    if (p.get("hand.x", null) == null && p.get("x", null) != null) {
      for (String k : new String[] { "x", "y", "w", "h" }) p.putInt("hand." + k, p.getInt(k, 0));
      p.putBoolean("hand.sized", true); p.putBoolean("hand.detached", p.getBoolean("detached", false));
    }
    return p;
  }
  /** Test harness: the hand into its window. */
  public void detachHandForTest() { detachHand(); }
  @Override protected void paintChildren(Graphics g0) {
    super.paintChildren(g0);
    handWindow.paintHint(g0);   // where a Shift-dragged hand window would dock (core HandWin)
  }
  /** The hand column's width: as the player last dragged it on this computer, else core's start (CardSizes.startHandWidth). */
  int handColumnWidth() {
    int saved = handPrefs().getInt("column", -1);
    if (saved > 0) return Math.max(ccue.ui.CardSizes.COLUMN_MIN_W, saved);
    Window w = SwingUtilities.getWindowAncestor(this);
    return ccue.ui.CardSizes.startHandWidth(w != null ? w.getHeight() : java.awt.Toolkit.getDefaultToolkit().getScreenSize().height);
  }
  static java.util.prefs.Preferences handPrefs() { return java.util.prefs.Preferences.userRoot().node("ccsbue/handWindow"); }

  // ---------------------------------------------------------------- the battle log: docked at the right, or a window of its own
  final JPanel logBox = new JPanel(new BorderLayout()), logDock = new JPanel(new BorderLayout());
  public JDialog logWin;
  static java.util.prefs.Preferences logPrefs() { return java.util.prefs.Preferences.userRoot().node("ccsbue/logWindow"); }
  /** The battle log in a window of its own is core's (ccue.ui.LogWindow, v0.225.0, from Ancients' own ⧉): its place and
   *  size kept in the same node as before; closing the window, or the button again, puts it back on the right. logWin
   *  mirrors its window (null while the log is docked). */
  final ccue.ui.LogWindow logWindow = new ccue.ui.LogWindow(new ccue.ui.LogWindow.Host() {
    @Override public String t(String key, Object... args) { return I18n.t(key, args); }
    @Override public Component owner() { return GamePanel.this; }
    @Override public void moved() { logWin = logWindow == null ? null : logWindow.window(); placeHands(); }
  }, logBox, logDock, BorderLayout.CENTER, "ccsbue/logWindow");
  /** The log's heading: its name, and the button that takes it out into a window (or, in the window, back to the right). */
  JComponent logHeader() { return logWindow.header(PARCH, new Color(0x5a4a2a)); }
  void detachLog() { logWindow.detach(); logWin = logWindow.window(); }
  /** Back to the right of the screen (closing the window does the same). */
  void dockLog() { logWindow.dock(); }
  /** The game closed: close its windows without changing where the player keeps them. */
  public void closeWindows() { BannerTrack.closeAll(); diceTray.close();
    if (logWindow.out()) { boolean out = logWindow.wasOut(); logWindow.window().dispose(); logPrefs().putBoolean("detached", out); }   // the place is remembered, and whether it was out
    if (handWindow.isOpen()) { handWindow.close(); handWin = null; placed = null; placeHands(); }
  }
  /** On showing a game: the log as the player left it (docked, or in its window). Closing the game closes the window. */
  void syncLogWindow() {
    if (!isShowing()) return;
    if (!logWindow.out() && logWindow.wasOut()) SwingUtilities.invokeLater(() -> { if (!logWindow.out() && isShowing()) detachLog(); });
  }

  public BoardCanvas board() { return board; }
  /**
   * Before the start: the same battle with its opening deal made on a copy, so the side bars show each side's Command
   * cards, Dragon cards and Honour &amp; Fortune tokens as it will begin (core v0.254.0 OpeningCounts; Mark, 2 Jan 2027: "same
   * principle of using the card/tokens icons to show starting counts ... apply to all C&amp;C Modules"). The numbers only:
   * the copy's cards are its own, never the game's. A game under way: itself.
   */
  Game opening(Game g) {
    if (g == null || g.historySize() > 0) return g;
    Set<String> o = new TreeSet<>(c.setOutOptions() != null ? c.setOutOptions() : Collections.emptySet());
    o.removeIf(x -> x.startsWith("AI:") || x.startsWith("DICE:") || x.equals("SECURE_DICE"));
    return openingCounts.of(g, false, Arrays.asList(g.scenario, o), () -> {
      try { Game t = new Game(g.scenario, new Random()); t.start(o); return t; }
      catch (RuntimeException e) { org.slf4j.LoggerFactory.getLogger(GamePanel.class).warn("CCSBue: no opening counts for " + g.scenario.code, e); return null; }
    });
  }
  private final ccue.ui.OpeningCounts<Game> openingCounts = new ccue.ui.OpeningCounts<>();   // core v0.254.0

  /** Solo and hot-seat: the battlefield turns for the side to play once every animation has finished, after a short pause. */
  static final int FLIP_PAUSE_MS = 900;
  private javax.swing.Timer flipTimer; private long idleSince;
  private void scheduleFlip() {
    if (flipTimer != null && flipTimer.isRunning()) return;
    idleSince = 0;
    flipTimer = new javax.swing.Timer(100, e -> {
      Game g = c.game();
      if (g == null || !c.isHotSeat()) { flipTimer.stop(); return; }
      if (board.busy()) { idleSince = 0; return; }
      long now = System.currentTimeMillis();
      if (idleSince == 0) { idleSince = now; return; }
      if (now - idleSince < FLIP_PAUSE_MS) return;
      flipTimer.stop();
      boolean want = g.active() == Side.TOP;
      if (board.flipped != want) { board.setFlipped(want); refresh(); }
    });
    flipTimer.start();
  }
  /** A turn of the battlefield is waiting for the animations to finish (the harness waits for it). */
  public boolean flipPending() { return flipTimer != null && flipTimer.isRunning(); }

  /** Rebuild everything from the engine state. */
  /** The game's step when a hand card's enlargement was last checked. */
  private int zoomStep = -1;
  public void refresh() {
    c.beforeRefresh();
    Game g = c.game();
    if (g == null) return;
    if (rulesOff != null) rulesOff.refresh();   // off / waiting / on (core RulesOffButton)
    {   // a step taken: a hand card's enlargement goes, as the card may have left the hand under a pointer that has not
        // moved (core standard "A card's enlargement goes with the card"; CCN UE #310); moving the pointer brings it back
      int st = g.historySize();
      if (st != zoomStep) { zoomStep = st; Object k = Magnifier.key(); if (k instanceof String && (((String) k).startsWith("hand") || ((String) k).startsWith("dragon"))) Magnifier.hide(); }
    }
    if (botBar != null) botBar.refresh();
    if (ccue.ui.RollPreview.up() && g.historySize() != board.previewAt) ccue.ui.RollPreview.close();   // the game moved on: the preview goes
    Sounds.update(g); board.animateNewRolls(); board.animateMoves(); BannerTrack.refreshAll(); diceTray.update(); c.afterRefresh();
    if (!tourShown && g.historySize() == 0 && c.tourWanted()) { tourShown = true; tourStep = 0; }   // set out for its tour, not yet started
    if (g.historySize() > 0 && wasSetOut) tourStep = -1;   // started (from the tour or not): the tour has done its job
    wasSetOut = g.historySize() == 0;
    syncLogWindow();
    placeHands();
    handWindow.sync(handWanted(g), ccue.ui.HandWin.DEFAULT_OUT && !cdg(g));   // out by default once the cards are dealt, or as the player left it (core HandWin, v0.248.0)
    FilmRecorder fr = c.recorder();
    if (fr != null && fr.recording() && g.phase() == Game.Phase.OVER) { fr.stop(g.historySize()); flash(I18n.t("ui.film.over")); }   // the film ends with the game
    if (g.turn() != turnSeen) { turnSeen = g.turn(); board.trackTurn(); selectedCard = null; selectedPos = -1; }
    // solo and hot-seat: the side to play always has its baseline at the bottom
    if (c.isHotSeat() && g.historySize() > 0 && board.flipped != (g.active() == Side.TOP)) scheduleFlip();
    if (g.historySize() < passPlaySeen) handOver().reset();   // pass and play: a new or loaded game is covered for the side to decide
    passPlaySeen = g.historySize();
    handOver().refresh();
    viewerCheck();
    // buttons by role (#30): never relevant to this role → hidden; this role's but not now → greyed, the hover says why
    boolean obs = c.isObserver();
    flip.setVisible(obs); FrontDoor.available(flip, obs, null); flip.setToolTipText(I18n.t("ui.panel.flipTip"));
    undo.setVisible(!obs); undoRedo.redo.setVisible(!obs); reset.setVisible(!obs); banner.setVisible(!obs); concede.setVisible(!obs);
    FrontDoor.available(banner, g.historySize() > 0, null);
    Side cs = c.viewSide();
    boolean mayConcede = g.historySize() > 0 && g.phase() != Game.Phase.OVER && c.canAct(cs) && c.canSeeHand(cs);
    FrontDoor.available(concede, mayConcede, null);
    concede.setToolTipText(mayConcede || g.historySize() == 0 || g.phase() == Game.Phase.OVER ? I18n.t("ui.panel.concede") : I18n.t("ui.panel.concedeOC"));
    // the left-hand bar is the side whose baseline is at the bottom of the screen
    Side near = board.flipped ? Side.TOP : Side.BOTTOM;
    leftBar.set(g, near); rightBar.set(g, near.other());
    Decision dd = g.decision();
    Side deciding = g.phase() == Game.Phase.OVER || g.historySize() == 0 ? null : dd != null && dd.side != null ? dd.side : g.active();
    boolean lc = deciding != null && deciding != near, rc = deciding != null && deciding == near;
    if (lc != leftBar.compact || rc != rightBar.compact) { leftBar.compact = lc; rightBar.compact = rc; leftBar.getParent().revalidate(); leftBar.getParent().doLayout(); }
    sideButton.setToolTipText(I18n.t("ui.panel.youArePlaying", c.sideLabel()));
    boolean revealed = g.lastStepRevealed();
    String notMine = revealed || g.historySize() <= 1 ? null : c.undoHint();
    undoRedo.refresh(g.historySize(), lastStepLine(g));
    FrontDoor.available(undo, g.historySize() > 1 && !revealed && notMine == null, null);
    refreshReset(g, notMine);
    refreshPrompt();
    hand.repaint(); table.repaint(); board.repaint(); leftBar.repaint(); rightBar.repaint();
    appendLog(g);
  }

  /** A forced retreat (core standard "A forced retreat is announced"): NO CHOICE and the sentence while the board shows
   *  the unit's one way, for {@code ms}. */
  String forcedText; long forcedUntil;
  public void forcedNotice(String s, int ms) {
    forcedText = s; forcedUntil = System.currentTimeMillis() + ms;
    if (c.game() != null) refreshPrompt();
    javax.swing.Timer t = new javax.swing.Timer(ms + 50, e -> { if (c.game() != null) refreshPrompt(); }); t.setRepeats(false); t.start();
  }
  /** Reset then ◀ Back in the prompt strip, ahead of the way on (core BackReset, Napoleonics' approach; Mark 30 Dec 2026
   *  "back-reset. approved."): each greyed with its reason after dice, a card draw or the other side's answer. A click on
   *  an ordered unit still takes its order back. */
  /** This step's Reset and ◀ Back (core BackReset), placed ahead of the other answers. */
  JButton[] stripBack;
  JButton[] backReset(Game g) {
    String notMine = g.lastStepRevealed() || g.historySize() <= 1 ? null : c.undoHint();
    ccue.ui.BackReset.Host h = new ccue.ui.BackReset.Host() {
      @Override public int size() { return g.historySize(); }
      @Override public Object stepKey(int i) { return GamePanel.stepKey(g, i); }
      @Override public Object nowKey() { return g.turn() + ":" + g.phase(); }
      @Override public boolean revealed(int i) { return g.stepRevealed(i); }
      @Override public boolean canUndo() { Boolean o = c.canUndoNow(); if (o != null) return o; Game n = c.game(); return n != null && n.historySize() > 1 && !n.lastStepRevealed() && c.undoHint() == null && n.phase() != Game.Phase.OVER; }
      @Override public void undo() { c.requestUndo(); }
      @Override public String undoWhyNot() { return notMine; }
    };
    return ccue.ui.BackReset.add(h, (k, a) -> I18n.t(k, a), (label, run) -> PromptKit.button(label, Role.DECLINE, null, () -> { board.selected = null; run.run(); }), this::refresh);
  }
  /** Each step's phase key for Reset: its turn and the phase it was taken in. */
  static Object stepKey(Game g, int i) { return g.stepTurn(i) + ":" + g.stepPhase(i); }
  int resetTarget(Game g) {
    int n = g.historySize();
    return PhaseReset.target(n, i -> stepKey(g, i), g.turn() + ":" + g.phase(), PhaseReset.floor(n, g::stepRevealed, null));
  }
  void refreshReset(Game g, String notMine) {
    int n = g.historySize(), t = resetTarget(g);
    Object now = g.turn() + ":" + g.phase();
    boolean on = t < n && !g.lastStepRevealed() && notMine == null && g.phase() != Game.Phase.OVER;
    String tip = on ? I18n.t(PhaseReset.previous(n, i -> stepKey(g, i), now) ? "ui.reset.prevTip" : t > PhaseReset.phaseStart(n, i -> stepKey(g, i), now) ? "ui.reset.partTip" : "ui.reset.tip")
        : n <= 1 ? I18n.t("ui.reset.none") : notMine != null ? notMine : I18n.t("ui.reset.limit");
    FrontDoor.available(reset, on, null);
    reset.setToolTipText(ccue.ui.UndoRedo.tip(I18n.t("ui.reset.name"), tip, I18n.t("ui.reset.rule")));
  }
  /** Reset: Undo, step by step, back to where this phase (or the one just finished) began. */
  void resetPhase() {
    Game g = c.game(); if (g == null) return;
    PhaseReset.undoTo(resetTarget(g), () -> c.game() == null ? 0 : c.game().historySize(), () -> c.game() != null && !c.game().lastStepRevealed(), c::requestUndo);
    refresh();
  }

  ccue.ui.KeyRouter fnKeys;
  static boolean gameWindow(Window active, Window main) { return ccue.ui.BattlefieldWindow.isActive() || ccue.ui.KeyRouter.ownedBy(active, main); }
  // ---- the Classic Vassal toolbar's buttons (ccsbue.vassal.ClassicToolbar; Mark, 31 Dec 2026: "implement classic vassal look")
  /** The classic Red / Blue Player buttons: show (or stop showing) that army's hand, as a click on its army bar. */
  public void classicHand(Side s) {
    Game g = c.game(); if (g == null) return;
    if (pinnedHand == s) pinnedHand = null; else { pinnedHand = s; pinnedTurn = g.turn(); }
    hand.repaint();
  }
  /** The classic Decks window: the hand in a window of its own. */
  public void classicDecks() { if (c.game() != null) detachHand(); }
  /** The classic Card Counts: what is left in each deck and discard pile. */
  public void classicCounts() { Game g = c.game(); if (g != null) flash(CardManifest.counts(g)); }
  /** Whether this player may roll dice by hand now: an army of theirs in Manual. */
  public boolean classicCanRoll() {
    Game g = c.game(); if (g == null || g.historySize() == 0 || g.phase() == Game.Phase.OVER) return false;
    for (Side s : Side.values()) if (g.manual(s) && c.canAct(s) && c.canSeeHand(s)) return true;
    return false;
  }
  /** The classic dice buttons (1 to 7 dice): a roll by hand in Manual; under the rules the module rolls each battle's
   *  dice when its target is picked, so the button says so. */
  public void classicRoll(int n) {
    if (classicCanRoll()) act(manualAction("ROLL", String.valueOf(n)));
    else flash(I18n.t("ui.classic.diceRules"));
  }
  /** The classic Terrain and Units windows: the pieces off the battlefield (core OffBoardPalette), in Manual. */
  public void classicPalette() {
    Game g = c.game();
    if (g == null || !g.anyManual()) { flash(I18n.t("ui.classic.paletteManual")); return; }
    board.offBoard.toggle(this);
  }
  /** The classic Unit sound on / off buttons: the module's sounds. */
  public void classicSound(boolean on) { ViewOptions.set(ViewOptions.Opt.SOUND, on); flash(I18n.t(on ? "ui.classic.soundOnDone" : "ui.classic.soundOffDone")); }
  /** The classic Show/Hide unit letter: the Labels view, or back to blocks. */
  public void classicLetters() { ViewOptions.setPieces(ViewOptions.pieces() == ccue.ui.PieceLook.Style.LABELS ? ccue.ui.PieceLook.Style.BLOCKS : ccue.ui.PieceLook.Style.LABELS); refresh(); }
  /** The classic Show/Hide block numbers: the strength numbers. */
  public void classicNumbers() { ViewOptions.set(ViewOptions.Opt.STRENGTH, !ViewOptions.on(ViewOptions.Opt.STRENGTH)); refresh(); }
  /** The classic Show/Hide block icons: One block with strength icons, or back to Labels (core v0.210.0: Labels always
   *  show the number). */
  public void classicIcons() { ViewOptions.setPieceKey(ViewOptions.blockIcons() ? "LABELS" : "BLOCK_ICONS"); refresh(); }
  /** The classic Notes: the battle's notes. */
  public void classicNotes() { BattleNotes.show(this, c.game()); }
  /** The classic Charts: the player aids (F1). */
  public void classicCharts() { PlayerAids.toggle(this); }
  /** The classic card manifest: the Command and Dragon cards, where each copy is. */
  public void classicManifest() { CardManifest.toggle(this, c::game, this::shownHand, this::dragonUp, this::manifestViewer); }
  /** Who is looking, for the card manifest (core v0.214.0 Host.viewer): the seat, observer, and which hands and Dragon
   *  cards this screen shows face up now (pass and play's side, solo's side to play). */
  String manifestViewer() {
    StringBuilder b = new StringBuilder(c.isObserver() ? "obs" : "seat");
    for (Side s : Side.values()) b.append(':').append(c.canAct(s) ? 'a' : '-').append(faceUp(s, null) ? 'h' : '-').append(dragonUp(s) ? 'd' : '-');
    return b.toString();
  }
  /** An open manifest follows the game and a change of viewer at once, not at its next tick (core refreshAll; a list
   *  that hasn't changed is left alone). */
  void viewerCheck() { ccue.ui.CardManifest.refreshAll(); }   // the manifest lists a hand's cards only where the screen shows their faces
  /** The classic End Turn / Clear Board: the phase's finish button, as F12. */
  public void classicFinish() { finishKey(); }

  /** F12: the phase's finish button, when one shows. */
  void finishKey() {
    String done = I18n.t("ui.panel.doneOrdering");
    for (Component x : fixed.getComponents()) {
      if (!(x instanceof JButton) || !x.isVisible() || !x.isEnabled()) continue;
      String t = ccue.ui.PromptKit.text((JButton) x);
      if (t.equals(I18n.t("ui.panel.finishMovement")) || t.equals(I18n.t("ui.panel.finishCombat")) || t.equals(done)) { ((JButton) x).doClick(); return; }
    }
  }
  @Override public void addNotify() { super.addNotify(); if (fnKeys != null) fnKeys.start(); }
  @Override public void removeNotify() { if (fnKeys != null) fnKeys.stop(); if (handOver != null) handOver.dispose(); ccue.ui.CardManifest.closeAll(); super.removeNotify(); }
  /** A message in the prompt bar for a few seconds, without the error beep. */
  public void note(String s) { flashText = s; flashUntil = System.currentTimeMillis() + 5000; if (c.game() != null) refreshPrompt(); }
  /** The host's header for the debug details (VASSAL: module, VASSAL, Java and OS versions). */
  /** Set by the VASSAL module: Help › Report an issue (GitHub)… (null stand-alone). */
  public static Runnable reportIssue;
  public static java.util.function.Supplier<String> debugHeader = () -> "CCSB UE (stand-alone)";
  static final int DEBUG_LINES = 25;
  /** Debug details: what the module and the game are, the decision in hand, the last log lines and every action. */
  /** The comment window (Ctrl/Cmd+J or Shift+F8, More…): set by the module (test reports and comments; Mark, 16 Nov 2026). */
  public static Runnable comment;
  public static String debugText(Game g) {
    Decision d = g.decision();
    String dec = d == null ? null : d.kind + " for " + d.side + (d.msg != null ? " (" + d.msg.key + ")" : "") + "\n  options: " + d.options;
    List<Msg> lm = g.logMsgs(); List<String> last = new ArrayList<>();
    for (Msg x : lm.subList(Math.max(0, lm.size() - DEBUG_LINES), lm.size())) {
      String t; try { t = I18n.r(g, x); } catch (RuntimeException e) { t = x.key; }
      last.add(t.replaceAll("<[^>]+>", ""));
    }
    StringBuilder sb = new StringBuilder(debugHeader.get()).append("\n\n");
    sb.append("Scenario: ").append(g.scenario.code).append(" ").append(g.scenario.name).append("\n");
    sb.append("Options: ").append(new TreeSet<>(g.options())).append("\n");
    sb.append("Turn ").append(g.turn()).append(", ").append(g.active()).append(", phase ").append(g.phase()).append("\n");
    if (dec != null) sb.append("Decision: ").append(dec).append("\n");
    sb.append("\nLast ").append(last.size()).append(" log lines:\n");
    for (String l : last) sb.append("  ").append(l).append("\n");
    List<String> h = g.encodedHistory();
    sb.append("\nActions (").append(h.size()).append(", for replay):\n");
    for (String e : h) sb.append(e).append("\n");
    return sb.toString();
  }
  public static void copyDebug(Game g) { Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(debugText(g)), null); }
  void flash(String s) { flashText = s; flashUntil = System.currentTimeMillis() + 4000; if (c.game() != null) refreshPrompt(); Toolkit.getDefaultToolkit().beep(); }

  /** The log shows which rolls and draws were secured once the game has any (online play, the dice service). */
  boolean logSecure;
  /** The last action's entries are highlighted; the tag of that highlight. */
  Object lastHighlight; int lastHistory = -1;
  /** Each log line's place in the pane: {offset, message index} (for the bands). */
  final List<int[]> logSpans = new ArrayList<>();
  static final SimpleAttributeSet ROLL_STYLE = new SimpleAttributeSet(), INDEX_STYLE = new SimpleAttributeSet();
  static {
    StyleConstants.setBold(ROLL_STYLE, true); StyleConstants.setForeground(ROLL_STYLE, new Color(0x1a4a1a)); StyleConstants.setFontSize(ROLL_STYLE, 11);
    StyleConstants.setForeground(INDEX_STYLE, new Color(0x8a8070)); StyleConstants.setFontSize(INDEX_STYLE, 10);
  }
  /** Shows battle log line i (the Dice record's rows): scrolled to and highlighted for a moment. */
  public void showLogLine(int i) {
    for (int k = 0; k < logSpans.size(); k++) {
      if (logSpans.get(k)[1] != i) continue;
      int from = logSpans.get(k)[0], to = k + 1 < logSpans.size() ? logSpans.get(k + 1)[0] : log.getDocument().getLength();
      try {
        java.awt.geom.Rectangle2D r = log.modelToView2D(from);
        if (r != null) log.scrollRectToVisible(r.getBounds());
        Object h = log.getHighlighter().addHighlight(from, Math.max(from, to - 1), new javax.swing.text.DefaultHighlighter.DefaultHighlightPainter(new Color(0xbfe0ff)));
        javax.swing.Timer t = new javax.swing.Timer(2500, e -> log.getHighlighter().removeHighlight(h)); t.setRepeats(false); t.start();
      } catch (BadLocationException ignored) { }
      return;
    }
  }
  /** The Dice record (core DiceRecord; standards "Dice record"): one row for every action that rolled or drew. */
  public void diceRecord() {
    Game g = c.game(); if (g == null) return;
    String dg = g.diceGame();
    ccue.ui.DiceRecord.open(SwingUtilities.getWindowAncestor(this), DICE_KEY, I18n::t, () -> diceRows(c.game()), this::showLogLine,
        dg == null ? null : () -> c.openDiceAudit(dg));
  }
  static final String DICE_KEY = "ccsb.diceRecord";
  /** The Dice record's rows, from the history and the log, numbers used by undone actions as rows of their own. */
  static List<ccue.ui.DiceRecord.Row> diceRows(Game g) {
    List<ccue.ui.DiceRecord.Row> out = new ArrayList<>(); if (g == null) return out;
    List<Msg> lm = g.logMsgs();
    Map<Integer, List<Integer>> lines = new HashMap<>();
    for (int i = 0; i < lm.size(); i++) if (!lm.get(i).key.equals("log.turn")) lines.computeIfAbsent(g.logStep(i), k -> new ArrayList<>()).add(i);
    for (int step = 0; step < g.historySize(); step++) {
      char how = g.randomAt(step); if (how == ' ') continue;
      List<Integer> ls = lines.getOrDefault(step, Collections.emptyList());
      int line = ls.isEmpty() ? -1 : ls.get(0);
      StringBuilder what = new StringBuilder();
      for (int j : ls) if (g.logMark(j) != ' ' || hasDice(lm.get(j))) { if (what.length() > 0) what.append("  \u00b7  "); what.append(plainLine(g, lm.get(j))); }
      if (what.length() == 0 && step == 0) what.append(I18n.t("ui.dice.deal"));   // the start: the deck shuffled, the hands dealt
      if (what.length() == 0) for (int j : ls) { if (what.length() > 0) what.append("  \u00b7  "); what.append(plainLine(g, lm.get(j))); }
      if (what.length() == 0) { what.append(I18n.t("ui.dice.hiddenDraw")); for (int i = 0; i < lm.size() && g.logStep(i) <= step; i++) if (g.logStep(i) >= 0) line = i; }
      int n = g.serviceNAt(step);
      ccue.ui.DiceRecord.Status st = how == 'L' ? ccue.ui.DiceRecord.Status.LOCAL : n > 0 ? ccue.ui.DiceRecord.Status.SERVICE : ccue.ui.DiceRecord.Status.BOTH;
      Side s = g.stepActor(step);
      out.add(new ccue.ui.DiceRecord.Row(n, n, line, st, s == null ? "" : I18n.side(g, s), g.stepIndex(step), what.toString()));
    }
    return ccue.ui.DiceRecord.withGaps(out, I18n::t);
  }
  static String plainLine(Game g, Msg m) {
    ccsbue.engine.Text.PLAIN.set(Boolean.TRUE);
    try { return I18n.r(g, m).replaceAll("[\u0001-\u0004]", ""); } finally { ccsbue.engine.Text.PLAIN.set(Boolean.FALSE); }
  }
  final LogBands logBands = new LogBands(log);
  static final javax.swing.text.Highlighter.HighlightPainter LAST = new javax.swing.text.DefaultHighlighter.DefaultHighlightPainter(new Color(0xffe9a8));
  void appendLog(Game g) {
    List<Msg> l = g.logMsgs();
    boolean sec = g.secureGame();
    if (l.size() < logShown || sec != logSecure) { log.setText(""); logShown = 0; logSecure = sec; logSpans.clear(); lastHighlight = null; }
    StyledDocument doc = log.getStyledDocument();
    int start = doc.getLength();
    ccsbue.engine.Text.LOG.set(Boolean.TRUE);   // coordinates always in the log pane (standards, "The battle log")
    try {
    for (int i = logShown; i < l.size(); i++) {
      Msg m = l.get(i);
      logSpans.add(new int[] { doc.getLength(), i });
      String k = m.key;
      try {
        if (k.equals("log.turn")) {   // the turn divider: a bar in the side's colour
          Side sd = LogIcons.arg(m, Side.class);
          SimpleAttributeSet bar = new SimpleAttributeSet();
          StyleConstants.setIcon(bar, new LogIcons.TurnBar(log, sd == null ? new Color(0x5a3e10) : board.sideColor(sd), I18n.r(g, m)));
          if (doc.getLength() > 0) doc.insertString(doc.getLength(), "\n", new SimpleAttributeSet());
          doc.insertString(doc.getLength(), " ", bar);
          doc.insertString(doc.getLength(), "\n", new SimpleAttributeSet());
          continue;
        }
        char mark = sec ? g.logMark(i) : ' ';
        int st = g.logStep(i); boolean firstOfStep = st >= 0 && (i == 0 || g.logStep(i - 1) != st);
        int sn = sec && firstOfStep ? g.serviceNAt(st) : 0;   // the online roll's number after the padlock (core standards "Dice record")
        if (sn > 0 && mark == ' ') mark = 'S';
        if (mark != ' ') icon(doc, mark == 'S' ? SecureIcon.LOCK : SecureIcon.WARN);   // secured roll or draw (padlock) or not
        if (sn > 0) doc.insertString(doc.getLength(), sn + " ", ROLL_STYLE);
        Icon act = LogIcons.action(g, m), unit = LogIcons.piece(g, m);
        if (act != null) icon(doc, act);
        if (unit != null && !k.equals("log.plays")) icon(doc, unit);
        int lineAt = doc.getLength();
        SimpleAttributeSet a = new SimpleAttributeSet();
        if (k.startsWith("log.override")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0xb01010)); }
        else if (k.equals("log.banner") || k.equals("log.tempBanners") || k.equals("log.wins") || k.equals("log.draw")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0x1a5a1a)); }
        else if (k.equals("log.eliminated") || k.equals("log.leaderEliminated")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0x8a1a1a)); }
        else if (k.equals("log.plays") || k.equals("log.playsDragon")) StyleConstants.setBold(a, true);
        if (LogBands.significant(k)) StyleConstants.setBold(a, true);   // cards played, banners, losses: bold for good (CCN UE #183)
        if (hasDice(m)) {   // dice as die faces; the text between them as it is
          String[] parts = I18n.r(g, withDiceMarks(m)).split("\u0001", -1);
          for (int j2 = 0; j2 < parts.length; j2++) {
            if (j2 % 2 == 0) { doc.insertString(doc.getLength(), parts[j2], a); continue; }
            for (String f : parts[j2].split(",")) if (!f.isEmpty()) icon(doc, LogIcons.die(Face.valueOf(f)));
          }
        } else doc.insertString(doc.getLength(), I18n.r(g, m), a);
        sideColours(doc, g, m, lineAt);
        // the action's index at the end of the first line of an action that rolled or drew ([t4.57], small and grey), as the Dice record shows it
        if (firstOfStep && g.randomAt(st) != ' ') { String sx = g.stepIndex(st); if (sx != null) doc.insertString(doc.getLength(), "  [" + sx + "]", INDEX_STYLE); }
        doc.insertString(doc.getLength(), "\n", a);
      } catch (BadLocationException ignored) { }
    }
    } finally { ccsbue.engine.Text.LOG.set(Boolean.FALSE); }
    boolean added = l.size() > logShown;
    logShown = l.size();
    // what happened since your last action sits on a band that fades over your next action or two (CCN UE #183); before
    // you have acted, or watching, the last action's entries stand out instead (a new action moves the highlight)
    Side viewer = LogBands.viewer(c, g);
    boolean bands = LogBands.hasActed(g, viewer);
    logBands.apply(g, bands ? viewer : null, logSpans);
    if (bands) { if (lastHighlight != null) { log.getHighlighter().removeHighlight(lastHighlight); lastHighlight = null; } lastHistory = -1; }
    else if (added && g.historySize() != lastHistory) {
      if (lastHighlight != null) log.getHighlighter().removeHighlight(lastHighlight);
      try { lastHighlight = log.getHighlighter().addHighlight(start, doc.getLength(), LAST); } catch (BadLocationException e) { lastHighlight = null; }
      lastHistory = g.historySize();
    }
    log.setCaretPosition(doc.getLength());
    if (ccue.ui.OneWindow.get(DICE_KEY) != null) ccue.ui.DiceRecord.refresh(DICE_KEY, () -> diceRows(c.game()));
  }
  /** Names in each side's colour (standards, "The battle log"): every unit, leader and army the line names. */
  void sideColours(StyledDocument doc, Game g, Msg m, int from) throws BadLocationException {
    Map<String, Side> names = new LinkedHashMap<>(); collectNames(g, m, names);
    if (names.isEmpty()) return;
    String text = doc.getText(from, doc.getLength() - from);
    List<String> order = new ArrayList<>(names.keySet()); order.sort((x, y) -> y.length() - x.length());   // longest first ("Roman" inside "Roman Heavy Infantry unit")
    boolean[] done = new boolean[text.length()];
    for (String n : order) {
      if (n.isEmpty()) continue;
      Color c = logColour(names.get(n));
      SimpleAttributeSet a = new SimpleAttributeSet(); StyleConstants.setForeground(a, c);
      for (int at = text.indexOf(n); at >= 0; at = text.indexOf(n, at + n.length())) {
        boolean free = true; for (int q = at; q < at + n.length(); q++) if (done[q]) { free = false; break; }
        if (!free) continue;
        for (int q = at; q < at + n.length(); q++) done[q] = true;
        doc.setCharacterAttributes(from + at, n.length(), a, false);
      }
    }
  }
  void collectNames(Game g, Object o, Map<String, Side> out) {
    if (o instanceof Msg) { for (Object x : ((Msg) o).args) collectNames(g, x, out); return; }
    if (o instanceof Msg.Join) { for (Object x : ((Msg.Join) o).parts) collectNames(g, x, out); return; }
    Piece p = o instanceof Msg.P ? g.piece(((Msg.P) o).id) : o instanceof Piece ? (Piece) o : null;
    if (p != null) { out.put(I18n.piece(g, p), p.side); return; }
    if (o instanceof Side) out.put(I18n.side(g, (Side) o), (Side) o);
  }
  /** A side's colour, dark enough to read on the log's light paper. */
  Color logColour(Side s) {
    Color c = board.sideColor(s);
    for (int i = 0; i < 5 && (0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue()) > 95; i++) c = c.darker();
    return c;
  }
  static void icon(StyledDocument doc, Icon ic) throws BadLocationException {
    SimpleAttributeSet a = new SimpleAttributeSet(); StyleConstants.setIcon(a, ic);
    doc.insertString(doc.getLength(), " ", a);
  }
  static boolean hasDice(Object o) {
    if (o instanceof Msg.Dice) return !((Msg.Dice) o).faces.isEmpty();
    if (o instanceof Msg) { for (Object x : ((Msg) o).args) if (hasDice(x)) return true; }
    if (o instanceof Msg.Join) { for (Object x : ((Msg.Join) o).parts) if (hasDice(x)) return true; }
    return false;
  }
  /** The message with each set of dice as \u0001FACE,FACE\u0001 (rendered as icons). */
  static Object withDiceMarks(Object o) {
    if (o instanceof Msg.Dice) { StringBuilder b = new StringBuilder("\u0001"); for (Face f : ((Msg.Dice) o).as(Face.class)) b.append(f.name()).append(','); return b.append('\u0001').toString(); }
    if (o instanceof Msg) { Msg m = (Msg) o; Object[] a = new Object[m.args.length]; for (int i = 0; i < a.length; i++) a[i] = withDiceMarks(m.args[i]); return new Msg(m.key, a); }
    if (o instanceof Msg.Join) { List<Object> l = new ArrayList<>(); for (Object x : ((Msg.Join) o).parts) l.add(withDiceMarks(x)); return Msg.join(l); }
    return o;
  }
  static Msg withDiceMarks(Msg m) { return (Msg) withDiceMarks((Object) m); }

  // ------------------------------------------------------------------ the scenario tour

  /** A new scenario set out: its tour may be shown again. */
  public void resetTour() { tourShown = false; tourStep = -1; }
  void startTour() { if (c.game() != null) { tourStep = 0; refresh(); } }

  /** The tour, made from the scenario itself: the battle and who moves first, each side's forces and hand, then each
   *  special rule. Each step: {hexes to highlight, text}. */
  List<String[]> tourSteps(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    String date = I18n.text().scenarioPart(sc, "date");
    String name = I18n.text().scenarioPart(sc, "name") + (date == null || date.isEmpty() ? "" : " — " + date);
    l.add(new String[] { "", I18n.t("ui.tour.overview", name, I18n.side(g, sc.first), sc.banners) });
    for (Side s : new Side[] { sc.first, sc.first.other() }) {
      int units = 0, leaders = 0; for (Piece p : g.pieces()) if (p.side == s && !p.gone) { if (p.isLeader()) leaders++; else units++; }
      String t = I18n.t("ui.tour.side", I18n.side(g, s), units, leaders, sc.cards.getOrDefault(s, 0));
      if (sc.commander.containsKey(s) && !sc.commander.get(s).isEmpty()) t += " " + I18n.t("ui.tour.commander", sc.commander.get(s));
      l.add(new String[] { "UNITS:" + s.name(), t });
    }
    if (sc.specialRules.isEmpty()) l.add(new String[] { "", I18n.t("ui.tour.noRules") });
    for (int i = 0; i < sc.specialRules.size(); i++) {
      String en = sc.specialRules.get(i).toLowerCase(Locale.ROOT);
      String spec = ruleTerrain(en);
      l.add(new String[] { spec, I18n.t("ui.tour.rule", i + 1, I18n.text().scenarioPart(sc, "rule." + (i + 1))) });
    }
    return l;
  }

  // ---- two-phase tour steps (core TourPhases, v0.154.0; CCN UE, Mark 10 Nov 2026): a rule about a river on a battlefield
  // with fords or bridges lights the river first, then its fords and bridges flash and the step's second line slides in
  final ccue.ui.TourPhases tourPhases = new ccue.ui.TourPhases(() -> { promptText.repaint(); if (GamePanel.this.board != null) GamePanel.this.board.repaint(); },
      () -> ViewOptions.on(ViewOptions.Opt.ANIMATION), System::currentTimeMillis);
  { promptText.phases = tourPhases; }
  static boolean twoPhase(Game g, String spec) {
    if (g == null || spec == null || !Arrays.asList(spec.split("\\s+")).contains("RIVER")) return false;
    for (Board.Hex h : g.board.allHexes()) { Board.Terrain t = g.board.terrain(h); if (t == Board.Terrain.FORD || t == Board.Terrain.BRIDGE) return true; }
    return false;
  }
  void tourStopPhases() { tourPhases.stop(); promptText.splitY = -1; }
  /** Next: from a step's first phase to its second, else to the next step. */
  void tourNext() { if (tourPhases.phase() < 2) tourPhases.toPhase2(); else { tourStep++; refresh(); } }
  /** The current step's phase (2 once settled or with one phase). */
  public int tourPhase() { return tourPhases.phase(); }
  /** How strongly the fords and bridges flash now (0 to 1). */
  public double tourPulse() { return tourPhases.pulse(); }

  /** The terrain a special rule speaks of, as tour tokens (as CCN UE 0.1.60: the rule's step lights that terrain). */
  static String ruleTerrain(String en) {
    StringBuilder b = new StringBuilder();
    String[][] words = { { "RIVER", "rivers?|streams?|fords?" }, { "T:HILL", "hills?|ridges?|heights?" }, { "T:FOREST", "forests?|woods?" },
        { "T:MARSH", "marsh(es)?|swamps?" }, { "T:CAMP", "camps?" }, { "T:CITY", "city|cities|towns?|walls?|gates?" },
        { "RAMPART", "ramparts?|fortified|fortifications?|ditch(es)?" }, { "T:SEA", "sea|coast|beach(es)?|lakes?|ocean" }, { "T:BRIDGE", "bridges?" } };
    for (String[] w : words) if (en.matches(".*\\b(" + w[1] + ")\\b.*")) b.append(w[0]).append(' ');
    return b.toString().trim();
  }
  static boolean terrainToken(String tok, Board.Terrain t) {
    switch (tok) {
      case "T:HILL": return t == Board.Terrain.HILL;
      case "T:FOREST": return t == Board.Terrain.FOREST;
      case "T:BRIDGE": return t == Board.Terrain.BRIDGE;
      default: return false;
    }
  }
  /** The lesson step's light (LessonWindow, as CCA UE's): hexes "x,y", "UNITS:side", "LEADERS", "KIND:SSP,AB",
   *  "SECTION:LEFT", "RIVER" and terrain tokens (T:HILL, T:FOREST, T:BUILDING...); drawn under the play's own highlights. */
  public String lessonSpec;
  public List<Board.Hex> lessonHexes() {
    List<Board.Hex> l = new ArrayList<>();
    Game g = c.game(); if (g == null || lessonSpec == null || lessonSpec.isEmpty()) return l;
    for (String tok : lessonSpec.trim().split("\\s+")) {
      if (tok.matches("\\d+,\\d+")) { Board.Hex h = Board.parse(tok); if (!l.contains(h)) l.add(h); }
      else if (tok.equals("LEADERS")) { for (Piece p : g.pieces()) if (p.isLeader() && !p.gone && p.hex != null && !l.contains(p.hex)) l.add(p.hex); }
      else if (tok.startsWith("KIND:")) { Set<String> k = new HashSet<>(Arrays.asList(tok.substring(5).split(","))); for (Piece p : g.pieces()) if (!p.isLeader() && !p.gone && p.hex != null && k.contains(p.kind.name()) && !l.contains(p.hex)) l.add(p.hex); }
      else if (tok.startsWith("SECTION:")) { Board.Flank f = Board.Flank.valueOf(tok.substring(8)); for (Board.Hex h : g.board.allHexes()) if (g.board.flanks(h, c.viewSide()).contains(f) && !l.contains(h)) l.add(h); }
      else if (tok.equals("RIVER")) { for (Board.Hex h : g.board.allHexes()) { Board.Terrain t = g.board.terrain(h); if ((t == Board.Terrain.RIVER || t == Board.Terrain.FORD || t == Board.Terrain.BRIDGE) && !l.contains(h)) l.add(h); } }
      else if (tok.startsWith("T:")) { Board.Terrain want; try { want = Board.Terrain.valueOf(tok.substring(2)); } catch (IllegalArgumentException e) { continue; } for (Board.Hex h : g.board.allHexes()) if (g.board.terrain(h) == want && !l.contains(h)) l.add(h); }
      else if (tok.startsWith("UNITS:")) { Side sd = Side.valueOf(tok.substring(6)); for (Piece p : g.pieces()) if (p.side == sd && !p.gone && p.hex != null && !p.isLeader() && !l.contains(p.hex)) l.add(p.hex); }
    }
    return l;
  }
  /** Hexes highlighted by the current tour step. */
  public List<Board.Hex> tourHexes() {
    List<Board.Hex> l = new ArrayList<>();
    Game g = c.game(); if (g == null || tourStep < 0) return l;
    List<String[]> steps = tourSteps(g); if (tourStep >= steps.size()) return l;
    for (String tok : steps.get(tourStep)[0].split("\\s+")) {
      if (tok.equals("RIVER")) { boolean first = tourPhases.phase() < 2;   // the first phase: the river alone
        for (Board.Hex h : g.board.allHexes()) { Board.Terrain t = g.board.terrain(h); if (t == Board.Terrain.RIVER || !first && (t == Board.Terrain.FORD || t == Board.Terrain.BRIDGE)) l.add(h); } }
      else if (tok.startsWith("UNITS:")) { Side sd = Side.valueOf(tok.substring(6)); for (Piece p : g.pieces()) if (p.side == sd && !p.gone && p.hex != null && !l.contains(p.hex)) l.add(p.hex); }
    }
    return l;
  }

  // ------------------------------------------------------------------ prompt bar

  /** Wrap the prompt text to the space left of the buttons, so long text (tour, rules) never runs off the bar. */
  void wrapPrompt() {
    String t = promptText.getText(); if (t == null) return;
    String inner = t.startsWith("<html>") ? t.replaceFirst("^<html>(<div[^>]*>)?", "").replaceFirst("(</div>)?</html>$", "") : t;
    int line = (prompt.getWidth() > 0 ? prompt.getWidth() : Math.max(600, getWidth() - 40)) - (tag.isVisible() ? tag.getPreferredSize().width + 8 : 0) - 30;
    int bw = fixed.getPreferredSize().width + PromptKit.GAP; for (Component k : promptLine.getComponents()) if (k != promptText) bw += k.getPreferredSize().width + PromptKit.GAP;
    int avail = line - bw - 20;   // the answers keep their places at the end: the sentence wraps in the room left
    // core PromptWrap (v0.259.0): the room beside the answers, or the answers on a row of their own under the sentence when
    // it would take more than two lines beside them (Mark's "Discard a Drago / & Fortune?", 0.0.110)
    ccue.ui.PromptWrap.Fit f = ccue.ui.PromptWrap.fit(promptText, inner, avail, line - 20, fixed.getComponentCount() > 0 && tourStep < 0, 2);
    if (f.stack) { promptRow.remove(fixed); promptRow.add(fixed, BorderLayout.SOUTH); }
  }
  /** After the strip is laid out: a sentence wider than the room its line really has is wrapped again to that room, so it
   *  never runs under the answers (Mark's 0.0.110 picture, 2 Jan 2027: "Discard a Drago / & Fortune?" on a 1288-wide Mac
   *  window; the estimate in wrapPrompt missed the answers' real widths). */
  void fitPromptToLine() {
    int room = promptLine.getWidth() - promptLine.getInsets().left - promptLine.getInsets().right - 12;
    String t = promptText.getText();
    if (room < 120 || t == null || !t.startsWith("<html>") || promptText.getPreferredSize().width <= room) return;
    String inner = t.replaceFirst("^<html>(<div[^>]*>)?", "").replaceFirst("(</div>)?</html>$", "");
    int w = room;
    for (int i = 0; i < 4; i++) {
      promptText.setText("<html><div style='width:" + w + "px'>" + inner + "</div></html>");
      int over = promptText.getPreferredSize().width - room;
      if (over <= 0 || w <= 120) break;
      w = Math.max(120, w - over - 4);
    }
    prompt.revalidate(); prompt.repaint();
  }
  void donePrompt() {
    promptLine.removeAll(); promptLine.add(promptText);
    if (wantReactTick) putReactTick();
    placeAnswers();
    pending.clear();
    bubbleUpdate();
    attend(ask);
    manualBadge(); wrapPrompt(); prompt.revalidate(); prompt.repaint();
    SwingUtilities.invokeLater(this::fitPromptToLine);
    showOnlyCard();
  }
  // ---- choosing a card without a button for each (core CardPick, v0.260.0; Mark, 2 Jan 2027)
  /** The choice asked now: the same value for as long as it is the same question (and, while moving, the same unit). */
  Object pickSig(Game g, Decision d) { return g == null || d == null || !c.canActOn(d) ? null : g.historySize() + ":" + d.kind + ":" + d.side + (d.kind == Kind.MOVE ? ":" + board.selected : ""); }
  /** A choice with one card that fits: its button and card, shown whole under the button once the strip is laid out. */
  JButton onlyCard; BufferedImage onlyFace;
  void showOnlyCard() {
    if (onlyCard == null) return;
    JButton b = onlyCard; BufferedImage im = onlyFace; Object sig = pickSig(c.game(), c.game().decision());
    SwingUtilities.invokeLater(() -> { if (b == onlyCard && !(handOver != null && handOver.covered())) ccue.ui.CardPick.single(b, im, sig); });
  }
  /** The prompt's one button for these cards, {@code show} also showing a lone card whole at once. */
  JButton cardButton(String many, String one, Role role, List<ccue.ui.CardPick.Offer> offers, BufferedImage face, boolean show) {
    JButton b = ccue.ui.CardPick.button(many, one, role, offers, pickSig(c.game(), c.game().decision()));
    pending.add(b);
    if (show && offers.size() == 1) { onlyCard = b; onlyFace = face; }
    return b;
  }
  static BufferedImage faceOf(String o) {
    try { return CardFaces.image(Dragon.valueOf(o)); } catch (IllegalArgumentException e) { }
    try { return CardFaces.image(Card.valueOf(o)); } catch (IllegalArgumentException e) { }
    return null;
  }
  static String dragonCost(Dragon x) { return x.cost == 0 ? I18n.t("ui.dragonHelp.free") : I18n.t("ui.dragonHelp.cost", x.cost); }
  /** A card on offer in the list: a Dragon card to play says its cost, one to discard when it could have been played. */
  ccue.ui.CardPick.Offer offer(String o, boolean discard, Action a) {
    String detail = null;
    try { Dragon x = Dragon.valueOf(o); if (!x.isHidden()) detail = discard ? I18n.t("ui.dragonWhen." + x.window.name()) : dragonCost(x); } catch (IllegalArgumentException e) { }
    return new ccue.ui.CardPick.Offer(faceOf(o), I18n.text().option(o), detail, null, () -> act(a));
  }
  /** Dragon cards (and First Strike) that answer a question, as one button: RESPOND, PREROLL. */
  void cardAnswers(Game g, List<String> opts) {
    if (opts.isEmpty()) return;
    List<ccue.ui.CardPick.Offer> l = new ArrayList<>(); boolean dragons = true;
    for (String o : opts) { l.add(offer(o, false, new Action(Action.Type.RESPOND, o))); dragons &= !"FIRST_STRIKE".equals(o); }
    String o = opts.get(0);
    cardButton(I18n.t(dragons ? "ui.panel.playACard" : "ui.pick.playCard"), I18n.has("ui.panel.respond." + o) ? respondLabel(o) : I18n.t("ui.panel.playDragon", I18n.text().option(o)), Role.OPTIONAL, l, faceOf(o), true);
  }
  static boolean isCardOption(String o) { return "FIRST_STRIKE".equals(o) || faceOf(o) != null || isDragon(o); }
  static boolean isDragon(String o) { try { Dragon.valueOf(o); return true; } catch (IllegalArgumentException e) { return false; } }
  /** The end of the turn with a Dragon card that may be discarded and the draw still to choose, in one prompt (Mark, 2 Jan
   *  2027): the new Command card is seen, then "Draw a Dragon card" or "Take 2 Honor & Fortune", the discard beside them. */
  static boolean endWithDiscard(Game g, Decision d) { return d.kind == Kind.DRAGON_DISCARD && d.side == g.active() && g.solo == null && d.msg != null && "prompt.dragonDiscard".equals(d.msg.key); }
  void endChoice(String o) {
    act(new Action(Action.Type.DECLINE));
    Decision d = c.game().decision();
    if (d != null && d.kind == Kind.END_CHOICE && c.canActOn(d) && d.options.contains(o)) act(new Action(Action.Type.RESPOND, o));
  }
  // ---- fixed buttons (core FixedButtons, v0.173.0): a dialogue's answers keep their places from one press to the next
  /** A tour's places, set by the tour for this step (id, then every label it can take), or null for the game's questions. */
  String[][] fixedPlan;
  /** The place this button takes (a tour's, an end button's), else its words with any number as #. */
  static String placeId(JButton b) {
    Object id = b.getClientProperty(PLACE_ID);
    return id != null ? id.toString() : PromptKit.text(b).replaceAll("\\d+", "#");
  }
  static final String PLACE_ID = "ccsbue.place", PLACE_LABELS = "ccsbue.placeLabels";
  /** Marks a button's place (and every label it can take there). */
  static JButton at(JButton b, String id, String... labels) { b.putClientProperty(PLACE_ID, id); b.putClientProperty(ccue.ui.FixedButtons.ID, id); if (labels.length > 0) b.putClientProperty(PLACE_LABELS, labels); return b; }
  /** The labels a button can take in its place: its own, those it was marked with, and its words with each number as 88
   *  (the widest count), so a count going up never widens the place. */
  static List<String> labelsOf(JButton b) {
    List<String> out = new ArrayList<>(); String t = PromptKit.text(b);
    out.add(t.replaceAll("\\d+", "88"));
    Object ls = b.getClientProperty(PLACE_LABELS);
    if (ls instanceof String[]) for (String l : (String[]) ls) out.add(l.replaceAll("\\d+", "88"));
    return roomy(out.toArray(new String[0]));
  }
  /** Each label with a little room added: a place is measured in the style of the button it first shows, and the same
   *  words as the way on (green, a size larger) need a few pixels more. */
  static List<String> roomy(String... ls) {
    List<String> out = new ArrayList<>();
    for (String l : ls) out.add(l);   // core measures every role's look (v0.178.1)
    return out;
  }
  /** The dialogue this step belongs to: a run of questions of one kind, for one side, asked of this player or not. */
  String dialogueName() {
    Game g = c.game(); if (g == null) return "none";
    if (g.historySize() == 0) return "ready";
    Decision d = g.decision();
    return d == null ? "none" : d.kind.name() + ":" + d.side + ":" + c.canActOn(d);
  }
  /** Puts this step's buttons in their places: a tour's fixed plan, else the run's places (a button new to the run lays
   *  them out once more, with every place the run has had, so later steps keep them). */
  void placeAnswers() {
    promptRow.remove(fixed); promptRow.add(fixed, answersLeft ? BorderLayout.WEST : BorderLayout.EAST);
    List<JButton> rest = new ArrayList<>(pending); if (stripBack != null) rest.removeAll(Arrays.asList(stripBack));
    List<JButton> way = new ArrayList<>(PromptKit.ordered(rest)); Collections.reverse(way);   // Optional first ... the way on last, at the end
    if (stripBack != null && pending.contains(stripBack[0])) { way.add(0, stripBack[1]); way.add(0, stripBack[0]); }   // Reset, ◀ Back ahead of them all (core BackReset, as Napoleonics)
    stripBack = null;
    lastWay = way;
    if (fixedPlan != null) {
      fixed.begin("tour", answersLeft);
      for (String[] pl : fixedPlan) fixed.place(pl[0], roomy(Arrays.copyOfRange(pl, 1, pl.length)).toArray(new String[0]));
      for (JButton b : way) fixed.put(placeId(b), b);
      fixed.done(); fixedPlan = null; return;
    }
    // the game's questions: a run of one kind, each answer's place by its words without counts (core
    // FixedButtons.answers, v0.176.0); by role where the words change with a count (flags: "1 flag", "2 flags")
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    boolean plural = d != null && d.kind == Kind.IGNORE_FLAGS;
    String run = dialogueName();
    if (!run.equals(fixed.dialogue()) || runLeft != answersLeft) {   // a new run: every label its answers can take, from its first step
      fixed.begin(run, answersLeft); runLeft = answersLeft;
      if (!plural) for (JButton b : way) fixed.reserve(ccue.ui.FixedButtons.countless(b), labelsOf(b).toArray(new String[0]));
    }
    fixed.answers(run, answersLeft, way, plural ? ccue.ui.FixedButtons.byRole() : null).done();
  }
  /** This step's answers, right-handed (the way on last): the bubble beside the unit takes them from here. */
  List<JButton> lastWay = new ArrayList<>();
  boolean runLeft;
  /** Left-handed (core standard "Answer buttons on the left or right", from CCN): the answers first in the strip, the
   *  way on first. A module setting; right by default. */
  static volatile boolean answersLeft;
  static final Set<GamePanel> LIVE = Collections.newSetFromMap(new WeakHashMap<>());
  public static void setAnswersLeft(boolean left) {
    if (answersLeft == left) return;
    answersLeft = left;
    SwingUtilities.invokeLater(() -> { for (GamePanel p : new ArrayList<>(LIVE)) if (p.c.game() != null) p.refresh(); });
  }
  // ---- choices beside the unit (core ChoiceBubble, v0.140.0; standard "Choices beside the unit", from CCN #130)
  /** Decisions about one unit whose buttons go beside it on the battlefield; the strip keeps the sentence. */
  static final EnumSet<Kind> BUBBLE_KINDS = EnumSet.of(Kind.RESPOND, Kind.IGNORE_FLAGS, Kind.ADVANCE, Kind.BONUS_ATTACK, Kind.LEADER_CHECK);
  final JPanel bubble = ccue.ui.ChoiceBubble.panel();
  Board.Hex bubbleHex;
  /** Moves this decision's buttons from the strip into the bubble beside its unit, or puts the bubble away. */
  void bubbleUpdate() {
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (!ViewOptions.on(ViewOptions.Opt.CHOICE_BUBBLE) || d == null || d.side == null || !c.canAct(d.side) || !BUBBLE_KINDS.contains(d.kind) || tourStep >= 0) { noBubble(); return; }
    Board.Hex h = null;
    for (Integer id : d.pieces) { Piece p = g.piece(id); if (p != null && !p.gone && p.hex != null) { h = p.hex; break; } }
    if (h == null) { Object[] bp = g.battleNow(); if (bp != null && bp[2] != null) h = (Board.Hex) bp[2]; }
    if (h == null) { noBubble(); return; }
    // the strip's answers into the bubble, in places held while the run is about this unit (core ChoiceBubble.Held,
    // v0.174.0): the same side of the unit, never smaller; the sentence stays in the strip
    if (!held.show(d.kind.name(), h, answersLeft, lastWay, bubble, board)) { noBubble(); return; }
    fixed.revalidate(); fixed.repaint();
    bubbleHex = h;
    positionBubble();
  }
  final ccue.ui.ChoiceBubble.Held held = new ccue.ui.ChoiceBubble.Held();
  void noBubble() { ccue.ui.ChoiceBubble.hide(bubble); held.end(); bubbleHex = null; }
  /** Beside the unit, clear of the battle, inside the battlefield; after each paint, so it follows a zoom or a pan. */
  void positionBubble() {
    if (bubbleHex == null || bubble.getParent() != board) return;
    Dimension ps = bubble.getPreferredSize();
    java.awt.geom.Point2D cc = board.centre(bubbleHex);
    java.awt.geom.Point2D sc0 = board.toScreen(cc.getX(), cc.getY()); double rr = BoardCanvas.R * board.scaleAt(cc);
    List<java.awt.geom.Point2D> keep = new ArrayList<>(); keep.add(sc0);
    Object[] bp = c.game() == null ? null : c.game().battleNow();
    if (bp != null) { Piece at = c.game().piece((Integer) bp[0]); for (Board.Hex hx : new Board.Hex[] { at == null ? null : at.hex, (Board.Hex) bp[2] }) if (hx != null) {
      java.awt.geom.Point2D q = board.centre(hx); keep.add(board.toScreen(q.getX(), q.getY())); } }
    Rectangle r = held.place(ps, sc0.getX(), sc0.getY(), rr, keep, board.getWidth(), board.getHeight());
    if (!r.equals(bubble.getBounds())) { bubble.setBounds(r); bubble.validate(); }
  }
  /** A FlowLayout whose preferred height counts the rows it wraps into, so buttons that go below the sentence show. */
  static final class WrapLayout extends FlowLayout {
    WrapLayout() { super(FlowLayout.LEFT, PromptKit.GAP, 2); setAlignOnBaseline(false); }
    @Override public Dimension preferredLayoutSize(Container t) { return size(t); }
    @Override public Dimension minimumLayoutSize(Container t) { Dimension d = size(t); d.width = 0; return d; }
    Dimension size(Container t) {
      synchronized (t.getTreeLock()) {
        Insets in = t.getInsets();
        int maxW = t.getWidth() > 0 ? t.getWidth() : t.getParent() != null && t.getParent().getWidth() > 0 ? t.getParent().getWidth() - 160 : Integer.MAX_VALUE / 2;
        maxW -= in.left + in.right + getHgap() * 2;
        int w = 0, h = 0, rw = 0, rh = 0;
        for (Component k : t.getComponents()) {
          if (!k.isVisible()) continue;
          Dimension d = k.getPreferredSize();
          if (rw > 0 && rw + getHgap() + d.width > maxW) { w = Math.max(w, rw); h += rh + getVgap(); rw = 0; rh = 0; }
          rw += (rw > 0 ? getHgap() : 0) + d.width; rh = Math.max(rh, d.height);
        }
        w = Math.max(w, rw); h += rh;
        return new Dimension(w + in.left + in.right + getHgap() * 2, h + in.top + in.bottom + getVgap() * 2);
      }
    }
  }
  /** The step tag (core v0.67.0, standard "The step tag"): YOUR MOVE for the player's own turn steps, YOUR CHOICE for a
   *  choice inside a step (a reaction, flags, a card), WAITING while the other side decides; with both sides held here
   *  (solo, hot seat) the side's own name in its army's colour. */
  void setTag(Game g, Decision d, boolean mine) {
    if (d == null || d.kind == Kind.GAME_OVER || d.side == null) { tag.set(null, null, null); return; }
    if (!mine) { tag.set(PromptKit.Step.WAITING, I18n.t("ui.tag.waiting"), null); return; }
    boolean turn = d.side == g.active() && (d.kind == Kind.PLAY_CARD || d.kind == Kind.ORDER || d.kind == Kind.MOVE || d.kind == Kind.COMBAT);
    PromptKit.Step st = turn ? PromptKit.Step.MOVE : PromptKit.Step.CHOICE;
    if (bothHere()) tag.set(st, I18n.t(turn ? "ui.tag.sideMove" : "ui.tag.sideChoice", I18n.side(g, d.side)), board.sideColor(d.side));
    else tag.set(st, I18n.t(turn ? "ui.tag.yourMove" : "ui.tag.yourChoice"), null);
  }
  boolean bothHere() { return c.canAct(Side.TOP) && c.canAct(Side.BOTTOM); }
  /** The player's own prompt without its side's name: the tag already says whose step it is. */
  static String ownSentence(Game g, Decision d, String dp) {
    String sn = I18n.side(g, d.side);
    if (sn == null || !dp.startsWith(sn)) return dp;
    String rest = dp.substring(sn.length()).replaceFirst("^\\s*[:：]\\s*", "");
    if (rest.length() == dp.length() - sn.length() || rest.isEmpty()) return dp;   // no colon after the name: leave it
    return Character.toUpperCase(rest.charAt(0)) + rest.substring(1);
  }
  /** #32: the prompt starts with "[Army: Manual]" for each army playing in Manual. */
  void manualBadge() {
    Game g = c.game(); if (g == null || !g.anyManual() || flashText != null) return;
    StringBuilder b = new StringBuilder();
    for (Side s : Side.values()) if (g.manual(s)) b.append('[').append(I18n.t("ui.manual.badge", I18n.side(g, s))).append(g.supervised(s) ? " · " + I18n.t("ui.manual.supervised") : "").append("] ");
    String t = promptText.getText(); boolean html = t.startsWith("<html>");
    if (!t.contains(b.toString().trim())) promptText.setText((html ? "<html>" : "") + BattleNotes.esc(b.toString()) + (html ? t.substring(6) : t));
  }

  /** A reaction pause: a Dragon card window that answers the other side (its card, Leader move, roll, gaining ground) and
   *  the defender's answer to a close combat. Which side is active does not matter: the attacker's answer to the defender's
   *  roll is one too (core standard "Reactions: asked only when there is a real choice", (4) every pause). */
  static boolean reactionPause(Game g, Decision d) {
    if (d.side == null) return false;
    if (d.kind == Kind.RESPOND) return d.side != g.active() && !g.confirmRolls();   // (Confirmed rolls: the defender sees each roll, always asked)
    if (d.kind != Kind.DRAGON || d.msg == null || d.msg.key == null) return false;
    switch (d.msg.key) {
      case "prompt.dragon.opp_card": case "prompt.dragon.opp_leader_move": case "prompt.dragon.after_opp_close_roll":
      case "prompt.dragon.after_opp_ranged_roll": case "prompt.dragon.opp_gain_ground": return true;
      default: return false;
    }
  }
  /** The pause offers a card this computer's hand holds (First Strike or a Dragon card). The decision is as this computer
   *  sees it, so hidden hands offer only cards in the seen hand. */
  /** No person across the table to hide a tell from: against Varrobot, or one person playing both armies (solo, not pass and
   *  play). Then a reaction pause with no card that can answer is never asked, whatever the setting (coordinator's ruling,
   *  2 Jan 2027, after Mark's 0.0.110 game waited on an answer to Varrobot's card; the setting matters against people). */
  boolean noTellToHide(Game g) {
    if (g == null) return false;
    if (ccue.seat.SeatPlayers.choice(g.options()) != null) return true;
    return noTellToHide(g.solo != null, c.isHotSeat() && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM), ViewOptions.on(ViewOptions.Opt.PASS_AND_PLAY));
  }
  static boolean noTellToHide(boolean soloSystem, boolean bothHere, boolean passAndPlay) { return soloSystem || bothHere && !passAndPlay; }
  static boolean holdsAnswer(Decision d) {
    for (String o : d.options) if (!"STAND".equals(o)) return true;
    return false;
  }
  /** "Only ask when I hold a reaction card" as a tick on the reaction prompt itself (the same setting as in Settings). */
  void addReactTick() { wantReactTick = true; }   // added by donePrompt, after the answers are placed
  boolean wantReactTick;
  void putReactTick() {
    wantReactTick = false;
    JCheckBox t = new JCheckBox(I18n.t("ui.opt.REACT_ONLY_HOLDING"), ViewOptions.on(ViewOptions.Opt.REACT_ONLY_HOLDING));
    t.setName("ui.opt.REACT_ONLY_HOLDING"); t.setOpaque(false);
    t.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.panel.reactOnlyTip")));
    t.addActionListener(e -> ViewOptions.set(ViewOptions.Opt.REACT_ONLY_HOLDING, t.isSelected()));
    promptLine.add(t);
  }
  /** Hidden Dragon cards: a pause of this player's own (a Dragon window, the choice before a roll) at which their hand, as
   *  they hold it, offers nothing: the question only stands because the hand may hold a card, as the other computer sees it. */
  static boolean nothingForMe(Game g, Decision d) {
    if (!g.hiddenDragons() || d.side == null) return false;
    if (d.kind == Kind.DRAGON) return d.options.isEmpty();
    if (d.kind == Kind.PREROLL) return !g.confirmRolls() && d.options.size() == 1 && "ROLL".equals(d.options.get(0));
    return false;
  }
  private static boolean sameAsk(Decision a, Decision b) { return a != null && b != null && a.kind == b.kind && a.side == b.side && String.valueOf(a.msg == null ? null : a.msg.key).equals(String.valueOf(b.msg == null ? null : b.msg.key)) && a.options.equals(b.options); }
  void declineReaction(Decision d) { act(d.kind == Kind.RESPOND ? new Action(Action.Type.RESPOND, "STAND") : new Action(Action.Type.DECLINE)); }

  void refreshPrompt() {
    Game g = c.game(); Decision d = g.decision();
    pending.clear(); tag.set(null, null, null); ask = null; promptText.splitY = -1; wantReactTick = false;
    onlyCard = null; ccue.ui.CardPick.begin(pickSig(g, d));   // a list or menu of another choice closes
    List<String[]> steps = tourSteps(g);
    if (tourStep >= 0 && tourStep < steps.size()) {
      int n = steps.size();
      String[] st = steps.get(tourStep); boolean two = twoPhase(g, st[0]);
      tourPhases.show(tourStep + ":" + st[0], two);
      String p2div = two ? "<div>" + I18n.t("ui.tour.crossings") + "</div>" : "";
      promptText.setText(I18n.t("ui.panel.tourStep", tourStep + 1, n, st[1] + p2div));
      // fixed places (core FixedButtons; Mark's example was the objectives tour): Back, Next, then Start game / End tour
      // in a place of its own; Back greyed on the first page, Next greyed on the last, so two presses of Next never
      // start the game
      fixedPlan = new String[][] { { "back", I18n.t("ui.panel.tourBack") }, { "next", I18n.t("ui.panel.tourNext") }, { "end", I18n.t("ui.panel.startGame"), I18n.t("ui.panel.tourEnd") } };
      if (tourStep > 0) at(button(I18n.t("ui.panel.tourBack"), Role.OPTIONAL, () -> { tourStep--; refresh(); }), "back");
      if (tourStep < n - 1) at(button(I18n.t("ui.panel.tourNext"), Role.GO, this::tourNext), "next");
      boolean notStarted = g.historySize() == 0;   // before the game: "Start game" on every page; during a game: back to it
      if (!notStarted) at(button(I18n.t("ui.panel.tourEnd"), tourStep == n - 1 ? Role.GO : Role.DECLINE, () -> { tourStep = -1; refresh(); }), "end");
      else if (!c.isObserver() && !c.isGuest()) at(startButton(tourStep == n - 1, true), "end");
      donePrompt();
      Boolean off = c.toursOff();
      if (off != null) {   // every tour card: tours on for everyone, off for future games in one click (core standard, as CCN UE)
        JCheckBox no = new JCheckBox(I18n.t("ui.tour.offFuture"), off); no.setName("ui.tour.offFuture"); no.setOpaque(false);
        no.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.tour.offFutureTip"))); no.addActionListener(e -> c.setToursOff(no.isSelected()));
        promptLine.add(no); wrapPrompt(); prompt.revalidate(); prompt.repaint();
      }
      promptText.split(p2div); return;   // where the second phase's text begins
    }
    tourStopPhases();
    if (g.historySize() == 0) {   // set out, not started: every scenario waits for "Start game"
      int nr = g.scenario.specialRules.size();
      promptText.setText(I18n.t("ui.panel.ready", I18n.text().scenarioPart(g.scenario, "name"), nr > 0 ? I18n.t("ui.panel.readyRules", nr) : I18n.t("ui.panel.readyNoRules")));
      if (nr > 0) button(I18n.t("ui.panel.battleNotes"), Role.OPTIONAL, () -> BattleNotes.show(this, g));
      if (!c.isGuest()) button(I18n.t("ui.panel.showTour"), Role.OPTIONAL, () -> { tourStep = 0; refresh(); });   // #20: no tours in the Guest Module
      if (!c.isObserver() && !c.isGuest()) startButton(true, false);   // #30: never shown to an observer; greyed, with who presses it, at other seats
      donePrompt(); return;
    }
    if (forcedText != null && System.currentTimeMillis() < forcedUntil) {
      tag.set(PromptKit.Step.NO_CHOICE, I18n.t("ui.tag.noChoice"), null);
      promptText.setText(forcedText); donePrompt(); return;
    }
    forcedText = null;
    if (d == null) { promptText.setText(" "); donePrompt(); ccue.ui.CardChooser.close(); return; }
    guideOnce(g);
    boolean mine = c.canActOn(d);
    if (!(mine && (d.kind == Kind.CHOOSE_CARD || d.kind == Kind.SOLO_KEEP || d.kind == Kind.DRAGON || d.kind == Kind.DRAGON_DISCARD))) ccue.ui.CardChooser.close();
    setTag(g, d, mine);
    if (mine && !c.isObserver() && reactionPause(g, d) && (ViewOptions.on(ViewOptions.Opt.REACT_ONLY_HOLDING) || noTellToHide(g)) && !holdsAnswer(d) && flashText == null) {
      // no card that could answer, and the player only wants asking when holding one: passed at once, no delay (Mark,
      // 31 Dec 2026: "The tell is a given. Do not have a delay.")
      promptText.setText(" ");
      SwingUtilities.invokeLater(() -> { if (c.game().decision() == d) declineReaction(d); });
      donePrompt(); return;
    }
    if (mine && !c.isObserver() && !reactionPause(g, d) && nothingForMe(g, d) && flashText == null) {
      // hidden Dragon cards: every computer pauses wherever the hand may hold a card that could be played; when this
      // player's own hand holds none, the pause is passed at once (the tell is a given: Mark, 31 Dec 2026)
      promptText.setText(" ");
      SwingUtilities.invokeLater(() -> { if (c.game().decision() == d || sameAsk(c.game().decision(), d)) act(d.kind == Kind.PREROLL ? new Action(Action.Type.RESPOND, "ROLL") : new Action(Action.Type.DECLINE)); });
      donePrompt(); return;
    }
    if (mine && d.side != null && !c.isObserver()) {   // the gold edge: a question for this screen (core v0.112.0)
      ccue.ui.PromptAttention.gameStarted("CCSB", Integer.toHexString(g.firstStep().hashCode()));
      boolean theirs = d.side != g.active();
      if ((ASK_KINDS.contains(d.kind) || (theirs && (d.kind == Kind.DRAGON || d.kind == Kind.CHOOSE))
          || (d.kind == Kind.PLAY_CARD && !bothHere())))
        ask = g.historySize() + ":" + d.kind + ":" + d.side;
    }
    String dp = d.msg != null ? I18n.r(g, d.msg) : d.prompt;
    if (mine && d.side != null) dp = ownSentence(g, d, dp);
    String text = dp;
    if (flashText != null) text = "⚠ " + flashText;
    else if (!mine && d.kind != Kind.GAME_OVER) {
      text = "<html>" + I18n.t("ui.panel.waitingFor", I18n.side(g, d.side), dp.replaceFirst("^[^:：]*[:：]\\s*", ""));
      if (d.side != g.active()) text += "<br>" + I18n.t("ui.panel.theirChoice");
      text += "</html>";
    }
    if (g.catchingUp() && flashText == null) text = text.startsWith("<html>") ? "<html>" + I18n.t("ui.panel.catchUpPrompt", text.substring(6)) : I18n.t("ui.panel.catchUpPrompt", text);   // core InGameRules
    promptText.setText(text);
    JButton[] backReset = mine && !c.isObserver() && (d.kind == Kind.ORDER || d.kind == Kind.MOVE || d.kind == Kind.COMBAT || d.kind == Kind.PLAY_CARD) ? backReset(g) : null;
    if (mine) switch (d.kind) {
      case PLAY_CARD:
        if (selectedCard != null && d.cards.contains(selectedCard)) button(I18n.t("ui.panel.playCard", I18n.card(selectedCard)), Role.GO, picture(CardFaces.image(selectedCard)), () -> { Card cd = selectedCard; selectedCard = null; selectedPos = -1; act(new Action(Action.Type.PLAY_CARD, cd.name())); });
        else if (flashText == null && g.solo == null) promptText.setText(I18n.t("ui.panel.clickCard", dp));   // (solo: the Fate Die's own words stay)
        break;
      case SOLO_FLIP:   // CDG Solo System: the slots with a face-down card (a click on the card does the same)
        for (String sl : d.options) button(I18n.t("ui.panel.soloFlipSlot", sl), Role.GO, () -> act(new Action(Action.Type.CHOOSE_CARD, sl)));
        break;
      case SOLO_KEEP:   // Power of Three: the card kept
        { List<ccue.ui.CardPick.Offer> l = new ArrayList<>();
          for (Card cd : d.cards) l.add(offer(cd.name(), false, new Action(Action.Type.CHOOSE_CARD, cd.name())));
          if (!l.isEmpty()) cardButton(I18n.t("ui.panel.keepACard"), I18n.t("ui.panel.keepCard", I18n.card(d.cards.get(0))), Role.GO, l, CardFaces.image(d.cards.get(0)), true); }
        break;
      case ORDER: {
        int n = 0; for (Piece p : g.pieces()) if ((p.ordered || p.detached) && p.side == d.side && !p.gone) n++;
        if (c.canFinish(d)) {
          boolean more = !d.pieces.isEmpty() && d.max != 0;   // units could still be ordered: Done gives them up
          // a plain label, red with "!" while units could still be ordered; how many are ordered in the hover (Mark 30 Dec 2026:
          // "same for ordering buttons as for movement and combat")
          JButton done = endButton(I18n.t("ui.panel.doneOrdering"), more ? -1 : 0, null, () -> act(new Action(Action.Type.ORDERS_DONE)));
          done.setToolTipText("<html>" + I18n.t("ui.panel.orderedSoFar", n) + "<br>" + I18n.t("ui.panel.doneOrderingTip") + "</html>");
          if (d.options.contains("MUST_ORDER")) FrontDoor.available(done, false, I18n.t("ui.panel.useDiceTip"));   // every die that can order must first
        }
        else readyButton(g, d);
        Set<String> called = new HashSet<>();
        for (int id : d.pieces) { Piece r = g.piece(id); if (r.hex == null && r.reserve != null && called.add(r.reserve)) button(I18n.t("ui.panel.callReserve", r.reserve), Role.OPTIONAL, () -> act(new Action(Action.Type.ORDER, String.valueOf(id)))); }
        break;
      }
      case MOVE:
        if (board.selected != null && flashText == null) promptText.setText(I18n.t("ui.panel.moveHint", dp, I18n.piece(g, g.piece(board.selected))));
        if (c.canFinish(d)) { JButton fm = endButton(I18n.t("ui.panel.finishMovement"), unitsOnly(g, d.pieces), "ui.panel.leftMove", () -> { board.selected = null; act(new Action(Action.Type.MOVES_DONE)); });
          fm.setToolTipText(fm.getToolTipText() == null ? I18n.t("ui.panel.finishMovementTip") : "<html>" + fm.getToolTipText() + "<br>" + I18n.t("ui.panel.finishMovementTip") + "</html>"); }
        else readyButton(g, d);
        if (board.selected != null && g.canExit(g.piece(board.selected))) { int id = board.selected; button(I18n.t("ui.panel.exit"), Role.OPTIONAL, () -> { board.selected = null; act(new Action(Action.Type.MOVE, String.valueOf(id), "OFF")); }); }
        for (int id : d.pieces) { Piece r = g.piece(id); if (r.hex == null) button(I18n.t("ui.panel.enter", I18n.piece(g, r)), Role.OPTIONAL, () -> { board.selected = id; board.repaint(); refresh(); }); }
        { // Katchu Keiba Victor / Spirit of Haya-Ji on the selected unit: one button, greyed until a unit one of them fits is
          // selected; the hover says what to select (Mark 30 Dec 2026), and the card itself shows while the mouse is on it
          List<Dragon> may = new ArrayList<>(), fits = new ArrayList<>(); Piece sel = board.selected == null ? null : g.piece(board.selected);
          for (String o : d.options) if (o.startsWith("DRAGON:")) { Dragon x = Dragon.valueOf(o.substring(7)); may.add(x); if (dragonFits(g, x, sel)) fits.add(x); }
          if (!may.isEmpty()) {
            List<ccue.ui.CardPick.Offer> l = new ArrayList<>(); List<Dragon> show = fits.isEmpty() ? may : fits;
            for (Dragon x : show) l.add(new ccue.ui.CardPick.Offer(CardFaces.image(x), I18n.text().dragon(x), dragonCost(x), null, () -> { if (board.selected != null) act(new Action(Action.Type.DRAGON, x.name(), String.valueOf(board.selected))); }));
            JButton b = ccue.ui.UnitMenu.forUnit(cardButton(I18n.t("ui.panel.playACard"), I18n.t("ui.panel.playDragon", I18n.text().dragon(show.get(0))), Role.OPTIONAL, l, null, false));
            if (fits.size() == 1) b.setToolTipText(I18n.t("ui.panel.playDragonOn", I18n.text().dragon(fits.get(0)), I18n.piece(g, sel)));
            FrontDoor.available(b, !fits.isEmpty(), I18n.t(may.size() == 1 && may.get(0) == Dragon.KATCHU_KEIBA_VICTOR ? "ui.panel.dragonPickCavalry" : "ui.panel.dragonPickUnit"));
          } }
        break;
      case COMBAT:
        if (board.selected != null && flashText == null) promptText.setText(I18n.t("ui.panel.combatHint", dp, I18n.piece(g, g.piece(board.selected))));
        if (c.canFinish(d)) endButton(I18n.t("ui.panel.finishCombat"), unitsOnly(g, d.pieces), "ui.panel.leftBattle", () -> { board.selected = null; act(new Action(Action.Type.COMBAT_DONE)); });
        else readyButton(g, d);
        break;
      case RESPOND: {
        // solo: the side not on turn plays a First Strike it holds by chance (one roll per decision), if chosen
        boolean solo = c.canAct(Side.TOP) && c.canAct(Side.BOTTOM);
        boolean hideFs = false;
        if (solo && g.solo == null && d.options.contains("FIRST_STRIKE") && ViewOptions.on(ViewOptions.Opt.SOLO_RANDOM_FIRST_STRIKE)) {
          int key = g.historySize();
          if (fsRolledAt != key) { fsRolledAt = key; fsPlay = new java.util.Random().nextInt(2) == 0; }
          if (fsPlay) { flash(I18n.t("ui.panel.soloFirstStrike")); SwingUtilities.invokeLater(() -> act(new Action(Action.Type.RESPOND, "FIRST_STRIKE"))); return; }
          hideFs = true;
        }
        List<String> withCards = new ArrayList<>();
        for (String o : d.options) if (!(hideFs && o.equals("FIRST_STRIKE"))) {
          if (isCardOption(o)) withCards.add(o);
          else button(respondLabel(o), o.equals("STAND") ? Role.DECLINE : Role.OPTIONAL, optionIcon(o), () -> act(new Action(Action.Type.RESPOND, o)));
        }
        cardAnswers(g, withCards);
        if (reactionPause(g, d)) addReactTick();
        break;
      }
      case IGNORE_FLAGS:
        for (int i = c.flagFloor(); i <= d.max; i++) { final int n = i; button(i == 0 ? I18n.t("ui.panel.retreatInFull") : I18n.t("ui.panel.ignoreFlags", i), i == 0 ? Role.DECLINE : i == d.max ? Role.GO : Role.OPTIONAL, i == 0 ? null : PromptKit.counts(PromptKit.ignoreFlag(), i), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n)))); }
        break;
      case LEADER_RETREAT:
        if (d.options.contains("SEPPUKU")) button(I18n.text().option("SEPPUKU"), Role.COSTLY, () -> act(new Action(Action.Type.LEADER_RETREAT, "SEPPUKU")));
        break;
      case CHOOSE: case END_CHOICE:
        // Battle Back asked (BB_ASK): [Battle Back (+1 die)] [Battle Back] [red Decline] (core row "Battle back or decline")
        for (String o : d.options) wholeCardOnHover(button(I18n.text().option(o), "END_TURN".equals(o) || "SEEN".equals(o) || "BATTLE_BACK".equals(o) ? Role.GO : "NO_BATTLE_BACK".equals(o) ? Role.COSTLY : Role.OPTIONAL, optionIcon(o), () -> act(new Action(Action.Type.RESPOND, o))), o);
        break;
      case PREROLL:
        // the dice to roll on the button itself, Inspire's extra dice named (Mark 29 Dec 2026: the +1 die "should explicitly
        // add to the dice to be rolled"); Inspire says what it adds; a Dragon card's whole face on hover
        { List<String> withCards = new ArrayList<>(); for (String o : d.options) if (isCardOption(o)) withCards.add(o); cardAnswers(g, withCards); }
        for (String o : d.options) if (!isCardOption(o)) {
          String label = o.equals("ROLL") ? (d.dice <= 0 ? I18n.t("ui.panel.rollDice") : d.bonusDice > 0 ? I18n.t("ui.panel.rollNInspired", d.dice, d.bonusDice) : I18n.t("ui.panel.rollN", d.dice))
              : o.equals("INSPIRE") ? I18n.t(d.bonusDice > 0 ? "ui.panel.inspireMore" : "ui.panel.inspirePlus", Math.max(1, d.inspireGain)) : I18n.text().option(o);
          JButton b = button(label, o.equals("ROLL") ? Role.GO : o.equals("INSPIRE") ? Role.COSTLY : Role.OPTIONAL, optionIcon(o), () -> act(o.equals("INSPIRE") ? new Action(Action.Type.INSPIRE) : new Action(Action.Type.RESPOND, o)));
          // each place sized for every wording it takes in this run: Roll's words grow once Inspire adds dice, Inspire's
          // change after the first (core FixedButtons; the fixed-buttons check caught Roll widening by 154 px)
          if (o.equals("ROLL")) at(b, "ROLL", I18n.t("ui.panel.rollN", 88), I18n.t("ui.panel.rollNInspired", 88, 88), I18n.t("ui.panel.rollDice"));
          else if (o.equals("INSPIRE")) at(b, "INSPIRE", I18n.t("ui.panel.inspirePlus", 8), I18n.t("ui.panel.inspireMore", 8));
        }
        break;
      case DRAGON: case DRAGON_DISCARD:
        { boolean play = d.kind == Kind.DRAGON, end = endWithDiscard(g, d);
          List<ccue.ui.CardPick.Offer> l = new ArrayList<>(); for (String o : d.options) l.add(offer(o, !play, new Action(Action.Type.DRAGON, o)));
          if (!l.isEmpty()) cardButton(I18n.t(play ? "ui.panel.playACard" : "ui.panel.discardACard"), I18n.t(play ? "ui.panel.playDragon" : "ui.panel.discardDragon", I18n.text().option(d.options.get(0))), Role.OPTIONAL, l, faceOf(d.options.get(0)), true);
          if (end) {
            if (flashText == null) promptText.setText(ownSentence(g, d, I18n.t("prompt.endChoiceOrDiscard", I18n.side(g, d.side))));
            for (String o : new String[] { "DRAGON", "HONOR" }) button(I18n.text().option(o), Role.GO, () -> endChoice(o));
          }
          else button(I18n.t(play ? "ui.panel.noDragon" : "ui.panel.keepDragons"), Role.DECLINE, () -> act(new Action(Action.Type.DECLINE))); }
        if (reactionPause(g, d)) addReactTick();
        break;
      case CHOOSE_CARD:
      { final String kp = dp;
        keepChooser(g, d, kp);   // core standard "Choose a card by its picture" (core CardChooser, as CCA UE)
        button(I18n.t("ui.chooser.show"), Role.OPTIONAL, () -> { ccue.ui.CardChooser.reopen(); keepChooser(g, d, kp); }); }
        break;
      case ADVANCE:
        if (d.hexes.size() == 1) button(I18n.t("ui.panel.advance"), Role.GO, () -> act(new Action(Action.Type.ADVANCE, d.hexes.get(0).toString())));
        button(I18n.t("ui.panel.stay"), Role.DECLINE, () -> act(new Action(Action.Type.DECLINE)));
        break;
      case BONUS_ATTACK:
        button(I18n.t("ui.panel.noBonusAttack"), Role.DECLINE, () -> act(new Action(Action.Type.DECLINE)));
        break;
      case SELECT_PIECE:
        if (d.canDecline && d.msg != null && "prompt.swarmBack".equals(d.msg.key)) button(I18n.text().option("NO_BATTLE_BACK"), Role.COSTLY, () -> act(new Action(Action.Type.DECLINE)));   // a swarm: no battle back at all
        else if (d.canDecline) button(I18n.t("ui.panel.done"), Role.DECLINE, () -> act(new Action(Action.Type.DECLINE)));
        break;
      case LEADER_CHECK:   // waits so both players see it; rolled by the other side (or the solo player), also by a click on the leader
        button(I18n.t("ui.panel.rollLeaderCheck"), Role.GO, () -> act(new Action(Action.Type.ROLL)));
        break;
      default:
    }
    if (d.kind == Kind.GAME_OVER && !c.isObserver()) {   // a tournament game: its result as the tournament's forum asks for it (core ccue.tournament, as Medieval)
      String post = Tournaments.forumPost(g);
      JButton[] cp = new JButton[1];
      if (post != null) (cp[0] = button(I18n.t("ui.tourn.copyPost"), Role.OPTIONAL, () -> {
        java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(post), null);
        cp[0].setText(I18n.t("ui.tourn.copiedShort")); cp[0].setToolTipText(I18n.t("ui.tourn.copied"));
      })).setToolTipText(I18n.t("ui.tourn.copyPostTip"));
    }
    stripBack = backReset;
    if (backReset != null) { pending.add(backReset[0]); pending.add(backReset[1]); }
    donePrompt();
  }
  /** Team play, once a game: the Commander's Guide opens by itself. */
  String guideShownFor;
  void guideOnce(Game g) {
    if (!CommandersGuide.applies(g) || g.historySize() == 0) return;
    String key = g.scenario.code + "|" + g.encodedHistory().get(0);
    if (key.equals(guideShownFor) || java.awt.GraphicsEnvironment.isHeadless()) return;
    guideShownFor = key;
    SwingUtilities.invokeLater(() -> CommandersGuide.show(this, c));
  }
  /** Team play: a Field General reports he has finished (logged for everyone; the Overall Commander ends the step). */
  void readyButton(Game g, Decision d) {
    char pos = c.position(d.side);
    if (pos == 0 || pos == 'O') return;
    button(I18n.t("ui.panel.seatReady"), Role.GO, () -> act(new Action(Action.Type.NOTE, "READY", d.side.name(), String.valueOf(pos)))).setToolTipText(I18n.t("ui.panel.seatReadyTip"));
  }
  static String respondLabel(String o) {
    return I18n.has("ui.panel.respond." + o) ? I18n.t("ui.panel.respond." + o) : I18n.text().option(o);
  }
  /** More… › Manual (#32, as CCN UE #282): Play in Manual… (with the reason; online the opponent agrees) and Back to
   *  the rules, for each army this player commands. */
  /** More… › Optional rules and Catch-up (core InGameRules). Samurai Battles has no optional rule that may change during a
   *  game, so only Catch-up shows. */
  ccue.ui.InGameRules.Host inGameRules(Game gm) {
    return new ccue.ui.InGameRules.Host() {
      @Override public String t(String key, Object... args) { return I18n.t(key, args); }
      @Override public List<String> changeable() { return java.util.Collections.emptyList(); }
      @Override public String label(String option) { return option; }
      @Override public boolean on(String option) { return false; }
      @Override public void change(String option, boolean to) { }
      @Override public String catchUpSide() { Side cu = gm.catchUpSide(); Side a = gm.active(); return a == null ? null : I18n.side(gm, cu != null ? cu : a.other()); }
      @Override public boolean catchUpPossible() {   // greyed when nothing is left to complete (the engine tries it on a copy)
        Side cu = gm.catchUpSide(); if (cu == null || !c.canAct(cu) || !c.canSeeHand(cu)) return false;
        Game copy = gm.again(); copy.apply(new Action(Action.Type.OVERRIDE, "CATCHUP", cu.name(), "?"));
        return copy.catchingUp();
      }
      @Override public void catchUp() {
        Side cu = gm.catchUpSide(); if (cu == null) return;
        String reason = JOptionPane.showInputDialog(GamePanel.this, I18n.t("ui.panel.overrideReason"), I18n.t("ui.panel.overrideTitle"), JOptionPane.QUESTION_MESSAGE);
        if (reason == null) { flash(I18n.t("ui.panel.overrideCancelled")); return; }
        if (reason.trim().isEmpty()) reason = I18n.t("ui.panel.overrideNoReason");
        try { c.requestOverride(new Action(Action.Type.OVERRIDE, "CATCHUP", cu.name(), reason.trim().replace('|', '/'))); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
        refresh();
      }
    };
  }
  // ---------------------------------------------------------------- Turn rules off… (core RulesOffButton, v0.225.0)
  ccue.ui.RulesOffButton rulesOff;
  /** This player's armies (a side they command and whose hand they see). */
  List<Side> mySides() { List<Side> l = new ArrayList<>(); for (Side sd : Side.values()) if (c.canAct(sd) && c.canSeeHand(sd)) l.add(sd); return l; }
  List<Side> manualSides(Game g) { List<Side> l = new ArrayList<>(); for (Side sd : mySides()) if (g.manual(sd)) l.add(sd); return l; }
  ccue.ui.RulesOffButton makeRulesOff() { return new ccue.ui.RulesOffButton(new ccue.ui.RulesOffButton.Host() {
    @Override public String t(String key, Object... args) { return I18n.t(key, args); }
    @Override public ccue.ui.RulesOffButton.State state() {
      Game g = c.game();
      if (g != null && !manualSides(g).isEmpty()) return ccue.ui.RulesOffButton.State.OFF;
      return c.manualAsked() ? ccue.ui.RulesOffButton.State.ASKED : ccue.ui.RulesOffButton.State.ON;
    }
    @Override public boolean usable() {
      Game g = c.game();
      return g != null && g.historySize() > 0 && g.phase() != Game.Phase.OVER && !c.isObserver() && !mySides().isEmpty();
    }
    @Override public String other() {
      Game g = c.game(); if (g == null) return "";
      List<Side> mine = mySides(); Side o = mine.size() == 1 ? mine.get(0).other() : g.active();
      String n = o == null ? null : c.playerName(o);
      return n != null && !n.isEmpty() ? n : o == null ? "" : I18n.side(g, o);
    }
    @Override public void press(ccue.ui.RulesOffButton.State from) {
      Game g = c.game(); if (g == null) return;
      if (from == ccue.ui.RulesOffButton.State.ON) playInManual(mySides());
      else if (from == ccue.ui.RulesOffButton.State.ASKED) c.withdrawManual();
      else for (Side sd : manualSides(g)) backToRules(sd);
      refresh();
    }
  }); }
  JMenuItem saveScenarioItem(Game g) {
    JMenuItem ss = new JMenuItem(I18n.t("ui.scenario.save")); ss.setToolTipText(ccue.ui.Tip.wrap(I18n.t(g.beforeFirstCard() ? "ui.scenario.saveTip" : "ui.scenario.saveLate")));
    ss.setEnabled(g.beforeFirstCard()); ss.addActionListener(ev -> c.saveScenario()); return ss;
  }
  JMenu manualMenu(Game g) {
    boolean anyOn = false; for (Side s : Side.values()) if (c.canAct(s) && c.canSeeHand(s) && g.manual(s)) anyOn = true;
    JMenu mm = new JMenu(I18n.t(anyOn ? "ui.manual.tools" : "ui.manual.menu"));   // while Manual is on: its tools (Back to the rules stands on its own)
    for (Side s : Side.values()) {
      if (!c.canAct(s) || !c.canSeeHand(s) || g.manual(s)) continue;
      mm.add(item(I18n.t("ui.manual.playIn", I18n.side(g, s)), () -> playInManual(s)));
    }
    if (mm.getItemCount() == 0 && !anyOn) { JMenuItem none = new JMenuItem(I18n.t("ui.manual.noSide")); none.setEnabled(false); mm.add(none); }
    // Save scenario (core standards scenario.save: "adjacent to Manual before a game starts, saves without players"):
    // the battle as it stands, with any changes made in Manual, as a scenario of the player's own
    if (c.canSaveScenario()) mm.add(saveScenarioItem(g));
    // the settings (Preferences › CCA Ultimate Edition has the same) and correction mode
    mm.addSeparator();
    for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.MANUAL_CLICKOMATIC, ViewOptions.Opt.MANUAL_HINTS, ViewOptions.Opt.MANUAL_HOVER }) {
      JCheckBoxMenuItem it = new JCheckBoxMenuItem(o.text(), ViewOptions.on(o)); it.addActionListener(ev -> { ViewOptions.set(o, it.isSelected()); refresh(); }); mm.add(it);
    }
    JCheckBoxMenuItem corr = new JCheckBoxMenuItem(I18n.t("ui.manual.correction"), ViewOptions.correction); corr.setToolTipText(I18n.t("ui.manual.correctionTip"));
    corr.addActionListener(ev -> { ViewOptions.correction = corr.isSelected(); refresh(); });
    // the tools, for the armies in Manual (greyed while none of this player's is)
    Side ms = null; for (Side s : Side.values()) if (g.manual(s) && c.canAct(s) && c.canSeeHand(s)) { ms = s; break; }
    final Side tool = ms;
    mm.addSeparator();
    JMenuItem roll = item(I18n.t("ui.manual.rollDice"), () -> { Integer n = askDice(null, null); if (n != null) act(manualAction("ROLL", String.valueOf(n))); });
    JMenuItem draw = item(I18n.t("ui.manual.draw"), () -> act(manualAction("DRAWC", tool.name())));
    JMenuItem take = item(I18n.t("ui.manual.takeDiscard"), () -> {
      List<Card> d = new ArrayList<>(new LinkedHashSet<>(g.discardPile())); if (d.isEmpty()) { flash(I18n.t("ui.manual.noDiscards")); return; }
      Object[] names = d.stream().map(I18n::card).toArray();
      Object pick = JOptionPane.showInputDialog(this, I18n.t("ui.manual.takeDiscard"), I18n.t("ui.manual.menu"), JOptionPane.QUESTION_MESSAGE, null, names, names[0]);
      if (pick != null) act(manualAction("TAKEDISC", tool.name(), d.get(Arrays.asList(names).indexOf(pick)).name()));
    });
    JMenuItem disc = item(I18n.t("ui.manual.discardRandom"), () -> act(manualAction("DISCARDR", tool.name())));
    corr.setEnabled(tool != null); mm.add(corr); mm.addSeparator();
    JMenuItem off = item(I18n.t("ui.manual.offBoardMenu"), () -> board.offBoard.toggle(this));   // core OffBoardPalette: drag a lost piece back
    off.setToolTipText(I18n.t("ui.manual.offBoardMenuTip"));
    for (JMenuItem it : new JMenuItem[] { roll, draw, take, disc, off }) { it.setEnabled(tool != null); mm.add(it); }
    for (Side s : Side.values()) {
      JMenuItem plus = item(I18n.t("ui.manual.bannerPlus", I18n.side(g, s)), () -> act(manualAction("BANNERS", s.name(), String.valueOf(g.banners(s) + 1))));
      JMenuItem minus = item(I18n.t("ui.manual.bannerMinus", I18n.side(g, s)), () -> act(manualAction("BANNERS", s.name(), String.valueOf(Math.max(0, g.banners(s) - 1)))));
      plus.setEnabled(tool != null); minus.setEnabled(tool != null && g.banners(s) > 0); mm.add(plus); mm.add(minus);
    }
    return mm;
  }
  static Action manualAction(String op, String... args) { List<String> a = new ArrayList<>(); a.add(op); a.addAll(Arrays.asList(args)); a.add("Manual"); return new Action(Action.Type.OVERRIDE, a.toArray(new String[0])); }
  /** How many dice (1–16): the rules' count offered first when there is one. */
  Integer askDice(Integer byRules, String why) {
    SpinnerNumberModel sm = new SpinnerNumberModel(byRules == null || byRules < 1 ? 1 : Math.min(16, byRules), 1, 16, 1);
    JPanel p = new JPanel(new BorderLayout(6, 6));
    if (why != null) p.add(new JLabel("<html><body style='width:300px'>" + why + "</body></html>"), BorderLayout.NORTH);
    p.add(new JLabel(I18n.t("ui.manual.howMany")), BorderLayout.WEST); p.add(new JSpinner(sm), BorderLayout.CENTER);
    int k = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.manual.rollDice"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    return k == JOptionPane.OK_OPTION ? (Integer) sm.getValue() : null;
  }
  /** Combat by hand (#32): the dice the rules give, Roll N dice (through the module's dice), then the hits and flags
   *  counted against the target, with Apply hits and the Leader check; No Battle cancels with nothing rolled. */
  void manualCombat(Piece a, Piece t) {
    Game g = c.game(); int n = g.diceByRules(a, t);
    String why = I18n.t("ui.manual.combatHead", I18n.piece(g, a), I18n.piece(g, t), n);
    Integer k = askDice(n, why);
    if (k == null) { note(I18n.t("ui.manual.noBattle")); return; }
    int before = g.rolls.size();
    act(manualAction("ROLL", String.valueOf(k), String.valueOf(a.id), String.valueOf(t.id)));
    SwingUtilities.invokeLater(() -> manualResult(a.id, t.id, before));
  }
  void manualResult(int att, int tgt, int before) {
    Game g = c.game();
    if (g.rolls.size() <= before) { javax.swing.Timer w = new javax.swing.Timer(400, e -> manualResult(att, tgt, before)); w.setRepeats(false); w.start(); return; }   // secured online: the dice come back shortly
    Game.Roll r = g.rolls.get(g.rolls.size() - 1); Piece t = g.piece(tgt);
    List<Object> opts = new ArrayList<>(); List<Runnable> runs = new ArrayList<>();
    if (r.hits > 0 && !t.gone) { opts.add(I18n.t("ui.manual.applyHits", r.hits)); runs.add(() -> act(t.isLeader() || r.hits >= t.blocks ? manualAction("REMOVE", String.valueOf(t.id)) : manualAction("BLOCKS", String.valueOf(t.id), String.valueOf(t.blocks - r.hits)))); }
    Piece ld = t.isLeader() || t.hex == null ? null : g.leaderAt(t.hex);
    if (ld != null && r.hits > 0) { opts.add(I18n.t("ui.manual.leaderCheck")); runs.add(() -> act(manualAction("ROLL", "2", String.valueOf(att), String.valueOf(ld.id)))); }
    opts.add(I18n.t("ui.module.close")); runs.add(() -> { });
    String msg = I18n.t("ui.manual.result", r.hits, r.flags) + (r.flags > 0 ? " " + I18n.t("ui.manual.flagsDrag") : "");
    int k = JOptionPane.showOptionDialog(this, msg, I18n.t("ui.manual.combat"), JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts.toArray(), opts.get(0));
    if (k >= 0) runs.get(k).run();
  }
  static JMenuItem item(String t, Runnable r) { JMenuItem i = new JMenuItem(t); i.addActionListener(e -> r.run()); return i; }
  /** Turn rules off… for every army of this player's (one reason; online the other player is asked once for each). */
  void playInManual(List<Side> sides) {
    List<Side> l = new ArrayList<>(); Game g = c.game(); for (Side sd : sides) if (!g.manual(sd)) l.add(sd);
    if (l.size() == 1) { playInManual(l.get(0)); return; }
    if (l.isEmpty()) return;
    JTextField why = new JTextField(30);
    JPanel p = new JPanel(new BorderLayout(4, 6)); p.add(new JLabel("<html><body style='width:340px'>" + I18n.t("ui.manual.whyAll") + "</body></html>"), BorderLayout.NORTH); p.add(why, BorderLayout.CENTER);
    int k = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.manual.menu"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (k != JOptionPane.OK_OPTION || why.getText().trim().isEmpty()) return;
    for (Side sd : l) try { c.requestOverride(new Action(Action.Type.OVERRIDE, "MANUAL", sd.name(), "1", why.getText().trim().replace('|', '/'))); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }
  void playInManual(Side s) {
    JTextField why = new JTextField(30); JCheckBox sup = new JCheckBox(I18n.t("ui.manual.supervisedTick"));
    sup.setToolTipText(I18n.t("ui.manual.supervisedTip"));
    JPanel p = new JPanel(new BorderLayout(4, 6)); p.add(new JLabel("<html><body style='width:340px'>" + I18n.t("ui.manual.why", I18n.side(c.game(), s)) + "</body></html>"), BorderLayout.NORTH); p.add(why, BorderLayout.CENTER); p.add(sup, BorderLayout.SOUTH);
    int k = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.manual.menu"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    if (k != JOptionPane.OK_OPTION || why.getText().trim().isEmpty()) return;
    try { c.requestOverride(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), sup.isSelected() ? "2" : "1", why.getText().trim().replace('|', '/'))); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }
  /** Back to the rules (#32): the return-to-rules check first (what to put right, and Manual stays on), then where play
   *  goes on: the start of this army's turn (its card back in hand), the other army's turn, or as it stands. */
  void backToRules(Side s) {
    Game g = c.game();
    List<Msg> bad = g.returnCheck(s);
    if (!bad.isEmpty()) {
      StringBuilder b = new StringBuilder("<html><body style='width:380px'>" + I18n.t("ui.manual.putRight") + "<ul>");
      for (Msg m : bad) b.append("<li>").append(BattleNotes.esc(I18n.r(g, m))).append("</li>");
      JOptionPane.showMessageDialog(this, b.append("</ul></body></html>").toString(), I18n.t("ui.manual.backTitle"), JOptionPane.WARNING_MESSAGE); return;
    }
    Side act = g.active();
    Object[] opts = { I18n.t("ui.manual.resumeTurn", I18n.side(g, act)), I18n.t("ui.manual.resumeTurn", I18n.side(g, act.other())), I18n.t("ui.manual.resumeStand"), I18n.t("ui.module.close") };
    boolean others = false; for (Side o : Side.values()) if (o != s && g.manual(o)) others = true;
    int k = others ? 2 : JOptionPane.showOptionDialog(this, I18n.t("ui.manual.resumeAsk"), I18n.t("ui.manual.backTitle"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (k < 0 || k == 3) return;
    String at = k == 0 ? "TURN:" + act.name() : k == 1 ? "TURN:" + act.other().name() : "STAND";
    act(new Action(Action.Type.OVERRIDE, "MANUAL", s.name(), "0", "-", at));
  }
  /** Start game (#30): pressed by the side that moves first; elsewhere greyed out, the hover saying who presses it. */
  JButton startButton(boolean primary, boolean fromTour) {
    JButton b = button(I18n.t("ui.panel.startGame"), primary ? Role.GO : Role.OPTIONAL, () -> { if (fromTour) tourStep = -1; c.startGame(); refresh(); });
    if (!c.mayStart()) FrontDoor.available(b, false, c.startHint());
    return b;
  }
  /** A prompt button in its role's colour and shape (core PromptKit): Go, Optional, Decline or Costly. */
  JButton button(String s, Role role, Runnable r) { return button(s, role, null, r); }
  JButton button(String s, Role role, Icon icon, Runnable r) {
    JButton b = PromptKit.button(s, role, icon, r);
    pending.add(b);
    return b;
  }
  /** The end of a step (Done ordering, Finish movement, Finish combat): Costly while units could still act, Go with a
   *  tick once none can (core standard "Prompt buttons"). */
  JButton endButton(String s, boolean unitsLeft, Runnable r) { return endButton(s, unitsLeft ? -1 : 0, null, r); }
  /** As above, naming what is left (core EndTurnCue: a red stop sign and "2 units can still battle"; the green tick once
   *  nothing is): {@code left} units could still act ({@code leftKey} words them), -1 some without a count. */
  JButton endButton(String s, int left, String leftKey, Runnable r) {
    boolean unitsLeft = left != 0;
    // the label stays plain; what is left goes in the hover (Mark 30 Dec 2026: keep the "!" for red, "put the details
    // 'x units can...' as a mouseover on the button")
    JButton b = button(s, unitsLeft ? Role.COSTLY : Role.GO, r);
    if (unitsLeft && left > 0 && leftKey != null) b.setToolTipText(I18n.t(leftKey, left));
    at(b, "end:" + s.replaceAll("\\d+", "#"), s);
    PromptKit.setRole(b, unitsLeft ? Role.COSTLY : Role.GO, !unitsLeft);
    if (unitsLeft) { b.setIcon(ccue.ui.EndTurnCue.icon(true, b.getFont().getSize())); b.setForeground(ccue.ui.EndTurnCue.WAIT_TEXT); }
    return b;
  }
  /** The pieces still able to act, counted as units (leaders on their own count too); 0 for none. */
  static int unitsOnly(Game g, java.util.Collection<Integer> ids) { return ids.size(); }
  /** The last step's first log line, in the player's language (Undo's hover), or null. */
  static String lastStepLine(Game g) {
    int last = g.historySize() - 1; java.util.List<ccue.engine.Msg> ms = g.logMsgs();
    for (int i = 0; i < ms.size(); i++) if (g.logStep(i) == last) return I18n.r(g, ms.get(i));
    return null;
  }
  /** A card's picture on its button (a Dragon or Command card spent by the choice), or null. */
  static Icon picture(BufferedImage im) { return im == null ? null : PromptKit.picture(im); }
  /** A button that plays or spends a card shows the whole card while the pointer is on it (Mark 29 Dec 2026: "mouseover
   *  the button - see the whole card"), above the button, as a hand card shows. */
  /** A movement Dragon card (Katchu Keiba Victor, Spirit of Haya-Ji) fits this unit: ordered, not yet moved, cavalry for Katchu Keiba Victor. */
  static boolean dragonFits(Game g, Dragon x, Piece u) {
    return u != null && !u.isLeader() && g.dragonMoveTargets(x).contains(u);   // the engine's own test
  }

  /** What a Dragon card's "?" says (core CardHelp; Mark 30 Dec 2026, as CCN's Tactician cards): when it is played, what
   *  it costs, and how to play it in the module. */
  static JComponent dragonHelp(Dragon x) {
    String how = x.window != Dragon.Window.MOVEMENT ? I18n.t("ui.dragonHelp.how")
        : I18n.t(x == Dragon.KATCHU_KEIBA_VICTOR ? "ui.dragonHelp.howMoveCavalry" : "ui.dragonHelp.howMove");
    JLabel l = new JLabel("<html><div style='width:300px'><b>" + BattleNotes.esc(I18n.text().dragon(x)) + "</b><br><br>"
        + I18n.t("ui.dragonWhen." + x.window.name()) + "<br>" + (x.cost == 0 ? I18n.t("ui.dragonHelp.free") : I18n.t("ui.dragonHelp.cost", x.cost))
        + "<br><br>" + how + "<br><br><i>" + I18n.t("ui.dragonHelp.effect") + "</i></div></html>");
    l.setOpaque(true); l.setBackground(new Color(0x2a1d0a)); l.setForeground(new Color(250, 230, 170));
    l.setFont(new Font("SansSerif", Font.PLAIN, 12));
    l.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(240, 200, 60)), BorderFactory.createEmptyBorder(8, 10, 9, 10)));
    return l;
  }

  void wholeCardOnHover(JButton b, String o) {
    BufferedImage im = null;
    try { im = CardFaces.image(Dragon.valueOf(o)); } catch (IllegalArgumentException e) { }
    if (im == null) try { im = CardFaces.image(Card.valueOf(o)); } catch (IllegalArgumentException e) { }
    if (im == null) return;
    final BufferedImage card = im;
    b.addMouseListener(new MouseAdapter() {
      @Override public void mouseEntered(MouseEvent e) {
        if (!b.isShowing() || !ccue.ui.CardZoom.enlarge(b.getIcon() == null ? 0 : b.getIcon().getIconWidth())) return;   // a card on a button is small: Never turns it off
        Point p = b.getLocationOnScreen(); int w = 260, h = (int) Math.round(w * card.getHeight() / (double) card.getWidth());
        Magnifier.show(b, "cardbtn" + o, Magnifier.card(card, w), new Point(p.x, Math.max(0, p.y - h - 10)));
      }
      @Override public void mouseExited(MouseEvent e) { if (("cardbtn" + o).equals(Magnifier.key())) Magnifier.hide(); }
    });
  }
  static Icon optionIcon(String o) {
    try { return picture(CardFaces.image(Dragon.valueOf(o))); } catch (IllegalArgumentException e) { }
    try { return picture(CardFaces.image(Card.valueOf(o))); } catch (IllegalArgumentException e) { }
    return null;
  }
  void act(Action a) {
    try { c.act(a); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }

  /** The cards to keep (Order One Unit's two drawn) or to take back (Wise Advisor), each by its picture in a window of its
   *  own that the player may move anywhere (core CardChooser). */
  void keepChooser(Game g, Decision d, String prompt) {
    List<java.awt.image.BufferedImage> faces = new ArrayList<>(); List<String> names = new ArrayList<>();
    for (Card cd : d.cards) { faces.add(CardFaces.image(cd)); names.add(I18n.card(cd)); }
    List<Card> offer = new ArrayList<>(d.cards);
    ccue.ui.CardChooser.show("keep", this, I18n.t("ui.chooser.keepTitle"), prompt, faces, names, null, i -> {
      if (i >= 0 && i < offer.size()) act(new Action(Action.Type.CHOOSE_CARD, offer.get(i).name()));
    });
  }

  // ------------------------------------------------------------------ overrides

  /** An umpire override with the player's reason (logged; a connected opponent is asked to agree). */
  void overrideWithReason(String op, String... args) {
    String reason = JOptionPane.showInputDialog(this, I18n.t("ui.panel.overrideReason"), I18n.t("ui.panel.overrideTitle"), JOptionPane.QUESTION_MESSAGE);
    if (reason == null || reason.trim().isEmpty()) return;
    List<String> a = new ArrayList<>(); a.add(op); a.addAll(Arrays.asList(args)); a.add(reason.trim());
    try { c.requestOverride(new Action(Action.Type.OVERRIDE, a.toArray(new String[0]))); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }
  void bannerOverride() {
    Game g = c.game(); if (g == null || g.historySize() == 0) return;
    Object[] opts = { I18n.t("ui.panel.bannerPlus", I18n.side(g, Side.TOP)), I18n.t("ui.panel.bannerMinus", I18n.side(g, Side.TOP)), I18n.t("ui.panel.bannerPlus", I18n.side(g, Side.BOTTOM)), I18n.t("ui.panel.bannerMinus", I18n.side(g, Side.BOTTOM)) };
    Object o = JOptionPane.showInputDialog(this, I18n.t("ui.panel.adjustBanners"), I18n.t("ui.panel.overrideTitle"), JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (o == null) return;
    int i = Arrays.asList(opts).indexOf(o);
    Side s = i < 2 ? Side.TOP : Side.BOTTOM;
    overrideWithReason("BANNERS", s.name(), String.valueOf(Math.max(0, g.banners(s) + (i % 2 == 0 ? 1 : -1))));
  }
  void concede() {
    Game g = c.game(); if (g == null || g.historySize() == 0 || g.phase() == Game.Phase.OVER) return;
    Side s = c.viewSide();
    if (!c.canAct(s) || !c.canSeeHand(s)) return;   // team play: the Overall Commander concedes
    int ok = JOptionPane.showConfirmDialog(this, I18n.t("ui.panel.concedeConfirm", I18n.side(g, s)), I18n.t("ui.panel.concede"), JOptionPane.YES_NO_OPTION);
    if (ok == JOptionPane.YES_OPTION) act(new Action(Action.Type.CONCEDE, s.name()));
  }

  // ------------------------------------------------------------------ status strip

  /** One side's part of the strip: its Victory Banner block, army and commander, player, phase and Victory Banners. */
  final class StatusBar extends JComponent {
    static final int H = 50;
    Game g; Side s; boolean compact;
    /** Laid out right to left (emblem at the right edge); the banners still fill left to right. */
    boolean mirror;
    StatusBar() {
      setPreferredSize(new Dimension(400, H));
      addMouseListener(new MouseAdapter() {
        @Override public void mousePressed(MouseEvent e) {   // show (or stop showing) this side's hand
          if (g == null) return;
          if (clockArea != null && clockArea.contains(e.getPoint())) { c.toggleClocks(); repaint(); return; }   // Pause / Resume both clocks
          if (vbArea != null && vbArea.contains(e.getPoint())) { BannerTrack.toggle(StatusBar.this, GamePanel.this, s); return; }   // the banner track
          if (pinnedHand == s) pinnedHand = null; else { pinnedHand = s; pinnedTurn = g.turn(); }
          hand.repaint();
        }
      });
    }
    void set(Game g, Side s) { this.g = g; this.s = s; repaint(); }
    /** The clock as last painted: a click pauses or resumes both clocks. */
    Rectangle clockArea;
    /** The banner count and slots as last painted: a click opens the Victory Banner track. */
    Rectangle vbArea;
    /** The objective icons as last painted, and their hovers. */
    final List<Rectangle> objAreas = new ArrayList<>(); final List<String> objTips = new ArrayList<>();
    @Override public String getToolTipText(MouseEvent e) {
      for (int i = 0; i < objAreas.size(); i++) if (objAreas.get(i).contains(e.getPoint())) return objTips.get(i);
      return super.getToolTipText(e);
    }
    @Override protected void paintComponent(Graphics g0) {
      if (g == null || c.game() == null) return;
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      Color sc = board.sideColor(s);
      boolean active = g.active() == s && g.phase() != Game.Phase.OVER && g.historySize() > 0;
      gr.setPaint(new GradientPaint(0, 0, compact ? sc.darker().darker() : sc.darker(), 0, getHeight(), compact ? sc.darker() : sc));
      gr.fillRect(0, 0, getWidth(), getHeight());
      if (!compact && active) { gr.setColor(GOLD); gr.setStroke(new BasicStroke(3f)); gr.drawRect(1, 1, getWidth() - 3, getHeight() - 3); }
      gr.setColor(new Color(0, 0, 0, 90)); gr.drawLine(getWidth() - 1, 0, getWidth() - 1, getHeight());
      BufferedImage emb = BoardCanvas.sideEmblem(g, s);
      int pw = compact ? 30 : 38;
      int x = mirror ? getWidth() - 8 - pw : 8;
      if (emb != null) gr.drawImage(emb, x, (H - pw) / 2, pw, pw, null);
      int textEdge = mirror ? x - 9 : x + pw + 9;
      Font nameF = new Font("Serif", Font.BOLD, compact ? 14 : 18), subF = new Font("SansSerif", Font.PLAIN, compact ? 10 : 12);
      String cmd = g.scenario.commander.get(s);
      String name = I18n.side(g, s) + (cmd != null && !cmd.trim().isEmpty() && !cmd.equalsIgnoreCase("unknown") ? " — " + cmd : "");
      String pl = c.playerName(s);
      String clock = c.clockText(s);   // the side's thinking time (online games): after the player
      String clockShown = clock == null ? null : c.clocksPaused() ? I18n.t("ui.clock.paused", clock) : clock;
      // the Dragon cards in hand and the Honour & Fortune tokens as icons with their numbers (core CountIcons, standard
      // "Side bar counts as icons"); their words stay in the hover
      List<ccue.ui.CountIcons.Count> counts = new ArrayList<>();
      Game og = g; g = opening(g);   // before the start: the counts the battle will begin with (core OpeningCounts)
      counts.add(new ccue.ui.CountIcons.Count("dragon", g.dragonHand(s).size(), I18n.t("ui.panel.dragonCount", g.dragonHand(s).size()), true, CardFaces.dragonBack(), null, null, null));
      counts.add(new ccue.ui.CountIcons.Count("hf", g.honor(s), I18n.t("ui.panel.hfCount", g.honor(s)), false, Art.get("hf3d.png"), null, null, null));
      String sub = (pl != null ? pl + " · " : "") + (clockShown != null ? clockShown + " · " : "")
          + (active ? I18n.t("ui.panel.toPlay", phaseText(g)) : g.historySize() == 0 ? (g.scenario.first == s ? I18n.t("ui.panel.movesFirst") : "") : I18n.t("ui.panel.waiting"));
      int need = g.bannersNeeded(), have = g.banners(s);
      int iw = compact ? 18 : 24, ih = iw, step0 = iw + (compact ? 2 : 4);
      // #42 (core "Side bar counts as icons; no cut-off text"): the hand as a card-back icon with its count, at the bar's
      // outer end; the text never cut off: the commander, then the player's name, give way first (all in the hover)
      int cards = g.hand(s).size(), cw = compact ? 17 : 21, ch = Math.round(cw * 1.4f);
      g = og;
      int cx = mirror ? 8 : getWidth() - 8 - cw, cy = (H - ch) / 2;
      BufferedImage back = CardFaces.back();
      if (back != null) gr.drawImage(back, cx, cy, cw, ch, null); else { gr.setColor(new Color(0x7a2a1a)); gr.fillRoundRect(cx, cy, cw, ch, 4, 4); }
      gr.setColor(new Color(255, 255, 255, 160)); gr.setStroke(new BasicStroke(1f)); gr.drawRoundRect(cx, cy, cw - 1, ch - 1, 4, 4);
      { Font cf = new Font("SansSerif", Font.BOLD, compact ? 10 : 12); gr.setFont(cf); String n = String.valueOf(cards); FontMetrics fm = gr.getFontMetrics();
        int d = Math.max(fm.stringWidth(n) + 6, fm.getHeight() - 2), dx = cx + cw - d / 2 - 2, dy = cy + ch - d + 3;
        gr.setColor(new Color(20, 20, 20, 220)); gr.fillOval(dx, dy, d, d); gr.setColor(Color.WHITE); gr.drawString(n, dx + (d - fm.stringWidth(n)) / 2, dy + (d + fm.getAscent() - fm.getDescent()) / 2); }
      int iconRoom = cw + 14;
      int markers = Math.min(need, 12) * step0 + 20;
      int nameMax = Math.max(60, (mirror ? textEdge - iconRoom : getWidth() - textEdge - iconRoom) - markers);
      int countsW = ccue.ui.CountIcons.width(gr, counts, compact) + 10;
      String full = name;
      Font nf = fit(gr, nameF, name, nameMax, compact ? 11 : 13);
      if (gr.getFontMetrics(nf).stringWidth(name) > nameMax) { name = I18n.side(g, s); nf = fit(gr, nameF, name, nameMax, 9); }   // the commander gives way
      gr.setFont(nf); String shown = name;
      String subFull = sub;
      int subMax = Math.max(40, nameMax - countsW);
      Font sf = fit(gr, subF, sub, subMax, compact ? 9 : 10);
      if (gr.getFontMetrics(sf).stringWidth(sub) > subMax && pl != null) { sub = sub.substring(pl.length() + 3); sf = fit(gr, subF, sub, subMax, 8); }   // then the player's name
      subF = sf; gr.setFont(subF); String subShown = sub;
      int nw = gr.getFontMetrics(nf).stringWidth(shown), sw = gr.getFontMetrics(subF).stringWidth(subShown), textW = Math.max(nw, sw + ccue.ui.CountIcons.width(gr, counts, compact) + 10);
      gr.setFont(nf); gr.setColor(Color.WHITE); gr.drawString(shown, mirror ? textEdge - nw : textEdge, compact ? 22 : 24);
      int subX;
      { int cwid = countsW - 10, base = compact ? 38 : 42;   // the counts first, then the line (mirrored: the line, then the counts, outward)
        int ix = mirror ? textEdge - cwid : textEdge;
        ccue.ui.CountIcons.paint(gr, counts, ix, base, compact, null);
        int tx = mirror ? textEdge - cwid - 10 - sw : textEdge + cwid + 10;
        gr.setFont(subF); gr.setColor(new Color(255, 255, 255, 215)); gr.drawString(subShown, tx, base); subX = tx;
        }
      clockArea = null;
      if (clockShown != null) {   // the clock's own spot in the line, for Pause / Resume
        int at = subShown.indexOf(clockShown);
        if (at >= 0) {
          FontMetrics fm = gr.getFontMetrics(subF); int x0 = subX + fm.stringWidth(subShown.substring(0, at));
          clockArea = new Rectangle(x0 - 3, (compact ? 38 : 42) - fm.getAscent() - 2, fm.stringWidth(clockShown) + 6, fm.getHeight() + 4);
          if (c.clocksPaused()) { gr.setColor(new Color(255, 255, 255, 120)); gr.drawRoundRect(clockArea.x, clockArea.y, clockArea.width, clockArea.height, 6, 6); }
        }
      }
      // Victory Banners: a slot for each banner needed, filled with the army's banner block as they are won
      int gap = compact ? 12 : 20;
      int avail = mirror ? textEdge - textW - gap - 8 - iconRoom : getWidth() - (textEdge + textW + gap) - 8 - iconRoom;
      int slots = need, step = need == 0 ? step0 : Math.min(step0, avail / Math.max(1, need));
      if (step < iw / 2 + 2) { slots = have; step = have == 0 ? step0 : Math.min(step0, avail / Math.max(1, have)); }
      int bx = mirror ? 8 + iconRoom : textEdge + textW + gap;
      if (mirror) bx = Math.max(8 + iconRoom, textEdge - textW - gap - Math.max(slots * step - (step - iw), 0));
      int by = compact ? 21 : 19;
      Font lab = new Font("SansSerif", Font.BOLD, compact ? 9 : 10);
      gr.setFont(lab); gr.setColor(Color.WHITE);
      String bl = compact ? have + " / " + need : I18n.t("ui.panel.victoryBanners", have, need);
      if (gr.getFontMetrics().stringWidth(bl) > Math.max(40, avail)) bl = have + " / " + need;   // never cut off: the short form
      gr.drawString(bl, bx, compact ? 15 : 13);
      vbArea = new Rectangle(bx - 4, 0, Math.max(gr.getFontMetrics().stringWidth(bl), slots * step) + 8, H);
      for (int i = 0; i < slots; i++) {
        int px = bx + i * step;
        if (i < have && emb != null) gr.drawImage(emb, px, by, iw, ih, null);
        else { gr.setColor(new Color(255, 255, 255, 80)); gr.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1, new float[] { 3, 3 }, 0)); gr.drawRect(px, by, Math.min(iw - 1, step - 3), ih - 1); }
      }
      // the objectives this side can score, as icons beside its banners (core ObjectiveIcons, v0.139.0; standard "Objective
      // icons on the side bars"): the hex's terrain on a hex in the side's colour while it scores, grey when not, an
      // hourglass for a temporary banner, the hexes that can score on a tag, then the banners it gives now
      objAreas.clear(); objTips.clear();
      { List<Integer> objs = g.mapObjectives(s);
        if (!objs.isEmpty()) {
          int isz = compact ? 20 : 26; Font cntF = new Font("SansSerif", Font.BOLD, compact ? 11 : 13);
          java.util.function.ToIntFunction<Integer> w = i -> isz + 3 + gr.getFontMetrics(cntF).stringWidth(String.valueOf(g.objectiveNow(i, s))) + 7;
          int slotsW = Math.max(gr.getFontMetrics(lab).stringWidth(bl), slots * step);
          int ox0 = mirror ? bx - 10 : bx + slotsW + 10, room = mirror ? ox0 - (8 + iconRoom) : getWidth() - 8 - iconRoom - ox0;
          List<Integer> items = ccue.ui.ObjectiveIcons.fit(objs, w, i -> g.objectiveNow(i, s) > 0, room);
          int total = 0; for (int i : items) total += w.applyAsInt(i);
          int ox = mirror ? ox0 - total : ox0, oy = (H - isz) / 2 + (compact ? 2 : 3);
          for (int i : items) {
            Scenario.Objective o = g.scenario.objectives.get(i);
            int n = g.objectiveNow(i, s); boolean scoring = n > 0, temp = !"perm".equals(o.mode);
            List<Board.Hex> hx = g.objectiveHexes(i);
            String tag = ccue.ui.ObjectiveIcons.tag(false, !"majority".equals(o.mode) && hx.size() > 1, false, hx.size());
            ccue.ui.ObjectiveIcons.paint(gr, ox, oy, isz, board.objectiveTile(g, i), scoring ? board.sideColor(s) : new Color(120, 120, 120), temp, tag, g.objectiveLive(i, s) ? 1f : 0.45f);
            gr.setFont(cntF); gr.setColor(scoring ? ccue.ui.ObjectiveIcons.tint(board.sideColor(s)) : new Color(0xc8c8c8));
            gr.drawString(String.valueOf(n), ox + isz + 3, oy + isz / 2 + gr.getFontMetrics().getAscent() / 2 - 2);
            objAreas.add(new Rectangle(ox - 2, 0, w.applyAsInt(i), getHeight()));
            objTips.add("<html>" + ccue.ui.ObjectiveIcons.tip(BattleNotes.esc(BannerTrack.objectiveName(g, i)), false, temp, n, I18n::t, k -> I18n.t("ui.panel.objNow", k)) + "</html>");
            ox += w.applyAsInt(i);
          }
        }
      }
      StringBuilder tip = new StringBuilder("<html><b>").append(BattleNotes.esc(full)).append("</b><br>").append(BattleNotes.esc(I18n.t("ui.panel.honorDragons", g.honor(s), g.dragonHand(s).size()) + " · " + subFull)).append("<br>").append(I18n.t("ui.panel.victoryBanners", have, need))
          .append("<br>").append(I18n.t("ui.panel.handIcon", cards));
      if (clock != null) tip.append("<br>").append(c.clocksPaused() ? I18n.t("ui.clock.tipPaused", clock, c.clocksPausedBy() == null ? "" : c.clocksPausedBy()) : I18n.t("ui.clock.tip", clock));
      for (Msg m : g.bannerLog(s)) tip.append("<br>• ").append(BattleNotes.esc(I18n.r(g, m)));
      setToolTipText(tip.append("<br><i>").append(I18n.t("ui.panel.clickArmy")).append(" ").append(I18n.t("ui.track.click")).append("</i></html>").toString());
      gr.dispose();
    }
    Font fit(Graphics2D gr, Font f, String t, int w, float min) {
      while (gr.getFontMetrics(f).stringWidth(t) > w && f.getSize2D() > min) f = f.deriveFont(f.getSize2D() - 0.5f);
      return f;
    }
  }
  /** Text in a fixed place: type made smaller down to 7 pt, then wrapped onto more lines kept round the baseline y (core
   *  TextFit, standard "Wrap, never truncate"); centred in x..x+w, or from x. */
  static void wrapText(Graphics2D gr, String t, int x, int w, int y, boolean centre) {
    if (t == null) return;
    Font f0 = gr.getFont();
    while (gr.getFontMetrics().stringWidth(t) > w && gr.getFont().getSize2D() > 7) gr.setFont(gr.getFont().deriveFont(gr.getFont().getSize2D() - 0.5f));
    FontMetrics fm = gr.getFontMetrics();
    java.util.List<String> ls = ccue.ui.TextFit.lines(fm, t, Math.max(1, w));
    int lh = Math.max(1, fm.getAscent() + fm.getDescent() - 2), y0 = y - (ls.size() - 1) * lh / 2;
    for (int i = 0; i < ls.size(); i++) { String l = ls.get(i); gr.drawString(l, centre ? x + (w - fm.stringWidth(l)) / 2 : x, y0 + i * lh); }
    gr.setFont(f0);
  }
  static String phaseText(Game g) {
    switch (g.phase()) { case CARD: case ORDER: case MOVE: case COMBAT: case END: return I18n.t("ui.panel.phase." + g.phase().name()); default: return ""; }
  }

  // ------------------------------------------------------------------ hand

  final class HandBar extends JComponent {
    final List<Rectangle> rects = new ArrayList<>(); final List<Card> cards = new ArrayList<>(); final List<Integer> handPos = new ArrayList<>();
    final List<Rectangle> drects = new ArrayList<>(); final List<Dragon> dcards = new ArrayList<>();
    /** Each face-up Dragon card's "?" (core CardHelp), by its index in drects. */
    final Map<Integer, Rectangle> dhelps = new HashMap<>();
    static final int CW = 62, CH = 91, W = ccue.ui.CardSizes.COLUMN_MIN_W, ZOOM_W = ccue.ui.CardSizes.ZOOM_W, GAP = 4;
    /** Card size (as CCN UE, Mark 4 Nov 2026): the cards grow as the column is widened by its divider, up to the zoomed
     *  size (then hovering no longer zooms them), or until the whole hand would no longer fit with a small gap between
     *  cards; never smaller than the standard size (a long hand then overlaps as before). Set at each paint. */
    int cw = CW, ch = CH;
    /** Lying across (a wide hand window) instead of down a column. */
    boolean horizontal;
    /** CCA's names for the drawn cards' places in the hand and their faces (one list with handPos). */
    final List<Integer> handIdx = handPos; final List<Integer> slotOf = new ArrayList<>(); final List<Boolean> upOf = new ArrayList<>();
    int w() { return Math.max(W, getWidth()); }
    void size(int H, int n, int nd) {
      int reserved = 6 + 42 + 6 + (nd > 0 ? 16 + 8 + (nd - 1) * GAP : 0) + Math.max(0, n - 1) * GAP;
      double units = Math.max(1, n) + 0.75 * nd;          // a Dragon card is 3/4 the size of a Command card
      cw = ccue.ui.CardSizes.columnCardW(w(), H, CW, CH, units, reserved); ch = cw * CH / CW;   // core: up to the zoomed size, the whole hand showing
    }
    boolean zoomed() { return cw >= ZOOM_W; }
    HandBar() {
      setPreferredSize(new Dimension(W, 600));
      MouseAdapter zoom = new MouseAdapter() {
        @Override public void mouseMoved(MouseEvent e) {
          int hj = dhit(e.getPoint());   // a Dragon card's "?": how to play it in the module, whatever the zoom setting
          if (hj >= 0 && dhelps.containsKey(hj) && dhelps.get(hj).contains(e.getPoint())) {
            Rectangle r = drects.get(hj); Point p = new Point(r.x, r.y); SwingUtilities.convertPointToScreen(p, HandBar.this);
            Magnifier.show(HandBar.this, "dhelp" + hj + dcards.get(hj), dragonHelp(dcards.get(hj)), horizontal || handWin != null ? new Point(p.x, p.y + r.height + 8) : new Point(p.x + w(), Math.max(0, p.y - 120)));
            return;
          }
          if (!ccue.ui.CardZoom.enlarge(cw)) { Magnifier.hide(); return; }   // Enlarge cards on hover (core CardZoom, v0.205.0): never when already as large as the zoom
          int j = dhit(e.getPoint());
          if (j >= 0) {
            Dragon dc = dcards.get(j);
            if (!dragonUp(handSide())) { Magnifier.hide(); return; }   // only a face the screen shows
            BufferedImage im = CardFaces.image(dc); if (im == null) return;
            Rectangle r = drects.get(j); Point p = new Point(r.x, r.y); SwingUtilities.convertPointToScreen(p, HandBar.this);
            Magnifier.show(HandBar.this, "dragon" + j + dc, Magnifier.card(im, ZOOM_W), horizontal || handWin != null ? new Point(p.x, p.y + r.height + 8) : new Point(p.x + w(), Math.max(0, p.y - 120)));
            return;
          }
          int i = hit(e.getPoint());
          if (i < 0) { Magnifier.hide(); return; }
          Card cd = cards.get(i);
          if (i < upOf.size() ? !upOf.get(i) : !(i < handPos.size() ? faceUpAt(handSide(), shown(c.game(), handSide()), handPos.get(i)) : faceUp(handSide(), cd))) { Magnifier.hide(); return; }
          BufferedImage im = CardFaces.image(cd); if (im == null) return;
          Rectangle r = rects.get(i); Point p = new Point(r.x, r.y); SwingUtilities.convertPointToScreen(p, HandBar.this);
          Magnifier.show(HandBar.this, "hand" + i + cd, Magnifier.card(im, ZOOM_W), horizontal ? new Point(p.x, p.y + r.height + 8) : new Point(p.x + w(), Math.max(0, p.y - 120)));
        }
        @Override public void mouseExited(MouseEvent e) { if (Magnifier.dodge()) return; Magnifier.hide(); }
      };
      addMouseMotionListener(zoom); addMouseListener(zoom);
      addMouseListener(new MouseAdapter() {
        @Override public void mousePressed(MouseEvent e) {
          if (e.isConsumed()) return;   // a Shift-drag of the hand window (core HandDock.Docker)
          Magnifier.hide();
          Game g = c.game(); if (g == null) return; Decision d = g.decision();
          if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) { cardMenu(e); return; }
          if (handWin == null && handWindow.click(e.getPoint(), winR)) return;   // the detach button (core HandWin)
          int j = dhit(e.getPoint());
          if (j >= 0 && dhelps.containsKey(j) && dhelps.get(j).contains(e.getPoint())) return;   // the "?" only explains the card
          if (j >= 0 && d != null && c.canAct(d.side) && d.side == handSide()) {   // a Dragon card offered now: play (or discard) it
            Dragon dc = dcards.get(j);
            // a small menu at the card: what it does, and Cancel; the whole card beside it (core CardPick.menu)
            if ((d.kind == Kind.DRAGON || d.kind == Kind.DRAGON_DISCARD) && d.options.contains(dc.name())) cardWays(drects.get(j), CardFaces.image(dc), I18n.text().dragon(dc), d.kind == Kind.DRAGON ? I18n.t("ui.pick.playOne") : I18n.t("ui.pick.discardOne"), d.kind == Kind.DRAGON ? dragonCost(dc) : null, new Action(Action.Type.DRAGON, dc.name()));
            else if ((d.kind == Kind.RESPOND || d.kind == Kind.PREROLL) && d.options.contains(dc.name())) cardWays(drects.get(j), CardFaces.image(dc), I18n.text().dragon(dc), I18n.t("ui.pick.playOne"), dragonCost(dc), new Action(Action.Type.RESPOND, dc.name()));
            else if (d.kind == Kind.MOVE && d.options.contains("DRAGON:" + dc.name()) && board.selected != null && dragonFits(g, dc, g.piece(board.selected))) cardWays(drects.get(j), CardFaces.image(dc), I18n.text().dragon(dc), I18n.t("ui.pick.playOne"), dragonCost(dc), new Action(Action.Type.DRAGON, dc.name(), String.valueOf(board.selected)));
            else if (d.kind == Kind.MOVE && d.options.contains("DRAGON:" + dc.name())) flash(I18n.t(dc == Dragon.KATCHU_KEIBA_VICTOR ? "ui.panel.dragonPickCavalry" : "ui.panel.dragonPickUnit"));
            else flash(I18n.t("ui.panel.cannotPlayDragon", I18n.text().dragon(dc)));
            return;
          }
          int i = hit(e.getPoint()); if (i < 0) return;
          if (d == null || !c.canAct(d.side)) return;
          Card cd = cards.get(i);
          if (d.kind == Kind.SOLO_FLIP && d.side == handSide() && i < slotOf.size() && slotOf.get(i) >= 0) {   // CDG: turn up the clicked slot
            String sl = String.valueOf(Solo.SLOTS.charAt(slotOf.get(i)));
            if (d.options.contains(sl) && !upOf.get(i)) act(new Action(Action.Type.CHOOSE_CARD, sl));
            return;
          }
          if (d.kind == Kind.SOLO_KEEP && d.side == handSide()) { if (d.cards.contains(cd)) cardWays(rects.get(i), CardFaces.image(cd), I18n.card(cd), I18n.t("ui.pick.keepOne"), null, new Action(Action.Type.CHOOSE_CARD, cd.name())); return; }
          if (i < upOf.size() && !upOf.get(i)) return;   // a face-down card
          if (d.kind == Kind.PLAY_CARD && d.side == handSide()) {
            if (!d.cards.contains(cd)) { flash(I18n.t("ui.panel.cannotPlay", I18n.card(cd))); return; }
            selectedCard = null; selectedPos = -1; act(new Action(Action.Type.PLAY_CARD, cd.name()));   // one click plays it: a card is played only one way (core standard "Playing a card from the hand")
          } else if (d.kind == Kind.RESPOND && cd == Card.FIRST_STRIKE && d.options.contains("FIRST_STRIKE") && d.side == handSide()) act(new Action(Action.Type.RESPOND, "FIRST_STRIKE"));
        }
      });
      setToolTipText("");   // the play buttons' hover text
    }
    /**
     * A click in the hand (core standard "Playing a card from the hand", Mark, 12 Nov 2026): a card that can be played only
     * one way is played at once; one with a choice shows small buttons along its bottom edge, one for each way (the
     * section or sections, Army, Inspired, Counter-Attack's copy), clear of the card's text. A button plays the card
     * that way; a click anywhere else, on the card or off it, puts the card back.
     */
    void cardWays(Rectangle r, BufferedImage im, String title, String way, String detail, Action a) {
      Game g = c.game();
      ccue.ui.CardPick.menu(this, r, im, title, Collections.singletonList(new ccue.ui.CardPick.Offer(null, way, detail, null, () -> act(a))), I18n.t("ui.pick.cancel"), pickSig(g, g.decision()));
    }
    /** #32: in Manual, a card in the hand: Play it (when the rules let it be played now) or Discard it by name. */
    void cardMenu(MouseEvent e) {
      Game g = c.game(); if (g == null) return; int i = hit(e.getPoint()); Side s = handSide();
      if (i < 0 || s == null || !g.manual(s) || !c.canAct(s) || !c.canSeeHand(s)) return;
      Card cd = cards.get(i); Decision d = g.decision();
      JPopupMenu m = new JPopupMenu();
      JMenuItem play = item(I18n.t("ui.manual.playCard", I18n.card(cd)), () -> act(new Action(Action.Type.PLAY_CARD, cd.name())));
      play.setEnabled(d != null && d.kind == Kind.PLAY_CARD && d.side == s); m.add(play);
      m.add(item(I18n.t("ui.manual.discardCard", I18n.card(cd)), () -> act(manualAction("DISCARDC", s.name(), cd.name()))));
      m.show(this, e.getX(), e.getY());
    }
    /** The hand as shown (core HandOrder, Mark 22 Nov 2026): section cards left, centre, right, each by orders then name;
     *  then cards for more than one section by name; then the other cards (Advance by its section, the rest as tactic
     *  cards) by name. Places in the hand (selectedPos) count in this order; a card is played by its name. */
    List<Card> shown(Game g, Side s) { return new ArrayList<>(ccue.engine.HandOrder.sort(g.hand(s), GamePanel::handCard)); }
    /** The lifted card: the copy clicked (by its place in the hand), or the first copy when the place is not known. */
    boolean lifted(Card cd, int k) {
      if (cd != selectedCard || selectedCard == null) return false;
      if (selectedPos >= 0 && selectedPos < shown(c.game(), handSide()).size() && shown(c.game(), handSide()).get(selectedPos) == selectedCard) return k == selectedPos;
      return k == shown(c.game(), handSide()).indexOf(selectedCard);
    }
    /** The play buttons on the selected card: {Rectangle, play}. */
    final List<Object[]> playButtons = new ArrayList<>();
    /** The play buttons' height; the hand keeps half of it free under the cards so they show in full. */
    static final int BTN_H = 20;
    @Override public String getToolTipText(MouseEvent e) {
      for (Object[] b : playButtons) if (((Rectangle) b[0]).contains(e.getPoint())) return (String) b[2];
      String bt = handWindow.tip(e.getPoint(), winR); if (bt != null) return bt;
      if (handWin != null && SwingUtilities.getWindowAncestor(this) == handWin && hit(e.getPoint()) < 0 && dhit(e.getPoint()) < 0) return ccue.ui.HandDock.windowTip((k, a) -> I18n.t(k, a));
      return null;
    }
    int hit(Point pt) { for (int i = rects.size() - 1; i >= 0; i--) if (rects.get(i).contains(pt)) return i; return -1; }
    int dhit(Point pt) { for (int i = drects.size() - 1; i >= 0; i--) if (drects.get(i).contains(pt)) return i; return -1; }
    /** The hand shown: an army clicked this turn, else the side deciding now (if it plays here), else the player's own side, else the side to play. */
    Side handSide() {
      Game g = c.game(); if (g == null) return Side.BOTTOM;
      if (pinnedHand != null && pinnedTurn == g.turn()) return pinnedHand;
      pinnedHand = null;
      Decision d = g.decision();
      if (d != null && d.side != null && c.canActOn(d) && c.canSeeHand(d.side)) return d.side;
      if (c.canAct(Side.TOP) != c.canAct(Side.BOTTOM)) return c.canAct(Side.TOP) ? Side.TOP : Side.BOTTOM;
      return g.active();
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setColor(new Color(0x23222a)); gr.fillRect(0, 0, getWidth(), getHeight());
      rects.clear(); cards.clear(); handPos.clear(); drects.clear(); dcards.clear(); dhelps.clear(); slotOf.clear(); upOf.clear();
      Game g = c.game(); if (g == null) { gr.dispose(); return; }
      Side s = handSide();
      List<Card> h = shown(g, s);
      List<Dragon> dh = g.dragonHand(s);
      Decision d = g.decision();
      boolean playable = d != null && d.kind == Kind.PLAY_CARD && d.side == s && c.canActOn(d);
      if (g.solo != null && g.solo.mode == Solo.Mode.CDG && g.solo.display.get(s) != null) { paintDisplay(gr, g, s, d, playable); gr.dispose(); return; }
      if (handWin != null && SwingUtilities.getWindowAncestor(this) == handWin) { handWindow.refresh(); paintStrip(gr, g, s, h, dh, d, playable, ccue.ui.HandStrip.Kind.WINDOW); gr.dispose(); return; }
      if (horizontal) { paintStrip(gr, g, s, h, dh, d, playable, band ? ccue.ui.HandStrip.Kind.BAND : ccue.ui.HandStrip.Kind.ROW); gr.dispose(); return; }
      // the column: places from core HandStrip (Mark, 1 Jan 2027: "do make the hand window / panel handling absolutely
      // core for CCUE"): the heading at the army's own edge of the battlefield (the side at the bottom from the bottom up,
      // nearest card first), its detach button in the heading's corner; the Dragon cards keep the far end of the column
      boolean fromBottom = s == (board.flipped ? Side.TOP : Side.BOTTOM);
      int H = getHeight(), W = w();
      size(H, g.hand(s).size(), dh.size());
      int CW = cw, CH = ch, n = h.size(), nd = dh.size();
      int dch = CH * 3 / 4, dcw = CW * 3 / 4;
      int dArea = nd == 0 ? 0 : Math.min(Math.max(H / 3, 16 + 8 + nd * dch + (nd - 1) * GAP), 16 + 8 + nd * dch + (nd - 1) * GAP);
      boolean anyUp = false; for (int k = 0; k < n; k++) if (faceUpAt(s, h, k)) anyUp = true;
      ccue.ui.HandStrip.Spec sp = new ccue.ui.HandStrip.Spec(ccue.ui.HandStrip.Kind.COLUMN, W, H).groups(n);
      sp.cw0 = HandBar.CW; sp.ch0 = HandBar.CH; sp.colCW = CW; sp.reserved = dArea == 0 ? 0 : dArea + 4; sp.fromBottom = fromBottom; sp.faceUp = anyUp;
      sp.button = handWin == null;
      strip = ccue.ui.HandStrip.layout(sp);
      Rectangle hd = strip.heading;
      gr.setColor(board.sideColor(s)); gr.fillRoundRect(hd.x, hd.y, hd.width, hd.height, 8, 8);
      gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 11));
      winR = strip.button;
      int tw = winR == null ? hd.width : hd.width - 18;
      drawShrunk(gr, I18n.side(g, s), hd.x, tw, hd.y + 15);
      gr.setFont(new Font("SansSerif", Font.PLAIN, 10));
      drawShrunk(gr, g.solo != null ? I18n.t("ui.panel.po3Command", g.solo.level.get(s)) : I18n.t("ui.panel.handCount", h.size()), hd.x, tw, hd.y + 29);
      // the Dragon cards (a smaller stack) in the room the strip keeps at the column's far end
      int dTop = fromBottom ? 6 : H - 6 - dArea;
      if (nd > 0) {
        gr.setColor(DRAGON_BOX); gr.fillRoundRect(4, dTop, W - 8, dArea, 8, 8);
        gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 10));
        drawFit(gr, I18n.t("ui.panel.dragonHand", nd), dTop + 12);
        int dstep = nd <= 1 ? dch : Math.max(10, Math.min(dch + GAP, (dArea - 24 - dch) / (nd - 1)));
        for (int k = 0; k < nd; k++) paintDragon(gr, g, s, d, dh.get(k), new Rectangle((W - dcw) / 2, dTop + 16 + k * dstep, dcw, dch), dcw, k == nd - 1 ? dch : dstep);
      }
      // the Command cards at the strip's places, in its drawing order (from the far end back when from the bottom)
      for (int j = 0; j < n; j++) {
        int k = fromBottom ? n - 1 - j : j;
        Card cd = h.get(k); Rectangle at = strip.cards.get(j);
        Rectangle r = new Rectangle(at.x + (cd == selectedCard && k == selectedPos ? 6 : 0), at.y, CW, CH);
        boolean hot = playable && d.cards.contains(cd);
        drawCard(gr, r, faceUpAt(s, h, k) ? CardFaces.image(cd) : CardFaces.back(), hot, cd == selectedCard && k == selectedPos);
        if (playable && !d.cards.contains(cd)) { gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
        rects.add(r); cards.add(cd); handPos.add(k);
      }
      if (strip.button != null) ccue.ui.HandDock.paintButton(gr, strip.button);   // core's detach button where the strip puts it
      gr.dispose();
    }
    /** The strip's places as last painted (core HandStrip), for the rendered check. */
    ccue.ui.HandStrip.Layout strip;
    /** The band above the battlefield (no heading box; the button at its top left) rather than the row with its heading. */
    boolean band;
    /** The hand window's size that would just hold the cards (core HandStrip), for HandWin's fit as it opens. */
    Dimension need;
    final Color DRAGON_BOX = new Color(0x5a2a22);
    /** One Dragon card: its face (or back when the screen may not show it), a gold edge when it can be played now, its "?". */
    void paintDragon(Graphics2D gr, Game g, Side s, Decision d, Dragon dc, Rectangle r, int visW, int visH) {
      boolean up = dragonUp(s);
      BufferedImage im = up ? CardFaces.image(dc) : CardFaces.dragonBack();
      gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(r.x + 2, r.y + 2, r.width, r.height, 6, 6);
      if (im != null) gr.drawImage(im, r.x, r.y, r.width, r.height, null);
      boolean hot = d != null && d.side == s && c.canAct(s) && (d.options.contains(dc.name()) || d.options.contains("DRAGON:" + dc.name()));
      if (hot) { gr.setColor(GOLD); gr.setStroke(new BasicStroke(2.5f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6); gr.setStroke(new BasicStroke(1f)); }
      if (up) dhelps.put(drects.size(), ccue.ui.CardHelp.paint(gr, r, visW, visH));
      drects.add(r); dcards.add(dc);
    }
    /** The hand lying across (band, row) or in its own window, at the places core HandStrip gives (Napoleonics' hand bar):
     *  the Command cards, then after a separator the Dragon cards as a second group at the same size; in the row the
     *  army's heading box (side, cards held, Dragon cards held) with the detach button in its corner, in the band the
     *  button at the strip's top left. A card offered and lifted rises by the strip's lift. */
    void paintStrip(Graphics2D gr, Game g, Side s, List<Card> h, List<Dragon> dh, Decision d, boolean playable, ccue.ui.HandStrip.Kind kind) {
      int n = h.size(), nd = dh.size();
      ccue.ui.HandStrip.Spec sp = new ccue.ui.HandStrip.Spec(kind, getWidth(), getHeight()).groups(n, nd);
      sp.cw0 = HandBar.CW; sp.ch0 = HandBar.CH;
      if (kind == ccue.ui.HandStrip.Kind.WINDOW) sp.handSize = entitledHand();   // Command cards across the window's full width, Dragon cards in rows under them (core v0.248.0)
      sp.button = kind != ccue.ui.HandStrip.Kind.WINDOW && handWin == null;
      strip = ccue.ui.HandStrip.layout(sp);
      int CW = strip.cw, CH = strip.ch; cw = CW; ch = CH;
      if (kind == ccue.ui.HandStrip.Kind.WINDOW) need = strip.need;
      Rectangle hd = strip.heading;
      if (hd != null) {   // the row's heading: whose hand, and what it holds
        gr.setColor(board.sideColor(s)); gr.fillRoundRect(hd.x, hd.y, hd.width, hd.height, 8, 8);
        gr.setColor(Color.WHITE);
        int mid = hd.y + hd.height / 2;
        gr.setFont(new Font("SansSerif", Font.BOLD, 11)); drawFitIn(gr, I18n.side(g, s), hd.x, hd.width, mid - 6);
        gr.setFont(new Font("SansSerif", Font.PLAIN, 10)); drawFitIn(gr, I18n.t("ui.panel.handCount", n), hd.x, hd.width, mid + 8);
        if (nd > 0) drawFitIn(gr, I18n.t("ui.panel.dragonHand", nd), hd.x, hd.width, mid + 21);
      }
      for (Point p : strip.separators) { gr.setColor(new Color(0xc0, 0x70, 0x60, 170)); gr.setStroke(new BasicStroke(2f)); gr.drawLine(p.x, p.y + 4, p.x, p.y + CH - 4); gr.setStroke(new BasicStroke(1f)); }
      for (int k = 0; k < n; k++) {
        Card cd = h.get(k); Rectangle at = strip.cards.get(k);
        Rectangle r = new Rectangle(at.x, at.y - (lifted(cd, k) ? strip.lift : 0), CW, CH);
        boolean hot = playable && d.cards.contains(cd);
        boolean up = faceUpAt(s, h, k);
        drawCard(gr, r, up ? CardFaces.image(cd) : CardFaces.back(), hot, lifted(cd, k));
        slotOf.add(-1); upOf.add(up);
        if (playable && !d.cards.contains(cd)) { gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
        rects.add(r); cards.add(cd); handIdx.add(k);
      }
      for (int k = 0; k < nd; k++) {
        int i = n + k;
        paintDragon(gr, g, s, d, dh.get(k), strip.cards.get(i), strip.visible(i), CH);
      }
      winR = strip.button;
      if (strip.button != null) ccue.ui.HandDock.paintButton(gr, strip.button);   // core's detach button where the strip puts it
    }
    Rectangle winR;
    /** Centred in x..x+w, the font made smaller (to 7 pt) until it fits. */
    void drawShrunk(Graphics2D gr, String t, int x, int w, int y) {
      Font f = gr.getFont();
      while (gr.getFontMetrics().stringWidth(t) > w - 4 && gr.getFont().getSize2D() > 7) gr.setFont(gr.getFont().deriveFont(gr.getFont().getSize2D() - 0.5f));
      if (gr.getFontMetrics().stringWidth(t) > w - 4) drawFitIn(gr, t, x, w, y); else gr.drawString(t, x + (w - gr.getFontMetrics().stringWidth(t)) / 2, y);
      gr.setFont(f);
    }
    void drawFitIn(Graphics2D gr, String t, int x, int w, int y) { wrapText(gr, t, x + 3, w - 6, y, true); }
    /** CDG Solo System: the side's Card Display, slots A-E (a second card offset), the slots the Fate Die allows marked
     *  in gold, face-down cards the player may turn ringed in gold; the Dragon cards face up beside it (the playsheet).
     *  Down the column, or across when the hand lies across. */
    void paintDisplay(Graphics2D gr, Game g, Side s, Decision d, boolean playable) {
      Solo so = g.solo;
      int W = getWidth(), H = getHeight();
      boolean across = W > H * 1.3;
      gr.setColor(board.sideColor(s)); gr.fillRoundRect(4, 6, across ? 120 : W - 8, 34, 8, 8);
      gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 11));
      drawShrunk(gr, I18n.side(g, s), 4, across ? 120 : W - 8, 21);
      gr.setFont(new Font("SansSerif", Font.PLAIN, 10));
      drawShrunk(gr, I18n.t("ui.panel.cdgCommand", so.level.get(s)), 4, across ? 120 : W - 8, 35);
      List<Dragon> dh = g.dragonHand(s); int nd = dh.size();
      // the slots' area, then the Dragon cards (face up, 3/4 size) beyond it
      int ax = across ? 130 : 4, ay = across ? 6 : 46;
      int aw = across ? W - ax - 4 : W - 8, ah = across ? H - 12 : H - ay - 6;
      int dch, dcw;
      if (across) { dch = Math.max(30, (ah - 16) * 3 / 4); dcw = dch * CW / CH; }
      else { dcw = Math.min(aw - 8, CW * 3 / 4); dch = dcw * CH / CW; }
      int dArea = nd == 0 ? 0 : across ? Math.min(aw / 3, dcw + (nd - 1) * Math.max(14, dcw / 2) + 12) : Math.min(ah / 3, 16 + dch + (nd - 1) * Math.max(10, dch / 3) + 8);
      if (across) aw -= dArea; else ah -= dArea;
      int slot = across ? aw / 5 : ah / 5;
      double sc = across ? Math.min((slot - 16) / (double) CW, (ah - 14) / (double) CH) : Math.min((slot - 16) / (double) CH, (aw - 22) / (double) CW);
      sc = Math.max(0.3, Math.min(sc, 2.5));
      int cw = (int) (CW * sc), ch = (int) (CH * sc);
      for (int i = 0; i < 5; i++) {
        int bx = across ? ax + i * slot : ax, by = across ? ay : ay + i * slot;
        boolean allowed = s == g.active() && so.allowed.contains(i) && d != null && d.kind == Kind.PLAY_CARD;
        gr.setFont(new Font("SansSerif", Font.BOLD, 11));
        gr.setColor(allowed ? GOLD : new Color(0xb8b2a0)); gr.drawString(String.valueOf(Solo.SLOTS.charAt(i)), bx + 2, by + 13);
        List<Solo.Slotted> sl = so.display.get(s).get(i);
        for (int j = 0; j < sl.size(); j++) {
          Solo.Slotted sc0 = sl.get(j);
          Rectangle r = new Rectangle(bx + 12 + j * 8, by + 2 + j * 10, cw, ch);
          boolean hot = playable && sc0.up && d.cards.contains(sc0.card);
          drawCard(gr, r, sc0.up ? CardFaces.image(sc0.card) : CardFaces.back(), hot, hot && sc0.card == selectedCard);
          if (playable && sc0.up && !hot) { gr.setColor(new Color(0, 0, 0, 110)); gr.fillRoundRect(r.x, r.y, cw, ch, 7, 7); }
          if (d != null && d.kind == Kind.SOLO_FLIP && d.side == s && !sc0.up) { gr.setColor(GOLD); gr.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 5, 4 }, 0)); gr.drawRoundRect(r.x, r.y, cw, ch, 7, 7); gr.setStroke(new BasicStroke(1f)); }
          rects.add(r); cards.add(sc0.card); handPos.add(rects.size() - 1); slotOf.add(i); upOf.add(sc0.up);
        }
      }
      if (nd > 0) {
        int dx = across ? ax + aw + 4 : 4, dy = across ? 6 : ay + ah + 4, dw = across ? dArea - 4 : W - 8, dhh = across ? H - 12 : dArea - 4;
        gr.setColor(new Color(0x5a2a22)); gr.fillRoundRect(dx, dy, dw, dhh, 8, 8);
        gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 10)); drawFitIn(gr, I18n.t("ui.panel.dragonHand", nd), dx, dw, dy + 11);
        int step = nd <= 1 ? 0 : across ? Math.max(10, Math.min(dcw + GAP, (dw - 8 - dcw) / (nd - 1))) : Math.max(10, Math.min(dch + GAP, (dhh - 20 - dch) / (nd - 1)));
        for (int k = 0; k < nd; k++) {
          Rectangle r = across ? new Rectangle(dx + 4 + k * step, dy + 14, dcw, dch) : new Rectangle((W - dcw) / 2, dy + 14 + k * step, dcw, dch);
          BufferedImage im = CardFaces.image(dh.get(k));
          gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(r.x + 2, r.y + 2, r.width, r.height, 6, 6);
          if (im != null) gr.drawImage(im, r.x, r.y, r.width, r.height, null);
          boolean hot = d != null && d.side == s && c.canAct(s) && (d.options.contains(dh.get(k).name()) || d.options.contains("DRAGON:" + dh.get(k).name()));
          if (hot) { gr.setColor(GOLD); gr.setStroke(new BasicStroke(2.5f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6); gr.setStroke(new BasicStroke(1f)); }
          boolean last = k == nd - 1 || step <= 0;
          dhelps.put(drects.size(), ccue.ui.CardHelp.paint(gr, r, across && !last ? step : r.width, !across && !last ? step : r.height));
          drects.add(r); dcards.add(dh.get(k));
        }
      }
    }
    void drawCard(Graphics2D gr, Rectangle r, BufferedImage im, boolean hot, boolean sel) {
      gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(r.x + 3, r.y + 3, r.width, r.height, 7, 7);
      if (im != null) gr.drawImage(im, r.x, r.y, r.width, r.height, null);
      if (hot) { gr.setColor(sel ? GOLD : new Color(255, 255, 255, 140)); gr.setStroke(new BasicStroke(sel ? 4f : 1.5f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
    }
    void drawFit(Graphics2D gr, String t, int y) {
      Font f = gr.getFont();
      int W = w();
      while (gr.getFontMetrics().stringWidth(t) > W - 12 && gr.getFont().getSize2D() > 7) gr.setFont(gr.getFont().deriveFont(gr.getFont().getSize2D() - 0.5f));
      gr.drawString(t, (W - gr.getFontMetrics().stringWidth(t)) / 2, y);
      gr.setFont(f);
    }
  }

  /**
   * Whether a card in a side's hand is shown face up here. A player sees only his own cards. In solo (both sides
   * played here) the side not deciding keeps its hand face down, except a First Strike it could play right now, unless
   * the "show both hands" option is on.
   */
  /** What a card is for the hand order (core HandOrder): a card for one section by its orders (an Advance card by its
   *  section, its orders equal to Command, so after that section's other cards), a Section card for more than one section, or a Tactic card
   *  (the symbol, Leadership and Tactic cards). */
  static ccue.engine.HandOrder.Card handCard(Card c) {
    String name = I18n.card(c);
    if (!c.section()) return ccue.engine.HandOrder.Card.tactic(name);
    Board.Flank f = c.namedFlank();
    if (f == null) return ccue.engine.HandOrder.Card.multi(name);
    ccue.engine.HandOrder.Section sec = f == Board.Flank.LEFT ? ccue.engine.HandOrder.Section.LEFT : f == Board.Flank.CENTER ? ccue.engine.HandOrder.Section.CENTER : ccue.engine.HandOrder.Section.RIGHT;
    return ccue.engine.HandOrder.Card.section(sec, c.group == Card.Group.ADVANCE ? 9 : c.orders(f), name);
  }
  /** Pass and play (Mark, 6 Dec 2026: "is pass and play supported - ie without accidentally revealing the other player's
   *  hand?" ... "best have that then"; core HandOver, as CCA): two people, both sides, this one screen. When the decision
   *  passes to the other side every window is covered until that side's player presses; only the hand of the side whose
   *  player pressed is shown face up. Off by default: solo sees no change. */
  ccue.ui.HandOver handOver;
  private int passPlaySeen = Integer.MAX_VALUE;
  ccue.ui.HandOver handOver() {
    if (handOver == null) {
      handOver = new ccue.ui.HandOver(new ccue.ui.HandOver.Host() {
        public boolean on() {
          Game g = c.game();
          return g != null && ViewOptions.on(ViewOptions.Opt.PASS_AND_PLAY) && c.isHotSeat() && !c.isObserver()
              && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM) && g.phase() != Game.Phase.OVER && isShowing();
        }
        public String deciding() {
          Game g = c.game(); if (g == null) return null;
          Decision d = g.decision();
          if (d != null && d.side != null) return d.side.name();
          return d == null && g.active() != null && g.historySize() == 0 ? g.active().name() : null;
        }
        public String sideName(String side) { Game g = c.game(); return g == null ? side : I18n.side(g, Side.valueOf(side)); }
        public Color sideColour(String side) { return board.sideColor(Side.valueOf(side)); }
        public boolean busy() { return board.busy(); }
        public void revealed(String side) { GamePanel.this.refresh(); repaintAll(); }
        public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
      });
      ViewOptions.addListener(() -> SwingUtilities.invokeLater(() -> { if (handOver != null) { handOver.refresh(); repaintAll(); } viewerCheck(); }));   // ticked or unticked mid-game
    }
    return handOver;
  }
  /** Is pass and play on now? */
  boolean passPlay() { return handOver().active(); }
  private void repaintAll() { repaint(); for (Window w : Window.getWindows()) if (w.isShowing()) w.repaint(); }

  /** Whether this screen shows the side's Dragon cards face up (rule book: "Keep the Dragon cards a secret from the opposing player"). */
  /** The side's Command cards whose faces this screen shows: the face-up cards of a CDG display, else the hand's cards by {@link #faceUp}. */
  List<Card> shownHand(Side s) {
    Game g = c.game(); List<Card> out = new ArrayList<>(); if (g == null) return out;
    if (g.solo != null && g.solo.mode == Solo.Mode.CDG && g.solo.display.get(s) != null) {   // CDG: the display's face-up cards lie open on the table
      for (List<Solo.Slotted> slot : g.solo.display.get(s)) for (Solo.Slotted x : slot) if (x.up) out.add(x.card);
      return out;
    }
    List<Card> h = g.hand(s); for (int k = 0; k < h.size(); k++) if (faceUpAt(s, h, k)) out.add(h.get(k));
    return out;
  }
  boolean dragonUp(Side s) { return c.canAct(s) && !(c.canAct(Side.TOP) && c.canAct(Side.BOTTOM) && !faceUp(s, null)); }

  /** {@link #faceUp} for the card at place k of hand h: under Power of Three only one copy is the card the side kept, so a
   *  second copy of it drawn since stays unseen like any other draw. */
  boolean faceUpAt(Side s, List<Card> h, int k) {
    Card cd = h.get(k); Game g = c.game();
    boolean second = g != null && g.solo != null && g.solo.mode == Solo.Mode.PO3 && cd == g.solo.kept.get(s) && h.subList(0, k).contains(cd);
    return faceUp(s, cd, !second);
  }
  boolean faceUp(Side s, Card cd) { return faceUp(s, cd, true); }
  private boolean faceUp(Side s, Card cd, boolean keptCopy) {
    Game g = c.game(); if (g == null || !c.canAct(s) || !c.canSeeHand(s)) return false;   // team play: the Overall Commander's hand is his alone
    if (passPlay()) return handOver().mayShow(s.name());   // pass and play: the side whose player pressed sees its hand, nobody else any
    if (!(c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))) return true;   // not solo: your own hand
    if (ViewOptions.on(ViewOptions.Opt.SOLO_SHOW_HANDS)) return true;
    Decision d = g.decision();
    if (g.solo != null && g.solo.mode == Solo.Mode.PO3 && cd != null && !Boolean.TRUE.equals(g.solo.seen.get(s)) && (!keptCopy || g.solo.kept.get(s) != cd))   // Power of Three: cards drawn stay unseen until the side's turn
      // asked for a First Strike: an unseen copy shows so it can be played, unless the card kept is a First Strike
      // itself (that one answers; a second copy drawn since stays unseen, as core ManifestPrivacy requires)
      return cd == Card.FIRST_STRIKE && g.solo.kept.get(s) != Card.FIRST_STRIKE && d != null && d.side == s && d.kind == Kind.RESPOND && d.options.contains("FIRST_STRIKE");
    if (g.solo != null && g.solo.mode == Solo.Mode.CDG && cd == null) return true;   // CDG: Dragon cards lie face up beside the display
    if (d != null && d.side == s && d.kind != Kind.RESPOND) return true;
    if (g.active() == s && (d == null || d.side == null || d.side == s)) return true;
    return cd == Card.FIRST_STRIKE && d != null && d.side == s && d.options.contains("FIRST_STRIKE");
  }

  // ------------------------------------------------------------------ card table

  /** The card table: the card in play, large, with the I Am Spartacus / Rally dice over its foot; beside it the Command
   *  and Dragon decks and discards as piles with counts, and the Honor & Fortune pool as its token and a number (Mark,
   *  31 Dec 2026: "do we need all that space?"). As tall as the card in play and its line beneath, no more. */
  final class CardTable extends JComponent {
    static final int H = 24 + ccue.ui.CardSizes.IN_PLAY_W * HandBar.CH / HandBar.CW + 24;
    /** Drawn smaller in the hand band (its layout is in these units; the mouse is scaled back). */
    double k = 1;
    int lw() { return (int) Math.round(getWidth() / k); }
    int lh() { return (int) Math.round(getHeight() / k); }
    Point at(MouseEvent e) { return new Point((int) (e.getX() / k), (int) (e.getY() / k)); }
    final Rectangle play = new Rectangle(12, 24, ccue.ui.CardSizes.IN_PLAY_W, ccue.ui.CardSizes.inPlayH(HandBar.CW, HandBar.CH));
    final int px = 140, mw = 36, mh = 53;
    Rectangle deckR() { return new Rectangle(px, 26, mw, mh); }
    Rectangle discR() { return new Rectangle(px + mw + 8, 26, mw, mh); }
    static final int DY = 110;   // the Dragon piles' top
    Rectangle dDeckR() { return new Rectangle(px, DY, mw, mh); }
    Rectangle dDiscR() { return new Rectangle(px + mw + 8, DY, mw, mh); }
    Rectangle poolR() { return new Rectangle(px, DY + mh + 16, 52, 20); }
    CardTable() {
      setPreferredSize(new Dimension(EAST_W, H));
      setToolTipText("");
      MouseAdapter zoom = new MouseAdapter() {
        @Override public void mouseMoved(MouseEvent e) {
          Game g = c.game(); if (g == null) return;
          Card cd = null;
          if (play.contains(at(e))) { if (ccue.ui.CardZoom.enlarge(play.width)) cd = g.played(); }
          else if (discR().contains(at(e)) && !g.discardPile().isEmpty() && ccue.ui.CardZoom.enlarge(discR().width)) cd = g.discardPile().get(g.discardPile().size() - 1);
          if (cd == null) { Magnifier.hide(); return; }
          BufferedImage im = CardFaces.image(cd); if (im == null) return;
          Point p = new Point(0, 0); SwingUtilities.convertPointToScreen(p, CardTable.this);
          Magnifier.show(CardTable.this, "table" + cd, Magnifier.card(im, 280), new Point(p.x - 310, p.y));
        }
        @Override public void mouseExited(MouseEvent e) { Magnifier.hide(); }
      };
      addMouseMotionListener(zoom); addMouseListener(zoom);
      setLayout(null); add(manifestButton);   // the card manifest's small button, at a fixed place over the table (core v0.214.0)
    }
    /** The card manifest button (Mark, 31 Dec 2026: "a small button within the played cards/decks area"): under the Dragon
     *  discards, beside the Honor & Fortune pool. */
    final JComponent manifestButton = CardManifest.button(MB, () -> classicManifest());
    static final int MB = 24;
    @Override public void doLayout() { manifestButton.setBounds((int) Math.round((lw() - 10 - MB) * k), (int) Math.round((DY + mh + 14) * k), (int) Math.round(MB * k), (int) Math.round(MB * k)); }
    @Override public String getToolTipText(MouseEvent e) {
      Game g = c.game(); if (g == null) return null;
      if (deckR().contains(e.getPoint())) return I18n.t("ui.panel.deck", g.deckSize());
      if (discR().contains(e.getPoint())) return I18n.t("ui.panel.discards", g.discardSize());
      if (dDeckR().contains(e.getPoint()) || dDiscR().contains(e.getPoint())) return I18n.t("ui.panel.dragonDeck", g.dragonDeckSize(), g.dragonDiscardPile().size());
      if (poolR().contains(e.getPoint())) return I18n.t("ui.panel.pool", g.pool());
      if (diceArea().contains(e.getPoint()) && !g.cardDice().isEmpty()) return I18n.t("ui.panel.cardDiceTip");
      return I18n.t("ui.panel.tableTip", g.pool(), g.dragonDeckSize(), g.dragonDiscardPile().size());
    }
    Rectangle diceArea() { return new Rectangle(play.x, play.y + play.height - 76, play.width, 76); }   // over the card in play's foot
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D gr = (Graphics2D) g0.create();
      if (k != 1) { gr.setColor(DARK); gr.fillRect(0, 0, getWidth(), getHeight()); gr.scale(k, k); }
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setColor(new Color(0x5a2a22)); gr.fillRoundRect(4, 4, lw() - 8, lh() - 8, 14, 14);
      gr.setColor(new Color(0x8c7a52)); gr.setStroke(new BasicStroke(2f)); gr.drawRoundRect(4, 4, lw() - 8, lh() - 8, 14, 14);
      Game g = c.game(); if (g == null) { gr.dispose(); return; }
      gr.setColor(Color.WHITE);
      label(gr, I18n.t("ui.panel.inPlay"), play.x, 18, play.width);
      Card p = g.played();
      if (p != null) {
        BufferedImage im = CardFaces.image(p);
        if (im != null) gr.drawImage(im, play.x, play.y, play.width, play.height, null);
        gr.setColor(board.sideColor(g.active())); gr.fillRect(play.x + play.width + 2, play.y, 5, play.height);
        Card eff = g.effectiveCard();
        if (eff != null && eff != p) { gr.setColor(GOLD); label(gr, "= " + I18n.card(eff), play.x, play.y + play.height + 14, play.width + 8); }
      } else { gr.setColor(new Color(255, 255, 255, 60)); gr.drawRoundRect(play.x, play.y, play.width, play.height, 10, 10); }
      gr.setColor(Color.WHITE);
      label(gr, I18n.t("ui.panel.commandCards"), px, 18, lw() - px - 8);
      List<Card> disc = g.discardPile();
      pile(gr, deckR(), CardFaces.back(), g.deckSize(), true);
      pile(gr, discR(), disc.isEmpty() ? null : CardFaces.image(disc.get(disc.size() - 1)), g.discardSize(), false);
      // the Dragon cards: deck and discards as piles; a Dragon card played this turn lies on the discards, edged in its side's colour
      gr.setColor(Color.WHITE);
      label(gr, I18n.t("ui.classic.mfDragon"), px, DY - 6, lw() - px - 8);
      List<Dragon> ddisc = g.dragonDiscardPile();
      pile(gr, dDeckR(), CardFaces.dragonBack(), g.dragonDeckSize(), true);
      pile(gr, dDiscR(), ddisc.isEmpty() ? null : CardFaces.image(ddisc.get(ddisc.size() - 1)), ddisc.size(), false);
      int off = 0;
      for (Side sd : Side.values()) {
        Dragon dp = g.dragonPlayed(sd);
        if (dp == null) continue;
        Rectangle r = dDiscR(); r.translate(-off, -off); off += 6;
        BufferedImage im = CardFaces.image(dp);
        if (im != null) gr.drawImage(im, r.x, r.y, r.width, r.height, null);
        gr.setColor(board.sideColor(sd)); gr.setStroke(new BasicStroke(3f)); gr.drawRect(r.x, r.y, r.width, r.height);
      }
      if (off > 0) badge(gr, dDiscR(), ddisc.size());   // the discards' count stays readable over a card in play
      // the common Honor & Fortune pool: its token and the number
      Rectangle pr = poolR();
      BufferedImage hf = Art.get("hf3d.png");
      if (hf != null) gr.drawImage(hf, pr.x, pr.y + 1, 18, 18, null);
      gr.setFont(new Font("SansSerif", Font.BOLD, 14)); gr.setColor(Color.WHITE);
      gr.drawString(String.valueOf(g.pool()), pr.x + 23, pr.y + 16);
      // I Am Spartacus and Rally: the dice rolled, those used dimmed
      List<Face> cd = g.cardDice();
      if (!cd.isEmpty()) {
        Rectangle a = diceArea();
        gr.setColor(new Color(0, 0, 0, 170)); gr.fillRoundRect(a.x, a.y, a.width, a.height, 8, 8);
        gr.setColor(Color.WHITE); label(gr, I18n.t("ui.panel.cardDice"), a.x + 4, a.y + 12, a.width - 8);
        int[] left = g.symbolsLeft(); int[] seen = new int[4];
        int dz = Math.min(26, (a.width - 8) / 4 - 3), col = 0, row = 0;
        for (Face f : cd) {
          int x = a.x + 4 + col * (dz + 3), y = a.y + 17 + row * (dz + 3);
          BufferedImage im = BoardCanvas.face(f);
          if (im != null) gr.drawImage(im, x, y, dz, dz, null);
          int k = f.symbol() != null ? f.symbol().ordinal() : f == Face.FLAG ? 3 : -1;
          boolean used = k < 0 || left == null || seen[k] >= left[k];
          if (k >= 0) seen[k]++;
          if (used) { gr.setColor(new Color(0, 0, 0, 140)); gr.fillRoundRect(x, y, dz, dz, 5, 5); }
          if (++col == 4) { col = 0; row++; }
        }
      }
      gr.dispose();
    }
    /** A small card (or an empty outline) with its count in a badge. */
    void pile(Graphics2D gr, Rectangle r, BufferedImage im, int n, boolean stack) {
      if (im != null) {
        if (stack) for (int i = Math.min(3, n / 15); i > 0; i--) gr.drawImage(im, r.x + i * 2, r.y - i * 2, r.width, r.height, null);
        gr.drawImage(im, r.x, r.y, r.width, r.height, null);
      } else { gr.setColor(new Color(255, 255, 255, 60)); gr.setStroke(new BasicStroke(1f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6); }
      badge(gr, r, n);
    }
    /** A pile's count in its badge at the foot. */
    void badge(Graphics2D gr, Rectangle r, int n) {
      String t = String.valueOf(n);
      gr.setFont(new Font("SansSerif", Font.BOLD, 11));
      int tw = gr.getFontMetrics().stringWidth(t) + 8;
      int bx = r.x + (r.width - tw) / 2, by = r.y + r.height - 6;
      gr.setColor(new Color(0, 0, 0, 200)); gr.fillRoundRect(bx, by, tw, 16, 8, 8);
      gr.setColor(Color.WHITE); gr.drawString(t, bx + 4, by + 12);
    }
    /** Text that fits its width: smaller type, then wrapped (core TextFit: wrap, never truncate). */
    void label(Graphics2D gr, String t, int x, int y, int w) {
      Font f = new Font("SansSerif", Font.BOLD, 10); gr.setFont(f);
      while (gr.getFontMetrics().stringWidth(t) > w && gr.getFont().getSize2D() > 8) gr.setFont(gr.getFont().deriveFont(gr.getFont().getSize2D() - 0.5f));
      wrapText(gr, t, x, w, y, false);
    }
  }
}

