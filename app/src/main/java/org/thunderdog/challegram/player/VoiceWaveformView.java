/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *
 * File created on 01/07/2024
 */
package org.thunderdog.challegram.player;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.AnticipateOvershootInterpolator;

import androidx.annotation.NonNull;

import org.thunderdog.challegram.N;
import org.thunderdog.challegram.component.chat.Waveform;
import org.thunderdog.challegram.core.Background;
import org.thunderdog.challegram.data.TGRecord;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;

import me.vkryl.android.animator.FactorAnimator;

public class VoiceWaveformView extends View implements FactorAnimator.Target {
  private final Paint textPaint;
  private final int textOffset, textRight;
  private final int waveLeft;

  private final Waveform waveform;

  public VoiceWaveformView (Context context) {
    super(context);

    textPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    textPaint.setTypeface(Fonts.getRobotoRegular());
    textPaint.setTextSize(Screen.dp(15f));
    textOffset = Screen.dp(5f);
    textRight = Screen.dp(39f);
    waveLeft = Screen.dp(10f);

    waveform = new Waveform(null, Waveform.MODE_RECT, false);
  }

  public void clearData () {
    waveform.setData(null);
    trimStart = 0f;
    trimEnd = 1f;
    draggingHandle = 0;
    invalidate();
  }

  // XGram, as Telegram: two handles on the waveform cut the start and the end off before sending (Android 10+, where
  // the voice note can be cut: XgramVoiceTrim)

  private float trimStart = 0f, trimEnd = 1f;
  private int draggingHandle; // 0: none, -1: start, 1: end

  public static boolean canTrim () {
    return android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q;
  }

  public float getTrimStart () {
    return trimStart;
  }

  public float getTrimEnd () {
    return trimEnd;
  }

  public boolean isTrimmed () {
    return trimStart > .001f || trimEnd < .999f;
  }

  private float waveStartX () {
    return waveLeft + (com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? Screen.dp(4f) : 0);
  }

  private float toFraction (float x) {
    if (org.thunderdog.challegram.core.Lang.rtl() && com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      x = getMeasuredWidth() - x; // the waveform is drawn mirrored (Expressive)
    }
    final int width = calculateWaveformWidth();
    return width > 0 ? Math.max(0f, Math.min(1f, (x - waveStartX()) / width)) : 0f;
  }

  @Override
  public boolean onTouchEvent (android.view.MotionEvent e) {
    if (!canTrim() || record == null || record.getDuration() < 2 || calculateWaveformWidth() <= 0) {
      return super.onTouchEvent(e);
    }
    final float f = toFraction(e.getX());
    switch (e.getActionMasked()) {
      case android.view.MotionEvent.ACTION_DOWN: {
        final float slop = Screen.dp(24f) / (float) calculateWaveformWidth();
        final float toStart = Math.abs(f - trimStart), toEnd = Math.abs(f - trimEnd);
        if (Math.min(toStart, toEnd) > slop) {
          return false;
        }
        draggingHandle = toStart < toEnd || (toStart == toEnd && f < trimStart) ? -1 : 1;
        if (getParent() != null) {
          getParent().requestDisallowInterceptTouchEvent(true);
        }
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        return true;
      }
      case android.view.MotionEvent.ACTION_MOVE: {
        if (draggingHandle == 0) {
          return false;
        }
        final float minGap = Math.max(.05f, 1f / record.getDuration()); // at least a second
        if (draggingHandle < 0) {
          trimStart = Math.max(0f, Math.min(f, trimEnd - minGap));
        } else {
          trimEnd = Math.min(1f, Math.max(f, trimStart + minGap));
        }
        seekStr = Strings.buildDuration(Math.max(1, Math.round(record.getDuration() * (trimEnd - trimStart))));
        invalidate();
        return true;
      }
      case android.view.MotionEvent.ACTION_UP:
      case android.view.MotionEvent.ACTION_CANCEL: {
        final boolean was = draggingHandle != 0;
        draggingHandle = 0;
        invalidate();
        return was;
      }
    }
    return draggingHandle != 0;
  }

  private void drawTrim (Canvas c, int centerY, int height) {
    if (!canTrim() || record == null || record.getDuration() < 2) {
      return;
    }
    final float left = waveStartX(), width = calculateWaveformWidth();
    final float xs = left + width * trimStart, xe = left + width * trimEnd;
    final float half = Math.min(height, Screen.dp(32f)) / 2f;
    final boolean m3 = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
    final int track = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER) : Theme.fillingColor();
    final int handle = m3 ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY) : Theme.getColor(org.thunderdog.challegram.theme.ColorId.fillingPositive);
    xgramPaint.setColor(me.vkryl.core.ColorUtils.alphaColor(.7f, track));
    if (trimStart > 0f) {
      c.drawRect(left - Screen.dp(2f), centerY - half, xs, centerY + half, xgramPaint);
    }
    if (trimEnd < 1f) {
      c.drawRect(xe, centerY - half, left + width + Screen.dp(2f), centerY + half, xgramPaint);
    }
    xgramPaint.setColor(handle);
    final float w = Screen.dp(draggingHandle != 0 ? 4f : 3f), r = w / 2f;
    xgramTrack.set(xs - w, centerY - half + Screen.dp(4f), xs, centerY + half - Screen.dp(4f));
    c.drawRoundRect(xgramTrack, r, r, xgramPaint);
    xgramTrack.set(xe, centerY - half + Screen.dp(4f), xe + w, centerY + half - Screen.dp(4f));
    c.drawRoundRect(xgramTrack, r, r, xgramPaint);
  }

  private TGRecord record;
  private String seekStr;

  public void processRecord (final TGRecord record) {
    this.record = record;
    this.seekStr = Strings.buildDuration(record.getDuration());
    this.trimStart = 0f; // XGram
    this.trimEnd = 1f;

    Background.instance().post(() -> {
      final byte[] waveform = record.getWaveform() != null ? record.getWaveform() : N.getWaveform(record.getPath());
      if (waveform != null) {
        UI.post(() -> setWaveform(record, waveform));
      }
    });
  }

  private final FactorAnimator waveformAnimator = new FactorAnimator(0, this, overshoot, OPEN_DURATION);

  private void setWaveform (final TGRecord record, byte[] waveform) {
    if (this.record == null || !this.record.equals(record)) {
      return;
    }
    record.setWaveform(waveform);
    this.waveform.setData(waveform);
    waveformAnimator.forceFactor(0f);
    waveformAnimator.setStartDelay(80L);
    waveformAnimator.animateTo(1f);
    invalidate();
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    waveform.setExpand(factor);
    invalidate();
  }


  private int calculateWaveformWidth () {
    return getMeasuredWidth() - waveLeft - Screen.dp(110f) + Screen.dp(55f);
  }

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    if (getMeasuredWidth() != 0) {
      waveform.layout(calculateWaveformWidth());
    }
  }

  @Override
  protected void onDraw (@NonNull Canvas c) {
    int width = getMeasuredWidth();
    int height = getMeasuredHeight();
    int centerY = (int) ((float) height * .5f);

    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // XGram M3E: the waveform in primary on a secondaryContainer track (a 32dp pill), the duration in labelLarge
      // onSurfaceVariant with tabular figures at the track's end
      final float trackHeight = Math.min(height, Screen.dp(32f));
      xgramTrack.set(0, centerY - trackHeight / 2f, width, centerY + trackHeight / 2f);
      xgramPaint.setColor(com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER));
      c.drawRoundRect(xgramTrack, trackHeight / 2f, trackHeight / 2f, xgramPaint);
      if (seekStr != null) {
        final android.text.TextPaint label = com.fahadali.xgram.appearance.XgramM3Content.labelLargeEndPaint(com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT));
        final String features = label.getFontFeatureSettings();
        label.setFontFeatureSettings("'tnum'");
        final boolean rtl = org.thunderdog.challegram.core.Lang.rtl();
        final float baseline = centerY - (label.ascent() + label.descent()) / 2f;
        if (rtl) {
          label.setTextAlign(Paint.Align.LEFT);
          c.drawText(seekStr, Screen.dp(12f), baseline, label);
          label.setTextAlign(Paint.Align.RIGHT);
        } else {
          c.drawText(seekStr, width - Screen.dp(12f), baseline, label);
        }
        label.setFontFeatureSettings(features);
      }
      final int saveCount = c.save();
      if (org.thunderdog.challegram.core.Lang.rtl()) {
        c.scale(-1f, 1f, width / 2f, centerY);
      }
      waveform.draw(c, 1f, waveLeft + Screen.dp(4f), centerY);
      drawTrim(c, centerY, height); // XGram
      c.restoreToCount(saveCount);
      return;
    }

    if (seekStr != null) {
      textPaint.setColor(Theme.textAccentColor());
      c.drawText(seekStr, width - textRight, centerY + textOffset, textPaint);
    }

    waveform.draw(c, 1f, waveLeft, centerY);
    drawTrim(c, centerY, height); // XGram
  }

  private final Paint xgramPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final android.graphics.RectF xgramTrack = new android.graphics.RectF();

  private static final AnticipateOvershootInterpolator overshoot = new AnticipateOvershootInterpolator(3.0f);

  private static final long OPEN_DURATION = 350L;
}
