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
 * File created on 18/08/2023
 */
package org.thunderdog.challegram.widget.emoji.header;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.jetbrains.annotations.Nullable;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.component.attach.CustomItemAnimator;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TGStickerSetInfo;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.widget.emoji.EmojiHeaderCollapsibleSectionView;
import org.thunderdog.challegram.widget.emoji.EmojiLayoutRecyclerController;
import org.thunderdog.challegram.widget.emoji.section.EmojiSection;
import org.thunderdog.challegram.widget.emoji.section.EmojiSectionView;
import org.thunderdog.challegram.widget.emoji.section.StickerSectionView;

import java.util.ArrayList;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.MathUtils;

@SuppressLint("ViewConstructor")
public class EmojiHeaderView extends FrameLayout implements FactorAnimator.Target {
  public static final int DEFAULT_PADDING = 4;

  private final EmojiLayoutEmojiHeaderAdapter adapter;
  private final RecyclerView recyclerView;
  private final EmojiSectionView goToMediaPageSection;
  private final EmojiHeaderViewNonPremium emojiHeaderViewNonPremium;
  private final BoolAnimator hasStickers = new BoolAnimator(0, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 220L);

  private final EmojiLayoutRecyclerController.Callback emojiLayout;
  private Paint shadowPaint;
  private boolean isPremium;

  public EmojiHeaderView (@NonNull Context context, EmojiLayoutRecyclerController.Callback emojiLayout, ViewController<?> themeProvider, ArrayList<EmojiSection> emojiSections, @Nullable ArrayList<EmojiSection> expandableSections, boolean allowMedia) {
    this(context, emojiLayout, themeProvider, emojiSections, expandableSections, allowMedia, false);
  }

  /**
   * XGram: {@code xgramMediaSwitchElsewhere} (Expressive design) leaves the Stickers / GIFs switch out of the header,
   * because the panel shows the Emoji / Stickers / GIFs connected button group instead.
   */
  public EmojiHeaderView (@NonNull Context context, EmojiLayoutRecyclerController.Callback emojiLayout, ViewController<?> themeProvider, ArrayList<EmojiSection> emojiSections, @Nullable ArrayList<EmojiSection> expandableSections, boolean allowMedia, boolean xgramMediaSwitchElsewhere) {
    super(context);
    this.xgramMediaSwitchElsewhere = xgramMediaSwitchElsewhere;
    this.emojiLayout = emojiLayout;
    this.allowMedia = allowMedia;
    setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(48)));

    LinearLayoutManager manager = new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, Lang.rtl());

    adapter = new EmojiLayoutEmojiHeaderAdapter(manager, themeProvider, emojiSections, expandableSections);

    recyclerView = new RecyclerView(context) {
      @Override
      protected void onLayout (boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        checkShadow();
      }
    };
    recyclerView.setItemAnimator(new CustomItemAnimator(AnimatorUtils.DECELERATE_INTERPOLATOR, 180));
    recyclerView.setOverScrollMode(Config.HAS_NICE_OVER_SCROLL_EFFECT ? OVER_SCROLL_IF_CONTENT_SCROLLS : OVER_SCROLL_NEVER);
    recyclerView.setLayoutManager(manager);
    recyclerView.setPadding(Screen.dp(DEFAULT_PADDING), 0, Screen.dp(DEFAULT_PADDING + 44), 0);
    recyclerView.setClipToPadding(false);
    recyclerView.setAdapter(adapter);
    xgramInitReorder();
    recyclerView.setVisibility(GONE);
    recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override
      public void onScrolled (@NonNull RecyclerView recyclerView, int dx, int dy) {
        checkShadow();
      }
    });
    addView(recyclerView, FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    goToMediaPageSection = new EmojiSectionView(context);
    goToMediaPageSection.setSection(new EmojiSection(emojiLayout, EmojiSection.SECTION_SWITCH_TO_MEDIA, R.drawable.deproko_baseline_stickers_24, 0).setActiveDisabled());
    goToMediaPageSection.setForceWidth(Screen.dp(48));
    goToMediaPageSection.setId(R.id.btn_section);
    checkAllowMedia();
    if (themeProvider != null) {
      themeProvider.addThemeInvalidateListener(goToMediaPageSection);
      themeProvider.addThemeInvalidateListener(this);
    }

    addView(goToMediaPageSection, FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT));

    emojiHeaderViewNonPremium = new EmojiHeaderViewNonPremium(context);
    emojiHeaderViewNonPremium.init(emojiLayout, themeProvider, allowMedia && !xgramMediaSwitchElsewhere);
    addView(emojiHeaderViewNonPremium, FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    updatePaints(xgramFadeColor());
    setSelectedObjectByPosition(1, false);
  }

  private final boolean xgramMediaSwitchElsewhere;

  /** XGram: the end fade matches the header's surface (the panel's surfaceContainerLow with Expressive design). */
  private int xgramFadeColor () {
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && (emojiLayout == null || !emojiLayout.isUseDarkMode())) {
      return com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER_LOW);
    }
    return Theme.fillingColor();
  }

  private boolean allowMedia;
  private boolean mediaMustBeVisibility = false;

  public void setAllowMedia (boolean allowMedia) {
    if (this.allowMedia != allowMedia) {
      this.allowMedia = allowMedia;
      checkAllowMedia();
    }
  }

  private void checkAllowMedia () {
    if (xgramMediaSwitchElsewhere) {
      // XGram: the panel's connected button group switches to stickers and GIFs
      goToMediaPageSection.setVisibility(GONE);
      xgramTabsEndExtraDp = 0;
      xgramUpdateTabsPadding();
      return;
    }
    goToMediaPageSection.setVisibility(allowMedia && mediaMustBeVisibility ? VISIBLE : GONE);
    xgramTabsEndExtraDp = allowMedia ? 44 : 0; // XGram: was the padding itself (see xgramUpdateTabsPadding)
    xgramUpdateTabsPadding();
  }

  // XGram M3E: the backspace key (com.fahadali.xgram.appearance.XgramEmojiBackspaceKey) in the row's end slot, with
  // Expressive design, where EmojiLayout's floating circle used to cover the emoji grid. It shows while the message box
  // has text. While it is there, the tab strip ends 44dp sooner (the room Telegram X keeps for its sticker switch, which
  // Expressive design has elsewhere) and the non-Premium row spreads its categories over the rest; its slot is filled
  // with the row's surface, with Telegram X's 48dp fade in front of it while more tabs are that way, so tabs scrolled
  // under it never show through. With RTL it is at the left end. It slides away with the tabs when they hide on scroll.

  private @Nullable com.fahadali.xgram.appearance.XgramEmojiBackspaceKey xgramBackspace;
  private boolean xgramBackspaceRtl;
  /** Telegram X's own end room (its sticker switch), in dp: 44 or 0. */
  private int xgramTabsEndExtraDp;

  /** Adds the backspace key (Expressive design); {@code deleteOne} deletes one character. */
  public void xgramEnableBackspace (@NonNull Runnable deleteOne, @Nullable ViewController<?> themeProvider) {
    if (xgramBackspace != null) {
      return;
    }
    final com.fahadali.xgram.appearance.XgramEmojiBackspaceKey key = new com.fahadali.xgram.appearance.XgramEmojiBackspaceKey(getContext(), new com.fahadali.xgram.appearance.XgramEmojiBackspaceKey.Callback() {
      @Override
      public void onBackspace () {
        deleteOne.run();
      }

      @Override
      public void onBackspaceShownFactorChanged (float factor) {
        xgramOnBackspaceFactor(factor);
      }
    });
    xgramBackspaceRtl = Lang.rtl();
    key.setMirrored(xgramBackspaceRtl);
    if (themeProvider != null) {
      themeProvider.addThemeInvalidateListener(key);
    }
    xgramBackspace = key;
    // Last, so it draws and takes touches over the tab strip and the non-Premium row
    addView(key, FrameLayoutFix.newParams(Screen.dp(com.fahadali.xgram.appearance.XgramEmojiBackspaceKey.SLOT_DP), ViewGroup.LayoutParams.MATCH_PARENT, xgramBackspaceRtl ? Gravity.LEFT : Gravity.RIGHT));
  }

  public void xgramSetBackspaceVisible (boolean visible, boolean animated) {
    if (xgramBackspace != null) {
      xgramBackspace.setShown(visible, animated);
      xgramUpdateTabsPadding();
    }
  }

  /** The app's direction changed: the key goes to the other end. */
  public void xgramOnDirectionChanged () {
    if (xgramBackspace == null || xgramBackspaceRtl == Lang.rtl()) {
      return;
    }
    xgramBackspaceRtl = Lang.rtl();
    xgramBackspace.setMirrored(xgramBackspaceRtl);
    final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) xgramBackspace.getLayoutParams();
    params.gravity = xgramBackspaceRtl ? Gravity.LEFT : Gravity.RIGHT;
    xgramBackspace.setLayoutParams(params);
    xgramUpdateTabsPadding();
    xgramOnBackspaceFactor(xgramBackspace.getShownFactor());
  }

  /** The app's language changed: the key's TalkBack label follows it. */
  public void xgramOnLanguageChanged () {
    if (xgramBackspace != null) {
      xgramBackspace.onLanguageChanged();
    }
  }

  private void xgramOnBackspaceFactor (float factor) {
    if (xgramBackspace == null) {
      return;
    }
    final int inset = Math.round(Screen.dp(com.fahadali.xgram.appearance.XgramEmojiBackspaceKey.SLOT_DP) * factor);
    emojiHeaderViewNonPremium.xgramSetInsets(xgramBackspaceRtl ? inset : 0, xgramBackspaceRtl ? 0 : inset);
    xgramUpdateTabsPadding(); // the strip's room shrinks with the fade-out (unchanged values don't relayout)
    invalidate(); // the slot's fill and fade
  }

  /**
   * The tab strip's paddings: Telegram X's, plus the key's slot at the end. The whole slot is kept at once when the
   * key shows (the last tab never sits under it); when it hides, the room shrinks with its fade, so a strip scrolled to
   * its end slides back instead of jumping 44dp once the key is gone.
   */
  private void xgramUpdateTabsPadding () {
    final boolean rtl = xgramBackspace != null && xgramBackspaceRtl;
    int end = Screen.dp(DEFAULT_PADDING + xgramTabsEndExtraDp);
    if (xgramBackspace != null) {
      final float f = xgramBackspace.isWanted() ? 1f : xgramBackspace.getShownFactor();
      end = Math.max(end, Screen.dp(DEFAULT_PADDING) + Math.round(Screen.dp(44f) * f));
    }
    final int start = Screen.dp(DEFAULT_PADDING);
    recyclerView.setPadding(rtl ? end : start, 0, rtl ? start : end, 0);
  }

  /** Draws under the key: its slot in the row's surface, and the fade in front of it while more tabs are that way. */
  private void xgramDrawBackspaceSlot (Canvas c) {
    final float factor = xgramBackspace != null ? xgramBackspace.getShownFactor() : 0f;
    if (factor <= 0f) {
      return;
    }
    final int width = getMeasuredWidth(), height = getMeasuredHeight();
    final int slot = Screen.dp(com.fahadali.xgram.appearance.XgramEmojiBackspaceKey.SLOT_DP);
    final int color = xgramFadeColor();
    updatePaints(color);
    final int save = c.save();
    if (xgramBackspaceRtl) {
      c.scale(-1f, 1f, width / 2f, 0f); // drawn as at the right end
    }
    c.drawRect(width - slot, 0, width, height, Paints.fillingPaint(com.fahadali.xgram.appearance.XgramExpressive.withAlpha(color, factor)));
    final float tabsAlpha = recyclerView.getVisibility() == VISIBLE ? recyclerView.getAlpha() : 0f;
    if (tabsAlpha > 0f) {
      // As checkShadow, toward the key's end (the reversed strip's offset is what lies to its left)
      final float range = recyclerView.computeHorizontalScrollRange();
      final float offset = recyclerView.computeHorizontalScrollOffset();
      final float extent = recyclerView.computeHorizontalScrollExtent();
      final float more = xgramBackspaceRtl ? offset : range - offset - extent;
      final int alpha = (int) (MathUtils.clamp(more / Screen.dp(20f)) * 255f * factor * tabsAlpha);
      if (alpha > 0) {
        final int restAlpha = shadowPaint.getAlpha();
        shadowPaint.setAlpha(alpha);
        c.translate(width - slot * 2, 0);
        c.drawRect(0, 0, slot, height, shadowPaint);
        shadowPaint.setAlpha(restAlpha);
      }
    }
    c.restoreToCount(save);
  }

  public void destroy () {
    Views.destroyRecyclerView(recyclerView);
  }

  public void setSectionsOnClickListener (OnClickListener onClickListener) {
    this.adapter.setOnClickListener(onClickListener);
    this.goToMediaPageSection.setOnClickListener(onClickListener);
    this.emojiHeaderViewNonPremium.setOnClickListener(onClickListener);
  }

  public void setSectionsOnLongClickListener (OnLongClickListener onLongClickListener) {
    this.adapter.setOnLongClickListener(onLongClickListener);
    this.goToMediaPageSection.setOnLongClickListener(onLongClickListener);
    this.emojiHeaderViewNonPremium.setOnLongClickListener(onLongClickListener);
  }

  public void setCurrentStickerSectionByPosition (int i, boolean animated) {
    setSelectedObjectByPosition(i, animated);
  }

  public void setSelectedObjectByPosition (int i, boolean animated) {
    emojiHeaderViewNonPremium.setSelectedIndex(i - 1, animated);
    setSelectedObject(adapter.getObject(i), animated);
  }

  private static final int OFFSET = 2;

  private void setSelectedObject (Object obj, boolean animated) {
    if (!adapter.setSelectedObject(obj, animated, adapter.manager)) {
      return;
    }

    int section = adapter.getPositionFromIndex(adapter.indexOfObject(obj));
    int first = adapter.manager.findFirstVisibleItemPosition();
    int last = adapter.manager.findLastVisibleItemPosition();
    int itemWidth = Screen.dp(44);
    final int xgramStripWidth = recyclerView.getMeasuredWidth(); // XGram: the strip's own width (the docked switch, a second pane): the screen's on a phone
    float sectionsCount = (float) (xgramStripWidth > 0 ? xgramStripWidth : Screen.currentWidth()) / itemWidth; // XGram: was Screen.currentWidth()

    if (first != -1) {
      int scrollX = first * itemWidth;
      View v = adapter.manager.findViewByPosition(first);
      if (v != null) {
        scrollX -= v.getLeft();
      }

      if (section - OFFSET < first) {
        int desiredScrollX = section * itemWidth - itemWidth / 2 - itemWidth;
        int scrollLimit = scrollX + recyclerView.getPaddingLeft();
        int scrollValue = Math.max(desiredScrollX - scrollX, -scrollLimit);
        if (scrollValue < 0) {
          if (animated && emojiLayout.getHeaderHideFactor() != 1f) {
            recyclerView.smoothScrollBy(scrollValue, 0);
          } else {
            recyclerView.scrollBy(scrollValue, 0);
          }
        }
      } else if (section + OFFSET > last) {
        int desiredScrollX = (int) Math.max(0, (section - sectionsCount + 1) * itemWidth + itemWidth * OFFSET + (emojiLayout.isAnimatedEmojiOnly() ? -itemWidth : itemWidth / 2f));
        int scrollValue = desiredScrollX - scrollX;
        if (last != -1 && last == adapter.getItemCount() - 1) {
          View vr = adapter.manager.findViewByPosition(last);
          if (vr != null) {
            scrollValue = Math.min(scrollValue, vr.getRight() + recyclerView.getPaddingRight() - recyclerView.getMeasuredWidth());
          }
        }
        if (scrollValue > 0) {
          if (animated && emojiLayout.getHeaderHideFactor() != 1f) {
            recyclerView.smoothScrollBy(scrollValue, 0);
          } else {
            recyclerView.scrollBy(scrollValue, 0);
          }
        }
      }
    }
  }

  public void addStickerSection (int index, TGStickerSetInfo info) {
    adapter.addStickerSection(index - adapter.getAddIndexCount(), info);
    checkStickerSections(true);
  }

  // XGram, as Telegram: hold an emoji pack in the strip and drag it to reorder the packs (saved to Telegram); a hold
  // that doesn't move does what it did before (EmojiLayout: remove the pack)

  private androidx.recyclerview.widget.ItemTouchHelper xgramReorder;
  @Nullable private org.thunderdog.challegram.widget.EmojiLayout xgramOwner;

  /** The panel that owns the strip: its account saves the order, and a hold that doesn't move removes the pack. */
  public void xgramEnableReorder (org.thunderdog.challegram.widget.EmojiLayout owner) {
    this.xgramOwner = owner;
  }

  private static boolean xgramMovable (@Nullable TGStickerSetInfo info) {
    return info != null && info.isInstalled() && !info.isDefaultEmoji() && !info.isTrendingEmoji() && !info.isFakeClassicEmoji() && !info.isSystem();
  }

  private int xgramMovableCount () {
    int count = 0;
    for (TGStickerSetInfo info : adapter.stickerSets) {
      if (xgramMovable(info)) count++;
    }
    return count;
  }

  /** Picks the held pack up; false when it can't move (then the hold does what it did before). */
  public boolean xgramStartDrag (View v) {
    if (xgramOwner == null || xgramOwner.tdlib() == null || !(v instanceof StickerSectionView) || v.getParent() != recyclerView || !xgramMovable(((StickerSectionView) v).getStickerSet()) || xgramMovableCount() < 2) {
      return false;
    }
    RecyclerView.ViewHolder holder = recyclerView.getChildViewHolder(v);
    if (holder == null) {
      return false;
    }
    v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
    xgramReorder.startDrag(holder);
    return true;
  }

  private void xgramInitReorder () {
    xgramReorder = new androidx.recyclerview.widget.ItemTouchHelper(new androidx.recyclerview.widget.ItemTouchHelper.Callback() {
      private boolean moved;
      @Nullable private TGStickerSetInfo held;

      @Override
      public boolean isLongPressDragEnabled () {
        return false; // started by the pack's own long press (EmojiLayout#onEmojiHeaderLongClick)
      }

      @Override
      public boolean isItemViewSwipeEnabled () {
        return false;
      }

      @Override
      public int getMovementFlags (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
        return holder.getItemViewType() == ViewHolder.TYPE_STICKER_SET ? makeMovementFlags(androidx.recyclerview.widget.ItemTouchHelper.LEFT | androidx.recyclerview.widget.ItemTouchHelper.RIGHT, 0) : 0;
      }

      @Override
      public boolean onMove (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder from, @NonNull RecyclerView.ViewHolder to) {
        if (to.getItemViewType() != ViewHolder.TYPE_STICKER_SET) {
          return false;
        }
        final int offset = adapter.getAddItemCount();
        final int fromIndex = from.getAdapterPosition() - offset, toIndex = to.getAdapterPosition() - offset;
        if (fromIndex < 0 || toIndex < 0 || fromIndex >= adapter.stickerSets.size() || toIndex >= adapter.stickerSets.size() || !xgramMovable(adapter.stickerSets.get(toIndex))) {
          return false;
        }
        adapter.stickerSets.add(toIndex, adapter.stickerSets.remove(fromIndex));
        adapter.notifyItemMoved(fromIndex + offset, toIndex + offset);
        if (!moved) {
          moved = true;
          performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        }
        return true;
      }

      @Override
      public void onSelectedChanged (@Nullable RecyclerView.ViewHolder holder, int actionState) {
        super.onSelectedChanged(holder, actionState);
        if (actionState == androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_DRAG && holder != null && holder.itemView instanceof StickerSectionView) {
          moved = false;
          held = ((StickerSectionView) holder.itemView).getStickerSet();
          holder.itemView.animate().scaleX(1.15f).scaleY(1.15f).setDuration(120).start();
        }
      }

      @Override
      public void clearView (@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
        super.clearView(recyclerView, holder);
        holder.itemView.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
        final TGStickerSetInfo info = held;
        held = null;
        if (moved) {
          moved = false;
          xgramSaveOrder();
        } else if (info != null && xgramOwner != null) {
          xgramOwner.removeStickerSet(info);
        }
      }

      @Override
      public void onSwiped (@NonNull RecyclerView.ViewHolder holder, int direction) { }
    });
    xgramReorder.attachToRecyclerView(recyclerView);
  }

  private void xgramSaveOrder () {
    final org.thunderdog.challegram.telegram.Tdlib tdlib = xgramOwner != null ? xgramOwner.tdlib() : null;
    if (tdlib == null) {
      return;
    }
    final ArrayList<Long> list = new ArrayList<>();
    for (TGStickerSetInfo info : adapter.stickerSets) {
      if (xgramMovable(info)) {
        list.add(info.getId());
      }
    }
    if (list.size() < 2) {
      return;
    }
    final long[] ids = new long[list.size()];
    for (int i = 0; i < ids.length; i++) {
      ids[i] = list.get(i);
    }
    // The panel's packs follow Telegram's update; the strip is in that order already, so it lets the moves pass
    adapter.xgramIgnoreMovesUntil = android.os.SystemClock.uptimeMillis() + 4000L;
    tdlib.send(new org.drinkless.tdlib.TdApi.ReorderInstalledStickerSets(new org.drinkless.tdlib.TdApi.StickerTypeCustomEmoji(), ids), tdlib.typedOkHandler());
  }

  public void moveStickerSection (int fromIndex, int toIndex) {
    int addItems = adapter.getAddIndexCount();
    adapter.moveStickerSection(fromIndex - addItems, toIndex - addItems);
  }

  public void removeStickerSection (int index) {
    adapter.removeStickerSection(index);
    checkStickerSections(true);
  }

  public void setStickerSets (ArrayList<TGStickerSetInfo> stickers) {
    adapter.setStickerSets(stickers);
    checkStickerSections(false);
  }

  public void setMediaSection (boolean isGif) {
    emojiHeaderViewNonPremium.setMediaSection(isGif);
    goToMediaPageSection.getSection().changeIcon(isGif ? R.drawable.deproko_baseline_gif_24 : R.drawable.deproko_baseline_stickers_24);
  }

  public void setIsPremium (boolean isPremium, boolean animated) {
    this.isPremium = isPremium;
    checkStickerSections(animated);
  }

  /** XGram: the row shows the custom emoji packs' icons (else the non-Premium row: Recent to Flags, then the switch). */
  public boolean xgramIsPremium () {
    return isPremium;
  }

  private int shadowColor;

  private void updatePaints (int color) {
    if (color == shadowColor && shadowPaint != null) {
      return;
    }

    LinearGradient shader = new LinearGradient(0, 0, Screen.dp(48), 0, 0, color, Shader.TileMode.CLAMP);
    if (shadowPaint == null) {
      shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    }
    shadowPaint.setShader(shader);
    shadowColor = color;
    invalidate();
  }

  private void checkShadow () {
    float range = recyclerView.computeHorizontalScrollRange();
    float offset = recyclerView.computeHorizontalScrollOffset();
    float extent = recyclerView.computeHorizontalScrollExtent();
    float s = range - offset - extent;

    int alpha = (int) (MathUtils.clamp(s / Screen.dp(20f)) * 255);
    shadowPaint.setAlpha(alpha);
    invalidate();
  }

  @Override
  protected boolean drawChild (Canvas canvas, View child, long drawingTime) {
    if (child == goToMediaPageSection) {
      updatePaints(xgramFadeColor());
      canvas.save();
      canvas.translate(getMeasuredWidth() - Screen.dp(96), 0);
      canvas.drawRect(0, 0, Screen.dp(96), getMeasuredHeight(), shadowPaint);
      canvas.restore();
    } else if (child == xgramBackspace) {
      xgramDrawBackspaceSlot(canvas); // XGram
    }
    return super.drawChild(canvas, child, drawingTime);
  }

  private void checkStickerSections (boolean animated) {
    boolean value = /*adapter.hasStickers() &&*/ isPremium;
    hasStickers.setValue(value, animated);
    if (value) {
      recyclerView.setVisibility(VISIBLE);
      mediaMustBeVisibility = true;
      checkAllowMedia();
    } else {
      emojiHeaderViewNonPremium.setVisibility(VISIBLE);
    }
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    recyclerView.setAlpha(hasStickers.getFloatValue());
    goToMediaPageSection.setAlpha(hasStickers.getFloatValue());
    emojiHeaderViewNonPremium.setAlpha(1f - hasStickers.getFloatValue());
    if (xgramBackspace != null) {
      invalidate(); // XGram: the fade in front of the backspace key follows the strip's alpha
    }
  }

  @Override
  public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) {
    if (hasStickers.getValue()) {
      emojiHeaderViewNonPremium.setVisibility(GONE);
    } else {
      recyclerView.setVisibility(GONE);
      mediaMustBeVisibility = false;
      checkAllowMedia();
    }
  }

  public static class ViewHolder extends RecyclerView.ViewHolder {
    public static final int TYPE_SECTION = 0;
    public static final int TYPE_STICKER_SET = 1;
    public static final int TYPE_SECTIONS_EXPANDABLE = 2;

    public ViewHolder (@NonNull View itemView) {
      super(itemView);
    }

    public static ViewHolder create (Context context, int viewType, ViewController<?> themeProvider, ArrayList<EmojiSection> expandableSections, View.OnClickListener onClickListener, View.OnLongClickListener onLongClickListener) {
      if (viewType == TYPE_SECTION) {
        EmojiSectionView sectionView = new EmojiSectionView(context);
        if (themeProvider != null) {
          themeProvider.addThemeInvalidateListener(sectionView);
        }
        sectionView.setId(R.id.btn_section);
        sectionView.setOnClickListener(onClickListener);
        sectionView.setOnLongClickListener(onLongClickListener);
        sectionView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return new ViewHolder(sectionView);
      } else if (viewType == TYPE_STICKER_SET) {
        StickerSectionView sectionView = new StickerSectionView(context);
        if (themeProvider != null) {
          themeProvider.addThemeInvalidateListener(sectionView);
        }
        sectionView.setOnLongClickListener(onLongClickListener);
        sectionView.setId(R.id.btn_stickerSet);
        sectionView.setOnClickListener(onClickListener);
        sectionView.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return new ViewHolder(sectionView);
      } else if (viewType == TYPE_SECTIONS_EXPANDABLE) {
        EmojiHeaderCollapsibleSectionView v = new EmojiHeaderCollapsibleSectionView(context);
        v.init(expandableSections);
        v.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        v.setOnButtonClickListener(onClickListener);
        if (themeProvider != null) {
          v.setThemeInvalidateListener(themeProvider);
          themeProvider.addThemeInvalidateListener(v);
        }
        return new ViewHolder(v);
      }

      return new ViewHolder(new View(context));
    }
  }

  public static class EmojiLayoutEmojiHeaderAdapter extends RecyclerView.Adapter<ViewHolder> {
    private final ArrayList<EmojiSection> emojiSections;
    private final @Nullable ArrayList<EmojiSection> expandableSections;
    private final ViewController<?> themeProvider;
    private final ArrayList<TGStickerSetInfo> stickerSets;
    private final LinearLayoutManager manager;
    private final int expandableItemSize;
    private final int expandableItemPosition;

    private View.OnClickListener onClickListener;
    private View.OnLongClickListener onLongClickListener;
    private Object selectedObject;

    public EmojiLayoutEmojiHeaderAdapter (LinearLayoutManager manager, ViewController<?> themeProvider, ArrayList<EmojiSection> emojiSections, @Nullable ArrayList<EmojiSection> expandableSections) {
      this.themeProvider = themeProvider;
      this.emojiSections = emojiSections;
      this.stickerSets = new ArrayList<>();
      this.manager = manager;
      this.expandableItemPosition = emojiSections.size();
      this.expandableSections = expandableSections;
      this.expandableItemSize = expandableSections != null ? expandableSections.size(): -1;
    }

    public void setOnClickListener (OnClickListener onClickListener) {
      this.onClickListener = onClickListener;
    }

    public void setOnLongClickListener (OnLongClickListener onLongClickListener) {
      this.onLongClickListener = onLongClickListener;
    }

    public int getAddIndexCount () {
      return emojiSections.size() + (expandableSections != null ? expandableSections.size() - 1: 0);
    }

    public int getAddItemCount () {
      return emojiSections.size() + (expandableItemSize > 0 ? 1 : 0);
    }

    public boolean hasStickers () {
      return !stickerSets.isEmpty();
    }

    public void addStickerSection (int index, TGStickerSetInfo info) {
      stickerSets.add(index, info);
      notifyItemInserted(index + getAddItemCount());
    }

    public void removeStickerSection (int index) {
      if (index >= getAddIndexCount()) {
        index -= getAddIndexCount();
        if (index >= 0 && index < stickerSets.size()) {
          stickerSets.remove(index);
          notifyItemRemoved(index + getAddItemCount());
        }
      } else if (index >= 0 && index < emojiSections.size()) {
        emojiSections.remove(index);
        notifyItemRemoved(index);
      }
    }

    long xgramIgnoreMovesUntil;

    public void moveStickerSection (int fromIndex, int toIndex) {
      if (android.os.SystemClock.uptimeMillis() < xgramIgnoreMovesUntil) {
        return; // XGram: dragged here already (EmojiHeaderView#xgramSaveOrder)
      }
      if (fromIndex < 0 || toIndex < 0 || fromIndex >= stickerSets.size() || toIndex >= stickerSets.size()) {
        return;
      }
      TGStickerSetInfo info = stickerSets.remove(fromIndex);
      stickerSets.add(toIndex, info);
      notifyItemMoved(fromIndex + getAddItemCount(), toIndex + getAddItemCount());
    }

    public void setStickerSets (ArrayList<TGStickerSetInfo> stickers) {
      if (!stickerSets.isEmpty()) {
        int removedCount = stickerSets.size();
        stickerSets.clear();
        notifyItemRangeRemoved(getAddItemCount(), removedCount);
      }
      if (stickers != null && !stickers.isEmpty()) {
        int addedCount;
        if (!stickers.get(0).isSystem()) {
          stickerSets.addAll(stickers);
          addedCount = stickers.size();
        } else {
          addedCount = 0;
          for (int i = 0; i < stickers.size(); i++) {
            TGStickerSetInfo stickerSet = stickers.get(i);
            if (stickerSet.isSystem()) {
              continue;
            }
            stickerSets.add(stickerSet);
            addedCount++;
          }
        }
        notifyItemRangeInserted(getAddItemCount(), addedCount);
      }
    }

    public boolean setSelectedObject (Object obj, boolean animated, RecyclerView.LayoutManager manager) {
      if (this.selectedObject == obj) return false;

      final int oldIndex = indexOfObject(selectedObject);
      final int oldSelectedPosition = getPositionFromIndex(oldIndex);
      final int oldSelectedViewType = getItemViewType(oldSelectedPosition);

      final int index = indexOfObject(obj);
      final int newSelectedPosition = getPositionFromIndex(index);
      final int newSelectedViewType = getItemViewType(newSelectedPosition);

      this.selectedObject = obj;

      if (newSelectedViewType == ViewHolder.TYPE_SECTIONS_EXPANDABLE) {
        View view = manager.findViewByPosition(expandableItemPosition);
        if (view instanceof EmojiHeaderCollapsibleSectionView) {
          ((EmojiHeaderCollapsibleSectionView) view).setSelectedObject((EmojiSection) obj, animated);
        } else {
          notifyItemChanged(newSelectedPosition);
        }
      }

      if (oldSelectedPosition == newSelectedPosition) {
        return true;
      }

      if (newSelectedViewType == ViewHolder.TYPE_STICKER_SET) {
        View view = manager.findViewByPosition(newSelectedPosition);
        if (view instanceof StickerSectionView) {
          ((StickerSectionView) view).setSelectionFactor(1f, animated);
        } else {
          notifyItemChanged(newSelectedPosition);
        }
      } else if (newSelectedViewType == ViewHolder.TYPE_SECTION) {
        ((EmojiSection) getObject(index)).setFactor(1f, animated);
      }

      if (oldIndex == -1) {
        return true;
      }

      if (oldSelectedViewType == ViewHolder.TYPE_STICKER_SET) {
        View view = manager.findViewByPosition(oldSelectedPosition);
        if (view instanceof StickerSectionView) {
          ((StickerSectionView) view).setSelectionFactor(0f, animated);
        } else {
          notifyItemChanged(oldSelectedPosition);
        }
      } else if (oldSelectedViewType == ViewHolder.TYPE_SECTION) {
        ((EmojiSection) getObject(oldIndex)).setFactor(0f, animated);
      } else if (oldSelectedViewType == ViewHolder.TYPE_SECTIONS_EXPANDABLE) {
        View view = manager.findViewByPosition(oldSelectedPosition);
        if (view instanceof EmojiHeaderCollapsibleSectionView) {
          ((EmojiHeaderCollapsibleSectionView) view).setSelectedObject(null, animated);
        } else {
          notifyItemChanged(oldSelectedPosition);
        }
      }

      return true;
    }

    private Object getObject (int i) {
      if (i < 0) return null;
      if (i < emojiSections.size()) {
        return emojiSections.get(i);
      }
      i -= emojiSections.size();
      if (expandableSections != null) {
        if (i < expandableSections.size()) {
          return expandableSections.get(i);
        }
        i -= expandableSections.size();
      }

      return i < stickerSets.size() ? stickerSets.get(i) : null;
    }

    private int indexOfObject (Object obj) {
      Object item;
      int i = 0;
      do {
        item = getObject(i);
        if (obj == item) {
          return i;
        }
        i++;
      } while (item != null);
      return -1;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder (@NonNull ViewGroup parent, int viewType) {
      return ViewHolder.create(parent.getContext(), viewType, themeProvider, expandableSections, onClickListener, onLongClickListener);
    }

    @Override
    public void onBindViewHolder (@NonNull ViewHolder holder, int position) {
      final int viewType = getItemViewType(position);

      if (position > expandableItemPosition && expandableItemSize > 0) {
        position -= 1;
      }

      if (viewType == ViewHolder.TYPE_SECTION) {
        ((EmojiSectionView) holder.itemView).setSection(emojiSections.get(position));
      } else if (viewType == ViewHolder.TYPE_STICKER_SET) {
        TGStickerSetInfo info = stickerSets.get(position - emojiSections.size());
        ((StickerSectionView) holder.itemView).setSelectionFactor(info == selectedObject ? 1f : 0f, false);
        ((StickerSectionView) holder.itemView).setStickerSet(info);
      } else if (viewType == ViewHolder.TYPE_SECTIONS_EXPANDABLE) {
        EmojiSection obj = selectedObject instanceof EmojiSection ? ((EmojiSection) selectedObject) : null;
        ((EmojiHeaderCollapsibleSectionView) holder.itemView).setSelectedObject(obj, false);
      }
    }

    private int getPositionFromIndex (int index) {
      if (expandableItemSize > 0 && index >= expandableItemPosition) {
        if (index < expandableItemPosition + expandableItemSize) {
          return expandableItemPosition;
        } else {
          return index - expandableItemSize + 1;
        }
      }
      return index;
    }

    @Override
    public int getItemViewType (int position) {
      if (position == expandableItemPosition && expandableItemSize > 0) {
        return ViewHolder.TYPE_SECTIONS_EXPANDABLE;
      } else if (position > expandableItemPosition && expandableItemSize > 0) {
        position -= 1;
      }

      if (position < emojiSections.size()) {
        return ViewHolder.TYPE_SECTION;
      } else {
        return ViewHolder.TYPE_STICKER_SET;
      }
    }

    @Override
    public int getItemCount () {
      return emojiSections.size() + stickerSets.size() + (expandableItemSize > 0 ? 1 : 0) ;
    }

    @Override
    public void onViewAttachedToWindow (ViewHolder holder) {
      if (holder.getItemViewType() == ViewHolder.TYPE_STICKER_SET) {
        ((StickerSectionView) holder.itemView).attach();
      }
    }

    @Override
    public void onViewDetachedFromWindow (ViewHolder holder) {
      if (holder.getItemViewType() == ViewHolder.TYPE_STICKER_SET) {
        ((StickerSectionView) holder.itemView).detach();
      }
    }

    @Override
    public void onViewRecycled (ViewHolder holder) {
      if (holder.getItemViewType() == ViewHolder.TYPE_STICKER_SET) {
        ((StickerSectionView) holder.itemView).performDestroy();
      }
    }
  }
}
