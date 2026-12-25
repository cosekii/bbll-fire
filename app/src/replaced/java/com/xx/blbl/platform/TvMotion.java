package com.xx.blbl.platform;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
/** Only transforms the focused view; never changes grid measurements. */
public final class TvMotion {
 /** Leaves fast and settles slowly, like the focus spring of tvOS. */
 public static final Interpolator SETTLE = new PathInterpolator(.2f, .9f, .25f, 1f);
 /** Animator scale of the system; some Fire TVs run at 0.5, which cuts short animations to a jump. */
 static float systemScale = 1f;
 private TvMotion() {}
 public static long duration(int ms) {
  if (Look.reduceMotion) return 0;
  return systemScale > 0 && systemScale < 1 ? (long) (ms / systemScale) : ms;
 }
 public static void focus(View view, boolean focused) {
  float scale = focused && Look.focus != Look.OUTLINE ? Math.min(1.08f, 1f + (float) Look.px(24) / Math.max(1, view.getWidth())) : 1f; // a wide pill grows as many px as a card
  view.animate().cancel();
  view.animate().scaleX(scale).scaleY(scale).setDuration(duration(260))
   .setInterpolator(SETTLE).start();
 }
}
