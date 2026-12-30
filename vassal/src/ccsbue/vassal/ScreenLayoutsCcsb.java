// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.vassal;

import ccue.setup.Profile;
import ccue.ui.BattlefieldWindow;
import ccue.ui.ChatPlace;
import ccue.ui.ScreenLayouts;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;
import VASSAL.build.GameModule;

/**
 * CCSB's layouts for each set of screens (core v0.49.0 ScreenLayouts, standard "A layout for each set of screens"; Mark,
 * 26 Nov 2026: "can we do anything to help folks get their preferred laptop and desktop configs auto setup on start?"),
 * as CCN's ScreenLayoutsCcn: the chat's place and sizes, the main window, where the hand goes and the battlefield's own
 * window are kept on this computer for each arrangement of screens, and put back when that arrangement is seen again.
 */
final class ScreenLayoutsCcsb {
  private ScreenLayoutsCcsb() {}
  static String lastSig;
  static volatile boolean started;

  static void install(CCSBUEModule m, GameModule gm) {
    ScreenLayouts.add(ScreenLayouts.chat());
    // the main window: kept per set of screens and put back when the screens change, not before the module has shown it
    ScreenLayouts.Part main = ScreenLayouts.window("main", gm::getPlayerWindow);
    ScreenLayouts.add(ScreenLayouts.part("main", main::get, v -> { if (started) main.set(v); }));
    ScreenLayouts.add(ScreenLayouts.part("hand", () -> node("ccsbue/hand"), v -> {
      if (v == null || v.isEmpty()) return;
      putNode("ccsbue/hand", v);
      if (m.panel != null) SwingUtilities.invokeLater(m.panel::handLayoutRestored);
    }));
    ScreenLayouts.add(ScreenLayouts.part("battlefield", () -> node(BattlefieldWindow.prefsNode), v -> { if (v != null && !v.isEmpty()) putNode(BattlefieldWindow.prefsNode, v); }));
    ScreenLayouts.firstTime = sig -> {
      boolean known = lastSig != null;   // a new set of screens after another: its kind's layout when the kind changed
      if (known && ScreenLayouts.looksLikeLaptop(sig) != ScreenLayouts.looksLikeLaptop(lastSig))
        start(m, ScreenLayouts.looksLikeLaptop(sig) ? Profile.Screen.LAPTOP : Profile.Screen.DESKTOP);
    };
    ScreenLayouts.onSwitch = sig -> lastSig = sig;
    // once the main window is up and Vassal has put it where it was: put back this set of screens' layout, then watch
    javax.swing.Timer t = new javax.swing.Timer(1500, null);
    t.addActionListener(e -> {
      if (!gm.getPlayerWindow().isShowing()) return;
      t.stop();
      ScreenLayouts.start("ccsbue");
      lastSig = ScreenLayouts.signature();
      started = true;
      PreGameBar.apply();   // the kept chat place may have just opened the chat: none on the Start Screen
      if (m.shownCard != null) m.fitWindow(m.shownCard);   // the launch size: the page shown, within the screen
    });
    t.start();
  }

  /** The layout a kind of screen starts from (Quick setup's "Where do you usually play?", and a new set of screens of the
   *  other kind): a laptop the chat below the battlefield and the hand where the layout chooses; a desk the chat in a
   *  column on the right. */
  static void start(CCSBUEModule m, Profile.Screen s) {
    boolean desk = s == Profile.Screen.DESKTOP;
    ChatPlace.setPlace(desk ? ChatPlace.Place.RIGHT : ChatPlace.Place.BELOW);
    if (!desk) {
      ccsbue.ui.ViewOptions.setHandLayout("AUTO");
      if (m.panel != null) SwingUtilities.invokeLater(m.panel::handLayoutRestored);
      if (BattlefieldWindow.isOpen()) BattlefieldWindow.close(true);
    }
  }

  /** A java.util.prefs node's values as one line ("k=v" joined by tabs), and back. */
  static String node(String path) {
    try {
      Preferences p = Preferences.userRoot().node(path);
      StringBuilder b = new StringBuilder();
      String[] keys = p.keys(); java.util.Arrays.sort(keys);
      for (String k : keys) { if (b.length() > 0) b.append('\t'); b.append(k).append('=').append(p.get(k, "")); }
      return b.toString();
    } catch (Exception e) { return null; }
  }
  static void putNode(String path, String v) {
    Preferences p = Preferences.userRoot().node(path);
    for (String kv : v.split("\t")) { int i = kv.indexOf('='); if (i > 0) p.put(kv.substring(0, i), kv.substring(i + 1)); }
  }
}
