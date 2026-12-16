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
package com.fahadali.xgram.miniapps;

import android.widget.Toast;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibDelegate;
import org.thunderdog.challegram.tool.UI;

/** Opening Telegram Mini Apps: bot buttons (inline and keyboard) and t.me links to a bot's app. */
public final class XgramMiniApps {
  private XgramMiniApps () { }

  private static TdApi.WebAppOpenParameters parameters () {
    return new TdApi.WebAppOpenParameters(XgramMiniAppController.themeParameters(), "android", new TdApi.WebAppOpenModeFullSize());
  }

  private static void show (ViewController<?> context, long botUserId, String url, long launchId, @Nullable String keyboardButtonText) {
    if (context.isDestroyed()) {
      if (launchId != 0) {
        context.tdlib().send(new TdApi.CloseWebApp(launchId), context.tdlib().typedOkHandler());
      }
      return;
    }
    XgramMiniAppController c = new XgramMiniAppController(context.context(), context.tdlib());
    c.setArguments(new XgramMiniAppController.Args(botUserId, url, launchId, keyboardButtonText));
    context.navigateTo(c);
  }

  /** A bot from the attachment menu (or an attachment-menu link), opened for the given chat. */
  public static void openAttachMenuBot (ViewController<?> context, long chatId, @Nullable TdApi.MessageTopic topicId, long botUserId, String url) {
    Tdlib tdlib = context.tdlib();
    tdlib.send(new TdApi.OpenWebApp(chatId, botUserId, url != null ? url : "", topicId, null, parameters()), (info, error) -> tdlib.ui().post(() -> {
      if (info != null) {
        show(context, botUserId, info.url.url, info.launchId, null);
      } else {
        UI.showError(error);
      }
    }));
  }

  /** An inline button under a bot's message (InlineKeyboardButtonTypeWebApp). */
  public static void openFromInlineButton (ViewController<?> context, TdApi.Message message, String url) {
    Tdlib tdlib = context.tdlib();
    long botUserId = message.viaBotUserId != 0 ? message.viaBotUserId :
      message.senderId instanceof TdApi.MessageSenderUser ? ((TdApi.MessageSenderUser) message.senderId).userId : 0;
    if (botUserId == 0) {
      UI.showToast(R.string.XgramMiniAppFailed, Toast.LENGTH_SHORT);
      return;
    }
    TdApi.MessageTopic topicId = message.topicId instanceof TdApi.MessageTopicForum ? message.topicId : null;
    final long bot = botUserId;
    tdlib.send(new TdApi.OpenWebApp(message.chatId, botUserId, url, topicId, null, parameters()), (info, error) -> tdlib.ui().post(() -> {
      if (info != null) {
        show(context, bot, info.url.url, info.launchId, null);
      } else {
        // a button TDLib won't open as a mini app (e.g. outside a chat with the bot): the plain web app address
        tdlib.send(new TdApi.GetWebAppUrl(bot, url, parameters()), (webAppUrl, urlError) -> tdlib.ui().post(() -> {
          if (webAppUrl != null) {
            show(context, bot, webAppUrl.url, 0, null);
          } else {
            UI.showError(urlError != null ? urlError : error);
          }
        }));
      }
    }));
  }

  /** The bot's menu button next to the message box ("Open app"), in the chat with the bot. */
  public static void openFromMenuButton (ViewController<?> context, long botUserId, String url) {
    Tdlib tdlib = context.tdlib();
    long chatId = context.getChatId() != 0 ? context.getChatId() : botUserId;
    tdlib.send(new TdApi.OpenWebApp(chatId, botUserId, url, null, null, parameters()), (info, error) -> tdlib.ui().post(() -> {
      if (info != null) {
        show(context, botUserId, info.url.url, info.launchId, null);
      } else {
        tdlib.send(new TdApi.GetWebAppUrl(botUserId, url, parameters()), (webAppUrl, urlError) -> tdlib.ui().post(() -> {
          if (webAppUrl != null) {
            show(context, botUserId, webAppUrl.url, 0, null);
          } else {
            UI.showError(urlError != null ? urlError : error);
          }
        }));
      }
    }));
  }

  /** A reply keyboard button (KeyboardButtonTypeWebApp): the page may send data back to the bot once. */
  public static void openFromKeyboardButton (ViewController<?> context, long botUserId, String buttonText, String url) {
    Tdlib tdlib = context.tdlib();
    tdlib.send(new TdApi.GetWebAppUrl(botUserId, url, parameters()), (webAppUrl, error) -> tdlib.ui().post(() -> {
      if (webAppUrl != null) {
        show(context, botUserId, webAppUrl.url, 0, buttonText);
      } else {
        UI.showError(error);
      }
    }));
  }

  /** t.me/bot/app and t.me/bot?startapp links. Returns false for links it doesn't open. */
  /** A bot's main mini app, as its Open button in the chat list opens it (Telegram). */
  public static void openMainApp (ViewController<?> context, long botUserId) {
    final Tdlib tdlib = context.tdlib();
    if (botUserId == 0) {
      return;
    }
    tdlib.send(new TdApi.GetMainWebApp(tgx.td.ChatId.fromUserId(botUserId), botUserId, "", parameters()), (app, error) -> tdlib.ui().post(() -> {
      if (app != null) {
        if (!context.isDestroyed()) {
          show(context, botUserId, app.url.url, 0, null);
        }
      } else {
        UI.showError(error);
      }
    }));
  }

  public static boolean openLink (TdlibDelegate delegate, TdApi.InternalLinkType link) {
    final ViewController<?> context = delegate instanceof ViewController ? (ViewController<?>) delegate : UI.getCurrentStackItem();
    if (context == null) {
      return false;
    }
    final String botUsername;
    if (link instanceof TdApi.InternalLinkTypeWebApp) {
      botUsername = ((TdApi.InternalLinkTypeWebApp) link).botUsername;
    } else if (link instanceof TdApi.InternalLinkTypeMainWebApp) {
      botUsername = ((TdApi.InternalLinkTypeMainWebApp) link).botUsername;
    } else {
      return false;
    }
    Tdlib tdlib = context.tdlib();
    tdlib.send(new TdApi.SearchPublicChat(botUsername), (chat, error) -> {
      long botUserId = chat != null && chat.type instanceof TdApi.ChatTypePrivate ? ((TdApi.ChatTypePrivate) chat.type).userId : 0;
      if (botUserId == 0) {
        tdlib.ui().post(() -> UI.showError(error));
        return;
      }
      long chatId = context.getChatId() != 0 ? context.getChatId() : chat.id;
      if (link instanceof TdApi.InternalLinkTypeWebApp) {
        TdApi.InternalLinkTypeWebApp webApp = (TdApi.InternalLinkTypeWebApp) link;
        tdlib.send(new TdApi.GetWebAppLinkUrl(chatId, botUserId, webApp.webAppShortName, webApp.startParameter, false, parameters()), (url, urlError) -> tdlib.ui().post(() -> {
          if (url != null) {
            show(context, botUserId, url.url, 0, null);
          } else {
            UI.showError(urlError);
          }
        }));
      } else {
        TdApi.InternalLinkTypeMainWebApp mainWebApp = (TdApi.InternalLinkTypeMainWebApp) link;
        tdlib.send(new TdApi.GetMainWebApp(chatId, botUserId, mainWebApp.startParameter, parameters()), (app, appError) -> tdlib.ui().post(() -> {
          if (app != null) {
            show(context, botUserId, app.url.url, 0, null);
          } else {
            UI.showError(appError);
          }
        }));
      }
    });
    return true;
  }
}
