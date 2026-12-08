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
 * File created on 23/04/2015 at 18:23
 */
package org.thunderdog.challegram;

import android.app.Notification;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.collection.SparseArrayCompat;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.helper.LiveLocationHelper;
import org.thunderdog.challegram.loader.gif.LottieCache;
import org.thunderdog.challegram.navigation.BackHeaderButton;
import org.thunderdog.challegram.navigation.NavigationStack;
import org.thunderdog.challegram.navigation.SettingsWrap;
import org.thunderdog.challegram.navigation.SettingsWrapBuilder;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.sync.TemporaryNotification;
import org.thunderdog.challegram.telegram.AccountSwitchReason;
import org.thunderdog.challegram.telegram.CallProblems;
import org.thunderdog.challegram.telegram.GlobalAccountListener;
import org.thunderdog.challegram.telegram.GlobalCountersListener;
import org.thunderdog.challegram.telegram.GlobalResolvableProblemListener;
import org.thunderdog.challegram.telegram.LiveLocationManager;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibAccount;
import org.thunderdog.challegram.telegram.TdlibBadgeCounter;
import org.thunderdog.challegram.telegram.TdlibContext;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.telegram.TdlibNotificationChannelGroup;
import org.thunderdog.challegram.telegram.TdlibSettingsManager;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.ui.CallController;
import org.thunderdog.challegram.ui.CreateChannelController;
import org.thunderdog.challegram.ui.CreateGroupController;
import org.thunderdog.challegram.ui.EditChatFolderController;
import org.thunderdog.challegram.ui.EditChatFolderInviteLinkController;
import org.thunderdog.challegram.ui.EditNameController;
import org.thunderdog.challegram.ui.IntroController;
import org.thunderdog.challegram.ui.ListItem;
import org.thunderdog.challegram.ui.MainController;
import org.thunderdog.challegram.ui.MessagesController;
import org.thunderdog.challegram.ui.PasscodeController;
import org.thunderdog.challegram.ui.PasswordController;
import org.thunderdog.challegram.ui.PhoneController;
import org.thunderdog.challegram.ui.PlaybackController;
import org.thunderdog.challegram.ui.PrivacyExceptionController;
import org.thunderdog.challegram.ui.ProfileController;
import org.thunderdog.challegram.ui.SettingsAdapter;
import org.thunderdog.challegram.ui.SettingsBugController;
import org.thunderdog.challegram.ui.SettingsCacheController;
import org.thunderdog.challegram.ui.SettingsController;
import org.thunderdog.challegram.ui.SettingsDataController;
import org.thunderdog.challegram.ui.SettingsFoldersController;
import org.thunderdog.challegram.ui.SettingsNetworkStatsController;
import org.thunderdog.challegram.ui.SettingsNotificationController;
import org.thunderdog.challegram.ui.SettingsPrivacyController;
import org.thunderdog.challegram.ui.SettingsPrivacyKeyController;
import org.thunderdog.challegram.ui.SettingsThemeController;
import org.thunderdog.challegram.ui.WaitForPremiumController;
import org.thunderdog.challegram.unsorted.Passcode;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.util.Crash;
import org.thunderdog.challegram.widget.GearView;
import org.thunderdog.challegram.widget.NoScrollTextView;
import org.thunderdog.challegram.widget.PopupLayout;
import org.thunderdog.challegram.widget.ProgressComponentView;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.core.ArrayUtils;
import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.CancellableRunnable;
import me.vkryl.core.lambda.RunnableData;
import tgx.td.ChatId;
import tgx.td.MessageId;
import tgx.td.Td;

@SuppressWarnings(value = "SpellCheckingInspection")
public class MainActivity extends BaseActivity implements GlobalAccountListener, GlobalCountersListener, GlobalResolvableProblemListener {
  private Bundle tempSavedInstanceState;

  private TdlibAccount account;

  private Handler handler;

  @Override
  public void onCreate (Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    // XGram: a call intent shows the call screen over the lock screen (and turns the screen on while it rings), before
    // the activity resumes. Anything Android kept from an instance before (relaunch, restart) is cleared first
    xgramCallOverLock().onCreate(getIntent());

    Log.i("MainActivity.onCreate");

    handler = new Handler(Looper.getMainLooper());

    addPasscodeListener((context, isShowing) -> {
      if (!isShowing) {
        openRingingCall();
      }
    });

    TdlibManager.instance().global().addAccountListener(this);
    TdlibManager.instance().global().addCountersListener(this);
    TdlibManager.instance().global().addResolvableProblemAvailabilityListener(this);
    com.fahadali.xgram.call.XgramFullScreenCalls.addListener(xgramFullScreenCallsListener); // XGram: the ☰'s dot
    reloadTdlib();
    com.fahadali.xgram.export.XgramExport.onAppLaunch(); // XGram: chat export, what an export killed with the app left

    tempSavedInstanceState = savedInstanceState;
    Intent intent = getIntent();
    if (intent != null && (
      (savedInstanceState != null && savedInstanceState.getBoolean(KEY_INTENT_HANDLED)) ||
      (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0)) {
      // Android makes it again with the intent that made its task, e.g. a share handled before
      intent.setAction(null);
    }

    Crash crash = TdlibManager.instance().getRecoveryCrashInfo();
    if (crash != null) {
      SettingsBugController c = new SettingsBugController(this, tdlib);
      c.setArguments(new SettingsBugController.Args(crash));
      navigation.initController(c);
      showExperimentalAlert();
    } else {
      initController(account.tdlib(), account.tdlib().authorizationStatus());
    }

    if (Config.AWAKE_ALL_TDLIB_INSTANCES) {
      Tdlib currentTdlib = TdlibManager.instance().current();
      currentTdlib.awaitConnection(() -> {
        long pushId = Settings.instance().newPushId();
        TDLib.Tag.notifications(pushId, currentTdlib.id(), "Syncing other accounts, since user launched the app.");
        AtomicBoolean sentChangeLogs = new AtomicBoolean(currentTdlib.checkChangeLogs(false, false));
        TdlibManager.instance().sync(pushId, TdlibAccount.NO_ID, null, false, false, 3, tdlib -> {
          if (tdlib.checkChangeLogs(sentChangeLogs.get(), false))
            sentChangeLogs.set(true);
          LottieCache.instance().gc();
        });
      });
    }
  }

  public void proceedFromRecovery () {
    if (TdlibManager.instance().exitRecoveryMode()) {
      navigation.reuse();
      initController(account.tdlib(), account.tdlib().authorizationStatus());
    }
  }

  public void forceSwitchToDebug (boolean debug) {
    int accountId = tdlib.context().newAccount(debug);
    this.account = TdlibManager.instance().account(accountId);
    account.tdlib().wakeUp();
    setTdlib(account.tdlib());
  }

  private void reloadTdlib () {
    this.account = TdlibManager.instance().currentAccount();
    account.tdlib().wakeUp();
    setTdlib(account.tdlib());
  }

  // Blank view

  private void setBlankViewVisible (boolean isVisible, boolean animated) {

  }

  /*private View blankView;
  private void setBlankViewVisible (boolean isVisible, boolean animated) {
    if (isVisible) {
      if (blankView == null) {
        blankView = new View(this) {
          @Override
          public boolean onTouchEvent (MotionEvent event) {
            return getAlpha() == 1f;
          }
        };
        ViewSupport.setThemedBackground(blankView, ColorId.filling);
        blankView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      }
      if (blankView.getParent() == null) {
        rootView.addView(blankView);
      }
      return;
    }
    if (blankView != null && blankView.getParent() != null) {
      if (animated) {
        new FactorAnimator(0, new FactorAnimator.Target() {
          @Override
          public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
            if (blankView != null) {
              blankView.setAlpha(factor);
            }
          }

          @Override
          public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) {
            if (blankView != null) {
              rootView.removeView(blankView);
              blankView = null;
            }
          }
        }, Anim.DECELERATE_INTERPOLATOR, 180l, 1f).animateTo(0f);
      } else {
        if (blankView != null) {
          rootView.removeView(blankView);
          blankView = null;
        }
      }
    }
  }*/

  // Account management

  private void cleanupStack (ViewController<?> c, int accountId) {
    if (this.account.id != accountId) {
      return;
    }
    NavigationStack stack = navigation.getStack();
    stack.destroyAllButSaveLast(2);
    MainController chats = new MainController(c.context(), c.tdlib());
    chats.getValue();
    stack.replace(0, chats);
  }

  private CancellableRunnable lastAccountSwitchTask;

  /**
   * XGram M3E: the ☰'s badge as last set (ColorId.NONE: none). While the side menu is hidden there is no ☰: the
   * floating navigation toolbar's photo shows it, or the chat list's ⋮ when there is no photo (they read it here).
   */
  @ColorId private int xgramMenuBadgeColorId = ColorId.NONE;

  public @ColorId int getXgramMenuBadgeColorId () {
    return xgramMenuBadgeColorId;
  }

  /**
   * XGram: the badge of the ☰ itself, of the chat list pane's ☰ and of the navigation rail's menu button: the one above,
   * or the error dot while full-screen calls are off (the side menu's first row allows them). The floating toolbar's
   * photo keeps the one above, as its long press doesn't lead there.
   */
  @ColorId private int xgramMenuBadgeWithFsi = ColorId.NONE;

  public @ColorId int getXgramMenuBadgeWithFsi () {
    return xgramMenuBadgeWithFsi;
  }

  private final com.fahadali.xgram.call.XgramFullScreenCalls.Listener xgramFullScreenCallsListener = off -> updateCounter();
  // Checked only when it may have changed, e.g. on resume, since asking the system is slow
  private @Tdlib.ResolvableProblem int resolvableProblem = Tdlib.ResolvableProblem.NONE;

  private void updateCounter () {
    resolvableProblem = currentTdlib().findResolvableProblem();
    updateCounterBadge();
  }

  private void updateCounterBadge () {
    Tdlib tdlib = currentTdlib();
    boolean animated = getActivityState() == UI.State.RESUMED;
    @Tdlib.ResolvableProblem int problemType = resolvableProblem;
    BackHeaderButton backButton = navigation.getHeaderView().getBackButton();
    @ColorId int colorId;
    if (problemType != Tdlib.ResolvableProblem.NONE) {
      if (problemType == Tdlib.ResolvableProblem.SET_BIRTHDATE ||
        problemType == Tdlib.ResolvableProblem.ADD_LOGIN_PASSKEY) {
        colorId = ColorId.headerBadge;
      } else {
        colorId = ColorId.headerBadgeFailed;
      }
    } else {
      TdlibBadgeCounter counter = TdlibManager.instance().getTotalUnreadBadgeCounter(tdlib.accountId());
      if (counter.getCount() > 0) {
        colorId = counter.isMuted() ? ColorId.headerBadgeMuted : ColorId.headerBadge;
      } else {
        colorId = ColorId.NONE;
      }
    }
    // XGram: calls can't ring full screen (Android 14+): the error dot, over another account's unread chats
    final boolean fsiOff = com.fahadali.xgram.call.XgramFullScreenCalls.nags(this);
    @ColorId final int withFsi = fsiOff ? ColorId.headerBadgeFailed : colorId;
    if (withFsi != ColorId.NONE) {
      backButton.setMenuBadge(withFsi, animated);
    } else {
      backButton.hideMenuBadge(animated);
    }
    backButton.xgramSetMenuDescription(fsiOff ? Lang.getString(R.string.XgramFullScreenCallsBadgeDescription, Lang.getString(R.string.XgramNavRailOpenMenu)) : null);
    xgramMenuBadgeWithFsi = withFsi;
    com.fahadali.xgram.layout.XgramTwoPane twoPane = xgramTwoPane();
    if (twoPane != null) {
      twoPane.setMenuBadge(withFsi, animated); // the chat list pane's ☰ and the rail's menu button
    }
    xgramMenuBadgeColorId = colorId;
    com.fahadali.xgram.layout.XgramNavToolbar toolbar = com.fahadali.xgram.layout.XgramNavToolbar.of(this);
    if (toolbar != null) {
      toolbar.setMenuBadge(colorId, animated);
    }
  }

  @Override
  public void onResolvableProblemAvailabilityMightHaveChanged () {
    updateCounter();
  }

  private boolean isCounterFramePosted;
  private final Choreographer.FrameCallback counterFrame = frameTimeNanos -> {
    isCounterFramePosted = false;
    updateCounterBadge();
  };

  @Override
  public void onTotalUnreadCounterChanged (@NonNull TdApi.ChatList chatList, boolean isReset) {
    if (!isCounterFramePosted) {
      isCounterFramePosted = true;
      Choreographer.getInstance().postFrameCallback(counterFrame);
    }
  }

  @Override
  public void onAccountSwitched (final TdlibAccount newAccount, TdApi.User profile, @AccountSwitchReason int reason, TdlibAccount oldAccount) {
    if (this.account.id == newAccount.id) {
      return;
    }

    updateCounter();

    if (lastAccountSwitchTask != null) {
      lastAccountSwitchTask.cancel();
      lastAccountSwitchTask = null;
    }

    this.account = newAccount;
    setTdlib(newAccount.tdlib());
    // tdlib.contacts().makeSilentPermissionCheck(this);

    switch (reason) {
      case TdlibManager.SWITCH_REASON_CHAT_OPEN:
      case TdlibManager.SWITCH_REASON_CHAT_FOCUS:
        return;
      case TdlibManager.SWITCH_REASON_EXISTING_NUMBER:
        break;
      case TdlibManager.SWITCH_REASON_NAVIGATION:
        break;
      case TdlibManager.SWITCH_REASON_UNAUTHORIZED:
        break;
      case TdlibManager.SWITCH_REASON_USER_CLICK:
        break;
    }

    destroyMessageControllers(newAccount.id);

    final ViewController<?> current = navigation.getCurrentStackItem();
    if (current != null && current.tdlib() != null && current.tdlib().id() == newAccount.id) {
      /*if (current.isFocused()) {
        cleanupStack(current, newAccount.id);
      } else {
        current.addFocusListener(new ViewController.FocusStateListener() {
          @Override
          public void onFocusStateChanged (ViewController c, boolean isFocused) {
            if (isFocused) {
              c.removeFocusListener(this);
              cleanupStack(current, newAccount.id);
            }
          }
        });
      }*/

      return;
    }
    Tdlib tdlib = newAccount.tdlib();
    CancellableRunnable accountSwitchTask = new CancellableRunnable() {
      @Override
      public void act () {
        if (!navigation.isDestroyed()) {
          MainController c = new MainController(MainActivity.this, tdlib);
          if (navigation.isEmpty()) {
            navigation.setController(c);
          } else {
            // XGram M3E: switched from the toolbar's photo or accounts' menu, the new account opens on the section on
            // screen (Contacts, Settings, Calls…) in the same fade, never on Chats first
            com.fahadali.xgram.layout.XgramNavToolbar toolbar = reason == TdlibManager.SWITCH_REASON_USER_CLICK ? com.fahadali.xgram.layout.XgramNavToolbar.of(MainActivity.this) : null;
            if (toolbar == null || !toolbar.switchAccountKeepingSection(c)) {
              navigation.setControllerAnimated(c, false, false);
            }
          }
        }
      }
    };
    lastAccountSwitchTask = accountSwitchTask;
    tdlib.checkDeadlocks(() -> tdlib.ui().post(accountSwitchTask));
  }

  private void processAuthorizationStateChange (TdlibAccount account, TdApi.AuthorizationState authorizationState, @Tdlib.Status int status) {
    ViewController<?> current = navigation.isEmpty() ? null : navigation.getStack().getCurrent();
    boolean currentScreenBelongsToTargetAccount = current != null && current.isSameAccount(account);
    if (this.account.id != account.id) {
      if (navigation.isEmpty() || !currentScreenBelongsToTargetAccount) {
        return;
      }
    }
    if (navigation.isEmpty()) {
      initController(this.account.tdlib(), this.account.tdlib().authorizationStatus());
      return;
    }

    if (status == Tdlib.Status.READY) {
      // XGram: a QR login skips the phone-number check, so a user already added here can log in again in a new slot.
      // Keep the existing slot: end only the new session and switch to the existing account.
      TdlibAccount existingAccount = current != null && current.isSameAccount(account) && current.isUnauthorized() ? com.fahadali.xgram.login.QrLogin.findExistingAccount(account) : null;
      if (existingAccount != null) {
        com.fahadali.xgram.login.QrLogin.discardNewSession(account);
        UI.showToast(R.string.xgram_login_QrDuplicateAccount, Toast.LENGTH_LONG);
        if (tdlib.context().preferredAccountId() != existingAccount.id) {
          tdlib.context().changePreferredAccountId(existingAccount.id, TdlibManager.SWITCH_REASON_EXISTING_NUMBER);
        } else {
          navigation.setControllerAnimated(new MainController(this, existingAccount.tdlib()), false, false);
        }
        return;
      }
      ViewController<?> first = navigation.getStack().get(0);
      boolean needThemeSwitch = this.account.id != account.id && isUnauthorizedController(current) && !isUnauthorizedController(first) && first.tdlibId() != account.id && current.tdlibId() == account.id;

      if (isUnauthorizedController(first) || !first.isSameAccount(account)) {
        ViewController<?> c = new MainController(this, account.tdlib());
        if (needThemeSwitch) {
          account.tdlib().settings().replaceGlobalTheme(this.account.tdlib().settings());
        }
        navigation.setControllerAnimated(c, false, false);
      }
      return;
    }

    if (status == Tdlib.Status.UNAUTHORIZED) {
      if (this.account.id == account.id) {
        int nextAccountId = tdlib.context().findNextAccountId(account.id);
        if (nextAccountId != TdlibAccount.NO_ID) {
          tdlib.context().changePreferredAccountId(nextAccountId, TdlibManager.SWITCH_REASON_UNAUTHORIZED);
          return;
        }
      } else if (currentScreenBelongsToTargetAccount && !current.isUnauthorized() && tdlib.context().hasActiveAccounts()) {
        // MainController shall be shown in onAccountSwitched
        return;
      }
    }

    ViewController<?> unauthorizedController = generateUnauthorizedController(account.tdlib());
    if (unauthorizedController != null) {
      if (current == null || current.getId() != unauthorizedController.getId() || (current instanceof PasswordController && ((PasswordController) current).getMode() != ((PasswordController) unauthorizedController).getMode())) {
        navigation.navigateTo(unauthorizedController);
      }
      return;
    }

    if (UI.inTestMode() && authorizationState.getConstructor() == TdApi.AuthorizationStateWaitPhoneNumber.CONSTRUCTOR && current instanceof PhoneController) {
      ((PhoneController) current).onAuthorizationReady();
    }

    ViewController<?> first = navigation.getStack().get(0);
    if (!isUnauthorizedController(first) && first.isSameAccount(account)) {
      if (navigation.isAnimating()) {
        ViewController<?> c = navigation.getPendingController();
        if (c != null && c.isSameAccount(account) && c.isUnauthorized())
          return;
        c = navigation.getStack().getCurrent();
        if (c != null && c.isSameAccount(account) && c.isUnauthorized() && c instanceof PhoneController && !((PhoneController) c).isAccountAdd())
          return;
      }
      PhoneController c = new PhoneController(this, account.tdlib());
      navigation.setControllerAnimated(c, true, false);
      return;
    }
  }

  @Override
  public void onTdlibOptimizing (Tdlib tdlib, boolean isOptimizing) {
    handler.post(() -> {
      if (currentTdlib() == tdlib) {
        if (isOptimizing) {
          setShowOptimizing(true);
        } else {
          tdlib.awaitInitialization(() -> {
            handler.post(() -> {
              if (currentTdlib() == tdlib && !tdlib.isOptimizing()) {
                setShowOptimizing(false);
              }
            });
          });
        }
      }
    });
  }

  @Override
  protected void onTdlibChanged () {
    Tdlib tdlib = currentTdlib();
    setShowOptimizing(tdlib.isOptimizing());
    CallProblems.refresh(tdlib);
    tdlib.context().global().notifyResolvableProblemAvailabilityMightHaveChanged();
    updateCounter();
  }

  private BoolAnimator optimizeAnimator;
  private ViewGroup optimizeLayout;

  private void setShowOptimizing (boolean isOptimizing) {
    if (!isOptimizing && optimizeAnimator == null)
      return;
    if (optimizeLayout == null) {
      LinearLayout ll = new LinearLayout(this);
      ll.setOrientation(LinearLayout.VERTICAL);
      ll.setGravity(Gravity.CENTER);
      ll.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      ViewSupport.setThemedBackground(ll, ColorId.filling);

      GearView gearView = new GearView(this);
      ll.addView(gearView);

      NoScrollTextView textView;

      textView = new NoScrollTextView(this);
      textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
      textView.setPadding(Screen.dp(12f), Screen.dp(14f), Screen.dp(12f), Screen.dp(14f));
      textView.setTextColor(Theme.textAccentColor());
      textView.setGravity(Gravity.CENTER);
      Views.setMediumText(textView, Lang.getString(R.string.Optimizing));
      ll.addView(textView);

      textView = new NoScrollTextView(this);
      textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
      textView.setGravity(Gravity.CENTER);
      textView.setPadding(Screen.dp(24f), 0, Screen.dp(24f), 0);
      textView.setTextColor(Theme.textAccentColor());
      textView.setText(Lang.getString(R.string.OptimizingInfo));
      ll.addView(textView);

      int index = -1;
      if (statusBar != null) {
        index = rootView.indexOfChild(statusBar);
      }
      rootView.addView(ll, index);
      optimizeLayout = ll;
      optimizeLayout.setAlpha(0f);
    }
    if (optimizeAnimator == null) {
      optimizeAnimator = new BoolAnimator(0, new FactorAnimator.Target() {
        @Override
        public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
          if (optimizeLayout != null) {
            ((GearView) optimizeLayout.getChildAt(0)).setLooping(factor > 0f);
            optimizeLayout.setAlpha(factor);
          }
        }

        @Override
        public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) {
          if (finalFactor == 0f && optimizeLayout != null) {
            ((GearView) optimizeLayout.getChildAt(0)).setLooping(false);
            rootView.removeView(optimizeLayout);
            optimizeLayout = null;
          }
        }
      }, AnimatorUtils.DECELERATE_INTERPOLATOR, 220l);
    }
    optimizeAnimator.setStartDelay(isOptimizing ? 0 : 180l);
    optimizeAnimator.setValue(isOptimizing, true);
  }

  @Override
  public void onAuthorizationStateChanged (final TdlibAccount account, final TdApi.AuthorizationState authorizationState, final int status) {
    processAuthorizationStateChange(account, authorizationState, status);
  }

  // Stack initialization

  // XGram M3E (round 5): while the account's state is not known yet (Telegram X shows nothing), the contained
  // loading indicator in the middle of the surface; it fades out once the first page is set.

  private @androidx.annotation.Nullable View xgramStartupLoading;
  private @androidx.annotation.Nullable ProgressComponentView xgramStartupSpinner;

  // A chat or chat list opened from a notification (handleIntent) while nothing is on screen yet: the loading
  // indicator stays until that page is set, instead of fading at READY over the bare header and the empty body.
  private boolean xgramNotificationOpenPending;

  // A page set some other way while the state was still unknown (a notification tapped again during the startup, a
  // chat opened as soon as its own account was ready) takes the loading indicator away too: it never stays over it.
  private final NavigationStack.ChangeListener xgramStartupLoadingListener = stack -> {
    if (!stack.isEmpty()) {
      xgramSetStartupLoading(false, false);
    }
  };

  /**
   * XGram: the launch opens a chat or a chat list from a notification (or a conversation shortcut). Checked before
   * handleIntent, which clears the action.
   */
  private static boolean xgramIsNotificationOpen (@Nullable Intent intent) {
    String action = intent != null ? Intents.getCleanAction(intent.getAction()) : null;
    return !StringUtils.isEmpty(action) && (action.startsWith(Intents.ACTION_OPEN_CHAT) || action.startsWith(Intents.ACTION_OPEN_MAIN));
  }

  /**
   * @param forNotification the indicator is for a notification's chat (or chat list): it shows with Expressive design
   *                        off too (Telegram X's spinner on the filling color), where a launcher start stays as in
   *                        Telegram X.
   */
  private void xgramSetStartupLoading (boolean visible, boolean forNotification) {
    if (visible) {
      final boolean expressive = com.fahadali.xgram.appearance.XgramExpressive.isEnabled();
      if (xgramStartupLoading != null || rootView == null || !navigation.isEmpty() || (!expressive && !forNotification)) {
        return;
      }
      navigation.getStack().addChangeListener(xgramStartupLoadingListener);
      final View view;
      if (expressive) {
        com.fahadali.xgram.appearance.XgramListStateView stateView = new com.fahadali.xgram.appearance.XgramListStateView(this);
        stateView.setLoading(true, com.fahadali.xgram.appearance.XgramM3MediaChrome.LOADING_ACTIVE_DP);
        com.fahadali.xgram.appearance.XgramExpressive.MorphDrawable surface = new com.fahadali.xgram.appearance.XgramExpressive.MorphDrawable(0, com.fahadali.xgram.appearance.XgramExpressive.CORNER_NONE, Float.NaN);
        surface.setColorRole(com.fahadali.xgram.appearance.XgramExpressive.SURFACE);
        stateView.setBackground(surface);
        view = stateView;
      } else {
        FrameLayout classic = new FrameLayout(this);
        ViewSupport.setThemedBackground(classic, ColorId.filling);
        ProgressComponentView spinner = new ProgressComponentView(this);
        spinner.initLarge(1f);
        classic.addView(spinner, new FrameLayout.LayoutParams(Screen.dp(48f), Screen.dp(48f), Gravity.CENTER));
        xgramStartupSpinner = spinner;
        view = classic;
      }
      view.setClickable(true);
      view.setContentDescription(Lang.getString(R.string.LoadingInformation));
      view.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
      // Below the passcode and the connection status bar, so the passcode keypad and the "Optimizing" screen (placed
      // at the status bar) stay over it.
      addToRoot(view, false);
      xgramStartupLoading = view;
    } else if (xgramStartupLoading != null) {
      navigation.getStack().removeChangeListener(xgramStartupLoadingListener);
      final View view = xgramStartupLoading;
      final ProgressComponentView spinner = xgramStartupSpinner;
      xgramStartupLoading = null;
      xgramStartupSpinner = null;
      view.setClickable(false);
      view.animate().alpha(0f)
        .setDuration(com.fahadali.xgram.appearance.XgramAppMotion.springDuration(com.fahadali.xgram.appearance.XgramExpressive.EFFECTS_DEFAULT))
        .setInterpolator(com.fahadali.xgram.appearance.XgramAppMotion.springClamped(com.fahadali.xgram.appearance.XgramExpressive.EFFECTS_DEFAULT))
        .withEndAction(() -> {
          if (spinner != null) {
            spinner.performDestroy();
          }
          if (view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
          }
        });
    }
  }

  /**
   * XGram: the open handleIntent started from a notification is done (the chat, its topic list, the chat list, or
   * nothing could open): when nothing is on screen and the account's state is known, the indicator goes, as it did at
   * READY before.
   */
  private void xgramNotificationOpenDone () {
    xgramNotificationOpenPending = false;
    if (navigation.isEmpty() && account.tdlib().authorizationStatus() != Tdlib.Status.UNKNOWN) {
      xgramSetStartupLoading(false, false);
    }
  }

  /**
   * XGram M3E: the system splash of the next launch (Android 13+): the surface with the app icon on primaryContainer,
   * black with Pure black in the dark theme. Expressive design off goes back to the system's default splash.
   */
  private void xgramUpdateSplashTheme () {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
      return;
    }
    try {
      final int theme;
      if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
        theme = android.content.res.Resources.ID_NULL;
      } else if (com.fahadali.xgram.appearance.XgramAmoled.isBlackActive()) {
        theme = R.style.XgramR5SecuritySplashBlack;
      } else {
        theme = org.thunderdog.challegram.theme.ThemeManager.instance().isCurrentThemeDark() ? R.style.XgramR5SecuritySplashDark : R.style.XgramR5SecuritySplashLight;
      }
      getSplashScreen().setSplashScreenTheme(theme);
    } catch (Throwable t) {
      Log.e("XGram: cannot set the splash theme", t);
    }
  }

  @Override
  protected void onStop () {
    super.onStop();
    xgramUpdateSplashTheme(); // the day / night and Pure black of this session decide the next splash
  }

  private void initController (Tdlib tdlib, @Tdlib.Status int status) {
    switch (status) {
      case Tdlib.Status.UNKNOWN:
        // setBlankViewVisible(true, false);
        // XGram: the intent still has its action here (handleIntent clears it, and only runs at READY)
        xgramSetStartupLoading(true, xgramIsNotificationOpen(getIntent()));
        break;
      case Tdlib.Status.UNAUTHORIZED:
        int nextAccountId = tdlib.context().findNextAccountId(tdlib.id());
        if (nextAccountId == TdlibAccount.NO_ID) {
          initUnauthorizedController();
        } else {
          tdlib.context().changePreferredAccountId(nextAccountId, TdlibManager.SWITCH_REASON_NAVIGATION);
        }
        break;
      case Tdlib.Status.READY:
        initAuthorizedController();
        break;
    }
    if (status != Tdlib.Status.UNKNOWN && !xgramNotificationOpenPending) {
      // XGram: a chat or chat list a notification is still opening keeps the indicator until its page is set
      xgramSetStartupLoading(false, false);
    }
    showExperimentalAlert();
  }

  private void showExperimentalAlert () {
    if (BuildConfig.EXPERIMENTAL && !BuildConfig.DEBUG) {
      ViewController<?> c = navigation.getCurrentStackItem();
      if (c != null) {
        c.openAlert(R.string.ExperimentalBuildTitle,
          Strings.buildMarkdown(c, Lang.getStringSecure(R.string.ExperimentalBuildInfo), (view, span, clickedText) -> {
            TD.handleLegacyClick(c, clickedText, span);
            return true;
          }),
          Lang.getOK(),
          (dialog, which) -> dialog.dismiss(),
          ViewController.ALERT_HAS_LINKS | ViewController.ALERT_NO_CANCEL | ViewController.ALERT_NO_CANCELABLE
        );
      }
    }
  }

  public final ViewController<?> generateUnauthorizedController (Tdlib tdlib) {
    TdApi.AuthorizationState authState = tdlib.authorizationState();
    switch (authState.getConstructor()) {
      case TdApi.AuthorizationStateWaitCode.CONSTRUCTOR: {
        TdApi.AuthorizationStateWaitCode state = (TdApi.AuthorizationStateWaitCode) authState;
        PasswordController c = new PasswordController(this, tdlib);
        c.setArguments(new PasswordController.Args(PasswordController.MODE_CODE, state, tdlib.authPhoneNumberFormatted()));
        return c;
      }
      case TdApi.AuthorizationStateWaitEmailAddress.CONSTRUCTOR: {
        TdApi.AuthorizationStateWaitEmailAddress state = (TdApi.AuthorizationStateWaitEmailAddress) authState;
        PasswordController c = new PasswordController(this, tdlib);
        c.setArguments(new PasswordController.Args(PasswordController.MODE_EMAIL_LOGIN, state));
        return c;
      }
      case TdApi.AuthorizationStateWaitEmailCode.CONSTRUCTOR: {
        TdApi.AuthorizationStateWaitEmailCode state = (TdApi.AuthorizationStateWaitEmailCode) authState;
        PasswordController c = new PasswordController(this, tdlib);
        // XGram: tell the code screen when it follows the "add a login email" screen (new-email wording, "Use a different email")
        ViewController<?> top = navigation.isEmpty() ? null : navigation.getStack().getCurrent();
        boolean fromEmailSetup = top instanceof PasswordController && top.isSameTdlib(tdlib) && ((PasswordController) top).getMode() == PasswordController.MODE_EMAIL_LOGIN;
        c.setArguments(new PasswordController.Args(PasswordController.MODE_CODE_EMAIL, state).setFromEmailSetup(fromEmailSetup));
        return c;
      }
      case TdApi.AuthorizationStateWaitRegistration.CONSTRUCTOR: {
        TdApi.AuthorizationStateWaitRegistration state = (TdApi.AuthorizationStateWaitRegistration) authState;
        EditNameController c = new EditNameController(this, tdlib);
        c.setArguments(new EditNameController.Args(EditNameController.Mode.SIGNUP, state, tdlib.authPhoneNumberFormatted()));
        return c;
      }
      case TdApi.AuthorizationStateWaitPassword.CONSTRUCTOR: {
        TdApi.AuthorizationStateWaitPassword state = (TdApi.AuthorizationStateWaitPassword) authState;
        PasswordController c = new PasswordController(this, tdlib);
        c.setArguments(new PasswordController.Args(PasswordController.MODE_LOGIN, state));
        return c;
      }
      case TdApi.AuthorizationStateWaitPremiumPurchase.CONSTRUCTOR: {
        TdApi.AuthorizationStateWaitPremiumPurchase state = (TdApi.AuthorizationStateWaitPremiumPurchase) authState;
        WaitForPremiumController c = new WaitForPremiumController(this, tdlib);
        c.setArguments(state);
        return c;
      }
      case TdApi.AuthorizationStateWaitPhoneNumber.CONSTRUCTOR: {
        // Handled by caller
        break;
      }
      case TdApi.AuthorizationStateWaitOtherDeviceConfirmation.CONSTRUCTOR: {
        // XGram: QR code login, requested from the phone, code, email or premium screens
        com.fahadali.xgram.login.QrLoginController c = new com.fahadali.xgram.login.QrLoginController(this, tdlib);
        c.setArguments((TdApi.AuthorizationStateWaitOtherDeviceConfirmation) authState);
        return c;
      }

      case TdApi.AuthorizationStateClosed.CONSTRUCTOR:
      case TdApi.AuthorizationStateClosing.CONSTRUCTOR:
      case TdApi.AuthorizationStateLoggingOut.CONSTRUCTOR:
      case TdApi.AuthorizationStateReady.CONSTRUCTOR:
      case TdApi.AuthorizationStateWaitTdlibParameters.CONSTRUCTOR:
        break;

      default: {
        Td.assertAuthorizationState_ba756b5f();
        throw Td.unsupported(authState);
      }
    }
    return null;
  }

  // Stack initialization (unauthorized)

  private static <T extends ViewController<?>> boolean isUnauthorizedController (T controller) {
    return controller.isUnauthorized();
  }

  private void initUnauthorizedController () {
    ViewController<?> c = generateUnauthorizedController(account.tdlib());
    if (c != null) {
      navigation.initController(c);
      c = new PhoneController(this, account.tdlib());
      navigation.insertController(c, 0);
      return;
    }
    if (IntroController.isIntroAttemptedButFailed() || !IntroController.hasDefaultGlConfig()) {
      navigation.initController(new PhoneController(this, account.tdlib()));
    } else {
      navigation.initController(new IntroController(this, account.tdlib()));
    }
  }

  // Stack initialization (authorized)

  private void initAuthorizedController () {
    final Intent intent = getIntent();
    final String action = intent != null ? intent.getAction() : null;
    if (!StringUtils.isEmpty(action)) {
      if (handleIntent(action, intent, true)) {
        return;
      }
    }
    if (tempSavedInstanceState != null) {
      int resultCode = restoreInstanceState(tempSavedInstanceState);
      tempSavedInstanceState = null;

      if (resultCode == INSTANCE_RESTORED_NEEDS_MAIN) {
        insertMainController();
      }

      if (resultCode != INSTANCE_NOT_RESTORED) {
        return;
      }
    }

    initMainController(null, null, null);
  }

  private void initMainController (@Nullable Tdlib intentTdlib, @Nullable String intentAction, @Nullable Intent intent) {
    MainController c = new MainController(this, account.tdlib());
    if (intent != null) {
      c.shareIntent(intentTdlib, intentAction, intent);
    }
    initWith(c);
  }

  private void initWith (MainController c) {
    if (true) {
      navigation.initController(c);
      return;
    }
    c.getValue();
    ViewController<?> child = c.getPreparedControllerForPosition(0);
    if (child != null && child.needAsynchronousAnimation()) {
      setBlankViewVisible(true, false);
      child.postOnAnimationExecute(() -> {
        if (navigation.isEmpty()) {
          navigation.initController(c);
        }
        setBlankViewVisible(false, false);
      });
    } else {
      navigation.initController(c);
    }
  }

  private void insertMainController () {
    insertMainController(account.tdlib());
  }

  private void insertMainController (Tdlib tdlib) {
    MainController c = new MainController(this, tdlib);
    c.getValue();
    navigation.insertController(c, 0);
  }

  @Override
  protected boolean needDrawer () {
    return true;
  }

  // Viewing

  @Override
  protected void onNewIntent (Intent intent) {
    super.onNewIntent(intent);
    xgramCallOverLock().onIntent(intent); // XGram: the full-screen intent of a ringing call, over the lock screen
    String action = intent != null ? intent.getAction() : null;
    if (!StringUtils.isEmpty(action)) {
      handleIntent(action, intent, false);
    }
  }

  // XGram: handleIntent runs for an intent the phone was unlocked for (XgramCallOverLock.afterUnlock): it doesn't wait
  // again while the keyguard is still on its way out
  private boolean xgramIntentUnlocked;

  private boolean handleIntent (String actionRaw, final Intent intent, boolean fromCreate) {
    final String action = Intents.getCleanAction(actionRaw);

    if (StringUtils.isEmpty(action) || isNavigationBusy() ||
      (Intent.ACTION_MAIN.equals(action) && !isNotificationSettingsIntent(intent)) ||
      TdlibManager.instance().inRecoveryMode()) {
      return false;
    }

    // XGram: over the lock screen only the call screen shows. Any other intent (a t.me share or invite link, a proxy
    // link, ACTION_SEND from a watch, an NFC tag or another app) opens popups there that work without the unlock, so it
    // waits for the phone to be unlocked. Here, not in onNewIntent: the cold start and the passcode's later runs come
    // here too. False: a cold start goes on to the chat list meanwhile
    if (!xgramIntentUnlocked && !Intents.ACTION_OPEN_CALL.equals(action) && xgramCallOverLock().afterUnlock(() -> {
      xgramIntentUnlocked = true;
      try {
        handleIntent(actionRaw, intent, false);
      } finally {
        xgramIntentUnlocked = false;
      }
    })) {
      return false;
    }

    intent.setAction("");
    setIntent(intent);

    // XGram: over the lock screen the call screen opens under the passcode at once (the passcode still comes first),
    // so the screen that was open before doesn't show over the lock screen as the passcode goes
    final boolean xgramCallUnderPasscode = Intents.ACTION_OPEN_CALL.equals(action) && xgramCallOverLock().opensUnderPasscode();
    if (Intents.ACTION_OPEN_CALL.equals(action) &&
      !intent.getBooleanExtra(Intents.KEY_OPEN_CHAT, false)) {
      // Under the passcode, so that the call is there at once after it; the passcode shows here
      // already, before onResume, so that the call opens without animation
      checkPasscode(false);
      if (isPasscodeShowing()) {
        openCallController(false);
        return true;
      }
    }

    if (isNotificationSettingsIntent(intent)) {
      // Under the passcode, so that its screen is there at once after it
      checkPasscode(false);
      return openNotificationSettings(intent);
    }

    if (isPasscodeShowing() && !xgramCallUnderPasscode) {
      addPasscodeListener(new PasscodeListener() {
        @Override
        public void onPasscodeShowing (BaseActivity context, boolean isShowing) {
          if (!isShowing) {
            handleIntent(actionRaw, intent, false);
            removePasscodeListener(this);
          }
        }
      });
      return false;
    }

    if (Log.checkLogLevel(Log.LEVEL_INFO)) {
      Log.i("handleIntent action=%s intent=%s fromCreate=%b stackSize=%d", action, intent, fromCreate, navigation != null ? navigation.getStackSize() : -1);
    }

    // Custom

    if (action.startsWith(Intents.ACTION_OPEN_MAIN)) {
      int accountId = intent.getIntExtra("account_id", TdlibAccount.NO_ID);
      if (accountId == TdlibAccount.NO_ID) {
        if (action.length() > Intents.ACTION_OPEN_MAIN.length() + 1) {
          accountId = StringUtils.parseInt(action.substring(Intents.ACTION_OPEN_MAIN.length() + 1));
          if (!TdlibManager.instance().hasAccount(accountId)) {
            accountId = TdlibAccount.NO_ID;
          }
        }
        if (accountId == TdlibAccount.NO_ID) {
          accountId = TdlibManager.instance().currentAccount().id;
        }
        Log.w("Received unknown accountId: %s", action);
      }
      xgramOpenMainWhenReady(accountId);
      return true;
    }

    if (action.startsWith(Intents.ACTION_OPEN_CHAT)) {
      int accountId = intent.getIntExtra("account_id", TdlibAccount.NO_ID);
      long chatId = intent.getLongExtra("chat_id", 0);
      if (chatId == 0) {
        long localChatId = intent.getLongExtra("local_id", 0);
        if (localChatId != 0) {
          chatId = TdlibSettingsManager.getRemoteChatId(accountId, localChatId);
        }
      }
      long messageId = intent.getLongExtra("message_id", 0);
      if (accountId != TdlibAccount.NO_ID && chatId != 0) {
        openMessagesController(accountId, chatId, messageId, intent.getIntExtra(com.fahadali.xgram.topics.XgramForums.EXTRA_NOTIFICATION_TOPIC_ID, 0));
        return true;
      } else if (accountId != TdlibAccount.NO_ID && TdlibManager.instance().hasAccount(accountId)) {
        // XGram: the summary of several chats has no chat (TdlibNotificationStyle asks a local id for chat 0, which maps
        // back to 0): it opens that account's chat list, as Intents.valueOfMain does, instead of doing nothing
        xgramOpenMainWhenReady(accountId);
        return true;
      } else {
        Log.e("Cannot open chat, no information found: %s", intent);
      }
      return false;
    }

    if (action.startsWith(Intents.ACTION_OPEN_LOGS)) {
      SettingsBugController c = new SettingsBugController(this, account.tdlib());
      if (navigation.isEmpty()) {
        navigation.initController(c);
      } else {
        navigation.navigateTo(c);
      }
      return true;
    }

    if (Intents.ACTION_LOCATION_RESOLVE.equals(action)) {
      if (navigation.isEmpty()) {
        // XGram: the live location notification tapped on a cold start: the chat list under the resolution, as
        // openLiveLocation and openCallController do (Telegram X left the empty navigation)
        initDefault(account.id, false);
      }
      resolveLiveLocationError(true);
      return true;
    }

    if (Intents.ACTION_LOCATION_VIEW.equals(action)) {
      openLiveLocation();
      return true;
    }

    if (Intents.ACTION_OPEN_CALL.equals(action)) {
      openCallController(intent.getBooleanExtra(Intents.KEY_OPEN_CHAT, false));
      if (intent.getBooleanExtra(Intents.KEY_ANSWER_CALL, false) &&
        Intents.isCallBackTrusted(intent)) {
        // Only a resumed activity asks for the microphone, and an intent comes before onResume
        if (getActivityState() == UI.State.RESUMED) {
          answerIncomingCall(intent);
        } else {
          pendingAnswerIntent = intent;
        }
      }
      return true;
    }

    if (action.startsWith(Intents.ACTION_OPEN_PLAYER)) {
      openPlayerController(intent.getIntExtra("account_id", TdlibAccount.NO_ID));
      return true;
    }

    checkPasscode(false);
    if (isPasscodeShowing()) {
      addPasscodeListener(new PasscodeListener() {
        @Override
        public void onPasscodeShowing (BaseActivity context, boolean isShowing) {
          if (!isShowing) {
            handleIntent(actionRaw, intent, false);
            removePasscodeListener(this);
          }
        }
      });
      return false;
    }

    if (com.fahadali.xgram.ghost.XgramGhost.ACTION_TILE_PREFERENCES.equals(action)) {
      // XGram: a long press on the ghost mode Quick Settings tile opens its settings (Privacy, Ghost mode first).
      ViewController<?> c = com.fahadali.xgram.compose.XgramSettingsPages.ghost(this, account.tdlib());
      if (navigation.isEmpty()) {
        navigation.initController(c);
        insertMainController();
      } else {
        navigation.navigateTo(c);
      }
      return true;
    }

    if (action.startsWith(Intents.ACTION_CALL_BACK)) {
      int accountId = intent.getIntExtra(Intents.KEY_ACCOUNT_ID, TdlibAccount.NO_ID);
      long userId = intent.getLongExtra(Intents.KEY_USER_ID, 0);
      if (accountId == TdlibAccount.NO_ID || userId == 0 || !Intents.isCallBackTrusted(intent)) {
        return false;
      }
      if (getActivityState() == UI.State.RESUMED) {
        callBack(accountId, userId);
      } else {
        pendingCallBack = () -> callBack(accountId, userId);
      }
      return true;
    }

    // System shit

    RunnableData<TdlibAccount> consumer = null;
    String text = null;
    String actionText = null;

    switch (action) {
      case Intent.ACTION_SEND:
      case Intent.ACTION_SEND_MULTIPLE:
        if (navigation.isEmpty()) {
          initMainController(null, null, null);
        }
        // XGram: a chat picked in Android's share menu belongs to one account: no "Share as" question
        long[] xgramTarget = org.thunderdog.challegram.telegram.TdlibNotificationUtils.xgramParseShortcutId(intent.getStringExtra(Intent.EXTRA_SHORTCUT_ID));
        if (xgramTarget != null) {
          TdlibAccount xgramAccount = null;
          for (TdlibAccount xgramA : TdlibManager.instance().accountsQueue()) {
            if (xgramA.id == xgramTarget[0]) {
              xgramAccount = xgramA;
            }
          }
          if (xgramAccount != null && !xgramAccount.isUnauthorized()) {
            shareIntent(xgramAccount, action, intent);
            return true;
          }
        }
        consumer = account -> {
          shareIntent(account, action, intent);
        };
        text = Lang.getString(R.string.ShareAs);
        actionText = Lang.getString(R.string.Share);
        break;
      case Intent.ACTION_VIEW: {
        Uri data = intent.getData();
        if (data == null || StringUtils.isEmpty(data.getScheme()))
          return false;
        if (com.fahadali.xgram.XgramBackupFile.isBackupUri(this, data, intent.getType())) {
          // XGram: a settings backup opened with XGram from another app: read, then the import is confirmed
          if (navigation.isEmpty()) {
            initMainController(null, null, null);
          }
          com.fahadali.xgram.XgramBackupFile.importUri(data);
          return true;
        }
        String url = data.toString();
        if (account.tdlib().ui().needViewInBrowser(url) && Intents.openUriInBrowser(data)) {
          return false;
        }
        if (navigation.isEmpty()) {
          initMainController(null, null, null);
        }
        consumer = account -> {
          ViewController<?> context = navigation.getCurrentStackItem();
          if (context != null) {
            account.tdlib().awaitInitialization(() -> account.tdlib().ui().openTelegramUrl(
              new TdlibContext(MainActivity.this, account.tdlib()), url, null, null
            ));
          }
        };
        text = Lang.getString(R.string.OpenLinkAs);
        actionText = Lang.getString(R.string.Open);
        break;
      }
    }

    if (consumer != null) {
      performAs(text, actionText, consumer);
      return true;
    }

    return false;
  }

  public void performAs (@Nullable CharSequence prompt, @Nullable String action, final @NonNull RunnableData<TdlibAccount> callback) {
    performAs(TdlibManager.instance().accountsQueue(), prompt, action, callback);
  }

  public void batchPerformFor (@Nullable CharSequence prompt, @Nullable String action, final @NonNull RunnableData<List<TdlibAccount>> callback) {
    performAs(TdlibManager.instance().accountsQueue(), prompt, action, true, callback);
  }

  private void performAs (List<TdlibAccount> accounts, @Nullable CharSequence prompt, @Nullable String action, final @NonNull RunnableData<TdlibAccount> callback) {
    performAs(accounts, prompt, action, false, accountList -> {
      for (TdlibAccount account : accountList) {
        callback.runWithData(account);
      }
    });
  }

  private void performAs (List<TdlibAccount> accounts, @Nullable CharSequence prompt, @Nullable String action, boolean multiSelect, final @NonNull RunnableData<List<TdlibAccount>> callback) {
    if (accounts.size() <= 1) {
      callback.runWithData(ArrayUtils.asList(currentTdlib().account()));
      return;
    }
    boolean inRecoveryMode = currentTdlib().context().inRecoveryMode();
    final int currentAccountId = currentTdlib().id();

    final List<ListItem> items = new ArrayList<>(accounts.size() + 2 + (multiSelect ? 1 : 0));
    items.add(new ListItem(ListItem.TYPE_PADDING).setHeight(Screen.dp(12f)).setBoolValue(true));
    if (multiSelect) {
      items.add(new ListItem(ListItem.TYPE_CHECKBOX_OPTION, R.id.btn_selectAll, 0, R.string.SelectAll, R.id.btn_selectAll, inRecoveryMode));
    }
    boolean hasCurrent = false;
    for (TdlibAccount account : accounts) {
      String name = account.getLongName();
      boolean isCurrent = currentAccountId == account.id;
      if (isCurrent) {
        hasCurrent = true;
      }
      items.add(new ListItem(
        multiSelect ? ListItem.TYPE_CHECKBOX_OPTION_WITH_AVATAR : ListItem.TYPE_RADIO_OPTION_WITH_AVATAR,
        account.id + 1, 0,
        isCurrent ? Lang.getString(inRecoveryMode ? R.string.LastUsedAccount : R.string.CurrentAccount, name) : name,
        multiSelect ? account.id + 1 : R.id.account,
        isCurrent || (inRecoveryMode && multiSelect)
      ).setData(account)
       .setLongValue(account.getKnownUserId()));
    }
    items.add(new ListItem(ListItem.TYPE_PADDING).setHeight(Screen.dp(12f)).setBoolValue(true));

    if (!hasCurrent && !multiSelect) {
      items.get(1).setSelected(true);
    }

    if (StringUtils.isEmpty(prompt)) {
      prompt = Lang.getString(R.string.PerformAs);
    }
    if (StringUtils.isEmpty(action)) {
      action = Lang.getString(R.string.Proceed);
    }

    final AtomicBoolean needListener = new AtomicBoolean(true);
    final AtomicReference<GlobalAccountListener> accountListener = new AtomicReference<>();

    SettingsWrapBuilder b = new SettingsWrapBuilder(R.id.account)
      .addHeaderItem(prompt)
      .setRawItems(items)
      .setSaveStr(action)
      .setNeedSeparators(false)
      .setOnSettingItemClick(multiSelect ? new ViewController.OnSettingItemClick() {
        @Override
        public void onSettingItemClick (View view, int settingsId, ListItem item, TextView doneButton, SettingsAdapter settingsAdapter, PopupLayout window) {
          switch (item.getViewType()) {
            case ListItem.TYPE_CHECKBOX_OPTION:
            case ListItem.TYPE_CHECKBOX_OPTION_WITH_AVATAR:
              break;
            default:
              return;
          }
          final boolean isSelect = item.isSelected(); // settingsAdapter.toggleView(view);

          final List<ListItem> allItems = settingsAdapter.getItems();

          if (item.getId() == R.id.btn_selectAll) {
            int index = 0;
            for (ListItem listItem : allItems) {
              if (listItem.getViewType() == ListItem.TYPE_CHECKBOX_OPTION_WITH_AVATAR && listItem.isSelected() != isSelect) {
                listItem.setSelected(isSelect);
                settingsAdapter.updateValuedSettingByPosition(index);
              }
              index++;
            }
          } else if (isSelect) {
            boolean selectedAll = true;
            int allPosition = -1;
            int index = 0;
            for (ListItem listItem : allItems) {
              if (listItem.getId() == R.id.btn_selectAll) {
                allPosition = index;
              }
              if (listItem.getViewType() == ListItem.TYPE_CHECKBOX_OPTION_WITH_AVATAR && !listItem.isSelected()) {
                selectedAll = false;
                break;
              }
              index++;
            }
            if (selectedAll && allPosition != -1 && !allItems.get(allPosition).isSelected()) {
              allItems.get(allPosition).setSelected(true);
              settingsAdapter.updateValuedSettingByPosition(allPosition);
            }
          } else {
            int index = 0;
            for (ListItem listItem : allItems) {
              if (listItem.getId() == R.id.btn_selectAll) {
                if (listItem.isSelected()) {
                  listItem.setSelected(false);
                  settingsAdapter.updateValuedSettingByPosition(index);
                }
                break;
              }
              index++;
            }
          }
        }
      } : null)
      .setIntDelegate((id, result) -> {
        List<TdlibAccount> selected;
        if (multiSelect) {
          selected = ArrayUtils.filter(accounts, account -> result.get(account.id + 1) == account.id + 1);
        } else {
          int accountId = result.get(R.id.account) - 1;
          selected = ArrayUtils.filter(accounts, account -> account.id == accountId);
        }
        if (!selected.isEmpty()) {
          callback.runWithData(selected);
        }
      })
      .setDismissListener(popup -> {
        if (accountListener.get() != null) {
          TdlibManager.instance().global().removeAccountListener(accountListener.get());
          needListener.set(false);
        }
      });
    ViewController<?> c = navigation.getCurrentStackItem();
    if (c != null) {
      SettingsWrap wrap = c.showSettings(b);
      if (wrap != null && wrap.adapter != null) {
        GlobalAccountListener listener = new GlobalAccountListener() {
          @Override
          public void onAccountProfileChanged (TdlibAccount account, TdApi.User profile, boolean isCurrent, boolean isLoaded) {
            if (wrap.adapter != null) {
              int index = wrap.adapter.indexOfViewByData(account);
              if (index != -1) {
                wrap.adapter.notifyItemChanged(index);
              }
            }
          }
        };
        if (needListener.get()) {
          accountListener.set(listener);
          TdlibManager.instance().global().addAccountListener(listener);
        }
      }
    }
  }

  // Live Location

  public void openLiveLocation () {
    if (navigation.isEmpty()) {
      initDefault(currentTdlib().id(), false);
    }
    LinkedList<TdlibAccount> accounts = new LinkedList<>();

    for (TdlibAccount account : TdlibManager.instance()) {
      if (account.hasTdlib(true) && account.tdlib().cache().hasOutputLocations()) {
        accounts.add(account);
      }
    }
    if (accounts.isEmpty()) {
      return;
    }

    if (accounts.size() == 1) {
      new LiveLocationHelper(this, accounts.get(0).tdlib(), 0, null, null, false, null).init().openLiveLocationList(false).destroy();
      return;
    }

    performAs(accounts, null, null, account -> account.tdlib().awaitInitialization(() -> handler.post(() -> new LiveLocationHelper(MainActivity.this, account.tdlib(), 0, null, null, false, null).init().openLiveLocationList(true).destroy())));
  }

  private void resolveLiveLocationError (boolean force) {
    LiveLocationManager manager = tdlib.context().liveLocation();
    if (!manager.hasResolvableError()) {
      return;
    }
    manager.resolveError(this);
  }

  // Sharing

  private void shareIntent (final TdlibAccount account, final String action, Intent intent) {
    if (navigation.isEmpty()) {
      initMainController(account.tdlib(), action, intent);
    } else {
      ViewController<?> c = navigation.getStack().get(0);
      if (c instanceof MainController) {
        ((MainController) c).shareIntent(account.tdlib(), action, intent);
      }
    }
  }

  // Controller storage

  private static final String BUNDLE_ACCOUNT_ID = "nav_account_id";

  private static final String BUNDLE_RESTORE_TYPE = "nav_stack_type";
  private static final int BUNDLE_RESTORE_TYPE_NONE = 0;
  private static final int BUNDLE_RESTORE_TYPE_COMPLEX = 2;

  private static final String BUNDLE_ITEM_COUNT = "nav_item_count";
  private static final String BUNDLE_ITEM_PREFIX = "nav_item_";

  private static String makeBundleItemPrefix (int index) {
    return BUNDLE_ITEM_PREFIX + index;
  }

  private static final String KEY_INTENT_HANDLED = "intent_handled";

  @Override
  public void onSaveInstanceState (Bundle outState) {
    if (outState == null) {
      super.onSaveInstanceState(null);
      return;
    }

    Intent intent = getIntent();
    boolean intentHandled = intent == null || StringUtils.isEmpty(intent.getAction());
    outState.putBoolean(KEY_INTENT_HANDLED, intentHandled);

    int stackSize = navigation != null ? navigation.getStackSize() : 0;
    if (stackSize > 1) {
      ViewController<?> c;
      while ((c = navigation.getStack().get(stackSize - 1)) != null && c.tdlib() != account.tdlib()) {
        stackSize--;
      }
    }

    ViewController<?> current = stackSize > 1 ? navigation.getStack().get(stackSize - 1) : null;
    if (stackSize <= 1 || current == null) {
      outState.putInt(BUNDLE_RESTORE_TYPE, BUNDLE_RESTORE_TYPE_NONE);
      super.onSaveInstanceState(outState);
      return;
    }

    outState.putInt(BUNDLE_ACCOUNT_ID, account.id);

    /*if (current.getId() == R.id.controller_messages ||
       (current.getId() == R.id.controller_passcode && !((PasscodeController) current).inSetupMode() && current.getChatId() != 0)) {
      outState.putInt(BUNDLE_RESTORE_TYPE, BUNDLE_RESTORE_TYPE_CHAT);
      outState.putLong(BUNDLE_CHAT_ID, current.getChatId());
      super.onSaveInstanceState(outState);
      return;
    }*/

    int savedCount = 0;
    for (int i = stackSize - 1; i >= 0; i--) {
      ViewController<?> c = navigation.getStack().get(i);
      if (c == null) {
        continue;
      }
      String keyPrefix = makeBundleItemPrefix(savedCount);
      int controllerId = c.getId();
      if (canSaveController(controllerId, c) || c.saveInstanceState(outState, keyPrefix + "_")) {
        outState.putInt(keyPrefix, controllerId);
        savedCount++;
      }
    }

    if (savedCount > 0) {
      outState.putInt(BUNDLE_RESTORE_TYPE, BUNDLE_RESTORE_TYPE_COMPLEX);
      outState.putInt(BUNDLE_ITEM_COUNT, savedCount);
    } else {
      outState.putInt(BUNDLE_RESTORE_TYPE, BUNDLE_RESTORE_TYPE_NONE);
    }

    super.onSaveInstanceState(outState);
  }

  private static final int INSTANCE_NOT_RESTORED = 0;
  private static final int INSTANCE_RESTORED_FULLY = 1;
  private static final int INSTANCE_RESTORED_NEEDS_MAIN = 2;

  private int restoreInstanceState (Bundle in) {
    if (in == null) {
      return INSTANCE_NOT_RESTORED;
    }

    int restoreType = in.getInt(BUNDLE_RESTORE_TYPE, BUNDLE_RESTORE_TYPE_NONE);
    if (restoreType == BUNDLE_RESTORE_TYPE_NONE) {
      return INSTANCE_NOT_RESTORED;
    }

    int accountId = in.getInt(BUNDLE_ACCOUNT_ID, 0);

    if (account.id != accountId) {
      return INSTANCE_NOT_RESTORED;
      /*TdlibAccount desiredAccount = TdlibManager.instance().account(accountId);
      if (desiredAccount.isUnauthorized()) {
        return INSTANCE_NOT_RESTORED;
      }
      this.account = desiredAccount;
      TdlibManager.instance().changePreferredAccountId(desiredAccount.id, true);*/
    }

    /*if (restoreType == BUNDLE_RESTORE_TYPE_CHAT) {
      long chatId = in.getLong(BUNDLE_CHAT_ID, 0);
      if (chatId != 0) {
        prepareMessagesController(account.tdlib(), chatId);
        return INSTANCE_RESTORED_FULLY;
      }
      return INSTANCE_NOT_RESTORED;
    }*/

    if (restoreType == BUNDLE_RESTORE_TYPE_COMPLEX) {
      int stackSize = in.getInt(BUNDLE_ITEM_COUNT);
      if (stackSize <= 0) {
        return INSTANCE_NOT_RESTORED;
      }

      int restoredCount = 0;
      for (int i = 0; i < stackSize; i++) {
        String keyPrefix = makeBundleItemPrefix(i);
        int controllerId = in.getInt(keyPrefix);
        ViewController<?> c = restoreController(this, account.tdlib(), controllerId, in, keyPrefix + "_");
        if (c == null) {
          continue;
        }
        c.getValue();
        if (restoredCount == 0) {
          navigation.initController(c);
        } else {
          navigation.insertController(c, 0);
        }
        restoredCount++;
      }
      if (restoredCount > 0) {
        return INSTANCE_RESTORED_NEEDS_MAIN;
      }
    }

    return INSTANCE_NOT_RESTORED;
  }

  private static boolean canSaveController (int id, ViewController<?> c) {
    return
      id == R.id.controller_settings ||
      id == R.id.controller_wallpaper ||
      id == R.id.controller_fontSize ||
      id == R.id.controller_storageSettings;
  }

  private static ViewController<?> restoreController (BaseActivity context, Tdlib tdlib, int id, Bundle in, String keyPrefix) {
    ViewController<?> restore;
    if (id == R.id.controller_settings) {
      return new SettingsController(context, tdlib);
    } else if (id == R.id.controller_storageSettings) {
      return new SettingsCacheController(context, tdlib);
    } else if (id == R.id.controller_wallpaper || id == R.id.controller_fontSize) {
      MessagesController m = new MessagesController(context, tdlib);
      m.setArguments(new MessagesController.Arguments(id == R.id.controller_fontSize ? MessagesController.PREVIEW_MODE_FONT_SIZE : MessagesController.PREVIEW_MODE_WALLPAPER, null, null));
      return m;
    } else if (id == R.id.controller_passcode) {
      restore = new PasscodeController(context, tdlib);
    } else if (id == R.id.controller_messages) {
      restore = new MessagesController(context, tdlib);
    } else if (id == R.id.controller_profile) {
      restore = new ProfileController(context, tdlib);
    } else if (id == R.id.controller_themeSettings) {
      restore = new SettingsThemeController(context, tdlib);
    } else if (id == R.id.controller_newChannel) {
      restore = new CreateChannelController(context, tdlib);
    } else if (id == R.id.controller_newGroup) {
      restore = new CreateGroupController(context, tdlib);
    } else if (id == R.id.controller_notificationSettings) {
      restore = new SettingsNotificationController(context, tdlib);
    } else if (id == R.id.controller_privacySettings) {
      restore = new SettingsPrivacyController(context, tdlib);
    } else if (id == R.id.controller_chatSettings) {
      restore = new SettingsDataController(context, tdlib);
    } else if (id == R.id.controller_privacyKey) {
      restore = new SettingsPrivacyKeyController(context, tdlib);
    } else if (id == R.id.controller_privacyException) {
      restore = new PrivacyExceptionController(context, tdlib);
    } else if (id == R.id.controller_networkStats) {
      restore = new SettingsNetworkStatsController(context, tdlib);
    } else if (id == R.id.controller_chatFolders) {
      restore = new SettingsFoldersController(context, tdlib);
    } else if (id == R.id.controller_editChatFolders) {
      restore = new EditChatFolderController(context, tdlib);
    } else if (id == R.id.controller_editChatFolderInviteLink) {
      restore = new EditChatFolderInviteLinkController(context, tdlib);
    } else if (id == R.id.controller_bug_killer) {
      restore = new SettingsBugController(context, tdlib);
    } else {
      return null;
    }
    if (restore.restoreInstanceState(in, keyPrefix)) {
      if (!(restore instanceof PasscodeController) && restore.getChatId() != 0 && tdlib.hasPasscode(restore.getChatId())) {
        if (restore instanceof MessagesController) {
          PasscodeController c = new PasscodeController(context, tdlib);
          TdApi.Chat chat = tdlib.chatStrict(restore.getChatId());
          c.setArguments(new PasscodeController.Args(chat, tdlib.chatPasscode(chat), null));
          return c;
        } else {
          return null;
        }
      }
      return restore;
    }
    return null;
  }

  // Other

  @Override
  protected void onActivityResult (final int requestCode, final int resultCode, final Intent data) {
    if (navigation.isEmpty()) {
      navigation.getStack().addChangeListener(new NavigationStack.ChangeListener() {
        @Override
        public void onStackChanged (NavigationStack stack) {
          if (!stack.isEmpty()) {
            stack.removeChangeListener(this);
            MainActivity.super.onActivityResult(requestCode, resultCode, data);
          }
        }
      });
    } else {
      super.onActivityResult(requestCode, resultCode, data);
    }
  }

  private final SparseArrayCompat<MessagesController> messageControllers = new SparseArrayCompat<>();

  private MessagesController createMessagesController (Tdlib tdlib) {
    MessagesController m = new MessagesController(this, tdlib);
    m.setReuseEnabled(true);
    m.getValue();
    messageControllers.put(tdlib.id(), m);
    return m;
  }

  public void destroyMessageControllers (int exceptAccountId) {
    int size = messageControllers.size();
    for (int i = size - 1; i >= 0; i--) {
      int accountId = messageControllers.keyAt(i);
      if (accountId != exceptAccountId) {
        MessagesController c = messageControllers.valueAt(i);
        c.setDestroyInstance();
        c.destroy();
        messageControllers.removeAt(i);
      }
    }
  }

  public void destroyMessageControllers () {
    final int size = messageControllers.size();
    for (int i = size - 1; i >= 0; i--) {
      MessagesController c = messageControllers.valueAt(i);
      c.setDestroyInstance();
      c.destroy();
      messageControllers.removeAt(i);
    }
  }

  public MessagesController getMessagesController (Tdlib tdlib, boolean createIfNeeded) {
    org.thunderdog.challegram.navigation.NavigationController.xgramFlushPendingDestroys(); // XGram, frame drops: a popped pooled chat is reset before it is reused
    MessagesController m = messageControllers.get(tdlib.id());
    return m != null ? m : createIfNeeded ? createMessagesController(tdlib) : null;
  }

  private void openMainController (int accountId) {
    if (navigation.isEmpty()) {
      initDefault(accountId, true);
    } else {
      hideSoftwareKeyboard();
      final int stackSize = navigation.getStackSize();
      if (navigation.getStack().isLocked()) {
        return;
      }
      for (int i = stackSize - 2; i >= 1; i--) {
        navigation.getStack().destroy(i);
      }
      ViewController<?> first = navigation.getStack().get(0);
      ViewController<?> replaced = null;
      if (first.getId() != R.id.controller_main || first.tdlibId() != accountId) {
        replaced = new MainController(this, TdlibManager.getTdlib(accountId));
      }
      if (stackSize > 1) {
        if (replaced != null) {
          navigation.getStack().replace(0, replaced);
        }
        navigation.navigateBack();
      } else if (replaced != null) {
        navigation.setControllerAnimated(replaced, false, false);
      }
    }
  }

  private void xgramOpenMainWhenReady (int accountId) {
    if (navigation.isEmpty()) {
      xgramNotificationOpenPending = true;
    }
    Tdlib tdlib = TdlibManager.instanceForAccountId(accountId).account(accountId).tdlib();
    tdlib.awaitInitialization(() -> {
      tdlib.incrementUiReferenceCount();
      handler.post(() -> {
        openMainController(tdlib.id());
        tdlib.decrementUiReferenceCount();
        xgramNotificationOpenDone();
      });
    });
    xgramShowChatsWhileWaiting(tdlib);
    if (navigation.isEmpty()) {
      // XGram: the open is posted: the loading indicator until its page is set, not the bare header (the intent's
      // action is cleared by now, so it is shown as a notification's with Expressive design off too)
      xgramSetStartupLoading(true, true);
    }
  }

  /**
   * XGram: a notification handled before anything is on screen while its account's TDLib is still starting (a cold
   * start from another account's notification): the current account's chat list shows meanwhile, with its own
   * loading state, and the chat opens over it once that account is ready. Telegram X left the screen empty.
   */
  private void xgramShowChatsWhileWaiting (Tdlib target) {
    if (navigation.isEmpty() && !navigation.isDestroyed() && target.authorizationStatus() == Tdlib.Status.UNKNOWN && account.tdlib().authorizationStatus() == Tdlib.Status.READY) {
      initMainController(null, null, null);
    }
  }

  /**
   * XGram: a notification's chat did not open (no access, the chat is gone, an error) and nothing else is on screen
   * (a cold start): the chat list, never the empty navigation (a bare header and nothing under it).
   */
  private void xgramEnsureNotBlank (Tdlib tdlib) {
    if (!navigation.isEmpty() || navigation.isDestroyed() || isFinishing()) {
      return;
    }
    if (tdlib.authorizationStatus() == Tdlib.Status.READY) {
      initDefault(tdlib.id(), false);
    } else if (account.tdlib().authorizationStatus() == Tdlib.Status.READY) {
      initDefault(account.id, false);
    }
  }

  private void openMessagesController (int accountId, long chatId, long specificMessageId, int xgramTopicId) {
    openMessagesController(accountId, chatId, specificMessageId, xgramTopicId, false);
  }

  private void openMessagesController (int accountId, long chatId, long specificMessageId, int xgramTopicId, boolean startCall) {
    if (navigation.isEmpty()) {
      xgramNotificationOpenPending = true;
    }
    final Tdlib tdlib = TdlibManager.instanceForAccountId(accountId).account(accountId).tdlib();
    tdlib.awaitInitialization(() -> {
      tdlib.incrementUiReferenceCount();
      handler.post(() -> {
        final TdlibContext context = new TdlibContext(this, tdlib);
        final TdlibUi.ChatOpenParameters params = new TdlibUi.ChatOpenParameters().onDone(() -> {
          tdlib.decrementUiReferenceCount();
          handler.post(() -> { // XGram: once the open is done, whichever way it went
            xgramEnsureNotBlank(tdlib);
            xgramNotificationOpenDone();
          });
        }).xgramFromNotification(xgramTopicId);
        if (specificMessageId != 0)
          params.highlightMessage(new MessageId(chatId, specificMessageId));
        if (startCall) {
          params.startCall();
        }
        if (specificMessageId != 0 && xgramTopicId != 0) {
          // XGram: a mention in a forum topic, known from the notification: the topic, scrolled to the mention (also on a
          // cold start, when the forum isn't loaded yet and isForum below can't tell)
          params.messageTopicId = new TdApi.MessageTopicForum(xgramTopicId);
          tdlib.ui().openChat(context, chatId, params);
          return;
        }
        if (specificMessageId != 0 && tdlib.isForum(chatId)) {
          // XGram: a forum notification opens the topic of its message.
          tdlib.send(new TdApi.GetMessage(chatId, specificMessageId), (message, error) -> handler.post(() -> {
            if (message != null && message.topicId instanceof TdApi.MessageTopicForum) {
              params.messageTopicId = message.topicId;
            }
            tdlib.ui().openChat(context, chatId, params);
          }));
          return;
        }
        tdlib.ui().openChat(context, chatId, params);
      });
    });
    xgramShowChatsWhileWaiting(tdlib);
    if (navigation.isEmpty()) {
      // XGram: the chat opens in a post (and on a fresh TDLib after GetChat, or GetMessage for a forum): the loading
      // indicator until it is set, not the bare header (the intent's action is cleared by now, see above)
      xgramSetStartupLoading(true, true);
    }
  }

  private void callBack (int accountId, long userId) {
    if (isPasscodeShowing()) {
      addPasscodeListener(new PasscodeListener() {
        @Override
        public void onPasscodeShowing (BaseActivity context, boolean isShowing) {
          if (!isShowing) {
            removePasscodeListener(this);
            callBack(accountId, userId);
          }
        }
      });
      return;
    }
    long chatId = ChatId.fromUserId(userId);
    ViewController<?> current = navigation.getCurrentStackItem();
    if (current instanceof MessagesController && current.tdlibId() == accountId &&
      ((MessagesController) current).compareChat(chatId)) {
      current.tdlib().context().calls().makeCall(current, userId, null);
    } else {
      openMessagesController(accountId, chatId, 0, 0, true);
    }
  }

  private void openPlayerController (int accountId) {
    if (accountId == TdlibAccount.NO_ID) {
      return;
    }
    TdlibAccount account = TdlibManager.instanceForAccountId(accountId).account(accountId);
    PlaybackController c = new PlaybackController(this, account.tdlib());
    if (c.prepare() == -1) {
      if (navigation.isEmpty()) {
        initDefault(tdlib.id(), false);
      }
      return;
    }
    ViewController<?> current = navigation.getCurrentStackItem();
    if (!(current instanceof PlaybackController)) {
      navigateToSafely(c);
    }
  }

  private static boolean isNotificationSettingsIntent (Intent intent) {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP &&
      intent.hasCategory(Notification.INTENT_CATEGORY_NOTIFICATION_PREFERENCES);
  }

  private boolean openNotificationSettings (Intent intent) {
    int accountId = TdlibAccount.NO_ID;
    String channelId = null;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      channelId = intent.getStringExtra(Notification.EXTRA_CHANNEL_ID);
      String groupId = null;
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        groupId = intent.getStringExtra(Notification.EXTRA_CHANNEL_GROUP_ID);
      }
      if (groupId == null && channelId != null) {
        groupId = TdlibNotificationChannelGroup.findGroupId(channelId);
      }
      if (groupId != null) {
        accountId = TdlibNotificationChannelGroup.findAccountId(TdlibManager.instance(), groupId);
      }
    }
    boolean isAppCallChannel = BuildConfig.CALLS_AVAILABLE &&
      (U.CHANNEL_ID_INCOMING_CALLS_IN_APP.equals(channelId) ||
        U.CHANNEL_ID_ONGOING_CALLS.equals(channelId));
    if (accountId == TdlibAccount.NO_ID) {
      TdlibAccount currentAccount = TdlibManager.instance().currentAccount();
      if (currentAccount.isUnauthorized()) {
        return false;
      }
      accountId = currentAccount.id;
      channelId = null;
    }
    Tdlib tdlib = TdlibManager.getTdlib(accountId);
    String accountChannelId = channelId;
    tdlib.awaitInitialization(() -> {
      SettingsNotificationController.Args args;
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && accountChannelId != null) {
        args = TdlibNotificationChannelGroup.findSettings(tdlib, accountChannelId, true);
      } else {
        args = new SettingsNotificationController.Args(
          isAppCallChannel ?
            SettingsNotificationController.Section.CALLS :
            SettingsNotificationController.Section.DEFAULT,
          0
        );
      }
      tdlib.incrementUiReferenceCount();
      RunnableData<SettingsNotificationController.Args> open = resolvedArgs -> handler.post(() -> {
        openNotificationSettings(tdlib, resolvedArgs);
        tdlib.decrementUiReferenceCount();
      });
      if (args.chatId != 0) {
        tdlib.chat(args.chatId, chat -> {
          if (chat != null) {
            open.runWithData(new SettingsNotificationController.Args(chat.id));
            return;
          }
          SettingsNotificationController.Args ownArgs =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && accountChannelId != null ?
              TdlibNotificationChannelGroup.findSettings(tdlib, accountChannelId, false) : null;
          open.runWithData(ownArgs != null && ownArgs.chatId == 0 ?
            ownArgs :
            new SettingsNotificationController.Args(args.section, 0)
          );
        });
      } else {
        open.runWithData(args);
      }
    });
    return true;
  }

  private void openNotificationSettings (Tdlib tdlib, SettingsNotificationController.Args args) {
    if (navigation.isDestroyed()) {
      return;
    }
    if (!navigation.isEmpty()) {
      ViewController<?> current = navigation.getCurrentStackItem();
      boolean isOpen = current instanceof SettingsNotificationController &&
        current.isSameTdlib(tdlib) &&
        ((SettingsNotificationController) current).compareArguments(args);
      if (isOpen || isActivityBusyWithSomething()) {
        return;
      }
    }
    SettingsNotificationController c = new SettingsNotificationController(this, tdlib);
    c.setArguments(args);
    boolean isFirstScreen = navigation.isEmpty();
    if (isFirstScreen) {
      navigation.initController(c);
      insertMainController(tdlib);
    } else {
      navigateToSafely(c);
    }
    tdlib.context().changePreferredAccountId(
      tdlib.id(),
      TdlibManager.SWITCH_REASON_CHAT_OPEN,
      isSwitched -> {
        if (isSwitched && !isFirstScreen) {
          c.addOneShotFocusListener(() -> {
            if (navigation.getCurrentStackItem() == c) {
              navigation.getStack().destroyAllButSaveLast(1);
              insertMainController(tdlib);
            }
          });
        }
      }
    );
  }

  private @Nullable Intent pendingAnswerIntent;
  private @Nullable Runnable pendingCallBack;

  private void answerIncomingCall (Intent intent) {
    if (Passcode.instance().isLockedForIncomingCalls()) {
      return;
    }
    int accountId = intent.getIntExtra(Intents.KEY_ACCOUNT_ID, TdlibAccount.NO_ID);
    int callId = intent.getIntExtra(Intents.KEY_CALL_ID, 0);
    if (accountId == TdlibAccount.NO_ID || callId == 0) {
      return;
    }
    Tdlib tdlib = TdlibManager.getTdlib(accountId);
    TdApi.Call call = tdlib.cache().getCall(callId);
    if (call != null && !call.isOutgoing &&
      call.state.getConstructor() == TdApi.CallStatePending.CONSTRUCTOR) {
      tdlib.context().calls().acceptCall(this, tdlib, call.id);
    } else {
      tdlib.context().calls().cancelIncomingCallWithoutService();
    }
  }

  private void openCallController (boolean openChat) {
    TdApi.Call call = TdlibManager.instance().calls().getCurrentCall();
    Tdlib tdlib = TdlibManager.instance().calls().getCurrentCallTdlib();

    if (call != null && openChat) {
      openMessagesController(tdlib.id(), ChatId.fromUserId(call.userId), 0, 0);
      return;
    }

    // Also a call that ended while the passcode waited
    if (call == null || TD.isFinished(call)) {
      xgramCallOverLock().onCallGone(); // XGram: nothing to show over the lock screen (before the chat list comes)
      if (navigation.isEmpty()) {
        initDefault(currentTdlib().id(), false);
      }
      UI.showToast(R.string.CallNoLongerActive, Toast.LENGTH_SHORT);
      return;
    }

    ViewController<?> c = navigation.getCurrentStackItem();
    if (c != null && c.tdlibId() == tdlib.id() && c instanceof CallController && ((CallController) c).compareUserId(call.userId)) {
      ((CallController) c).replaceCall(call);
      xgramCallOverLock().onCallScreenShown((CallController) c); // XGram: this one shows over the lock screen
      return;
    }

    CallController controller = new CallController(this, tdlib);
    controller.setArguments(new CallController.Arguments(call));
    navigateToSafely(controller);
  }

  private void openRingingCall () {
    TdApi.Call call = TdlibManager.instance().calls().getCurrentCall();
    boolean isRinging = call != null && !call.isOutgoing &&
      call.state.getConstructor() == TdApi.CallStatePending.CONSTRUCTOR;
    if (isRinging && !(navigation.getCurrentStackItem() instanceof CallController)) {
      openCallController(false);
    }
  }

  public void navigateToSafely (@NonNull ViewController<?> c) {
    if (isActivityBusyWithSomething()) {
      c.getValue();
      c.destroy();
      return;
    }
    if (navigation.isEmpty()) {
      navigation.initController(c);
      insertMainController();
    } else {
      hideSoftwareKeyboard();
      navigation.navigateTo(c);
    }
  }

  public void initDefault (int accountId, boolean allowAsync) {
    if (!navigation.isEmpty()) return;

    TdlibAccount account = TdlibManager.instance().account(accountId);

    MainController c = new MainController(this, account.tdlib());
    if (allowAsync) {
      initWith(c);
    } else {
      navigation.initController(c);
    }
  }

  @Override
  public void onPause () {
    super.onPause();
    Log.i("MainActivity.onPause");
    com.fahadali.xgram.XgramCloudBackup.onAppPaused(); // XGram: the settings in Saved Messages, when they changed
    /*if (BuildConfig.DEBUG && Settings.instance().getNewSetting(Settings.SETTING_FLAG_FOREGROUND_SERVICE_ENABLED)) {
      tdlib.ui().postDelayed(() -> {
        ForegroundService.startForegroundTask(this,
          Lang.getString(R.string.RetrievingMessages), Lang.getString(R.string.RetrievingText, tdlib.account().getLongName()),
          U.getOtherNotificationChannel(),
          0,
          -1,
          tdlib.accountId()
        );
        tdlib.sync(-1, () -> {
          runOnUiThread(() -> {
            ForegroundService.stopForegroundTask(this, -1, tdlib.accountId());
          });
        }, true, true);
      }, 2000);
    }*/
  }

  @Override
  public void onResume () {
    CallProblems.refresh(tdlib);
    super.onResume();
    Log.i("MainActivity.onResume");
    if (pendingAnswerIntent != null) {
      Intent intent = pendingAnswerIntent;
      pendingAnswerIntent = null;
      answerIncomingCall(intent);
    }
    if (pendingCallBack != null) {
      Runnable callBack = pendingCallBack;
      pendingCallBack = null;
      callBack.run();
    }
    // CallManager can't show a call that came while the app was in background: it opens under
    // the passcode, so that it's there at once after it
    if (isPasscodeShowing()) {
      openRingingCall();
    }
    // Log.e("%s", Strings.getHexColor(U.compositeColor(Theme.headerColor(), Theme.getColor(ColorId.statusBar)), false));
    tdlib.contacts().makeSilentPermissionCheck(this);
    // XGram: full-screen calls may have been allowed (or turned off) on Android's page: the dot, the side menu's row,
    // the Calls banner and Settings follow; the notify below draws the ☰ again
    com.fahadali.xgram.call.XgramFullScreenCalls.refresh(this);
    // XGram: an update's "Update this app?" that couldn't open while XGram was off screen opens now; "XGram updated" goes
    com.fahadali.xgram.update.XgramInstallReceiver.onResume(this);
    tdlib.context().global().notifyResolvableProblemAvailabilityMightHaveChanged();
    tdlib.context().dateManager().checkDateAndTimeFormat();
    UI.startNotificationService();
    TemporaryNotification.hide(this);
  }

  @Override
  public void onDestroy () {
    TdlibManager.instance().global().removeAccountListener(this);
    TdlibManager.instance().global().removeCountersListener(this);
    TdlibManager.instance().global().removeResolvableProblemAvailabilityListener(this);
    com.fahadali.xgram.call.XgramFullScreenCalls.removeListener(xgramFullScreenCallsListener); // XGram
    Choreographer.getInstance().removeFrameCallback(counterFrame);
    destroyMessageControllers();

    Log.i("MainActivity.onDestroy");
    Log.close();

    super.onDestroy();
  }
}
