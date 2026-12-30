// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Samurai Battles game code, not LGPL.
package ccsbue.ui;

import java.awt.AWTEvent;
import java.awt.Toolkit;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;
import javax.swing.ToolTipManager;

/**
 * Hover text stays up while the pointer is on the control (core standard "Hover text"; register item tooltip.stays): the
 * shared ToolTipManager's dismiss delay is raised when the pointer enters a control with hover text and put back when it
 * leaves; never a Vassal preference. Possibly core: plain Swing, no game types.
 */
public final class HoverStays {
  private HoverStays() { }
  static final int LONG = 60_000;
  static int dismiss = -1;
  static boolean installed;
  public static void install() {
    if (installed) return;
    installed = true;
    Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
      if (!(e.getSource() instanceof JComponent)) return;
      ToolTipManager tm = ToolTipManager.sharedInstance();
      if (e.getID() == MouseEvent.MOUSE_ENTERED && ((JComponent) e.getSource()).getToolTipText() != null) {
        if (dismiss < 0) dismiss = tm.getDismissDelay();
        tm.setDismissDelay(Math.max(dismiss, LONG));
      } else if (e.getID() == MouseEvent.MOUSE_EXITED && dismiss >= 0) {
        tm.setDismissDelay(dismiss); dismiss = -1;
      }
    }, AWTEvent.MOUSE_EVENT_MASK);
  }
}
