package ccue.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/**
 * Help › Privacy… (docs/privacy.md, Mark 18 Nov 2026): the privacy notice in a window of its own, scrolling text and a
 * Close button; the small "Privacy" link that opens it (About, the one-line notes); and a one-line note with that link.
 *
 * The same in every UE game (from CCN UE 0.1.183). It knows no game types: the game passes its string lookup, which
 * must answer the keys listed in docs/privacy.md ({@code ui.privacy.*} and {@code ui.about.close}), translated with the
 * game's other strings.
 */
public final class PrivacyNotice {
  /** The notice's sections in order: a heading key (or null) and its text key. */
  static final String[][] SECTIONS = {
    { null, "ui.privacy.intro" },
    { "ui.privacy.fairHead", "ui.privacy.fair" },
    { "ui.privacy.reportHead", "ui.privacy.report" },
    { "ui.privacy.testHead", "ui.privacy.test" },
    { "ui.privacy.useHead", "ui.privacy.use" },   // v0.41.0 (Mark, 23 Nov 2026); English below until a game translates it
    { "ui.privacy.serverHead", "ui.privacy.server" },
    { "ui.privacy.whyHead", "ui.privacy.why" },
    { "ui.privacy.rightsHead", "ui.privacy.rights" },
  };
  private static JDialog open;
  /** English for keys added after games first took the notice (v0.41.0), used while a game has no text for them. */
  static final java.util.Map<String, String> NEW_KEYS = new java.util.HashMap<>();
  static {
    NEW_KEYS.put("ui.privacy.useHead", "How it is used");
    NEW_KEYS.put("ui.privacy.use", "What you send is never sold. It is used only to improve the modules and to help you with what you reported, and, in anonymised form with nothing that identifies you, to share what is learned with the community of players.");
  }
  static Function<String, String> withNew(Function<String, String> t) {
    return k -> { String v = t.apply(k); return (v == null || v.isEmpty() || v.equals(k)) && NEW_KEYS.containsKey(k) ? NEW_KEYS.get(k) : v; };
  }

  /** The notice as HTML (for the window, and for checks). */
  public static String html(Function<String, String> game) {
    Function<String, String> t = withNew(game);
    StringBuilder b = new StringBuilder("<html><body style='font-family:sans-serif;font-size:12pt;margin:10px'>");
    b.append("<h2 style='margin-top:0'>").append(esc(t.apply("ui.privacy.title"))).append("</h2>");
    for (String[] s : SECTIONS) {
      b.append("<p>");
      if (s[0] != null) b.append("<b>").append(esc(t.apply(s[0]))).append(".</b> ");
      b.append(esc(t.apply(s[1]))).append("</p>");
    }
    b.append("<p><i>").append(esc(t.apply("ui.privacy.updated"))).append("</i></p></body></html>");
    return b.toString();
  }

  /** Opens the window (one at a time; a second call brings it to the front). */
  public static void show(Window owner, Function<String, String> t) {
    if (open != null && open.isDisplayable()) { open.toFront(); return; }
    JDialog d = new JDialog(owner, t.apply("ui.privacy.title"), java.awt.Dialog.ModalityType.MODELESS);
    JEditorPane text = new JEditorPane("text/html", html(t));
    text.setEditable(false); text.setCaretPosition(0);
    JScrollPane sp = new JScrollPane(text); sp.setPreferredSize(new Dimension(620, 520));
    JButton close = new ReadableButton(t.apply("ui.about.close")); close.addActionListener(e -> d.dispose());
    JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT)); south.add(close);
    JPanel p = new JPanel(new BorderLayout()); p.add(sp, BorderLayout.CENTER); p.add(south, BorderLayout.SOUTH);
    d.setContentPane(p); d.pack(); d.setLocationRelativeTo(owner);
    d.getRootPane().setDefaultButton(close);
    open = d;
    d.setVisible(true);
    SwingUtilities.invokeLater(() -> text.scrollRectToVisible(new java.awt.Rectangle(0, 0, 1, 1)));
  }

  /** A link-style "Privacy" button that opens the window. */
  public static JButton link(Function<String, String> t, Color colour) {
    JButton b = new ReadableButton("<html><u>" + esc(t.apply("ui.privacy.link")) + "</u></html>");
    if (colour != null) b.setForeground(colour);
    b.setContentAreaFilled(false); b.setBorderPainted(false); b.setFocusPainted(false); b.setOpaque(false);
    b.setBorder(BorderFactory.createEmptyBorder(0, 2, 0, 2));
    b.setFont(b.getFont().deriveFont(Font.PLAIN));
    b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    b.addActionListener(e -> show(SwingUtilities.getWindowAncestor(b), t));
    return b;
  }

  /**
   * A one-line note with its Privacy link (docs/privacy.md, "Where it is shown"): {@code ui.privacy.fairNote} under the
   * start button of the first Fair Play game, {@code ui.privacy.reportNote} in the report dialogs. Slightly smaller than
   * the surrounding text; colour null keeps the look and feel's.
   */
  public static javax.swing.JComponent note(Function<String, String> t, String key, Color colour) {
    JPanel p = new JPanel(new BorderLayout(4, 0)); p.setOpaque(false);
    javax.swing.JLabel l = new javax.swing.JLabel("<html>" + esc(t.apply(key)) + "</html>");
    l.setFont(l.getFont().deriveFont(Font.PLAIN, l.getFont().getSize2D() - 1f));
    if (colour != null) l.setForeground(colour);
    JButton b = link(t, colour); b.setFont(b.getFont().deriveFont(l.getFont().getSize2D()));
    p.add(l, BorderLayout.CENTER); p.add(b, BorderLayout.EAST);
    return p;
  }

  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  private PrivacyNotice() { }
}
