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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tgx.td.ChatId;

/**
 * Messaging people (and groups) who charge Stars for each message, like official Telegram: the chat opens normally
 * ("Message for ⭐ N" in the box), sending asks to pay first (or not again in this chat until the app restarts), and
 * anything that still comes back unpaid (a photo, a sticker...) offers Pay and send.
 */
public final class XgramPaidMessages {
  private XgramPaidMessages () { }

  /** Chats where "Don't ask again" was picked (this session). */
  private static final Set<Long> NO_ASK = new HashSet<>();

  /** Stars per message the current account pays in this chat, 0 when free. */
  public static long starsPerMessage (@NonNull Tdlib tdlib, long chatId) {
    if (ChatId.isUserChat(chatId)) {
      long userId = tdlib.chatUserId(chatId);
      TdApi.UserFullInfo full = tdlib.cache().userFull(userId, false);
      if (full != null) {
        return full.outgoingPaidMessageStarCount;
      }
      TdApi.User user = tdlib.chatUser(chatId);
      return user != null ? user.paidMessageStarCount : 0;
    }
    if (ChatId.isSupergroup(chatId)) {
      TdApi.ChatMemberStatus status = tdlib.chatStatus(chatId);
      if (status != null && TD.isAdmin(status)) {
        return 0;
      }
      TdApi.SupergroupFullInfo full = tdlib.cache().supergroupFull(ChatId.toSupergroupId(chatId), false);
      if (full != null) {
        return full.outgoingPaidMessageStarCount;
      }
      TdApi.Supergroup supergroup = tdlib.chatToSupergroup(chatId);
      return supergroup != null ? supergroup.paidMessageStarCount : 0;
    }
    return 0;
  }

  public static boolean asksBeforeSending (long chatId) {
    synchronized (NO_ASK) {
      return !NO_ASK.contains(chatId);
    }
  }

  /** "Send for ⭐ N?": Pay and send, Pay and don't ask again (this chat), Cancel. */
  public static void confirm (@NonNull ViewController<?> c, long chatId, long totalStars, int messageCount, @NonNull Runnable onPay) {
    String title = Lang.getString(R.string.XgramPaidConfirm, c.tdlib().chatTitleShort(chatId), messageCount, totalStars);
    c.showOptions(title,
      new int[] {R.id.btn_xgramPaidSend, R.id.btn_xgramPaidSendNoAsk, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramPaidSend, totalStars), Lang.getString(R.string.XgramPaidSendNoAsk), Lang.getString(R.string.Cancel)},
      new int[] {ViewController.OptionColor.BLUE, ViewController.OptionColor.NORMAL, ViewController.OptionColor.NORMAL},
      new int[] {R.drawable.baseline_premium_star_24, R.drawable.baseline_premium_star_24, R.drawable.baseline_cancel_24},
      (itemView, id) -> {
        if (id == R.id.btn_xgramPaidSendNoAsk) {
          synchronized (NO_ASK) {
            NO_ASK.add(chatId);
          }
          onPay.run();
        } else if (id == R.id.btn_xgramPaidSend) {
          onPay.run();
        }
        return true;
      });
  }

  /** The same options with this many Stars (one object per part: they are shared otherwise). */
  public static TdApi.MessageSendOptions withStars (@Nullable TdApi.MessageSendOptions o, long stars) {
    if (o == null) {
      o = new TdApi.MessageSendOptions();
    }
    return new TdApi.MessageSendOptions(o.suggestedPostInfo, o.disableNotification, o.fromBackground, o.protectContent,
      o.allowPaidBroadcast, stars, o.updateOrderOfInstalledStickerSets, o.schedulingState, o.effectId, o.sendingId, o.onlyPreview);
  }

  /** Puts the price on each send (an album pays per message); returns the total. */
  public static long applyStars (@NonNull List<TdApi.Function<?>> functions, long perMessage) {
    long total = 0;
    for (TdApi.Function<?> function : functions) {
      if (function instanceof TdApi.SendMessage) {
        TdApi.SendMessage send = (TdApi.SendMessage) function;
        send.options = withStars(send.options, perMessage);
        total += perMessage;
      } else if (function instanceof TdApi.SendMessageAlbum) {
        TdApi.SendMessageAlbum album = (TdApi.SendMessageAlbum) function;
        long stars = perMessage * album.inputMessageContents.length;
        album.options = withStars(album.options, stars);
        total += stars;
      }
    }
    return total;
  }

  /** Total for these sends, without changing them. */
  public static long totalFor (@NonNull List<TdApi.Function<?>> functions, long perMessage) {
    long total = 0;
    for (TdApi.Function<?> function : functions) {
      if (function instanceof TdApi.SendMessage) {
        total += perMessage;
      } else if (function instanceof TdApi.SendMessageAlbum) {
        total += perMessage * ((TdApi.SendMessageAlbum) function).inputMessageContents.length;
      }
    }
    return total;
  }

  // Sent without paying (media, stickers...): Telegram says how much; offer to pay and send them again

  private static final Map<Long, List<long[]>> FAILED = new HashMap<>(); // chat → [message id, stars]

  public static void onSendFailed (@NonNull ViewController<?> c, @NonNull TdApi.Message message) {
    if (!(message.sendingState instanceof TdApi.MessageSendingStateFailed)) {
      return;
    }
    long required = ((TdApi.MessageSendingStateFailed) message.sendingState).requiredPaidMessageStarCount;
    if (required <= 0) {
      return;
    }
    final long chatId = message.chatId;
    boolean first;
    synchronized (FAILED) {
      List<long[]> list = FAILED.get(chatId);
      first = list == null;
      if (first) {
        list = new ArrayList<>();
        FAILED.put(chatId, list);
      }
      list.add(new long[] {message.id, required});
    }
    if (!first) {
      return;
    }
    // An album fails message by message: wait a moment and ask once for all of them
    UI.post(() -> {
      List<long[]> list;
      synchronized (FAILED) {
        list = FAILED.remove(chatId);
      }
      if (list == null || list.isEmpty() || c.isDestroyed()) {
        return;
      }
      long[] ids = new long[list.size()];
      long total = 0;
      for (int i = 0; i < ids.length; i++) {
        ids[i] = list.get(i)[0];
        total += list.get(i)[1];
      }
      final long totalStars = total;
      Runnable resend = () -> c.tdlib().send(new TdApi.ResendMessages(chatId, ids, null, totalStars), (result, error) -> {
        if (error != null) {
          UI.showError(error);
        }
      });
      if (!asksBeforeSending(chatId)) {
        resend.run();
      } else {
        confirm(c, chatId, totalStars, ids.length, resend);
      }
    }, 400);
  }
}
