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
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.player.RecordDurationView;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;

import me.vkryl.android.AnimatorUtils;

/**
 * As Telegram, a cancelled recording goes in the bin: the bin rises where the red dot is, the dot hops up and drops
 * into it (the bin gives a little bounce as it lands), then the bin sinks away. Drawn over everything for ~0.8 s;
 * off with Reduce motion.
 */
public final class XgramRecordBin {
  private XgramRecordBin () { }

  private static final float BIN = 24f, DOT = 10f, RISE = 36f, HOP = 30f;

  public static void play (View durationView) {
    if (durationView == null || durationView.getWindowToken() == null || !durationView.isShown() || Settings.instance().needReduceMotion()) {
      return;
    }
    final Activity activity = UI.getContext(durationView.getContext());
    if (activity == null) {
      return;
    }
    final ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
    final int[] at = new int[2], decorAt = new int[2];
    durationView.getLocationInWindow(at);
    decor.getLocationInWindow(decorAt);
    final float cx = at[0] - decorAt[0] + RecordDurationView.xgramDotCenterX();
    final float cy = at[1] - decorAt[1] + durationView.getHeight() / 2f;

    final FrameLayout layer = new FrameLayout(durationView.getContext());
    layer.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    layer.setClickable(false);
    final int binSize = Screen.dp(BIN);
    final ImageView bin = new ImageView(durationView.getContext());
    bin.setImageResource(com.fahadali.xgram.appearance.XgramIconPack.map(R.drawable.baseline_delete_24));
    final int binColor = com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ?
      com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(ColorId.icon);
    bin.setColorFilter(Paints.getColorFilter(binColor));
    bin.setLayoutParams(new FrameLayout.LayoutParams(binSize, binSize));
    bin.setTranslationX(cx - binSize / 2f);
    final float binRestY = cy - binSize / 2f;
    bin.setTranslationY(binRestY + Screen.dp(RISE));
    bin.setAlpha(0f);
    bin.setPivotX(binSize / 2f);
    bin.setPivotY(binSize);
    final int dotColor = com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ?
      com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ERROR) : 0xffff3b36;
    final float dotRadius = Screen.dp(DOT) / 2f;
    final float[] dot = {cy, 1f, 1f}; // y, scale, alpha
    final View dotView = new View(durationView.getContext()) {
      @Override
      protected void onDraw (Canvas c) {
        c.drawCircle(cx, dot[0], dotRadius * dot[1], Paints.fillingPaint(me.vkryl.core.ColorUtils.alphaColor(dot[2], dotColor)));
      }
    };
    dotView.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    layer.addView(dotView);
    layer.addView(bin);
    decor.addView(layer);

    // 0..1 over 800 ms: bin rises (0-.3), dot hops (0-.25 up, .25-.55 falls in, shrinking), bin bounces (.55-.7), bin sinks (.75-1)
    final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
    a.setDuration(800L);
    a.setInterpolator(AnimatorUtils.LINEAR_INTERPOLATOR);
    final float binTopY = cy - binSize / 2f + Screen.dp(4f); // where the dot disappears: the bin's opening
    a.addUpdateListener(animation -> {
      final float t = (float) animation.getAnimatedValue();
      // bin
      final float rise = AnimatorUtils.DECELERATE_INTERPOLATOR.getInterpolation(clamp(t / .3f));
      final float sink = AnimatorUtils.ACCELERATE_INTERPOLATOR.getInterpolation(clamp((t - .75f) / .25f));
      bin.setTranslationY(binRestY + Screen.dp(RISE) * (1f - rise) + Screen.dp(RISE) * sink);
      bin.setAlpha(Math.min(rise, 1f - sink));
      final float bounce = clamp((t - .55f) / .15f);
      final float squash = bounce > 0f && bounce < 1f ? (float) Math.sin(bounce * Math.PI) * .18f : 0f;
      bin.setScaleX(1f + squash);
      bin.setScaleY(1f - squash * .6f);
      // dot
      if (t < .25f) {
        final float up = AnimatorUtils.DECELERATE_INTERPOLATOR.getInterpolation(t / .25f);
        dot[0] = cy - Screen.dp(HOP) * up;
        dot[1] = 1f;
        dot[2] = 1f;
      } else if (t < .55f) {
        final float down = AnimatorUtils.ACCELERATE_INTERPOLATOR.getInterpolation((t - .25f) / .3f);
        dot[0] = (cy - Screen.dp(HOP)) + (binTopY - (cy - Screen.dp(HOP))) * down;
        dot[1] = 1f - .5f * down;
        dot[2] = 1f;
      } else {
        dot[2] = 0f;
      }
      dotView.invalidate();
    });
    a.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        decor.removeView(layer);
      }
    });
    a.start();
  }

  private static float clamp (float v) {
    return v < 0f ? 0f : v > 1f ? 1f : v;
  }
}
