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
package com.fahadali.xgram.history;

import android.widget.Toast;

import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import tgx.td.Td;

/**
 * Keep view-once media (AyuGram): when a view-once or timed photo or video someone sent you is opened, a copy goes
 * to the gallery before it disappears. The sender still sees it as opened; only the copy stays.
 */
public final class XgramKeepViewOnce {
  private XgramKeepViewOnce () { }

  /** Messages already kept this session, so a timed photo opened twice is saved once. */
  private static final Set<String> kept = Collections.synchronizedSet(new HashSet<>());

  /** Called when the viewer shows a message's media. */
  public static void onOpened (@Nullable BaseActivity context, Tdlib tdlib, @Nullable TdApi.Message msg) {
    if (context == null || msg == null || msg.isOutgoing || msg.selfDestructType == null
      || !XgramSettings.instance().keepViewOnce()) {
      return;
    }
    TdApi.File file;
    int type;
    switch (msg.content.getConstructor()) {
      case TdApi.MessagePhoto.CONSTRUCTOR: {
        TdApi.PhotoSize size = Td.findBiggest(((TdApi.MessagePhoto) msg.content).photo);
        file = size != null ? size.photo : null;
        type = U.TYPE_PHOTO;
        break;
      }
      case TdApi.MessageVideo.CONSTRUCTOR:
        file = ((TdApi.MessageVideo) msg.content).video.video;
        type = U.TYPE_VIDEO;
        break;
      case TdApi.MessageVideoNote.CONSTRUCTOR:
        file = ((TdApi.MessageVideoNote) msg.content).videoNote.video;
        type = U.TYPE_VIDEO;
        break;
      case TdApi.MessageAnimation.CONSTRUCTOR:
        file = ((TdApi.MessageAnimation) msg.content).animation.animation;
        type = U.TYPE_GIF;
        break;
      default:
        return;
    }
    if (file == null || !kept.add(tdlib.id() + "_" + msg.chatId + "_" + msg.id)) {
      return;
    }
    // Wait for the whole file (it is usually loaded already: the viewer needs it too)
    tdlib.client().send(new TdApi.DownloadFile(file.id, 32, 0, 0, true), result -> {
      if (result.getConstructor() != TdApi.File.CONSTRUCTOR) {
        kept.remove(tdlib.id() + "_" + msg.chatId + "_" + msg.id);
        return;
      }
      TdApi.File loaded = (TdApi.File) result;
      if (!loaded.local.isDownloadingCompleted || loaded.local.path == null || loaded.local.path.isEmpty()) {
        kept.remove(tdlib.id() + "_" + msg.chatId + "_" + msg.id);
        return;
      }
      String path = loaded.local.path;
      UI.post(() -> U.copyToGallery(context, path, type, false, saved ->
        UI.showToast(R.string.XgramKeptViewOnce, Toast.LENGTH_SHORT)
      ));
    });
  }
}
