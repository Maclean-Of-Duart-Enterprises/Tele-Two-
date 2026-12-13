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

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.provider.MediaStore;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.tool.UI;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Your own sticker packs, like official Telegram: make a new pack from photos (its name, then the photos, then the emoji
 * they stand for), or add photos to a pack you own. Each photo becomes a 512 px WebP sticker.
 */
public final class XgramStickerPacks {
  private XgramStickerPacks () { }

  private static final int REQUEST_PICK = 0x5717;
  private static final int MAX_PICK = 50;

  /** New pack: its title, the photos, the emoji, then Telegram makes it and it opens. */
  public static void create (@NonNull ViewController<?> c, @Nullable Runnable onChanged) {
    c.openInputAlert(Lang.getString(R.string.XgramStickerPackNew), Lang.getString(R.string.XgramStickerPackTitleHint), R.string.Continue, R.string.Cancel, null, (inputView, result) -> {
      final String title = result.trim();
      if (title.isEmpty() || title.length() > 64) {
        return false;
      }
      pickAndConvert(c, files -> askEmoji(c, emoji -> {
        TdApi.NewSticker[] stickers = new TdApi.NewSticker[files.size()];
        for (int i = 0; i < stickers.length; i++) {
          stickers[i] = newSticker(files.get(i), emoji);
        }
        UI.showToast(R.string.XgramStickerPackMaking, Toast.LENGTH_SHORT);
        c.tdlib().send(new TdApi.CreateNewStickerSet(c.tdlib().myUserId(), title, "", new TdApi.StickerTypeRegular(), false, stickers, "XGram"), (set, error) -> UI.post(() -> {
          if (error != null) {
            UI.showError(error);
            return;
          }
          UI.showToast(R.string.XgramStickerPackMade, Toast.LENGTH_SHORT);
          if (onChanged != null) {
            onChanged.run();
          }
          if (!c.isDestroyed()) {
            c.tdlib().ui().showStickerSet(c, set.id, null);
          }
        }));
      }));
      return true;
    }, true);
  }

  /** Adds photos to a pack you own. */
  public static void addTo (@NonNull ViewController<?> c, @NonNull TdApi.StickerSetInfo set, @Nullable Runnable onChanged) {
    pickAndConvert(c, files -> askEmoji(c, emoji -> {
      UI.showToast(R.string.XgramStickerPackAdding, Toast.LENGTH_SHORT);
      addNext(c, set.name, files, emoji, 0, new AtomicInteger(), onChanged);
    }));
  }

  /**
   * Ready sticker files (the photo editor's cut-out): pick one of your packs or make a new one, then the emoji, and
   * they go in.
   */
  public static void addFiles (@NonNull ViewController<?> c, @NonNull List<File> files) {
    c.tdlib().send(new TdApi.GetOwnedStickerSets(0, 100), (result, error) -> UI.post(() -> {
      if (c.isDestroyed()) {
        return;
      }
      final TdApi.StickerSetInfo[] sets = result != null ? result.sets : new TdApi.StickerSetInfo[0];
      final List<TdApi.StickerSetInfo> regular = new ArrayList<>();
      for (TdApi.StickerSetInfo set : sets) {
        if (set.stickerType instanceof TdApi.StickerTypeRegular) {
          regular.add(set);
        }
      }
      int count = regular.size() + 1;
      int[] ids = new int[count];
      String[] titles = new String[count];
      int[] icons = new int[count];
      for (int i = 0; i < regular.size(); i++) {
        ids[i] = i + 1;
        titles[i] = regular.get(i).title;
        icons[i] = R.drawable.deproko_baseline_stickers_24;
      }
      ids[count - 1] = R.id.btn_xgramNewStickerPack;
      titles[count - 1] = Lang.getString(R.string.XgramStickerPackNew);
      icons[count - 1] = R.drawable.baseline_add_24;
      c.showOptions(Lang.getString(R.string.XgramStickerPackChoose), ids, titles, null, icons, (itemView, id) -> {
        if (id == R.id.btn_xgramNewStickerPack) {
          c.openInputAlert(Lang.getString(R.string.XgramStickerPackNew), Lang.getString(R.string.XgramStickerPackTitleHint), R.string.Continue, R.string.Cancel, null, (inputView, text) -> {
            final String title = text.trim();
            if (title.isEmpty() || title.length() > 64) {
              return false;
            }
            askEmoji(c, emoji -> {
              TdApi.NewSticker[] stickers = new TdApi.NewSticker[files.size()];
              for (int i = 0; i < stickers.length; i++) {
                stickers[i] = newSticker(files.get(i), emoji);
              }
              UI.showToast(R.string.XgramStickerPackMaking, Toast.LENGTH_SHORT);
              c.tdlib().send(new TdApi.CreateNewStickerSet(c.tdlib().myUserId(), title, "", new TdApi.StickerTypeRegular(), false, stickers, "XGram"), (set, setError) -> UI.post(() -> {
                if (setError != null) {
                  UI.showError(setError);
                } else {
                  UI.showToast(R.string.XgramStickerPackMade, Toast.LENGTH_SHORT);
                  if (!c.isDestroyed()) {
                    c.tdlib().ui().showStickerSet(c, set.id, null);
                  }
                }
              }));
            });
            return true;
          }, true);
        } else if (id >= 1 && id <= regular.size()) {
          final TdApi.StickerSetInfo set = regular.get(id - 1);
          askEmoji(c, emoji -> {
            UI.showToast(R.string.XgramStickerPackAdding, Toast.LENGTH_SHORT);
            addNext(c, set.name, files, emoji, 0, new AtomicInteger(), null);
          });
        }
        return true;
      });
    }));
  }

  /** A sticker image as WebP (with its transparency) under Telegram's 512 KB. */
  public static void writeWebp (@NonNull Bitmap bitmap, @NonNull File file) throws java.io.IOException {
    int quality = 92;
    byte[] bytes;
    do {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, out);
      bytes = out.toByteArray();
      quality -= 12;
    } while (bytes.length > 500 * 1024 && quality > 20);
    try (FileOutputStream out = new FileOutputStream(file)) {
      out.write(bytes);
    }
  }

  /** One by one: Telegram takes one sticker per call. */
  private static void addNext (ViewController<?> c, String name, List<File> files, String emoji, int index, AtomicInteger added, @Nullable Runnable onChanged) {
    if (index >= files.size()) {
      UI.post(() -> {
        UI.showToast(Lang.getString(R.string.XgramStickerPackAdded, added.get()), Toast.LENGTH_SHORT);
        if (onChanged != null) {
          onChanged.run();
        }
      });
      return;
    }
    c.tdlib().send(new TdApi.AddStickerToSet(c.tdlib().myUserId(), name, newSticker(files.get(index), emoji)), (ok, error) -> {
      if (error != null) {
        UI.post(() -> UI.showError(error));
        if (added.get() == 0 && index == 0) {
          return;
        }
      } else {
        added.incrementAndGet();
      }
      addNext(c, name, files, emoji, index + 1, added, onChanged);
    });
  }

  private static TdApi.NewSticker newSticker (File file, String emoji) {
    return new TdApi.NewSticker(new TdApi.InputFileLocal(file.getAbsolutePath()), new TdApi.StickerFormatWebp(), emoji, null, new String[0]);
  }

  private static void askEmoji (ViewController<?> c, me.vkryl.core.lambda.RunnableData<String> onEmoji) {
    c.openInputAlert(Lang.getString(R.string.XgramStickerPackEmoji), Lang.getString(R.string.XgramStickerPackEmojiHint), R.string.Done, R.string.Cancel, "🙂", (inputView, result) -> {
      String emoji = result.trim();
      if (emoji.isEmpty() || emoji.length() > 20) {
        return false;
      }
      onEmoji.runWithData(emoji);
      return true;
    }, true);
  }

  // Photos → stickers

  private static void pickAndConvert (ViewController<?> c, me.vkryl.core.lambda.RunnableData<List<File>> onReady) {
    final BaseActivity activity = c.context();
    Intent intent = new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*").putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MAX_PICK);
    activity.putActivityResultHandler(REQUEST_PICK, (requestCode, resultCode, data) -> {
      if (resultCode != Activity.RESULT_OK || data == null) {
        return;
      }
      final List<Uri> uris = new ArrayList<>();
      ClipData clip = data.getClipData();
      if (clip != null) {
        for (int i = 0; i < clip.getItemCount(); i++) {
          uris.add(clip.getItemAt(i).getUri());
        }
      } else if (data.getData() != null) {
        uris.add(data.getData());
      }
      if (uris.isEmpty()) {
        return;
      }
      UI.showToast(R.string.XgramStickerPackPreparing, Toast.LENGTH_SHORT);
      new Thread(() -> {
        List<File> files = new ArrayList<>();
        for (Uri uri : uris) {
          File file = toSticker(activity, uri);
          if (file != null) {
            files.add(file);
          }
        }
        UI.post(() -> {
          if (files.isEmpty()) {
            UI.showToast(R.string.XgramStoryPhotoError, Toast.LENGTH_LONG);
          } else if (!c.isDestroyed()) {
            onReady.runWithData(files);
          }
        });
      }, "XgramStickers").start();
    });
    try {
      activity.startActivityForResult(intent, REQUEST_PICK);
    } catch (Throwable t) {
      UI.showToast(R.string.XgramStoryPhotoError, Toast.LENGTH_LONG);
    }
  }

  /** 512 px on its longer side, WebP, under Telegram's 512 KB. */
  @Nullable
  private static File toSticker (BaseActivity activity, Uri uri) {
    try {
      Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(activity.getContentResolver(), uri), (decoder, info, src) -> {
        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
        float scale = 512f / Math.max(w, h);
        decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
      });
      File dir = new File(activity.getFilesDir(), "xgram_stickers");
      if (!dir.isDirectory() && !dir.mkdirs()) {
        return null;
      }
      File file = new File(dir, "sticker_" + System.nanoTime() + ".webp");
      int quality = 92;
      byte[] bytes;
      do {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, out);
        bytes = out.toByteArray();
        quality -= 12;
      } while (bytes.length > 500 * 1024 && quality > 20);
      bitmap.recycle();
      try (FileOutputStream out = new FileOutputStream(file)) {
        out.write(bytes);
      }
      return file;
    } catch (Throwable t) {
      return null;
    }
  }
}
