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
 * File created on 25/11/2016
 */
package org.thunderdog.challegram.widget;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.collection.SparseArrayCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.viewpager.widget.PagerAdapter;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.chat.EmojiToneHelper;
import org.thunderdog.challegram.component.sticker.StickerSmallView;
import org.thunderdog.challegram.component.sticker.TGStickerObj;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGStickerSetInfo;
import org.thunderdog.challegram.emoji.Emoji;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.telegram.EmojiMediaType;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.theme.ThemeId;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.EmojiListController;
import org.thunderdog.challegram.ui.EmojiMediaListController;
import org.thunderdog.challegram.ui.EmojiStatusListController;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.widget.emoji.EmojiLayoutRecyclerController;
import org.thunderdog.challegram.widget.emoji.header.EmojiHeaderView;
import org.thunderdog.challegram.widget.emoji.header.MediaHeaderView;
import org.thunderdog.challegram.widget.emoji.section.EmojiSection;
import org.thunderdog.challegram.widget.emoji.section.EmojiSectionView;
import org.thunderdog.challegram.widget.emoji.section.StickerSectionView;
import org.thunderdog.challegram.widget.rtl.RtlViewPager;

import java.util.ArrayList;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.android.widget.FrameLayoutFix;

public class EmojiLayout extends FrameLayoutFix implements ViewPager.OnPageChangeListener, FactorAnimator.Target, View.OnClickListener, Lang.Listener, EmojiLayoutRecyclerController.Callback {
  public interface Listener {
    default void onEnterEmoji (String emoji) {}
    default void onEnterCustomEmoji (TGStickerObj sticker) {}

    default boolean onSendSticker (@Nullable View view, TGStickerObj sticker, TdApi.MessageSendOptions sendOptions) {
      return false;
    }
    default boolean onSendGIF (@Nullable View view, TdApi.Animation animation) {
      return false;
    }
    default boolean onSetEmojiStatus (@Nullable View view, TGStickerObj sticker, TdApi.EmojiStatus emojiStatus) {
      return false;
    }

    default boolean isEmojiInputEmpty () { return true; }

    default void onDeleteEmoji () {}

    default void onSearchRequested (EmojiLayout layout, boolean areStickers) {}
    /** XGram: Telegram's emoji search on the emoji page; false where there is no message box to search in. */
    default boolean xgramCanSearchEmoji () { return false; }
    default void xgramOnEmojiSearch (EmojiLayout layout) {}
    /** XGram: the panel's tab row was dragged up (dy < 0) or down: true when the panel can grow / shrink. */
    default boolean xgramOnPanelDrag (EmojiLayout layout, float dy, boolean finished) { return false; }

    default long getOutputChatId () { return 0; }

    default void onSectionSwitched (EmojiLayout layout, @EmojiMediaType int section, @EmojiMediaType int prevSection) { }
    default void onSectionInteracted (EmojiLayout layout, @EmojiMediaType int section, boolean interactionFinished) { }
  }

  private ViewController<?> parentController;

  /** XGram: the account the panel belongs to (the pack strip saves a new order with it), or null before it is set up. */
  public @androidx.annotation.Nullable org.thunderdog.challegram.telegram.Tdlib tdlib () {
    return parentController != null ? parentController.tdlib() : null;
  }
  private @Nullable Listener listener;

  /** XGram: the emoji page shows Telegram's "Search emoji" field (the message box searches, see the listener). */
  public boolean xgramCanSearchEmoji () {
    return listener != null && !animatedEmojiOnly && listener.xgramCanSearchEmoji();
  }

  public void xgramRequestEmojiSearch () {
    if (listener != null) {
      listener.xgramOnEmojiSearch(this);
    }
  }

  private RtlViewPager pager;
  private Adapter adapter;

  private FrameLayoutFix headerView;

  public static int getHeaderSize () {
    return Screen.dp(47f);
  }

  public static int getHeaderPadding () {
    return Screen.dp(6f);
  }

  public static int getHorizontalPadding () {
    return Screen.dp(2.5f);
  }

  private ShadowView shadowView;
  private @Nullable EmojiHeaderView emojiHeaderView;
  private @Nullable MediaHeaderView mediaSectionsView;

  private int emojiSectionsSize = 0;

  public void clearRecentStickers () {
    if (themeProvider != null && mediaSectionsView.hasRecents()) {
      // XGram M3E: a headline and supporting text for the confirm sheet (Expressive design only)
      themeProvider.xgramShowConfirm(null,
        Lang.getString(animatedEmojiOnly ? R.string.XgramConfirmClearRecentStatuses : R.string.XgramConfirmClearRecentStickers),
        Lang.getString(R.string.XgramConfirmClearRecentText), new int[] {R.id.btn_done, R.id.btn_cancel}, new String[] {
        Lang.getString(animatedEmojiOnly ? R.string.ClearRecentEmojiStatuses : R.string.ClearRecentStickers),
        Lang.getString(R.string.Cancel)
      }, new int[] {ViewController.OptionColor.RED, ViewController.OptionColor.NORMAL}, new int[] {R.drawable.baseline_auto_delete_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_done) {
          setShowRecents(false);
          if (animatedEmojiOnly) {
            ViewController<?> c = adapter.getCachedItem(0);
            if (c != null) {
              ((EmojiStatusListController) c).removeRecentStickers();
            }
            parentController.tdlib().send(new TdApi.ClearRecentEmojiStatuses(), parentController.tdlib().typedOkHandler());
            return true;
          }
          ViewController<?> c = adapter.getCachedItem(1);
          if (c != null) {
            ((EmojiMediaListController) c).removeRecentStickers();
          }
          parentController.tdlib().send(new TdApi.ClearRecentStickers(), parentController.tdlib().typedOkHandler());
        }
        return true;
      });
    }
  }

  private void clearRecentEmoji () {
    if (themeProvider != null) {
      // XGram M3E: a headline and supporting text for the confirm sheet (Expressive design only)
      themeProvider.xgramShowConfirm(null, Lang.getString(R.string.XgramConfirmClearRecentEmoji), Lang.getString(R.string.XgramConfirmClearRecentText), new int[] {R.id.btn_delete, R.id.btn_cancel}, new String[] {Lang.getString(R.string.ClearRecentEmojiAction), Lang.getString(R.string.Cancel)}, new int[] {ViewController.OptionColor.RED, ViewController.OptionColor.NORMAL}, new int[] {R.drawable.baseline_auto_delete_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_delete) {
          Emoji.instance().clearRecents();
          ViewController<?> c = adapter.getCachedItem(0);
          if (c != null && !animatedEmojiOnly) {
            ((EmojiListController) c).resetRecentEmoji();
          }
        }
        return true;
      });
    }
  }

  public void openEmojiSetOptions (final TGStickerSetInfo info) {
    if (themeProvider == null) return;

    boolean isTrending = info.isTrendingEmoji();
    themeProvider.showOptions(null, new int[] {
      R.id.btn_copyLink,
      isTrending ? R.id.btn_addStickerSet : R.id.more_btn_delete
    }, new String[] {
      Lang.getString(R.string.CopyLink),
      Lang.getString(isTrending ? R.string.AddPack : R.string.DeletePack)
    }, new int[] {
      ViewController.OptionColor.NORMAL,
      isTrending ? ViewController.OptionColor.NORMAL : ViewController.OptionColor.RED
    }, new int[] {
      R.drawable.baseline_link_24,
      isTrending ? R.drawable.deproko_baseline_insert_sticker_24 : R.drawable.baseline_delete_24
    }, (itemView, id) -> {
      if (id == R.id.more_btn_delete) {
        if (themeProvider != null) {
          themeProvider.showOptions(Lang.getStringBold(R.string.RemoveEmojiSet, info.getTitle()), new int[] {R.id.btn_delete, R.id.btn_cancel}, new String[] {Lang.getString(R.string.RemoveStickerSetAction), Lang.getString(R.string.Cancel)}, new int[] {ViewController.OptionColor.RED, ViewController.OptionColor.NORMAL}, new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (resultItemView, resultId) -> {
            if (resultId == R.id.btn_delete) {
              ViewController<?> c = adapter.getCachedItem(0);
              if (c != null) {
                ((EmojiStatusListController) c).removeStickerSet(info);
              }
              parentController.tdlib().send(new TdApi.ChangeStickerSet(info.getId(), false, false), parentController.tdlib().typedOkHandler());
            }
            return true;
          });
        }
      } else if (id == R.id.btn_addStickerSet) {
        info.unsetIsTrendingEmoji();
        parentController.tdlib().send(new TdApi.ChangeStickerSet(info.getId(), true, false), parentController.tdlib().typedOkHandler());
      } else if (id == R.id.btn_copyLink) {
        TdApi.StickerSetInfo stickerSetInfo = info.getInfo();
        if (stickerSetInfo != null) {
          String url = parentController.tdlib().tMeStickerSetUrl(stickerSetInfo);
          UI.copyText(url, R.string.CopiedLink);
        }
      }
      return true;
    });
  }

  public void removeStickerSet (final TGStickerSetInfo info) {
    if (animatedEmojiOnly) return;

    if (themeProvider != null) {
      themeProvider.showOptions(null, new int[] {R.id.btn_copyLink, R.id.btn_archive, R.id.more_btn_delete}, new String[] {Lang.getString(R.string.CopyLink), Lang.getString(R.string.ArchivePack), Lang.getString(R.string.DeletePack)}, new int[] {ViewController.OptionColor.NORMAL, ViewController.OptionColor.NORMAL, ViewController.OptionColor.RED}, new int[] {R.drawable.baseline_link_24, R.drawable.baseline_archive_24, R.drawable.baseline_delete_24}, (itemView, id) -> {
        if (id == R.id.more_btn_delete) {
          if (themeProvider != null) {
            themeProvider.showOptions(Lang.getStringBold(R.string.RemoveStickerSet, info.getTitle()), new int[] {R.id.btn_delete, R.id.btn_cancel}, new String[] {Lang.getString(R.string.RemoveStickerSetAction), Lang.getString(R.string.Cancel)}, new int[] {ViewController.OptionColor.RED, ViewController.OptionColor.NORMAL}, new int[] {R.drawable.baseline_delete_24, R.drawable.baseline_cancel_24}, (resultItemView, resultId) -> {
              if (resultId == R.id.btn_delete) {
                parentController.tdlib().send(new TdApi.ChangeStickerSet(info.getId(), false, false), parentController.tdlib().typedOkHandler());
              }
              return true;
            });
          }
        } else if (id == R.id.btn_archive) {
          if (themeProvider != null) {
            themeProvider.showOptions(Lang.getStringBold(R.string.ArchiveStickerSet, info.getTitle()), new int[] {R.id.btn_delete, R.id.btn_cancel}, new String[] {Lang.getString(R.string.ArchiveStickerSetAction), Lang.getString(R.string.Cancel)}, new int[] {ViewController.OptionColor.RED, ViewController.OptionColor.NORMAL}, new int[] {R.drawable.baseline_archive_24, R.drawable.baseline_cancel_24}, (resultItemView, resultId) -> {
              if (resultId == R.id.btn_delete) {
                parentController.tdlib().send(new TdApi.ChangeStickerSet(info.getId(), false, true), parentController.tdlib().typedOkHandler());
              }
              return true;
            });
          }
        } else if (id == R.id.btn_copyLink) {
          TdApi.StickerSetInfo stickerSetInfo = info.getInfo();
          if (stickerSetInfo != null) {
            String url = parentController.tdlib().tMeStickerSetUrl(stickerSetInfo);
            UI.copyText(url, R.string.CopiedLink);
          }
        }
        return true;
      });
    }
  }

  public boolean isUseDarkMode () {
    return useDarkMode;
  }

  private CircleButton circleButton;

  public void onEnterEmoji (String emoji) {
    if (listener != null) {
      listener.onEnterEmoji(emoji);
    }
  }

  private @Nullable ViewController<?> themeProvider;
  private boolean allowMedia;
  private boolean animatedEmojiOnly;
  private boolean classicEmojiOnly;
  private boolean allowPremiumFeatures;
  private boolean useDarkMode;

  public EmojiToneHelper.Delegate getToneDelegate () {
    return parentController != null && parentController instanceof EmojiToneHelper.Delegate ? (EmojiToneHelper.Delegate) parentController : null;
  }

  public boolean isAnimatedEmojiOnly () {
    return animatedEmojiOnly;
  }

  public boolean useDarkMode () {
    return useDarkMode;
  }

  public EmojiLayout (Context context) {
    super(context);
  }

  public FrameLayoutFix getHeaderView () {
    return headerView;
  }

  public void initWithEmojiStatus (ViewController<?> context, @NonNull Listener listener, @Nullable ViewController<?> themeProvider) {
    initWithMediasEnabled(context, false, true, listener, themeProvider, false, false);
  }

  public void initWithMediasEnabled (ViewController<?> context, boolean allowMedia, @NonNull Listener listener, @Nullable ViewController<?> themeProvider, boolean useDarkMode) {
    initWithMediasEnabled(context, allowMedia, false, listener, themeProvider, useDarkMode, false);
  }

  public int getEmojiSectionsSize () {
    return emojiSectionsSize;
  }

  public void initWithMediasEnabled (ViewController<?> context, boolean allowMedia, boolean animatedEmojiOnly, @NonNull Listener listener, @Nullable ViewController<?> themeProvider, boolean useDarkMode, boolean classicEmojiOnly) {
    this.parentController = context;
    this.listener = listener;
    this.themeProvider = themeProvider;
    this.allowMedia = allowMedia && !animatedEmojiOnly;
    this.animatedEmojiOnly = animatedEmojiOnly;
    this.classicEmojiOnly = classicEmojiOnly;
    this.useDarkMode = useDarkMode;

    emojiSectionsSize = 7 + (allowMedia ? 1 : 0);

    adapter = new Adapter(context, this, allowMedia, themeProvider);
    pager = new RtlViewPager(getContext());
    pager.setOverScrollMode(Config.HAS_NICE_OVER_SCROLL_EFFECT ? View.OVER_SCROLL_IF_CONTENT_SCROLLS :View.OVER_SCROLL_NEVER);
    pager.addOnPageChangeListener(this);
    pager.xgramSetFixedSpring(com.fahadali.xgram.appearance.XgramExpressive.stiffness(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT), com.fahadali.xgram.appearance.XgramExpressive.damping(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT)); // XGram: Emoji / Stickers move as Stickers / GIFs do
    pager.setAdapter(adapter);
    pager.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    int headerSize = getHeaderSize();
    headerView = new FrameLayoutFix(getContext()) {
      // XGram, as Telegram: dragging the tab row up grows the panel to the whole chat, down shrinks it back
      private float xgramDownY, xgramDownX;
      private boolean xgramDragging;

      @Override
      public boolean onInterceptTouchEvent (MotionEvent event) {
        switch (event.getActionMasked()) {
          case MotionEvent.ACTION_DOWN:
            xgramDownX = event.getX();
            xgramDownY = event.getY();
            xgramDragging = false;
            break;
          case MotionEvent.ACTION_MOVE: {
            final float dy = event.getY() - xgramDownY, dx = event.getX() - xgramDownX;
            if (!xgramDragging && Math.abs(dy) > Screen.getTouchSlop() * 1.5f && Math.abs(dy) > Math.abs(dx) * 1.5f && listener != null && listener.xgramOnPanelDrag(EmojiLayout.this, dy, false)) {
              xgramDragging = true;
              getParent().requestDisallowInterceptTouchEvent(true);
              return true;
            }
            break;
          }
        }
        return super.onInterceptTouchEvent(event);
      }

      @Override
      public boolean onTouchEvent (MotionEvent event) {
        if (xgramDragging) {
          final float dy = event.getY() - xgramDownY;
          switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
              listener.xgramOnPanelDrag(EmojiLayout.this, dy, false);
              break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
              xgramDragging = false;
              listener.xgramOnPanelDrag(EmojiLayout.this, dy, true);
              break;
          }
          return true;
        }
        super.onTouchEvent(event);
        return true;
      }
    };
    // XGram M3E wave 2: the Emoji / Stickers / GIFs switch is a connected button group at the panel's bottom start
    final boolean xgramGroup = com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && this.allowMedia && !useDarkMode;
    if (useDarkMode) {
      headerView.setBackgroundColor(Theme.getColor(ColorId.filling, ThemeId.NIGHT_BLACK));
    } else if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // XGram: the tabs sit on the panel's own surfaceContainerLow, not on a lighter strip
      headerView.setBackground(new com.fahadali.xgram.appearance.XgramM3Composer.RoleDrawable(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_LOW));
      if (themeProvider != null) {
        themeProvider.addThemeInvalidateListener(headerView);
      }
    } else {
      ViewSupport.setThemedBackground(headerView, ColorId.filling, themeProvider);
    }
    headerView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, headerSize));

    // Emoji sections

    if (!animatedEmojiOnly) {
      ArrayList<EmojiSection> emojiSections = new ArrayList<>(2);
      emojiSections.add(new EmojiSection(this, EmojiSection.SECTION_EMOJI_TRENDING, R.drawable.outline_whatshot_24, R.drawable.baseline_whatshot_24).setMakeFirstTransparent());
      emojiSections.add(new EmojiSection(this, EmojiSection.SECTION_EMOJI_RECENT, R.drawable.baseline_access_time_24, R.drawable.baseline_watch_later_24)/*.setFactor(1f, false)*/.setMakeFirstTransparent().setOffsetHalf(false));

      ArrayList<EmojiSection> expandableSections = new ArrayList<>(6);
      expandableSections.add(new EmojiSection(this, EmojiSection.SECTION_EMOJI_SMILEYS, R.drawable.baseline_emoticon_outline_24, R.drawable.baseline_emoticon_24).setMakeFirstTransparent());
      expandableSections.add(new EmojiSection(this,  EmojiSection.SECTION_EMOJI_ANIMALS, R.drawable.deproko_baseline_animals_outline_24, R.drawable.deproko_baseline_animals_24));/*.setIsPanda(!useDarkMode)*/
      expandableSections.add(new EmojiSection(this,  EmojiSection.SECTION_EMOJI_FOOD, R.drawable.baseline_restaurant_menu_24, R.drawable.baseline_restaurant_menu_24));
      expandableSections.add(new EmojiSection(this,  EmojiSection.SECTION_EMOJI_TRAVEL, R.drawable.baseline_directions_car_24, R.drawable.baseline_directions_car_24));
      expandableSections.add(new EmojiSection(this,  EmojiSection.SECTION_EMOJI_SYMBOLS, R.drawable.deproko_baseline_lamp_24, R.drawable.deproko_baseline_lamp_filled_24));
      expandableSections.add(new EmojiSection(this,  EmojiSection.SECTION_EMOJI_FLAGS, R.drawable.deproko_baseline_flag_outline_24, R.drawable.deproko_baseline_flag_filled_24).setMakeFirstTransparent());

      emojiHeaderView = new EmojiHeaderView(getContext(), this, themeProvider, emojiSections, expandableSections, allowMedia, xgramGroup);
      emojiHeaderView.setSectionsOnClickListener(this);
      emojiHeaderView.setSectionsOnLongClickListener(this::onEmojiHeaderLongClick);
      emojiHeaderView.xgramEnableReorder(this); // XGram: hold and drag an emoji pack
      // XGram M3E: the backspace is a key at the end of the category row, not a circle over the emoji grid
      xgramBackspaceInHeader = com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && !useDarkMode;
      if (xgramBackspaceInHeader) {
        emojiHeaderView.xgramEnableBackspace(() -> {
          if (listener != null) {
            listener.onDeleteEmoji();
          }
        }, themeProvider);
        emojiHeaderView.xgramSetBackspaceVisible(xgramInputHasText(), false);
      }
      checkAllowPremiumFeatures();
      headerView.addView(emojiHeaderView);
    }


    // Media sections

    if (allowMedia || animatedEmojiOnly) {
      mediaSectionsView = new MediaHeaderView(getContext());
      mediaSectionsView.init(this, themeProvider, this, xgramGroup); // XGram: no emoji / GIF buttons next to the button group
      headerView.addView(mediaSectionsView);
    } else {
      mediaSectionsView = null;
    }

    // Shadow and etc

    shadowView = new ShadowView(getContext());
    if (themeProvider != null) {
      themeProvider.addThemeInvalidateListener(shadowView);
    }
    shadowView.setSimpleBottomTransparentShadow(true);
    FrameLayoutFix.LayoutParams params = FrameLayoutFix.newParams(shadowView.getLayoutParams().width, shadowView.getLayoutParams().height);
    params.topMargin = headerSize;
    shadowView.setLayoutParams(params);
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && !useDarkMode) {
      shadowView.setVisibility(View.GONE); // XGram: Material 3 Expressive surfaces have no shadow line
    }

    int position;
    if (allowMedia) {
      position = Settings.instance().getEmojiPosition();
      if (pager.getCurrentItem() != position) {
        pager.setCurrentItem(position, false);
      }
    } else {
      position = 0;
    }

    final int padding = Screen.dp(4);
    // XGram: with Expressive design the backspace / search button is an M3E FAB (56dp, 16dp corners, elevation
    // level 3) in the surface colors (surfaceContainerHigh, primary icon), 16dp from the edges. It is only the GIF
    // search there: the backspace is the category row's key (xgramBackspaceInHeader)
    final float circleSize = xgramCircleSize();
    final int circleBox = com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && !useDarkMode ? Screen.dp(circleSize) + padding * 2 : Screen.dp(23f) * 2 + padding * 2;
    params = FrameLayoutFix.newParams(circleBox, circleBox, Gravity.RIGHT | Gravity.BOTTOM);
    params.rightMargin = Screen.dp(16f) - padding;
    params.bottomMargin = Screen.dp(16f) - padding + extraBottomInsetWithoutKeyboard;

    circleButton = new CircleButton(getContext());
    if (themeProvider != null) {
      themeProvider.addThemeInvalidateListener(circleButton);
    }
    circleButton.setId(R.id.btn_circle);
    if (position == 0) {
      circleButton.init(R.drawable.baseline_backspace_24, -Screen.dp(BACKSPACE_OFFSET), circleSize, 4f, ColorId.circleButtonOverlay, ColorId.circleButtonOverlayIcon);
      setCircleVisible(hasLeftButton(), false, 0, 0);
    } else {
      circleButton.init(R.drawable.baseline_search_24, circleSize, 4f, ColorId.circleButtonOverlay, ColorId.circleButtonOverlayIcon);
      setCircleVisible(hasRightButton(), false, 0, 0);
    }
    circleButton.setOnClickListener(this);
    circleButton.setLayoutParams(params);
    updateCircleStyles();

    if (xgramGroup) {
      xgramTypeGroup = new com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup(getContext());
      xgramTypeGroup.setCallback(new com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.Callback() {
        @Override
        public void onEmojiTypeSelected (int type) {
          xgramOnTypeSelected(type);
        }

        @Override
        public void onEmojiTypeLongPressed (int type, @NonNull android.graphics.Rect bounds) {
          xgramShowTypeTooltip(type, bounds); // icon-only segments (docked, or a very narrow row)
        }
      });
      // A full-width row right under the section tabs, over the top of the grids: tucked 1dp under them (they are
      // higher and opaque), so no seam opens between their edges
      FrameLayoutFix.LayoutParams groupParams = FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.ROW_HEIGHT_DP) + Screen.dp(1f), Gravity.TOP);
      groupParams.topMargin = headerSize - Screen.dp(1f);
      xgramTypeGroup.setLayoutParams(groupParams);
      if (themeProvider != null) {
        themeProvider.addThemeInvalidateListener(xgramTypeGroup);
      }
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
        // The tabs draw over the switch's row (raised, without a shadow of their own), so it hides by sliding up
        // behind them
        headerView.setOutlineProvider(null);
        headerView.setTranslationZ(Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.ELEVATION_3) + Screen.dp(1f));
      }
      xgramTypeGroup.setSelectedType(xgramContentType(), false);
      xgramApplyGridInsets(); // pages made before the toolbar existed start clear of it too
    } else {
      xgramTypeGroup = null;
    }

    addView(pager);
    addView(headerView);
    addView(shadowView);
    addView(circleButton);
    if (xgramTypeGroup != null) {
      addView(xgramTypeGroup);
    }

    checkBackground();
    // NewEmoji.instance().loadAllEmoji();

    setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
  }

  private int extraBottomInset, extraBottomInsetWithoutKeyboard;

  public void setExtraBottomInset (int extraBottomInset, int extraBottomInsetWithoutKeyboard) {
    if (this.extraBottomInset != extraBottomInset || this.extraBottomInsetWithoutKeyboard != extraBottomInsetWithoutKeyboard) {
      this.extraBottomInset = extraBottomInset;
      this.extraBottomInsetWithoutKeyboard = extraBottomInsetWithoutKeyboard;
      if (adapter != null) {
        for (int i = 0; i < adapter.cachedItems.size(); i++) {
          ViewController<?> controller = adapter.cachedItems.valueAt(i);
          controller.setBottomInset(extraBottomInset, extraBottomInsetWithoutKeyboard);
        }
      }
      if (circleButton != null) {
        Views.setBottomMargin(circleButton, Screen.dp(16f) - Screen.dp(4f) + extraBottomInsetWithoutKeyboard);
      }
    }
  }

  public void setAllowMedia (boolean allowMedia) {
    if (this.allowMedia != allowMedia) {
      this.allowMedia = allowMedia;

      if (pager.getCurrentItem() != 0) {
        this.pager.setCurrentItem(0, false);
      }
      this.mediaSectionsView.setVisibility(allowMedia ? VISIBLE : INVISIBLE);
      this.emojiHeaderView.setAllowMedia(allowMedia);
      this.adapter.allowMedia = allowMedia;
      this.adapter.notifyDataSetChanged();
      if (xgramTypeGroup != null) {
        xgramTypeGroup.setVisibility(allowMedia && !isOptimizedForDisplayMessageOptionsWindow ? VISIBLE : GONE); // XGram
        xgramResetTypeGroup();
        xgramApplyGridInsets();
        requestLayout(); // the docked switch's room in the tab row
      }
    }
  }

  private boolean xgramThemeListener;

  // XGram M3E: Emoji / Stickers / GIFs as a connected button group (com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup)
  // in a full-width row right under the section tabs, over the grids. It moves up with the tabs as they hide, and
  // hides itself on scroll down and comes back on scroll up or at the top of a grid (its own spring). The grids start
  // that much lower (their top spacer, MediaStickersAdapter.xgramSetTopClearance, and the GIF grid's first row).

  private @Nullable com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup xgramTypeGroup;

  private float xgramCircleSize () {
    return com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && !useDarkMode ? 56f : 46f;
  }

  /** XGram M3E: how much further down the emoji, sticker and GIF grids start, clear of the floating toolbar. 0 without it. */
  public int xgramGridTopClearance () {
    if (xgramTypeGroup == null || !allowMedia || isOptimizedForDisplayMessageOptionsWindow || xgramDocked) {
      return 0;
    }
    return Screen.dp(com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.CONTENT_CLEARANCE_DP);
  }

  private void xgramApplyTopClearance (@Nullable ViewController<?> c) {
    final int clearance = xgramGridTopClearance();
    if (c instanceof EmojiListController) {
      ((EmojiListController) c).xgramSetTopClearance(clearance);
    } else if (c instanceof EmojiMediaListController) {
      ((EmojiMediaListController) c).xgramSetTopClearance(clearance);
    }
  }

  private void xgramApplyGridInsets () {
    if (adapter == null) {
      return;
    }
    for (int i = 0; i < adapter.cachedItems.size(); i++) {
      xgramApplyTopClearance(adapter.cachedItems.valueAt(i));
    }
  }

  // XGram: the toolbar follows the scroll direction of the grid in view (past the touch slop), and shows at its top

  private int xgramScrollY = Integer.MIN_VALUE;
  private float xgramScrollTravel;
  private boolean xgramScrollingDown;

  private boolean xgramAtTop (int scrollY) {
    return scrollY <= Screen.dp(4f);
  }

  private void xgramShowTypeGroup () {
    xgramScrollTravel = 0;
    if (xgramTypeGroup != null) {
      xgramTypeGroup.setHidden(false, true);
    }
  }

  /** The grid in view is at {@code scrollY} now (the scroll positions EmojiLayout follows for the header). */
  private void xgramTrackScroll (int scrollY) {
    if (xgramTypeGroup == null) {
      return;
    }
    final int prevScrollY = xgramScrollY;
    xgramScrollY = scrollY;
    if (xgramAtTop(scrollY)) {
      xgramShowTypeGroup();
    } else if (prevScrollY != Integer.MIN_VALUE) {
      xgramApplyScrollDelta(scrollY - prevScrollY);
    }
  }

  /** XGram: the GIF grid scrolled by {@code dy} (EmojiLayout only knows its scroll position near its top). */
  public void xgramOnScrolledBy (int dy) {
    if (ignoreMovement || scrollState != ViewPager.SCROLL_STATE_IDLE) {
      return;
    }
    xgramApplyScrollDelta(dy);
  }

  private void xgramApplyScrollDelta (int dy) {
    if (xgramTypeGroup == null || dy == 0) {
      return;
    }
    final boolean down = dy > 0;
    if (down != xgramScrollingDown) {
      xgramScrollingDown = down;
      xgramScrollTravel = 0;
    }
    xgramScrollTravel = Math.min(xgramScrollTravel + Math.abs(dy), Screen.getTouchSlop() * 4f);
    if (xgramScrollTravel >= Screen.getTouchSlop()) {
      xgramTypeGroup.setHidden(down, true);
    }
  }

  /** A new scroll position to follow from (another page or section, or after a jump): no direction yet. */
  private void xgramResetScrollTracking (int scrollY) {
    xgramScrollY = scrollY;
    xgramScrollTravel = 0;
    if (xgramAtTop(scrollY)) {
      xgramShowTypeGroup();
    }
  }

  // XGram M3E: one owner for the switch's pill. A tap moves it once, at the tap, straight to the tapped segment, and
  // the tapped type stays the target (xgramPendingType) until the content rests there or the user takes over: until
  // then nothing the content reports (the page change, the media page's section slide and its end) can move it. A
  // tap writes Settings first, so a page built later opens on the target. Content-driven changes (Trending, a sticker
  // set, GIFs gone) move the pill once, at the start of their slide or cut. A finger dragging the pager owns it while
  // it drags (xgramDragFollow). Debug builds log every step under the tag XgramSwitch.

  private static final int XGRAM_TYPE_EMOJI = com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.TYPE_EMOJI;
  private static final int XGRAM_TYPE_STICKERS = com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.TYPE_STICKERS;
  private static final int XGRAM_TYPE_GIFS = com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.TYPE_GIFS;

  private int xgramPendingType = -1;
  private boolean xgramDragFollow, xgramResetOnIdle, xgramDocked;

  private static void xgramLog (String s) {
    if (org.thunderdog.challegram.BuildConfig.DEBUG) {
      android.util.Log.d("XgramSwitch", s);
    }
  }

  private static @EmojiMediaType int xgramMediaTypeOf (int type) {
    return type == XGRAM_TYPE_EMOJI ? EmojiMediaType.EMOJI : type == XGRAM_TYPE_GIFS ? EmojiMediaType.GIF : EmojiMediaType.STICKER;
  }

  /** XGram: the media page, once it has its view and a section (null while it is not built). */
  private @Nullable EmojiMediaListController xgramMedia () {
    ViewController<?> c = adapter != null ? adapter.getCachedItem(1) : null;
    return c instanceof EmojiMediaListController && ((EmojiMediaListController) c).xgramIsReady() ? (EmojiMediaListController) c : null;
  }

  /** XGram: Stickers or GIFs: where the media page is or is going (Settings, which it opens on, before it exists). */
  private int xgramMediaPageType () {
    EmojiMediaListController m = xgramMedia();
    int section = m != null ? m.getMediaSection() : Settings.instance().getEmojiMediaSection();
    return section == EmojiMediaType.GIF ? XGRAM_TYPE_GIFS : XGRAM_TYPE_STICKERS;
  }

  /** XGram: the type the content shows, from destinations only (the pager's target page, the section slide's end). */
  private int xgramContentType () {
    return pager.getCurrentItem() == 0 ? XGRAM_TYPE_EMOJI : xgramMediaPageType();
  }

  /** XGram: the pill follows the content, unless a tap or a finger owns it. */
  private void xgramUpdateTypeGroup (boolean animated) {
    if (xgramTypeGroup == null || pager == null || adapter == null) {
      return;
    }
    if (xgramPendingType != -1 || xgramDragFollow) {
      xgramLog("content ignored: pending " + xgramPendingType);
      return;
    }
    xgramTypeGroup.setSelectedType(xgramContentType(), animated);
  }

  private void xgramResetTypeGroup () {
    xgramPendingType = -1;
    xgramDragFollow = false;
    if (xgramTypeGroup != null && pager != null && adapter != null) {
      xgramTypeGroup.setSelectedType(xgramContentType(), false);
    }
  }

  private void xgramClearPending (String why) {
    if (xgramPendingType != -1) {
      xgramLog("pending " + xgramPendingType + " cleared: " + why);
      xgramPendingType = -1;
    }
  }

  public boolean xgramHasTypeGroup () {
    return xgramTypeGroup != null;
  }

  private static boolean xgramAnimationsOn () {
    return !Settings.instance().needReduceMotion() && (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O || android.animation.ValueAnimator.areAnimatorsEnabled());
  }

  /** XGram: the media page is on screen and at rest, so a section change there can slide. */
  public boolean xgramMediaPageIdleOnScreen () {
    return pager != null && pager.getCurrentItem() == 1 && scrollState == ViewPager.SCROLL_STATE_IDLE && Math.abs(currentPageFactor - 1f) < .001f && xgramAnimationsOn();
  }

  /** XGram: how much of the grids' top clearance the switch covers right now (less while it hides). */
  public int xgramVisibleClearance () {
    final int clearance = xgramGridTopClearance();
    return clearance == 0 ? 0 : Math.round(clearance * (1f - xgramTypeGroup.getHideFraction()));
  }

  /** XGram: where the section tabs look for the grid's current section: below the tabs' middle and the switch. */
  public int xgramSectionProbe () {
    return getHeaderSize() / 2 + xgramVisibleClearance();
  }

  // XGram: Swipe between emoji categories (Messages > Gestures, com.fahadali.xgram.chats.XgramEmojiCategorySwipe on the
  // emoji page's grid). It acts only with the emoji page at rest on screen and its grid showing (not Trending).

  /** XGram: the category tabs have icons for the custom emoji packs (Premium's row), so a swipe steps into them. */
  public boolean xgramPackTabsShown () {
    return emojiHeaderView != null && emojiHeaderView.xgramIsPremium();
  }

  public boolean xgramCanSwipeEmojiCategories () {
    if (animatedEmojiOnly || pager == null || adapter == null || !com.fahadali.xgram.XgramSettings.instance().emojiCategorySwipe()) {
      return false;
    }
    if (pager.getCurrentItem() != 0 || scrollState != ViewPager.SCROLL_STATE_IDLE || currentPageFactor != 0f) {
      return false;
    }
    final ViewController<?> c = adapter.getCachedItem(0);
    return c instanceof EmojiListController && ((EmojiListController) c).xgramCanSwipeCategories();
  }

  /**
   * XGram: a swipe toward the previous emoji category starting at ({@code x}, {@code y}), in this layout, is the grid's
   * and not the back swipe's: there is such a category, and it starts on the grid (below the tabs and the switch),
   * away from the screen's left edge, where the back swipe still starts. The chat asks before it lets a back swipe
   * start on the emoji panel.
   */
  public boolean xgramCategorySwipeTakesBackSwipe (float x, float y) {
    if (x <= Screen.dp(com.fahadali.xgram.chats.XgramEmojiCategorySwipe.BACK_EDGE_DP) || y < getHeaderBottom() - Screen.dp(12f) || !xgramCanSwipeEmojiCategories()) {
      return false;
    }
    final ViewController<?> c = adapter.getCachedItem(0);
    return c instanceof EmojiListController && ((EmojiListController) c).xgramHasEmojiCategory(-1);
  }

  /** XGram: a category swipe jumps: as a tap on the category's icon (the switch's row comes back, the chat's action). */
  public void xgramOnEmojiCategorySwiped () {
    final int prevSection = getCurrentEmojiSection();
    if (xgramTypeGroup != null) {
      xgramClearPending("category swipe");
      xgramShowTypeGroup();
    }
    if (headerHideFactor != 0f) {
      // XGram: the tabs come back with the jump (it ignores the grid's movement), so the lit category shows and the
      // title lands under them, not under a gap where the hidden tabs were
      moveHeaderImpl(0f, true);
    }
    if (listener != null) {
      listener.onSectionSwitched(this, EmojiMediaType.EMOJI, prevSection);
    }
  }

  /**
   * XGram: a swipe past the last emoji category that the pager sat out (XgramEmojiCategorySwipe): Stickers or GIFs,
   * as the row's switch opens them. False where there is no such page.
   */
  public boolean xgramSwipeToMediaPage () {
    if (!allowMedia || animatedEmojiOnly || pager == null || adapter == null || adapter.getCount() < 2 || pager.getCurrentItem() != 0 || scrollState != ViewPager.SCROLL_STATE_IDLE) {
      return false;
    }
    final int prevSection = getCurrentEmojiSection();
    if (xgramTypeGroup != null) {
      xgramClearPending("category swipe");
    }
    pager.setCurrentItem(1, true);
    if (listener != null) {
      listener.onSectionSwitched(this, getCurrentMediaEmojiSection(), prevSection);
    }
    return true;
  }

  /**
   * XGram: Swipe between Stickers and GIFs, on the media page's grids (com.fahadali.xgram.chats.XgramEmojiCategorySwipe
   * with GIFs as the stickers grid's next category and Stickers as the GIF grid's previous one). It switches as a tap on
   * the switch does. A swipe from Stickers toward Emoji stays the pager's. Only with the media page at rest on screen,
   * the switch shown, and the grid's own section showing (not Trending, not mid slide).
   */
  public com.fahadali.xgram.chats.XgramEmojiCategorySwipe.Delegate xgramMediaSwipeDelegate (final boolean gifs) {
    return new com.fahadali.xgram.chats.XgramEmojiCategorySwipe.Delegate() {
      @Override
      public boolean canSwipeCategories () {
        if (xgramTypeGroup == null || !allowMedia || animatedEmojiOnly || pager == null || adapter == null) {
          return false;
        }
        if (pager.getCurrentItem() != 1 || scrollState != ViewPager.SCROLL_STATE_IDLE || Math.abs(currentPageFactor - 1f) >= .001f) {
          return false;
        }
        final EmojiMediaListController media = xgramMedia();
        return media != null && media.xgramIsSectionSettled() && !media.xgramIsTrending() &&
          media.getMediaSection() == (gifs ? EmojiMediaType.GIF : EmojiMediaType.STICKER);
      }

      @Override
      public boolean hasCategory (int step) {
        return gifs ? step < 0 : step > 0;
      }

      @Override
      public void showCategory (int step) {
        xgramOnTypeSelected(gifs ? XGRAM_TYPE_STICKERS : XGRAM_TYPE_GIFS);
      }

      @Override
      public boolean showNextPage () {
        return false;
      }
    };
  }

  private void xgramOnTypeSelected (int type) {
    if (xgramTypeGroup == null || pager == null || adapter == null || !allowMedia) {
      return;
    }
    if (scrollState == ViewPager.SCROLL_STATE_DRAGGING) {
      return; // a finger owns the pager
    }
    final EmojiMediaListController media = xgramMedia();
    if (type == xgramTypeGroup.getSelectedType() && !xgramDragFollow) {
      if (type == XGRAM_TYPE_STICKERS && xgramPendingType == -1 && pager.getCurrentItem() == 1 && scrollState == ViewPager.SCROLL_STATE_IDLE && media != null && media.xgramIsTrending()) {
        media.showStickers(); // back from Trending (content-driven: the pill is there already)
      }
      return;
    }
    if (type == XGRAM_TYPE_GIFS && media != null && media.xgramGifAvailability() == 0) {
      // No saved GIFs: the GIF search, decided before anything moves
      if (listener != null) {
        listener.onSearchRequested(this, false);
      }
      return;
    }
    final int prevSection = getCurrentEmojiSection();
    final int page = type == XGRAM_TYPE_EMOJI ? 0 : 1;
    final boolean wasSettling = scrollState == ViewPager.SCROLL_STATE_SETTLING;
    xgramDragFollow = false;
    xgramPendingType = type;
    xgramLog("tap " + type + ": page " + pager.getCurrentItem() + " -> " + page + ", section " + (media != null ? media.getMediaSection() : -1));
    Settings.instance().setEmojiPosition(page);
    if (page == 1) {
      Settings.instance().setEmojiMediaSection(xgramMediaTypeOf(type));
    }
    xgramTypeGroup.setSelectedType(type, true); // the only pill move of this tap
    if (page == 1 && media != null) {
      media.xgramShowSection(xgramMediaTypeOf(type), !xgramMediaPageIdleOnScreen());
    }
    if (pager.getCurrentItem() != page) {
      pager.setCurrentItem(page, true);
    }
    if (wasSettling) {
      xgramRearmAffectHeight(page);
    }
    if (listener != null) {
      listener.onSectionSwitched(this, xgramMediaTypeOf(type), prevSection);
    }
    xgramShowTypeGroup();
    xgramCheckPendingSettled(false);
  }

  /** XGram: the tapped type stops being the target once the content rests on it (or the pager rests elsewhere). */
  private void xgramCheckPendingSettled (boolean pagerIdle) {
    if (xgramTypeGroup == null || xgramPendingType == -1 || scrollState != ViewPager.SCROLL_STATE_IDLE) {
      return;
    }
    final int page = xgramPendingType == XGRAM_TYPE_EMOJI ? 0 : 1;
    if (pager.getCurrentItem() != page) {
      if (pagerIdle) {
        xgramClearPending("pager rests elsewhere");
        xgramUpdateTypeGroup(true);
      }
      return;
    }
    if (page == 1) {
      EmojiMediaListController m = xgramMedia();
      if (m == null || !m.xgramIsSectionSettled()) {
        return;
      }
    }
    xgramClearPending("settled");
    xgramUpdateTypeGroup(true); // moves the pill only if the content ended elsewhere (GIFs that arrived empty)
  }

  /** XGram: the tabs follow the grid the pager now goes to, from where they are (a retarget mid-settle). */
  private void xgramRearmAffectHeight (int targetPage) {
    if (!affectHeight) {
      return;
    }
    final float remaining = Math.abs(targetPage - currentPageFactor);
    if (remaining < .01f) {
      return;
    }
    fromHeightHideFactor = headerHideFactor;
    fromPageFactor = currentPageFactor;
    heightFactorDiff = (getDesiredPageFactor(targetPage) - headerHideFactor) / remaining;
  }

  /**
   * XGram: the media page starts showing {@code nextType} (a slide, or a cut). A content-driven change moves the
   * pill now, with the content; on screen the tabs come back with a slide to a grid at its top (no snap at its end),
   * and a cut resets the scroll state now or once the pager rests.
   */
  public void xgramOnMediaSectionMoving (@EmojiMediaType int nextType, int nextScrollY, boolean slide) {
    if (xgramTypeGroup == null || pager == null) {
      return;
    }
    xgramLog((slide ? "slide" : "cut") + " to " + nextType + (xgramPendingType != -1 ? " (tap pending)" : ""));
    if (xgramPendingType == -1) {
      xgramUpdateTypeGroup(true);
    }
    if (pager.getCurrentItem() != 1) {
      return; // off screen: onPageSelected does the button and the scroll state
    }
    if (slide) {
      if (scrollState == ViewPager.SCROLL_STATE_IDLE && headerHideFactor > 0f && nextScrollY - headerHideFactor * getHeaderSize() < 0) {
        if (hideAnimator == null) {
          hideAnimator = new FactorAnimator(HIDE_ANIMATOR, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 210L, headerHideFactor);
        } else {
          hideAnimator.forceFactor(headerHideFactor);
        }
        com.fahadali.xgram.appearance.XgramAppMotion.use(hideAnimator, com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT, true);
        hideAnimator.animateTo(0f);
      }
    } else if (scrollState == ViewPager.SCROLL_STATE_IDLE) {
      resetScrollState(false);
    } else {
      xgramResetOnIdle = true;
      xgramRearmAffectHeight(1);
    }
  }

  /** XGram: the end of a media section slide reports the switch, unless a tap did (one report per tap). */
  public boolean xgramShouldReportSectionSwitch () {
    return xgramTypeGroup == null || xgramPendingType == -1;
  }

  /** XGram: a media section slide is over (it ended or turned back). */
  public void xgramOnMediaSectionSettled () {
    if (xgramTypeGroup == null) {
      return;
    }
    if (xgramPendingType != -1) {
      xgramCheckPendingSettled(false);
    } else {
      xgramUpdateTypeGroup(true);
    }
  }

  /** XGram: the saved GIFs loaded empty: a GIFs tap still waiting opens the GIF search instead. */
  public void xgramOnGifsUnavailable () {
    if (xgramTypeGroup != null && xgramPendingType == XGRAM_TYPE_GIFS) {
      xgramClearPending("no GIFs");
      if (listener != null) {
        listener.onSearchRequested(this, false);
      }
    }
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    if (xgramTypeGroup != null) {
      xgramResetTypeGroup(); // XGram: no tap outlives the panel
    }
  }

  // XGram M3E: on a panel 600dp or wider (the inner screen without two panes, a landscape cover) the switch docks in
  // the tab row, at its end, where a short panel cannot spare a band: a 168dp zone over the tab row (raised past it,
  // filled with its surface, so the media strip slides in under it), the tab strips ending 168dp short of the edge, and
  // the grids at their usual top. Narrower panels have the row under the tabs. Laid out from onMeasure, before the
  // children measure: only the layout params' fields change (no setLayoutParams during a measure pass).

  private void xgramUpdatePlacement (int width) {
    if (xgramTypeGroup == null || width <= 0) {
      return;
    }
    final boolean docked = width >= Screen.dp(com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.DOCKED_MIN_PANEL_DP);
    final boolean rtl = Lang.rtl();
    final int headerSize = getHeaderSize();
    final int zoneWidth = Screen.dp(com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.DOCKED_ZONE_WIDTH_DP);
    final FrameLayoutFix.LayoutParams params = (FrameLayoutFix.LayoutParams) xgramTypeGroup.getLayoutParams();
    if (docked) {
      params.width = zoneWidth;
      params.height = headerSize;
      params.gravity = Gravity.TOP | (rtl ? Gravity.LEFT : Gravity.RIGHT);
      params.topMargin = 0;
    } else {
      params.width = ViewGroup.LayoutParams.MATCH_PARENT;
      params.height = Screen.dp(com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.ROW_HEIGHT_DP) + Screen.dp(1f); // tucked 1dp under the tabs
      params.gravity = Gravity.TOP;
      params.topMargin = headerSize - Screen.dp(1f);
    }
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
      // Docked: above the tab row (no outline, so no shadow); the row: under it, so it hides behind the tabs
      xgramTypeGroup.setTranslationZ(docked ? headerView.getTranslationZ() + Screen.dp(1f) : 0f);
    }
    final int inset = docked && xgramTypeGroup.getVisibility() == VISIBLE ? zoneWidth : 0;
    boolean insetChanged = xgramSetStripInset(emojiHeaderView, inset, rtl);
    insetChanged |= xgramSetStripInset(mediaSectionsView, inset, rtl);
    if (insetChanged) {
      headerView.forceLayout();
      xgramPositionsStale = true;
    }
    if (docked != xgramDocked) {
      xgramDocked = docked;
      xgramTypeGroup.setPlacement(docked ? com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.PLACEMENT_DOCKED : com.fahadali.xgram.appearance.XgramW2EmojiTypeGroup.PLACEMENT_ROW);
      post(this::xgramApplyGridInsets); // the grids' top clearance (none docked), outside the measure pass
    }
  }

  /** The tab strips' slide offsets (their measured widths) are stale once their margins changed. */
  private boolean xgramPositionsStale;

  private static boolean xgramSetStripInset (@Nullable View strip, int inset, boolean rtl) {
    if (strip == null || !(strip.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) {
      return false;
    }
    final ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) strip.getLayoutParams();
    final int left = rtl ? inset : 0, right = rtl ? 0 : inset;
    if (params.leftMargin == left && params.rightMargin == right) {
      return false;
    }
    params.leftMargin = left;
    params.rightMargin = right;
    strip.forceLayout();
    return true;
  }

  private void xgramShowTypeTooltip (int type, @NonNull android.graphics.Rect bounds) {
    if (xgramTypeGroup == null || parentController == null) {
      return;
    }
    final int labelRes = type == XGRAM_TYPE_EMOJI ? R.string.XgramW2EmojiTypeEmoji : type == XGRAM_TYPE_GIFS ? R.string.GIFs : R.string.Stickers;
    final android.graphics.Rect target = new android.graphics.Rect(bounds);
    UI.getContext(getContext()).tooltipManager().builder(xgramTypeGroup).locate((v, outRect) -> outRect.set(target)).show(parentController.tdlib(), labelRes).hideDelayed();
  }

  private void checkBackground () {
    xgramDockedCorners = false;
    if (!useDarkMode && !isOptimizedForDisplayMessageOptionsWindow && com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // XGram: Material 3 Expressive panel: surfaceContainerLow with 28dp top corners, the header clipped to them
      com.fahadali.xgram.appearance.XgramExpressive.MorphDrawable panel = new com.fahadali.xgram.appearance.XgramExpressive.MorphDrawable(0, com.fahadali.xgram.appearance.XgramExpressive.CORNER_NONE, com.fahadali.xgram.appearance.XgramExpressive.CORNER_NONE);
      panel.setColorRole(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_LOW);
      panel.setCorners(com.fahadali.xgram.appearance.XgramExpressive.CORNER_XL, com.fahadali.xgram.appearance.XgramExpressive.CORNER_XL, 0f, 0f);
      setBackground(panel);
      // Docked under the composer, the corners are not cut out (the chat would show through them) but filled with
      // the composer's color on top of the children (xgramDrawDockedCorners), so the two read as one surface
      xgramDockedCorners = xgramDockedRole >= 0;
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
        setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        setClipToOutline(!xgramDockedCorners);
      }
      if (themeProvider != null && !xgramThemeListener) {
        xgramThemeListener = true;
        themeProvider.addThemeInvalidateListener(this);
      }
      return;
    } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP && getClipToOutline()) {
      setClipToOutline(false);
    }
    if (useDarkMode) {
      setBackgroundColor(Theme.getColor(ColorId.chatKeyboard, ThemeId.NIGHT_BLACK));
    } else {
      ViewSupport.setThemedBackground(this, isOptimizedForDisplayMessageOptionsWindow ? ColorId.filling : ColorId.chatKeyboard, themeProvider);
    }
  }

  // XGram M3E: the panel docked right under the chat composer. Its 28dp top corners used to be cut out of the view,
  // so each one showed a wedge of the chat behind the panel under the full-width composer bar. Docked, the wedges
  // are filled with the composer's own color role instead (drawn over the children, which they clip like the
  // outline did), so the composer and the emoji / sticker / GIF panel read as one surface in light, dark and pure
  // black, also while the panel opens, closes or gives way to the keyboard (the wedges move with the panel).

  private int xgramDockedRole = -1;
  private boolean xgramDockedCorners;
  private @Nullable android.graphics.Path xgramCornerPath;
  private @Nullable android.graphics.Paint xgramCornerPaint;
  private @Nullable android.graphics.RectF xgramCornerOval;
  private int xgramCornerWidth = -1;
  private float xgramCornerRadius = -1f;

  /** The panel sits right under a bar filled with {@code colorRole} (an XgramExpressive role), or -1 for none. */
  public void xgramSetDockedUnder (int colorRole) {
    if (this.xgramDockedRole != colorRole) {
      this.xgramDockedRole = colorRole;
      if (headerView != null) {
        checkBackground();
      }
      invalidate();
    }
  }

  @Override
  protected void dispatchDraw (android.graphics.Canvas c) {
    super.dispatchDraw(c);
    if (xgramDockedCorners) {
      xgramDrawDockedCorners(c);
    }
  }

  private void xgramDrawDockedCorners (android.graphics.Canvas c) {
    final int width = getWidth();
    final float radius = Math.min(Screen.dpf(com.fahadali.xgram.appearance.XgramExpressive.CORNER_XL), width / 2f);
    if (width <= 0 || radius <= 0f) {
      return;
    }
    if (xgramCornerPath == null || xgramCornerPaint == null || xgramCornerOval == null) {
      xgramCornerPath = new android.graphics.Path();
      xgramCornerPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
      xgramCornerOval = new android.graphics.RectF();
      xgramCornerWidth = -1;
    }
    if (xgramCornerWidth != width || xgramCornerRadius != radius) {
      // Rebuilt on size changes only: the two corner wedges outside the 28dp arcs
      xgramCornerWidth = width;
      xgramCornerRadius = radius;
      final android.graphics.Path path = xgramCornerPath;
      final android.graphics.RectF oval = xgramCornerOval;
      path.rewind();
      path.moveTo(0f, 0f);
      path.lineTo(radius, 0f);
      oval.set(0f, 0f, radius * 2f, radius * 2f);
      path.arcTo(oval, 270f, -90f, false);
      path.close();
      path.moveTo(width, 0f);
      path.lineTo(width - radius, 0f);
      oval.set(width - radius * 2f, 0f, width, radius * 2f);
      path.arcTo(oval, 270f, 90f, false);
      path.close();
    }
    xgramCornerPaint.setColor(com.fahadali.xgram.appearance.XgramExpressive.color(xgramDockedRole));
    c.drawPath(xgramCornerPath, xgramCornerPaint);
  }

  public void setAllowPremiumFeatures (boolean allowPremiumFeatures) {
    this.allowPremiumFeatures = allowPremiumFeatures;
    checkAllowPremiumFeatures();
  }

  private void checkAllowPremiumFeatures () {
    if (emojiHeaderView != null && parentController != null) {
      emojiHeaderView.setIsPremium((allowPremiumFeatures || parentController.tdlib().hasPremium()) && !classicEmojiOnly, false);
    }
  }

  public void onTextChanged (CharSequence charSequence) {
    if (xgramBackspaceInHeader) {
      // XGram: the category row's backspace key, whatever the page (it slides away with the emoji tabs)
      if (emojiHeaderView != null) {
        emojiHeaderView.xgramSetBackspaceVisible(charSequence.length() > 0, getVisibility() == View.VISIBLE);
      }
      return;
    }
    if (pager.getCurrentItem() == 0) {
      setCircleVisible(charSequence.length() > 0, true, R.drawable.baseline_backspace_24, -Screen.dp(BACKSPACE_OFFSET));
    }
  }

  private static final float BACKSPACE_OFFSET = 1.5f;

  private static final int CIRCLE_ANIMATOR = 1;
  private FactorAnimator circleAnimator;

  private boolean isCircleButtonVisible = true;
  private float circleFactor = 1f;

  private void setCircleVisible (boolean isVisible, boolean animated, @DrawableRes int resourceIfNotVisible, int offsetLeft) {
    if (this.isCircleButtonVisible != isVisible) {
      if (isVisible && resourceIfNotVisible != 0) {
        circleButton.setIcon(resourceIfNotVisible, offsetLeft);
      }
      this.isCircleButtonVisible = isVisible;
      setCircleFactor(isVisible ? 1f : 0f, animated);
    }
  }

  public void setCircleVisible (boolean isVisible, boolean isSearch) {
    if (!isSearch && isVisible && xgramBackspaceInHeader) {
      return; // XGram: no backspace circle with Expressive design (the category row has the key)
    }
    if (!isSearch || !noInlineSearch) {
      setCircleVisible(isVisible, true, isSearch ? R.drawable.baseline_search_24 : R.drawable.baseline_backspace_24, isSearch ? 0 : -Screen.dp(BACKSPACE_OFFSET));
    }
  }

  private boolean isOptimizedForDisplayMessageOptionsWindow;

  public void optimizeForDisplayMessageOptionsWindow (boolean needOptimize) {
    isOptimizedForDisplayMessageOptionsWindow = needOptimize;
    optimizeForDisplayTextFormattingLayout(needOptimize);
    checkBackground();
    xgramClearPending("message options"); // XGram
    xgramApplyGridInsets(); // XGram: no floating toolbar there, so no top clearance
  }

  public void optimizeForDisplayTextFormattingLayout (boolean needOptimize) {
    int visibility = needOptimize ? GONE : VISIBLE;
    if (headerView != null) headerView.setVisibility(needOptimize ? INVISIBLE : VISIBLE);
    if (shadowView != null) shadowView.setVisibility(visibility);
    if (pager != null) pager.setVisibility(visibility);
    if (circleButton != null) circleButton.setVisibility(visibility);
    if (xgramTypeGroup != null) xgramTypeGroup.setVisibility(allowMedia ? visibility : GONE); // XGram
  }

  public int getCurrentItem () {
    return pager.getCurrentItem();
  }

  private void setCircleFactor (float toFactor, boolean animated) {
    if (this.circleFactor != toFactor && animated && getVisibility() == View.VISIBLE) {
      if (circleAnimator == null) {
        circleAnimator = new FactorAnimator(CIRCLE_ANIMATOR, this, AnimatorUtils.OVERSHOOT_INTERPOLATOR, 210, circleFactor);
      }

      if (toFactor == 1f && circleFactor == 0f) {
        circleAnimator.setInterpolator(AnimatorUtils.OVERSHOOT_INTERPOLATOR);
        circleAnimator.setDuration(210L);
      } else {
        circleAnimator.setInterpolator(AnimatorUtils.DECELERATE_INTERPOLATOR);
        circleAnimator.setDuration(100L);
      }

      circleAnimator.animateTo(toFactor);
    } else {
      if (circleAnimator != null) {
        circleAnimator.forceFactor(toFactor);
      }
      setCircleFactor(toFactor);
    }
  }

  private static final float MIN_SCALE = .6f;

  private void setCircleFactor (float factor) {
    if (this.circleFactor != factor) {
      this.circleFactor = factor;
      updateCircleStyles();
    }
  }

  private void updateCircleStyles () {
    if (circleButton != null) {
      float factor = circleFactor;
      final float scale = MIN_SCALE + (1f - MIN_SCALE) * factor;
      final float alpha = Math.min(1f, Math.max(0f, factor));
      circleButton.setAlpha(alpha);
      circleButton.setScaleX(scale);
      circleButton.setScaleY(scale);
    }
  }

  public void setShowRecents (boolean showRecents) {
    mediaSectionsView.setShowRecents(showRecents);
  }

  public void setShowFavorite (boolean showFavorite) {
    mediaSectionsView.setShowFavorite(showFavorite);
  }

  public void setStickerSets (ArrayList<TGStickerSetInfo> stickers, boolean showFavorite, boolean showRecents) {
    setStickerSets(stickers, showFavorite, showRecents, false, false);
  }

  public void setStickerSets (ArrayList<TGStickerSetInfo> stickers, boolean showFavorite, boolean showRecents, boolean showTrending, boolean isFound) {
    mediaSectionsView.setStickerSets(stickers, showFavorite, showRecents, showTrending, isFound);
  }

  public void setEmojiPacks (ArrayList<TGStickerSetInfo> stickers) {
    if (emojiHeaderView != null) {
      emojiHeaderView.setStickerSets(stickers);
    }
  }

  public void invalidateStickerSets () {
    mediaSectionsView.invalidateStickerSets();
  }

  private void scrollToStickerSet (@NonNull TGStickerSetInfo stickerSet) {
    if (animatedEmojiOnly) {
      ViewController<?> c = adapter.getCachedItem(0);
      if (c != null) {
        ((EmojiStatusListController) c).showStickerSet(stickerSet);
      }
      return;
    }

    if (stickerSet.isEmoji()) {
      ViewController<?> c = adapter.getCachedItem(0);
      if (c != null) {
        ((EmojiListController) c).showStickerSet(stickerSet);
      }
      return;

    }

    ViewController<?> c = adapter.getCachedItem(1);
    if (c != null) {
      ((EmojiMediaListController) c).showStickerSet(stickerSet);
    }
  }

  private void scrollToEmojiSection (int sectionIndex) {
    ViewController<?> c = adapter.getCachedItem(0);
    if (c != null && !animatedEmojiOnly) {
      ((EmojiListController) c).showEmojiSection(sectionIndex);
    }
  }

  public boolean setEmojiStatus (View view, TGStickerObj sticker, long expirationDate) {
    return listener != null && listener.onSetEmojiStatus(view, sticker, new TdApi.EmojiStatus(new TdApi.EmojiStatusTypeCustomEmoji(sticker.getCustomEmojiId()), (int) expirationDate));
  }

  public boolean sendSticker (View view, TGStickerObj sticker, TdApi.MessageSendOptions sendOptions) {
    if (listener != null && listener.onSendSticker(view, sticker, sendOptions)) {
      if (!sticker.isCustomEmoji() && sendOptions != null && sendOptions.updateOrderOfInstalledStickerSets) {
        ViewController<?> c = adapter.getCachedItem(1);
        if (c != null) {
          ((EmojiMediaListController) c).expectReorder(sticker);
        }
      }
      return true;
    }
    return false;
  }

  public void onEnterCustomEmoji (TGStickerObj sticker) {
    if (!sticker.isRecent()) {
      Emoji.instance().saveRecentCustomEmoji(sticker.getCustomEmojiId());
    }
    if (listener != null) {
      listener.onEnterCustomEmoji(sticker);
    }
  }

  public long findOutputChatId () {
    return listener != null ? listener.getOutputChatId() : 0;
  }

  public boolean sendGif (View view, TdApi.Animation animation) {
    return listener != null && listener.onSendGIF(view, animation);
  }

  public boolean onEmojiHeaderLongClick (View v) {
    int viewId = v.getId();

    if (v instanceof StickerSectionView) {
      if (emojiHeaderView != null && emojiHeaderView.xgramStartDrag(v)) {
        return true; // XGram: picked up; letting go without moving removes it as before
      }
      StickerSectionView sectionView = (StickerSectionView) v;
      TGStickerSetInfo info = sectionView.getStickerSet();
      removeStickerSet(info);
      return true;
    } else if (viewId == R.id.btn_section) {
      EmojiSection section = ((EmojiSectionView) v).getSection();

      if (section.index == 0 && Emoji.instance().canClearRecents()) {
        clearRecentEmoji();
        return true;
      }
    }
    return false;
  }

  @Override
  public void onClick (View v) {
    if (scrollState != ViewPager.SCROLL_STATE_IDLE) {
      return;
    }

    final int viewId = v.getId();
    if (xgramTypeGroup != null && (viewId == R.id.btn_section || viewId == R.id.btn_stickerSet)) {
      xgramClearPending("header"); // XGram: the user takes over from a switch tap
      xgramShowTypeGroup();
    }
    if (viewId == R.id.btn_stickerSet) {
      TGStickerSetInfo info = ((StickerSectionView) v).getStickerSet();

      if (info != null) {
        scrollToStickerSet(info);
      }
    } else if (viewId == R.id.btn_circle) {
      switch (pager.getCurrentItem()) {
        case 0: {
          if (listener != null) {
            listener.onDeleteEmoji();
          }
          break;
        }
        case 1: {
          if (listener != null) {
            // XGram: the sticker page searches stickers (its own search), the GIF page GIFs
            listener.onSearchRequested(this, getCurrentEmojiSection() == org.thunderdog.challegram.telegram.EmojiMediaType.STICKER);
          }
          break;
        }
      }
    } else if (viewId == R.id.btn_section) {
      EmojiSection section = ((EmojiSectionView) v).getSection();

      int prevSection = getCurrentEmojiSection();
      int newSection = -1;

      if (animatedEmojiOnly) {
        ViewController<?> c = adapter.getCachedItem(0);
        if (c != null) {
          if (section.isTrending()) {
            ((EmojiStatusListController) c).scrollToTrendingStickers(true);
          } else {
            ((EmojiStatusListController) c).scrollToSystemStickers(true);
          }
        }
      } else if (section.index >= 0) {
        scrollToEmojiSection(section.index);
        newSection = EmojiMediaType.EMOJI;
      } else {
        if (section.index == EmojiSection.SECTION_EMOJI_TRENDING) {
          ViewController<?> c = adapter.getCachedItem(0);
          if (c instanceof EmojiListController) {
            ((EmojiListController) c).showTrending();
          }
        } else if (section.index == EmojiSection.SECTION_SWITCH_TO_MEDIA) {
          pager.setCurrentItem(1, true);
          newSection = getCurrentMediaEmojiSection();
        }
        int index = -(section.index) - 1;
        switch (index) {
          case 0: {
            pager.setCurrentItem(0, true);
            newSection = EmojiMediaType.EMOJI;
            break;
          }
          case 1: {
            ViewController<?> c = adapter.getCachedItem(1);
            if (c != null) {
              boolean shownGifs = ((EmojiMediaListController) c).showGIFs();
              if (!shownGifs && listener != null) {
                listener.onSearchRequested(this, false);
              }
            }
            break;
          }
          case 2: {
            ViewController<?> c = adapter.getCachedItem(1);
            if (c != null) {
              ((EmojiMediaListController) c).showHot();
            }
            break;
          }
          case 3: {
            ViewController<?> c = adapter.getCachedItem(1);
            if (c != null) {
              ((EmojiMediaListController) c).showSystemStickers();
            }
            break;
          }
        }
      }

      if (listener != null && newSection != -1) {
        listener.onSectionSwitched(this, newSection, prevSection);
      }
    }
  }

  private float headerHideFactor;
  private float headerOffset;

  public float getHeaderHideFactor () {
    return headerHideFactor;
  }

  public void setHeaderOffset (float offset) {
    setHeaderHideFactor (headerHideFactor, offset);
  }

  public void setHeaderHideFactor (float factor) {
    setHeaderHideFactor(factor, headerOffset);
  }

  public void setHeaderHideFactor (float factor, float offset) {
    if (animatedEmojiOnly) {
      factor = 0f;
    }

    if (this.headerHideFactor != factor || headerOffset != offset) {
      this.headerHideFactor = factor;
      this.headerOffset = offset;
      float y = ((float) -getHeaderSize()) * headerHideFactor;
      headerView.setTranslationY(y + offset);
      shadowView.setTranslationY(y + offset);
      float alpha = 1f - AnimatorUtils.DECELERATE_INTERPOLATOR.getInterpolation(Math.max(0f, Math.min(1f, factor / .5f)));
      if (emojiHeaderView != null) {
        emojiHeaderView.setAlpha(alpha);
      }
      if (mediaSectionsView != null) {
        mediaSectionsView.setAlpha(alpha);
      }
      if (xgramTypeGroup != null) {
        xgramTypeGroup.setFollowY(y + offset); // XGram: stays under the section tabs as they slide up
        xgramTypeGroup.setFollowAlpha(alpha); // XGram: docked in the tab row, it fades with the tabs
      }
    }
  }

  public int getHeaderBottom () {
    int bottom = (int) (getHeaderSize() * (1f - headerHideFactor)) + Screen.dp(12f);
    if (xgramTypeGroup != null && xgramTypeGroup.getVisibility() == VISIBLE) {
      bottom = Math.max(bottom, xgramTypeGroup.visibleBottom() + Screen.dp(12f)); // XGram: under the switch too
    }
    return bottom;
  }

  private void showOrHideHeader () {
    if (headerHideFactor != 0f && headerHideFactor != 1f) {
      float hideFactor = headerHideFactor > .25f && lastY - getHeaderSize() > 0 ? 1f : 0f;
      moveHeaderImpl(hideFactor, true);
    }
  }

  private void moveHeaderImpl (float factor, boolean animated) {
    if (factor == 1f) {
      lastHeaderVisibleY = Math.max(0, lastY - getHeaderSize());
    } else  {
      lastHeaderVisibleY = lastDesiredHeaderVisibleY = lastY;
    }
    setHeaderHideFactor(factor, animated);
  }

  private static final int HIDE_ANIMATOR = 0;
  private FactorAnimator hideAnimator;

  public void setHeaderHideFactor (float factor, boolean animated) {
    if (animated) {
      if (hideAnimator == null) {
        hideAnimator = new FactorAnimator(HIDE_ANIMATOR, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 210L, headerHideFactor);
      }
      if (xgramTypeGroup != null) {
        // XGram M3E: every slide of the tabs on the same curve (xgramOnMediaSectionMoving uses this animator too)
        com.fahadali.xgram.appearance.XgramAppMotion.use(hideAnimator, com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT, true);
      }
      hideAnimator.animateTo(factor);
    } else {
      if (hideAnimator != null) {
        hideAnimator.forceFactor(factor);
      }
      setHeaderHideFactor(factor);
    }
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    switch (id) {
      case HIDE_ANIMATOR: {
        setHeaderHideFactor(factor);
        break;
      }
      case CIRCLE_ANIMATOR: {
        setCircleFactor(factor);
        break;
      }
    }
  }

  @Override
  public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) { }

  private int lastY;
  private int lastHeaderVisibleY;
  private int lastDesiredHeaderVisibleY;
  private boolean ignoreMovement;

  private void resetScrollingCache (int scrollY, boolean silent) {
    xgramResetScrollTracking(scrollY); // XGram
    lastY = scrollY;
    int headerOffset = (int) (headerHideFactor * (float) getHeaderSize());
    lastHeaderVisibleY = lastDesiredHeaderVisibleY = Math.max(0, scrollY - headerOffset);
    if (scrollY - headerOffset < 0) {
      setHeaderHideFactor(0f);
    }
  }

  private boolean ignoreFirstScrollEvent;

  public boolean isWatchingMovements () {
    return !ignoreMovement;
  }

  public void setIgnoreMovement (boolean ignoreMovement) {
    if (this.ignoreMovement != ignoreMovement) {
      this.ignoreMovement = ignoreMovement;

      if (ignoreMovement) {
        ignoreFirstScrollEvent = true;
      } else {
        resetScrollState(false);
      }
    }
  }

  public void moveHeaderFull (int y) {
    if (ignoreFirstScrollEvent) {
      resetScrollState(false);
      ignoreFirstScrollEvent = false;
      return;
    }
    if (ignoreMovement || scrollState != ViewPager.SCROLL_STATE_IDLE) {
      return;
    }
    if (xgramAtTop(y)) {
      xgramShowTypeGroup(); // XGram: the GIF grid's direction comes from xgramOnScrolledBy
    }
    xgramScrollY = y;
    lastHeaderVisibleY = 0;
    lastY = y;
    setHeaderHideFactor(Math.min(1f, Math.max(0f, (float) y / (float) getHeaderSize())), false);
    setCircleVisible(headerHideFactor == 0f, true);
  }

  private void moveHeaderImpl (int y) {
    lastY = y;
    if (ignoreFirstScrollEvent) {
      resetScrollState(false);
      ignoreFirstScrollEvent = false;
      return;
    }
    if (ignoreMovement || scrollState != ViewPager.SCROLL_STATE_IDLE) {
      return;
    }
    xgramTrackScroll(y); // XGram: the floating toolbar

    float hideFactor = Math.max(0f, Math.min(1f, (float) (y - lastHeaderVisibleY) / (float) getHeaderSize()));

    if (hideFactor == 1f) {
      lastDesiredHeaderVisibleY = Math.max(0, y - getHeaderSize());
    } else if (hideFactor == 0f) {
      lastHeaderVisibleY = lastDesiredHeaderVisibleY = y;
    }
    setHeaderHideFactor(hideFactor, false);
  }

  public void applyHeaderVisibleY () {
    lastHeaderVisibleY = lastDesiredHeaderVisibleY;
  }

  private boolean isScrolling;

  public void setIsScrolling (boolean isScrolling) {
    if (this.isScrolling != isScrolling) {
      this.isScrolling = isScrolling;

      if (!isScrolling) {
        applyHeaderVisibleY();
        showOrHideHeader();
      }
    }
  }

  public void putCachedItem (ViewController<?> c, int position) {
    adapter.cachedItems.put(position, c);
  }

  private static class Adapter extends PagerAdapter {
    private final ViewController<?> context;
    private final EmojiLayout parent;
    private final SparseArrayCompat<ViewController<?>> cachedItems;
    private boolean allowMedia;
    private final ViewController<?> themeProvider;

    public Adapter (ViewController<?> context, EmojiLayout parent, boolean allowMedia, @Nullable ViewController<?> themeProvider) {
      this.context = context;
      this.parent = parent;
      this.cachedItems = new SparseArrayCompat<>(2);
      this.themeProvider = themeProvider;
      this.allowMedia = allowMedia;
    }

    public @Nullable ViewController<?> getCachedItem (int position) {
      return cachedItems.get(position);
    }

    public void updateCachedItemsSpanCounts () {
      for (int i = 0; i < cachedItems.size(); i++) {
        ViewController<?> c = cachedItems.valueAt(i);
        final int controllerId = c.getId();
        if (controllerId == R.id.controller_emoji) {
          ((EmojiListController) c).checkSpanCount();
        } else if (controllerId == R.id.controller_emojiMedia) {
          ((EmojiMediaListController) c).checkSpanCount();
        } else if (controllerId == R.id.controller_emojiCustom) {
          ((EmojiStatusListController) c).checkSpanCount();
        }
      }
      parent.resetScrollState(false);
    }

    public void invalidateCachedItems () {
      for (int i = 0; i < cachedItems.size(); i++) {
        ViewController<?> c = cachedItems.valueAt(i);
        if (c.getId() == R.id.controller_emoji) {
          ((EmojiListController) c).invalidateItems();
        }
      }
    }

    public void destroyCachedItems () {
      final int count = cachedItems.size();
      for (int i = 0; i < count; i++) {
        cachedItems.valueAt(i).destroy();
      }
      cachedItems.clear();
    }

    @Override
    public int getCount () {
      return allowMedia ? 2 : 1;
    }

    @Override
    public void destroyItem (ViewGroup container, int position, @NonNull Object object) {
      container.removeView(((ViewController<?>) object).getValue());
    }

    @Override
    public Object instantiateItem (@NonNull ViewGroup container, int position) {
      ViewController<?> c = cachedItems.get(position);
      if (c == null) {
        if (position == 0) {
          if (parent.animatedEmojiOnly) {
            EmojiStatusListController mediaListController = new EmojiStatusListController(context.context(), context.tdlib());
            mediaListController.setArguments(parent);
            c = mediaListController;
          } else {
            EmojiListController emojiListController = new EmojiListController(context.context(), context.tdlib(), parent.classicEmojiOnly);
            emojiListController.setArguments(parent);
            c = emojiListController;
          }
        } else if (position == 1) {
          EmojiMediaListController mediaListController = new EmojiMediaListController(context.context(), context.tdlib());
          mediaListController.setArguments(parent);
          c = mediaListController;
        } else {
          throw new RuntimeException("position == " + position);
        }
        cachedItems.put(position, c);
        if (themeProvider != null) {
          c.bindThemeListeners(themeProvider);
        }
      }
      c.setBottomInset(parent.extraBottomInset, parent.extraBottomInsetWithoutKeyboard);
      parent.xgramApplyTopClearance(c); // XGram: the grids start clear of the floating toolbar
      container.addView(c.getValue());
      if (position == 1 && parent.xgramTypeGroup != null) {
        parent.post(() -> parent.xgramCheckPendingSettled(false)); // XGram: a switch tap made before the page existed
      }
      return c;
    }

    @Override
    public int getItemPosition(Object object) {
      if (object instanceof EmojiMediaListController && !allowMedia) {
        return PagerAdapter.POSITION_NONE;
      }
      return super.getItemPosition(object);
    };

    @Override
    public boolean isViewFromObject (@NonNull View view, @NonNull Object object) {
      return object instanceof ViewController && ((ViewController<?>) object).getValue() == view;
    }
  }

  private int scrollState;
  private float currentPageFactor;

  private void setCurrentPageFactor (float factor) {
    if (this.currentPageFactor != factor) {
      this.currentPageFactor = factor;
      updatePositions();
    }
  }

  private boolean hasLeftButton () {
    // XGram: with Expressive design the backspace is the category row's key, never the circle
    return !xgramBackspaceInHeader && xgramInputHasText();
  }

  /** XGram: the backspace key (in the circle or in the category row) has something to delete. */
  private boolean xgramInputHasText () {
    return listener != null && !listener.isEmojiInputEmpty();
  }

  /**
   * XGram M3E: the emoji page's backspace is a key at the end of the category row (EmojiHeaderView), not this circle:
   * the circle at the grid's bottom end covered emoji (a tap on one deleted a character, a scroll that started there
   * died). Expressive design only; the classic look keeps Telegram X's circle.
   */
  private boolean xgramBackspaceInHeader;

  private boolean noInlineSearch;

  public void setNoInlineSearch () {
    noInlineSearch = true;
  }

  private boolean hasRightButton () {
    ViewController<?> c = adapter.getCachedItem(1);
    return c != null && !noInlineSearch && ((EmojiMediaListController) c).needSearchButton();
  }

  private void updatePositions () {
    float currentPageFactor = animatedEmojiOnly ? 1f : this.currentPageFactor;
    if (emojiHeaderView != null) {
      emojiHeaderView.setTranslationX((float) (emojiHeaderView.getMeasuredWidth()) * currentPageFactor * (Lang.rtl() ? 1f : -1f));
    }
    if (mediaSectionsView != null) {
      mediaSectionsView.setTranslationX(mediaSectionsView.getMeasuredWidth() * (1f - currentPageFactor) * (Lang.rtl() ? -1f : 1f));
    }
  }

  @Override
  public void onPageScrolled (int position, float positionOffset, int positionOffsetPixels) {
    positionOffset = ViewPager.clampPositionOffset(positionOffset);
    setCurrentPageFactor((float) position + positionOffset);
    if (xgramTypeGroup != null && xgramDragFollow) {
      xgramTypeGroup.followPages(currentPageFactor, xgramMediaPageType()); // XGram: the pill follows the finger
    }

    if (affectHeight) {
      float factor = fromHeightHideFactor + Math.abs(fromPageFactor - currentPageFactor) * heightFactorDiff;
      moveHeaderImpl(factor, false);
    }
  }

  @Override
  public void onPageSelected (int position) {
    Settings.instance().setEmojiPosition(position);
    boolean hasLeft = hasLeftButton();
    boolean hasRight = hasRightButton();
    if (hasLeft && hasRight) {
      if (position == 0) {
        circleButton.replaceIcon(R.drawable.baseline_backspace_24, -Screen.dp(BACKSPACE_OFFSET));
      } else {
        circleButton.replaceIcon(R.drawable.baseline_search_24);
      }
    } else if (hasLeft || hasRight) {
      setCircleVisible((hasLeft && position == 0) || (hasRight && position == 1), true, position == 0 ? R.drawable.baseline_backspace_24 : R.drawable.baseline_search_24, position == 0 ? -Screen.dp(BACKSPACE_OFFSET) : 0);
    }
    resetScrollState(false);
    xgramUpdateTypeGroup(true); // XGram: a no-op while a tap or a finger owns the pill
    xgramShowTypeGroup(); // XGram: a new page brings the floating toolbar back
  }

  private boolean affectHeight;
  private float fromHeightHideFactor, heightFactorDiff, fromPageFactor;

  private float getDesiredPageFactor (int pageIndex) {
    if (pageIndex == 1) {
      ViewController<?> c = adapter.getCachedItem(1);
      if (c != null) {
        return ((EmojiMediaListController) c).getDesiredHeaderHideFactor();
      }
    }
    return 0f;
  }

  private void setAffectHeight (boolean affectHeight) {
    if (this.affectHeight != affectHeight) {
      this.affectHeight = affectHeight;
      if (affectHeight) {
        fromHeightHideFactor = headerHideFactor;
        fromPageFactor = currentPageFactor;
        float toFactor = getDesiredPageFactor(1 - Math.round(currentPageFactor));
        heightFactorDiff = toFactor - headerHideFactor;
      }
    }
  }

  @Override
  public void onPageScrollStateChanged (int state) {
    this.scrollState = state;
    setAffectHeight(state != ViewPager.SCROLL_STATE_IDLE);
    if (xgramTypeGroup != null) {
      // XGram: a finger takes over from a switch tap; at rest, a tap's target settles or the pill follows the page
      if (state == ViewPager.SCROLL_STATE_DRAGGING) {
        xgramClearPending("drag");
        xgramDragFollow = true;
      } else if (state == ViewPager.SCROLL_STATE_IDLE) {
        if (xgramResetOnIdle) {
          xgramResetOnIdle = false;
          resetScrollState(false);
        }
        if (xgramDragFollow) {
          xgramDragFollow = false;
          xgramTypeGroup.endFollow(xgramContentType());
        } else if (xgramPendingType != -1) {
          xgramCheckPendingSettled(true);
        } else {
          xgramUpdateTypeGroup(true);
        }
      }
    }
  }

  public boolean canSlideBack () {
    return scrollState == ViewPager.SCROLL_STATE_IDLE && currentPageFactor == 0f;
  }

  // layout and callback

  public void setListener (@Nullable Listener listener) {
    this.listener = listener;
  }

  private int lastMeasuredWidth;
  private int forceHeight = -1;

  @Override
  protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
    xgramUpdatePlacement(MeasureSpec.getSize(widthMeasureSpec)); // XGram: before the children measure
    if (forceHeight > 0) {
      super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(forceHeight, MeasureSpec.EXACTLY));
    } else {
      super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
    if (!checkWidth(getMeasuredWidth()) && xgramPositionsStale) {
      updatePositions(); // XGram: the tab strips' widths changed (the docked switch)
    }
    xgramPositionsStale = false;
  }

  public boolean checkWidth (int width) {
    if (width != 0 && lastMeasuredWidth != width) {
      lastMeasuredWidth = width;
      updatePositions();
      adapter.updateCachedItemsSpanCounts();
      return true;
    }
    return false;
  }

  public void setForceHeight (int forceHeight) {
    this.forceHeight = forceHeight;
  }

  // Icon

  private int getCurrentMediaEmojiSection () {
    ViewController<?> c = adapter.getCachedItem(1);
    if (c instanceof EmojiMediaListController) {
      return ((EmojiMediaListController) c).getMediaSection();
    }
    return Settings.instance().getEmojiMediaSection();
  }

  public @EmojiMediaType int getCurrentEmojiSection () {
    if (allowMedia) {
      if (xgramTypeGroup != null && xgramPendingType != -1) {
        return xgramMediaTypeOf(xgramPendingType); // XGram: where a switch tap goes
      }
      int currentItem = pager.getCurrentItem();
      if (currentItem == 1) {
        return getCurrentMediaEmojiSection();
      }
    }
    return EmojiMediaType.EMOJI;
  }

  public void setPreferredSection (@EmojiMediaType int section) {
    if (allowMedia) {
      Settings.instance().setEmojiMediaSection(section);
      setMediaSection(section == EmojiMediaType.GIF);
    }
  }

  public Listener getListener () {
    return listener;
  }

  public void setMediaSection (boolean isGif) {
    if (emojiHeaderView != null) {
      emojiHeaderView.setMediaSection(isGif);
    }
  }

  public static @EmojiMediaType int getTargetSection () {
    int position = Settings.instance().getEmojiPosition();
    if (position == 0) {
      return EmojiMediaType.EMOJI;
    }
    return Settings.instance().getEmojiMediaSection();
  }

  public static @DrawableRes int getTargetIcon (boolean isMessage) {
    int position = Settings.instance().getEmojiPosition();

    if (position == 0) {
      return isMessage ? R.drawable.deproko_baseline_insert_emoticon_26 : R.drawable.baseline_emoticon_outline_24;
    }

    int section = Settings.instance().getEmojiMediaSection();
    if (isMessage) {
      return section == EmojiMediaType.GIF ? R.drawable.deproko_baseline_gif_24 : R.drawable.deproko_baseline_insert_sticker_26;
    } else {
      return section == EmojiMediaType.GIF ? R.drawable.deproko_baseline_gif_24 : R.drawable.deproko_baseline_stickers_24;
    }
  }

  // Legacy

  public void reset () {
    ViewController<?> c = adapter.getCachedItem(1);
    if (c != null) {
      ((EmojiMediaListController) c).applyScheduledChanges();
    }
    ViewController<?> c2 = adapter.getCachedItem(0);
    if (c2 instanceof EmojiListController) {
      ((EmojiListController) c2).applyScheduledChanges();
    }
  }

  public void destroy () {
    adapter.destroyCachedItems();
    if (emojiHeaderView != null) {
      emojiHeaderView.destroy();
    }
    Views.destroyRecyclerView(mediaSectionsView);
  }

  public void invalidateAll () {
    if (adapter != null) {
      adapter.invalidateCachedItems();
    }
  }

  @Override
  public void onLanguagePackEvent (int event, int arg1) {
    if (Lang.hasDirectionChanged(event, arg1)) {
      if (mediaSectionsView != null) {
        ((LinearLayoutManager) mediaSectionsView.getLayoutManager()).setReverseLayout(Lang.rtl());
      }
      if (pager != null) {
        pager.checkRtl();
      }
      if (xgramTypeGroup != null) {
        requestLayout(); // XGram: the switch's placement follows the direction
      }
      if (emojiHeaderView != null) {
        emojiHeaderView.xgramOnDirectionChanged(); // XGram: the backspace key goes to the row's other end
      }
    }
    if (xgramTypeGroup != null) {
      xgramTypeGroup.onLanguageChanged(); // XGram: its labels and their fit
    }
    if (emojiHeaderView != null) {
      emojiHeaderView.xgramOnLanguageChanged(); // XGram: the backspace key's TalkBack label
    }
  }


  /* Interface */

  public static final @IdRes int STICKERS_INSTALLED_CONTROLLER_ID = R.id.controller_emojiLayoutStickers;
  public static final @IdRes int STICKERS_TRENDING_CONTROLLER_ID = R.id.controller_emojiLayoutStickersTrending;
  public static final @IdRes int EMOJI_INSTALLED_CONTROLLER_ID = R.id.controller_emojiLayoutEmoji;
  public static final @IdRes int EMOJI_TRENDING_CONTROLLER_ID = R.id.controller_emojiLayoutEmojiTrending;

  public static @EmojiMediaType int getEmojiMediaType (int controllerId) {
    return controllerId == R.id.controller_emojiLayoutEmojiTrending
      || controllerId == R.id.controller_emojiLayoutEmoji ? EmojiMediaType.EMOJI : EmojiMediaType.STICKER;
  }

  @Override
  public void onAddStickerSection (@IdRes int controllerId, int section, TGStickerSetInfo info) {
    if (controllerId == EmojiLayout.STICKERS_INSTALLED_CONTROLLER_ID && mediaSectionsView != null) {
      mediaSectionsView.addStickerSection(section, info);
    } else if (controllerId == EmojiLayout.EMOJI_INSTALLED_CONTROLLER_ID && emojiHeaderView != null) {
      emojiHeaderView.addStickerSection(section, info);
    }
  }

  @Override
  public void onMoveStickerSection (@IdRes int controllerId, int fromSection, int toSection) {
    if (controllerId == EmojiLayout.STICKERS_INSTALLED_CONTROLLER_ID && mediaSectionsView != null) {
      mediaSectionsView.moveStickerSection(fromSection, toSection);
    } else if (controllerId == EmojiLayout.EMOJI_INSTALLED_CONTROLLER_ID && emojiHeaderView != null) {
      emojiHeaderView.moveStickerSection(fromSection, toSection);
    }
  }

  @Override
  public void onRemoveStickerSection (@IdRes int controllerId, int section) {
    if (controllerId == EmojiLayout.STICKERS_INSTALLED_CONTROLLER_ID && mediaSectionsView != null) {
      mediaSectionsView.removeStickerSection(section);
    } else if (controllerId == EmojiLayout.EMOJI_INSTALLED_CONTROLLER_ID && emojiHeaderView != null) {
      emojiHeaderView.removeStickerSection(section);
    }
  }

  public void setCurrentStickerSectionByStickerSetIndex (int stickerSetIndex) {
    mediaSectionsView.scrollToStickerSectionBySetIndex(stickerSetIndex, true);
  }

  @Override
  public void setCurrentStickerSectionByPosition (@IdRes int controllerId, int i, boolean isStickerSection, boolean animated) {
    if (controllerId == R.id.controller_emojiLayoutStickers && mediaSectionsView != null) {
      mediaSectionsView.setCurrentStickerSectionByPosition(i, isStickerSection, animated);
    } else if (controllerId == EMOJI_INSTALLED_CONTROLLER_ID && emojiHeaderView != null) {
      emojiHeaderView.setCurrentStickerSectionByPosition(i + (isStickerSection ? 1: 0), animated);
    }
  }

  @Override
  public boolean onStickerClick (@IdRes int controllerId, StickerSmallView view, View clickView, TGStickerSetInfo stickerSet, TGStickerObj sticker, boolean isMenuClick, TdApi.MessageSendOptions sendOptions) {
    if (sticker.isTrending() && !isMenuClick) {
      if (stickerSet != null) {
        stickerSet.show(parentController);
        return true;
      }
      return false;
    } else if (sticker.isCustomEmoji()) {
      onEnterCustomEmoji(sticker);
      return true;
    } else {
      return sendSticker(clickView, sticker, sendOptions);
    }
  }

  @Override
  public boolean canFindChildViewUnder (int controllerId, StickerSmallView view, int recyclerX, int recyclerY) {
    return recyclerY > getHeaderBottom();
  }

  public void setHasNewHots (@IdRes int controllerId, boolean hasHots) {
    if (controllerId == STICKERS_TRENDING_CONTROLLER_ID && mediaSectionsView != null) {
      mediaSectionsView.setHasNewHots(hasHots);
    }
  }

  @Override
  public void onSectionInteracted (@EmojiMediaType int mediaType, boolean interactionFinished) {
    if (listener != null) {
      listener.onSectionInteracted(this, mediaType, interactionFinished);
    }
  }

  @Override
  public void onSectionInteractedScroll (@EmojiMediaType int mediaType, boolean moved) {
    if (moved) {
      onSectionInteracted(mediaType, false);
    }
  }

  @Override
  public void moveHeader (int totalDy) {
    moveHeaderImpl(totalDy);
  }

  @Override
  public void resetScrollState (boolean silent) {
    switch (pager.getCurrentItem()) {
      case 0: {
        ViewController<?> c = adapter.getCachedItem(0);
        if (c != null && !animatedEmojiOnly) {
          resetScrollingCache(((EmojiListController) c).getCurrentScrollY(), silent);
        }
        break;
      }
      case 1: {
        ViewController<?> c = adapter.getCachedItem(1);
        if (c != null) {
          resetScrollingCache(((EmojiMediaListController) c).getCurrentScrollY(), silent);
        }
        break;
      }
    }
  }

}
