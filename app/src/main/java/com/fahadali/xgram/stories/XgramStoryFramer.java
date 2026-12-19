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
package com.fahadali.xgram.stories;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.tool.Screen;

import java.io.File;
import java.io.FileOutputStream;

/**
 * XGram: before a photo story is posted, the photo is placed in the story's 9:16 frame as in Telegram: pinch to zoom,
 * drag to move, double-tap to switch between the whole photo and filling the frame. What's left of the frame shows the
 * photo blurred and dimmed. Next renders the 1080x1920 story exactly as framed.
 */
final class XgramStoryFramer {
  interface Callback {
    /** The framed story (a JPEG path), or null when it couldn't be saved. Not called on Cancel. */
    void onFramed (@Nullable String path);
  }

  static final int OUT_W = 1080, OUT_H = 1920;

  private XgramStoryFramer () { }

  /** {@code photo} is decoded already (up to about twice the frame's size, for zooming in). */
  static void show (@NonNull Context context, @NonNull Bitmap photo, @NonNull File outDir, @NonNull Callback callback) {
    final Dialog dialog = new Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

    final FrameLayout root = new FrameLayout(context);
    root.setBackgroundColor(0xff000000);
    root.setFitsSystemWindows(true);

    final FrameView frameView = new FrameView(context, photo);
    final FrameLayout.LayoutParams frameParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    frameParams.bottomMargin = Screen.dp(72f);
    frameParams.topMargin = Screen.dp(12f);
    root.addView(frameView, frameParams);

    final LinearLayout bar = new LinearLayout(context);
    bar.setOrientation(LinearLayout.HORIZONTAL);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
    root.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(72f), Gravity.BOTTOM));

    final TextView cancel = button(context, Lang.getString(R.string.Cancel), false);
    final TextView fill = button(context, Lang.getString(R.string.XgramStoryFill), false);
    final TextView next = button(context, Lang.getString(R.string.XgramStoryNext), true);
    bar.addView(cancel);
    View space = new View(context);
    bar.addView(space, new LinearLayout.LayoutParams(0, 1, 1f));
    bar.addView(fill);
    LinearLayout.LayoutParams nextParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    nextParams.leftMargin = Screen.dp(8f);
    bar.addView(next, nextParams);

    final Runnable updateFill = () -> fill.setText(Lang.getString(frameView.isFilling() ? R.string.XgramStoryFit : R.string.XgramStoryFill));
    frameView.onModeChanged = updateFill;
    fill.setOnClickListener(v -> {
      frameView.toggle();
      updateFill.run();
    });
    cancel.setOnClickListener(v -> dialog.dismiss());
    next.setOnClickListener(v -> {
      next.setEnabled(false);
      final Matrix matrix = frameView.outputMatrix();
      new Thread(() -> {
        final String path = render(photo, matrix, outDir);
        root.post(() -> {
          dialog.dismiss();
          callback.onFramed(path);
        });
      }, "XgramStoryFrame").start();
    });

    dialog.setContentView(root);
    dialog.show();
  }

  private static TextView button (Context context, CharSequence text, boolean filled) {
    final TextView view = new TextView(context);
    view.setText(text);
    view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
    view.setGravity(Gravity.CENTER);
    view.setMinHeight(Screen.dp(40f));
    view.setPadding(Screen.dp(20f), 0, Screen.dp(20f), 0);
    final int primary = XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.PRIMARY) : 0xff5fa8f0;
    final int onPrimary = XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.ON_PRIMARY) : 0xffffffff;
    if (XgramExpressive.isEnabled()) {
      view.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, false));
    }
    final GradientDrawable background = new GradientDrawable();
    background.setCornerRadius(Screen.dp(20f));
    if (filled) {
      background.setColor(primary);
      view.setTextColor(onPrimary);
    } else {
      background.setColor(0x33ffffff);
      view.setTextColor(0xffffffff);
    }
    view.setBackground(background);
    return view;
  }

  /** The story as framed: the photo blurred and dimmed behind, the photo where it was placed, 1080x1920. */
  @Nullable
  private static String render (Bitmap photo, Matrix matrix, File outDir) {
    try {
      final Bitmap frame = Bitmap.createBitmap(OUT_W, OUT_H, Bitmap.Config.ARGB_8888);
      final Canvas canvas = new Canvas(frame);
      drawBackdrop(canvas, photo, OUT_W, OUT_H);
      canvas.drawBitmap(photo, matrix, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
      if (!outDir.isDirectory() && !outDir.mkdirs()) {
        return null;
      }
      final File file = new File(outDir, "story_" + System.currentTimeMillis() + ".jpg");
      try (FileOutputStream out = new FileOutputStream(file)) {
        frame.compress(Bitmap.CompressFormat.JPEG, 97, out);
      }
      frame.recycle();
      return file.getAbsolutePath();
    } catch (Throwable t) {
      return null;
    }
  }

  /** The photo filling {@code w}x{@code h}, blurred (drawn tiny, then stretched) and dimmed. */
  static void drawBackdrop (Canvas canvas, Bitmap photo, float w, float h) {
    canvas.drawColor(0xff000000);
    final float pw = photo.getWidth(), ph = photo.getHeight();
    final float cover = Math.max(w / pw, h / ph);
    final Bitmap tiny = Bitmap.createScaledBitmap(photo, Math.max(1, Math.round(pw * cover / 24f)), Math.max(1, Math.round(ph * cover / 24f)), true);
    final ColorMatrix dim = new ColorMatrix();
    dim.setScale(0.55f, 0.55f, 0.55f, 1f);
    final Paint back = new Paint(Paint.FILTER_BITMAP_FLAG);
    back.setColorFilter(new ColorMatrixColorFilter(dim));
    final float bw = pw * cover, bh = ph * cover;
    canvas.drawBitmap(tiny, null, new RectF((w - bw) / 2f, (h - bh) / 2f, (w + bw) / 2f, (h + bh) / 2f), back);
    tiny.recycle();
  }

  /** The 9:16 frame with the photo in it, moved and zoomed by touch. */
  private static final class FrameView extends View {
    private final Bitmap photo;
    private final Matrix matrix = new Matrix(); // photo → frame (frame's own coordinates)
    private final RectF frame = new RectF();
    private final Path clip = new Path();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private @Nullable Bitmap backdrop;
    private boolean filling;
    private float lastX, lastY;
    private boolean dragging;
    @Nullable Runnable onModeChanged;

    FrameView (Context context, Bitmap photo) {
      super(context);
      this.photo = photo;
      scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
        @Override
        public boolean onScale (@NonNull ScaleGestureDetector detector) {
          final float current = currentScale();
          final float min = fitScale() * 0.5f, max = coverScale() * 5f;
          float factor = detector.getScaleFactor();
          if (current * factor < min) {
            factor = min / current;
          } else if (current * factor > max) {
            factor = max / current;
          }
          matrix.postScale(factor, factor, detector.getFocusX() - frame.left, detector.getFocusY() - frame.top);
          invalidate();
          return true;
        }
      });
      gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
        @Override
        public boolean onDoubleTap (@NonNull MotionEvent e) {
          toggle();
          if (onModeChanged != null) {
            onModeChanged.run();
          }
          return true;
        }
      });
    }

    boolean isFilling () {
      return filling;
    }

    private float fitScale () {
      return Math.min(frame.width() / photo.getWidth(), frame.height() / photo.getHeight());
    }

    private float coverScale () {
      return Math.max(frame.width() / photo.getWidth(), frame.height() / photo.getHeight());
    }

    private float currentScale () {
      final float[] values = new float[9];
      matrix.getValues(values);
      return values[Matrix.MSCALE_X];
    }

    /** Centred, the whole photo (fit) or filling the frame (cover). */
    private void place (boolean fill) {
      if (frame.isEmpty()) {
        return;
      }
      filling = fill;
      final float scale = fill ? coverScale() : fitScale();
      matrix.reset();
      matrix.postScale(scale, scale);
      matrix.postTranslate((frame.width() - photo.getWidth() * scale) / 2f, (frame.height() - photo.getHeight() * scale) / 2f);
      invalidate();
    }

    void toggle () {
      place(!filling);
    }

    /** The placement in the 1080x1920 story. */
    Matrix outputMatrix () {
      final Matrix out = new Matrix(matrix);
      final float s = frame.width() > 0 ? OUT_W / frame.width() : 1f;
      out.postScale(s, s);
      return out;
    }

    @Override
    protected void onSizeChanged (int w, int h, int oldw, int oldh) {
      super.onSizeChanged(w, h, oldw, oldh);
      final float pad = Screen.dp(8f);
      float fw = w - pad * 2, fh = fw * 16f / 9f;
      if (fh > h - pad * 2) {
        fh = h - pad * 2;
        fw = fh * 9f / 16f;
      }
      final boolean first = frame.isEmpty();
      frame.set((w - fw) / 2f, (h - fh) / 2f, (w + fw) / 2f, (h + fh) / 2f);
      clip.reset();
      clip.addRoundRect(frame, Screen.dp(16f), Screen.dp(16f), Path.Direction.CW);
      if (backdrop != null) {
        backdrop.recycle();
      }
      backdrop = Bitmap.createBitmap(Math.max(1, Math.round(fw)), Math.max(1, Math.round(fh)), Bitmap.Config.ARGB_8888);
      drawBackdrop(new Canvas(backdrop), photo, backdrop.getWidth(), backdrop.getHeight());
      if (first || oldw != w || oldh != h) {
        // Portrait photos fill the frame; wider ones start whole (double-tap or Fill to crop)
        place(photo.getHeight() >= photo.getWidth());
        if (onModeChanged != null) {
          onModeChanged.run();
        }
      }
    }

    @Override
    protected void onDraw (Canvas c) {
      if (frame.isEmpty()) {
        return;
      }
      c.save();
      c.clipPath(clip);
      if (backdrop != null) {
        c.drawBitmap(backdrop, frame.left, frame.top, null);
      }
      c.translate(frame.left, frame.top);
      c.drawBitmap(photo, matrix, paint);
      c.restore();
    }

    @Override
    public boolean onTouchEvent (MotionEvent e) {
      scaleDetector.onTouchEvent(e);
      gestureDetector.onTouchEvent(e);
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          lastX = e.getX();
          lastY = e.getY();
          dragging = true;
          break;
        case MotionEvent.ACTION_POINTER_DOWN:
        case MotionEvent.ACTION_POINTER_UP:
          dragging = false; // a second finger: the pinch moves it; picks up again from the next single-finger move
          break;
        case MotionEvent.ACTION_MOVE:
          if (e.getPointerCount() == 1 && !scaleDetector.isInProgress()) {
            if (!dragging) {
              lastX = e.getX();
              lastY = e.getY();
              dragging = true;
            }
            matrix.postTranslate(e.getX() - lastX, e.getY() - lastY);
            lastX = e.getX();
            lastY = e.getY();
            invalidate();
          }
          break;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          dragging = false;
          break;
      }
      return true;
    }
  }
}
