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
package com.fahadali.xgram.stories;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.Uri;
import android.provider.MediaStore;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.compose.XgramComposeController;
import com.fahadali.xgram.compose.XgramPage;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.telegram.StoryListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Posting a story: pick a photo or a video (re-encoded by XgramStoryVideo), then the New story page (where it goes, caption, who sees it, how long, keep on the
 * profile, no saving) and Post. The photo is fitted into the 1080x1920 frame Telegram wants, over a darkened, blurred
 * copy of itself. Telegram says when it's up (or why not).
 */
public final class XgramStoryPost {
  private XgramStoryPost () { }

  private static final int REQUEST_PICK = 0x5707;

  public static final int PRIVACY_EVERYONE = 0, PRIVACY_CONTACTS = 1, PRIVACY_CLOSE_FRIENDS = 2;

  /** The story being made (one at a time); the New story page reads and changes it. */
  public static final class Draft {
    public String photoPath; // the photo, or a video's preview frame
    public @Nullable String videoPath;
    public double videoDuration;
    public long[] chatIds = new long[0];
    public long chatId;
    public int privacy = PRIVACY_EVERYONE;
    public int activePeriod = 86400;
    public boolean keepOnProfile = true;
    public boolean protectContent;
  }

  @Nullable
  public static Draft draft;

  /** From the side menu: which chats can post (you, your channels), then the photo, then the page. */
  public static void start (@NonNull BaseActivity activity, @NonNull Tdlib tdlib) {
    // With a story of yours up, Post a story asks first: see it (with its viewers in its ⋮) or post another
    // (asked from Telegram: your own stories aren't always known yet, and Show stories off must not hide them)
    final org.thunderdog.challegram.navigation.ViewController<?> current = activity.navigation() != null ? activity.navigation().getCurrentStackItem() : null;
    if (current == null) {
      choose(activity, tdlib);
      return;
    }
    tdlib.send(new TdApi.GetChatActiveStories(tdlib.selfChatId()), (active, error) -> UI.post(() -> {
      if (current.isDestroyed()) {
        return;
      }
      if (active == null || active.stories == null || active.stories.length == 0) {
        choose(activity, tdlib);
        return;
      }
      current.showOptions(null, new int[] {R.id.btn_xgramStoryViewMine, R.id.btn_xgramStoryPostNew},
        new String[] {Lang.getString(R.string.XgramStoryViewMine), Lang.getString(R.string.XgramStoryPostItem)}, null,
        new int[] {R.drawable.baseline_visibility_24, R.drawable.baseline_camera_alt_24}, (itemView, id) -> {
          if (id == R.id.btn_xgramStoryViewMine) {
            com.fahadali.xgram.chats.XgramStories.open(current, tdlib.selfChatId());
          } else {
            choose(activity, tdlib);
          }
          return true;
        });
    }));
  }

  private static void choose (@NonNull BaseActivity activity, @NonNull Tdlib tdlib) {
    tdlib.send(new TdApi.GetChatsToPostStories(), (chats, error) -> {
      // Your own story always first (Telegram's list may leave it out), then your channels and groups
      long self = tdlib.selfChatId();
      java.util.ArrayList<Long> list = new java.util.ArrayList<>();
      list.add(self);
      if (chats != null) {
        for (long id : chats.chatIds) {
          if (id != self) {
            list.add(id);
          }
        }
      }
      final long[] chatIds = new long[list.size()];
      for (int i = 0; i < chatIds.length; i++) {
        chatIds[i] = list.get(i);
      }
      UI.post(() -> pick(activity, tdlib, chatIds));
    });
  }

  private static void pick (BaseActivity activity, Tdlib tdlib, long[] chatIds) {
    Intent intent = new Intent(MediaStore.ACTION_PICK_IMAGES); // photos and videos
    activity.putActivityResultHandler(REQUEST_PICK, (requestCode, resultCode, data) -> {
      if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
        return;
      }
      Uri uri = data.getData();
      String mime = null;
      try {
        mime = activity.getContentResolver().getType(uri);
      } catch (Throwable ignored) { }
      if (mime != null && mime.startsWith("video/")) {
        // A video: re-encoded the way Telegram wants story videos, then the page
        UI.showToast(R.string.XgramStoryPreparingVideo, Toast.LENGTH_LONG);
        XgramStoryVideo.convert(activity, uri, (videoPath, duration, previewPath) -> UI.post(() -> {
          if (videoPath == null || previewPath == null) {
            UI.showToast(R.string.XgramStoryVideoError, Toast.LENGTH_LONG);
            return;
          }
          Draft d = new Draft();
          d.photoPath = previewPath;
          d.videoPath = videoPath;
          d.videoDuration = duration;
          d.chatIds = chatIds;
          d.chatId = chatIds[0]; // My story
          draft = d;
          if (activity.navigation() != null) {
            activity.navigation().navigateTo(XgramComposeController.create(activity, tdlib, XgramPage.STORY_POST));
          }
        }));
        return;
      }
      UI.showToast(R.string.XgramStoryPreparing, Toast.LENGTH_SHORT);
      new Thread(() -> {
        // Placed in the 9:16 frame by hand first (pinch, drag, double-tap to fill), as in Telegram
        final Bitmap photo = decodeForFraming(activity, uri);
        UI.post(() -> {
          if (photo == null) {
            UI.showToast(R.string.XgramStoryPhotoError, Toast.LENGTH_LONG);
            return;
          }
          XgramStoryFramer.show(activity, photo, storyDir(activity), path -> {
            photo.recycle();
            if (path == null) {
              UI.showToast(R.string.XgramStoryPhotoError, Toast.LENGTH_LONG);
              return;
            }
            Draft d = new Draft();
            d.photoPath = path;
            d.chatIds = chatIds;
            d.chatId = chatIds[0]; // My story
            draft = d;
            if (activity.navigation() != null) {
              activity.navigation().navigateTo(XgramComposeController.create(activity, tdlib, XgramPage.STORY_POST));
            }
          });
        });
      }, "XgramStoryPhoto").start();
    });
    try {
      activity.startActivityForResult(intent, REQUEST_PICK);
    } catch (Throwable t) {
      UI.showToast(R.string.XgramStoryPhotoError, Toast.LENGTH_LONG);
    }
  }

  private static boolean contains (long[] ids, long id) {
    for (long value : ids) {
      if (value == id) {
        return true;
      }
    }
    return false;
  }

  /** The picked photo, at most twice the story's size (room to zoom in), or null. */
  @Nullable
  private static Bitmap decodeForFraming (BaseActivity activity, Uri uri) {
    try {
      ImageDecoder.Source source = ImageDecoder.createSource(activity.getContentResolver(), uri);
      return ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
        float scale = Math.min(1f, 3840f / Math.max(w, h));
        if (scale < 1f) {
          decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
        }
      });
    } catch (Throwable t) {
      return null;
    }
  }

  /** Where framed stories are saved; ones older than 3 days are cleared. */
  private static File storyDir (BaseActivity activity) {
    File dir = new File(activity.getFilesDir(), "xgram_story");
    File[] old = dir.listFiles();
    if (old != null) {
      for (File f : old) {
        if (System.currentTimeMillis() - f.lastModified() > 3L * 24 * 60 * 60 * 1000) {
          //noinspection ResultOfMethodCallIgnored
          f.delete();
        }
      }
    }
    return dir;
  }

  /** The photo in a 1080x1920 frame (JPEG), or null. */
  @Nullable
  private static String render (BaseActivity activity, Uri uri) {
    try {
      ImageDecoder.Source source = ImageDecoder.createSource(activity.getContentResolver(), uri);
      Bitmap photo = ImageDecoder.decodeBitmap(source, (decoder, info, src) -> {
        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
        // decoded straight at the size it takes in the 1080x1920 frame: the decoder scales down cleanly, where drawing
        // a bigger bitmap down later went soft and jagged
        float scale = Math.min(1f, Math.min(1080f / w, 1920f / h));
        if (scale < 1f) {
          decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
        }
      });
      final int W = 1080, H = 1920;
      Bitmap frame = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
      Canvas canvas = new Canvas(frame);
      canvas.drawColor(0xff000000);
      Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
      float pw = photo.getWidth(), ph = photo.getHeight();
      // Behind: the photo filling the frame, blurred (drawn tiny, then stretched) and darkened
      float cover = Math.max(W / pw, H / ph);
      Bitmap tiny = Bitmap.createScaledBitmap(photo, Math.max(1, Math.round(pw * cover / 24f)), Math.max(1, Math.round(ph * cover / 24f)), true);
      ColorMatrix dim = new ColorMatrix();
      dim.setScale(0.55f, 0.55f, 0.55f, 1f);
      Paint back = new Paint(Paint.FILTER_BITMAP_FLAG);
      back.setColorFilter(new ColorMatrixColorFilter(dim));
      float bw = pw * cover, bh = ph * cover;
      canvas.drawBitmap(tiny, null, new RectF((W - bw) / 2f, (H - bh) / 2f, (W + bw) / 2f, (H + bh) / 2f), back);
      tiny.recycle();
      // In front: the whole photo
      float fit = Math.min(W / pw, H / ph);
      float fw = pw * fit, fh = ph * fit;
      canvas.drawBitmap(photo, new Rect(0, 0, photo.getWidth(), photo.getHeight()), new RectF((W - fw) / 2f, (H - fh) / 2f, (W + fw) / 2f, (H + fh) / 2f), paint);
      photo.recycle();
      File dir = new File(activity.getFilesDir(), "xgram_story");
      if (!dir.isDirectory() && !dir.mkdirs()) {
        return null;
      }
      File[] old = dir.listFiles();
      if (old != null) {
        for (File f : old) {
          if (System.currentTimeMillis() - f.lastModified() > 3L * 24 * 60 * 60 * 1000) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
          }
        }
      }
      File file = new File(dir, "story_" + System.currentTimeMillis() + ".jpg");
      try (FileOutputStream out = new FileOutputStream(file)) {
        frame.compress(Bitmap.CompressFormat.JPEG, 97, out); // Telegram compresses it again: start from the best
      }
      frame.recycle();
      return file.getAbsolutePath();
    } catch (Throwable t) {
      return null;
    }
  }

  // Posting

  /** Checks that it can be posted, then posts; [onSent] runs once Telegram has it (uploading). */
  public static void post (@NonNull Tdlib tdlib, @NonNull Draft d, @NonNull TdApi.FormattedText caption, @NonNull Runnable onSent) {
    tdlib.send(new TdApi.CanPostStory(d.chatId), (result, error) -> {
      String problem = error != null ? TD.toErrorString(error) : problem(result);
      if (problem != null) {
        UI.post(() -> UI.showToast(problem, Toast.LENGTH_LONG));
        return;
      }
      boolean own = d.chatId == tdlib.selfChatId();
      TdApi.StoryPrivacySettings privacy;
      if (!own) {
        privacy = new TdApi.StoryPrivacySettingsEveryone(new long[0]);
      } else if (d.privacy == PRIVACY_CONTACTS) {
        privacy = new TdApi.StoryPrivacySettingsContacts(new long[0]);
      } else if (d.privacy == PRIVACY_CLOSE_FRIENDS) {
        privacy = new TdApi.StoryPrivacySettingsCloseFriends();
      } else {
        privacy = new TdApi.StoryPrivacySettingsEveryone(new long[0]);
      }
      int period = tdlib.hasPremium() ? d.activePeriod : 86400;
      TdApi.InputStoryContent content = d.videoPath != null ?
        new TdApi.InputStoryContentVideo(new TdApi.InputFileLocal(d.videoPath), new int[0], d.videoDuration, 0.0, false) :
        new TdApi.InputStoryContentPhoto(new TdApi.InputFileLocal(d.photoPath), new int[0]);
      tdlib.send(new TdApi.PostStory(d.chatId, content, new TdApi.InputStoryAreas(new TdApi.InputStoryArea[0]), caption, null, privacy, new int[0], period, null, d.keepOnProfile, d.protectContent), (story, postError) -> UI.post(() -> {
        if (postError != null) {
          UI.showToast(TD.toErrorString(postError), Toast.LENGTH_LONG);
          return;
        }
        watch(tdlib, story);
        UI.showToast(R.string.XgramStoryPosting, Toast.LENGTH_SHORT);
        onSent.run();
      }));
    });
  }

  /** Why it can't be posted now, or null when it can. */
  @Nullable
  private static String problem (@Nullable TdApi.CanPostStoryResult result) {
    if (result == null) {
      return null;
    }
    switch (result.getConstructor()) {
      case TdApi.CanPostStoryResultOk.CONSTRUCTOR:
        return null;
      case TdApi.CanPostStoryResultPremiumNeeded.CONSTRUCTOR:
        return Lang.getString(R.string.XgramStoryNeedsPremium);
      case TdApi.CanPostStoryResultBoostNeeded.CONSTRUCTOR:
        return Lang.getString(R.string.XgramStoryNeedsBoosts);
      case TdApi.CanPostStoryResultActiveStoryLimitExceeded.CONSTRUCTOR:
        return Lang.getString(R.string.XgramStoryTooManyActive);
      case TdApi.CanPostStoryResultWeeklyLimitExceeded.CONSTRUCTOR:
      case TdApi.CanPostStoryResultMonthlyLimitExceeded.CONSTRUCTOR:
        return Lang.getString(R.string.XgramStoryLimitReached);
      default:
        return Lang.getString(R.string.XgramStoryCantPost);
    }
  }

  /** Says when the story is up, or why it failed. */
  private static void watch (Tdlib tdlib, TdApi.Story posted) {
    final long chatId = posted.posterChatId;
    final int storyId = posted.id;
    StoryListener listener = new StoryListener() {
      @Override
      public void onStoryUpdated (@NonNull TdApi.Story story) { }

      @Override
      public void onStoryDeleted (long storySenderChatId, int storyId) { }

      @Override
      public void onStorySendSucceeded (@NonNull TdApi.Story story, int oldStoryId) {
        if (story.posterChatId == chatId && oldStoryId == storyId) {
          tdlib.listeners().xgramRemoveStoryListener(this);
          synchronized (WATCHING) {
            WATCHING.remove(this);
          }
          UI.post(() -> UI.showToast(R.string.XgramStoryPosted, Toast.LENGTH_SHORT));
        }
      }

      @Override
      public void onStorySendFailed (@NonNull TdApi.Story story, TdApi.Error error, @Nullable TdApi.CanPostStoryResult errorType) {
        if (story.posterChatId == chatId && story.id == storyId) {
          tdlib.listeners().xgramRemoveStoryListener(this);
          synchronized (WATCHING) {
            WATCHING.remove(this);
          }
          String text = errorType != null ? problem(errorType) : null;
          final String message = Lang.getString(R.string.XgramStoryFailed, text != null ? text : TD.toErrorString(error));
          UI.post(() -> UI.showToast(message, Toast.LENGTH_LONG));
        }
      }
    };
    synchronized (WATCHING) {
      WATCHING.add(listener); // held here: the listener list may not keep it
    }
    tdlib.listeners().xgramAddStoryListener(listener);
  }

  private static final java.util.List<StoryListener> WATCHING = new java.util.ArrayList<>();
}
