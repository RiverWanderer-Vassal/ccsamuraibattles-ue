// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.engine;

import ccue.lesson.Lesson;
import java.util.*;

/**
 * The tutorial's rule-book lessons played through (as CCN UE's LessonTest): every step's actions made with the first
 * action that fits the step, every "check:" holding once the step is done, and each Try it yourself shown reachable:
 * its "solve:" actions meet the goal for some try seed, or (with no solve lines) a search of the player's actions finds
 * the goal for some seed. -Dverbose=1 prints the decisions on the way (for writing lessons). Args: lesson ids (default all).
 */
public final class LessonTest {
  static boolean verbose = System.getProperty("verbose") != null;
  static int failures;

  public static void main(String[] args) {
    List<Lesson> all = LessonGame.library();
    if (all.isEmpty()) { System.out.println("FAIL: no lessons found"); System.exit(1); }
    Set<String> only = new HashSet<>(Arrays.asList(args));
    String seeds = System.getProperty("seeds");
    if (seeds != null) {   // writing a lesson: the lesson seeds whose steps all go as written (every check holds)
      boolean v = verbose; verbose = false;
      for (Lesson l : all) if (only.isEmpty() || only.contains(l.id)) {
        List<Long> ok = new ArrayList<>(); long keep = l.seed;
        for (long sd = 1; sd <= Long.parseLong(seeds) && ok.size() < 12; sd++) { l.seed = sd; int f = failures; quiet = true; safeRun(l); quiet = false; if (failures == f) ok.add(sd); failures = f; }
        l.seed = keep; System.out.println(l.id + ": seeds that work " + ok);
        if (ok.isEmpty()) for (Map.Entry<String, Integer> e : why.entrySet()) System.out.println("   " + e.getValue() + "x " + e.getKey());
        why.clear();
      }
      verbose = v; return;
    }
    for (Lesson l : all) if (only.isEmpty() || only.contains(l.id)) safeRun(l);
    System.out.println(failures == 0 ? "ALL OK (" + all.size() + " lessons)" : failures + " FAILURES");
    if (failures > 0) System.exit(1);
  }
  static boolean quiet;
  static String dec(LessonGame lg) { return lg.game == null ? "(the module)" : String.valueOf(lg.game.decision()); }
  static Map<String, Integer> why = new TreeMap<>();
  static void fail(Lesson l, String m) { failures++; if (!quiet) System.out.println("FAIL " + l.id + ": " + m); else why.merge(m.replaceAll("\\d+", "#").replaceAll("(candidates|at) .*", "$1 ..."), 1, Integer::sum); }
  static void say(String s) { if (verbose) System.out.println("    " + s); }

  static void safeRun(Lesson l) { try { run(l); } catch (RuntimeException e) { fail(l, "refused: " + e.getMessage()); } }
  static void run(Lesson l) {
    LessonGame lg;
    try { lg = new LessonGame(l); } catch (RuntimeException e) { fail(l, "set-up: " + e); e.printStackTrace(); return; }
    if (!quiet) System.out.println(l.id + " " + l.title + " (" + l.steps.size() + " steps)");
    for (int s = 0; s < l.steps.size(); s++) {
      Lesson.Step st = l.steps.get(s);
      say("step " + (s + 1) + ": " + st.say.replaceAll("<[^>]+>", "").substring(0, Math.min(90, st.say.replaceAll("<[^>]+>", "").length())));
      say("  decision: " + dec(lg));
      int guard = 0;
      while (!lg.stepDone && !st.isRead() && lg.line < st.lines.size() && guard++ < 50) {
        Lesson.Line ln = st.lines.get(lg.line);
        Action pick = null;
        for (Action a : lg.candidates()) { for (String p : ln.alternatives) if (Lesson.matches(a.core(), lg.resolve(p))) { pick = a; break; } if (pick != null) break; }
        if (pick == null) { fail(l, "step " + (s + 1) + ": no action fits " + ln.alternatives + " at " + lg.game.decision() + "; candidates " + cores(lg.candidates())); dumpLog(lg); return; }
        LessonGame.Result r;
        try { r = lg.act(pick); } catch (RuntimeException e) { fail(l, "step " + (s + 1) + ": " + pick.core() + " refused by the engine: " + e.getMessage()); return; }
        say("  did " + pick.core() + " -> " + r + "; now " + lg.game.decision());
        if (r == LessonGame.Result.REFUSED) { fail(l, "step " + (s + 1) + ": " + pick.core() + " refused"); return; }
      }
      for (List<String> w : st.waits) {   // the module course: the signals the step waits for, as the module would give them
        LessonGame.Result r = lg.signal(w.get(0));
        if (r == LessonGame.Result.REFUSED) { fail(l, "step " + (s + 1) + ": signal " + w.get(0) + " refused"); return; }
      }
      if (!lg.canNext()) { fail(l, "step " + (s + 1) + ": Next not offered (decision " + lg.game.decision() + ")"); return; }
      for (String c : st.checks) if (!lg.holds(c)) { fail(l, "step " + (s + 1) + ": check '" + c + "' does not hold"); dumpLog(lg); }
      if (verbose) dumpLog(lg);
      // doing what the next step asks before pressing Next moves the lesson on (Napoleonics' #151, #152, #178, #199):
      // its first action, if the game already offers one, must be taken now
      if (lg.game != null && s + 1 < l.steps.size() && !l.steps.get(s + 1).lines.isEmpty() && !l.steps.get(s + 1).lines.get(0).auto) {
        List<String> want = l.steps.get(s + 1).lines.get(0).alternatives;
        for (Action a : lg.candidates()) {
          boolean fits = false; for (String p : want) if (Lesson.matches(a.core(), lg.resolve(p))) fits = true;
          if (fits && !lg.wouldAccept(a)) { fail(l, "step " + (s + 1) + ": the next step's " + a.core() + " is refused before Next"); break; }
          if (fits) break;
        }
      }
      lg.next();
    }
    Lesson.Try t = l.tryIt;
    if (t == null) { fail(l, "no try"); return; }
    if ("none".equals(t.goal)) return;
    say("try: " + t.goal + "; decision " + dec(lg));
    if (quiet) return;
    if (t.goal.startsWith("seen ")) {   // the module course: the signals its goal names
      lg.startTry(); LessonGame.Result r = null;
      for (String c : t.goal.split("\\s+and\\s+")) r = lg.signal(c.trim().substring(5).trim());
      if (r != LessonGame.Result.TRY_SUCCESS) fail(l, "the try's goal '" + t.goal + "' was not met by its signals");
      return;
    }
    boolean met = false;
    for (int seed = 0; seed < 60 && !met; seed++) {
      LessonGame.TRY_SEEDS = new Random(seed);
      lg.startTry();
      if (!t.solve.isEmpty()) {
        for (String sv : t.solve) {
          if (lg.goalMet() || !lg.trying) break;
          Action pick = null;
          for (Action a : lg.candidates()) if (Lesson.matches(a.core(), lg.resolve(sv))) { pick = a; break; }
          if (pick == null) break;
          LessonGame.Result r = lg.act(pick);
          if (r == LessonGame.Result.TRY_SUCCESS) met = true;
          if (r != LessonGame.Result.ACCEPTED) break;
        }
      } else met = search(lg, new Random(seed * 31 + 7));
    }
    if (quiet) return;   // a seed search checks the steps only
    if (!met) fail(l, "the try's goal '" + t.goal + "' was never met");
    else say("try met");
  }
  /** Random play of the player's actions until the try ends: met or not. */
  static boolean search(LessonGame lg, Random r) {
    for (int i = 0; i < 80 && lg.trying; i++) {
      List<Action> c = lg.candidates(); if (c.isEmpty()) return false;
      // prefer doing something over ending a phase
      List<Action> busy = new ArrayList<>(); for (Action a : c) if (!a.type.name().endsWith("_DONE")) busy.add(a);
      Action a = !busy.isEmpty() && r.nextInt(5) > 0 ? busy.get(r.nextInt(busy.size())) : c.get(r.nextInt(c.size()));
      LessonGame.Result res;
      try { res = lg.act(a); } catch (RuntimeException e) { continue; }
      if (res == LessonGame.Result.TRY_SUCCESS) return true;
      if (res == LessonGame.Result.TRY_OVER) return false;
    }
    return false;
  }
  static List<String> cores(List<Action> l) { List<String> s = new ArrayList<>(); for (Action a : l) s.add(a.core()); return s; }
  static void dumpLog(LessonGame lg) { if (!verbose) return; List<String> log = lg.game.log(); for (int i = Math.max(0, log.size() - 12); i < log.size(); i++) System.out.println("      | " + log.get(i)); }
}
