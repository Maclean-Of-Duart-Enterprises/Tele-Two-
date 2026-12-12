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
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import tgx.td.Td;

/**
 * Keep view-once media (AyuGram): when a view-once or timed photo, video, GIF, round video or voice message someone
 * sent you is opened or played, a copy goes to the gallery (voice: Downloads) before it disappears. The sender still sees it as opened; only the copy stays.
 */
public final class XgramKeepViewOnce {
  private XgramKeepViewOnce () { }

  /** A voice message: it goes to Downloads, the gallery has no place for audio. */
  private static final int TYPE_VOICE = -1;

  /** Messages already kept this session, so a timed photo opened twice is saved once. */
  private static final Set<String> kept = Collections.synchronizedSet(new HashSet<>());

  /** Called when the viewer shows a message's media. */
  public static void onOpened (@Nullable BaseActivity context, Tdlib tdlib, @Nullable TdApi.Message msg) {
    if (context == null) {
      context = UI.getUiContext();
    }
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
      case TdApi.MessageVoiceNote.CONSTRUCTOR:
        file = ((TdApi.MessageVoiceNote) msg.content).voiceNote.voice;
        type = TYPE_VOICE;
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
    final BaseActivity finalContext = context;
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
      if (type == TYPE_VOICE) {
        String name = "Voice_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(new java.util.Date((long) msg.date * 1000L)) + ".ogg";
        UI.post(() -> {
          TD.saveToDownloads(new java.io.File(path), "audio/ogg", name);
          UI.showToast(R.string.XgramKeptViewOnceVoice, Toast.LENGTH_SHORT);
        });
        return;
      }
      BaseActivity activity = finalContext;
      UI.post(() -> U.copyToGallery(activity, path, type, false, saved ->
        UI.showToast(R.string.XgramKeptViewOnce, Toast.LENGTH_SHORT)
      ));
    });
  }
}
