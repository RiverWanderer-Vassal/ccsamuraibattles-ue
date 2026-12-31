// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.lessons;

import java.util.*;

/**
 * A lesson of the interactive tutorial, as CCA UE's (ccaue.lessons.Lesson) and CCN UE's (Mark, 31 Dec 2026: "Develop
 * lessons" for Samurai Battles), read from its own file. Game-neutral (no rules types here): a
 * candidate for cc-ue-core (docs/seeding.md), with the game supplying the battlefield, the actions and the goals.
 *
 * <p>A lesson is a small battlefield of its own (never a full scenario: Guest Module rules, ccancients-ue #20 section 0),
 * the hands to deal, a seed (so its dice are the same each time), actions applied before it begins, then steps, then a
 * "Try it yourself" with a goal. It ends when the goal is met or the try's turn is over: no free play afterwards.
 *
 * <p>File format, one item per line ({@code #} starts a comment):
 * <pre>
 * lesson: base-01                 id (course-number)
 * course: base                    the course it belongs to
 * title: The battlefield
 * rules: Rule book: Ranged Combat
 * seed: 7
 * player: BOTTOM                  the side the player plays (the other side's answers are scripted)
 * options: DECK:BASE              start options (optional)
 * hand: BOTTOM PROBE_CENTER ...   the cards a side holds at the start
 * dragons: BOTTOM AMBUSH ...      the Dragon cards a side holds at the start (none if not given)
 * honor: BOTTOM 5                 a side's Honor &amp; Fortune tokens at the start (else the scenario's)
 * pre: PLAY_CARD|ATTACK_CENTER    actions applied before the first step (in order)
 * scenario:                       the battlefield in the game's scenario format, up to "end"
 * ...
 * end
 * step:                           a step: what to read, what to do
 * say: text (HTML)                (several say: lines join with a space)
 * light: spec                     what to light on the battlefield (hexes "x,y", UNITS:BOTTOM, LEADERS, T:HILL...)
 * card: CARD                      a Command card's face shown above the text (the Cards sections)
 * do: PATTERN [or PATTERN] [xN]   an action the player must make (in order); '*' matches any field; "@x,y" is the piece
 *                                 that starts on that hex; xN: N times; x+: as long as the game asks for it (a retreat of
 *                                 as many hexes as the dice say), none if it does not
 * auto: ACTION                    an action the lesson makes itself at that point
 * done: text                      shown when the step's actions are made, with Next
 * check: CONDITION                (tests only) true once the step is done: how the seed is chosen
 * try:                            the Try it yourself
 * from: start | pre | here        where it begins (default: here, the position the steps left)
 * say: text
 * goal: CONDITION                 the game decides (none: just look around, then Finish)
 * solve: ACTION                   (tests only) a way to the goal
 * success: text
 * </pre>
 */
public final class Lesson {
  public String id = "", course = "", title = "", rules = "", player = "BOTTOM", scenario = "", where = "battlefield";
  /** A lesson with no battlefield of its own: its coach stands beside the module's own windows (the "Using the module"
   *  course, as CCN UE's). */
  public boolean inModule() { return "module".equals(where) || scenario.trim().isEmpty(); }
  public long seed = 1;
  public final List<String> options = new ArrayList<>(), pre = new ArrayList<>();
  public final Map<String, List<String>> hands = new LinkedHashMap<>(), dragons = new LinkedHashMap<>();
  public final Map<String, Integer> honor = new LinkedHashMap<>();
  public final List<Step> steps = new ArrayList<>();
  public Try tryIt;

  /** One line of a step: an action to make ("do", with its alternatives and count; -1 "x+": while the game asks for it) or
   *  to apply ("auto"). */
  public static final class Line {
    public final boolean auto; public final List<String> alternatives; public final int count;
    Line(boolean auto, List<String> alternatives, int count) { this.auto = auto; this.alternatives = alternatives; this.count = count; }
  }
  public static final class Step {
    public String say = "", light = "", done = "", card = "";
    /** (module course) what to light in the module's own windows (core Coach anchors), the window the step opens as
     *  it begins, and what to do there, shown in green while the step waits. */
    public String point = "", open = "", todo = "";
    /** (module course) the signals the step waits for, each a list of alternatives (all lines, in any order). */
    public final List<List<String>> waits = new ArrayList<>();
    public final List<Line> lines = new ArrayList<>();
    public final List<String> checks = new ArrayList<>();
    public boolean isRead() { return lines.isEmpty() && waits.isEmpty(); }
  }
  public static final class Try {
    public String from = "here", say = "", goal = "none", success = "", point = "", open = "";
    public final List<String> solve = new ArrayList<>();
  }

  public static Lesson parse(String text) {
    Lesson l = new Lesson(); Step st = null; Try tr = null; StringBuilder scen = null;
    for (String raw : text.split("\\r?\\n")) {
      if (scen != null) {
        if (raw.trim().equals("end")) { l.scenario = scen.toString(); scen = null; } else scen.append(raw.trim()).append('\n');
        continue;
      }
      String s = raw.trim();
      if (s.isEmpty() || s.startsWith("#")) continue;
      if (s.equals("scenario:")) { scen = new StringBuilder(); continue; }
      if (s.equals("step:")) { st = new Step(); l.steps.add(st); tr = null; continue; }
      if (s.equals("try:")) { tr = new Try(); l.tryIt = tr; st = null; continue; }
      int k = s.indexOf(':'); if (k < 0) continue;
      String key = s.substring(0, k).trim(), v = settings(s.substring(k + 1).trim());
      if (tr != null) {
        switch (key) {
          case "from": tr.from = v; break;
          case "say": tr.say = join(tr.say, v); break;
          case "goal": tr.goal = v; break;
          case "solve": tr.solve.add(v); break;
          case "success": tr.success = join(tr.success, v); break;
          case "point": tr.point = v; break;
          case "open": tr.open = v; break;
          default:
        }
        continue;
      }
      if (st != null) {
        switch (key) {
          case "say": st.say = join(st.say, v); break;
          case "light": st.light = v; break;
          case "card": st.card = v; break;
          case "point": st.point = v; break;
          case "open": st.open = v; break;
          case "todo": st.todo = join(st.todo, v); break;
          case "wait": st.waits.add(Arrays.asList(v.split("\\s+or\\s+"))); break;
          case "done": st.done = join(st.done, v); break;
          case "check": st.checks.add(v); break;
          case "do": case "auto": {
            int n = 1; String p = v;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\s+x(\\d+|\\+)$").matcher(p);
            if (m.find()) { n = m.group(1).equals("+") ? -1 : Integer.parseInt(m.group(1)); p = p.substring(0, m.start()); }
            st.lines.add(new Line(key.equals("auto"), Arrays.asList(p.trim().split("\\s+or\\s+")), n));
            break;
          }
          default:
        }
        continue;
      }
      switch (key) {
        case "lesson": l.id = v; break;
        case "course": l.course = v; break;
        case "title": l.title = v; break;
        case "rules": l.rules = v; break;
        case "seed": l.seed = Long.parseLong(v); break;
        case "player": l.player = v; break;
        case "options": l.options.addAll(Arrays.asList(v.split("\\s+"))); break;
        case "hand": { String[] w = v.split("\\s+"); l.hands.put(w[0], new ArrayList<>(Arrays.asList(w).subList(1, w.length))); break; }
        case "dragons": { String[] w = v.split("\\s+"); l.dragons.put(w[0], new ArrayList<>(Arrays.asList(w).subList(1, w.length))); break; }
        case "honor": { String[] w = v.split("\\s+"); l.honor.put(w[0], Integer.parseInt(w[1])); break; }
        case "pre": l.pre.add(v); break;
        case "where": l.where = v; break;
        default:
      }
    }
    return l;
  }
  static String join(String a, String b) { return a.isEmpty() ? b : a + (cjk(a.charAt(a.length() - 1)) || cjk(b.isEmpty() ? ' ' : b.charAt(0)) ? "" : " ") + b; }
  /** Chinese and Japanese text has no spaces between sentences (the lessons' translations, as CCN UE). */
  static boolean cjk(char c) { return (c >= '\u3000' && c <= '\u30ff') || (c >= '\u4e00' && c <= '\u9fff') || (c >= '\uff00' && c <= '\uffef'); }

  /** Does an action's text (fields joined by '|') match a pattern? '*' matches any one field; a trailing "|**" any rest. */
  public static boolean matches(String action, String pattern) {
    String[] a = action.split("\\|", -1), p = pattern.split("\\|", -1);
    boolean rest = p.length > 0 && p[p.length - 1].equals("**");
    int n = rest ? p.length - 1 : p.length;
    if (rest ? a.length < n : a.length != n) return false;
    for (int i = 0; i < n; i++) if (!p[i].equals("*") && !p[i].equals(a[i])) return false;
    return true;
  }

  /** {settings}: where this module's own settings are, by system (core Settings.where()). */
  static String settings(String v) { return v.contains("{settings}") ? v.replace("{settings}", ccue.setup.Settings.where()) : v; }
  /** Does a signal from the module fit a wait pattern (both already resolved to words)? Case, HTML, a trailing "…" or
   *  "..." and spacing are ignored; a pattern ending in '*' matches the start of the signal. */
  public static boolean signalMatches(String signal, String pattern) {
    String a = norm(signal), p = norm(pattern);
    if (p.endsWith("*")) return a.startsWith(p.substring(0, p.length() - 1).trim());
    return a.equals(p);
  }
  static String norm(String t) {
    if (t == null) return "";
    String x = t.replaceAll("<[^>]+>", "").replace('\u00a0', ' ').replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    while (x.endsWith("\u2026") || x.endsWith("...")) x = x.substring(0, x.length() - (x.endsWith("...") ? 3 : 1)).trim();
    return x;
  }
}
