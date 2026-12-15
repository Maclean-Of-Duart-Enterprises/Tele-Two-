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

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * As Telegram's album preview: the picked photos and videos in the order they will go; drag one to move it, × to take
 * it out; Done hands the new order back.
 */
public final class XgramAlbumPreview {
  private XgramAlbumPreview () { }

  public interface Callback {
    void onOrder (List<ImageFile> order);
  }

  public static void show (Context context, List<ImageFile> items, Callback callback) {
    if (items == null || items.size() < 2) {
      return;
    }
    final ArrayList<ImageFile> order = new ArrayList<>(items);
    final RecyclerView list = new RecyclerView(context);
    list.setLayoutManager(new GridLayoutManager(context, 3));
    list.setPadding(Screen.dp(12f), Screen.dp(8f), Screen.dp(12f), Screen.dp(8f));
    list.setClipToPadding(false);
    final Adapter adapter = new Adapter(order);
    list.setAdapter(adapter);
    new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN | ItemTouchHelper.START | ItemTouchHelper.END, 0) {
      @Override
      public boolean onMove (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder from, @NonNull RecyclerView.ViewHolder to) {
        final int a = from.getBindingAdapterPosition(), b = to.getBindingAdapterPosition();
        if (a == RecyclerView.NO_POSITION || b == RecyclerView.NO_POSITION) {
          return false;
        }
        if (a < b) {
          for (int i = a; i < b; i++) Collections.swap(order, i, i + 1);
        } else {
          for (int i = a; i > b; i--) Collections.swap(order, i, i - 1);
        }
        adapter.notifyItemMoved(a, b);
        recyclerView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        return true;
      }

      @Override
      public void clearView (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
        super.clearView(recyclerView, holder);
        adapter.notifyItemRangeChanged(0, order.size()); // the numbers follow the new order
      }

      @Override
      public void onSwiped (@NonNull RecyclerView.ViewHolder viewHolder, int direction) { }
    }).attachToRecyclerView(list);

    final int screen = Math.round(context.getResources().getDisplayMetrics().heightPixels * .6f);
    FrameLayout frame = new FrameLayout(context) {
      @Override
      protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(screen, MeasureSpec.AT_MOST));
      }
    };
    frame.addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(context, Theme.dialogTheme())
      .setTitle(Lang.getString(R.string.XgramAlbumPreview))
      .setView(frame)
      .setPositiveButton(Lang.getString(R.string.Done), (dialog, which) -> callback.onOrder(new ArrayList<>(order)))
      .setNegativeButton(Lang.getString(R.string.Cancel), null);
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      com.fahadali.xgram.appearance.XgramR5Calls.showAlert(context, b);
    } else {
      b.show();
    }
  }

  private static final class Holder extends RecyclerView.ViewHolder {
    final Thumb thumb;
    Holder (Thumb thumb) {
      super(thumb);
      this.thumb = thumb;
    }
  }

  private static final class Adapter extends RecyclerView.Adapter<Holder> {
    private final ArrayList<ImageFile> order;

    Adapter (ArrayList<ImageFile> order) {
      this.order = order;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
      Thumb thumb = new Thumb(parent.getContext());
      final int size = (parent.getMeasuredWidth() - parent.getPaddingLeft() - parent.getPaddingRight()) / 3;
      thumb.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, size > 0 ? size : Screen.dp(100f)));
      Holder holder = new Holder(thumb);
      thumb.remove.setOnClickListener(v -> {
        final int position = holder.getBindingAdapterPosition();
        if (position != RecyclerView.NO_POSITION && order.size() > 1) {
          order.remove(position);
          notifyItemRemoved(position);
          notifyItemRangeChanged(0, order.size());
        }
      });
      return holder;
    }

    @Override
    public void onBindViewHolder (@NonNull Holder holder, int position) {
      holder.thumb.set(order.get(position), position + 1);
    }

    @Override
    public int getItemCount () {
      return order.size();
    }
  }

  @SuppressLint("ViewConstructor")
  private static final class Thumb extends FrameLayout {
    private final ImageReceiver receiver;
    final ImageView remove;
    private int number;

    Thumb (Context context) {
      super(context);
      setWillNotDraw(false);
      receiver = new ImageReceiver(this, Screen.dp(12f));
      remove = new ImageView(context);
      remove.setImageResource(R.drawable.baseline_close_24);
      remove.setScaleType(ImageView.ScaleType.CENTER);
      remove.setColorFilter(0xffffffff);
      remove.setContentDescription(Lang.getString(R.string.XgramAlbumRemove));
      FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(Screen.dp(36f), Screen.dp(36f), android.view.Gravity.TOP | android.view.Gravity.END);
      addView(remove, params);
    }

    void set (ImageFile file, int number) {
      this.number = number;
      receiver.requestFile(file);
      invalidate();
    }

    @Override
    protected void onAttachedToWindow () {
      super.onAttachedToWindow();
      receiver.attach();
    }

    @Override
    protected void onDetachedFromWindow () {
      super.onDetachedFromWindow();
      receiver.detach();
    }

    @Override
    protected void onDraw (Canvas c) {
      final int pad = Screen.dp(3f);
      receiver.setBounds(pad, pad, getWidth() - pad, getHeight() - pad);
      if (receiver.needPlaceholder()) {
        receiver.drawPlaceholder(c);
      }
      receiver.draw(c);
      // the order number, as the gallery's check
      final float r = Screen.dp(12f), cx = pad + Screen.dp(16f), cy = pad + Screen.dp(16f);
      c.drawCircle(cx, cy, r, Paints.fillingPaint(Theme.getColor(org.thunderdog.challegram.theme.ColorId.fillingPositive)));
      android.text.TextPaint paint = Paints.getMediumTextPaint(13f, 0xffffffff, false);
      final String text = String.valueOf(number);
      c.drawText(text, cx - paint.measureText(text) / 2f, cy + Screen.dp(4.5f), paint);
      // under the ×
      c.drawCircle(getWidth() - pad - Screen.dp(18f), pad + Screen.dp(18f), Screen.dp(13f), Paints.fillingPaint(0x66000000));
    }
  }
}
