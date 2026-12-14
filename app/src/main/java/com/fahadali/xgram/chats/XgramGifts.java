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

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;

import java.util.ArrayList;

/**
 * XGram: Telegram gifts, like official Telegram: Send a gift (pick one of the gifts for sale with its Star price, an
 * optional message, confirm, and it is bought with your Stars) and the gifts someone has received.
 */
public final class XgramGifts {
  private XgramGifts () { }

  private static final int MAX_LISTED = 40;

  private static String emojiOf (TdApi.Gift gift) {
    return gift != null && gift.sticker != null && gift.sticker.emoji != null && !gift.sticker.emoji.isEmpty() ? gift.sticker.emoji : "🎁";
  }

  public static void send (ViewController<?> c, TdApi.MessageSender owner, String ownerName) {
    c.tdlib().send(new TdApi.GetAvailableGifts(), (gifts, error) -> c.runOnUiThreadOptional(() -> {
      if (error != null) {
        UI.showError(error);
        return;
      }
      final ArrayList<TdApi.AvailableGift> forSale = new ArrayList<>();
      for (TdApi.AvailableGift available : gifts.gifts) {
        if (available.gift != null && available.gift.starCount > 0 && forSale.size() < MAX_LISTED) {
          forSale.add(available);
        }
      }
      if (forSale.isEmpty()) {
        UI.showToast(R.string.XgramGiftsNone, android.widget.Toast.LENGTH_SHORT);
        return;
      }
      final int[] ids = new int[forSale.size() + 1];
      final String[] titles = new String[forSale.size() + 1];
      final int[] icons = new int[forSale.size() + 1];
      for (int i = 0; i < forSale.size(); i++) {
        TdApi.AvailableGift available = forSale.get(i);
        ids[i] = i + 1;
        String name = available.title != null && !available.title.isEmpty() ? available.title + " " : "";
        titles[i] = emojiOf(available.gift) + "  " + name + "· " + Strings.buildCounter(available.gift.starCount) + " ⭐" +
          (available.gift.isNew ? "  · " + Lang.getString(R.string.XgramGiftNew) : ""); // XGram: Telegram's "new" tag
        icons[i] = R.drawable.baseline_gift_outline_24;
      }
      ids[forSale.size()] = R.id.btn_cancel;
      titles[forSale.size()] = Lang.getString(R.string.Cancel);
      icons[forSale.size()] = R.drawable.baseline_cancel_24;
      c.showOptions(Lang.getString(R.string.XgramGiftsPick, ownerName), ids, titles, null, icons, (itemView, id) -> {
        if (id >= 1 && id <= forSale.size()) {
          askMessage(c, owner, forSale.get(id - 1).gift);
        }
        return true;
      });
    }));
  }

  private static void askMessage (ViewController<?> c, TdApi.MessageSender owner, TdApi.Gift gift) {
    c.openInputAlert(Lang.getString(R.string.XgramGiftsMessage), Lang.getString(R.string.XgramGiftsMessageHint), R.string.XgramGiftsSendButton, R.string.Cancel, null, (inputView, result) -> {
      final String text = result != null ? result.trim() : "";
      c.tdlib().send(new TdApi.SendGift(gift.id, owner, new TdApi.FormattedText(text, new TdApi.TextEntity[0]), false, false), (ok, error) -> {
        if (error != null) {
          if (error.message != null && error.message.contains("BALANCE_TOO_LOW")) {
            UI.showToast(R.string.XgramPaidNoStars, android.widget.Toast.LENGTH_LONG);
          } else {
            UI.showError(error);
          }
        } else {
          UI.showToast(R.string.XgramGiftsSent, android.widget.Toast.LENGTH_SHORT);
        }
      });
      return true;
    }, true);
  }

  public static void showReceived (ViewController<?> c, TdApi.MessageSender owner, String ownerName) {
    c.tdlib().send(new TdApi.GetReceivedGifts("", owner, 0, false, false, false, false, false, false, false, false, false, "", MAX_LISTED), (received, error) -> c.runOnUiThreadOptional(() -> {
      if (error != null) {
        UI.showError(error);
        return;
      }
      if (received.gifts.length == 0) {
        UI.showToast(Lang.getString(R.string.XgramGiftsNoneReceived, ownerName), android.widget.Toast.LENGTH_SHORT);
        return;
      }
      final int[] ids = new int[received.gifts.length + 1];
      final String[] titles = new String[received.gifts.length + 1];
      final int[] icons = new int[received.gifts.length + 1];
      for (int i = 0; i < received.gifts.length; i++) {
        TdApi.ReceivedGift gift = received.gifts[i];
        StringBuilder b = new StringBuilder();
        if (gift.gift instanceof TdApi.SentGiftUpgraded) {
          TdApi.UpgradedGift upgraded = ((TdApi.SentGiftUpgraded) gift.gift).gift;
          b.append("✨ ").append(upgraded.title).append(upgraded.number > 0 ? " #" + upgraded.number : "");
        } else if (gift.gift instanceof TdApi.SentGiftRegular) {
          TdApi.Gift regular = ((TdApi.SentGiftRegular) gift.gift).gift;
          b.append(emojiOf(regular)).append("  ").append(Strings.buildCounter(regular.starCount)).append(" ⭐");
        }
        if (gift.senderId != null && !gift.isPrivate) {
          b.append(" · ").append(c.tdlib().senderName(gift.senderId, true));
        }
        ids[i] = i + 1;
        titles[i] = b.toString();
        icons[i] = R.drawable.baseline_gift_outline_24;
      }
      ids[received.gifts.length] = R.id.btn_cancel;
      titles[received.gifts.length] = Lang.getString(R.string.Cancel);
      icons[received.gifts.length] = R.drawable.baseline_close_24;
      final boolean mine = c.tdlib().isSelfSender(owner);
      c.showOptions(Lang.getString(R.string.XgramGiftsReceived, ownerName, received.totalCount), ids, titles, null, icons, (itemView, id) -> {
        if (mine && id >= 1 && id <= received.gifts.length) {
          manage(c, received.gifts[id - 1], () -> showReceived(c, owner, ownerName));
        }
        return true;
      });
    }));
  }

  // XGram: your own gifts: show or hide on the profile, convert to Stars, upgrade, transfer

  private static final int MANAGE_SAVE = 1, MANAGE_SELL = 2, MANAGE_UPGRADE = 3, MANAGE_TRANSFER = 4;

  private static void manage (ViewController<?> c, TdApi.ReceivedGift gift, Runnable reopen) {
    final me.vkryl.core.collection.IntList ids = new me.vkryl.core.collection.IntList(4);
    final java.util.ArrayList<String> titles = new java.util.ArrayList<>();
    final me.vkryl.core.collection.IntList icons = new me.vkryl.core.collection.IntList(4);
    ids.append(MANAGE_SAVE);
    titles.add(Lang.getString(gift.isSaved ? R.string.XgramGiftHide : R.string.XgramGiftShow));
    icons.append(gift.isSaved ? R.drawable.baseline_eye_off_24 : R.drawable.baseline_visibility_24);
    final TdApi.Gift regular = gift.gift instanceof TdApi.SentGiftRegular ? ((TdApi.SentGiftRegular) gift.gift).gift : null;
    if (regular != null && gift.sellStarCount > 0 && !gift.wasRefunded) {
      ids.append(MANAGE_SELL);
      titles.add(Lang.getString(R.string.XgramGiftSell, gift.sellStarCount));
      icons.append(R.drawable.baseline_premium_star_24);
    }
    final long upgradeCost = gift.prepaidUpgradeStarCount > 0 ? 0 : (regular != null ? regular.upgradeStarCount : 0);
    final String upgradeTitle = upgradeCost > 0 ? Lang.getString(R.string.XgramGiftUpgrade, upgradeCost) : Lang.getString(R.string.XgramGiftUpgradeFree);
    if (gift.canBeUpgraded) {
      ids.append(MANAGE_UPGRADE);
      titles.add(upgradeTitle);
      icons.append(R.drawable.baseline_auto_awesome_24);
    }
    if (gift.canBeTransferred) {
      ids.append(MANAGE_TRANSFER);
      titles.add(gift.transferStarCount > 0 ? Lang.getString(R.string.XgramGiftTransferPaid, gift.transferStarCount) : Lang.getString(R.string.XgramGiftTransfer));
      icons.append(R.drawable.baseline_forward_24);
    }
    final String id = gift.receivedGiftId;
    c.showOptions(null, ids.get(), titles.toArray(new String[0]), null, icons.get(), (v, which) -> {
      if (which == MANAGE_SAVE) {
        c.tdlib().send(new TdApi.ToggleGiftIsSaved(id, !gift.isSaved), (ok, error) -> done(c, error, gift.isSaved ? R.string.XgramGiftHidden : R.string.XgramGiftShown, reopen));
      } else if (which == MANAGE_SELL) {
        c.showConfirm(Lang.getString(R.string.XgramGiftSellConfirm, gift.sellStarCount), Lang.getString(R.string.XgramGiftSell, gift.sellStarCount), () ->
          c.tdlib().send(new TdApi.SellGift("", id), (ok, error) -> done(c, error, R.string.XgramGiftSold, reopen)));
      } else if (which == MANAGE_UPGRADE) {
        c.showConfirm(Lang.getString(R.string.XgramGiftUpgradeConfirm), upgradeTitle, () ->
          c.tdlib().send(new TdApi.UpgradeGift("", id, true, upgradeCost), (result, error) -> done(c, error, R.string.XgramGiftUpgraded, reopen)));
      } else if (which == MANAGE_TRANSFER) {
        c.openInputAlert(Lang.getString(R.string.XgramGiftTransfer), Lang.getString(R.string.XgramGiftTransferHint), R.string.Continue, R.string.Cancel, null, (inputView, result) -> {
          String username = result.trim();
          while (username.startsWith("@")) {
            username = username.substring(1);
          }
          if (username.isEmpty()) {
            return false;
          }
          c.tdlib().send(new TdApi.SearchPublicChat(username), (chat, error) -> UI.post(() -> {
            if (error != null) {
              UI.showError(error);
              return;
            }
            TdApi.MessageSender to = c.tdlib().isUserChat(chat) ? new TdApi.MessageSenderUser(c.tdlib().chatUserId(chat.id)) : new TdApi.MessageSenderChat(chat.id);
            c.showConfirm(Lang.getString(R.string.XgramGiftTransferConfirm, chat.title), Lang.getString(R.string.XgramGiftTransfer), () ->
              c.tdlib().send(new TdApi.TransferGift("", id, to, gift.transferStarCount), (ok, transferError) -> done(c, transferError, R.string.XgramGiftTransferred, null)));
          }));
          return true;
        }, true);
      }
      return true;
    });
  }

  private static void done (ViewController<?> c, @androidx.annotation.Nullable TdApi.Error error, int okText, @androidx.annotation.Nullable Runnable reopen) {
    UI.post(() -> {
      if (error != null) {
        UI.showError(error);
        return;
      }
      UI.showToast(okText, android.widget.Toast.LENGTH_SHORT);
      if (reopen != null && !c.isDestroyed()) {
        reopen.run();
      }
    });
  }
}
