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
package com.fahadali.xgram.upload;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.MainActivity;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.Strings;
import org.thunderdog.challegram.tool.UI;

import java.util.HashMap;
import java.util.Map;

/**
 * As Telegram: while files are being sent, XGram stays in the foreground (type dataSync) with a "Sending files"
 * notification and holds a wake lock and a Wi-Fi lock. Without it Android froze XGram and cut its network as soon as
 * the screen went off or another app came up, and the upload died. It starts with the first upload (XGram is in front
 * then) and stops when the last one ends, whatever the outcome.
 */
public final class XgramUploadService extends Service {
  private static final String CHANNEL = "xgram_upload_v1";
  private static final int NOTIFICATION_ID = Integer.MAX_VALUE - 43;
  private static final long WAKE_LOCK_MAX_MS = 3 * 60 * 60 * 1000L;

  // Uploads in flight: (account << 32 | file id) -> {uploaded, total}
  private static final Map<Long, long[]> uploads = new HashMap<>();
  private static boolean wanted;
  @Nullable
  private static XgramUploadService instance;

  /** Every file update of every account (TDLib thread). */
  public static void onFileUpdate (Tdlib tdlib, TdApi.File file) {
    final int accountId = tdlib.accountId();
    final long key = ((long) accountId << 32) | (file.id & 0xffffffffL);
    final boolean active = file.remote != null && file.remote.isUploadingActive;
    final boolean changed;
    int accountDelta = 0;
    synchronized (uploads) {
      if (active) {
        long total = file.size != 0 ? file.size : file.expectedSize;
        if (uploads.put(key, new long[] {file.remote.uploadedSize, total}) == null) {
          accountDelta = countFor(accountId) == 1 ? 1 : 0;
        }
      } else if (uploads.remove(key) == null) {
        return;
      } else {
        accountDelta = countFor(accountId) == 0 ? -1 : 0;
      }
      final boolean want = !uploads.isEmpty();
      changed = want != wanted;
      wanted = want;
    }
    // TDLib itself stays awake (not paused) while this account has uploads
    if (accountDelta > 0) {
      tdlib.xgramIncrementJobReferenceCount(JOB_ID);
    } else if (accountDelta < 0) {
      tdlib.xgramDecrementJobReferenceCount(JOB_ID);
    }
    if (changed) {
      UI.post(XgramUploadService::sync);
    } else {
      UI.post(XgramUploadService::scheduleUpdate);
    }
  }

  private static final String JOB_ID = "xgram_upload";

  private static int countFor (int accountId) {
    int count = 0;
    for (long key : uploads.keySet()) {
      if ((int) (key >>> 32) == accountId) {
        count++;
      }
    }
    return count;
  }

  private static void sync () {
    final boolean want;
    synchronized (uploads) {
      want = wanted;
    }
    final Context context = UI.getContext().getApplicationContext();
    if (want) {
      if (instance == null && !starting) {
        starting = true;
        try {
          ContextCompat.startForegroundService(context, new Intent(context, XgramUploadService.class));
        } catch (Throwable t) {
          starting = false;
          Log.w("XGram upload: Android refused the foreground service", t);
        }
      } else {
        scheduleUpdate();
      }
    } else if (instance != null) {
      instance.finish();
    }
  }

  private static boolean starting;
  private static final Handler handler = new Handler(Looper.getMainLooper());
  private static boolean updateScheduled;
  private static final Runnable update = () -> {
    updateScheduled = false;
    final XgramUploadService service = instance;
    if (service != null && service.foreground) {
      final NotificationManager m = (NotificationManager) service.getSystemService(Context.NOTIFICATION_SERVICE);
      if (m != null) {
        try {
          m.notify(NOTIFICATION_ID, buildNotification(service));
        } catch (Throwable ignored) { }
      }
    }
  };

  private static void scheduleUpdate () {
    if (!updateScheduled && instance != null) {
      updateScheduled = true;
      handler.postDelayed(update, 1000L);
    }
  }

  private static void ensureChannel (Context context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      final NotificationManager m = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
      if (m != null && m.getNotificationChannel(CHANNEL) == null) {
        final NotificationChannel channel = new NotificationChannel(CHANNEL, Lang.getString(R.string.XgramUploadChannel), NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        channel.enableVibration(false);
        channel.setSound(null, null);
        m.createNotificationChannel(channel);
      }
    }
  }

  private static Notification buildNotification (Context context) {
    ensureChannel(context);
    int count;
    long uploaded = 0, total = 0;
    synchronized (uploads) {
      count = uploads.size();
      for (long[] u : uploads.values()) {
        uploaded += u[0];
        total += Math.max(u[0], u[1]);
      }
    }
    final Intent open = new Intent(context, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    final PendingIntent contentIntent = PendingIntent.getActivity(context, NOTIFICATION_ID, open, Intents.mutabilityFlags(false) | PendingIntent.FLAG_UPDATE_CURRENT);
    final NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL)
      .setSmallIcon(XgramSettings.notificationSmallIcon())
      .setContentTitle(Lang.getString(R.string.XgramUploadTitle))
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setShowWhen(false)
      .setOngoing(true)
      .setCategory(NotificationCompat.CATEGORY_PROGRESS)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setContentIntent(contentIntent);
    if (total > 0) {
      final String sizes = Lang.getString(R.string.XgramUploadSizes, Strings.buildSize(uploaded), Strings.buildSize(total));
      b.setContentText(count > 1 ? Lang.getString(R.string.XgramUploadFiles, count, sizes) : sizes);
      b.setProgress(1000, (int) Math.min(1000L, uploaded * 1000L / total), false);
    } else {
      b.setProgress(0, 0, true);
    }
    return b.build();
  }

  private boolean foreground;
  private PowerManager.WakeLock wakeLock;
  private WifiManager.WifiLock wifiLock;

  @Override
  public void onCreate () {
    super.onCreate();
    instance = this;
  }

  @Nullable
  @Override
  public IBinder onBind (Intent intent) {
    return null;
  }

  @Override
  public int onStartCommand (@Nullable Intent intent, int flags, int startId) {
    starting = false;
    try {
      final Notification notification = buildNotification(this);
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
      } else {
        startForeground(NOTIFICATION_ID, notification);
      }
      foreground = true;
    } catch (Throwable t) {
      Log.w("XGram upload: startForeground refused", t);
      stopSelf();
      return START_NOT_STICKY;
    }
    acquireLocks();
    synchronized (uploads) {
      if (!wanted) {
        finish(); // the uploads ended before the service started
      }
    }
    return START_NOT_STICKY;
  }

  private void acquireLocks () {
    try {
      if (wakeLock == null) {
        final PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
          wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "XGram:upload");
          wakeLock.setReferenceCounted(false);
          wakeLock.acquire(WAKE_LOCK_MAX_MS);
        }
      }
      if (wifiLock == null) {
        final WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
          //noinspection deprecation
          wifiLock = wm.createWifiLock(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY : WifiManager.WIFI_MODE_FULL_HIGH_PERF, "XGram:upload");
          wifiLock.setReferenceCounted(false);
          wifiLock.acquire();
        }
      }
    } catch (Throwable t) {
      Log.w("XGram upload: locks", t);
    }
  }

  private void releaseLocks () {
    try {
      if (wakeLock != null && wakeLock.isHeld()) {
        wakeLock.release();
      }
      if (wifiLock != null && wifiLock.isHeld()) {
        wifiLock.release();
      }
    } catch (Throwable ignored) { }
    wakeLock = null;
    wifiLock = null;
  }

  private void finish () {
    releaseLocks();
    if (foreground) {
      foreground = false;
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
    }
    stopSelf();
  }

  /** Android 15+: the daily dataSync time is used up. Android requires the service to stop now. */
  @Override
  public void onTimeout (int startId, int fgsType) {
    Log.w("XGram upload: Android's dataSync time limit");
    finish();
  }

  @Override
  public void onDestroy () {
    if (instance == this) {
      instance = null;
    }
    releaseLocks();
    if (foreground) {
      foreground = false;
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
    }
    super.onDestroy();
  }
}
