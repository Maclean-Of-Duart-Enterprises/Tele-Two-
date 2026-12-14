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
 * Feed (exteraless' local channel feed): the newest posts of every channel in the chat list, merged into one timeline,
 * newest first. Each channel is read from its own history only as far as the timeline needs it (a k-way merge), so a
 * channel that posted last month costs nothing until the feed is scrolled that far. A tap opens the post in its channel.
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

  // Sources: one per channel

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
  private final List<TdApi.Message> posts = new ArrayList<>();
  private boolean sourcesReady, pumping, finished;
  private int wanted;

  private static final int PAGE = 20, FETCH = 20;

  private void loadSources () {
    final List<TdApi.Chat> found = new ArrayList<>();
    tdlib.getAllChats(new TdApi.ChatListMain(), chat -> {
      synchronized (found) {
        found.add(chat);
      }
    }, done -> UI.post(() -> {
      if (isDestroyed()) {
        return;
      }
      synchronized (found) {
        for (TdApi.Chat chat : found) {
          if (tdlib.isChannel(chat.id) && chat.lastMessage != null) {
            sources.add(new Source(chat.id, chat.lastMessage.date));
          }
        }
      }
      sourcesReady = true;
      loadMore();
    }), false);
  }

  private void loadMore () {
    if (!sourcesReady || finished) {
      return;
    }
    wanted = posts.size() + PAGE;
    pump();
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
        if (isPost(message)) {
          posts.add(message);
        }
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
    for (Source source : need) {
      if (source.loading) {
        continue;
      }
      source.loading = true;
      pendingFetches++;
      final Source s = source;
      tdlib.send(new TdApi.GetChatHistory(s.chatId, s.nextFromId, 0, FETCH, false), (result, error) -> UI.post(() -> {
        s.loading = false;
        pendingFetches--;
        if (isDestroyed()) {
          return;
        }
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

  // List

  private static final int TYPE_POST = 0, TYPE_FOOTER = 1;

  private final RecyclerView.Adapter<RecyclerView.ViewHolder> adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
      View view;
      if (viewType == TYPE_POST) {
        PostView post = new PostView(parent.getContext(), tdlib);
        post.setOnClickListener(v -> {
          TdApi.Message message = ((PostView) v).message;
          if (message != null) {
            tdlib.ui().openMessage(XgramFeedController.this, message, null);
          }
        });
        view = post;
      } else {
        FooterView footer = new FooterView(parent.getContext());
        view = footer;
      }
      view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
      return new RecyclerView.ViewHolder(view) { };
    }

    @Override
    public void onBindViewHolder (@NonNull RecyclerView.ViewHolder holder, int position) {
      if (holder.itemView instanceof PostView) {
        ((PostView) holder.itemView).setMessage(posts.get(position));
      } else if (holder.itemView instanceof FooterView) {
        ((FooterView) holder.itemView).setText(!sourcesReady || !finished ? Lang.getString(R.string.LoadingMessages) :
          posts.isEmpty() ? Lang.getString(R.string.XgramFeedEmpty) : Lang.getString(R.string.XgramFeedEnd));
      }
    }

    @Override
    public int getItemViewType (int position) {
      return position < posts.size() ? TYPE_POST : TYPE_FOOTER;
    }

    @Override
    public int getItemCount () {
      return posts.size() + 1;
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
    recyclerView.setAdapter(adapter);
    recyclerView.setItemAnimator(null);
    recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override
      public void onScrolled (@NonNull RecyclerView rv, int dx, int dy) {
        RecyclerView.LayoutManager manager = rv.getLayoutManager();
        if (manager instanceof LinearLayoutManager && !finished && !pumping && pendingFetches == 0) {
          int last = ((LinearLayoutManager) manager).findLastVisibleItemPosition();
          if (last >= posts.size() - 5) {
            loadMore();
          }
        }
      }
    });
    loadSources();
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

    void setMessage (TdApi.Message message) {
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
