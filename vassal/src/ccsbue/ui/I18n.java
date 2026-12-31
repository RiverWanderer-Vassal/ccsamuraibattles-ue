// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;
import ccue.engine.Side;
import ccue.engine.Msg;
import ccue.engine.GameError;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccue.engine.GameError;
import ccsbue.engine.*;
import java.util.Locale;

/**
 * The UI's language. Every visible string goes through here: {@link #t} for UI text keys ("ui.…"),
 * {@link #r} for engine messages (log, prompts, dice), {@link #err} for rejected actions.
 * The host sets the language once at start-up (VASSAL: its own language preference; stand-alone: -Dccsbue.lang
 * or the system locale).
 */
public final class I18n {
  private I18n() {}
  private static Text T = Text.of(System.getProperty("ccsbue.lang", Locale.getDefault().getLanguage()));

  static { ccsbue.engine.LessonGame.TEXT.language = T.lang; }   // the lessons follow the module's language
  public static void setLanguage(String lang) { T = Text.of(lang); ccsbue.engine.LessonGame.TEXT.language = T.lang; }
  public static String language() { return T.lang; }
  public static Text text() { return T; }

  /** UI text for a key, with {0}… arguments (see Text for the template syntax). */
  public static boolean has(String key) { return T.has(key); }
  public static String t(String key, Object... args) { return T.t(key, args); }
  /** An engine message rendered in this language with the game's names. */
  public static String r(Game g, Msg m) { return m == null ? "" : T.render(g, m); }
  /** The message of a rejected action in this language. */
  public static String err(Game g, Throwable ex) {
    if (ex instanceof GameError) return T.render(g, ((GameError) ex).msg);
    return ex.getMessage();
  }
  public static String piece(Game g, Piece p) { return T.piece(g, p); }
  public static String place(Game g, Board.Hex h) { return T.place(g, h); }
  public static String describe(Game g, Board.Hex h) { return T.describe(g, h); }
  public static String side(Game g, Side s) { return T.side(g, s); }
  public static String card(Card c) { return T.card(c); }
  public static String dragon(Dragon d) { return T.dragon(d); }
  public static String kind(Types.Kind k) { return T.kind(k); }
  /** The first letter in capitals (place phrases start a sentence or a heading). */
  public static String cap(String s) { return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1); }
}
