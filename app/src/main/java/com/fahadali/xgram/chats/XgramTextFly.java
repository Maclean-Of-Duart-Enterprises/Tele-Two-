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

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.Nullable;

import org.thunderdog.challegram.charts.CubicBezierInterpolator;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;

/**
 * As Telegram (TextMessageEnterTransition): the text you send flies from the message box into its new bubble (250 ms,
 * EASE_OUT_QUINT), and the bubble shows once it has landed. The text is taken from the box right before it is cleared;
 * the flight starts when the sent message shows in the chat (within a second). Short texts only (up to 6 lines); off
 * with Reduce motion.
 */
public final class XgramTextFly {
  private XgramTextFly () { }

  private static @Nullable Bitmap pending;
  private static float fromX, fromY, fromTextSize;
  private static long capturedAt;

  /** The message box's text, right before it is sent and cleared. */
  public static void capture (EditText input) {
    pending = null;
    if (Settings.instance().needReduceMotion() || input == null || !input.isShown() || input.getWindowToken() == null) {
      return;
    }
    final Layout layout = input.getLayout();
    if (layout == null || layout.getLineCount() == 0 || layout.getLineCount() > 6 || layout.getWidth() <= 0 || layout.getHeight() <= 0) {
      return;
    }
    try {
      final int width = (int) Math.ceil(maxLineWidth(layout)) + Screen.dp(2f);
      final Bitmap bitmap = Bitmap.createBitmap(Math.max(1, width), layout.getHeight(), Bitmap.Config.ARGB_8888);
      final Canvas canvas = new Canvas(bitmap);
      layout.draw(canvas);
      final Activity activity = UI.getContext(input.getContext());
      if (activity == null) {
        return;
      }
      final int[] at = new int[2], decorAt = new int[2];
      input.getLocationInWindow(at);
      activity.getWindow().getDecorView().getLocationInWindow(decorAt);
      fromX = at[0] - decorAt[0] + input.getTotalPaddingLeft() - input.getScrollX();
      fromY = at[1] - decorAt[1] + input.getTotalPaddingTop() - input.getScrollY();
      fromTextSize = input.getTextSize();
      pending = bitmap;
      capturedAt = SystemClock.uptimeMillis();
    } catch (Throwable ignored) {
      pending = null;
    }
  }

  private static float maxLineWidth (Layout layout) {
    float max = 0;
    for (int i = 0; i < layout.getLineCount(); i++) {
      max = Math.max(max, layout.getLineRight(i));
    }
    return max;
  }

  /** The sent message was added to the chat: the captured text flies into it. */
  public static void onSentMessageShown (TGMessage msg) {
    final Bitmap bitmap = pending;
    pending = null;
    if (bitmap == null || SystemClock.uptimeMillis() - capturedAt > 1000L) {
      return;
    }
    // Its view comes with the next layout
    UI.post(() -> fly(msg, bitmap));
  }

  private static void fly (TGMessage msg, Bitmap bitmap) {
    final View view = msg.findCurrentView();
    if (view == null || view.getWindowToken() == null || !view.isShown()) {
      return;
    }
    final Activity activity = UI.getContext(view.getContext());
    if (activity == null) {
      return;
    }
    final ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
    final int[] at = new int[2], decorAt = new int[2];
    view.getLocationInWindow(at);
    decor.getLocationInWindow(decorAt);
    final float contentX = msg.getContentX(), contentY = msg.getContentY();
    final float toTextSize = Screen.sp(Settings.instance().getChatFontSize());
    final float toScale = fromTextSize > 0 ? toTextSize / fromTextSize : 1f;
    final float[] state = {0f};
    final View layer = new View(view.getContext()) {
      @Override
      private final int[] where = new int[2], decorWhere = new int[2];
      private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);

      @Override
      protected void onDraw (Canvas c) {
        final float f = state[0];
        // the bubble still moves into place (the list's own spring): aim at where it is now, every frame
        float toX = fromX, toY = fromY;
        if (view.getWindowToken() != null) {
          view.getLocationInWindow(where);
          decor.getLocationInWindow(decorWhere);
          toX = where[0] - decorWhere[0] + contentX;
          toY = where[1] - decorWhere[1] + contentY;
        }
        final float x = fromX + (toX - fromX) * f, y = fromY + (toY - fromY) * f;
        final float scale = 1f + (toScale - 1f) * f;
        // the last quarter cross-fades into the real bubble
        paint.setAlpha(f < .75f ? 255 : (int) (255 * Math.max(0f, (1f - f) / .25f)));
        final int save = c.save();
        c.translate(x, y);
        c.scale(scale, scale);
        c.drawBitmap(bitmap, 0, 0, paint);
        c.restoreToCount(save);
      }
    };
    layer.setLayerType(View.LAYER_TYPE_HARDWARE, null);
    decor.addView(layer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    view.animate().cancel(); // the list's own grow-in would fight the landing: the text brings the bubble in instead
    view.setScaleX(1f);
    view.setScaleY(1f);
    view.setAlpha(0f);
    final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
    animator.setDuration(340L);
    animator.setInterpolator(new CubicBezierInterpolator(.2, .8, .2, 1)); // fast out, a long soft landing
    animator.addUpdateListener(a -> {
      state[0] = (float) a.getAnimatedValue();
      // the real bubble fades in under the landing text
      view.setAlpha(state[0] < .75f ? 0f : (state[0] - .75f) / .25f);
      layer.invalidate();
    });
    animator.addListener(new AnimatorListenerAdapter() {
      private boolean done;

      private void finish () {
        if (done) {
          return;
        }
        done = true;
        view.setAlpha(1f);
        decor.removeView(layer);
        bitmap.recycle();
      }

      @Override
      public void onAnimationEnd (Animator animation) {
        finish();
      }

      @Override
      public void onAnimationCancel (Animator animation) {
        finish();
      }
    });
    animator.start();
  }
}
