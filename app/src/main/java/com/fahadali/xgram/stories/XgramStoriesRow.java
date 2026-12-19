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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.chats.XgramStories;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.ChatListener;
import org.thunderdog.challegram.telegram.SortedList;
import org.thunderdog.challegram.telegram.StoryListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.widget.AvatarView;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.core.lambda.Destroyable;

/**
 * XGram: the stories row at the top of the chat list, as in Telegram: your own story first ("My story", with a ＋ while
 * you have none up), then everyone with active stories (Telegram's order: unseen first), each photo in a ring that is
 * coloured until you've seen all of that chat's stories. A tap opens the stories; your own with none up posts one.
 * It sits under the app bar and folds up behind it once the list scrolls away from the top
 * ({@link #setExpanded}): the pages below move down by its height while it's out.
 */
public final class XgramStoriesRow extends HorizontalScrollView implements Destroyable, FactorAnimator.Target {
  public static int heightPx () {
    return Screen.dp(96f);
  }

  private static final float AVATAR_DP = 56f, RING_GAP_DP = 3f, ITEM_WIDTH_DP = 72f;

  private final Tdlib tdlib;
  private final ViewController<?> owner;
  private final View pager;
  private final Runnable onItemsChanged;
  private final LinearLayout row;
  private final BoolAnimator expanded;

  private final List<TdApi.ChatActiveStories> others = new ArrayList<>();
  private @Nullable TdApi.ChatActiveStories mine;
  private boolean destroyed;

  // Kept here: the list holds its listeners weakly
  private final SortedList.ListListener<TdApi.ChatActiveStories> listListener = new SortedList.ListListener<>() {
    @Override
    public void onListChanged (SortedList<TdApi.ChatActiveStories> list) {
      reload();
    }
  };
  private final ChatListener selfListener = new ChatListener() {
    @Override
    public void onChatActiveStoriesChanged (@NonNull TdApi.ChatActiveStories activeStories) {
      UI.post(() -> setMine(activeStories));
    }
  };
  private final StoryListener storyListener = new StoryListener() {
    @Override
    public void onStoryUpdated (@NonNull TdApi.Story story) { }

    @Override
    public void onStoryDeleted (long storySenderChatId, int storyId) {
      if (storySenderChatId == tdlib.selfChatId()) {
        requestMine();
      }
    }

    @Override
    public void onStorySendSucceeded (@NonNull TdApi.Story story, int oldStoryId) {
      requestMine();
    }
  };

  // Show stories off hides the row at once (and back on brings it)
  private final XgramSettings.Listener settingsListener = key -> {
    if (XgramSettings.KEY_SHOW_STORIES.equals(key)) {
      UI.post(this::rebuild);
    }
  };

  public XgramStoriesRow (Context context, Tdlib tdlib, ViewController<?> owner, View pager, Runnable onItemsChanged) {
    super(context);
    this.tdlib = tdlib;
    this.owner = owner;
    this.pager = pager;
    this.onItemsChanged = onItemsChanged;
    this.expanded = new BoolAnimator(0, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 220L);
    setHorizontalScrollBarEnabled(false);
    setOverScrollMode(OVER_SCROLL_NEVER);
    setClipToPadding(false);
    setPadding(Screen.dp(8f), 0, Screen.dp(8f), 0);
    setWillNotDraw(false);
    row = new LinearLayout(context);
    row.setOrientation(LinearLayout.HORIZONTAL);
    addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, heightPx()));
    setVisibility(View.GONE);
    applyFactor(0f);

    final long self = tdlib.selfChatId();
    if (self != 0) {
      tdlib.listeners().subscribeToChatUpdates(self, selfListener);
    }
    tdlib.listeners().xgramAddStoryListener(storyListener);
    XgramSettings.instance().addListener(settingsListener);
    tdlib.getStoryList(new TdApi.StoryListMain()).initializeList(null, listListener, items -> UI.post(() -> setOthers(items)), 20, null);
    requestMine();
  }

  /** Something to show: anyone's stories (yours too), with Show stories on. */
  public boolean hasItems () {
    return XgramSettings.instance().showStories() && (!others.isEmpty() || (mine != null && mine.stories.length > 0));
  }

  public void setExpanded (boolean isExpanded, boolean animated) {
    expanded.setValue(isExpanded && hasItems(), animated);
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    applyFactor(factor);
  }

  private void applyFactor (float factor) {
    final int h = heightPx();
    setVisibility(factor > 0f ? View.VISIBLE : View.GONE);
    setTranslationY(-h * (1f - factor));
    setAlpha(factor);
    pager.setTranslationY(h * factor);
    if (pager.getParent() instanceof View) {
      ((View) pager.getParent()).invalidate(); // the Expressive corners follow the pager's top
    }
  }

  private void reload () {
    tdlib.getStoryList(new TdApi.StoryListMain()).getList(null, items -> UI.post(() -> setOthers(items)));
  }

  private void requestMine () {
    final long self = tdlib.selfChatId();
    if (self == 0) {
      return;
    }
    tdlib.send(new TdApi.GetChatActiveStories(self), (stories, error) -> UI.post(() -> setMine(stories)));
  }

  private void setMine (@Nullable TdApi.ChatActiveStories stories) {
    if (destroyed) {
      return;
    }
    this.mine = stories;
    rebuild();
  }

  private void setOthers (List<TdApi.ChatActiveStories> items) {
    if (destroyed) {
      return;
    }
    others.clear();
    final long self = tdlib.selfChatId();
    for (TdApi.ChatActiveStories item : items) {
      if (item.chatId != self && item.stories != null && item.stories.length > 0) {
        others.add(item);
      }
    }
    rebuild();
  }

  private void rebuild () {
    if (destroyed) {
      return;
    }
    for (int i = 0; i < row.getChildCount(); i++) {
      View child = row.getChildAt(i);
      if (child instanceof Item) {
        ((Item) child).performDestroy();
      }
    }
    row.removeAllViews();
    if (hasItems()) {
      final long self = tdlib.selfChatId();
      final boolean mineUp = mine != null && mine.stories.length > 0;
      row.addView(new Item(getContext(), self, Lang.getString(R.string.XgramStoryMine), mineUp, mineUp && hasUnseen(mine), !mineUp));
      for (TdApi.ChatActiveStories item : others) {
        row.addView(new Item(getContext(), item.chatId, tdlib.chatTitle(item.chatId), true, hasUnseen(item), false));
      }
    }
    if (!hasItems()) {
      expanded.setValue(false, false);
      applyFactor(0f);
    }
    onItemsChanged.run();
  }

  private static boolean hasUnseen (TdApi.ChatActiveStories stories) {
    for (TdApi.StoryInfo info : stories.stories) {
      if (info.storyId > stories.maxReadStoryId) {
        return true;
      }
    }
    return false;
  }

  /** The chats with stories up, in the row's order: yours first (when one is up), then everyone else's. */
  private long[] chatOrder () {
    final boolean mineUp = mine != null && mine.stories != null && mine.stories.length > 0;
    final long[] order = new long[others.size() + (mineUp ? 1 : 0)];
    int i = 0;
    if (mineUp) {
      order[i++] = tdlib.selfChatId();
    }
    for (TdApi.ChatActiveStories item : others) {
      order[i++] = item.chatId;
    }
    return order;
  }

  private void onItemClick (long chatId, boolean hasStories) {
    if (hasStories) {
      XgramStories.open(owner, chatId, chatOrder()); // a sideways swipe goes on through the row's chats
    } else {
      XgramStoryPost.start(owner.context(), tdlib); // your own, none up: post one
    }
  }

  @Override
  public void draw (@NonNull Canvas c) {
    c.drawColor(backgroundColor());
    super.draw(c);
  }

  /** Expressive: on the app bar's layer, above the chat list's rounded container; classic: the chat list's white. */
  private static int backgroundColor () {
    return Theme.getColor(XgramExpressive.isEnabled() ? ColorId.headerBackground : ColorId.filling);
  }

  @Override
  public void performDestroy () {
    destroyed = true;
    final long self = tdlib.selfChatId();
    if (self != 0) {
      tdlib.listeners().unsubscribeFromChatUpdates(self, selfListener);
    }
    tdlib.listeners().xgramRemoveStoryListener(storyListener);
    XgramSettings.instance().removeListener(settingsListener);
    for (int i = 0; i < row.getChildCount(); i++) {
      View child = row.getChildAt(i);
      if (child instanceof Item) {
        ((Item) child).performDestroy();
      }
    }
    row.removeAllViews();
    pager.setTranslationY(0f);
  }

  /** One chat: its photo in a ring (coloured while unseen), its name under it; yours gets a ＋ while none is up. */
  private final class Item extends FrameLayout {
    private final AvatarView avatar;
    private final boolean hasStories, unseen, showPlus;

    Item (Context context, long chatId, CharSequence name, boolean hasStories, boolean unseen, boolean showPlus) {
      super(context);
      this.hasStories = hasStories;
      this.unseen = unseen;
      this.showPlus = showPlus;
      setWillNotDraw(false);
      setLayoutParams(new LinearLayout.LayoutParams(Screen.dp(ITEM_WIDTH_DP), ViewGroup.LayoutParams.MATCH_PARENT));

      avatar = new AvatarView(context);
      final TdApi.Chat chat = tdlib.chat(chatId);
      if (chatId == tdlib.selfChatId()) {
        avatar.setUser(tdlib, tdlib.myUserId(), false); // your photo, not Saved Messages' bookmark
      } else {
        avatar.setChat(tdlib, chat);
      }
      FrameLayout.LayoutParams avatarParams = new FrameLayout.LayoutParams(Screen.dp(AVATAR_DP), Screen.dp(AVATAR_DP), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
      avatarParams.topMargin = Screen.dp(10f);
      addView(avatar, avatarParams);

      TextView label = new TextView(context);
      label.setText(name);
      label.setSingleLine(true);
      label.setEllipsize(TextUtils.TruncateAt.END);
      label.setGravity(Gravity.CENTER_HORIZONTAL);
      label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
      label.setTextColor(XgramExpressive.isEnabled() ? XgramExpressive.color(unseen || showPlus ? XgramExpressive.ON_SURFACE : XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(unseen || showPlus ? ColorId.text : ColorId.textLight));
      if (XgramExpressive.isEnabled()) {
        label.setTypeface(XgramExpressive.typeface(XgramExpressive.TS_LABEL_M, false));
      }
      FrameLayout.LayoutParams labelParams = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
      labelParams.topMargin = Screen.dp(10f + AVATAR_DP + 6f);
      labelParams.leftMargin = labelParams.rightMargin = Screen.dp(2f);
      addView(label, labelParams);

      setOnClickListener(v -> onItemClick(chatId, hasStories));
      if (chatId == tdlib.selfChatId()) {
        setOnLongClickListener(v -> {
          XgramStoryPost.start(owner.context(), tdlib);
          return true;
        });
      }
      // the press shows as a circle around the photo
      com.fahadali.xgram.appearance.XgramPillStateLayer.attach(this, (view, outRect) -> {
        final float cx = view.getWidth() / 2f, r = Screen.dp(AVATAR_DP / 2f + RING_GAP_DP + 3f), cy = Screen.dp(10f + AVATAR_DP / 2f);
        outRect.set(cx - r, cy - r, cx + r, cy + r);
        return com.fahadali.xgram.appearance.XgramPillStateLayer.CORNER_FULL;
      });
    }

    @Override
    protected void dispatchDraw (Canvas c) {
      super.dispatchDraw(c);
      final float cx = getWidth() / 2f, cy = Screen.dp(10f + AVATAR_DP / 2f);
      final float radius = Screen.dp(AVATAR_DP / 2f + RING_GAP_DP);
      if (hasStories) {
        final int color = unseen ?
          (XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.textLink)) :
          Theme.getColor(ColorId.iconLight);
        c.drawCircle(cx, cy, radius, Paints.getProgressPaint(color, Screen.dp(unseen ? 2.5f : 1.5f)));
      }
      if (showPlus) {
        final float r = Screen.dp(10f);
        final float px = cx + Screen.dp(AVATAR_DP / 2f) * 0.7071f, py = cy + Screen.dp(AVATAR_DP / 2f) * 0.7071f;
        c.drawCircle(px, py, r + Screen.dp(2f), Paints.fillingPaint(backgroundColor()));
        c.drawCircle(px, py, r, Paints.fillingPaint(XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.PRIMARY) : Theme.getColor(ColorId.textLink)));
        final Paint plus = Paints.getProgressPaint(XgramExpressive.isEnabled() ? XgramExpressive.color(XgramExpressive.ON_PRIMARY) : 0xffffffff, Screen.dp(2f));
        final float arm = Screen.dp(5f);
        c.drawLine(px - arm, py, px + arm, py, plus);
        c.drawLine(px, py - arm, px, py + arm, plus);
      }
    }

    void performDestroy () {
      avatar.performDestroy();
    }
  }
}
