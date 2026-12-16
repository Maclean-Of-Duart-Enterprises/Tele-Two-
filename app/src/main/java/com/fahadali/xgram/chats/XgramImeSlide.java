/*
 * This file is a part of XGram, a fork of Telegram X
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.fahadali.xgram.chats;

import android.os.Build;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimation;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import java.util.List;

/**
 * As Telegram: the chat moves with the keyboard (Android 11+). The layout still jumps to where the keyboard leaves it,
 * but the chat is offset back to where it was and slides to its new place frame by frame with the keyboard's own
 * animation, so the message box and the messages ride on top of the keyboard instead of jumping.
 */
@RequiresApi(Build.VERSION_CODES.R)
public final class XgramImeSlide extends WindowInsetsAnimation.Callback {
  public interface Target {
    /** The view whose bottom follows the keyboard (the message box row). */
    View anchor ();
    /** Moves the chat by {@code px} (down while positive) on top of its own offsets. */
    void setImeOffset (float px);
    /** The keyboard is about to move; {@code before} was taken. A panel the keyboard replaces can go now, in the same layout pass. */
    default void onImePrepare () { }
  }

  private final Target target;
  private int before = Integer.MIN_VALUE;
  private float delta;
  private boolean running;
  private float applied;
  private final int[] location = new int[2];

  private XgramImeSlide (Target target) {
    super(DISPATCH_MODE_CONTINUE_ON_SUBTREE);
    this.target = target;
  }

  /** @return whether the callback is attached (the keyboard's animation then waits on the app's frames: never freeze drawing while it comes). */
  public static boolean attach (View root, Target target) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !org.thunderdog.challegram.unsorted.Settings.instance().needReduceMotion()) {
      root.setWindowInsetsAnimationCallback(new XgramImeSlide(target));
      return true;
    }
    return false;
  }

  private static boolean isIme (WindowInsetsAnimation animation) {
    return (animation.getTypeMask() & WindowInsets.Type.ime()) != 0;
  }

  /** The anchor's bottom in the window without the offset this callback gave it. */
  private int bottomOf (View view) {
    view.getLocationInWindow(location);
    return location[1] + view.getHeight() - Math.round(applied);
  }

  @Override
  public void onPrepare (@NonNull WindowInsetsAnimation animation) {
    if (!isIme(animation)) {
      return;
    }
    final View anchor = target.anchor();
    before = anchor != null && anchor.isShown() ? bottomOf(anchor) : Integer.MIN_VALUE;
    target.onImePrepare();
  }

  @NonNull
  @Override
  public WindowInsetsAnimation.Bounds onStart (@NonNull WindowInsetsAnimation animation, @NonNull WindowInsetsAnimation.Bounds bounds) {
    if (!isIme(animation)) {
      return bounds;
    }
    final View anchor = target.anchor();
    if (anchor == null || before == Integer.MIN_VALUE || !anchor.isShown()) {
      return bounds;
    }
    final int now = bottomOf(anchor);
    delta = before - now;
    if (Math.abs(delta) < 2f || Math.abs(delta) > anchor.getRootView().getHeight()) {
      delta = 0f;
      return bounds;
    }
    running = true;
    apply(delta);
    return bounds;
  }

  @NonNull
  @Override
  public WindowInsets onProgress (@NonNull WindowInsets insets, @NonNull List<WindowInsetsAnimation> animations) {
    if (!running) {
      return insets;
    }
    for (WindowInsetsAnimation animation : animations) {
      if (isIme(animation)) {
        apply(delta * (1f - animation.getInterpolatedFraction()));
        break;
      }
    }
    return insets;
  }

  @Override
  public void onEnd (@NonNull WindowInsetsAnimation animation) {
    if (!isIme(animation) || !running) {
      return;
    }
    running = false;
    delta = 0f;
    before = Integer.MIN_VALUE;
    apply(0f);
  }

  private void apply (float offset) {
    applied = offset;
    target.setImeOffset(offset);
  }
}
