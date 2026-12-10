package ccue.vassal;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.RootPaneContainer;
import VASSAL.build.GameModule;
import VASSAL.build.module.GameState;
import VASSAL.build.module.metadata.SaveMetaData;
import VASSAL.tools.BrowserSupport;
import VASSAL.tools.io.ZipWriter;

/**
 * Help › Report an issue (GitHub)…, and the Report button of the error dialog: one flow for every UE module.
 *
 * The player picks a problem or a rules question/request and the files to send. The reporter then:
 * <ul>
 *   <li>puts the files in a new folder (Reports/&lt;date time&gt; beside the game logs): the game log and a saved game
 *       of the game as it is now, zipped (GitHub does not accept .vlog or .vsav), a screenshot of the module window
 *       and any images the player adds, as they are (GitHub shows images in the issue);</li>
 *   <li>opens that folder, and the module's form on the shared tracker with every field it can fill already filled
 *       in, including the list of files to drag into the form's Files box.</li>
 * </ul>
 * Nothing is uploaded or sent by the module itself.
 *
 * Module-neutral: everything about the module comes from {@link Host}, and every word the player sees from the
 * module's i18n file (keys {@code ui.report.*}, and {@code ui.privacy.*} for the dialog's privacy note).
 *
 * In core from v0.12.0 (Mark, 19 Nov 2026: "move it to core then"): CCSB's and CCM's copy (identical but for the
 * package), with the privacy note (docs/privacy.md) added. Rules: docs/reporting.md.
 */
public final class IssueReporter {
  /** The shared public tracker for all UE modules. */
  static final String REPO = "https://github.com/RiverWanderer-Vassal/vassal-module-issues";
  static final String REQUEST_FORM = "request.yml";
  /** The one problem form for every C&C UE module (Mark, 28 Nov 2026); its Module dropdown gives the module's category. */
  static final String PROBLEM_FORM = "cc-ue.yml";
  /** GitHub limits: 25 MB for other files, 10 MB for images. */
  static final long MAX_FILE = 25L << 20, MAX_IMAGE = 10L << 20;
  static final int TRACE_CHARS = 3000;

  /** What the reporter needs from the module. */
  public interface Host {
    /** Short name used in titles, e.g. "CCM UE". */
    String shortName();
    /** Full name, as in the request form's module list, e.g. "Commands & Colors: Medieval UE". */
    String fullName();
    String version();
    /** No longer used (core v0.53.2): every C&C UE module now reports through the one form, PROBLEM_FORM, choosing
     *  {@link #fullName()} in it. Kept so games compile unchanged; return anything. */
    String form();
    /** Module, VASSAL, Java and computer details. */
    String environment();
    /** Scenario name and code, or a note that no game is open. */
    String scenario();
    /** Action count, what was happening and the log's path. */
    String gameState(String context);
    /** This game's automatic log, saved up to the last action, or null. */
    File gameLog();
    /** Where report folders go (e.g. Documents/C&C Ultimate Edition for Vassal/Medieval/Reports). */
    File reportsFolder();
    boolean gameOpen();
    String text(String key, Object... args);
    Window window();
    /**
     * Debug details (CCN UE 0.1.69, Mark 5 Nov 2026): the module and computer, the decision in hand, the last log lines
     * and every action, from which the game replays exactly; null with no game open.
     */
    default String debugDetails() { return null; }
    /** The report relay's id for this module (fairplay-service MODULES, e.g. "CCMue"), or null to offer only the GitHub
     *  form (core v0.61.0, from CCA's reporter: reports need no GitHub account, docs/reporting.md). */
    default String relayModule() { return null; }
  }
  /** Debug details longer than this are pasted from the clipboard (GitHub's address length). */
  static final int DEBUG_IN_URL = 5000;
  static String debugField(Host host) {
    String d = host.debugDetails();
    return d == null ? null : d.length() <= DEBUG_IN_URL ? d : host.text("ui.report.debugOnClipboard");
  }

  /** Open the report dialog: thrown is null from the Help menu, the error from the error dialog. */
  public static void open(Host host, Throwable thrown, String context) {
    Window owner = host.window();
    BufferedImage shot = capture(owner);   // before the dialog covers anything
    JDialog d = new JDialog(owner, host.text("ui.report.title"), java.awt.Dialog.ModalityType.APPLICATION_MODAL);
    JPanel p = new JPanel();
    p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    p.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));

    JRadioButton problem = new JRadioButton(host.text("ui.report.kindProblem"), true);
    JRadioButton request = new JRadioButton(host.text("ui.report.kindRequest"));
    ButtonGroup kind = new ButtonGroup(); kind.add(problem); kind.add(request);
    if (thrown != null) request.setEnabled(false);
    p.add(left(problem)); p.add(left(request));
    p.add(Box.createVerticalStrut(8));
    boolean relay = host.relayModule() != null;
    p.add(left(new JLabel("<html><div style='width:430px'>" + host.text(relay ? "ui.report.introRelay" : "ui.report.intro") + "</div></html>")));
    p.add(Box.createVerticalStrut(4));
    // what is made public, with the Privacy link (docs/privacy.md, "Where it is shown")
    p.add(left(ccue.ui.PrivacyNotice.note(k -> host.text(k), "ui.privacy.reportNote", null)));
    p.add(Box.createVerticalStrut(8));
    // what to say (Mark, 17 Nov 2026: reports need no GitHub account, cc-ue-core reporting.md): written here and sent
    javax.swing.JTextField title = new javax.swing.JTextField(36);
    javax.swing.JTextArea what = new javax.swing.JTextArea(5, 36), steps = new javax.swing.JTextArea(3, 36);
    for (javax.swing.JTextArea ta : new javax.swing.JTextArea[] { what, steps }) { ta.setLineWrap(true); ta.setWrapStyleWord(true); }
    JLabel whatLabel = new JLabel(host.text("ui.report.whatHappened")), stepsLabel = new JLabel(host.text("ui.report.steps"));
    JScrollPane stepsPane = new JScrollPane(steps);
    if (relay) {
      p.add(left(new JLabel(host.text("ui.report.titleLabel")))); p.add(left(title));
      p.add(Box.createVerticalStrut(4)); p.add(left(whatLabel)); p.add(left(new JScrollPane(what)));
      p.add(Box.createVerticalStrut(4)); p.add(left(stepsLabel)); p.add(left(stepsPane));
      p.add(Box.createVerticalStrut(8));
      java.awt.event.ItemListener kl = e -> { boolean req = request.isSelected(); whatLabel.setText(host.text(req ? "ui.report.requestText" : "ui.report.whatHappened")); stepsLabel.setVisible(!req); stepsPane.setVisible(!req); d.pack(); };
      problem.addItemListener(kl); request.addItemListener(kl);
    }
    p.add(Box.createVerticalStrut(8));

    File log = host.gameLog();
    JCheckBox cLog = new JCheckBox(log == null ? host.text("ui.report.noLog") : host.text("ui.report.log", log.getName()), log != null);
    cLog.setEnabled(log != null);
    JCheckBox cSave = new JCheckBox(host.gameOpen() ? host.text("ui.report.save") : host.text("ui.report.noGame"), host.gameOpen());
    cSave.setEnabled(host.gameOpen());
    JCheckBox cShot = new JCheckBox(host.text("ui.report.screenshot"), shot != null);
    cShot.setEnabled(shot != null);
    p.add(left(cLog)); p.add(left(cSave)); p.add(left(cShot));

    DefaultListModel<File> extra = new DefaultListModel<>();
    JList<File> extraList = new JList<>(extra);
    extraList.setVisibleRowCount(3);
    JScrollPane extraPane = new JScrollPane(extraList);
    extraPane.setPreferredSize(new Dimension(440, 60));
    JButton add = new ccue.ui.ReadableButton(host.text("ui.report.addFiles"));
    JButton remove = new ccue.ui.ReadableButton(host.text("ui.report.removeFile"));
    add.addActionListener(e -> {
      // Any file may go in (the types are only a hint): no filter, so nothing is greyed out or hidden.
      for (java.nio.file.Path got : ccue.ui.FilePicker.open(d, host.text("ui.report.addFiles"), log != null ? log.getParentFile() : null, true, null)) {
        File f = got.toFile(); if (!extra.contains(f)) extra.addElement(f);
      }
    });
    remove.addActionListener(e -> { for (File f : extraList.getSelectedValuesList()) extra.removeElement(f); });
    p.add(Box.createVerticalStrut(6));
    p.add(left(new JLabel(host.text("ui.report.otherFiles"))));
    JPanel ex = new JPanel(new BorderLayout(6, 0)); ex.setAlignmentX(Component.LEFT_ALIGNMENT);
    ex.add(extraPane, BorderLayout.CENTER);
    JPanel exb = new JPanel(); exb.setLayout(new BoxLayout(exb, BoxLayout.Y_AXIS)); exb.add(add); exb.add(remove);
    ex.add(exb, BorderLayout.EAST);
    p.add(ex);

    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton go = new ccue.ui.ReadableButton(host.text(relay ? "ui.report.github" : "ui.report.go"));
    JButton send = new ccue.ui.ReadableButton(host.text("ui.report.send"));
    JButton copy = new ccue.ui.ReadableButton(host.text("ui.report.copy"));
    JButton cancel = new ccue.ui.ReadableButton(host.text("ui.report.cancel"));
    buttons.add(copy); buttons.add(cancel); buttons.add(go); if (relay) buttons.add(send);
    send.addActionListener(e -> {
      if (what.getText().trim().isEmpty()) { JOptionPane.showMessageDialog(d, host.text("ui.report.needText"), host.text("ui.report.title"), JOptionPane.INFORMATION_MESSAGE); what.requestFocusInWindow(); return; }
      List<File> more = new ArrayList<>(); for (int i = 0; i < extra.size(); i++) more.add(extra.get(i));
      d.dispose();
      send(host, request.isSelected(), thrown, context, title.getText().trim(), what.getText().trim(), steps.getText().trim(), cLog.isSelected() ? log : null, cSave.isSelected(), cShot.isSelected() ? shot : null, more);
    });
    copy.addActionListener(e -> java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
      new java.awt.datatransfer.StringSelection(details(host, thrown, context)), null));
    cancel.addActionListener(e -> d.dispose());
    go.addActionListener(e -> {
      List<File> more = new ArrayList<>(); for (int i = 0; i < extra.size(); i++) more.add(extra.get(i));
      d.dispose();
      prepare(host, request.isSelected(), thrown, context, cLog.isSelected() ? log : null, cSave.isSelected(), cShot.isSelected() ? shot : null, more);
    });
    d.getRootPane().setDefaultButton(relay ? send : go);
    d.getContentPane().add(p, BorderLayout.CENTER);
    d.getContentPane().add(buttons, BorderLayout.SOUTH);
    d.pack();
    d.setLocationRelativeTo(owner);
    d.setVisible(true);
  }

  private static Component left(javax.swing.JComponent c) { c.setAlignmentX(Component.LEFT_ALIGNMENT); return c; }

  /** The relay's limits (fairplay-service reports.js): at most 4 files, a zip up to 5 MB, pictures up to 2 MB. */
  static final int RELAY_FILES = 4; static final long RELAY_ZIP = 5L << 20, RELAY_PICTURE = 2L << 20;

  /**
   * Send report (cc-ue-core reporting.md, "Without a GitHub account"): the files made as for the GitHub form, then the
   * report sent through the relay, which opens the issue in cc-ue-issues; no account needed. Sending runs in the
   * background; the result comes back in a message with the issue's link. If the relay can't be reached the folder is
   * kept and the GitHub form is offered, as before.
   */
  static void send(Host host, boolean isRequest, Throwable thrown, String context, String title, String what, String steps,
                   File log, boolean save, BufferedImage shot, List<File> more) {
    send(host, isRequest, thrown, context, title, what, steps, log, save, shot, more, null);
  }
  /**
   * An error reports itself (Mark, 19 Nov 2026: "it should have been reported on GitHub"): the same report, sent through
   * the relay at once with the game files, the debug details and a picture, no dialog first. The chat names the issue;
   * if it can't be sent, fallback runs (the error dialog, which offers the report by hand).
   */
  public static void autoSend(Host host, Throwable thrown, String context, Runnable fallback) {
    BufferedImage shot = capture(host.window());
    String what = host.text("ui.bug.autoWhat") + (context == null ? "" : "\n" + context);
    send(host, false, thrown, context, "", what, "", host.gameLog(), host.gameOpen(), shot, new ArrayList<>(), fallback);
  }
  /** auto: null for a report the player sent; else an error's own report, whose failure runs auto instead of the dialogs. */
  static void send(Host host, boolean isRequest, Throwable thrown, String context, String title, String what, String steps,
                   File log, boolean save, BufferedImage shot, List<File> more, Runnable auto) {
    List<String> notes = new ArrayList<>();
    File dir = null; File zipFile = null; List<File> pictures = new ArrayList<>();
    try {
      dir = new File(host.reportsFolder(), new SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.ROOT).format(new Date()));
      if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException(dir.getPath());
      List<File> zipped = new ArrayList<>(); File tmpSave = null;
      if (log != null && log.isFile()) zipped.add(log);
      if (save) { tmpSave = new File(dir, "Saved game.vsav"); writeSave(tmpSave); zipped.add(tmpSave); }
      if (shot != null) pictures.add(picture(shot, dir));
      for (File f : more) { if (isImage(f) && f.length() <= RELAY_PICTURE && pictures.size() < RELAY_FILES - 1) pictures.add(copy(f, dir)); else zipped.add(f); }
      String debug = isRequest ? null : host.debugDetails();
      if (debug != null) { File dt = new File(dir, "Debug details.txt"); Files.write(dt.toPath(), debug.getBytes(StandardCharsets.UTF_8)); zipped.add(dt); }
      if (!zipped.isEmpty()) {
        zipFile = new File(dir, host.shortName().replace(' ', '-') + " game files.zip"); zip(zipped, zipFile);
        if (tmpSave != null) tmpSave.delete();
        if (zipFile.length() > RELAY_ZIP) { notes.add(host.text("ui.report.tooBig", zipFile.getName(), "5")); zipFile = null; }
      }
    } catch (Exception | LinkageError e) { notes.add(host.text("ui.report.prepareFailed", String.valueOf(e.getMessage()))); }
    String head = "[" + host.shortName() + " " + host.version() + "] ";
    String fullTitle = head + (title.isEmpty() ? (thrown != null ? thrown.getClass().getSimpleName() + ": " : "") + firstLine(what, 80) : title);
    java.util.Map<String, String> f = new java.util.LinkedHashMap<>();
    if (isRequest) {
      f.put("request", what);
      f.put("environment", host.environment() + "\n\nScenario: " + host.scenario() + "\n" + host.gameState(null));
    } else {
      f.put("what-happened", what); if (!steps.isEmpty()) f.put("steps", steps);
      f.put("scenario", host.scenario()); f.put("environment", host.environment()); f.put("game-state", host.gameState(context));
      if (thrown != null) f.put("error", trace(thrown, 11000));
      String debug = host.debugDetails(); if (debug != null) f.put("debug", debug.length() > 39000 ? debug.substring(0, 39000) + "\n… (the rest is in the zip)" : debug);
    }
    String home = System.getProperty("user.home");
    if (home != null && home.length() > 1) f.replaceAll((k, v) -> v == null ? null : v.replace(home, "~"));   // the tracker is public
    List<ccue.vassal.ReportRelay.Attachment> att = new ArrayList<>();
    try {
      if (zipFile != null) att.add(new ccue.vassal.ReportRelay.Attachment(zipFile.getName(), Files.readAllBytes(zipFile.toPath())));
      for (File pic : pictures) if (att.size() < RELAY_FILES) att.add(new ccue.vassal.ReportRelay.Attachment(pic.getName(), Files.readAllBytes(pic.toPath())));
    } catch (IOException e) { notes.add(host.text("ui.report.prepareFailed", String.valueOf(e.getMessage()))); }
    GameModule gm = GameModule.getGameModule();
    if (gm != null && auto == null) gm.warn(host.text("ui.report.sending"));
    final File folder = dir; final String kind = isRequest ? "request" : "problem";
    Thread t = new Thread(() -> {
      ccue.vassal.ReportRelay.Result res = null; String err = null;
      try { res = ccue.vassal.ReportRelay.send(host.relayModule(), kind, fullTitle, f, att); }
      catch (ccue.vassal.ReportRelay.Failed x) { err = x.status == 0 ? x.getMessage() : x.status + ": " + x.getMessage(); }
      final ccue.vassal.ReportRelay.Result r = res; final String why = err;
      javax.swing.SwingUtilities.invokeLater(() -> {
        GameModule g2 = GameModule.getGameModule();
        if (auto != null) {   // an error's own report: a line in the chat, or the error dialog if it could not go
          if (r != null) { if (g2 != null) g2.warn(host.text("ui.bug.autoSent", "#" + r.issue, r.url != null ? r.url : REPO + "/issues/" + r.issue)); }
          else auto.run();
          return;
        }
        if (r != null) {
          String url = r.url != null ? r.url : REPO + "/issues/" + r.issue;
          if (g2 != null) g2.warn(host.text("ui.report.sent", "#" + r.issue, url));
          String[] o = { host.text("ui.report.openIssue"), host.text("ui.bug.close") };
          int c = JOptionPane.showOptionDialog(host.window(), host.text("ui.report.sentLong", "#" + r.issue, url) + (notes.isEmpty() ? "" : "\n\n" + String.join("\n", notes)),
            host.text("ui.report.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, o, o[0]);
          if (c == 0) BrowserSupport.openURL(url);
        } else {
          if (g2 != null) g2.warn(host.text("ui.report.sendFailed", why, folder == null ? "-" : folder.getAbsolutePath()));
          String[] o = { host.text("ui.report.github"), host.text("ui.bug.close") };
          int c = JOptionPane.showOptionDialog(host.window(), host.text("ui.report.sendFailed", why, folder == null ? "-" : folder.getAbsolutePath()),
            host.text("ui.report.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, o, o[0]);
          if (c == 0) prepare(host, isRequest, thrown, context, log, save, shot, more);
        }
      });
    }, "report relay");
    t.setDaemon(true); t.start();
  }
  /** The screenshot for the relay: PNG, or JPEG if the PNG is over the relay's 2 MB. */
  static File picture(BufferedImage shot, File dir) throws IOException {
    File s = unique(new File(dir, "Screenshot.png")); ImageIO.write(shot, "png", s);
    if (s.length() <= RELAY_PICTURE) return s;
    File j = unique(new File(dir, "Screenshot.jpg"));
    BufferedImage rgb = new BufferedImage(shot.getWidth(), shot.getHeight(), BufferedImage.TYPE_INT_RGB); rgb.getGraphics().drawImage(shot, 0, 0, null);
    ImageIO.write(rgb, "jpg", j); s.delete(); return j;
  }
  static String firstLine(String s, int n) { String l = s.split("\\R", 2)[0].trim(); return l.length() <= n ? l : l.substring(0, n - 1) + "…"; }

  /** Build the folder, open it, open the form. */
  static void prepare(Host host, boolean isRequest, Throwable thrown, String context, File log, boolean save, BufferedImage shot, List<File> more) {
    List<String> notes = new ArrayList<>();
    File dir = null;
    List<String> attach = new ArrayList<>();
    String dbg = host.debugDetails();
    if (dbg != null) try { java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(dbg), null); } catch (RuntimeException | LinkageError ignored) { }
    try {
      boolean any = log != null || save || shot != null || !more.isEmpty();
      if (any) {
        dir = new File(host.reportsFolder(), new SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.ROOT).format(new Date()));
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException(dir.getPath());
        List<File> zipped = new ArrayList<>();
        File tmpSave = null;
        if (log != null && log.isFile()) zipped.add(log);
        if (save) { tmpSave = new File(dir, "Saved game.vsav"); writeSave(tmpSave); zipped.add(tmpSave); }
        for (File f : more) { if (isImage(f)) { File c = copy(f, dir); attach.add(c.getName()); if (c.length() > MAX_IMAGE) notes.add(host.text("ui.report.tooBig", c.getName(), "10")); } else zipped.add(f); }
        if (dbg != null) { File t = unique(new File(dir, "Debug details.txt")); java.nio.file.Files.write(t.toPath(), dbg.getBytes(java.nio.charset.StandardCharsets.UTF_8)); attach.add(t.getName()); }
        if (shot != null) { File s = unique(new File(dir, "Screenshot.png")); ImageIO.write(shot, "png", s); attach.add(0, s.getName()); }
        if (!zipped.isEmpty()) {
          File z = new File(dir, host.shortName().replace(' ', '-') + " game files.zip");
          zip(zipped, z);
          attach.add(0, z.getName());
          if (z.length() > MAX_FILE) notes.add(host.text("ui.report.tooBig", z.getName(), "25"));
          if (tmpSave != null) tmpSave.delete();   // it is in the zip
        }
        try { if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(dir); } catch (Exception | LinkageError ignored) { }
      }
    } catch (Exception | LinkageError e) {
      notes.add(host.text("ui.report.prepareFailed", String.valueOf(e.getMessage())));
    }
    String files = dir == null ? host.text("ui.report.noFiles")
      : host.text("ui.report.filesReady", dir.getAbsolutePath(), String.join(", ", attach));
    if (!notes.isEmpty()) files += "\n" + String.join("\n", notes);
    String url = isRequest ? requestUrl(host, files) : problemUrl(host, thrown, context, files);
    BrowserSupport.openURL(url);
    GameModule gm = GameModule.getGameModule();
    if (gm != null) gm.warn(dir == null ? host.text("ui.report.openedNoFiles") : host.text("ui.report.opened", dir.getAbsolutePath()));
    if (!notes.isEmpty()) JOptionPane.showMessageDialog(host.window(), String.join("\n", notes), host.text("ui.report.title"), JOptionPane.WARNING_MESSAGE);
  }

  /** The module's bug form, every field the module knows filled in (field ids as in the tracker's forms). */
  static String problemUrl(Host host, Throwable thrown, String context, String files) {
    String title = "[" + host.shortName() + " " + host.version() + "] " + (thrown == null ? "" : thrown.getClass().getSimpleName());
    return REPO + "/issues/new?template=" + enc(PROBLEM_FORM)
      + "&title=" + enc(title)
      + "&module=" + enc(host.fullName())
      + "&environment=" + enc(host.environment())
      + "&scenario=" + enc(host.scenario())
      + "&game-state=" + enc(host.gameState(context))
      + "&files=" + enc(files)
      + (debugField(host) == null ? "" : "&debug=" + enc(debugField(host)))
      + (thrown == null ? "" : "&error=" + enc(trace(thrown, TRACE_CHARS)));
  }

  /** The rules question / request form with the module chosen. */
  static String requestUrl(Host host, String files) {
    return REPO + "/issues/new?template=" + enc(REQUEST_FORM)
      + "&title=" + enc("[" + host.shortName() + " " + host.version() + "] ")
      + "&module=" + enc(host.fullName())
      + "&environment=" + enc(host.environment() + "\n\nScenario: " + host.scenario() + "\n" + host.gameState(null))
      + "&files=" + enc(files);
  }

  public static String details(Host host, Throwable thrown, String context) {
    return "[" + host.shortName() + " " + host.version() + "]\n" + host.environment() + "\n\nScenario: " + host.scenario()
      + "\n" + host.gameState(context) + (thrown == null ? "" : "\n\n" + trace(thrown, Integer.MAX_VALUE))
      + (host.debugDetails() == null ? "" : "\n\n" + host.debugDetails());
  }

  /** The module window as the player sees it (painted, so no screen-recording permission is needed). */
  static BufferedImage capture(Window w) {
    try {
      if (!(w instanceof RootPaneContainer) || w.getWidth() <= 0 || w.getHeight() <= 0) return null;
      javax.swing.JRootPane rp = ((RootPaneContainer) w).getRootPane();
      BufferedImage im = new BufferedImage(rp.getWidth(), rp.getHeight(), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics();
      rp.paint(g);
      g.dispose();
      return im;
    } catch (RuntimeException | LinkageError e) { return null; }
  }

  /**
   * A saved game of the game as it is now, written as VASSAL's Save Game writes it, without changing the game's own
   * save file or VASSAL's "saved" state (GameState.saveGame(File) would mark the game as saved to this copy).
   */
  static void writeSave(File f) throws Exception {
    GameState gs = GameModule.getGameModule().getGameState();
    Method m = GameState.class.getDeclaredMethod("saveString");
    m.setAccessible(true);
    String s = (String) m.invoke(gs);
    Object prompt = GameModule.getGameModule().getPrefs().getValue(SaveMetaData.PROMPT_LOG_COMMENT);
    SaveMetaData meta;
    try { GameModule.getGameModule().getPrefs().setValue(SaveMetaData.PROMPT_LOG_COMMENT, Boolean.FALSE); meta = new SaveMetaData(); }
    finally { if (prompt != null) GameModule.getGameModule().getPrefs().setValue(SaveMetaData.PROMPT_LOG_COMMENT, prompt); }
    ZipWriter zw = new ZipWriter(f);
    try {
      try (OutputStream out = GameState.compressSavedGame(new BufferedOutputStream(zw.write(GameState.SAVEFILE_ZIP_ENTRY)))) {
        out.write(s.getBytes(StandardCharsets.UTF_8));
      }
      meta.save(zw);
    } finally { zw.close(); }
  }

  static void zip(List<File> files, File z) throws IOException {
    try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(z.toPath()))) {
      List<String> names = new ArrayList<>();
      for (File f : files) {
        String n = f.getName(); int k = 2;
        while (names.contains(n)) n = f.getName().replaceFirst("(\\.[^.]*)?$", " (" + (k++) + ")$1");
        names.add(n);
        out.putNextEntry(new ZipEntry(n));
        if (RosterScrub.gameFile(n)) out.write(RosterScrub.scrub(Files.readAllBytes(f.toPath())));   // the players' VASSAL passwords out of the copy (fair-play.md rule 11)
        else Files.copy(f.toPath(), out);
        out.closeEntry();
      }
    }
  }

  static boolean isImage(File f) { return f.getName().toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|gif)$"); }
  static File copy(File f, File dir) throws IOException { File t = unique(new File(dir, f.getName())); Files.copy(f.toPath(), t.toPath(), StandardCopyOption.COPY_ATTRIBUTES); return t; }
  static File unique(File f) {
    if (!f.exists()) return f;
    String n = f.getName(), base = n.replaceFirst("\\.[^.]*$", ""), ext = n.substring(base.length());
    for (int k = 2; ; k++) { File t = new File(f.getParentFile(), base + " (" + k + ")" + ext); if (!t.exists()) return t; }
  }

  public static String trace(Throwable thrown, int max) {
    StringWriter w = new StringWriter();
    thrown.printStackTrace(new PrintWriter(w));
    String s = w.toString();
    return s.length() <= max ? s : s.substring(0, max) + "\n…";
  }

  static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }

  private IssueReporter() { }
}
