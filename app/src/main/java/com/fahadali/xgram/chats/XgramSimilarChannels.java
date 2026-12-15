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
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.fahadali.xgram.appearance.XgramExpressive;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.widget.AvatarView;

/**
 * As Telegram (ChannelRecommendationsCell): right after you join a channel, a card of similar channels comes up over
 * the chat's bottom bar (GetChatSimilarChats): tap one to open it, × to close the card. Both designs.
 */
public final class XgramSimilarChannels {
  private XgramSimilarChannels () { }

  private static final int MAX = 10;

  /** Loads the channels like {@code chatId} and shows the card in {@code parent}, above {@code anchorId}. */
  public static void show (ViewController<?> c, ViewGroup parent, int anchorId, long chatId) {
    final Tdlib tdlib = c.tdlib();
    tdlib.send(new TdApi.GetChatSimilarChats(chatId), (chats, error) -> {
      if (chats == null || chats.chatIds.length == 0) {
        return;
      }
      UI.post(() -> {
        if (c.isDestroyed() || parent.getWindowToken() == null) {
          return;
        }
        View old = parent.findViewById(R.id.xgramSimilarChannels);
        if (old != null) {
          parent.removeView(old);
        }
        View card = newCard(c, tdlib, chats.chatIds);
        if (card == null) {
          return;
        }
        android.widget.RelativeLayout.LayoutParams params = new android.widget.RelativeLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.addRule(android.widget.RelativeLayout.ABOVE, anchorId);
        params.alignWithParent = true;
        params.leftMargin = params.rightMargin = Screen.dp(8f);
        params.bottomMargin = Screen.dp(8f);
        card.setLayoutParams(params);
        parent.addView(card);
        card.setAlpha(0f);
        card.setTranslationY(Screen.dp(24f));
        card.animate().alpha(1f).translationY(0f).setDuration(260L).setInterpolator(me.vkryl.android.AnimatorUtils.DECELERATE_INTERPOLATOR).start();
      });
    });
  }

  @SuppressLint("ViewConstructor")
  @Nullable
  private static View newCard (ViewController<?> c, Tdlib tdlib, long[] chatIds) {
    final Context context = c.context();
    final boolean m3 = XgramExpressive.isEnabled();
    final int textColor = m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE) : Theme.textAccentColor();
    final int subColor = m3 ? XgramExpressive.color(XgramExpressive.ON_SURFACE_VARIANT) : Theme.textDecentColor();

    LinearLayout card = new LinearLayout(context);
    card.setId(R.id.xgramSimilarChannels);
    card.setOrientation(LinearLayout.VERTICAL);
    GradientDrawable background = new GradientDrawable();
    background.setCornerRadius(Screen.dp(m3 ? 24f : 12f));
    background.setColor(m3 ? XgramExpressive.color(XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.fillingColor());
    card.setBackground(background);
    card.setElevation(Screen.dp(3f));
    card.setPadding(0, Screen.dp(4f), 0, Screen.dp(10f));
    card.setClickable(true); // the chat under it takes no taps through the card

    FrameLayout header = new FrameLayout(context);
    TextView title = new TextView(context);
    title.setText(Lang.getString(R.string.XgramSimilarChannels));
    title.setTextColor(textColor);
    if (m3) {
      XgramExpressive.applyText(title, XgramExpressive.TS_TITLE_S, false);
    } else {
      title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
      title.setTypeface(org.thunderdog.challegram.tool.Fonts.getRobotoMedium());
    }
    title.setGravity(Gravity.CENTER_VERTICAL);
    title.setPadding(Screen.dp(16f), 0, Screen.dp(48f), 0);
    header.addView(title, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(40f)));
    ImageView close = new ImageView(context);
    close.setImageResource(R.drawable.baseline_close_24);
    close.setColorFilter(Paints.getColorFilter(subColor));
    close.setScaleType(ImageView.ScaleType.CENTER);
    close.setContentDescription(Lang.getString(R.string.XgramSimilarClose));
    RippleSupport.setTransparentSelector(close);
    close.setOnClickListener(v -> dismiss(card));
    header.addView(close, new FrameLayout.LayoutParams(Screen.dp(48f), Screen.dp(40f), Gravity.END | Gravity.CENTER_VERTICAL));
    card.addView(header);

    HorizontalScrollView scroll = new HorizontalScrollView(context);
    scroll.setHorizontalScrollBarEnabled(false);
    scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
    LinearLayout row = new LinearLayout(context);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setPadding(Screen.dp(8f), 0, Screen.dp(8f), 0);
    int added = 0;
    for (long chatId : chatIds) {
      if (added >= MAX) {
        break;
      }
      TdApi.Chat chat = tdlib.chat(chatId);
      if (chat == null) {
        continue;
      }
      LinearLayout item = new LinearLayout(context);
      item.setOrientation(LinearLayout.VERTICAL);
      item.setGravity(Gravity.CENTER_HORIZONTAL);
      item.setPadding(Screen.dp(4f), Screen.dp(4f), Screen.dp(4f), Screen.dp(4f));
      RippleSupport.setTransparentSelector(item);
      AvatarView avatar = new AvatarView(context);
      avatar.setChat(tdlib, chat);
      avatar.setLettersSizeDp(20f);
      item.addView(avatar, new LinearLayout.LayoutParams(Screen.dp(56f), Screen.dp(56f)));
      TextView name = new TextView(context);
      name.setText(chat.title);
      name.setTextColor(textColor);
      name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
      name.setMaxLines(2);
      name.setEllipsize(TextUtils.TruncateAt.END);
      name.setGravity(Gravity.CENTER_HORIZONTAL);
      LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(Screen.dp(72f), ViewGroup.LayoutParams.WRAP_CONTENT);
      nameParams.topMargin = Screen.dp(4f);
      item.addView(name, nameParams);
      item.setContentDescription(chat.title);
      item.setOnClickListener(v -> tdlib.ui().openChat(c, chatId, new TdlibUi.ChatOpenParameters().keepStack()));
      row.addView(item, new LinearLayout.LayoutParams(Screen.dp(80f), ViewGroup.LayoutParams.WRAP_CONTENT));
      added++;
    }
    if (added == 0) {
      return null;
    }
    scroll.addView(row);
    card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    return card;
  }

  private static void dismiss (View card) {
    card.animate().alpha(0f).translationY(Screen.dp(24f)).setDuration(200L).withEndAction(() -> {
      if (card.getParent() instanceof ViewGroup) {
        ((ViewGroup) card.getParent()).removeView(card);
      }
    }).start();
  }

  /** Takes the card away (the chat changed or closed). */
  public static void remove (ViewGroup parent) {
    View old = parent.findViewById(R.id.xgramSimilarChannels);
    if (old != null) {
      parent.removeView(old);
    }
  }
}
