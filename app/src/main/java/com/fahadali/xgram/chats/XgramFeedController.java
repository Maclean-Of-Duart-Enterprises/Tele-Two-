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
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.ContentPreview;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageReceiver;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.RecyclerViewController;
import org.thunderdog.challegram.v.CustomRecyclerView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import me.vkryl.android.widget.FrameLayoutFix;

/**
 * Feed. With Telegram's News Feed (TDLib getRecommendedNewsfeed / getNewsfeed) it has two sides: "For you", posts
 * recommended from all of Telegram by the interests the user picks, and "Following", the newest posts of every joined
 * channel (also the ones hidden from the chat list). Where the server's feed isn't available, "Following" is built
 * locally (exteraless' channel feed): the channels of the chat list merged into one timeline, newest first, each read
 * only as far as the timeline needs it (a k-way merge). A tap opens the post in its channel; a long press has
 * "Not interested", "More like this", hiding the channel and showing it only in the feed.
 */
public final class XgramFeedController extends RecyclerViewController<Void> {
  public XgramFeedController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramFeed;
  }

  @Override
  public CharSequence getName () {
    return Lang.getString(R.string.XgramFeed);
  }

  /** TDLib's read place of a feed moved (another device read it). The list keeps its own scroll. */
  public static void onReadPosition (Tdlib tdlib, TdApi.UpdateNewsfeedReadPosition update) { }

  /** Open feeds of this account, so a change on the Interests page refreshes their For you. */
  private static final java.util.Set<XgramFeedController> live = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

  /** The Interests page saved a change: For you of the open feeds loads again (on the main thread). */
  public static void onInterestsChanged (Tdlib tdlib) {
    for (XgramFeedController c : new ArrayList<>(live)) {
      if (c != null && !c.isDestroyed() && c.tdlib == tdlib && c.mode == MODE_FOR_YOU) {
        c.switchMode(MODE_FOR_YOU, null);
      }
    }
  }

  // Modes

  private static final int MODE_FOR_YOU = 0, MODE_FOLLOWING = 1, MODE_SEARCH = 2;
  private static final String KEY_MODE = "xgram_feed_mode";

  private int mode = MODE_FOR_YOU;
  private @Nullable String query;
  /** Bumped on every switch: answers for an older mode are dropped. */
  private int generation;
  /** The server's feed failed for "Following": the local merge is used. */
  private boolean localFollowing;
  private @Nullable String errorText;

  private static final class Item {
    final TdApi.Message message;
    final @Nullable TdApi.NewsfeedRecommendation recommendation;
    final boolean interests;

    Item (TdApi.Message message, @Nullable TdApi.NewsfeedRecommendation recommendation) {
      this.message = message;
      this.recommendation = recommendation;
      this.interests = false;
    }

    Item () {
      this.message = null;
      this.recommendation = null;
      this.interests = true;
    }
  }

  private final List<Item> posts = new ArrayList<>();
  private final java.util.HashSet<String> seen = new java.util.HashSet<>();
  private boolean loading, finished;

  private static String keyOf (TdApi.Message message) {
    return message.chatId + "_" + message.id;
  }

  private boolean addPost (TdApi.Message message, @Nullable TdApi.NewsfeedRecommendation recommendation) {
    if (message == null || !isPost(message) || !seen.add(keyOf(message))) {
      return false;
    }
    posts.add(new Item(message, recommendation));
    return true;
  }

  private void switchMode (int mode, @Nullable String query) {
    this.mode = mode;
    this.query = query;
    if (mode != MODE_SEARCH) {
      org.thunderdog.challegram.unsorted.Settings.instance().pmc().putInt(KEY_MODE, mode);
    }
    generation++;
    posts.clear();
    seen.clear();
    sources.clear();
    sourcesReady = false;
    finished = false;
    loading = false;
    pumping = false;
    pendingFetches = 0;
    errorText = null;
    serverFrom = null;
    if (header != null) {
      header.update();
    }
    adapter.notifyDataSetChanged();
    loadMore();
  }

  private void loadMore () {
    if (finished || loading) {
      return;
    }
    switch (mode) {
      case MODE_FOR_YOU:
        loadRecommended(posts.isEmpty());
        break;
      case MODE_SEARCH:
        loadSearch();
        break;
      default:
        if (localFollowing) {
          if (!sourcesReady) {
            loadSources();
          } else {
            wanted = posts.size() + PAGE;
            pump();
          }
        } else {
          loadServerFollowing();
        }
        break;
    }
  }

  private void onError (int gen, TdApi.Error error) {
    if (gen != generation || isDestroyed()) {
      return;
    }
    loading = false;
    finished = true;
    String message = error != null ? error.message : "";
    if (message != null && message.toUpperCase(java.util.Locale.ROOT).contains("PREMIUM")) {
      errorText = Lang.getString(R.string.XgramFeedNeedPremium);
    } else {
      errorText = Lang.getString(R.string.XgramFeedUnavailable);
    }
    adapter.notifyDataSetChanged();
  }

  private void addRecommendations (TdApi.NewsfeedRecommendations result) {
    for (TdApi.NewsfeedItem item : result.items) {
      switch (item.getConstructor()) {
        case TdApi.NewsfeedItemMessage.CONSTRUCTOR: {
          TdApi.NewsfeedItemMessage m = (TdApi.NewsfeedItemMessage) item;
          addPost(m.message, new TdApi.NewsfeedRecommendation(result.recommendationId, m.recommendationRank));
          break;
        }
        case TdApi.NewsfeedItemMessageAlbum.CONSTRUCTOR: {
          TdApi.NewsfeedItemMessageAlbum album = (TdApi.NewsfeedItemMessageAlbum) item;
          if (album.messages.length > 0) {
            // The part with the caption stands for the album
            int index = 0;
            for (int i = 0; i < album.messages.length; i++) {
              if (!TextUtils.isEmpty(TD.getTextFromMessageSpoilerless(album.messages[i]))) {
                index = i;
                break;
              }
            }
            addPost(album.messages[index], new TdApi.NewsfeedRecommendation(result.recommendationId, album.firstRecommendationRank + index));
          }
          break;
        }
        case TdApi.NewsfeedItemInterestCategories.CONSTRUCTOR: {
          boolean has = false;
          for (Item existing : posts) {
            has |= existing.interests;
          }
          if (!has) {
            posts.add(new Item());
          }
          break;
        }
      }
    }
  }

  private void loadRecommended (boolean refresh) {
    loading = true;
    final int gen = generation;
    final int before = posts.size();
    tdlib.send(new TdApi.GetRecommendedNewsfeed(30, refresh), (result, error) -> UI.post(() -> {
      if (gen != generation || isDestroyed()) {
        return;
      }
      if (error != null) {
        onError(gen, error);
        return;
      }
      loading = false;
      addRecommendations(result);
      if (posts.size() == before) {
        finished = true;
      }
      adapter.notifyDataSetChanged();
    }));
  }

  private void loadSearch () {
    if (TextUtils.isEmpty(query)) {
      finished = true;
      return;
    }
    loading = true;
    final int gen = generation;
    tdlib.send(new TdApi.SearchRecommendedNewsfeed(query, 100), (result, error) -> UI.post(() -> {
      if (gen != generation || isDestroyed()) {
        return;
      }
      if (error != null) {
        onError(gen, error);
        return;
      }
      loading = false;
      finished = true;
      addRecommendations(result);
      adapter.notifyDataSetChanged();
    }));
  }

  private @Nullable TdApi.NewsfeedPosition serverFrom;

  private void loadServerFollowing () {
    loading = true;
    final int gen = generation;
    final boolean first = serverFrom == null;
    tdlib.send(new TdApi.GetNewsfeed(0, serverFrom, false, 0, 40), (result, error) -> UI.post(() -> {
      if (gen != generation || isDestroyed()) {
        return;
      }
      loading = false;
      if (error != null) {
        if (first) {
          // No server feed for this account: the channels of the chat list, merged here
          localFollowing = true;
          loadMore();
        } else {
          finished = true;
          adapter.notifyDataSetChanged();
        }
        return;
      }
      if (result.messages == null || result.messages.length == 0) {
        finished = true;
      } else {
        TdApi.Message last = null;
        long lastAlbum = 0;
        for (TdApi.Message message : result.messages) {
          if (message == null) {
            continue;
          }
          last = message;
          if (message.mediaAlbumId != 0 && message.mediaAlbumId == lastAlbum) {
            continue;
          }
          lastAlbum = message.mediaAlbumId;
          addPost(message, null);
        }
        if (last == null || (serverFrom != null && last.chatId == serverFrom.chatId && last.id == serverFrom.messageId)) {
          finished = true;
        } else {
          serverFrom = new TdApi.NewsfeedPosition(last.date, last.chatId, last.id);
        }
        if (first && !posts.isEmpty()) {
          TdApi.Message newest = posts.get(0).message;
          tdlib.send(new TdApi.ReadNewsfeed(0, new TdApi.NewsfeedPosition(newest.date, newest.chatId, newest.id)), (ok, readError) -> { });
        }
      }
      adapter.notifyDataSetChanged();
    }));
  }

  // Local "Following": one source per channel of the chat list

  private static final class Source {
    final long chatId;
    final ArrayDeque<TdApi.Message> buffer = new ArrayDeque<>();
    long nextFromId;
    /** Nothing newer than this is left to read from the channel. */
    int upperDate;
    boolean exhausted, loading;
    long lastAlbumId;

    Source (long chatId, int upperDate) {
      this.chatId = chatId;
      this.upperDate = upperDate;
    }
  }

  private final List<Source> sources = new ArrayList<>();
  private boolean sourcesReady, pumping;
  private int wanted;

  private static final int PAGE = 20, FETCH = 20;

  private void loadSources () {
    loading = true;
    final int gen = generation;
    final List<TdApi.Chat> found = new ArrayList<>();
    tdlib.getAllChats(new TdApi.ChatListMain(), chat -> {
      synchronized (found) {
        found.add(chat);
      }
    }, done -> UI.post(() -> {
      if (isDestroyed() || gen != generation) {
        return;
      }
      loading = false;
      synchronized (found) {
        for (TdApi.Chat chat : found) {
          if (tdlib.isChannel(chat.id) && chat.lastMessage != null) {
            sources.add(new Source(chat.id, chat.lastMessage.date));
          }
        }
      }
      sourcesReady = true;
      wanted = posts.size() + PAGE;
      pump();
    }), false);
  }

  /** Takes posts, newest first, until the page is full; reads a channel's history only when its turn may have come. */
  private void pump () {
    if (pumping || isDestroyed()) {
      return;
    }
    pumping = true;
    final int before = posts.size();
    try {
      while (posts.size() < wanted) {
        Source best = null;
        for (Source source : sources) {
          TdApi.Message head = source.buffer.peekFirst();
          if (head != null && (best == null || head.date > best.buffer.peekFirst().date)) {
            best = source;
          }
        }
        final int bestDate = best != null ? best.buffer.peekFirst().date : Integer.MIN_VALUE;
        // Channels with nothing read yet that may hold something newer than the best one read
        List<Source> need = new ArrayList<>();
        Source top = null;
        for (Source source : sources) {
          if (source.buffer.isEmpty() && !source.exhausted && source.upperDate >= bestDate) {
            if (best != null) {
              need.add(source);
            } else if (top == null || source.upperDate > top.upperDate) {
              top = source;
            }
          }
        }
        if (top != null) {
          need.add(top);
        }
        if (!need.isEmpty()) {
          fetch(need);
          return;
        }
        if (best == null) {
          finished = true;
          break;
        }
        TdApi.Message message = best.buffer.pollFirst();
        best.upperDate = message.date;
        // An album shows once, by its first part read (the newest)
        if (message.mediaAlbumId != 0 && message.mediaAlbumId == best.lastAlbumId) {
          continue;
        }
        best.lastAlbumId = message.mediaAlbumId;
        addPost(message, null);
      }
    } finally {
      pumping = false;
    }
    if (posts.size() != before || finished) {
      adapter.notifyDataSetChanged();
    }
  }

  private static boolean isPost (TdApi.Message message) {
    switch (message.content.getConstructor()) {
      case TdApi.MessageChatChangeTitle.CONSTRUCTOR:
      case TdApi.MessageChatChangePhoto.CONSTRUCTOR:
      case TdApi.MessageChatDeletePhoto.CONSTRUCTOR:
      case TdApi.MessagePinMessage.CONSTRUCTOR:
      case TdApi.MessageSupergroupChatCreate.CONSTRUCTOR:
      case TdApi.MessageChatUpgradeFrom.CONSTRUCTOR:
      case TdApi.MessageChatSetMessageAutoDeleteTime.CONSTRUCTOR:
      case TdApi.MessageVideoChatStarted.CONSTRUCTOR:
      case TdApi.MessageVideoChatEnded.CONSTRUCTOR:
      case TdApi.MessageVideoChatScheduled.CONSTRUCTOR:
      case TdApi.MessageInviteVideoChatParticipants.CONSTRUCTOR:
      case TdApi.MessageChatSetBackground.CONSTRUCTOR:
      case TdApi.MessageChatSetTheme.CONSTRUCTOR:
      case TdApi.MessageChatBoost.CONSTRUCTOR:
        return false;
    }
    return true;
  }

  private int pendingFetches;

  private void fetch (List<Source> need) {
    final int gen = generation;
    for (Source source : need) {
      if (source.loading) {
        continue;
      }
      source.loading = true;
      pendingFetches++;
      final Source s = source;
      tdlib.send(new TdApi.GetChatHistory(s.chatId, s.nextFromId, 0, FETCH, false), (result, error) -> UI.post(() -> {
        if (isDestroyed() || gen != generation) {
          return;
        }
        s.loading = false;
        pendingFetches--;
        if (result == null || result.messages == null || result.messages.length == 0) {
          s.exhausted = true;
        } else {
          for (TdApi.Message message : result.messages) {
            if (message != null && (s.nextFromId == 0 || message.id < s.nextFromId) && (s.buffer.isEmpty() || message.id < s.buffer.peekLast().id)) {
              s.buffer.addLast(message);
            }
          }
          TdApi.Message last = result.messages[result.messages.length - 1];
          if (last != null) {
            if (s.nextFromId != 0 && last.id >= s.nextFromId) {
              s.exhausted = true; // nothing older came back
            }
            s.nextFromId = last.id;
          }
          if (s.buffer.isEmpty() && !s.exhausted) {
            s.exhausted = true;
          }
        }
        if (pendingFetches == 0) {
          pump();
        }
      }));
    }
  }

  private boolean isBusy () {
    return loading || pumping || pendingFetches > 0;
  }

  // Actions

  private void onPostClick (Item item) {
    TdApi.Message message = item.message;
    if (mode != MODE_FOLLOWING || item.recommendation != null) {
      tdlib.send(new TdApi.SendNewsfeedEvent(message.chatId, message.id, new TdApi.NewsfeedActionOpenMessage(), 0, new TdApi.MessageSourceNewsfeed(), item.recommendation), (ok, error) -> { });
    }
    tdlib.ui().openMessage(this, message, null);
  }

  private void onPostLongPress (Item item) {
    final TdApi.Message message = item.message;
    final boolean recommended = item.recommendation != null;
    final boolean joined = tdlib.chatStatus(message.chatId) != null && TD.isMember(tdlib.chatStatus(message.chatId), false);
    TdApi.Supergroup supergroup = tdlib.chatToSupergroup(message.chatId);
    final boolean hidden = supergroup != null && supergroup.isHiddenFromChatLists;
    java.util.ArrayList<Integer> idList = new java.util.ArrayList<>();
    java.util.ArrayList<String> titles = new java.util.ArrayList<>();
    java.util.ArrayList<Integer> icons = new java.util.ArrayList<>();
    java.util.ArrayList<Integer> colors = new java.util.ArrayList<>();
    idList.add(R.id.btn_xgramFeedOpenChannel); titles.add(Lang.getString(R.string.XgramFeedOpenChannel)); icons.add(R.drawable.baseline_forum_24); colors.add(OptionColor.NORMAL);
    if (recommended) {
      idList.add(R.id.btn_xgramFeedMore); titles.add(Lang.getString(R.string.XgramFeedMoreLikeThis)); icons.add(R.drawable.baseline_favorite_24); colors.add(OptionColor.NORMAL);
      idList.add(R.id.btn_xgramFeedLess); titles.add(Lang.getString(R.string.XgramFeedNotInterested)); icons.add(R.drawable.baseline_remove_circle_24); colors.add(OptionColor.NORMAL);
    }
    if (joined) {
      idList.add(R.id.btn_xgramFeedOnlyFeed); titles.add(Lang.getString(hidden ? R.string.XgramFeedShowInChats : R.string.XgramFeedOnlyInFeed)); icons.add(hidden ? R.drawable.baseline_visibility_24 : R.drawable.baseline_eye_off_24); colors.add(OptionColor.NORMAL);
    } else {
      idList.add(R.id.btn_xgramFeedJoin); titles.add(Lang.getString(R.string.XgramFeedJoinOnlyFeed)); icons.add(R.drawable.baseline_article_24); colors.add(OptionColor.NORMAL);
    }
    idList.add(R.id.btn_xgramFeedHide); titles.add(Lang.getString(R.string.XgramFeedHideChannel)); icons.add(R.drawable.baseline_block_24); colors.add(OptionColor.RED);
    int[] idArray = new int[idList.size()], iconArray = new int[idList.size()], colorArray = new int[idList.size()];
    for (int i = 0; i < idArray.length; i++) {
      idArray[i] = idList.get(i);
      iconArray[i] = icons.get(i);
      colorArray[i] = colors.get(i);
    }
    showOptions(tdlib.chatTitle(message.chatId), idArray, titles.toArray(new String[0]), colorArray, iconArray, (v, id) -> {
      if (id == R.id.btn_xgramFeedOpenChannel) {
        tdlib.ui().openChat(this, message.chatId, null);
      } else if (id == R.id.btn_xgramFeedMore || id == R.id.btn_xgramFeedLess) {
        boolean interesting = id == R.id.btn_xgramFeedMore;
        tdlib.send(new TdApi.SetNewsfeedMessageInterest(message.chatId, message.id, interesting), tdlib.typedOkHandler());
        UI.showToast(interesting ? R.string.XgramFeedNotedMore : R.string.XgramFeedNotedLess, android.widget.Toast.LENGTH_SHORT);
        if (!interesting) {
          removeWhere(other -> other.message != null && other.message.chatId == message.chatId && other.message.id == message.id);
        }
      } else if (id == R.id.btn_xgramFeedOnlyFeed) {
        tdlib.send(new TdApi.ToggleChatIsHiddenFromChatLists(message.chatId, !hidden), (ok, error) -> {
          if (error != null) {
            UI.showError(error);
          } else {
            UI.showToast(hidden ? R.string.XgramFeedShownInChats : R.string.XgramFeedHiddenFromChats, android.widget.Toast.LENGTH_SHORT);
          }
        });
      } else if (id == R.id.btn_xgramFeedJoin) {
        tdlib.send(new TdApi.ToggleChatIsHiddenFromChatLists(message.chatId, true), (ok, error) -> {
          if (error != null) {
            UI.showError(error);
          } else {
            UI.showToast(R.string.XgramFeedJoined, android.widget.Toast.LENGTH_SHORT);
          }
        });
      } else if (id == R.id.btn_xgramFeedHide) {
        tdlib.send(new TdApi.SendNewsfeedEvent(message.chatId, 0, new TdApi.NewsfeedActionHideChat(), 0, new TdApi.MessageSourceNewsfeed(), item.recommendation), (ok, error) -> { });
        removeWhere(other -> other.message != null && other.message.chatId == message.chatId);
      }
      return true;
    });
  }

  private interface ItemFilter {
    boolean matches (Item item);
  }

  private void removeWhere (ItemFilter filter) {
    boolean changed = false;
    for (int i = posts.size() - 1; i >= 0; i--) {
      if (filter.matches(posts.get(i))) {
        posts.remove(i);
        changed = true;
      }
    }
    if (changed) {
      adapter.notifyDataSetChanged();
    }
  }

  /** Interests: a page of its own (Telegram's categories as checkboxes, saved at once). */
  private void openInterests () {
    navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.FEED_INTERESTS));
  }

  private void openSearch () {
    openInputAlert(Lang.getString(R.string.XgramFeedSearch), Lang.getString(R.string.XgramFeedSearchHint), R.string.Search, R.string.Cancel, query, (inputView, result) -> {
      String text = result != null ? result.trim() : "";
      if (text.isEmpty()) {
        return false;
      }
      switchMode(MODE_SEARCH, text);
      return true;
    }, true);
  }

  // Header: For you · Following · Search, and the Interests icon

  private @Nullable HeaderView header;

  private final class HeaderView extends android.widget.LinearLayout {
    private final android.widget.TextView forYou, following, search;
    private final android.widget.ImageView interests;

    HeaderView (Context context) {
      super(context);
      setOrientation(HORIZONTAL);
      setGravity(android.view.Gravity.CENTER_VERTICAL);
      android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(context);
      scroll.setHorizontalScrollBarEnabled(false);
      android.widget.LinearLayout row = new android.widget.LinearLayout(context);
      row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
      // The first chip starts where the page title does; chips and the icon share one center line
      row.setPadding(Screen.dp(16f), Screen.dp(6f), Screen.dp(8f), Screen.dp(6f));
      forYou = chip(context, row, R.string.XgramFeedForYou, v -> switchMode(MODE_FOR_YOU, null)); // again: fresh recommendations
      following = chip(context, row, R.string.XgramFeedFollowing, v -> { if (mode != MODE_FOLLOWING) switchMode(MODE_FOLLOWING, null); });
      search = chip(context, row, R.string.Search, v -> openSearch());
      scroll.addView(row, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      addView(scroll, new android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
      // Interests: an icon beside the chips (not a chip of its own), always in reach while the chips scroll
      interests = new android.widget.ImageView(context);
      interests.setScaleType(android.widget.ImageView.ScaleType.CENTER);
      interests.setContentDescription(Lang.getString(R.string.XgramFeedInterests));
      interests.setOnClickListener(v -> openInterests());
      org.thunderdog.challegram.tool.Views.setClickable(interests);
      android.widget.LinearLayout.LayoutParams iconParams = new android.widget.LinearLayout.LayoutParams(Screen.dp(40f), Screen.dp(40f));
      iconParams.rightMargin = Screen.dp(12f);
      addView(interests, iconParams);
      update();
    }

    private android.widget.TextView chip (Context context, android.widget.LinearLayout row, int stringRes, View.OnClickListener listener) {
      android.widget.TextView chip = new android.widget.TextView(context);
      chip.setText(Lang.getString(stringRes));
      chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14f);
      chip.setTypeface(Fonts.getRobotoMedium());
      chip.setGravity(android.view.Gravity.CENTER);
      chip.setSingleLine(true);
      int h = Screen.dp(16f);
      chip.setPadding(h, 0, h, 0);
      chip.setOnClickListener(listener);
      org.thunderdog.challegram.tool.Views.setClickable(chip);
      android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(36f));
      params.rightMargin = Screen.dp(8f);
      row.addView(chip, params);
      return chip;
    }

    void update () {
      style(forYou, mode == MODE_FOR_YOU);
      style(following, mode == MODE_FOLLOWING);
      final boolean m3e = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
      // Expressive: a tonal icon button (filled circle) with the Line pack's outlined icon; classic: Telegram X's plain icon
      int icon = com.fahadali.xgram.appearance.XgramIconPack.map(R.drawable.baseline_tune_24);
      if (m3e && icon == R.drawable.baseline_tune_24) {
        icon = R.drawable.xgl_tune;
      }
      interests.setImageResource(icon);
      int iconColor = m3e ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.ON_SECONDARY_CONTAINER) : Theme.getColor(ColorId.icon);
      interests.setColorFilter(iconColor);
      android.graphics.drawable.GradientDrawable fill = null;
      if (m3e) {
        fill = new android.graphics.drawable.GradientDrawable();
        fill.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        fill.setColor(com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER));
      }
      android.graphics.drawable.ShapeDrawable mask = new android.graphics.drawable.ShapeDrawable(new android.graphics.drawable.shapes.OvalShape());
      interests.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf((iconColor & 0x00ffffff) | 0x29000000), fill, mask));
      style(search, mode == MODE_SEARCH);
      if (mode == MODE_SEARCH && query != null) {
        search.setText(query);
      } else {
        search.setText(Lang.getString(R.string.Search));
      }
    }

    private void style (android.widget.TextView chip, boolean selected) {
      final boolean m3e = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
      int fill, text, stroke;
      if (m3e) {
        fill = selected ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER) : 0;
        text = com.fahadali.xgram.appearance.XgramExpressive.color(selected ? com.fahadali.xgram.appearance.XgramExpressive.ON_SECONDARY_CONTAINER : com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT);
        stroke = selected ? 0 : com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.OUTLINE_VARIANT);
      } else {
        fill = selected ? Theme.getColor(ColorId.fillingPressed) : 0;
        text = Theme.getColor(selected ? ColorId.text : ColorId.textLight);
        stroke = selected ? 0 : Theme.getColor(ColorId.separator);
      }
      android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
      bg.setCornerRadius(Screen.dp(m3e ? 18f : 8f));
      bg.setColor(fill);
      if (stroke != 0) {
        bg.setStroke(Math.max(1, Screen.dp(1f)), stroke);
      }
      chip.setBackground(bg);
      chip.setTextColor(text);
    }
  }

  // List

  private static final int TYPE_POST = 0, TYPE_FOOTER = 1, TYPE_HEADER = 2, TYPE_INTERESTS = 3;

  private final RecyclerView.Adapter<RecyclerView.ViewHolder> adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
      View view;
      if (viewType == TYPE_POST) {
        PostView post = new PostView(parent.getContext(), tdlib);
        post.setOnClickListener(v -> {
          Item item = ((PostView) v).item;
          if (item != null) {
            onPostClick(item);
          }
        });
        post.setOnLongClickListener(v -> {
          Item item = ((PostView) v).item;
          if (item != null) {
            onPostLongPress(item);
            return true;
          }
          return false;
        });
        view = post;
      } else if (viewType == TYPE_HEADER) {
        header = new HeaderView(parent.getContext());
        view = header;
      } else if (viewType == TYPE_INTERESTS) {
        FooterView card = new FooterView(parent.getContext());
        card.setText(Lang.getString(R.string.XgramFeedPickInterests));
        card.setTextColor(Theme.getColor(ColorId.textLink));
        card.setPadding(Screen.dp(24f), Screen.dp(18f), Screen.dp(24f), Screen.dp(18f));
        card.setOnClickListener(v -> openInterests());
        org.thunderdog.challegram.tool.Views.setClickable(card);
        view = card;
      } else {
        view = new FooterView(parent.getContext());
      }
      view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      return new RecyclerView.ViewHolder(view) { };
    }

    @Override
    public void onBindViewHolder (@NonNull RecyclerView.ViewHolder holder, int position) {
      if (holder.itemView instanceof PostView) {
        Item item = posts.get(position - 1);
        ((PostView) holder.itemView).setMessage(item);
      } else if (holder.itemView instanceof HeaderView) {
        ((HeaderView) holder.itemView).update();
      } else if (holder.getItemViewType() == TYPE_FOOTER) {
        String text;
        if (errorText != null) {
          text = errorText;
        } else if (!finished) {
          text = Lang.getString(R.string.LoadingMessages);
        } else if (posts.isEmpty()) {
          text = Lang.getString(mode == MODE_FOR_YOU ? R.string.XgramFeedEmptyForYou : mode == MODE_SEARCH ? R.string.XgramFeedNothingFound : R.string.XgramFeedEmpty);
        } else {
          text = Lang.getString(mode == MODE_FOLLOWING ? R.string.XgramFeedEnd : R.string.XgramFeedEndForYou);
        }
        ((FooterView) holder.itemView).setText(text);
      }
    }

    @Override
    public int getItemViewType (int position) {
      if (position == 0) {
        return TYPE_HEADER;
      }
      int index = position - 1;
      if (index < posts.size()) {
        return posts.get(index).interests ? TYPE_INTERESTS : TYPE_POST;
      }
      return TYPE_FOOTER;
    }

    @Override
    public int getItemCount () {
      return posts.size() + 2;
    }

    @Override
    public void onViewAttachedToWindow (@NonNull RecyclerView.ViewHolder holder) {
      if (holder.itemView instanceof PostView) {
        ((PostView) holder.itemView).attach();
      }
    }

    @Override
    public void onViewDetachedFromWindow (@NonNull RecyclerView.ViewHolder holder) {
      if (holder.itemView instanceof PostView) {
        ((PostView) holder.itemView).detach();
      }
    }
  };

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    live.add(this);
    recyclerView.setAdapter(adapter);
    recyclerView.setItemAnimator(null);
    recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override
      public void onScrolled (@NonNull RecyclerView rv, int dx, int dy) {
        RecyclerView.LayoutManager manager = rv.getLayoutManager();
        if (manager instanceof LinearLayoutManager && !finished && !isBusy()) {
          int last = ((LinearLayoutManager) manager).findLastVisibleItemPosition();
          if (last >= posts.size() - 5) {
            loadMore();
          }
        }
      }
    });
    int saved = org.thunderdog.challegram.unsorted.Settings.instance().pmc().getInt(KEY_MODE, MODE_FOR_YOU);
    mode = saved == MODE_FOLLOWING ? MODE_FOLLOWING : MODE_FOR_YOU;
    loadMore();
  }

  @Override
  protected int getRecyclerBackground () {
    return ColorId.background;
  }

  @Override
  public void destroy () {
    super.destroy();
    RecyclerView list = getRecyclerView();
    if (list != null) {
      for (int i = 0; i < list.getChildCount(); i++) {
        View child = list.getChildAt(i);
        if (child instanceof PostView) {
          ((PostView) child).destroy();
        }
      }
    }
  }

  // Rows

  private static final class FooterView extends android.widget.TextView {
    FooterView (Context context) {
      super(context);
      setGravity(android.view.Gravity.CENTER);
      setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14f);
      setTextColor(Theme.getColor(ColorId.textLight));
      setTypeface(Fonts.getRobotoRegular());
      int padding = Screen.dp(24f);
      setPadding(padding, padding, padding, padding + Screen.dp(56f));
    }
  }

  /** One post: the channel's photo, name and time, the text (up to 12 lines) and its picture, on a rounded card. */
  private static final class PostView extends View {
    private final Tdlib tdlib;
    private final AvatarReceiver avatar;
    private final ImageReceiver media;
    @Nullable Item item;
    @Nullable TdApi.Message message;
    private String title = "", meta = "";
    private String body = "";
    private boolean hasMedia, isVideo;
    private int mediaWidth, mediaHeight;
    @Nullable private ImageFile mediaFile;
    private StaticLayout bodyLayout;
    private int layoutWidth = -1;

    private static final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), metaPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    PostView (Context context, Tdlib tdlib) {
      super(context);
      this.tdlib = tdlib;
      this.avatar = new AvatarReceiver(this);
      this.media = new ImageReceiver(this, Screen.dp(14f));
      setWillNotDraw(false);
      org.thunderdog.challegram.tool.Views.setClickable(this);
    }

    void attach () {
      avatar.attach();
      media.attach();
    }

    void detach () {
      avatar.detach();
      media.detach();
    }

    void destroy () {
      avatar.destroy();
      media.destroy();
    }

    void setMessage (Item item) {
      this.item = item;
      final TdApi.Message message = item.message;
      this.message = message;
      TdApi.Chat chat = tdlib.chat(message.chatId);
      title = chat != null ? chat.title : tdlib.chatTitle(message.chatId);
      String time = Lang.getRelativeTimestamp(message.date, TimeUnit.SECONDS);
      int views = message.interactionInfo != null ? message.interactionInfo.viewCount : 0;
      meta = views > 0 ? time + "  ·  " + Lang.getString(R.string.XgramFeedViews, org.thunderdog.challegram.tool.Strings.buildCounter(views)) : time;
      String text = TD.getTextFromMessageSpoilerless(message);
      if (TextUtils.isEmpty(text)) {
        ContentPreview preview = ContentPreview.getChatListPreview(tdlib, message.chatId, message, true);
        text = preview != null ? preview.buildText(false) : "";
      }
      body = text != null ? text.trim() : "";
      avatar.requestChat(tdlib, message.chatId, AvatarReceiver.Options.NONE);
      int[] size = new int[2];
      mediaFile = mediaOf(tdlib, message.content, size);
      hasMedia = mediaFile != null;
      isVideo = message.content.getConstructor() == TdApi.MessageVideo.CONSTRUCTOR;
      mediaWidth = size[0];
      mediaHeight = size[1];
      if (mediaFile != null) {
        mediaFile.setScaleType(ImageFile.CENTER_CROP);
        mediaFile.setSize(Screen.dp(420f));
      }
      media.requestFile(mediaFile);
      layoutWidth = -1;
      requestLayout();
      invalidate();
    }

    private static @Nullable ImageFile mediaOf (Tdlib tdlib, TdApi.MessageContent content, int[] size) {
      switch (content.getConstructor()) {
        case TdApi.MessagePhoto.CONSTRUCTOR: {
          TdApi.MessagePhoto photo = (TdApi.MessagePhoto) content;
          if (photo.hasSpoiler) {
            return null;
          }
          TdApi.PhotoSize photoSize = TD.findClosest(photo.photo, 1280, 1280);
          if (photoSize == null) {
            return null;
          }
          size[0] = photoSize.width;
          size[1] = photoSize.height;
          return new ImageFile(tdlib, photoSize.photo);
        }
        case TdApi.MessageVideo.CONSTRUCTOR: {
          TdApi.MessageVideo video = (TdApi.MessageVideo) content;
          if (video.hasSpoiler) {
            return null;
          }
          TdApi.PhotoSize cover = video.cover != null ? TD.findClosest(video.cover, 1280, 1280) : null;
          if (cover != null) {
            size[0] = cover.width;
            size[1] = cover.height;
            return new ImageFile(tdlib, cover.photo);
          }
          size[0] = video.video.width;
          size[1] = video.video.height;
          return TD.toImageFile(tdlib, video.video.thumbnail);
        }
        case TdApi.MessageAnimation.CONSTRUCTOR: {
          TdApi.MessageAnimation animation = (TdApi.MessageAnimation) content;
          if (animation.hasSpoiler) {
            return null;
          }
          size[0] = animation.animation.width;
          size[1] = animation.animation.height;
          return TD.toImageFile(tdlib, animation.animation.thumbnail);
        }
      }
      return null;
    }

    private static final float MARGIN = 10f, PADDING = 14f, AVATAR = 40f;

    private int contentWidth (int width) {
      return Math.max(1, width - Screen.dp(MARGIN) * 2 - Screen.dp(PADDING) * 2);
    }

    private void prepare (int width) {
      if (layoutWidth == width) {
        return;
      }
      layoutWidth = width;
      titlePaint.setTypeface(Fonts.getRobotoMedium());
      titlePaint.setTextSize(Screen.dp(15f));
      metaPaint.setTypeface(Fonts.getRobotoRegular());
      metaPaint.setTextSize(Screen.dp(13f));
      bodyPaint.setTypeface(Fonts.getRobotoRegular());
      bodyPaint.setTextSize(Screen.dp(15f));
      int w = contentWidth(width);
      if (TextUtils.isEmpty(body)) {
        bodyLayout = null;
      } else {
        bodyLayout = StaticLayout.Builder.obtain(body, 0, body.length(), bodyPaint, w)
          .setAlignment(Layout.Alignment.ALIGN_NORMAL)
          .setLineSpacing(Screen.dp(2f), 1f)
          .setMaxLines(12)
          .setEllipsize(TextUtils.TruncateAt.END)
          .build();
      }
    }

    private int mediaDrawHeight (int width) {
      if (!hasMedia) {
        return 0;
      }
      int w = contentWidth(width);
      float ratio = mediaWidth > 0 && mediaHeight > 0 ? (float) mediaHeight / mediaWidth : .75f;
      return Math.max(Screen.dp(120f), Math.min(Screen.dp(420f), Math.round(w * ratio)));
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      int width = MeasureSpec.getSize(widthMeasureSpec);
      prepare(width);
      int height = Screen.dp(MARGIN) / 2 + Screen.dp(PADDING) + Screen.dp(AVATAR) + Screen.dp(PADDING);
      if (bodyLayout != null) {
        height += bodyLayout.getHeight() + Screen.dp(10f);
      }
      if (hasMedia) {
        height += mediaDrawHeight(width) + Screen.dp(10f);
      }
      height += Screen.dp(MARGIN) / 2;
      setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw (Canvas c) {
      final int width = getWidth();
      prepare(width);
      final int margin = Screen.dp(MARGIN), padding = Screen.dp(PADDING);
      rect.set(margin, margin / 2f, width - margin, getHeight() - margin / 2f);
      final float radius = Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? 20f : 12f);
      c.drawRoundRect(rect, radius, radius, Paints.fillingPaint(Theme.getColor(ColorId.filling)));
      if (isPressed()) {
        c.drawRoundRect(rect, radius, radius, Paints.fillingPaint(androidx.core.graphics.ColorUtils.setAlphaComponent(Theme.getColor(ColorId.text), 0x14)));
      }

      final int left = margin + padding;
      int top = margin / 2 + padding;
      final int avatarSize = Screen.dp(AVATAR);
      avatar.setBounds(left, top, left + avatarSize, top + avatarSize);
      avatar.draw(c);

      final int textLeft = left + avatarSize + Screen.dp(12f);
      final int textWidth = Math.max(1, width - margin - padding - textLeft);
      titlePaint.setColor(Theme.getColor(ColorId.text));
      metaPaint.setColor(Theme.getColor(ColorId.textLight));
      CharSequence t = TextUtils.ellipsize(title, titlePaint, textWidth, TextUtils.TruncateAt.END);
      c.drawText(t, 0, t.length(), textLeft, top + Screen.dp(17f), titlePaint);
      CharSequence m = TextUtils.ellipsize(meta, metaPaint, textWidth, TextUtils.TruncateAt.END);
      c.drawText(m, 0, m.length(), textLeft, top + Screen.dp(36f), metaPaint);
      top += avatarSize + Screen.dp(10f);

      if (bodyLayout != null) {
        bodyPaint.setColor(Theme.getColor(ColorId.text));
        c.save();
        c.translate(left, top);
        bodyLayout.draw(c);
        c.restore();
        top += bodyLayout.getHeight() + Screen.dp(10f);
      }
      if (hasMedia) {
        final int mediaHeight = mediaDrawHeight(width);
        media.setBounds(left, top, width - margin - padding, top + mediaHeight);
        if (media.needPlaceholder()) {
          rect.set(left, top, width - margin - padding, top + mediaHeight);
          c.drawRoundRect(rect, Screen.dp(14f), Screen.dp(14f), Paints.fillingPaint(Theme.getColor(ColorId.placeholder)));
        }
        media.draw(c);
        if (isVideo) {
          final float cx = media.centerX(), cy = media.centerY();
          c.drawCircle(cx, cy, Screen.dp(24f), Paints.fillingPaint(0x66000000));
          android.graphics.Path play = new android.graphics.Path();
          final float s = Screen.dp(9f);
          play.moveTo(cx - s * .7f, cy - s);
          play.lineTo(cx + s, cy);
          play.lineTo(cx - s * .7f, cy + s);
          play.close();
          c.drawPath(play, Paints.fillingPaint(0xffffffff));
        }
      }
    }

    @Override
    public boolean onTouchEvent (MotionEvent event) {
      boolean result = super.onTouchEvent(event);
      if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
        invalidate();
      }
      return result;
    }
  }
}
