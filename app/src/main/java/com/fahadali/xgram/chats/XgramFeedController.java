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
import org.thunderdog.challegram.tool.Drawables;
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

  /** "Following" of one chat folder's channels (Feed settings), 0 for every joined channel. */
  public static final String KEY_FOLDER = "xgram_feed_folder";
  // The interests card: swiped away (or seen on 3 Feed opens) it stays away for two weeks
  private static final String KEY_INTERESTS_HIDDEN_UNTIL = "xgram_feed_interests_hidden_until", KEY_INTERESTS_SEEN = "xgram_feed_interests_seen";
  private static final long INTERESTS_HIDE_MS = 14L * 24 * 60 * 60 * 1000;
  private static final int INTERESTS_SHOWS = 3;
  private boolean interestsCountedThisSession;

  private static boolean interestsHidden () {
    return System.currentTimeMillis() < org.thunderdog.challegram.unsorted.Settings.instance().pmc().getLong(KEY_INTERESTS_HIDDEN_UNTIL, 0);
  }

  private static void hideInterestsForAWhile () {
    org.thunderdog.challegram.unsorted.Settings.instance().pmc().putLong(KEY_INTERESTS_HIDDEN_UNTIL, System.currentTimeMillis() + INTERESTS_HIDE_MS);
    org.thunderdog.challegram.unsorted.Settings.instance().pmc().putInt(KEY_INTERESTS_SEEN, 0);
  }

  /** The card showed in this Feed session: on its third session it goes away by itself next time. */
  private void countInterestsShown () {
    if (interestsCountedThisSession) {
      return;
    }
    interestsCountedThisSession = true;
    int seen = org.thunderdog.challegram.unsorted.Settings.instance().pmc().getInt(KEY_INTERESTS_SEEN, 0) + 1;
    if (seen >= INTERESTS_SHOWS) {
      hideInterestsForAWhile();
    } else {
      org.thunderdog.challegram.unsorted.Settings.instance().pmc().putInt(KEY_INTERESTS_SEEN, seen);
    }
  }

  /** Swiped away: the card goes (what was picked but not saved is saved first) and stays away for a while. */
  private void dismissInterests () {
    if (!interestsPicked.isEmpty() && !interestsPicked.equals(interestsSaved)) {
      saveInterests();
    }
    hideInterestsForAWhile();
    for (int i = 0; i < posts.size(); i++) {
      if (posts.get(i).interests) {
        posts.remove(i);
        adapter.notifyItemRemoved(i + 1);
        break;
      }
    }
    updateSavePill();
  }

  private static int followingFolderId () {
    return org.thunderdog.challegram.unsorted.Settings.instance().pmc().getInt(KEY_FOLDER, 0);
  }

  /** Feed settings changed the folder: Following of the open feeds loads again. */
  public static void onFolderChanged (Tdlib tdlib) {
    for (XgramFeedController c : new ArrayList<>(live)) {
      if (c != null && !c.isDestroyed() && c.tdlib == tdlib && c.mode == MODE_FOLLOWING) {
        c.switchMode(MODE_FOLLOWING, null);
      }
    }
  }

  /** The rail's Feed tapped again: back to the top of the list. */
  public void scrollToTop () {
    RecyclerView list = getRecyclerView();
    if (list != null) {
      RecyclerView.LayoutManager manager = list.getLayoutManager();
      if (manager instanceof LinearLayoutManager && ((LinearLayoutManager) manager).findFirstVisibleItemPosition() > 10) {
        list.scrollToPosition(10);
      }
      list.smoothScrollToPosition(0);
    }
  }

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
    /** The part that stands for the post (an album's captioned part). */
    TdApi.Message message;
    final @Nullable TdApi.NewsfeedRecommendation recommendation;
    final boolean interests;
    /** Every part of an album, oldest first; just the message otherwise. */
    final List<TdApi.Message> album = new ArrayList<>();

    Item (TdApi.Message message, @Nullable TdApi.NewsfeedRecommendation recommendation) {
      this.message = message;
      this.recommendation = recommendation;
      this.interests = false;
      this.album.add(message);
    }

    /** Takes another part of the same album; the captioned part stands for the post. */
    void addPart (TdApi.Message part) {
      int index = 0;
      while (index < album.size() && album.get(index).id < part.id) {
        index++;
      }
      album.add(index, part);
      if (TextUtils.isEmpty(TD.getTextFromMessageSpoilerless(message)) && !TextUtils.isEmpty(TD.getTextFromMessageSpoilerless(part))) {
        message = part;
      }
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
    if (message == null || !isPost(message) || (mode != MODE_FOLLOWING && hiddenChannels.contains(message.chatId)) || !seen.add(keyOf(message))) {
      return false;
    }
    if (message.mediaAlbumId != 0 && !posts.isEmpty()) {
      // Following lists an album's parts one by one: they join the post before them
      Item last = posts.get(posts.size() - 1);
      if (!last.interests && last.message.chatId == message.chatId && last.message.mediaAlbumId == message.mediaAlbumId) {
        last.addPart(message);
        return true;
      }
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
    newPostsCount = 0;
    updateNewPostsPill();
    if (header != null) {
      header.update();
    }
    adapter.notifyDataSetChanged();
    updateSavePill();
    loadMore();
  }

  private void loadMore () {
    if (finished || loading) {
      return;
    }
    switch (mode) {
      case MODE_FOR_YOU:
        // As Telegram's: fresh recommendations (refresh) only when asked by a pull; other loads take the next batch
        loadRecommended(pulled && posts.isEmpty());
        pulled = false;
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
            if (addPost(album.messages[index], new TdApi.NewsfeedRecommendation(result.recommendationId, album.firstRecommendationRank + index))) {
              Item post = posts.get(posts.size() - 1);
              for (int i = 0; i < album.messages.length; i++) {
                if (i != index && seen.add(keyOf(album.messages[i]))) {
                  post.addPart(album.messages[i]);
                }
              }
            }
          }
          break;
        }
        case TdApi.NewsfeedItemInterestCategories.CONSTRUCTOR: {
          boolean has = false;
          for (Item existing : posts) {
            has |= existing.interests;
          }
          if (!has && !interestsSavedThisSession && mode == MODE_FOR_YOU && !interestsHidden()) { // only until saved (or swiped away), only in For you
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
      if (before == 0) {
        lastOpenRefresh = android.os.SystemClock.uptimeMillis();
      }
      addRecommendations(result);
      updateSavePill();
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
    tdlib.send(new TdApi.GetNewsfeed(followingFolderId(), serverFrom, false, 0, 40), (result, error) -> UI.post(() -> {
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
        for (TdApi.Message message : result.messages) {
          if (message == null) {
            continue;
          }
          last = message;
          addPost(message, null); // an album's parts join one post
        }
        if (last == null || (serverFrom != null && last.chatId == serverFrom.chatId && last.id == serverFrom.messageId)) {
          finished = true;
        } else {
          serverFrom = new TdApi.NewsfeedPosition(last.date, last.chatId, last.id);
        }
        if (first) {
          lastOpenRefresh = android.os.SystemClock.uptimeMillis();
          UI.post(this::trackReadPosition); // what shows first counts as read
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

  /**
   * Long press: the post lifts onto a blurred, dimmed screen, with a menu under it: Interesting / Not interested side by
   * side (recommended posts), then Share, Open channel, Show only in feed or Join, and Hide channel.
   */
  private void onPostLongPress (Item item, @Nullable View source) {
    final TdApi.Message message = item.message;
    final boolean recommended = item.recommendation != null;
    final boolean joined = tdlib.chatStatus(message.chatId) != null && TD.isMember(tdlib.chatStatus(message.chatId), false);
    TdApi.Supergroup supergroup = tdlib.chatToSupergroup(message.chatId);
    final boolean hidden = supergroup != null && supergroup.isHiddenFromChatLists;
    final boolean m3e = m3e();
    final Context ctx = context();

    final android.app.Dialog dialog = new android.app.Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
    final android.widget.FrameLayout root = new android.widget.FrameLayout(ctx);
    final android.graphics.drawable.ColorDrawable dim = new android.graphics.drawable.ColorDrawable(0x99000000);
    dim.setAlpha(0);
    root.setBackground(dim);
    // Closing: the post settles back and the dim fades, then the window goes
    final boolean[] closing = new boolean[1];
    final Runnable closeAnimated = () -> {
      if (closing[0]) {
        return;
      }
      closing[0] = true;
      android.animation.ValueAnimator fade = android.animation.ValueAnimator.ofInt(dim.getAlpha(), 0);
      fade.setDuration(250L);
      fade.setInterpolator(EASE_OUT);
      fade.addUpdateListener(a -> dim.setAlpha((int) a.getAnimatedValue()));
      fade.start();
      root.animate().alpha(0f).setDuration(250L).setInterpolator(EASE_OUT).withEndAction(dialog::dismiss).start(); // Telegram's close: 250 ms ease-out
    };
    root.setOnClickListener(v -> closeAnimated.run());

    final int surface = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER) : Theme.getColor(ColorId.filling);
    final int menuSurface = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.getColor(ColorId.filling);
    final int onSurface = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE) : Theme.getColor(ColorId.text);
    final int danger = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.ERROR) : Theme.getColor(ColorId.textNegative);

    android.widget.LinearLayout column = new android.widget.LinearLayout(ctx);
    column.setOrientation(android.widget.LinearLayout.VERTICAL);
    int side = Screen.dp(8f); // as Telegram's: the lifted post stays 8dp in from each side
    column.setPadding(side, Screen.dp(48f), side, Screen.dp(32f));
    column.setGravity(android.view.Gravity.CENTER_VERTICAL);

    // The post, as a full post, at most about half the screen tall
    final PostView preview = new PostView(ctx, tdlib);
    preview.setMessage(item, false);
    preview.setClickable(false);
    preview.setLongClickable(false);
    android.widget.FrameLayout card = new android.widget.FrameLayout(ctx) {
      @Override
      protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
        int max = Math.round(getResources().getDisplayMetrics().heightPixels * .55f);
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
      }
    };
    card.setBackground(pill(surface, 22f));
    card.setClipToOutline(true);
    card.addView(preview, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    card.setOnClickListener(v -> {
      dialog.dismiss();
      onPostClick(item);
    });
    column.addView(card, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    // The menu, under the post at its end
    android.widget.LinearLayout menu = new android.widget.LinearLayout(ctx);
    menu.setOrientation(android.widget.LinearLayout.VERTICAL);
    menu.setBackground(pill(menuSurface, m3e ? 24f : 12f));
    menu.setClipToOutline(true);
    final android.view.View.OnClickListener[] act = new android.view.View.OnClickListener[1];
    act[0] = v -> {
      dialog.dismiss();
      onPostAction(item, v.getId());
    };
    if (recommended) {
      android.widget.LinearLayout pair = new android.widget.LinearLayout(ctx);
      pair.setOrientation(android.widget.LinearLayout.HORIZONTAL);
      pair.addView(voteButton(ctx, R.id.btn_xgramFeedMore, R.string.XgramFeedInteresting, false, onSurface, act[0]), new android.widget.LinearLayout.LayoutParams(0, Screen.dp(84f), 1f));
      pair.addView(voteButton(ctx, R.id.btn_xgramFeedLess, R.string.XgramFeedNotInterested, true, onSurface, act[0]), new android.widget.LinearLayout.LayoutParams(0, Screen.dp(84f), 1f));
      menu.addView(pair, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      View band = new View(ctx);
      band.setBackgroundColor(m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_HIGHEST) : Theme.getColor(ColorId.separator));
      menu.addView(band, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(6f)));
    }
    menu.addView(menuRow(ctx, R.id.btn_xgramFeedShare, lineIcon(R.drawable.baseline_share_arrow_24, R.drawable.xgl_share), R.string.Share, onSurface, act[0]));
    menu.setClickable(true);
    android.widget.LinearLayout.LayoutParams menuParams = new android.widget.LinearLayout.LayoutParams(Math.min(Screen.dp(320f), ctx.getResources().getDisplayMetrics().widthPixels - side * 2), ViewGroup.LayoutParams.WRAP_CONTENT);
    menuParams.topMargin = Screen.dp(12f);
    menuParams.gravity = android.view.Gravity.END;
    column.addView(menu, menuParams);

    android.widget.ScrollView scroll = new android.widget.ScrollView(ctx);
    scroll.setFillViewport(true);
    scroll.addView(column, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    column.setOnClickListener(v -> closeAnimated.run());
    root.addView(scroll, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    dialog.setContentView(root);
    dialog.setOnShowListener(d -> {
      preview.attach();
      // Opening, as the chat list's preview: the post lifts from where it was in the list into the card, the dim comes
      // up behind it, and the menu grows from its corner a moment later
      card.setAlpha(0f);
      menu.setAlpha(0f);
      root.post(() -> {
        int[] to = new int[2];
        card.getLocationOnScreen(to);
        float scale = 1f;
        float dx = 0f, dy = Screen.dp(24f);
        if (source != null && source.isAttachedToWindow() && card.getWidth() > 0) {
          int[] from = new int[2];
          source.getLocationOnScreen(from);
          scale = Math.max(.85f, Math.min(1f, (float) source.getWidth() / card.getWidth()));
          dx = from[0] - to[0];
          dy = from[1] - to[1];
        }
        card.setPivotX(0f);
        card.setPivotY(0f);
        card.setTranslationX(dx);
        card.setTranslationY(dy);
        card.setScaleX(scale);
        card.setScaleY(scale);
        card.setAlpha(1f);
        card.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f)
          .setDuration(380L).setInterpolator(EASE_OUT_QUINT).start(); // Telegram's open: 380 ms ease-out quint
        android.animation.ValueAnimator fade = android.animation.ValueAnimator.ofInt(0, 255);
        fade.setDuration(380L);
        fade.setInterpolator(EASE_OUT_QUINT);
        fade.addUpdateListener(a -> dim.setAlpha((int) a.getAnimatedValue()));
        fade.start();
        menu.setPivotX(Lang.rtl() ? 0f : menu.getWidth());
        menu.setPivotY(0f);
        menu.setScaleX(.8f);
        menu.setScaleY(.8f);
        menu.setTranslationY(-Screen.dp(8f));
        menu.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setStartDelay(110L)
          .setDuration(380L).setInterpolator(EASE_OUT_QUINT).start();
      });
    });
    // The post leaves its place in the list while it is lifted, as Telegram's
    if (source != null) {
      source.setAlpha(0f);
    }
    dialog.setOnDismissListener(d -> {
      preview.destroy();
      if (source != null) {
        source.setAlpha(1f);
      }
    });
    android.view.Window window = dialog.getWindow();
    if (window != null) {
      window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        // The feed behind goes soft, like the Telegram app's
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
        android.view.WindowManager.LayoutParams params = window.getAttributes();
        params.setBlurBehindRadius(Screen.dp(20f));
        window.setAttributes(params);
      }
    }
    org.thunderdog.challegram.tool.UI.hapticVibrate(root, true);
    dialog.show();
  }

  private android.widget.TextView menuRow (Context ctx, int id, int icon, int title, int color, View.OnClickListener listener) {
    android.widget.TextView row = new android.widget.TextView(ctx);
    row.setId(id);
    row.setText(Lang.getString(title));
    row.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16f);
    row.setTypeface(Fonts.getRobotoRegular());
    row.setTextColor(color);
    row.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
    row.setSingleLine(true);
    row.setEllipsize(TextUtils.TruncateAt.END);
    int side = Screen.dp(18f);
    row.setPadding(side, 0, side, 0);
    android.graphics.drawable.Drawable d = Drawables.get(ctx.getResources(), icon);
    if (d != null) {
      d = d.mutate();
      d.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
      d.setBounds(0, 0, Screen.dp(24f), Screen.dp(24f));
      row.setCompoundDrawablesRelative(d, null, null, null);
      row.setCompoundDrawablePadding(Screen.dp(18f));
    }
    row.setBackground(ripple(color, null, false));
    row.setOnClickListener(listener);
    row.setLayoutParams(new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(52f)));
    return row;
  }

  private View voteButton (Context ctx, int id, int title, boolean down, int color, View.OnClickListener listener) {
    android.widget.LinearLayout button = new android.widget.LinearLayout(ctx);
    button.setId(id);
    button.setOrientation(android.widget.LinearLayout.VERTICAL);
    button.setGravity(android.view.Gravity.CENTER);
    android.widget.ImageView icon = new android.widget.ImageView(ctx);
    icon.setImageResource(lineIcon(R.drawable.baseline_thumb_up_24, R.drawable.xgl_thumb_up));
    icon.setColorFilter(color);
    if (down) {
      icon.setRotation(180f); // thumb down
    }
    button.addView(icon, new android.widget.LinearLayout.LayoutParams(Screen.dp(28f), Screen.dp(28f)));
    android.widget.TextView label = new android.widget.TextView(ctx);
    label.setText(Lang.getString(title));
    label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14f);
    label.setTypeface(Fonts.getRobotoRegular());
    label.setTextColor(color);
    label.setSingleLine(true);
    label.setEllipsize(TextUtils.TruncateAt.END);
    android.widget.LinearLayout.LayoutParams labelParams = new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    labelParams.topMargin = Screen.dp(8f);
    button.addView(label, labelParams);
    button.setBackground(ripple(color, null, false));
    button.setOnClickListener(listener);
    return button;
  }

  /**
   * The post's actions, as Telegram's News: Interesting tells the server (and nothing else changes); Not interested
   * tells it too and hides the whole channel from For you (every post of it leaves the list, no undo); Share sends
   * the post (all of an album).
   */
  private void onPostAction (Item item, int id) {
    final TdApi.Message message = item.message;
    if (message == null) {
      return;
    }
    if (id == R.id.btn_xgramFeedShare) {
      tdlib.send(new TdApi.SendNewsfeedEvent(message.chatId, message.id, new TdApi.NewsfeedActionShareMessage(), 0, new TdApi.MessageSourceNewsfeed(), item.recommendation), (ok, error) -> { });
      org.thunderdog.challegram.ui.ShareController share = new org.thunderdog.challegram.ui.ShareController(context, tdlib);
      share.setArguments(new org.thunderdog.challegram.ui.ShareController.Args(item.album.toArray(new TdApi.Message[0])));
      share.show();
    } else if (id == R.id.btn_xgramFeedMore) {
      tdlib.send(new TdApi.SetNewsfeedMessageInterest(message.chatId, message.id, true), (ok, error) -> { });
      UI.showToast(R.string.XgramFeedNotedMore, android.widget.Toast.LENGTH_SHORT);
    } else if (id == R.id.btn_xgramFeedLess) {
      tdlib.send(new TdApi.SetNewsfeedMessageInterest(message.chatId, message.id, false), (ok, error) -> { });
      tdlib.send(new TdApi.SendNewsfeedEvent(message.chatId, 0, new TdApi.NewsfeedActionHideChat(), 0, new TdApi.MessageSourceNewsfeed(), item.recommendation), (ok, error) -> { });
      hiddenChannels.add(message.chatId);
      removeWhere(other -> other.message != null && other.message.chatId == message.chatId);
      UI.showToast(R.string.XgramFeedNotedLess, android.widget.Toast.LENGTH_SHORT);
    }
  }

  /** Telegram's curves: EASE_OUT_QUINT (0.23, 1, 0.32, 1) and EASE_OUT (0, 0, 0.58, 1). */
  private static final android.view.animation.Interpolator EASE_OUT_QUINT = new android.view.animation.PathInterpolator(.23f, 1f, .32f, 1f);
  private static final android.view.animation.Interpolator EASE_OUT = new android.view.animation.PathInterpolator(0f, 0f, .58f, 1f);

  /** Channels hidden with Not interested this session: their posts are left out of For you as they come. */
  private final java.util.Set<Long> hiddenChannels = new java.util.HashSet<>();

  /**
   * As Telegram's News: a compact row's long press is the channel's chat preview (Telegram X's peek, as on the chat
   * list) opened at the post, with the post's actions under it; a full post lifts as a card with its menu.
   */
  private void bindLongPress (PostView post, Item item) {
    final TdApi.Message message = item.message;
    final boolean preview = compact && message != null && tdlib.chat(message.chatId) != null;
    if (preview) {
      post.setOnLongClickListener(null);
      post.setPreviewChatId(null, message.chatId, null, new tgx.td.MessageId(message.chatId, message.id), null);
      post.setPreviewActionListProvider(new org.thunderdog.challegram.widget.BaseView.ActionListProvider() {
        @Override
        public org.thunderdog.challegram.widget.ForceTouchView.ActionListener onCreateActions (View v, org.thunderdog.challegram.widget.ForceTouchView.ForceTouchContext context, me.vkryl.core.collection.IntList ids, me.vkryl.core.collection.IntList icons, org.thunderdog.challegram.util.StringList strings, org.thunderdog.challegram.navigation.ViewController<?> target) {
          if (item.recommendation != null) {
            ids.append(R.id.btn_xgramFeedMore); icons.append(R.drawable.baseline_thumb_up_24); strings.append(R.string.XgramFeedInteresting);
            ids.append(R.id.btn_xgramFeedLess); icons.append(R.drawable.xgram_thumb_down_24); strings.append(R.string.XgramFeedNotInterested);
          }
          ids.append(R.id.btn_xgramFeedShare); icons.append(R.drawable.baseline_share_arrow_24); strings.append(R.string.Share);
          return new org.thunderdog.challegram.widget.ForceTouchView.ActionListener() {
            @Override
            public void onForceTouchAction (org.thunderdog.challegram.widget.ForceTouchView.ForceTouchContext context, int actionId, Object arg) { }

            @Override
            public void onAfterForceTouchAction (org.thunderdog.challegram.widget.ForceTouchView.ForceTouchContext context, int actionId, Object arg) {
              onPostAction(item, actionId); // after the preview closed, as Telegram's
            }
          };
        }
      });
    } else {
      post.clearPreviewChat();
      post.setOnLongClickListener(v -> {
        onPostLongPress(item, v);
        return true;
      });
    }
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

  // Search, in place: the pill at the top of the list is the text field itself. A tap opens the keyboard there (no
  // app bar swap, nothing moves); results come 500 ms after the last change, as Telegram's; × or back clears it and
  // the feed comes back.

  /** The page the search returns to. */
  private int modeBeforeSearch = MODE_FOR_YOU;
  private @Nullable Runnable pendingSearch;
  /** The field is focused or holds words. */
  private boolean searchActive;
  private String searchText = "";
  private @Nullable SearchRowView searchRow;

  private void openSearch () {
    if (searchRow != null) {
      searchRow.focus();
    }
  }

  private void onSearchFocus (boolean focused) {
    if (focused && !searchActive) {
      searchActive = true;
      modeBeforeSearch = mode == MODE_SEARCH ? modeBeforeSearch : mode;
      updateSavePill();
      updateNewPostsPill();
    } else if (!focused && searchActive && searchText.isEmpty()) {
      closeSearch();
    }
  }

  private void onSearchText (String input) {
    final String text = input != null ? input.trim() : "";
    searchText = input != null ? input : "";
    if (pendingSearch != null) {
      UI.removePendingRunnable(pendingSearch);
      pendingSearch = null;
    }
    if (searchRow != null) {
      searchRow.updateClear();
    }
    if (text.isEmpty()) {
      if (mode == MODE_SEARCH) {
        switchMode(modeBeforeSearch, null); // cleared: back to the feed
      }
      return;
    }
    pendingSearch = () -> {
      pendingSearch = null;
      if (!isDestroyed() && searchActive) {
        switchMode(MODE_SEARCH, text);
      }
    };
    UI.post(pendingSearch, 500L);
  }

  /** × or back: the words go, the keyboard hides and the feed comes back. */
  private void closeSearch () {
    if (pendingSearch != null) {
      UI.removePendingRunnable(pendingSearch);
      pendingSearch = null;
    }
    searchActive = false;
    searchText = "";
    if (searchRow != null) {
      searchRow.reset();
    }
    if (mode == MODE_SEARCH) {
      switchMode(modeBeforeSearch, null);
    }
    updateSavePill();
    updateNewPostsPill();
  }

  @Override
  public boolean performOnBackPressed (boolean fromTop, boolean commit) {
    if (searchActive) {
      if (commit) {
        closeSearch();
      }
      return true;
    }
    return super.performOnBackPressed(fromTop, commit);
  }



  // Top bar (floats over the list): Interests · For you | Following · compact/full posts. Search is the list's first row.

  private static final String KEY_COMPACT = "xgram_feed_compact";
  private static final float BAR_HEIGHT = 64f;

  /** Compact rows (a line of text and a thumbnail) or full posts; compact by default. */
  private boolean compact = true;

  private @Nullable HeaderView header;

  private static boolean m3e () {
    return com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
  }

  private static int m3eColor (int token) {
    return com.fahadali.xgram.appearance.XgramExpressive.color(token);
  }

  /** Fill of the bar's buttons and the search field. */
  private static int controlFill () {
    return m3e() ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_HIGH) : Theme.getColor(ColorId.filling);
  }

  private static int controlText () {
    return m3e() ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE_VARIANT) : Theme.getColor(ColorId.textLight);
  }

  private static android.graphics.drawable.Drawable pill (int color, float radiusDp) {
    android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
    d.setCornerRadius(Screen.dp(radiusDp));
    d.setColor(color);
    return d;
  }

  private static android.graphics.drawable.Drawable ripple (int color, android.graphics.drawable.Drawable content, boolean oval) {
    android.graphics.drawable.Drawable mask = oval ? new android.graphics.drawable.ShapeDrawable(new android.graphics.drawable.shapes.OvalShape()) : pill(0xff000000, 100f);
    return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf((color & 0x00ffffff) | 0x29000000), content, mask);
  }

  private static int lineIcon (int res, int line) {
    int icon = com.fahadali.xgram.appearance.XgramIconPack.map(res);
    return m3e() && icon == res && line != 0 ? line : icon;
  }

  /**
   * The Feed's app bar row, laid out as the chat list's: the side menu button, For you | Following (the selected one
   * on a filled pill, as the chat list's selected folder), then Interests and compact/full as plain icons, as its bell
   * and search.
   */
  private final class HeaderView extends android.widget.LinearLayout {
    private final android.widget.ImageView menu, interests, size;
    private final android.widget.LinearLayout segments;
    private final android.widget.TextView forYou, following;

    HeaderView (Context context) {
      super(context);
      setOrientation(HORIZONTAL);
      setGravity(android.view.Gravity.CENTER_VERTICAL);
      int side = Screen.dp(4f);
      setPadding(side, 0, side, 0);
      menu = icon(context, R.string.XgramSideMenu, v -> openSideMenu());
      segments = new android.widget.LinearLayout(context);
      segments.setOrientation(android.widget.LinearLayout.HORIZONTAL);
      forYou = segment(context, R.string.XgramFeedForYou, v -> switchMode(MODE_FOR_YOU, null)); // again: fresh recommendations
      following = segment(context, R.string.XgramFeedFollowing, v -> { if (mode != MODE_FOLLOWING) switchMode(MODE_FOLLOWING, null); });
      android.widget.LinearLayout.LayoutParams segmentsParams = new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(40f));
      segmentsParams.setMarginStart(Screen.dp(8f));
      addView(segments, segmentsParams);
      addView(new View(context), new android.widget.LinearLayout.LayoutParams(0, 1, 1f));
      interests = icon(context, R.string.XgramFeedInterests, v -> openInterests());
      size = icon(context, R.string.XgramFeedExpand, v -> setCompact(!compact));
      update();
    }

    private android.widget.ImageView icon (Context context, int description, View.OnClickListener listener) {
      android.widget.ImageView view = new android.widget.ImageView(context);
      view.setScaleType(android.widget.ImageView.ScaleType.CENTER);
      view.setContentDescription(Lang.getString(description));
      view.setOnClickListener(listener);
      org.thunderdog.challegram.tool.Views.setClickable(view);
      addView(view, new android.widget.LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f)));
      return view;
    }

    private android.widget.TextView segment (Context context, int stringRes, View.OnClickListener listener) {
      android.widget.TextView view = new android.widget.TextView(context);
      view.setText(Lang.getString(stringRes));
      view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15f);
      view.setTypeface(Fonts.getRobotoMedium());
      view.setGravity(android.view.Gravity.CENTER);
      view.setSingleLine(true);
      int h = Screen.dp(16f);
      view.setPadding(h, 0, h, 0);
      view.setOnClickListener(listener);
      org.thunderdog.challegram.tool.Views.setClickable(view);
      segments.addView(view, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
      return view;
    }

    void update () {
      final boolean m3e = m3e();
      final int iconColor = getHeaderIconColor();
      menu.setImageResource(R.drawable.xgram_menu_24);
      // As the chat list's: no ☰ while the rail stands in for the side menu, or the navigation bar's option hides it
      boolean noMenu = !xgramIsBarTab() || com.fahadali.xgram.layout.XgramTwoPane.isRailShown(context) || com.fahadali.xgram.XgramSettings.instance().navHideDrawer();
      menu.setVisibility(noMenu ? View.GONE : View.VISIBLE);
      interests.setImageResource(lineIcon(R.drawable.baseline_tune_24, R.drawable.xgl_tune));
      size.setImageResource(compact ? R.drawable.xgram_feed_expand : R.drawable.xgram_feed_compact);
      size.setContentDescription(Lang.getString(compact ? R.string.XgramFeedExpand : R.string.XgramFeedCompact));
      for (android.widget.ImageView view : new android.widget.ImageView[] {menu, interests, size}) {
        view.setColorFilter(iconColor);
        view.setBackground(ripple(iconColor, null, true));
      }
      final int selectedFill = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER) : androidx.core.graphics.ColorUtils.setAlphaComponent(Theme.getColor(ColorId.headerText), 0x26);
      final int selectedText = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.ON_SECONDARY_CONTAINER) : getHeaderTextColor();
      final int text = androidx.core.graphics.ColorUtils.setAlphaComponent(getHeaderTextColor(), 0xb3);
      android.widget.TextView[] views = {forYou, following};
      boolean[] selected = {mode == MODE_FOR_YOU, mode == MODE_FOLLOWING};
      for (int i = 0; i < views.length; i++) {
        views[i].setTextColor(selected[i] ? selectedText : text);
        views[i].setBackground(ripple(selectedText, selected[i] ? pill(selectedFill, 20f) : null, false));
      }
    }
  }

  /**
   * A rail destination (the Fold open: the rail stands for the tabs) and a tab screen of the navigation bar have no
   * back arrow, as Activity and the chat list; opened from the side menu on one pane it is an ordinary screen with one.
   */
  @Override
  protected int getBackButton () {
    return com.fahadali.xgram.layout.XgramTwoPane.isRailShown(context) ? org.thunderdog.challegram.navigation.BackHeaderButton.TYPE_NONE : org.thunderdog.challegram.navigation.BackHeaderButton.TYPE_BACK;
  }

  private boolean hasBackArrow () {
    return !xgramIsBarTab() && getBackButton() != org.thunderdog.challegram.navigation.BackHeaderButton.TYPE_NONE;
  }

  /** The side menu opens over the Feed as over the chat list (the drawer only opens for a screen that uses it). */
  @Override
  protected boolean useDrawer () {
    return !com.fahadali.xgram.layout.XgramTwoPane.isRailShown(context) && !com.fahadali.xgram.XgramSettings.instance().navHideDrawer();
  }

  /** The ☰ button (and a swipe right on For you): the side menu, as from the chat list. */
  private void openSideMenu () {
    org.thunderdog.challegram.navigation.DrawerController drawer = context.getDrawer();
    if (drawer != null && !drawer.isVisible() && drawer.prepare()) {
      drawer.open(0f);
    }
  }

  private void setCompact (boolean compact) {
    setCompact(compact, -1f);
  }

  /**
   * Compact <-> full, as Telegram's: the rows change in place (each one crossfades into its new shape while the rest
   * glide to their new places) and the row at {@code anchorY} (the list's middle when -1; the first row at the top of
   * the list) stays where it is, so the post you were reading doesn't jump away.
   */
  private void setCompact (boolean compact, float anchorY) {
    if (this.compact == compact) {
      return;
    }
    this.compact = compact;
    org.thunderdog.challegram.unsorted.Settings.instance().pmc().putBoolean(KEY_COMPACT, compact);
    if (header != null) {
      header.update();
    }
    final RecyclerView list = getRecyclerView();
    final RecyclerView.LayoutManager manager = list != null ? list.getLayoutManager() : null;
    if (!(manager instanceof LinearLayoutManager) || list.getChildCount() == 0) {
      adapter.notifyDataSetChanged();
      return;
    }
    final LinearLayoutManager linear = (LinearLayoutManager) manager;
    int anchorPosition = RecyclerView.NO_POSITION, anchorTop = 0;
    if (linear.findFirstVisibleItemPosition() == 0 && anchorY < 0) {
      View first = linear.findViewByPosition(0);
      anchorPosition = 0;
      anchorTop = first != null ? first.getTop() : 0;
    } else {
      float y = anchorY >= 0 ? anchorY : list.getHeight() / 2f;
      View child = list.findChildViewUnder(list.getWidth() / 2f, y);
      if (child != null) {
        anchorPosition = list.getChildAdapterPosition(child);
        anchorTop = child.getTop();
      }
    }
    androidx.recyclerview.widget.DefaultItemAnimator animator = new androidx.recyclerview.widget.DefaultItemAnimator();
    animator.setChangeDuration(320L);
    animator.setMoveDuration(320L);
    list.setItemAnimator(animator);
    adapter.notifyItemRangeChanged(1, posts.size());
    if (anchorPosition != RecyclerView.NO_POSITION) {
      linear.scrollToPositionWithOffset(anchorPosition, anchorTop);
    }
    com.fahadali.xgram.XgramHaptics.segmentTick(list);
    list.postDelayed(() -> {
      if (!isDestroyed() && list.getItemAnimator() == animator && !animator.isRunning()) {
        list.setItemAnimator(null); // loading and paging stay instant, as before
      }
    }, 700L);
  }

  // Pinch, as Telegram's: fingers apart -> full posts, together -> compact; decided when they let go (a third of the
  // way, span x1.35 or /1.35); a pinch never pages or scrolls.

  private final RecyclerView.OnItemTouchListener pinchListener = new RecyclerView.OnItemTouchListener() {
    private android.view.ScaleGestureDetector detector;
    private float startSpan, lastSpan, focusY;
    private boolean pinching;

    private android.view.ScaleGestureDetector detector (RecyclerView rv) {
      if (detector == null) {
        detector = new android.view.ScaleGestureDetector(rv.getContext(), new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
          @Override
          public boolean onScaleBegin (@NonNull android.view.ScaleGestureDetector d) {
            startSpan = lastSpan = Math.max(1f, d.getCurrentSpan());
            focusY = d.getFocusY();
            pinching = startSpan >= Screen.dp(16f);
            return pinching;
          }

          @Override
          public boolean onScale (@NonNull android.view.ScaleGestureDetector d) {
            lastSpan = d.getCurrentSpan();
            focusY = d.getFocusY();
            return false;
          }

          @Override
          public void onScaleEnd (@NonNull android.view.ScaleGestureDetector d) {
            if (pinching) {
              pinching = false;
              float ratio = lastSpan / startSpan;
              if (compact && ratio >= 1.35f) {
                setCompact(false, focusY);
              } else if (!compact && ratio <= 1f / 1.35f) {
                setCompact(true, focusY);
              }
            }
          }
        });
      }
      return detector;
    }

    @Override
    public boolean onInterceptTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
      detector(rv).onTouchEvent(e);
      if (e.getPointerCount() >= 2) {
        rv.getParent().requestDisallowInterceptTouchEvent(true); // no tab swipe under a pinch
        return true;
      }
      return false;
    }

    @Override
    public void onTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
      detector(rv).onTouchEvent(e);
    }

    @Override
    public void onRequestDisallowInterceptTouchEvent (boolean disallowIntercept) { }
  };

  /** The list's first row: the search field itself, a pill with the search icon, the words and a × to clear them. */
  private final class SearchRowView extends android.widget.FrameLayout {
    private final android.widget.ImageView icon, clear;
    private final android.widget.EditText field;
    private final android.widget.FrameLayout pill;

    SearchRowView (Context context) {
      super(context);
      pill = new android.widget.FrameLayout(context);
      android.widget.FrameLayout.LayoutParams pillParams = new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(48f));
      pillParams.setMargins(Screen.dp(16f), Screen.dp(6f), Screen.dp(16f), Screen.dp(10f));
      addView(pill, pillParams);
      icon = new android.widget.ImageView(context);
      icon.setScaleType(android.widget.ImageView.ScaleType.CENTER);
      pill.addView(icon, new android.widget.FrameLayout.LayoutParams(Screen.dp(56f), ViewGroup.LayoutParams.MATCH_PARENT, android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL));
      field = new android.widget.EditText(context);
      field.setBackground(null);
      field.setSingleLine(true);
      field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16f);
      field.setTypeface(Fonts.getRobotoRegular());
      field.setHint(Lang.getString(R.string.Search));
      field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
      field.setPadding(0, 0, 0, 0);
      field.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
      android.widget.FrameLayout.LayoutParams fieldParams = new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
      fieldParams.setMarginStart(Screen.dp(56f));
      fieldParams.setMarginEnd(Screen.dp(48f));
      pill.addView(field, fieldParams);
      clear = new android.widget.ImageView(context);
      clear.setScaleType(android.widget.ImageView.ScaleType.CENTER);
      clear.setImageResource(R.drawable.baseline_close_24);
      clear.setContentDescription(Lang.getString(R.string.Cancel));
      clear.setOnClickListener(v -> closeSearch());
      clear.setVisibility(View.GONE);
      pill.addView(clear, new android.widget.FrameLayout.LayoutParams(Screen.dp(48f), ViewGroup.LayoutParams.MATCH_PARENT, android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL));
      field.setOnFocusChangeListener((v, hasFocus) -> {
        onSearchFocus(hasFocus);
        updateClear();
      });
      field.addTextChangedListener(new android.text.TextWatcher() {
        @Override
        public void beforeTextChanged (CharSequence s, int start, int count, int after) { }

        @Override
        public void onTextChanged (CharSequence s, int start, int before, int count) { }

        @Override
        public void afterTextChanged (android.text.Editable s) {
          if (!s.toString().equals(searchText)) {
            onSearchText(s.toString());
          }
        }
      });
      field.setOnEditorActionListener((v, actionId, event) -> {
        org.thunderdog.challegram.tool.Keyboard.hide(field); // the results stay; the keyboard steps aside to read them
        return true;
      });
      pill.setOnClickListener(v -> focus());
      update();
    }

    void focus () {
      field.requestFocus();
      org.thunderdog.challegram.tool.Keyboard.show(field);
    }

    void reset () {
      field.setText("");
      field.clearFocus();
      org.thunderdog.challegram.tool.Keyboard.hide(field);
      updateClear();
    }

    void updateClear () {
      clear.setVisibility(searchActive || field.length() > 0 ? View.VISIBLE : View.GONE);
    }

    void update () {
      final int color = controlText();
      pill.setBackground(pill(controlFill(), 24f));
      icon.setImageResource(lineIcon(R.drawable.baseline_search_24, R.drawable.xgl_search));
      icon.setColorFilter(color);
      clear.setColorFilter(color);
      field.setTextColor(Theme.getColor(ColorId.text));
      field.setHintTextColor(color);
      if (!field.getText().toString().equals(searchText)) {
        field.setText(searchText);
      }
      updateClear();
    }
  }

  // Sideways: For you and Following are the Feed's two pages; a swipe moves between them before it goes to the next
  // tab (XgramTabSwipe asks here first). The list follows the finger, then slides over to the other page.

  private int innerTarget = -1;

  @Override
  public boolean xgramInnerSwipeBegin (int step) {
    // As Telegram's News: only Following swipes back to For you; a forward swipe from either page goes to the next tab,
    // and For you -> Following is a tap on its tab
    int target = -1;
    if (step < 0 && mode == MODE_FOLLOWING && !searchActive) {
      target = MODE_FOR_YOU;
    }
    if (target == -1 || getRecyclerView() == null) {
      return false;
    }
    innerTarget = target;
    getRecyclerView().animate().cancel();
    return true;
  }

  @Override
  public void xgramInnerSwipeMove (float dx) {
    RecyclerView list = getRecyclerView();
    if (list == null || innerTarget == -1) {
      return;
    }
    boolean toNext = false; // only ever back to For you
    float allowed = toNext ? Math.min(0f, dx) : Math.max(0f, dx);
    list.setTranslationX(allowed);
    list.setAlpha(1f - Math.min(.6f, Math.abs(allowed) / Math.max(1f, list.getWidth())));
  }

  @Override
  public void xgramInnerSwipeEnd (float dx, float vx, boolean cancel) {
    final RecyclerView list = getRecyclerView();
    final int target = innerTarget;
    innerTarget = -1;
    if (list == null || target == -1) {
      return;
    }
    final boolean toNext = false; // only ever back to For you
    final float width = Math.max(1f, list.getWidth());
    final float moved = toNext ? -dx : dx;
    final float speed = toNext ? -vx : vx;
    final boolean go = !cancel && (moved > width * .25f || (speed > Screen.dp(400f) && moved > Screen.dp(24f)));
    if (!go) {
      list.animate().translationX(0f).alpha(1f).setDuration(180L).setInterpolator(me.vkryl.android.AnimatorUtils.DECELERATE_INTERPOLATOR).start();
      return;
    }
    com.fahadali.xgram.XgramHaptics.segmentTick(list);
    list.animate().translationX(toNext ? -width : width).alpha(0f).setDuration(140L).setInterpolator(me.vkryl.android.AnimatorUtils.ACCELERATE_INTERPOLATOR).withEndAction(() -> {
      if (isDestroyed()) {
        return;
      }
      switchMode(target, null);
      list.setTranslationX(toNext ? width * .3f : -width * .3f);
      list.animate().translationX(0f).alpha(1f).setDuration(220L).setInterpolator(me.vkryl.android.AnimatorUtils.DECELERATE_INTERPOLATOR).start();
    }).start();
  }

  // New posts, as Telegram's: coming back to the Feed (For you after 10 minutes, Following every time) quietly puts newer
  // posts above the list without moving what is on screen, and a "New posts" pill (Following: "N new posts") takes
  // you up to them. Following's read place is the newest post seen, sent 500 ms after the scroll settles.

  private static final long OPEN_REFRESH_INTERVAL = 10 * 60 * 1000L;
  private long lastOpenRefresh;
  private int newPostsCount;
  private @Nullable android.widget.TextView newPostsPill;
  private @Nullable TdApi.NewsfeedPosition readPosition;
  private final Runnable sendReadPosition = () -> {
    TdApi.NewsfeedPosition position = readPosition;
    if (position != null && !isDestroyed()) {
      tdlib.send(new TdApi.ReadNewsfeed(followingFolderId(), position), (ok, error) -> { });
    }
  };

  private static boolean isNewer (TdApi.Message a, @Nullable TdApi.NewsfeedPosition b) {
    return b == null || a.date > b.date || (a.date == b.date && a.id > b.messageId);
  }

  private void trackReadPosition () {
    RecyclerView list = getRecyclerView();
    if (mode != MODE_FOLLOWING || list == null || isDestroyed()) {
      return;
    }
    TdApi.Message newest = null;
    for (int i = 0; i < list.getChildCount(); i++) {
      View child = list.getChildAt(i);
      if (child instanceof PostView && ((PostView) child).item != null) {
        TdApi.Message message = ((PostView) child).item.message;
        if (message != null && (newest == null || message.date > newest.date || (message.date == newest.date && message.id > newest.id))) {
          newest = message;
        }
      }
    }
    if (newest != null && isNewer(newest, readPosition)) {
      readPosition = new TdApi.NewsfeedPosition(newest.date, newest.chatId, newest.id);
      UI.removePendingRunnable(sendReadPosition);
      UI.post(sendReadPosition, 500L);
    }
  }

  private void maybeRefreshOnOpen () {
    if (posts.isEmpty() || loading || searchActive || mode == MODE_SEARCH) {
      return;
    }
    if (mode == MODE_FOR_YOU && android.os.SystemClock.uptimeMillis() - lastOpenRefresh < OPEN_REFRESH_INTERVAL) {
      return;
    }
    lastOpenRefresh = android.os.SystemClock.uptimeMillis();
    final int gen = generation;
    if (mode == MODE_FOR_YOU) {
      tdlib.send(new TdApi.GetRecommendedNewsfeed(30, false), (result, error) -> UI.post(() -> {
        if (gen == generation && !isDestroyed() && error == null) {
          prependPosts(() -> addRecommendations(result));
        }
      }));
    } else if (mode == MODE_FOLLOWING && !localFollowing) {
      final TdApi.Message top = firstPostMessage();
      tdlib.send(new TdApi.GetNewsfeed(followingFolderId(), null, false, 0, 30), (result, error) -> UI.post(() -> {
        if (gen != generation || isDestroyed() || error != null || result.messages == null) {
          return;
        }
        prependPosts(() -> {
          for (TdApi.Message message : result.messages) {
            if (message != null && (top == null || message.date > top.date || (message.date == top.date && message.id > top.id))) {
              addPost(message, null);
            }
          }
        });
      }));
    }
  }

  private @Nullable TdApi.Message firstPostMessage () {
    for (Item item : posts) {
      if (!item.interests && item.message != null) {
        return item.message;
      }
    }
    return null;
  }

  /** Runs {@code add} (which appends to posts) so that what it adds goes above the list, keeping the screen in place. */
  private void prependPosts (Runnable add) {
    final ArrayList<Item> old = new ArrayList<>(posts);
    posts.clear();
    add.run();
    final int added = posts.size();
    posts.addAll(old);
    if (added == 0) {
      return;
    }
    RecyclerView list = getRecyclerView();
    LinearLayoutManager linear = list != null && list.getLayoutManager() instanceof LinearLayoutManager ? (LinearLayoutManager) list.getLayoutManager() : null;
    int anchor = linear != null ? linear.findFirstVisibleItemPosition() : RecyclerView.NO_POSITION;
    View anchorView = linear != null && anchor != RecyclerView.NO_POSITION ? linear.findViewByPosition(anchor) : null;
    int anchorTop = anchorView != null ? anchorView.getTop() : 0;
    adapter.notifyItemRangeInserted(1, added); // after the search row
    if (linear != null && anchor > 0) {
      linear.scrollToPositionWithOffset(anchor + added, anchorTop);
      newPostsCount += added;
      updateNewPostsPill();
    }
  }

  private void updateNewPostsPill () {
    final android.widget.TextView pill = newPostsPill;
    if (pill == null) {
      return;
    }
    RecyclerView list = getRecyclerView();
    int first = list != null && list.getLayoutManager() instanceof LinearLayoutManager ? ((LinearLayoutManager) list.getLayoutManager()).findFirstVisibleItemPosition() : 0;
    if (first <= 1) {
      newPostsCount = 0; // at the top: everything is seen
    }
    boolean show = newPostsCount > 0 && !searchActive && mode != MODE_SEARCH;
    pill.setText(mode == MODE_FOLLOWING ? Lang.getString(R.string.XgramFeedNewPostsCount, newPostsCount) : Lang.getString(R.string.XgramFeedNewPosts));
    final boolean m3e = m3e();
    int fill = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY) : Theme.getColor(ColorId.fillingPositive);
    int text = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.ON_PRIMARY) : Theme.getColor(ColorId.fillingPositiveContent);
    pill.setTextColor(text);
    pill.setBackground(ripple(text, pill(fill, 20f), false));
    boolean shown = pill.getTag() == Boolean.TRUE;
    if (show == shown) {
      return;
    }
    pill.setTag(show);
    pill.animate().cancel();
    if (show) {
      pill.setVisibility(View.VISIBLE);
      pill.setAlpha(0f);
      pill.setScaleX(.7f);
      pill.setScaleY(.7f);
      pill.setTranslationY(-Screen.dp(10f));
      pill.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(320L).setInterpolator(EASE_OUT_QUINT).start();
    } else {
      // INVISIBLE, not GONE, as Telegram's: it stays measured
      pill.animate().alpha(0f).scaleX(.7f).scaleY(.7f).translationY(-Screen.dp(10f)).setDuration(320L).setInterpolator(EASE_OUT_QUINT)
        .withEndAction(() -> pill.setVisibility(View.INVISIBLE)).start();
    }
  }

  // Pull to refresh: dragging down at the top of the list shows a circle with an arrow; let go past it and the feed
  // loads again, the arrow spinning until the first posts are in.

  private @Nullable PullView pull;
  private float pullDistance;
  private boolean refreshing;

  private static float pullThreshold () {
    return Screen.dp(72f);
  }

  private boolean isRefreshDone () {
    return !loading && (finished || !posts.isEmpty());
  }

  // Interests in the feed, as Telegram's: chips picked in the "What are you interested in?" block are only marked;
  // a floating "Save interests (N)" pill at the bottom sends them, then the block leaves the feed.

  private final java.util.Set<Integer> interestsSaved = new java.util.HashSet<>(), interestsPicked = new java.util.HashSet<>();
  private boolean interestsReload, interestsSavedThisSession, savingInterests;
  private @Nullable android.widget.TextView savePill;

  private boolean hasInterestsBlock () {
    for (Item item : posts) {
      if (item.interests) {
        return true;
      }
    }
    return false;
  }

  private void updateSavePill () {
    final android.widget.TextView pill = savePill;
    if (pill == null) {
      return;
    }
    boolean show = mode == MODE_FOR_YOU && !searchActive && hasInterestsBlock() && (savingInterests || (!interestsPicked.isEmpty() && !interestsPicked.equals(interestsSaved)));
    pill.setText(Lang.getString(R.string.XgramFeedSaveInterests, interestsPicked.size()));
    final boolean m3e = m3e();
    int fill = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY) : Theme.getColor(ColorId.fillingPositive);
    int text = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.ON_PRIMARY) : Theme.getColor(ColorId.fillingPositiveContent);
    pill.setTextColor(text);
    pill.setBackground(ripple(text, pill(fill, 24f), false));
    pill.setEnabled(!savingInterests);
    boolean shown = pill.getVisibility() == View.VISIBLE && pill.getTag() == Boolean.TRUE;
    if (show == shown) {
      return;
    }
    pill.setTag(show);
    pill.animate().cancel();
    if (show) {
      // From alpha 0, scale .7, 10dp lower, 320 ms ease-out quint, as Telegram's
      pill.setVisibility(View.VISIBLE);
      pill.setAlpha(0f);
      pill.setScaleX(.7f);
      pill.setScaleY(.7f);
      pill.setTranslationY(Screen.dp(10f));
      pill.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(320L).setInterpolator(EASE_OUT_QUINT).start();
    } else {
      pill.animate().alpha(0f).scaleX(.7f).scaleY(.7f).translationY(Screen.dp(10f)).setDuration(320L).setInterpolator(EASE_OUT_QUINT)
        .withEndAction(() -> pill.setVisibility(View.GONE)).start();
    }
  }

  private void saveInterests () {
    if (savingInterests || interestsPicked.isEmpty()) {
      return;
    }
    savingInterests = true;
    updateSavePill();
    final java.util.Set<Integer> picked = new java.util.HashSet<>(interestsPicked);
    int[] ids = new int[picked.size()];
    int i = 0;
    for (int value : picked) {
      ids[i++] = value;
    }
    tdlib.send(new TdApi.SetNewsfeedInterestCategories(ids), (ok, error) -> UI.post(() -> {
      savingInterests = false;
      if (isDestroyed()) {
        return;
      }
      if (error != null) {
        UI.showToast(R.string.XgramFeedInterestsError, android.widget.Toast.LENGTH_SHORT);
      } else {
        interestsSaved.clear();
        interestsSaved.addAll(picked);
        interestsSavedThisSession = true;
        removeWhere(other -> other.interests); // the block leaves the feed once saved
        UI.showToast(R.string.XgramFeedInterestsSaved, android.widget.Toast.LENGTH_SHORT);
      }
      updateSavePill();
    }));
  }

  /** The next For you load comes from a pull: it asks the server for fresh recommendations. */
  private boolean pulled;

  private void refresh () {
    refreshing = true;
    pulled = true;
    interestsReload = true; // a pull reloads the interest categories too
    switchMode(mode, query);
    if (pull != null) {
      pull.sync();
    }
  }

  private final RecyclerView.OnItemTouchListener pullListener = new RecyclerView.OnItemTouchListener() {
    private float startY;
    private boolean tracking;

    @Override
    public boolean onInterceptTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          startY = e.getY();
          tracking = false;
          break;
        case MotionEvent.ACTION_MOVE:
          if (!refreshing && !rv.canScrollVertically(-1) && e.getY() - startY > Screen.dp(12f)) {
            tracking = true;
            startY = e.getY();
            return true;
          }
          break;
      }
      return false;
    }

    @Override
    public void onTouchEvent (@NonNull RecyclerView rv, @NonNull MotionEvent e) {
      if (!tracking) {
        return;
      }
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_MOVE:
          // Resists more the further it goes
          float dy = Math.max(0, e.getY() - startY);
          pullDistance = pullThreshold() * 1.6f * (1f - (float) Math.exp(-dy / (pullThreshold() * 1.6f)));
          break;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          tracking = false;
          boolean go = e.getActionMasked() == MotionEvent.ACTION_UP && pullDistance >= pullThreshold();
          pullDistance = 0;
          if (go) {
            refresh();
          }
          break;
      }
      if (pull != null) {
        pull.sync();
      }
    }

    @Override
    public void onRequestDisallowInterceptTouchEvent (boolean disallowIntercept) { }
  };

  private final class PullView extends View {
    private final RectF rect = new RectF();
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float shown;

    PullView (Context context) {
      super(context);
      setAlpha(0f);
      arc.setStyle(Paint.Style.STROKE);
      arc.setStrokeCap(Paint.Cap.ROUND);
    }

    private final Runnable syncNext = this::sync;

    /** Places the circle for the pull (or the refresh); eases it away when let go. */
    void sync () {
      if (refreshing && isRefreshDone()) {
        refreshing = false;
      }
      float target = refreshing ? 1f : Math.min(1f, pullDistance / pullThreshold());
      shown = pullDistance > 0 || refreshing ? target : Math.max(0f, shown - .12f);
      setTranslationY(Screen.dp(64f) - Screen.dp(40f) + (Screen.dp(40f) + Screen.dp(12f)) * shown);
      setAlpha(shown);
      invalidate();
      removeCallbacks(syncNext);
      if (refreshing || (pullDistance <= 0 && shown > 0f)) {
        postOnAnimation(syncNext);
      }
    }

    @Override
    protected void onDraw (Canvas c) {
      if (shown <= 0f) {
        return;
      }
      float target = refreshing ? 1f : Math.min(1f, pullDistance / pullThreshold());
      final boolean m3e = m3e();
      final float cx = getWidth() / 2f, cy = getHeight() / 2f;
      c.drawCircle(cx, cy, getWidth() / 2f, Paints.fillingPaint(controlFill()));
      int color = m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY) : Theme.getColor(ColorId.progress);
      arc.setColor(color);
      arc.setStrokeWidth(Screen.dp(2.5f));
      float r = Screen.dp(9f);
      rect.set(cx - r, cy - r, cx + r, cy + r);
      float start = refreshing ? (android.os.SystemClock.uptimeMillis() % 1000L) * .36f : -90f + 270f * target;
      c.drawArc(rect, start, refreshing ? 270f : 270f * target, false, arc);
    }
  }

  /**
   * The feed's "What are you interested in?" block: Telegram's categories as chips, centered; a tap picks or drops one
   * at once (For you takes it on its next load, so the list doesn't jump).
   */
  private final class InterestsCardView extends ViewGroup {
    private final android.widget.TextView title;
    private final List<android.widget.TextView> chips = new ArrayList<>();
    private final java.util.Set<Integer> selected = interestsPicked; // the controller's: kept while rows are rebound
    private boolean requested;

    InterestsCardView (Context context) {
      super(context);
      title = new android.widget.TextView(context);
      title.setText(Lang.getString(R.string.XgramFeedWhatInterests));
      title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16f);
      title.setTypeface(Fonts.getRobotoMedium());
      title.setGravity(android.view.Gravity.CENTER);
      addView(title);
    }

    void load () {
      countInterestsShown();
      title.setTextColor(Theme.getColor(ColorId.text));
      if (requested && !interestsReload) {
        restyle();
        return;
      }
      requested = true;
      interestsReload = false;
      tdlib.send(new TdApi.GetNewsfeedInterestCategories(), (result, error) -> UI.post(() -> {
        if (error != null || isDestroyed()) {
          return;
        }
        boolean unsaved = !interestsPicked.equals(interestsSaved);
        interestsSaved.clear();
        for (int id : result.selectedCategoryIds) {
          interestsSaved.add(id);
        }
        if (!unsaved) { // a reload doesn't undo picks not saved yet, as Telegram's
          interestsPicked.clear();
          interestsPicked.addAll(interestsSaved);
        }
        for (android.widget.TextView chip : chips) {
          removeView(chip);
        }
        chips.clear();
        for (TdApi.NewsfeedInterestCategory category : result.categories) {
          android.widget.TextView chip = new android.widget.TextView(getContext());
          chip.setText(TextUtils.isEmpty(category.emoji) ? category.title : category.emoji + " " + category.title);
          chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15f);
          chip.setTypeface(Fonts.getRobotoMedium());
          chip.setGravity(android.view.Gravity.CENTER);
          chip.setSingleLine(true);
          chip.setPadding(Screen.dp(14f), 0, Screen.dp(14f), 0);
          chip.setTag(category.id);
          chip.setOnClickListener(v -> toggle((int) v.getTag()));
          org.thunderdog.challegram.tool.Views.setClickable(chip);
          chips.add(chip);
          addView(chip);
        }
        restyle();
        requestLayout();
      }));
    }

    /** A tap picks or drops a topic here only; the floating Save interests pill sends them, as Telegram's. */
    private void toggle (int id) {
      if (!selected.remove(id)) {
        selected.add(id);
      }
      restyle();
      updateSavePill();
    }

    private void restyle () {
      final boolean m3e = m3e();
      for (android.widget.TextView chip : chips) {
        boolean on = selected.contains((Integer) chip.getTag());
        int fill = on
          ? (m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY) : Theme.getColor(ColorId.fillingPositive))
          : controlFill();
        int text = on
          ? (m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.ON_PRIMARY) : Theme.getColor(ColorId.fillingPositiveContent))
          : (m3e ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.ON_SURFACE) : Theme.getColor(ColorId.text));
        chip.setTextColor(text);
        chip.setBackground(ripple(text, pill(fill, 20f), false));
      }
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      final int width = MeasureSpec.getSize(widthMeasureSpec);
      final int side = Screen.dp(16f), gap = Screen.dp(8f), chipHeight = Screen.dp(40f);
      title.measure(MeasureSpec.makeMeasureSpec(width - side * 2, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
      int y = Screen.dp(16f) + title.getMeasuredHeight() + Screen.dp(12f);
      int lineWidth = 0;
      int rows = chips.isEmpty() ? 0 : 1;
      for (android.widget.TextView chip : chips) {
        chip.measure(MeasureSpec.makeMeasureSpec(width - side * 2, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(chipHeight, MeasureSpec.EXACTLY));
        int w = chip.getMeasuredWidth();
        if (lineWidth > 0 && lineWidth + gap + w > width - side * 2) {
          rows++;
          lineWidth = w;
        } else {
          lineWidth += (lineWidth > 0 ? gap : 0) + w;
        }
      }
      int height = y + rows * chipHeight + Math.max(0, rows - 1) * gap + Screen.dp(20f);
      setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout (boolean changed, int l, int t, int r, int b) {
      final int width = r - l;
      final int side = Screen.dp(16f), gap = Screen.dp(8f), chipHeight = Screen.dp(40f);
      title.layout(side, Screen.dp(16f), width - side, Screen.dp(16f) + title.getMeasuredHeight());
      int y = Screen.dp(16f) + title.getMeasuredHeight() + Screen.dp(12f);
      // Lines of chips, each centered
      int start = 0;
      while (start < chips.size()) {
        int end = start, lineWidth = 0;
        while (end < chips.size()) {
          int w = chips.get(end).getMeasuredWidth();
          if (lineWidth > 0 && lineWidth + gap + w > width - side * 2) {
            break;
          }
          lineWidth += (lineWidth > 0 ? gap : 0) + w;
          end++;
        }
        int x = (width - lineWidth) / 2;
        for (int i = start; i < end; i++) {
          android.widget.TextView chip = chips.get(i);
          int w = chip.getMeasuredWidth();
          int cx = Lang.rtl() ? width - x - w : x;
          chip.layout(cx, y, cx + w, y + chipHeight);
          x += w + gap;
        }
        y += chipHeight + gap;
        start = end;
      }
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
        view = post;
      } else if (viewType == TYPE_HEADER) {
        searchRow = new SearchRowView(parent.getContext());
        view = searchRow;
      } else if (viewType == TYPE_INTERESTS) {
        view = new InterestsCardView(parent.getContext());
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
        ((PostView) holder.itemView).setMessage(item, compact);
        bindLongPress((PostView) holder.itemView, item);
      } else if (holder.itemView instanceof InterestsCardView) {
        ((InterestsCardView) holder.itemView).load();
      } else if (holder.itemView instanceof SearchRowView) {
        ((SearchRowView) holder.itemView).update();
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
  protected View onCreateView (Context context) {
    View root = super.onCreateView(context);
    if (root instanceof android.widget.FrameLayout) {
      android.widget.FrameLayout frame = (android.widget.FrameLayout) root;
      pull = new PullView(context);
      frame.addView(pull, new android.widget.FrameLayout.LayoutParams(Screen.dp(40f), Screen.dp(40f), android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL));
      if (header == null) {
        header = new HeaderView(context);
      }
      savePill = new android.widget.TextView(context);
      savePill.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15f);
      savePill.setTypeface(Fonts.getRobotoMedium());
      savePill.setGravity(android.view.Gravity.CENTER);
      savePill.setSingleLine(true);
      savePill.setPadding(Screen.dp(24f), 0, Screen.dp(24f), 0);
      savePill.setVisibility(View.GONE);
      savePill.setElevation(Screen.dp(3f));
      savePill.setOnClickListener(v -> saveInterests());
      org.thunderdog.challegram.tool.Views.setClickable(savePill);
      android.widget.FrameLayout.LayoutParams pillParams = new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(48f), android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
      pillParams.bottomMargin = Screen.dp(104f); // over the floating navigation bar, as Telegram's sits over its tab bar
      frame.addView(savePill, pillParams);
      newPostsPill = new android.widget.TextView(context);
      newPostsPill.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14f);
      newPostsPill.setTypeface(Fonts.getRobotoMedium());
      newPostsPill.setGravity(android.view.Gravity.CENTER);
      newPostsPill.setSingleLine(true);
      newPostsPill.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
      newPostsPill.setVisibility(View.INVISIBLE);
      newPostsPill.setElevation(Screen.dp(3f));
      newPostsPill.setCompoundDrawablePadding(Screen.dp(5f));
      newPostsPill.setOnClickListener(v -> {
        newPostsCount = 0;
        updateNewPostsPill();
        scrollToTop();
      });
      org.thunderdog.challegram.tool.Views.setClickable(newPostsPill);
      android.widget.FrameLayout.LayoutParams newParams = new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(36f), android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
      newParams.topMargin = Screen.dp(12f); // hangs just under the app bar, as Telegram's under its search pill
      frame.addView(newPostsPill, newParams);
    }
    return root;
  }

  @Override
  protected void onCreateView (Context context, CustomRecyclerView recyclerView) {
    live.add(this);
    compact = org.thunderdog.challegram.unsorted.Settings.instance().pmc().getBoolean(KEY_COMPACT, true);
    if (header != null) {
      header.update(); // made for the app bar before the saved choice was read
    }
    recyclerView.addOnItemTouchListener(pinchListener);
    recyclerView.addOnItemTouchListener(pullListener);
    // The interests card swipes away sideways, like a notification
    new androidx.recyclerview.widget.ItemTouchHelper(new androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(0, androidx.recyclerview.widget.ItemTouchHelper.START | androidx.recyclerview.widget.ItemTouchHelper.END) {
      @Override
      public int getSwipeDirs (@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder holder) {
        return holder.itemView instanceof InterestsCardView ? super.getSwipeDirs(rv, holder) : 0;
      }

      @Override
      public boolean onMove (@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder from, @NonNull RecyclerView.ViewHolder to) {
        return false;
      }

      @Override
      public void onChildDraw (@NonNull Canvas c, @NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder holder, float dX, float dY, int actionState, boolean active) {
        super.onChildDraw(c, rv, holder, dX, dY, actionState, active);
        holder.itemView.setAlpha(1f - Math.min(1f, Math.abs(dX) / Math.max(1, holder.itemView.getWidth())));
      }

      @Override
      public void clearView (@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder holder) {
        super.clearView(rv, holder);
        holder.itemView.setAlpha(1f);
      }

      @Override
      public void onSwiped (@NonNull RecyclerView.ViewHolder holder, int direction) {
        holder.itemView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        dismissInterests();
      }
    }).attachToRecyclerView(recyclerView);
    recyclerView.setAdapter(adapter);
    recyclerView.setItemAnimator(null);
    recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override
      public void onScrolled (@NonNull RecyclerView rv, int dx, int dy) {
        trackReadPosition();
        if (newPostsCount > 0) {
          updateNewPostsPill();
        }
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
    if (header != null) {
      header.update();
    }
    loadMore();
  }

  // Colors: the bar, the search field, the chips and the rows take their colors when drawn or bound, so a theme or
  // Expressive palette change (Custom to Wallpaper and back) repaints them at once; a screen kept warm off the stack
  // catches up when it shows again.

  private int paintedThemeKey;

  private static int themeKey () {
    return Theme.getColor(ColorId.background) * 31 + controlFill() * 17 + (m3e() ? m3eColor(com.fahadali.xgram.appearance.XgramExpressive.SECONDARY_CONTAINER) : 0);
  }

  private void repaint () {
    paintedThemeKey = themeKey();
    if (header != null) {
      header.update();
    }
    if (pull != null) {
      pull.invalidate();
    }
    adapter.notifyDataSetChanged();
  }

  @Override
  public void onThemeColorsChanged (boolean areTemp, org.thunderdog.challegram.theme.ColorState state) {
    super.onThemeColorsChanged(areTemp, state);
    if (paintedThemeKey != themeKey()) {
      repaint();
    }
  }

  @Override
  public void onThemeChanged (org.thunderdog.challegram.theme.ThemeDelegate fromTheme, org.thunderdog.challegram.theme.ThemeDelegate toTheme) {
    super.onThemeChanged(fromTheme, toTheme);
    repaint();
  }

  @Override
  public void onFocus () {
    super.onFocus();
    maybeRefreshOnOpen();
    if (paintedThemeKey != themeKey()) {
      repaint();
    }
  }

  @Override
  protected int getRecyclerBackground () {
    // As the chat list's: Expressive design's cards on the app bar's layer, the classic list on the filling
    return m3e() ? ColorId.headerBackground : ColorId.filling;
  }

  /**
   * The app bar is the Feed's own row, as the chat list's is its folders and buttons: Interests, For you | Following
   * and compact/full in it, no title (and so no large title in Expressive design).
   */
  @Override
  public View getCustomHeaderCell () {
    if (header == null) {
      header = new HeaderView(context());
    }
    org.thunderdog.challegram.navigation.NavigationController navigation = navigationController();
    org.thunderdog.challegram.navigation.HeaderView bar = navigation != null ? navigation.getHeaderView() : context.navigation() != null ? context.navigation().getHeaderView() : null;
    FrameLayoutFix.LayoutParams params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, org.thunderdog.challegram.unsorted.Size.getHeaderPortraitSize(), android.view.Gravity.TOP);
    params.topMargin = bar != null ? bar.getCurrentHeaderOffset() : 0;
    // Opened as an ordinary screen (from the side menu, one pane) the app bar has its back arrow: the row starts after it
    params.setMarginStart(hasBackArrow() ? Screen.dp(56f) : 0);
    header.setLayoutParams(params);
    header.update(); // the ☰ follows where the screen is (tab, rail destination or ordinary screen)
    return header;
  }

  @Override
  public void destroy () {
    UI.removePendingRunnable(sendReadPosition);
    sendReadPosition.run(); // the last read place goes out before the screen does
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

  /**
   * One post, as a row of the list (no card): compact, the channel's small photo, name and age on one line, three lines
   * of text and the picture as a thumbnail at the end; full, the photo beside the post, the name in the channel's color
   * with views and age, the text (up to 20 lines) and the picture at full width. A line under each.
   */
  /**
   * A BaseView, as the chat list's rows: in compact mode its long press is Telegram X's chat preview (the peek with
   * actions under it) of the post's channel, at the post.
   */
  private static final class PostView extends org.thunderdog.challegram.widget.BaseView {
    private final AvatarReceiver avatar;
    private final ImageReceiver media;
    @Nullable Item item;
    @Nullable TdApi.Message message;
    private String title = "", age = "", views = "", duration = "";
    private String body = "";
    private int nameColor;
    private boolean hasMedia, isVideo, compact = true;
    private int mediaWidth, mediaHeight;
    @Nullable private ImageFile mediaFile;
    private StaticLayout bodyLayout;
    private int layoutWidth = -1;

    // An album in a full post: its pictures side by side, swiped sideways
    private final List<ImageReceiver> strip = new ArrayList<>();
    private final List<ImageFile> stripFiles = new ArrayList<>();
    private final List<String> stripDurations = new ArrayList<>();
    private int[] stripWidths = new int[0];
    private int[] stripSizes = new int[0];
    private int stripCount;
    private float stripScroll;
    private final android.widget.OverScroller scroller;
    @Nullable private android.view.VelocityTracker velocity;
    private float downX, downY, lastX;
    private boolean inStrip, dragging;
    private final int touchSlop;
    private int stripTop;

    private static final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), metaPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG), badgePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    PostView (Context context, Tdlib tdlib) {
      super(context, tdlib);
      setUseDefaultClickListener(true); // the press highlight
      this.avatar = new AvatarReceiver(this);
      this.media = new ImageReceiver(this, Screen.dp(10f));
      this.scroller = new android.widget.OverScroller(context);
      this.touchSlop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();
      setWillNotDraw(false);
      org.thunderdog.challegram.tool.Views.setClickable(this);
    }

    void attach () {
      avatar.attach();
      media.attach();
      for (ImageReceiver receiver : strip) {
        receiver.attach();
      }
    }

    void detach () {
      avatar.detach();
      media.detach();
      for (ImageReceiver receiver : strip) {
        receiver.detach();
      }
    }

    void destroy () {
      avatar.destroy();
      media.destroy();
      for (ImageReceiver receiver : strip) {
        receiver.destroy();
      }
    }

    private boolean hasStrip () {
      return !compact && stripCount > 1;
    }

    private static final float STRIP_HEIGHT = 240f, STRIP_GAP = 6f;

    private int stripContentWidth () {
      int total = 0;
      for (int i = 0; i < stripCount; i++) {
        total += stripWidths[i] + (i > 0 ? Screen.dp(STRIP_GAP) : 0);
      }
      return total;
    }

    private float maxStripScroll () {
      return Math.max(0, stripContentWidth() - (getWidth() - textLeft() - Screen.dp(SIDE)));
    }

    /** "5m", "3h", then Telegram X's short date ("yesterday", "Dec 12"). */
    private static String age (int date) {
      long seconds = Math.max(0, System.currentTimeMillis() / 1000L - date);
      if (seconds < 60) {
        return Lang.getString(R.string.XgramFeedAgeNow);
      }
      if (seconds < 3600) {
        return Lang.getString(R.string.XgramFeedAgeMinutes, seconds / 60);
      }
      if (seconds < 86400) {
        return Lang.getString(R.string.XgramFeedAgeHours, seconds / 3600);
      }
      return Lang.getRelativeTimestampShort(date, TimeUnit.SECONDS);
    }

    void setMessage (Item item, boolean compact) {
      this.item = item;
      this.compact = compact;
      final TdApi.Message message = item.message;
      this.message = message;
      TdApi.Chat chat = tdlib.chat(message.chatId);
      title = chat != null ? chat.title : tdlib.chatTitle(message.chatId);
      nameColor = tdlib.chatAccentColor(message.chatId).getNameColor();
      age = age(message.date);
      int viewCount = message.interactionInfo != null ? message.interactionInfo.viewCount : 0;
      views = viewCount > 0 ? org.thunderdog.challegram.tool.Strings.buildCounter(viewCount) : "";
      String text = TD.getTextFromMessageSpoilerless(message);
      if (TextUtils.isEmpty(text)) {
        ContentPreview preview = ContentPreview.getChatListPreview(tdlib, message.chatId, message, true);
        text = preview != null ? preview.buildText(false) : "";
      }
      body = text != null ? text.trim() : "";
      if (compact) {
        body = body.replaceAll("\\s*\\n+\\s*", "  ");
      }
      avatar.requestChat(tdlib, message.chatId, AvatarReceiver.Options.NONE);
      int[] size = new int[2];
      // An album: every part's picture (the strip of a full post); the first one is the thumbnail
      stripFiles.clear();
      stripDurations.clear();
      ArrayList<Integer> sizes = new ArrayList<>();
      TdApi.Message first = null;
      for (TdApi.Message part : item.album) {
        int[] partSize = new int[2];
        ImageFile file = mediaOf(tdlib, part.content, partSize);
        if (file != null) {
          if (first == null) {
            first = part;
          }
          file.setScaleType(ImageFile.CENTER_CROP);
          file.setSize(Screen.dp(STRIP_HEIGHT));
          stripFiles.add(file);
          stripDurations.add(part.content.getConstructor() == TdApi.MessageVideo.CONSTRUCTOR ? org.thunderdog.challegram.tool.Strings.buildDuration(((TdApi.MessageVideo) part.content).video.duration) : "");
          sizes.add(partSize[0]);
          sizes.add(partSize[1]);
        }
      }
      stripCount = stripFiles.size();
      stripSizes = new int[sizes.size()];
      for (int i = 0; i < stripSizes.length; i++) {
        stripSizes[i] = sizes.get(i);
      }
      stripWidths = new int[stripCount];
      for (int i = 0; i < stripCount; i++) {
        int w = stripSizes[i * 2], h = stripSizes[i * 2 + 1];
        float ratio = w > 0 && h > 0 ? (float) w / h : .75f;
        stripWidths[i] = Math.max(Screen.dp(140f), Math.min(Screen.dp(300f), Math.round(Screen.dp(STRIP_HEIGHT) * ratio)));
      }
      while (strip.size() < stripCount) {
        ImageReceiver receiver = new ImageReceiver(this, Screen.dp(12f));
        if (isAttachedToWindow()) {
          receiver.attach();
        }
        strip.add(receiver);
      }
      for (int i = 0; i < strip.size(); i++) {
        strip.get(i).requestFile(hasStrip() && i < stripCount ? stripFiles.get(i) : null);
      }
      stripScroll = 0;
      scroller.forceFinished(true);
      TdApi.Message pictured = first != null ? first : message;
      mediaFile = mediaOf(tdlib, pictured.content, size);
      hasMedia = mediaFile != null;
      isVideo = pictured.content.getConstructor() == TdApi.MessageVideo.CONSTRUCTOR;
      duration = isVideo ? org.thunderdog.challegram.tool.Strings.buildDuration(((TdApi.MessageVideo) pictured.content).video.duration) : "";
      mediaWidth = size[0];
      mediaHeight = size[1];
      if (mediaFile != null) {
        mediaFile.setScaleType(ImageFile.CENTER_CROP);
        mediaFile.setSize(Screen.dp(compact ? 160f : 420f));
      }
      media.setRadius(Screen.dp(compact ? 10f : 14f));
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

    private static final float SIDE = 16f, VERTICAL = 12f, THUMB = 76f, SMALL_AVATAR = 20f, AVATAR = 40f, GAP = 12f;

    /** Where the text starts and how wide it is, for this width. */
    private int textLeft () {
      return compact ? Screen.dp(SIDE) : Screen.dp(SIDE) + Screen.dp(AVATAR) + Screen.dp(GAP);
    }

    private int textWidth (int width) {
      int right = width - Screen.dp(SIDE);
      if (compact && hasMedia) {
        right -= Screen.dp(THUMB) + Screen.dp(GAP);
      }
      return Math.max(1, right - textLeft());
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
      bodyPaint.setTextSize(Screen.dp(compact ? 15f : 16f));
      badgePaint.setTypeface(Fonts.getRobotoMedium());
      badgePaint.setTextSize(Screen.dp(11f));
      if (TextUtils.isEmpty(body)) {
        bodyLayout = null;
      } else {
        bodyLayout = StaticLayout.Builder.obtain(body, 0, body.length(), bodyPaint, textWidth(width))
          .setAlignment(Layout.Alignment.ALIGN_NORMAL)
          .setLineSpacing(Screen.dp(compact ? 1f : 2f), 1f)
          .setMaxLines(compact ? 3 : 20)
          .setEllipsize(TextUtils.TruncateAt.END)
          .build();
      }
    }

    private int mediaDrawHeight (int width) {
      if (!hasMedia) {
        return 0;
      }
      int w = textWidth(width);
      float ratio = mediaWidth > 0 && mediaHeight > 0 ? (float) mediaHeight / mediaWidth : .75f;
      return Math.max(Screen.dp(120f), Math.min(Screen.dp(420f), Math.round(w * ratio)));
    }

    /** Height of the name line; the text starts under it. */
    private static int nameLine () {
      return Screen.dp(24f);
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      int width = MeasureSpec.getSize(widthMeasureSpec);
      prepare(width);
      int height;
      if (compact) {
        int text = nameLine() + (bodyLayout != null ? Screen.dp(2f) + bodyLayout.getHeight() : 0);
        height = Screen.dp(VERTICAL) * 2 + Math.max(text, hasMedia ? Screen.dp(THUMB) : 0);
      } else {
        int content = nameLine();
        if (bodyLayout != null) {
          content += Screen.dp(2f) + bodyLayout.getHeight();
        }
        if (hasStrip()) {
          content += Screen.dp(10f) + Screen.dp(STRIP_HEIGHT);
        } else if (hasMedia) {
          content += Screen.dp(10f) + mediaDrawHeight(width);
        }
        height = Screen.dp(VERTICAL) * 2 + Math.max(content, Screen.dp(AVATAR));
      }
      setMeasuredDimension(width, height + cardGap());
    }

    private int x (int left, int w) {
      // Mirrors a box for right-to-left text
      return Lang.rtl() ? getWidth() - left - w : left;
    }

    /** Expressive design: each post is a card of the chat list's (its color and corners), this much apart. */
    private static int cardGap () {
      return com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? Screen.dp(8f) : 0;
    }

    /** Where the post's own area starts (under half the gap between cards). */
    private static int cardTop () {
      return cardGap() / 2;
    }

    @Override
    protected void onDraw (Canvas c) {
      final int width = getWidth();
      prepare(width);
      final boolean m3e = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
      final int cardTop = cardTop(), cardBottom = getHeight() - (cardGap() - cardTop);
      if (m3e) {
        rect.set(0, cardTop, width, cardBottom);
        float radius = Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.CORNER_XL);
        c.drawRoundRect(rect, radius, radius, Paints.fillingPaint(Theme.fillingColor()));
        if (isPressed()) {
          c.drawRoundRect(rect, radius, radius, Paints.fillingPaint(androidx.core.graphics.ColorUtils.setAlphaComponent(Theme.getColor(ColorId.text), 0x10)));
        }
      } else if (isPressed()) {
        c.drawRect(0, 0, width, getHeight(), Paints.fillingPaint(androidx.core.graphics.ColorUtils.setAlphaComponent(Theme.getColor(ColorId.text), 0x10)));
      }
      c.save();
      c.translate(0, cardTop);
      final int side = Screen.dp(SIDE), top = Screen.dp(VERTICAL);
      final int textLeft = textLeft(), textWidth = textWidth(width);
      final int textColor = Theme.getColor(ColorId.text), lightColor = Theme.getColor(ColorId.textLight);
      metaPaint.setColor(lightColor);

      // Name line
      int nameLeft = textLeft;
      if (compact) {
        int small = Screen.dp(SMALL_AVATAR);
        int ax = x(side, small);
        avatar.setBounds(ax, top + (nameLine() - small) / 2, ax + small, top + (nameLine() - small) / 2 + small);
        avatar.draw(c);
        nameLeft = side + small + Screen.dp(8f);
      } else {
        int size = Screen.dp(AVATAR);
        int ax = x(side, size);
        avatar.setBounds(ax, top, ax + size, top + size);
        avatar.draw(c);
      }
      final int nameRight = textLeft + textWidth;
      final float baseline = top + Screen.dp(17f);
      // Full posts: views and age at the end of the line; compact: the age right after the name
      String meta = compact ? age : (TextUtils.isEmpty(views) ? age : views + "   " + age);
      float metaWidth = metaPaint.measureText(meta);
      float eye = !compact && !TextUtils.isEmpty(views) ? Screen.dp(18f) : 0;
      titlePaint.setColor(compact ? textColor : nameColor);
      float nameMax = Math.max(0, nameRight - nameLeft - metaWidth - eye - Screen.dp(8f));
      CharSequence name = TextUtils.ellipsize(title, titlePaint, nameMax, TextUtils.TruncateAt.END);
      float nameWidth = titlePaint.measureText(name, 0, name.length());
      c.drawText(name, 0, name.length(), x(nameLeft, Math.round(nameWidth)), baseline, titlePaint);
      if (compact) {
        int ageLeft = nameLeft + Math.round(nameWidth) + Screen.dp(6f);
        c.drawText(meta, x(ageLeft, Math.round(metaWidth)), baseline, metaPaint);
      } else {
        int metaLeft = nameRight - Math.round(metaWidth);
        c.drawText(meta, x(metaLeft, Math.round(metaWidth)), baseline, metaPaint);
        if (eye > 0) {
          android.graphics.drawable.Drawable icon = Drawables.get(getResources(), com.fahadali.xgram.appearance.XgramIconPack.map(R.drawable.baseline_visibility_14));
          if (icon != null) {
            int iconLeft = metaLeft - Screen.dp(17f);
            Drawables.draw(c, icon, x(iconLeft, Screen.dp(14f)), baseline - Screen.dp(11.5f), Paints.getPorterDuffPaint(lightColor));
          }
        }
      }

      // Text
      int y = top + nameLine();
      if (bodyLayout != null) {
        y += Screen.dp(2f);
        bodyPaint.setColor(compact ? androidx.core.graphics.ColorUtils.setAlphaComponent(textColor, 0xc8) : textColor);
        c.save();
        c.translate(x(textLeft, textWidth), y);
        bodyLayout.draw(c);
        c.restore();
        y += bodyLayout.getHeight();
      }

      // Picture
      if (hasStrip()) {
        stripTop = y + Screen.dp(10f); // drawn under the card's offset, see stripTouchTop
        final int h = Screen.dp(STRIP_HEIGHT);
        c.save();
        c.clipRect(0, stripTop, width, stripTop + h);
        float offset = textLeft - stripScroll;
        for (int i = 0; i < stripCount; i++) {
          int w = stripWidths[i];
          int left = Math.round(offset);
          if (left + w > 0 && left < width) {
            int tx = x(left, w);
            ImageReceiver receiver = strip.get(i);
            receiver.setBounds(tx, stripTop, tx + w, stripTop + h);
            if (receiver.needPlaceholder()) {
              rect.set(tx, stripTop, tx + w, stripTop + h);
              c.drawRoundRect(rect, Screen.dp(12f), Screen.dp(12f), Paints.fillingPaint(Theme.getColor(ColorId.placeholder)));
            }
            receiver.draw(c);
            String length = stripDurations.get(i);
            if (!TextUtils.isEmpty(length)) {
              badgePaint.setColor(0xffffffff);
              float bw = badgePaint.measureText(length) + Screen.dp(10f), bh = Screen.dp(18f);
              rect.set(tx + w - Screen.dp(6f) - bw, stripTop + h - Screen.dp(6f) - bh, tx + w - Screen.dp(6f), stripTop + h - Screen.dp(6f));
              c.drawRoundRect(rect, bh / 2f, bh / 2f, Paints.fillingPaint(0x8c000000));
              c.drawText(length, rect.left + Screen.dp(5f), rect.bottom - Screen.dp(5f), badgePaint);
            }
          }
          offset += w + Screen.dp(STRIP_GAP);
        }
        c.restore();
      } else if (hasMedia) {
        int mx, my, mw, mh;
        if (compact) {
          mw = mh = Screen.dp(THUMB);
          mx = x(width - side - mw, mw);
          my = top;
        } else {
          mw = textWidth;
          mh = mediaDrawHeight(width);
          mx = x(textLeft, mw);
          my = y + Screen.dp(10f);
        }
        media.setBounds(mx, my, mx + mw, my + mh);
        if (media.needPlaceholder()) {
          rect.set(mx, my, mx + mw, my + mh);
          float r = Screen.dp(compact ? 10f : 14f);
          c.drawRoundRect(rect, r, r, Paints.fillingPaint(Theme.getColor(ColorId.placeholder)));
        }
        media.draw(c);
        if (isVideo && !compact) {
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
        if (compact && stripCount > 1) {
          // An album: how many pictures, at the thumbnail's top end
          String count = "1/" + stripCount;
          badgePaint.setColor(0xffffffff);
          float bw = badgePaint.measureText(count) + Screen.dp(10f), bh = Screen.dp(18f);
          rect.set(mx + mw - Screen.dp(4f) - bw, my + Screen.dp(4f), mx + mw - Screen.dp(4f), my + Screen.dp(4f) + bh);
          c.drawRoundRect(rect, bh / 2f, bh / 2f, Paints.fillingPaint(0x8c000000));
          c.drawText(count, rect.left + Screen.dp(5f), rect.bottom - Screen.dp(5f), badgePaint);
        }
        if (!TextUtils.isEmpty(duration)) {
          badgePaint.setColor(0xffffffff);
          float bw = badgePaint.measureText(duration) + Screen.dp(10f), bh = Screen.dp(18f);
          float inset = Screen.dp(compact ? 4f : 8f);
          rect.set(mx + mw - inset - bw, my + mh - inset - bh, mx + mw - inset, my + mh - inset);
          c.drawRoundRect(rect, bh / 2f, bh / 2f, Paints.fillingPaint(0x8c000000));
          c.drawText(duration, rect.left + Screen.dp(5f), rect.bottom - Screen.dp(5f), badgePaint);
        }
      }

      c.restore();
      // Classic: the line under the post, from where the text starts (cards need none)
      if (!m3e) {
        int lineLeft = compact ? side : textLeft;
        int lx = x(lineLeft, width - lineLeft);
        c.drawRect(lx, getHeight() - Math.max(1, Screen.dp(.5f)), lx + width - lineLeft, getHeight(), Paints.fillingPaint(Theme.getColor(ColorId.separator)));
      }
    }

    @Override
    public void computeScroll () {
      if (scroller.computeScrollOffset()) {
        stripScroll = scroller.getCurrX();
        postInvalidateOnAnimation();
      }
    }

    /** Sideways drags on an album strip scroll it (and fling); anything else is a tap or a long press on the post. */
    private boolean onStripTouch (MotionEvent event) {
      switch (event.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          downX = lastX = event.getX();
          downY = event.getY();
          dragging = false;
          // Only a strip that can scroll takes sideways swipes; otherwise they go to the tabs, as Telegram's
          inStrip = hasStrip() && maxStripScroll() > 0 && downY >= stripTop + cardTop() && downY <= stripTop + cardTop() + Screen.dp(STRIP_HEIGHT);
          if (inStrip) {
            scroller.forceFinished(true);
            if (velocity != null) {
              velocity.recycle();
            }
            velocity = android.view.VelocityTracker.obtain();
            velocity.addMovement(event);
          }
          return false;
        case MotionEvent.ACTION_MOVE:
          if (!inStrip) {
            return false;
          }
          if (velocity != null) {
            velocity.addMovement(event);
          }
          if (!dragging && Math.abs(event.getX() - downX) > touchSlop && Math.abs(event.getX() - downX) > Math.abs(event.getY() - downY)) {
            dragging = true;
            lastX = event.getX();
            if (getParent() != null) {
              getParent().requestDisallowInterceptTouchEvent(true);
            }
            cancelLongPress();
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.onTouchEvent(cancel);
            cancel.recycle();
          }
          if (dragging) {
            float dx = event.getX() - lastX;
            lastX = event.getX();
            stripScroll = Math.max(0, Math.min(maxStripScroll(), stripScroll - (Lang.rtl() ? -dx : dx)));
            invalidate();
            return true;
          }
          return false;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          boolean was = dragging;
          dragging = false;
          inStrip = false;
          if (was && velocity != null) {
            velocity.addMovement(event);
            velocity.computeCurrentVelocity(1000);
            float vx = velocity.getXVelocity() * (Lang.rtl() ? -1 : 1);
            scroller.fling(Math.round(stripScroll), 0, Math.round(-vx), 0, 0, Math.round(maxStripScroll()), 0, 0);
            postInvalidateOnAnimation();
          }
          if (velocity != null) {
            velocity.recycle();
            velocity = null;
          }
          return was;
      }
      return false;
    }

    @Override
    public boolean onTouchEvent (MotionEvent event) {
      if (onStripTouch(event)) {
        return true;
      }
      boolean result = super.onTouchEvent(event);
      if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
        invalidate();
      }
      return result;
    }
  }
}
