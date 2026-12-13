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
package com.fahadali.xgram.push;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.XgramSettings;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.U;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.TdlibManager;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;

import java.util.ArrayList;
import java.util.List;

import org.unifiedpush.android.connector.UnifiedPush;

import tgx.bridge.TokenRetrieverListener;

/**
 * Notifications without Google (UnifiedPush): a distributor app (ntfy, NextPush, Sunup...) gives XGram a push address,
 * Telegram sends to it and the app passes each push on. Telegram X's token step uses it in place of Firebase when the
 * switch is on, or when the phone has no Google Play services.
 */
public final class XgramUnifiedPush {
  private XgramUnifiedPush () { }

  private static final String INSTANCE = "default";

  private static volatile boolean inUse;
  private static @Nullable TokenRetrieverListener pending;

  /** Whether the token step picked UnifiedPush (set when it is created). */
  public static boolean isInUse () {
    return inUse;
  }

  /** Called while the token step is created: UnifiedPush when chosen (and a distributor is there) or when Google isn't. */
  public static boolean shouldUse (@NonNull Context context) {
    boolean use = hasDistributor(context) && (XgramSettings.instance().unifiedPush() || !U.isGooglePlayServicesAvailable(context));
    inUse = use;
    return use;
  }

  /** The distributor apps installed, by package (XGram itself left out). */
  public static List<String> distributors (@NonNull Context context) {
    List<String> list = new ArrayList<>();
    try {
      for (String pkg : UnifiedPush.getDistributors(context)) {
        if (!context.getPackageName().equals(pkg)) {
          list.add(pkg);
        }
      }
    } catch (Throwable ignored) { }
    return list;
  }

  public static boolean hasDistributor (@NonNull Context context) {
    return !distributors(context).isEmpty();
  }

  /** The distributor in use, if it is still installed. */
  @Nullable
  public static String savedDistributor (@NonNull Context context) {
    String saved;
    try {
      saved = UnifiedPush.getSavedDistributor(context);
    } catch (Throwable t) {
      saved = null;
    }
    return saved != null && distributors(context).contains(saved) ? saved : null;
  }

  public static String appName (@NonNull Context context, @NonNull String pkg) {
    try {
      PackageManager pm = context.getPackageManager();
      ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
      return pm.getApplicationLabel(info).toString();
    } catch (Throwable t) {
      return pkg;
    }
  }

  /** The row's subtitle: what the switch does, or the app the notifications come through. */
  public static String subtitle () {
    Context context = AppContext.get();
    if (XgramSettings.instance().unifiedPush()) {
      String saved = savedDistributor(context);
      if (saved != null) {
        return Lang.getString(R.string.XgramUnifiedPushVia, appName(context, saved));
      }
    }
    return Lang.getString(R.string.XgramUnifiedPushSub);
  }

  /** For the logs: which app the pushes come through. */
  public static String describe () {
    Context context = AppContext.get();
    String saved = savedDistributor(context);
    return "UnifiedPush via " + (saved != null ? appName(context, saved) + " (" + saved + ")" : "no app");
  }

  // Token step

  /** Asks the distributor for the address; the answer comes to XgramUnifiedPushService. */
  static synchronized void register (@NonNull Context context, @NonNull TokenRetrieverListener listener) {
    String distributor = savedDistributor(context);
    if (distributor == null) {
      List<String> list = distributors(context);
      if (list.isEmpty()) {
        listener.onTokenRetrievalError("UNIFIEDPUSH_NO_DISTRIBUTOR", null);
        return;
      }
      distributor = list.get(0);
      UnifiedPush.saveDistributor(context, distributor);
    }
    String endpoint = XgramSettings.instance().unifiedPushEndpoint();
    if (endpoint != null) {
      // Known already; registering again tells us if it changed
      pending = null;
      listener.onTokenRetrievalSuccess(new TdApi.DeviceTokenSimplePush(endpoint));
    } else {
      pending = listener;
    }
    try {
      UnifiedPush.register(context, INSTANCE, null, null);
    } catch (Throwable t) {
      onFailed("UNIFIEDPUSH_REGISTER_ERROR");
    }
  }

  static void onEndpoint (@NonNull TdApi.DeviceToken token) {
    TokenRetrieverListener listener;
    synchronized (XgramUnifiedPush.class) {
      listener = pending;
      pending = null;
    }
    if (listener != null) {
      listener.onTokenRetrievalSuccess(token);
    }
  }

  static void onFailed (@NonNull String errorKey) {
    TokenRetrieverListener listener;
    synchronized (XgramUnifiedPush.class) {
      listener = pending;
      pending = null;
    }
    if (listener != null) {
      listener.onTokenRetrievalError(errorKey, null);
    }
  }

  // The switch (both designs)

  /** Turns it on (asking which app when there are several) or off, then gets a new push address. */
  public static void toggle (@NonNull ViewController<?> c, boolean on, @NonNull Runnable after) {
    Context context = c.context();
    if (!on) {
      XgramSettings.instance().setUnifiedPush(false);
      try {
        UnifiedPush.unregister(context, INSTANCE);
      } catch (Throwable ignored) { }
      XgramSettings.instance().setUnifiedPushEndpoint(null);
      refresh();
      after.run();
      return;
    }
    List<String> list = distributors(context);
    if (list.isEmpty()) {
      UI.showToast(R.string.XgramUnifiedPushNone, Toast.LENGTH_LONG);
      after.run();
      return;
    }
    if (list.size() == 1) {
      enable(context, list.get(0));
      after.run();
      return;
    }
    int[] ids = new int[list.size()];
    String[] titles = new String[list.size()];
    for (int i = 0; i < list.size(); i++) {
      ids[i] = i + 1;
      titles[i] = appName(context, list.get(i));
    }
    c.showOptions(Lang.getString(R.string.XgramUnifiedPushPick), ids, titles, null, null, (itemView, id) -> {
      if (id >= 1 && id <= list.size()) {
        enable(context, list.get(id - 1));
      }
      after.run();
      return true;
    });
  }

  private static void enable (Context context, String distributor) {
    String old = savedDistributor(context);
    if (old != null && !old.equals(distributor)) {
      try {
        UnifiedPush.unregister(context, INSTANCE);
      } catch (Throwable ignored) { }
      XgramSettings.instance().setUnifiedPushEndpoint(null);
    }
    UnifiedPush.saveDistributor(context, distributor);
    XgramSettings.instance().setUnifiedPush(true);
    refresh();
  }

  /** Picks the token step again and sends the new address to every account. */
  private static void refresh () {
    TdlibManager.instance().xgramRefreshDeviceToken();
  }
}
