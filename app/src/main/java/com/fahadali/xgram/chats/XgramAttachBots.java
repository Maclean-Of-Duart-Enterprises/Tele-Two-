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

import com.fahadali.xgram.miniapps.XgramMiniApps;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibDelegate;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.ui.CreatePollController;
import org.thunderdog.challegram.ui.MessagesController;

import java.util.ArrayList;
import java.util.List;

/**
 * Attachment menu bots (wallets, shops, games…): the bots you added show up next to Poll in the attach sheet and open
 * as mini apps for the chat; t.me/bot?startattach links add the bot first (after asking) and open it.
 */
public final class XgramAttachBots {
  private XgramAttachBots () { }

  /** The added bots that can be opened in this chat. */
  public static List<TdApi.AttachmentMenuBot> forChat (Tdlib tdlib, long chatId) {
    List<TdApi.AttachmentMenuBot> list = new ArrayList<>();
    TdApi.Chat chat = tdlib.chat(chatId);
    if (chat == null) {
      return list;
    }
    for (TdApi.AttachmentMenuBot bot : tdlib.xgramAttachmentMenuBots()) {
      if (bot.isAdded && bot.showInAttachmentMenu && supports(tdlib, chat, bot)) {
        list.add(bot);
      }
    }
    return list;
  }

  private static boolean supports (Tdlib tdlib, TdApi.Chat chat, TdApi.AttachmentMenuBot bot) {
    switch (chat.type.getConstructor()) {
      case TdApi.ChatTypePrivate.CONSTRUCTOR: {
        if (tdlib.isSelfChat(chat)) {
          return bot.supportsSelfChat;
        }
        long userId = ((TdApi.ChatTypePrivate) chat.type).userId;
        if (userId == bot.botUserId) {
          return true;
        }
        return tdlib.isBotChat(chat) ? bot.supportsBotChats : bot.supportsUserChats;
      }
      case TdApi.ChatTypeBasicGroup.CONSTRUCTOR:
        return bot.supportsGroupChats;
      case TdApi.ChatTypeSupergroup.CONSTRUCTOR:
        return ((TdApi.ChatTypeSupergroup) chat.type).isChannel ? bot.supportsChannelChats : bot.supportsGroupChats;
      default:
        return false; // secret chats
    }
  }

  /**
   * The attach sheet's Poll button: Poll, Checklist (Premium) and the added bots in one menu. Returns false when
   * there is nothing besides the poll (the caller opens the poll editor right away).
   */
  public static boolean showPollMenu (MessagesController owner, long chatId) {
    final Tdlib tdlib = owner.tdlib();
    final boolean checklist = owner.xgramCanSendChecklist();
    final List<TdApi.AttachmentMenuBot> bots = forChat(tdlib, chatId);
    if (!checklist && bots.isEmpty()) {
      return false;
    }
    int count = 1 + (checklist ? 1 : 0) + bots.size();
    int[] ids = new int[count];
    String[] titles = new String[count];
    int[] icons = new int[count];
    int i = 0;
    ids[i] = R.id.btn_xgramNewPoll; titles[i] = Lang.getString(R.string.CreatePoll); icons[i] = R.drawable.baseline_poll_24; i++;
    if (checklist) {
      ids[i] = R.id.btn_xgramNewChecklist; titles[i] = Lang.getString(R.string.XgramChecklist); icons[i] = R.drawable.baseline_playlist_add_check_24; i++;
    }
    for (int b = 0; b < bots.size(); b++, i++) {
      ids[i] = b + 1; // the bot's place in the list
      titles[i] = bots.get(b).name;
      icons[i] = R.drawable.deproko_baseline_bots_24;
    }
    owner.showOptions(null, ids, titles, null, icons, (itemView, optionId) -> {
      if (optionId == R.id.btn_xgramNewChecklist) {
        owner.xgramComposeChecklist();
      } else if (optionId == R.id.btn_xgramNewPoll) {
        CreatePollController poll = new CreatePollController(owner.context(), owner.tdlib());
        poll.setArguments(new CreatePollController.Args(chatId, owner.getMessageTopicId(), owner.getInputSuggestedPostInfo(null), owner));
        owner.navigateTo(poll);
      } else if (optionId >= 1 && optionId <= bots.size()) {
        TdApi.AttachmentMenuBot bot = bots.get(optionId - 1);
        XgramMiniApps.openAttachMenuBot(owner, chatId, owner.getMessageTopicId(), bot.botUserId, "");
      }
      return true;
    });
    return true;
  }

  /** t.me/bot?startattach (and ?attach=bot) links. */
  public static void openLink (TdlibDelegate delegate, TdApi.InternalLinkTypeAttachmentMenuBot link) {
    final ViewController<?> context = delegate instanceof ViewController ? (ViewController<?>) delegate : UI.getCurrentStackItem();
    if (context == null) {
      return;
    }
    final Tdlib tdlib = context.tdlib();
    tdlib.send(new TdApi.SearchPublicChat(link.botUsername), (chat, error) -> {
      long botUserId = chat != null && chat.type instanceof TdApi.ChatTypePrivate ? ((TdApi.ChatTypePrivate) chat.type).userId : 0;
      if (botUserId == 0) {
        tdlib.ui().post(() -> UI.showError(error));
        return;
      }
      tdlib.send(new TdApi.GetAttachmentMenuBot(botUserId), (bot, botError) -> tdlib.ui().post(() -> {
        if (bot == null) {
          UI.showError(botError);
          return;
        }
        // the current chat when the link asks for it and the bot can open there; the chat with the bot otherwise
        long current = context.getChatId();
        TdApi.Chat currentChat = current != 0 ? tdlib.chat(current) : null;
        final long chatId = link.targetChat instanceof TdApi.TargetChatCurrent && currentChat != null && supports(tdlib, currentChat, bot) ? current : chat.id;
        final TdApi.MessageTopic topic = chatId == current && context instanceof MessagesController ? ((MessagesController) context).getMessageTopicId() : null;
        Runnable open = () -> XgramMiniApps.openAttachMenuBot(context, chatId, topic, bot.botUserId, link.url);
        if (bot.isAdded) {
          open.run();
          return;
        }
        String info = Lang.getString(bot.requestWriteAccess ? R.string.XgramAttachBotAddWrite : R.string.XgramAttachBotAdd, bot.name);
        context.showOptions(info, new int[] {R.id.btn_done, R.id.btn_cancel},
          new String[] {Lang.getString(R.string.XgramAttachBotAddButton), Lang.getString(R.string.Cancel)}, null,
          new int[] {R.drawable.baseline_add_24, R.drawable.baseline_cancel_24}, (itemView, optionId) -> {
            if (optionId == R.id.btn_done) {
              tdlib.send(new TdApi.ToggleBotIsAddedToAttachmentMenu(bot.botUserId, true, bot.requestWriteAccess), (ok, addError) -> tdlib.ui().post(() -> {
                if (addError != null) {
                  UI.showError(addError);
                } else {
                  open.run();
                }
              }));
            }
            return true;
          });
      }));
    });
  }
}
