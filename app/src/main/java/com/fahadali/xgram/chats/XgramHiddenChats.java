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

import android.text.InputType;
import android.widget.Toast;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.ChatFilter;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.ChatsController;
import org.thunderdog.challegram.unsorted.Settings;
import org.thunderdog.challegram.widget.MaterialEditTextGroup;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Hidden chats (as in Plus Messenger): chats the user hides behind a password. They leave Chats, the folders, the
 * Archive, search and the share and forward pickers, and don't notify; Settings, Privacy, Hidden chats asks for the
 * password and lists them. Per account, on this phone only: nothing changes on Telegram's side. The password is kept
 * as a salted hash. Forgetting it can only show all the chats again (nothing is lost, they come back to Chats).
 */
public final class XgramHiddenChats {
  private XgramHiddenChats () { }

  public static final String PREFIX = "xgram_hc_";
  public static final String PIN_PREFIX = "xgram_hcp_";

  public interface Listener {
    /** Any thread. */
    void onHiddenChatsChanged (int accountId, long[] chatIds);
  }

  /** The filter of the Hidden chats screen: the one list that shows them. */
  public static final class Filter implements ChatFilter {
    private final Tdlib tdlib;

    Filter (Tdlib tdlib) {
      this.tdlib = tdlib;
    }

    @Override
    public boolean accept (TdApi.Chat chat) {
      return isHidden(tdlib, chat.id);
    }

    @Override
    public int getEmptyStringRes () {
      return R.string.XgramHiddenChatsEmpty;
    }
  }

  private static final List<Listener> listeners = new CopyOnWriteArrayList<>();
  private static Set<String> keys;

  public static void addListener (Listener listener) {
    listeners.add(listener);
  }

  public static void removeListener (Listener listener) {
    listeners.remove(listener);
  }

  private static synchronized Set<String> keys () {
    if (keys == null) {
      keys = ConcurrentHashMap.newKeySet();
      for (me.vkryl.leveldb.LevelDB.Entry entry : Settings.instance().pmc().find(PREFIX)) {
        keys.add(entry.key());
      }
    }
    return keys;
  }

  private static String key (int accountId, long chatId) {
    return PREFIX + accountId + "_" + chatId;
  }

  private static String pinKey (int accountId) {
    return PIN_PREFIX + accountId + "_pin";
  }

  private static String hintKey (int accountId) {
    return PIN_PREFIX + accountId + "_hint";
  }

  private static String hintOf (Tdlib tdlib) {
    final String hint = Settings.instance().pmc().getString(hintKey(tdlib.id()), "");
    return hint != null ? hint : "";
  }

  public static void forgetAccount (int accountId) {
    com.fahadali.xgram.XgramAccountData.removeKeys(keys(), PREFIX + accountId + "_");
  }

  public static boolean isHidden (Tdlib tdlib, long chatId) {
    return chatId != 0 && keys().contains(key(tdlib.id(), chatId));
  }

  public static boolean hasAny (Tdlib tdlib) {
    final String prefix = PREFIX + tdlib.id() + "_";
    for (String k : keys()) {
      if (k.startsWith(prefix)) {
        return true;
      }
    }
    return false;
  }

  public static long[] hiddenIds (Tdlib tdlib) {
    final String prefix = PREFIX + tdlib.id() + "_";
    me.vkryl.core.collection.LongList ids = new me.vkryl.core.collection.LongList(10);
    for (String k : keys()) {
      if (k.startsWith(prefix)) {
        try {
          ids.append(Long.parseLong(k.substring(prefix.length())));
        } catch (NumberFormatException ignored) { }
      }
    }
    return ids.get();
  }

  public static boolean canHide (Tdlib tdlib, @Nullable TdApi.Chat chat) {
    return chat != null && chat.id != tdlib.selfChatId();
  }

  private static void setHidden (Tdlib tdlib, long[] chatIds, boolean hidden) {
    for (long chatId : chatIds) {
      final String key = key(tdlib.id(), chatId);
      if (hidden) {
        keys().add(key);
        Settings.instance().pmc().putBoolean(key, true);
      } else {
        keys().remove(key);
        Settings.instance().pmc().remove(key);
      }
      if (hidden) {
        tdlib.notifications().xgramRemoveChatNotifications(chatId); // what it already showed goes too
      }
    }
    for (Listener listener : listeners) {
      listener.onHiddenChatsChanged(tdlib.id(), chatIds);
    }
  }

  // Password

  private static boolean hasPin (Tdlib tdlib) {
    return !Settings.instance().pmc().getString(pinKey(tdlib.id()), "").isEmpty();
  }

  private static String hash (String salt, String pin) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] bytes = digest.digest((salt + ":" + pin).getBytes(StandardCharsets.UTF_8));
      StringBuilder b = new StringBuilder();
      for (byte x : bytes) {
        b.append(String.format("%02x", x));
      }
      return b.toString();
    } catch (Throwable t) {
      throw new IllegalStateException(t);
    }
  }

  private static void savePin (Tdlib tdlib, String pin) {
    byte[] saltBytes = new byte[16];
    new SecureRandom().nextBytes(saltBytes);
    StringBuilder salt = new StringBuilder();
    for (byte x : saltBytes) {
      salt.append(String.format("%02x", x));
    }
    Settings.instance().pmc().putString(pinKey(tdlib.id()), salt + ":" + hash(salt.toString(), pin));
  }

  private static boolean checkPin (Tdlib tdlib, String pin) {
    final String stored = Settings.instance().pmc().getString(pinKey(tdlib.id()), "");
    final int i = stored.indexOf(':');
    if (i <= 0) {
      return false;
    }
    final String salt = stored.substring(0, i);
    return MessageDigest.isEqual(stored.substring(i + 1).getBytes(StandardCharsets.UTF_8), hash(salt, pin).getBytes(StandardCharsets.UTF_8));
  }

  private static MaterialEditTextGroup askPassword (ViewController<?> context, int titleRes, int hintRes, ViewController.InputAlertCallback callback) {
    MaterialEditTextGroup input = context.openInputAlert(Lang.getString(titleRes), Lang.getString(hintRes), R.string.Done, R.string.Cancel, null, callback, true);
    input.getEditText().setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
    return input;
  }

  /** A new password, typed twice; then [after]. */
  private static void createPin (ViewController<?> context, Runnable after) {
    askPassword(context, R.string.XgramHiddenChatsSetPassword, R.string.XgramHiddenChatsPasswordHint, (inputView, first) -> {
      if (first.trim().length() < 4) {
        UI.showToast(R.string.XgramHiddenChatsPasswordShort, Toast.LENGTH_SHORT);
        return false;
      }
      UI.post(() -> askPassword(context, R.string.XgramHiddenChatsRepeatPassword, R.string.XgramHiddenChatsPasswordHint, (inputView2, second) -> {
        if (!second.equals(first)) {
          UI.showToast(R.string.XgramHiddenChatsPasswordMismatch, Toast.LENGTH_SHORT);
          return false;
        }
        savePin(context.tdlib(), first);
        after.run();
        // Then an optional hint, shown when the password is asked for (Skip just closes it)
        UI.post(() -> context.openInputAlert(Lang.getString(R.string.XgramHiddenChatsHintTitle), Lang.getString(R.string.XgramHiddenChatsHintPlaceholder), R.string.Done, R.string.XgramHiddenChatsSkip, null, (inputView3, hint) -> {
          final String trimmed = hint.trim();
          if (trimmed.equals(first)) {
            UI.showToast(R.string.XgramHiddenChatsHintIsPassword, Toast.LENGTH_SHORT);
            return false;
          }
          if (trimmed.isEmpty()) {
            Settings.instance().pmc().remove(hintKey(context.tdlib().id()));
          } else {
            Settings.instance().pmc().putString(hintKey(context.tdlib().id()), trimmed);
          }
          return true;
        }, true), 250);
        return true;
      }), 250);
      return true;
    });
  }

  private static int wrongTries;

  /** Asks for the password (or sets one the first time), then [after]. After 3 wrong ones: "Forgot password?". */
  private static void unlock (ViewController<?> context, Runnable after) {
    if (!hasPin(context.tdlib())) {
      createPin(context, after);
      return;
    }
    final String hint = hintOf(context.tdlib());
    final MaterialEditTextGroup input = askPassword(context, R.string.XgramHiddenChatsEnterPassword, R.string.XgramHiddenChatsPasswordHint, (inputView, pin) -> {
      if (checkPin(context.tdlib(), pin)) {
        wrongTries = 0;
        after.run();
        return true;
      }
      if (++wrongTries >= 3) {
        wrongTries = 0;
        UI.post(() -> forgotPassword(context), 250); // the dialog closes first
        return true;
      }
      UI.showToast(hint.isEmpty() ? Lang.getString(R.string.XgramHiddenChatsWrongPassword) : Lang.getString(R.string.XgramHiddenChatsWrongPasswordHint, hint), Toast.LENGTH_LONG);
      return false;
    });
    if (!hint.isEmpty()) {
      input.setHint(Lang.getString(R.string.XgramHiddenChatsHintShown, hint)); // the hint as the field's label
    }
  }

  // Actions

  /** The chat menu's "Hide chat": the first time, the password is set first. */
  public static void hide (ViewController<?> context, long chatId) {
    hide(context, new long[] {chatId});
  }

  /** Several chats at once (the selection's ⋮). */
  public static void hide (ViewController<?> context, long[] selected) {
    final Tdlib tdlib = context.tdlib();
    final me.vkryl.core.collection.LongList ids = new me.vkryl.core.collection.LongList(selected.length);
    for (long chatId : selected) {
      if (canHide(tdlib, tdlib.chat(chatId))) {
        ids.append(chatId); // never Saved Messages
      }
    }
    final long[] chatIds = ids.get();
    if (chatIds.length == 0) {
      return;
    }
    final Runnable hide = () -> {
      setHidden(tdlib, chatIds, true);
      UI.showToast(R.string.XgramHiddenChatsHidden, Toast.LENGTH_LONG);
    };
    if (hasPin(tdlib)) {
      hide.run();
    } else {
      createPin(context, hide);
    }
  }

  /** "Unhide chat" (in the Hidden chats screen, which was unlocked to get there). */
  public static void unhide (ViewController<?> context, long chatId) {
    unhide(context, new long[] {chatId});
  }

  public static void unhide (ViewController<?> context, long[] chatIds) {
    setHidden(context.tdlib(), chatIds, false);
    UI.showToast(R.string.XgramHiddenChatsShown, Toast.LENGTH_SHORT);
    if (context instanceof ChatsController && ((ChatsController) context).getFilter() instanceof Filter) {
      context.navigateBack(); // its list doesn't follow changes: the chat is back in Chats
    }
  }

  /** Settings, Privacy, Hidden chats: the password, then the list. */
  public static void open (ViewController<?> context) {
    final Tdlib tdlib = context.tdlib();
    if (!hasPin(tdlib) && !hasAny(tdlib)) {
      context.openAlert(R.string.XgramHiddenChats, Lang.getString(R.string.XgramHiddenChatsIntro), Lang.getString(R.string.OK), (dialog, which) -> { }, 0);
      return;
    }
    unlock(context, () -> {
      ChatsController c = new ChatsController(context.context(), tdlib);
      c.setArguments(new ChatsController.Arguments(new Filter(tdlib)));
      // The app's navigation, not the controller's: a chat list page of the main screen has none of its own (so
      // opening from All chats did nothing). After the password dialog has closed.
      UI.post(() -> context.context().navigation().navigateTo(c), 250);
    });
  }

  /** The password is forgotten: every hidden chat comes back to Chats and the password goes. */
  public static void forgotPassword (ViewController<?> context) {
    final Tdlib tdlib = context.tdlib();
    context.openAlert(R.string.XgramHiddenChatsForgot, Lang.getString(R.string.XgramHiddenChatsForgotInfo), Lang.getString(R.string.XgramHiddenChatsShowAll), (dialog, which) -> {
      setHidden(tdlib, hiddenIds(tdlib), false);
      Settings.instance().pmc().remove(pinKey(tdlib.id()));
      Settings.instance().pmc().remove(hintKey(tdlib.id()));
    }, 0);
  }

  /** Contacts lists: people whose chat is hidden don't show there either. */
  public static long[] filterUsers (Tdlib tdlib, long[] userIds) {
    if (userIds == null || userIds.length == 0 || !hasAny(tdlib)) {
      return userIds;
    }
    me.vkryl.core.collection.LongList out = new me.vkryl.core.collection.LongList(userIds.length);
    for (long userId : userIds) {
      if (!isHidden(tdlib, tgx.td.ChatId.fromUserId(userId))) {
        out.append(userId);
      }
    }
    return out.size() == userIds.length ? userIds : out.get();
  }

  /** A search result or picker row that must not show. */
  public static long[] filter (Tdlib tdlib, long[] chatIds) {
    if (chatIds == null || chatIds.length == 0 || !hasAny(tdlib)) {
      return chatIds;
    }
    me.vkryl.core.collection.LongList out = new me.vkryl.core.collection.LongList(chatIds.length);
    for (long chatId : chatIds) {
      if (!isHidden(tdlib, chatId)) {
        out.append(chatId);
      }
    }
    return out.size() == chatIds.length ? chatIds : out.get();
  }
}
