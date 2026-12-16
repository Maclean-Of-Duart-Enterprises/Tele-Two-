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
package com.fahadali.xgram;

import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Proxy subscription links: a web address that returns a list of proxy links (tg://proxy, tg://socks or their
 * t.me forms, one after another or base64 encoded). Every proxy in it is added to the proxy list at once; the
 * links are kept, so "Update" fetches them again and adds the new proxies.
 */
public final class XgramProxySubscriptions {
  private XgramProxySubscriptions () { }

  private static final String KEY = "xgram_proxy_subscriptions";
  private static final int MAX_BYTES = 2 * 1024 * 1024;
  private static final int MAX_PROXIES = 500;
  private static final int REMOVE_ID_BASE = 9300;

  private static final Pattern LINK = Pattern.compile(
    "(?:tg://(?:proxy|socks)\\?|https?://(?:www\\.)?(?:t\\.me|telegram\\.me|telegram\\.dog)/(?:proxy|socks)\\?)[^\\s\"'<>`]+",
    Pattern.CASE_INSENSITIVE
  );

  // Saved links

  public static List<String> links () {
    String value = Settings.instance().pmc().getString(KEY, null);
    ArrayList<String> list = new ArrayList<>();
    if (!TextUtils.isEmpty(value)) {
      for (String line : value.split("\n")) {
        line = line.trim();
        if (!line.isEmpty() && !list.contains(line)) {
          list.add(line);
        }
      }
    }
    return list;
  }

  private static void saveLinks (List<String> list) {
    Settings.instance().pmc().putString(KEY, TextUtils.join("\n", list));
  }

  private static void addLink (String url) {
    List<String> list = links();
    if (!list.contains(url)) {
      list.add(url);
      saveLinks(list);
    }
  }

  private static void removeLink (String url) {
    List<String> list = links();
    if (list.remove(url)) {
      saveLinks(list);
    }
    Settings.instance().pmc().remove(idsKey(url));
  }

  // Automatic updates

  private static final String KEY_LAST_UPDATE = "xgram_proxy_sub_last";
  private static final long AUTO_INTERVAL_MS = 6 * 60 * 60 * 1000L;

  private static String idsKey (String url) {
    return "xgram_proxy_sub_ids_" + Integer.toHexString(url.hashCode());
  }

  /** Refreshes every subscription quietly, at most every 6 hours ({@code force}: now), when the setting is on. */
  public static void autoUpdate (@NonNull Tdlib tdlib, boolean force) {
    if (!com.fahadali.xgram.XgramSettings.instance().proxySubAuto()) {
      return;
    }
    List<String> saved = links();
    if (saved.isEmpty()) {
      return;
    }
    final long now = System.currentTimeMillis();
    final long last = Settings.instance().pmc().getLong(KEY_LAST_UPDATE, 0);
    if (!force && last != 0 && now - last < AUTO_INTERVAL_MS && now >= last) {
      return;
    }
    Settings.instance().pmc().putLong(KEY_LAST_UPDATE, now);
    for (String url : saved) {
      fetch(tdlib, url, !force);
    }
  }

  private static String hostOf (String url) {
    try {
      String host = Uri.parse(url).getHost();
      return !TextUtils.isEmpty(host) ? host : url;
    } catch (Throwable t) {
      return url;
    }
  }

  // UI

  /** From the "Add proxy" sheet: asks for a link right away, or offers the saved ones first. */
  public static void open (@NonNull ViewController<?> c, @NonNull Tdlib tdlib) {
    List<String> saved = links();
    if (saved.isEmpty()) {
      askForLink(c, tdlib);
      return;
    }
    int count = saved.size() + 3;
    int[] ids = new int[count];
    String[] titles = new String[count];
    int[] colors = new int[count];
    int[] icons = new int[count];
    int i = 0;
    ids[i] = R.id.btn_xgramProxySubAdd; titles[i] = Lang.getString(R.string.XgramProxySubAdd); colors[i] = ViewController.OptionColor.NORMAL; icons[i] = R.drawable.baseline_add_24; i++;
    ids[i] = R.id.btn_xgramProxySubUpdate; titles[i] = Lang.getString(R.string.XgramProxySubUpdate); colors[i] = ViewController.OptionColor.NORMAL; icons[i] = R.drawable.baseline_sync_24; i++;
    for (int j = 0; j < saved.size(); j++) {
      ids[i] = REMOVE_ID_BASE + j;
      titles[i] = Lang.getString(R.string.XgramProxySubRemove, hostOf(saved.get(j)));
      colors[i] = ViewController.OptionColor.RED;
      icons[i] = R.drawable.baseline_delete_24;
      i++;
    }
    ids[i] = R.id.btn_cancel; titles[i] = Lang.getString(R.string.Cancel); colors[i] = ViewController.OptionColor.NORMAL; icons[i] = R.drawable.baseline_cancel_24;
    c.showOptions(Lang.getString(R.string.XgramProxySubInfo), ids, titles, colors, icons, (itemView, id) -> {
      if (id == R.id.btn_xgramProxySubAdd) {
        askForLink(c, tdlib);
      } else if (id == R.id.btn_xgramProxySubUpdate) {
        UI.showToast(R.string.XgramProxySubLoading, Toast.LENGTH_SHORT);
        Settings.instance().pmc().putLong(KEY_LAST_UPDATE, System.currentTimeMillis());
        for (String url : links()) {
          fetch(tdlib, url, false);
        }
      } else if (id >= REMOVE_ID_BASE && id < REMOVE_ID_BASE + saved.size()) {
        removeLink(saved.get(id - REMOVE_ID_BASE));
        UI.showToast(R.string.XgramProxySubRemoved, Toast.LENGTH_SHORT);
      }
      return true;
    });
  }

  private static void askForLink (@NonNull ViewController<?> c, @NonNull Tdlib tdlib) {
    c.openInputAlert(Lang.getString(R.string.XgramProxySub), Lang.getString(R.string.XgramProxySubHint), R.string.XgramProxySubImport, R.string.Cancel, null, (inputView, result) -> {
      String url = result != null ? result.trim() : "";
      if (!url.matches("(?i)https?://\\S+")) {
        UI.showToast(R.string.XgramProxySubBadLink, Toast.LENGTH_SHORT);
        return false;
      }
      addLink(url);
      UI.showToast(R.string.XgramProxySubLoading, Toast.LENGTH_SHORT);
      fetch(tdlib, url, false);
      return true;
    }, true);
  }

  // Fetch and import

  private static void fetch (@NonNull Tdlib tdlib, @NonNull String url, boolean quiet) {
    Thread thread = new Thread(() -> {
      List<String> found;
      try {
        found = findLinks(download(url));
      } catch (Throwable t) {
        if (!quiet) {
          UI.showToast(Lang.getString(R.string.XgramProxySubFailed, hostOf(url)), Toast.LENGTH_LONG);
        }
        return;
      }
      if (found.isEmpty()) {
        if (!quiet) {
          UI.showToast(Lang.getString(R.string.XgramProxySubNone, hostOf(url)), Toast.LENGTH_LONG);
        }
        return;
      }
      resolve(tdlib, url, found, quiet);
    }, "XgramProxySub");
    thread.setDaemon(true);
    thread.start();
  }

  private static String download (String url) throws Exception {
    HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
    connection.setConnectTimeout(15000);
    connection.setReadTimeout(20000);
    connection.setInstanceFollowRedirects(true);
    connection.setRequestProperty("User-Agent", "XGram");
    try {
      int code = connection.getResponseCode();
      if (code < 200 || code >= 300) {
        throw new IllegalStateException("HTTP " + code);
      }
      try (InputStream in = connection.getInputStream()) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
          out.write(buffer, 0, read);
          if (out.size() > MAX_BYTES) {
            break;
          }
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
      }
    } finally {
      connection.disconnect();
    }
  }

  /** The proxy links in a subscription's text, as they are or base64 encoded (whole or line by line). */
  static List<String> findLinks (String body) {
    LinkedHashSet<String> links = new LinkedHashSet<>();
    collect(body, links);
    if (links.isEmpty()) {
      String decoded = decodeBase64(body.trim());
      if (decoded != null) {
        collect(decoded, links);
      }
    }
    if (links.isEmpty()) {
      for (String line : body.split("\\s+")) {
        String decoded = decodeBase64(line);
        if (decoded != null) {
          collect(decoded, links);
        }
      }
    }
    ArrayList<String> list = new ArrayList<>(links);
    return list.size() > MAX_PROXIES ? list.subList(0, MAX_PROXIES) : list;
  }

  private static void collect (String text, LinkedHashSet<String> out) {
    Matcher matcher = LINK.matcher(text.replace("&amp;", "&"));
    while (matcher.find()) {
      String link = matcher.group();
      while (!link.isEmpty() && ",.;)]}".indexOf(link.charAt(link.length() - 1)) >= 0) {
        link = link.substring(0, link.length() - 1);
      }
      out.add(link);
    }
  }

  private static @Nullable String decodeBase64 (String text) {
    if (text.length() < 16) {
      return null;
    }
    for (int flags : new int[] {Base64.DEFAULT, Base64.URL_SAFE}) {
      try {
        return new String(Base64.decode(text, flags), StandardCharsets.UTF_8);
      } catch (Throwable ignored) { }
    }
    return null;
  }

  /** TDLib reads each link; the proxies are added on the main thread once every link has an answer. */
  private static void resolve (@NonNull Tdlib tdlib, String url, List<String> found, boolean quiet) {
    final ArrayList<TdApi.Proxy> proxies = new ArrayList<>();
    final AtomicInteger left = new AtomicInteger(found.size());
    for (String link : found) {
      tdlib.send(new TdApi.GetInternalLinkType(link), (type, error) -> {
        if (type != null && type.getConstructor() == TdApi.InternalLinkTypeProxy.CONSTRUCTOR) {
          TdApi.Proxy proxy = ((TdApi.InternalLinkTypeProxy) type).proxy;
          if (proxy != null) {
            synchronized (proxies) {
              proxies.add(proxy);
            }
          }
        }
        if (left.decrementAndGet() == 0) {
          UI.post(() -> add(url, proxies, quiet));
        }
      });
    }
  }

  private static void add (String url, List<TdApi.Proxy> proxies, boolean quiet) {
    Settings settings = Settings.instance();
    int added = 0, existing = 0;
    final java.util.HashSet<Integer> ids = new java.util.HashSet<>();
    for (TdApi.Proxy proxy : proxies) {
      int id = settings.getExistingProxyId(proxy);
      if (id != Settings.PROXY_ID_NONE) {
        existing++;
      } else {
        id = settings.addOrUpdateProxy(proxy, null, false);
        added++;
      }
      if (id != Settings.PROXY_ID_NONE) {
        ids.add(id);
      }
    }
    // The proxies this list had last time and no longer has go (never the one in use); a list that came back empty
    // keeps them (a broken download is not a list without proxies)
    int removed = 0;
    if (!proxies.isEmpty()) {
      final String previous = settings.pmc().getString(idsKey(url), null);
      if (!TextUtils.isEmpty(previous)) {
        final int effective = settings.getEffectiveProxyId();
        for (String part : previous.split(",")) {
          try {
            final int id = Integer.parseInt(part);
            if (!ids.contains(id) && id != effective && settings.removeProxy(id)) {
              removed++;
            }
          } catch (NumberFormatException ignored) { }
        }
      }
      settings.pmc().putString(idsKey(url), TextUtils.join(",", ids));
    }
    if (quiet) {
      return;
    }
    if (proxies.isEmpty()) {
      UI.showToast(Lang.getString(R.string.XgramProxySubNone, hostOf(url)), Toast.LENGTH_LONG);
    } else {
      UI.showToast(Lang.getString(R.string.XgramProxySubDone, added, existing, hostOf(url)), Toast.LENGTH_LONG);
    }
  }
}
