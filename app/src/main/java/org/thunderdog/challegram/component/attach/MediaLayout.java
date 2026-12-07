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
 * File created on 19/10/2016
 */
package org.thunderdog.challegram.component.attach;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.collection.LongSparseArray;


import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.InlineResult;
import org.thunderdog.challegram.data.TGUser;
import org.thunderdog.challegram.loader.ImageFile;
import org.thunderdog.challegram.loader.ImageGalleryFile;
import org.thunderdog.challegram.mediaview.AvatarPickerMode;
import org.thunderdog.challegram.mediaview.MediaViewController;
import org.thunderdog.challegram.navigation.ActivityResultHandler;
import org.thunderdog.challegram.navigation.BackHeaderButton;
import org.thunderdog.challegram.navigation.BackListener;
import org.thunderdog.challegram.navigation.CounterHeaderView;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.navigation.NavigationController;
import org.thunderdog.challegram.navigation.TooltipOverlayView;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.telegram.RightId;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.ColorState;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.theme.ThemeChangeListener;
import org.thunderdog.challegram.theme.ThemeListenerList;
import org.thunderdog.challegram.theme.ThemeManager;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.CreatePollController;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.ui.SetSenderController;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.util.HapticMenuHelper;
import org.thunderdog.challegram.util.Permissions;
import org.thunderdog.challegram.widget.NoScrollTextView;
import org.thunderdog.challegram.widget.PopupLayout;
import org.thunderdog.challegram.widget.RootFrameLayout;
import org.thunderdog.challegram.widget.SendButton;
import org.thunderdog.challegram.widget.ShadowView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.DeviceUtils;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.lambda.Destroyable;
import tgx.td.Td;
import tgx.td.TdConstants;

public class MediaLayout extends FrameLayoutFix implements
  MediaBottomBar.Callback, BaseActivity.PopupAnimatorOverride,
  View.OnClickListener, BaseActivity.ActivityListener, ActivityResultHandler, /*ActivityResultCancelHandler,*/ BackListener,
  PopupLayout.AnimatedPopupProvider, PopupLayout.DismissListener, FactorAnimator.Target, ThemeChangeListener, Lang.Listener, Destroyable, PopupLayout.TouchDownInterceptor, RootFrameLayout.MarginModifier {

  private interface MediaCallback { }

  public interface MediaGalleryCallback extends MediaCallback {
    void onSendVideo (ImageGalleryFile file, boolean isFirst);
    void onSendPhoto (ImageGalleryFile file, boolean isFirst);
  }

  public static final long REVEAL_DURATION = 220l;
  public static final long REVEAL_HIDE_DURATION = 285l;

  public static final int MODE_DEFAULT = 0;
  public static final int MODE_LOCATION = 1;
  public static final int MODE_GALLERY = 2;
  public static final int MODE_CUSTOM_POPUP = 3;
  public static final int MODE_AVATAR_PICKER = 4;
  public static final int MODE_CUSTOM_ADAPTER = 5;

  private int mode;
  private @AvatarPickerMode int avatarPickerMode = AvatarPickerMode.NONE;
  private @Nullable MediaCallback callback;

  // Data
  private boolean noMediaAccess;
  private @Nullable MessagesController target;

  // Children
  private MediaBottomBaseController<?>[] controllers;
  private @Nullable MediaBottomBar bottomBar;
  private @Nullable ShadowView shadowView;
  private MediaBottomBaseController<?> currentController;

  private View customBottomBar;

  private final ThemeListenerList themeListeners = new ThemeListenerList();

  private final ViewController<?> parent;

  /** XGram Check In: set to pick a destination; a picked place goes here and nothing is sent. */
  public @Nullable com.fahadali.xgram.checkin.XgramCheckInSheet.PickListener xgramPickListener;
  private boolean xgramPicked;

  public MediaLayout (ViewController<?> context) {
    super(context.context());
    this.parent = context;
  }

  private int extraBottomInset, extraBottomInsetWithoutIme;

  private void setExtraBottomInset (int extraBottomInset, int extraBottomInsetWithoutIme) {
    if (this.extraBottomInset != extraBottomInset || this.extraBottomInsetWithoutIme != extraBottomInsetWithoutIme) {
      final boolean xgramImeWasVisible = xgramImeVisible();
      this.extraBottomInset = extraBottomInset;
      this.extraBottomInsetWithoutIme = extraBottomInsetWithoutIme;
      if (bottomBar != null) {
        bottomBar.setBottomInset(extraBottomInsetWithoutIme);
      }
      for (MediaBottomBaseController<?> controller : controllers) {
        if (controller != null) {
          controller.setBottomInset(extraBottomInset, extraBottomInsetWithoutIme);
        }
      }
      xgramOnInsetsChanged(xgramImeWasVisible); // XGram: the caption field's emoji panel gives way to the keyboard
      xgramLayoutPill(); // XGram: the caption row stays above the bar and the keyboard
    }
  }

  @Override
  public void onApplyMarginInsets (View child, LayoutParams params, Rect legacyInsets, Rect insets, Rect insetsWithoutIme) {
    int left = legacyInsets.left, right = legacyInsets.right;
    if (xgramFindPaneMargins()) {
      // XGram: within its pane (see xgramPaneView)
      left = Math.max(left, xgramPaneLeft);
      right = Math.max(right, xgramPaneRight);
    }
    Views.setMargins(params, left, legacyInsets.top, right, 0);
    setExtraBottomInset(insets.bottom, insetsWithoutIme.bottom);
  }

  // XGram: with two panes (or the navigation rail) the sheet covers only the pane it was opened from (the chat), not
  // the chat list beside it nor the rail: its corners, handle, lists and navigation bar are as wide as that pane, while
  // the popup's scrim still dims the whole window (a tap on it closes the sheet). Its margins are set on every measure
  // of the popup (onApplyMarginInsets) from where the pane was laid out; when the pane moves (fold, unfold, the rail
  // coming or going) the popup measures again. Telegram X's single pane and the cover screen keep the full width.

  private int xgramPaneLeft, xgramPaneRight;
  private @Nullable View xgramWatchedPane;
  private @Nullable View.OnLayoutChangeListener xgramPaneListener;
  private @Nullable Runnable xgramRelayout;

  /** The pane (a navigation's view) the sheet belongs to while it is kept within it, else null. */
  private @Nullable View xgramPaneView () {
    if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return null;
    }
    BaseActivity activity = UI.getContext(getContext());
    com.fahadali.xgram.layout.XgramTwoPane twoPane = activity != null ? activity.xgramTwoPane() : null;
    if (twoPane == null || !(twoPane.isActive() || twoPane.isRailShown())) {
      return null;
    }
    NavigationController navigation = parent != null && !parent.isDestroyed() ? parent.getParentOrSelf().navigationController() : null;
    if (navigation == null || navigation.isDestroyed()) {
      navigation = activity.navigation();
    }
    View pane = navigation != null && !navigation.isDestroyed() ? navigation.getValue() : null;
    return pane != null && pane.getParent() != null && pane.getWidth() > 0 ? pane : null;
  }

  /**
   * Sets {@link #xgramPaneLeft} and {@link #xgramPaneRight}: the space between the popup's sides and the pane's, from
   * the pane's last layout (absolute, so a right-to-left layout with the chat on the left needs nothing more). False
   * when the sheet takes the popup's whole width.
   */
  private boolean xgramFindPaneMargins () {
    View pane = xgramPaneView();
    View host = getParent() instanceof View ? (View) getParent() : null;
    if (pane == null || host == null || !(host.getParent() instanceof View)) {
      return false;
    }
    View root = (View) host.getParent();
    int left = pane.getLeft();
    android.view.ViewParent p = pane.getParent();
    while (p instanceof View && p != root) {
      left += ((View) p).getLeft();
      p = p.getParent();
    }
    if (p != root) {
      return false; // the pane is not under the popup's parent
    }
    final boolean hostLaidOut = host.getWidth() > 0;
    final int hostWidth = hostLaidOut ? host.getWidth() : root.getWidth();
    left -= hostLaidOut ? host.getLeft() : 0;
    final int right = hostWidth - (left + pane.getWidth());
    if (left <= 0 && right <= 0) {
      return false;
    }
    xgramPaneLeft = Math.max(0, left);
    xgramPaneRight = Math.max(0, right);
    return true;
  }

  @Override
  protected void onAttachedToWindow () {
    super.onAttachedToWindow();
    xgramWatchPane();
  }

  @Override
  protected void onDetachedFromWindow () {
    super.onDetachedFromWindow();
    xgramUnwatchPane();
  }

  /** Measures the popup again whenever the pane moves sideways or changes width. */
  private void xgramWatchPane () {
    if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return;
    }
    BaseActivity activity = UI.getContext(getContext());
    NavigationController navigation = parent != null && !parent.isDestroyed() ? parent.getParentOrSelf().navigationController() : null;
    if (navigation == null && activity != null) {
      navigation = activity.navigation();
    }
    View pane = navigation != null && !navigation.isDestroyed() ? navigation.getValue() : null;
    if (pane == null || pane == xgramWatchedPane) {
      return;
    }
    xgramUnwatchPane();
    if (xgramPaneListener == null) {
      xgramRelayout = () -> {
        View host = getParent() instanceof View ? (View) getParent() : null;
        if (host != null) {
          host.requestLayout();
        }
      };
      xgramPaneListener = (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
        if (left != oldLeft || right != oldRight) {
          removeCallbacks(xgramRelayout);
          post(xgramRelayout); // not during the layout pass that moved the pane
        }
      };
    }
    pane.addOnLayoutChangeListener(xgramPaneListener);
    xgramWatchedPane = pane;
  }

  private void xgramUnwatchPane () {
    if (xgramWatchedPane != null && xgramPaneListener != null) {
      xgramWatchedPane.removeOnLayoutChangeListener(xgramPaneListener);
    }
    xgramWatchedPane = null;
    if (xgramRelayout != null) {
      removeCallbacks(xgramRelayout);
    }
  }

  public Tdlib tdlib () {
    return parent.tdlib();
  }

  public void initDefault (MessagesController target) {
    init(MODE_DEFAULT, target);
  }

  public int getMode () {
    return mode;
  }

  public int getAvatarPickerMode () {
    return avatarPickerMode;
  }

  private boolean singleMediaMode;

  public void setSingleMediaMode (boolean singleMediaMode) {
    this.singleMediaMode = singleMediaMode;
  }

  public boolean inSingleMediaMode () {
    return singleMediaMode || avatarPickerMode != AvatarPickerMode.NONE || mode == MODE_AVATAR_PICKER;
  }

  public void setAvatarPickerMode (@AvatarPickerMode int avatarPickerMode) {
    this.avatarPickerMode = avatarPickerMode;
  }

  private boolean rtl, needVote;

  private ItemsAdapter itemsAdapter;

  public void setItemsAdapter (ItemsAdapter itemsAdapter) {
    this.itemsAdapter = itemsAdapter;
  }

  public interface ItemsAdapter {
    MediaBottomBar.BarItem[] getBottomBarItems ();
    int getDefaultItemIndex ();
    MediaBottomBaseController<?> createControllerForIndex(int index);
    boolean needBottomBar ();
  }

  public void init (int mode, MessagesController target) {
    this.mode = mode;
    this.target = target;
    this.rtl = Lang.rtl();
    this.needVote = false;
    final MediaBottomBar.BarItem[] items;
    final int index;

    switch (mode) {
      case MODE_LOCATION: {
        items = new MediaBottomBar.BarItem[] {
          new MediaBottomBar.BarItem(R.drawable.baseline_location_on_24, R.string.Location, ColorId.attachLocation, Screen.dp(1f))
        };
        index = 0;
        break;
      }
      case MODE_AVATAR_PICKER:
      case MODE_GALLERY: {
        items = new MediaBottomBar.BarItem[] {
          new MediaBottomBar.BarItem(R.drawable.baseline_location_on_24, R.string.Gallery, ColorId.attachPhoto, Screen.dp(1f))
        };
        index = 0;
        break;
      }
      case MODE_CUSTOM_ADAPTER: {
        items = itemsAdapter.getBottomBarItems();
        index = itemsAdapter.getDefaultItemIndex();
        if (itemsAdapter.needBottomBar()) {
          mode = MODE_DEFAULT;
        }
        break;
      }
      default: {
        this.needVote = tdlib().canSendPolls(getTargetChatId());
        if (rtl) {
          items = new MediaBottomBar.BarItem[]{
            needVote ?
              new MediaBottomBar.BarItem(R.drawable.baseline_poll_24, R.string.CreatePoll, ColorId.attachInlineBot) :
              new MediaBottomBar.BarItem(R.drawable.deproko_baseline_bots_24, R.string.InlineBot, ColorId.attachInlineBot),
            new MediaBottomBar.BarItem(R.drawable.baseline_location_on_24, R.string.Location, ColorId.attachLocation, Screen.dp(1f)),
            new MediaBottomBar.BarItem(R.drawable.baseline_image_24, R.string.Gallery, ColorId.attachPhoto),
            new MediaBottomBar.BarItem(R.drawable.baseline_insert_drive_file_24, R.string.File, ColorId.attachFile),
            new MediaBottomBar.BarItem(R.drawable.baseline_person_24, R.string.AttachContact, ColorId.attachContact, Screen.dp(1f))
          };
        } else {
          items = new MediaBottomBar.BarItem[]{
            new MediaBottomBar.BarItem(R.drawable.baseline_person_24, R.string.AttachContact, ColorId.attachContact, Screen.dp(1f)),
            new MediaBottomBar.BarItem(R.drawable.baseline_insert_drive_file_24, R.string.File, ColorId.attachFile),
            new MediaBottomBar.BarItem(R.drawable.baseline_image_24, R.string.Gallery, ColorId.attachPhoto),
            new MediaBottomBar.BarItem(R.drawable.baseline_location_on_24, R.string.Location, ColorId.attachLocation, Screen.dp(1f)),
            needVote ?
              new MediaBottomBar.BarItem(R.drawable.baseline_poll_24, R.string.CreatePoll, ColorId.attachInlineBot) :
              new MediaBottomBar.BarItem(R.drawable.deproko_baseline_bots_24, R.string.InlineBot, ColorId.attachInlineBot)
          };
        }
        index = 2;
        mode = MODE_DEFAULT;
        break;
      }
    }

    controllers = new MediaBottomBaseController<?>[items.length];

    if (mode == MODE_DEFAULT) {
      bottomBar = new MediaBottomBar(getContext());
      bottomBar.setBottomInset(extraBottomInsetWithoutIme);
      bottomBar.setItems(items, index);
      bottomBar.setCallback(this);
      shadowView = new ShadowView(getContext());
      shadowView.setSimpleTopShadow(true);
      themeListeners.addThemeInvalidateListener(bottomBar);
      FrameLayoutFix.LayoutParams params = FrameLayoutFix.newParams(shadowView.getLayoutParams());
      params.bottomMargin = bottomBar.getLayoutParams().height;
      params.gravity = Gravity.BOTTOM;
      shadowView.setLayoutParams(params);
      themeListeners.addThemeInvalidateListener(shadowView);
      if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
        shadowView.setVisibility(View.GONE); // XGram: the Material 3 Expressive navigation bar has no shadow
      }
    }

    currentController = getControllerForIndex(index);
    View controllerView = currentController.getValue();
    if (currentController != null) {
      setAllowSpoiler(currentController.allowSpoiler());
    }

    addView(controllerView);
    if (mode == MODE_DEFAULT) {
      addView(bottomBar);
      addView(shadowView);
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && false) { // FIXME
      setElevation(Screen.dp(10f));
      setTranslationZ(Screen.dp(1f));
      setOutlineProvider(new android.view.ViewOutlineProvider() {
        @RequiresApi(Build.VERSION_CODES.LOLLIPOP)
        @Override
        public void getOutline (View view, android.graphics.Outline outline) {
          int top = currentController.getCurrentHeight() + (int) currentController.getValue().getTranslationY();
          int bottom = getMeasuredHeight();

          int left = 0;
          int right = getMeasuredWidth();

          outline.setRect(left, top, right, bottom);
        }
      });
    }

    setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    ThemeManager.instance().addThemeListener(this);
    Lang.addLanguageListener(this);
  }

  public void initCustom () {
    mode = MODE_CUSTOM_POPUP;
    controllers = new MediaBottomBaseController<?>[1];
    currentController = getControllerForIndex(0);
    View controllerView = currentController.getValue();

    addView(controllerView);

    if (mode == MODE_DEFAULT) {
      setCustomBottomBar(currentController.createCustomBottomBar());
    }

    setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    ThemeManager.instance().addThemeListener(this);
    Lang.addLanguageListener(this);
  }

  public void setCustomBottomBar (View bottomBar) {
    addView(customBottomBar = bottomBar);
    themeListeners.addThemeInvalidateListener(customBottomBar);
    customBottomBar.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
    customBottomBar.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.EXACTLY);
  }

  public View getCustomBottomBar () {
    return customBottomBar;
  }

  @Override
  public void onLanguagePackEvent (int event, int arg1) {
    if (Lang.hasDirectionChanged(event, arg1)) {
      // TODO checkRtl();
    }
  }

  @Override
  public boolean needsTempUpdates () {
    return true;
  }

  @Override
  public void onThemeColorsChanged (boolean areTemp, ColorState state) {
    themeListeners.onThemeColorsChanged(areTemp);
    if (headerView != null) {
      MediaBottomBaseController<?> c = getCurrentController();
      if (c != null) {
        headerView.resetColors(c, null);
      }
    }
  }

  public void setCallback (@NonNull MediaCallback callback) {
    this.callback = callback;
  }

  public boolean inSpecificMode () {
    return mode != MODE_DEFAULT;
  }

  public void onConfirmExit (boolean isExitingSelection) {
    if (isExitingSelection) {
      cancelMultiSelection();
    } else {
      hide(false);
    }
  }

  @Override
  public boolean onBackPressed (boolean fromTop, boolean commit) {
    if (xgramEmojiShown) {
      // XGram: Back closes the caption field's emoji panel first, as the keyboard
      if (commit) {
        xgramCloseEmoji(false);
      }
      return true;
    }
    MediaBottomBaseController<?> c = getCurrentController();
    if (c.isAnimating()) {
      return true;
    }
    if (c.performOnBackPressed(fromTop, commit)) {
      return true;
    }
    if (counterView != null && counterView.isEnabled()) {
      if (commit) {
        if (!c.showExitWarning(false, commit)) {
          cancelMultiSelection();
        }
      }
      return true;
    }
    if (c.isExpanded()) {
      if (commit) {
        c.collapseToStart();
      }
      return true;
    }
    return c.showExitWarning(false, commit);
  }

  public long getTargetChatId () {
    return target != null ? target.getChatId() : 0;
  }

  @Nullable
  public TdApi.MessageTopic getTargetTopicId () {
    return target != null ? target.getMessageTopicId() : null;
  }

  public boolean areScheduledOnly () {
    return target != null && target.areScheduledOnly();
  }

  public MessagesController getTarget () {
    return target;
  }

  public int getCurrentContentWidth () {
    View pane = xgramPaneView();
    if (pane != null) {
      // XGram: kept within its pane, the sheet is as wide as that pane, not the window
      return bottomBar != null ? bottomBar.getCurrentBarWidth(pane.getWidth()) : pane.getWidth();
    }
    return bottomBar != null ? bottomBar.getCurrentBarWidth() : Screen.currentWidth();
  }

  public HeaderView getHeaderView () {
    if (headerView == null) {
      prepareHeader();
    }
    return headerView;
  }

  private MediaBottomBaseController<?> getControllerForIndex (int index) {
    MediaBottomBaseController<?> c = controllers[index];
    if (c == null) {
      c = createControllerForIndex(index);
      c.attachToThemeListeners(themeListeners);
      c.setBottomInset(extraBottomInsetWithoutIme, extraBottomInsetWithoutIme);
      controllers[index] = c;
    }
    return c;
  }

  public MediaBottomBaseController<?> createControllerForIndex (int index) {
    switch (mode) {
      case MODE_LOCATION: {
        return new MediaBottomLocationController(this);
      }
      case MODE_AVATAR_PICKER:
      case MODE_GALLERY: {
        MediaBottomGalleryController c = new MediaBottomGalleryController(this);
        c.setArguments(new MediaBottomGalleryController.Arguments(mode == MODE_GALLERY || (mode == MODE_AVATAR_PICKER && avatarPickerMode == AvatarPickerMode.NONE)));
        return c;
      }
      case MODE_CUSTOM_ADAPTER: {
        return itemsAdapter.createControllerForIndex(index);
      }
    }
    if (rtl) {
      index = controllers.length - index - 1;
    }
    switch (index) {
      case 0: return new MediaBottomContactsController(this);
      case 1: return new MediaBottomFilesController(this);
      case 2: return new MediaBottomGalleryController(this);
      case 3: return new MediaBottomLocationController(this);
      case 4: return new MediaBottomInlineBotsController(this);
      default: throw new IllegalArgumentException("Unknown index passed: " + index);
    }
  }

  private MediaBottomBaseController<?> getCurrentController () {
    return bottomBar != null ? controllers[bottomBar.getCurrentIndex()] : controllers[0];
  }

  private boolean disallowGallerySystemPicker;

  public void setDisallowGallerySystemPicker (boolean disallowGallerySystemPicker) {
    this.disallowGallerySystemPicker = disallowGallerySystemPicker;
  }

  public boolean isDisallowGallerySystemPicker () {
    return disallowGallerySystemPicker;
  }

  // Setters

  public void setNoMediaAccess () {
    noMediaAccess = true;
  }

  // Interaction

  public void preload (Runnable after, long timeout) {
    getCurrentController().preload(after, timeout);
  }

  private PopupLayout popupLayout;

  public void show () {
    show(false);
  }

  public void show (boolean overlayStatusBar) {
    popupLayout = new PopupLayout(getContext());
    popupLayout.setTouchDownInterceptor(this);
    popupLayout.setActivityListener(this);
    popupLayout.setHideKeyboard();
    popupLayout.setDismissListener(this);
    popupLayout.setNeedRootInsets();
    popupLayout.setOverlayStatusBar(overlayStatusBar);
    popupLayout.init(true);
    popupLayout.showAnimatedPopupView(this, this);
  }

  @Override
  public boolean onBackgroundTouchDown (PopupLayout popupLayout, MotionEvent e) {
    MediaBottomBaseController<?> c = getCurrentController();
    return c != null && c.showExitWarning(false, true);
  }

  @Override
  public void prepareShowAnimation () {

  }

  private PopupLayout openingPopup;

  @Override
  public void launchShowAnimation (PopupLayout openingPopup) {
    this.openingPopup = openingPopup;
    createCustomShowAnimator().start();
  }

  private PopupLayout pendingPopup;

  @Override
  public boolean launchHideAnimation (PopupLayout popup, FactorAnimator ignored) {
    xgramCloseEmoji(false); // XGram: the caption field's emoji panel goes as the sheet starts to (a tap on the scrim too)
    pendingPopup = popup;
    Animator animator = createCustomHideAnimator();
    if (animator != null) {
      animator.start();
      return true;
    } else {
      pendingPopup = null;
    }
    return false;
  }

  private boolean hideCircular;
  private boolean hidden;

  public void setForceHidden () {
    xgramPendingSection = -1; // XGram M3E: no deferred tab switch on the way out
    xgramCloseEmoji(false); // XGram: the caption field's emoji panel closes with the sheet
    if (!hidden) {
      hidden = true;
      onCurrentColorChanged();
    }
  }

  public boolean isHidden () {
    return hidden;
  }

  public void forceHide () {
    xgramPendingSection = -1;
    xgramCloseEmoji(false); // XGram: the caption field's emoji panel closes with the sheet
    if (!hidden) {
      hidden = true;
      popupLayout.hideWindow(false);
    }
  }

  public void hide (boolean multi) {
    if (hidden) {
      return;
    }
    setForceHidden();
    hideCircular = multi;

    popupLayout.hideWindow(true);
  }

  public boolean isVisible () {
    return popupLayout != null && !popupLayout.isWindowHidden();
  }

  // Callbacks

  @Override
  public void onActivityResult (int requestCode, int resultCode, Intent data) {
    if (requestCode == Intents.ACTIVITY_RESULT_MANAGE_STORAGE) {
      onActivityPermissionResult(Intents.ACTIVITY_RESULT_MANAGE_STORAGE, UI.getContext(getContext()).permissions().canManageStorage());
      return;
    }

    ViewController<?> c = getCurrentController();
    if (c instanceof ActivityResultHandler) {
      ((ActivityResultHandler) c).onActivityResult(requestCode, resultCode, data);
    }
  }

  @Override
  public void onActivityPause () {
    getCurrentController().onActivityPause();
  }

  @Override
  public void onActivityResume () {
    getCurrentController().onActivityResume();
  }

  @Override
  public void onActivityDestroy () {
    for (MediaBottomBaseController<?> controller : controllers) {
      if (controller != null) {
        controller.onActivityDestroy();
      }
    }
  }

  private boolean ignorePermissions;

  @Override
  public void onActivityPermissionResult (int code, boolean granted) {
    switch (code) {
      case BaseActivity.REQUEST_FINE_LOCATION: {
        if (granted) {
          MediaBottomLocationController c = (MediaBottomLocationController) getControllerForIndex(inSpecificMode() ? 0 : 3);
          c.onLocationPermissionOk();
        } else {
          ViewController<?> c = UI.getCurrentStackItem(getContext());
          if (c != null) {
            c.openMissingLocationPermissionAlert(false);
          }
        }
        break;
      }
      case BaseActivity.REQUEST_USE_CAMERA: {
        if (granted) {
          openCamera();
        } else {
          ViewController<?> c = UI.getCurrentStackItem(getContext());
          if (c != null) {
            c.openMissingCameraPermissionAlert();
          }
        }
        break;
      }
      case Intents.ACTIVITY_RESULT_MANAGE_STORAGE:
      case BaseActivity.REQUEST_READ_STORAGE: {
        if (requestedPermissionIndex == 1) {
          if (granted) {
            if (bottomBar != null) {
              bottomBar.setSelectedIndex(1);
            }
          } else {
            ViewController<?> c = UI.getCurrentStackItem(getContext());
            if (c != null) {
              c.openMissingStoragePermissionAlert();
            }
          }
        }
        break;
      }
    }
    requestedPermissionIndex = -1;
  }

  private MediaBottomBaseController<?> from;
  private View fromView, toView;
  private int fromHeight, toHeight;
  private float fromY;

  private int requestedPermissionIndex = -1;

  // XGram M3E: a tab tapped while the sheet height settles (after a drag, expandFully, collapseToStart) switches once
  // the settle ends, instead of being dropped after its click feedback. A settle to full height drops it (the bar is
  // leaving); a new drag or the hide clears it.
  private int xgramPendingSection = -1;
  private boolean xgramPendingIgnorePermissions;

  void xgramClearPendingSection () {
    xgramPendingSection = -1;
  }

  void xgramOnHeightSettled (MediaBottomBaseController<?> c) {
    if (c == getCurrentController() && xgramPendingSection >= 0 && bottomBar != null && !hidden && popupLayout != null && !popupLayout.isWindowHidden()) {
      final int i = xgramPendingSection;
      xgramPendingSection = -1;
      bottomBar.setSelectedIndex(i, xgramPendingIgnorePermissions);
    }
  }

  @Override
  public boolean onBottomPrepareSectionChange (int fromIndex, int toIndex, boolean ignorePermissionsRequest) {
    if (counterFactor != 0f || (counterAnimator != null && counterAnimator.isAnimating()) || getCurrentController().isAnimating()) {
      return false;
    }
    if (getCurrentController().xgramIsSettling()) {
      // XGram: the sheet height still settles: the tap waits for it
      xgramPendingSection = getCurrentController().xgramSettlesToStart() ? toIndex : -1;
      xgramPendingIgnorePermissions = ignorePermissionsRequest;
      return false;
    }
    xgramPendingSection = -1;

    switch (toIndex) {
      case 3: {
        // XGram: the map is MapLibre (OpenStreetMap), it needs neither Google Maps nor its key (Android 6+)
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M) {
          ViewController<?> c = UI.getCurrentStackItem(getContext());
          if (c != null) {
            c.openMissingGoogleMapsAlert();
          } else {
            UI.showToast(R.string.NoGoogleMaps, Toast.LENGTH_LONG);
          }
          return false;
        }
        break;
      }
      case 1: {
        if (!ignorePermissionsRequest && UI.getContext(getContext()).permissions().requestReadExternalStorage(Permissions.ReadType.ALL, grantType -> {
          // ignore grantType
          if (bottomBar != null) {
            bottomBar.setSelectedIndex(toIndex, true);
          }
        })) {
          return false;
        }
        break;
      }
      case 4: {
        if (needVote) {
          if (target != null && target.isFocused()) {
            long chatId = getTargetChatId();
            if (chatId != 0 && com.fahadali.xgram.chats.XgramAttachBots.showPollMenu(target, chatId)) {
              // XGram: one menu for a poll, a checklist (Premium) and the bots you added to the attachment menu
              hide(false);
            } else if (chatId != 0) {
              CreatePollController c = new CreatePollController(target.context(), target.tdlib());
              c.setArguments(new CreatePollController.Args(
                chatId,
                target.getMessageTopicId(),
                target.getInputSuggestedPostInfo(null),
                target
              ));
              parent.navigateTo(c);
              hide(false);
            }
          }
          return false;
        }
        break;
      }
    }

    setNeedSpoiler(false);

    MediaBottomBaseController<?> to;

    from = controllers[fromIndex];
    fromHeight = from.getCurrentHeight();
    fromView = from.getValue();
    fromY = fromView.getTranslationY();

    to = getControllerForIndex(toIndex);
    toView = to.getValue();
    toHeight = to.getStartHeight();
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      xgramBeginSwitch(to); // XGram: Material 3 Expressive crossfade on one sheet
      return true;
    }
    toView.setTranslationY(toHeight);
    if (to.isPaused()) {
      to.onActivityResume();
    }

    addView(toView, 1);

    return true;
  }

  // XGram: Material 3 Expressive tab switch. MediaBottomBar drives it with one spring (standard spatial default) that
  // also moves its indicator. The incoming page is added in place (translation 0, alpha 0) and laid out before its first
  // frame. One sheet, drawn here under both pages, goes from the outgoing page's height to the incoming one's; the
  // outgoing page fades out by .6 of the spring's travel, the incoming one fades in from .25 and grows from .92 about the
  // sheet top. The fades overlap: a strict fade through (out by .35, in from .35) left the sheet empty for a frame or two,
  // as the spring covers its first third within about three frames. The outgoing page pauses once it is invisible; the
  // location map resumes as the incoming page starts to show. Reduce motion: a 150ms crossfade at the incoming height.
  // Expressive design off keeps Telegram X's slide.

  /** XGram: where (in the switch spring's travel) the outgoing page is gone and the incoming one starts to show. */
  private static final float XGRAM_SWITCH_OUT_END = .6f, XGRAM_SWITCH_IN_START = .25f;

  private static float xgramSwitchOutAlpha (float p) {
    return 1f - com.fahadali.xgram.appearance.XgramMotion.clamp01(p / XGRAM_SWITCH_OUT_END);
  }

  private static float xgramSwitchInAlpha (float p) {
    return com.fahadali.xgram.appearance.XgramMotion.clamp01((p - XGRAM_SWITCH_IN_START) / (1f - XGRAM_SWITCH_IN_START));
  }

  private boolean xgramSwitching, xgramSwitchReduce, xgramFromPausedEarly, xgramResumePending;
  private @Nullable MediaBottomBaseController<?> xgramSwitchTo;
  private float xgramSwitchProgress;

  private void xgramBeginSwitch (MediaBottomBaseController<?> to) {
    xgramSwitching = true;
    xgramSwitchTo = to;
    xgramSwitchReduce = com.fahadali.xgram.appearance.XgramMotion.reduce();
    xgramFromPausedEarly = false;
    xgramResumePending = false;
    xgramSwitchProgress = 0f;
    toView.setTranslationY(0f);
    toView.setAlpha(0f);
    toView.setScaleX(1f);
    toView.setScaleY(1f);
    if (to.isPaused()) {
      if (to instanceof MediaBottomLocationController) {
        xgramResumePending = true;
      } else {
        to.onActivityResume();
      }
    }
    from.xgramSetSwitching(true);
    to.xgramSetSwitching(true);
    addView(toView, 1);
    xgramLayoutNow(toView);
    xgramApplySwitch(0f);
    xgramUpdatePill(); // the caption field leaves with the gallery tab
  }

  /** Measures and lays out a page just added, so its first frame is complete. */
  private void xgramLayoutNow (View v) {
    final int width = getMeasuredWidth(), height = getMeasuredHeight();
    if (width <= 0 || height <= 0) {
      return;
    }
    ViewGroup.LayoutParams params = v.getLayoutParams();
    int marginLeft = 0, marginTop = 0, marginRight = 0, marginBottom = 0;
    if (params instanceof MarginLayoutParams) {
      MarginLayoutParams margins = (MarginLayoutParams) params;
      marginLeft = margins.leftMargin;
      marginTop = margins.topMargin;
      marginRight = margins.rightMargin;
      marginBottom = margins.bottomMargin;
    }
    final int childWidth = Math.max(0, width - getPaddingLeft() - getPaddingRight() - marginLeft - marginRight);
    final int childHeight = Math.max(0, height - getPaddingTop() - getPaddingBottom() - marginTop - marginBottom);
    v.measure(MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(childHeight, MeasureSpec.EXACTLY));
    final int left = getPaddingLeft() + marginLeft, top = getPaddingTop() + marginTop;
    v.layout(left, top, left + childWidth, top + childHeight);
  }

  private void xgramApplySwitch (float factor) {
    final MediaBottomBaseController<?> to = xgramSwitchTo;
    if (to == null || from == null || toView == null || fromView == null) {
      return;
    }
    final float p = com.fahadali.xgram.appearance.XgramMotion.clamp01(factor);
    xgramSwitchProgress = p;
    final int targetHeight = to.getCurrentHeight();
    final int height = xgramSwitchReduce ? targetHeight : Math.round(fromHeight + (targetHeight - fromHeight) * factor);
    from.xgramSetTransitionHeight(height);
    to.xgramSetTransitionHeight(height);
    final float outAlpha = xgramSwitchReduce ? 1f - p : xgramSwitchOutAlpha(p);
    final float inAlpha = xgramSwitchReduce ? p : xgramSwitchInAlpha(p);
    fromView.setAlpha(outAlpha);
    toView.setAlpha(inAlpha);
    final float scale = xgramSwitchReduce ? 1f : .92f + .08f * factor;
    toView.setPivotX(toView.getWidth() / 2f);
    toView.setPivotY(to.xgramListTop());
    toView.setScaleX(scale);
    toView.setScaleY(scale);
    if (!xgramFromPausedEarly && outAlpha <= 0f) {
      xgramFromPausedEarly = true;
      from.onActivityPause(); // the gallery camera, the map: nothing renders unseen
    }
    if (xgramResumePending && p >= XGRAM_SWITCH_IN_START) {
      xgramResumePending = false;
      to.onActivityResume();
    }
    invalidate();
  }

  private void xgramEndSwitch () {
    final MediaBottomBaseController<?> to = xgramSwitchTo;
    xgramSwitching = false;
    xgramSwitchTo = null;
    if (fromView != null) {
      fromView.setAlpha(1f);
    }
    if (toView != null) {
      toView.setAlpha(1f);
      toView.setScaleX(1f);
      toView.setScaleY(1f);
    }
    if (from != null) {
      from.xgramSetSwitching(false);
    }
    if (to != null) {
      if (xgramResumePending) {
        to.onActivityResume();
      }
      to.xgramSetSwitching(false);
    }
    xgramResumePending = false;
    invalidate();
  }

  @Override
  protected void dispatchDraw (android.graphics.Canvas c) {
    final MediaBottomBaseController<?> to = xgramSwitchTo;
    if (xgramSwitching && to != null && from != null && toView != null && toView.getParent() == this) {
      // XGram: the one sheet of a tab switch, under both pages
      final float p = xgramSwitchProgress;
      final int color = ColorUtils.fromToArgb(from.xgramSheetColor(), to.xgramSheetColor(), p);
      final int saveCount = c.save();
      c.translate(toView.getLeft(), toView.getTop() + toView.getTranslationY());
      to.xgramDrawSwitchSheet(c, toView.getWidth(), toView.getHeight(), color);
      c.restoreToCount(saveCount);
    }
    super.dispatchDraw(c);
  }

  public interface MediaViewArgumentsEditor {
    MediaViewController.Args edit (MediaViewController.Args args);
  }

  private MediaViewArgumentsEditor mediaViewControllerArgumentsEditor;

  public void setMediaViewControllerArgumentsEditor (MediaViewArgumentsEditor mediaViewControllerArgumentsEditor) {
    this.mediaViewControllerArgumentsEditor = mediaViewControllerArgumentsEditor;
  }

  public MediaViewController.Args prepareMediaViewArguments (MediaViewController.Args args) {
    if (mediaViewControllerArgumentsEditor != null) {
      return mediaViewControllerArgumentsEditor.edit(args);
    }

    return args;
  }

  @Override
  public void onBottomSectionChanged (int index) {
    if (xgramSwitching) {
      xgramEndSwitch(); // XGram
    }
    removeView(fromView);
    from.resetState();
    from.onActivityPause();
    currentController = controllers[index];
    controllers[index].onCompleteShow(false);
    onCurrentColorChanged();
    xgramUpdatePill(); // XGram: the caption field belongs to the gallery tab
    if (mode == MODE_DEFAULT && target != null) {
      target.setBroadcastAction(controllers[index].getBroadcastingAction());
    }
  }

  @Override
  public void onBottomFactorChanged (float factor) {
    if (xgramSwitching) {
      xgramApplySwitch(factor); // XGram
      onCurrentColorChanged();
      return;
    }
    fromView.setTranslationY(fromY + Math.round((float) fromHeight * factor));
    toView.setTranslationY(toHeight - Math.round(toHeight * factor));
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
      invalidateOutline();
    }
    onCurrentColorChanged();
  }

  // XGram M3E: the navigation bar is part of the sheet, so a vertical drag on it drags the sheet (up to full height,
  // down to close) like one on the handle band or the list: MediaLayout takes the drag from the bar once it moves past
  // the slop vertically and hands it to the page (MediaContentView#xgramStartMove); sideways the bar keeps it (its
  // fling switches tabs). At full height the top app bar that replaces the handle does the same (the list at its top).
  // While items are selected the bar is the selection bar and keeps every touch (the send button's menu is a press and
  // drag).

  private final com.fahadali.xgram.appearance.XgramSheetDrag.Tracker xgramBarTracker = new com.fahadali.xgram.appearance.XgramSheetDrag.Tracker();
  private boolean xgramBarTracking, xgramBarDragging;
  private @Nullable MediaContentView xgramBarDragView;
  private float xgramBarOffsetX, xgramBarOffsetY;

  @Override
  public boolean onInterceptTouchEvent (MotionEvent e) {
    if (xgramInterceptBarDrag(e)) {
      return true;
    }
    return super.onInterceptTouchEvent(e);
  }

  @Override
  public boolean onTouchEvent (MotionEvent e) {
    if (xgramBarDragging) {
      xgramOnBarDrag(e);
      return true;
    }
    return super.onTouchEvent(e);
  }

  private boolean xgramInterceptBarDrag (MotionEvent e) {
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN: {
        xgramBarDragging = false;
        xgramBarDragView = null;
        xgramBarTracking = false;
        if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && !hidden && counterFactor == 0f) {
          final MediaBottomBar bar = bottomBar;
          final boolean onBar = bar != null && bar.getParent() == this && mode == MODE_DEFAULT && bottomBarFactor == 1f &&
            e.getY() >= bar.getTop() + bar.getTranslationY() && e.getX() >= bar.getLeft() && e.getX() < bar.getRight();
          // at full height the sheet's top app bar drags it down too, while the list is at its top (not in search)
          final HeaderView header = headerView;
          final MediaBottomBaseController<?> c = getCurrentController();
          final boolean onHeader = !onBar && header != null && header.getParent() == this && headerFactor == 1f && c != null && !c.inSearchMode() &&
            e.getY() >= header.getTop() + header.getTranslationY() && e.getY() < header.getBottom() + header.getTranslationY() && c.getRecyclerScrollY() == 0;
          xgramBarTracking = onBar || onHeader;
        }
        if (xgramBarTracking) {
          xgramBarTracker.down(e);
        }
        return false;
      }
      case MotionEvent.ACTION_MOVE: {
        if (xgramBarDragging) {
          return true;
        }
        if (!xgramBarTracking) {
          return false;
        }
        xgramBarTracker.add(e);
        final float dx = xgramBarTracker.dx(e), dy = xgramBarTracker.dy(e);
        final int slop = xgramBarTracker.slop(getContext());
        if (Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx)) {
          xgramBarTracking = false;
          final MediaBottomBaseController<?> c = getCurrentController();
          final MediaContentView view = c != null ? c.contentView : null;
          if (view != null && xgramFindOffset(view) && view.xgramStartMove(e.getY() + xgramBarOffsetY)) {
            xgramBarDragView = view;
            xgramBarDragging = true;
            return true;
          }
        } else if (Math.abs(dx) > slop) {
          xgramBarTracking = false; // a sideways gesture: the bar's own (a fling switches tabs)
        }
        return false;
      }
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL: {
        xgramBarTracking = false;
        if (!xgramBarDragging) {
          xgramBarTracker.end();
        }
        return false;
      }
    }
    return false;
  }

  /** Sets the offset from this view's coordinates to {@code view}'s (a page's content view under it); false when it is not. */
  private boolean xgramFindOffset (View view) {
    float x = 0f, y = 0f;
    View v = view;
    while (v != this) {
      x -= v.getLeft() + v.getTranslationX();
      y -= v.getTop() + v.getTranslationY();
      if (!(v.getParent() instanceof View)) {
        return false;
      }
      final View parentView = (View) v.getParent();
      x += parentView.getScrollX();
      y += parentView.getScrollY();
      v = parentView;
    }
    xgramBarOffsetX = x;
    xgramBarOffsetY = y;
    return true;
  }

  private void xgramOnBarDrag (MotionEvent e) {
    final MediaContentView view = xgramBarDragView;
    xgramBarTracker.add(e);
    final int action = e.getActionMasked();
    if (action == MotionEvent.ACTION_MOVE) {
      if (view != null) {
        e.offsetLocation(xgramBarOffsetX, xgramBarOffsetY);
        view.xgramMove(e);
        e.offsetLocation(-xgramBarOffsetX, -xgramBarOffsetY);
      }
    } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
      final float velocity = xgramBarTracker.velocityY();
      xgramBarDragging = false;
      xgramBarDragView = null;
      xgramBarTracker.end();
      if (view != null) {
        view.xgramEndMove(velocity, action == MotionEvent.ACTION_UP);
      }
    }
  }

  @Override
  public void onBottomTopRequested (int currentIndex) {
    if (controllers[currentIndex] != null) {
      controllers[currentIndex].expandFully();
    }
  }

  private void onCurrentColorChanged () {
    if (Config.USE_CUSTOM_NAVIGATION_COLOR && bottomBar != null) {
      UI.getContext(getContext()).setCustomNavigationColor(bottomBar::getCurrentColor, isDestroyed ? 0f : bottomBarFactor * (1f - counterFactor), hidden || (popupLayout != null && popupLayout.isWindowHidden()) || isCounterVisible);
    }
  }

  // Animation

  private boolean bottomBarAnimating;
  private float bottomBarFactor = 1f;

  public void setBottomBarFactor (float factor) {
    if (bottomBarFactor != factor) {
      this.bottomBarFactor = factor;
      updateBarPosition();
    }
  }

  private int getBottomBarHeight () {
    return customBottomBar != null ? customBottomBar.getMeasuredHeight() : MediaBottomBar.getBarHeight() + extraBottomInsetWithoutIme;
  }

  public int getCurrentBottomBarHeight () {
    return (int) ((float) getBottomBarHeight() * Math.max(bottomBarFactor, counterFactor));
  }

  private void updateBarPosition () {
    int height = getBottomBarHeight();
    float factor = Math.max(bottomBarFactor, counterFactor);
    float y = height - (int) ((float) height * factor);
    if (!inSpecificMode() || mode == MODE_AVATAR_PICKER || mode == MODE_CUSTOM_ADAPTER) {
      if (bottomBar != null) {
        if (currentController != null) {
          currentController.onUpdateBottomBarFactor(bottomBarFactor, counterFactor, y);
        }
        bottomBar.setTranslationY(y);
        onCurrentColorChanged();
      }
      if (currentController != null && mode == MODE_AVATAR_PICKER) {
        currentController.onUpdateBottomBarFactor(bottomBarFactor, counterFactor, y);
      }
      if (customBottomBar != null) {
        customBottomBar.setTranslationY(y);
        onCurrentColorChanged();
      }
      if (shadowView != null) {
        shadowView.setTranslationY(y);
      }
    }
    xgramLayoutPill(); // XGram: the caption row follows the bar
  }

  private ValueAnimator bottomBarAnimator;
  private boolean isCounterVisible;

  public void animateBottomFactor (float toFactor) {
    if (bottomBarAnimating) {
      bottomBarAnimating = false;
      if (bottomBarAnimator != null) {
        bottomBarAnimator.cancel();
        bottomBarAnimator = null;
      }
    }
    if (bottomBarFactor == toFactor) {
      getCurrentController().onBottomBarAnimationComplete();
      return;
    }
    bottomBarAnimating = true;
    final float fromFactor = bottomBarFactor;
    final float factorDiff = toFactor - fromFactor;
    bottomBarAnimator = AnimatorUtils.simpleValueAnimator();
    bottomBarAnimator.addUpdateListener(animation -> {
      if (bottomBarAnimating) {
        float factor = AnimatorUtils.getFraction(animation);
        setBottomBarFactor(fromFactor + factorDiff * factor);
        getCurrentController().onBottomBarAnimationFraction(factor);
      }
    });
    bottomBarAnimator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        bottomBarAnimating = false;
        getCurrentController().onBottomBarAnimationComplete();
      }
    });
    bottomBarAnimator.setInterpolator(AnimatorUtils.DECELERATE_INTERPOLATOR);
    bottomBarAnimator.setDuration(REVEAL_DURATION);
    bottomBarAnimator.start();
  }

  public void showBottomBar () {
    animateBottomFactor(1f);
  }

  public void hideBottomBar () {
    animateBottomFactor(0f);
  }

  private boolean hideCollapsed;

  public void hideBottomBarAndDismiss () {
    hideCollapsed = true;
    hide(false);
  }

  // XGram M3E: the scrim follows the sheet dragged below its start height (MediaBottomBaseController#setCurrentHeight),
  // and a sheet released downwards leaves with the finger's velocity (createCustomHideAnimator)

  private float xgramDismissVelocity;

  /** XGram M3E: how much of the popup's scrim shows while the sheet is dragged down (1 at its start height). */
  public void xgramSetSheetScrim (float scale) {
    if (popupLayout != null && !hidden) {
      popupLayout.xgramSetScrimScale(scale);
    }
  }

  /** XGram M3E: the finger's velocity (px/s, positive downwards) the next hide starts with. */
  public void xgramSetDismissVelocity (float velocity) {
    this.xgramDismissVelocity = velocity;
  }

  /** XGram M3E: puts the hide on the standard spatial fast spring starting at the release velocity (clamped to 0..1). */
  private void xgramApplyDismissVelocity (ValueAnimator animator) {
    final float velocity = xgramDismissVelocity;
    xgramDismissVelocity = 0f;
    if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled() || velocity <= 0f || com.fahadali.xgram.appearance.XgramMotion.reduce() || currentController == null) {
      return;
    }
    final float distance = Math.max(1, currentController.getCurrentHeight());
    final float v0 = com.fahadali.xgram.appearance.XgramMotion.progressVelocity(velocity, distance, 1f);
    com.fahadali.xgram.appearance.XgramMotion.applySpring(animator, com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_FAST, v0,
      com.fahadali.xgram.appearance.XgramMotion.duration(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_FAST));
    final android.animation.TimeInterpolator spring = animator.getInterpolator();
    animator.setInterpolator(f -> com.fahadali.xgram.appearance.XgramMotion.clamp01(spring.getInterpolation(f)));
  }

  private int currentStartHeight;

  private void prepareRevealAnimation () {
    currentStartHeight = currentController.getStartHeight();
    currentController.getValue().setTranslationY(currentStartHeight);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
      invalidateOutline();
    }
    setBottomBarFactor(0f);
    if (currentController.opensExpanded()) {
      prepareHeader();
      setHeaderFactor(0f);
    }
  }

  private boolean isRevealed;

  public boolean isRevealed () {
    return isRevealed;
  }

  private void setRevealFactor (float factor) {
    if (popupLayout != null) {
      popupLayout.setRevealFactor(factor);
    }
    setBottomBarFactor(factor);
    if (currentController.opensExpanded()) {
      setHeaderFactor(factor);
    }
    currentController.getValue().setTranslationY(currentStartHeight - (int) ((float) currentStartHeight * factor));
  }

  public void onContentHeightChanged () {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
      invalidateOutline();
    }
  }

  // Popup animation

  @Override
  public boolean shouldOverrideHideAnimation () {
    return true;
  }

  @Override
  public Animator createCustomHideAnimator () {
    Animator.AnimatorListener endListener = new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        getCurrentController().onBottomBarAnimationComplete();
        if (pendingPopup != null) {
          pendingPopup.onCustomHideAnimationComplete();
        }
      }
    };
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && hideCircular) {
      int cx = getMeasuredWidth() - (int) ((float) sendButton.getMeasuredWidth() * .5f);
      int cy = getMeasuredHeight() - (int) ((float) sendButton.getMeasuredHeight() * .5f);
      if (headerFactor != 0f) {
        setContentVisible(true);
      }
      float startRadius = (float) Math.hypot(getMeasuredWidth(), getMeasuredHeight());
      Animator animator = android.view.ViewAnimationUtils.createCircularReveal(this, cx, cy, startRadius, 0f);
      /*animator.setInterpolator(new Interpolator() {
        @Override
        public float getInterpolation (float input) {
          float interpolation = Anim.DECELERATE_INTERPOLATOR.getInterpolation(input);
          if (pendingPopup != null) {
            pendingPopup.setRevealFactor(Utils.floatRange(1f - interpolation));
          }
          return interpolation;
        }
      });*/
      animator.setInterpolator(AnimatorUtils.DECELERATE_INTERPOLATOR);
      animator.setDuration(REVEAL_HIDE_DURATION);
      animator.addListener(endListener);
      if (pendingPopup != null) {
        pendingPopup.animateRevealFactor(0f);
      }
      return animator;
    }

    ValueAnimator animator = AnimatorUtils.simpleValueAnimator();
    animator.setDuration(com.fahadali.xgram.appearance.XgramMotion.duration(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_FAST, REVEAL_DURATION));
    final float fromFactor = bottomBarFactor;
    final float factorDiff = -bottomBarFactor;

    final float fromCounterFactor = counterFactor;
    final float counterFactorDiff = -counterFactor;

    final float fromHeadFactor = headerFactor;
    final float headFactorDiff = -headerFactor;
    animator.addUpdateListener(animation -> {
      float factor = AnimatorUtils.getFraction(animation);
      bottomBarFactor = fromFactor + factorDiff * factor;
      if (fromCounterFactor != 0f) {
        __setCounterFactor(fromCounterFactor + counterFactorDiff * factor);
      }
      updateBarPosition();
      setHeaderFactor(fromHeadFactor + headFactorDiff * factor);
      getCurrentController().onBottomBarAnimationFraction(factor);
      pendingPopup.setRevealFactor(1f - factor);
    });
    animator.addListener(endListener);
    animator.setInterpolator(com.fahadali.xgram.appearance.XgramMotion.interpClamped(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_FAST, AnimatorUtils.DECELERATE_INTERPOLATOR));
    xgramApplyDismissVelocity(animator); // XGram M3E: a sheet flung or dragged away keeps its speed
    getCurrentController().onBottomBarAnimationStart(true);
    return animator;
  }

  private boolean ignoreHeaderStyles;

  @Override
  public void modifyBaseHideAnimator (final ValueAnimator animator) {
    if (hideCollapsed || headerFactor != 0f) {
      animator.setInterpolator(com.fahadali.xgram.appearance.XgramMotion.interpClamped(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_FAST, AnimatorUtils.DECELERATE_INTERPOLATOR));
      animator.setDuration(com.fahadali.xgram.appearance.XgramMotion.duration(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_FAST, REVEAL_DURATION));
    } else {
      animator.setInterpolator(com.fahadali.xgram.appearance.XgramMotion.interpClamped(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_FAST, AnimatorUtils.DECELERATE_INTERPOLATOR));
      animator.setDuration(com.fahadali.xgram.appearance.XgramMotion.duration(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_FAST, REVEAL_HIDE_DURATION));
      if (headerFactor != 0f && hideCircular) {
        ignoreHeaderStyles = true;
        animator.addUpdateListener(animation -> setHeaderFactor(AnimatorUtils.getFraction(animation)));
      }
    }
  }

  @Override
  public boolean shouldOverrideShowAnimation () {
    return true;
  }

  @Override
  public Animator createCustomShowAnimator () {
    ValueAnimator animator = AnimatorUtils.simpleValueAnimator();
    animator.setDuration(com.fahadali.xgram.appearance.XgramMotion.duration(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT, REVEAL_DURATION));
    animator.setInterpolator(com.fahadali.xgram.appearance.XgramMotion.interpClamped(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT, AnimatorUtils.DECELERATE_INTERPOLATOR));
    animator.addUpdateListener(animation -> setRevealFactor(AnimatorUtils.getFraction(animation)));
    animator.addListener(new AnimatorListenerAdapter() {
      @Override
      public void onAnimationEnd (Animator animation) {
        if (openingPopup != null) {
          openingPopup.onCustomShowComplete();
        }
        isRevealed = true;
        final MediaBottomBaseController<?> controller = getCurrentController();
        if (controller.opensExpanded()) {
          setContentVisible(controller.getCurrentHeight() < controller.getMaxHeight());
        }
        controller.onCompleteShow(true);
        /*if (Views.HARDWARE_LAYER_ENABLED) {
          NavigationController c = UI.getNavigation();
          if (c != null) {
            Views.setLayerType(c.getWrap(), origLayerType1);
          }
          Views.setLayerType(this, origLayerType2);
        }*/
      }
    });
    prepareRevealAnimation();
    return animator;
  }

  @Override
  public void modifyBaseShowAnimator (ValueAnimator animator) {
    animator.setDuration(com.fahadali.xgram.appearance.XgramMotion.duration(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT, REVEAL_DURATION));
    animator.setInterpolator(com.fahadali.xgram.appearance.XgramMotion.interpClamped(com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT, AnimatorUtils.DECELERATE_INTERPOLATOR));
  }

  private ViewController.CameraOpenOptions cameraOpenOptions;

  public void hidePopupAndOpenCamera (ViewController.CameraOpenOptions params) {
    this.cameraOpenOptions = params;
    forceHide();
  }

  // Popup

  @Override
  public void onPopupDismiss (PopupLayout popup) {
    com.fahadali.xgram.chats.XgramPhotoHd.sheetHd = null; // XGram: the sheet's HD switch lasts while it's open
    if (xgramPickListener != null && !xgramPicked) {
      xgramPickListener.onCancel(); // XGram Check In: closed without a place
    }
    xgramPickListener = null;
    if (cameraOpenOptions != null) {
      if (parent != null && (parent instanceof MessagesController || mode == MODE_AVATAR_PICKER) && !parent.isDestroyed()) {
        parent.openInAppCamera(cameraOpenOptions);
      }
    }
    performDestroy();
  }

  private boolean isDestroyed;

  @Override
  public void performDestroy () {
    setContentVisible(true);
    isDestroyed = true;
    xgramCloseEmoji(false); // XGram: the caption field's emoji panel and input
    if (xgramEmojiLayout != null) {
      xgramEmojiLayout.destroy();
    }
    if (xgramPillInput != null) {
      xgramPillInput.performDestroy();
    }
    xgramBarTracker.recycle(); // XGram M3E
    xgramBarDragging = xgramBarTracking = false;
    onCurrentColorChanged();
    for (ViewController<?> controller : controllers) {
      if (controller != null) {
        removeView(controller.getValue());
        if (!controller.isDestroyed())
          controller.destroy();
      }
    }
    if (showKeyboardOnHide && target != null) {
      target.showKeyboard();
    }
    if (sendButton != null) {
      sendButton.destroySlowModeCounterController();
    }
    if (xgramPillSend != null) {
      xgramPillSend.destroySlowModeCounterController(); // XGram: the caption row's send button has one too
    }
    ThemeManager.instance().removeThemeListener(this);
    Lang.removeLanguageListener(this);
    if (target != null) {
      target.setBroadcastAction(TdApi.ChatActionCancel.CONSTRUCTOR);
    }
  }

  // Callbacks

  private boolean showKeyboardOnHide;

  public void chooseInlineBot (TGUser user) {
    if (user.getUser() != null && target != null) {
      target.onUsernamePick(Td.primaryUsername(user.getUser()));
    }
    showKeyboardOnHide = true;
    hide(false);
  }

  public void chooseInlineBot (String username) {
    if (target != null) {
      target.onUsernamePick(username);
    }
    showKeyboardOnHide = true;
    hide(false);
  }

  public void pickDateOrProceed (TdlibUi.SimpleSendCallback sendCallback) {
    if (target != null && target.areScheduledOnly()) {
      tdlib().ui().showScheduleOptions(target, getTargetChatId(), false, sendCallback, null, null);
    } else {
      if (showSlowModeRestriction(sendButton)) {
        return;
      }
      sendCallback.onSendRequested(Td.newSendOptions(), false);
    }
  }

  public void sendContact (TGUser user) {
    pickDateOrProceed((sendOptions, disableMarkdown) -> {
      if (target != null) {
        target.sendContact(user.getUser(), true, sendOptions);
      }
      hide(false);
    });
  }

  public void sendContacts (LongSparseArray<TGUser> users, TdApi.MessageSendOptions options) {
    if (users == null || users.size() == 0)
      return;
    if (target != null) {
      int size = users.size();
      if (size > 0) {
        for (int i = 0; i < size; i++) {
          TGUser user = users.valueAt(i);
          target.sendContact(user.getUser(), i == 0, options);
        }
      }
    }
    hide(true);
  }

  public void sendFilesMixed (View view, List<String> files, ArrayList<MediaBottomFilesController.MusicEntry> musicFiles, TdApi.MessageSendOptions options, boolean isMultiSend) {
    if ((files == null || files.isEmpty()) && (musicFiles == null || musicFiles.isEmpty()))
      return;
    if (files != null && !files.isEmpty()) {
      if (target != null && target.showRestriction(view, RightId.SEND_DOCS)) {
        return;
      }
    }
    if (musicFiles != null && !musicFiles.isEmpty()) {
      if (target != null && target.showRestriction(view, RightId.SEND_AUDIO)) {
        return;
      }
    }
    boolean needGroupMedia;
    if (isMultiSend) {
      needGroupMedia = this.needGroupMedia;
      Settings.instance().setNeedGroupMedia(needGroupMedia);
    } else {
      needGroupMedia = !Settings.instance().rememberAlbumSetting() || Settings.instance().needGroupMedia();
    }
    if (target != null) {
      if (files != null) {
        target.sendFiles(view, files, needGroupMedia, true, options);
      }
      if (musicFiles != null) {
        target.sendMusic(view, musicFiles, needGroupMedia, true, options);
      }
    }
    hide(isMultiSend);
  }

  public void sendFile (View v, String file) {
    if (target != null && target.showRestriction(v, RightId.SEND_DOCS)) {
      return;
    }
    pickDateOrProceed((sendOptions, disableMarkdown) -> {
      if (target != null) {
        if (target.showRestriction(v, RightId.SEND_DOCS)) {
          return;
        }
        target.sendFiles(v, Collections.singletonList(file), needGroupMedia, true, sendOptions);
      }
      hide(false);
    });
  }

  public void sendMusic (View view, MediaBottomFilesController.MusicEntry musicFile) {
    if (target != null && target.showRestriction(view, RightId.SEND_AUDIO)) {
      return;
    }
    pickDateOrProceed((sendOptions, disableMarkdown) -> {
      if (target != null) {
        target.sendMusic(view, Collections.singletonList(musicFile), needGroupMedia, true, sendOptions);
      }
      hide(false);
    });
  }

  public void sendImage (ImageFile image, boolean isRemote) {
    pickDateOrProceed((sendOptions, disableMarkdown) -> {
      if (isRemote) {
        long queryId;
        String id;
        if (image instanceof MediaImageFile) {
          queryId = ((MediaImageFile) image).getQueryId();
          id = ((MediaImageFile) image).getResultId();
        } else {
          throw new IllegalArgumentException("image.getType() == " + image.getType());
        }
        if (target != null) {
          target.sendInlineQueryResult(queryId, id, true, false, sendOptions);
        }
      } else {
      /*if (target != null) {
        target.onSendPaths(new String[]{image.getFilePath()}, false);
      }*/
      }
      hide(false);
    });
  }

  public boolean sendPhotosOrVideos (View view, ArrayList<ImageFile> images, boolean areRemote, TdApi.MessageSendOptions options, boolean disableMarkdown, boolean asFiles, boolean disableAnimation) {
    if (mode == MODE_AVATAR_PICKER) {
      parent.context().forceCloseCamera();
    }

    if (images == null || images.isEmpty()) {
      return false;
    }
    // ArrayList<String> results = new ArrayList<>(images.size());
    if (areRemote) {
      if (target != null) {
        CharSequence text = target.tdlib().getInlineRestrictionText(target.getChat());
        if (target.showRestriction(view, text)) {
          return false;
        }
      }
      boolean first = true;
      for (ImageFile rawFile : images) {
        String resultId;
        long queryId;
        if (rawFile instanceof MediaImageFile) {
          MediaImageFile imageFile = (MediaImageFile) rawFile;
          queryId = imageFile.getQueryId();
          resultId = imageFile.getResultId();
        } else {
          continue;
        }
        if (target != null) {
          target.sendInlineQueryResult(queryId, resultId, first, false, options);
        }
        first = false;
      }
    } else {
      ArrayList<ImageGalleryFile> galleryFiles = new ArrayList<>(images.size());

      boolean first = true;

      if (target != null) {
        boolean havePhotos = false;
        boolean haveVideos = false;
        for (ImageFile rawFile : images) {
          if (!(rawFile instanceof ImageGalleryFile)) {
            throw new IllegalArgumentException("rawFile instanceof " + rawFile.getClass().getName());
          }
          ImageGalleryFile galleryFile = (ImageGalleryFile) rawFile;
          if (galleryFile.isVideo()) {
            haveVideos = true;
          } else {
            havePhotos = true;
          }
          if (havePhotos && haveVideos) {
            break;
          }
        }
        if (target.showPhotoVideoRestriction(view, havePhotos, haveVideos)) {
          return false;
        }
      }
      for (ImageFile rawFile : images) {
        ImageGalleryFile galleryFile = (ImageGalleryFile) rawFile;
        if (galleryFile.getFilePath() != null) {
          galleryFiles.add(galleryFile);
        }
        if (callback != null && callback instanceof MediaGalleryCallback) {
          if (galleryFile.isVideo()) {
            ((MediaGalleryCallback) callback).onSendVideo(galleryFile, first);
          } else {
            ((MediaGalleryCallback) callback).onSendPhoto(galleryFile, first);
          }
        }
        first = false;
      }

      if (target != null) {
        ImageGalleryFile[] result = new ImageGalleryFile[galleryFiles.size()];
        galleryFiles.toArray(result);
        Settings.instance().setNeedGroupMedia(needGroupMedia);
        boolean showCaptionAboveMedia = false;
        boolean hasSpoiler = allowSpoiler && needSpoiler;
        target.sendPhotosAndVideosCompressed(result, needGroupMedia, options, disableMarkdown, asFiles, showCaptionAboveMedia, hasSpoiler);
      }
    }

    if (disableAnimation) {
      forceHide();
    } else {
      hide(true);
    }
    return true;
  }

  public void sendVenue (MediaLocationData place) {
    if (xgramPickListener != null) {
      // XGram Check In: the destination, not a message
      xgramPicked = true;
      TdApi.Venue venue = place.convertToInputMessage().venue;
      xgramPickListener.onPick(venue.location, venue.title);
      hide(false);
      return;
    }
    pickDateOrProceed((sendOptions, disableMarkdown) -> {
      if (target != null) {
        target.send(place.convertToInputMessage(), true, sendOptions, null);
      }
      // TODO reveal hide animation
      hide(false);
    });
  }

  public void sendLocation (double latitude, double longitude, double accuracy, int heading, int livePeriod) {
    if (xgramPickListener != null) {
      // XGram Check In: the destination, not a message
      xgramPicked = true;
      xgramPickListener.onPick(new TdApi.Location(latitude, longitude, accuracy), null);
      hide(false);
      return;
    }
    pickDateOrProceed((sendOptions, disableMarkdown) -> {
      if (target != null) {
        TdApi.Location location = new TdApi.Location(latitude, longitude, accuracy);
        if (inSpecificMode()) {
          target.sendPickedLocation(location, sendOptions);
        } else if (livePeriod != 0) {
          target.send(new TdApi.InputMessageLiveLocation(new TdApi.LiveLocation(location, livePeriod, heading, 0)), true, sendOptions, null);
        } else {
          target.send(new TdApi.InputMessageLocation(location), true, sendOptions, null);
        }
      }
      hide(false);
      // TODO reveal hide animation
    });
  }

  public void openCamera () {
    hide(false);
    UI.openCameraDelayed(UI.getContext(getContext()));
  }

  public void openGallery (boolean sendAsFile) {
    hide(false);
    UI.openGalleryDelayed(UI.getContext(getContext()), sendAsFile);
  }

  private TooltipOverlayView.TooltipInfo tooltipInfo;

  @Override
  public void onClick (View v) {
    int viewId = v.getId();
    if (viewId == R.id.btn_send) {
      if (xgramCaptionNeedsPremium(v)) {
        return;
      }
      pickDateOrProceed((sendOptions, disableMarkdown) ->
        getCurrentController().onMultiSendPress(v, sendOptions, false)
      );
    } else if (viewId == R.id.btn_spoiler) {
      if (allowSpoiler) {
        setNeedSpoiler(!needSpoiler);
        if (needSpoiler) {
          tooltipInfo = UI.getContext(getContext()).tooltipManager().builder(v)
            .icon(R.drawable.baseline_whatshot_24)
            .offset(rect -> rect.offset(0, Screen.dp(12f))).show(tdlib(), R.string.MediaSpoilerHint).hideDelayed();
        } else {
          if (tooltipInfo != null) {
            tooltipInfo.hideNow();
            tooltipInfo = null;
          }
        }
      }
    } else if (viewId == R.id.btn_mosaic) {
      setNeedGroupMedia(!needGroupMedia, true);
    } else if (viewId == R.id.btn_xgramSendHdToggle) {
      final ArrayList<ImageFile> selected = xgramSelectedFiles();
      final boolean hd = !com.fahadali.xgram.chats.XgramPhotoHd.allHd(selected);
      com.fahadali.xgram.chats.XgramPhotoHd.setSheetHd(hd, selected);
      xgramHdView.setContentDescription(Lang.getString(hd ? R.string.XgramHdAllOn : R.string.XgramHdAllOff));
      UI.hapticVibrate(xgramHdView, false);
      xgramUpdateHdView();
      xgramInvalidateTiles();
    } else if (viewId == R.id.btn_close) {
      if (!getCurrentController().showExitWarning(true, true)) {
        cancelMultiSelection();
      }
    }
  }

  public void cancelMultiSelection () {
    animateCounterFactor(0f);
    getCurrentController().onCancelMultiSelection();
  }

  // Counter

  private CounterHeaderView counterView;
  private SendButton sendButton;
  private HapticMenuHelper sendMenu;
  private BackHeaderButton closeButton;
  private TextView counterHintView;
  private ImageView groupMediaView, hotMediaView;
  private ImageView xgramHdView; // XGram: the HD switch for the whole selection (XgramPhotoHd.sheetHd)

  // XGram: Telegram X types a caption only in the media viewer (tap a selected photo). The attach sheet gets a caption
  // field too (xgramPill): the text goes on the first selected item, which Telegram shows under the album.

  private @Nullable ImageGalleryFile xgramCaptionTarget () {
    MediaBottomBaseController<?> c = getCurrentController();
    if (c instanceof MediaBottomGalleryController) {
      ArrayList<ImageFile> files = ((MediaBottomGalleryController) c).getSelectedMediaItems(false);
      if (files != null && !files.isEmpty() && files.get(0) instanceof ImageGalleryFile) {
        return (ImageGalleryFile) files.get(0);
      }
    }
    return null;
  }

  private boolean xgramAllowCaption () {
    return target != null && getCurrentController() instanceof MediaBottomGalleryController;
  }

  /**
   * XGram: with the caption field up (the gallery tab), the selection count and its hint ("as one message") end before
   * the album and spoiler toggles, so a long hint ellipsizes instead of running under them; elsewhere Telegram X's
   * margin stays.
   */
  private void xgramUpdateCounterMargins () {
    int rightMargin = Screen.dp(56f);
    if (xgramPill != null && xgramAllowCaption()) {
      // XGram: with the caption field the send button sits in its row; the album and spoiler toggles take its slot
      rightMargin = Screen.dp(55f) + (allowSpoiler ? Screen.dp(48f) : 0) + Screen.dp(48f) + Screen.dp(8f); // XGram: and the HD switch
    }
    if (counterView != null) {
      Views.setRightMargin(counterView, rightMargin);
    }
    if (counterHintView != null) {
      Views.setRightMargin(counterHintView, rightMargin);
    }
  }

  // XGram: the inline caption field, in both designs. While photos are selected on the gallery tab, a field rises above
  // the bar with a send button at its end (Expressive design: a pill, bodyLarge on surfaceContainerHighest, full corners,
  // on the spatial default spring; Telegram X: the chat composer's flat bar under its top shadow, on the standard
  // spring); the bar's own send button steps aside and the album and spoiler toggles take its slot. It edits the first
  // selected item's caption (Telegram shows it under the album) as formatted text, follows the first item when the
  // selection changes, and lifts above the keyboard and the emoji panel. It replaced the caption button with its dialog,
  // which had no way to add emoji.

  private @Nullable com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill xgramPill;
  private @Nullable org.thunderdog.challegram.component.chat.InputView xgramPillInput;
  private @Nullable SendButton xgramPillSend;
  private @Nullable com.fahadali.xgram.appearance.XgramExpressive.Spring xgramPillSpring;
  private float xgramPillFactor;
  private @Nullable ImageGalleryFile xgramPillTarget;
  private boolean xgramIgnoreCaption;

  /** XGram: the height the caption field takes above the bar now (0 while it is hidden), for the lists' bottom padding. */
  public int xgramCaptionPillHeight () {
    if (xgramPill == null || xgramPillFactor <= 0f) {
      return 0;
    }
    final int height = xgramPill.getHeight() > 0 ? xgramPill.getHeight() : xgramPill.getMinRowHeight();
    return Math.round(height * me.vkryl.core.MathUtils.clamp(xgramPillFactor));
  }

  private void xgramCreatePill () {
    if (xgramPill != null || bottomBar == null || mode != MODE_DEFAULT) {
      return;
    }
    final boolean expressive = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();

    // Telegram X's own input, as the media viewer's caption: custom emoji, and formatting from the selection menu
    final org.thunderdog.challegram.component.chat.InputView input = new org.thunderdog.challegram.component.chat.InputView(getContext(), tdlib(), parent);
    input.setIgnoreCustomStuff(true); // Back hides the keyboard first, then reaches the sheet (onBackPressed)
    final TdApi.Chat chat = getTargetChat();
    if (chat != null) {
      input.setNoPersonalizedLearning(Settings.instance().needsIncognitoMode(chat));
    }
    input.setMaxCodePointCount(tdlib().maxCaptionLength());
    input.getInlineSearchContext().setIsCaption(true);
    if (expressive) {
      com.fahadali.xgram.appearance.XgramM3Composer.tintInput(input, com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.PRIMARY));
    }
    input.addTextChangedListener(new android.text.TextWatcher() {
      @Override
      public void beforeTextChanged (CharSequence s, int start, int count, int after) { }

      @Override
      public void onTextChanged (CharSequence s, int start, int before, int count) { }

      @Override
      public void afterTextChanged (android.text.Editable s) {
        xgramOnCaptionEdited();
      }
    });
    input.setSpanChangeListener(v -> xgramOnCaptionEdited()); // formatting changes no text
    xgramPillInput = input;

    xgramPill = new com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill(getContext(), input);
    FrameLayoutFix.LayoutParams params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
    params.bottomMargin = getBottomBarHeight();
    xgramPill.setLayoutParams(params);
    xgramPill.setAlpha(0f);
    xgramPill.setVisibility(View.INVISIBLE);
    xgramPill.setEmojiButtonListener(v -> xgramToggleEmoji());

    xgramPillSend = new SendButton(getContext(), com.fahadali.xgram.appearance.XgramIconPack.map(R.drawable.deproko_baseline_send_24)) {
      @Override
      public boolean onTouchEvent (MotionEvent e) {
        return isEnabled() && Views.isValid(this) && super.onTouchEvent(e);
      }
    };
    xgramPillSend.setId(R.id.btn_send);
    if (expressive) {
      xgramPillSend.setXgramFilled(true);
    } else {
      themeListeners.addThemeFilterListener(xgramPillSend, ColorId.chatSendButton); // the composer's send button
    }
    xgramPillSend.getSlowModeCounterController(tdlib()).setCurrentChat(getTargetChatId());
    xgramPillSend.setContentDescription(Lang.getString(R.string.XgramR6B7Send));
    Views.setClickable(xgramPillSend);
    xgramPillSend.setOnClickListener(this);
    xgramAttachSendMenu(xgramPillSend);
    xgramPill.setSendButton(xgramPillSend);

    themeListeners.addThemeInvalidateListener(xgramPill); // it syncs its colours when drawn
    addView(xgramPill, indexOfChild(bottomBar)); // under the bar: it rises from behind it
    xgramPillSpring = new com.fahadali.xgram.appearance.XgramExpressive.Spring(expressive ? com.fahadali.xgram.appearance.XgramExpressive.SPATIAL_DEFAULT : com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT, 0f, (s, value) -> {
      xgramPillFactor = value;
      xgramLayoutPill();
    });
    xgramPillSpring.setThreshold(.002f);
    xgramPillSpring.setEndListener(() -> {
      // The list's bottom padding counts the field (xgramCaptionPillHeight): measured again once it settles
      if (currentController != null) {
        currentController.updateExtraSpacingDecoration();
      }
      xgramLayoutPill();
    });
  }

  /** The field's text with its entities (custom emoji, formatting), trimmed; empty when nothing is typed. */
  private TdApi.FormattedText xgramTypedCaption () {
    final TdApi.FormattedText text = xgramPillInput != null ? Td.trim(xgramPillInput.getOutputText(false)) : null;
    return text != null ? text : new TdApi.FormattedText("", new TdApi.TextEntity[0]);
  }

  private void xgramOnCaptionEdited () {
    if (xgramIgnoreCaption || xgramPillInput == null) {
      return;
    }
    final ImageGalleryFile file = xgramCaptionTarget();
    if (file != null) {
      file.setCaption(xgramTypedCaption());
    }
    if (xgramEmojiLayout != null) {
      xgramEmojiLayout.onTextChanged(xgramPillInput.getText()); // its backspace button
    }
  }

  /** Shows {@code caption} in the field without taking it as an edit. */
  private void xgramSetPillCaption (@Nullable TdApi.FormattedText caption) {
    if (xgramPillInput == null) {
      return;
    }
    xgramIgnoreCaption = true;
    xgramPillInput.setInput(Td.isEmpty(caption) ? "" : org.thunderdog.challegram.data.TD.toCharSequence(caption), true, false);
    xgramIgnoreCaption = false;
    if (xgramEmojiLayout != null) {
      xgramEmojiLayout.onTextChanged(xgramPillInput.getText());
    }
  }

  /**
   * XGram: the media viewer opened from this sheet edits the same items' captions. When it gives a cell back (it
   * closed, or moved to another item), the field shows the first item's caption as it is now, so an edit made there is
   * neither hidden from the field nor overwritten by its old text on the next keystroke.
   */
  void xgramSyncPillCaption () {
    if (xgramPillInput == null || xgramPillTarget == null) {
      return;
    }
    final TdApi.FormattedText caption = xgramPillTarget.getCaption(false, false);
    final TdApi.FormattedText current = Td.isEmpty(caption) ? null : Td.trim(caption);
    final TdApi.FormattedText typed = xgramTypedCaption();
    if (Td.isEmpty(current) ? !Td.isEmpty(typed) : !Td.equalsTo(current, typed)) {
      xgramSetPillCaption(caption);
    }
  }

  /** XGram: as the media viewer, a caption with custom emoji needs Telegram Premium (or Saved Messages) to be sent. */
  private boolean xgramCaptionNeedsPremium (View v) {
    if (xgramPillInput == null || !xgramPillWanted()) {
      return false;
    }
    final long chatId = getTargetChatId();
    if (tdlib().isSelfChat(chatId) || tdlib().hasPremium() || !xgramPillInput.hasOnlyPremiumFeatures()) {
      return false;
    }
    UI.getContext(getContext()).tooltipManager().builder(v).show(tdlib(), org.thunderdog.challegram.tool.Strings.buildMarkdown(parent, Lang.getString(R.string.MessageContainsPremiumFeatures), null)).hideDelayed();
    return true;
  }

  /** The haptic send menu of the bar's send button, for the caption row's one (same items and actions). */
  private void xgramAttachSendMenu (SendButton button) {
    new HapticMenuHelper(list -> {
      final TdApi.Chat chat = getTargetChat();
      List<HapticMenuHelper.MenuItem> items = tdlib().ui().fillDefaultHapticMenu(getTargetChatId(), false, getCurrentController().canRemoveMarkdown(), true);
      if (items == null)
        items = new ArrayList<>();
      getCurrentController().addCustomItems(button, items);
      if (getCurrentController() instanceof MediaBottomGalleryController && com.fahadali.xgram.chats.XgramPaidMedia.canSend(tdlib(), getTargetChatId())) {
        items.add(new HapticMenuHelper.MenuItem(R.id.btn_xgramPaidMedia, Lang.getString(R.string.XgramPaidMediaItem), R.drawable.baseline_star_24)); // XGram: paid media
      }
      if (chat != null && chat.messageSenderId != null) {
        items.add(0, MediaLayout.createHapticSenderItem(tdlib(), chat));
      }
      return !items.isEmpty() ? items : null;
    }, (menuItem, parentView, item) -> {
      final int menuItemId = menuItem.getId();
      if (menuItemId == R.id.btn_openSendersMenu) {
        openSetSenderPopup();
      } else if (menuItemId == R.id.btn_sendNoMarkdown) {
        pickDateOrProceed((sendOptions, disableMarkdown) ->
          getCurrentController().onMultiSendPress(button, sendOptions, true)
        );
      } else if (menuItemId == R.id.btn_sendNoSound) {
        pickDateOrProceed((sendOptions, disableMarkdown) ->
          getCurrentController().onMultiSendPress(button, sendOptions, false)
        );
      } else if (menuItemId == R.id.btn_xgramPaidMedia) {
        if (target != null) {
          final MessagesController owner = target;
          com.fahadali.xgram.chats.XgramPaidMedia.askPrice(owner, stars -> {
            owner.xgramPaidMediaStars = stars;
            getCurrentController().onMultiSendPress(button, Td.newSendOptions(), false);
          });
        }
      } else if (menuItemId == R.id.btn_sendOnceOnline) {
        getCurrentController().onMultiSendPress(button, Td.newSendOptions(new TdApi.MessageSchedulingStateSendWhenOnline()), false);
      } else if (menuItemId == R.id.btn_sendScheduled) {
        if (target != null) {
          tdlib().ui().pickSchedulingState(target,
            schedule ->
              getCurrentController().onMultiSendPress(button, Td.newSendOptions(schedule), false),
            getTargetChatId(), false, false, null, null
          );
        }
      }
      return true;
    }, themeListeners, null).attachToView(button);
  }

  private boolean xgramPillWanted () {
    if (xgramSwitching && !(xgramSwitchTo instanceof MediaBottomGalleryController)) {
      return false; // leaving the gallery: the field goes as the switch starts
    }
    return xgramPill != null && target != null && !inSingleMediaMode() && isCounterVisible && xgramAllowCaption();
  }

  /** Shows or hides the caption field (on its spring) and binds it to the first selected item. */
  private void xgramUpdatePill () {
    if (xgramPill == null || xgramPillSpring == null || xgramPillInput == null) {
      return;
    }
    final boolean wanted = xgramPillWanted();
    if (wanted) {
      ImageGalleryFile file = xgramCaptionTarget();
      if (file != xgramPillTarget) {
        // The first item changed: a caption typed for the old one moves along, unless the new one has its own. The old
        // item's own caption is current whether the field or the media viewer (which edits it too) wrote it last.
        final ImageGalleryFile old = xgramPillTarget;
        final TdApi.FormattedText typed = old != null ? old.getCaption(false, false) : null;
        xgramPillTarget = file;
        if (file != null && old != null && !Td.isEmpty(typed) && !file.hasCaption()) {
          file.setCaption(typed);
          old.setCaption(new TdApi.FormattedText("", new TdApi.TextEntity[0]));
        }
        xgramSetPillCaption(file != null ? file.getCaption(false, false) : null);
      }
      xgramPill.setVisibility(View.VISIBLE);
    } else {
      xgramCloseEmoji(false); // the emoji panel goes with the field
      if (xgramPillInput.hasFocus()) {
        xgramPillInput.clearFocus();
        org.thunderdog.challegram.tool.Keyboard.hide(xgramPillInput);
      }
    }
    if (!wanted && xgramPillFactor <= 0f && !xgramPillSpring.isRunning()) {
      xgramPillTarget = null;
    }
    xgramPillSpring.animateTo(wanted ? 1f : 0f);
    xgramUpdateCounterMargins();
  }

  /**
   * Places the caption row above the bar (following it) and above the keyboard or the emoji panel, and the bar's send
   * button and toggles. With Telegram X's look the bar's shadow gives way to the row's own.
   */
  private void xgramLayoutPill () {
    if (xgramPill == null) {
      return;
    }
    final float f = xgramPillFactor;
    final float p = me.vkryl.core.MathUtils.clamp(f);
    final int barHeight = getBottomBarHeight();
    if (xgramPill.getLayoutParams() instanceof MarginLayoutParams && ((MarginLayoutParams) xgramPill.getLayoutParams()).bottomMargin != barHeight) {
      Views.setBottomMargin(xgramPill, barHeight);
    }
    final float barY = bottomBar != null ? bottomBar.getTranslationY() : 0f;
    final int imeShift = Math.max(0, xgramKeyboardHeight() - barHeight);
    final int rowHeight = xgramPill.getHeight() > 0 ? xgramPill.getHeight() : xgramPill.getMinRowHeight();
    xgramPill.setTranslationY(barY - imeShift * p + rowHeight * .6f * (1f - f));
    xgramPill.setAlpha(me.vkryl.core.MathUtils.clamp(f * 1.5f));
    if (f <= 0f && xgramPillSpring != null && !xgramPillSpring.isRunning() && !xgramPillWanted()) {
      xgramPill.setVisibility(View.INVISIBLE);
    }
    if (sendButton != null) {
      sendButton.setAlpha(xgramSendBaseAlpha * (1f - p));
      sendButton.setEnabled(counterView != null && counterView.isEnabled() && p < .5f);
    }
    if (xgramPillSend != null) {
      xgramPillSend.setEnabled(p >= .5f);
    }
    final float shift = Screen.dp(55f) * p;
    if (groupMediaView != null) {
      groupMediaView.setTranslationX(shift);
    }
    if (hotMediaView != null) {
      hotMediaView.setTranslationX(shift);
    }
    if (xgramHdView != null) {
      xgramHdView.setTranslationX(shift); // XGram
    }
    if (shadowView != null) {
      shadowView.setAlpha(1f - p); // gone with Expressive design
    }
  }

  // XGram: the caption field's emoji panel, as the media viewer's caption has: emoji only, custom emoji with Telegram
  // Premium or in Saved Messages. It opens where the keyboard was (its last height), over the bar, and the field lifts
  // above it. The emoji button swaps it with the keyboard as the chat composer's does (keyboard icon when it replaced the
  // keyboard, arrow down otherwise); a tap on the field brings the keyboard back over it. Back, the field going away
  // and the sheet closing close it. The gallery page lends it a controller and shows its skin tone picker on this sheet.

  private @Nullable org.thunderdog.challegram.widget.EmojiLayout xgramEmojiLayout;
  private boolean xgramEmojiShown, xgramEmojiFromKeyboard, xgramEmojiPanelVisible;
  // The panel gave way to the keyboard, which has not come yet; the emoji button was tapped in the meantime
  private boolean xgramKeyboardRequested, xgramEmojiAfterKeyboard;
  private int xgramEmojiPanelHeight;
  private @Nullable Runnable xgramEmojiHidePanel;

  /** XGram: how long the emoji panel holds the field up while the keyboard it gave way to comes (if it never does). */
  private static final long XGRAM_KEYBOARD_WAIT = 500L;

  private final org.thunderdog.challegram.widget.EmojiLayout.Listener xgramEmojiListener = new org.thunderdog.challegram.widget.EmojiLayout.Listener() {
    @Override
    public void onEnterEmoji (String emoji) {
      if (xgramPillInput != null) {
        xgramPillInput.onEmojiSelected(emoji);
      }
    }

    @Override
    public void onEnterCustomEmoji (org.thunderdog.challegram.component.sticker.TGStickerObj sticker) {
      if (xgramPillInput != null) {
        xgramPillInput.onCustomEmojiSelected(sticker);
      }
    }

    @Override
    public boolean isEmojiInputEmpty () {
      return xgramPillInput == null || xgramPillInput.getText().length() == 0;
    }

    @Override
    public void onDeleteEmoji () {
      if (xgramPillInput != null && xgramPillInput.getText().length() > 0) {
        xgramPillInput.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DEL));
      }
    }

    @Override
    public long getOutputChatId () {
      return getTargetChatId();
    }
  };

  private boolean xgramImeVisible () {
    return extraBottomInset > extraBottomInsetWithoutIme;
  }

  /** How far up from the sheet's bottom the keyboard or the emoji panel reaches now. */
  private int xgramKeyboardHeight () {
    return xgramEmojiPanelVisible ? Math.max(extraBottomInset, xgramEmojiPanelHeight) : extraBottomInset;
  }

  private void xgramOnInsetsChanged (boolean imeWasVisible) {
    if (xgramEmojiLayout != null) {
      xgramUpdateEmojiPanelHeight(); // the navigation bar, a rotation
    }
    if (xgramImeVisible() && !imeWasVisible) {
      // The keyboard came (a tap on the field, or the emoji button): it takes the panel's place
      if (xgramEmojiShown) {
        xgramEmojiShown = false;
        if (xgramPill != null) {
          xgramPill.setEmojiState(com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill.EMOJI_STATE_EMOJI);
        }
      }
      xgramSetEmojiPanelVisible(false);
      xgramKeyboardRequested = false;
      if (xgramEmojiAfterKeyboard) {
        // The emoji button was tapped while this keyboard was on its way: now it swaps with the panel as usual
        xgramEmojiAfterKeyboard = false;
        xgramOpenEmoji();
        if (!xgramEmojiShown && xgramPill != null) {
          xgramPill.setEmojiState(com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill.EMOJI_STATE_EMOJI);
        }
      }
    }
  }

  private void xgramUpdateEmojiPanelHeight () {
    xgramEmojiPanelHeight = org.thunderdog.challegram.tool.Keyboard.getSize() + extraBottomInsetWithoutIme;
    if (xgramEmojiLayout != null) {
      xgramEmojiLayout.setExtraBottomInset(extraBottomInsetWithoutIme, extraBottomInsetWithoutIme);
      Views.setLayoutHeight(xgramEmojiLayout, xgramEmojiPanelHeight);
    }
  }

  /** The panel, made the first time it opens (on the gallery page, which it needs as its controller). */
  private @Nullable org.thunderdog.challegram.widget.EmojiLayout xgramEmojiPanel () {
    if (xgramEmojiLayout != null) {
      return xgramEmojiLayout;
    }
    final MediaBottomBaseController<?> c = getCurrentController();
    if (isDestroyed || !(c instanceof MediaBottomGalleryController)) {
      return null;
    }
    final org.thunderdog.challegram.widget.EmojiLayout panel = new org.thunderdog.challegram.widget.EmojiLayout(getContext()) {
      @Override
      public boolean onTouchEvent (MotionEvent e) {
        super.onTouchEvent(e);
        return true; // no touch goes through it to the sheet or the scrim (which closes the sheet)
      }
    };
    panel.initWithMediasEnabled(c, false, xgramEmojiListener, c, false);
    panel.setAllowPremiumFeatures(tdlib().isSelfChat(getTargetChatId()));
    xgramEmojiLayout = panel;
    xgramEmojiPanelHeight = org.thunderdog.challegram.tool.Keyboard.getSize() + extraBottomInsetWithoutIme;
    panel.setExtraBottomInset(extraBottomInsetWithoutIme, extraBottomInsetWithoutIme);
    panel.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, xgramEmojiPanelHeight, Gravity.BOTTOM));
    panel.setVisibility(View.GONE);
    if (xgramPillInput != null) {
      panel.onTextChanged(xgramPillInput.getText());
    }
    addView(panel); // over the bar and the page, where the keyboard would be
    return panel;
  }

  private void xgramSetEmojiPanelVisible (boolean visible) {
    if (xgramEmojiHidePanel != null) {
      removeCallbacks(xgramEmojiHidePanel);
    }
    if (xgramEmojiPanelVisible != visible) {
      xgramEmojiPanelVisible = visible;
      if (xgramEmojiLayout != null) {
        xgramEmojiLayout.setVisibility(visible ? View.VISIBLE : View.GONE);
      }
    }
  }

  private void xgramToggleEmoji () {
    if (!xgramEmojiShown && xgramKeyboardRequested) {
      // The keyboard asked for by the last tap is not there yet: the panel opens once it is (xgramOnInsetsChanged), as
      // racing it here could leave neither. Another tap takes this back.
      xgramEmojiAfterKeyboard = !xgramEmojiAfterKeyboard;
      if (xgramPill != null) {
        xgramPill.setEmojiState(xgramEmojiAfterKeyboard ? com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill.EMOJI_STATE_KEYBOARD : com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill.EMOJI_STATE_EMOJI);
      }
      return;
    }
    if (xgramEmojiShown) {
      xgramCloseEmoji(xgramEmojiFromKeyboard);
    } else {
      xgramOpenEmoji();
    }
  }

  private void xgramOpenEmoji () {
    if (xgramEmojiShown || xgramPill == null || xgramPillInput == null || hidden || !xgramPillWanted()) {
      return;
    }
    final org.thunderdog.challegram.widget.EmojiLayout panel = xgramEmojiPanel();
    if (panel == null) {
      return;
    }
    xgramEmojiShown = true;
    xgramEmojiFromKeyboard = xgramImeVisible();
    xgramUpdateEmojiPanelHeight();
    xgramSetEmojiPanelVisible(true);
    if (xgramEmojiFromKeyboard) {
      org.thunderdog.challegram.tool.Keyboard.hide(xgramPillInput); // the field keeps its focus and cursor
    }
    xgramPill.setEmojiState(xgramEmojiFromKeyboard ? com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill.EMOJI_STATE_KEYBOARD : com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill.EMOJI_STATE_HIDE);
    xgramLayoutPill();
  }

  /**
   * Closes the emoji panel. With {@code showKeyboard} the keyboard takes its place: the panel holds the field up until
   * the keyboard is there (xgramOnInsetsChanged), so the field does not drop and jump back.
   */
  private void xgramCloseEmoji (boolean showKeyboard) {
    final boolean wasShown = xgramEmojiShown;
    xgramEmojiShown = false;
    if (wasShown && xgramPill != null) {
      xgramPill.setEmojiState(com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill.EMOJI_STATE_EMOJI);
    }
    if (wasShown && showKeyboard && xgramPillInput != null && !hidden && !xgramImeVisible()) {
      org.thunderdog.challegram.tool.Keyboard.show(xgramPillInput);
      xgramKeyboardRequested = true;
      if (xgramEmojiHidePanel == null) {
        xgramEmojiHidePanel = () -> {
          xgramKeyboardRequested = false;
          if (xgramEmojiAfterKeyboard) {
            // The keyboard never came, and the emoji button was tapped meanwhile: the panel, still up, stays
            xgramEmojiAfterKeyboard = false;
            xgramOpenEmoji();
            if (!xgramEmojiShown && xgramPill != null) {
              xgramPill.setEmojiState(com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill.EMOJI_STATE_EMOJI);
            }
          }
          if (!xgramEmojiShown) {
            xgramSetEmojiPanelVisible(false);
            xgramLayoutPill();
          }
        };
      }
      removeCallbacks(xgramEmojiHidePanel);
      postDelayed(xgramEmojiHidePanel, XGRAM_KEYBOARD_WAIT);
    } else {
      xgramSetEmojiPanelVisible(false);
      xgramKeyboardRequested = false;
      if (xgramEmojiAfterKeyboard) {
        xgramEmojiAfterKeyboard = false;
        if (xgramPill != null) {
          xgramPill.setEmojiState(com.fahadali.xgram.appearance.XgramR6B7Places.CaptionPill.EMOJI_STATE_EMOJI);
        }
      }
    }
    xgramLayoutPill();
  }

  /**
   * XGram: shows the emoji panel's skin tone picker (or its "Apply to all" button) on this sheet, above the pressed
   * emoji, for the gallery page (EmojiToneHelper.Delegate). The anchor's place is summed up its parents. Returns where
   * the view went, from the anchor.
   */
  int[] xgramShowToneView (View anchorView, View viewToDisplay, int viewWidth, int viewHeight, int horizontalMargin, int horizontalOffset, int verticalOffset) {
    int x = 0, y = 0;
    View v = anchorView;
    while (v != null && v != this) {
      x += v.getLeft() + Math.round(v.getTranslationX());
      y += v.getTop() + Math.round(v.getTranslationY());
      if (!(v.getParent() instanceof View)) {
        break;
      }
      final View parentView = (View) v.getParent();
      x -= parentView.getScrollX();
      y -= parentView.getScrollY();
      v = parentView;
    }
    final int left = Math.max(horizontalMargin, Math.min(getMeasuredWidth() - Math.max(0, viewWidth) - horizontalMargin, x + horizontalOffset));
    final int top = y - viewHeight + verticalOffset;
    FrameLayoutFix.LayoutParams params = FrameLayoutFix.newParams(viewWidth, viewHeight, Gravity.LEFT | Gravity.TOP);
    params.leftMargin = left;
    params.topMargin = top;
    viewToDisplay.setLayoutParams(params);
    addView(viewToDisplay);
    return new int[] {left - x, top - y};
  }

  void xgramRemoveToneView (View view) {
    removeView(view);
  }

  private float groupMediaFactor;
  private boolean needGroupMedia, needSpoiler;
  private FactorAnimator groupMediaAnimator;
  private static final int ANIMATOR_GROUP_MEDIA = 1;

  private void setGroupMediaFactor (float factor) {
    if (this.groupMediaFactor != factor) {
      this.groupMediaFactor = factor;
      groupMediaView.setColorFilter(ColorUtils.fromToArgb(Theme.getColor(ColorId.icon), Theme.getColor(ColorId.iconActive), factor));
    }
  }

  public final void setNeedGroupMedia (boolean needGroupMedia, boolean animated) {
    if (this.needGroupMedia != needGroupMedia) {
      this.needGroupMedia = needGroupMedia;
      Settings.instance().setNeedGroupMedia(needGroupMedia);
      themeListeners.removeThemeListenerByTarget(groupMediaView);
      themeListeners.addThemeFilterListener(groupMediaView, needGroupMedia ? ColorId.iconActive : ColorId.icon);
      checkCounterHintText();
      if (animated) {
        if (groupMediaAnimator == null) {
          groupMediaAnimator = new FactorAnimator(ANIMATOR_GROUP_MEDIA, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 180l, this.groupMediaFactor);
        }
        groupMediaAnimator.animateTo(needGroupMedia ? 1f : 0f);
      } else {
        if (groupMediaAnimator != null) {
          groupMediaAnimator.forceFactor(0f);
        }
        setGroupMediaFactor(needGroupMedia ? 1f : 0f);
      }
    }
  }

  private void prepareCounter () {
    if (counterView == null && bottomBar != null) {
      FrameLayoutFix.LayoutParams params;
      params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(53f), Gravity.LEFT | Gravity.TOP);
      params.leftMargin = Screen.dp(56f + 18f);
      params.rightMargin = Screen.dp(56f);
      final boolean xgramM3 = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
      if (xgramM3) {
        params.topMargin = MediaBottomBar.xgramContentOffset(); // XGram: centred in the 64dp bar
      }
      counterView = new CounterHeaderView(getContext());
      counterView.setFactorChangeListener(v -> checkCounterHint());
      counterView.initDefault(ColorId.text);
      themeListeners.addThemeInvalidateListener(counterView);
      counterView.setSuffix(Lang.plural(R.string.SelectedSuffix, 1), false);
      counterView.setLayoutParams(params);
      bottomBar.addView(counterView);

      needGroupMedia = !Settings.instance().rememberAlbumSetting() || Settings.instance().needGroupMedia();

      params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.WRAP_CONTENT, Screen.dp(53f), Gravity.LEFT | Gravity.TOP);
      params.leftMargin = Screen.dp(56f + 18f);
      params.rightMargin = Screen.dp(56f);
      params.topMargin = Screen.dp(28f) + MediaBottomBar.xgramContentOffset();
      counterHintView = new NoScrollTextView(getContext());
      counterHintView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f);
      counterHintView.setTextColor(Theme.textDecentColor());
      themeListeners.addThemeTextDecentColorListener(counterView);
      counterHintView.setTypeface(Fonts.getRobotoRegular());
      if (xgramM3) {
        // XGram: supporting text in bodySmall (12sp), onSurfaceVariant, following theme changes
        com.fahadali.xgram.appearance.XgramExpressive.applyText(counterHintView, com.fahadali.xgram.appearance.XgramExpressive.TS_BODY_S, false);
        themeListeners.addThemeTextDecentColorListener(counterHintView);
      }
      counterHintView.setEllipsize(TextUtils.TruncateAt.END);
      counterHintView.setSingleLine(true);
      counterHintView.setLayoutParams(params);
      counterHintView.setText(Lang.getString(needGroupMedia ? R.string.AsOneMessage : R.string.AsSeparateMessages));
      groupMediaFactor = needGroupMedia ? 1f : 0f;
      bottomBar.addView(counterHintView);

      sendButton = new SendButton(getContext(), R.drawable.deproko_baseline_send_24) {
        @Override
        public boolean onTouchEvent (MotionEvent e) {
          return isEnabled() && Views.isValid(this) && super.onTouchEvent(e);
        }
      };
      sendButton.setId(R.id.btn_send);
      sendButton.getSlowModeCounterController(tdlib()).setCurrentChat(getTargetChatId());
      themeListeners.addThemeFilterListener(sendButton, ColorId.chatSendButton);
      if (xgramM3) {
        sendButton.setXgramFilled(true); // XGram: the composer's M3E filled icon button (40dp primary, onPrimary icon)
      }
      sendButton.setLayoutParams(FrameLayoutFix.newParams(Screen.dp(55f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT));
      Views.setClickable(sendButton);
      sendButton.setOnClickListener(this);
      bottomBar.addView(sendButton);

      sendMenu = new HapticMenuHelper(list -> {
        final TdApi.Chat chat = getTargetChat();
        List<HapticMenuHelper.MenuItem> items = tdlib().ui().fillDefaultHapticMenu(getTargetChatId(), false, getCurrentController().canRemoveMarkdown(), true);
        if (items == null)
          items = new ArrayList<>();
        getCurrentController().addCustomItems(sendButton, items);
        if (getCurrentController() instanceof MediaBottomGalleryController && com.fahadali.xgram.chats.XgramPaidMedia.canSend(tdlib(), getTargetChatId())) {
          items.add(new HapticMenuHelper.MenuItem(R.id.btn_xgramPaidMedia, Lang.getString(R.string.XgramPaidMediaItem), R.drawable.baseline_star_24)); // XGram: paid media
        }
        if (chat != null && chat.messageSenderId != null) {
          items.add(0, MediaLayout.createHapticSenderItem(tdlib(), chat));
        }
        return !items.isEmpty() ? items : null;
      }, (menuItem, parentView, item) -> {
        final int menuItemId = menuItem.getId();
        if (menuItemId == R.id.btn_openSendersMenu) {
          openSetSenderPopup();
        } else if (menuItemId == R.id.btn_sendNoMarkdown) {
          pickDateOrProceed((sendOptions, disableMarkdown) ->
            getCurrentController().onMultiSendPress(sendButton, sendOptions, true)
          );
        } else if (menuItemId == R.id.btn_sendNoSound) {
          pickDateOrProceed((sendOptions, disableMarkdown) ->
            getCurrentController().onMultiSendPress(sendButton, sendOptions, false)
          );
        } else if (menuItemId == R.id.btn_xgramPaidMedia) {
          if (target != null) {
            final MessagesController owner = target;
            com.fahadali.xgram.chats.XgramPaidMedia.askPrice(owner, stars -> {
              owner.xgramPaidMediaStars = stars;
              getCurrentController().onMultiSendPress(sendButton, Td.newSendOptions(), false);
            });
          }
        } else if (menuItemId == R.id.btn_sendOnceOnline) {
          getCurrentController().onMultiSendPress(sendButton, Td.newSendOptions(new TdApi.MessageSchedulingStateSendWhenOnline()), false);
        } else if (menuItemId == R.id.btn_sendScheduled) {
          if (target != null) {
            tdlib().ui().pickSchedulingState(target,
              schedule ->
                getCurrentController().onMultiSendPress(sendButton, Td.newSendOptions(schedule), false),
              getTargetChatId(), false, false, null, null
            );
          }
        }
        return true;
      }, themeListeners, null).attachToView(sendButton);

      params = FrameLayoutFix.newParams(Screen.dp(55f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT);
      params.rightMargin = Screen.dp(55f);
      hotMediaView = new ImageView(getContext()) {
        @Override
        public boolean onTouchEvent (MotionEvent e) {
          return isEnabled() && Views.isValid(this) && super.onTouchEvent(e);
        }
      };
      hotMediaView.setOnClickListener(this);
      hotMediaView.setId(R.id.btn_spoiler);
      hotMediaView.setScaleType(ImageView.ScaleType.CENTER);
      hotMediaView.setImageResource(com.fahadali.xgram.appearance.XgramIconPack.map(R.drawable.baseline_whatshot_24));
      hotMediaView.setAlpha(allowSpoiler ? 1f : 0f);
      hotMediaView.setColorFilter(Theme.getColor(needSpoiler ? ColorId.iconActive : ColorId.icon));
      themeListeners.addThemeFilterListener(hotMediaView, needSpoiler ? ColorId.iconActive : ColorId.icon);
      hotMediaView.setLayoutParams(params);
      com.fahadali.xgram.appearance.XgramAppMotion.iconButton(hotMediaView); // XGram: M3E standard icon toggle (40dp state layer)
      bottomBar.addView(hotMediaView);

      params = FrameLayoutFix.newParams(Screen.dp(55f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT);
      params.rightMargin = allowSpoiler ? Screen.dp(55f) + Screen.dp(48f) : Screen.dp(55f);
      groupMediaView = new ImageView(getContext()) {
        @Override
        public boolean onTouchEvent (MotionEvent e) {
          return isEnabled() && Views.isValid(this) && super.onTouchEvent(e);
        }
      };
      groupMediaView.setOnClickListener(this);
      groupMediaView.setId(R.id.btn_mosaic);
      groupMediaView.setScaleType(ImageView.ScaleType.CENTER);
      groupMediaView.setImageResource(com.fahadali.xgram.appearance.XgramIconPack.map(R.drawable.deproko_baseline_mosaic_group_24));
      int colorId = needGroupMedia ? ColorId.iconActive : ColorId.icon;
      groupMediaView.setColorFilter(Theme.getColor(colorId));
      themeListeners.addThemeFilterListener(groupMediaView, colorId);
      groupMediaView.setLayoutParams(params);
      com.fahadali.xgram.appearance.XgramAppMotion.iconButton(groupMediaView); // XGram
      bottomBar.addView(groupMediaView);

      // XGram: HD for all selected photos, beside the album and spoiler toggles
      params = FrameLayoutFix.newParams(Screen.dp(48f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT);
      params.rightMargin = xgramHdRightMargin();
      xgramHdView = new ImageView(getContext()) {
        @Override
        public boolean onTouchEvent (MotionEvent e) {
          return isEnabled() && getAlpha() > 0f && Views.isValid(this) && super.onTouchEvent(e);
        }
      };
      xgramHdView.setOnClickListener(this);
      xgramHdView.setId(R.id.btn_xgramSendHdToggle);
      xgramHdView.setScaleType(ImageView.ScaleType.CENTER);
      xgramHdView.setImageResource(R.drawable.xgram_baseline_hd_24);
      xgramHdView.setLayoutParams(params);
      xgramHdView.setAlpha(0f);
      com.fahadali.xgram.appearance.XgramAppMotion.iconButton(xgramHdView);
      bottomBar.addView(xgramHdView);
      xgramUpdateHdView();

      closeButton = new BackHeaderButton(getContext()) {
        @Override
        public boolean onTouchEvent (MotionEvent e) {
          return (e.getAction() != MotionEvent.ACTION_DOWN || isEnabled()) && super.onTouchEvent(e);
        }
      };
      closeButton.setId(R.id.btn_close);
      RippleSupport.setTransparentSelector(closeButton);
      com.fahadali.xgram.appearance.XgramAppMotion.iconButton(closeButton); // XGram: M3E standard icon button
      closeButton.setButtonFactor(BackHeaderButton.TYPE_CLOSE);
      closeButton.setOnClickListener(this);
      closeButton.setColor(Theme.iconColor());
      themeListeners.addThemeColorListener(closeButton, ColorId.icon);
      closeButton.setLayoutParams(FrameLayoutFix.newParams(Screen.dp(56f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.LEFT));
      bottomBar.addView(closeButton);

      counterView.setAlpha(0f);
      sendButton.setAlpha(0f);
      closeButton.setAlpha(0f);
      counterHintView.setAlpha(0f);
      groupMediaView.setAlpha(0f);
      hotMediaView.setAlpha(0f);

      setCounterEnabled(false);

      xgramCreatePill(); // XGram: the caption field, in both designs
    }
    // No need to reset, right?
    // setNeedSpoiler(false);
    setAllowSpoiler(getCurrentController().allowSpoiler());
    hotMediaView.setAlpha(counterFactor * (allowSpoiler ? 1f : 0f));
    xgramUpdateCounterMargins();
    if (counterView != null) {
      counterView.setTranslationY(0f);
      checkSuffix(false);
      // setNeedGroupMedia(TGSettingsManager.instance().needGroupMedia(), false);
    }
  }

  private boolean allowSpoiler;

  public boolean allowSpoiler () {
    return allowSpoiler;
  }

  public boolean needSpoiler () {
    return needSpoiler;
  }

  private void setAllowSpoiler (boolean allowSpoiler) {
    if (this.allowSpoiler != allowSpoiler) {
      this.allowSpoiler = allowSpoiler;
      if (allowSpoiler) {
        setNeedSpoiler(false);
      }
      if (hotMediaView != null) {
        hotMediaView.setAlpha(allowSpoiler ? counterFactor : 0f);
      }
      if (groupMediaView != null) {
        Views.setRightMargin(groupMediaView, allowSpoiler ? Screen.dp(55f) + Screen.dp(48f) : Screen.dp(55f));
      }
      if (xgramHdView != null) {
        Views.setRightMargin(xgramHdView, xgramHdRightMargin()); // XGram
      }
      xgramUpdateCounterMargins();
    }
  }

  public void setNeedSpoiler (boolean needSpoiler) {
    if (this.needSpoiler != needSpoiler) {
      this.needSpoiler = needSpoiler;
      if (hotMediaView != null) {
        hotMediaView.setColorFilter(Theme.getColor(needSpoiler ? ColorId.iconActive : ColorId.icon));
        themeListeners.removeThemeListenerByTarget(hotMediaView);
        themeListeners.addThemeFilterListener(hotMediaView, needSpoiler ? ColorId.iconActive : ColorId.icon);
      }
    }
  }

  public boolean showCaptionAboveMedia () {
    return false; // TODO
  }

  public void setShowCaptionAboveMedia (boolean showCaptionAboveMedia) {
    // TODO
  }

  private @Nullable TdApi.Chat getTargetChat () {
    MessagesController c = getTarget();
    TdApi.Chat chat = null;
    if (c != null) {
      chat = c.getChat();
    }
    return chat;
  }

  private void checkSuffix (boolean animate) {
    MediaBottomBaseController<?> c = getCurrentController();
    if (c instanceof MediaBottomGalleryController) {
      MediaBottomGalleryController gallery = (MediaBottomGalleryController) c;
      int photosCount = 0, videosCount = 0, otherCount = 0;
      ArrayList<ImageFile> imageFiles = gallery.getSelectedMediaItems(false);
      if (imageFiles != null && !imageFiles.isEmpty()) {
        for (ImageFile imageFile : imageFiles) {
          if (imageFile.isWebp() || !(imageFile instanceof ImageGalleryFile)) {
            otherCount++;
            break;
          }
          ImageGalleryFile galleryFile = (ImageGalleryFile) imageFile;
          if (galleryFile.isVideo()) {
            videosCount++;
            if (photosCount > 0) {
              break;
            }
          } else {
            photosCount++;
            if (videosCount > 0) {
              break;
            }
          }
        }
        if (otherCount > 0 || (photosCount > 0 && videosCount > 0)) {
          int count = (otherCount + photosCount + videosCount);
          counterView.setSuffix(Lang.plural(R.string.AttachMediasSuffix, count), animate);
        } else if (videosCount > 0) {
          counterView.setSuffix(Lang.plural(R.string.AttachVideosSuffix, videosCount), animate);
        } else {
          counterView.setSuffix(Lang.plural(R.string.AttachPhotosSuffix, photosCount), animate);
        }
        return;
      }
    }
    counterView.setSuffix(Lang.plural(R.string.SelectedSuffix, Math.max(1, counterView.getCounter())), animate);
  }

  private void setCounterEnabled (boolean enabled) {
    if (counterView != null && counterView.isEnabled() != enabled) {
      counterView.setEnabled(enabled);
      groupMediaView.setEnabled(enabled);
      sendButton.setEnabled(enabled);
      closeButton.setEnabled(enabled);
    }
  }

  private float counterFactor;
  private FactorAnimator counterAnimator;
  private boolean counterAnimateOnlyPosition;


  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    switch (id) {
      case ANIMATOR_COUNTER: {
        setCounterFactor(factor);
        break;
      }
      case ANIMATOR_GROUP_MEDIA: {
        setGroupMediaFactor(factor);
        break;
      }
    }
  }

  @Override
  public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) {
    switch (id) {
      case ANIMATOR_COUNTER: {
        if (finalFactor == 0f && counterAnimateOnlyPosition) {
          setCounterFactorInternal(0f);
        }
        break;
      }
    }
  }

  private void checkCounterHintText () {
    if (counterView == null || counterHintView == null) {
      return;
    }
    if (needGroupMedia) {
      int count = (int) Math.ceil((float) counterView.getCounter() / (float) TdConstants.MAX_MESSAGE_GROUP_SIZE);
      if (count > 1) {
        counterHintView.setText(Lang.plural(R.string.AsXMessages, count));
      } else {
        counterHintView.setText(Lang.getString(R.string.AsOneMessage));
      }
    } else {
      counterHintView.setText(Lang.getString(R.string.AsSeparateMessages));
    }
  }

  private void checkCounterHint () {
    if (counterView != null) {
      float translateFactor = counterView.getMultipleFactor();
      if (translateFactor > 0f && (counterFactor == 0f || !getCurrentController().supportsMediaGrouping())) {
        translateFactor = 0f;
      }
      hotMediaView.setAlpha(counterFactor * (allowSpoiler ? 1f : 0f));
      if (xgramHdView != null) {
        xgramHdView.setAlpha(counterFactor * xgramHdShown()); // XGram
      }
      float alpha = counterFactor * translateFactor;
      groupMediaView.setAlpha(alpha);
      counterHintView.setAlpha(alpha);
      counterView.setTranslationY(-Screen.dp(9f) * translateFactor);
    }
  }

  private void setCounterFactorInternal (float factor) {
    if (bottomBar != null) {
      bottomBar.setOverlayFactor(factor);
    }
    if (counterView != null) {
      counterView.setAlpha(factor);
      sendButton.setAlpha(factor);
      closeButton.setAlpha(factor);
      checkCounterHint();
    }
    setCounterEnabled(factor != 0f);
    xgramSendBaseAlpha = factor;
    xgramLayoutPill(); // XGram: the bar's send button steps aside for the caption row's
  }

  private float xgramSendBaseAlpha;

  public float getCounterFactor () {
    return counterFactor;
  }

  private void __setCounterFactor (float factor) {
    if (this.counterFactor != factor) {
      this.counterFactor = factor;
      hotMediaView.setAlpha(factor * (allowSpoiler ? 1f : 0f));
      setAddExtraSpacing(factor == 1f);
    }
  }

  private boolean addExtraSpacing;

  private void setAddExtraSpacing (boolean add) {
    if (this.addExtraSpacing != add) {
      this.addExtraSpacing = add;
      if (currentController != null) {
        currentController.updateExtraSpacingDecoration();
      }
    }
  }

  private void setCounterFactor (float factor) {
    if (counterFactor != factor) {
      __setCounterFactor(factor);
      if (!counterAnimateOnlyPosition || bottomBarFactor != 0f) {
        setCounterFactorInternal(factor);
      }
      updateBarPosition();
    }
  }

  private static final int ANIMATOR_COUNTER = 0;

  private void animateCounterFactor (final float toFactor) {
    isCounterVisible = toFactor == 1f;
    onCurrentColorChanged();
    if (counterAnimator == null) {
      counterAnimator = new FactorAnimator(ANIMATOR_COUNTER, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 200l, this.counterFactor);
    } else {
      counterAnimator.cancel();
    }
    counterAnimateOnlyPosition = bottomBarFactor == 0f;
    if (bottomBar != null) {
      bottomBar.prepareOverlayAnimation();
    }
    if (counterAnimateOnlyPosition && toFactor == 1f) {
      setCounterFactorInternal(1f);
    }
    counterAnimator.animateTo(toFactor);
    xgramUpdatePill(); // XGram: the caption field comes and goes with the selection
  }

  // XGram: the selection's HD switch

  private @Nullable ArrayList<ImageFile> xgramSelectedFiles () {
    MediaBottomBaseController<?> c = getCurrentController();
    return c instanceof MediaBottomGalleryController ? ((MediaBottomGalleryController) c).getSelectedMediaItems(false) : null;
  }

  private int xgramHdRightMargin () {
    return Screen.dp(55f) + (allowSpoiler ? Screen.dp(48f) : 0) + Screen.dp(48f);
  }

  private float xgramHdShown () {
    return com.fahadali.xgram.chats.XgramPhotoHd.hasPhotos(xgramSelectedFiles()) ? 1f : 0f;
  }

  private void xgramUpdateHdView () {
    if (xgramHdView == null) {
      return;
    }
    final boolean on = com.fahadali.xgram.chats.XgramPhotoHd.allHd(xgramSelectedFiles());
    xgramHdView.setColorFilter(Theme.getColor(on ? ColorId.iconActive : ColorId.icon));
    xgramHdView.setAlpha(counterFactor * xgramHdShown());
  }

  private void xgramInvalidateTiles () {
    MediaBottomBaseController<?> c = getCurrentController();
    if (c != null && c.recyclerView != null) {
      for (int i = 0; i < c.recyclerView.getChildCount(); i++) {
        c.recyclerView.getChildAt(i).invalidate();
      }
    }
  }

  public void setCounter (int count) {
    xgramUpdateHdView(); // XGram
    if (inSingleMediaMode()) {
      return;
    }

    boolean init = counterFactor == 0f && count == 1;
    if (init) {
      prepareCounter();
    }
    animateCounterFactor(count > 0 ? 1f : 0f);
    if (counterView != null) {
      if (init) {
        counterView.initCounter(count, false);
        checkSuffix(false);
      } else if (count != 0) {
        counterView.setCounter(count);
      }
    }
    if (!init && count > 0) {
      checkSuffix(true);
      checkCounterHintText();
    }
    xgramUpdatePill(); // XGram: follows the first selected item
  }

  public void clearCounter () {
    animateCounterFactor(0f);
    getCurrentController().onCancelMultiSelection();
  }

  // HeaderView

  private float headerFactor;
  private @Nullable HeaderView headerView;
  private int lastHeaderIndex = -1;

  public void prepareHeader () {
    int index = bottomBar != null ? bottomBar.getCurrentIndex() : 0;
    MediaBottomBaseController<?> c = getCurrentController();

    if (headerView == null) {
      headerView = new HeaderView(getContext()) {
        @Override
        public boolean onTouchEvent (MotionEvent e) {
          super.onTouchEvent(e);
          return true;
        }
      };
      headerView.initWithSingleController(getCurrentController(), true);
      headerView.setAlpha(0f);
      headerView.setTranslationY(-HeaderView.getSize(false) - headerView.getFilling().getExtraHeight());
      addView(headerView);
      lastHeaderIndex = index;
    }

    if (lastHeaderIndex != index) {
      headerView.setTitle(getCurrentController());
      lastHeaderIndex = index;
    }
  }

  public void setHeaderFactor (float factor) {
    if (this.headerFactor != factor) {
      this.headerFactor = factor;
      if (headerView != null && !ignoreHeaderStyles) {
        headerView.setAlpha(factor);
        int offsetY = HeaderView.getSize(false) + headerView.getFilling().getExtraHeight();
        headerView.setTranslationY(-offsetY + (int) ((float) offsetY * factor));
      }
    }
  }

  private boolean visible = true;

  public void setContentVisible (boolean visible) {
    if (this.visible != visible) {
      this.visible = visible;
      NavigationController c = UI.getNavigation();
      if (c != null) {
        // XGram: a sheet kept within another pane (the chat list's) does not cover the chat: it stays on screen
        View pane = visible ? null : xgramPaneView();
        if (pane == null || pane == c.getValue()) {
          c.getValue().setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        }
      }
    }
  }

  public @Nullable MessagesController parentMessageController () {
    return (parent instanceof MessagesController) ? (MessagesController) parent : null;
  }

  public boolean needCameraButton () {
    return mode == MODE_AVATAR_PICKER || (parent instanceof MessagesController) && !((MessagesController) parent).isCameraButtonVisibleOnAttachPanel();
  }

  public int getCameraButtonOffset () {
    // XGram: the camera FAB clears the 64dp Expressive bar by its 16dp margin (60dp was the 56dp bar + 4)
    return com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? MediaBottomBar.getBarHeight() : Screen.dp(60);
  }

  public static HapticMenuHelper.MenuItem createHapticSenderItem (Tdlib tdlib, @NonNull TdApi.Chat chat) {
    final long senderId = Td.getSenderId(chat.messageSenderId);

    if (senderId == chat.id) {
      return new HapticMenuHelper.MenuItem(R.id.btn_openSendersMenu, Lang.getString(R.string.SendAs), tdlib.getMessageSenderTitle(chat.messageSenderId), R.drawable.dot_baseline_acc_anon_24);
    } else if (senderId == tdlib.myUserId()) {
      return new HapticMenuHelper.MenuItem(R.id.btn_openSendersMenu, Lang.getString(R.string.SendAs), tdlib.getMessageSenderTitle(chat.messageSenderId), R.drawable.dot_baseline_acc_personal_24);
    } else {
      return new HapticMenuHelper.MenuItem(R.id.btn_openSendersMenu, Lang.getString(R.string.SendAs), tdlib.getMessageSenderTitle(chat.messageSenderId), 0, tdlib, chat.messageSenderId, false);
    }
  }

  private void openSetSenderPopup () {
    TdApi.Chat chat = getTargetChat();
    if (chat == null) return;

    tdlib().send(new TdApi.GetChatAvailableMessageSenders(getTargetChatId()), (result, error) -> {
      UI.post(() -> {
        if (result != null) {
          final SetSenderController c = new SetSenderController(getContext(), tdlib());
          c.setArguments(new SetSenderController.Args(chat, result.senders, chat.messageSenderId));
          c.setDelegate(this::setNewMessageSender);
          c.show();
        }
      });
    });
  }

  private void setNewMessageSender (TdApi.ChatMessageSender sender) {
    tdlib().send(new TdApi.SetChatMessageSender(getTargetChatId(), sender.sender), tdlib().typedOkHandler());
  }

  public boolean showSlowModeRestriction (View v) {
    CharSequence restriction = tdlib().getSlowModeRestrictionText(getTargetChatId());
    if (restriction != null) {
      parent.context().tooltipManager()
        .builder(v)
        .controller(parent)
        .show(parent.tdlib(), restriction).hideDelayed();
      return true;
    }

    return false;
  }


  /* * */

  private MediaBottomFilesController.Delegate filesControllerDelegate;

  public void setFilesControllerDelegate (MediaBottomFilesController.Delegate filesControllerDelegate) {
    this.filesControllerDelegate = filesControllerDelegate;
  }

  @NonNull
  public MediaBottomFilesController.Delegate getFilesControllerDelegate () {
    if (filesControllerDelegate == null) {
      filesControllerDelegate = new MediaBottomFilesController.Delegate() {
        @Override
        public boolean showRestriction (View view, int rightId) {
          return (target != null && target.showRestriction(view, rightId));
        }

        @Override
        public void onFilesSelected (ArrayList<InlineResult<?>> results, boolean needShowKeyboard) {
          if (target != null && target.isFocused()) {
            target.setFilesToAttach(results, needShowKeyboard);
            hide(false);
          }
        }
      };
    }

    return filesControllerDelegate;
  }
}
