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

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import org.thunderdog.challegram.component.chat.MessageView;
import org.thunderdog.challegram.component.chat.MessagesHolder;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.core.ColorUtils;

/**
 * As Telegram (PinchToZoomHelper): two fingers on a photo or video in the chat lift it over everything and zoom it
 * with the pinch (it follows the fingers); letting go springs it back into its place (220 ms). The message itself is
 * drawn into the layer, so nothing is copied.
 */
public final class XgramPinchZoom {
  private static final float MAX_SCALE = 5f;

  private @Nullable Layer layer;
  private @Nullable MessageView target;
  private final Rect media = new Rect();
  private float startSpan, startFocusX, startFocusY;
  private boolean active;
  private boolean cancelSent;

  /** Takes the touch while a pinch zooms; true: the event is consumed (the caller cancels the list's own touch once). */
  public boolean onTouchEvent (RecyclerView list, MotionEvent e) {
    final int action = e.getActionMasked();
    if (!active) {
      if (action == MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() == 2 && start(list, e)) {
        cancelSent = false;
        return true;
      }
      return false;
    }
    switch (action) {
      case MotionEvent.ACTION_MOVE: {
        if (e.getPointerCount() >= 2 && layer != null) {
          final float span = span(e);
          float scale = startSpan > 0 ? span / startSpan : 1f;
          scale = Math.max(1f, Math.min(MAX_SCALE, scale));
          layer.set(scale, focusX(e) - startFocusX, focusY(e) - startFocusY);
        }
        return true;
      }
      case MotionEvent.ACTION_POINTER_UP:
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL: {
        if (action == MotionEvent.ACTION_POINTER_UP && e.getPointerCount() > 2) {
          return true; // a third finger lifted: the pinch goes on
        }
        finish();
        return true;
      }
    }
    return true;
  }

  public boolean needsCancel () {
    if (active && !cancelSent) {
      cancelSent = true;
      return true;
    }
    return false;
  }

  private boolean start (RecyclerView list, MotionEvent e) {
    final float fx = focusX(e), fy = focusY(e);
    final View child = list.findChildViewUnder(fx, fy);
    final MessageView view = child != null ? MessagesHolder.findMessageView(child) : null;
    final TGMessage msg = view != null ? view.getMessage() : null;
    if (msg == null || !msg.xgramZoomableRect(media)) {
      return false;
    }
    // both fingers on the media
    final int[] at = new int[2], listAt = new int[2];
    view.getLocationInWindow(at);
    list.getLocationInWindow(listAt);
    for (int i = 0; i < 2; i++) {
      final float x = e.getX(i) + listAt[0] - at[0], y = e.getY(i) + listAt[1] - at[1];
      if (!media.contains((int) x, (int) y)) {
        return false;
      }
    }
    final Activity activity = UI.getContext(list.getContext());
    if (activity == null) {
      return false;
    }
    final ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
    final int[] decorAt = new int[2];
    decor.getLocationInWindow(decorAt);
    // nothing behind the chat (the swipe back, the tab swipes) may take this gesture over now
    if (list.getParent() != null) {
      list.getParent().requestDisallowInterceptTouchEvent(true);
    }
    target = view;
    startSpan = span(e);
    startFocusX = fx;
    startFocusY = fy;
    active = true;
    layer = new Layer(decor, view, media, at[0] - decorAt[0], at[1] - decorAt[1], fx + listAt[0] - decorAt[0], fy + listAt[1] - decorAt[1], msg);
    decor.addView(layer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
    return true;
  }

  private void finish () {
    active = false;
    final Layer layer = this.layer;
    this.layer = null;
    target = null;
    if (layer != null) {
      layer.springBack();
    }
  }

  private static float span (MotionEvent e) {
    final float dx = e.getX(0) - e.getX(1), dy = e.getY(0) - e.getY(1);
    return (float) Math.sqrt(dx * dx + dy * dy);
  }

  private static float focusX (MotionEvent e) {
    return (e.getX(0) + e.getX(1)) / 2f;
  }

  private static float focusY (MotionEvent e) {
    return (e.getY(0) + e.getY(1)) / 2f;
  }

  /** The lifted media: the message drawn clipped to its media, scaled about the pinch's start and moved with it. */
  private static final class Layer extends View {
    private final ViewGroup decor;
    private final MessageView view;
    private final Rect media;
    private final float viewX, viewY, pivotX, pivotY;
    private final float radius;
    private float scale = 1f, dx, dy;
    private final Path clip = new Path();
    private final RectF rect = new RectF();

    Layer (ViewGroup decor, MessageView view, Rect media, float viewX, float viewY, float pivotX, float pivotY, TGMessage msg) {
      super(decor.getContext());
      this.decor = decor;
      this.view = view;
      this.media = new Rect(media);
      this.viewX = viewX;
      this.viewY = viewY;
      this.pivotX = pivotX;
      this.pivotY = pivotY;
      this.radius = Screen.dp(msg.useBubbles() ? 12f : 6f);
    }

    void set (float scale, float dx, float dy) {
      this.scale = scale;
      this.dx = dx;
      this.dy = dy;
      invalidate();
    }

    void springBack () {
      final float fromScale = scale, fromDx = dx, fromDy = dy;
      ValueAnimator a = ValueAnimator.ofFloat(1f, 0f);
      a.setDuration(220L);
      a.setInterpolator(AnimatorUtils.DECELERATE_INTERPOLATOR);
      a.addUpdateListener(animation -> {
        final float f = (float) animation.getAnimatedValue();
        set(1f + (fromScale - 1f) * f, fromDx * f, fromDy * f);
      });
      a.addListener(new android.animation.AnimatorListenerAdapter() {
        @Override
        public void onAnimationEnd (android.animation.Animator animation) {
          decor.removeView(Layer.this);
        }
      });
      a.start();
    }

    @Override
    protected void onDraw (Canvas c) {
      if (!view.isAttachedToWindow()) {
        return;
      }
      // the chat dims as the media grows (Telegram's backdrop)
      final float dim = Math.min(1f, (scale - 1f) / 1.5f) * .5f;
      if (dim > 0f) {
        c.drawColor(ColorUtils.alphaColor(dim, 0xff000000));
      }
      final int save = c.save();
      c.translate(dx, dy);
      c.scale(scale, scale, pivotX, pivotY);
      c.translate(viewX, viewY);
      rect.set(media);
      clip.reset();
      clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
      c.clipPath(clip);
      c.drawColor(org.thunderdog.challegram.theme.Theme.fillingColor()); // behind a transparent picture, not the chat
      view.draw(c);
      c.restoreToCount(save);
      if (scale != 1f || dx != 0f || dy != 0f) {
        view.invalidate(); // a playing video goes on moving in the layer
        invalidate();
      }
    }
  }
}
