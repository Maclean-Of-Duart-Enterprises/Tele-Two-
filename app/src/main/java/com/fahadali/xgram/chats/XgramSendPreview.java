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

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.ui.MessagesController;

/**
 * As Telegram (MessageSendPreview): long-pressing Send shows the message as it will go, a bubble over the dimmed chat
 * just above the send menu, and in a private chat the message effects in a row above it. Tap the bubble to send it,
 * an effect to send it with that effect; the menu below keeps Schedule, Send when online, Send without sound and the rest.
 */
public final class XgramSendPreview {
  private XgramSendPreview () { }

  public interface Actions {
    void send ();
    void sendWithEffect (long effectId);
    void close ();
  }

  /** The preview for what is typed now, or null (nothing typed, editing). */
  @Nullable
  public static View create (MessagesController m, boolean effects, Actions actions) {
    final TdApi.FormattedText text = m.xgramInputView() != null ? m.xgramInputView().getOutputText(false) : null;
    if (text == null || TextUtils.isEmpty(text.text) || text.text.trim().isEmpty()) {
      return null;
    }
    final Context context = m.context();
    final boolean m3 = XgramExpressive.isEnabled();
    final LinearLayout column = new LinearLayout(context);
    column.setOrientation(LinearLayout.VERTICAL);
    column.setGravity(Lang.rtl() ? Gravity.START : Gravity.END);
    column.setClipChildren(false);

    if (effects) {
      final HorizontalScrollView scroll = new HorizontalScrollView(context);
      scroll.setHorizontalScrollBarEnabled(false);
      scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
      final LinearLayout row = new LinearLayout(context);
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setPadding(Screen.dp(6f), Screen.dp(4f), Screen.dp(6f), Screen.dp(4f));
      GradientDrawable pill = new GradientDrawable();
      pill.setCornerRadius(Screen.dp(24f));
      pill.setColor(m3 ? XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.fillingColor());
      scroll.setBackground(pill);
      scroll.setElevation(Screen.dp(3f));
      scroll.addView(row);
      scroll.setVisibility(View.GONE);
      LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      scrollParams.bottomMargin = Screen.dp(8f);
      column.addView(scroll, scrollParams);
      XgramMessageEffects.loadAvailable(m.tdlib(), list -> {
        if (list.isEmpty() || m.isDestroyed()) {
          return;
        }
        for (TdApi.MessageEffect effect : list) {
          TextView chip = new TextView(context);
          chip.setText(effect.emoji);
          chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24f);
          chip.setGravity(Gravity.CENTER);
          RippleSupport.setTransparentSelector(chip);
          chip.setContentDescription(Lang.getString(R.string.XgramSendWithEffect) + " " + effect.emoji);
          chip.setOnClickListener(v -> actions.sendWithEffect(effect.id));
          row.addView(chip, new LinearLayout.LayoutParams(Screen.dp(44f), Screen.dp(44f)));
        }
        scroll.setVisibility(View.VISIBLE);
        scroll.setAlpha(0f);
        scroll.animate().alpha(1f).setDuration(160L).start();
      });
    }

    final TextView bubble = new TextView(context);
    bubble.setText(TD.toCharSequence(text));
    bubble.setTextSize(TypedValue.COMPLEX_UNIT_DIP, org.thunderdog.challegram.unsorted.Settings.instance().getChatFontSize());
    bubble.setMaxLines(10);
    bubble.setEllipsize(TextUtils.TruncateAt.END);
    final int textColor = m3 ? XgramExpressive.color(XgramExpressive.ON_PRIMARY_CONTAINER) : Theme.getColor(ColorId.bubbleOut_text);
    bubble.setTextColor(textColor);
    bubble.setPadding(Screen.dp(14f), Screen.dp(9f), Screen.dp(14f), Screen.dp(9f));
    GradientDrawable shape = new GradientDrawable();
    final float r = Screen.dp(m3 ? 20f : 16f), tail = Screen.dp(m3 ? 6f : 4f);
    shape.setCornerRadii(Lang.rtl() ? new float[] {r, r, r, r, r, r, tail, tail} : new float[] {r, r, r, r, tail, tail, r, r});
    shape.setColor(m3 ? XgramExpressive.color(XgramExpressive.PRIMARY_CONTAINER) : Theme.getColor(ColorId.bubbleOut_background));
    bubble.setBackground(shape);
    bubble.setElevation(Screen.dp(2f));
    bubble.setMaxWidth(Math.min(Screen.currentWidth() - Screen.dp(64f), Screen.dp(420f)));
    bubble.setContentDescription(Lang.getString(R.string.Send));
    bubble.setOnClickListener(v -> actions.send());
    column.addView(bubble, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    return column;
  }

  /** Puts the preview into the menu's popup: the chat dims, the preview sits right above the menu, at its end edge. */
  public static void attach (ViewGroup popup, View menu, View preview) {
    // The popup's first child must stay the menu (PopupLayout#getContentChild): the dim is the popup's own background,
    // the preview goes after the menu
    final android.graphics.drawable.ColorDrawable dim = new android.graphics.drawable.ColorDrawable(0x66000000);
    dim.setAlpha(0);
    popup.setBackground(dim);
    final android.animation.ValueAnimator fade = android.animation.ValueAnimator.ofInt(0, 255);
    fade.setDuration(180L);
    fade.addUpdateListener(a -> dim.setAlpha((int) a.getAnimatedValue()));
    fade.start();
    popup.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    preview.setAlpha(0f);
    final ViewTreeObserver.OnPreDrawListener place = () -> {
      if (preview.getWidth() == 0 || menu.getWidth() == 0) {
        return true;
      }
      final float menuTop = menu.getTop() + menu.getTranslationY();
      final float x = Lang.rtl() ? Screen.dp(12f) : popup.getWidth() - Screen.dp(12f) - preview.getWidth();
      final float y = Math.max(Screen.dp(32f), menuTop - Screen.dp(4f) - preview.getHeight());
      preview.setTranslationX(x);
      preview.setTranslationY(y);
      if (preview.getTag() == null) {
        preview.setTag(Boolean.TRUE); // shown once
        preview.setScaleX(.9f);
        preview.setScaleY(.9f);
        preview.setPivotX(Lang.rtl() ? 0 : preview.getWidth());
        preview.setPivotY(preview.getHeight());
        preview.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200L).setInterpolator(me.vkryl.android.AnimatorUtils.DECELERATE_INTERPOLATOR).start();
      }
      return true;
    };
    popup.getViewTreeObserver().addOnPreDrawListener(place);
    popup.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
      @Override
      public void onViewAttachedToWindow (View v) { }

      @Override
      public void onViewDetachedFromWindow (View v) {
        v.getViewTreeObserver().removeOnPreDrawListener(place);
      }
    });
  }
}
