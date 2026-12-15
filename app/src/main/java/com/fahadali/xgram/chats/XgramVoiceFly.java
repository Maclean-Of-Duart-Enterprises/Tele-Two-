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
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.charts.CubicBezierInterpolator;
import org.thunderdog.challegram.data.TGMessage;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;

/**
 * As Telegram (VoiceMessageEnterTransition): a voice message sent from the record button goes there as the button's
 * circle, which moves and shrinks into the new bubble's play button (300 ms); the bubble shows as it lands.
 */
public final class XgramVoiceFly {
  private XgramVoiceFly () { }

  private static float fromX = Float.NaN, fromY, fromRadius;
  private static int color;
  private static long capturedAt;

  /** The record button, right as its voice message is sent. */
  public static void capture (View button, int circleColor) {
    fromX = Float.NaN;
    if (button == null || button.getWindowToken() == null || Settings.instance().needReduceMotion()) {
      return;
    }
    final Activity activity = UI.getContext(button.getContext());
    if (activity == null) {
      return;
    }
    final int[] at = new int[2], decorAt = new int[2];
    button.getLocationInWindow(at);
    activity.getWindow().getDecorView().getLocationInWindow(decorAt);
    fromX = at[0] - decorAt[0] + button.getWidth() / 2f;
    fromY = at[1] - decorAt[1] + button.getHeight() / 2f;
    fromRadius = Screen.dp(24f);
    color = circleColor;
    capturedAt = SystemClock.uptimeMillis();
  }

  public static void onSentMessageShown (TGMessage msg) {
    if (Float.isNaN(fromX) || SystemClock.uptimeMillis() - capturedAt > 1500L) {
      fromX = Float.NaN;
      return;
    }
    final TdApi.Message message = msg.getMessage();
    if (message == null || message.content.getConstructor() != TdApi.MessageVoiceNote.CONSTRUCTOR) {
      return;
    }
    final float x = fromX, y = fromY, r = fromRadius;
    final int c = color;
    fromX = Float.NaN;
    UI.post(() -> fly(msg, x, y, r, c), 16L);
  }

  private static void fly (TGMessage msg, float fromX, float fromY, float fromRadius, int color) {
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
    final float toRadius = Screen.dp(22f);
    final float toX = at[0] - decorAt[0] + msg.getContentX() + toRadius;
    final float toY = at[1] - decorAt[1] + msg.getContentY() + toRadius;
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    paint.setColor(color);
    final float[] state = {0f};
    final View layer = new View(view.getContext()) {
      @Override
      protected void onDraw (Canvas c) {
        final float f = state[0];
        // a slight arc on the way, as a thrown circle
        final float x = fromX + (toX - fromX) * f;
        final float y = fromY + (toY - fromY) * f - (float) Math.sin(f * Math.PI) * Screen.dp(24f);
        c.drawCircle(x, y, fromRadius + (toRadius - fromRadius) * f, paint);
      }
    };
    decor.addView(layer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    view.setVisibility(View.INVISIBLE);
    final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
    animator.setDuration(300L);
    animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
    animator.addUpdateListener(a -> {
      state[0] = (float) a.getAnimatedValue();
      layer.invalidate();
    });
    animator.addListener(new AnimatorListenerAdapter() {
      private boolean done;

      private void finish () {
        if (!done) {
          done = true;
          view.setVisibility(View.VISIBLE);
          decor.removeView(layer);
        }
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
