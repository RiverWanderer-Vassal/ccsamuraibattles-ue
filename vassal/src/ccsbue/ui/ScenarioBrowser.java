// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.ui.Magnifier;
import ccue.engine.Fair;
import ccsbue.engine.*;
import ccue.engine.Side;
import ccue.ui.BrowserLook;
import ccue.ui.BrowserLook.*;
import ccue.ui.ScenarioGroups;
import static ccue.ui.BrowserLook.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.tree.*;

/**
 * Scenario browser, in the CCN UE / CCA UE look (core standard "The scenario browser"; core BrowserLook, ScenarioGroups
 * and RuleIndex, v0.58.0): a header; down the left the search, filters (format, grouping, length, special rule type,
 * community, not ready) and the list, grouped by game box / designer (GMT's boxes in order, community scenarios under
 * their designer ✎), armies or year, every section closed at the start of a session; in the middle the scenario's
 * heading, battlefield and details; down the right "your game" (players, where, options) with Start at its foot.
 * Scenarios whose special rules are not all enforced yet are listed (on request) and marked, and cannot be started.
 */
public final class ScenarioBrowser extends JPanel {
  /** Side choices. The values are protocol strings (compared and saved by the host): display them with {@link #sideText}. */
  public static final String TOP = "Top", BOTTOM = "Bottom", SOLO = "Solo", OBSERVER = "Observer", RANDOM = "Random";
  /** A side choice in the UI language, with the army of the scenario if one is given. */
  public static String sideText(String sd, Scenario s) {
    if (sd != null && (sd.startsWith(TOP + " ") || sd.startsWith(BOTTOM + " "))) {   // a Field General's seat (Epic team play)
      String base = sd.substring(0, sd.indexOf(' '));
      return sideText(base, s) + " — " + I18n.t("ui.seat." + seatOf(sd));
    }
    // just the army's name (Mark, 16 Nov 2026); "Top:" / "Bottom:" only when both armies have the same name
    boolean same = s != null && army(s, Side.TOP).equals(army(s, Side.BOTTOM));
    if (TOP.equals(sd)) return s == null ? I18n.t("ui.browser.side.top") : same ? I18n.t("ui.browser.side.topArmy", army(s, Side.TOP)) : army(s, Side.TOP);
    if (BOTTOM.equals(sd)) return s == null ? I18n.t("ui.browser.side.bottom") : same ? I18n.t("ui.browser.side.bottomArmy", army(s, Side.BOTTOM)) : army(s, Side.BOTTOM);
    if (SOLO.equals(sd)) return I18n.t("ui.browser.side.solo");
    if (OBSERVER.equals(sd)) return I18n.t("ui.browser.side.observer");
    if (RANDOM.equals(sd)) return I18n.t("ui.browser.side.random");
    return sd;
  }
  /** Team play: the seat suffixes of the roster sides ("Top Left"...) and the position letters (Seats). */
  public static final String[] SEAT_SUFFIX = { "", " Left", " Center", " Right", " Left+Right" };
  public static final String SEAT_POS = "OLCRF";
  /** The position letter of a side choice ("Top" -> O, "Top Left" -> L, "Bottom Left+Right" -> F). */
  public static char seatOf(String choice) {
    if (choice == null) return 'O';
    for (int i = SEAT_SUFFIX.length - 1; i > 0; i--) if (choice.endsWith(SEAT_SUFFIX[i])) return SEAT_POS.charAt(i);
    return 'O';
  }
  /** The side choice for a side and a position. */
  public static String seatChoice(String base, char pos) { int i = SEAT_POS.indexOf(pos); return base + SEAT_SUFFIX[Math.max(0, i)]; }
  /** The base side of a choice ("Top Left" -> "Top"). */
  public static String baseOf(String choice) { return choice == null ? null : choice.startsWith(TOP) ? TOP : choice.startsWith(BOTTOM) ? BOTTOM : choice; }
  public static String army(Scenario s, Side sd) { String raw = s.sideName.get(sd); return raw == null ? "" : I18n.text().rawOr("army." + raw, raw); }
  static String name(Scenario s) { return I18n.text().scenarioPart(s, "name"); }
  static String date(Scenario s) { return I18n.text().scenarioPart(s, "date"); }
  final List<Scenario> all = new ArrayList<>();
  final JTree tree = new JTree() {
    @Override public void updateUI() { super.updateUI(); ccue.ui.Twisty.on(this, BROWN); }   // the triangles survive a look-and-feel change
  };
  /** GMT's boxes in order (CCSB: the base game only so far). */
  static final ScenarioGroups GROUPS = new ScenarioGroups("Base Game");
  final JTextField search = new JTextField();
  /** Group by: box, armies, year, and "🏆 Tournament" while the module knows any tournament (core v0.164.0: tournaments
   *  only under that grouping, never mixed into the others; Mark 30 Dec 2026). */
  final JComboBox<String> groupBy = new JComboBox<>(groupChoices());
  static String[] groupChoices() {
    List<String> c = new ArrayList<>(Arrays.asList(I18n.t("ui.browser.by.collection"), I18n.t("ui.browser.by.army"), I18n.t("ui.browser.by.year")));
    if (!Edition.GUEST && !Tournaments.schedules().isEmpty()) c.add(ccue.ui.TournamentBar.groupChoice(I18n.t("ui.browser.by.tournament")));
    return c.toArray(new String[0]);
  }
  /** Filters (as CCN UE 0.1.58): battlefield format and game length by the banners needed to win. */
  final JComboBox<String> formatFilter = new JComboBox<>(new String[] { I18n.t("ui.browser.fmt.all"), I18n.t("ui.browser.fmt.standard"), I18n.t("ui.browser.fmt.epic") });
  final JComboBox<String> lengthFilter = new JComboBox<>(new String[] { I18n.t("ui.browser.len.all"), I18n.t("ui.browser.len.45"), I18n.t("ui.browser.len.90"), I18n.t("ui.browser.len.120"), I18n.t("ui.browser.len.180") });
  static int format(Scenario s) { return s.cols >= 20 ? 2 : 1; }
  /** Length band: 1 under 6 banners (about 45 min), 2 six to eight (90), 3 nine to twelve (2 hours), 4 thirteen or more (3 hours). */
  static int length(Scenario s) { return s.banners < 6 ? 1 : s.banners <= 8 ? 2 : s.banners <= 12 ? 3 : 4; }
  final List<Segment> formatSegments = new ArrayList<>();
  final JCheckBox notReadyToo = new JCheckBox(I18n.t("ui.browser.notReadyToo"), false);
  final JCheckBox communityToo = new JCheckBox(I18n.t("ui.browser.communityToo"), true);
  /** The special rule type filter: "" any, "cat:victory" a category, else one type (RuleTypes). */
  String ruleFilter = "";
  final Flat ruleButton = new Flat("");
  final JButton online = new Flat(I18n.t("ui.notes.online"));
  final FitImage preview = new FitImage();
  final JEditorPane details = new JEditorPane("text/html", "");
  final JLabel heading = new JLabel();
  /** The sections the player opened this session (closed at its start), and the filters and scenario last left. */
  static final Set<String> openSections = new HashSet<>();
  static String sessionSearch = "", sessionRule = "", sessionCode;
  static int sessionFormat, sessionGroup, sessionLength;
  static boolean sessionCommunity = true, sessionNotReady, sessionKept;
  boolean rebuilding;
  final JPanel boxPanel = new JPanel(new BorderLayout(0, 4));
  final JLabel count = new JLabel();

  /** The battlefield preview: the whole map fitted to the pane; the mouse wheel zooms, dragging pans, ⤢ fits it again. */
  static final class FitImage extends JComponent {
    BufferedImage im; double zoom = 1, cx = 0.5, cy = 0.5;
    Point drag;
    FitImage() {
      setLayout(null);
      setToolTipText(I18n.t("ui.browser.previewTip"));
      addMouseWheelListener(e -> {
        if (im == null) return;
        double[] m = toMap(e.getX(), e.getY());
        double nz = Math.max(1, Math.min(6, zoom * Math.pow(1.15, -e.getPreciseWheelRotation())));
        double s1 = scale() * nz / zoom;
        cx = m[0] - (e.getX() - getWidth() / 2.0) / (s1 * im.getWidth());
        cy = m[1] - (e.getY() - getHeight() / 2.0) / (s1 * im.getHeight());
        zoom = nz; clamp(); repaint();
      });
      java.awt.event.MouseAdapter ma = new java.awt.event.MouseAdapter() {
        @Override public void mousePressed(java.awt.event.MouseEvent e) { drag = e.getPoint(); hoverTimer.stop(); Magnifier.hide(); }
        @Override public void mouseMoved(java.awt.event.MouseEvent e) { lastMouse = e.getPoint(); probeAt(e.getPoint()); }
        @Override public void mouseExited(java.awt.event.MouseEvent e) { hoverHex = null; hoverTimer.stop(); Magnifier.hide(); }
        @Override public void mouseDragged(java.awt.event.MouseEvent e) {
          if (im == null || drag == null) return;
          double s = scale();
          cx -= (e.getX() - drag.x) / (s * im.getWidth()); cy -= (e.getY() - drag.y) / (s * im.getHeight());
          drag = e.getPoint(); clamp(); repaint();
        }
        @Override public void mouseClicked(java.awt.event.MouseEvent e) {
          if (fitButton().contains(e.getPoint()) || e.getClickCount() == 2) { fit(); return; }
          if (!onButton(e.getPoint()) && e.getClickCount() == 1) { lastMouse = e.getPoint(); hoverHex = null; probeAt(e.getPoint()); hoverTimer.stop(); showCard(); }   // a click shows the card at once
          if (zoomButton(true).contains(e.getPoint())) step(1.4);
          else if (zoomButton(false).contains(e.getPoint())) step(1 / 1.4);
        }
      };
      addMouseListener(ma); addMouseMotionListener(ma);
    }
    /** The battlefield as laid out in the picture, for the hover card of what lies under the pointer (null: none). */
    BoardCanvas probe; Board.Hex hoverHex; Point lastMouse;
    final javax.swing.Timer hoverTimer = new javax.swing.Timer(450, e -> showCard());
    { hoverTimer.setRepeats(false); }
    /** The point of the picture under a point of the pane. */
    Point toImage(int mx, int my) {
      double s = scale(); double w = im.getWidth() * s, h = im.getHeight() * s;
      double x = getWidth() / 2.0 - cx * w, y = getHeight() / 2.0 - cy * h;
      return new Point((int) Math.round((mx - x) / s), (int) Math.round((my - y) / s));
    }
    boolean onButton(Point p) { return zoomButton(true).contains(p) || zoomButton(false).contains(p) || fitButton().contains(p); }
    void probeAt(Point p) {
      Board.Hex h = probe == null || im == null || onButton(p) ? null : probe.previewHexAt(toImage(p.x, p.y));
      if (!Objects.equals(h, hoverHex)) { hoverHex = h; Magnifier.hide(); if (h != null) hoverTimer.restart(); else hoverTimer.stop(); }
    }
    void showCard() {
      if (hoverHex == null || probe == null || lastMouse == null || !isShowing() || !ViewOptions.on(ViewOptions.Opt.TOOLTIPS)) return;
      JComponent card = probe.previewCard(hoverHex); if (card == null) return;
      Point sp = new Point(lastMouse); SwingUtilities.convertPointToScreen(sp, this);
      Magnifier.show(this, "preview" + hoverHex, card, new Point(sp.x + 22, sp.y + 22));
    }
    @Override public String getToolTipText(java.awt.event.MouseEvent e) { return hoverHex == null ? I18n.t("ui.browser.previewTip") : null; }
    void setImage(BufferedImage i) { im = i; hoverHex = null; Magnifier.hide(); fit(); java.awt.Container c = SwingUtilities.getAncestorOfClass(JSplitPane.class, this); if (c != null) ccue.ui.BrowserMapFit.fit((JSplitPane) c); }
    /** The same map changed (a map button): the zoom and the place kept. */
    void replaceImage(BufferedImage i) { boolean was = im != null; im = i; if (!was) fit(); else { clamp(); repaint(); } }
    /** The map's switches under its zoom buttons (core MapButtons). */
    ccue.ui.MapButtons buttons;
    void setButtons(ccue.ui.MapButtons b) { if (buttons != null) remove(buttons); buttons = b; if (b != null) add(b); revalidate(); repaint(); }
    @Override public void doLayout() { if (buttons != null) buttons.setBounds(getWidth() - 34, 100, ccue.ui.MapButtons.W + 1, buttons.height()); }
    void fit() { zoom = 1; cx = 0.5; cy = 0.5; repaint(); }
    void step(double f) { zoom = Math.max(1, Math.min(6, zoom * f)); clamp(); repaint(); }
    double scale() { return Math.min((getWidth() - 2.0) / im.getWidth(), (getHeight() - 2.0) / im.getHeight()) * zoom; }
    double[] toMap(int x, int y) { double s = scale(); return new double[] { cx + (x - getWidth() / 2.0) / (s * im.getWidth()), cy + (y - getHeight() / 2.0) / (s * im.getHeight()) }; }
    void clamp() {
      if (im == null) return;
      double s = scale(), hw = getWidth() / 2.0 / (s * im.getWidth()), hh = getHeight() / 2.0 / (s * im.getHeight());
      cx = hw >= 0.5 ? 0.5 : Math.max(hw, Math.min(1 - hw, cx));
      cy = hh >= 0.5 ? 0.5 : Math.max(hh, Math.min(1 - hh, cy));
    }
    Rectangle zoomButton(boolean in) { return new Rectangle(getWidth() - 34, in ? 6 : 36, 28, 26); }
    Rectangle fitButton() { return new Rectangle(getWidth() - 34, 66, 28, 26); }
    @Override public Dimension getMinimumSize() { return new Dimension(200, 120); }
    @Override public Dimension getPreferredSize() { return new Dimension(640, 440); }
    @Override protected void paintComponent(Graphics g0) {
      if (im == null) return;
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      clamp();
      double s = scale();
      int w = (int) (im.getWidth() * s), h = (int) (im.getHeight() * s);
      int x = (int) Math.round(getWidth() / 2.0 - cx * w), y = (int) Math.round(getHeight() / 2.0 - cy * h);
      g.setClip(0, 0, getWidth(), getHeight());
      g.drawImage(im, x, y, w, h, null);
      g.setColor(new Color(0x8c7a52)); g.drawRect(x, y, w - 1, h - 1);
      String[] t = { "+", "−", "⤢" }; Rectangle[] r = { zoomButton(true), zoomButton(false), fitButton() };
      g.setFont(new Font("SansSerif", Font.BOLD, 15));
      for (int k = 0; k < 3; k++) {
        g.setColor(new Color(255, 255, 255, 215)); g.fillRoundRect(r[k].x, r[k].y, r[k].width, r[k].height, 7, 7);
        g.setColor(new Color(0x8c7a52)); g.drawRoundRect(r[k].x, r[k].y, r[k].width, r[k].height, 7, 7);
        g.setColor(new Color(0x2b2b2b)); FontMetrics fm = g.getFontMetrics();
        g.drawString(t[k], r[k].x + (r[k].width - fm.stringWidth(t[k])) / 2, r[k].y + 19);
      }
      g.dispose();
    }
  }

  final ButtonGroup sideGroup = new ButtonGroup();
  final Map<String, JRadioButton> sideButtons = new LinkedHashMap<>();
  /** Join an open game… and Open a file… beside Start (set by the module before the browser is built; null: none). */
  public static Runnable onJoin, onOpen;
  final JButton start = new Flat(I18n.t("ui.browser.start"), INK, CREAM);
  /** Secure dice from the UE dice service (email and offline play; needs internet). */
  final JCheckBox secureDice = new JCheckBox(I18n.t("ui.browser.secureDice"), false);
  /** Touch move (core PlayFlow, v0.143.0; standard "Touch move"): nothing can be taken back, Command card play included. */
  final JCheckBox touchMove = new JCheckBox(I18n.t("ui.browser.touchMove"), false);
  /** Confirmed rolls (core standards "confirmRolls.option", as Medieval): every roll waits for its Roll, and the other side sees it coming. */
  final JCheckBox confirmRolls = new JCheckBox(I18n.t("ui.browser.confirmRolls"), false);
  /** Hidden hands (cc-ue-core docs/fair-play.md rule 13; as CCN UE, CCA UE and Neptune UE): with the service's dice, the
   *  service deals the Command cards, so neither computer holds the other's hand. On by default when offered; untick for
   *  a casual game. Offered once the module switches it on (the host sets this: HiddenPlay.OFFERED). */
  public static boolean hiddenHandsOffered;
  final JCheckBox hiddenHands = new JCheckBox(I18n.t("ui.browser.hiddenHands"), true);
  /** Offered since core v0.2.0: the module uses core's Fair Play client (ccue.vassal.DiceService), which matches the
   *  live service (hidden from 0.1.4 until then; Mark, 4 and 6 Nov 2026). */
  static final boolean SERVICE_DICE_OFFERED = true;
  /** Solo card system: open hands (hot-seat), the CDG Solo System, or Power of Three; with First Strike? fog of war. */
  final JComboBox<String> soloSystem = new JComboBox<>(new String[] { I18n.t("ui.browser.solo.open"), I18n.t("ui.browser.solo.cdg"), I18n.t("ui.browser.solo.po3") });
  final JCheckBox fsFog = new JCheckBox(I18n.t("ui.browser.solo.fog"), false);   // (CCA's First Strike? fog of war: not offered in CCSB)
  final JLabel soloLabel = new JLabel(I18n.t("ui.browser.solo.label"));
  static final String[] SOLO_SYSTEMS = { "OPEN", "CDG", "PO3" };
  /** Epic team play: players (2, 4, 6, 8) and the seat taken at the chosen army's table. */
  final JComboBox<String> players = new JComboBox<>(new String[] { "2", "4", "6", "8" });
  final JComboBox<String> seat = new JComboBox<>();
  final JCheckBox historical = new JCheckBox(I18n.t("ui.browser.historical"), false);
  /** The scenario's optional rules (its "optional:" keys), offered when it has any. */
  final JCheckBox optionalRules = new JCheckBox(I18n.t("ui.browser.optionalRules"), false);
  /** #32: Play in Manual (not with secure dice: a competitive game). */
  final JCheckBox playManual = new JCheckBox(I18n.t("ui.browser.playManual"), false);
  /** Opponent: a person, or a computer player at one of its levels (shown only when a computer player is here: core
   *  v0.7.0 computer seat). For a two-player game in which you play one side. */
  final JComboBox<String> opponent = new JComboBox<>();
  final List<String> opponentLevels = new ArrayList<>();
  String moduleVersion = "";
  /** Where (ccnapoleonics-ue #352, Mark 14 Nov 2026): Here (solo, hot-seat or against the computer), Online (hosted in
   *  one step: connected, a room made, and waiting for players) or By email (set up and the first turn saved to send). */
  /** Not an engine option: the module takes it out of the start and switches this player's armies to Manual (#32). */
  public static final String PLAY_MANUAL = "PLAY_MANUAL";
  public static final String HERE = "HERE", ONLINE = "ONLINE", EMAIL = "EMAIL";
  final ButtonGroup whereGroup = new ButtonGroup();
  final Map<String, JRadioButton> whereButtons = new LinkedHashMap<>();
  public String where() { for (Map.Entry<String, JRadioButton> e : whereButtons.entrySet()) if (e.getValue().isSelected() && e.getValue().isEnabled()) return e.getKey(); return HERE; }
  private boolean sideChosen() {
    JRadioButton top = sideButtons.get(TOP), bottom = sideButtons.get(BOTTOM);
    JRadioButton rnd = sideButtons.get(RANDOM);
    return (top != null && top.isSelected()) || (bottom != null && bottom.isSelected()) || (rnd != null && rnd.isSelected());
  }
  private boolean wasSide;
  /** Where follows the players (standards, "The same option, the same words"; "Starting a game online"): solo and
   *  computer games are played Here only; against a person, Here is named Pass and play, and Online is the default as
   *  soon as a side is chosen. */
  private void whereEnable() {
    boolean side = sideChosen(), person = side && (opponent.getSelectedIndex() <= 0 || opponentLevels.isEmpty());
    for (String w : new String[] { ONLINE, EMAIL }) { JRadioButton b = whereButtons.get(w); if (b != null) b.setEnabled(person); }
    JRadioButton here = whereButtons.get(HERE);
    here.setText(I18n.t(person ? "ui.browser.where.PASS" : "ui.browser.where.HERE"));
    here.setToolTipText("<html><body style='width:380px'>" + I18n.t(person ? "ui.browser.where.PASS.tip" : "ui.browser.where.HERE.tip") + "</body></html>");
    if (side && !wasSide && person && whereButtons.get(ONLINE).isEnabled()) whereButtons.get(ONLINE).setSelected(true);   // a side chosen: online by default
    wasSide = side;
    if (!whereButtons.get(where()).isSelected()) here.setSelected(true);
    opponentEnable();
    start.setText(I18n.t(HERE.equals(where()) ? "ui.browser.start" : "ui.browser.start." + where()));
  }
  private void opponentEnable() {
    opponent.setEnabled(!opponentLevels.isEmpty() && sideChosen() && playerCount() == 2 && HERE.equals(where()));
  }
  private void optionalEnable() {
    boolean any = false;   // CCA's optional rules: none in CCSB
    optionalRules.setEnabled(any);
    StringBuilder t = new StringBuilder();
    if (any) for (String r : selected.specialRules) if (r.toLowerCase(java.util.Locale.ROOT).startsWith("optional")) t.append("<li>").append(BattleNotes.esc(r)).append("</li>");
    optionalRules.setToolTipText("<html><body style='width:380px'>" + I18n.t(any ? "ui.browser.optionalRulesTip" : "ui.browser.optionalRulesNone") + (t.length() > 0 ? "<ul>" + t + "</ul>" : "") + "</body></html>");
  }
  int playerCount() { return players.isEnabled() ? Integer.parseInt((String) players.getSelectedItem()) : 2; }
  private void seatsEnable() {
    boolean epic = selected != null && selected.cols >= 20;
    players.setEnabled(epic);
    String keep = seat.getSelectedItem() == null ? null : seat.getSelectedItem().toString();
    seat.removeAllItems();
    int n = playerCount();
    for (char p : Seats.positions(n).toCharArray()) seat.addItem(I18n.t("ui.seat." + p));
    if (keep != null) seat.setSelectedItem(keep);
    JRadioButton top = sideButtons.get(TOP), bottom = sideButtons.get(BOTTOM);
    historical.setEnabled(epic && n > 2);
    seat.setEnabled(epic && n > 2 && ((top != null && top.isSelected()) || (bottom != null && bottom.isSelected())));
    opponentEnable();
  }
  /** The side drawn for Random side when Start was pressed, or null. */
  String drawnSide;
  /** Options ticked when Start was pressed. */
  public Set<String> chosenOptions() {
    Set<String> o = new TreeSet<>();
    if (SERVICE_DICE_OFFERED && secureDice.isSelected() && (secureDice.isEnabled() || tourLocked.contains(secureDice))) o.add("SECURE_DICE");
    if (touchMove.isSelected()) o.add("TOUCH_MOVE");
    if (confirmRolls.isSelected() && (confirmRolls.isEnabled() || tourLocked.contains(confirmRolls))) o.add(Game.CONFIRM_ROLLS);
    if (hiddenHandsOffered && !hiddenHands.isSelected()) o.add("NO_HIDDEN_HANDS");
    if (soloSystem.isEnabled()) {
      int i = soloSystem.getSelectedIndex();
      if (i == 1) o.add("SOLO:CDG"); else if (i == 2) o.add("SOLO:PO3");
    }
    if (playerCount() > 2) o.add("PLAYERS:" + playerCount());
    if (playManual.isSelected() && (playManual.isEnabled() || tourLocked.contains(playManual)) && !o.contains("SECURE_DICE")) o.add(PLAY_MANUAL);
    ccue.tournament.Schedule.Slot sl = slot();
    if (sl != null) {   // a tournament game: which tournament, round, game and players (core ccue.tournament)
      JRadioButton top = sideButtons.get(TOP);
      o.add(tourItem.t.gameOption(sl, top != null && top.isSelected() ? ccue.tournament.Schedule.TOP : ccue.tournament.Schedule.BOTTOM));
      return o;
    }
    if (playerCount() > 2 && historical.isSelected()) o.add("HISTORICAL_COMMAND");
    int oi = opponent.getSelectedIndex();
    if (opponent.isEnabled() && oi > 0 && oi <= opponentLevels.size()) {
      JRadioButton top = sideButtons.get(TOP);
      Side mine = drawnSide != null ? (TOP.equals(drawnSide) ? Side.TOP : Side.BOTTOM) : top != null && top.isSelected() ? Side.TOP : Side.BOTTOM;
      String level = opponentLevels.get(oi - 1);
      o.add(ccue.seat.SeatPlayers.option(mine.other().name(), level, moduleVersion, ccue.seat.SeatPlayers.find(level)));
    }
    return o;
  }
  /** The "How do you want to play?" tiles and the rows each answer shows (core PlayModes). */
  ccue.ui.PlayModes modes;
  JComponent[] modeRows;   // sides, opponent (Varrobot's level), Where, solo card system
  private boolean syncing;
  /** The mode the side and opponent chosen add up to. */
  ccue.ui.PlayModes.Mode modeNow() {
    JRadioButton solo = sideButtons.get(SOLO), obs = sideButtons.get(OBSERVER);
    if (solo != null && solo.isSelected()) return ccue.ui.PlayModes.Mode.SOLO;
    if (obs != null && obs.isSelected()) return ccue.ui.PlayModes.Mode.WATCH;
    return !opponentLevels.isEmpty() && opponent.getSelectedIndex() > 0 ? ccue.ui.PlayModes.Mode.COMPUTER : ccue.ui.PlayModes.Mode.TWO;
  }
  /** A tile pressed: set the side and opponent it means, then show its rows. */
  void modeChosen(ccue.ui.PlayModes.Mode m) {
    if (syncing) return;
    syncing = true;
    try {
      switch (m) {
        case SOLO: clickSide(SOLO); break;
        case WATCH: clickSide(OBSERVER); break;
        default:
          if (!sideChosen()) { for (String sd : new String[] { TOP, BOTTOM, RANDOM }) { JRadioButton b = sideButtons.get(sd); if (b != null && b.isEnabled()) { clickSide(sd); break; } } }
          if (m == ccue.ui.PlayModes.Mode.COMPUTER) {
            if (opponent.getSelectedIndex() <= 0 && opponent.getItemCount() > 1) {
              String[] p = null; try { String c = loadChoice.get(); if (c != null) p = c.split("\\|", -1); } catch (RuntimeException ignored) { }
              int i = p != null && p.length > 2 ? opponentLevels.indexOf(p[2]) : -1;
              opponent.setSelectedIndex(1 + Math.max(0, i));
            }
            JRadioButton here = whereButtons.get(HERE); if (here != null && !here.isSelected()) here.doClick();
          } else if (opponent.getItemCount() > 0 && opponent.getSelectedIndex() != 0) opponent.setSelectedIndex(0);
      }
    } finally { syncing = false; }
    syncMode();
  }
  private void clickSide(String sd) { JRadioButton b = sideButtons.get(sd); if (b != null && b.isEnabled() && !b.isSelected()) b.doClick(); }
  /** Light the tile the choices add up to and show only its rows. */
  void syncMode() {
    if (modes == null || syncing) return;
    ccue.ui.PlayModes.Mode m = modeNow();
    if (!modes.shown(m)) m = ccue.ui.PlayModes.Mode.TWO;
    modes.select(m);
    boolean army = m == ccue.ui.PlayModes.Mode.COMPUTER || m == ccue.ui.PlayModes.Mode.TWO;
    modeRows[0].setVisible(army);
    modeRows[1].setVisible(m == ccue.ui.PlayModes.Mode.COMPUTER);
    modeRows[2].setVisible(m == ccue.ui.PlayModes.Mode.TWO);
    modeRows[3].setVisible(m == ccue.ui.PlayModes.Mode.SOLO);
    revalidate(); repaint();
  }
  private void soloEnable() {
    JRadioButton solo = sideButtons.get(SOLO);
    boolean on = solo != null && solo.isSelected() && (opponent.getItemCount() == 0 || opponent.getSelectedIndex() <= 0);   // solo against a person: the solo card systems
    soloSystem.setEnabled(on); soloLabel.setEnabled(on); fsFog.setEnabled(false);
  }
  Scenario selected;
  final Map<String, BufferedImage> previews = new LinkedHashMap<String, BufferedImage>(8, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) { return size() > 6; }
  };

  /** onStart receives the chosen scenario's code and the side choice. */
  public ScenarioBrowser(Collection<String> scenarioTexts, String currentSide, Set<String> takenSides, String version, BiConsumer<String, String> onStart) {
    super(new BorderLayout(10, 10));
    for (String t : scenarioTexts) { try { all.add(Scenario.parse(t)); } catch (RuntimeException e) { System.err.println("CCSBUE: bad scenario: " + e); } }
    setBackground(new Color(0xf3ecd6));
    setBorder(new CompoundBorder(new LineBorder(new Color(0x8c7a52), 3), new EmptyBorder(12, 14, 12, 14)));

    // the layout (core standard, as CCN UE and CCA UE): a header; the list down the left, full height; the battlefield
    // and its details in the middle; "your game" down the right with Start at its foot
    JLabel title = new JLabel("<html><span style='font-size:18pt'><b>Commands &amp; Colors: Samurai Battles</b></span> &nbsp; " + I18n.t(Edition.GUEST ? "ui.guest.title" : "ui.browser.version", version) + "</html>");
    JPanel header = new Rounded(new BorderLayout(10, 0), INK, null, 10); header.setBorder(new EmptyBorder(8, 14, 8, 10));
    title.setForeground(CREAM); header.add(title, BorderLayout.CENTER);
    add(header, BorderLayout.NORTH);

    // ---- the left: search, filters, the list
    JPanel left = new JPanel(new BorderLayout(4, 6)); left.setOpaque(false);
    search.setToolTipText(tip(I18n.t("ui.browser.searchTip")));
    search.setBackground(FIELD); search.setBorder(new CompoundBorder(new LineBorder(new Color(0xb9a77c), 1, true), new EmptyBorder(3, 8, 3, 8)));
    search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
      public void insertUpdate(javax.swing.event.DocumentEvent e) { rebuild(); }
      public void removeUpdate(javax.swing.event.DocumentEvent e) { rebuild(); }
      public void changedUpdate(javax.swing.event.DocumentEvent e) { rebuild(); }
    });
    JLabel[] lbl = { new JLabel(I18n.t("ui.browser.search")), new JLabel(I18n.t("ui.browser.groupBy")), new JLabel(I18n.t("ui.browser.len")), new JLabel(I18n.t("ui.browser.rules")) };
    int lw = 0; for (JLabel l : lbl) lw = Math.max(lw, l.getPreferredSize().width);
    for (JLabel l : lbl) l.setPreferredSize(new Dimension(lw, l.getPreferredSize().height));   // the boxes line up
    JPanel sp = new JPanel(new BorderLayout(6, 0)); sp.setOpaque(false); sp.add(lbl[0], BorderLayout.WEST); sp.add(search);
    JPanel gp = new JPanel(new BorderLayout(6, 0)); gp.setOpaque(false); gp.add(lbl[1], BorderLayout.WEST); gp.add(groupBy);
    JPanel lp = new JPanel(new BorderLayout(6, 0)); lp.setOpaque(false); lp.add(lbl[2], BorderLayout.WEST); lp.add(lengthFilter);
    JPanel rp = new JPanel(new BorderLayout(6, 0)); rp.setOpaque(false); rp.add(lbl[3], BorderLayout.WEST); rp.add(ruleButton);
    formatFilter.setToolTipText(tip(I18n.t("ui.browser.fmtTip"))); lengthFilter.setToolTipText(tip(I18n.t("ui.browser.lenTip")));
    groupBy.addActionListener(e -> rebuild()); formatFilter.addActionListener(e -> rebuild());
    lengthFilter.addActionListener(e -> { rebuild(); ccue.ui.Coach.signal(lengthFilter.getSelectedIndex() == 0 ? "browser.lengthAny" : "browser.length"); });
    // the module tutorial's anchors (core Coach), as CCA UE's
    search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {   // the module tutorial
      void sig() { ccue.ui.Coach.signal(search.getText().trim().isEmpty() ? "browser.searchClear" : "browser.search"); }
      public void insertUpdate(javax.swing.event.DocumentEvent e) { sig(); }
      public void removeUpdate(javax.swing.event.DocumentEvent e) { sig(); }
      public void changedUpdate(javax.swing.event.DocumentEvent e) { }
    });
    tree.setName("coach.browser.list"); search.setName("coach.browser.search"); lengthFilter.setName("coach.browser.length");
    notReadyToo.setOpaque(false); notReadyToo.setToolTipText(tip(I18n.t("ui.browser.notReadyTip"))); notReadyToo.addActionListener(e -> rebuild());
    communityToo.setOpaque(false); communityToo.setToolTipText(tip(I18n.t("ui.browser.communityTooTip"))); communityToo.addActionListener(e -> rebuild());
    JPanel fseg = new JPanel(new GridLayout(1, 0, 0, 0)); fseg.setOpaque(false); ButtonGroup fg = new ButtonGroup();
    for (int i = 0; i < formatFilter.getItemCount(); i++) {   // the format as segments (All / Standard / Epic)
      final int k = i; Segment b = new Segment(String.valueOf(formatFilter.getItemAt(i)), i == 0, i == formatFilter.getItemCount() - 1, INK);
      b.setToolTipText(formatFilter.getToolTipText()); fg.add(b); fseg.add(b); formatSegments.add(b); if (i == 0) b.setSelected(true);
      b.addActionListener(e -> formatFilter.setSelectedIndex(k));
    }
    ruleButton.setHorizontalAlignment(SwingConstants.LEFT); ruleButton.setBorder(new EmptyBorder(4, 10, 4, 10));
    ruleButton.setToolTipText(tip(I18n.t("ui.browser.rulesTip")));
    ruleButton.addActionListener(e -> RuleTypes.INDEX.menu(all, ruleFilter, this::setRuleFilter).show(ruleButton, 0, ruleButton.getHeight()));
    setRuleFilter(ruleFilter);
    JPanel tops = new JPanel(); tops.setLayout(new BoxLayout(tops, BoxLayout.Y_AXIS)); tops.setOpaque(false);
    for (JComponent c : new JComponent[] { sp, fseg, gp, lp, rp, communityToo, notReadyToo }) { c.setAlignmentX(0f); c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height)); tops.add(c); tops.add(Box.createVerticalStrut(5)); }
    left.add(tops, BorderLayout.NORTH);
    tree.setRootVisible(false); tree.setShowsRootHandles(true); tree.putClientProperty("JTree.lineStyle", "None");
    tree.setRowHeight(26); tree.setBackground(PAPER);
    tree.setCellRenderer(new RowRenderer(u -> u instanceof Item ? ((Item) u).row() : null));
    tree.addTreeExpansionListener(new javax.swing.event.TreeExpansionListener() {
      String key(javax.swing.event.TreeExpansionEvent e) { return groupBy.getSelectedIndex() + "|" + ((DefaultMutableTreeNode) e.getPath().getLastPathComponent()).getUserObject(); }
      @Override public void treeExpanded(javax.swing.event.TreeExpansionEvent e) { if (!rebuilding && search.getText().trim().isEmpty()) openSections.add(key(e)); }
      @Override public void treeCollapsed(javax.swing.event.TreeExpansionEvent e) { if (!rebuilding && search.getText().trim().isEmpty()) openSections.remove(key(e)); }
    });
    tree.addTreeSelectionListener(e -> {
      Object o = e.getPath().getLastPathComponent();
      Object u = o instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) o).getUserObject() : null;
      if (u instanceof Item) { select((Item) u); ccue.ui.Coach.signal("browser.select"); }
    });
    tree.addMouseListener(new java.awt.event.MouseAdapter() {
      @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2 && selected != null && start.isEnabled()) start.doClick(); }
    });
    JScrollPane ts = new JScrollPane(tree); ts.setPreferredSize(new Dimension(330, 420));
    ts.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() { @Override public void componentResized(java.awt.event.ComponentEvent e) { TreeCellRenderer cr = tree.getCellRenderer(); tree.setCellRenderer(null); tree.setCellRenderer(cr); } });
    ts.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS);
    left.add(ts);
    count.setFont(count.getFont().deriveFont(11f)); count.setForeground(BROWN); left.add(count, BorderLayout.SOUTH);
    left.setPreferredSize(new Dimension(330, 400));
    add(left, BorderLayout.WEST);

    // ---- the middle: heading, battlefield, details with the GMT box, then the notes and the page online
    // the middle column laid out by core (BrowserColumn, v0.186.0: Napoleonics' layout for every game; Mark, 30 Dec 2026)
    JPanel right = new JPanel(new ccue.ui.BrowserColumn()); right.setOpaque(false);
    details.setEditable(false); details.setOpaque(false); details.setBorder(null); details.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    details.setFont(new JLabel().getFont()); details.setForeground(INK);
    details.addHyperlinkListener(e -> { if (e.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED) try { Desktop.getDesktop().browse(e.getURL().toURI()); } catch (Exception ignored) { } });
    JScrollPane ds = new JScrollPane(details); ds.setBorder(null); ds.getViewport().setOpaque(false); ds.setOpaque(false);
    ds.getVerticalScrollBar().setUnitIncrement(16); ds.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    JPanel lower = new JPanel(new BorderLayout(10, 8)); lower.setOpaque(false);
    lowerCards.setOpaque(false); lowerCards.add(ds, "details"); lowerCards.add(tourCard(), "tour");
    lower.add(lowerCards, BorderLayout.CENTER);
    lower.setPreferredSize(new Dimension(400, 230)); lower.setMinimumSize(new Dimension(200, 90));
    boxPanel.setOpaque(false); lower.add(boxPanel, BorderLayout.EAST);   // the GMT box the scenario comes from (Mark, 15 Nov 2026)
    preview.setButtons(new ccue.ui.MapButtons(mapHost, ccue.ui.MapButtons.Kind.SWAP, ccue.ui.MapButtons.Kind.VIEW, ccue.ui.MapButtons.Kind.TILT, ccue.ui.MapButtons.Kind.TERRAIN_ONLY, ccue.ui.MapButtons.Kind.LIST, ccue.ui.MapButtons.Kind.SAVE_LIST, ccue.ui.MapButtons.Kind.WINDOW));
    previewCards.setOpaque(false); previewCards.add(preview, "map"); previewCards.add(listCard(), "list");
    split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, previewCards, lower);
    // the map as large as the column allows (core BrowserMapFit, Napoleonics' rule); no army cards under it here
    ccue.ui.BrowserMapFit.install(split, previewCards, () -> preview.im, () -> 0,
        () -> details.getFontMetrics(details.getFont()).getHeight(), () -> 4);
    right.add(split, ccue.ui.BrowserColumn.SPLIT);
    heading.setVerticalAlignment(SwingConstants.TOP);
    JPanel north = new JPanel(new BorderLayout(0, 4)); north.setOpaque(false); north.add(heading, BorderLayout.CENTER);
    tourBar.setVisible(false); north.add(tourBar, BorderLayout.SOUTH);   // the tournament part above the map (core TournamentBar)
    right.add(north, ccue.ui.BrowserColumn.HEAD);
    online.addActionListener(e -> { String u = selected == null ? null : BattleNotes.scenarioUrl(selected); if (u != null) try { Desktop.getDesktop().browse(new java.net.URI(u)); } catch (Exception ex) { } });
    JButton notes = new Flat(I18n.t("ui.panel.battleNotes"));
    notes.setToolTipText(tip(I18n.t("ui.browser.notesTip")));
    notes.addActionListener(e -> { if (selected == null) return; JEditorPane ep = BattleNotes.pane(selected, null); JScrollPane s = new JScrollPane(ep); s.setPreferredSize(new Dimension(620, 640)); JOptionPane.showMessageDialog(this, s, I18n.t("ui.panel.battleNotes"), JOptionPane.PLAIN_MESSAGE); });
    // Feedback… on the scenario, its map or the browser (cc-ue-core Feedback; Mark, 23 Nov 2026: "also on the maps catalogue")
    JButton feedback = new Flat(ccue.vassal.Feedback.t("ui.feedback.button"));
    feedback.setToolTipText(tip(ccue.vassal.Feedback.t("ui.feedback.buttonTip")));
    feedback.addActionListener(e -> ccue.vassal.Feedback.open(SwingUtilities.getWindowAncestor(feedback), ccue.vassal.Feedback.CATALOGUE, selected == null ? null : selected.name + (selected.code.isEmpty() ? "" : " (" + selected.code + ")")));
    for (JButton x : new JButton[] { notes, online, feedback }) x.setBorder(new EmptyBorder(6, 9, 6, 9));
    { // Ctrl/Cmd+J opens Feedback… here too (core standard "F8 holds the clocks; Ctrl/Cmd+J comments", v0.206.0)
      int menuK = java.awt.GraphicsEnvironment.isHeadless() ? java.awt.event.InputEvent.CTRL_DOWN_MASK : java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
      getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_J, menuK), "ccsbueFeedback");
      getActionMap().put("ccsbueFeedback", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { if (feedback.isShowing()) feedback.doClick(); } });
    }
    JPanel eastRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0)); eastRow.setOpaque(false); eastRow.add(feedback); eastRow.add(online);
    for (int i = 0; i < Tour.NAMES.length; i++) { final int mode = i; JButton b = new Flat(I18n.t("ui.browser.tours." + Tour.NAMES[i]));
      b.setToolTipText(tip(I18n.t("ui.browser.tours." + Tour.NAMES[i] + "Tip"))); b.setBorder(new EmptyBorder(6, 9, 6, 9));
      b.addActionListener(e -> startTour(mode)); tourButtons[i] = b; }
    JPanel toursRow = row(notes, tourButtons[0], tourButtons[1], tourButtons[2], tourButtons[3]);
    if (onNewScenario != null && !browseOnly) {   // New scenario… (Full module only; core standards scenario.new, as Medieval and CCN UE): an empty battlefield or a copy of the one chosen
      JButton ns = new Flat(I18n.t("ui.browser.newScenario")); ns.setToolTipText(tip(I18n.t("ui.browser.newScenarioTip"))); ns.setBorder(new EmptyBorder(6, 9, 6, 9));
      ns.addActionListener(e -> newScenario()); toursRow.add(ns);
    }
    // Feedback and the scenario's page as ENDS: core v0.187.0 puts them on their own line under the tour buttons whenever
    // that saves height (this game's long page button once left the tour buttons one per line at ~1280 points)
    right.add(eastRow, ccue.ui.BrowserColumn.ENDS);
    right.add(toursRow, ccue.ui.BrowserColumn.TOURS);
    add(right, BorderLayout.CENTER);

    // ---- the right: your game (players, where, options), Start at the foot
    for (String sd : new String[] { TOP, BOTTOM, RANDOM, SOLO, OBSERVER }) {   // Random side (core PlayFlow, v0.143.0): drawn at Start
      JRadioButton rb = new Segment(sideText(sd, null), true, true, INK);
      if (RANDOM.equals(sd)) rb.setToolTipText(tip(I18n.t("ui.browser.side.randomTip")));
      if (takenSides.contains(sd)) { rb.setEnabled(false); rb.setToolTipText(tip(I18n.t("ui.browser.taken"))); }
      sideGroup.add(rb); sideButtons.put(sd, rb);
    }
    JRadioButton cur = sideButtons.get(currentSide == null ? SOLO : currentSide);
    (cur != null && cur.isEnabled() ? cur : sideButtons.get(SOLO)).setSelected(true);
    // Solo and Observer are chosen by the "How do you want to play?" tiles (core PlayModes): the side row holds only the armies
    JPanel sides = row(new JLabel(I18n.t("ui.browser.playAs"))); for (String sd : new String[] { TOP, BOTTOM, RANDOM }) sides.add(sideButtons.get(sd));
    secureDice.setOpaque(false); secureDice.setEnabled(Fair.serviceAvailable());
    secureDice.setToolTipText(tip(I18n.t(Fair.serviceAvailable() ? "ui.browser.secureDiceTip" : "ui.browser.secureDiceOff")));
    soloSystem.setToolTipText(tip(I18n.t("ui.browser.solo.tip"))); soloLabel.setToolTipText(soloSystem.getToolTipText());
    soloSystem.setSelectedIndex(Math.max(0, Arrays.asList(SOLO_SYSTEMS).indexOf(ViewOptions.soloSystem())));
    soloSystem.addActionListener(e -> ViewOptions.setSoloSystem(SOLO_SYSTEMS[Math.max(0, soloSystem.getSelectedIndex())], true));
    JPanel soloRow = row(soloLabel, soloSystem);
    fsFog.setOpaque(false); fsFog.setToolTipText(tip(I18n.t("ui.browser.solo.fogTip")));
    optionalRules.setOpaque(false);   // CCA's solo card systems, optional rules and team play are not in CCSB
    playManual.setOpaque(false); playManual.setToolTipText(tip(I18n.t("ui.browser.playManualTip")));
    secureDice.addActionListener(e -> { playManual.setEnabled(!secureDice.isSelected()); if (secureDice.isSelected()) playManual.setSelected(false); });
    JPanel opts = new Tight(null); opts.setLayout(new BoxLayout(opts, BoxLayout.Y_AXIS)); opts.setOpaque(false);
    hiddenHands.setOpaque(false); hiddenHands.setToolTipText(tip(I18n.t("ui.browser.hiddenHandsTip")));
    hiddenHands.setEnabled(secureDice.isSelected() && secureDice.isEnabled());
    secureDice.addActionListener(e -> hiddenHands.setEnabled(secureDice.isSelected() && secureDice.isEnabled()));
    if (SERVICE_DICE_OFFERED) { JPanel r = hiddenHandsOffered ? row(secureDice, hiddenHands) : row(secureDice); r.setAlignmentX(0f); opts.add(r); }
    touchMove.setOpaque(false); touchMove.setToolTipText(tip(I18n.t("ui.browser.touchMoveTip")));
    confirmRolls.setOpaque(false); confirmRolls.setToolTipText(tip(I18n.t("ui.browser.confirmRollsTip")));
    opponent.addActionListener(e -> confirmRolls.setEnabled(opponent.getItemCount() == 0 || opponent.getSelectedIndex() <= 0));   // a person's game only
    { JPanel r = row(touchMove, confirmRolls); r.setAlignmentX(0f); opts.add(r); }
    lockNote.setForeground(new Color(0x6b4a12)); lockNote.setVisible(false); lockNote.setAlignmentX(0f); opts.add(lockNote);
    if (Game.MANUAL) { JPanel r = row(playManual); r.setAlignmentX(0f); opts.add(r); }
    players.setToolTipText(tip(I18n.t("ui.browser.playersTip")));
    historical.setOpaque(false); historical.setToolTipText(tip(I18n.t("ui.browser.historicalTip")));
    moduleVersion = version;
    JPanel botRow = row();
    if (ccue.seat.SeatPlayers.available()) {   // Opponent: a person, or the computer
      opponent.addItem(I18n.t("ui.browser.opponent.person"));
      for (String l : ccue.seat.SeatPlayers.levels()) { opponentLevels.add(l); opponent.addItem(I18n.t("ui.ai.level." + l)); }
      opponent.setToolTipText(tip(I18n.t("ui.browser.opponentTip")));
      botRow.add(new JLabel(I18n.t("ui.browser.opponent"))); botRow.add(opponent);
    }
    JPanel whereRow = row(new JLabel(I18n.t("ui.browser.where")));
    boolean firstW = true;
    for (String w : new String[] { HERE, ONLINE, EMAIL }) {
      JRadioButton rb = new Segment(I18n.t("ui.browser.where." + w), firstW, EMAIL.equals(w), INK); firstW = false;
      rb.setToolTipText(tip(I18n.t("ui.browser.where." + w + ".tip")));
      whereGroup.add(rb); whereButtons.put(w, rb); whereRow.add(rb);
      rb.addActionListener(e -> { opponentEnable(); start.setText(I18n.t(HERE.equals(where()) ? "ui.browser.start" : "ui.browser.start." + where())); updateStart(); });
    }
    whereButtons.get(HERE).setSelected(true);
    for (JRadioButton rb : sideButtons.values()) rb.addActionListener(e -> { whereEnable(); start.setText(I18n.t(HERE.equals(where()) ? "ui.browser.start" : "ui.browser.start." + where())); });
    for (JRadioButton rb : sideButtons.values()) rb.addActionListener(e -> { soloEnable(); seatsEnable(); opponentEnable(); refreshPreview(); });
    seat.addActionListener(e -> refreshPreview());
    soloSystem.addActionListener(e -> soloEnable());
    players.addActionListener(e -> { seatsEnable(); opponentEnable(); refreshPreview(); });
    opponent.addActionListener(e -> { whereEnable(); updateStart(); soloEnable(); });
    soloEnable(); seatsEnable(); whereEnable(); opponentEnable();
    // "How do you want to play?" first (core PlayModes, v0.188.0; standards "Scenario browser: one question first"), then only
    // the rows that answer needs: your army and Varrobot's level; your army and Where; the solo card system; nothing to watch
    java.util.Set<ccue.ui.PlayModes.Mode> shown = java.util.EnumSet.allOf(ccue.ui.PlayModes.Mode.class);
    if (opponentLevels.isEmpty()) shown.remove(ccue.ui.PlayModes.Mode.COMPUTER);
    modes = new ccue.ui.PlayModes(k -> I18n.t("ui." + k), shown, m -> modeChosen(m));
    modeRows = new JComponent[] { sides, botRow, whereRow, soloRow };
    boolean armyFree = !(takenSides.contains(TOP) && takenSides.contains(BOTTOM));
    for (ccue.ui.PlayModes.Mode m : new ccue.ui.PlayModes.Mode[] { ccue.ui.PlayModes.Mode.COMPUTER, ccue.ui.PlayModes.Mode.TWO })
      if (modes.shown(m)) modes.offer(m, armyFree, I18n.t("ui.browser.taken"));
    if (modes.shown(ccue.ui.PlayModes.Mode.SOLO) && takenSides.contains(SOLO)) modes.offer(ccue.ui.PlayModes.Mode.SOLO, false, I18n.t("ui.browser.taken"));
    for (JRadioButton rb : sideButtons.values()) rb.addActionListener(e -> syncMode());
    for (JRadioButton rb : sideButtons.values()) rb.addActionListener(e -> ccue.ui.Coach.signal("browser.players"));   // the module tutorial
    opponent.addActionListener(e -> syncMode());
    JLabel howTo = new JLabel(I18n.t("ui.browser.mode.ask")); howTo.setFont(howTo.getFont().deriveFont(Font.BOLD));
    JPanel modeHead = row(howTo);
    JPanel playersGroup = opponent.getItemCount() > 0 ? group(I18n.t("ui.browser.grp.players"), modeHead, modes, sides, soloRow, botRow, whereRow) : group(I18n.t("ui.browser.grp.players"), modeHead, modes, sides, soloRow, whereRow);
    playersGroup.setName("coach.browser.players");   // the module tutorial's anchor
    syncMode();
    JPanel optsGroup = group(I18n.t("ui.browser.grp.options"), opts);
    JPanel mid = new ScrollableColumn(); mid.setOpaque(false); mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
    for (JPanel gp0 : new JPanel[] { playersGroup, optsGroup }) { gp0.setAlignmentX(0f); mid.add(gp0); mid.add(Box.createVerticalStrut(8)); }
    mid.add(Box.createVerticalGlue());
    JScrollPane ms = new JScrollPane(mid, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    ms.setBorder(null); ms.setOpaque(false); ms.getViewport().setOpaque(false); ms.getVerticalScrollBar().setUnitIncrement(16);
    JPanel bottom = new JPanel(new BorderLayout(0, 8)); bottom.setOpaque(false);
    bottom.add(ms, BorderLayout.CENTER);
    bottom.setPreferredSize(new Dimension(EAST_W, 400));
    start.setFont(start.getFont().deriveFont(Font.BOLD, 16f));
    start.setPreferredSize(new Dimension(EAST_W, 48));
    start.addActionListener(e -> {
      if (selected == null || !selected.ready() || browseOnly) return;
      String side = SOLO;
      for (Map.Entry<String, JRadioButton> en : sideButtons.entrySet()) if (en.getValue().isSelected()) side = en.getKey();
      saveSession(); storeChoice();
      if (RANDOM.equals(side)) {   // drawn now from the sides still free (core PlayFlow.randomSide)
        List<String> free = new ArrayList<>(); for (String sd : new String[] { TOP, BOTTOM }) if (!takenSides.contains(sd)) free.add(sd);
        side = ccue.engine.PlayFlow.randomSide(free, OBSERVER, new java.security.SecureRandom());
        drawnSide = side;
      } else drawnSide = null;
      if (seat.isEnabled() && seat.getSelectedIndex() >= 0) side = seatChoice(side, Seats.positions(playerCount()).charAt(seat.getSelectedIndex()));
      onStart.accept(selected.code, side);
    });
    // beside Start, stacked (core standard "The scenario browser", as CCN UE): Join an open game… and Open a file…
    JPanel foot = new JPanel(new BorderLayout(8, 0)); foot.setOpaque(false);
    if (!browseOnly && (onJoin != null || onOpen != null)) {
      JPanel alt = new JPanel(new GridLayout(2, 1, 0, 4)); alt.setOpaque(false);
      JButton jg = new Flat(I18n.t("ui.browser.joinGame")), of = new Flat(I18n.t("ui.browser.openFile"));
      for (JButton x : new JButton[] { jg, of }) x.setFont(x.getFont().deriveFont(12f));
      jg.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.front.joinTip"))); of.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.front.openTip")));
      jg.addActionListener(e -> { if (onJoin != null) onJoin.run(); }); of.addActionListener(e -> { if (onOpen != null) onOpen.run(); });
      jg.setEnabled(onJoin != null); of.setEnabled(onOpen != null);
      alt.add(jg); alt.add(of);
      foot.add(alt, BorderLayout.WEST);
      start.setPreferredSize(new Dimension(140, 48));   // Start takes the rest of the column's width
    }
    foot.add(start, BorderLayout.CENTER);
    bottom.add(foot, BorderLayout.SOUTH);
    add(bottom, BorderLayout.EAST);
    this.bottomBar = bottom;
    restoreSession();   // the filters and the scenario as last left in this VASSAL session
    if (currentSide == null) restoreChoice();   // the opening choice as last started (or as the Quick setup set it)
    rebuild();
    addHierarchyListener(e -> { if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) saveSession(); });
  }
  /** The opening choice, "mode|side|level|where|solo" (mode COMPUTER, SOLO or TWO): stored when Start is pressed and set
   *  by the Quick setup's Usual opponent answer (core QuickSetupGame; the same form as CCA's START_CHOICE). */
  public static java.util.function.Supplier<String> loadChoice = () -> null;
  public static java.util.function.Consumer<String> storeChoice = c -> { };
  void storeChoice() {
    String side = SOLO;
    for (Map.Entry<String, JRadioButton> en : sideButtons.entrySet()) if (en.getValue().isSelected()) side = en.getKey();
    if (OBSERVER.equals(side)) return;
    int oi = opponent.getSelectedIndex();
    boolean computer = opponent.isEnabled() && oi > 0;
    String mode = SOLO.equals(side) ? "SOLO" : computer ? "COMPUTER" : "TWO";
    String level = computer && oi <= opponentLevels.size() ? opponentLevels.get(oi - 1) : "";
    try { storeChoice.accept(mode + "|" + side + "|" + level + "|" + where() + "|OPEN"); } catch (RuntimeException ignored) { }
  }
  void restoreChoice() {
    String c = null; try { c = loadChoice.get(); } catch (RuntimeException ignored) { }
    if (c == null || c.isEmpty()) return;
    String[] p = c.split("\\|", -1);
    String mode = p[0], side = p.length > 1 ? p[1] : "", level = p.length > 2 ? p[2] : "", w = p.length > 3 ? p[3] : "";
    JRadioButton rb = sideButtons.get("SOLO".equals(mode) ? SOLO : TOP.equals(side) || BOTTOM.equals(side) ? side : TOP);
    if (rb != null && rb.isEnabled()) rb.setSelected(true);
    soloEnable(); seatsEnable(); whereEnable();   // (a side newly chosen picks Online first; the stored place follows)
    JRadioButton wb = whereButtons.get("SOLO".equals(mode) || "COMPUTER".equals(mode) ? HERE : w);
    if (wb != null && wb.isEnabled()) wb.setSelected(true);
    opponentEnable();
    if ("COMPUTER".equals(mode) && opponent.isEnabled() && !opponentLevels.isEmpty()) {
      int i = opponentLevels.indexOf(level);
      opponent.setSelectedIndex(1 + Math.max(0, i));
    } else if (opponent.getItemCount() > 0) opponent.setSelectedIndex(0);
    whereEnable();
    start.setText(I18n.t(HERE.equals(where()) ? "ui.browser.start" : "ui.browser.start." + where()));
    syncMode();
  }
  void saveSession() {
    sessionSearch = search.getText(); sessionRule = ruleFilter; sessionCode = selected == null ? null : selected.code;
    sessionFormat = formatFilter.getSelectedIndex(); sessionGroup = groupBy.getSelectedIndex(); sessionLength = lengthFilter.getSelectedIndex();
    sessionCommunity = communityToo.isSelected(); sessionNotReady = notReadyToo.isSelected(); sessionKept = true;
  }
  void restoreSession() {
    if (!sessionKept) return;
    rebuilding = true;
    try {
      search.setText(sessionSearch); groupBy.setSelectedIndex(Math.min(sessionGroup, groupBy.getItemCount() - 1)); lengthFilter.setSelectedIndex(sessionLength);
      formatFilter.setSelectedIndex(sessionFormat); if (sessionFormat < formatSegments.size()) formatSegments.get(sessionFormat).setSelected(true);
      communityToo.setSelected(sessionCommunity); notReadyToo.setSelected(sessionNotReady); setRuleFilter(sessionRule);
      if (sessionCode != null) for (Scenario s : all) if (s.code.equals(sessionCode)) selected = s;
    } finally { rebuilding = false; }
  }
  void setRuleFilter(String f) {
    ruleFilter = f == null ? "" : f;
    ruleButton.setText(RuleTypes.filterText(ruleFilter) + "  ▾");
    ruleButton.setFont(ruleButton.getFont().deriveFont(ruleFilter.isEmpty() ? Font.PLAIN : Font.BOLD));
    if (!rebuilding && bottomBar != null) rebuild();   // not while the screen is being built
  }
  private JPanel bottomBar;
  /** Connected and in the server's Main Room (#43, Mark 14 Nov 2026; core standards "Not in the Main Room"): a game
   *  started there is sent to no one, so Start is greyed for every kind of game, except Where: Online, which makes the
   *  game's own room. Set by the module. */
  public static java.util.function.BooleanSupplier inMainRoom = () -> false;
  /** Start: a ready scenario, not browse-only, and not in the Main Room (greyed with the reason). */
  void updateStart() {
    if (browseOnly) { start.setEnabled(false); return; }
    boolean lobby = inMainRoom.getAsBoolean() && !ONLINE.equals(where());
    boolean ready = selected != null && selected.ready();
    start.setEnabled(ready && !lobby);
    start.setToolTipText(lobby ? I18n.t("ui.browser.mainRoom") : selected != null && !ready ? I18n.t("ui.browser.notReadyStart") : null);
  }
  { new javax.swing.Timer(700, e -> { if (isShowing()) updateStart(); }).start(); }   // joining or leaving a room, or the server
  /** Browse only (the Guest Module, #20, Mark 14 Nov 2026; core standard "The Guest Module"): every scenario, its notes
   *  and map can be read, with no Start at all; Back returns to the start page. */
  boolean browseOnly;
  public void browseOnly(Runnable back) {
    browseOnly = true;
    start.setEnabled(false);
    for (JRadioButton r : whereButtons.values()) r.setEnabled(false);
    JButton b = new ccue.ui.ReadableButton(I18n.t("ui.guest.back")); b.addActionListener(e -> back.run());
    JPanel east = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0)); east.setOpaque(false);
    bottomBar.remove(start); east.add(b); bottomBar.add(east, BorderLayout.SOUTH);   // core standard "The Guest Module": no Start at all
    bottomBar.revalidate();
  }

  BufferedImage previewImage(Scenario s) {
    if (Edition.GUEST) {   // #20: the map from commandsandcolors.net, cached in the logs folder (Mark, 15 Nov 2026)
      BufferedImage c = previews.get("guest|" + s.code); if (c != null) return c;
      BufferedImage im = MapCache.get(s.code, BattleNotes.scenarioUrl(s), got -> { previews.put("guest|" + s.code, got); if (selected == s) preview.setImage(got); });
      if (im != null) previews.put("guest|" + s.code, im);
      return im;
    }
    // turned so the army being chosen is at the bottom; team play: the chosen seat's sections lit
    JRadioButton top = sideButtons.get(TOP), bottom = sideButtons.get(BOTTOM);
    Side side = top != null && top.isSelected() ? Side.TOP : bottom != null && bottom.isSelected() ? Side.BOTTOM : null;
    String secs = null;
    if (side != null && s.cols >= 20 && playerCount() > 2 && seat.getSelectedIndex() >= 0) {
      int n = playerCount(); char pos = Seats.positions(n).charAt(Math.min(seat.getSelectedIndex(), Seats.positions(n).length() - 1));
      secs = Seats.held(n, pos).replace("O", "");
    }
    final Side fs = side; final String fsecs = secs;
    final boolean flip = (fs == Side.TOP) != swapView, tilt = previewTilt, bare = terrainOnly;
    final List<Board.Hex> lit = tourMode >= 0 && s == selected ? tourLit() : Collections.emptyList();
    if (sheetView) {   // GMT's view (core SheetMap): the sheet as the scenario book prints its maps
      if (!lit.isEmpty()) return SetupSheet.render(new Game(Scenario.parse(s.source)), 1600, flip, bare, lit);
      return previews.computeIfAbsent("sheet|" + s.code + "|" + s.name + "|" + flip + bare, k -> SetupSheet.render(new Game(Scenario.parse(s.source)), 1600, flip, bare, Collections.emptyList()));
    }
    if (!lit.isEmpty()) return BoardCanvas.preview(new Game(Scenario.parse(s.source)), 1600, flip, fs, fsecs, tilt, bare, lit);   // a tour step: not kept
    return previews.computeIfAbsent(s.code + "|" + s.name + "|" + side + "|" + secs + "|" + flip + tilt + bare, k -> BoardCanvas.preview(new Game(Scenario.parse(s.source)), 1600, flip, fs, fsecs, tilt, bare));
  }
  /** The battlefield laid out as the preview picture is now (for the hover cards); null in the Guest Module (a picture from the web). */
  static BufferedImage vassalLogo;
  static boolean vassalLogoTried;
  /** Vassal's own logo, from its engine (null in a build without it): the VIEW button's way back to the battlefield. */
  static BufferedImage vassalLogo() {
    if (!vassalLogoTried) { vassalLogoTried = true; try { java.net.URL u = ScenarioBrowser.class.getClassLoader().getResource("images/VASSAL-256x256.png"); if (u != null) vassalLogo = javax.imageio.ImageIO.read(u); } catch (Exception e) { vassalLogo = null; } }
    return vassalLogo;
  }
  BoardCanvas probeFor(Scenario s) {
    if (Edition.GUEST || s == null) return null;
    JRadioButton top = sideButtons.get(TOP); boolean flip = (top != null && top.isSelected()) != swapView;
    if (sheetView) { BoardCanvas bc = SetupSheet.probe(new Game(Scenario.parse(s.source)), 1600, flip); bc.noPieces = terrainOnly; return bc; }
    return BoardCanvas.previewCanvas(new Game(Scenario.parse(s.source)), 1600, flip, previewTilt, terrainOnly);
  }

  // ---- the map tours (core standard "The scenario browser": Units, Leaders, Terrain, Objectives, as CCN UE's chooser)
  final JButton[] tourButtons = new JButton[Tour.NAMES.length];
  final JPanel lowerCards = new JPanel(new CardLayout());
  JSplitPane split;
  int tourMode = -1, tourIdx; List<Tour.Step> tourSteps = Collections.emptyList();
  final JEditorPane tourText = new JEditorPane("text/html", "");
  final JButton tourBack = new Flat(I18n.t("ui.panel.tourBack")), tourNext = new Flat(I18n.t("ui.panel.tourNext")), tourClose = new Flat(I18n.t("ui.panel.tourEnd"));
  /** Back, Next and End tour in fixed places (core FixedButtons, v0.173.0; Mark, 30 Dec 2026, the objectives tour his
   *  example): Back greyed on the first page, Next greyed on the last, End tour in a place of its own. */
  final ccue.ui.FixedButtons tourPlaces = new ccue.ui.FixedButtons();
  void placeTourButtons() {
    tourPlaces.begin("browserTour", GamePanel.answersLeft)
        .place("back", I18n.t("ui.panel.tourBack")).place("next", I18n.t("ui.panel.tourNext")).place("end", I18n.t("ui.panel.tourEnd"));
    tourPlaces.put("back", tourBack).put("next", tourNext).put("end", tourClose);
    tourPlaces.done();
  }
  JComponent tourCard() {
    JPanel p = new JPanel(new BorderLayout(10, 6)); p.setOpaque(false);
    for (JEditorPane ep : new JEditorPane[] { tourText }) { ep.setEditable(false); ep.setOpaque(false); ep.setBorder(null);
      ep.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE); ep.setFont(new JLabel().getFont()); ep.setForeground(INK); }
    JScrollPane ts = new JScrollPane(tourText); ts.setBorder(null); ts.setOpaque(false); ts.getViewport().setOpaque(false); ts.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    p.add(ts, BorderLayout.CENTER);
    tourBack.addActionListener(e -> tourGo(tourIdx - 1)); tourNext.addActionListener(e -> tourGo(tourIdx + 1)); tourClose.addActionListener(e -> endTour());
    for (JButton b : new JButton[] { tourBack, tourNext, tourClose }) b.setBorder(new EmptyBorder(5, 10, 5, 10));
    p.add(tourPlaces, BorderLayout.SOUTH);
    return p;
  }
  void startTour(int mode) {
    if (selected == null || Edition.GUEST) return;
    if (listOn) setList(false);
    tourMode = mode; tourSteps = Tour.steps(new Game(Scenario.parse(selected.source)), mode);
    ((CardLayout) lowerCards.getLayout()).show(lowerCards, "tour");
    tourGo(0);
  }
  List<Board.Hex> tourLit() { return tourMode < 0 || tourIdx >= tourSteps.size() ? Collections.emptyList() : tourSteps.get(tourIdx).lit; }
  void tourGo(int i) {
    if (tourSteps.isEmpty()) { endTour(); return; }
    if (i >= tourSteps.size()) { endTour(); return; }
    tourIdx = Math.max(0, i); Tour.Step st = tourSteps.get(tourIdx);
    tourText.setText("<html><body>" + I18n.t("ui.browser.tours.step", I18n.t("ui.browser.tours." + Tour.NAMES[tourMode]), tourIdx + 1, tourSteps.size(), st.text)
        + (st.card.isEmpty() ? "" : "<table cellpadding=5 cellspacing=0 bgcolor='#f6f0dc' style='margin-top:5px;border:1px solid #8c7a52'><tr><td>" + st.card + "</td></tr></table>") + "</body></html>");
    tourText.setCaretPosition(0);
    tourBack.setEnabled(tourIdx > 0); tourNext.setEnabled(tourIdx < tourSteps.size() - 1);   // Next greyed on the last page: two presses never end the tour
    placeTourButtons();
    BufferedImage im = previewImage(selected); preview.replaceImage(im); if (big != null) big.replaceImage(im);
    lowerCards.revalidate(); lowerCards.repaint();
  }
  void endTour() {
    if (tourMode < 0) return;
    tourMode = -1; tourSteps = Collections.emptyList();
    ((CardLayout) lowerCards.getLayout()).show(lowerCards, "details");
    if (selected != null) { BufferedImage im = previewImage(selected); preview.replaceImage(im); if (big != null) big.replaceImage(im); }
  }
  void refreshPreview() { if (selected != null) { BufferedImage im = previewImage(selected); preview.setImage(im); preview.probe = probeFor(selected); if (big != null) { big.replaceImage(im); big.probe = preview.probe; } if (listOn) pieces.show(new Game(Scenario.parse(selected.source))); } }

  // ---- the map's switches (core standard "The scenario browser", the map; core MapButtons and PiecesList, v0.157.0):
  // under the zoom buttons the other side's view, tilted or flat, Terrain only, the Game pieces list and saving it, and
  // the battlefield in its own window, each named on hover and acting on the press
  boolean swapView, previewTilt, terrainOnly, listOn;
  /** GMT's view: the battle drawn as the scenario book prints its maps (core SheetMap), for this Vassal session. */
  static boolean sheetView;
  final ScenarioPieces pieces = new ScenarioPieces();
  final JPanel previewCards = new JPanel(new CardLayout());
  /** The battlefield in its own window (core BattlefieldWindow), with the same switches less the list; null when closed. */
  FitImage big;
  void mapChanged() {
    if (selected == null) return;
    BufferedImage im = previewImage(selected); preview.replaceImage(im); preview.probe = probeFor(selected); if (big != null) { big.replaceImage(im); big.probe = preview.probe; }
    repaintButtons();
  }
  void repaintButtons() { if (preview.buttons != null) preview.buttons.repaint(); if (listButtons != null) listButtons.repaint(); if (big != null && big.buttons != null) big.buttons.repaint(); }
  ccue.ui.MapButtons listButtons;
  final ccue.ui.MapButtons.Host mapHost = new ccue.ui.MapButtons.Host() {
    @Override public void press(ccue.ui.MapButtons.Kind k) {
      switch (k) {
        case SWAP: swapView = !swapView; mapChanged(); break;
        case VIEW: sheetView = !sheetView; mapChanged(); break;
        case TILT: previewTilt = !previewTilt; mapChanged(); break;
        case TERRAIN_ONLY: terrainOnly = !terrainOnly; mapChanged(); break;
        case LIST: setList(!listOn); break;
        case SAVE_LIST: if (selected != null) ScenarioPieces.save(ScenarioBrowser.this, new Game(Scenario.parse(selected.source))); break;
        case WINDOW: toggleWindow(); break;
        default:
      }
    }
    @Override public boolean enabled(ccue.ui.MapButtons.Kind k) {
      if (selected == null) return false;
      switch (k) {
        case TILT: return !Edition.GUEST && !sheetView;   // the printed sheet is flat
        case SWAP: case VIEW: case TERRAIN_ONLY: return !Edition.GUEST;   // the Guest's map is a picture from commandsandcolors.net
        case SAVE_LIST: return listOn;
        default: return true;
      }
    }
    @Override public boolean on(ccue.ui.MapButtons.Kind k) { return k == ccue.ui.MapButtons.Kind.LIST && listOn || k == ccue.ui.MapButtons.Kind.TILT && previewTilt; }
    @Override public boolean terrainOnly() { return terrainOnly; }
    @Override public boolean sheetShown() { return sheetView; }
    @Override public BufferedImage vassalLogo() { return ScenarioBrowser.vassalLogo(); }
    @Override public boolean tilted() { return previewTilt; }
    @Override public boolean windowOpen() { return big != null; }
    @Override public String tip(ccue.ui.MapButtons.Kind k) {
      switch (k) {
        case SWAP: return ccue.ui.Tip.wrap(I18n.t("ui.browser.btn.swap"));
        case VIEW: return ccue.ui.Tip.wrap(I18n.t(sheetView ? "ui.browser.btn.toVassal" : "ui.browser.btn.toGmt"));
        case TILT: return ccue.ui.Tip.wrap(I18n.t(previewTilt ? "ui.browser.btn.flat" : "ui.browser.btn.tilt"));
        case TERRAIN_ONLY: return ccue.ui.Tip.wrap(I18n.t(terrainOnly ? "ui.browser.btn.showPieces" : "ui.browser.btn.terrainOnly"));
        case LIST: return ccue.ui.Tip.wrap(I18n.t(listOn ? "ui.browser.btn.listOff" : "ui.browser.btn.listOn"));
        case SAVE_LIST: return ccue.ui.Tip.wrap(I18n.t(listOn ? "ui.browser.btn.savePieces" : "ui.browser.btn.savePiecesOff"));
        case WINDOW: return ccue.ui.Tip.wrap(I18n.t(big != null ? "ui.battleWin.backTip" : "ui.battleWin.openTip"));
        default: return null;
      }
    }
  };
  void setList(boolean on) {
    listOn = on;
    if (on && selected != null) pieces.show(new Game(Scenario.parse(selected.source)));
    ((CardLayout) previewCards.getLayout()).show(previewCards, on ? "list" : "map");
    repaintButtons();
  }
  void toggleWindow() {
    if (big != null) { ccue.ui.BattlefieldWindow.close(true); return; }
    big = new FitImage(); big.probe = preview.probe;
    big.setButtons(new ccue.ui.MapButtons(mapHost, ccue.ui.MapButtons.Kind.SWAP, ccue.ui.MapButtons.Kind.VIEW, ccue.ui.MapButtons.Kind.TILT, ccue.ui.MapButtons.Kind.TERRAIN_ONLY, ccue.ui.MapButtons.Kind.WINDOW));
    if (selected != null) big.setImage(previewImage(selected));
    ccue.ui.BattlefieldWindow.show(SwingUtilities.getWindowAncestor(this), big, selected == null ? "" : name(selected), () -> { big = null; repaintButtons(); });
    repaintButtons();
  }
  /** The Game pieces card: its zoom buttons, the list, and the same switches beside it. */
  JComponent listCard() {
    JPanel p = new JPanel(new BorderLayout(4, 4)); p.setOpaque(false);
    JPanel zoom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0)); zoom.setOpaque(false);
    JButton out = new Flat("\u2212"), in = new Flat("+"), fit = new Flat("\u2922");
    out.setToolTipText(I18n.t("ui.aidview.out")); in.setToolTipText(I18n.t("ui.aidview.in")); fit.setToolTipText(I18n.t("ui.aidview.whole"));
    out.addActionListener(e -> pieces.zoomBy(1 / 1.2)); in.addActionListener(e -> pieces.zoomBy(1.2)); fit.addActionListener(e -> pieces.fitZoom());
    zoom.add(out); zoom.add(in); zoom.add(fit);
    JScrollPane sp = new JScrollPane(pieces); sp.getVerticalScrollBar().setUnitIncrement(24); sp.setBorder(BorderFactory.createLineBorder(new Color(0x8c7a52)));
    listButtons = new ccue.ui.MapButtons(mapHost, ccue.ui.MapButtons.Kind.SWAP, ccue.ui.MapButtons.Kind.VIEW, ccue.ui.MapButtons.Kind.TILT, ccue.ui.MapButtons.Kind.TERRAIN_ONLY, ccue.ui.MapButtons.Kind.LIST, ccue.ui.MapButtons.Kind.SAVE_LIST, ccue.ui.MapButtons.Kind.WINDOW);
    JPanel east = new JPanel(new BorderLayout()); east.setOpaque(false); east.setBorder(new EmptyBorder(100, 2, 0, 2)); east.add(listButtons, BorderLayout.NORTH);
    p.add(zoom, BorderLayout.NORTH); p.add(sp, BorderLayout.CENTER); p.add(east, BorderLayout.EAST);
    return p;
  }

  static final class Item {
    final Scenario s; final String round; final ccue.tournament.Schedule t; final ccue.tournament.Schedule.Round r;
    Item(Scenario s) { this(s, null, null, null); }
    /** A scenario listed under a tournament, with its round ("Round 1", "Final"…). */
    Item(Scenario s, String round, ccue.tournament.Schedule t, ccue.tournament.Schedule.Round r) { this.s = s; this.round = round; this.t = t; this.r = r; }
    String shown() { return round == null ? name(s) : round + " · " + name(s); }
    BrowserLook.Row row() {
      return new BrowserLook.Row() {
        public String code() { return s.code; }
        public String name() { return shown(); }
        public String year() { int y = Scenarios.year(s); return y == 0 ? "" : y > 0 ? String.valueOf(y) : Scenarios.yearText(y); }   // all AD: the year alone
        public boolean community() { return designer(s) != null; }
        public boolean ready() { return s.ready(); }
      };
    }
    @Override public String toString() { return (s.code.isEmpty() ? "" : s.code + " – ") + shown() + (s.date.isEmpty() ? "" : " (" + date(s) + ")") + (s.ready() ? "" : "  ⚠"); }
  }
  /** A community scenario's designer (its designer: line, else from its collection), or null for GMT's. */
  static String designer(Scenario s) { return ScenarioGroups.designer(s.collection, s.designer); }

  void rebuild() {
    if (rebuilding) return;
    String q = search.getText().trim().toLowerCase(Locale.ROOT);
    DefaultMutableTreeNode root = new DefaultMutableTreeNode(I18n.t("ui.browser.scenarios"));
    Map<String, DefaultMutableTreeNode> groups = new LinkedHashMap<>();
    DefaultMutableTreeNode first = null, keep = null;
    List<Scenario> sorted = new ArrayList<>(all);
    int by = groupBy.getSelectedIndex();
    sorted.sort(Comparator.comparing((Scenario s) -> groupKey(s, by)).thenComparing(s -> by == 2 ? String.format("%06d", Scenarios.year(s) + 10000) : s.code));
    int shown = 0, ready = 0;
    for (Scenario s : all) if (s.ready()) ready++;
    // By tournament (core standard, Mark 30 Dec 2026): each tournament a heading with its twisty, its rounds' battles in
    // round order; with nothing chosen yet it opens at the player's current round
    boolean byTour = by == ccue.ui.ScenarioGroups.BY_TOURNAMENT;
    DefaultMutableTreeNode opening = null;
    if (byTour) for (ccue.tournament.Schedule t : Tournaments.schedules()) {
      DefaultMutableTreeNode tn = null;
      ccue.tournament.Schedule.Round cr = tourBar.currentRound(t); String cur = cr == null ? null : cr.id;
      for (ccue.tournament.Schedule.Round r : t.rounds) {
        Scenario s = null; for (Scenario x : all) if (x.code.equals(r.scenario)) s = x;
        if (s == null || (!s.ready() && !notReadyToo.isSelected())) continue;
        String round = tourBar.roundLabel(r.id);
        String hay = (round + " " + s.code + " " + s.name + " " + name(s) + " " + t.name + " " + t.id + " " + s.collection).toLowerCase(Locale.ROOT);
        if (!q.isEmpty() && !hay.contains(q)) continue;
        if (tn == null) { tn = new DefaultMutableTreeNode(tourBar.heading(t)); root.add(tn); }
        DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(new Item(s, round, t, r));
        tn.add(leaf); shown++;
        if (first == null) first = leaf;
        if (tourItem != null && keep == null && tourItem.t.id.equals(t.id) && tourItem.r.id.equals(r.id)) keep = leaf;
        if (tourItem == null && opening == null && r.id.equals(cur)) opening = leaf;
      }
    }
    for (Scenario s : sorted) {
      if (byTour) break;
      if (!s.ready() && !notReadyToo.isSelected()) continue;
      if (!communityToo.isSelected() && designer(s) != null) continue;
      if (formatFilter.getSelectedIndex() > 0 && format(s) != formatFilter.getSelectedIndex()) continue;
      if (lengthFilter.getSelectedIndex() > 0 && length(s) != lengthFilter.getSelectedIndex()) continue;
      if (!RuleTypes.matches(s, ruleFilter)) continue;
      String hay = (s.code + " " + s.name + " " + name(s) + " " + s.date + " " + s.commander.values() + " " + s.collection + " " + s.designer + " " + s.sideName.values() + " " + String.join(" ", s.specialRules)).toLowerCase(Locale.ROOT);
      if (!q.isEmpty() && !hay.contains(q)) continue;
      DefaultMutableTreeNode g = groups.computeIfAbsent(groupKey(s, by), k -> { DefaultMutableTreeNode n = new DefaultMutableTreeNode(groupLabel(k, by)); root.add(n); return n; });
      DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(new Item(s));
      g.add(leaf); shown++;
      if (first == null) first = leaf;
      if (selected != null && tourItem == null && s.source.equals(selected.source)) keep = leaf;
    }
    count.setText(I18n.t("ui.browser.count", shown, ready, all.size()));
    tree.setModel(new DefaultTreeModel(root));
    // every section closed at the start of a session; those the player opens stay open while it lasts; a search or a
    // rule filter opens them all
    boolean openAll = !q.isEmpty() || !ruleFilter.isEmpty();
    rebuilding = true;
    DefaultMutableTreeNode pick = keep != null ? keep : opening != null ? opening : first;
    if (!byTour) tourItem = null;
    try {
      for (int i = 0; i < root.getChildCount(); i++) { DefaultMutableTreeNode gn = (DefaultMutableTreeNode) root.getChildAt(i); if (openAll || (byTour && pick != null && pick.getParent() == gn) || openSections.contains(by + "|" + gn.getUserObject())) tree.expandPath(new TreePath(gn.getPath())); }
      if (pick != null) { tree.setExpandsSelectedPaths(keep != null); tree.setSelectionPath(new TreePath(pick.getPath())); tree.setExpandsSelectedPaths(true); if (pick == first) tree.scrollRowToVisible(0); else tree.scrollPathToVisible(new TreePath(pick.getPath())); }
    } finally { rebuilding = false; }
    if (pick != null) { Item it = (Item) pick.getUserObject(); if (it.s != selected || preview.im == null || (it.t != null) != (tourItem != null)) select(it); }
    else { selected = null; preview.setImage(null); heading.setText(""); details.setText("<html><body>" + I18n.t("ui.browser.noMatch") + "</body></html>"); showBox(null); start.setEnabled(false); }
  }

  /** Sort/group key for a scenario under the chosen grouping: by box and designer (core ScenarioGroups: GMT's boxes in
   *  order, other GMT, community by designer ✎), armies, or century. */
  static String groupKey(Scenario s, int by) {
    switch (by) {
      case 1: { List<String> a = new ArrayList<>(); for (Side sd : Side.values()) a.add(army(s, sd)); Collections.sort(a); return String.join(I18n.t("ui.browser.versus"), a); }
      case 2: return ScenarioGroups.yearKey(Scenarios.year(s));
      default: return GROUPS.boxKey(s.collection, designer(s), ccsbue.engine.ScenarioWriter.saved(s) ? I18n.t("ui.browser.myScenarios") : null);   // the player's own (Save scenario, New scenario), last
    }
  }
  static String groupLabel(String k, int by) {
    if (by == 0) return ScenarioGroups.label(k);
    if (by == 2) return k.equals("~") ? I18n.t("ui.browser.other") : I18n.t("ui.browser.century", ScenarioGroups.yearLabel(k, Scenarios::yearText, I18n.t("ui.browser.other")));
    return k;
  }

  /** New scenario (Full module only): opens the editor on a scenario text, or on a blank battlefield (null). */
  public static java.util.function.Consumer<String> onNewScenario;
  void newScenario() {
    if (onNewScenario == null) return;
    if (selected == null) { onNewScenario.accept(null); return; }
    Object[] opts = { I18n.t("ui.browser.newBlank"), I18n.t("ui.browser.newCopy", I18n.has("scen." + selected.code + ".name") ? I18n.t("scen." + selected.code + ".name") : selected.name) };
    int k = JOptionPane.showOptionDialog(this, I18n.t("ui.browser.newFrom"), I18n.t("ui.browser.newScenario"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[1]);
    if (k < 0) return;
    onNewScenario.accept(k == 0 ? null : selected.source);
  }
  /** Presses Start, when it can be pressed (Start here's battle begins at once, core v0.167.0). */
  public void pressStart() { if (start.isEnabled()) start.doClick(); }
  /** Start here's battle step (core StartHere): this battle picked, a side at random, against the computer, here. */
  public void firstBattle(String code) {
    for (Scenario s : all) if (s.code.equals(code)) { selected = s; break; }
    rebuild();
    JRadioButton rnd = sideButtons.get(RANDOM); if (rnd != null) rnd.doClick();
    if (opponent.getItemCount() > 1) opponent.setSelectedIndex(1);
    JRadioButton here = whereButtons.get(HERE); if (here != null) here.doClick();
    syncMode();
  }
  // ---------------------------------------------------------------- tournaments (core ccue.tournament, TournamentBar)
  /** Who this player is in the selected tournament, the step they need, and which of a match's games. */
  final ccue.ui.TournamentBar tourBar = new ccue.ui.TournamentBar(Tournaments.P, new ccue.ui.TournamentBar.Host() {
    public void changed() { tournamentsChanged(); }
    public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
  });
  final JLabel lockNote = new JLabel();
  /** The tournament round selected in the list, or null. */
  Item tourItem;
  /** Shows the tournament part again (after a sign-in, or a name entered). */
  public void tournamentsChanged() { if (tourItem != null) select(tourItem); }
  /** Schedule key for hidden hands (the game option is NO_HIDDEN_HANDS when they are off). */
  public static final String HIDDEN_HANDS = "HIDDEN_HANDS";
  /** A row of the list: a scenario, or a tournament round with its panel and the tournament's settings. */
  void select(Item it) { tourItem = it.t == null ? null : it; select(it.s); }
  /** The game this player plays in the selected tournament round, or null. */
  ccue.tournament.Schedule.Slot slot() { return tourItem == null ? null : tourBar.slot(); }
  /** What the selected round presets for this player's game (core Schedule.locks), or null. */
  ccue.tournament.Schedule.Locks locks() { return tourItem == null ? null : tourBar.locks(); }
  Boolean preset(String key) { ccue.tournament.Schedule.Locks l = locks(); return l == null ? null : l.value(key); }
  Map<String, JCheckBox> presettable() {
    Map<String, JCheckBox> m = new LinkedHashMap<>();
    m.put(ccue.tournament.Schedule.SECURE_DICE, secureDice); m.put("TOUCH_MOVE", touchMove); m.put(Game.CONFIRM_ROLLS, confirmRolls);
    m.put(PLAY_MANUAL, playManual); if (hiddenHandsOffered) m.put(HIDDEN_HANDS, hiddenHands);
    return m;
  }
  final Set<JCheckBox> tourLocked = new HashSet<>();
  /** The tournament's settings on the settings row: exactly what the round presets is locked (padlock note), the side
   *  as paired; the rest stays the player's. */
  void applyLock() {
    ccue.tournament.Schedule.Slot sl = slot();
    for (JCheckBox b : tourLocked) { b.setEnabled(true); b.setToolTipText(null); }
    tourLocked.clear();
    for (Map.Entry<String, JRadioButton> e : sideButtons.entrySet()) {
      String k = e.getKey(); JRadioButton rb = e.getValue();
      if (sl == null) { if (!rb.isEnabled() && rb.getToolTipText() != null && rb.getToolTipText().equals(I18n.t("ui.tourn.lockedSide"))) { rb.setEnabled(true); rb.setToolTipText(RANDOM.equals(k) ? tip(I18n.t("ui.browser.side.randomTip")) : null); } continue; }
      boolean ok = sl.side == null ? TOP.equals(k) || BOTTOM.equals(k) : k.equals(ccue.tournament.Schedule.TOP.equals(sl.side) ? TOP : BOTTOM);
      rb.setEnabled(ok); rb.setToolTipText(ok ? null : I18n.t("ui.tourn.lockedSide"));
    }
    if (sl != null) {
      String want = sl.side == null ? null : ccue.tournament.Schedule.TOP.equals(sl.side) ? TOP : BOTTOM;
      JRadioButton w = want == null ? null : sideButtons.get(want);
      if (w != null) w.doClick();
      else if (!sideButtons.get(TOP).isSelected() && !sideButtons.get(BOTTOM).isSelected()) sideButtons.get(TOP).doClick();
      if (opponent.getItemCount() > 0) { opponent.setSelectedIndex(0); opponent.setEnabled(false); }
      ccue.tournament.Schedule.Locks l = locks();
      lockNote.setText("\uD83D\uDD12 " + I18n.t(l != null && l.all() ? "ui.tourn.lockedAll" : "ui.tourn.locked", tourItem.t.id, tourItem.round));
      lockNote.setVisible(true);
    } else lockNote.setVisible(false);
    for (Map.Entry<String, JCheckBox> e : presettable().entrySet()) {
      Boolean v = preset(e.getKey());
      if (v == null) continue;
      JCheckBox b = e.getValue();
      b.setSelected(v); b.setEnabled(false); b.setToolTipText(I18n.t("ui.tourn.lockedSetting")); tourLocked.add(b);
    }
    if (secureDice.isSelected() && !tourLocked.contains(playManual)) { playManual.setSelected(false); playManual.setEnabled(false); }   // Manual is never with the online dice
    else if (!secureDice.isSelected() && !tourLocked.contains(playManual)) playManual.setEnabled(true);
    if (Boolean.TRUE.equals(preset(ccue.tournament.Schedule.SECURE_DICE)) && !Fair.serviceAvailable()) { start.setEnabled(false); start.setToolTipText(I18n.t("ui.tourn.needsDice")); }
  }

  void select(Scenario s) {
    if (tourMode >= 0 && s != selected) endTour();
    selected = s; soloEnable(); seatsEnable(); optionalEnable();
    updateStart();
    SwingUtilities.invokeLater(() -> { if (split != null) ccue.ui.BrowserMapFit.fit(split); });   // the map as large as this battle's picture allows
    online.setEnabled(BattleNotes.scenarioUrl(s) != null);
    for (Map.Entry<String, JRadioButton> e : sideButtons.entrySet()) e.getValue().setText(sideText(e.getKey(), s));
    preview.setImage(previewImage(s)); preview.probe = probeFor(s); if (big != null) { big.setImage(previewImage(s)); big.probe = preview.probe; }
    if (listOn) pieces.show(new Game(Scenario.parse(s.source)));
    repaintButtons();
    String d = designer(s);
    heading.setText("<html><span style='font-size:15pt'><b>" + BattleNotes.esc(name(s)) + "</b></span>" + (s.date.isEmpty() ? "" : " &nbsp;" + BattleNotes.esc(date(s)))
        + "<br><font color='#6b5a3a'>" + BattleNotes.esc(s.code) + " · " + BattleNotes.esc(d != null ? "✎ " + d + " " + I18n.t("ui.browser.communityLabel") : ScenarioGroups.boxName(s.collection)) + "</font></html>");
    tourBar.show(tourItem == null ? null : tourItem.t, tourItem == null ? null : tourItem.r, s.code, tourItem == null ? null : tourItem.round);
    tourBar.setVisible(tourItem != null);
    applyLock();
    StringBuilder sb = new StringBuilder("<html><body>");
    if (tourItem != null && tourItem.s == s) sb.append(tourBar.panelHtml());
    if (!s.ready()) {
      sb.append("<font color='#a01010'><b>").append(I18n.t("ui.notes.notReady")).append("</b></font><ul style='margin-left:14px'>");
      for (String p : s.problems) sb.append("<li><font size=2>").append(BattleNotes.esc(p)).append("</font></li>");
      sb.append("</ul>");
    }
    for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
      sb.append("<b>").append(BattleNotes.esc(army(s, sd))).append("</b>");
      String cmd = s.commander.get(sd);
      if (cmd != null && !cmd.isEmpty() && !cmd.equalsIgnoreCase("unknown")) sb.append(" — ").append(BattleNotes.esc(cmd));
      int units = 0; for (Scenario.UnitDef u : s.units) if (u.side == sd) units++;
      if (Edition.GUEST) { java.util.regex.Matcher um = java.util.regex.Pattern.compile("(?m)^#units " + sd.name() + " (\\d+)").matcher(s.source); if (um.find()) units = Integer.parseInt(um.group(1)); }   // #20: the browse catalogue's count
      sb.append(": ").append(I18n.t(s.first == sd ? "ui.browser.cardsFirst" : "ui.browser.cards", s.cards.getOrDefault(sd, 0), units)).append("<br>");
    }
    sb.append(I18n.t("ui.browser.victory", s.banners)).append("<br>");
    if (!s.specialRules.isEmpty()) {
      sb.append(I18n.t("ui.browser.specialRules")).append("<ul style='margin-left:14px'>");
      for (int i = 0; i < s.specialRules.size(); i++) sb.append("<li>").append(BattleNotes.esc(I18n.text().scenarioPart(s, "rule." + (i + 1)))).append("</li>");
      sb.append("</ul>");
    }
    sb.append("</body></html>");
    details.setText(sb.toString()); details.setCaretPosition(0);
    showBox(s);
  }
  /** The GMT box a scenario comes from (its cover opens its GMT page) and the other boxes it needs; nothing for
   *  community scenarios and magazines. */
  void showBox(Scenario s) {
    boxPanel.removeAll();
    Boxes.Box b = Boxes.of(s);
    if (b != null) {
      JPanel in = new JPanel(new BorderLayout(0, 4)); in.setOpaque(false);
      in.add(Boxes.coverLabel(b, 120), BorderLayout.NORTH);
      StringBuilder t = new StringBuilder("<html><div style='width:110px'><font size=2>").append(I18n.t("ui.box.from", b.title()));
      List<Boxes.Box> need = b.needs();
      if (!need.isEmpty()) { t.append("<br>").append(I18n.t("ui.box.needs")); for (Boxes.Box x : need) t.append("<br>• ").append(x.title()); }
      if (b.id.equals("exp5")) t.append("<br>• ").append(I18n.t("ui.box.secondMap"));   // GMT: Epic needs a second mounted map
      in.add(new JLabel(t.append("</font></div></html>").toString()), BorderLayout.CENTER);
      boxPanel.add(in, BorderLayout.NORTH);
    }
    boxPanel.revalidate(); boxPanel.repaint();
  }
}
