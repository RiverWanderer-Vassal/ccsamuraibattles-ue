// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccsbue.ui.ViewOptions;
import ccsbue.ui.ViewOptions.Opt;
import ccue.setup.Profile;

/**
 * Zoom and figures are switched on by hand only (Mark, 16 Dec 2026: "these settings should only be enabled manually in a
 * kind of expert mode"; core standard "Zoom and figures are switched on by hand"). The battle close-up and the Figures
 * view are off by default; no Quick setup answer but Units: Figures switches either on; a close-up switched on by hand
 * stays on through every Show level. No VASSAL needed:
 *   java -cp "build/mod:<out>" ccsbue.vassal.ExpertOnlyCheck
 */
public final class ExpertOnlyCheck {
  static int fails;
  public static void main(String[] a) {
    final Profile[] st = { new Profile() }; final String[] start = { "" };
    CcsbQuickSetup q = new CcsbQuickSetup(() -> st[0], () -> start[0], s -> start[0] = s, (o, v) -> { }, d -> { }, false, true);
    check("default: close-up off", !ViewOptions.on(Opt.BATTLE_CLOSEUP));
    check("default: figures off", !ViewOptions.on(Opt.FIGURES));
    check("default reads as Show Standard (" + q.current().show + ")", q.current().show == Profile.Show.STANDARD);
    for (Profile.Show s : Profile.Show.values()) apply(q, st, p -> p.show = s, "show " + s);
    for (Profile.Automation x : Profile.Automation.values()) apply(q, st, p -> p.automation = x, "automation " + x);
    for (Profile.BoardHelp x : Profile.BoardHelp.values()) apply(q, st, p -> p.help = x, "help " + x);
    for (Profile.Style x : Profile.Style.values()) apply(q, st, p -> p.style = x, "style " + x);
    for (Profile.Experience x : Profile.Experience.values()) apply(q, st, p -> p.experience = x, "experience " + x);
    for (Profile.Show s : Profile.Show.values()) { Profile p = q.current(); p.show = s; p.style = Profile.Style.ADMIN; q.apply(p); st[0] = p; check("show " + s + " reads back (" + q.current().show + ")", q.current().show == s); }
    ViewOptions.set(Opt.BATTLE_CLOSEUP, true);
    for (Profile.Show s : Profile.Show.values()) { Profile p = q.current(); p.show = s; q.apply(p); st[0] = p; check("by hand, kept at show " + s, ViewOptions.on(Opt.BATTLE_CLOSEUP)); }
    Profile p = q.current(); p.units = Profile.Units.FIGURES; q.apply(p); check("Units: Figures picked by the player gives figures", ViewOptions.on(Opt.FIGURES));
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
  static void apply(CcsbQuickSetup q, Profile[] st, java.util.function.Consumer<Profile> f, String what) {
    Profile p = q.current(); f.accept(p); q.apply(p); st[0] = p;
    check(what + ": close-up off", !ViewOptions.on(Opt.BATTLE_CLOSEUP));
    check(what + ": figures off", !ViewOptions.on(Opt.FIGURES));
  }
  static void check(String what, boolean ok) { if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
}
