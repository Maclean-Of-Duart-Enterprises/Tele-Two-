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

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.telegram.MessageListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import me.vkryl.core.lambda.RunnableData;

/**
 * @all in a group, which Telegram never had. Whoever may pin there gets Rose's loud pin: the message is sent, then
 * pinned with a notification, so every member hears of it. Anyone else gets a mention of every member (the most
 * recently active ones, up to {@link #MAX_MENTIONS}) hidden in the message: each of them gets a mention notification.
 */
public final class XgramAtAll {
  private static final Pattern AT_ALL = Pattern.compile("(?i)(?<![\\w@])@all(?!\\w)");
  private static final int MAX_MENTIONS = 100;
  private static final String HIDDEN = "⁣"; // invisible separator: one per mention
  private static final long PIN_WAIT_MS = 2 * 60_000L;

  private XgramAtAll () { }

  private static int find (@Nullable TdApi.FormattedText text) {
    if (text == null || text.text == null) {
      return -1;
    }
    final Matcher m = AT_ALL.matcher(text.text);
    return m.find() ? m.start() : -1;
  }

  /** Whether {@code text} is for everyone in {@code chat}: it has @all and the chat is a group. */
  public static boolean wants (Tdlib tdlib, @Nullable TdApi.Chat chat, TdApi.FormattedText text) {
    if (chat == null || find(text) < 0 || text.text.contains(HIDDEN)) { // HIDDEN: its mentions are in already
      return false;
    }
    switch (chat.type.getConstructor()) {
      case TdApi.ChatTypeBasicGroup.CONSTRUCTOR:
        return true;
      case TdApi.ChatTypeSupergroup.CONSTRUCTOR:
        return !((TdApi.ChatTypeSupergroup) chat.type).isChannel;
    }
    return false;
  }

  /** Gets {@code text} ready, then {@code send} gets what to send (on the main thread). */
  public static void prepare (Tdlib tdlib, TdApi.Chat chat, TdApi.FormattedText text, RunnableData<TdApi.FormattedText> send) {
    if (tdlib.canPinMessages(chat)) {
      pinWhenSent(tdlib, chat.id);
      send.runWithData(text);
      return;
    }
    final RunnableData<List<Long>> withMembers = userIds -> UI.post(() -> send.runWithData(withMentions(text, userIds)));
    if (chat.type.getConstructor() == TdApi.ChatTypeSupergroup.CONSTRUCTOR) {
      final long supergroupId = ((TdApi.ChatTypeSupergroup) chat.type).supergroupId;
      tdlib.client().send(new TdApi.GetSupergroupMembers(supergroupId, new TdApi.SupergroupMembersFilterRecent(), 0, 200), result ->
        withMembers.runWithData(userIds(tdlib, result instanceof TdApi.ChatMembers ? ((TdApi.ChatMembers) result).members : null))
      );
    } else {
      final long basicGroupId = ((TdApi.ChatTypeBasicGroup) chat.type).basicGroupId;
      tdlib.client().send(new TdApi.GetBasicGroupFullInfo(basicGroupId), result ->
        withMembers.runWithData(userIds(tdlib, result instanceof TdApi.BasicGroupFullInfo ? ((TdApi.BasicGroupFullInfo) result).members : null))
      );
    }
  }

  private static List<Long> userIds (Tdlib tdlib, @Nullable TdApi.ChatMember[] members) {
    final List<Long> ids = new ArrayList<>();
    if (members == null) {
      return ids;
    }
    final long me = tdlib.myUserId();
    for (TdApi.ChatMember member : members) {
      if (ids.size() >= MAX_MENTIONS) {
        break;
      }
      if (member.memberId.getConstructor() != TdApi.MessageSenderUser.CONSTRUCTOR) {
        continue;
      }
      final long userId = ((TdApi.MessageSenderUser) member.memberId).userId;
      final int status = member.status.getConstructor();
      if (userId == me || status == TdApi.ChatMemberStatusLeft.CONSTRUCTOR || status == TdApi.ChatMemberStatusBanned.CONSTRUCTOR) {
        continue;
      }
      if (TD.isBot(tdlib.cache().user(userId))) {
        continue;
      }
      ids.add(userId);
    }
    return ids;
  }

  /** {@code text} with a hidden mention of each of {@code userIds} right after its @all. */
  private static TdApi.FormattedText withMentions (TdApi.FormattedText text, List<Long> userIds) {
    final int at = find(text);
    if (at < 0 || userIds.isEmpty()) {
      return text;
    }
    final int insertAt = at + 4;
    final int n = userIds.size();
    final StringBuilder b = new StringBuilder(text.text.length() + n);
    b.append(text.text, 0, insertAt);
    for (int i = 0; i < n; i++) {
      b.append(HIDDEN);
    }
    b.append(text.text, insertAt, text.text.length());
    final List<TdApi.TextEntity> entities = new ArrayList<>();
    if (text.entities != null) {
      for (TdApi.TextEntity e : text.entities) {
        int offset = e.offset, length = e.length;
        if (offset >= insertAt) {
          offset += n;
        } else if (offset + length > insertAt) {
          length += n; // around the @all: it covers the mentions too
        }
        entities.add(new TdApi.TextEntity(offset, length, e.type));
      }
    }
    for (int i = 0; i < n; i++) {
      entities.add(new TdApi.TextEntity(insertAt + i, 1, new TdApi.TextEntityTypeMentionName(userIds.get(i))));
    }
    return new TdApi.FormattedText(b.toString(), entities.toArray(new TdApi.TextEntity[0]));
  }

  /** The next message of mine with @all that reaches the server in this chat is pinned loudly. */
  private static final java.util.Set<String> waitingToPin = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

  private static void pinWhenSent (Tdlib tdlib, long chatId) {
    final String key = tdlib.accountId() + ":" + chatId;
    if (!waitingToPin.add(key)) {
      return; // asked again for the same send (a question before sending came in between)
    }
    final MessageListener[] holder = new MessageListener[1];
    final Runnable stop = () -> {
      waitingToPin.remove(key);
      if (holder[0] != null) {
        tdlib.listeners().unsubscribeFromMessageUpdates(chatId, holder[0]);
        holder[0] = null;
      }
    };
    holder[0] = new MessageListener() {
      @Override
      public void onMessageSendSucceeded (TdApi.Message message, long oldMessageId) {
        if (message.chatId != chatId || !message.isOutgoing || message.content.getConstructor() != TdApi.MessageText.CONSTRUCTOR ||
          find(((TdApi.MessageText) message.content).text) < 0) {
          return;
        }
        UI.post(stop);
        tdlib.client().send(new TdApi.PinChatMessage(chatId, message.id, false, false), tdlib.typedOkHandler());
      }
    };
    tdlib.listeners().subscribeToMessageUpdates(chatId, holder[0]);
    UI.post(stop, PIN_WAIT_MS);
  }
}
