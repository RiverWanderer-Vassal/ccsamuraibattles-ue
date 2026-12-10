package ccue.setup;

import java.util.*;

/**
 * A player's Quick setup answers (docs/quick-setup.md; Mark, 22 Nov 2026): the play-style levels, the names he goes by
 * and what he agrees to share. Core holds only these levels; each game turns them into its own preferences
 * ({@link QuickSetupGame#apply}), so no game rule lives here. {@link #DEFAULTS} is today's defaults in every game: a
 * player who presses Next all the way through changes nothing.
 */
public final class Profile {
  public enum Experience { NEW, BOARD_GAME, VASSAL }
  /** Which of the game's earlier VASSAL modules the player knows, when Experience is VASSAL (Mark, 24 Nov 2026: split
   *  "I've played it on VASSAL" into v4 and v5). RULES_FREE: the older module with no rules checks (CCN v4); ASSISTED: the
   *  newer one that works results out (CCN v5). The game names them ({@link QuickSetupGame#earlierModule}). */
  public enum Earlier { ANY, RULES_FREE, ASSISTED }
  /** How the player likes to play (Mark, 24 Nov 2026): ADMIN, the module does the admin (dice, hits, retreats,
   *  bookkeeping) and asks only for decisions; TABLE, the board game's pace: the player drags the pieces and gives each
   *  command, with the rules still checked ("Not pure manual no. but drag and drop and commands etc, as long as rules are
   *  not broken"). TABLE starts at the most hands-on level. */
  public enum Style { ADMIN, TABLE }
  /** No Manual (rules off) level (Mark, 22 Nov 2026): Manual stays a choice made in a game. */
  public enum Automation { HANDS_ON, STANDARD, ASSISTED, FULL }
  public enum BoardHelp { FULL, LIGHT, CLEAN }
  public enum Show { CINEMATIC, STANDARD, BRISK, NONE }
  public enum Sound { ON, KEY_MOMENTS, OFF }
  public enum Units { BLOCKS, FIGURES, LABELS }
  public enum Opponent { ONLINE, EMAIL, COMPUTER, SOLO }
  /** How a solo player handles the two hands (Mark, 24 Nov 2026): open hands, Richard Borg's Power of Three, GMT's CDG Solo System. */
  public enum SoloMode { NORMAL, POWER_OF_THREE, CDG }
  /** Where the player usually plays (Mark, 26 Nov 2026: "help folks get their preferred laptop and desktop configs auto
   *  setup on start"): the layout a screen arrangement starts from the first time the module sees it (ccue.ui.ScreenLayouts).
   *  LAPTOP is today's layout (the 13-inch benchmark); DESKTOP gives a big screen, or two, more room. */
  public enum Screen { LAPTOP, DESKTOP }

  public Experience experience = Experience.BOARD_GAME;
  public Earlier earlier = Earlier.ANY;
  public Style style = Style.ADMIN;
  public Automation automation = Automation.STANDARD;
  public BoardHelp help = BoardHelp.FULL;
  public Show show = Show.STANDARD;
  public Sound sound = Sound.ON;
  public Units units = Units.BLOCKS;
  public Opponent opponent = Opponent.ONLINE;
  /** The solo system new solo games start with (asked when the usual opponent is Myself). */
  public SoloMode soloMode = SoloMode.NORMAL;
  public Screen screen = Screen.LAPTOP;
  /** The name shown in games (a module preference: VASSAL's own name setting is never changed). Empty: the VASSAL name. */
  public String displayName = "";
  /** Public user names, optional, kept on this computer; sent only with a result or report the player chooses to send.
   *  Never VASSAL's user id, which is the password. */
  public String ccnNet = "", bgg = "", vassalForum = "", discord = "";
  /** Sharing (docs/privacy.md): test reports; game results when that service starts; the C&C.net name on results. */
  public boolean testReports = true, results = false, resultsName = false;

  public static final Profile DEFAULTS = new Profile();

  public Profile copy() { return decode(encode()); }

  /** The fields in a fixed order, for storing, comparing and the summary page. */
  public static final List<String> FIELDS = Collections.unmodifiableList(Arrays.asList(
      "experience", "earlier", "style", "automation", "help", "show", "sound", "units", "screen", "opponent", "soloMode",
      "displayName", "ccnNet", "bgg", "vassalForum", "discord", "testReports", "results", "resultsName"));

  public String get(String f) {
    switch (f) {
      case "experience": return experience.name(); case "earlier": return earlier.name(); case "style": return style.name(); case "automation": return automation.name(); case "help": return help.name();
      case "show": return show.name(); case "sound": return sound.name(); case "units": return units.name(); case "screen": return screen.name(); case "opponent": return opponent.name(); case "soloMode": return soloMode.name();
      case "displayName": return displayName; case "ccnNet": return ccnNet; case "bgg": return bgg; case "vassalForum": return vassalForum; case "discord": return discord;
      case "testReports": return String.valueOf(testReports); case "results": return String.valueOf(results); case "resultsName": return String.valueOf(resultsName);
      default: throw new IllegalArgumentException(f);
    }
  }
  /** Sets a field from its stored text; an unknown field or value is ignored (a newer or older module's setting). */
  public void set(String f, String v) {
    if (v == null) return;
    try {
      switch (f) {
        case "experience": experience = Experience.valueOf(v); break; case "earlier": earlier = Earlier.valueOf(v); break; case "style": style = Style.valueOf(v); break; case "automation": automation = Automation.valueOf(v); break;
        case "help": help = BoardHelp.valueOf(v); break; case "show": show = Show.valueOf(v); break; case "sound": sound = Sound.valueOf(v); break;
        case "units": units = Units.valueOf(v); break; case "screen": screen = Screen.valueOf(v); break; case "opponent": opponent = Opponent.valueOf(v); break;
        case "soloMode": soloMode = SoloMode.valueOf(v); break;
        case "displayName": displayName = v.trim(); break; case "ccnNet": ccnNet = v.trim(); break; case "bgg": bgg = v.trim(); break;
        case "vassalForum": vassalForum = v.trim(); break; case "discord": discord = v.trim(); break;
        case "testReports": testReports = Boolean.parseBoolean(v); break; case "results": results = Boolean.parseBoolean(v); break;
        case "resultsName": resultsName = Boolean.parseBoolean(v); break;
        default: break;
      }
    } catch (IllegalArgumentException e) { /* a value this version does not know: keep the default */ }
  }

  /** One line for a hidden preference: {@code field=value} pairs joined by {@code ;}, values %-escaped. */
  public String encode() {
    StringBuilder b = new StringBuilder();
    for (String f : FIELDS) { if (b.length() > 0) b.append(';'); b.append(f).append('=').append(esc(get(f))); }
    return b.toString();
  }
  public static Profile decode(String s) {
    Profile p = new Profile();
    if (s == null) return p;
    for (String part : s.split(";")) { int i = part.indexOf('='); if (i > 0) p.set(part.substring(0, i), unesc(part.substring(i + 1))); }
    return p;
  }
  /** The fields whose values differ from {@code before}: what Apply changes (the summary lists only these). */
  public List<String> changedFrom(Profile before) {
    List<String> out = new ArrayList<>();
    for (String f : FIELDS) if (!get(f).equals(before.get(f))) out.add(f);
    return out;
  }
  static String esc(String v) { return v.replace("%", "%25").replace(";", "%3B").replace("=", "%3D").replace("\n", " "); }
  static String unesc(String v) { return v.replace("%3D", "=").replace("%3B", ";").replace("%25", "%"); }
  @Override public boolean equals(Object o) { return o instanceof Profile && ((Profile) o).encode().equals(encode()); }
  @Override public int hashCode() { return encode().hashCode(); }
  @Override public String toString() { return encode(); }
}
