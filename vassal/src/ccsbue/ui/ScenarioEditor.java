// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.Side;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Board.Terrain;
import ccsbue.engine.Game;
import ccsbue.engine.Scenario;
import ccsbue.engine.ScenarioWriter;
import ccsbue.engine.Types.Kind;
import ccsbue.engine.Types.LeaderKind;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * New scenario (core standards "Save scenario and New scenario", register scenario.new; Full module only), as Medieval
 * UE 0.0.90's editor (from CCA UE and CCN UE 0.1.212): the scenario's own text edited with tools on its battlefield. A
 * click with the chosen tool paints terrain (with the tile the module's scenarios most often give it), places a unit, a
 * Leader or a side's command tent, names a hex or clears it; the header and each side's settings (name, cards, Dragon
 * cards, Honor & Fortune tokens, commander, block colour, who moves first) are fields; the whole text stays open to edit
 * under Scenario text…. Save writes it to the player's own folder, listed under My scenarios (as Save scenario). Every
 * change is read back by the scenario reader, so what is saved plays. Samurai Battles' lines: "side: TOP Takeda cards=5
 * dragons=3 honor=5 first colour=red", "unit: TOP SSP 3,3 art=Red-SSp2.png", "leader: TOP MOUNTED 5,3 name=Takeda_Shingen
 * art=Red-MountedLeader.png", "tent: TOP 6,1". A new piece's art is the one the module's scenarios most often give that
 * kind in that block colour.
 */
public final class ScenarioEditor extends JDialog {
  /** Writes a finished scenario's text; returns where it went (or throws). */
  public interface Saver { String save(String code, String text) throws Exception; }

  /** A blank battlefield: the standard board, two sides, five banners. */
  public static final String BLANK = "code: NEW\nname: New scenario\ndate: \nboard: 12 11\n"
      + "side: TOP Red cards=5 dragons=3 honor=5 first colour=red\nside: BOTTOM Blue cards=5 dragons=3 honor=5 colour=blue\nbanners: 5\n";
  static final String[] COLOURS = { "red", "blue", "gray", "brown", "tan", "purple", "green", "orange" };

  final List<String> lines = new ArrayList<>();
  final Saver saver; final String designer;
  final JLabel board = new JLabel(); final JLabel status = new JLabel(" ");
  BoardCanvas probe; Game shown;
  final JComboBox<String> tool = new JComboBox<>();
  final JComboBox<Terrain> terrainBox = new JComboBox<>();
  final JComboBox<Side> sideBox = new JComboBox<>(Side.values());
  final JComboBox<Kind> kindBox = new JComboBox<>(Kind.values());
  final JComboBox<LeaderKind> leaderKindBox = new JComboBox<>(LeaderKind.values());
  final JTextField leaderName = new JTextField(12);
  final JTextField nameF = new JTextField(20), dateF = new JTextField(12), byF = new JTextField(14);
  final JSpinner banners = new JSpinner(new SpinnerNumberModel(5, 1, 30, 1));
  final Map<Side, JTextField> sideName = new EnumMap<>(Side.class), commander = new EnumMap<>(Side.class);
  final Map<Side, JComboBox<String>> colour = new EnumMap<>(Side.class);
  final Map<Side, JSpinner> cards = new EnumMap<>(Side.class), dragons = new EnumMap<>(Side.class), honor = new EnumMap<>(Side.class);
  final Map<Side, JRadioButton> first = new EnumMap<>(Side.class);
  boolean loading;

  static final String T_TERRAIN = "terrain", T_UNIT = "unit", T_LEADER = "leader", T_TENT = "tent", T_LABEL = "label", T_ERASE = "erase";

  public ScenarioEditor(Window owner, String text, String designer, Saver saver) {
    super(owner, I18n.t("ui.editor.title"), ModalityType.MODELESS);
    this.saver = saver; this.designer = designer == null ? "" : designer;
    for (String l : text.replace("\r", "").split("\n")) lines.add(l);
    setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    JPanel root = new JPanel(new BorderLayout(8, 8)); root.setBorder(new EmptyBorder(8, 8, 8, 8)); setContentPane(root);
    root.add(header(), BorderLayout.NORTH);
    root.add(tools(), BorderLayout.WEST);
    board.setHorizontalAlignment(SwingConstants.CENTER); board.setVerticalAlignment(SwingConstants.TOP);
    JScrollPane sp = new JScrollPane(board); sp.setBorder(BorderFactory.createLineBorder(new Color(0x8c7a52)));
    root.add(sp, BorderLayout.CENTER);
    JPanel south = new JPanel(new BorderLayout(8, 0));
    south.add(status, BorderLayout.CENTER);
    JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    JButton textB = new ccue.ui.ReadableButton(I18n.t("ui.editor.text")); textB.setName("editor.text"); textB.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.editor.textTip"))); textB.addActionListener(e -> editText());
    JButton saveB = new ccue.ui.ReadableButton(I18n.t("ui.editor.save")); saveB.setName("editor.save"); saveB.addActionListener(e -> save());
    JButton closeB = new ccue.ui.ReadableButton(I18n.t("ui.editor.close")); closeB.setName("editor.close"); closeB.addActionListener(e -> dispose());
    btns.add(textB); btns.add(saveB); btns.add(closeB);
    south.add(btns, BorderLayout.EAST);
    root.add(south, BorderLayout.SOUTH);
    board.addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { click(e); } });
    setSize(Math.min(1400, Toolkit.getDefaultToolkit().getScreenSize().width - 40), Math.min(900, Toolkit.getDefaultToolkit().getScreenSize().height - 60));
    loadFields(); render();
    setLocationRelativeTo(owner);
  }

  // ------------------------------------------------------------------ the panels

  JComponent header() {
    JPanel p = new JPanel(new GridBagLayout()); GridBagConstraints c = new GridBagConstraints(); c.insets = new Insets(2, 4, 2, 4); c.anchor = GridBagConstraints.WEST;
    c.gridy = 0; c.gridx = 0;
    JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));   // the header on a row of its own, so the side rows keep their columns
    for (Object[] f : new Object[][] { { "ui.scenario.name", nameF }, { "ui.editor.date", dateF }, { "ui.scenario.designer", byF }, { "ui.editor.banners", banners } }) {
      top.add(new JLabel(I18n.t((String) f[0]))); top.add((JComponent) f[1]);
    }
    c.gridwidth = GridBagConstraints.REMAINDER; p.add(top, c); c.gridwidth = 1;
    ButtonGroup fg = new ButtonGroup();
    for (Side s : new Side[] { Side.TOP, Side.BOTTOM }) {
      c.gridy++; c.gridx = 0;
      JLabel l = new JLabel(I18n.t(s == Side.TOP ? "ui.editor.top" : "ui.editor.bottom")); l.setFont(l.getFont().deriveFont(Font.BOLD)); p.add(l, c);
      JTextField sn = new JTextField(9); sideName.put(s, sn);
      JComboBox<String> col = new JComboBox<>(COLOURS); col.setRenderer(keyRenderer("ui.editor.colour.")); colour.put(s, col);
      JSpinner cs = new JSpinner(new SpinnerNumberModel(5, 1, 10, 1)); cards.put(s, cs);
      JSpinner dr = new JSpinner(new SpinnerNumberModel(3, 0, 10, 1)); dr.setToolTipText(I18n.t("ui.editor.dragonsTip")); dragons.put(s, dr);
      JSpinner hn = new JSpinner(new SpinnerNumberModel(5, 0, 20, 1)); hn.setToolTipText(I18n.t("ui.editor.honorTip")); honor.put(s, hn);
      JTextField cm = new JTextField(10); commander.put(s, cm);
      JRadioButton fr = new JRadioButton(I18n.t("ui.editor.first")); fg.add(fr); first.put(s, fr);
      c.gridx = 1; sn.setToolTipText(I18n.t("ui.editor.sideName")); sn.setMinimumSize(sn.getPreferredSize()); p.add(sn, c); c.gridx++;
      add(p, c, I18n.t("ui.editor.colour"), col); add(p, c, I18n.t("ui.editor.cards"), cs);
      add(p, c, I18n.t("ui.editor.dragons"), dr); add(p, c, I18n.t("ui.editor.honor"), hn); add(p, c, I18n.t("ui.editor.commander"), cm);
      p.add(fr, c); c.gridx++;
    }
    for (JTextField f : new JTextField[] { nameF, dateF, byF }) f.getDocument().addDocumentListener(docChange());
    for (Side s : Side.values()) {
      sideName.get(s).getDocument().addDocumentListener(docChange()); commander.get(s).getDocument().addDocumentListener(docChange());
      colour.get(s).addActionListener(e -> fieldsChanged());
      cards.get(s).addChangeListener(e -> fieldsChanged()); dragons.get(s).addChangeListener(e -> fieldsChanged()); honor.get(s).addChangeListener(e -> fieldsChanged());
      first.get(s).addActionListener(e -> fieldsChanged());
    }
    banners.addChangeListener(e -> fieldsChanged());
    return p;
  }
  static void add(JPanel p, GridBagConstraints c, String label, JComponent f) { f.setMinimumSize(f.getPreferredSize()); p.add(new JLabel(label), c); c.gridx++; p.add(f, c); c.gridx++; }
  static ListCellRenderer<Object> keyRenderer(String prefix) {
    return new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
        String k = prefix + v; return super.getListCellRendererComponent(l, v == null ? "" : I18n.has(k) ? I18n.t(k) : String.valueOf(v), i, s, f);
      }
    };
  }
  javax.swing.event.DocumentListener docChange() {
    return new javax.swing.event.DocumentListener() {
      public void insertUpdate(javax.swing.event.DocumentEvent e) { fieldsChanged(); }
      public void removeUpdate(javax.swing.event.DocumentEvent e) { fieldsChanged(); }
      public void changedUpdate(javax.swing.event.DocumentEvent e) { fieldsChanged(); }
    };
  }

  JComponent tools() {
    JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    for (String id : new String[] { T_TERRAIN, T_UNIT, T_LEADER, T_TENT, T_LABEL, T_ERASE }) tool.addItem(id);
    tool.setRenderer(keyRenderer("ui.editor.tool."));
    for (Terrain t : Terrain.values()) if (t != Terrain.TENT) terrainBox.addItem(t);   // a command tent is the Tent tool's (it belongs to a side)
    terrainBox.setRenderer(keyRenderer("terrain."));
    sideBox.setRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) { return super.getListCellRendererComponent(l, v == null ? "" : I18n.t(v == Side.TOP ? "ui.editor.top" : "ui.editor.bottom"), i, s, f); }
    });
    kindBox.setRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) { Kind k = (Kind) v; return super.getListCellRendererComponent(l, k == null ? "" : I18n.t("kind." + k.name()), i, s, f); }
    });
    leaderKindBox.setRenderer(keyRenderer("leaderkind."));
    kindBox.setSelectedItem(Kind.SSP);
    for (Component x0 : new Component[] { new JLabel(I18n.t("ui.editor.tool")), tool, Box.createVerticalStrut(8), new JLabel(I18n.t("ui.editor.terrain")), terrainBox, Box.createVerticalStrut(8),
        new JLabel(I18n.t("ui.editor.side")), sideBox, new JLabel(I18n.t("ui.editor.unit")), kindBox, new JLabel(I18n.t("ui.editor.leaderKind")), leaderKindBox,
        new JLabel(I18n.t("ui.editor.leaderName")), leaderName,
        Box.createVerticalStrut(10), new JLabel("<html><div style='width:170px'>" + I18n.t("ui.editor.howTo") + "</div></html>") }) {
      JComponent x = (JComponent) x0; x.setAlignmentX(0f);
      if (!(x instanceof JLabel) && !(x instanceof Box.Filler)) x.setMaximumSize(new Dimension(220, x.getPreferredSize().height));
      p.add(x);
    }
    p.setPreferredSize(new Dimension(230, 10));
    return p;
  }

  // ------------------------------------------------------------------ art and tiles for what is placed

  private static Map<String, String> arts;
  private static Map<Terrain, String> tiles;
  /** Counts what the module's own scenarios give each kind in each block colour, and each terrain's usual tile. */
  static synchronized void learn() {
    if (arts != null) return;
    Map<String, Map<String, Integer>> n = new HashMap<>();
    Map<Terrain, Map<String, Integer>> t = new EnumMap<>(Terrain.class);
    for (String tx : Scenarios.all().values()) {
      Scenario sc; try { sc = Scenario.parse(tx); } catch (RuntimeException e) { continue; }
      if (ScenarioWriter.saved(sc)) continue;
      for (Scenario.UnitDef u : sc.units) if (!u.art.isEmpty()) n.computeIfAbsent(sc.colour.getOrDefault(u.side, "") + "/" + u.kind, x -> new HashMap<>()).merge(u.art, 1, Integer::sum);
      for (Scenario.LeaderDef l : sc.leaders) if (!l.art.isEmpty()) n.computeIfAbsent(sc.colour.getOrDefault(l.side, "") + "/" + l.kind, x -> new HashMap<>()).merge(l.art, 1, Integer::sum);
      for (Map.Entry<Hex, Terrain> e : sc.terrain.entrySet()) {
        String[] tile = sc.tiles.get(e.getKey()); String kind = "tile";
        if (tile == null) { tile = sc.riverTiles.get(e.getKey()); kind = "river"; }
        if (tile != null) t.computeIfAbsent(e.getValue(), x -> new HashMap<>()).merge(kind + " " + tile[0] + " " + tile[1], 1, Integer::sum);
      }
    }
    arts = new HashMap<>(); Map<String, Map<String, Integer>> any = new HashMap<>();
    for (Map.Entry<String, Map<String, Integer>> e : n.entrySet()) {
      arts.put(e.getKey(), best(e.getValue()));
      String kind = e.getKey().substring(e.getKey().indexOf('/') + 1);
      for (Map.Entry<String, Integer> a : e.getValue().entrySet()) any.computeIfAbsent(kind, x -> new HashMap<>()).merge(a.getKey(), a.getValue(), Integer::sum);
    }
    for (Map.Entry<String, Map<String, Integer>> e : any.entrySet()) arts.put("*/" + e.getKey(), best(e.getValue()));
    tiles = new EnumMap<>(Terrain.class);
    for (Map.Entry<Terrain, Map<String, Integer>> e : t.entrySet()) tiles.put(e.getKey(), best(e.getValue()));
  }
  /** The art the module's scenarios most often give this kind (a unit's Kind or a LeaderKind) in this block colour. */
  static String art(String colour, Object kind) {
    learn();
    String a = arts.get(colour + "/" + kind);
    return a != null ? a : arts.getOrDefault("*/" + kind, "");
  }
  /** "tile IMAGE ROT" or "river IMAGE ROT": the drawing the module's scenarios most often give this terrain, or null. */
  static String tile(Terrain t) { learn(); return tiles.get(t); }
  private static String best(Map<String, Integer> m) { return Collections.max(m.entrySet(), Map.Entry.comparingByValue()).getKey(); }

  // ------------------------------------------------------------------ the text

  static String key(String l) { int k = l.indexOf(':'); String t = l.trim(); return k < 0 || t.startsWith("#") ? "" : l.substring(0, k).trim().toLowerCase(Locale.ROOT); }
  static String[] words(String l) { return l.substring(l.indexOf(':') + 1).trim().split("\\s+"); }
  void setValue(String key, String val) {
    for (int i = 0; i < lines.size(); i++) if (key(lines.get(i)).equals(key)) { lines.set(i, key + ": " + val); return; }
    int at = 0; for (int i = 0; i < lines.size(); i++) if (Arrays.asList("code", "collection", "campaign", "name", "date", "designer", "official", "board").contains(key(lines.get(i)))) at = i + 1;
    lines.add(at, key + ": " + val);
  }
  String sideLine(Side s) { for (String l : lines) if (key(l).equals("side") && words(l)[0].equals(s.name())) return l; return null; }

  void loadFields() {
    loading = true;
    try {
      Scenario sc = Scenario.parse(String.join("\n", lines));
      nameF.setText(sc.name); dateF.setText(sc.date); byF.setText(sc.designer.isEmpty() ? designer : sc.designer);
      banners.setValue(sc.banners);
      for (Side s : Side.values()) {
        sideName.get(s).setText(sc.sideName.getOrDefault(s, ""));
        select(colour.get(s), sc.colour.getOrDefault(s, s == Side.TOP ? "red" : "blue"));
        cards.get(s).setValue(sc.cards.getOrDefault(s, 5)); dragons.get(s).setValue(sc.dragons.getOrDefault(s, 0)); honor.get(s).setValue(sc.honor.getOrDefault(s, 0));
        commander.get(s).setText(sc.commander.getOrDefault(s, ""));
        first.get(s).setSelected(sc.first == s);
      }
    } catch (RuntimeException e) { status.setText(I18n.t("ui.editor.bad", String.valueOf(e.getMessage()))); }
    finally { loading = false; }
  }
  static void select(JComboBox<String> b, String v) { if (((DefaultComboBoxModel<String>) b.getModel()).getIndexOf(v) < 0) b.addItem(v); b.setSelectedItem(v); }
  /** The header and side fields written into the text. */
  void fieldsChanged() {
    if (loading) return;
    setValue("name", nameF.getText().trim()); setValue("date", dateF.getText().trim());
    if (!byF.getText().trim().isEmpty()) setValue("designer", byF.getText().trim());
    setValue("banners", String.valueOf(banners.getValue()));
    for (Side s : Side.values()) {
      String old = sideLine(s); List<String> keep = new ArrayList<>();
      if (old != null) { String[] w = words(old); for (int i = 2; i < w.length; i++) if (!w[i].startsWith("cards=") && !w[i].startsWith("dragons=") && !w[i].startsWith("honor=") && !w[i].equals("first") && !w[i].startsWith("commander=") && !w[i].startsWith("colour=")) keep.add(w[i]); }
      String nm = sideName.get(s).getText().trim().replaceAll("\\s+", "_"); if (nm.isEmpty()) nm = s.name();
      String cm = commander.get(s).getText().trim().replaceAll("\\s+", "_");
      String line = "side: " + s.name() + " " + nm + " cards=" + cards.get(s).getValue() + " dragons=" + dragons.get(s).getValue() + " honor=" + honor.get(s).getValue()
          + (first.get(s).isSelected() ? " first" : "") + (cm.isEmpty() ? "" : " commander=" + cm) + " colour=" + colour.get(s).getSelectedItem()
          + (keep.isEmpty() ? "" : " " + String.join(" ", keep));
      if (old != null) lines.set(lines.indexOf(old), line); else setValue("side", line.substring(6));
    }
    render();
  }

  // ------------------------------------------------------------------ the battlefield

  void render() {
    try {
      Scenario sc = Scenario.parse(String.join("\n", lines));
      Game g = new Game(sc, new Random(1));
      int w = Math.max(600, Math.min(1100, getWidth() - 300));
      BufferedImage im = BoardCanvas.preview(g, w); probe = BoardCanvas.previewCanvas(g, w, false, false, false); shown = g;
      board.setIcon(new ImageIcon(im));
      status.setText(I18n.t("ui.editor.counts", sc.units.size(), sc.leaders.size(), sc.terrain.size()) + (sc.problems.isEmpty() ? "" : "  \u2014  " + String.join("; ", sc.problems)));
    } catch (RuntimeException e) {
      status.setText(I18n.t("ui.editor.bad", String.valueOf(e.getMessage())));
    }
  }
  /** The hex under the mouse (the picture is centred in the label). */
  Hex hexAt(MouseEvent e) {
    if (probe == null || board.getIcon() == null) return null;
    int ox = Math.max(0, (board.getWidth() - board.getIcon().getIconWidth()) / 2);
    return probe.previewHexAt(new Point(e.getX() - ox, e.getY()));
  }
  void click(MouseEvent e) {
    Hex h = hexAt(e); if (h == null || shown == null || !shown.board.onBoard(h)) return;
    apply(SwingUtilities.isRightMouseButton(e) ? T_ERASE : (String) tool.getSelectedItem(), h);
  }
  /** One click of a tool on a hex (also the harness's way in). */
  void apply(String t, Hex h) {
    String hx = h.toString();
    Side side = (Side) sideBox.getSelectedItem();
    String col = String.valueOf(colour.get(side).getSelectedItem());
    switch (t) {
      case T_TERRAIN: {
        Terrain tr = (Terrain) terrainBox.getSelectedItem();
        clearGround(hx);
        if (tr != Terrain.CLEAR) {
          lines.add("terrain: " + tr.name() + " " + hx);
          String tl = tile(tr); if (tl != null) { String[] w = tl.split(" "); lines.add(w[0] + ": " + hx + " " + w[1] + " " + w[2]); }
        }
        break;
      }
      case T_UNIT: {
        Kind k = (Kind) kindBox.getSelectedItem(); if (k == null) return;
        removePieces("unit", hx);
        String a = art(col, k);
        lines.add("unit: " + side.name() + " " + k.name() + " " + hx + (a.isEmpty() ? "" : " art=" + a));
        break;
      }
      case T_LEADER: {
        LeaderKind lk = (LeaderKind) leaderKindBox.getSelectedItem(); if (lk == null) lk = LeaderKind.FOOT;
        String nm = leaderName.getText().trim().replaceAll("\\s+", "_");
        removePieces("leader", hx);
        String a = art(col, lk);
        lines.add("leader: " + side.name() + " " + lk.name() + " " + hx + (nm.isEmpty() ? "" : " name=" + nm) + (a.isEmpty() ? "" : " art=" + a));
        break;
      }
      case T_TENT: {   // one command tent a side: moved here from wherever it stood
        for (int i = lines.size() - 1; i >= 0; i--) {
          String l = lines.get(i); if (!key(l).equals("tent") || !words(l)[0].equals(side.name())) continue;
          String old = words(l)[1]; lines.remove(i); lines.removeIf(x -> key(x).equals("tile") && words(x)[0].equals(old) && words(x).length > 1 && words(x)[1].toLowerCase(Locale.ROOT).contains("tent"));
        }
        clearGround(hx);
        lines.add("tent: " + side.name() + " " + hx);
        String tl = tile(Terrain.TENT); if (tl != null) { String[] w = tl.split(" "); lines.add(w[0] + ": " + hx + " " + w[1] + " " + w[2]); }
        break;
      }
      case T_LABEL: {
        String cur = shown.scenario.labels.get(h);
        String nm = JOptionPane.showInputDialog(this, I18n.t("ui.editor.labelAsk"), cur == null ? "" : cur);
        if (nm == null) return;
        removeLines("label", hx);
        if (!nm.trim().isEmpty()) lines.add("label: " + hx + " " + nm.trim());
        break;
      }
      default: removePieces("leader", hx); removePieces("unit", hx);
    }
    render();
  }
  /** The hex back to open countryside: its terrain, tile, river and rampart lines go (and a tent standing there). */
  void clearGround(String hx) {
    removeHexFrom("terrain", hx); removeLines("river", hx); removeLines("tile", hx); removeLines("rampart", hx);
    lines.removeIf(l -> key(l).equals("tent") && words(l).length > 1 && words(l)[1].equals(hx));
  }
  /** Takes a hex out of every "key: WORD hex hex…" line (dropping a line left with no hex). */
  void removeHexFrom(String key, String hx) {
    for (int i = lines.size() - 1; i >= 0; i--) {
      String l = lines.get(i); if (!key(l).equals(key)) continue;
      String[] w = words(l); List<String> keep = new ArrayList<>();
      for (int k = 1; k < w.length; k++) if (!w[k].equals(hx)) keep.add(w[k]);
      if (keep.size() == w.length - 1) continue;
      if (keep.isEmpty()) lines.remove(i); else lines.set(i, key + ": " + w[0] + " " + String.join(" ", keep));
    }
  }
  /** Removes "key: hex …" lines for a hex. */
  void removeLines(String key, String hx) { lines.removeIf(l -> key(l).equals(key) && words(l)[0].equals(hx)); }
  /** Removes the unit: or leader: lines at a hex (their third word). */
  void removePieces(String key, String hx) { lines.removeIf(l -> { if (!key(l).equals(key)) return false; String[] w = words(l); return w.length > 2 && w[2].equals(hx); }); }

  // ------------------------------------------------------------------ text, save

  void editText() {
    JTextArea ta = new JTextArea(String.join("\n", lines), 30, 80); ta.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
    int ok = JOptionPane.showConfirmDialog(this, new JScrollPane(ta), I18n.t("ui.editor.text"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    if (ok != JOptionPane.OK_OPTION) return;
    try { Scenario.parse(ta.getText()); }
    catch (RuntimeException e) { JOptionPane.showMessageDialog(this, I18n.t("ui.editor.bad", String.valueOf(e.getMessage())), I18n.t("ui.editor.text"), JOptionPane.ERROR_MESSAGE); return; }
    lines.clear(); for (String l : ta.getText().replace("\r", "").split("\n")) lines.add(l);
    loadFields(); render();
  }
  /** The text as it would be saved, with the code it would be saved under (also the harness's way in). */
  String finished() {
    Scenario sc = Scenario.parse(String.join("\n", lines));
    String code = sc.code.matches("U\\d{14}") && ScenarioWriter.saved(sc) ? sc.code : ScenarioWriter.newCode(java.time.LocalDateTime.now());
    setValue("code", code); setValue("collection", ScenarioWriter.COLLECTION); setValue("official", "no");
    lines.removeIf(l -> key(l).equals("campaign"));
    return String.join("\n", lines) + "\n";
  }
  void save() {
    String name = nameF.getText().trim();
    if (name.isEmpty()) { JOptionPane.showMessageDialog(this, I18n.t("ui.editor.needName")); return; }
    Scenario sc;
    try { sc = Scenario.parse(String.join("\n", lines)); new Game(sc, new Random(1)); }
    catch (RuntimeException e) { JOptionPane.showMessageDialog(this, I18n.t("ui.editor.bad", String.valueOf(e.getMessage())), I18n.t("ui.editor.save"), JOptionPane.ERROR_MESSAGE); return; }
    if (!sc.problems.isEmpty()) { JOptionPane.showMessageDialog(this, I18n.t("ui.editor.bad", String.join("; ", sc.problems)), I18n.t("ui.editor.save"), JOptionPane.ERROR_MESSAGE); return; }
    // the player's own scenario keeps its code (saved again over itself); any other gets a new one
    String text = finished(), code = Scenario.parse(text).code;
    try {
      String where = saver.save(code, text);
      status.setText(I18n.t("ui.scenario.saved", name, where).replace('\n', ' '));
    } catch (Exception e) {
      JOptionPane.showMessageDialog(this, I18n.t("ui.scenario.saveFailed", String.valueOf(e.getMessage())), I18n.t("ui.editor.save"), JOptionPane.ERROR_MESSAGE);
    }
  }

  /** Opens the editor on a blank battlefield or on a copy of a scenario's text. */
  public static ScenarioEditor open(Component near, String text, String designer, Saver saver) {
    ScenarioEditor e = new ScenarioEditor(near == null ? null : SwingUtilities.getWindowAncestor(near), text == null ? BLANK : text, designer, saver);
    e.setVisible(true);
    return e;
  }
}
