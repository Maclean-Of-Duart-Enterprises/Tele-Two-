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

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import com.fahadali.xgram.XgramSettings;
import com.fahadali.xgram.appearance.XgramExpressive;
import com.fahadali.xgram.appearance.XgramM3MediaChrome;
import com.fahadali.xgram.chats.XgramStories;
import com.fahadali.xgram.ghost.XgramGhost;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.MediaWrapper;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.loader.DoubleImageReceiver;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageFileLocal;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.player.TGPlayerController;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibDataSource;
import org.thunderdog.challegram.telegram.TdlibFilesManager;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.widget.AvatarView;
import org.thunderdog.challegram.widget.EmojiTextView;
import org.thunderdog.challegram.widget.PopupLayout;

import java.util.concurrent.TimeUnit;

import me.vkryl.android.animator.FactorAnimator;

/**
 * XGram: the story viewer, as in official Telegram: full screen on black, a bar per story of the chat at the top (the
 * current one filling: photos for 6 seconds, videos as they play), the chat's photo, name and the story's time under
 * them, ✕ and ⋮. A tap on the left goes back, anywhere else forward; holding pauses; a sideways swipe goes to the
 * previous or next chat with stories (the order of the stories row), a swipe down closes. At the bottom the caption,
 * and Reply privately… with ❤ for someone else's story, or who saw it for your own.
 * <p>
 * Each story is marked as seen once it's on screen (OpenStory, CloseStory when it leaves), unless ghost mode hides
 * views or you chose to look without being seen (Ghost mode › Ask before viewing stories).
 * <p>
 * Shown like Telegram X's own full-screen viewers (the media viewer, view-once media): a popup over the activity, so
 * back closes it and nothing in the navigation stack changes.
 */
public final class XgramStoryViewer extends ViewController<Void> implements PopupLayout.AnimatedPopupProvider, PopupLayout.TouchSectionProvider {

  private static final long PHOTO_DURATION_MS = 6000L;
  private static final long HOLD_DELAY_MS = 200L;
  private static final int CAPTION_LINES = 3;

  /** Opens the viewer at {@code chatId}'s stories ({@code stories}, already loaded); {@code order} is every chat to swipe through (null: only this one). */
  public static void open (ViewController<?> c, @Nullable long[] order, long chatId, @Nullable TdApi.ChatActiveStories active, @NonNull TdApi.Story[] stories) {
    if (stories.length == 0) {
      UI.showToast(R.string.XgramStoriesNone, Toast.LENGTH_SHORT);
      return;
    }
    long[] ids = order;
    int start = -1;
    if (ids != null) {
      for (int i = 0; i < ids.length; i++) {
        if (ids[i] == chatId) {
          start = i;
          break;
        }
      }
    }
    if (start == -1) {
      ids = new long[] {chatId};
      start = 0;
    }
    final Entry[] entries = new Entry[ids.length];
    for (int i = 0; i < ids.length; i++) {
      entries[i] = new Entry(ids[i]);
    }
    entries[start].active = active;
    entries[start].stories = stories;
    final XgramStoryViewer viewer = new XgramStoryViewer(c.context(), c.tdlib(), c, entries, start);
    viewer.show();
  }

  /** One chat with stories: loaded when the viewer gets to it. */
  private static final class Entry {
    final long chatId;
    @Nullable TdApi.ChatActiveStories active;
    @Nullable TdApi.Story[] stories;
    boolean loading;
    int index = -1;

    Entry (long chatId) {
      this.chatId = chatId;
    }
  }

  private final ViewController<?> opener;
  private final Entry[] entries;
  private int chatIndex;
  private int lastDirection = 1;

  private XgramStoryViewer (Context context, Tdlib tdlib, ViewController<?> opener, Entry[] entries, int startIndex) {
    super(context, tdlib);
    this.opener = opener;
    this.entries = entries;
    this.chatIndex = startIndex;
  }

  @Override
  public int getId () {
    return 0;
  }

  // Views

  private PopupLayout popupView;
  private RootView rootView;
  private FrameLayout pageView;
  private MediaView mediaView;
  private VideoFrame videoFrame;
  private TextureView textureView;
  private TextView unsupportedView;
  private LinearLayout headerBox, bottomBox, actionsRow;
  private BarsView barsView;
  private AvatarView avatarView;
  private TextView nameView, timeView, replyView, viewsView;
  private EmojiTextView captionView;
  private ImageView heartView;

  private static boolean xgram () {
    return XgramExpressive.isEnabled();
  }

  private static int white (float alpha) {
    return XgramM3MediaChrome.white(alpha);
  }

  @Override
  protected View onCreateView (Context context) {
    popupView = new PopupLayout(context);
    popupView.setOverlayStatusBar(true);
    popupView.setTouchProvider(this);
    popupView.setNeedRootInsets();
    popupView.init(true);
    popupView.setIgnoreAllInsets(true);
    popupView.setBoundController(this);
    popupView.setDisableCancelOnTouchDown(true);
    popupView.setActivityListener(new BaseActivity.ActivityListener() {
      @Override
      public void onActivityPause () {
        activityPaused = true;
        syncPlayer();
      }

      @Override
      public void onActivityResume () {
        activityPaused = false;
        lastTickTime = 0;
        syncPlayer();
      }

      @Override
      public void onActivityDestroy () { }

      @Override
      public void onActivityPermissionResult (int code, boolean granted) { }
    });

    rootView = new RootView(context);
    rootView.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    pageView = new FrameLayout(context);
    rootView.addView(pageView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    mediaView = new MediaView(context);
    pageView.addView(mediaView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    videoFrame = new VideoFrame(context);
    textureView = new TextureView(context);
    textureView.setAlpha(0f);
    videoFrame.addView(textureView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    pageView.addView(videoFrame, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    unsupportedView = new TextView(context);
    unsupportedView.setText(Lang.getString(R.string.XgramStoryUnsupported));
    unsupportedView.setTextColor(white(.8f));
    unsupportedView.setGravity(Gravity.CENTER);
    unsupportedView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f);
    unsupportedView.setPadding(Screen.dp(32f), 0, Screen.dp(32f), 0);
    unsupportedView.setVisibility(View.GONE);
    pageView.addView(unsupportedView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

    // Top: the bars, then the chat and the buttons, over a shade
    headerBox = new LinearLayout(context);
    headerBox.setOrientation(LinearLayout.VERTICAL);
    headerBox.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x73000000, 0x00000000}));
    pageView.addView(headerBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

    barsView = new BarsView(context);
    headerBox.addView(barsView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(6f)));

    final LinearLayout headerRow = new LinearLayout(context);
    headerRow.setOrientation(LinearLayout.HORIZONTAL);
    headerRow.setGravity(Gravity.CENTER_VERTICAL);
    headerRow.setPadding(Screen.dp(12f), 0, Screen.dp(4f), Screen.dp(8f));
    headerBox.addView(headerRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(56f)));

    final LinearLayout chatBox = new LinearLayout(context);
    chatBox.setOrientation(LinearLayout.HORIZONTAL);
    chatBox.setGravity(Gravity.CENTER_VERTICAL);
    chatBox.setOnClickListener(v -> openCurrentChat());
    headerRow.addView(chatBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

    avatarView = new AvatarView(context);
    chatBox.addView(avatarView, new LinearLayout.LayoutParams(Screen.dp(36f), Screen.dp(36f)));

    final LinearLayout namesBox = new LinearLayout(context);
    namesBox.setOrientation(LinearLayout.VERTICAL);
    final LinearLayout.LayoutParams namesParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    namesParams.leftMargin = Screen.dp(10f);
    chatBox.addView(namesBox, namesParams);

    nameView = new TextView(context);
    nameView.setSingleLine(true);
    nameView.setEllipsize(TextUtils.TruncateAt.END);
    nameView.setTextColor(0xffffffff);
    nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, xgram() ? XgramExpressive.textSizeSp(XgramExpressive.TS_TITLE_S) : 15f);
    nameView.setTypeface(xgram() ? XgramExpressive.typeface(XgramExpressive.TS_TITLE_S, true) : Fonts.getRobotoMedium());
    namesBox.addView(nameView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    timeView = new TextView(context);
    timeView.setSingleLine(true);
    timeView.setEllipsize(TextUtils.TruncateAt.END);
    timeView.setTextColor(white(.7f));
    timeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, xgram() ? XgramExpressive.textSizeSp(XgramExpressive.TS_BODY_S) : 13f);
    timeView.setTypeface(xgram() ? XgramExpressive.typeface(XgramExpressive.TS_BODY_S, false) : Fonts.getRobotoRegular());
    namesBox.addView(timeView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    final ImageView moreButton = newIconButton(context, R.drawable.baseline_more_vert_24, R.string.XgramStoryMore);
    moreButton.setOnClickListener(v -> showMenu());
    headerRow.addView(moreButton, new LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f)));

    final ImageView closeButton = newIconButton(context, R.drawable.baseline_close_24, R.string.XgramStoryClose);
    closeButton.setOnClickListener(v -> close());
    headerRow.addView(closeButton, new LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f)));

    // Bottom: the caption, then Reply privately… and ❤ (someone else's) or who saw it (yours), over a shade
    bottomBox = new LinearLayout(context);
    bottomBox.setOrientation(LinearLayout.VERTICAL);
    bottomBox.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0x8c000000, 0x00000000}));
    pageView.addView(bottomBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

    captionView = new EmojiTextView(context);
    captionView.setTextColor(0xffffffff);
    captionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, xgram() ? XgramExpressive.textSizeSp(XgramExpressive.TS_BODY_L) : 15f);
    captionView.setTypeface(xgram() ? XgramExpressive.typeface(XgramExpressive.TS_BODY_L, false) : Fonts.getRobotoRegular());
    captionView.setMaxLines(CAPTION_LINES);
    captionView.setEllipsize(TextUtils.TruncateAt.END);
    captionView.setPadding(Screen.dp(16f), Screen.dp(24f), Screen.dp(16f), Screen.dp(8f));
    captionView.setOnClickListener(v -> toggleCaption());
    bottomBox.addView(captionView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    actionsRow = new LinearLayout(context);
    actionsRow.setOrientation(LinearLayout.HORIZONTAL);
    actionsRow.setGravity(Gravity.CENTER_VERTICAL);
    actionsRow.setPadding(Screen.dp(12f), Screen.dp(4f), Screen.dp(8f), Screen.dp(4f));
    bottomBox.addView(actionsRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    replyView = new TextView(context);
    replyView.setText(Lang.getString(R.string.XgramStoryReplyPrivately));
    replyView.setSingleLine(true);
    replyView.setEllipsize(TextUtils.TruncateAt.END);
    replyView.setGravity(Gravity.CENTER_VERTICAL);
    replyView.setTextColor(white(.7f));
    replyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, xgram() ? XgramExpressive.textSizeSp(XgramExpressive.TS_BODY_L) : 15f);
    replyView.setTypeface(xgram() ? XgramExpressive.typeface(XgramExpressive.TS_BODY_L, false) : Fonts.getRobotoRegular());
    replyView.setPadding(Screen.dp(18f), 0, Screen.dp(18f), 0);
    replyView.setBackground(newPill());
    replyView.setOnClickListener(v -> reply());
    actionsRow.addView(replyView, new LinearLayout.LayoutParams(0, Screen.dp(48f), 1f));

    heartView = newIconButton(context, R.drawable.baseline_favorite_24, R.string.XgramStoryReact);
    heartView.setOnClickListener(v -> toggleReaction());
    final LinearLayout.LayoutParams heartParams = new LinearLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f));
    heartParams.leftMargin = Screen.dp(8f);
    actionsRow.addView(heartView, heartParams);

    viewsView = new TextView(context);
    viewsView.setSingleLine(true);
    viewsView.setGravity(Gravity.CENTER_VERTICAL);
    viewsView.setTextColor(0xffffffff);
    viewsView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, xgram() ? XgramExpressive.textSizeSp(XgramExpressive.TS_LABEL_L) : 14f);
    viewsView.setTypeface(xgram() ? XgramExpressive.typeface(XgramExpressive.TS_LABEL_L, false) : Fonts.getRobotoMedium());
    viewsView.setPadding(Screen.dp(14f), 0, Screen.dp(18f), 0);
    viewsView.setCompoundDrawablePadding(Screen.dp(8f));
    final android.graphics.drawable.Drawable eye = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.baseline_visibility_24);
    if (eye != null) {
      final android.graphics.drawable.Drawable tinted = eye.mutate();
      tinted.setColorFilter(new android.graphics.PorterDuffColorFilter(0xffffffff, android.graphics.PorterDuff.Mode.SRC_IN));
      viewsView.setCompoundDrawablesWithIntrinsicBounds(tinted, null, null, null);
    }
    viewsView.setBackground(newPill());
    viewsView.setOnClickListener(v -> showViewers());
    actionsRow.addView(viewsView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(40f)));

    return rootView;
  }

  private static ImageView newIconButton (Context context, int icon, int description) {
    final ImageView view = new ImageView(context);
    view.setScaleType(ImageView.ScaleType.CENTER);
    view.setImageResource(icon);
    view.setColorFilter(0xffffffff);
    view.setContentDescription(Lang.getString(description));
    if (xgram()) {
      XgramM3MediaChrome.iconButton(view);
    } else {
      RippleSupport.setTransparentWhiteSelector(view);
    }
    return view;
  }

  private static GradientDrawable newPill () {
    final GradientDrawable pill = new GradientDrawable();
    pill.setCornerRadius(Screen.dp(24f));
    if (xgram()) {
      pill.setColor(white(.16f)); // M3E: a filled, fully rounded field on media
    } else {
      pill.setColor(0x00000000);
      pill.setStroke(Math.max(1, Screen.dp(1f)), white(.45f));
    }
    return pill;
  }

  // Showing and hiding

  private boolean shown, closing, activityPaused;
  private @Nullable ValueAnimator revealAnimator;
  private float revealFactor;
  private float backgroundAlpha = 1f; // the swipe down fades it

  private void show () {
    getValue();
    popupView.showAnimatedPopupView(rootView, this);
  }

  /** Closes the viewer (animated). */
  public void close () {
    if (!closing && popupView != null) {
      closing = true;
      syncPlayer();
      popupView.hideWindow(true);
    }
  }

  @Override
  public void prepareShowAnimation () {
    setRevealFactor(0f);
    setChat(chatIndex, 1);
  }

  @Override
  public void launchShowAnimation (PopupLayout popup) {
    context().xgramSetLightStatusBarOverride(Boolean.FALSE); // white status bar icons over the black
    final ValueAnimator animator = ValueAnimator.ofFloat(revealFactor, 1f);
    animator.setDuration(220L);
    animator.setInterpolator(new DecelerateInterpolator(1.5f));
    animator.addUpdateListener(a -> setRevealFactor((float) a.getAnimatedValue()));
    animator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        if (revealAnimator != animation) {
          return;
        }
        revealAnimator = null;
        if (!closing && !isDestroyed()) {
          shown = true;
          lastTickTime = 0;
          popupView.onCustomShowComplete();
          syncPlayer();
        }
      }
    });
    revealAnimator = animator;
    animator.start();
    scheduleTick();
  }

  @Override
  public boolean launchHideAnimation (PopupLayout popup, FactorAnimator originalAnimatorIgnored) {
    return launchHide();
  }

  private boolean launchHide () {
    closing = true;
    shown = false;
    syncPlayer();
    if (revealAnimator != null) {
      revealAnimator.cancel();
      revealAnimator = null;
    }
    final ValueAnimator animator = ValueAnimator.ofFloat(revealFactor, 0f);
    animator.setDuration(180L);
    animator.setInterpolator(new AccelerateInterpolator());
    animator.addUpdateListener(a -> setRevealFactor((float) a.getAnimatedValue()));
    animator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        if (!isDestroyed()) {
          popupView.onCustomHideAnimationComplete();
        }
      }
    });
    revealAnimator = animator;
    animator.start();
    return true;
  }

  private void setRevealFactor (float factor) {
    this.revealFactor = factor;
    if (pageView != null) {
      pageView.setAlpha(Math.max(0f, Math.min(1f, factor)));
      if (!closing) {
        final float scale = .94f + .06f * factor;
        pageView.setScaleX(scale);
        pageView.setScaleY(scale);
      }
    }
    if (rootView != null) {
      rootView.invalidate();
    }
    context().setPhotoRevealFactor(Math.max(0f, Math.min(1f, factor)));
  }

  @Override
  public boolean shouldTouchOutside (float x, float y) {
    return false;
  }

  @Override
  public void destroy () {
    super.destroy();
    closing = true;
    if (rootView != null) {
      rootView.removeCallbacks(ticker);
      rootView.removeCallbacks(holdRunnable);
    }
    if (revealAnimator != null) {
      revealAnimator.cancel();
      revealAnimator = null;
    }
    if (dragAnimator != null) {
      dragAnimator.cancel();
      dragAnimator = null;
    }
    if (pageView != null) {
      pageView.animate().cancel();
    }
    closeOpenedStory();
    if (player != null) {
      player.removeListener(playerListener);
      player.release();
      player = null;
    }
    if (mediaView != null) {
      mediaView.receiver.destroy();
    }
    if (avatarView != null) {
      avatarView.performDestroy();
    }
    if (captionView != null) {
      captionView.performDestroy();
    }
    context().setPhotoRevealFactor(0f);
    context().xgramSetLightStatusBarOverride(null);
  }

  // Chats and stories

  private @Nullable Entry currentEntry () {
    return chatIndex >= 0 && chatIndex < entries.length ? entries[chatIndex] : null;
  }

  private @Nullable TdApi.Story currentStory () {
    final Entry entry = currentEntry();
    if (entry == null || entry.stories == null || entry.index < 0 || entry.index >= entry.stories.length) {
      return null;
    }
    return entry.stories[entry.index];
  }

  private boolean isOwn (Entry entry, TdApi.Story story) {
    return story.canBeDeleted || entry.chatId == tdlib.selfChatId();
  }

  private void setChat (int index, int direction) {
    if (index < 0 || index >= entries.length) {
      close();
      return;
    }
    closeOpenedStory();
    chatIndex = index;
    lastDirection = direction;
    final Entry entry = entries[index];
    bindChat(entry.chatId);
    if (entry.stories == null) {
      // Not loaded yet: the chat's photo and name over black until its stories come
      stopVideo();
      mediaView.receiver.requestFile(null, null);
      unsupportedView.setVisibility(View.GONE);
      final TdApi.ChatActiveStories known = tdlib.chatActiveStories(entry.chatId);
      barsView.set(known != null && known.stories != null ? known.stories.length : 0, 0, 0f);
      timeView.setText("");
      bottomBox.setVisibility(View.INVISIBLE);
      if (!entry.loading) {
        load(entry);
      }
      return;
    }
    if (entry.stories.length == 0) {
      skipEmpty(direction);
      return;
    }
    if (entry.index < 0 || entry.index >= entry.stories.length) {
      entry.index = firstIndex(entry);
    }
    displayStory();
    // The next chat's stories, ahead of time
    if (index + 1 < entries.length) {
      final Entry next = entries[index + 1];
      if (next.stories == null && !next.loading) {
        load(next);
      }
    }
  }

  private void skipEmpty (int direction) {
    final int target = chatIndex + direction;
    if (target >= 0 && target < entries.length) {
      setChat(target, direction);
    } else if (direction < 0 && chatIndex + 1 < entries.length) {
      setChat(chatIndex + 1, 1);
    } else {
      close();
    }
  }

  private void load (Entry entry) {
    entry.loading = true;
    XgramStories.fetch(tdlib, entry.chatId, (active, stories) -> {
      entry.loading = false;
      if (isDestroyed()) {
        return;
      }
      if (active != null) {
        entry.active = active;
      }
      entry.stories = stories;
      if (!closing && currentEntry() == entry) {
        setChat(chatIndex, lastDirection);
      }
    });
  }

  /** The first story not seen yet, else the first. */
  private static int firstIndex (Entry entry) {
    if (entry.stories == null || entry.active == null) {
      return 0;
    }
    for (int i = 0; i < entry.stories.length; i++) {
      if (entry.stories[i].id > entry.active.maxReadStoryId) {
        return i;
      }
    }
    return 0;
  }

  private void bindChat (long chatId) {
    if (chatId == tdlib.selfChatId()) {
      avatarView.setUser(tdlib, tdlib.myUserId(), false); // your photo, not Saved Messages' bookmark
      nameView.setText(tdlib.chatTitle(chatId, false, false));
    } else {
      avatarView.setChat(tdlib, tdlib.chat(chatId));
      nameView.setText(tdlib.chatTitle(chatId));
    }
  }

  private void displayStory () {
    final Entry entry = currentEntry();
    final TdApi.Story story = currentStory();
    if (entry == null || story == null) {
      return;
    }
    closeOpenedStory();
    photoElapsedMs = 0;
    lastTickTime = 0;
    videoFailed = false;
    barsView.set(entry.stories.length, entry.index, 0f);
    timeView.setText(Lang.getRelativeTimestamp(story.date, TimeUnit.SECONDS));
    bindMedia(story);
    bindBottom(entry, story);
    seenPending = true; // marked once it's on screen, uncovered (tick)
  }

  private void next () {
    final Entry entry = currentEntry();
    if (entry == null || entry.stories == null) {
      switchChat(1);
      return;
    }
    if (entry.index + 1 < entry.stories.length) {
      entry.index++;
      displayStory();
    } else {
      switchChat(1);
    }
  }

  private void previous () {
    final Entry entry = currentEntry();
    if (entry != null && entry.stories != null && entry.index > 0) {
      entry.index--;
      displayStory();
    } else if (chatIndex > 0) {
      switchChat(-1);
    } else {
      restartStory();
    }
  }

  private void restartStory () {
    photoElapsedMs = 0;
    lastTickTime = 0;
    if (player != null && videoActive) {
      player.seekTo(0);
    }
  }

  private boolean switching;

  /** The next ({@code 1}) or previous ({@code -1}) chat, sliding; past the last one closes. */
  private void switchChat (int direction) {
    final int target = chatIndex + direction;
    if (target < 0 || target >= entries.length) {
      if (direction > 0) {
        close();
      } else {
        animatePageBack();
      }
      return;
    }
    if (switching) {
      return;
    }
    switching = true;
    final float width = Math.max(1, pageView.getWidth());
    pageView.animate().cancel();
    pageView.animate()
      .translationX(-direction * width)
      .setDuration(160L)
      .setInterpolator(new AccelerateInterpolator())
      .withEndAction(() -> {
        if (isDestroyed() || closing) {
          switching = false;
          return;
        }
        setChat(target, direction);
        pageView.setTranslationX(direction * width);
        pageView.animate()
          .translationX(0f)
          .setDuration(200L)
          .setInterpolator(new DecelerateInterpolator(1.5f))
          .withEndAction(() -> {
            switching = false;
            lastTickTime = 0;
          })
          .start();
      })
      .start();
  }

  private void animatePageBack () {
    pageView.animate().cancel();
    pageView.animate().translationX(0f).setDuration(180L).setInterpolator(new DecelerateInterpolator(1.5f)).start();
  }

  // Seen, as official Telegram counts a view: once a story is on screen. Ghost mode's "Don't mark stories as seen", or
  // looking without being seen, sends nothing

  private @Nullable Boolean secret; // null: not asked yet
  private boolean seenPending;
  private long openedChatId;
  private int openedStoryId;

  private void onStoryShown (Entry entry, TdApi.Story story) {
    if (Boolean.TRUE.equals(secret) || XgramGhost.dontReadStories(tdlib)) {
      return;
    }
    if (secret == null && needsAsk(entry, story)) {
      askGhost();
      return;
    }
    markOpened(entry.chatId, story.id);
  }

  private boolean needsAsk (Entry entry, TdApi.Story story) {
    return XgramSettings.instance().ghostAskStories() && !isOwn(entry, story) && !tdlib.isSelfChat(entry.chatId) &&
      (entry.active == null || story.id > entry.active.maxReadStoryId);
  }

  // XGram: Ghost mode › Ask before viewing stories (AyuGram): when views are sent, offer to look without being seen
  private void askGhost () {
    showOptions(Lang.getString(R.string.XgramStoryGhostAsk), new int[] {R.id.btn_xgramStoryGhost, R.id.btn_xgramStoryNormal},
      new String[] {Lang.getString(R.string.XgramStoryGhostSecret), Lang.getString(R.string.XgramStoryGhostNormal)}, null,
      new int[] {R.drawable.baseline_ghost_24, R.drawable.baseline_visibility_24}, (itemView, id) -> {
        secret = id == R.id.btn_xgramStoryGhost;
        final Entry entry = currentEntry();
        final TdApi.Story story = currentStory();
        if (!secret && entry != null && story != null && !isDestroyed()) {
          markOpened(entry.chatId, story.id);
        }
        return true;
      });
  }

  private void markOpened (long chatId, int storyId) {
    if (openedStoryId == storyId && openedChatId == chatId) {
      return;
    }
    closeOpenedStory();
    openedChatId = chatId;
    openedStoryId = storyId;
    tdlib.send(new TdApi.OpenStory(chatId, storyId), (ok, error) -> { });
  }

  private void closeOpenedStory () {
    if (openedStoryId != 0) {
      final long chatId = openedChatId;
      final int storyId = openedStoryId;
      openedChatId = 0;
      openedStoryId = 0;
      tdlib.send(new TdApi.CloseStory(chatId, storyId), (ok, error) -> { });
    }
  }

  // Media

  private @Nullable ExoPlayer player;
  private boolean videoActive, videoFailed, unsupported;
  private long videoDurationMs;
  private int videoToken;

  private final Player.Listener playerListener = new Player.Listener() {
    @Override
    public void onPlaybackStateChanged (int playbackState) {
      if (playbackState == Player.STATE_ENDED && videoActive) {
        final int token = videoToken;
        UI.post(() -> {
          if (token == videoToken && videoActive && !isDestroyed() && !closing) {
            next();
          }
        });
      }
    }

    @Override
    public void onRenderedFirstFrame () {
      if (videoActive && textureView != null) {
        textureView.setAlpha(1f);
      }
    }

    @Override
    public void onPlayerError (@NonNull PlaybackException error) {
      if (videoActive) {
        videoFailed = true; // the bar then runs on the clock, over the preview
        photoElapsedMs = 0;
      }
    }
  };

  private void bindMedia (TdApi.Story story) {
    stopVideo();
    unsupported = false;
    unsupportedView.setVisibility(View.GONE);
    final TdApi.StoryContent content = story.content;
    if (content instanceof TdApi.StoryContentPhoto && ((TdApi.StoryContentPhoto) content).photo != null) {
      final TdApi.Photo photo = ((TdApi.StoryContentPhoto) content).photo;
      final ImageFile preview = photo.minithumbnail != null ? new ImageFileLocal(photo.minithumbnail) : null;
      if (preview != null) {
        preview.setScaleType(ImageFile.FIT_CENTER);
      }
      ImageFile full = null;
      final TdApi.PhotoSize biggest = biggest(photo.sizes);
      if (biggest != null) {
        full = new ImageFile(tdlib, biggest.photo);
        full.setScaleType(ImageFile.FIT_CENTER);
        full.setNoBlur();
        full.setNeedCancellation(true);
        full.setSize(Math.min(2560, Math.max(biggest.width, biggest.height))); // full size (a story is 1080x1920): the 1024px cap made it soft
      }
      mediaView.receiver.requestFile(preview, full);
    } else if (content instanceof TdApi.StoryContentVideo && ((TdApi.StoryContentVideo) content).video != null && ((TdApi.StoryContentVideo) content).video.video != null) {
      final TdApi.StoryVideo video = ((TdApi.StoryContentVideo) content).video;
      final ImageFile preview = video.minithumbnail != null ? new ImageFileLocal(video.minithumbnail) : null;
      if (preview != null) {
        preview.setScaleType(ImageFile.FIT_CENTER);
      }
      final ImageFile thumb = video.thumbnail != null ? TD.toImageFile(tdlib, video.thumbnail) : null;
      if (thumb != null) {
        thumb.setScaleType(ImageFile.FIT_CENTER);
      }
      mediaView.receiver.requestFile(preview, thumb);
      playVideo(video);
    } else {
      mediaView.receiver.requestFile(null, null);
      unsupported = true;
      unsupportedView.setVisibility(View.VISIBLE);
    }
  }

  private static @Nullable TdApi.PhotoSize biggest (@Nullable TdApi.PhotoSize[] sizes) {
    if (sizes == null) {
      return null;
    }
    TdApi.PhotoSize result = null;
    for (TdApi.PhotoSize size : sizes) {
      if (size == null || size.photo == null) {
        continue;
      }
      if (result == null || (long) size.width * size.height > (long) result.width * result.height) {
        result = size;
      }
    }
    return result;
  }

  private void playVideo (TdApi.StoryVideo video) {
    if (player == null) {
      player = U.newExoPlayer(context(), true);
      TdlibManager.instance().player().proximityManager().modifyExoPlayer(player, C.AUDIO_CONTENT_TYPE_MOVIE);
      player.addListener(playerListener);
      player.setVolume(1f);
      player.setVideoTextureView(textureView);
    }
    videoToken++;
    videoActive = true;
    videoDurationMs = Math.max(0L, Math.round(video.duration * 1000d));
    videoFrame.setVideoSize(video.width, video.height);
    textureView.setAlpha(0f);
    player.setMediaSource(U.newMediaSource(tdlib.id(), video.video, TdlibFilesManager.PRIORITY_STREAMING_VIDEO, TdlibDataSource.Flag.OPTIMIZE_CHUNKS, videoDurationMs));
    player.prepare();
    player.setPlayWhenReady(!isPausedNow());
    TdlibManager.instance().player().pauseWithReason(TGPlayerController.PAUSE_REASON_OPEN_VIDEO); // the music stops, as for any video
  }

  private void stopVideo () {
    videoToken++;
    if (player != null && videoActive) {
      player.stop();
      player.clearMediaItems();
    }
    videoActive = false;
    if (textureView != null) {
      textureView.setAlpha(0f);
    }
  }

  private void syncPlayer () {
    if (player != null && videoActive) {
      final boolean play = !isPausedNow();
      if (player.getPlayWhenReady() != play) {
        player.setPlayWhenReady(play);
      }
    }
  }

  // Progress

  private long photoElapsedMs, lastTickTime;
  private boolean tickScheduled;
  private final Runnable ticker = () -> {
    tickScheduled = false;
    tick();
  };

  private void scheduleTick () {
    if (!tickScheduled && rootView != null && !isDestroyed()) {
      tickScheduled = true;
      rootView.postOnAnimation(ticker);
    }
  }

  private boolean isCovered () {
    return context().getCurrentPopupWindow() != popupView;
  }

  private boolean isPausedNow () {
    final Entry entry = currentEntry();
    return !shown || closing || activityPaused || holding || dragMode != DRAG_NONE || switching || isCovered() ||
      entry == null || entry.stories == null;
  }

  private void tick () {
    if (isDestroyed() || closing) {
      return;
    }
    final long now = SystemClock.uptimeMillis();
    final long delta = lastTickTime == 0 ? 0 : Math.min(100L, Math.max(0L, now - lastTickTime));
    lastTickTime = now;
    final boolean paused = isPausedNow();
    syncPlayer();
    final TdApi.Story story = currentStory();
    if (story != null && seenPending && shown && !closing && !isCovered()) {
      seenPending = false;
      final Entry entry = currentEntry();
      if (entry != null) {
        onStoryShown(entry, story);
      }
    }
    if (story != null) {
      float progress;
      if (videoActive && !videoFailed && player != null) {
        long duration = player.getDuration();
        if (duration == C.TIME_UNSET || duration <= 0) {
          duration = videoDurationMs;
        }
        final long position = player.getCurrentPosition();
        progress = duration > 0 ? Math.max(0f, Math.min(1f, (float) position / (float) duration)) : 0f;
      } else {
        final long duration = videoActive ? Math.max(videoDurationMs, PHOTO_DURATION_MS) : PHOTO_DURATION_MS;
        if (!paused && isMediaReady()) {
          photoElapsedMs += delta;
        }
        progress = Math.min(1f, (float) photoElapsedMs / (float) duration);
        if (progress >= 1f) {
          barsView.setProgress(1f);
          photoElapsedMs = 0;
          next();
          scheduleTick();
          return;
        }
      }
      barsView.setProgress(progress);
    }
    scheduleTick();
  }

  private boolean isMediaReady () {
    if (unsupported || videoFailed) {
      return true;
    }
    return mediaView.receiver.getImageReceiver().isLoaded();
  }

  // Bottom

  private boolean captionExpanded;

  private void bindBottom (Entry entry, TdApi.Story story) {
    bottomBox.setVisibility(View.VISIBLE);
    final CharSequence caption = story.caption != null && !TextUtils.isEmpty(story.caption.text) ? TD.toDisplayCharSequence(story.caption) : null;
    captionExpanded = false;
    captionView.setMaxLines(CAPTION_LINES);
    captionView.setText(caption);
    captionView.setVisibility(TextUtils.isEmpty(caption) ? View.GONE : View.VISIBLE);

    final boolean own = isOwn(entry, story);
    replyView.setVisibility(!own && story.canBeReplied ? View.VISIBLE : View.GONE);
    heartView.setVisibility(!own ? View.VISIBLE : View.GONE);
    updateHeart(story);
    if (own) {
      final int views = story.interactionInfo != null ? story.interactionInfo.viewCount : 0;
      viewsView.setText(views > 0 ? Lang.getString(R.string.XgramStoryViewersTitle, views) : Lang.getString(R.string.XgramStoryNoViewers));
      viewsView.setEnabled(story.canGetInteractions);
      viewsView.setVisibility(View.VISIBLE);
    } else {
      viewsView.setVisibility(View.GONE);
    }
    actionsRow.setVisibility(replyView.getVisibility() == View.VISIBLE || heartView.getVisibility() == View.VISIBLE || viewsView.getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);
  }

  private void updateHeart (TdApi.Story story) {
    final boolean reacted = story.chosenReactionType != null;
    final int color = reacted ? (xgram() ? XgramM3MediaChrome.onMedia(XgramExpressive.ERROR) : 0xffff4b5c) : white(.85f);
    heartView.setColorFilter(color);
    heartView.setContentDescription(Lang.getString(reacted ? R.string.XgramStoryUnreact : R.string.XgramStoryReact));
  }

  private void toggleCaption () {
    captionExpanded = !captionExpanded;
    captionView.setMaxLines(captionExpanded ? Integer.MAX_VALUE : CAPTION_LINES);
  }

  private void toggleReaction () {
    final TdApi.Story story = currentStory();
    if (story == null) {
      return;
    }
    final boolean remove = story.chosenReactionType != null;
    // Shown at once; put back if Telegram says no
    story.chosenReactionType = remove ? null : new TdApi.ReactionTypeEmoji("❤");
    updateHeart(story);
    tdlib.send(new TdApi.SetStoryReaction(story.posterChatId, story.id, remove ? null : new TdApi.ReactionTypeEmoji("❤"), true), (ok, error) -> UI.post(() -> {
      if (error != null) {
        story.chosenReactionType = remove ? new TdApi.ReactionTypeEmoji("❤") : null;
        if (!isDestroyed() && currentStory() == story) {
          updateHeart(story);
        }
        UI.showError(error);
      }
    }));
  }

  private void reply () {
    final TdApi.Story story = currentStory();
    if (story == null || !story.canBeReplied) {
      return;
    }
    final org.thunderdog.challegram.widget.MaterialEditTextGroup input = openInputAlert(Lang.getString(R.string.XgramStoryReply), Lang.getString(R.string.XgramStoryReplyPrivately), R.string.Send, R.string.Cancel, null, (inputView, result) -> {
      final String text = result.trim();
      if (text.isEmpty()) {
        return false;
      }
      tdlib.send(new TdApi.SendMessage(story.posterChatId, null, new TdApi.InputMessageReplyToStory(story.posterChatId, story.id), null, null,
        new TdApi.InputMessageText(new TdApi.FormattedText(text, new TdApi.TextEntity[0]), null, false)), (message, error) -> UI.post(() -> {
        if (error != null) {
          UI.showError(error);
        } else {
          UI.showToast(R.string.XgramStoryReplySent, Toast.LENGTH_SHORT);
        }
      }));
      return true;
    }, true);
    if (input != null) {
      input.getEditText().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
    }
  }

  private void showViewers () {
    final TdApi.Story story = currentStory();
    if (story == null || !story.canGetInteractions) {
      return;
    }
    XgramStories.showViewers(this, story, opener, this::closeNow);
  }

  private void closeNow () {
    if (popupView != null && !closing) {
      closing = true;
      popupView.hideWindow(false);
    }
  }

  private void openCurrentChat () {
    final Entry entry = currentEntry();
    if (entry == null || entry.chatId == tdlib.selfChatId() || opener.isDestroyed()) {
      return;
    }
    final long chatId = entry.chatId;
    closeNow();
    tdlib.ui().openChat(opener, chatId, null);
  }

  private void showMenu () {
    final Entry entry = currentEntry();
    final TdApi.Story story = currentStory();
    if (entry == null || story == null) {
      return;
    }
    final boolean own = isOwn(entry, story);
    final java.util.ArrayList<Integer> ids = new java.util.ArrayList<>();
    final java.util.ArrayList<String> titles = new java.util.ArrayList<>();
    final java.util.ArrayList<Integer> colors = new java.util.ArrayList<>();
    final java.util.ArrayList<Integer> icons = new java.util.ArrayList<>();
    if (!own && entry.chatId != tdlib.selfChatId()) {
      ids.add(R.id.btn_xgramStoryOpenChat);
      titles.add(Lang.getString(R.string.XgramStoryOpenChat));
      colors.add(ViewController.OptionColor.NORMAL);
      icons.add(R.drawable.baseline_chat_bubble_24);
    }
    if (story.canGetInteractions) {
      final int views = story.interactionInfo != null ? story.interactionInfo.viewCount : 0;
      ids.add(R.id.btn_xgramStoryViewers);
      titles.add(Lang.getString(R.string.XgramStoryViewers, views));
      colors.add(ViewController.OptionColor.NORMAL);
      icons.add(R.drawable.baseline_visibility_24);
    }
    if (story.canBeDeleted) {
      ids.add(R.id.btn_xgramStoryDelete);
      titles.add(Lang.getString(R.string.XgramStoryDelete));
      colors.add(ViewController.OptionColor.RED);
      icons.add(R.drawable.baseline_delete_24);
    }
    if (ids.isEmpty()) {
      return;
    }
    final int[] idsArray = new int[ids.size()];
    final String[] titlesArray = new String[titles.size()];
    final int[] colorsArray = new int[colors.size()];
    final int[] iconsArray = new int[icons.size()];
    for (int i = 0; i < idsArray.length; i++) {
      idsArray[i] = ids.get(i);
      titlesArray[i] = titles.get(i);
      colorsArray[i] = colors.get(i);
      iconsArray[i] = icons.get(i);
    }
    showOptions(null, idsArray, titlesArray, colorsArray, iconsArray, (itemView, id) -> {
      if (isDestroyed() || currentStory() != story) {
        return true;
      }
      if (id == R.id.btn_xgramStoryOpenChat) {
        openCurrentChat();
      } else if (id == R.id.btn_xgramStoryViewers) {
        showViewers();
      } else if (id == R.id.btn_xgramStoryDelete) {
        confirmDelete(story);
      }
      return true;
    });
  }

  private void confirmDelete (TdApi.Story story) {
    showConfirm(Lang.getString(R.string.XgramStoryDeleteConfirm), Lang.getString(R.string.Delete), R.drawable.baseline_delete_24, ViewController.OptionColor.RED, () ->
      tdlib.send(new TdApi.DeleteStory(story.posterChatId, story.id), (ok, error) -> UI.post(() -> {
        if (error != null) {
          UI.showError(error);
          return;
        }
        UI.showToast(R.string.XgramStoryDeleted, Toast.LENGTH_SHORT);
        if (!isDestroyed() && !closing) {
          onStoryDeleted(story);
        }
      })));
  }

  private void onStoryDeleted (TdApi.Story story) {
    for (Entry entry : entries) {
      if (entry.stories == null) {
        continue;
      }
      int at = -1;
      for (int i = 0; i < entry.stories.length; i++) {
        if (entry.stories[i] == story || (entry.stories[i].id == story.id && entry.stories[i].posterChatId == story.posterChatId)) {
          at = i;
          break;
        }
      }
      if (at == -1) {
        continue;
      }
      final TdApi.Story[] left = new TdApi.Story[entry.stories.length - 1];
      for (int i = 0, j = 0; i < entry.stories.length; i++) {
        if (i != at) {
          left[j++] = entry.stories[i];
        }
      }
      entry.stories = left;
      if (entry.index >= left.length) {
        entry.index = left.length - 1;
      }
      if (entry == currentEntry()) {
        if (openedStoryId == story.id) {
          openedStoryId = 0; // it's gone: nothing to close
          openedChatId = 0;
        }
        if (left.length == 0) {
          skipEmpty(1);
        } else {
          displayStory();
        }
      }
      break;
    }
  }

  // Touch: taps go back or forward, holding pauses, swipes change the chat or close

  private static final int DRAG_NONE = 0, DRAG_HORIZONTAL = 1, DRAG_DOWN = 2;
  private int dragMode = DRAG_NONE;
  private boolean holding, tracking;
  private float downX, downY;
  private @Nullable VelocityTracker velocityTracker;
  private @Nullable ValueAnimator dragAnimator;

  private final Runnable holdRunnable = () -> {
    if (tracking && dragMode == DRAG_NONE && !closing) {
      holding = true;
      setChromeVisible(false);
      syncPlayer();
    }
  };

  private void setChromeVisible (boolean visible) {
    final float alpha = visible ? 1f : 0f;
    headerBox.animate().cancel();
    bottomBox.animate().cancel();
    headerBox.animate().alpha(alpha).setDuration(150L).start();
    bottomBox.animate().alpha(alpha).setDuration(150L).start();
  }

  private void startGesture (MotionEvent e) {
    tracking = true;
    dragMode = DRAG_NONE;
    downX = e.getX();
    downY = e.getY();
    if (velocityTracker != null) {
      velocityTracker.recycle();
    }
    velocityTracker = VelocityTracker.obtain();
    velocityTracker.addMovement(e);
    rootView.removeCallbacks(holdRunnable);
    rootView.postDelayed(holdRunnable, HOLD_DELAY_MS);
  }

  private boolean checkDragStart (MotionEvent e) {
    if (!tracking || dragMode != DRAG_NONE || closing || switching) {
      return false;
    }
    final float dx = e.getX() - downX, dy = e.getY() - downY;
    final float slop = ViewConfiguration.get(rootView.getContext()).getScaledTouchSlop();
    if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
      dragMode = DRAG_HORIZONTAL;
    } else if (dy > slop && dy > Math.abs(dx)) {
      dragMode = DRAG_DOWN;
    } else {
      return false;
    }
    rootView.removeCallbacks(holdRunnable);
    if (dragAnimator != null) {
      dragAnimator.cancel();
      dragAnimator = null;
    }
    pageView.animate().cancel();
    downX = e.getX();
    downY = e.getY();
    syncPlayer();
    return true;
  }

  private void onDrag (MotionEvent e) {
    final float dx = e.getX() - downX, dy = e.getY() - downY;
    if (dragMode == DRAG_HORIZONTAL) {
      final boolean hasTarget = dx < 0 ? true : chatIndex > 0; // left past the last chat closes, so it follows too
      pageView.setTranslationX(hasTarget ? dx : dx * .3f);
    } else if (dragMode == DRAG_DOWN) {
      setDismissOffset(Math.max(0f, dy));
    }
  }

  private void setDismissOffset (float offset) {
    final float height = Math.max(1, rootView.getHeight());
    final float fraction = Math.min(1f, offset / height);
    pageView.setTranslationY(offset);
    final float scale = 1f - .12f * fraction;
    pageView.setScaleX(scale);
    pageView.setScaleY(scale);
    backgroundAlpha = 1f - Math.min(1f, offset / (height * .6f));
    rootView.invalidate();
  }

  private void endGesture (MotionEvent e, boolean cancelled) {
    rootView.removeCallbacks(holdRunnable);
    float vx = 0f, vy = 0f;
    if (velocityTracker != null) {
      velocityTracker.addMovement(e);
      velocityTracker.computeCurrentVelocity(1000);
      vx = velocityTracker.getXVelocity();
      vy = velocityTracker.getYVelocity();
      velocityTracker.recycle();
      velocityTracker = null;
    }
    final int mode = dragMode;
    final boolean wasHolding = holding;
    tracking = false;
    dragMode = DRAG_NONE;
    if (holding) {
      holding = false;
      setChromeVisible(true);
    }
    lastTickTime = 0;
    final float fling = Screen.dp(600f);
    if (mode == DRAG_HORIZONTAL) {
      final float dx = pageView.getTranslationX();
      final float width = Math.max(1, pageView.getWidth());
      if (!cancelled && (dx < -width / 4f || vx < -fling)) {
        switchChat(1);
      } else if (!cancelled && (dx > width / 4f || vx > fling) && chatIndex > 0) {
        switchChat(-1);
      } else {
        animatePageBack();
      }
    } else if (mode == DRAG_DOWN) {
      final float dy = pageView.getTranslationY();
      if (!cancelled && (dy > rootView.getHeight() / 5f || vy > fling)) {
        close();
      } else {
        animateDismissBack();
      }
    } else if (!cancelled && !wasHolding && !closing && !switching) {
      // A tap: the left part goes back, the rest forward
      if (e.getX() < rootView.getWidth() * .3f) {
        previous();
      } else {
        next();
      }
    }
    syncPlayer();
  }

  private void animateDismissBack () {
    final float from = pageView.getTranslationY();
    if (dragAnimator != null) {
      dragAnimator.cancel();
    }
    final ValueAnimator animator = ValueAnimator.ofFloat(from, 0f);
    animator.setDuration(200L);
    animator.setInterpolator(new DecelerateInterpolator(1.5f));
    animator.addUpdateListener(a -> setDismissOffset((float) a.getAnimatedValue()));
    dragAnimator = animator;
    animator.start();
  }

  // Views

  /** The black, the gestures, and the room the system bars take (the popup ignores insets). */
  private final class RootView extends FrameLayout {
    private int lastTop = -1, lastBottom = -1;
    private final int[] location = new int[2];

    RootView (Context context) {
      super(context);
      setWillNotDraw(false);
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      applyInsets(MeasureSpec.getSize(heightMeasureSpec));
      layoutMediaBox(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec));
      super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    private void applyInsets (int height) {
      int top = 0, bottom = 0;
      boolean known = false;
      if (popupView != null && popupView.hasWindowInsets()) {
        final Rect bars = popupView.getSystemInsetsWithoutIme();
        top = bars.top;
        bottom = bars.bottom;
        known = true;
      }
      if (!known) {
        final WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(this);
        if (insets != null) {
          final Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
          top = bars.top;
          bottom = bars.bottom;
          known = true;
        }
      }
      if (!known || top == 0) {
        top = Math.max(top, Screen.getStatusBarHeight());
      }
      // Only the part of each bar this view is under
      int windowHeight = getRootView() != null ? getRootView().getHeight() : 0;
      if (ViewCompat.isAttachedToWindow(this)) {
        getLocationInWindow(location);
      } else {
        location[0] = location[1] = 0;
      }
      final int y = location[1];
      top = Math.max(0, top - y);
      if (windowHeight > 0 && height > 0) {
        bottom = Math.max(0, y + height - (windowHeight - bottom));
      }
      if (top != lastTop || bottom != lastBottom) {
        lastTop = top;
        lastBottom = bottom;
        headerBox.setPadding(0, top + Screen.dp(6f), 0, 0);
        bottomBox.setPadding(0, 0, 0, bottom + Screen.dp(8f));
      }
    }

    /**
     * As in Telegram: the story in a 9:16 card with rounded corners right under the status bar (the header over its
     * top), the reply bar under it; not the whole screen with the frame floating in the middle.
     */
    private void layoutMediaBox (int width, int height) {
      if (width <= 0 || height <= 0) {
        return;
      }
      final int top = Math.max(0, lastTop);
      final int room = Math.max(1, height - top - Math.max(0, lastBottom));
      int boxHeight = Math.round(width * 16f / 9f), boxWidth = width;
      if (boxHeight > room) {
        boxHeight = room;
        boxWidth = Math.round(room * 9f / 16f);
      }
      for (View box : new View[] {mediaView, videoFrame}) {
        if (box == null) {
          continue;
        }
        final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) box.getLayoutParams();
        if (params.width != boxWidth || params.height != boxHeight || params.topMargin != top) {
          params.width = boxWidth;
          params.height = boxHeight;
          params.topMargin = top;
          params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP && !box.getClipToOutline()) {
          box.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline (View view, android.graphics.Outline outline) {
              outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Screen.dp(12f));
            }
          });
          box.setClipToOutline(true);
        }
      }
    }

    @Override
    protected void dispatchDraw (Canvas canvas) {
      final float alpha = Math.max(0f, Math.min(1f, revealFactor)) * backgroundAlpha;
      canvas.drawColor(Color.argb((int) (255 * alpha), 0, 0, 0));
      super.dispatchDraw(canvas);
    }

    @Override
    public boolean onInterceptTouchEvent (MotionEvent e) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          startGesture(e);
          return false;
        case MotionEvent.ACTION_MOVE:
          if (velocityTracker != null) {
            velocityTracker.addMovement(e);
          }
          return checkDragStart(e);
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_CANCEL:
          // A child (a button) had the touch: only the hold ends
          rootView.removeCallbacks(holdRunnable);
          tracking = false;
          if (holding) {
            holding = false;
            setChromeVisible(true);
            lastTickTime = 0;
            syncPlayer();
          }
          return false;
      }
      return false;
    }

    @Override
    public boolean onTouchEvent (MotionEvent e) {
      switch (e.getActionMasked()) {
        case MotionEvent.ACTION_DOWN:
          if (!tracking) {
            startGesture(e);
          }
          return true;
        case MotionEvent.ACTION_MOVE:
          if (velocityTracker != null) {
            velocityTracker.addMovement(e);
          }
          if (dragMode == DRAG_NONE) {
            checkDragStart(e);
          }
          if (dragMode != DRAG_NONE) {
            onDrag(e);
          }
          return true;
        case MotionEvent.ACTION_UP:
          if (tracking) {
            endGesture(e, false);
          }
          return true;
        case MotionEvent.ACTION_CANCEL:
          if (tracking) {
            endGesture(e, true);
          }
          return true;
      }
      return true;
    }
  }

  /** The photo (or a video's preview), fitted, over black. */
  private static final class MediaView extends View {
    final DoubleImageReceiver receiver;

    MediaView (Context context) {
      super(context);
      receiver = new DoubleImageReceiver(this, 0);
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
      receiver.setBounds(0, 0, getWidth(), getHeight());
      receiver.draw(c);
    }
  }

  /** Holds the video's view at the video's own shape, fitted and centred. */
  private static final class VideoFrame extends FrameLayout {
    private int videoWidth, videoHeight;

    VideoFrame (Context context) {
      super(context);
    }

    void setVideoSize (int width, int height) {
      if (this.videoWidth != width || this.videoHeight != height) {
        this.videoWidth = width;
        this.videoHeight = height;
        requestLayout();
      }
    }

    @Override
    protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
      final int width = MeasureSpec.getSize(widthMeasureSpec), height = MeasureSpec.getSize(heightMeasureSpec);
      setMeasuredDimension(width, height);
      int childWidth = width, childHeight = height;
      if (videoWidth > 0 && videoHeight > 0 && width > 0 && height > 0) {
        final float scale = Math.min((float) width / videoWidth, (float) height / videoHeight);
        childWidth = Math.max(1, Math.round(videoWidth * scale));
        childHeight = Math.max(1, Math.round(videoHeight * scale));
      }
      for (int i = 0; i < getChildCount(); i++) {
        getChildAt(i).measure(MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(childHeight, MeasureSpec.EXACTLY));
      }
    }

    @Override
    protected void onLayout (boolean changed, int left, int top, int right, int bottom) {
      final int width = right - left, height = bottom - top;
      for (int i = 0; i < getChildCount(); i++) {
        final View child = getChildAt(i);
        final int cl = (width - child.getMeasuredWidth()) / 2, ct = (height - child.getMeasuredHeight()) / 2;
        child.layout(cl, ct, cl + child.getMeasuredWidth(), ct + child.getMeasuredHeight());
      }
    }
  }

  /** A bar per story: the ones seen full, the current one filling. */
  private static final class BarsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int count, index;
    private float progress;

    BarsView (Context context) {
      super(context);
    }

    void set (int count, int index, float progress) {
      this.count = count;
      this.index = index;
      this.progress = progress;
      invalidate();
    }

    void setProgress (float progress) {
      if (this.progress != progress) {
        this.progress = progress;
        invalidate();
      }
    }

    @Override
    protected void onDraw (Canvas c) {
      if (count <= 0) {
        return;
      }
      final boolean expressive = xgram();
      final float side = Screen.dp(8f), gap = Screen.dp(expressive ? 4f : 3f);
      final float thickness = Screen.dp(expressive ? 3f : 2f);
      final float top = (getHeight() - thickness) / 2f;
      final float segment = (getWidth() - side * 2 - gap * (count - 1)) / count;
      if (segment <= 0) {
        return;
      }
      final float radius = thickness / 2f;
      final int track = white(expressive ? XgramM3MediaChrome.TRACK_INACTIVE_ALPHA : .35f);
      for (int i = 0; i < count; i++) {
        final float left = side + i * (segment + gap);
        rect.set(left, top, left + segment, top + thickness);
        paint.setColor(track);
        c.drawRoundRect(rect, radius, radius, paint);
        final float fill = i < index ? 1f : i == index ? progress : 0f;
        if (fill > 0f) {
          rect.set(left, top, left + Math.max(thickness, segment * fill), top + thickness);
          paint.setColor(0xffffffff);
          c.drawRoundRect(rect, radius, radius, paint);
        }
      }
    }
  }
}
