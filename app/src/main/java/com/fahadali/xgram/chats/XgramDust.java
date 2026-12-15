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
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;

import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;

import me.vkryl.android.AnimatorUtils;

/**
 * As Telegram (ThanosEffect): a message you delete turns to dust. Its look is copied into a bitmap at the moment it
 * goes, cut into small grains (about 3dp) that drift up and away and fade, the left side first, the wave crossing the
 * message in about a second. Drawn over the chat, nothing touchable. Off with Reduce motion.
 */
public final class XgramDust {
  private XgramDust () { }

  private static final long DURATION = 1500L;
  private static final int MAX_GRAINS = 8000;

  /** Call right before {@code view} leaves the list. */
  public static void play (View view) {
    if (view == null || view.getWindowToken() == null || !view.isShown() || view.getWidth() <= 0 || view.getHeight() <= 0 || Settings.instance().needReduceMotion()) {
      return;
    }
    final Activity activity = UI.getContext(view.getContext());
    if (activity == null) {
      return;
    }
    final Bitmap bitmap;
    try {
      bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
      Canvas canvas = new Canvas(bitmap);
      view.draw(canvas);
    } catch (Throwable t) {
      return; // a picture this canvas can't draw: the plain fade only
    }
    final ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
    final int[] at = new int[2], decorAt = new int[2];
    view.getLocationInWindow(at);
    decor.getLocationInWindow(decorAt);
    final float originX = at[0] - decorAt[0], originY = at[1] - decorAt[1];

    // Grains: only where the message has something drawn; about 2dp each (finer than before), at most MAX_GRAINS
    int cell = Math.max(2, Screen.dp(2f));
    while ((bitmap.getWidth() / cell) * (bitmap.getHeight() / cell) > MAX_GRAINS * 3) {
      cell++;
    }
    final int columns = bitmap.getWidth() / cell, rows = bitmap.getHeight() / cell;
    final int[] pixels = new int[bitmap.getWidth() * bitmap.getHeight()];
    bitmap.getPixels(pixels, 0, bitmap.getWidth(), 0, 0, bitmap.getWidth(), bitmap.getHeight());
    int count = 0;
    final int capacity = Math.min(columns * rows, MAX_GRAINS);
    final float[] gx = new float[capacity], gy = new float[capacity], vx = new float[capacity], vy = new float[capacity], delay = new float[capacity], life = new float[capacity], wobble = new float[capacity];
    final int[] color = new int[capacity];
    long seed = System.nanoTime();
    final int stride = Math.max(1, (columns * rows) / Math.max(1, capacity));
    int n = 0;
    outer:
    for (int row = 0; row < rows; row++) {
      for (int column = 0; column < columns; column++, n++) {
        if (stride > 1 && n % stride != 0) {
          continue;
        }
        final int px = column * cell + cell / 2, py = row * cell + cell / 2;
        final int c = pixels[py * bitmap.getWidth() + px];
        if ((c >>> 24) < 24) {
          continue;
        }
        if (count >= capacity) {
          break outer;
        }
        seed ^= seed << 13; seed ^= seed >>> 7; seed ^= seed << 17;
        final float r1 = ((seed >>> 8) & 0xFFFF) / 65535f, r2 = ((seed >>> 24) & 0xFFFF) / 65535f, r3 = ((seed >>> 40) & 0xFFFF) / 65535f, r4 = ((seed >>> 52) & 0xFFF) / 4095f;
        gx[count] = column * cell;
        gy[count] = row * cell;
        // up and to the right, each its own way, as sand caught by a breeze
        vx[count] = Screen.dp(14f + 46f * r1);
        vy[count] = -Screen.dp(18f + 70f * r2);
        wobble[count] = r4 * 6.2832f;
        // the wave goes left to right, a little ragged
        delay[count] = (float) column / Math.max(1, columns) * .5f + r3 * .1f;
        life[count] = .32f + r4 * .18f;
        color[count] = c;
        count++;
      }
    }
    bitmap.recycle();
    if (count == 0) {
      return;
    }
    final int grains = count, size = cell;
    final float[] progress = {0f};
    final Paint paint = new Paint();
    final float wobbleAmp = Screen.dp(6f);
    final View layer = new View(view.getContext()) {
      @Override
      protected void onDraw (Canvas c) {
        final float t = progress[0];
        for (int i = 0; i < grains; i++) {
          final float local = (t - delay[i]) / life[i];
          if (local >= 1f) {
            continue;
          }
          float x = originX + gx[i], y = originY + gy[i];
          int alpha = color[i] >>> 24;
          float grain = size;
          if (local > 0f) {
            final float eased = AnimatorUtils.DECELERATE_INTERPOLATOR.getInterpolation(local);
            x += vx[i] * eased + (float) Math.sin(wobble[i] + local * 5f) * wobbleAmp * local;
            y += vy[i] * eased;
            alpha = (int) (alpha * (1f - local) * (1f - local));
            grain = size * (1f - .6f * local);
          }
          paint.setColor((color[i] & 0x00FFFFFF) | (alpha << 24));
          c.drawRect(x, y, x + grain, y + grain, paint);
        }
      }
    };
    layer.setLayerType(View.LAYER_TYPE_HARDWARE, null);
    decor.addView(layer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1.12f); // the last grains (latest wave, longest life) fade out too
    animator.setDuration(DURATION);
    animator.setInterpolator(AnimatorUtils.LINEAR_INTERPOLATOR);
    animator.addUpdateListener(a -> {
      progress[0] = (float) a.getAnimatedValue();
      layer.invalidate();
    });
    animator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        decor.removeView(layer);
      }
    });
    animator.start();
  }
}
