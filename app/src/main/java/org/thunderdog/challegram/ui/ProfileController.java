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
 * File created on 25/12/2016
 */
package org.thunderdog.challegram.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.style.ClickableSpan;
import android.util.SparseIntArray;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.AnyThread;
import androidx.annotation.IdRes;
import androidx.annotation.IntDef;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.drinkless.tdlib.Client;
import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.BuildConfig;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.component.MediaCollectorDelegate;
import org.thunderdog.challegram.component.attach.AvatarPickerManager;
import org.thunderdog.challegram.component.base.SettingView;
import org.thunderdog.challegram.config.Config;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.data.TGFoundChat;
import org.thunderdog.challegram.data.TGUser;
import org.thunderdog.challegram.data.ThreadInfo;
import org.thunderdog.challegram.data.TranslationsManager;
import org.thunderdog.challegram.emoji.EmojiFilter;
import org.thunderdog.challegram.loader.AvatarReceiver;
import org.thunderdog.challegram.mediaview.MediaViewController;
import org.thunderdog.challegram.mediaview.data.MediaStack;
import org.thunderdog.challegram.navigation.ActivityResultHandler;
import org.thunderdog.challegram.navigation.BackHeaderButton;
import org.thunderdog.challegram.navigation.ComplexHeaderView;
import org.thunderdog.challegram.navigation.ComplexRecyclerView;
import org.thunderdog.challegram.navigation.CounterHeaderView;
import org.thunderdog.challegram.navigation.HeaderButton;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.navigation.Menu;
import org.thunderdog.challegram.navigation.MoreDelegate;
import org.thunderdog.challegram.navigation.NavigationController;
import org.thunderdog.challegram.navigation.SettingsWrapBuilder;
import org.thunderdog.challegram.navigation.StopwatchHeaderButton;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.navigation.ViewPagerHeaderViewCompact;
import org.thunderdog.challegram.navigation.ViewPagerTopView;
import org.thunderdog.challegram.support.RippleSupport;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.telegram.ChatListener;
import org.thunderdog.challegram.telegram.MessageListener;
import org.thunderdog.challegram.telegram.NotificationSettingsListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibCache;
import org.thunderdog.challegram.telegram.TdlibContext;
import org.thunderdog.challegram.telegram.TdlibUi;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.ColorState;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Keyboard;
import org.thunderdog.challegram.tool.Paints;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.tool.Views;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.unsorted.Size;
import org.thunderdog.challegram.util.CharacterStyleFilter;
import org.thunderdog.challegram.util.DoneListener;
import org.thunderdog.challegram.util.LanguageDetector;
import org.thunderdog.challegram.util.OptionDelegate;
import org.thunderdog.challegram.util.SenderPickerDelegate;
import org.thunderdog.challegram.util.StringList;
import org.thunderdog.challegram.util.text.Text;
import org.thunderdog.challegram.util.text.TextColorSets;
import org.thunderdog.challegram.util.text.TextWrapper;
import org.thunderdog.challegram.v.CustomRecyclerView;
import org.thunderdog.challegram.widget.AvatarView;
import org.thunderdog.challegram.widget.BetterChatView;
import org.thunderdog.challegram.widget.CircleButton;
import org.thunderdog.challegram.widget.DoneButton;
import org.thunderdog.challegram.widget.EmptySmartView;
import org.thunderdog.challegram.widget.MaterialEditTextGroup;
import org.thunderdog.challegram.widget.ProgressComponentView;
import org.thunderdog.challegram.widget.ShadowView;
import org.thunderdog.challegram.widget.SliderWrapView;
import org.thunderdog.challegram.widget.ViewControllerPagerAdapter;
import org.thunderdog.challegram.widget.ViewPager;
import org.thunderdog.challegram.widget.rtl.RtlViewPager;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import kotlin.ranges.IntRange;
import me.vkryl.android.AnimatorUtils;
import me.vkryl.android.animator.FactorAnimator;
import me.vkryl.android.text.CodePointCountFilter;
import me.vkryl.android.widget.FrameLayoutFix;
import me.vkryl.core.ArrayUtils;
import me.vkryl.core.ColorUtils;
import me.vkryl.core.StringUtils;
import me.vkryl.core.collection.IntList;
import me.vkryl.core.lambda.CancellableRunnable;
import me.vkryl.core.lambda.FutureBool;
import me.vkryl.core.lambda.RunnableData;
import me.vkryl.core.lambda.RunnableLong;
import tgx.td.ChatId;
import tgx.td.Td;
import tgx.td.TdConstants;

public class ProfileController extends ViewController<ProfileController.Args> implements
  Menu,
  MoreDelegate,
  OptionDelegate,
  ViewControllerPagerAdapter.ControllerProvider,
  ViewPager.OnPageChangeListener,
  View.OnClickListener,
  MessageListener,
  ChatListener,
  NotificationSettingsListener,
  TdlibCache.UserDataChangeListener,
  TdlibCache.UserStatusChangeListener,
  TdlibCache.SecretChatDataChangeListener,
  TdlibCache.BasicGroupDataChangeListener,
  TdlibCache.SupergroupDataChangeListener,
  ComplexHeaderView.Callback,
  InviteLinkController.Callback,
  SenderPickerDelegate,
  ViewPagerTopView.OnItemClickListener,
  MediaCollectorDelegate,
  FactorAnimator.Target, ActivityResultHandler,
  DoneListener {
  // Constants

  @Retention(RetentionPolicy.SOURCE)
  @IntDef({
    Mode.USER,
    Mode.SECRET,
    Mode.GROUP,
    Mode.SUPERGROUP,
    Mode.CHANNEL,
    Mode.EDIT_GROUP,
    Mode.EDIT_SUPERGROUP,
    Mode.EDIT_CHANNEL,
    Mode.EDIT_BOT_USER
  })
  public @interface Mode {
    int
      USER = 0,
      SECRET = 1,
      GROUP = 2,
      SUPERGROUP = 3,
      CHANNEL = 4,
      EDIT_GROUP = 5,
      EDIT_SUPERGROUP = 6,
      EDIT_CHANNEL = 7,
      EDIT_BOT_USER = 8;
  }

  // Arguments

  public static class Args {
    public TdApi.Chat chat;
    public ThreadInfo threadInfo;
    public boolean isEdit;

    public Args (TdApi.Chat chat, ThreadInfo threadInfo, boolean isEdit) {
      this.chat = chat;
      this.threadInfo = threadInfo;
      this.isEdit = isEdit;
    }

    /** XGram: the profile of one forum topic (official Telegram's topic profile). */
    public int xgramTopicId;

    public Args xgramTopic (int forumTopicId) {
      this.xgramTopicId = forumTopicId;
      return this;
    }
  }

  @Override
  public boolean saveInstanceState (Bundle outState, String keyPrefix) {
    Args args = getArguments();
    if (args != null) {
      super.saveInstanceState(outState, keyPrefix);
      outState.putLong(keyPrefix + "chat_id", args.chat.id);
      if (args.threadInfo != null) {
        // TODO в ProfileController используется только messageThreadId, нет смысла сохранять весь ThreadInfo
        args.threadInfo.saveTo(outState, keyPrefix + "message_thread");
      }
      outState.putBoolean(keyPrefix + "is_edit", args.isEdit);
      outState.putInt(keyPrefix + "xgram_topic", args.xgramTopicId);
      return true;
    }
    return false;
  }

  @Override
  public boolean restoreInstanceState (Bundle in, String keyPrefix) {
    long chatId = in.getLong(keyPrefix + "chat_id");
    ThreadInfo threadInfo = ThreadInfo.restoreFrom(tdlib, in, keyPrefix);
    if (threadInfo == ThreadInfo.INVALID)
      return false;
    boolean isEdit = in.getBoolean(keyPrefix + "is_edit");
    TdApi.Chat chat = tdlib.chatSync(chatId);
    if (chat != null && !tdlib.hasPasscode(chat)) {
      if (isEdit) {
        switch (chat.type.getConstructor()) {
          case TdApi.ChatTypeBasicGroup.CONSTRUCTOR:
            if (tdlib.cache().basicGroupFull(ChatId.toBasicGroupId(chat.id)) == null)
              return false;
            break;
          case TdApi.ChatTypeSupergroup.CONSTRUCTOR:
            if (tdlib.cache().supergroupFull(ChatId.toSupergroupId(chat.id)) == null)
              return false;
            break;
          default:
            return false;
        }
      }
      super.restoreInstanceState(in, keyPrefix);
      setArguments(new Args(chat, threadInfo, isEdit).xgramTopic(in.getInt(keyPrefix + "xgram_topic", 0)));
      return true;
    }
    return false;
  }

  private @Mode int mode;

  private boolean isUserMode () {
    return mode == Mode.USER || mode == Mode.SECRET || mode == Mode.EDIT_BOT_USER;
  }

  public boolean isSameProfile (ProfileController controller) {
    return getChatId() == controller.getChatId() && mode == controller.mode;
  }

  private TdApi.Chat chat;
  private ThreadInfo messageThread;

  private TdApi.User user;
  private TdApi.SecretChat secretChat;
  private TdApi.UserFullInfo userFull;

  TdApi.BasicGroup group;
  TdApi.BasicGroupFullInfo groupFull;

  TdApi.Supergroup supergroup;
  TdApi.SupergroupFullInfo supergroupFull;

  private int inviteLinksCount = -1, inviteLinksRevokedCount = -1;

  @Override
  public void setArguments (Args args) {
    super.setArguments(args);

    this.chat = args.chat;
    this.messageThread = args.threadInfo;
    this.xgramTopicId = args.isEdit ? 0 : args.xgramTopicId;
    if (xgramTopicId != 0) {
      xgramLoadTopic();
    }
    switch (chat.type.getConstructor()) {
      case TdApi.ChatTypePrivate.CONSTRUCTOR: {
        this.user = tdlib.cache().userStrict(ChatId.toUserId(chat.id));
        this.mode = Mode.USER;
        break;
      }
      case TdApi.ChatTypeSecret.CONSTRUCTOR: {
        this.secretChat = tdlib.cache().secretChatStrict(ChatId.toSecretChatId(chat.id));
        this.user = tdlib.cache().userStrict(this.secretChat.userId);
        this.mode = Mode.SECRET;
        break;
      }
      case TdApi.ChatTypeBasicGroup.CONSTRUCTOR: {
        this.group = tdlib.cache().basicGroupStrict(ChatId.toBasicGroupId(chat.id));
        this.mode = Mode.GROUP;
        break;
      }
      case TdApi.ChatTypeSupergroup.CONSTRUCTOR: {
        this.supergroup = tdlib.cache().supergroupStrict(ChatId.toSupergroupId(chat.id));
        this.mode = supergroup.isChannel ? Mode.CHANNEL : Mode.SUPERGROUP;
        break;
      }
    }

    if (args.isEdit) {
      switch (mode) {
        case Mode.CHANNEL:
          mode = Mode.EDIT_CHANNEL;
          break;
        case Mode.GROUP:
          mode = Mode.EDIT_GROUP;
          break;
        case Mode.SUPERGROUP:
          mode = Mode.EDIT_SUPERGROUP;
          break;
        case Mode.USER:
          mode = Mode.EDIT_BOT_USER;
          break;
      }
      switch (mode) {
        case Mode.EDIT_CHANNEL:
        case Mode.EDIT_SUPERGROUP:
          supergroupFull = tdlib.cache().supergroupFull(supergroup.id);
          if (supergroupFull == null)
            throw new IllegalStateException("id:" + supergroup.id);
          break;
        case Mode.EDIT_GROUP:
          groupFull = tdlib.cache().basicGroupFull(group.id);
          if (groupFull == null)
            throw new IllegalStateException("id:" + group.id);
          break;
        case Mode.EDIT_BOT_USER:
          userFull = tdlib.cache().userFull(user.id);
          if (userFull == null)
            throw new IllegalStateException(Long.toString(user.id));
          break;
      }
    }
  }

  private void replaceWithSupergroup (long supergroupId) {
    if (isDestroyed())
      return;
    if (mode != Mode.EDIT_GROUP && mode != Mode.GROUP)
      return;
    if (isEditing()) {
      TdApi.SupergroupFullInfo supergroupFullInfo = tdlib.cache().supergroupFull(supergroupId);
      if (supergroupFullInfo == null) {
        tdlib.send(new TdApi.GetSupergroupFullInfo(supergroupId), (supergroupFull, error) -> {
          if (error == null) {
            tdlib.ui().post(() -> replaceWithSupergroup(supergroupId));
          }
        });
        return;
      }
    }
    TdApi.Chat chat = tdlib.chat(ChatId.fromSupergroupId(supergroupId));
    if (chat == null) {
      tdlib.send(new TdApi.CreateSupergroupChat(supergroupId, false), (supergroup, error) -> {
        if (error == null) {
          tdlib.ui().post(() -> replaceWithSupergroup(supergroupId));
        }
      });
      return;
    }
    unsubscribeFromUpdates();
    this.groupFull = null;
    this.group = null;
    setArguments(new Args(chat, messageThread, getArgumentsStrict().isEdit));
    subscribeToUpdates();
    buildCells();
    updateHeader(true);
  }

  // Controller

  private final AvatarPickerManager avatarPickerManager;

  public ProfileController (Context context, Tdlib tdlib) {
    super(context, tdlib);
    avatarPickerManager = new AvatarPickerManager(this);
  }

  @Override
  public int getId () {
    return R.id.controller_profile;
  }

  @Override
  protected int getMenuId () {
    switch (mode) {
      case Mode.SECRET:
        return R.id.menu_profile_secret;
      case Mode.USER:
        return TD.isBot(user) ? R.id.menu_profile_bot : user != null && (user.id == 0 || (user.type.getConstructor() != TdApi.UserTypeRegular.CONSTRUCTOR && user.type.getConstructor() != TdApi.UserTypeBot.CONSTRUCTOR)) ? 0 : R.id.menu_profile_private;
      default:
        return isEditing() ? R.id.menu_profile_manage : R.id.menu_profile;
    }
  }

  @Override
  public void fillMenuItems (int id, HeaderView header, LinearLayout menu) {
    if (id == R.id.menu_profile || id == R.id.menu_profile_private ||
      id == R.id.menu_profile_bot || id == R.id.menu_profile_secret ||
      id == R.id.menu_profile_manage) {
      LinearLayout realMenu = new LinearLayout(context());
      realMenu.setOrientation(LinearLayout.HORIZONTAL);
      realMenu.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Lang.rtl() ? Gravity.LEFT : Gravity.RIGHT));

      HeaderButton callButton = null;

      int buttonColorId = getHeaderIconColorId();

      if (mode == Mode.SECRET || mode == Mode.USER) {
        callButton = header.addButton(realMenu, R.id.menu_btn_call, R.drawable.baseline_phone_24, buttonColorId, this, Screen.dp(48f));
        callButton.setAlpha(userFull != null && (userFull.canBeCalled || userFull.hasPrivateCalls) ? 1f : 0f);
        if (xgramNeedActions()) {
          callButton.setVisibility(View.GONE); // XGram: Call is in the actions row
        }
      }

      if (mode == Mode.SECRET) {
        StopwatchHeaderButton headerButton = header.addStopwatchButton(realMenu, this);
        headerButton.forceValue(tdlib.ui().getTTLShort(chat.id), tdlib.canChangeMessageAutoDeleteTime(chat.id));
        if (!headerButton.getIsVisible()) {
          callButton.setTranslationX(Screen.dp(StopwatchHeaderButton.WIDTH));
        }
      }
      if (id == R.id.menu_profile || id == R.id.menu_profile_bot) {
        HeaderButton button = header.addButton(realMenu, R.id.menu_btn_manage, R.drawable.baseline_edit_24, buttonColorId, this, Screen.dp(49f));
        button.setVisibility((xgramTopicId != 0 ? xgramCanEditTopic() : canManageChat()) ? View.VISIBLE : View.GONE);
      }
      if (id == R.id.menu_profile) {
        HeaderButton button = header.addButton(realMenu, R.id.menu_btn_addContact, R.drawable.baseline_person_add_24, buttonColorId, this, Screen.dp(49f));
        button.setVisibility(xgramTopicId == 0 && canAddAnyKindOfMembers() ? View.VISIBLE : View.GONE);
      }
      HeaderButton moreButton = header.addMoreButton(realMenu, this, buttonColorId);
      if (id == R.id.menu_profile_manage) {
        moreButton.setVisibility(hasMoreItems() ? View.VISIBLE : View.INVISIBLE);
      }

      LinearLayout transformedMenu = new LinearLayout(context());
      transformedMenu.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Lang.rtl() ? Gravity.LEFT : Gravity.RIGHT));
      transformedMenu.setOrientation(LinearLayout.HORIZONTAL);
      transformedMenu.setAlpha(0f);
      transformedMenu.setTranslationY(HeaderView.getSize(false));
      if (Config.USE_SECRET_SEARCH || mode != Mode.SECRET) {
        HeaderButton button = header.addSearchButton(transformedMenu, this, ColorId.icon).setThemeColorId(ColorId.icon);
        List<SharedBaseController<?>> list = getControllers();
        button.setVisibility(!list.isEmpty() && list.get(0).canSearch() ? View.VISIBLE : View.INVISIBLE);
      }

      FrameLayoutFix wrap = new FrameLayoutFix(context());
      wrap.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
      wrap.addView(realMenu);
      wrap.addView(transformedMenu);

      menu.addView(wrap);

      if (getTransformFactor() != 0f) {
        applyHeaderMenuTransform(menu, getTransformFactor());
      }
    } else if (id == R.id.menu_clear) {
      header.addClearButton(menu, ColorId.textLight, getBackButtonResource());
    }
  }

  @Override
  public void onMenuItemPressed (int id, View view) {
    if (xgramTopicId != 0 && (id == R.id.menu_btn_more || id == R.id.menu_btn_manage)) {
      // XGram: the topic's own options, its editor.
      if (xgramTopic != null) {
        if (id == R.id.menu_btn_manage) {
          com.fahadali.xgram.topics.XgramForums.openTopicEditor(this, chat, xgramTopic);
        } else {
          com.fahadali.xgram.topics.XgramForums.showTopicOptions(this, chat, xgramTopic, true); // XGram: with Export chat for this topic
        }
      }
      return;
    }
    if (id == R.id.menu_btn_more) {
      showMore();
    } else if (id == R.id.menu_btn_addContact) {
      addMember(view);
    } else if (id == R.id.menu_btn_manage) {
      manageChat();
    } else if (id == R.id.menu_btn_call) {
      if (userFull != null) {
        tdlib.context().calls().makeCall(this, user.id, userFull);
      }
      /*case R.id.menu_btn_edit: {
        if (supergroupFull != null) {
          final EditChannelController channelController = new EditChannelController();
          channelController.setArguments(new EditChannelController.Arguments(chat, supergroup.id, supergroupFull, headerCell.getAvatar()));
          navigateTo(channelController);
        }
        break;
      }*/
    } else if (id == R.id.menu_btn_stopwatch) {
      tdlib.ui().showTTLPicker(context(), chat);
    } else if (id == R.id.menu_btn_search) {
      ViewController<?> c = findCurrentCachedController();
      if (c != null && ((SharedBaseController<?>) c).canSearch()) {
        openSearchMode();
      }
    } else if (id == R.id.menu_btn_clear) {
      clearSearchInput();
    }
  }

  @Override
  public final boolean shouldDisallowScreenshots () {
    return ChatId.isSecret(chat.id) || (chat.hasProtectedContent && !isEditing()) || super.shouldDisallowScreenshots();
  }

  @Override
  protected String getSearchStartQuery () {
    ViewController<?> c = findCurrentCachedController();
    if (c != null) {
      return ((SharedBaseController<?>) c).getCurrentQuery();
    }
    return null;
  }

  @Override
  protected void onSearchInputChanged (String query) {
    ViewController<?> c = findCurrentCachedController();
    if (c != null) {
      ((SharedBaseController<?>) c).search(query.trim());
    }
  }

  /*@Override
  protected void onEnterSearchMode () {
    super.onEnterSearchMode();
    // TODO disable scroll maybe?
  }

  @Override
  protected void onLeaveSearchMode () {
    super.onLeaveSearchMode();
  }*/

  private void showMore () {
    switch (mode) {
      case Mode.USER:
      case Mode.SECRET: {
        showPrivateMore();
        break;
      }
      case Mode.GROUP:
      case Mode.SUPERGROUP:
      case Mode.CHANNEL: {
        showCommonMore();
        break;
      }
      case Mode.EDIT_GROUP:
      case Mode.EDIT_CHANNEL:
      case Mode.EDIT_SUPERGROUP: {
        int count = 0;
        if (canClearHistory())
          count++;
        if (canDestroyChat())
          count++;
        final boolean xgramBulkUnban = com.fahadali.xgram.chats.XgramBulkUnban.canUse(tdlib, getChatId());
        if (xgramBulkUnban)
          count++;
        if (count > 0) {
          IntList ids = new IntList(count);
          StringList strings = new StringList(count);
          if (xgramBulkUnban) {
            ids.append(R.id.btn_xgramBulkUnban); // XGram: unban many at once
            strings.append(R.string.XgramUnbanMembers);
          }
          if (canClearHistory()) {
            ids.append(R.id.btn_clearChatHistory);
            strings.append(R.string.ClearHistory);
          }
          if (canDestroyChat()) {
            ids.append(R.id.btn_destroyChat);
            strings.append(isChannel() ? R.string.DestroyChannel : R.string.DestroyGroup);
          }
          showMore(ids.get(), strings.get(), 0);
        }
        break;
      }
    }
  }

  private void showPrivateMore () {
    if (user.id == 0 || (user.type.getConstructor() != TdApi.UserTypeRegular.CONSTRUCTOR && user.type.getConstructor() != TdApi.UserTypeBot.CONSTRUCTOR)) {
      return;
    }

    boolean isBot = user.type.getConstructor() == TdApi.UserTypeBot.CONSTRUCTOR;
    final long myUserId = tdlib.myUserId();

    if (!isBot && user.id == myUserId && user.id != 0) {
      // XGram: Saved Messages has no ⋮ of its own, so its export starts here (chat export, like Telegram Desktop)
      showMore(new int[]{R.id.more_btn_edit, R.id.btn_xgramExportChat}, new String[]{Lang.getString(R.string.EditName), Lang.getString(R.string.XgramExportChat)}, 0);
      return;
    }

    final long chatId = ChatId.fromUserId(user.id);
    IntList ids = new IntList(4);
    StringList strings = new StringList(4);

    if (isBot) {
      if (TD.canEditBot(user)) {
        ids.append(R.id.more_btn_edit);
        strings.append(R.string.EditBotName);
        /*if (userFull != null) {
          ids.append(R.id.more_btn_editDescription);
          strings.append(R.string.EditBotDescription);
        }*/
      }
      // XGram: channels take any bot (as an admin), so every bot can be added somewhere
      ids.append(R.id.more_btn_addToGroup);
      strings.append(R.string.XgramAddBotTitle);
    }

    if (xgramCanVideoCall()) {
      if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
        if (xgramHasActions && (Config.USE_SECRET_SEARCH || mode != Mode.SECRET)) {
          ids.append(R.id.btn_xgramProfileSearch); // XGram: Search left the actions row for Video
          strings.append(R.string.Search);
        }
      } else {
        ids.append(R.id.btn_xgramVideoCall); // XGram: a video call (the header keeps Telegram X's call button)
        strings.append(R.string.XgramVideoCall);
      }
    }

    if (mode == Mode.USER && user.id != myUserId && !TD.isBot(user)) {
      ids.append(R.id.btn_newSecretChat);
      strings.append(R.string.StartEncryptedChat);
    }

    if (isBot) {
      if (Td.hasUsername(user)) {
        ids.append(R.id.more_btn_share);
        strings.append(R.string.Share);
      }
    } else if (TD.hasPhoneNumber(user)) {
      ids.append(R.id.more_btn_share);
      strings.append(R.string.ShareContact);
    }

    //if (!isBot || !((TdApi.UserTypeBot) user.type).isInline) {
    boolean isFullyBlocked = tdlib.chatFullyBlocked(chatId);
    if (!user.isSupport || isFullyBlocked) {
      ids.append(R.id.more_btn_block);
      strings.append(isFullyBlocked ? isBot ? R.string.UnblockBot : R.string.Unblock : isBot ? R.string.BlockBot : R.string.BlockContact);
    }
    //}

    if (com.fahadali.xgram.chats.XgramFolderPicker.canOffer(tdlib, chat)) {
      ids.append(R.id.btn_xgramAddToFolder); // XGram
      strings.append(R.string.AddToFolder);
    }

    if (com.fahadali.xgram.chats.XgramAutoTranslate.canUse(tdlib, getChatId())) {
      ids.append(R.id.btn_xgramAutoTranslate); // XGram: auto-translate (AyuGram)
      strings.append(com.fahadali.xgram.chats.XgramAutoTranslate.isEnabled(tdlib, getChatId()) ? R.string.XgramStopTranslating : R.string.XgramTranslateChat);
    }

    if (mode == Mode.USER && chat != null && !TD.isBot(user) && !tdlib.isSelfChat(chat)) {
      ids.append(R.id.btn_xgramChatTheme); // XGram: a theme for this chat, for both of you (Telegram chat themes)
      strings.append(R.string.XgramChatTheme);
      ids.append(R.id.btn_xgramChatWallpaper); // XGram: a wallpaper for this chat (for both of you with Premium)
      strings.append(R.string.XgramChatWallpaper);
      if (chat.background != null) {
        ids.append(R.id.btn_xgramChatWallpaperReset);
        strings.append(R.string.XgramChatWallpaperReset);
      }
      if (userFull != null && userFull.birthdate == null && user != null && user.type.getConstructor() == TdApi.UserTypeRegular.CONSTRUCTOR) {
        ids.append(R.id.btn_xgramSuggestBirthday); // XGram: suggest a birthday (Telegram), when they show none
        strings.append(R.string.XgramBirthdaySuggest);
      }
    }

    if (mode == Mode.USER) {
      final int sharingItem = com.fahadali.xgram.chats.XgramProtectedChat.menuItem(tdlib, chat); // XGram: Disable sharing (Premium) or Enable sharing
      if (sharingItem != 0) {
        ids.append(sharingItem);
        strings.append(com.fahadali.xgram.chats.XgramProtectedChat.menuTitle(sharingItem));
      }
    }

    if (tdlib.canSetPasscode(chat)) {
      ids.append(R.id.btn_setPasscode);
      strings.append(R.string.PasscodeTitle);
    }

    if (!tdlib.chatFullyBlocked(chatId)) {
      ids.append(R.id.more_btn_privacy);
      strings.append(R.string.EditPrivacy);
    }

    if (TD.isContact(user)) {
      ids.append(R.id.more_btn_edit);
      strings.append(R.string.RenameContact);
      ids.append(R.id.more_btn_delete);
      strings.append(R.string.DeleteContact);
    } else if (TD.canAddContact(user)) {
      ids.append(R.id.more_btn_addToContacts);
      strings.append(R.string.AddContact);
    }

    if (mode == Mode.SECRET) {
      ids.append(R.id.more_btn_cloudChat);
      strings.append(R.string.OpenCloudChat);
    }

    if (mode == Mode.USER && com.fahadali.xgram.export.XgramExport.canOffer(tdlib, chat)) {
      ids.append(R.id.btn_xgramExportChat); // XGram: chat export, like Telegram Desktop (not for secret chats)
      strings.append(R.string.XgramExportChat);
    }

    if (user != null && com.fahadali.xgram.chats.XgramHomeShortcut.isSupported(context)) {
      ids.append(R.id.btn_xgramAddToHomeScreen); // XGram: a launcher shortcut to this chat (Telegram's)
      strings.append(R.string.XgramHomeScreen);
    }

    showMore(ids.get(), strings.get(), 0);
  }

  private void showCommonMore () {
    IntList ids = new IntList(4);
    StringList strings = new StringList(4);

    if (canAddAnyKindOfMembers()) {
      ids.append(R.id.more_btn_addMember);
      strings.append(Lang.getString(R.string.AddMember));
    }
    if (mode == Mode.CHANNEL || mode == Mode.SUPERGROUP) {
      if (Td.hasUsername(supergroup)) {
        ids.append(R.id.more_btn_share);
        strings.append(R.string.Share);
      }
    }

    if (!tdlib.isDirectMessagesChat(getChatId()) && (mode == Mode.SUPERGROUP || mode == Mode.GROUP)) {
      if (!canManageChat()) {
        ids.append(R.id.more_btn_viewAdmins);
        strings.append(R.string.ViewAdmins);
      }
      if (!tdlib.chatFullyBlocked(getChatId())) {
        ids.append(R.id.more_btn_privacy);
        strings.append(R.string.EditPrivacy);
      }
    }

    if (supergroupFull != null && supergroupFull.canGetStatistics) {
      ids.append(R.id.more_btn_viewStats);
      strings.append(R.string.Stats);
    }
    if (supergroupFull != null && (supergroupFull.canGetRevenueStatistics || supergroupFull.canGetStarRevenueStatistics)) {
      ids.append(R.id.btn_xgramRevenue); // XGram: the channel's earnings (Stars and TON) and withdrawals
      strings.append(R.string.XgramRevenue);
    }

    if (supergroupFull != null && (mode == Mode.CHANNEL || mode == Mode.SUPERGROUP)) {
      ids.append(R.id.btn_xgramBoost); // XGram: boost the channel or group, like official Telegram
      strings.append(R.string.XgramBoost);
    }
    if (com.fahadali.xgram.chats.XgramStories.hasStories(tdlib, getChatId())) {
      ids.append(R.id.btn_xgramStories); // XGram: the chat's active stories, like official Telegram
      strings.append(R.string.XgramStories);
      if (tdlib.hasPremium() && !tdlib.isSelfChat(getChatId())) { // XGram: story stealth mode, only with Premium
        ids.append(R.id.btn_xgramStoriesStealth);
        strings.append(R.string.XgramStoriesStealth);
      }
    }
    if (mode == Mode.USER || mode == Mode.SECRET || mode == Mode.CHANNEL) { // XGram: gifts, like official Telegram
      if (!tdlib.isSelfChat(getChatId())) {
        ids.append(R.id.btn_xgramSendGift);
        strings.append(R.string.XgramGiftsSend);
      }
      ids.append(R.id.btn_xgramShowGifts);
      strings.append(R.string.XgramGiftsShow);
    }

    if (com.fahadali.xgram.chats.XgramFolderPicker.canOffer(tdlib, chat)) {
      ids.append(R.id.btn_xgramAddToFolder); // XGram
      strings.append(R.string.AddToFolder);
    }

    if (com.fahadali.xgram.chats.XgramAutoTranslate.canUse(tdlib, getChatId())) {
      ids.append(R.id.btn_xgramAutoTranslate); // XGram: auto-translate (AyuGram)
      strings.append(com.fahadali.xgram.chats.XgramAutoTranslate.isEnabled(tdlib, getChatId()) ? R.string.XgramStopTranslating : R.string.XgramTranslateChat);
    }

    if (com.fahadali.xgram.export.XgramExport.canOffer(tdlib, chat)) {
      ids.append(R.id.btn_xgramExportChat); // XGram: chat export, like Telegram Desktop
      strings.append(R.string.XgramExportChat);
    }

    if (com.fahadali.xgram.chats.XgramHomeShortcut.isSupported(context)) {
      ids.append(R.id.btn_xgramAddToHomeScreen); // XGram: a launcher shortcut to this group or channel (Telegram's)
      strings.append(R.string.XgramHomeScreen);
    }

    tdlib.ui().addDeleteChatOptions(getChatId(), ids, strings, false, true);

    if (ids.size() > 0) {
      showMore(ids.get(), strings.get(), 0);
    }
  }

  private void openPrivacyExceptions () {
    PrivacyExceptionController c = new PrivacyExceptionController(context, tdlib);
    c.setArguments(new PrivacyExceptionController.Args(getChatId()));
    navigateTo(c);
  }

  @Override
  public void onMoreItemPressed (int id) {
    if (id == R.id.btn_xgramBulkUnban) {
      com.fahadali.xgram.chats.XgramBulkUnban.show(this, getChatId()); // XGram
      return;
    }
    if (id == R.id.btn_xgramExportChat) {
      // XGram: chat export; your own profile stands for Saved Messages, a topic's profile offers that topic alone
      final long exportChatId = user != null && user.id == tdlib.myUserId() ? tdlib.selfChatId() : getChatId();
      if (exportChatId != 0) {
        com.fahadali.xgram.export.XgramExport.prompt(this, exportChatId, xgramTopicId != 0 ? new TdApi.MessageTopicForum(xgramTopicId) : null);
      }
      return;
    }
    if (id == R.id.btn_xgramAddToHomeScreen) {
      // XGram: a launcher shortcut to this chat (a user's private chat is made first when there is none)
      if (user != null && mode == Mode.USER) {
        com.fahadali.xgram.chats.XgramHomeShortcut.addUser(tdlib, user.id);
      } else if (getChatId() != 0) {
        com.fahadali.xgram.chats.XgramHomeShortcut.add(tdlib, getChatId());
      }
      return;
    }
    if (id == R.id.btn_xgramVideoCall) {
      if (user != null && userFull != null) {
        tdlib.context().calls().makeVideoCall(this, user.id, userFull, true); // XGram
      }
      return;
    }
    if (id == R.id.btn_xgramProfileSearch && chat != null) {
      xgramSearchChat(); // XGram: Search, in More while the actions row shows Video
      return;
    }
    if (id == R.id.btn_xgramAddToFolder && chat != null) {
      com.fahadali.xgram.chats.XgramFolderPicker.show(this, chat.id); // XGram
      return;
    }
    if (id == R.id.btn_xgramAutoTranslate) {
      // XGram: the chat, if open below, starts or stops translating at once
      long chatId = getChatId();
      boolean enabled = !com.fahadali.xgram.chats.XgramAutoTranslate.isEnabled(tdlib, chatId);
      com.fahadali.xgram.chats.XgramAutoTranslate.setEnabled(tdlib, chatId, enabled);
      UI.showToast(enabled ? Lang.getString(R.string.XgramTranslateChatOn, com.fahadali.xgram.chats.XgramAutoTranslate.languageName(com.fahadali.xgram.chats.XgramAutoTranslate.targetLanguage())) : Lang.getString(R.string.XgramTranslateChatOff), Toast.LENGTH_SHORT);
      return;
    }
    if (id == R.id.btn_xgramSuggestBirthday && user != null) {
      final long userId = user.id;
      com.fahadali.xgram.compose.XgramR5ChatPickers.showBirthdaySuggest(context, tdlib.cache().userFirstName(userId), (day, month, year, result) ->
        tdlib.send(new TdApi.SuggestUserBirthdate(userId, new TdApi.Birthdate(day, month, year)), (ok, error) -> UI.post(() -> {
          if (error != null) {
            result.done(TD.toErrorString(error));
          } else {
            result.done(null);
            UI.showToast(R.string.XgramBirthdaySuggestSent, Toast.LENGTH_SHORT);
          }
        }))
      );
      return;
    }
    if (id == R.id.btn_xgramChatTheme && chat != null) {
      com.fahadali.xgram.chats.XgramChatTheme.showPicker(this, chat.id); // XGram: Telegram chat themes
      return;
    }
    if (id == R.id.btn_xgramChatWallpaper && chat != null) {
      // XGram: the wallpaper screen, for this chat
      final MessagesController.Arguments args = new MessagesController.Arguments(MessagesController.PREVIEW_MODE_WALLPAPER, null, null);
      args.xgramWallpaperChatId = chat.id;
      final MessagesController c = new MessagesController(context, tdlib);
      c.setArguments(args);
      navigateTo(c);
      return;
    }
    if (id == R.id.btn_xgramChatWallpaperReset && chat != null) {
      final long chatId = chat.id;
      showConfirm(Lang.getString(R.string.XgramChatWallpaperResetInfo), Lang.getString(R.string.XgramChatWallpaperReset), () ->
        tdlib.send(new TdApi.DeleteChatBackground(chatId, false), (ok, error) -> {
          if (error != null) {
            UI.post(() -> UI.showToast(R.string.XgramChatWallpaperFailed, Toast.LENGTH_LONG));
          }
        })
      );
      return;
    }
    if ((id == R.id.btn_xgramDisableSharing || id == R.id.btn_xgramEnableSharing) && chat != null) {
      com.fahadali.xgram.chats.XgramProtectedChat.toggle(this, chat.id, id); // XGram: sharing in a private chat
      return;
    }
    if (tdlib.ui().processLeaveButton(this, null, getChatId(), id, null)) {
      return;
    }
    switch (mode) {
      case Mode.EDIT_CHANNEL:
      case Mode.EDIT_SUPERGROUP:
      case Mode.EDIT_GROUP: {
        if (id == R.id.btn_destroyChat) {
          destroyChat();
        } else if (id == R.id.btn_inviteLink) {
          openInviteLink();
        }
        break;
      }
      case Mode.USER:
      case Mode.SECRET: {
        if (userFull != null && !tdlib.ui().handleProfileMore(this, id, user, userFull)) {
          if (id == R.id.more_btn_cloudChat) {
            tdlib.ui().openPrivateChat(this, user.id, null);
          } else if (id == R.id.more_btn_editDescription && TD.canEditBot(user)) {
            editDescription(true);
          } else if (id == R.id.btn_newSecretChat) {
            tdlib.ui().startSecretChat(this, user.id, true, null);
          } else if (id == R.id.more_btn_privacy) {
            openPrivacyExceptions();
          } else if (id == R.id.more_btn_block) {
            final boolean needBlock = !tdlib.chatFullyBlocked(chat.id);
            final boolean isBot = tdlib.isBotChat(chat.id);
            if (needBlock) {
              xgramShowConfirm(Lang.getStringBold(isBot ? R.string.BlockBotConfirm : R.string.BlockUserConfirm, tdlib.chatTitle(chat.id)), Lang.getString(R.string.XgramConfirmBlockUser, tdlib.chatTitle(chat.id)), null, new int[] {R.id.btn_blockSender, R.id.btn_cancel}, new String[] {Lang.getString(isBot ? R.string.BlockBot : R.string.BlockContact), Lang.getString(R.string.Cancel)}, new int[] {OptionColor.RED, OptionColor.NORMAL}, new int[] {R.drawable.baseline_block_24, R.drawable.baseline_cancel_24}, (itemView, id1) -> {
                if (!isDestroyed() && id1 == R.id.btn_blockSender) {
                  tdlib.blockSender(tdlib.sender(chat.id), new TdApi.BlockListMain(), result -> {
                    if (TD.isOk(result)) {
                      UI.showToast(Lang.getStringBold(isBot ? R.string.BlockedBot : R.string.BlockedUser, tdlib.chatTitle(chat.id)), Toast.LENGTH_SHORT);
                    } else {
                      tdlib.okHandler().onResult(result);
                    }
                  });
                }
                return true;
              });
            } else {
              tdlib.unblockSender(tdlib.sender(chat.id), result -> {
                if (TD.isOk(result)) {
                  UI.showToast(Lang.getStringBold(isBot ? R.string.UnblockedBot : R.string.UnblockedUser, tdlib.chatTitle(chat.id)), Toast.LENGTH_SHORT);
                } else {
                  tdlib.okHandler().onResult(result);
                }
              });
            }
          } else if (id == R.id.more_btn_delete) {
            tdlib.ui().deleteContact(this, user.id);
          }
        }
        break;
      }
      case Mode.SUPERGROUP:
      case Mode.CHANNEL:
      case Mode.GROUP: {
        if (id == R.id.more_btn_addMember) {
          addMember(null);
        } else if (id == R.id.btn_recentActions) {
          openRecentActions();
        } else if (id == R.id.btn_enabledReactions) {
          openEnabledReactions();
        } else if (id == R.id.more_btn_privacy) {
          openPrivacyExceptions();
        } else if (id == R.id.more_btn_share) {
          share(true);
          return;
        } else if (id == R.id.more_btn_viewAdmins) {
          manageChat();
        } else if (id == R.id.btn_xgramStories) {
          com.fahadali.xgram.chats.XgramStories.open(this, getChatId());
        } else if (id == R.id.btn_xgramStoriesStealth) {
          com.fahadali.xgram.chats.XgramStories.openStealth(this, getChatId()); // XGram: stealth on, then the stories
        } else if (id == R.id.btn_xgramSendGift || id == R.id.btn_xgramShowGifts) {
          final long giftChatId = getChatId();
          final long giftUserId = tdlib.chatUserId(giftChatId);
          final TdApi.MessageSender owner = giftUserId != 0 ? new TdApi.MessageSenderUser(giftUserId) : new TdApi.MessageSenderChat(giftChatId);
          final String ownerName = tdlib.chatTitle(giftChatId);
          if (id == R.id.btn_xgramSendGift) {
            com.fahadali.xgram.chats.XgramGifts.send(this, owner, ownerName);
          } else {
            com.fahadali.xgram.chats.XgramGifts.showReceived(this, owner, ownerName);
          }
        } else if (id == R.id.btn_xgramBoost) {
          com.fahadali.xgram.chats.XgramBoosts.open(this, getChatId());
        } else if (id == R.id.btn_xgramRevenue) {
          navigateTo(com.fahadali.xgram.compose.XgramComposeController.create(context, tdlib, com.fahadali.xgram.compose.XgramPage.CHANNEL_REVENUE, 0, Long.toString(getChatId())));
        } else if (id == R.id.more_btn_viewStats) {
          openStats();
        } else if (id == R.id.more_btn_editDescription) {
          editDescription(false);
          return;
        } else if (id == R.id.more_btn_join) {
          joinChannel();
          return;
        }
        break;
      }
    }
  }

  private String getProfileUsername () {
    return tdlib.chatUsername(chat.id);
  }

  private long getPeerId () {
    if (secretChat != null) {
      return secretChat.id;
    } else if (group != null) {
      return group.id;
    } else if (supergroup != null) {
      return supergroup.id;
    } else if (user != null) {
      return user.id;
    } else {
      return 0;
    }
  }

  private int getPeerTypeStringResourceId () {
    if (secretChat != null) {
      return R.string.SecretChatId;
    } else if (group != null) {
      return R.string.BasicGroupId;
    } else if (supergroup != null) {
      if (isChannel()) {
        return R.string.ChannelId;
      } else {
        return R.string.SuperGroupId;
      }
    } else if (user != null) {
      if (user.type.getConstructor() == TdApi.UserTypeBot.CONSTRUCTOR) {
        return R.string.BotId;
      } else {
        return R.string.UserId;
      }
    } else {
      return R.string.PeerId;
    }
  }

  @Override
  public boolean onOptionItemPressed (View optionItemView, int id) {
    if (id == R.id.btn_copyText) {
      copyDescription();
    } else if (id == R.id.btn_editUsername) {
      editUsername();
    } else if (id == R.id.btn_manageInviteLinks) {
      openInviteLink();
    } else if (id == R.id.btn_manageJoinRequests) {
      openInviteRequestsManage();
    } else if (id == R.id.btn_copyUsername) {
      String username = getProfileUsername();
      if (!StringUtils.isEmpty(username)) {
        UI.copyText("@" + username, R.string.CopiedUsername);
      }
    } else if (id == R.id.btn_peer_id_copy) {
      UI.copyText(Long.toString(getPeerId()), R.string.CopiedPeerId);
    } else if (id == R.id.btn_copyLink) {
      String username = getProfileUsername();
      if (!StringUtils.isEmpty(username)) {
        UI.copyText(tdlib.tMeUrl(username), R.string.CopiedLink);
      }
    } else if (id == R.id.btn_xgramUsernameQr) {
      String username = getProfileUsername();
      if (!StringUtils.isEmpty(username)) {
        com.fahadali.xgram.chats.XgramQrSheet.show(this, "@" + username, tdlib.tMeUrl(username));
      }
    } else if (id == R.id.btn_share) {
      if (!share(false)) {
        tdlib.ui().handleProfileOption(this, id, user);
      }
    } else {
      tdlib.ui().handleProfileOption(this, id, user);
    }
    return true;
  }

  private boolean canEditDescription () {
    switch (mode) {
      case Mode.SUPERGROUP:
      case Mode.CHANNEL:
      case Mode.GROUP:
        return canChangeInfo();
      case Mode.USER:
        return TD.canEditBot(user);
    }
    return false;
  }

  private boolean canChangeInfo () {
    return (supergroupFull != null && tdlib.canChangeInfo(chat)) || (groupFull != null && tdlib.canChangeInfo(chat));
  }

  private void editDescription (boolean needFull) {
    EditBioController c = new EditBioController(context, tdlib);
    String currentBio;
    if (needFull && TD.canEditBot(user)) {
      currentBio = userFull.botInfo.description;
    } else {
      currentBio = getDescriptionValue();
    }
    c.setArguments(new EditBioController.Arguments(currentBio, chat.id)
      .setBioChangeListener(this)
      .setChangeFullDescription(needFull));
    navigateTo(c);
  }

  public void updateDescription (long chatId, String newDescription) {
    if (getChatId() == chatId) {
      if (supergroupFull != null)
        supergroupFull.description = newDescription;
      if (groupFull != null)
        groupFull.description = newDescription;
      checkDescription();
    }
  }

  private void copyDescription () {
    if (aboutWrapper != null) {
      UI.copyText(aboutWrapper.getText(), R.string.CopiedText);
    }
  }

  @Override
  public void onPrepareToShow () {
    super.onPrepareToShow();
    if (mode == Mode.SECRET) {
      tdlib.ui().updateTTLButton(R.id.menu_secretChat, headerView, chat, true);
    }
    if (headerView != null) {
      headerView.updateButtonsTransform(getMenuId(), this, getTransformFactor());
    }
  }

  @Override
  public void onActivityResume () {
    super.onActivityResume();
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && baseAdapter != null) {
      makeChannelChecks();
    }
  }

  private void makeChannelChecks () {
    baseAdapter.updateValuedSettingById(R.id.btn_notifications);
  }

  private FrameLayoutFix contentView;

  private @Nullable
  ComplexHeaderView headerCell;
  private CustomRecyclerView baseRecyclerView;
  private SettingsAdapter baseAdapter;

  private RtlViewPager pager;
  private ViewControllerPagerAdapter pagerAdapter;

  @Override
  public boolean supportsBottomInset () {
    return true;
  }

  @Override
  protected void onBottomInsetChanged (int extraBottomInset, int extraBottomInsetWithoutIme, boolean isImeInset) {
    super.onBottomInsetChanged(extraBottomInset, extraBottomInsetWithoutIme, isImeInset);
    iterateControllers(c ->
      c.setBottomInset(extraBottomInset, extraBottomInsetWithoutIme)
    );
  }

  @Override
  protected int getBackButton () {
    return BackHeaderButton.TYPE_BACK;
  }

  @Override
  public void xgramOnBarTabChanged () {
    // XGram M3E: the own profile as a tab screen of the floating navigation toolbar: the back arrow came or went
    if (headerCell != null) {
      headerCell.setInnerMargins(Screen.dp(xgramIsBarTab() ? 16f : 56f), calculateMenuWidth());
    }
  }

  @Override
  protected int getFloatingButtonId () {
    if (xgramNeedActions()) {
      return 0; // XGram: Message is in the actions row
    }
    return isEditing() ? 0 : R.drawable.baseline_chat_bubble_24;
  }

  @Override
  protected void onFloatingButtonPressed () {
    if (mode == Mode.CHANNEL && FeatureToggles.CHANNEL_PROFILE_FLOATING_BUTTON_OPENS_DISCUSSION_GROUP) {
      if (supergroup != null && supergroup.isChannel && supergroup.hasLinkedChat) {
        long linkedChatId = supergroupFull != null ? supergroupFull.linkedChatId : 0;
        if (linkedChatId != 0) {
          tdlib.ui().openLinkedChat(this, supergroup.id, false, new TdlibUi.ChatOpenParameters().keepStack().removeDuplicates());
          return;
        }
      }
    }
    ViewController<?> c = previousStackItem();
    if (c instanceof MessagesController && c.getChatId() == chat.id) {
      navigateBack();
    } else {
      tdlib.ui().openChat(this, chat, null);
    }
  }

  @Override
  public View getCustomHeaderCell () {
    return headerCell;
  }

  @Override
  protected boolean useHeaderTranslation () {
    return !shareCustomHeaderView();
  }

  @Override
  protected int getHeaderHeight () {
    if (isEditing()) {
      return super.getHeaderHeight();
    } else {
      return (int) (Size.getHeaderPortraitSize() + Size.getHeaderSizeDifference(true) * ((ComplexRecyclerView) baseRecyclerView).getScrollFactor());
    }
  }

  @Override
  protected int getMaximumHeaderHeight () {
    return isEditing() ? super.getMaximumHeaderHeight() : Size.getHeaderBigPortraitSize(true);
  }

  @Override
  protected int getHeaderTextColorId () {
    if (isExpanded) {
      return ColorId.text;//Theme.textAccentColor();
    } else {
      return super.getHeaderTextColorId();
    }
  }

  public class ContentDecoration extends RecyclerView.ItemDecoration {
    private final SharedBaseController<?> baseController;

    public ContentDecoration (SharedBaseController<?> controller) {
      this.baseController = controller;
    }

    @Override
    public void getItemOffsets (@NonNull Rect outRect, @NonNull View view, RecyclerView parent, @NonNull RecyclerView.State state) {
      RecyclerView.ViewHolder holder = parent.getChildViewHolder(view);
      if (holder != null) {
        final int position = holder.getBindingAdapterPosition();
        final int itemCount = parent.getAdapter().getItemCount();

        int top = 0;
        int bottom = 0;

        boolean isUnknown = position == -1; // || holder.getItemViewType() == SettingItem.TYPE_SMART_EMPTY || holder.getItemViewType() == SettingItem.TYPE_PROGRESS;

        if (position == 0 || isUnknown) { // Full top height
          top = contentTop();
        }

        if (needTabs() && (position == itemCount - 1 || isUnknown) && !(view instanceof ProgressComponentView || view instanceof EmptySmartView)) {
          final int itemsHeight = isUnknown ? view.getMeasuredHeight() : baseController.calculateItemsHeight() - SettingHolder.measureHeightForType(ListItem.TYPE_HEADER);
          final int parentHeight = parent.getMeasuredHeight() - getShadowBottomHeight();
          bottom = Math.max(0, parentHeight - itemsHeight - getHiddenContentHeight() - getPagerTopViewHeight());
        }

        outRect.set(0, top, 0, bottom);
      } else {
        outRect.set(0, contentTop(), 0, 0);
      }
    }
  }

  // base recycler view decorator
  public class BaseItemsDecoration extends RecyclerView.ItemDecoration {
    @Override
    public void getItemOffsets (@NonNull Rect outRect, @NonNull View view, RecyclerView parent, @NonNull RecyclerView.State state) {
      RecyclerView.ViewHolder holder = parent.getChildViewHolder(view);
      if (holder != null && holder.getBindingAdapterPosition() == baseAdapter.getItems().size() - 1) {

        final int parentHeight = parent.getMeasuredHeight();
        final int originalBottom = parentHeight - getPagerTopViewHeight() - getShadowBottomHeight();

        final int itemsHeight = getContentItemsHeight();

        if (!needTabs()) {
          outRect.bottom = itemsHeight - getPagerTopViewHeight();
        } else {
          int bottom = Math.max(0, (parent.getMeasuredHeight() + getPagerTopViewHeight()) - itemsHeight);
          if (bottom > 0) {
            int remainingShit = Math.max(0, parentHeight - (itemsHeight + bottom));
            outRect.bottom = originalBottom - remainingShit;
          } else {
            outRect.bottom = originalBottom;
          }
        }
      } else {
        outRect.setEmpty();
      }
    }
  }

  public ContentDecoration newContentDecoration (SharedBaseController<?> controller) {
    return new ContentDecoration(controller);
  }

  private ViewPagerHeaderViewCompact topCellView;
  private FrameLayoutFix topWrap;
  private LickView lickView;
  private ShadowView lickShadow;

  private static class LickView extends View {
    public LickView (Context context) {
      super(context);
    }

    private float factor;

    public void setFactor (float factor) {
      if (this.factor != factor) {
        this.factor = factor;
        invalidate();
      }
    }

    @Override
    protected void onDraw (Canvas c) {
      if (factor != 0f) {
        int height = getMeasuredHeight();
        c.drawRect(0, height - (float) height * factor, getMeasuredWidth(), height, Paints.fillingPaint(com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? com.fahadali.xgram.appearance.XgramExpressive.color(com.fahadali.xgram.appearance.XgramExpressive.SURFACE_CONTAINER) : Theme.fillingColor()));
      }
    }
  }

  private float actualTopWrapY, currentTopWrapY;

  private boolean isExpanded;

  private void setExpanded (boolean isExpanded) {
    if (this.isExpanded != isExpanded && needTabs()) {
      this.isExpanded = isExpanded;
      animateExpandFactor(isExpanded ? 1f : 0f);
      if (!isExpanded && inSearchMode()) {
        closeSearchMode(null);
      }
    }
  }

  private float expandFactor;
  private FactorAnimator expandAnimator;

  private void animateExpandFactor (float factor) {
    if (expandAnimator == null) {
      expandAnimator = new FactorAnimator(0, this, AnimatorUtils.DECELERATE_INTERPOLATOR, 218l, expandFactor);
    }
    com.fahadali.xgram.appearance.XgramAppMotion.use(expandAnimator, com.fahadali.xgram.appearance.XgramExpressive.STD_SPATIAL_DEFAULT, true); // XGram: the tabs dock on a spring (nothing with Expressive design off)
    expandAnimator.animateTo(factor);
  }

  private boolean needMediaSubtitle;

  private void setNeedMediaSubtitle (boolean needMediaSubtitle) {
    if (this.needMediaSubtitle != needMediaSubtitle) {
      this.needMediaSubtitle = needMediaSubtitle;
      if (headerCell != null) {
        headerCell.setSubtitle(makeSubtitle(false));
        headerCell.setExpandedSubtitle(makeSubtitle(true));
      }
    }
  }

  private boolean forgetProfileMargin;

  private void setForgetProfileMargin (boolean forgetProfileMargin) {
    if (this.forgetProfileMargin != forgetProfileMargin) {
      this.forgetProfileMargin = forgetProfileMargin;
      updateHeaderMargin();
    }
  }

  private void updateHeaderMargin () {
    if (headerCell != null) {
      headerCell.setIgnoreMute(forgetProfileMargin);
      if (forgetProfileMargin) {
        ViewController<?> c = findCurrentCachedController();
        headerCell.setInnerRightMargin(c instanceof SharedBaseController && ((SharedBaseController<?>) c).canSearch() ? Screen.dp(49f) : 0);
      } else {
        headerCell.setInnerRightMargin(calculateMenuWidth());
      }
    }
  }

  private void setExpandFactor (float factor) {
    this.expandFactor = factor;

    float toY = -getTopViewTopPadding();
    float fromY = actualTopWrapY;

    float y = Math.min(actualTopWrapY, fromY + (toY - fromY) * factor);
    float headerHeight = HeaderView.getSize(true);

    lickView.setFactor(factor);
    lickShadow.setTranslationY(y - (headerHeight * expandFactor));

    float headerSize = HeaderView.getSize(true);
    float top = lickShadow.getTranslationY() + headerSize + getTopViewTopPadding();
    setTransformFactor(top > headerSize ? 0f : 1f - (top / headerSize));

    setForgetProfileMargin(top < (HeaderView.getTopOffset() + HeaderView.getSize(false) / 2f - Screen.dp(8f)));
    setNeedMediaSubtitle(top < HeaderView.getSize(true) - Screen.dp(16f));

    currentTopWrapY = y;
    setTopTranslationY(y);
  }

  @Override
  protected void applySearchTransformFactor (float factor, boolean isOpening) {
    super.applySearchTransformFactor(factor, isOpening);
    topCellView.getTopView().setDisabledFactor(factor);
    checkPagerAbilities();
    setBaseScrollDisabled(factor != 0f);
  }

  private boolean baseScrollDisabled;

  private void setBaseScrollDisabled (boolean disabled) {
    if (this.baseScrollDisabled != disabled) {
      this.baseScrollDisabled = disabled;
      // TODO maybe
    }
  }

  @Override
  protected int getHeaderIconColorId () {
    if (xgramTopicId != 0) {
      return isTransformed() && isExpanded ? ColorId.icon : ColorId.headerIcon; // XGram: a topic icon never expands
    }
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return isTransformed() && isExpanded ? ColorId.icon : ColorId.headerIcon; // XGram: the header stays a surface
    }
    return isTransformed() && isExpanded ? ColorId.icon : headerCell != null && !headerCell.isCollapsed() ? ColorId.white : ColorId.headerIcon;
  }

  /*@Override
  protected int getHeaderTextColor () {
    return isTransformed() ? Theme.textAccentColor() : super.getHeaderTextColor();
  }

  @Override
  protected boolean allowTransformedHeaderSharing () {
    return false;
  }*/

  @Override
  protected int getHeaderColorId () {
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      return super.getHeaderColorId(); // XGram: the app bar keeps the page layer above the media container
    }
    return isTransformed() ? ColorId.filling : super.getHeaderColorId();
  }

  @Override
  protected int getSearchMenuId () {
    return R.id.menu_clear;
  }

  @Override
  protected boolean useGraySearchHeader () {
    return true;
  }

  @Override
  protected void drawTransform (Canvas c, float transformFactor, int width, int bottom) {
    float height = HeaderView.getSize(true);
    c.drawRect(0, height - height * transformFactor, width, bottom, Paints.fillingPaint(com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? Theme.headerColor() : Theme.fillingColor()));
  }

  @Override
  protected void applyTransformChanges () {
    if (headerView != null) {
      headerView.getFilling().setColor(com.fahadali.xgram.appearance.XgramExpressive.isEnabled() ? Theme.headerColor() : Theme.fillingColor());
    }
  }

  @Override
  protected void clearTransformChanges () {
    if (headerView != null) {
      headerView.getFilling().setColor(Theme.headerColor());
    }
  }

  @Override
  protected boolean useDropShadow () {
    return !isTransformed();
  }

  @Override
  protected boolean useDropPlayer () {
    return !isEditing();
  }

  // private static final ColorChanger changer = new ColorChanger(0xffffffff, 0xff7d858f);


  @Override
  public void onThemeColorsChanged (boolean areTemp, ColorState state) {
    super.onThemeColorsChanged(areTemp, state);
    if (headerCell != null) {
      headerCell.setTextColor(ColorUtils.fromToArgb(Theme.headerTextColor(), Theme.textAccentColor(), getTransformFactor()));
    }
  }

  private void updateButtonsColor () {
    if (headerView != null) {
      headerView.getBackButton().setColor(ColorUtils.fromToArgb(ColorUtils.fromToArgb(Theme.headerBackColor(), Color.WHITE, headerCell != null ? headerCell.getAvatarExpandFactor() : 0f), Theme.getColor(ColorId.icon), getTransformFactor()));
      headerView.updateButtonsTransform(getMenuId(), this, getTransformFactor());
    }
  }

  @Override
  protected void applyStaticTransform (float factor) {
    if (headerView != null) {
      float realFactor = distanceFactor(factor);
      updateButtonsColor();
      headerView.getFilling().setShadowAlpha(realFactor == 0f ? 1f : 0f);
      final int textColor = ColorUtils.fromToArgb(Theme.headerTextColor(), Theme.textAccentColor(), realFactor);
      if (isEditing()) {
        headerView.updateTextTitleColor(getId(), textColor);
      } else {
        if (headerCell != null) {
          headerCell.setTextColor(textColor);
          headerCell.setMuteFadeFactor(factor);
        }
      }
    }
  }

  /*@Override
  protected void updateCustomButtonColorFilter (View view, int menuId, int colorFilter) {
    if (menuId == getMenuId()) {
      FrameLayoutFix wrapper = (FrameLayoutFix) view;
      LinearLayout transformedMenu = (LinearLayout) wrapper.getChildAt(1);

      final int childCount = transformedMenu.getChildCount();
      final int color = Theme.getColor(ColorId.icon);
      for (int i = 0; i < childCount; i++) {
        View chidlView = transformedMenu.getChildAt(i);
        if (chidlView != null && chidlView instanceof HeaderButton) {
          ((HeaderButton) chidlView).setColorFilter(color);
        }
      }
    }
  }*/

  private static float distanceFactor (float factor) {
    float headerSize = HeaderView.getSize(true);
    float realDistance = headerSize * factor;
    float padding = Screen.dp(4f);
    return Math.max(0f, (realDistance - padding)) / (HeaderView.getSize(false) - padding);
  }

  @Override
  protected void applyHeaderMenuTransform (LinearLayout menu, float factor) {
    FrameLayoutFix wrapper = (FrameLayoutFix) menu.getChildAt(0);
    LinearLayout realMenu = (LinearLayout) wrapper.getChildAt(0);
    LinearLayout transformedMenu = (LinearLayout) wrapper.getChildAt(1);

    float headerHeight = HeaderView.getSize(false);

    float accelerateFactor = AnimatorUtils.ACCELERATE_INTERPOLATOR.getInterpolation(factor);

    float realFactor = distanceFactor(factor);
    realMenu.setTranslationY(-headerHeight * realFactor);
    realMenu.setAlpha(1f - accelerateFactor);

    for (int i = 0; i < realMenu.getChildCount(); i++) {
      View childView = realMenu.getChildAt(i);
      if (childView instanceof HeaderButton) {
        ((HeaderButton) childView).setThemeColorId(ColorId.headerIcon, ColorId.white, headerCell != null ? headerCell.getAvatarExpandFactor() : 0f);
      }
    }

    transformedMenu.setTranslationY(headerHeight - headerHeight * factor);
    transformedMenu.setAlpha(accelerateFactor);
  }

  private void setTopTranslationY (float y) {
    if (topWrap.getTranslationY() != y) {
      topWrap.setTranslationY(y);
      float headerHeight = HeaderView.getSize(true);
      // XGram: the lick ends where the docked sheet's rounded top starts, never over its corners
      lickView.setTranslationY(y - headerHeight + (xgramSheet != null ? xgramSheet.getTopInset() : getTopViewTopPadding()));
      lickShadow.setTranslationY(y - (headerHeight * expandFactor));
      if (getSearchTransformFactor() != 0f) {
        View editText = getSearchHeaderView(headerView).view();
        editText.setTranslationY(Math.max(0f, lickShadow.getTranslationY() - HeaderView.getSize(false)));
      }
    }
    xgramUpdateSheet(); // XGram: nothing with Expressive design off
  }

  // XGram: Material 3 Expressive docked media sheet. topWrap draws its top (the tab strip sits on it, its 28dp corners
  // flatten as the tabs dock under the app bar), the pager's backdrop the rest, so the pages need no fill of their own.

  private @Nullable com.fahadali.xgram.appearance.XgramM3SharedMedia.DockedSheetDrawable xgramSheet;
  private @Nullable com.fahadali.xgram.appearance.XgramM3SharedMedia.BackdropDrawable xgramSheetBackdrop;
  private @Nullable com.fahadali.xgram.appearance.XgramM3SharedMedia.SharedAxisTransformer xgramAxis;

  /**
   * The sheet starts 16dp after the last info card (the list's group gap). It is 61dp tall (topWrap's 68dp less these
   * insets): the tab strip's 56dp from its 2dp, and 3dp more. The pages' first row starts right at its bottom (see
   * {@link #xgramContentTopExtra}); docked, 2dp below it, on the backdrop of the same color.
   */
  private static int xgramSheetTopInset () {
    return getTopViewTopPadding() - Screen.dp(2f);
  }

  private static int xgramSheetBottomInset () {
    return Screen.dp(3f);
  }

  private void xgramUpdateSheet () {
    if (xgramSheet == null || topWrap == null) {
      return;
    }
    final float radius = Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.CORNER_XL) * (1f - me.vkryl.core.MathUtils.clamp(expandFactor));
    xgramSheet.setRadius(radius);
    if (xgramSheetBackdrop != null) {
      // below the corners: the rounded top is topWrap's, and nothing square may show past it
      xgramSheetBackdrop.setTop(topWrap.getTranslationY() + xgramSheet.getTopInset() + radius);
    }
  }

  @Override
  public void onFactorChanged (int id, float factor, float fraction, FactorAnimator callee) {
    setExpandFactor(factor);
  }

  @Override
  public void onFactorChangeFinished (int id, float finalFactor, FactorAnimator callee) {
  }

  /*protected int getTopSearchOffset () {
    return (int) ((float) -getPagerTopViewHeight() * getSearchTransformFactor());
  }*/

  private void checkTopViewPosition () {
    int totalHeight = getTopItemsHeight();
    int scrollY = calculateBaseScrollY();

    int diff = totalHeight - scrollY;
    int bound = getPagerTopViewHeight() + getTopViewTopPadding();
    int offset = -getPagerTopViewHeight() - getTopViewTopPadding() - Screen.dp(6f);
    int top;

    top = diff + offset;

    float remaining = top + getTopViewTopPadding();
    actualTopWrapY = top;

    setExpanded(remaining <= bound);

    if ((!isExpanded && (expandAnimator == null || !expandAnimator.isAnimating())) || actualTopWrapY < topWrap.getTranslationY()) {
      currentTopWrapY = top;
      setTopTranslationY(top);
    }
  }

  private boolean eventsBelongToSlider;
  private int touchingMode = TOUCH_MODE_NONE;

  private static final int TOUCH_MODE_NONE = -1;
  private static final int TOUCH_MODE_BASE_RECYCLER = 0;
  private static final int TOUCH_MODE_PAGER = 1;
  private static final int TOUCH_MODE_SLIDER = 2;
  private static final int TOUCH_MODE_CONTENT_RECYCLER = 3;

  private static final boolean USE_DOUBLED_EVENTS = true;

  private boolean scrollingMembers;
  private boolean disallowBaseIntercept;

  private static int getTopViewTopPadding () {
    return Screen.dp(6f);
  }

  private int baseScrollState = RecyclerView.SCROLL_STATE_IDLE;

  @Override
  protected View onCreateView (Context context) {
    contentView = new FrameLayoutFix(context) {
      private boolean isIntercepting;

      @Override
      public boolean onInterceptTouchEvent (MotionEvent ev) {
        switch (ev.getAction()) {
          case MotionEvent.ACTION_DOWN: {
            if (controllers.isEmpty()) {
              isIntercepting = false;
              break;
            }
            isIntercepting = true;
            float x = ev.getX();
            float y = ev.getY();

            final int childCount = getChildCount();
            for (int i = 0; i < childCount; i++) {
              View view = getChildAt(i);
              if (view instanceof CircleButton && view.getVisibility() == View.VISIBLE && view.getAlpha() > 0f) {
                float viewLeft = view.getLeft() + view.getTranslationX();
                float viewTop = view.getTop() + view.getTranslationY();

                if (x >= viewLeft && x < viewLeft + view.getMeasuredWidth() && y >= viewTop && y < viewTop + view.getMeasuredHeight()) {
                  isIntercepting = false;
                  return false;
                }
              }
            }

            break;
          }
        }
        return isIntercepting;
      }

      private float startX, startY;

      private int lastHeight;

      @Override
      protected void onMeasure (int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        int nowHeight = getMeasuredHeight();
        if (lastHeight != 0 && nowHeight != lastHeight) {
          onGlobalHeightChanged();
        }
        lastHeight = nowHeight;
      }

      private float lastY;

      @Override
      public boolean onTouchEvent (MotionEvent e) {
        float y = e.getY();
        switch (e.getAction()) {
          case MotionEvent.ACTION_DOWN: {
            startX = e.getX();
            startY = y;

            float pagerTop = topWrap.getTranslationY() + getTopViewTopPadding();
            eventsBelongToSlider = false;

            /*stopCachedScrolls();
            baseRecyclerView.stopScroll();*/

            if (startY >= pagerTop && startY <= pagerTop + getPagerTopViewHeight() && topWrap != null && topWrap.getParent() != null) {
              touchingMode = TOUCH_MODE_SLIDER;
              eventsBelongToSlider = true;
              setEventsBelongToPager(true);
            } else if (currentPositionOffset == 0f && belongsToBaseRecycler(getMeasuredWidth(), startY) && calculateBaseScrollY() < maxItemsScrollY()) {
              touchingMode = TOUCH_MODE_BASE_RECYCLER;
              setEventsBelongToPager(false);
            } else {
              touchingMode = TOUCH_MODE_PAGER;
              setEventsBelongToPager(true);
            }
            break;
          }
        }
        switch (touchingMode) {
          case TOUCH_MODE_BASE_RECYCLER: {
            baseRecyclerView.dispatchTouchEvent(e);
            if (USE_DOUBLED_EVENTS && !scrollingMembers && !disallowBaseIntercept) {
              dispatchPagerRecyclerEvent(e);
              /*if (isContentFrozen()) {
                checkContentScrollY(findCurrentCachedController());
              }*/
              if (e.getAction() == MotionEvent.ACTION_MOVE && y < lastY && calculateBaseScrollY() == maxItemsScrollY()) {
                touchingMode = TOUCH_MODE_CONTENT_RECYCLER;
                baseRecyclerView.dispatchTouchEvent(MotionEvent.obtain(e.getDownTime(), e.getEventTime(), MotionEvent.ACTION_CANCEL, e.getX(), e.getY(), e.getMetaState()));
                baseRecyclerView.stopScroll();
                setEventsBelongToPager(true);
              }
            }
            break;
          }
          case TOUCH_MODE_CONTENT_RECYCLER: {
            dispatchPagerRecyclerEvent(e);
            break;
          }
          case TOUCH_MODE_PAGER: {
            pager.dispatchTouchEvent(e);
            break;
          }
          case TOUCH_MODE_SLIDER: {
            if (!scrollingMembers) {
              if (eventsBelongToPager) {
                if (e.getAction() == MotionEvent.ACTION_UP) {
                  pager.dispatchTouchEvent(MotionEvent.obtain(e.getDownTime(), e.getEventTime(), MotionEvent.ACTION_CANCEL, e.getX(), e.getY(), e.getMetaState()));
                } else {
                  pager.dispatchTouchEvent(e);
                }
              } else {
                dispatchPagerRecyclerEvent(e);
              }
            }
            e.offsetLocation(0, -topWrap.getTranslationY());
            if (!eventsBelongToSlider) {
              touchingMode = TOUCH_MODE_PAGER;
              topWrap.dispatchTouchEvent(MotionEvent.obtain(e.getDownTime(), e.getEventTime(), MotionEvent.ACTION_CANCEL, e.getX(), e.getY(), e.getMetaState()));
            } else {
              topWrap.dispatchTouchEvent(e);
            }
            break;
          }
        }
        switch (e.getAction()) {
          case MotionEvent.ACTION_UP:
          case MotionEvent.ACTION_CANCEL: {
            touchingMode = TOUCH_MODE_NONE;
            break;
          }
        }
        lastY = y;
        return true;
      }
    };
    ViewSupport.setThemedBackground(contentView, ColorId.background, this);
    contentView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    // ViewPager with shared media
    pager = new RtlViewPager(context);
    pager.setOverScrollMode(View.OVER_SCROLL_NEVER);
    pager.addOnPageChangeListener(this);
    pager.setAdapter(pagerAdapter = new ViewControllerPagerAdapter(this));
    pager.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && needTabs()) {
      // XGram: the docked sheet behind the pages, and the M3 shared axis on a tab tap
      xgramSheetBackdrop = new com.fahadali.xgram.appearance.XgramM3SharedMedia.BackdropDrawable();
      pager.setBackground(xgramSheetBackdrop);
      xgramAxis = new com.fahadali.xgram.appearance.XgramM3SharedMedia.SharedAxisTransformer();
      pager.setPageTransformer(false, xgramAxis, View.LAYER_TYPE_NONE);
    }
    contentView.addView(pager);

    // Base recycler that's on top and not related to shared media

    if (isEditing()) {
      baseRecyclerView = new CustomRecyclerView(context) {
        @Override
        public void requestDisallowInterceptTouchEvent (boolean disallowIntercept) {
          super.requestDisallowInterceptTouchEvent(disallowIntercept);
          setDisallowBaseIntercept(disallowIntercept);
        }
      };
    } else {
      // Header cell
      headerCell = new ComplexHeaderView(context, tdlib, this);
      headerCell.setAvatarExpandListener((headerView1, expandFactor1, byCollapse, allowanceFactor, collapseFactor) -> updateButtonsColor());
      headerCell.setInnerRightMarginStart(Screen.dp(49f));
      headerCell.setInnerMargins(Screen.dp(xgramIsBarTab() ? 16f : 56f), calculateMenuWidth()); // XGram M3E: no back arrow on a tab screen
      if (xgramTopicId == 0) {
        headerCell.setAllowEmptyClick();
      }
      headerCell.initWithController(this, false);
      if (xgramTopicId == 0) {
        headerCell.setPhotoOpenCallback(this);
      }
      if (xgramTopicId != 0) {
        headerCell.setNoExpand(true); // a topic has an icon, not photos
        headerCell.setPhotoOpenDisabled(true);
      }

      baseRecyclerView = new ComplexRecyclerView(context, this) {
        @Override
        public void requestDisallowInterceptTouchEvent (boolean disallowIntercept) {
          super.requestDisallowInterceptTouchEvent(disallowIntercept);
          setDisallowBaseIntercept(disallowIntercept);
        }
      };
      ((ComplexRecyclerView) baseRecyclerView).setHeaderView(headerCell, this);
    }
    baseRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
      private boolean oneShot;

      @Override
      public void onScrolled (@NonNull RecyclerView recyclerView, int dx, int dy) {
        if (oneShot || (oneShot = (touchingMode == TOUCH_MODE_BASE_RECYCLER && baseScrollState != RecyclerView.SCROLL_STATE_SETTLING))) {
          checkContentScrollY(findCurrentCachedController()); // FIXME actually, need to fix it in a better way
        }
        checkTopViewPosition();
        if (dy != 0) {
          eventsBelongToSlider = false;
        }
        if (isEditing() && touchingMode == TOUCH_MODE_NONE && prevState == RecyclerView.SCROLL_STATE_IDLE && baseScrollState == RecyclerView.SCROLL_STATE_SETTLING) {
          scrollPagerRecyclerBy(dy);
        } else if ((!USE_DOUBLED_EVENTS || scrollingMembers || disallowBaseIntercept) && dy != 0 && (touchingMode == TOUCH_MODE_BASE_RECYCLER)) {
          scrollPagerRecyclerBy(dy);
        }
      }

      private int prevState = RecyclerView.SCROLL_STATE_IDLE;

      @Override
      public void onScrollStateChanged (@NonNull RecyclerView recyclerView, int newState) {
        if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
          Keyboard.hide(getLockFocusView());
          hideSoftwareKeyboard();
        }
        prevState = baseScrollState;
        baseScrollState = newState;
        if (newState != RecyclerView.SCROLL_STATE_IDLE) {
          // stopCachedScrolls();
        }
        checkContentFrozen();
      }
    });
    baseRecyclerView.setHasFixedSize(true);
    baseRecyclerView.addItemDecoration(new BaseItemsDecoration());
    baseRecyclerView.setItemAnimator(com.fahadali.xgram.appearance.XgramAppMotion.listAnimator()); // XGram: rows appearing or going spring with Expressive design
    baseRecyclerView.setLayoutManager(new LinearLayoutManager(context, RecyclerView.VERTICAL, false));
    baseRecyclerView.setOverScrollMode(View.OVER_SCROLL_NEVER);
    com.fahadali.xgram.appearance.XgramMotion.stretch(baseRecyclerView, com.fahadali.xgram.appearance.XgramMotion.EDGE_BOTTOM);
    baseRecyclerView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    contentView.addView(baseRecyclerView);

    // Expanded topView
    lickView = new LickView(context);
    addThemeInvalidateListener(lickView);
    lickView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, HeaderView.getSize(true)));

    topWrap = new FrameLayoutFix(context);
    topWrap.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, getPagerTopViewHeight() + getTopViewTopPadding() + Screen.dp(6f)));
    if (xgramSheetBackdrop != null) {
      // XGram: the sheet's rounded top under the tab strip
      xgramSheet = new com.fahadali.xgram.appearance.XgramM3SharedMedia.DockedSheetDrawable(xgramSheetTopInset(), xgramSheetBottomInset());
      xgramSheet.setRadius(Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.CORNER_XL));
      topWrap.setBackground(xgramSheet);
      addThemeInvalidateListener(topWrap);
      addThemeInvalidateListener(pager);
    }

    FrameLayoutFix.LayoutParams params;
    params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, getPagerTopViewHeight());
    params.topMargin = getTopViewTopPadding();

    topCellView = new ViewPagerHeaderViewCompact(context);
    if (xgramSheet == null) {
      ViewSupport.setThemedBackground(topCellView, ColorId.filling, this);
    } // XGram: else the strip has no background of its own, it sits on the docked sheet
    ViewPagerTopView topView = topCellView.getTopView();
    topView.setUseDarkBackground();
    /*if (!UI.isTablet) {
      topView.setFitsParentWidth(true);
    }*/
    topView.setOnItemClickListener(this);
    topView.setSelectionColorId(ColorId.profileSectionActive);
    topView.setTextFromToColorId(ColorId.textLight, ColorId.profileSectionActiveContent);
    addThemeInvalidateListener(topView);
    topView.setShowLabelOnActiveOnly(!isEditing() && !Settings.instance().needReduceMotion() && !com.fahadali.xgram.appearance.XgramExpressive.isEnabled());
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      if (xgramSheet == null) {
        com.fahadali.xgram.appearance.XgramM3Profile.roundTopCorners(topCellView, com.fahadali.xgram.appearance.XgramExpressive.CORNER_XL); // XGram: tabs and media read as one container
      }
      // XGram: the chat list's folder tabs: labels only, 16dp each side so the secondaryContainer pill is the tab
      // itself; the strip is inset 16dp so the first and last pills line up with the 16dp-inset cards and the media
      // grid, and the strip fades out over its last 16dp at either edge (as the chat list tabs do) instead of cutting
      // a tab flat when the tabs scroll
      topView.setItemPadding(Screen.dp(ViewPagerTopView.xgramCompactItemPadding()));
      int tabsInset = Screen.dp(com.fahadali.xgram.appearance.XgramExpressive.LIST_INSET);
      topCellView.getRecyclerView().setPadding(tabsInset, 0, tabsInset, 0);
      topCellView.getRecyclerView().setClipToPadding(false);
      topCellView.setFadingEdgeLength(com.fahadali.xgram.appearance.XgramExpressive.LIST_INSET);
      topCellView.setXgramCenterSelected(true); // XGram: the selected tab is scrolled into view on a spring
      topView.setXgramOverlayOnSheet(xgramSheet != null); // XGram: select mode's overlay in the sheet's color
    }
    topView.setItems(getPagerTitles());
    topCellView.getRecyclerView().setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    topView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
    topCellView.setLayoutParams(params);
    topWrap.addView(topCellView);
    addThemeInvalidateListener(topView);

    params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, Screen.dp(6f));
    params.topMargin = getPagerTopViewHeight() + getTopViewTopPadding();

    ShadowView shadowView = new ShadowView(context);
    addThemeInvalidateListener(shadowView);
    shadowView.setSimpleBottomTransparentShadow(false);
    shadowView.setLayoutParams(params);
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      shadowView.setVisibility(View.GONE);
    }
    topWrap.addView(shadowView);

    /**/

    params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, getTopViewTopPadding());

    lickShadow = new ShadowView(context);
    addThemeInvalidateListener(lickShadow);
    lickShadow.setSimpleTopShadow(true);
    lickShadow.setLayoutParams(params);
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      lickShadow.setVisibility(View.GONE);
    }

    if (needTabs()) {
      contentView.addView(topWrap);
      contentView.addView(lickView);
      contentView.addView(lickShadow);
    }

    // Base adapter
    baseAdapter = new SettingsAdapter(this) {
      @Override
      protected SettingHolder initCustom (ViewGroup parent, int customViewType) {
        if (customViewType == XGRAM_R6B6_HERO_TYPE) {
          // XGram M3E: the photo of the group, channel or bot being edited, as the page's 96dp avatar picker
          AvatarView avatarView = new AvatarView(context());
          avatarView.setId(R.id.avatar);
          avatarView.xgramSetPicker(true);
          avatarView.setOnClickListener(ProfileController.this);
          avatarView.setContentDescription(Lang.getString(R.string.XgramR6B6ChangePhoto));
          ProfileController.this.addThemeInvalidateListener(avatarView);
          return new SettingHolder(com.fahadali.xgram.appearance.XgramR6B6Lists.newAvatarHero(context(), avatarView, XGRAM_R6B6_HERO_BOTTOM));
        }
        if (customViewType == XGRAM_ACTIONS_TYPE) {
          // XGram: Material 3 Expressive connected button group (2dp gaps, full outer and 8dp inner corners, tonal)
          com.fahadali.xgram.appearance.XgramW2ProfileActions view = new com.fahadali.xgram.appearance.XgramW2ProfileActions(context());
          view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, com.fahadali.xgram.appearance.XgramW2ProfileActions.getViewHeight()));
          view.setCallback((v, actionId) -> xgramOnAction(actionId));
          ProfileController.this.addThemeInvalidateListener(view);
          return new SettingHolder(view);
        }
        return super.initCustom(parent, customViewType);
      }

      @Override
      protected void modifyCustom (SettingHolder holder, int position, ListItem item, int customViewType, View view, boolean isUpdate) {
        if (customViewType == XGRAM_R6B6_HERO_TYPE) {
          View avatarView = view.findViewById(R.id.avatar);
          if (avatarView instanceof AvatarView) {
            ((AvatarView) avatarView).setChat(tdlib, chat); // XGram M3E
          }
        } else if (customViewType == XGRAM_ACTIONS_TYPE && view instanceof com.fahadali.xgram.appearance.XgramW2ProfileActions) {
          xgramActionsView = (com.fahadali.xgram.appearance.XgramW2ProfileActions) view;
          xgramActionsView.setActions(xgramBuildActions());
        } else {
          super.modifyCustom(holder, position, item, customViewType, view, isUpdate);
        }
      }

      @Override
      protected void setChatData (ListItem item, int position, BetterChatView chatView) {
        if (item.getId() == R.id.btn_xgramPersonalChannel) {
          // XGram, as Telegram: the person's channel, its subscribers and latest post
          chatView.setEnabled(true);
          chatView.setChat((TGFoundChat) item.getData());
          final TdApi.Chat channel = tdlib.chat(((TGFoundChat) item.getData()).getId());
          chatView.setTime(channel != null && channel.lastMessage != null ? Lang.getRelativeTimestampShort(channel.lastMessage.date, TimeUnit.SECONDS) : null);
          return;
        }
        chatView.setEnabled(false);
        chatView.setChat((TGFoundChat) item.getData());
      }

      @Override
      protected void setSliderValues (ListItem item, SliderWrapView view) {
        super.setSliderValues(item, view);
        view.setShowOnlyValue((item.getId() == R.id.btn_slowMode || item.getId() == R.id.btn_chatTtl));
      }

      @Override
      protected void onSliderValueChanged (ListItem item, SliderWrapView view, int value, int oldValue) {
        if (item.getId() == R.id.btn_slowMode) {
          slowModeDescItem.setString(getSlowModeDescription(TdConstants.SLOW_MODE_OPTIONS[value]));
          baseAdapter.updateValuedSetting(slowModeDescItem);
          onItemsHeightProbablyChanged();
          checkDoneButton();
        } else if (item.getId() == R.id.btn_chatTtl) {
          ttlDescItem.setString(getTtlDescription(TdConstants.CHAT_TTL_OPTIONS[value], isChannel()));
          baseAdapter.updateValuedSetting(ttlDescItem);
          onItemsHeightProbablyChanged();
          checkDoneButton();
        }
      }

      @Override
      protected void modifyEditText (ListItem item, ViewGroup parent, MaterialEditTextGroup editText) {
        if (item.getId() == R.id.title && parent.getChildAt(1) instanceof AvatarView) { // XGram M3E: the photo is the hero row's
          AvatarView view = (AvatarView) parent.getChildAt(1);
          view.setChat(tdlib, chat);
        }
        if (isEditing()) {
          modifyEditTextImpl(item, parent, editText);
        }
      }

      @Override
      protected void setShadowVisibility (ListItem item, ShadowView view) {
        final int itemId = item.getId();
        if (itemId == R.id.shadowTop || itemId == R.id.shadowBottom) {
          view.setAlpha(0f);
        }
      }

      @Override
      protected void setValuedSetting (ListItem item, SettingView view, boolean isUpdate) {
        if (item.getViewType() == ListItem.TYPE_INFO_MULTILINE) {
          view.setAllowMultiLineName(item.getId() == R.id.btn_username);
        }
        if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
          view.setDrawModifier(item.getDrawModifier()); // XGram M3E: the error icon of the delete row (none on the others)
        }
        final int itemId = item.getId();
        if (itemId == R.id.btn_useExplicitDice) {
          view.getToggler().setRadioEnabled(Settings.instance().getNewSetting(item.getLongId()), isUpdate);
        } else if (itemId == R.id.btn_username) {
          view.setName(getUsernameName());
          view.setData(getUsernameData());
        } else if (itemId == R.id.btn_phone) {
          if (tdlib.isSelfUserId(user.id) && Settings.instance().needHidePhoneNumber()) {
            view.setData(Strings.replaceNumbers(Strings.formatPhone(user.phoneNumber)));
          } else if (!StringUtils.isEmpty(user.phoneNumber)) {
            view.setData(Strings.formatPhone(user.phoneNumber));
          } else {
            view.setData(R.string.PhoneNumberUnknown);
          }
        } else if (itemId == R.id.btn_notifications && xgramTopicId != 0) {
          boolean muted = xgramTopic != null && com.fahadali.xgram.topics.XgramForums.isTopicMuted(tdlib, chat.id, xgramTopic);
          view.setIcon(muted ? R.drawable.baseline_notifications_off_24 : R.drawable.baseline_notifications_24);
          view.setData(muted ? R.string.XgramTopicMuted : R.string.XgramTopicNotificationsOn);
        } else if (itemId == R.id.btn_xgramTopicGroup) {
          view.setName(R.string.XgramTopicGroup);
          view.setData(tdlib.chatTitle(chat));
        } else if (itemId == R.id.btn_xgramTopicLink) {
          view.setName(R.string.XgramTopicLink);
          view.setData(xgramTopicLink != null ? xgramTopicLink : "…");
        } else if (itemId == R.id.btn_notifications) {
          TdApi.Chat cachedChat = tdlib.chat(chat.id);
          view.setIcon(tdlib.ui().getIconForSetting(cachedChat));
          tdlib.ui().setValueForSetting(view, chat.id);
        } else if (itemId == R.id.btn_groupsInCommon) {
          view.setData(Lang.plural(R.string.xGroups, userFull.groupInCommonCount));
        } else if (itemId == R.id.btn_encryptionKey) {
          view.setData(R.string.PictureAndText);
        } else if (itemId == R.id.btn_peer_id) {
          // XGram: the ID alone as the value, plain digits (as copied, and as bots and links use them), not a counter
          // with separators; a user's estimated registration in words on the label line ("User ID, joined around
          // Mar 2016") instead of "· ~Mar 2016" after the digits
          if (user != null && secretChat == null) {
            view.setName(Lang.getString(R.string.XgramPeerIdJoined, Lang.getString(getPeerTypeStringResourceId()), com.fahadali.xgram.chats.XgramIdInfo.monthYear(com.fahadali.xgram.chats.XgramIdInfo.estimateRegistration(user.id))));
          } else {
            view.setName(getPeerTypeStringResourceId());
          }
          view.setData(Long.toString(getPeerId()));
        } else if (itemId == R.id.btn_xgramProfileMusic) {
          // XGram: profile music, the first song over the row's label
          view.setData(R.string.XgramProfileMusic);
          view.setName(com.fahadali.xgram.compose.XgramProfileMusic.name(userFull != null ? userFull.firstProfileAudio : null));
        } else if (itemId == R.id.btn_xgramBusinessHours || itemId == R.id.btn_xgramBusinessLocation) {
          // XGram: a Business account's state now ("Open now, until 18:00") or address, over its label
          final TdApi.BusinessInfo info = userFull != null ? userFull.businessInfo : null;
          if (itemId == R.id.btn_xgramBusinessHours) {
            view.setData(R.string.XgramBusinessHours);
            final String state = com.fahadali.xgram.business.XgramBusinessProfile.state(info);
            view.setName(state != null ? state : Lang.getString(R.string.LoadingInformation));
          } else {
            view.setData(R.string.XgramBusinessLocation);
            view.setName(info != null ? com.fahadali.xgram.business.XgramBusinessProfile.address(info) : Lang.getString(R.string.LoadingInformation));
          }
        } else if (itemId == R.id.btn_birthdate) {
          view.setData(R.string.Birthdate);
          TdApi.Birthdate birthdate = userFull != null ? userFull.birthdate : null;
          if (birthdate != null) {
            view.setName(Lang.getBirthdate(birthdate, true, tdlib.isSelfUserId(user.id)));
          } else {
            view.setName(Lang.getString(R.string.LoadingInformation));
          }
        } else if (itemId == R.id.btn_description) {
          view.setText(aboutWrapper);
          if (canEditDescription() && !hasDescription()) {
            view.setName(R.string.TapToSetup);
          } else {
            view.setName(TD.isBot(user) ? R.string.BotInfo : isUserMode() ? R.string.UserBio : R.string.Description);
          }
        } else if (itemId == R.id.btn_manageInviteLinks) {
          if (inviteLinksCount == -1) {
            view.setData(Lang.getString(R.string.LoadingInformation));
          } else if (inviteLinksRevokedCount > 0) {
            view.setData(Lang.getString(R.string.format_activeAndRevokedLinks, Lang.pluralBold(R.string.xActiveLinks, inviteLinksCount), Lang.pluralBold(R.string.xRevokedLinks, inviteLinksRevokedCount)));
          } else {
            view.setData(Lang.pluralBold(R.string.xActiveLinks, inviteLinksCount));
          }
        } else if (itemId == R.id.btn_manageJoinRequests) {
          view.setData(Lang.pluralBold(R.string.xJoinRequests, chat.pendingJoinRequests != null ? chat.pendingJoinRequests.totalCount : 0));
        } else if (itemId == R.id.btn_inviteLink) {
          TdApi.ChatInviteLink inviteLink;
          switch (mode) {
            case Mode.GROUP: {
              inviteLink = groupFull != null ? groupFull.inviteLink : null;
              break;
            }
            case Mode.SUPERGROUP:
            case Mode.CHANNEL: {
              inviteLink = supergroupFull != null ? supergroupFull.inviteLink : null;
              break;
            }
            default: {
              inviteLink = null;
              break;
            }
          }
          if (inviteLink == null) {
            view.setData(R.string.TapToSetup);
          } else {
            view.setData(StringUtils.urlWithoutProtocol(inviteLink.inviteLink));
          }
          /*case R.id.btn_members: {
            switch (mode) {
              case MODE_GROUP: {
                view.setData(Lang.pluralMembers(group.memberCount, tdlib.cache().getGroupMemberOnlineCount(group.id, true), false));
                break;
              }
              case MODE_SUPERGROUP:
              case MODE_CHANNEL: {
                if (supergroupFull != null) {
                  StringBuilder b = new StringBuilder();
                  b.append(Lang.plural(R.string.xMembers, supergroupFull.memberCount));
                  if (supergroupFull.administratorCount > 0) {
                    b.append(", ");
                    b.append(Lang.plural(R.string.xAdmins, supergroupFull.administratorCount));
                  }
                  if (supergroupFull.bannedCount > 0 && isPublicGroup()) {
                    b.append(", ");
                    b.append(Lang.plural(R.string.xBanned, supergroupFull.bannedCount));
                  }
                  view.setData(b.toString());
                } else {
                  view.setData(R.string.LoadingInformation);
                }
                break;
              }
            }
            break;
          }*/

          // EDIT stuff
        } else if (itemId == R.id.btn_channelType) {
          switch (mode) {
            case Mode.EDIT_SUPERGROUP:
            case Mode.EDIT_CHANNEL: {
              if (Td.isEmpty(supergroup.usernames)) {
                // view.setName(supergroup.isChannel ? R.string.ChannelType : R.string.GroupType);
                view.setData(supergroup.isChannel ? R.string.ChannelLinkSet : R.string.GroupLinkSet);
              } else {
                // view.setName(supergroup.isChannel ? R.string.ChannelLink : R.string.GroupLink);
                view.setData(tdlib.tMeUrl(supergroup.usernames, true));
              }
              break;
            }
            case Mode.EDIT_GROUP: {
              // view.setName(R.string.GroupType);
              view.setData(R.string.GroupLinkSet);
              break;
            }
            case Mode.EDIT_BOT_USER: {
              view.setData(tdlib.tMeUrl(user.usernames, true));
              break;
            }
          }
        } else if (itemId == R.id.btn_botDescription) {
          String description = userFull.botInfo != null ? userFull.botInfo.description : "";
          if (!StringUtils.isEmpty(description)) {
            view.setData(description);
          } else {
            view.setData(R.string.BotDescriptionEmpty);
          }
        } else if (itemId == R.id.btn_linkedChat) {
          switch (mode) {
            case Mode.EDIT_SUPERGROUP:
            case Mode.EDIT_CHANNEL: {
              if (supergroup.hasLinkedChat) {
                TdApi.Chat chat = supergroupFull != null && supergroupFull.linkedChatId != 0 ? tdlib.chat(supergroupFull.linkedChatId) : null;
                String username = chat != null ? tdlib.chatUsername(chat.id) : null;
                view.setData(chat != null ? !StringUtils.isEmpty(username) ? tdlib.tMeHost() + username : tdlib.chatTitle(chat) : Lang.getString(R.string.LoadingInformation));
              } else {
                view.setData(supergroup.isChannel ? R.string.LinkGroup : R.string.LinkChannel);
              }
              break;
            }
            case Mode.EDIT_GROUP: {
              view.setData(R.string.LinkChannel);
              break;
            }
          }
        } else if (itemId == R.id.btn_prehistoryMode) {
          switch (mode) {
            case Mode.EDIT_SUPERGROUP:
              view.setData(supergroupFull != null ? (supergroupFull.isAllHistoryAvailable ? R.string.ChatHistoryVisible : R.string.ChatHistoryHidden) : R.string.LoadingInformation);
              break;
            case Mode.EDIT_GROUP:
              view.setData(R.string.ChatHistoryHidden);
              break;
          }
        } else if (itemId == R.id.btn_xgramTopicsMode) {
          view.setData(com.fahadali.xgram.topics.XgramForums.topicsModeLabel(tdlib, chat)); // XGram
        } else if (itemId == R.id.btn_xgramTopicsView) {
          view.setData(com.fahadali.xgram.topics.XgramForums.topicsViewLabel(tdlib, chat)); // XGram: the user's own layout
        } else if (itemId == R.id.btn_chatPermissions) {
          IntRange range = Td.count(chat.permissions, tdlib.isForum(chat.id));
          view.setData(Lang.plural(R.string.xPermissions, range.getStart(), range.getEndInclusive()));
        } else if (itemId == R.id.btn_enabledReactions) {
          TdApi.ChatAvailableReactions availableReactions = chat.availableReactions;
          switch (availableReactions.getConstructor()) {
            case TdApi.ChatAvailableReactionsAll.CONSTRUCTOR:
              view.setData(R.string.ReactionsAllowAll);
              break;
            case TdApi.ChatAvailableReactionsSome.CONSTRUCTOR: {
              int count = ((TdApi.ChatAvailableReactionsSome) availableReactions).reactions.length;
              if (count > 0) {
                view.setData(Lang.pluralBold(R.string.ReactionsAllowSome, count));
              } else {
                view.setData(R.string.ReactionsAllowNone);
              }
              break;
            }
          }
        } else if (
          itemId == R.id.btn_toggleSignatures ||
          itemId == R.id.btn_toggleShowAuthors ||
          itemId == R.id.btn_toggleProtection ||
          itemId == R.id.btn_toggleJoinByRequest ||
          itemId == R.id.btn_toggleAggressiveAntiSpam ||
          itemId == R.id.btn_toggleHideMembers) {
          view.getToggler().setRadioEnabled(item.isSelected(), isUpdate);
        }
        if (item.getViewType() == ListItem.TYPE_RADIO_SETTING) {
          boolean isLocked = item.getId() == R.id.btn_toggleProtection && !tdlib.canToggleContentProtection(chat.id);
          view.setIgnoreEnabled(true);
          view.setVisuallyEnabled(!isLocked, isUpdate);
          view.getToggler().setShowLock(isLocked);
        }
      }
    };
    topCellView.getRecyclerView().addOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override
      public void onScrollStateChanged (@NonNull RecyclerView recyclerView, int newState) {
        scrollingMembers = newState == RecyclerView.SCROLL_STATE_DRAGGING && topCellView.canScrollInAnyDirection();
      }
    });
    buildCells();
    baseRecyclerView.setAdapter(baseAdapter);

    // Binding data
    if (headerCell != null) {
      headerCell.setShowLock(mode == Mode.SECRET);
      setHeaderMute(false);
      setHeaderText();
      setHeaderPhoto(false);
      if (mode == Mode.SECRET) {
        tdlib.ui().updateTTLButton(getMenuId(), headerView, chat, true);
      }
    }

    subscribeToUpdates();

    if (!isEditing()) {
      // For app_notification "Unmutes in"
      tdlib.refreshChatState(chat.id);

      switch (mode) {
        case Mode.USER:
        case Mode.SECRET: {
          processUserFull(tdlib.cache().userFull(user.id));
          break;
        }
        case Mode.GROUP: {
          processGroupFull(tdlib.cache().basicGroupFull(group.id));
          break;
        }
        case Mode.SUPERGROUP:
        case Mode.CHANNEL: {
          processChannelFull(tdlib.cache().supergroupFull(supergroup.id));
          break;
        }
      }
    }

    return contentView;
  }

  private CharSequence getUsernameName () {
    TdApi.Usernames usernames = tdlib.chatUsernames(chat);
    if (usernames != null && Td.hasUsername(usernames)) {
      if (usernames.activeUsernames.length > 1) {
        List<TdApi.TextEntity> entities = new ArrayList<>();

        StringBuilder b = new StringBuilder();
        boolean isUserChat = tdlib.isUserChat(chat);
        for (int i = 1; i < usernames.activeUsernames.length; i++) {
          if (b.length() == 0) {
            b.append(Lang.getString(isUserChat ? R.string.MultiUsernamePrefix : R.string.MultiLinkPrefix));
            if (b.length() > 0) {
              b.append(" ");
            }
          } else {
            b.append(Lang.getConcatSeparator());
          }
          String activeUsername = usernames.activeUsernames[i];
          int start = b.length();
          b.append(isUserChat ? "@" : "/").append(activeUsername);
          int end = b.length();
          entities.add(new TdApi.TextEntity(start, end - start, /*TODO isUserChat ? new TdApi.TextEntityTypeMention() :*/ new TdApi.TextEntityTypeTextUrl(tdlib.tMeUrl(activeUsername))));
        }

        TdApi.FormattedText formattedText = new TdApi.FormattedText(b.toString(), entities.toArray(new TdApi.TextEntity[0]));

        return TD.toCharSequence(formattedText);
      } else if (!tdlib.isUserChat(chat) || tdlib.isBotChat(chat)) {
        return tdlib.tMeUrl(usernames, true);
      }
    }
    return Lang.getString(R.string.Username);
  }

  private String getUsernameData () {
    TdApi.Usernames usernames = tdlib.chatUsernames(chat);
    if (usernames != null && Td.hasUsername(usernames)) {
      if (tdlib.isUserChat(chat)) { // Bots + Users: @username
        return "@" + Td.primaryUsername(usernames);
      } else { // Otherwise: /username
        return "/" + Td.primaryUsername(usernames);
      }
    } else {
      return "";
    }
  }

  private int calculateMenuWidth () {
    int totalWidth = 0;
    if (mode == Mode.SECRET || mode == Mode.USER) {
      totalWidth += Screen.dp(48f);
    }
    if (mode == Mode.SECRET && tdlib.canChangeMessageAutoDeleteTime(chat.id)) {
      totalWidth += Screen.dp(StopwatchHeaderButton.WIDTH);
    }
    final int menuId = getMenuId();
    if (menuId == R.id.menu_profile) {
      if (canManageChat())
        totalWidth += Screen.dp(49f);
      if (canAddAnyKindOfMembers())
        totalWidth += Screen.dp(49f);
      totalWidth += Screen.dp(49f);
    } else if (menuId == R.id.menu_profile_manage) {
      if (hasMoreItems()) {
        totalWidth += Screen.dp(49f);
      }
    } else {
      totalWidth += Screen.dp(49f);
    }
    return totalWidth;
  }

  @Override
  protected void attachNavigationController (NavigationController navigationController) {
    super.attachNavigationController(navigationController);
    if (!isEditing()) {
      ((ComplexRecyclerView) baseRecyclerView).setFloatingButton(navigationController.getFloatingButton());
    }
  }

  @Override
  protected void detachNavigationController () {
    super.detachNavigationController();
    if (!isEditing()) {
      ((ComplexRecyclerView) baseRecyclerView).setFloatingButton(null);
    }
  }

  private boolean needTabs () {
    switch (mode) {
      case Mode.EDIT_GROUP:
        return TD.isCreator(group.status);
      case Mode.EDIT_SUPERGROUP:
        return TD.isAdmin(supergroup.status);
      case Mode.EDIT_BOT_USER:
        return false;
    }
    return true;
  }

  @Override
  public void destroy () {
    super.destroy();
    unsubscribeFromUpdates();
    if (xgramTopicIcon != null) {
      xgramTopicIcon.performDestroy(); // XGram
      xgramTopicIcon = null;
    }
    pagerAdapter.performDestroy();
    Views.destroyRecyclerView(baseRecyclerView);
  }

  private void checkPagerAbilities () {
    boolean isEnabled = getSearchTransformFactor() == 0f;
    if (isEnabled) {
      ViewController<?> c = findCurrentCachedController();
      if (c != null) {
        isEnabled = !((SharedBaseController<?>) c).isInMediaSelectMode();
      }
    }
    pager.setPagingEnabled(isEnabled);
    topCellView.getTopView().setTouchDisabled(!isEnabled);
  }

  /*@Override
  protected void onLeaveSearchMode () {
    clearSearchInput();
  }*/

  //

  private void setDisallowBaseIntercept (boolean disallowIntercept) {
    if (disallowBaseIntercept != disallowIntercept) {
      disallowBaseIntercept = disallowIntercept;
      ViewController<?> c = findCurrentCachedController();
      if (c != null) {
        ((SharedBaseController<?>) c).getRecyclerView().requestDisallowInterceptTouchEvent(disallowIntercept);
      }
    }
  }

  /**
   * XGram: a long-press drag-select started on the current shared media page (com.fahadali.xgram.layout.XgramDragSelect,
   * SharedBaseController). While the profile list behind the pages still scrolls (the header not collapsed) every
   * event goes to both lists, so that list would scroll the header with the selecting finger: it gets a cancel and the
   * rest of the gesture goes to the page alone, which keeps the header in step as it auto-scrolls (eventsBelongToPager).
   * The pager can't turn pages meanwhile: the page keeps its parents' intercepts off, and select mode stops paging.
   */
  public void xgramOnDragSelectStarted () {
    if (touchingMode == TOUCH_MODE_BASE_RECYCLER && baseRecyclerView != null) {
      final long now = android.os.SystemClock.uptimeMillis();
      final MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
      baseRecyclerView.dispatchTouchEvent(cancel);
      cancel.recycle();
      baseRecyclerView.stopScroll();
      touchingMode = TOUCH_MODE_CONTENT_RECYCLER;
      setEventsBelongToPager(true);
    }
  }

  /** XGram: where a shared media page shows below the tabs (and the collapsed header), in {@code list}'s coordinates. */
  public int xgramDragSelectTop (View list) {
    if (topWrap == null || topWrap.getParent() == null || topWrap.getVisibility() != View.VISIBLE) {
      return list.getPaddingTop();
    }
    final int[] location = new int[2];
    topWrap.getLocationOnScreen(location);
    final int tabsBottom = location[1] + topWrap.getHeight();
    list.getLocationOnScreen(location);
    return Math.max(list.getPaddingTop(), tabsBottom - location[1]);
  }

  private boolean inSelectMode;
  private FrameLayoutFix pseudoHeaderWrap;
  private CounterHeaderView counterView;
  private ImageView counterDismiss;
  private HeaderButton deleteButton, shareButton, copyButton, clearButton, viewButton;

  public void setInMediaSelectMode (boolean inSelectMode, @StringRes int suffixRes) {
    if (this.inSelectMode != inSelectMode) {
      this.inSelectMode = inSelectMode;
      checkPagerAbilities();

      if (counterView == null) {
        FrameLayoutFix.LayoutParams params;

        params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, getPagerTopViewHeight());
        params.topMargin = getTopViewTopPadding();

        pseudoHeaderWrap = new FrameLayoutFix(context());
        pseudoHeaderWrap.setLayoutParams(params);

        params = FrameLayoutFix.newParams(ViewGroup.LayoutParams.WRAP_CONTENT, getPagerTopViewHeight(), Lang.rtl() ? Gravity.RIGHT : Gravity.LEFT);


        counterView = new CounterHeaderView(context());
        counterView.initDefault(16f, ColorId.text);
        int digitWidth = counterView.getMaxDigitWidth();
        counterView.setPadding(digitWidth, 0, digitWidth, 0);
        params.rightMargin = params.leftMargin = Screen.dp(48f + 18f) - digitWidth;
        counterView.setLayoutParams(params);
        counterView.setTextTop(Screen.dp(15f) + Screen.dp(15f));
        counterView.setSuffix(Lang.plural(R.string.SelectedSuffix, 1), false);
        addThemeInvalidateListener(counterView);

        params = FrameLayoutFix.newParams(Screen.dp(56f), getPagerTopViewHeight(), Lang.rtl() ? Gravity.RIGHT : Gravity.LEFT);
        counterDismiss = new ImageView(context());
        counterDismiss.setImageResource(com.fahadali.xgram.appearance.XgramIconPack.map(R.drawable.baseline_close_24));
        counterDismiss.setColorFilter(Theme.iconColor());
        addThemeFilterListener(counterDismiss, ColorId.icon);
        counterDismiss.setScaleType(ImageView.ScaleType.CENTER);
        counterDismiss.setLayoutParams(params);
        counterDismiss.setOnClickListener(v -> {
          ViewController<?> c = findCurrentCachedController();
          if (c != null) {
            ((SharedBaseController<?>) c).setInMediaSelectMode(false);
          }
        });
        Views.setClickable(counterDismiss);
        RippleSupport.setTransparentSelector(counterDismiss);

        pseudoHeaderWrap.addView(counterView);
        pseudoHeaderWrap.addView(counterDismiss);

        for (int i = 0; i < 5; i++) {
          HeaderButton button = new HeaderButton(context());
          button.setThemeColorId(ColorId.icon);
          button.setAlpha(0f);
          params = FrameLayoutFix.newParams(Screen.dp(48f), getPagerTopViewHeight(), Lang.rtl() ? Gravity.LEFT : Gravity.RIGHT);
          if (Lang.rtl()) {
            params.leftMargin = Screen.dp(12f);
          } else {
            params.rightMargin = Screen.dp(12f);
          }
          addThemeFilterListener(button, ColorId.icon);
          button.setLayoutParams(params);
          pseudoHeaderWrap.addView(button);
          button.setOnClickListener(this);
          if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
            // XGram: M3 standard icon buttons on the docked sheet (a 40dp state layer, like the dismiss button), not
            // a slab of surface-filled rectangles
            RippleSupport.setTransparentSelector(button);
          } else {
            RippleSupport.setSimpleWhiteBackground(button);
          }
          switch (i) {
            case 0: {
              shareButton = button;
              button.setId(R.id.menu_btn_forward);
              button.setImageResource(R.drawable.baseline_forward_24);
              break;
            }
            case 1: {
              copyButton = button;
              button.setId(R.id.menu_btn_copy);
              button.setImageResource(R.drawable.baseline_content_copy_24);
              break;
            }
            case 2: {
              deleteButton = button;
              button.setId(R.id.menu_btn_delete);
              button.setImageResource(R.drawable.baseline_delete_24);
              break;
            }
            case 3: {
              clearButton = button;
              button.setId(R.id.menu_btn_clear);
              button.setImageResource(R.drawable.templarian_baseline_broom_24);
              break;
            }
            case 4: {
              viewButton = button;
              button.setId(R.id.menu_btn_view);
              button.setImageResource(R.drawable.baseline_visibility_24);
              break;
            }
          }
        }
        __setButtonsTranslation(0f);
        topWrap.addView(pseudoHeaderWrap);
      }
      counterView.setEnabled(inSelectMode);
      if (inSelectMode) {
        counterView.setSuffix(Lang.plural(suffixRes, 1), selectFactor != 0f);
        counterView.initCounter(1, selectFactor != 0f);
      }

      // asdf
      // TODO prepare view
    }
  }

  public void setSelectedMediaCount (int count, @StringRes int pluralRes) {
    if (counterView != null) {
      if (count > 0) {
        counterView.setSuffix(Lang.plural(pluralRes, count), selectFactor > 0f);
      }
      counterView.setCounter(count);

    }
  }

  private float selectFactor;

  // private boolean canCopyItems, canDeleteItems, canShareItems, canViewItems;

  public void updateItemsAbility (boolean canCopyItems, boolean canDeleteItems, boolean canShareItems, boolean canClearItems, boolean canViewItems) {
    int offsetX = 0;
    float factor = Lang.rtl() ? 1f : -1f;
    if (shareButton != null) {
      shareButton.setAlpha((canShareItems ? 1f : 0f));
      offsetX += canShareItems ? Screen.dp(48f) : 0;
    }
    if (copyButton != null) {
      copyButton.setAlpha(canCopyItems ? 1f : 0f);
      copyButton.setTranslationX(offsetX * factor);
      offsetX += canCopyItems ? Screen.dp(48f) : 0;
    }
    if (deleteButton != null) {
      deleteButton.setAlpha(canDeleteItems ? 1f : 0f);
      deleteButton.setTranslationX(offsetX * factor);
      offsetX += canDeleteItems ? Screen.dp(48f) : 0;
    }
    if (clearButton != null) {
      clearButton.setAlpha(canClearItems ? 1f : 0f);
      clearButton.setTranslationX(offsetX * factor);
      offsetX += canClearItems ? Screen.dp(48f) : 0;
    }
    if (viewButton != null) {
      viewButton.setAlpha(canViewItems ? 1f : 0f);
      viewButton.setTranslationX(offsetX * factor);
      offsetX += canViewItems ? Screen.dp(48f) : 0;
    }
  }

  private void __setButtonsTranslation (float factor) {
    float translation = (float) getPagerTopViewHeight() * (1f - factor);
    if (counterView != null) {
      counterView.setTranslationY(translation);
      counterDismiss.setTranslationY(translation);
      copyButton.setTranslationY(translation);
      shareButton.setTranslationY(translation);
      deleteButton.setTranslationY(translation);
      viewButton.setTranslationY(translation);
      clearButton.setTranslationY(translation);
    }
  }

  public void setSelectFactor (float factor) {
    if (this.selectFactor != factor) {
      this.selectFactor = factor;
      topCellView.getTopView().setOverlayFactor(factor);
      __setButtonsTranslation(factor);
    }
  }

  // Base adapter stuff

  private int baseHeaderItemCount;

  // XGram: Material 3 Expressive actions row (a connected button group, Medium size) under the header.

  private static final int XGRAM_ACTIONS_TYPE = 88;
  /** XGram M3E: the hero row of the edit pages (the 96dp avatar picker), and the space under it (dp). */
  private static final int XGRAM_R6B6_HERO_TYPE = 89;
  private static final float XGRAM_R6B6_HERO_BOTTOM = 16f;
  private boolean xgramHasActions;
  private @Nullable com.fahadali.xgram.appearance.XgramW2ProfileActions xgramActionsView;

  private boolean xgramNeedActions () {
    return com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && !isEditing();
  }

  /** The actions row and a SHADOW_TOP right after the header offset, so the info rows open their own group. */
  private void xgramAddActions (ArrayList<ListItem> items) {
    xgramHasActions = xgramNeedActions();
    if (xgramHasActions) {
      items.add(new ListItem(ListItem.TYPE_CUSTOM - XGRAM_ACTIONS_TYPE));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    }
  }

  /** Index of the first info row (or where it goes): after the header offset, and after the actions row. */
  private int xgramInfoStart () {
    return xgramHasActions ? 3 : 1;
  }

  private int xgramItemHeight (List<ListItem> items, int position, int width, ListItem item) {
    if (baseRecyclerView != null && com.fahadali.xgram.appearance.XgramExpressive.hasListDecoration(baseRecyclerView)) {
      // Segmented tiles are inset 16dp and may have a 2dp gap above them.
      return calculateHeight(position, com.fahadali.xgram.appearance.XgramM3Profile.rowWidth(items, position, width), item) +
        com.fahadali.xgram.appearance.XgramM3Profile.groupGapPx(items, position);
    }
    return calculateHeight(position, width, item);
  }

  private boolean xgramIsMuted () {
    if (xgramTopicId != 0) {
      return xgramTopic != null && com.fahadali.xgram.topics.XgramForums.isTopicMuted(tdlib, chat.id, xgramTopic);
    }
    return !tdlib.chatNotificationsEnabled(chat.id);
  }

  private List<com.fahadali.xgram.appearance.XgramButtonGroupView.Action> xgramBuildActions () {
    ArrayList<com.fahadali.xgram.appearance.XgramButtonGroupView.Action> actions = new ArrayList<>(4);
    final boolean isSelf = user != null && tdlib.isSelfUserId(user.id);
    final boolean muted = !isSelf && xgramIsMuted();
    // XGram: Mute / Unmute is an action like its neighbours (its label says what a tap does, its icon shows the state),
    // so it keeps the group's one tonal role (secondaryContainer) and connected shape: never the checked secondary fill,
    // which in dark themes is a near-white block next to the dark tonal buttons, and reads as "Unmute is on"
    com.fahadali.xgram.appearance.XgramButtonGroupView.Action mute = new com.fahadali.xgram.appearance.XgramButtonGroupView.Action(R.id.btn_xgramProfileMute,
      muted ? R.drawable.baseline_notifications_off_24 : R.drawable.baseline_notifications_24, Lang.getString(muted ? R.string.Unmute : R.string.Mute), false);
    com.fahadali.xgram.appearance.XgramButtonGroupView.Action search = new com.fahadali.xgram.appearance.XgramButtonGroupView.Action(R.id.btn_xgramProfileSearch,
      R.drawable.baseline_search_24, Lang.getString(R.string.Search), false);
    com.fahadali.xgram.appearance.XgramButtonGroupView.Action share = new com.fahadali.xgram.appearance.XgramButtonGroupView.Action(R.id.btn_xgramProfileShare,
      R.drawable.baseline_share_arrow_24, Lang.getString(R.string.Share), false);
    final boolean canSearch = Config.USE_SECRET_SEARCH || mode != Mode.SECRET;
    if (xgramTopicId != 0) {
      actions.add(new com.fahadali.xgram.appearance.XgramButtonGroupView.Action(R.id.btn_xgramProfileMessage, R.drawable.baseline_chat_bubble_24, Lang.getString(R.string.Message), false));
      actions.add(mute);
      return actions;
    }
    final boolean hasDiscussion = mode == Mode.CHANNEL && supergroup != null && supergroup.hasLinkedChat && supergroupFull != null && supergroupFull.linkedChatId != 0;
    if (hasDiscussion) {
      actions.add(new com.fahadali.xgram.appearance.XgramButtonGroupView.Action(R.id.btn_xgramProfileDiscuss, R.drawable.baseline_forum_24, Lang.getString(R.string.Discuss), false));
    } else {
      actions.add(new com.fahadali.xgram.appearance.XgramButtonGroupView.Action(R.id.btn_xgramProfileMessage, R.drawable.baseline_chat_bubble_24, Lang.getString(R.string.Message), false));
    }
    switch (mode) {
      case Mode.USER:
      case Mode.SECRET: {
        if (isSelf) {
          if (canSearch) {
            actions.add(search);
          }
          break;
        }
        if (TD.isBot(user)) {
          actions.add(mute);
          actions.add(search);
          if (!StringUtils.isEmpty(getProfileUsername())) {
            actions.add(share);
          }
          break;
        }
        if (BuildConfig.CALLS_AVAILABLE && userFull != null && (userFull.canBeCalled || userFull.hasPrivateCalls)) {
          actions.add(new com.fahadali.xgram.appearance.XgramButtonGroupView.Action(R.id.btn_xgramProfileCall, R.drawable.baseline_phone_24, Lang.getString(R.string.Call), false));
        }
        // XGram: a video call for users whose app can take one; Search moves to the More menu to make room
        final boolean video = xgramCanVideoCall();
        if (video) {
          actions.add(new com.fahadali.xgram.appearance.XgramButtonGroupView.Action(R.id.btn_xgramProfileVideo, R.drawable.baseline_videocam_24, Lang.getString(R.string.Video), false));
        }
        actions.add(mute);
        if (canSearch && !video) {
          actions.add(search);
        }
        break;
      }
      case Mode.GROUP:
      case Mode.SUPERGROUP:
      case Mode.CHANNEL: {
        actions.add(mute);
        actions.add(search);
        if (mode == Mode.CHANNEL ? isPublicChannel() : isPublicGroup()) {
          actions.add(share);
        }
        break;
      }
    }
    return actions;
  }

  /** XGram: whether this user can take a video call from this device (the profile's Video action, or "Video call" in More). */
  private boolean xgramCanVideoCall () {
    return BuildConfig.CALLS_AVAILABLE && user != null && !TD.isBot(user) && !tdlib.isSelfUserId(user.id) &&
      com.fahadali.xgram.call.XgramCallVideo.isAvailable() && com.fahadali.xgram.call.XgramCallVideo.canVideoCall(userFull);
  }

  private void xgramUpdateActions () {
    if (xgramActionsView != null && xgramHasActions && chat != null) {
      xgramActionsView.setActions(xgramBuildActions());
    }
  }

  private void xgramOnAction (int actionId) {
    if (actionId == R.id.btn_xgramProfileMessage) {
      onFloatingButtonPressed();
    } else if (actionId == R.id.btn_xgramProfileDiscuss) {
      if (supergroup != null) {
        tdlib.ui().openLinkedChat(this, supergroup.id, false, new TdlibUi.ChatOpenParameters().keepStack().removeDuplicates());
      }
    } else if (actionId == R.id.btn_xgramProfileCall) {
      if (user != null && userFull != null) {
        tdlib.context().calls().makeCall(this, user.id, userFull);
      }
    } else if (actionId == R.id.btn_xgramProfileVideo) {
      if (user != null && userFull != null) {
        tdlib.context().calls().makeVideoCall(this, user.id, userFull, true); // XGram
      }
    } else if (actionId == R.id.btn_xgramProfileMute) {
      if (xgramTopicId != 0) {
        if (xgramTopic != null) {
          if (com.fahadali.xgram.topics.XgramForums.isTopicMuted(tdlib, chat.id, xgramTopic)) {
            com.fahadali.xgram.topics.XgramForums.setTopicMuted(tdlib, chat.id, xgramTopic, false);
          } else {
            com.fahadali.xgram.topics.XgramForums.promptMuteTopic(this, chat, xgramTopic);
          }
        }
      } else if (!tdlib.chatNotificationsEnabled(chat.id)) {
        tdlib.ui().unmute(chat.id);
      } else {
        tdlib.ui().showMuteOptions(this, chat.id, true, null);
      }
    } else if (actionId == R.id.btn_xgramProfileSearch) {
      xgramSearchChat();
    } else if (actionId == R.id.btn_xgramProfileShare) {
      share(false);
    }
  }

  /** Opens the chat's message search: going back to the chat when it is the previous page, opening it otherwise. */
  private void xgramSearchChat () {
    ViewController<?> previous = previousStackItem();
    if (previous instanceof MessagesController && previous.getChatId() == chat.id) {
      final MessagesController messages = (MessagesController) previous;
      messages.addOneShotFocusListener(() -> messages.onMenuItemPressed(R.id.menu_btn_search, null));
      navigateBack();
      return;
    }
    final BaseActivity activity = context();
    tdlib.ui().openChat(this, chat, new TdlibUi.ChatOpenParameters().keepStack().removeDuplicates().xgramSkipDriveRouting().after(chatId -> UI.post(() -> {
      ViewController<?> current = activity.navigation().getCurrentStackItem();
      if (current instanceof MessagesController && current.getChatId() == chatId) {
        final MessagesController messages = (MessagesController) current;
        messages.addOneShotFocusListener(() -> messages.onMenuItemPressed(R.id.menu_btn_search, null));
      }
    })));
  }

  private void buildCells () {
    xgramHasActions = false;
    if (xgramTopicId != 0 && !isEditing()) {
      xgramBuildTopicCells();
      return;
    }
    switch (mode) {
      case Mode.USER:
      case Mode.SECRET: {
        buildUserCells();
        break;
      }
      case Mode.SUPERGROUP:
      case Mode.GROUP: {
        buildGroupCells();
        break;
      }
      case Mode.CHANNEL: {
        buildChannelCells();
        break;
      }

      case Mode.EDIT_GROUP:
      case Mode.EDIT_CHANNEL:
      case Mode.EDIT_SUPERGROUP:
      case Mode.EDIT_BOT_USER: {
        buildEditCells();
        break;
      }
    }
  }

  // User cells

  private TextWrapper aboutWrapper;
  private TdApi.FormattedText currentAbout;

  private static int getTextWidth (int width) {
    return Math.max(0, width - Screen.dp(73f) - Screen.dp(17f));
  }

  private boolean setDescription (String text) {
    TdApi.TextEntity[] entities = Td.findEntities(text, (e) -> !Td.isBotCommand(e.type));
    return setDescription(new TdApi.FormattedText(text, entities));
  }

  private boolean setDescription (TdApi.FormattedText text) {
    if (Td.isEmpty(text)) {
      if (canEditDescription()) {
        text = TD.toFormattedText(Lang.getString(TD.isBot(user) ? R.string.BotInfo : R.string.Description), false);
      } else {
        text = null;
      }
    }
    if (this.currentAbout == null || !Td.equalsTo(this.currentAbout, text)) {
      currentAbout = text;
      if (text != null) {
        // TODO: custom emoji support
        aboutWrapper = new TextWrapper(tdlib, text, Paints.robotoStyleProvider(15f), TextColorSets.Regular.NORMAL, new TdlibUi.UrlOpenParameters().sourceChat(getChatId()), null);
        aboutWrapper.addTextFlags(Text.FLAG_CUSTOM_LONG_PRESS | (Lang.rtl() ? Text.FLAG_ALIGN_RIGHT : 0));
        aboutWrapper.prepare(getTextWidth(Screen.currentWidth()));
      } else {
        aboutWrapper = null;
      }
      return true;
    }
    return false;
  }

  /*private SettingItem newMembersListItem () {
    return new SettingItem(SettingItem.TYPE_MEMBERS_LIST, R.id.membersList, 0, 0);
  }*/

  private ListItem newInviteLinkItem () {
    return new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_inviteLink, R.drawable.baseline_link_24, R.string.PrimaryInviteLinkMenu);
  }

  private ListItem newNotificationItem () {
    return new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_notifications, R.drawable.baseline_notifications_24, R.string.Notifications);
  }

  private ListItem newBirthdateItem () {
    return new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_birthdate, R.drawable.baseline_cake_variant_24, R.string.Birthdate);
  }

  private ListItem newUsernameItem () {
    if (isEditing()) {
      return null;
    }
    TdApi.Usernames usernames = tdlib.chatUsernames(chat);
    if (usernames == null || !Td.hasUsername(usernames)) {
      return null;
    }
    if (!tdlib.isUserChat(chat) || tdlib.isBotChat(chat)) {
      String url = tdlib.tMeUrl(usernames, true);
      return new ListItem(ListItem.TYPE_INFO_MULTILINE, R.id.btn_username, R.drawable.baseline_alternate_email_24, url, false);
    } else {
      return new ListItem(ListItem.TYPE_INFO_MULTILINE, R.id.btn_username, R.drawable.baseline_alternate_email_24, R.string.Username);
    }
  }

  private ListItem newPhoneItem () {
    return new ListItem(ListItem.TYPE_INFO_SETTING, R.id.btn_phone, R.drawable.baseline_phone_24, R.string.PhoneMobile);
  }

  private ListItem newDescriptionItem () {
    return new ListItem(ListItem.TYPE_INFO_MULTILINE, R.id.btn_description, R.drawable.baseline_info_24, TD.isBot(user) ? R.string.BotInfo : isUserMode() ? R.string.UserBio : R.string.Description);
  }

  /** XGram: a user's profile shows the ID as its last top row, so rows added later go before it. */
  private boolean xgramPeerIdLast;

  /** XGram: the ID row is shown and comes before the other top rows (chats; a user's ID comes last). */
  private boolean xgramPeerIdLeads () {
    return !xgramPeerIdLast && Settings.instance().showPeerIds() && baseAdapter.indexOfViewById(R.id.btn_peer_id) != -1;
  }

  private ListItem newPeerIdItem () {
    // XGram M3E: with the Telegram X icons, a Material "badge" glyph in place of the custom "ID" letters
    final int icon = com.fahadali.xgram.appearance.XgramExpressive.isEnabled() && com.fahadali.xgram.appearance.XgramIconPack.current() == com.fahadali.xgram.appearance.XgramIconPack.PACK_TELEGRAM_X ? R.drawable.xgram_m3e_s4_badge_24 : R.drawable.baseline_identifier_24;
    return new ListItem(ListItem.TYPE_INFO_SETTING, R.id.btn_peer_id, icon, R.string.PeerId);
  }

  private ListItem newEncryptionKeyItem () {
    return new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_encryptionKey, R.drawable.baseline_vpn_key_24, R.string.EncryptionKey);
  }

  private boolean needPhoneCell () {
    return user.isContact || user.isMutualContact || TD.hasPhoneNumber(user);
  }

  private void buildUserCells () {
    ArrayList<ListItem> items = new ArrayList<>(15);

    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET));
    xgramAddActions(items);

    int addedCount = 0;
    // XGram: a user's ID goes last (after username, birthday, bio and phone, as official Telegram puts the
    // important rows first); a 10-digit ID on top read like a phone number
    xgramPeerIdLast = true;

    if (Td.hasUsername(user)) {
      final ListItem usernameItem = newUsernameItem();
      if (usernameItem != null) {
        if (addedCount > 0) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        }
        items.add(usernameItem);
        addedCount++;
      }
    }

    if (userFull != null) {
      if (userFull.birthdate != null) {
        if (addedCount > 0) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        }
        items.add(newBirthdateItem());
        addedCount++;
      }
      if (!Td.isEmpty(userFull.bio) || (userFull.botInfo != null && !StringUtils.isEmpty(userFull.botInfo.shortDescription))) {
        if (addedCount > 0) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        }
        items.add(newDescriptionItem());
        addedCount++;
      }
    }

    if (!TD.isBot(user)) {
      if (needPhoneCell()) {
        if (addedCount > 0) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        }
        items.add(newPhoneItem());
        addedCount++;
      }
      if (mode == Mode.SECRET && TD.hasEncryptionKey(secretChat)) {
        if (addedCount > 0) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        }
        items.add(newEncryptionKeyItem());
        addedCount++;
      }
    }

    if (Settings.instance().showPeerIds()) {
      if (addedCount > 0) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
      }
      items.add(newPeerIdItem());
      addedCount++;
    }

    this.baseHeaderItemCount = addedCount;
    boolean isMe = tdlib.isSelfUserId(user.id);

    if (addedCount != 0) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      if (!isMe) {
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      }
    }

    if (!isMe) {
      items.add(newNotificationItem());
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }

    addMediaItems(items);

    baseAdapter.setItems(items, false);
  }

  @WorkerThread
  private void prepareFullCells (final TdApi.UserFullInfo userFull) {
    setDescription();
  }

  private void addFullCells (TdApi.UserFullInfo userFull) {
    checkBirthdate();
    checkDescription();
    xgramCheckBusiness();
    checkGroupsInCommon();

    /*if (userFull.commonChatCount > 0) {
      int index = baseAdapter.indexOfViewById(R.id.btn_notifications);
      if (index != -1) {
        baseAdapter.getItems().add(++index, new SettingItem(SettingItem.TYPE_SEPARATOR));
        baseAdapter.getItems().add(index + 1, newCommonGroupsCell());
        baseAdapter.notifyItemRangeInserted(index, 2);
        onItemsHeightProbablyChanged();
      }
    }*/

    checkUserButtons();
  }

  private void checkUserButtons () {
    xgramUpdateActions();
    if (headerView != null && !isEditing()) {
      headerView.updateButtonAlpha(getMenuId(), R.id.menu_btn_call, BuildConfig.CALLS_AVAILABLE && (userFull.canBeCalled || userFull.hasPrivateCalls) ? 1f : 0f);
    }
  }

  private SharedChatsController getCommonChatsController (@SharedChatsController.Mode int mode) {
    ArrayList<SharedBaseController<?>> controllers = getControllers();
    final int count = controllers.size();
    for (int i = count - 1; i >= 0; i--) {
      SharedBaseController<?> c = controllers.get(i);
      if (c instanceof SharedChatsController && ((SharedChatsController) c).getMode() == mode) {
        return (SharedChatsController) c;
      }
    }
    return null;
  }

  private SharedMembersController getMembersController () {
    ArrayList<SharedBaseController<?>> controllers = getControllers();
    final int count = controllers.size();
    for (int i = count - 1; i >= 0; i--) {
      SharedBaseController<?> c = controllers.get(i);
      if (c instanceof SharedMembersController) {
        TdApi.SupergroupMembersFilter filter = ((SharedMembersController) c).getSpecificFilter();
        if (filter != null && filter.getConstructor() == TdApi.SupergroupMembersFilterRecent.CONSTRUCTOR) {
          return (SharedMembersController) c;
        }
      }
    }
    return null;
  }

  private void checkGroupsInCommon () {
    if (isEditing()) {
      return;
    }
    final boolean needGroups = userFull != null && userFull.groupInCommonCount > 0;
    final SharedChatsController existingGroupsController = getCommonChatsController(SharedChatsController.Mode.GROUPS_IN_COMMON);
    boolean hasGroups = existingGroupsController != null;
    if (needGroups != hasGroups) {
      if (needGroups) {
        SharedChatsController c = new SharedChatsController(context, tdlib);
        addControllerTab(c);
      } else {
        removeControllerTab(existingGroupsController);
      }
    }
  }

  private void checkPhone () {
    int index = baseAdapter.indexOfViewById(R.id.btn_phone);
    boolean hadPhone = index != -1;
    boolean hasPhone = needPhoneCell();
    if (hadPhone != hasPhone) {
      if (hadPhone) {
        removeTopItem(index);
      } else {
        index = 0;
        if (xgramPeerIdLeads()) {
          index++;
        }
        if (baseAdapter.indexOfViewById(R.id.btn_username) != -1) {
          index++;
        }
        if (baseAdapter.indexOfViewById(R.id.btn_description) != -1) {
          index++;
        }
        addTopItem(newPhoneItem(), index); // after peer_id, username, description
      }
    } else if (hasPhone) {
      updateValuedItem(R.id.btn_phone);
    }
  }

  // Any

  private void updateValuedItem (int id) {
    if (baseRecyclerView.getItemAnimator() != null && false) {
      baseAdapter.updateItemById(id);
    } else {
      baseAdapter.updateValuedSettingById(id);
    }
    if (id == R.id.btn_description) {
      onItemsHeightProbablyChanged(); // height probably changed
    }
  }

  private void addTopItem (ListItem item, int index) {
    index = Math.min(baseHeaderItemCount, index);
    final int start = xgramInfoStart();
    if (baseHeaderItemCount == 0) {
      baseAdapter.getItems().add(start, item);
      baseAdapter.getItems().add(start + 1, new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      baseAdapter.getItems().add(start + 2, new ListItem(ListItem.TYPE_SHADOW_TOP));
      baseAdapter.notifyItemRangeInserted(start, 3);
    } else if (index == 0) {
      baseAdapter.getItems().add(start, item);
      baseAdapter.getItems().add(start + 1, new ListItem(item.getViewType() == ListItem.TYPE_RADIO_SETTING ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SEPARATOR));
      baseAdapter.notifyItemRangeInserted(start, 2);
    } else {
      int targetIndex = start + Math.max(0, index * 2 - 1);
      baseAdapter.getItems().add(targetIndex, new ListItem(item.getViewType() == ListItem.TYPE_RADIO_SETTING ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SEPARATOR));
      baseAdapter.getItems().add(targetIndex + 1, item);
      baseAdapter.notifyItemRangeInserted(targetIndex, 2);
    }
    baseHeaderItemCount++;
    onItemsHeightProbablyChanged();
  }

  private void removeTopItem (int index) {
    if (index == -1) {
      return;
    }
    baseHeaderItemCount--;
    ListItem removedItem = baseAdapter.getItems().remove(index); // item itself
    if (baseHeaderItemCount == 0) {
      baseAdapter.getItems().remove(index); // shadow bottom
      baseAdapter.getItems().remove(index); // shadow top
      baseAdapter.notifyItemRangeRemoved(index, 3);
    } else if (index == xgramInfoStart()) {
      baseAdapter.getItems().remove(index); // bottom separator
      baseAdapter.notifyItemRangeRemoved(index, 2);
    } else {
      baseAdapter.getItems().remove(index - 1); // top separator
      baseAdapter.notifyItemRangeRemoved(index - 1, 2);

      index--;
      if (index >= 0 && index < baseAdapter.getItems().size()) {
        boolean useFullSeparator = removedItem.getViewType() == ListItem.TYPE_MEMBERS_LIST;
        ListItem nextItem = baseAdapter.getItems().get(index);
        int viewType = nextItem.getViewType();
        int desiredViewType = useFullSeparator ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SEPARATOR;
        if (viewType != desiredViewType && (viewType == ListItem.TYPE_SEPARATOR || viewType == ListItem.TYPE_SEPARATOR_FULL)) {
          nextItem.setViewType(desiredViewType);
          baseAdapter.notifyItemChanged(index);
        }
      }
    }
    onItemsHeightProbablyChanged();
  }

  private static ViewPagerTopView.Item newItem (SharedBaseController<?> c) {
    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // XGram: Material 3 Expressive tabs as in the chat list: a sentence case titleSmall label in the pill, no icon
      return new ViewPagerTopView.Item(c.getName().toString(), 0, null);
    }
    return new ViewPagerTopView.Item(
      Lang.uppercase(c.getName().toString()),
      c.getIcon(),
      null
    );
  }

  private void checkChannelMembers () {
    if (xgramTopicId != 0) {
      return;
    }
    final boolean needMembers = supergroupFull != null && supergroupFull.canGetMembers;
    final SharedMembersController existingMembersController = getMembersController();
    final boolean hasMembers = (existingMembersController != null);
    if (needMembers != hasMembers) {
      if (needMembers) {
        SharedMembersController c = new SharedMembersController(context, tdlib)
          .setSpecificFilter(new TdApi.SupergroupMembersFilterRecent());
        controllers.add(c);
        registerController(c);
        pagerAdapter.notifyItemInserted(controllers.size() - 1);
        topCellView.getTopView().addItem(newItem(c));
      } else {
        int i = controllers.indexOf(existingMembersController);
        if (i == -1) {
          return;
        }
        ViewController<?> c = controllers.remove(i);
        unregisterController(c);
        topCellView.getTopView().removeLastItem();
        pagerAdapter.notifyItemRemoved(i);
        c.destroy();
      }
      pagerAdapter.notifyDataSetChanged();
    }
  }

  private void removeMembersItemIfNeeded () {
    if (mode == Mode.SUPERGROUP) {
      removeTopItem(baseAdapter.indexOfViewById(R.id.membersList));
    }
  }

  private void addInviteLink () {
    int index = baseAdapter.indexOfViewById(R.id.btn_inviteLink);
    if (index == -1) {
      addTopItem(newInviteLinkItem(), baseHeaderItemCount);
    }
  }

  private void removeInviteLink () {
    removeTopItem(baseAdapter.indexOfViewById(R.id.btn_inviteLink));
  }

  private String getDescriptionValue () {
    if (userFull != null) {
      return !Td.isEmpty(userFull.bio) ? userFull.bio.text : userFull.botInfo != null && !StringUtils.isEmpty(userFull.botInfo.shortDescription) ? userFull.botInfo.shortDescription : "";
    }
    if (supergroupFull != null) {
      return !StringUtils.isEmpty(supergroupFull.description) ? supergroupFull.description : "";
    }
    if (groupFull != null) {
      return !StringUtils.isEmpty(groupFull.description) ? groupFull.description : "";
    }
    return null;
  }

  private boolean hasDescription () {
    return !StringUtils.isEmpty(getDescriptionValue());
  }

  private boolean setDescription () {
    if (userFull != null) {
      if (!Td.isEmpty(userFull.bio)) {
        return setDescription(userFull.bio);
      }
      if (userFull.botInfo != null) {
        return setDescription(userFull.botInfo.shortDescription);
      }
      return setDescription("");
    }
    if (supergroupFull != null) {
      return setDescription(supergroupFull.description);
    }
    if (groupFull != null) {
      return setDescription(groupFull.description);
    }
    return false;
  }

  private void checkBirthdate () {
    if (isEditing()) {
      return;
    }
    int foundIndex = baseAdapter.indexOfViewById(R.id.btn_birthdate);
    boolean hadBirthdate = foundIndex != -1;
    boolean hasBirthdate = userFull != null && userFull.birthdate != null;
    if (hadBirthdate != hasBirthdate) {
      if (hadBirthdate) {
        removeTopItem(foundIndex);
      } else {
        int index = 0;
        if (xgramPeerIdLeads()) {
          index++;
        }
        if (baseAdapter.indexOfViewById(R.id.btn_username) != -1) {
          index++;
        }
        addTopItem(newBirthdateItem(), index); // after peer_id, username
      }
    } else if (hasBirthdate) {
      updateValuedItem(R.id.btn_birthdate);
    }
  }

  private void checkDescription () {
    if (isEditing() || xgramTopicId != 0)
      return;
    int foundIndex = baseAdapter.indexOfViewById(R.id.btn_description);
    boolean hadDescription = foundIndex != -1;
    boolean hasDescription = hasDescription() || canEditDescription();
    if (hadDescription != hasDescription) {
      if (hadDescription) {
        removeTopItem(foundIndex);
      } else {
        ListItem descriptionItem = newDescriptionItem();
        setDescription();

        int index = 0;
        if (xgramPeerIdLeads()) {
          index++;
        }
        if (baseAdapter.indexOfViewById(R.id.btn_username) != -1) {
          index++;
        }
        if (baseAdapter.indexOfViewById(R.id.btn_birthdate) != -1) {
          index++;
        }
        addTopItem(descriptionItem, index); // after peer_id, username, birthdate
      }
    } else if (hasDescription) {
      if (setDescription()) {
        updateValuedItem(R.id.btn_description);
      }
    }
  }

  /** XGram: a Telegram Business account's opening hours and location, after the bio, like official Telegram. */
  private void xgramCheckBusiness () {
    if (isEditing() || xgramTopicId != 0 || !isUserMode()) {
      return;
    }
    final TdApi.BusinessInfo info = userFull != null ? userFull.businessInfo : null;
    xgramToggleTopItem(R.id.btn_xgramBusinessHours, com.fahadali.xgram.business.XgramBusinessProfile.hasHours(info), R.drawable.baseline_access_time_24, R.string.XgramBusinessHours);
    xgramToggleTopItem(R.id.btn_xgramBusinessLocation, com.fahadali.xgram.business.XgramBusinessProfile.hasLocation(info), R.drawable.baseline_location_on_24, R.string.XgramBusinessLocation);
    // XGram: profile music (Telegram), the first song; its row opens them all
    xgramToggleTopItem(R.id.btn_xgramProfileMusic, userFull != null && userFull.firstProfileAudio != null, R.drawable.baseline_music_note_24, R.string.XgramProfileMusic);
    xgramCheckPersonalChannel();
  }

  private long xgramPersonalChannelRequested;

  /** XGram, as Telegram: the person's channel as the first row (its photo, name, subscribers and latest post). */
  private void xgramCheckPersonalChannel () {
    final long chatId = userFull != null ? userFull.personalChatId : 0;
    final int found = baseAdapter.indexOfViewById(R.id.btn_xgramPersonalChannel);
    if (chatId == 0) {
      if (found != -1) {
        removeTopItem(found);
      }
      return;
    }
    final TdApi.Chat channel = tdlib.chat(chatId);
    if (channel == null) {
      if (xgramPersonalChannelRequested != chatId) {
        xgramPersonalChannelRequested = chatId;
        tdlib.send(new TdApi.GetChat(chatId), (result, error) -> runOnUiThreadOptional(() -> {
          if (result != null && tdlib.chat(chatId) != null) {
            xgramCheckPersonalChannel();
          }
        }));
      }
      return;
    }
    final TGFoundChat data = new TGFoundChat(tdlib, null, chatId, false);
    final String status = String.valueOf(tdlib.status().chatStatus(chatId));
    final String post = channel.lastMessage != null ? TD.getTextFromMessageSpoilerless(channel.lastMessage) : null;
    data.setForcedSubtitle(StringUtils.isEmpty(post) ? status : status + " · " + post.replace('\n', ' '));
    if (found == -1) {
      addTopItem(new ListItem(ListItem.TYPE_CHAT_BETTER, R.id.btn_xgramPersonalChannel).setData(data), 0);
    } else {
      baseAdapter.getItems().get(found).setData(data);
      baseAdapter.notifyItemChanged(found);
    }
  }

  /** Adds or removes a valued top row (after peer id, username, birthdate, bio and the rows before it) as it comes and goes. */
  private void xgramToggleTopItem (int id, boolean has, int icon, int title) {
    final int found = baseAdapter.indexOfViewById(id);
    if ((found != -1) != has) {
      if (found != -1) {
        removeTopItem(found);
      } else {
        int index = 0;
        for (int before : new int[] {R.id.btn_xgramPersonalChannel, R.id.btn_peer_id, R.id.btn_username, R.id.btn_birthdate, R.id.btn_description, R.id.btn_xgramBusinessHours}) {
          if (before == id) {
            break;
          }
          if (before == R.id.btn_peer_id && xgramPeerIdLast) {
            continue;
          }
          if (baseAdapter.indexOfViewById(before) != -1) {
            index++;
          }
        }
        addTopItem(new ListItem(ListItem.TYPE_VALUED_SETTING, id, icon, title), index);
      }
    } else if (has) {
      updateValuedItem(id);
    }
  }

  private ListItem newExplicitDiceItem () {
    return new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_useExplicitDice, 0, R.string.UseExplicitDice).setLongId(Settings.SETTING_FLAG_EXPLICIT_DICE);
  }

  private int testerLevel = Tdlib.TesterLevel.UNKNOWN;

  private void checkEasterEggs () {
    if (mode != Mode.CHANNEL)
      return;
    long chatId = getChatId();
    if (chatId == Tdlib.TRENDING_STICKERS_CHAT_ID && Config.EXPLICIT_DICE_AVAILABLE) {
      int foundIndex = baseAdapter.indexOfViewById(R.id.btn_useExplicitDice);
      boolean hasEasterEgg = isMember() && testerLevel >= Tdlib.TesterLevel.READER;
      boolean hadEasterEgg = foundIndex != -1;
      if (hadEasterEgg != hasEasterEgg) {
        if (hadEasterEgg) {
          removeTopItem(foundIndex);
        } else {
          int index = 0;
          if (xgramPeerIdLeads()) {
            index++;
          }
          if (baseAdapter.indexOfViewById(R.id.btn_username) != -1) {
            index++;
          }
          addTopItem(newExplicitDiceItem(), index); // after peer_id, username
        }
      }
      if (isMember() && testerLevel == Tdlib.TesterLevel.UNKNOWN) {
        testerLevel = Tdlib.TesterLevel.NONE;
        com.fahadali.xgram.XgramLogs.testerLevel(tdlib, newTesterLevel -> runOnUiThreadOptional(() -> {
          testerLevel = newTesterLevel;
          checkEasterEggs();
        }));
      }
    }
  }

  private void checkUsername () {
    TdApi.Usernames usernames;
    switch (mode) {
      case Mode.USER:
      case Mode.SECRET: {
        usernames = user.usernames;
        break;
      }
      case Mode.CHANNEL:
      case Mode.SUPERGROUP: {
        usernames = supergroup.usernames;
        break;
      }
      default: {
        return;
      }
    }
    int foundIndex = baseAdapter.indexOfViewById(R.id.btn_username);
    boolean hadUsername = foundIndex != -1;
    boolean hasUsername = Td.hasUsername(usernames);
    if (hadUsername != hasUsername) {
      if (hadUsername) {
        removeTopItem(foundIndex);
        switch (mode) {
          case Mode.SUPERGROUP: {
            if (tdlib.canCreateInviteLink(chat)) {
              addInviteLink();
            }
            setHeaderText();
            break;
          }
          case Mode.CHANNEL: {
            if (tdlib.canCreateInviteLink(chat)) {
              addInviteLink();
            }
            break;
          }
        }
      } else {
        ListItem usernameItem = newUsernameItem();
        if (usernameItem != null) {
          int index = 0;
          if (xgramPeerIdLeads()) {
            index++;
          }
          addTopItem(usernameItem, index);

          switch (mode) {
            case Mode.SUPERGROUP: {
              removeMembersItemIfNeeded();
              if (tdlib.canCreateInviteLink(chat)) {
                removeInviteLink();
              }
              setHeaderText();
              break;
            }
            case Mode.CHANNEL: {
              if (tdlib.canCreateInviteLink(chat)) {
                removeInviteLink();
              }
              break;
            }
          }
        }
      }
      checkCanToggleJoinByRequest();
    } else if (hasUsername) {
      updateValuedItem(R.id.btn_username);
    }
  }

  private void checkCanToggleJoinByRequest () {
    int existingPosition = baseAdapter.indexOfViewById(R.id.btn_toggleJoinByRequest);
    boolean couldToggle = existingPosition != -1;
    boolean canToggle = tdlib.canToggleJoinByRequest(chat);
    if (couldToggle != canToggle) {
      if (canToggle) {
        int bestIndex = baseAdapter.indexOfViewById(R.id.btn_channelType);
        if (bestIndex == -1) {
          return;
        }
        ListItem shadowItem = null;
        while (++bestIndex < baseAdapter.getItems().size()) {
          ListItem item = baseAdapter.getItem(bestIndex);
          if (item != null && item.getViewType() == ListItem.TYPE_SHADOW_BOTTOM) {
            shadowItem = item;
            break;
          }
        }
        if (shadowItem == null) {
          return;
        }
        baseAdapter.addItems(bestIndex + 1,
          new ListItem(ListItem.TYPE_SHADOW_TOP),
          new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleJoinByRequest, 0, R.string.ApproveNewMembers, supergroup != null && supergroup.joinByRequest),
          new ListItem(ListItem.TYPE_SHADOW_BOTTOM),
          new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.ApproveNewMembersInfo)
        );
      } else {
        baseAdapter.removeRange(existingPosition - 1, 4);
      }
    } else if (canToggle) {
      baseAdapter.updateValuedSettingByPosition(existingPosition);
    }
  }

  private void checkPrehistory () {
    int index = baseAdapter.indexOfViewById(R.id.btn_prehistoryMode);
    boolean hadPrehistory = index != -1;
    boolean hasPrehistory = tdlib.canToggleAllHistory(chat);
    if (hadPrehistory != hasPrehistory) {
      if (hasPrehistory) {
        int recentIndex = baseAdapter.indexOfViewById(R.id.btn_recentActions);
        if (recentIndex == -1) {
          recentIndex = baseAdapter.indexOfViewById(R.id.belowRecentActions);
        }
        if (recentIndex == -1)
          throw new AssertionError();
        baseAdapter.getItems().add(recentIndex, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        baseAdapter.getItems().add(recentIndex, new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_prehistoryMode, 0, R.string.ChatHistory));
        baseAdapter.notifyItemRangeInserted(recentIndex, 2);
      } else {
        baseAdapter.removeRange(index - 1, 2);
      }
      onItemsHeightProbablyChanged();
    } else if (hasPrehistory) {
      updateValuedItem(R.id.btn_prehistoryMode);
    }
  }

  private void checkEncryptionKey () {
    int index = baseAdapter.indexOfViewById(R.id.btn_encryptionKey);
    boolean hadKey = index != -1;
    boolean hasKey = TD.hasEncryptionKey(secretChat);

    if (hadKey != hasKey) {
      if (hasKey) {
        addTopItem(newEncryptionKeyItem(), baseHeaderItemCount);
      } else {
        removeTopItem(index);
      }
    }
  }

  // Group

  private boolean isPublicGroup () {
    return (mode == Mode.SUPERGROUP || mode == Mode.EDIT_SUPERGROUP) && Td.hasUsername(supergroup);
  }

  private boolean isPublicChannel () {
    return (mode == Mode.CHANNEL || mode == Mode.EDIT_CHANNEL) && Td.hasUsername(supergroup);
  }

  private boolean canManageChat () {
    if (mode == Mode.USER) {
      return TD.canEditBot(user);
    }
    if (tdlib.isDirectMessagesChat(getChatId())) {
      return false;
    }
    if (tdlib.canChangeInfo(chat)) {
      return true;
    }
    if (mode == Mode.CHANNEL || mode == Mode.SUPERGROUP) {
      return TD.isAdmin(supergroup.status);
    }
    return false;
  }

  @Override
  public long getChatId () {
    return chat != null ? chat.id : 0;
  }

  @Nullable
  public TdApi.MessageTopic getTopicId () {
    // XGram: a topic's profile shows the media of that topic.
    return xgramTopicId != 0 ? new TdApi.MessageTopicForum(xgramTopicId) : null;
  }

  // XGram: forum topic profile

  private int xgramTopicId;
  @Nullable private TdApi.ForumTopic xgramTopic;
  @Nullable private String xgramTopicLink;
  @Nullable private com.fahadali.xgram.topics.TopicHeaderIcon xgramTopicIcon;

  public boolean xgramIsTopic () {
    return xgramTopicId != 0;
  }

  private void xgramLoadTopic () {
    TdApi.ForumTopic cached = com.fahadali.xgram.topics.ForumTopicList.peekTopic(tdlib, chat.id, xgramTopicId);
    if (cached != null) {
      xgramTopic = cached;
    }
    tdlib.send(new TdApi.GetForumTopic(chat.id, xgramTopicId), (topic, error) -> runOnUiThreadOptional(() -> {
      if (topic != null) {
        com.fahadali.xgram.topics.XgramTopicMute.onSettings(tdlib, chat.id, topic);
        xgramTopic = topic;
        xgramOnTopicChanged();
      }
    }));
    if (xgramTopicLink == null) {
      tdlib.send(new TdApi.GetForumTopicLink(chat.id, xgramTopicId), (link, error) -> runOnUiThreadOptional(() -> {
        if (link != null) {
          xgramTopicLink = link.link;
          if (baseAdapter != null) {
            baseAdapter.updateValuedSettingById(R.id.btn_xgramTopicLink);
          }
        }
      }));
    }
  }

  /** XGram: the notifications row follows the topic (muted from this page, or from anywhere else). */
  @Override
  public void onForumTopicUpdated (TdApi.UpdateForumTopic update) {
    if (xgramTopicId == 0 || update.chatId != chat.id || update.forumTopicId != xgramTopicId) {
      return;
    }
    runOnUiThreadOptional(() -> {
      TdApi.ForumTopic topic = xgramTopic;
      if (topic == null || update.chatId != chat.id || update.forumTopicId != xgramTopicId) {
        return;
      }
      topic.isPinned = update.isPinned;
      topic.lastReadInboxMessageId = update.lastReadInboxMessageId;
      topic.lastReadOutboxMessageId = update.lastReadOutboxMessageId;
      topic.unreadReactionCount = update.unreadReactionCount;
      topic.unreadPollVoteCount = update.unreadPollVoteCount;
      topic.notificationSettings = update.notificationSettings;
      topic.draftMessage = update.draftMessage;
      // unreadMentionCount is left to the topic list, which lowers it in ghost mode.
      if (baseAdapter != null) {
        baseAdapter.updateValuedSettingById(R.id.btn_notifications);
      }
      xgramUpdateActions();
    });
  }

  private void xgramOnTopicChanged () {
    updateHeader(true);
    if (baseAdapter != null) {
      baseAdapter.updateValuedSettingById(R.id.btn_notifications);
    }
    if (headerView != null) {
      headerView.updateCustomButtons(this, getMenuId());
    }
  }

  private boolean xgramCanEditTopic () {
    return xgramTopic != null && (com.fahadali.xgram.topics.XgramForums.canManageTopics(tdlib, chat.id) || xgramTopic.info.isOutgoing);
  }

  private void xgramSetTopicIcon () {
    if (headerCell == null) {
      return;
    }
    if (xgramTopicIcon == null) {
      xgramTopicIcon = new com.fahadali.xgram.topics.TopicHeaderIcon(headerCell);
    }
    xgramTopicIcon.set(tdlib, xgramTopic != null ? xgramTopic.info : null);
  }

  private void xgramBuildTopicCells () {
    ArrayList<ListItem> items = new ArrayList<>(12);
    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET));
    xgramAddActions(items);
    items.add(new ListItem(ListItem.TYPE_INFO_SETTING, R.id.btn_xgramTopicGroup, R.drawable.baseline_forum_24, R.string.XgramTopicGroup));
    items.add(new ListItem(ListItem.TYPE_SEPARATOR));
    items.add(new ListItem(ListItem.TYPE_INFO_SETTING, R.id.btn_xgramTopicLink, R.drawable.baseline_link_24, R.string.XgramTopicLink));
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    baseHeaderItemCount = 2;
    items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    items.add(newNotificationItem());
    xgramAddTopicsViewRow(items);
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    addMediaItems(items);
    baseAdapter.setItems(items, false);
  }

  /** XGram: in a forum, every member picks how its topics show for them (tabs or list), not only the owner for the group. */
  private void xgramAddTopicsViewRow (ArrayList<ListItem> items) {
    if (chat != null && tdlib.isForum(chat.id)) {
      items.add(new ListItem(ListItem.TYPE_SEPARATOR));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_xgramTopicsView, R.drawable.baseline_forum_24, R.string.XgramTopics));
    }
  }

  @Override
  public int getRootColorId () {
    return ColorId.background;
  }

  private void buildGroupCells () { // MODE_GROUP, MODE_SUPERGROUP
    final boolean isPublic = isPublicGroup();

    ArrayList<ListItem> items = new ArrayList<>(20);

    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET));
    xgramAddActions(items);

    int addedCount = 0;

    if (Settings.instance().showPeerIds()) {
      items.add(newPeerIdItem());
      addedCount++;
    }

    if (isPublic) {
      ListItem usernameItem = newUsernameItem();
      if (usernameItem != null) {
        if (addedCount > 0) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        }
        items.add(usernameItem);
        addedCount++;
      }
    }

    if (tdlib.canCreateInviteLink(chat) && !isPublic) {
      if (addedCount > 0) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
      }
      items.add(newInviteLinkItem());
      addedCount++;
    }

    if (addedCount > 0) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }
    baseHeaderItemCount = addedCount;

    if (addedCount > 0) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    }
    items.add(newNotificationItem());
    xgramAddTopicsViewRow(items);
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

    addMediaItems(items);

    baseAdapter.setItems(items, false);
  }

  @WorkerThread
  private void prepareFullCells (TdApi.BasicGroupFullInfo groupFull) {
    setDescription();
  }

  private void addFullCells (TdApi.BasicGroupFullInfo groupFull) {
    this.groupFull = groupFull;

    checkDescription();

    if (TD.isCreator(group.status)) {
      updateValuedItem(R.id.btn_inviteLink);
    }
  }

  @WorkerThread
  private void prepareSupergroupCells (TdApi.SupergroupFullInfo groupFull) {
    if (!groupFull.description.isEmpty()) {
      setDescription(groupFull.description);
    }
  }

  private void addFullSupergroupCells (TdApi.SupergroupFullInfo channelFull) {
    this.supergroupFull = channelFull;

    checkDescription();
    checkManage();

    if (TD.isCreator(supergroup.status)) {
      updateValuedItem(R.id.btn_inviteLink);
    }

    updateHeader(false);
  }

  // Channel cells

  private void buildChannelCells () {
    boolean isPublic = isPublicChannel();
    ArrayList<ListItem> items = new ArrayList<>(20);

    items.add(new ListItem(ListItem.TYPE_EMPTY_OFFSET));
    xgramAddActions(items);

    int addedCount = 0;

    if (Settings.instance().showPeerIds()) {
      items.add(newPeerIdItem());
      addedCount++;
    }

    if (isPublic) {
      ListItem usernameItem = newUsernameItem();
      if (usernameItem != null) {
        if (addedCount > 0) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR));
        }
        items.add(usernameItem);
        addedCount++;
      }
    }

    /*if (canManageChat()) {
      if (addedCount > 0) {
        items.add(new SettingItem(SettingItem.TYPE_SEPARATOR));
      }
      items.add(newManageItem());
      addedCount++;
    }*/

    if (!isPublic && tdlib.canCreateInviteLink(chat)) {
      if (addedCount > 0) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR));
      }
      items.add(newInviteLinkItem());
      addedCount++;
    }

    if (addedCount > 0) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }
    baseHeaderItemCount = addedCount;

    if (addedCount > 0) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
    }
    items.add(newNotificationItem());
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));

    addMediaItems(items);

    baseAdapter.setItems(items, false);
    checkEasterEggs();
  }

  private void addMediaItems (ArrayList<ListItem> items) {
    if (needTabs()) {
      if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
        // XGram: the same 8dp, but not a group opener, so the segmented list draws no card under the docked tabs
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM, R.id.shadowTop));
      } else {
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP, R.id.shadowTop));
      }
      items.add(new ListItem(ListItem.TYPE_FAKE_PAGER_TOPVIEW));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM, R.id.shadowBottom));
    } else {
      items.add(new ListItem(ListItem.TYPE_FAKE_PAGER_TOPVIEW));
    }
  }

  @WorkerThread
  private void prepareChannelCells (TdApi.SupergroupFullInfo channelFull) {
    if (!channelFull.description.isEmpty()) {
      setDescription(channelFull.description);
    }
  }

  private void checkManage () {
    if (headerView != null) {
      headerView.updateCustomButtons(this, getMenuId());
    }
    /*int index = baseAdapter.indexOfViewById(R.id.btn_manageChat);
    boolean prevCouldManage = index != -1;
    boolean nowCanManage = canManageChat();

    if (prevCouldManage != nowCanManage) {
      if (nowCanManage) {
        addTopItem(newManageItem(), baseHeaderItemCount);
      } else {
        removeTopItem(index);
      }
    } else if (nowCanManage) {
      updateValuedItem(R.id.btn_manageChat);
    }*/
  }

  private void addFullChannelCells (TdApi.SupergroupFullInfo channelFull) {
    this.supergroupFull = channelFull;
    checkDescription();
    checkManage();
    // checkChannelMembers();

    if (tdlib.canCreateInviteLink(chat)) {
      updateValuedItem(R.id.btn_inviteLink);
    }

    updateHeader(false);
  }

  // Edit cells

  private boolean isEditing () {
    switch (mode) {
      case Mode.EDIT_CHANNEL:
      case Mode.EDIT_GROUP:
      case Mode.EDIT_SUPERGROUP:
      case Mode.EDIT_BOT_USER:
        return true;
    }
    return false;
  }

  private interface SupergroupFeatureRunnable {
    void setSupergroupFeatureValue (long supergroupId, @Nullable TdApi.SupergroupFullInfo fullInfo, boolean newValue);
  }

  private void toggleSupergroupGroupFeature (FutureBool currentValue, SupergroupFeatureRunnable runnable, @IdRes int toggleViewId) {
    boolean newValue = !currentValue.getBoolValue();
    if (supergroupFull != null) {
      runnable.setSupergroupFeatureValue(supergroup.id, supergroupFull, newValue);
      baseAdapter.updateValuedSettingById(toggleViewId);
    } else if (mode == Mode.EDIT_GROUP) {
      showConfirm(Lang.getMarkdownString(this, R.string.UpgradeChatPrompt), Lang.getString(R.string.Proceed), () ->
        tdlib.upgradeToSupergroup(chat.id, (oldChatId, newChatId, error) -> {
          if (newChatId != 0) {
            long supergroupId = ChatId.toSupergroupId(newChatId);
            runnable.setSupergroupFeatureValue(supergroupId, supergroupFull, newValue);
            runOnUiThreadOptional(() ->
              baseAdapter.updateValuedSettingById(toggleViewId)
            );
          }
        })
      );
    }
  }

  private void checkConvertToBroadcastGroup () {
    boolean needConvertToBroadcastGroup = tdlib.suggestConvertToBroadcastGroup(chat.id);
    int index = baseAdapter.indexOfViewById(R.id.btn_convertToBroadcastGroup);
    boolean hasConvertToBroadcastGroup = index != -1;
    if (needConvertToBroadcastGroup != hasConvertToBroadcastGroup) {
      if (needConvertToBroadcastGroup) {
        index = baseAdapter.indexOfView(aggressiveAntiSpamItem);
        if (index != -1) {
          index += 3;
          baseAdapter.addItems(index,
            new ListItem(ListItem.TYPE_SHADOW_TOP),
            new ListItem(ListItem.TYPE_SETTING, R.id.btn_convertToBroadcastGroup, 0, R.string.ConvertToBroadcastGroup),
            new ListItem(ListItem.TYPE_SHADOW_BOTTOM),
            new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.pluralBold(R.string.ConvertToBroadcastGroupDesc, tdlib.supergroupSizeMax()))
          );
        }
      } else {
        baseAdapter.removeRange(index - 1, 4);
      }
    }
  }

  private void toggleAggressiveAntiSpam (View v) {
    boolean canToggleAggressiveAntiSpam =
      (supergroupFull != null && supergroupFull.canToggleAggressiveAntiSpam) ||
      (groupFull != null && groupFull.canToggleAggressiveAntiSpam);
    if (canToggleAggressiveAntiSpam) {
      boolean newValue = baseAdapter.toggleView(v);
      aggressiveAntiSpamItem.setSelected(newValue);
      checkDoneButton();
    }
  }

  private void toggleHideMembers (View v) {
    boolean canToggleHideMembers =
      (supergroupFull != null && supergroupFull.canHideMembers) ||
      (groupFull != null && groupFull.canHideMembers);
    if (canToggleHideMembers) {
      boolean newValue = baseAdapter.toggleView(v);
      hideMembersItem.setSelected(newValue);
      checkDoneButton();
    }
  }

  private void toggleJoinByRequests (View v) {
    if (tdlib.canToggleJoinByRequest(chat)) {
      boolean newValue = baseAdapter.toggleView(v);
      toggleJoinByRequestItem.setSelected(newValue);
      checkDoneButton();
    }
  }

  private void toggleContentProtection (View v) {
    if (tdlib.canToggleContentProtection(chat.id)) {
      boolean enabled = baseAdapter.toggleView(v);
      toggleHasProtectionItem.setSelected(enabled);
      checkDoneButton();
    } else {
      context().tooltipManager().builder(((SettingView) v).getToggler()).show(tdlib, isChannel() ? R.string.OnlyOwnerChannel : R.string.OnlyOwnerGroup);
    }
  }

  private void toggleChannelSignatures (View v) {
    if (tdlib.canToggleSignMessages(chat)) {
      boolean newValue = baseAdapter.toggleView(v);
      toggleSignMessagesItem.setSelected(newValue);
      if (newValue) {
        int insertIndex = baseAdapter.indexOfView(toggleSignMessagesItem);
        if (insertIndex != -1) {
          baseAdapter.addItems(insertIndex + 1,
            new ListItem(ListItem.TYPE_SEPARATOR_FULL),
            toggleShowAuthorsItem
          );
        }
      } else {
        int deleteIndex = baseAdapter.indexOfView(toggleShowAuthorsItem);
        if (deleteIndex != -1) {
          baseAdapter.removeRange(deleteIndex - 1, 2);
        }
      }
      // TODO hint
      onItemsHeightProbablyChanged();
      checkDoneButton();
    }
  }

  private void toggleChannelShowAuthors (View v) {
    if (tdlib.canToggleSignMessages(chat)) {
      boolean newValue = baseAdapter.toggleView(v);
      toggleShowAuthorsItem.setSelected(newValue);
      checkDoneButton();
    }
  }

  private void togglePrehistoryMode () {
    boolean currentValue;
    if (supergroupFull != null)
      currentValue = supergroupFull.isAllHistoryAvailable;
    else if (groupFull != null)
      currentValue = false;
    else
      return;
    final ListItem headerItem = new ListItem(ListItem.TYPE_INFO, 0, 0, currentValue ? R.string.ChatHistoryVisibleInfo : R.string.ChatHistoryHiddenInfo, false);
    if (!currentValue && supergroupFull != null && supergroupFull.linkedChatId != 0) {
      headerItem.setString(new SpannableStringBuilder(Lang.getString(R.string.ChatHistoryHiddenInfo))
        .append("\n\n")
        .append(Lang.getStringBold(R.string.ChatHistoryWarnLinkedChannel, tdlib.chatTitle(supergroupFull.linkedChatId))));
    }
    if (groupFull != null)
      headerItem.setString(Lang.plural(R.string.ChatHistoryPartiallyHiddenInfo, 100));
    showSettings(
      new SettingsWrapBuilder(R.id.btn_prehistoryMode)
        .setRawItems(new ListItem[]{
          new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_visible, 0, R.string.ChatHistoryVisible, R.id.btn_prehistoryMode, currentValue),
          new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_hidden, 0, R.string.ChatHistoryHidden, R.id.btn_prehistoryMode, !currentValue)
        })
        .setHeaderItem(headerItem)
        .setOnSettingItemClick((view, settingsId, item, doneButton, settingsAdapter, window) -> {
          boolean visible = settingsAdapter.getCheckIntResults().get(R.id.btn_prehistoryMode) == R.id.btn_visible;
          if (groupFull != null && !visible) {
            headerItem.setString(Lang.plural(R.string.ChatHistoryPartiallyHiddenInfo, 100));
          } else if (!visible && supergroupFull != null && supergroupFull.linkedChatId != 0) {
            headerItem.setString(new SpannableStringBuilder(Lang.getString(R.string.ChatHistoryHiddenInfo))
              .append("\n\n")
              .append(Lang.getStringBold(R.string.ChatHistoryWarnLinkedChannel, tdlib.chatTitle(supergroupFull.linkedChatId))));
          } else {
            headerItem.setString(visible ? R.string.ChatHistoryVisibleInfo : R.string.ChatHistoryHiddenInfo);
          }
          settingsAdapter.updateValuedSettingByPosition(settingsAdapter.indexOfView(headerItem));
        })
        .setIntDelegate((id, result) -> {
          boolean visible = result.get(R.id.btn_prehistoryMode) == R.id.btn_visible;
          if (currentValue != visible) {
            if (groupFull != null) {
              showConfirm(Lang.getMarkdownString(this, R.string.UpgradeChatPrompt), Lang.getString(R.string.Proceed), () ->
                tdlib.upgradeToSupergroup(chat.id, (oldChatId, newChatId, error) -> {
                  if (newChatId != 0) {
                    tdlib.send(new TdApi.ToggleSupergroupIsAllHistoryAvailable(ChatId.toSupergroupId(newChatId), visible), tdlib.typedOkHandler());
                  }
                })
              );
            } else {
              if (supergroupFull != null && supergroupFull.linkedChatId != 0) {
                tdlib.client().send(new TdApi.SetChatDiscussionGroup(0, chat.id), ignored -> tdlib.client().send(new TdApi.ToggleSupergroupIsAllHistoryAvailable(supergroup.id, visible), tdlib.okHandler()));
              } else {
                tdlib.send(new TdApi.ToggleSupergroupIsAllHistoryAvailable(supergroup.id, visible), tdlib.typedOkHandler());
              }
              baseAdapter.updateValuedSettingById(R.id.btn_prehistoryMode);
            }
          }
        })
    );
  }

  private void openEnabledReactions () {
    EditEnabledReactionsController c = new EditEnabledReactionsController(context, tdlib);
    c.setArguments(new EditEnabledReactionsController.Args(chat, EditEnabledReactionsController.TYPE_ENABLED_REACTIONS));
    navigateTo(c);
  }

  private void openChatPermissions () {
    EditRightsController c = new EditRightsController(context, tdlib);
    c.setArguments(new EditRightsController.Args(chat.id));
    navigateTo(c);
  }

  private void openRecentActions () {
    MessagesController c = new MessagesController(context, tdlib);
    c.setArguments(new MessagesController.Arguments(MessagesController.PREVIEW_MODE_EVENT_LOG, null, chat));
    navigateTo(c);
  }

  private void openStats () {
    ChatStatisticsController c = new ChatStatisticsController(context, tdlib);
    c.setArguments(new ChatStatisticsController.Args(chat.id));
    navigateTo(c);
  }

  private void editUsername () {
    EditUsernameController c = new EditUsernameController(context, tdlib);
    c.setArguments(new EditUsernameController.Args(chat.id));
    navigateTo(c);
  }

  private void editLinkedChat () {
    TdApi.Chat linkedChat = supergroupFull != null && supergroupFull.linkedChatId != 0 ? tdlib.chat(supergroupFull.linkedChatId) : null;
    Lang.SpanCreator linkedChatCreator = (target, argStart, argEnd, argIndex, needFakeBold) ->
      new ClickableSpan() {
        @Override
        public void onClick (@NonNull View widget) {
          tdlib.ui().openChat(ProfileController.this, linkedChat, new TdlibUi.ChatOpenParameters().keepStack().removeDuplicates());
        }
      };
    switch (mode) {
      case Mode.EDIT_CHANNEL: {
        int size = linkedChat != null ? 3 : 2;
        IntList ids = new IntList(size);
        StringList strings = new StringList(size);
        IntList icons = new IntList(size);

        CharSequence info;
        if (linkedChat != null) {
          ids.append(R.id.btn_delete);
          strings.append(R.string.ChannelGroupRemove);
          icons.append(R.drawable.baseline_remove_circle_24);
          info = Lang.getString(R.string.ChannelGroupInfo2, linkedChatCreator,
            tdlib.chatTitle(linkedChat)
          );
        } else {
          info = Lang.getString(R.string.ChannelGroupInfo);
        }

        ids.append(R.id.btn_search);
        icons.append(R.drawable.baseline_search_24);
        strings.append(R.string.ChannelGroupExisting);

        ids.append(R.id.btn_new);
        icons.append(R.drawable.baseline_group_add_24);
        strings.append(R.string.ChannelGroupNew);

        showOptions(info, ids.get(), strings.get(), size == 3 ? new int[]{OptionColor.RED, OptionColor.NORMAL, OptionColor.NORMAL} : null, icons.get(), (v, id) -> {
          if (id == R.id.btn_delete) {
            if (linkedChat != null) {
              showConfirm(Lang.getString(R.string.UnlinkGroupConfirm, linkedChatCreator, tdlib.chatTitle(linkedChat)), Lang.getString(R.string.UnlinkGroupDone), R.drawable.baseline_remove_circle_24, OptionColor.RED, () ->
                tdlib.client().send(new TdApi.SetChatDiscussionGroup(chat.id, 0), tdlib.okHandler())
              );
            }
          } else if (id == R.id.btn_search) {
            PeopleController c = new PeopleController(context, tdlib);
            c.setArguments(new PeopleController.Args(PeopleController.MODE_DISCUSSION_GROUPS).setGroupSelectListener((context, group) -> {
              linkGroup(context, group.getChatId(), true);
              return true;
            }));
            navigateTo(c);
          } else if (id == R.id.btn_new) {
            CreateGroupController.Callback callback = new CreateGroupController.Callback() {
              @Override
              public boolean onGroupCreated (CreateGroupController context, TdApi.Chat chat) {
                linkGroup(context, chat.id, false);
                return true;
              }

              @Override
              public boolean forceSupergroupChat () {
                return true;
              }
            };
              /*ContactsController c = new ContactsController(context, tdlib);
              c.initWithMode(ContactsController.MODE_NEW_GROUP);
              c.setGroupCreationCallback();*/
            ArrayList<TGUser> users = new ArrayList<>();
            users.add(new TGUser(tdlib, tdlib.myUser()));
            CreateGroupController c = new CreateGroupController(context, tdlib);
            c.setGroupCreationCallback(callback);
            c.setMembers(users);
            navigateTo(c);
          }
          return true;
        }, null);
        break;
      }
      case Mode.EDIT_SUPERGROUP: {
        if (linkedChat == null)
          return;
        CharSequence info = Lang.getString(R.string.GroupChannelInfo, linkedChatCreator, tdlib.chatTitle(linkedChat));
        showOptions(info, new int[]{R.id.btn_delete, R.id.btn_cancel}, new String[]{Lang.getString(R.string.GroupChannelUnlink), Lang.getString(R.string.Cancel)}, new int[]{OptionColor.RED, OptionColor.NORMAL}, new int[]{R.drawable.baseline_remove_circle_24, R.drawable.baseline_cancel_24}, (v, id) -> {
          if (id == R.id.btn_delete) {
            showConfirm(Lang.getString(R.string.UnlinkChannelConfirm, linkedChatCreator, tdlib.chatTitle(linkedChat)), Lang.getString(R.string.UnlinkChannelDone), R.drawable.baseline_remove_circle_24, OptionColor.RED, () ->
              tdlib.client().send(new TdApi.SetChatDiscussionGroup(0, chat.id), tdlib.okHandler())
            );
          }
          return true;
        }, null);
        break;
      }
    }
  }

  private void linkGroup (ViewController<?> context, long selectedChatId, boolean needPrompt) {
    boolean isPublic = tdlib.chatPublic(chat.id);
    boolean isLinkedPublic = tdlib.chatPublic(selectedChatId);

    tdlib.cache().supergroupFull(ChatId.toSupergroupId(selectedChatId), selectedFullInfo -> {
      Runnable doneAct = () -> {
        RunnableLong act = chatId -> {
          tdlib.client().send(new TdApi.ToggleSupergroupIsAllHistoryAvailable(ChatId.toSupergroupId(chatId), true), ignored ->
            tdlib.client().send(new TdApi.SetChatDiscussionGroup(chat.id, chatId), tdlib.okHandler())
          );
          context.navigateBack();
        };
        if (ChatId.isBasicGroup(selectedChatId)) {
          tdlib.client().send(new TdApi.UpgradeBasicGroupChatToSupergroupChat(selectedChatId), result -> {
            switch (result.getConstructor()) {
              case TdApi.Chat.CONSTRUCTOR:
                tdlib.ui().post(() -> act.runWithLong(((TdApi.Chat) result).id));
                break;
              case TdApi.Error.CONSTRUCTOR:
                UI.showError(result);
                break;
            }
          });
        } else if (selectedFullInfo != null) {
          long currentChatId = selectedFullInfo.linkedChatId;
          tdlib.ui().post(() -> {
            if (currentChatId != 0) {
              showConfirm(Lang.getString(R.string.LinkGroupConfirmOverride, (target, argStart, argEnd, argIndex, needFakeBold) -> new ClickableSpan() {
                @Override
                public void onClick (@NonNull View widget) {
                  tdlib.ui().openChat(ProfileController.this, argIndex == 0 ? selectedChatId : currentChatId, new TdlibUi.ChatOpenParameters().keepStack().removeDuplicates());
                }
              }, tdlib.chatTitle(selectedChatId), tdlib.chatTitle(currentChatId)), Lang.getString(R.string.LinkGroupConfirmOverrideDone), R.drawable.baseline_remove_circle_24, OptionColor.RED, () -> {
                act.runWithLong(selectedChatId);
              });
            } else {
              act.runWithLong(selectedChatId);
            }
          });
        }
      };
      if (!needPrompt) {
        doneAct.run();
        return;
      }
      CharSequence prompt = Lang.getString(R.string.LinkGroupConfirm, (target, argStart, argEnd, argIndex, needFakeBold) -> new ClickableSpan() {
        @Override
        public void onClick (@NonNull View widget) {
          if (argIndex == 0) {
            tdlib.ui().openChat(ProfileController.this, selectedChatId, new TdlibUi.ChatOpenParameters().keepStack().removeDuplicates());
          } else {
            tdlib.ui().openChat(ProfileController.this, chat.id, new TdlibUi.ChatOpenParameters().keepStack().removeDuplicates());
          }
        }
      }, tdlib.chatTitle(selectedChatId), tdlib.chatTitle(chat.id));
      SpannableStringBuilder b = prompt instanceof SpannableStringBuilder ? (SpannableStringBuilder) prompt : new SpannableStringBuilder(prompt);
      if (!isPublic || !isLinkedPublic) {
        if (isPublic) {
          b.append("\n\n").append(Lang.getMarkdownString(this, R.string.LinkGroupConfirmWarnPrivateGroup));
        } else {
          b.append("\n\n").append(Lang.getMarkdownString(this, R.string.LinkGroupConfirmWarnPrivateChannel));
        }
      }
      if (selectedFullInfo != null && !selectedFullInfo.isAllHistoryAvailable) {
        b.append("\n\n").append(Lang.getMarkdownString(this, R.string.LinkGroupConfirmWarnPreHistory));
      }
      showOptions(b, new int[]{R.id.btn_done, R.id.btn_cancel}, new String[]{Lang.getString(R.string.LinkGroupConfirmDone), Lang.getString(R.string.Cancel)}, new int[]{OptionColor.BLUE, OptionColor.NORMAL}, new int[]{R.drawable.baseline_link_24, R.drawable.baseline_cancel_24}, (optionView, optionId) -> {
        if (optionId == R.id.btn_done) {
          doneAct.run();
        }
        return true;
      });
    });
  }

  private @Nullable
  ListItem chatTitleItem, chatDescriptionItem;

  private boolean hasUnsavedChanges () {
    return
      (chatTitleItem != null && !StringUtils.equalsOrBothEmpty(chat.title, chatTitleItem.getStringValue())) ||
      (chatDescriptionItem != null && !StringUtils.equalsOrBothEmpty(getDescriptionValue(), chatDescriptionItem.getStringValue())) ||
      hasTtlChanges() ||
      hasSlowModeChanges() ||
      hasAggressiveAntiSpamChanges() ||
      hasHideMembersChanges() ||
      hasContentProtectionChanges() ||
      hasJoinByRequestChanges() ||
      hasSignMessagesChanges() ||
      hasShowAuthorsChanges();
  }

  private boolean hasSlowModeChanges () {
    int originalSlowMode = supergroupFull != null ? supergroupFull.slowModeDelay : 0;
    return slowModeItem != null && originalSlowMode != TdConstants.SLOW_MODE_OPTIONS[slowModeItem.getSliderValue()];
  }

  private boolean hasAggressiveAntiSpamChanges () {
    boolean originalValue = supergroupFull != null && supergroupFull.hasAggressiveAntiSpamEnabled;
    return aggressiveAntiSpamItem != null && originalValue != aggressiveAntiSpamItem.isSelected();
  }

  private boolean hasHideMembersChanges () {
    boolean originalValue = supergroupFull != null && supergroupFull.hasHiddenMembers;
    return hideMembersItem != null && originalValue != hideMembersItem.isSelected();
  }

  private boolean hasContentProtectionChanges () {
    boolean originalValue = chat.hasProtectedContent;
    return toggleHasProtectionItem != null && originalValue != toggleHasProtectionItem.isSelected();
  }

  private boolean hasJoinByRequestChanges () {
    boolean originalValue = supergroup != null && supergroup.joinByRequest;
    return toggleJoinByRequestItem != null && originalValue != toggleJoinByRequestItem.isSelected();
  }

  private boolean hasSignMessagesChanges () {
    boolean originalValue = supergroup != null && supergroup.signMessages;
    return toggleSignMessagesItem != null && originalValue != toggleSignMessagesItem.isSelected();
  }

  private boolean hasShowAuthorsChanges () {
    boolean originalValue = supergroup != null && supergroup.showMessageSender;
    return toggleShowAuthorsItem != null && originalValue != toggleShowAuthorsItem.isSelected();
  }

  private boolean hasTtlChanges () {
    int originalSlowMode = chat != null ? chat.messageAutoDeleteTime : 0;
    return ttlItem != null && originalSlowMode != TdConstants.CHAT_TTL_OPTIONS[ttlItem.getSliderValue()];
  }

  @Override
  public boolean onDoneClick (View v) {
    applyChatChanges();
    return false; // mode == Mode.EDIT_GROUP && !TD.isCreator(group.status);
  }

  private void modifyEditTextImpl (ListItem item, ViewGroup parent, MaterialEditTextGroup editText) {
    final int itemId = item.getId();
    if (itemId == R.id.title) {
      editText.getEditText().setImeOptions(EditorInfo.IME_ACTION_DONE);
      editText.getEditText().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    } else if (itemId == R.id.description) {
      editText.getEditText().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
      Views.setSingleLine(editText.getEditText(), false);
      editText.setMaxLength(TdConstants.MAX_CHANNEL_DESCRIPTION_LENGTH);
    }
  }

  private void checkDoneButton () {
    setDoneVisible(hasUnsavedChanges());
  }

  private void applyChatChanges () {
    applyChatChanges(false);
  }

  private void applyChatChanges (boolean force) {
    if (inProgress) {
      return;
    }

    if (!hasUnsavedChanges()) {
      return;
    }

    boolean hasSlowModeChanges = hasSlowModeChanges();
    boolean hasTtlChanges = hasTtlChanges();
    boolean hasAggressiveAntiSpamChanges = hasAggressiveAntiSpamChanges();
    boolean hasHideMembersChanges = hasHideMembersChanges();
    boolean hasContentProtectionChanges = hasContentProtectionChanges();
    boolean hasJoinByRequestChanges = hasJoinByRequestChanges();
    boolean hasSignMessagesChanges = hasSignMessagesChanges();
    boolean hasShowAuthorsChanges = hasShowAuthorsChanges();

    if (!force && (hasSlowModeChanges || hasAggressiveAntiSpamChanges || hasHideMembersChanges || hasJoinByRequestChanges || hasSignMessagesChanges || hasShowAuthorsChanges) && ChatId.isBasicGroup(chat.id)) {
      showConfirm(Lang.getMarkdownString(this, R.string.UpgradeChatPrompt), Lang.getString(R.string.Proceed), () -> applyChatChanges(true));
      return;
    }

    final ArrayList<TdApi.Function<?>> changes = new ArrayList<>(3);

    final String newTitle = chatTitleItem != null ? chatTitleItem.getStringValue() : null;
    if (chatTitleItem != null) {
      if (!StringUtils.equalsOrBothEmpty(chat.title, newTitle)) {
        if (StringUtils.isEmptyOrBlank(newTitle)) {
          UI.showToast(R.string.ChatTitleEmpty, Toast.LENGTH_SHORT);
          return;
        }
        if (mode == Mode.EDIT_BOT_USER) {
          changes.add(new TdApi.SetBotName(tdlib.chatUserId(chat.id), "", newTitle));
        } else {
          changes.add(new TdApi.SetChatTitle(chat.id, newTitle));
        }
      }
    }
    final String newDescription = chatDescriptionItem != null ? chatDescriptionItem.getStringValue() : null;
    if (chatDescriptionItem != null) {
      if (!StringUtils.equalsOrBothEmpty(getDescriptionValue(), chatDescriptionItem.getStringValue())) {
        if (mode == Mode.EDIT_BOT_USER) {
          changes.add(new TdApi.SetBotInfoShortDescription(tdlib.chatUserId(chat.id), "", newDescription));
        } else {
          changes.add(new TdApi.SetChatDescription(chat.id, newDescription));
        }
      }
    }

    if (hasSlowModeChanges) {
      changes.add(new TdApi.SetChatSlowModeDelay(chat.id, TdConstants.SLOW_MODE_OPTIONS[slowModeItem.getSliderValue()]));
    }

    if (hasTtlChanges) {
      changes.add(new TdApi.SetChatMessageAutoDeleteTime(chat.id, TdConstants.CHAT_TTL_OPTIONS[ttlItem.getSliderValue()]));
    }

    if (hasContentProtectionChanges) {
      changes.add(new TdApi.ToggleChatHasProtectedContent(chat.id, toggleHasProtectionItem.isSelected()));
    }

    if (hasJoinByRequestChanges) {
      changes.add(new TdApi.ToggleSupergroupJoinByRequest(ChatId.toSupergroupId(chat.id), toggleJoinByRequestItem.isSelected(), supergroupFull.guardBotUserId, false /*TODO*/));
    }

    if (hasAggressiveAntiSpamChanges) {
      changes.add(new TdApi.ToggleSupergroupHasAggressiveAntiSpamEnabled(ChatId.toSupergroupId(chat.id), aggressiveAntiSpamItem.isSelected()));
    }

    if (hasHideMembersChanges) {
      changes.add(new TdApi.ToggleSupergroupHasHiddenMembers(ChatId.toSupergroupId(chat.id), hideMembersItem.isSelected()));
    }

    if (hasSignMessagesChanges || hasShowAuthorsChanges) {
      boolean signMessages = toggleSignMessagesItem.isSelected();
      boolean showAuthors = signMessages && toggleShowAuthorsItem.isSelected();
      changes.add(new TdApi.ToggleSupergroupSignMessages(ChatId.toSupergroupId(chat.id), signMessages, showAuthors));
    }

    if (changes.isEmpty()) {
      return;
    }

    setDoneVisible(true);
    setInProgress(true);

    Runnable act = () -> {
      final int[] signal = new int[2];

      final Client.ResultHandler resultHandler = object -> {
        signal[0]++;
        switch (object.getConstructor()) {
          case TdApi.Ok.CONSTRUCTOR: {
            signal[1]++;
            break;
          }
          case TdApi.Error.CONSTRUCTOR: {
            runOnUiThreadOptional(() -> {
              showDoneError(TD.toErrorString(object));
            });
            break;
          }
        }
        if (signal[0] == changes.size()) {
          runOnUiThreadOptional(() -> {
            setInProgress(false);
            if (signal[1] == changes.size()) {
              navigateBack();
            }
          });
        }
      };

      for (TdApi.Function<?> function : changes) {
        tdlib.client().send(function, resultHandler);
      }
    };

    if (hasSlowModeChanges && ChatId.isBasicGroup(chat.id)) {
      tdlib.upgradeToSupergroup(chat.id, (fromChatId, toChatId, error) -> {
        if (error != null) {
          runOnUiThreadOptional(() -> {
            showDoneError(TD.toErrorString(error));
            setInProgress(false);
          });
        } else {
          for (TdApi.Function<?> function : changes) {
            switch (function.getConstructor()) {
              case TdApi.SetChatDescription.CONSTRUCTOR:
                ((TdApi.SetChatDescription) function).chatId = toChatId;
                break;
              case TdApi.SetChatTitle.CONSTRUCTOR:
                ((TdApi.SetChatTitle) function).chatId = toChatId;
                break;
              case TdApi.SetChatSlowModeDelay.CONSTRUCTOR:
                ((TdApi.SetChatSlowModeDelay) function).chatId = toChatId;
                break;
              default:
                throw new UnsupportedOperationException(function.toString());
            }
          }
          act.run();
        }
      });
    } else {
      act.run();
    }
  }

  private void showDoneError (CharSequence text) {
    context.tooltipManager().builder(doneButton).show(this, tdlib, R.drawable.baseline_error_24, text);
  }

  private DoneButton doneButton;

  private boolean isDoneVisible;

  private void setDoneVisible (boolean isVisible) {
    if (this.isDoneVisible != isVisible) {
      this.isDoneVisible = isVisible;
      if (doneButton == null) {
        doneButton = new DoneButton(context());
        doneButton.setId(R.id.btn_done);
        doneButton.setOnClickListener(this);
        contentView.addView(doneButton);
      }
      doneButton.setIsVisible(isVisible, true);
    }
  }

  private boolean inProgress;

  private void setInProgress (boolean inProgress) {
    if (this.inProgress != inProgress) {
      this.inProgress = inProgress;
      setStackLocked(inProgress);
      doneButton.setInProgress(inProgress);
    }
  }

  private ListItem slowModeItem, slowModeDescItem;
  private ListItem aggressiveAntiSpamItem, hideMembersItem,
    toggleJoinByRequestItem, toggleHasProtectionItem, toggleSignMessagesItem, toggleShowAuthorsItem;
  private ListItem ttlItem, ttlDescItem;

  private void buildEditCells () {
    ArrayList<ListItem> items = new ArrayList<>();

    if (tdlib.canChangeInfo(chat) || TD.canEditBot(user)) {
      @StringRes int titleRes, descRes;
      switch (mode) {
        case Mode.EDIT_CHANNEL:
          titleRes = R.string.ChannelName;
          descRes = R.string.Description;
          break;
        case Mode.EDIT_SUPERGROUP:
        case Mode.EDIT_GROUP:
          titleRes = R.string.GroupName;
          descRes = R.string.Description;
          break;
        case Mode.EDIT_BOT_USER:
          titleRes = R.string.BotName;
          descRes = R.string.BotInfo;
          break;
        default:
          throw new IllegalStateException();
      }
      if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
        // XGram M3E: the 96dp avatar picker on the page, then the name and description fields as one group
        items.add(new ListItem(ListItem.TYPE_CUSTOM - XGRAM_R6B6_HERO_TYPE, R.id.xgram_r6b6_avatarHero));
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      }
      chatTitleItem = new ListItem(ListItem.TYPE_EDITTEXT_WITH_PHOTO, R.id.title, 0, titleRes)
        .setStringValue(chat.title)
        .setInputFilters(new InputFilter[]{
          new CodePointCountFilter(TdConstants.MAX_CHAT_TITLE_LENGTH),
          new EmojiFilter(),
          new CharacterStyleFilter()
        })
        .setOnEditorActionListener(new EditBaseController.SimpleEditorActionListener(EditorInfo.IME_ACTION_DONE, this));
      items.add(chatTitleItem);

      chatDescriptionItem = new ListItem(ListItem.TYPE_EDITTEXT_CHANNEL_DESCRIPTION, R.id.description, 0, descRes).setStringValue(getDescriptionValue()).setInputFilters(new InputFilter[]{
        new CodePointCountFilter(TdConstants.MAX_CHANNEL_DESCRIPTION_LENGTH),
        new EmojiFilter(),
        new CharacterStyleFilter()
      });
      items.add(chatDescriptionItem);

      baseAdapter.setLockFocusOn(this, false);
      baseAdapter.setTextChangeListener((id, item, v) -> {
        // item.setStringValue(text);
        if (id == R.id.description) {
          // onItemsHeightProbablyChanged();
        }
        checkDoneButton();
      });
      baseAdapter.setHeightChangeListener((view, newHeight) -> {
        if (newHeight != 0) {
          fakeChannelDesc = view;
          onItemsHeightProbablyChanged();
        }
      });
    } else {
      TGFoundChat displayChat = new TGFoundChat(tdlib, null, chat.id, false);
      items.add(new ListItem(ListItem.TYPE_CHAT_BETTER).setData(displayChat));
    }
    items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM, R.id.shadowMiddle));

    TdApi.ChatMemberStatus myStatus = tdlib.chatStatus(chat.id);

    int itemCount = 0;
    if (canSetUsername()) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      if (mode == Mode.EDIT_BOT_USER) {
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_channelType, R.drawable.baseline_link_24, R.string.EditBotUsername));
      } else {
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_channelType, 0, mode == Mode.EDIT_CHANNEL ? R.string.ChannelLink : R.string.GroupLink));
      }
      itemCount++;
    }
    if (canChangeInfo() && supergroupFull != null && (mode == Mode.EDIT_CHANNEL || (mode == Mode.EDIT_SUPERGROUP && supergroupFull.linkedChatId != 0))) {
      items.add(new ListItem(itemCount > 0 ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SHADOW_TOP));
      items.add(newLinkedChatItem());
      itemCount++;
    }
    if (tdlib.canManageInviteLinks(chat)) {
      items.add(new ListItem(itemCount > 0 ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_manageInviteLinks, 0, R.string.InviteLinkManage));
      if (chat.pendingJoinRequests != null && chat.pendingJoinRequests.totalCount > 0) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_manageJoinRequests, 0, R.string.InviteLinkRequests));
      }
      itemCount++;
    }
    if (itemCount > 0) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
    }

    if (tdlib.canToggleJoinByRequest(chat)) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.add(toggleJoinByRequestItem = new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleJoinByRequest, 0, R.string.ApproveNewMembers, supergroup != null && supergroup.joinByRequest));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.ApproveNewMembersInfo));
    }

    boolean added = false;

    if (tdlib.canToggleSignMessages(chat)) {
      items.add(new ListItem(added ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SHADOW_TOP));
      items.add(toggleSignMessagesItem = new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleSignatures, 0, R.string.ChannelSignMessages, supergroup.signMessages));
      toggleShowAuthorsItem = new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleShowAuthors, 0, R.string.ChannelShowAuthors, supergroup.showMessageSender);
      if (supergroup.signMessages) {
        items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
        items.add(toggleShowAuthorsItem);
      }
      added = true;
    }
    if (tdlib.canToggleContentProtection(chat.id) || (myStatus != null && TD.isAdmin(myStatus))) {
      items.add(new ListItem(added ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SHADOW_TOP));
      items.add(toggleHasProtectionItem = new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleProtection, 0, R.string.RestrictSaving, chat.hasProtectedContent));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, mode == Mode.EDIT_CHANNEL ? R.string.RestrictSavingChannelHint : R.string.RestrictSavingGroupHint));
      added = false;
    }
    if (tdlib.canToggleAllHistory(chat)) {
      items.add(new ListItem(added ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_prehistoryMode, 0, R.string.ChatHistory));
      added = true;
    }
    if (!isChannel() && mode != Mode.EDIT_BOT_USER) {
      items.add(new ListItem(added ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_chatPermissions, 0, R.string.ChatPermissions));
      added = true;
    }

    if (mode == Mode.EDIT_BOT_USER) {
      items.add(new ListItem(added ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_botDescription, R.drawable.dotvhs_baseline_help_24, R.string.EditBotDescription));
      if (userFull.botInfo != null) {
        if (userFull.botInfo.editDescriptionMediaLink != null) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_botEdit, R.drawable.baseline_image_24, R.string.EditBotDescriptionMedia)
            .setData(userFull.botInfo.editDescriptionMediaLink));
        }
        if (userFull.botInfo.editCommandsLink != null) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_botEdit, R.drawable.dotvhs_baseline_command_24, R.string.EditBotCommands)
            .setData(userFull.botInfo.editCommandsLink));
        }
        if (userFull.botInfo.editSettingsLink != null) {
          items.add(new ListItem(ListItem.TYPE_SEPARATOR_FULL));
          items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_botEdit, R.drawable.dotvhs_baseline_settings_24, R.string.EditBotSettings)
            .setData(userFull.botInfo.editSettingsLink));
        }
      }
      added = true;
    }

    if (tdlib.canChangeInfo(chat)) {
      items.add(new ListItem(added ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_enabledReactions, 0, R.string.EnabledReactions));
      added = true;
    }

    if (supergroupFull != null && supergroupFull.canGetStatistics) {
      items.add(new ListItem(added ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_viewStatistics, 0, R.string.ViewStats));
      added = true;
    }
    boolean hasActions = false;

    if (supergroup != null && TD.isAdmin(myStatus) && !supergroup.isDirectMessagesGroup) { // TODO server: recent actions for basic groups?
      items.add(new ListItem(added ? ListItem.TYPE_SEPARATOR_FULL : ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_recentActions, 0, R.string.EventLog));
      added = true;
      hasActions = true;
    }
    if (added)
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM, R.id.belowRecentActions));
    if (hasActions) {
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, mode == Mode.EDIT_CHANNEL ? R.string.RecentActionsChannelHint : R.string.RecentActionsGroupHint));
    } else if (mode == Mode.EDIT_BOT_USER) {
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, TD.makeClickable(Lang.getMarkdownStringSecure(this, R.string.EditBotHint)), false));
    }

    if ((supergroupFull != null && supergroupFull.canToggleAggressiveAntiSpam) || (groupFull != null && groupFull.canToggleAggressiveAntiSpam && tdlib.canUpgradeChat(chat.id))) {
      boolean aggressiveAntiSpamEnabled = supergroupFull != null && supergroupFull.hasAggressiveAntiSpamEnabled;
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.add(aggressiveAntiSpamItem = new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleAggressiveAntiSpam, 0, R.string.AggressiveAntiSpam, aggressiveAntiSpamEnabled));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.AggressiveAntiSpamDesc));
    }

    if (com.fahadali.xgram.topics.XgramForums.canToggleTopics(tdlib, chat, supergroupFull)) {
      // XGram: turn topics on or off and pick their layout, like official Telegram.
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_VALUED_SETTING_COMPACT, R.id.btn_xgramTopicsMode, 0, R.string.XgramTopics));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.XgramTopicsDesc));
    }

    if (tdlib.suggestConvertToBroadcastGroup(chat.id)) {
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_convertToBroadcastGroup, 0, R.string.ConvertToBroadcastGroup));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, Lang.pluralBold(R.string.ConvertToBroadcastGroupDesc, tdlib.supergroupSizeMax())));
    }

    if ((supergroupFull != null && supergroupFull.canHideMembers) || (groupFull != null && groupFull.canHideMembers && tdlib.canUpgradeChat(chat.id))) {
      boolean membersHidden = supergroupFull != null && supergroupFull.hasHiddenMembers;
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      items.add(hideMembersItem = new ListItem(ListItem.TYPE_RADIO_SETTING, R.id.btn_toggleHideMembers, 0, R.string.HideMembers, membersHidden));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(new ListItem(ListItem.TYPE_DESCRIPTION, 0, 0, R.string.HideMembersDesc));
    }

    if (tdlib.canEditSlowMode(chat.id)) {
      int slowModeValue = supergroupFull != null ? supergroupFull.slowModeDelay : 0;
      items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, R.string.SlowMode));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      String[] sliderValues = new String[TdConstants.SLOW_MODE_OPTIONS.length];
      int sliderValueIndex = -1;
      for (int i = 0; i < sliderValues.length; i++) {
        int sliderOption = TdConstants.SLOW_MODE_OPTIONS[i];
        if (sliderOption == 0) {
          sliderValues[i] = Lang.getString(R.string.SlowModeOff);
        } else {
          sliderValues[i] = TdlibUi.getDuration(sliderOption, TimeUnit.SECONDS, TdlibUi.DURATION_MODE_SHORT);
        }
        if (sliderOption == slowModeValue) {
          sliderValueIndex = i;
        }
      }
      if (sliderValueIndex == -1) {
        sliderValueIndex = slowModeValue == 0 ? 0 : 1;
      }
      items.add(slowModeItem = new ListItem(ListItem.TYPE_SLIDER, R.id.btn_slowMode).setSliderInfo(sliderValues, sliderValueIndex));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(slowModeDescItem = new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_slowModeDescription, 0, getSlowModeDescription(slowModeValue), false));
    }

    if (tdlib.canDeleteMessages(chat.id) && !ChatId.isSecret(chat.id)) {
      final int ttlValue = chat != null ? chat.messageAutoDeleteTime : 0;
      final boolean isChannel = isChannel();
      items.add(new ListItem(ListItem.TYPE_HEADER, 0, 0, isChannel ? R.string.ChannelTtl : R.string.ChatTtl));
      items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
      String[] sliderValues = new String[TdConstants.CHAT_TTL_OPTIONS.length];
      int sliderValueIndex = -1;
      for (int i = 0; i < sliderValues.length; i++) {
        int sliderOption = TdConstants.CHAT_TTL_OPTIONS[i];
        if (sliderOption == 0) {
          sliderValues[i] = Lang.getString(isChannel ? R.string.ChannelTtlOff : R.string.ChatTtlOff);
        } else {
          sliderValues[i] = Lang.getDuration(sliderOption);
        }
        if (sliderOption == ttlValue) {
          sliderValueIndex = i;
        }
      }
      if (sliderValueIndex == -1) {
        sliderValueIndex = ttlValue == 0 ? 0 : 1;
      }
      items.add(ttlItem = new ListItem(ListItem.TYPE_SLIDER, R.id.btn_chatTtl).setSliderInfo(sliderValues, sliderValueIndex));
      items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      items.add(ttlDescItem = new ListItem(ListItem.TYPE_DESCRIPTION, R.id.btn_chatTtlDescription, 0, getTtlDescription(ttlValue, isChannel), false));
    }

    if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
      // XGram M3E: a leading icon on every row, and deleting the chat as a destructive tile at the end
      for (ListItem item : items) {
        xgramEditIcon(item);
      }
      if (toggleShowAuthorsItem != null) {
        xgramEditIcon(toggleShowAuthorsItem);
      }
      if (mode != Mode.EDIT_BOT_USER && canDestroyChat()) {
        items.add(new ListItem(ListItem.TYPE_SHADOW_TOP));
        items.add(new ListItem(ListItem.TYPE_SETTING, R.id.btn_destroyChat, R.drawable.baseline_delete_forever_24, isChannel() ? R.string.XgramR6B6DeleteChannel : R.string.XgramR6B6DeleteGroup)
          .setTextColorId(ColorId.textNegative)
          .setDrawModifier(new com.fahadali.xgram.appearance.XgramM3Sessions.ErrorIconModifier(R.drawable.baseline_delete_forever_24, com.fahadali.xgram.appearance.XgramM3Sessions.ICON_TOP_SETTING)));
        items.add(new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
      }
    }

    if (mode != Mode.EDIT_BOT_USER) {
      addMediaItems(items);
    }
    baseAdapter.setItems(items, false);

    if (tdlib.canInviteUsers(chat)) {
      requestInviteLinks(TD.isCreator(myStatus));
    }
  }

  /** XGram M3E: the leading icon of an edit page row (Telegram X's rows have none); nothing with Expressive design off. */
  private ListItem xgramEditIcon (ListItem item) {
    if (!com.fahadali.xgram.appearance.XgramExpressive.isEnabled() || item.getIconResource() != 0) {
      return item;
    }
    final int id = item.getId();
    int icon = 0;
    if (id == R.id.btn_channelType) {
      icon = R.drawable.baseline_link_24;
    } else if (id == R.id.btn_linkedChat) {
      icon = mode == Mode.EDIT_CHANNEL ? R.drawable.baseline_forum_24 : R.drawable.baseline_bullhorn_24;
    } else if (id == R.id.btn_manageInviteLinks) {
      icon = R.drawable.baseline_add_link_24;
    } else if (id == R.id.btn_manageJoinRequests) {
      icon = R.drawable.baseline_person_add_24;
    } else if (id == R.id.btn_toggleJoinByRequest) {
      icon = R.drawable.baseline_group_add_24;
    } else if (id == R.id.btn_toggleSignatures) {
      icon = R.drawable.baseline_create_24;
    } else if (id == R.id.btn_toggleShowAuthors) {
      icon = R.drawable.baseline_account_circle_24;
    } else if (id == R.id.btn_toggleProtection) {
      icon = R.drawable.baseline_security_24;
    } else if (id == R.id.btn_prehistoryMode) {
      icon = R.drawable.baseline_history_24;
    } else if (id == R.id.btn_chatPermissions) {
      icon = R.drawable.baseline_vpn_key_24;
    } else if (id == R.id.btn_enabledReactions) {
      icon = R.drawable.baseline_emoticon_24;
    } else if (id == R.id.btn_viewStatistics) {
      icon = R.drawable.baseline_bar_chart_24;
    } else if (id == R.id.btn_recentActions) {
      icon = R.drawable.baseline_assignment_24;
    } else if (id == R.id.btn_toggleAggressiveAntiSpam) {
      icon = R.drawable.baseline_policy_24;
    } else if (id == R.id.btn_xgramTopicsMode) {
      icon = R.drawable.baseline_forum_24;
    } else if (id == R.id.btn_convertToBroadcastGroup) {
      icon = R.drawable.baseline_bullhorn_24;
    } else if (id == R.id.btn_toggleHideMembers) {
      icon = R.drawable.baseline_group_24;
    }
    if (icon != 0) {
      item.setIconRes(icon);
    }
    return item;
  }

  private void requestInviteLinks (boolean owner) {
    Runnable update = () -> baseAdapter.updateValuedSettingById(R.id.btn_manageInviteLinks);

    inviteLinksCount = 0;
    inviteLinksRevokedCount = 0;

    if (owner) {
      tdlib.client().send(new TdApi.GetChatInviteLinkCounts(chat.id), object3 -> {
        if (object3.getConstructor() == TdApi.ChatInviteLinkCounts.CONSTRUCTOR) {
          runOnUiThreadOptional(() -> {
            for (TdApi.ChatInviteLinkCount count : ((TdApi.ChatInviteLinkCounts) object3).inviteLinkCounts) {
              inviteLinksCount += count.inviteLinkCount;
              inviteLinksRevokedCount += count.revokedInviteLinkCount;
            }

            update.run();
          });
        }
      });
    } else {
      tdlib.client().send(new TdApi.GetChatInviteLinks(chat.id, tdlib.myUserId(), false, 0, null, 1), object -> {
        if (object.getConstructor() == TdApi.ChatInviteLinks.CONSTRUCTOR) {
          inviteLinksCount += ((TdApi.ChatInviteLinks) object).totalCount;
        }

        tdlib.client().send(new TdApi.GetChatInviteLinks(chat.id, tdlib.myUserId(), true, 0, null, 1), object2 -> {
          if (object2.getConstructor() == TdApi.ChatInviteLinks.CONSTRUCTOR) {
            inviteLinksRevokedCount += ((TdApi.ChatInviteLinks) object2).totalCount;
          }

          runOnUiThreadOptional(update);
        });
      });
    }
  }

  public void onInviteLinkCountChanged (int totalActive, int totalRevoked) {
    inviteLinksCount = totalActive;
    inviteLinksRevokedCount = totalRevoked;
    baseAdapter.updateValuedSettingById(R.id.btn_manageInviteLinks);
  }

  @Override
  public void onChatPendingJoinRequestsChanged (long chatId, TdApi.ChatJoinRequestsInfo pendingJoinRequests) {
    tdlib.ui().post(() -> {
      if (getChatId() == chatId) {
        int idxLinks = baseAdapter.indexOfViewById(R.id.btn_manageInviteLinks);
        int idxRequests = baseAdapter.indexOfViewById(R.id.btn_manageJoinRequests);

        if ((pendingJoinRequests == null || pendingJoinRequests.totalCount == 0) && idxRequests != -1) {
          baseAdapter.removeRange(idxRequests - 1, 2);
        } else if (pendingJoinRequests != null && pendingJoinRequests.totalCount > 0 && idxRequests == -1 && idxLinks != -1) {
          baseAdapter.addItems(idxLinks + 1, new ListItem(ListItem.TYPE_SEPARATOR_FULL), xgramEditIcon(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_manageJoinRequests, 0, R.string.InviteLinkRequests)));
        } else {
          baseAdapter.updateValuedSettingById(R.id.btn_manageJoinRequests);
        }
      }
    });
  }

  private static CharSequence getSlowModeDescription (int seconds) {
    if (seconds == 0) {
      return Lang.getString(R.string.SlowModeDisabled);
    } else if (TimeUnit.SECONDS.toHours(seconds) > 0) {
      return Lang.pluralBold(R.string.SlowModeHours, TimeUnit.SECONDS.toHours(seconds));
    } else if (TimeUnit.SECONDS.toMinutes(seconds) > 0) {
      return Lang.pluralBold(R.string.SlowModeMinutes, TimeUnit.SECONDS.toMinutes(seconds));
    } else {
      return Lang.pluralBold(R.string.SlowModeSeconds, seconds);
    }
  }

  private static CharSequence getTtlDescription (int seconds, boolean isChannel) {
    if (seconds == 0) {
      return Lang.getString(isChannel ? R.string.ChannelTtlDisabled : R.string.ChatTtlDisabled);
    } else {
      return Lang.getStringBold(isChannel ? R.string.ChannelTtlEnabled : R.string.ChatTtlEnabled, Lang.getDuration(seconds));
    }
  }

  private void processEditContentChanged (TdApi.Supergroup updatedSupergroup) {
    this.supergroup = updatedSupergroup;
    checkCanToggleJoinByRequest();
    baseAdapter.updateValuedSettingById(R.id.btn_toggleProtection);

    switch (mode) {
      case Mode.EDIT_SUPERGROUP: {
        baseAdapter.updateValuedSettingById(R.id.btn_channelType);
        baseAdapter.updateValuedSettingById(R.id.btn_linkedChat);
        checkPrehistory();
        break;
      }
      case Mode.EDIT_CHANNEL: {
        baseAdapter.updateValuedSettingById(R.id.btn_toggleSignatures);
        baseAdapter.updateValuedSettingById(R.id.btn_linkedChat);
        baseAdapter.updateValuedSettingById(R.id.btn_channelType);
        break;
      }
    }
  }

  private ListItem newLinkedChatItem () {
    return xgramEditIcon(new ListItem(ListItem.TYPE_VALUED_SETTING, R.id.btn_linkedChat, 0, mode == Mode.EDIT_CHANNEL ? R.string.LinkedGroup : R.string.LinkedChannel)); // XGram M3E: its leading icon
  }

  @Override
  public CharSequence getName () {
    switch (mode) {
      case Mode.EDIT_GROUP:
        return Lang.getString(TD.isCreator(group.status) ? R.string.ManageGroup : TD.isAdmin(group.status) || chat.permissions.canChangeInfo ? R.string.EditGroup : R.string.GroupInfo);
      case Mode.EDIT_SUPERGROUP:
        return Lang.getString(TD.isAdmin(supergroup.status) ? R.string.ManageGroup : chat.permissions.canChangeInfo ? R.string.EditGroup : R.string.GroupInfo);
      case Mode.EDIT_CHANNEL:
        return Lang.getString(R.string.ManageChannel);
      case Mode.EDIT_BOT_USER:
        return Lang.getString(R.string.EditBot);
    }
    return super.getName();
  }

  // Utils

  public boolean isSupergroup () {
    return (mode == Mode.SUPERGROUP || mode == Mode.EDIT_SUPERGROUP);
  }

  public boolean isBasicGroup () {
    return (mode == Mode.GROUP || mode == Mode.EDIT_GROUP);
  }

  public boolean isChannel () {
    return (mode == Mode.CHANNEL || mode == Mode.EDIT_CHANNEL);
  }

  public boolean isCreator () {
    switch (mode) {
      case Mode.GROUP:
      case Mode.EDIT_GROUP: {
        return TD.isCreator(group.status);
      }
      case Mode.SUPERGROUP:
      case Mode.CHANNEL:
      case Mode.EDIT_CHANNEL:
      case Mode.EDIT_SUPERGROUP: {
        return TD.isCreator(supergroup.status);
      }
    }
    return false;
  }

  public boolean isMember () {
    return (mode == Mode.GROUP && !TD.isNotInChat(group.status)) || (mode != Mode.GROUP && !TD.isNotInChat(supergroup.status));
  }

  // UI utils

  public boolean canBanMembers () {
    switch (mode) {
      case Mode.SUPERGROUP:
      case Mode.CHANNEL:
        switch (supergroup.status.getConstructor()) {
          case TdApi.ChatMemberStatusCreator.CONSTRUCTOR:
            return true;
          case TdApi.ChatMemberStatusAdministrator.CONSTRUCTOR:
            return ((TdApi.ChatMemberStatusAdministrator) supergroup.status).rights.canRestrictMembers;
        }
        break;
    }
    return false;
  }

  public boolean canPromoteMembers () {
    switch (mode) {
      case Mode.SUPERGROUP:
      case Mode.CHANNEL:
        switch (supergroup.status.getConstructor()) {
          case TdApi.ChatMemberStatusCreator.CONSTRUCTOR:
            return true;
          case TdApi.ChatMemberStatusAdministrator.CONSTRUCTOR:
            return ((TdApi.ChatMemberStatusAdministrator) supergroup.status).rights.canPromoteMembers;
        }
        break;
      case Mode.GROUP:
        return TD.isCreator(group.status);
    }
    return false;
  }

  public boolean canAddAnyKindOfMembers () {
    TdApi.ChatMemberStatus status = tdlib.chatStatus(chat.id);
    return (status != null && status.getConstructor() != TdApi.ChatMemberStatusLeft.CONSTRUCTOR) && !tdlib.isDirectMessagesChat(chat.id) && (tdlib.canInviteUsers(chat) || canBanMembers() || canPromoteMembers()); // FIXME or not?
  }

  @Override
  public boolean onSenderPick (final ContactsController context, final View view, final TdApi.MessageSender senderId) {
    if (tdlib.isSelfSender(senderId)) {
      // Ignoring current user, as it shouldn't be offered by UI.
      return false;
    }
    addMember(context, view, senderId);
    return false;
  }

  @Override
  public void onSenderConfirm (ContactsController context, TdApi.MessageSender senderId, int option) {
    tdlib.send(new TdApi.SetChatMemberStatus(chat.id, senderId, new TdApi.ChatMemberStatusMember()), tdlib.typedOkHandler());
  }

  private void addMember (View view) {
    if (canAddAnyKindOfMembers() && !isStackLocked()) {
      if (mode == Mode.SUPERGROUP) {
        if (supergroupFull == null) {
          return;
        }
        if (supergroupFull.memberCount >= tdlib.supergroupSizeMax()) {
          context.tooltipManager().builder(view).show(this, tdlib, R.drawable.baseline_error_24, Lang.pluralBold(R.string.ParticipantXLimitReached, tdlib.supergroupSizeMax()));
          return;
        }
      }

      if (!canPromoteMembers() && !canBanMembers()) {
        addMemberImpl(MODE_MEMBER_REGULAR);
        return;
      }

      IntList ids = new IntList(3);
      IntList icons = new IntList(3);
      StringList strings = new StringList(3);

      ids.append(R.id.btn_addMember);
      icons.append(R.drawable.baseline_person_add_24);
      strings.append(R.string.AddMember);

      if (canPromoteMembers()) {
        ids.append(R.id.btn_addAdmin);
        icons.append(R.drawable.baseline_stars_24);
        strings.append(R.string.ChannelAddAdmin);
      }

      if (canBanMembers()) {
        ids.append(R.id.btn_banMember);
        if (mode == Mode.SUPERGROUP) {
          icons.append(R.drawable.baseline_block_24);
          strings.append(R.string.BanMember);
        } else {
          icons.append(R.drawable.baseline_remove_circle_24);
          strings.append(R.string.BanMember);
        }
      }

      showOptions(null, ids.get(), strings.get(), null, icons.get(), (itemView, id) -> {
        if (id == R.id.btn_addMember) {
          addMemberImpl(MODE_MEMBER_REGULAR);
        } else if (id == R.id.btn_addAdmin) {
          addMemberImpl(MODE_MEMBER_ADMIN);
        } else if (id == R.id.btn_banMember) {
          addMemberImpl(MODE_MEMBER_BAN);
        }
        return true;
      });
    }
  }

  private static final int MODE_MEMBER_REGULAR = 0;
  private static final int MODE_MEMBER_ADMIN = 1;
  private static final int MODE_MEMBER_BAN = 2;

  private int currentPickMode;

  private void addMemberImpl (int pickMode) {
    this.currentPickMode = pickMode;
    ContactsController c = new ContactsController(context, tdlib);
    c.initWithMode(ContactsController.MODE_ADD_MEMBER);
    c.setAllowBots(!isChannel() || pickMode == MODE_MEMBER_ADMIN);
    if (!isChannel()) {
      c.setAllowChats(pickMode == MODE_MEMBER_BAN, pickMode == MODE_MEMBER_BAN);
    }
    c.setArguments(new ContactsController.Args(this));
    switch (currentPickMode) {
      case MODE_MEMBER_REGULAR:
        c.setChatTitle(R.string.AddMember, chat.title);
        break;
      case MODE_MEMBER_ADMIN:
        c.setChatTitle(R.string.ChannelAddAdmin, chat.title);
        break;
      case MODE_MEMBER_BAN:
        c.setChatTitle(R.string.BanMember, chat.title);
        break;
    }
    navigateTo(c);
  }

  private void addMember (final ContactsController context, final View view, final TdApi.MessageSender senderId) {
    final int mode = currentPickMode;
    final AtomicReference<TdApi.Object> result = new AtomicReference<>();
    final CancellableRunnable act = new CancellableRunnable() {
      @Override
      public void act () {
        context().hideProgress(false);
        if (!context.isDestroyed()) {
          TdApi.Object object = result.get();
          switch (object.getConstructor()) {
            case TdApi.ChatMember.CONSTRUCTOR: {
              addMember(mode, context, view, (TdApi.ChatMember) object, -1, true);
              break;
            }
            case TdApi.Error.CONSTRUCTOR: {
              context.context()
                .tooltipManager()
                .builder(view)
                .show(context, tdlib, R.drawable.baseline_error_24, TD.toErrorString(object));
              break;
            }
          }
        }
      }
    };
    tdlib.client().send(new TdApi.GetChatMember(chat.id, senderId), object -> {
      result.set(object);
      tdlib.ui().post(act);
    });
  }

  private void addMember (final int mode, final ContactsController context, final View view,
                          final TdApi.ChatMember member, final int forwardLimit,
                          final boolean needConfirm) {
    final Tdlib.ChatMemberStatusChangeCallback callback = (success, error, failedToAddMember) -> tdlib.ui().post(() -> {
      if (success) {
        context.navigateBack();
      } else {
        context.context()
          .tooltipManager()
          .builder(view)
          .show(context, tdlib, R.drawable.baseline_error_24,
            error != null && TD.ERROR_USER_PRIVACY.equals(error.message) ?
              Lang.getString(R.string.errorPrivacyAddMember) :
              TD.toErrorString(error)
          );
      }
    });
    final String memberName = tdlib.senderName(member.memberId);
    TdApi.ChatMemberStatus myStatus = tdlib.chatStatus(chat.id);
    if (myStatus == null) {
      myStatus = isBasicGroup() ? group.status : supergroup.status;
    }
    if (forwardLimit == -1 && (mode == MODE_MEMBER_REGULAR || mode == MODE_MEMBER_ADMIN) && !TD.isMember(member.status, false) && isBasicGroup()) {
      showSettings(new SettingsWrapBuilder(R.id.btn_addMember)
        .addHeaderItem(Lang.getStringBold(mode == MODE_MEMBER_ADMIN ? R.string.AddAdminToTheGroup : R.string.AddToTheGroup, memberName))
        .setRawItems(new ListItem[]{
          new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_forwardLast100, 0, Lang.plural(R.string.ForwardLastXMessages, 100), R.id.btn_addMember, false),
          new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_forwardLast50, 0, Lang.plural(R.string.ForwardLastXMessages, 50), R.id.btn_addMember, true),
          new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_forwardLast15, 0, Lang.plural(R.string.ForwardLastXMessages, 15), R.id.btn_addMember, false),
          new ListItem(ListItem.TYPE_RADIO_OPTION, R.id.btn_addToGroup, 0, R.string.justAdd, R.id.btn_addMember, false)
        }).setIntDelegate((id, result) -> {
          if (id != R.id.btn_addMember) {
            return;
          }
          int chosenForwardCount = 0;
          if (result.size() > 0) {
            final int resultId = result.get(R.id.btn_addMember);
            if (resultId == R.id.btn_forwardLast100) {
              chosenForwardCount = 100;
            } else if (resultId == R.id.btn_forwardLast50) {
              chosenForwardCount = 50;
            } else if (resultId == R.id.btn_forwardLast15) {
              chosenForwardCount = 15;
            }
          }
          addMember(mode, context, view, member, chosenForwardCount, false);
        }).setSaveStr(R.string.AddMemberBtn));
      return;
    }
    switch (mode) {
      case MODE_MEMBER_REGULAR: {
        if (TD.isMember(member.status)) {
          context.context()
            .tooltipManager()
            .builder(view)
            .show(context, tdlib, R.drawable.baseline_info_24,
              Lang.getString(R.string.XIsAlreadyInChat, memberName)
            );
          return;
        }

        if (needConfirm) {
          showOptions(new Options.Builder()
              .info(Lang.getStringBold(isChannel() ? R.string.QAddXToChannel : R.string.AddToTheGroup, memberName))
              .item(new OptionItem(R.id.btn_addMember, Lang.getString(R.string.AddMember), OptionColor.NORMAL, R.drawable.baseline_person_add_24))
              .cancelItem()
              .build(),
            (itemView, id) -> {
              if (id == R.id.btn_addMember) {
                addMember(mode, context, view, member, forwardLimit, false);
              }
              return true;
            }
          );
          return;
        }

        tdlib.setChatMemberStatus(chat.id, member.memberId, new TdApi.ChatMemberStatusMember(), forwardLimit, member.status, callback);
        break;
      }
      case MODE_MEMBER_ADMIN: {
        if (TD.isCreator(member.status) || (TD.isAdmin(member.status) && !((TdApi.ChatMemberStatusAdministrator) member.status).canBeEdited)) {
          context.context()
            .tooltipManager()
            .builder(view)
            .show(context, tdlib, R.drawable.baseline_info_24,
              Lang.getString(R.string.XIsAlreadyAdmin, tdlib.senderName(member.memberId))
            );
          return;
        }

        if (!canBanMembers() && (
          member.status.getConstructor() == TdApi.ChatMemberStatusRestricted.CONSTRUCTOR ||
            member.status.getConstructor() == TdApi.ChatMemberStatusBanned.CONSTRUCTOR
        )) {
          context.context()
            .tooltipManager()
            .builder(view)
            .show(context, tdlib, R.drawable.baseline_error_24,
              Lang.getStringBold(R.string.YouCantPromoteX, memberName)
            );
          return;
        }

        EditRightsController c = new EditRightsController(this.context, this.tdlib);
        c.setArguments(new EditRightsController.Args(chat.id, member.memberId, false, myStatus, member)
          .forwardLimit(forwardLimit)
        );
        context.preventLeavingSearchMode();
        context.navigateTo(c);
        break;
      }
      case MODE_MEMBER_BAN: {
        if (TD.isCreator(member.status) || (TD.isAdmin(member.status) && !((TdApi.ChatMemberStatusAdministrator) member.status).canBeEdited)) {
          context.context()
            .tooltipManager()
            .builder(view)
            .show(context, tdlib, R.drawable.baseline_error_24, Lang.getStringBold(R.string.YouCantBanX, memberName));
          return;
        }
        if (isBasicGroup() || isChannel()) {
          showOptions(Lang.getStringBold(isBasicGroup() ? R.string.MemberCannotJoinGroup : R.string.MemberCannotJoinChannel, memberName), new int[] {R.id.btn_blockSender, R.id.btn_cancel}, new String[]{Lang.getString(R.string.BlockUser), Lang.getString(R.string.Cancel)}, new int[]{OptionColor.RED, OptionColor.NORMAL}, new int[]{R.drawable.baseline_remove_circle_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
            if (id == R.id.btn_blockSender) {
              tdlib.setChatMemberStatus(chat.id, member.memberId, new TdApi.ChatMemberStatusBanned(), member.status, (success, error, failedToAddMember) -> {
                if (success) {
                  context.navigateBack();
                } else
                  context.context()
                    .tooltipManager()
                    .builder(view)
                    .show(context, tdlib, R.drawable.baseline_error_24, TD.toErrorString(error));
              });
            }
            return true;
          });
        } else {
          EditRightsController c = new EditRightsController(this.context, this.tdlib);
          c.setArguments(new EditRightsController.Args(chat.id, member.memberId, true, myStatus, member));
          context.preventLeavingSearchMode();
          context.navigateTo(c);
        }
        break;
      }
    }
  }

  private boolean share (boolean needCopy) {
    String username = getProfileUsername();
    if (!StringUtils.isEmpty(username)) {
      String link = tdlib.tMeUrl(username);
      String name = tdlib.chatTitle(chat, false);
      String exportText;
      int textRes = R.string.ShareTextLink;
      switch (mode) {
        case Mode.USER:
        case Mode.SECRET:
        case Mode.EDIT_BOT_USER:
          exportText = Lang.getString(tdlib.isBotChat(chat) ? R.string.ShareTextBotLink : R.string.ShareTextProfileLink, name, link);
          textRes = R.string.ShareTextProfileLink2;
          break;
        case Mode.GROUP:
        case Mode.EDIT_GROUP:
        case Mode.SUPERGROUP:
        case Mode.EDIT_SUPERGROUP:
          exportText = Lang.getString(R.string.ShareTextChatLink, name, link);
          break;
        case Mode.CHANNEL:
        case Mode.EDIT_CHANNEL:
          exportText = Lang.getString(R.string.ShareTextChannelLink, name, link);
          break;
        default:
          return false;
      }
      String text = Lang.getString(textRes, name, link);
      ShareController c = new ShareController(context, tdlib);
      c.setArguments(new ShareController.Args(text).setShare(exportText, null));
      c.show();
      return true;
    }
    return false;
  }

  private void joinChannel () {
    switch (mode) {
      case Mode.CHANNEL:
      case Mode.SUPERGROUP: {
        tdlib.send(new TdApi.AddChatMember(chat.id, tdlib.myUserId(), 0), tdlib.errorHandler());
        break;
      }
    }
  }

  // Listeners

  @Override
  public void onActivityResult (int requestCode, int resultCode, Intent data) {
    avatarPickerManager.handleActivityResult(requestCode, resultCode, data, AvatarPickerManager.MODE_CHAT, chat, null);
  }

  private void changeProfilePhoto () {
    avatarPickerManager.showMenuForChat(chat, headerCell, !isEditing());
  }

  @Override
  public void performComplexPhotoOpen () {
    if (tdlib.canChangeInfo(chat) || tdlib.canEditBotChat(chat.id)) {
      changeProfilePhoto();
    } else {
      openPhoto();
    }
  }

  private void openPhoto () {
    if (chat.photo != null && !TD.isFileEmpty(chat.photo.small)) {
      MediaViewController.openFromChat(this, chat, headerCell);
    }
  }

  private boolean hasMoreItems () {
    return (canDestroyChat() || canClearHistory()) && !tdlib.isUserChat(chat);
  }

  private boolean canDestroyChat () {
    return chat != null && chat.canBeDeletedForAllUsers;
  }

  private boolean canClearHistory () {
    return isChannel() && tdlib.canClearHistory(getChatId());
  }

  private void destroyChat () {
    if (!canDestroyChat()) {
      return;
    }
    final boolean isChannel = isChannel();
    int memberCount = supergroup != null ? supergroup.memberCount : group.memberCount;
    if (tdlib.chatAvailable(chat)) {
      memberCount--;
    }
    CharSequence msg = memberCount > 0 ? Lang.plural(R.string.DestroyX, memberCount, Lang.boldCreator(), tdlib.chatTitle(getChatId())) : Lang.getStringBold(R.string.DestroyXNoMembers, tdlib.chatTitle(getChatId()));
    showOptions(msg,
      new int[] {R.id.btn_destroyChat, R.id.btn_cancel},
      new String[] {Lang.getString(isChannel ? R.string.DestroyChannel : R.string.DestroyGroup), Lang.getString(R.string.Cancel)},
      new int[] {OptionColor.RED, OptionColor.NORMAL},
      new int[] {R.drawable.baseline_delete_forever_24, R.drawable.baseline_cancel_24},
      (itemView, id) -> {
        if (id == R.id.btn_destroyChat) {
          showOptions(Lang.getString(isChannel ? R.string.DestroyChannelHint : R.string.DestroyGroupHint),
            new int[] {R.id.btn_destroyChat, R.id.btn_cancel},
            new String[] {Lang.getString(isChannel ? R.string.DestroyChannel : R.string.DestroyGroup), Lang.getString(R.string.Cancel)},
            new int[] {OptionColor.RED, OptionColor.NORMAL},
            new int[] {R.drawable.baseline_delete_forever_24, R.drawable.baseline_cancel_24}, (resultItemView, resultId) -> {
            if (resultId == R.id.btn_destroyChat) {
              tdlib.send(new TdApi.DeleteChat(getChatId()), tdlib.typedOkHandler());
              tdlib.ui().exitToChatScreen(this, getChatId());
            }
            return true;
          });
        }
        return true;
      }
    );
  }

  private @Nullable String descriptionLanguage;

  @Override
  public void onClick (View v) {
    final int viewId = v.getId();
    if (viewId == R.id.avatar) {
      changeProfilePhoto();
    } else if (viewId == R.id.btn_destroyChat) {
      destroyChat(); // XGram M3E: the delete row of the edit page
    } else if (viewId == R.id.btn_done) {
      applyChatChanges();
    } else if (viewId == R.id.menu_btn_copy) {
      ViewController<?> c = findCurrentCachedController();
      if (c != null) {
        ((SharedBaseController<?>) c).copyMessages();
      }
    } else if (viewId == R.id.menu_btn_delete) {
      ViewController<?> c = findCurrentCachedController();
      if (c != null) {
        ((SharedBaseController<?>) c).deleteMessages();
      }
    } else if (viewId == R.id.menu_btn_clear) {
      ViewController<?> c = findCurrentCachedController();
      if (c != null) {
        ((SharedBaseController<?>) c).clearMessages();
      }
    } else if (viewId == R.id.menu_btn_view) {
      ViewController<?> c = findCurrentCachedController();
      if (c != null) {
        ((SharedBaseController<?>) c).viewMessages();
      }
    } else if (viewId == R.id.menu_btn_forward) {
      ViewController<?> c = findCurrentCachedController();
      if (c != null) {
        ((SharedBaseController<?>) c).shareMessages();
      }
    } else if (viewId == R.id.btn_phone) {
      tdlib.ui().handleProfileClick(this, v, v.getId(), user, false);
    } else if (viewId == R.id.btn_useExplicitDice) {
      Settings.instance().setNewSetting(((ListItem) v.getTag()).getLongId(), baseAdapter.toggleView(v));
    } else if (viewId == R.id.btn_peer_id) {
      com.fahadali.xgram.chats.XgramIdInfo.show(this, getPeerId(), secretChat == null ? user : null, chat, supergroup); // XGram
    } else if (viewId == R.id.btn_username) {
      boolean canSetUsername = canSetUsername();
      boolean canInviteUsers = chat != null && tdlib.canManageInviteLinks(chat);

      int size = 3;
      if (canSetUsername) size++;
      if (canInviteUsers) size++;

      IntList ids = new IntList(size);
      StringList strings = new StringList(size);
      IntList icons = new IntList(size);

      if (canSetUsername) {
        ids.append(R.id.btn_editUsername);
        strings.append(R.string.edit);
        icons.append(R.drawable.baseline_edit_24);
      }

      if (canInviteUsers) {
        ids.append(R.id.btn_manageInviteLinks);
        strings.append(R.string.InviteLinkManage);
        icons.append(R.drawable.baseline_add_link_24);
      }

      if (canInviteUsers && chat.pendingJoinRequests != null && chat.pendingJoinRequests.totalCount > 0) {
        ids.append(R.id.btn_manageJoinRequests);
        strings.append(R.string.InviteLinkRequests);
        icons.append(R.drawable.baseline_pending_24);
      }

      ids.append(R.id.btn_copyUsername);
      strings.append(R.string.Copy);
      icons.append(R.drawable.baseline_content_copy_24);

      ids.append(R.id.btn_copyLink);
      strings.append(R.string.CopyLink);
      icons.append(R.drawable.baseline_link_24);

      ids.append(R.id.btn_share);
      strings.append(R.string.Share);
      icons.append(R.drawable.baseline_forward_24);

      ids.append(R.id.btn_xgramUsernameQr); // XGram, as Telegram: the profile's QR code
      strings.append(R.string.XgramQrCode);
      icons.append(R.drawable.xt3000_baseline_qrcode_scan_24);

      showOptions("@" + tdlib.chatUsername(chat.id), ids.get(), strings.get(), null, icons.get());
    } else if (viewId == R.id.btn_xgramPersonalChannel && userFull != null && userFull.personalChatId != 0) {
      tdlib.ui().openChat(this, userFull.personalChatId, new TdlibUi.ChatOpenParameters().keepStack()); // XGram: their channel
    } else if (viewId == R.id.btn_xgramProfileMusic && user != null) {
      com.fahadali.xgram.compose.XgramProfileMusic.open(this, user.id); // XGram: profile music
    } else if (viewId == R.id.btn_xgramBusinessHours || viewId == R.id.btn_xgramBusinessLocation) {
      // XGram: the week's hours (copy), or the address (open in a maps app, copy)
      final TdApi.BusinessInfo info = userFull != null ? userFull.businessInfo : null;
      if (info == null) {
        return;
      }
      if (viewId == R.id.btn_xgramBusinessHours) {
        final String week = com.fahadali.xgram.business.XgramBusinessProfile.week(info);
        showOptions(week, new int[] {R.id.btn_copyText}, new String[] {Lang.getString(R.string.Copy)}, null, new int[] {R.drawable.baseline_content_copy_24}, (itemView, id) -> {
          if (id == R.id.btn_copyText) {
            UI.copyText(week, R.string.CopiedText);
          }
          return true;
        });
      } else {
        final String address = com.fahadali.xgram.business.XgramBusinessProfile.address(info);
        showOptions(address, new int[] {R.id.btn_xgramBusinessOpenMap, R.id.btn_copyText}, new String[] {Lang.getString(R.string.XgramBusinessOpenMap), Lang.getString(R.string.Copy)}, null, new int[] {R.drawable.baseline_location_on_24, R.drawable.baseline_content_copy_24}, (itemView, id) -> {
          if (id == R.id.btn_xgramBusinessOpenMap) {
            com.fahadali.xgram.business.XgramBusinessProfile.openMap(this, info);
          } else if (id == R.id.btn_copyText) {
            UI.copyText(address, R.string.CopiedText);
          }
          return true;
        });
      }
    } else if (viewId == R.id.btn_birthdate) {
      TdApi.Birthdate birthdate = userFull != null ? userFull.birthdate : null;
      if (birthdate != null) {
        CharSequence text = Lang.getBirthdate(birthdate, false, tdlib.isSelfUserId(user.id));
        showOptions(text,
          new int[] {R.id.btn_copyText},
          new String[] {Lang.getString(R.string.Copy)},
          null,
          new int[] {R.drawable.baseline_content_copy_24},
          Config.MAX_COPY_TEXT_LINE_COUNT,
          (optionItemView, id) -> {
            if (id == R.id.btn_copyText) {
              UI.copyText(text, R.string.CopiedText);
            }
            return true;
          },
          null
        );
      }
    } else if (viewId == R.id.btn_description) {
      if (canEditDescription() && !hasDescription()) {
        editDescription(false);
        return;
      }
      if (Settings.instance().getChatTranslateMode() != Settings.TRANSLATE_MODE_NONE) {
        LanguageDetector.detectLanguage(context, aboutWrapper.getText(), (lang) -> {
          showDescriptionOptions(true, descriptionLanguage = lang);
        }, (err) -> {
          showDescriptionOptions(true, descriptionLanguage = null);
        });
      } else {
        showDescriptionOptions(false, descriptionLanguage = null);
      }
    } else if (viewId == R.id.btn_notifications && xgramTopicId != 0) {
      if (xgramTopic != null) {
        if (com.fahadali.xgram.topics.XgramForums.isTopicMuted(tdlib, chat.id, xgramTopic)) {
          com.fahadali.xgram.topics.XgramForums.setTopicMuted(tdlib, chat.id, xgramTopic, false);
        } else {
          com.fahadali.xgram.topics.XgramForums.promptMuteTopic(this, chat, xgramTopic);
        }
      }
    } else if (viewId == R.id.btn_xgramTopicGroup) {
      com.fahadali.xgram.topics.XgramForums.openTopicList(this, chat);
    } else if (viewId == R.id.btn_xgramTopicLink) {
      if (xgramTopicLink != null) {
        UI.copyText(xgramTopicLink, R.string.CopiedLink);
      }
    } else if (viewId == R.id.btn_notifications) {
      tdlib.ui().showMuteOptions(this, chat.id, true, null);
    } else if (viewId == R.id.btn_encryptionKey) {
      if (secretChat != null && secretChat.keyHash != null && secretChat.keyHash.length > 0) {
        EncryptionKeyController controller = new EncryptionKeyController(context, tdlib);
        controller.setArguments(new EncryptionKeyController.Args(user.id, secretChat.keyHash));
        navigateTo(controller);
      }
    } else if (viewId == R.id.btn_inviteLink) {
      openInviteLinkMenu();
    } else if (viewId == R.id.btn_manageInviteLinks) {
      openInviteLink();
    } else if (viewId == R.id.btn_manageJoinRequests) {
      openInviteRequestsManage();
    } else if (viewId == R.id.user) {
      TdApi.User user = (TdApi.User) v.getTag();
      if (user != null) {
        tdlib.ui().openPrivateProfile(this, user.id, null);
      }

      // EDIT stuff
    } else if (viewId == R.id.btn_prehistoryMode) {
      togglePrehistoryMode();
    } else if (viewId == R.id.btn_xgramTopicsMode) {
      // XGram: applied right away, not on Done.
      com.fahadali.xgram.topics.XgramForums.promptTopicsMode(this, chat, () -> {
        if (!isDestroyed()) {
          baseAdapter.updateValuedSettingById(R.id.btn_xgramTopicsMode);
        }
      });
    } else if (viewId == R.id.btn_xgramTopicsView) {
      // XGram: the user's own topics layout, used the next time the group opens
      com.fahadali.xgram.topics.XgramForums.promptTopicsView(this, chat, () -> {
        if (!isDestroyed()) {
          baseAdapter.updateValuedSettingById(R.id.btn_xgramTopicsView);
        }
      });
    } else if (viewId == R.id.btn_chatPermissions) {
      openChatPermissions();
    } else if (viewId == R.id.btn_recentActions) {
      openRecentActions();
    } else if (viewId == R.id.btn_viewStatistics) {
      openStats();
    } else if (viewId == R.id.btn_enabledReactions) {
      openEnabledReactions();
    } else if (viewId == R.id.btn_channelType) {
      editUsername();
    } else if (viewId == R.id.btn_botDescription) {
      editDescription(true);
    } else if (viewId == R.id.btn_botEdit) {
      TdApi.InternalLinkType internalLinkType = (TdApi.InternalLinkType) ((ListItem) v.getTag()).getData();
      tdlib.ui().openInternalLinkType(this, null, internalLinkType, new TdlibUi.UrlOpenParameters().ignoreExplicitUserInteraction(true), null);
    } else if (viewId == R.id.btn_linkedChat) {
      editLinkedChat();
    } else if (viewId == R.id.btn_toggleSignatures) {
      toggleChannelSignatures(v);
    } else if (viewId == R.id.btn_toggleShowAuthors) {
      toggleChannelShowAuthors(v);
    } else if (viewId == R.id.btn_toggleAggressiveAntiSpam) {
      toggleAggressiveAntiSpam(v);
    } else if (viewId == R.id.btn_toggleHideMembers) {
      toggleHideMembers(v);
    } else if (viewId == R.id.btn_toggleProtection) {
      toggleContentProtection(v);
    } else if (viewId == R.id.btn_toggleJoinByRequest) {
      toggleJoinByRequests(v);
    } else if (viewId == R.id.btn_convertToBroadcastGroup) {
      showOptions(
        Lang.getMarkdownString(this, R.string.ConvertToBroadcastGroupHint),
        new int[] {R.id.btn_confirmConvertBroadcast, R.id.btn_cancel},
        new String[] {
          Lang.getString(R.string.ConvertToBroadcastGroupButton),
          Lang.getString(R.string.Cancel)
        },
        new int[] {
          OptionColor.RED,
          OptionColor.NORMAL
        },
        new int[] {
          R.drawable.baseline_bullhorn_24,
          R.drawable.baseline_cancel_24
        },
        (itemView, optionId) -> {
          if (optionId == R.id.btn_confirmConvertBroadcast) {
            convertToBroadcastGroup(v);
          }
          return true;
        });
    }
  }

  private void convertToBroadcastGroup (View view) {
    showOptions(
      Lang.getMarkdownString(this, R.string.ConvertToBroadcastGroupConfirmHint),
      new int[] {R.id.btn_convertBroadcastGroup, R.id.btn_cancel},
      new String[] {
        Lang.getString(R.string.ConvertToBroadcastGroupConfirm),
        Lang.getString(R.string.Cancel)
      },
      new int[] {
        OptionColor.RED,
        OptionColor.NORMAL
      },
      new int[] {
        R.drawable.baseline_check_24,
        R.drawable.baseline_cancel_24
      },
      (itemView, optionId) -> {
        if (optionId == R.id.btn_convertBroadcastGroup) {
          if (supergroup != null) {
            tdlib.send(new TdApi.ToggleSupergroupIsBroadcastGroup(supergroup.id), (ok, error) -> runOnUiThreadOptional(() -> {
              if (error != null) {
                context().tooltipManager().builder(view).icon(R.drawable.baseline_warning_24).show(tdlib, TD.toErrorString(error));
              } else {
                openAlert(
                  R.string.ConvertToBroadcastGroupAlertTitle,
                  Lang.getStringBold(R.string.ConvertToBroadcastGroupAlertText, tdlib.chatTitle(chat.id)),
                  Lang.getString(R.string.ConvertToBroadcastGroupAlertClose),
                  (dialog, which) -> dialog.dismiss(),
                  ALERT_NO_CANCELABLE | ALERT_NO_CANCEL
                );
                checkConvertToBroadcastGroup();
              }
            }));
          }
        }
        return true;
      });
  }

  private boolean canSetUsername () {
    return
      (supergroup != null && TD.isCreator(supergroup.status)) ||
      (group != null && TD.isCreator(group.status)) ||
      (mode == Mode.EDIT_BOT_USER && TD.canEditBot(user));
  }

  private TranslationControllerV2.Wrapper translationPopup;

  private void showDescriptionOptions (boolean showTranslate, String descriptionLang) {
    IntList ids = new IntList(2);
    StringList strings = new StringList(2);
    IntList icons = new IntList(2);

    if (canEditDescription()) {
      ids.append(R.id.btn_edit);
      strings.append(TD.canEditBot(user) ? R.string.EditBotInfo : R.string.edit);
      icons.append(R.drawable.baseline_edit_24);
    }

    ids.append(R.id.btn_copyText);
    strings.append(R.string.Copy);
    icons.append(R.drawable.baseline_content_copy_24);

    if (showTranslate && !Settings.instance().isNotTranslatableLanguage(descriptionLang)) {
      ids.append(R.id.btn_chatTranslate);
      strings.append(Lang.getString(R.string.Translate));
      icons.append(R.drawable.baseline_translate_24);
    }

    showOptions(null, ids.get(), strings.get(), null, icons.get(), (itemView, id) -> {
      if (id == R.id.btn_copyText) {
        copyDescription();
      } else if (id == R.id.btn_edit) {
        editDescription(false);
      } else if (id == R.id.btn_chatTranslate) {
        translationPopup = new TranslationControllerV2.Wrapper(context, tdlib, this);
        translationPopup.setArguments(new TranslationControllerV2.Args(new TranslationsManager.Translatable() {
          @Nullable
          @Override
          public String getOriginalMessageLanguage () {
            return descriptionLanguage;
          }

          @Override
          public TdApi.FormattedText getTextToTranslate () {
            return currentAbout;
          }
        }));
        // translationPopup.setClickCallback();
        translationPopup.setTextColorSet(TextColorSets.Regular.NORMAL);
        translationPopup.show();
        translationPopup.setDismissListener(popup -> translationPopup = null);
      }
      return true;
    });
  }

  private TdApi.ChatInviteLink getInviteLink () {
    TdApi.ChatInviteLink inviteLink;
    switch (mode) {
      case Mode.GROUP: {
        inviteLink = groupFull != null ? groupFull.inviteLink : null;
        break;
      }
      case Mode.SUPERGROUP:
      case Mode.CHANNEL: {
        inviteLink = supergroupFull != null ? supergroupFull.inviteLink : null;
        break;
      }
      default: {
        inviteLink = null;
        break;
      }
    }
    return inviteLink;
  }

  private void openInviteLink () {
    TdApi.ChatMemberStatus status = tdlib.chatStatus(chat.id);
    if (status == null)
      return;

    ChatLinksController c = new ChatLinksController(context, tdlib);
    c.setArguments(new ChatLinksController.Args(chat.id, tdlib.myUserId(), this, this, status.getConstructor() == TdApi.ChatMemberStatusCreator.CONSTRUCTOR));
    navigateTo(c);
  }

  private void openInviteRequestsManage () {
    ChatJoinRequestsController cc = new ChatJoinRequestsController(context, tdlib);
    cc.setArguments(new ChatJoinRequestsController.Args(chat.id, "", this));
    navigateTo(cc);
  }

  private void openInviteLinkMenu () {
    TdApi.ChatInviteLink link = getInviteLink();

    if (link == null) {
      openInviteLink();
      return;
    }

    StringList strings = new StringList(5);
    IntList icons = new IntList(5);
    IntList ids = new IntList(5);
    IntList colors = new IntList(5);

    ids.append(R.id.btn_manageInviteLinks);
    strings.append(R.string.InviteLinkManage);
    icons.append(R.drawable.baseline_add_link_24);
    colors.append(OptionColor.NORMAL);

    if (chat.pendingJoinRequests != null && chat.pendingJoinRequests.totalCount > 0) {
      ids.append(R.id.btn_manageJoinRequests);
      strings.append(R.string.InviteLinkRequests);
      icons.append(R.drawable.baseline_pending_24);
      colors.append(OptionColor.NORMAL);
    }

    ids.append(R.id.btn_copyLink);
    strings.append(R.string.InviteLinkCopy);
    icons.append(R.drawable.baseline_content_copy_24);
    colors.append(OptionColor.NORMAL);

    ids.append(R.id.btn_shareLink);
    strings.append(R.string.ShareLink);
    icons.append(R.drawable.baseline_forward_24);
    colors.append(OptionColor.NORMAL);

    icons.append(R.drawable.baseline_link_off_24);
    ids.append(R.id.btn_revokeLink);
    strings.append(R.string.RevokeLink);
    colors.append(OptionColor.RED);

    CharSequence info = TD.makeClickable(Lang.getString(R.string.CreatedByXOnDate, ((target, argStart, argEnd, spanIndex, needFakeBold) -> spanIndex == 0 ? Lang.newUserSpan(new TdlibContext(context, tdlib), link.creatorUserId) : null), tdlib.cache().userName(link.creatorUserId), Lang.getRelativeTimestamp(link.date, TimeUnit.SECONDS)));
    Lang.SpanCreator firstBoldCreator = (target, argStart, argEnd, spanIndex, needFakeBold) -> spanIndex == 0 ? Lang.newBoldSpan(needFakeBold) : null;
    showOptions(Lang.getString(R.string.format_nameAndStatus, firstBoldCreator, link.inviteLink, info), ids.get(), strings.get(), colors.get(), icons.get(), (itemView, id) -> {
      if (id == R.id.btn_copyLink) {
        UI.copyText(link.inviteLink, R.string.CopiedLink);
      } else if (id == R.id.btn_manageJoinRequests) {
        openInviteRequestsManage();
      } else if (id == R.id.btn_shareLink) {
        String chatName = tdlib.chatTitle(chat.id);
        String exportText = Lang.getString(tdlib.isChannel(chat.id) ? R.string.ShareTextChannelLink : R.string.ShareTextChatLink, chatName, link.inviteLink);
        String text = Lang.getString(R.string.ShareTextLink, chatName, link.inviteLink);
        ShareController c = new ShareController(context, tdlib);
        c.setArguments(new ShareController.Args(text).setShare(exportText, null));
        c.show();
      } else if (id == R.id.btn_revokeLink) {
        xgramShowConfirm(Lang.getString(tdlib.isChannel(chat.id) ? R.string.AreYouSureRevokeInviteLinkChannel : R.string.AreYouSureRevokeInviteLinkGroup), Lang.getString(R.string.XgramConfirmRevokeLink), null, new int[] {R.id.btn_revokeLink, R.id.btn_cancel}, new String[] {Lang.getString(R.string.RevokeLink), Lang.getString(R.string.Cancel)}, new int[] {OptionColor.RED, OptionColor.NORMAL}, new int[] {R.drawable.baseline_link_off_24, R.drawable.baseline_cancel_24}, (itemView2, id2) -> {
          if (id2 == R.id.btn_revokeLink) {
            tdlib.client().send(new TdApi.RevokeChatInviteLink(chat.id, link.inviteLink), result -> {
              if (result.getConstructor() == TdApi.ChatInviteLinks.CONSTRUCTOR) {
                runOnUiThreadOptional(() -> {
                  final TdApi.ChatInviteLinks newInviteLink = (TdApi.ChatInviteLinks) result;
                  TdApi.ChatInviteLink newPrimaryLink = null;

                  for (TdApi.ChatInviteLink candidate : newInviteLink.inviteLinks) {
                    if (candidate.isPrimary && !candidate.isRevoked) {
                      newPrimaryLink = candidate;
                      break;
                    }
                  }

                  if (newPrimaryLink != null) {
                    onInviteLinkChanged(newPrimaryLink);
                  }
                });
              }
            });
          }

          return true;
        });
      } else if (id == R.id.btn_manageInviteLinks) {
        openInviteLink();
      }

      return true;
    });
  }

  @Override
  public void onInviteLinkChanged (TdApi.ChatInviteLink newInviteLink) {
    switch (mode) {
      case Mode.GROUP: {
        if (groupFull != null) {
          groupFull.inviteLink = newInviteLink;
          updateValuedItem(R.id.btn_inviteLink);
        }
        break;
      }
      case Mode.CHANNEL:
      case Mode.SUPERGROUP: {
        if (supergroupFull != null) {
          supergroupFull.inviteLink = newInviteLink;
          updateValuedItem(R.id.btn_inviteLink);
        }
        break;
      }
    }
  }

  // Controller event listeners

  private boolean oneShot;

  @Override
  public void onFocus () {
    super.onFocus();
    if (xgramTopicId != 0) {
      xgramLoadTopic(); // XGram: after editing or muting the topic
    }
    if (!oneShot) {
      oneShot = true;
      pagerAdapter.notifyDataSetChanged();
    }
    if (!isEditing()) {
      ((ComplexRecyclerView) baseRecyclerView).setFactorLocked(false);
    }
  }

  @Override
  public void onBlur () {
    super.onBlur();
    if (translationPopup != null) {
      translationPopup.hidePopupWindow(true);
    }
    if (!isEditing()) {
      ((ComplexRecyclerView) baseRecyclerView).setFactorLocked(true);
    }
  }

  public void clearSelectMode () {
    if (inSelectMode) {
      ViewController<?> c = findCurrentCachedController();
      if (c != null) {
        ((SharedBaseController<?>) c).setInMediaSelectMode(false);
      }
    }
  }

  @Override
  public boolean closeSearchModeByBackPress (boolean fromTop, boolean commit) {
    if (commit) {
      clearSearchInput();
    }
    return false;
  }

  @Override
  public boolean performOnBackPressed (boolean fromTop, boolean commit) {
    if (isTransforming() || (expandAnimator != null && expandAnimator.isAnimating())) {
      return true;
    }
    if (inSelectMode) {
      if (commit) {
        clearSelectMode();
      }
      return true;
    }
    if (isEditing() && hasUnsavedChanges()) {
      if (commit) {
        showUnsavedChangesPromptBeforeLeaving(null);
      }
      return true;
    }

    return super.performOnBackPressed(fromTop, commit);
  }

  @Override
  public void onConfigurationChanged (Configuration newConfig) {
    super.onConfigurationChanged(newConfig);
    if (!isEditing() && baseRecyclerView != null) {
      ((ComplexRecyclerView) baseRecyclerView).rebuildTop();
    }
  }

  // Data: header

  private void setHeaderMute (boolean isUpdate) {
    if (headerCell != null) {
      headerCell.setShowMute(tdlib.chatNeedsMuteIcon(chat.id));
      if (!isUpdate) {
        headerCell.setShowVerify(tdlib.chatVerified(chat));
        headerCell.setShowScam(tdlib.chatScam(chat));
        headerCell.setShowFake(tdlib.chatFake(chat));
      }
    }
  }

  private void setHeaderText () {
    if (headerCell != null && chat != null && xgramTopicId != 0) {
      headerCell.setText(xgramTopic != null ? com.fahadali.xgram.topics.XgramForums.topicTitle(xgramTopic.info) : "", makeSubtitle(false));
      headerCell.setEmojiStatus(null);
      headerCell.setExpandedSubtitle(makeSubtitle(true));
      return;
    }
    if (headerCell != null && chat != null) {
      headerCell.setUseRedHighlight(tdlib.isRedTeam(chat.id));
      headerCell.setText(tdlib.chatTitle(chat, false), makeSubtitle(false));
      headerCell.setAllowTitleClick(chat.id);
      headerCell.setEmojiStatus(tdlib.chatUser(chat));
      headerCell.setExpandedSubtitle(makeSubtitle(true));
    }
  }

  private void setHeaderPhoto (boolean update) {
    if (headerCell != null && xgramTopicId != 0) {
      xgramSetTopicIcon();
      return;
    }
    if (headerCell != null) {
      headerCell.getAvatarReceiver().requestMessageSender(tdlib, tdlib.sender(getChatId()), AvatarReceiver.Options.FULL_SIZE | AvatarReceiver.Options.FORCE_ANIMATION);
    }
  }

  private void updateHeader (boolean updatePhoto) {
    xgramUpdateActions();
    if (headerCell != null) {
      setHeaderText();
      if (updatePhoto) {
        setHeaderPhoto(true);
      }
      headerCell.invalidate();
    }
  }

  private void updateAvailableReactions () {
    updateValuedItem(R.id.btn_enabledReactions);
  }

  // ViewPager

  private int currentMediaPosition;
  private float currentPositionOffset;
  private int checkedPosition = -1, checkedBasePosition = -1;

  @Override
  public void onPageScrolled (int position, float positionOffset, int positionOffsetPixels) {
    positionOffset = ViewPager.clampPositionOffset(positionOffset);
    if (this.checkedBasePosition != position) {
      checkedBasePosition = position;
      checkContentScrollY(position);
    }
    if (positionOffset == 0f) {
      checkedPosition = -1;
    } else {
      eventsBelongToSlider = false;
    }
    if (positionOffset != 0f) {
      int checkPosition = position + 1;
      if (this.checkedPosition != checkPosition) {
        this.checkedPosition = checkPosition;
        checkContentScrollY(checkPosition);
      }
    }
    currentMediaPosition = position;
    currentPositionOffset = positionOffset;
    topCellView.getTopView().setSelectionFactor(position + positionOffset);
    setIgnoreAnyPagerScrollEventsBecauseOfMovements(positionOffset != 0f);
  }

  private void invalidateCachedPosition () {
    checkedPosition = -1;
    checkedBasePosition = -1;
  }

  @Override
  public void onPageSelected (int position) {
    if (headerView != null) {
      headerView.updateCustomButtons(this, getMenuId());
    }
    updateMediaSubtitle();
  }

  @Override
  protected void updateCustomMenu (int menuId, LinearLayout menu) {
    ViewController<?> c = findCurrentCachedController();
    ViewGroup wrapper = (ViewGroup) menu.getChildAt(0);
    if (wrapper == null) {
      return;
    }
    LinearLayout realMenu = (LinearLayout) wrapper.getChildAt(0);
    if (realMenu != null) {
      final int currentMenuId = getMenuId();
      if (currentMenuId == R.id.menu_profile) {
        View view = realMenu.findViewById(R.id.menu_btn_manage);
        if (view != null) {
          view.setVisibility((xgramTopicId != 0 ? xgramCanEditTopic() : canManageChat()) ? View.VISIBLE : View.GONE);
        }
        view = realMenu.findViewById(R.id.menu_btn_addContact);
        if (view != null) {
          view.setVisibility(xgramTopicId == 0 && canAddAnyKindOfMembers() ? View.VISIBLE : View.GONE);
        }
      } else if (currentMenuId == R.id.menu_profile_manage) {
        View view = realMenu.findViewById(R.id.menu_btn_more);
        if (view != null) {
          view.setVisibility(hasMoreItems() ? View.VISIBLE : View.GONE);
        }
      }
    }
    LinearLayout transformedMenu = (LinearLayout) wrapper.getChildAt(1);
    if (transformedMenu != null) {
      View searchButton = transformedMenu.getChildAt(0);
      if (searchButton != null) {
        searchButton.setVisibility(c != null && ((SharedBaseController<?>) c).canSearch() ? View.VISIBLE : View.INVISIBLE);
      }
    }
    updateHeaderMargin();
  }

  @Override
  public void onPageScrollStateChanged (int state) {
    if (topCellView != null && state != ViewPager.SCROLL_STATE_SETTLING) {
      topCellView.getTopView().resetFromTo();
    }
    if (xgramAxis != null && state != ViewPager.SCROLL_STATE_SETTLING) {
      xgramAxis.stop(pager); // XGram: a finger swipe keeps the plain slide; at rest every page is in place again
    }
  }

  @Override
  public void onPagerItemClick (int index) {
    invalidateCachedPosition();
    if (pager.getCurrentItem() != index) {
      final int from = pager.getCurrentItem();
      topCellView.getTopView().setFromTo(from, index);
      checkContentScrollY(checkedBasePosition = index);
      if (xgramAxis != null) {
        xgramAxis.stop(pager);
      }
      pager.setCurrentItem(index, true);
      if (xgramAxis != null && !com.fahadali.xgram.appearance.XgramMotion.reduce()) {
        // XGram: M3 shared axis X for a tab tap, between the two pages only (the pages scrolled past stay hidden);
        // the target page exists now, setCurrentItem has populated it, and the scroll's first frame comes later
        xgramAxis.start(from, index, position -> {
          ViewController<?> c = pagerAdapter.findCachedControllerByPosition(position);
          return c != null ? c.getValue() : null;
        });
      }
    }
  }

  // CanSlideBack

  @Override
  public boolean canSlideBackFrom (NavigationController navigationController, float x, float y) {
    if (isTransforming() || (expandAnimator != null && expandAnimator.isAnimating())) {
      return false;
    }
    if (isEditing() && hasUnsavedChanges()) {
      return false;
    }
    y -= HeaderView.getSize(true);
    float pagerTop = topWrap.getTranslationY() + getTopViewTopPadding();
    if (y >= pagerTop && y <= pagerTop + getPagerTopViewHeight() && topWrap != null && topWrap.getParent() != null) {
      return (currentMediaPosition == 0 && currentPositionOffset == 0f && !topCellView.canScrollLeft()) || x <= Screen.dp(12f);
    }
    if (belongsToBaseRecycler(contentView.getMeasuredWidth(), y)) {
      View view = baseRecyclerView.findChildViewUnder(x, y);
      if (view instanceof RecyclerView && ((RecyclerView) view).getLayoutManager() instanceof LinearLayoutManager) {
        LinearLayoutManager manager = (LinearLayoutManager) ((RecyclerView) view).getLayoutManager();
        if (manager.getOrientation() == LinearLayoutManager.HORIZONTAL) {
          int i = manager.findFirstVisibleItemPosition();
          if (i == 0) {
            View childView = manager.findViewByPosition(0);
            return childView != null && manager.getDecoratedLeft(childView) == 0;
          }
          return false;
        }
      }
      return true;
    } else {
      return (currentMediaPosition == 0 && currentPositionOffset == 0f) || x <= Screen.dp(12f);
    }
  }

  // Helpers

  private HashMap<CharSequence, int[]> textCache;
  private View fakeChannelDesc;
  private int lastUsernameWidth, lastUsernameAddHeight;
  private CharSequence lastUsernames;

  private int calculateHeight (int position, int width, ListItem item) {
    final int itemId = item.getId();
    if (item.getViewType() == ListItem.TYPE_CUSTOM - XGRAM_ACTIONS_TYPE) {
      return com.fahadali.xgram.appearance.XgramW2ProfileActions.getViewHeight();
    }
    if (item.getViewType() == ListItem.TYPE_CUSTOM - XGRAM_R6B6_HERO_TYPE) {
      return com.fahadali.xgram.appearance.XgramR6B6Lists.avatarHeroHeight(XGRAM_R6B6_HERO_BOTTOM); // XGram M3E
    }
    switch (item.getViewType()) {
      case ListItem.TYPE_INFO_MULTILINE: {
        if (itemId == R.id.btn_username) {
          int availWidth = width - Screen.dp(73f) - Screen.dp(17f);
          if (availWidth <= 0) {
            lastUsernameAddHeight = 0;
            lastUsernameWidth = 0;
          } else {
            CharSequence sequence = getUsernameName();
            if (!StringUtils.equalsOrBothEmpty(sequence, lastUsernames) || lastUsernameWidth != availWidth) {
              Text text = new Text.Builder(tdlib, sequence, null, availWidth, Paints.robotoStyleProvider(13f), TextColorSets.Regular.NORMAL, null).build();
              lastUsernameAddHeight = text.getHeight() - text.getLineHeight();
              lastUsernameWidth = availWidth;
              lastUsernames = sequence;
            }
          }
          return lastUsernameAddHeight + Screen.dp(76f);
        } else if (itemId == R.id.btn_description) {
          if (aboutWrapper != null) {
            aboutWrapper.get(getTextWidth(width));
            return Math.max(aboutWrapper.getHeight() + Screen.dp(21f + 13f) - Screen.dp(13f) + Screen.dp(12f) + Screen.dp(25), Screen.dp(76f));
          }
          return Screen.dp(76f);
        }
        throw new UnsupportedOperationException();
      }
      case ListItem.TYPE_DESCRIPTION: {
        if (com.fahadali.xgram.appearance.XgramExpressive.isEnabled()) {
          return xgramDescriptionHeight(item, width);
        }
        if (textCache == null) {
          textCache = new HashMap<>();
        }
        return U.calculateTextHeight(item.getString(), width - Screen.dp(16f) * 2, 15f, textCache) + Screen.dp(6f) + Screen.dp(12f);
      }
      case ListItem.TYPE_EDITTEXT_CHANNEL_DESCRIPTION: {
        int viewHeight;
        if (fakeChannelDesc != null) {
          viewHeight = fakeChannelDesc.getMeasuredHeight();
        } else {
          viewHeight = Screen.dp(60f) + Screen.dp(20f);
        }
        return viewHeight;
      }
    }
    return SettingHolder.measureHeightForType(item.getViewType());
  }

  private @Nullable android.widget.TextView xgramDescriptionMeasure;
  /** Keyed by the text object itself: a spanned text's hashCode builds a String, and this is asked on every frame. */
  private @Nullable java.util.IdentityHashMap<CharSequence, int[]> xgramDescriptionHeights;

  /**
   * XGram: a description's height as the list draws it with Expressive design: the description view itself
   * (bodyMedium in Google Sans Flex, 16dp padding each side plus the item's own, 6dp above and 12dp below), measured at
   * the width the list decoration leaves it ({@code width} is already inset 16dp each side, see XgramM3Profile.rowWidth).
   * Measured once per text and width (the scroll sync asks on every frame), so the docked sheet and the tab strip
   * follow the real rows.
   */
  private int xgramDescriptionHeight (ListItem item, int width) {
    final CharSequence text = item.getString();
    final int paddingLeft = Screen.dp(16f) + item.getTextPaddingLeft();
    final int paddingRight = Screen.dp(16f) + item.getTextPaddingRight();
    if (text == null || width <= 0) {
      return Screen.dp(6f) + Screen.dp(12f);
    }
    if (xgramDescriptionHeights == null) {
      xgramDescriptionHeights = new java.util.IdentityHashMap<>();
    }
    int[] cached = xgramDescriptionHeights.get(text);
    if (cached != null && cached[0] == width && cached[1] == paddingLeft && cached[2] == paddingRight) {
      return cached[3];
    }
    if (xgramDescriptionMeasure == null) {
      xgramDescriptionMeasure = SettingHolder.createDescription(context(), ListItem.TYPE_DESCRIPTION, ColorId.background_textLight, null, null);
    }
    final android.widget.TextView view = xgramDescriptionMeasure;
    view.setPadding(paddingLeft, view.getPaddingTop(), paddingRight, view.getPaddingBottom());
    view.setText(text);
    view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
    final int height = view.getMeasuredHeight();
    if (cached == null) {
      cached = new int[4];
      xgramDescriptionHeights.put(text, cached);
    }
    cached[0] = width;
    cached[1] = paddingLeft;
    cached[2] = paddingRight;
    cached[3] = height;
    return height;
  }

  private int cachedItemsWidth, cachedItemsHeight;

  private int calculateTopItemsHeight (int width) {
    if (cachedItemsWidth == width && cachedItemsHeight > 0) {
      return cachedItemsHeight;
    }
    int height = 0;
    List<ListItem> items = baseAdapter.getItems();
    int i = 0;
    for (ListItem item : items) {
      height += xgramItemHeight(items, i, width, item);
      i++;
    }
    cachedItemsWidth = width;
    cachedItemsHeight = height;
    return height;
  }

  private static int getPagerTopViewHeight () {
    return SettingHolder.measureHeightForType(ListItem.TYPE_FAKE_PAGER_TOPVIEW);
  }

  private static int getHiddenContentHeight () {
    return SettingHolder.measureHeightForType(ListItem.TYPE_SHADOW_TOP) + SettingHolder.measureHeightForType(ListItem.TYPE_HEADER);
  }

  private static int getShadowBottomHeight () {
    return SettingHolder.measureHeightForType(ListItem.TYPE_SHADOW_BOTTOM);
  }

  private int getTopItemsHeight () {
    return calculateTopItemsHeight(baseRecyclerView.getMeasuredWidth());
  }

  private ViewController<?> findCurrentCachedController () {
    return pagerAdapter.findCachedControllerByPosition(pager.getCurrentItem());
  }

  private int getContentItemsHeight () {
    ViewController<?> c = findCurrentCachedController();
    if (c != null) {
      return ((SharedBaseController<?>) c).calculateItemsHeight();
    }
    return 0;
  }

  private int calculateCachedContentScrollY () {
    ViewController<?> c = findCurrentCachedController();
    if (c != null) {
      return ((SharedBaseController<?>) c).calculateScrollY();
    }
    return 0;
  }

  private void stopCachedScrolls () {
    iterateControllers(SharedBaseController::stopScroll);
  }

  private boolean belongsToBaseRecycler (int width, float y) {
    int recyclerBottom = 0;

    LinearLayoutManager manager = (LinearLayoutManager) baseRecyclerView.getLayoutManager();
    int firstVisible = manager.findFirstVisibleItemPosition();
    List<ListItem> items = baseAdapter.getItems();
    final int ignoreIndex = items.size() - 1;
    int i = 0;

    for (ListItem item : items) {
      if (i >= firstVisible) {
        if (i == firstVisible) {
          View view = manager.findViewByPosition(i);
          if (view != null) {
            recyclerBottom += view.getTop();
          }
        }
        if (i != ignoreIndex) {
          recyclerBottom += xgramItemHeight(items, i, width, item);
        }
      }
      i++;
    }

    return y <= recyclerBottom;
  }

  private void onItemsHeightProbablyChanged () {
    cachedItemsWidth = cachedItemsHeight = 0;
    iterateControllers(SharedBaseController::onItemsHeightProbablyChanged);
    checkTopViewPosition();
  }

  private void iterateControllers (RunnableData<SharedBaseController<?>> callback) {
    for (int i = 0; i < pagerAdapter.getCount(); i++) {
      ViewController<?> c = pagerAdapter.findCachedControllerByPosition(i);
      if (c != null) {
        callback.runWithData((SharedBaseController<?>) c);
      }
    }
  }

  private void onGlobalHeightChanged () {
    if (baseAdapter.indexOfViewById(R.id.btn_description) != -1 || baseAdapter.indexOfViewById(R.id.description) != -1) {
      onItemsHeightProbablyChanged();
    }
    baseRecyclerView.invalidateItemDecorations();
    iterateControllers(SharedBaseController::onGlobalHeightChanged);
  }

  private boolean eventsBelongToPager;

  private void setEventsBelongToPager (boolean belongToPager) {
    this.eventsBelongToPager = belongToPager;
  }

  private boolean ignoreAnyPagerScrollEvents;

  public void setIgnoreAnyPagerScrollEvents (boolean ignore) {
    this.ignoreAnyPagerScrollEvents = ignore;
  }

  private boolean ignoreAnyPagerScrollEventsBecauseOfMovements;

  public void setIgnoreAnyPagerScrollEventsBecauseOfMovements (boolean ignore) {
    this.ignoreAnyPagerScrollEventsBecauseOfMovements = ignore;
  }

  public void addOnScrollListener (RecyclerView recyclerView) {
    recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
      @Override
      public void onScrollStateChanged (@NonNull RecyclerView recyclerView, int newState) {
        if (eventsBelongToPager && newState == RecyclerView.SCROLL_STATE_DRAGGING) {
          baseRecyclerView.stopScroll();
        }
      }

      @Override
      public void onScrolled (@NonNull RecyclerView recyclerView, int dx, int dy) {
        if (dy != 0) {
          hideSoftwareKeyboard();
          eventsBelongToSlider = false;
        }
        if (eventsBelongToPager && !ignoreAnyPagerScrollEvents && !ignoreAnyPagerScrollEventsBecauseOfMovements && dy != 0) {
          baseRecyclerView.stopScroll();
          if (currentPositionOffset == 0f) {
            int i = ((LinearLayoutManager) recyclerView.getLayoutManager()).findFirstVisibleItemPosition();
            int contentMaxTop = contentTop();
            if (i == 0) {
              View view = recyclerView.getLayoutManager().findViewByPosition(0);
              checkBaseScrollY(view != null ? contentMaxTop - view.getTop() : 0);
            } else {
              checkBaseScrollY(contentMaxTop);
            }
          }
        }
      }
    });
  }

  private void scrollPagerRecyclerBy (int dy) {
    ViewController<?> c = findCurrentCachedController();
    if (c != null) {
      RecyclerView recyclerView = (RecyclerView) c.getValue();
      recyclerView.scrollBy(0, dy);
    }
  }

  private void dispatchPagerRecyclerEvent (MotionEvent e) {
    ViewController<?> c = findCurrentCachedController();
    if (c != null) {
      c.getValue().dispatchTouchEvent(e);
    }
  }

  private int calculateBaseScrollY () {
    int width = baseRecyclerView.getMeasuredWidth();
    int maxPossibleScroll = maxItemsScrollY();

    int firstVisibleItemPosition = ((LinearLayoutManager) baseRecyclerView.getLayoutManager()).findFirstVisibleItemPosition();

    if (firstVisibleItemPosition >= baseAdapter.getItems().size() - 2) { // exclude bottom shadow and pager top view
      return maxPossibleScroll;
    }

    int scrollY = 0;

    View view = baseRecyclerView.getLayoutManager().findViewByPosition(firstVisibleItemPosition);

    List<ListItem> items = baseAdapter.getItems();
    if (view != null) {
      scrollY -= view.getTop();
      if (firstVisibleItemPosition >= 0 && com.fahadali.xgram.appearance.XgramExpressive.hasListDecoration(baseRecyclerView)) {
        scrollY += com.fahadali.xgram.appearance.XgramM3Profile.groupGapPx(items, firstVisibleItemPosition); // XGram: the tile's gap is above its top
      }
    }
    for (int j = firstVisibleItemPosition - 1; j >= 0; j--) {
      scrollY += xgramItemHeight(items, j, width, items.get(j));
    }
    return scrollY;
  }

  private void checkBaseScrollY (int totalScrollY) {
    totalScrollY = Math.min(maxItemsScrollY(), totalScrollY);
    int scrollY = calculateBaseScrollY();
    if (scrollY != totalScrollY) {
      baseRecyclerView.scrollBy(0, totalScrollY - scrollY);
    }
  }


  private void checkContentFrozen () {

    // baseRecyclerView.setLayoutFrozen();
  }

  private boolean isContentFrozen () {
    return touchingMode == TOUCH_MODE_BASE_RECYCLER && baseScrollState == RecyclerView.SCROLL_STATE_IDLE;
  }

  private void checkContentScrollY (int position) {
    checkContentScrollY(pagerAdapter.findCachedControllerByPosition(position));
  }

  public void checkContentScrollY (ViewController<?> c) {
    int maxScrollY = maxItemsScrollYOffset();
    int scrollY = calculateBaseScrollY();
    if (c != null) {
      ((SharedBaseController<?>) c).ensureMaxScrollY(scrollY, maxScrollY);
    }
  }

  private int maxItemsScrollY () {
    return getTopItemsHeight() - getShadowBottomHeight() - getPagerTopViewHeight();
  }

  public int maxItemsScrollYOffset () {
    // XGram: the pages start xgramContentTopExtra() lower, so the scroll that shows a page's first header under the
    // docked tabs is that much more (the header lands where it did)
    return maxItemsScrollY() - getPagerTopViewHeight() - getTopViewTopPadding() + xgramContentTopExtra();
  }

  public int getItemsBound () {
    return getPagerTopViewHeight() + getTopViewTopPadding() + Screen.dp(6f);
  }

  private int contentTop () {
    return getTopItemsHeight() - getPagerTopViewHeight() + getTopViewTopPadding() - ShadowView.simpleTopShadowHeight() + xgramContentTopExtra();
  }

  /**
   * XGram: with the Expressive docked sheet the pages start 8dp lower, so the first row of every tab (Media, Docs,
   * Links, GIFs, Voice, Music, Members, Groups) starts at the opaque sheet's bottom instead of 8dp under it (where its
   * rounded top was cut flat): the page's hidden first header (32dp) and SHADOW_TOP (8dp) end exactly at the sheet's
   * bottom (see {@link #xgramSheetBottomInset}), 11dp under the tab pills. Every page offset and the scroll sync go
   * through {@link #contentTop}, so they stay in step.
   */
  private int xgramContentTopExtra () {
    return xgramSheet != null ? Screen.dp(8f) : 0; // the sheet exists with Expressive design and tabs only
  }

  // Shared stuff

  @Override
  public MediaStack collectMedias (long fromMessageId, boolean isSponsored, @Nullable TdApi.SearchMessagesFilter filter) {
    if (currentPositionOffset != 0f) {
      return null;
    }
    ViewController<?> c = pagerAdapter.findCachedControllerByPosition(currentMediaPosition);
    if (c instanceof MediaCollectorDelegate) {
      return ((MediaCollectorDelegate) c).collectMedias(fromMessageId, isSponsored, filter);
    }
    return null;
  }

  @Override
  public void modifyMediaArguments (Object cause, MediaViewController.Args args) {
    if (currentPositionOffset != 0f) {
      return;
    }
    ViewController<?> c = pagerAdapter.findCachedControllerByPosition(currentMediaPosition);
    if (c instanceof MediaCollectorDelegate) {
      ((MediaCollectorDelegate) c).modifyMediaArguments(cause, args);
    }
  }

  @Override
  public int getControllerCount () {
    int itemCount = getControllers().size();
    return Math.min(itemCount, oneShot ? itemCount : 1);
  }

  private final ArrayList<SharedBaseController<?>> controllers = new ArrayList<>(6);

  private List<ViewPagerTopView.Item> getPagerTitles () {
    ArrayList<SharedBaseController<?>> controllers = getControllers();
    List<ViewPagerTopView.Item> items = new ArrayList<>(controllers.size());
    for (SharedBaseController<?> c : controllers) {
      items.add(newItem(c));
    }
    return items;
  }

  private ArrayList<SharedBaseController<?>> getControllers () {
    if (controllers.isEmpty()) {
      switch (mode) {
        case Mode.EDIT_CHANNEL: {
          controllers.add(new SharedMembersController(context, tdlib)
            .setSpecificFilter(new TdApi.SupergroupMembersFilterAdministrators()));
          controllers.add(new SharedMembersController(context, tdlib)
            .setSpecificFilter(new TdApi.SupergroupMembersFilterBanned()));
          TdApi.SupergroupFullInfo supergroupFull = tdlib.cache().supergroupFull(supergroup.id);
          if (supergroupFull != null && supergroupFull.canGetMembers) {
            controllers.add(new SharedMembersController(context, tdlib)
              .setSpecificFilter(new TdApi.SupergroupMembersFilterRecent()));
          }
          break;
        }
        case Mode.EDIT_SUPERGROUP:
        case Mode.EDIT_GROUP: {
          controllers.add(new SharedMembersController(context, tdlib)
            .setSpecificFilter(new TdApi.SupergroupMembersFilterAdministrators()));
          if (mode == Mode.EDIT_SUPERGROUP ? TD.isAdmin(supergroup.status) : TD.isCreator(group.status)) {
            controllers.add(new SharedMembersController(context, tdlib)
              .setSpecificFilter(new TdApi.SupergroupMembersFilterRestricted()));
            controllers.add(new SharedMembersController(context, tdlib)
              .setSpecificFilter(new TdApi.SupergroupMembersFilterBanned()));
          }
          break;
        }
        case Mode.EDIT_BOT_USER: {
          // No tabs.
          break;
        }
        default: {
          String restrictionText = Lang.getRestrictionText(tdlib.chatRestriction(chat));

          if (xgramTopicId != 0) {
            // XGram: a topic's profile has no members tab, as in Telegram.
          } else if (mode == Mode.GROUP) {
            controllers.add(new SharedMembersController(context, tdlib));
          } else if (mode == Mode.SUPERGROUP && TD.canAccessMembers(supergroup)) {
            TdApi.SupergroupFullInfo supergroupFull = tdlib.cache().supergroupFull(supergroup.id);
            if (supergroupFull != null && supergroupFull.canGetMembers) {
              SharedMembersController c = new SharedMembersController(context, tdlib);
              if (supergroupFull.hasHiddenMembers) {
                TdApi.ChatMemberStatus status = tdlib.chatStatus(chat.id);
                if (!TD.isAdmin(status)) {
                  c.setForceAdmins(true);
                }
              }
              controllers.add(c);
            }
          }

          if (StringUtils.isEmpty(restrictionText)) {
            if (Config.HIDE_EMPTY_TABS) {
              int syncTabCount = SYNC_TAB_COUNT;
              TdApi.SearchMessagesFilter[] filters = getFiltersOrder();
              buildingTabsCount = filters.length - syncTabCount;
              for (TdApi.SearchMessagesFilter filter : filters) {
                if (isSyncTab(filter)) {
                  controllers.add(SharedBaseController.valueOf(context, tdlib, filter));
                  syncTabCount--;
                } else {
                  getMessageCount(filter, true);
                }
              }
              for (TdApi.SearchMessagesFilter filter : filters) {
                if (isSyncTab(filter)) {
                  getMessageCount(filter, true);
                }
              }
            } else {
              fillMediaControllers(controllers, context, tdlib);
            }
            getSimilarChatsCount(false, true);
            getSimilarChatsCount(true, true);
          } else {
            controllers.add(new SharedRestrictionController(context, tdlib).setRestrictionReason(restrictionText));
          }

          switch (mode) {
            case Mode.USER:
            case Mode.SECRET:
              TdApi.UserFullInfo userFull = tdlib.cache().userFull(user.id);
              if (userFull != null && userFull.groupInCommonCount > 0) {
                SharedChatsController c = new SharedChatsController(context, tdlib);
                c.setMode(SharedChatsController.Mode.GROUPS_IN_COMMON);
                controllers.add(c);
              }
              break;
            case Mode.CHANNEL:
              // Nothing?
              break;
          }

          break;
        }
      }
      for (ViewController<?> controller : controllers) {
        registerController(controller);
      }
    }
    return controllers;
  }

  private void registerController (ViewController<?> controller) {
    controller.setParentWrapper(this);
    controller.bindThemeListeners(this);
  }

  private void unregisterController (ViewController<?> controller) {
    // TODO
  }

  @Override
  public boolean needAsynchronousAnimation () {
    return buildingTabsCount > 0;
  }

  private void addControllerTab (SharedBaseController<?> c) {
    registerController(c);
    controllers.add(c);
    pagerAdapter.notifyItemInserted(controllers.size() - 1);
    topCellView.getTopView().addItem(newItem(c));
    pagerAdapter.notifyDataSetChanged();
  }

  private void removeControllerTab (SharedBaseController<?> c) {
    int i = controllers.indexOf(c);
    if (i == -1)
      return;
    ViewController<?> removed = controllers.remove(i);
    if (removed != c)
      throw new IllegalStateException();
    pagerAdapter.notifyItemRemoved(i);
    unregisterController(c);
    topCellView.getTopView().removeItemAt(i);
    c.destroy();
    pagerAdapter.notifyDataSetChanged();
  }

  private int similarChatCount, similarBotsCount;

  private void setSimilarChatCount (boolean similarBots, int count) {
    boolean needSimilarChats = count > 0;
    @SharedChatsController.Mode int targetMode = similarBots ? SharedChatsController.Mode.SIMILAR_BOTS : SharedChatsController.Mode.SIMILAR_CHANNELS;
    final SharedChatsController existingChatsController = getCommonChatsController(targetMode);
    boolean hasSimilarChats = existingChatsController != null;
    if (similarBots) {
      this.similarBotsCount = count;
    } else {
      this.similarChatCount = count;
    }

    if (needSimilarChats != hasSimilarChats) {
      if (needSimilarChats) {
        SharedChatsController c = new SharedChatsController(context, tdlib);
        c.setMode(targetMode);
        c.setTotalCountWithPremium(count);
        addControllerTab(c);
      } else {
        removeControllerTab(existingChatsController);
      }
    }
  }

  private void getSimilarChatsCount (boolean similarBots, boolean returnLocal) {
    if (isEditing()) {
      return;
    }
    if (similarBots ? (mode != Mode.USER && mode != Mode.SECRET) : !isChannel()) {
      return;
    }
    TdApi.Function<TdApi.Count> function = similarBots ?
      new TdApi.GetBotSimilarBotCount(tdlib.chatUserId(getChatId()), returnLocal) :
      new TdApi.GetChatSimilarChatCount(getChatId(), returnLocal);
    tdlib.send(function, (similarChatCount, error) -> {
      int count;
      if (error != null) {
        Log.e("TDLib error getChatSimilarChatCount chatId:%d, bots:%b returnLocal:%b: %s", getChatId(), similarBots, returnLocal, TD.toErrorString(error));
        count = -1;
      } else {
        count = similarChatCount.count;
      }
      runOnUiThreadOptional(() ->
        setSimilarChatCount(similarBots, count)
      );
      if (returnLocal && count == -1) {
        getSimilarChatsCount(similarBots, false);
      }
    });
  }

  private void getMessageCount (TdApi.SearchMessagesFilter filter, boolean returnLocal) {
    tdlib.send(new TdApi.GetChatMessageCount(getChatId(), getTopicId(), filter, returnLocal), (messageCount, error) -> {
      int count;
      if (error != null) {
        Log.e("TDLib error getMessageCount chatId:%d, filter:%s, returnLocal:%b: %s", getChatId(), filter, returnLocal, TD.toErrorString(error));
        count = -1;
      } else {
        count = messageCount.count;
      }
      runOnUiThreadOptional(() -> {
        setMediaCount(filter, count);
        if (returnLocal && !isSyncTab(filter) && --buildingTabsCount == 0) {
          executeScheduledAnimation();
        }
      });
      if (returnLocal && count == -1) {
        getMessageCount(filter, false);
      }
    });
  }

  private SparseIntArray mediaCounters;

  private int getMediaCount (@TdApi.SearchMessagesFilter.Constructors int filterConstructor) {
    return mediaCounters != null ? mediaCounters.get(filterConstructor, -1) : -1;
  }

  private void increaseMediaCount (@NonNull TdApi.SearchMessagesFilter filter) {
    int mediaCount = getMediaCount(filter.getConstructor());
    if (mediaCount <= -1) {
      getMessageCount(filter, false);
    } else {
      mediaCounters.put(filter.getConstructor(), ++mediaCount);
      if (!isSyncTab(filter) && mediaCount == 1) {
        addMediaTab(filter);
      }
      updateMediaSubtitle();
    }
  }

  private void refreshCounters () {
    if (mediaCounters != null) {
      for (int i = 0; i < mediaCounters.size(); i++) {
        getMessageCount(Td.constructSearchMessagesFilter(mediaCounters.keyAt(i)), true);
      }
    }
  }

  private void setMediaCount (TdApi.SearchMessagesFilter filter, int count) {
    if (count == -1) {
      return;
    }
    int oldMediaCount = getMediaCount(filter.getConstructor());
    if (oldMediaCount == count || oldMediaCount > 0 && count <= 0) {
      return;
    }
    if (mediaCounters == null) {
      mediaCounters = new SparseIntArray(getFiltersOrder().length - SYNC_TAB_COUNT);
    }
    mediaCounters.put(filter.getConstructor(), count);
    if (!isSyncTab(filter) && oldMediaCount <= 0 && count > 0) {
      addMediaTab(filter);
    }
    updateMediaSubtitle();
  }

  private void addMediaTab (TdApi.SearchMessagesFilter filter) {
    TdApi.SearchMessagesFilter[] filters = getFiltersOrder();
    int visualIndex = 0;
    int count = controllers.size();
    while (visualIndex < count && !SharedBaseController.isMediaController(controllers.get(visualIndex))) {
      visualIndex++;
    }
    if (visualIndex < count) {
      for (TdApi.SearchMessagesFilter lookupFilter : filters) {
        if (lookupFilter.getConstructor() == filter.getConstructor()) {
          break;
        }
        if (hasTab(lookupFilter, visualIndex)) {
          visualIndex++;
        }
      }
    }
    boolean append = visualIndex == count;
    if (append) {
      SharedBaseController<?> c = SharedBaseController.valueOf(context, tdlib, filter);
      controllers.add(c);
      registerController(c);
      pagerAdapter.notifyItemInserted(controllers.size() - 1);
      topCellView.getTopView().addItem(newItem(c));
    } else {
      SharedBaseController<?> c = controllers.get(visualIndex);
      if (SharedBaseController.isMediaController(c) && c.provideSearchFilter().getConstructor() == filter.getConstructor()) {
        return;
      }
      c = SharedBaseController.valueOf(context, tdlib, filter);
      controllers.add(visualIndex, c);
      registerController(c);
      pagerAdapter.notifyItemInserted(visualIndex);
      topCellView.getTopView().addItemAtIndex(newItem(c), visualIndex);
    }
    pagerAdapter.notifyDataSetChanged();
  }

  private boolean hasTab (TdApi.SearchMessagesFilter filter, int indexGuess) {
    if (controllers.isEmpty()) {
      return false;
    }
    if (indexGuess < 0)
      indexGuess = 0;
    int count = controllers.size();
    for (int i = indexGuess; i < count; i++) {
      SharedBaseController<?> c = controllers.get(i);
      if (SharedBaseController.isMediaController(c)) {
        TdApi.SearchMessagesFilter currentFilter = c.provideSearchFilter();
        if (filter.getConstructor() == currentFilter.getConstructor()) {
          return true;
        }
      }
    }
    return indexGuess > 0 && hasTab(filter, 0);
  }

  public static final int SYNC_TAB_COUNT = 3;
  private static TdApi.SearchMessagesFilter[] filtersOrder, filtersOrder2;

  private static boolean isSyncTab (TdApi.SearchMessagesFilter filter) {
    //noinspection SwitchIntDef
    switch (filter.getConstructor()) {
      case TdApi.SearchMessagesFilterPhotoAndVideo.CONSTRUCTOR:
      case TdApi.SearchMessagesFilterPhoto.CONSTRUCTOR:
      case TdApi.SearchMessagesFilterUrl.CONSTRUCTOR:
      case TdApi.SearchMessagesFilterDocument.CONSTRUCTOR:
        return true;
    }
    return false;
  }

  public static TdApi.SearchMessagesFilter[] getFiltersOrder () {
    boolean separate = Settings.instance().needSeparateMediaTab();
    TdApi.SearchMessagesFilter[] filters = separate ? filtersOrder2 : filtersOrder;
    if (filters != null)
      return filters;
    if (separate) {
      return (filtersOrder2 = new TdApi.SearchMessagesFilter[]{
        new TdApi.SearchMessagesFilterPhoto(),
        new TdApi.SearchMessagesFilterVideo(),
        new TdApi.SearchMessagesFilterDocument(),
        new TdApi.SearchMessagesFilterUrl(),
        new TdApi.SearchMessagesFilterAudio(),
        new TdApi.SearchMessagesFilterAnimation(),
        new TdApi.SearchMessagesFilterVoiceNote(),
        new TdApi.SearchMessagesFilterVideoNote()
      });
    } else {
      return (filtersOrder = new TdApi.SearchMessagesFilter[]{
        new TdApi.SearchMessagesFilterPhotoAndVideo(),
        new TdApi.SearchMessagesFilterDocument(),
        new TdApi.SearchMessagesFilterUrl(),
        new TdApi.SearchMessagesFilterAudio(),
        new TdApi.SearchMessagesFilterAnimation(),
        new TdApi.SearchMessagesFilterVoiceNote(),
        new TdApi.SearchMessagesFilterVideoNote()
      });
    }
  }

  private int buildingTabsCount;

  public static void fillMediaControllers (List<SharedBaseController<?>> controllers, BaseActivity context, Tdlib tdlib) {
    TdApi.SearchMessagesFilter[] filters = getFiltersOrder();
    ArrayUtils.ensureCapacity(controllers, controllers.size() + filters.length);
    for (TdApi.SearchMessagesFilter filter : filters) {
      controllers.add(SharedBaseController.valueOf(context, tdlib, filter));
    }
  }

  @Override
  public ViewController<?> createControllerForPosition (int position) {
    SharedBaseController<?> controller = getControllers().get(position);
    if (!controller.isPrepared()) {
      controller.setPrepared();
      controller.setArguments(new SharedBaseController.Args(chat.id, getTopicId()));
      controller.setParent(this);
    }
    return controller;
  }

  @Override
  public void onPrepareToShow (int position, ViewController<?> controller) {
    super.onPrepareToShow();
    controller.setBottomInset(extraBottomInset, extraBottomInsetWithoutIme);
    if (baseRecyclerView.getMeasuredWidth() != 0) {
      checkContentScrollY(controller);
    }
  }

  @Override
  public void onAfterHide (int position, ViewController<?> controller) {
  }

  // Manage chat

  private void manageChat () {
    if (supergroupFull != null || groupFull != null || (userFull != null && TD.canEditBot(user))) {
      ProfileController controller = new ProfileController(context, tdlib);
      controller.setArguments(new Args(chat, messageThread, true));
      navigateTo(controller);
    }
  }

  // Updates

  private void subscribeToUpdates () {
    if (!isEditing()) {
      tdlib.listeners().subscribeToMessageUpdates(chat.id, this);
      tdlib.listeners().subscribeToSettingsUpdates(this);
    }

    tdlib.listeners().subscribeToChatUpdates(chat.id, this);

    switch (mode) {
      case Mode.USER:
      case Mode.SECRET:
      case Mode.EDIT_BOT_USER: {
        tdlib.cache().subscribeToUserUpdates(user.id, this);
        if (mode == Mode.SECRET) {
          tdlib.cache().subscribeToSecretChatUpdates(secretChat.id, this);
        }
        break;
      }
      case Mode.GROUP:
      case Mode.EDIT_GROUP: {
        tdlib.cache().subscribeToGroupUpdates(group.id, this);
        break;
      }
      case Mode.SUPERGROUP:
      case Mode.CHANNEL:
      case Mode.EDIT_CHANNEL:
      case Mode.EDIT_SUPERGROUP: {
        tdlib.cache().subscribeToSupergroupUpdates(supergroup.id, this);
        break;
      }
    }
  }

  private void unsubscribeFromUpdates () {
    if (!isEditing()) {
      tdlib.listeners().unsubscribeFromMessageUpdates(chat.id, this);
      tdlib.listeners().unsubscribeFromSettingsUpdates(this);
    }

    tdlib.listeners().unsubscribeFromChatUpdates(chat.id, this);
    switch (mode) {
      case Mode.USER:
      case Mode.SECRET: {
        tdlib.cache().unsubscribeFromUserUpdates(user.id, this);
        if (mode == Mode.SECRET) {
          tdlib.cache().unsubscribeFromSecretChatUpdates(secretChat.id, this);
        }
        break;
      }
      case Mode.GROUP:
      case Mode.EDIT_GROUP: {
        tdlib.cache().unsubscribeFromGroupUpdates(group.id, this);
        break;
      }
      case Mode.CHANNEL:
      case Mode.SUPERGROUP:
      case Mode.EDIT_CHANNEL:
      case Mode.EDIT_SUPERGROUP: {
        tdlib.cache().unsubscribeFromSupergroupUpdates(supergroup.id, this);
        break;
      }
    }
  }

  @Override
  public void onUserUpdated (final TdApi.User user) {
    if (isUserMode() && this.user != null && this.user.id == user.id) {
      runOnUiThreadOptional(() -> {
        ProfileController.this.user = user;
        updateHeader(true);
        if (mode != Mode.EDIT_BOT_USER) {
          checkUsername();
          checkPhone();
        } else if (!TD.canEditBot(user)) {
          // Bot is no longer editable.
          // This is possible when the account got deleted while this screen is open.
          navigateBack();
        } else {
          updateValuedItem(R.id.btn_username);
          checkDoneButton();
        }
      });
    }
  }

  private void processUserFull (final TdApi.UserFullInfo userFull) {
    if (userFull == null) {
      return;
    }
    final boolean isUpdate = this.userFull != null;
    this.userFull = userFull;

    if (!isUpdate) {
      prepareFullCells(userFull);
    }

    tdlib.uiExecute(() -> {
      if (isUpdate) {
        checkUserButtons();
        checkGroupsInCommon();
        checkDescription();
        xgramCheckBusiness();
        if (mode == Mode.EDIT_BOT_USER) {
          updateValuedItem(R.id.btn_botDescription);
        }
      } else {
        addFullCells(userFull);
      }
    });
  }

  @Override
  public void onUserFullUpdated (final long userId, TdApi.UserFullInfo userFull) {
    processUserFull(userFull);
  }

  @Override
  public boolean needUserStatusUiUpdates () {
    return true;
  }

  @UiThread
  @Override
  public void onUserStatusChanged (final long userId, TdApi.UserStatus status, boolean uiOnly) {
    switch (mode) {
      case Mode.USER:
      case Mode.SECRET: {
        if (headerCell != null) {
          headerCell.setSubtitle(makeSubtitle(false));
          headerCell.setExpandedSubtitle(makeSubtitle(true));
        }
        break;
      }
    }
  }

  private void updateMediaSubtitle () {
    if (headerCell != null && needMediaSubtitle) {
      headerCell.setSubtitle(makeSubtitle(false));
      headerCell.setExpandedSubtitle(makeSubtitle(true));
    }
  }



  private CharSequence makeSubtitle (boolean isExpanded) {
    if (xgramTopicId != 0 && !needMediaSubtitle) {
      return Lang.getString(R.string.XgramTopicInChat, tdlib.chatTitle(chat));
    }
    if (needMediaSubtitle) {
      if (isExpanded) {
        return null;
      }
      ViewController<?> c = findCurrentCachedController();
      if (c != null) {
        if (c instanceof SharedChatsController) {
          switch (((SharedChatsController) c).getMode()) {
            case SharedChatsController.Mode.GROUPS_IN_COMMON: {
              if (userFull != null && userFull.groupInCommonCount > 0) {
                return Lang.pluralBold(R.string.xGroups, userFull.groupInCommonCount);
              }
              break;
            }
            case SharedChatsController.Mode.SIMILAR_CHANNELS: {
              return Lang.pluralBold(R.string.xSimilarChannels, similarChatCount);
            }
            case SharedChatsController.Mode.SIMILAR_BOTS: {
              return Lang.pluralBold(R.string.xSimilarBots, similarBotsCount);
            }
            default:
              throw new IllegalStateException();
          }
        } else if (c instanceof SharedRestrictionController) {
          return Lang.getString(R.string.MediaRestricted);
        } else if (c instanceof SharedCommonController || c instanceof SharedMediaController) {
          TdApi.SearchMessagesFilter filter = ((SharedBaseController<?>) c).provideSearchFilter();
          if (filter != null) {
            int count = getMediaCount(filter.getConstructor());
            if (count == 0) {
              switch (filter.getConstructor()) {
                case TdApi.SearchMessagesFilterPhoto.CONSTRUCTOR:
                  return Lang.getString(R.string.TabEmptyPhotos);
                case TdApi.SearchMessagesFilterDocument.CONSTRUCTOR:
                  return Lang.getString(R.string.TabEmptyDocs);
                case TdApi.SearchMessagesFilterUrl.CONSTRUCTOR:
                  return Lang.getString(R.string.TabEmptyLinks);
                case TdApi.SearchMessagesFilterPhotoAndVideo.CONSTRUCTOR:
                case TdApi.SearchMessagesFilterAnimation.CONSTRUCTOR:
                case TdApi.SearchMessagesFilterAudio.CONSTRUCTOR:
                case TdApi.SearchMessagesFilterVideo.CONSTRUCTOR:
                case TdApi.SearchMessagesFilterVideoNote.CONSTRUCTOR:
                case TdApi.SearchMessagesFilterVoiceNote.CONSTRUCTOR:
                  return Lang.getString(R.string.TabEmptyMedias);
              }
            } else if (count > 0) {
              switch (filter.getConstructor()) {
                case TdApi.SearchMessagesFilterAnimation.CONSTRUCTOR:
                  return Lang.pluralBold(R.string.xGIFs, count);
                case TdApi.SearchMessagesFilterPhoto.CONSTRUCTOR:
                  return Lang.pluralBold(R.string.xPhotos, count);
                case TdApi.SearchMessagesFilterAudio.CONSTRUCTOR:
                  return Lang.pluralBold(R.string.xAudios, count);
                case TdApi.SearchMessagesFilterDocument.CONSTRUCTOR:
                  return Lang.pluralBold(R.string.xFiles, count);
                case TdApi.SearchMessagesFilterPhotoAndVideo.CONSTRUCTOR:
                  return Lang.pluralBold(R.string.xMedia, count);
                case TdApi.SearchMessagesFilterUrl.CONSTRUCTOR:
                  return Lang.pluralBold(R.string.xLinks, count);
                case TdApi.SearchMessagesFilterVideo.CONSTRUCTOR:
                  return Lang.pluralBold(R.string.xVideos, count);
                case TdApi.SearchMessagesFilterVideoNote.CONSTRUCTOR:
                  return Lang.pluralBold(R.string.xVideoMessages, count);
                case TdApi.SearchMessagesFilterVoiceNote.CONSTRUCTOR:
                  return Lang.pluralBold(R.string.xVoiceMessages, count);
              }
            }
          }
        }
      }
    }
    if (isExpanded) {
      return tdlib.status().chatStatusExpanded(chat);
    } else {
      return tdlib.status().chatStatus(chat);
    }
  }

  // Secret chats

  @Override
  public void onChatMessageTtlSettingChanged (long chatId, int messageAutoDeleteTime) {
    tdlib.ui().post(() -> {
      if (chat != null && chat.id == chatId) {
        final boolean res = tdlib.ui().updateTTLButton(getMenuId(), headerView, chat, false);
        if (headerView != null) {
          headerView.updateButton(getMenuId(), R.id.menu_btn_call, data -> data.setTranslationX(res ? 0f : Screen.dp(StopwatchHeaderButton.WIDTH)));
        }
      }
    });
  }

  @Override
  public void onSecretChatUpdated (final TdApi.SecretChat newSecretChat) {
    tdlib.ui().post(() -> {
      if (chat != null && secretChat != null && secretChat.id == newSecretChat.id) {
        secretChat = newSecretChat;
        checkEncryptionKey();
      }
    });
  }

  // Groups

  @Override
  public void onBasicGroupUpdated (final TdApi.BasicGroup basicGroup, boolean migratedToSupergroup) {
    if (mode == Mode.GROUP || mode == Mode.EDIT_GROUP) {
      runOnUiThreadOptional(() -> {
        if (ProfileController.this.group != null && ProfileController.this.group.id == basicGroup.id) {
          ProfileController.this.group = basicGroup;
          setHeaderText();
          if (migratedToSupergroup) {
            replaceWithSupergroup(basicGroup.upgradedToSupergroupId);
          }
        }
      });
    }
  }

  private void processGroupFull (final TdApi.BasicGroupFullInfo groupFull) {
    if (groupFull == null) {
      return;
    }

    final boolean isUpdate = this.groupFull != null;
    this.groupFull = groupFull;

    if (!isUpdate) {
      prepareFullCells(groupFull);
    }

    tdlib.uiExecute(() -> {
      if (!isDestroyed()) {
        if (isUpdate) {
          setHeaderText();
          checkDescription();
        } else {
          addFullCells(groupFull);
        }
      }
    });
  }

  @Override
  public void onBasicGroupFullUpdated (final long basicGroupId, final TdApi.BasicGroupFullInfo basicGroupFull) {
    processGroupFull(basicGroupFull);
  }

  @Override
  public void onChatOnlineMemberCountChanged (long chatId, int onlineMemberCount) {
    runOnUiThreadOptional(() -> {
      if (getChatId() == chatId) {
        setHeaderText();
      }
    });
  }

  // Channels

  @Override
  public void onSupergroupUpdated (final TdApi.Supergroup supergroup) {
    if (mode == Mode.CHANNEL || mode == Mode.SUPERGROUP) {
      runOnUiThreadOptional(() -> {
        if (ProfileController.this.supergroup != null && ProfileController.this.supergroup.id == supergroup.id) {
          ProfileController.this.supergroup = supergroup;
          checkUsername();
          checkEasterEggs();
          checkConvertToBroadcastGroup();
          updateHeader(false);
        }
      });
    } else if (mode == Mode.EDIT_CHANNEL || mode == Mode.EDIT_SUPERGROUP) {
      runOnUiThreadOptional(() -> {
        if (ProfileController.this.supergroup != null && ProfileController.this.supergroup.id == supergroup.id) {
          processEditContentChanged(supergroup);
        }
      });
    }
  }

  @SuppressLint("WrongThread")
  @AnyThread
  private void processChannelFull (final TdApi.SupergroupFullInfo supergroupFull) {
    if (supergroupFull == null) {
      return;
    }
    boolean isUpdate = this.supergroupFull != null;
    this.supergroupFull = supergroupFull;

    final Runnable act;

    if (!isUpdate) {
      if (mode == Mode.SUPERGROUP) {
        prepareSupergroupCells(supergroupFull);
      } else {
        prepareChannelCells(supergroupFull);
      }

      act = () -> {
        if (!isDestroyed()) {
          if (mode == Mode.SUPERGROUP) {
            addFullSupergroupCells(supergroupFull);
          } else {
            addFullChannelCells(supergroupFull);
          }
        }
      };

    } else {
      act = () -> {
        if (!isDestroyed()) {
          // updateValuedItem(R.id.btn_members);
          if (tdlib.canCreateInviteLink(chat)) {
            updateValuedItem(R.id.btn_inviteLink);
          }
          if (isEditing()) {
            updateValuedItem(R.id.btn_channelType);
            updateValuedItem(R.id.btn_linkedChat);
            updateValuedItem(R.id.btn_toggleAggressiveAntiSpam);
            updateValuedItem(R.id.btn_toggleHideMembers);
            if (mode == Mode.EDIT_CHANNEL || mode == Mode.EDIT_SUPERGROUP) {
              int i = baseAdapter.indexOfViewById(R.id.btn_linkedChat);
              boolean hasLinkedChat = i != -1;
              boolean needLinkedChat = canChangeInfo() && (mode == Mode.EDIT_CHANNEL || supergroupFull.linkedChatId != 0);
              if (hasLinkedChat != needLinkedChat) {
                boolean changed = false;
                if (needLinkedChat) {
                  i = baseAdapter.indexOfViewById(R.id.btn_channelType);
                  if (i != -1) {
                    baseAdapter.getItems().add(i + 1, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
                    baseAdapter.getItems().add(i + 2, newLinkedChatItem());
                    baseAdapter.notifyItemRangeInserted(i + 1, 2);
                    changed = true;
                  } else {
                    i = baseAdapter.indexOfViewById(R.id.btn_manageInviteLinks);
                    if (i != -1) {
                      baseAdapter.getItems().add(i, new ListItem(ListItem.TYPE_SEPARATOR_FULL));
                      baseAdapter.getItems().add(i, newLinkedChatItem());
                      baseAdapter.notifyItemRangeInserted(i, 2);
                      changed = true;
                    } else {
                      i = baseAdapter.indexOfViewById(R.id.shadowMiddle);
                      if (i != -1) {
                        baseAdapter.getItems().add(i + 1, new ListItem(ListItem.TYPE_SHADOW_TOP));
                        baseAdapter.getItems().add(i + 2, newLinkedChatItem());
                        baseAdapter.getItems().add(i + 3, new ListItem(ListItem.TYPE_SHADOW_BOTTOM));
                        baseAdapter.notifyItemRangeInserted(i + 1, 3);
                        changed = true;
                      }
                    }
                  }
                } else if (baseAdapter.indexOfViewById(R.id.btn_channelType) != -1) {
                  baseAdapter.removeRange(i - 1, 2);
                  changed = true;
                } else if (baseAdapter.indexOfViewById(R.id.btn_manageInviteLinks) != -1) {
                  baseAdapter.removeRange(i, 2);
                  changed = true;
                } else {
                  baseAdapter.removeRange(i - 1, 3);
                  changed = true;
                }
                if (changed) {
                  onItemsHeightProbablyChanged();
                }
              }
            }
            checkPrehistory();
          }
          checkDescription();
          checkManage();
          if (mode == Mode.EDIT_CHANNEL) {
            checkChannelMembers();
          }

          updateHeader(false);
        }
      };
    }
    tdlib.uiExecute(act);
  }

  @Override
  public void onSupergroupFullUpdated (final long supergroupId, final TdApi.SupergroupFullInfo newSupergroupFull) {
    processChannelFull(newSupergroupFull);
  }


  // Notifications and mute

  private void invalidateChatSettings (long chatId) {
    runOnUiThreadOptional(() -> {
      if (chat.id == chatId) {
        setHeaderMute(true);
        baseAdapter.updateValuedSettingById(R.id.btn_notifications);
        xgramUpdateActions();
      }
    });
  }

  private void invalidateChatSettings (TdApi.NotificationSettingsScope scope) {
    runOnUiThreadOptional(() -> {
      if (scope.getConstructor() == tdlib.notifications().scope(chat.id).getConstructor()) {
        setHeaderMute(true);
        baseAdapter.updateValuedSettingById(R.id.btn_notifications);
        xgramUpdateActions();
      }
    });
  }

  @Override
  public void onNotificationSettingsChanged (TdApi.NotificationSettingsScope scope, TdApi.ScopeNotificationSettings settings) {
    invalidateChatSettings(scope);
  }

  @Override
  public void onNotificationSettingsChanged (long chatId, TdApi.ChatNotificationSettings settings) {
    invalidateChatSettings(chatId);
  }

  @Override
  public void onNotificationChannelChanged (TdApi.NotificationSettingsScope scope) {
    invalidateChatSettings(scope);
  }

  @Override
  public void onNotificationChannelChanged (long chatId) {
    invalidateChatSettings(chatId);
  }

  // Chat updated

  @Override
  public void onChatAvailableReactionsUpdated (long chatId, TdApi.ChatAvailableReactions availableReactions) {
    runOnUiThreadOptional(() -> {
      if (chat.id == chatId) {
        updateAvailableReactions();
      }
    });
  }

  @Override
  public void onChatTitleChanged (final long chatId, final String title) {
    runOnUiThreadOptional(() -> {
      if (chat.id == chatId) {
        updateHeader(false);
      }
    });
  }

  @Override
  public void onChatPhotoChanged (final long chatId, final @Nullable TdApi.ChatPhotoInfo photo) {
    runOnUiThreadOptional(() -> {
      if (chat.id == chatId && xgramTopicId == 0) { // XGram: a topic shows its own icon
        setHeaderPhoto(true);
      }
    });
  }

  @Override
  public void onChatPermissionsChanged (long chatId, TdApi.ChatPermissions permissions) {
    runOnUiThreadOptional(() -> {
      if (chat.id == chatId && baseAdapter != null) {
        updateValuedItem(R.id.btn_chatPermissions);
      }
    });
  }

  // Messages

  @UiThread
  private void addMessage (TdApi.Message message) {
    if (filterMediaMessage(message) && getChatId() == message.chatId) {
      int filterConstructor = TD.makeFilterConstructor(message, false);
      if (filterConstructor != TdApi.SearchMessagesFilterEmpty.CONSTRUCTOR) {
        TdApi.SearchMessagesFilter[] filters = getFiltersOrder();
        for (TdApi.SearchMessagesFilter filter : filters) {
          if (filter.getConstructor() == filterConstructor) {
            increaseMediaCount(filter);
            break;
          }
        }
      }
    }

    iterateControllers(c ->
      c.addMessage(message)
    );
  }

  @UiThread
  private void removeMessages (long[] messageIds) {
    iterateControllers(c ->
      c.removeMessages(messageIds)
    );
    refreshCounters();
  }

  @UiThread
  private void editMessage (long messageId, TdApi.MessageContent content) {
    iterateControllers(c ->
      c.editMessage(messageId, content)
    );
  }

  public static boolean filterMediaMessage (TdApi.Message message) {
    return message.sendingState == null && message.schedulingState == null;
  }

  // Messages Updates

  @Override
  public void onNewMessage (final TdApi.Message message) {
    if (filterMediaMessage(message)) {
      runOnUiThreadOptional(() -> {
        addMessage(message);
      });
    }
  }

  @Override
  public void onMessageSendSucceeded (final TdApi.Message message, long oldMessageId) {
    runOnUiThreadOptional(() -> {
      if (chat.id == message.chatId) {
        addMessage(message);
      }
    });
  }

  @Override
  public void onMessageSendFailed (final TdApi.Message message, final long oldMessageId, TdApi.Error error) {
    runOnUiThreadOptional(() -> {
      if (chat.id == message.chatId) {
        removeMessages(new long[]{oldMessageId});
      }
    });
  }

  @Override
  public void onMessageContentChanged (final long chatId, final long messageId, final TdApi.MessageContent newContent) {
    runOnUiThreadOptional(() -> {
      if (chat.id == chatId) {
        editMessage(messageId, newContent);
      }
    });
  }

  @Override
  public void onMessagesDeleted (final long chatId, final long[] messageIds) {
    runOnUiThreadOptional(() -> {
      if (chat.id == chatId) {
        removeMessages(messageIds);
      }
    });
  }

  // Language

  @Override
  protected void handleLanguagePackEvent (int event, int arg1) {
    super.handleLanguagePackEvent(event, arg1);
    if (baseAdapter != null) {
      baseAdapter.onLanguagePackEvent(event, arg1);
    }
  }

  @Override
  protected void handleLanguageDirectionChange () {
    super.handleLanguageDirectionChange();
    if (aboutWrapper != null) {
      aboutWrapper.setTextFlagEnabled(Text.FLAG_ALIGN_RIGHT, Lang.rtl());
      if (baseAdapter != null)
        updateValuedItem(R.id.btn_description);
    }
    if (topCellView != null) {
      topCellView.checkRtl();
    }
    if (pseudoHeaderWrap != null) {
      int childCount = pseudoHeaderWrap.getChildCount();
      for (int i = 0; i < childCount; i++) {
        View view = pseudoHeaderWrap.getChildAt(i);
        if (Views.setGravity(view, Lang.rtl() ? Gravity.LEFT : Gravity.RIGHT)) {
          if (view instanceof HeaderButton) {
            FrameLayout.LayoutParams params = ((FrameLayout.LayoutParams) view.getLayoutParams());
            if (Lang.rtl()) {
              params.leftMargin = Screen.dp(12f);
              params.rightMargin = 0;
            } else {
              params.rightMargin = Screen.dp(12f);
              params.leftMargin = 0;
            }
            view.setTranslationX(Math.abs(view.getTranslationX()) * (Lang.rtl() ? 1f : -1f));
          }
          Views.updateLayoutParams(view);
        }
      }
    }
    if (Views.setGravity(counterView, Lang.rtl() ? Gravity.RIGHT : Gravity.LEFT))
      Views.updateLayoutParams(counterView);
    if (Views.setGravity(counterDismiss, Lang.rtl() ? Gravity.RIGHT : Gravity.LEFT))
      Views.updateLayoutParams(counterDismiss);

    if (pager != null) {
      pager.checkRtl();
    }
  }
}
