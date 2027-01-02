// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccsbue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The prompt's question never lies under its answers (core PromptWrap, v0.259.0; Mark's 0.0.110 picture "Discard a Drago /
 *  & Fortune?"). Lays the real prompt strip out at both core BrowserFrame.CHECK_SIZES, with Mac-sized fonts, in English,
 *  German and French, at the Dragon card questions with the most card buttons the game offers (the end-of-turn discard and
 *  the answer to the opponent's card, three Dragon cards in hand), and fails on any PromptWrap.overlaps fault. Prints ALL OK.
 *    xvfb-run java -cp "build/mod:$V/*:build/harness" ccsbue.ui.PromptWrapCheck [outDir] */
public final class PromptWrapCheck {
  static int fails, checks;
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : null; if (out != null) new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccsbue.art", "art"));
    SwingUtilities.invokeAndWait(ccue.ui.BrowserFrame::macFonts);
    for (String lang : new String[] { "en", "de", "fr" }) for (int[] sz : ccue.ui.BrowserFrame.CHECK_SIZES) for (Decision.Kind k : new Decision.Kind[] { Decision.Kind.DRAGON_DISCARD, Decision.Kind.DRAGON }) {
      I18n.setLanguage(lang);
      String tag = lang + "-" + sz[0] + "x" + sz[1] + "-" + k;
      List<String> f = new ArrayList<>(); boolean[] seen = new boolean[1];
      SwingUtilities.invokeAndWait(() -> {
        Game g = new Game(Scenario.parse(Scenarios.text("G01")), new Random(11));
        Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
        p.tourStep = -1; p.tourShown = true;
        JFrame fr = new JFrame(); fr.setContentPane(p); fr.setBounds(0, 0, sz[0], sz[1]); fr.setVisible(true);
        g.start();
        // play on (both sides at random) until the wanted Dragon card question comes with the most cards to offer
        RandomPlayer rp = new RandomPlayer(new Random(5));
        for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision(); if (d == null) break;
          if (d.kind == k && d.options.size() >= (k == Decision.Kind.DRAGON ? 1 : 3)) { seen[0] = true; break; }
          try { s.act(rp.choose(g)); } catch (RuntimeException e) { break; }
        }
        p.refresh(); fr.validate();
        p.doLayout(); fr.getContentPane().validate();
      });
      Thread.sleep(300);
      SwingUtilities.invokeAndWait(() -> {
        GamePanel p = (GamePanel) ((JFrame) SwingUtilities.getWindowAncestor(findPanel())).getContentPane();
        p.wrapPrompt(); p.prompt.revalidate(); SwingUtilities.getWindowAncestor(p).validate();
        f.addAll(ccue.ui.PromptWrap.overlaps(p.prompt, p.promptText));
        if (out != null) { Component c = p.prompt; BufferedImage im = new BufferedImage(Math.max(1, c.getWidth()), Math.max(1, c.getHeight()), BufferedImage.TYPE_INT_RGB);
          Graphics2D gr = im.createGraphics(); c.paintAll(gr); gr.dispose(); try { javax.imageio.ImageIO.write(im, "png", new File(out, tag + ".png")); } catch (Exception e) { } }
        System.out.println(tag + (seen[0] ? "" : " (question not reached)") + ": " + (f.isEmpty() ? "ok" : f) + " | " + plain(p.promptText.getText()));
        SwingUtilities.getWindowAncestor(p).dispose();
      });
      checks++; if (!seen[0]) { fails++; System.out.println("FAIL " + tag + ": the question was not reached"); }
      if (!f.isEmpty()) { fails++; System.out.println("FAIL " + tag + ": " + f); }
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " strips)" : fails + " of " + checks + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
  static GamePanel last;
  static Component findPanel() {
    for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof JFrame && ((JFrame) w).getContentPane() instanceof GamePanel) return ((JFrame) w).getContentPane();
    return null;
  }
  static String plain(String t) { return t == null ? "" : t.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim(); }
}
