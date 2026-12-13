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

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.widget.MaterialEditTextGroup;

import java.util.ArrayList;
import java.util.List;

import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.RunnableLong;
import tgx.td.ChatId;

/**
 * Paid photos and videos: in a channel that allows paid media, the attach sheet's send menu has "Set a price"; the
 * photos and videos picked then go as one post the subscribers unlock with Stars.
 */
public final class XgramPaidMedia {
  private XgramPaidMedia () { }

  public static boolean canSend (Tdlib tdlib, long chatId) {
    if (chatId == 0 || !tdlib.isChannel(chatId)) {
      return false;
    }
    TdApi.SupergroupFullInfo full = tdlib.cache().supergroupFull(ChatId.toSupergroupId(chatId));
    return full != null && full.hasPaidMediaAllowed;
  }

  /** Asks for the price (in Stars) and passes it on. */
  public static void askPrice (ViewController<?> c, RunnableLong onStars) {
    final long max = Math.max(1, c.tdlib().options().paidMediaMessageStarCountMax);
    MaterialEditTextGroup input = c.openInputAlert(Lang.getString(R.string.XgramPaidMediaTitle), Lang.getString(R.string.XgramPaidMediaHint, max),
      R.string.XgramPaidMediaSend, R.string.Cancel, null, (inputView, result) -> {
        long stars = StringUtils.parseLong(result.trim());
        if (stars < 1 || stars > max) {
          return false;
        }
        onStars.runWithLong(stars);
        return true;
      }, true);
    if (input != null) {
      input.getEditText().setInputType(InputType.TYPE_CLASS_NUMBER);
    }
  }

  /**
   * The photos and videos among the contents as one paid post (the first caption is the post's); anything else
   * (a GIF, a file) stays as it was, after it.
   */
  public static TdApi.InputMessageContent[] wrap (TdApi.InputMessageContent[] contents, long stars) {
    List<TdApi.InputPaidMedia> media = new ArrayList<>();
    List<TdApi.InputMessageContent> rest = new ArrayList<>();
    TdApi.FormattedText caption = null;
    boolean above = false;
    for (TdApi.InputMessageContent content : contents) {
      if (content instanceof TdApi.InputMessagePhoto) {
        TdApi.InputMessagePhoto photo = (TdApi.InputMessagePhoto) content;
        media.add(new TdApi.InputPaidMedia(new TdApi.InputPaidMediaTypePhoto(photo.photo.video), photo.photo.photo, photo.photo.thumbnail, photo.photo.addedStickerFileIds, photo.photo.width, photo.photo.height));
        if (caption == null && photo.caption != null && !StringUtils.isEmpty(photo.caption.text)) {
          caption = photo.caption;
          above = photo.showCaptionAboveMedia;
        }
      } else if (content instanceof TdApi.InputMessageVideo) {
        TdApi.InputMessageVideo video = (TdApi.InputMessageVideo) content;
        TdApi.InputVideo v = video.video;
        media.add(new TdApi.InputPaidMedia(new TdApi.InputPaidMediaTypeVideo(v.cover, v.startTimestamp, v.duration, v.supportsStreaming), v.video, v.thumbnail, v.addedStickerFileIds, v.width, v.height));
        if (caption == null && video.caption != null && !StringUtils.isEmpty(video.caption.text)) {
          caption = video.caption;
          above = video.showCaptionAboveMedia;
        }
      } else {
        rest.add(content);
      }
    }
    if (media.isEmpty()) {
      return contents;
    }
    TdApi.InputMessageContent[] result = new TdApi.InputMessageContent[1 + rest.size()];
    result[0] = new TdApi.InputMessagePaidMedia(stars, media.toArray(new TdApi.InputPaidMedia[0]), caption, above, "");
    for (int i = 0; i < rest.size(); i++) {
      result[i + 1] = rest.get(i);
    }
    return result;
  }
}
