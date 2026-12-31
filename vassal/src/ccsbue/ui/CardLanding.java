// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccsbue.engine.Board.Hex;
import ccsbue.engine.Card;
import ccsbue.engine.Game;
import ccsbue.engine.Board.Flank;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * A Command card played lands where it acts (cc-ue-core standards; Mark, 10 Nov 2026, from CCN UE #157 and #177): it comes
 * in from its player's edge and lands, large, over the section it orders (the middle of the battlefield for a card that
 * orders several sections or none), and waits there until its viewer acknowledges it: a click, or a drag onto the card
 * table, puts it on the played pile; a drag anywhere else moves it aside, and it stays where it is dropped. A new turn
 * sends the last turn's cards off. A card this screen's player plays from the hand in its own window is not landed. Only
 * the cards the log names as played are shown; nothing lands for lines already there when a game is opened, stepped
 * through or jumped (an undo, a catch-up). With Animation off it is simply shown there.
 * Core {@link ccue.ui.CardLanding} (v0.122.0) flies, holds, paints and takes the clicks; this game says which cards, where.
 */
final class CardLanding extends ccue.ui.CardLanding<Side, CardLanding.Play> {
  /** A Samurai Battles card: the card, the sections it orders (empty: the middle), the turn it was played in. */
  static final class Play extends ccue.ui.CardLanding.Play<Side> {
    final Card card; final EnumSet<Flank> secs; final int turn;
    Play(BufferedImage im, Side s, Card c, EnumSet<Flank> secs, int turn) { super(im, s, true); card = c; this.secs = secs; this.turn = turn; }
  }

  final BoardCanvas bc;
  String seenKey; int seenLog = -1, seenHist = -1;

  CardLanding(BoardCanvas bc) { this.bc = bc; ccue.ui.CardLanding.time = ccue.show.Clock::now; }

  // ---------------------------------------------------------------- the board's answers
  @Override protected double boardW() { return bc.boardW(); }
  @Override protected double boardH() { return bc.boardH(); }
  @Override protected double hexR() { return BoardCanvas.R; }
  @Override protected boolean down(Side s) { return (s == Side.BOTTOM) != bc.flipped; }
  @Override protected Color sideColor(Side s) { return bc.sideColor(s); }
  @Override protected double placeX(Play p, Set<Long> used) {
    Game g = bc.g(); if (g == null || p.secs.isEmpty()) return bc.boardW() / 2;
    double x = 0; int k = 0;
    for (Hex h : g.board.allHexes()) { EnumSet<Flank> f = g.board.flanks(h, p.side); f.retainAll(p.secs); if (!f.isEmpty()) { x += bc.centre(h).getX(); k++; } }
    return k == 0 ? bc.boardW() / 2 : x / k;
  }
  @Override protected boolean animate() { return ViewOptions.on(ViewOptions.Opt.ANIMATION); }
  @Override protected String acknowledgeText() { return I18n.t("ui.landing.hint"); }
  @Override protected boolean film() { return bc.film; }
  @Override protected void repaint() { bc.repaint(); }
  @Override protected void repaintTable() { if (bc.panel != null) bc.panel.table.repaint(); }
  @Override protected boolean hits(Rectangle2D r, Point at) { return bc.hitsUpright(r, at.x, at.y); }
  @Override protected javax.swing.JComponent board() { return bc; }
  @Override protected Point2D toScreen(double x, double y) { return bc.toScreen(x, y); }
  @Override protected double scaleAt(Point2D b) { return bc.scaleAt(b); }
  @Override protected javax.swing.JComponent cornerTarget() { return bc.panel == null ? null : bc.panel.table; }

  // ---------------------------------------------------------------- following the log
  /** Called as the board is painted: the cards the log has named as played since the last call. An Inspired issue is two
   *  cards over the same section, side by side (Mark, 16 Nov 2026). */
  void update(Game g) {
    if (g == null) return;
    List<Msg> lm = g.logMsgs(); int n = lm.size(), h = g.historySize();
    String key = bc.gameKey;   // the same game rebuilt keeps its key
    boolean other = !Objects.equals(key, seenKey);
    boolean jump = seenLog < 0 || other || n < seenLog || h < seenHist || h - seenHist > 3;
    if (jump) { if (n < seenLog || h < seenHist || other) { plays.clear(); rects.clear(); } seenKey = key; seenLog = n; seenHist = h; return; }
    long now = now(); int k = 0; boolean anim = animate();
    for (int i = seenLog; i < n; i++) {
      Msg m = lm.get(i); Object[] a = m.args;
      if ("log.turn".equals(m.key)) { sendOffAll(); continue; }   // a turn's end clears its cards from every screen (core v0.204.0; Mark, 31 Dec 2026)
      if (a.length < 2 || !(a[0] instanceof Side) || !(a[1] instanceof Card)) continue;
      Side s = (Side) a[0]; Card c = (Card) a[1];
      EnumSet<Flank> secs = EnumSet.noneOf(Flank.class); int copies = 1;
      switch (m.key) {
        case "log.plays": { Flank f = c.namedFlank() != null ? c.namedFlank() : c.inspiredFlank(); if (f != null) secs.add(f); break; }
        case "log.epicField": case "log.epicInspired":
          if (a.length > 2 && a[2] instanceof Msg.K) { String code = ((Msg.K) a[2]).key.replace("epic.secs.", ""); for (char ch : code.toCharArray()) if ("LCR".indexOf(ch) >= 0) secs.add(Flank.values()["LCR".indexOf(ch)]); }
          if (m.key.equals("log.epicInspired")) copies = 2;
          break;
        case "log.epicArmy": break;
        default: continue;
      }
      if (ownWindow(s)) continue;
      BufferedImage im = CardFaces.image(c); if (im == null) continue;
      int turn = g.turn();
      for (Play p : new ArrayList<>(plays)) if (p.turn != turn && p.offAt == 0) sendOff(p);   // a new turn sends the last turn's cards off
      for (int j = 0; j < copies; j++) { Play p = new Play(im, s, c, secs, turn); p.t0 = anim ? now + (k++) * 150L : now - FLY_MS; plays.add(p); }
    }
    startTimer();
    seenLog = n; seenHist = h;
  }
  /** This screen's player played it from the hand in its own window: it is not landed on his battlefield. */
  boolean ownWindow(Side s) {
    GamePanel p = bc.panel;
    return p != null && p.handWin != null && bc.c.canAct(s) && !bc.c.canAct(s.other());
  }
}
