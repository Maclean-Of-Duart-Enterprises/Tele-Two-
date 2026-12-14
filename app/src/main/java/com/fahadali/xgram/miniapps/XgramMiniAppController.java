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

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import org.drinkless.tdlib.TdApi;
import org.json.JSONArray;
import org.json.JSONObject;
import org.thunderdog.challegram.R;
import org.thunderdog.challegram.core.Lang;
import org.thunderdog.challegram.navigation.DoubleHeaderView;
import org.thunderdog.challegram.navigation.HeaderView;
import org.thunderdog.challegram.navigation.Menu;
import org.thunderdog.challegram.navigation.MoreDelegate;
import org.thunderdog.challegram.navigation.NavigationController;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.support.ViewSupport;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.theme.ColorId;
import org.thunderdog.challegram.theme.Theme;
import org.thunderdog.challegram.tool.Fonts;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.Screen;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.Size;

import me.vkryl.android.widget.FrameLayoutFix;

/**
 * A Telegram Mini App: the bot's web page in a web view, talking to XGram through Telegram's web app bridge
 * (window.TelegramWebviewProxy.postEvent from the page, window.Telegram.WebView.receiveEvent back). Covers what mini
 * apps commonly use: ready/close/expand, theme and viewport, the main and secondary buttons, the back button, popups,
 * links (web and t.me), haptics, clipboard, closing confirmation, write access, sending data to the bot (keyboard
 * buttons), the bot's custom methods (Cloud Storage), the mini app's own colors (header, background, bottom bar) and
 * Settings button, storage on the phone (device and secure), sharing your phone number, payments (Stars right here,
 * others on Telegram's payment page) and file downloads. What isn't supported answers as Telegram does when a feature
 * is missing, so the page carries on.
 */
public class XgramMiniAppController extends ViewController<XgramMiniAppController.Args> implements Menu, MoreDelegate {
  public static class Args {
    public final long botUserId;
    public final String url;
    public final long launchId;
    /** A reply keyboard button's text: the page may send data to the bot once (web_app_data_send). */
    public final @Nullable String keyboardButtonText;

    public Args (long botUserId, String url, long launchId, @Nullable String keyboardButtonText) {
      this.botUserId = botUserId;
      this.url = url;
      this.launchId = launchId;
      this.keyboardButtonText = keyboardButtonText;
    }
  }

  public XgramMiniAppController (Context context, Tdlib tdlib) {
    super(context, tdlib);
  }

  @Override
  public int getId () {
    return R.id.controller_xgramMiniApp;
  }

  private WebView webView;
  private DoubleHeaderView headerCell;
  private LinearLayout bottomBar;
  private TextView mainButton, secondaryButton;
  private boolean backButtonVisible, needCloseConfirmation, dataSent, settingsButtonVisible;
  private int customHeaderColor;

  @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
  @Override
  protected View onCreateView (Context context) {
    headerCell = new DoubleHeaderView(context());
    headerCell.setThemedTextColor(this);
    headerCell.initWithMargin(Screen.dp(49f), true);
    headerCell.setTitle(tdlib.cache().userDisplayName(getArgumentsStrict().botUserId, false, false));
    headerCell.setSubtitle(Lang.getString(R.string.XgramMiniAppSubtitle));

    LinearLayout contentView = new LinearLayout(context);
    contentView.setOrientation(LinearLayout.VERTICAL);
    ViewSupport.setThemedBackground(contentView, ColorId.filling, this);
    contentView.setLayoutParams(FrameLayoutFix.newParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

    webView = new WebView(context);
    WebSettings settings = webView.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setDatabaseEnabled(true);
    settings.setMediaPlaybackRequiresUserGesture(false);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
      CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
    }
    webView.setBackgroundColor(Theme.getColor(ColorId.filling));
    webView.addJavascriptInterface(new Proxy(), "TelegramWebviewProxy");
    webView.setWebViewClient(new WebViewClient() {
      @Override
      public boolean shouldOverrideUrlLoading (WebView view, WebResourceRequest request) {
        return handleNavigation(request.getUrl());
      }

      @Override
      @SuppressWarnings("deprecation")
      public boolean shouldOverrideUrlLoading (WebView view, String url) {
        return handleNavigation(Uri.parse(url));
      }
    });
    webView.setWebChromeClient(new WebChromeClient() {
      @Override
      public void onProgressChanged (WebView view, int newProgress) {
        if (headerCell != null) {
          headerCell.animateProgress(newProgress / 100f);
        }
      }
    });
    webView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
      if (b - t != ob - ot) {
        sendViewport();
      }
    });
    contentView.addView(webView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

    bottomBar = new LinearLayout(context);
    bottomBar.setOrientation(LinearLayout.HORIZONTAL);
    bottomBar.setPadding(Screen.dp(12f), Screen.dp(8f), Screen.dp(12f), Screen.dp(8f));
    bottomBar.setVisibility(View.GONE);
    secondaryButton = newButton(context, "secondary_button_pressed");
    mainButton = newButton(context, "main_button_pressed");
    bottomBar.addView(secondaryButton);
    bottomBar.addView(mainButton);
    contentView.addView(bottomBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

    webView.loadUrl(getArgumentsStrict().url);
    return contentView;
  }

  private TextView newButton (Context context, String event) {
    TextView button = new TextView(context);
    button.setGravity(Gravity.CENTER);
    button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f);
    button.setTypeface(Fonts.getRobotoMedium());
    button.setSingleLine(true);
    button.setEllipsize(TextUtils.TruncateAt.END);
    button.setPadding(Screen.dp(16f), 0, Screen.dp(16f), 0);
    button.setVisibility(View.GONE);
    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Screen.dp(52f), 1f);
    params.leftMargin = params.rightMargin = Screen.dp(4f);
    button.setLayoutParams(params);
    button.setOnClickListener(v -> {
      if (v.isEnabled()) {
        sendEvent(event, null);
      }
    });
    return button;
  }

  // Header

  @Override
  public View getCustomHeaderCell () {
    return headerCell;
  }

  @Override
  protected int getMenuId () {
    return R.id.menu_xgramMiniApp;
  }

  @Override
  public void fillMenuItems (int id, HeaderView header, LinearLayout menu) {
    if (id == R.id.menu_xgramMiniApp) {
      header.addMoreButton(menu, this);
    }
  }

  @Override
  public void onMenuItemPressed (int id, View view) {
    if (id == R.id.menu_btn_more) {
      if (settingsButtonVisible) {
        // The mini app's own Settings first, as in official Telegram
        showMore(new int[] {R.id.btn_xgramMiniSettings, R.id.btn_xgramMiniReload, R.id.btn_xgramMiniBrowser}, new String[] {Lang.getString(R.string.Settings), Lang.getString(R.string.XgramMiniAppReload), Lang.getString(R.string.OpenInExternalApp)}, 0);
      } else {
        showMore(new int[] {R.id.btn_xgramMiniReload, R.id.btn_xgramMiniBrowser}, new String[] {Lang.getString(R.string.XgramMiniAppReload), Lang.getString(R.string.OpenInExternalApp)}, 0);
      }
    }
  }

  @Override
  public void onMoreItemPressed (int id) {
    if (id == R.id.btn_xgramMiniSettings) {
      sendEvent("settings_button_pressed", null);
    } else if (id == R.id.btn_xgramMiniReload) {
      if (webView != null) {
        webView.reload();
      }
    } else if (id == R.id.btn_xgramMiniBrowser) {
      if (webView != null && webView.getUrl() != null) {
        Intents.openUri(webView.getUrl());
      }
    }
  }

  @Override
  public boolean canSlideBackFrom (NavigationController navigationController, float x, float y) {
    return !backButtonVisible && !needCloseConfirmation && (y < Size.getHeaderPortraitSize() || x <= Screen.dp(15f));
  }

  @Override
  public boolean performOnBackPressed (boolean fromTop, boolean commit) {
    if (backButtonVisible) {
      if (commit) {
        sendEvent("back_button_pressed", null);
      }
      return true;
    }
    if (needCloseConfirmation) {
      if (commit) {
        confirmClose();
      }
      return true;
    }
    return super.performOnBackPressed(fromTop, commit);
  }

  private void confirmClose () {
    needCloseConfirmation = false;
    showConfirm(Lang.getString(R.string.XgramMiniAppCloseConfirm), Lang.getString(R.string.XgramMiniAppCloseAnyway), this::close);
  }

  private void close () {
    if (!isDestroyed()) {
      navigateBack();
    }
  }

  @Override
  public void destroy () {
    super.destroy();
    if (getArgumentsStrict().launchId != 0) {
      tdlib.send(new TdApi.CloseWebApp(getArgumentsStrict().launchId), tdlib.typedOkHandler());
    }
    stopSensor("accelerometer", false);
    stopSensor("gyroscope", false);
    stopSensor("device_orientation", false);
    if (biometrySignal != null) {
      biometrySignal.cancel();
      biometrySignal = null;
    }
    if (webView != null) {
      webView.destroy();
    }
  }

  // Links

  private boolean handleNavigation (Uri uri) {
    String scheme = uri.getScheme();
    if ("tg".equals(scheme) || isTelegramLink(uri)) {
      tdlib.ui().openUrl(this, uri.toString(), null);
      return true;
    }
    if (!"http".equals(scheme) && !"https".equals(scheme)) {
      Intents.openUri(uri.toString());
      return true;
    }
    return false;
  }

  private static boolean isTelegramLink (Uri uri) {
    String host = uri.getHost();
    return host != null && (host.equals("t.me") || host.equals("telegram.me") || host.equals("telegram.dog"));
  }

  // The bridge

  private final class Proxy {
    @JavascriptInterface
    public void postEvent (final String eventType, final String eventData) {
      UI.post(() -> {
        if (!isDestroyed()) {
          try {
            onEvent(eventType, TextUtils.isEmpty(eventData) ? new JSONObject() : new JSONObject(eventData));
          } catch (Throwable t) {
            try {
              onEvent(eventType, new JSONObject());
            } catch (Throwable ignored) { }
          }
        }
      });
    }
  }

  private void sendEvent (String eventType, @Nullable JSONObject data) {
    if (webView == null || isDestroyed()) {
      return;
    }
    String json = data != null ? data.toString() : "null";
    String script = "window.Telegram&&window.Telegram.WebView&&window.Telegram.WebView.receiveEvent(" + JSONObject.quote(eventType) + "," + json + ");";
    webView.evaluateJavascript(script, null);
  }

  private void onEvent (String type, JSONObject data) throws Exception {
    switch (type) {
      case "web_app_ready":
      case "web_app_expand":
      case "iframe_ready":
        break;
      case "web_app_close":
        close();
        break;
      case "web_app_request_theme":
        sendEvent("theme_changed", new JSONObject().put("theme_params", themeParams()));
        break;
      case "web_app_request_viewport":
        sendViewport();
        break;
      case "web_app_request_safe_area":
        sendEvent("safe_area_changed", insets());
        break;
      case "web_app_request_content_safe_area":
        sendEvent("content_safe_area_changed", insets());
        break;
      case "web_app_setup_main_button":
        setupButton(mainButton, data, true);
        break;
      case "web_app_setup_secondary_button":
        setupButton(secondaryButton, data, false);
        break;
      case "web_app_setup_back_button":
        backButtonVisible = data.optBoolean("is_visible");
        break;
      case "web_app_setup_closing_behavior":
        needCloseConfirmation = data.optBoolean("need_confirmation");
        break;
      case "web_app_set_header_color":
        setHeaderColor(colorOf(data));
        break;
      case "web_app_set_background_color": {
        int color = colorOf(data);
        if (color != 0 && webView != null) {
          webView.setBackgroundColor(color);
          ((View) webView.getParent()).setBackgroundColor(color);
        }
        break;
      }
      case "web_app_set_bottom_bar_color": {
        int color = colorOf(data);
        if (color != 0 && bottomBar != null) {
          bottomBar.setBackgroundColor(color);
        }
        break;
      }
      case "web_app_setup_settings_button":
        settingsButtonVisible = data.optBoolean("is_visible");
        break;
      case "web_app_setup_swipe_behavior":
      case "web_app_toggle_orientation_lock":
        break;
      case "web_app_open_link": {
        String url = data.optString("url");
        if (!TextUtils.isEmpty(url)) {
          Intents.openUri(url);
        }
        break;
      }
      case "web_app_open_tg_link": {
        String path = data.optString("path_full");
        if (!TextUtils.isEmpty(path)) {
          tdlib.ui().openUrl(this, "https://t.me" + (path.startsWith("/") ? path : "/" + path), null);
        }
        break;
      }
      case "web_app_trigger_haptic_feedback":
        if (webView != null) {
          UI.hapticVibrate(webView, "impact".equals(data.optString("type")) && "heavy".equals(data.optString("impact_style")));
        }
        break;
      case "web_app_open_popup":
        showPopup(data);
        break;
      case "web_app_read_text_from_clipboard": {
        String text = null;
        try {
          ClipboardManager clipboard = (ClipboardManager) context().getSystemService(Context.CLIPBOARD_SERVICE);
          ClipData clip = clipboard != null ? clipboard.getPrimaryClip() : null;
          if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null) {
            text = clip.getItemAt(0).getText().toString();
          }
        } catch (Throwable ignored) { }
        JSONObject result = new JSONObject().put("req_id", data.optString("req_id"));
        result.put("data", text != null ? text : JSONObject.NULL);
        sendEvent("clipboard_text_received", result);
        break;
      }
      case "web_app_data_send":
        sendData(data.optString("data"));
        break;
      case "web_app_request_write_access":
        requestWriteAccess();
        break;
      case "web_app_request_phone":
        requestPhone();
        break;
      case "web_app_invoke_custom_method":
        invokeCustomMethod(data);
        break;
      case "web_app_open_invoice":
        openInvoice(data.optString("slug"));
        break;
      case "web_app_request_file_download":
        requestDownload(data.optString("url"), data.optString("file_name"));
        break;
      case "web_app_request_fullscreen":
        sendEvent("fullscreen_failed", new JSONObject().put("error", "UNSUPPORTED"));
        break;
      case "web_app_check_home_screen":
        sendEvent("home_screen_checked", new JSONObject().put("status", "unsupported"));
        break;
      case "web_app_biometry_get_info":
        sendBiometryInfo();
        break;
      case "web_app_biometry_request_access":
        requestBiometryAccess(data.optString("reason"));
        break;
      case "web_app_biometry_request_auth":
        requestBiometryAuth(data.optString("reason"));
        break;
      case "web_app_biometry_update_token":
        updateBiometryToken(data);
        break;
      case "web_app_biometry_open_settings":
        openBiometrySettings();
        break;
      case "web_app_check_location": {
        // XGram: location for mini apps (maps, delivery, check-ins): asked once per bot, with Android's permission
        boolean granted = locationAllowed() && context().permissions().canAccessLocation();
        sendEvent("location_checked", new JSONObject().put("available", true).put("access_requested", locationAsked()).put("access_granted", granted));
        break;
      }
      case "web_app_request_location":
        requestLocation();
        break;
      case "web_app_open_location_settings":
        try {
          context().startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context().getPackageName(), null)));
        } catch (Throwable ignored) { }
        break;
      case "web_app_start_accelerometer":
      case "web_app_start_gyroscope":
      case "web_app_start_device_orientation":
        startSensor(type.substring("web_app_start_".length()), data);
        break;
      case "web_app_stop_accelerometer":
      case "web_app_stop_gyroscope":
      case "web_app_stop_device_orientation":
        stopSensor(type.substring("web_app_stop_".length()), true);
        break;
      case "web_app_device_storage_save_key":
      case "web_app_device_storage_get_key":
      case "web_app_device_storage_clear":
        deviceStorage(type, data, false);
        break;
      case "web_app_secure_storage_save_key":
      case "web_app_secure_storage_get_key":
      case "web_app_secure_storage_restore_key":
      case "web_app_secure_storage_clear":
        deviceStorage(type, data, true);
        break;
      default:
        break;
    }
  }

  // Colors the mini app asks for

  /** A "#rrggbb" color, or one of the theme's keys (bg_color, secondary_bg_color...); 0 when none. */
  private int colorOf (JSONObject data) {
    try {
      String key = data.optString("color_key");
      if (!TextUtils.isEmpty(key)) {
        String value = themeParams().optString(key);
        if (!TextUtils.isEmpty(value)) {
          return 0xff000000 | android.graphics.Color.parseColor(value);
        }
      }
      String color = data.optString("color");
      if (!TextUtils.isEmpty(color)) {
        return 0xff000000 | android.graphics.Color.parseColor(color);
      }
    } catch (Throwable ignored) { }
    return 0;
  }

  @Override
  protected int xgramCustomHeaderColor () {
    return customHeaderColor;
  }

  /** Readable on the mini app's header: dark on light colors, white on dark ones. */
  private int headerContentColor () {
    double luminance = androidx.core.graphics.ColorUtils.calculateLuminance(customHeaderColor);
    return luminance > 0.5 ? 0xff1c1b1f : 0xffffffff;
  }

  @Override
  protected int getHeaderIconColor () {
    return customHeaderColor != 0 ? headerContentColor() : super.getHeaderIconColor();
  }

  private void setHeaderColor (int color) {
    if (color == 0 || color == customHeaderColor) {
      return;
    }
    customHeaderColor = color;
    if (headerCell != null) {
      int content = headerContentColor();
      headerCell.setTextColors(content, androidx.core.graphics.ColorUtils.setAlphaComponent(content, 0xb0));
    }
    if (context().navigation() != null && context().navigation().getHeaderView() != null && context().navigation().getCurrentStackItem() == this) {
      context().navigation().getHeaderView().resetColors(this, null);
    }
  }

  // Storage on this phone (per account and bot)

  private void deviceStorage (String type, JSONObject data, boolean secure) throws Exception {
    String reqId = data.optString("req_id");
    String prefix = secure ? "secure_storage_" : "device_storage_";
    android.content.SharedPreferences prefs = context().getSharedPreferences(
      "xgram_miniapp_" + (secure ? "secure_" : "") + tdlib.id() + "_" + getArgumentsStrict().botUserId, Context.MODE_PRIVATE);
    String key = data.optString("key");
    if (type.endsWith("_save_key")) {
      if (data.isNull("value")) {
        prefs.edit().remove(key).apply();
      } else {
        prefs.edit().putString(key, data.optString("value")).apply();
      }
      sendEvent(prefix + "key_saved", new JSONObject().put("req_id", reqId));
    } else if (type.endsWith("_get_key")) {
      String value = prefs.getString(key, null);
      JSONObject result = new JSONObject().put("req_id", reqId).put("value", value != null ? value : JSONObject.NULL);
      if (secure) {
        result.put("can_restore", false);
      }
      sendEvent(prefix + "key_received", result);
    } else if (type.endsWith("_restore_key")) {
      sendEvent(prefix + "failed", new JSONObject().put("req_id", reqId).put("error", "RESTORE_UNAVAILABLE"));
    } else if (type.endsWith("_clear")) {
      prefs.edit().clear().apply();
      sendEvent(prefix + "cleared", new JSONObject().put("req_id", reqId));
    }
  }

  // Your phone number, when the mini app asks

  private void requestPhone () {
    String bot = tdlib.cache().userDisplayName(getArgumentsStrict().botUserId, false, false);
    showOptions(Lang.getString(R.string.XgramMiniAppSharePhone, bot),
      new int[] {R.id.btn_xgramMiniSharePhone, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramMiniAppSharePhoneYes), Lang.getString(R.string.Cancel)},
      new int[] {OptionColor.BLUE, OptionColor.NORMAL},
      new int[] {R.drawable.baseline_phone_24, R.drawable.baseline_cancel_24}, (v, id) -> {
        if (id == R.id.btn_xgramMiniSharePhone) {
          tdlib.send(new TdApi.SharePhoneNumber(getArgumentsStrict().botUserId), (ok, error) -> UI.post(() -> {
            try {
              sendEvent("phone_requested", new JSONObject().put("status", error == null ? "sent" : "cancelled"));
            } catch (Throwable ignored) { }
          }));
        } else {
          try {
            sendEvent("phone_requested", new JSONObject().put("status", "cancelled"));
          } catch (Throwable ignored) { }
        }
        return true;
      });
  }

  // Payments: Stars right here (after asking), anything else on Telegram's payment page

  private void openInvoice (String slug) {
    if (TextUtils.isEmpty(slug)) {
      return;
    }
    com.fahadali.xgram.chats.XgramStarsBuy.payInvoice(this, new TdApi.InputInvoiceName(slug), status -> invoiceClosed(slug, status));
  }

  private void invoiceClosed (String slug, String status) {
    try {
      sendEvent("invoice_closed", new JSONObject().put("slug", slug).put("status", status));
    } catch (Throwable ignored) { }
  }

  // Files the mini app offers to download

  private void requestDownload (String url, String fileName) {
    if (TextUtils.isEmpty(url) || !(url.startsWith("https://") || url.startsWith("http://"))) {
      fileDownload("cancelled");
      return;
    }
    String name = TextUtils.isEmpty(fileName) ? Uri.parse(url).getLastPathSegment() : fileName;
    final String safeName = (name == null ? "download" : name).replaceAll("[\\\\/:*?\"<>|]", "_");
    showOptions(Lang.getString(R.string.XgramMiniAppDownload, safeName),
      new int[] {R.id.btn_xgramMiniDownload, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.SaveToDownloads), Lang.getString(R.string.Cancel)},
      new int[] {OptionColor.BLUE, OptionColor.NORMAL},
      new int[] {R.drawable.baseline_file_download_24, R.drawable.baseline_cancel_24}, (v, id) -> {
        if (id == R.id.btn_xgramMiniDownload) {
          try {
            android.app.DownloadManager manager = (android.app.DownloadManager) context().getSystemService(Context.DOWNLOAD_SERVICE);
            android.app.DownloadManager.Request request = new android.app.DownloadManager.Request(Uri.parse(url))
              .setTitle(safeName)
              .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
              .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, safeName);
            manager.enqueue(request);
            fileDownload("downloading");
          } catch (Throwable t) {
            UI.showToast(R.string.XgramMiniAppDownloadFailed, Toast.LENGTH_SHORT);
            fileDownload("cancelled");
          }
        } else {
          fileDownload("cancelled");
        }
        return true;
      });
  }

  private void fileDownload (String status) {
    try {
      sendEvent("file_download_requested", new JSONObject().put("status", status));
    } catch (Throwable ignored) { }
  }

  // Location

  // XGram: fingerprint unlock for mini apps (Telegram's BiometricManager): the app asks once for access,
  // then can keep a token that only comes back after the fingerprint prompt succeeds

  private androidx.core.os.CancellationSignal biometrySignal;

  private android.content.SharedPreferences biometryPrefs () {
    return context().getSharedPreferences("xgram_miniapp_biometry_" + tdlib.id() + "_" + getArgumentsStrict().botUserId, Context.MODE_PRIVATE);
  }

  private static boolean biometryAvailable () {
    return org.thunderdog.challegram.core.BiometricAuthentication.isAvailable();
  }

  private String biometryDeviceId () {
    android.content.SharedPreferences prefs = context().getSharedPreferences("xgram_miniapp_biometry_device", Context.MODE_PRIVATE);
    String id = prefs.getString("id", null);
    if (id == null) {
      id = java.util.UUID.randomUUID().toString().replace("-", "");
      prefs.edit().putString("id", id).apply();
    }
    return id;
  }

  private void sendBiometryInfo () {
    try {
      android.content.SharedPreferences prefs = biometryPrefs();
      JSONObject info = new JSONObject().put("available", biometryAvailable());
      if (biometryAvailable()) {
        info.put("type", Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ? "unknown" : "finger")
          .put("access_requested", prefs.contains("granted"))
          .put("access_granted", prefs.getBoolean("granted", false))
          .put("token_saved", !TextUtils.isEmpty(prefs.getString("token", null)))
          .put("device_id", biometryDeviceId());
      }
      sendEvent("biometry_info_received", info);
    } catch (Throwable ignored) { }
  }

  private void requestBiometryAccess (String reason) {
    android.content.SharedPreferences prefs = biometryPrefs();
    if (!biometryAvailable() || prefs.contains("granted")) {
      sendBiometryInfo();
      return;
    }
    String bot = tdlib.cache().userDisplayName(getArgumentsStrict().botUserId, false, false);
    String text = Lang.getString(R.string.XgramMiniAppBiometryAsk, bot);
    if (!TextUtils.isEmpty(reason)) {
      text = text + "\n\n" + reason;
    }
    showOptions(text, new int[] {R.id.btn_done, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramMiniAppLocationAllow), Lang.getString(R.string.XgramMiniAppLocationDeny)}, null,
      new int[] {R.drawable.baseline_fingerprint_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        biometryPrefs().edit().putBoolean("granted", id == R.id.btn_done).apply();
        sendBiometryInfo();
        return true;
      });
  }

  private interface BiometryResult {
    void onResult (boolean authorized);
  }

  private void withFingerprint (String reason, BiometryResult result) {
    if (!biometryAvailable() || !biometryPrefs().getBoolean("granted", false)) {
      result.onResult(false);
      return;
    }
    if (biometrySignal != null) {
      biometrySignal.cancel();
    }
    String bot = tdlib.cache().userDisplayName(getArgumentsStrict().botUserId, false, false);
    String title = !TextUtils.isEmpty(reason) ? reason : Lang.getString(R.string.XgramMiniAppBiometryTitle, bot);
    boolean[] done = new boolean[1];
    biometrySignal = org.thunderdog.challegram.core.BiometricAuthentication.authenticate(context(), title,
      Lang.getString(R.string.Cancel), false, new org.thunderdog.challegram.core.BiometricAuthentication.Callback() {
        @Override
        public void onAuthenticated (androidx.biometric.BiometricPrompt.AuthenticationResult authResult, boolean strong) {
          if (!done[0]) {
            done[0] = true;
            biometrySignal = null;
            if (!isDestroyed()) {
              result.onResult(true);
            }
          }
        }

        @Override
        public void onAuthenticationError (CharSequence message, boolean isFatal) {
          if (isFatal && !done[0]) {
            done[0] = true;
            biometrySignal = null;
            if (!isDestroyed()) {
              result.onResult(false);
            }
          }
        }
      });
  }

  private void requestBiometryAuth (String reason) {
    withFingerprint(reason, authorized -> {
      try {
        JSONObject event = new JSONObject().put("status", authorized ? "authorized" : "failed");
        if (authorized) {
          event.put("token", biometryPrefs().getString("token", ""));
        }
        sendEvent("biometry_auth_requested", event);
      } catch (Throwable ignored) { }
    });
  }

  private void updateBiometryToken (JSONObject data) {
    String token = data.optString("token", "");
    BiometryResult save = authorized -> {
      try {
        if (!authorized) {
          sendEvent("biometry_token_updated", new JSONObject().put("status", "failed"));
          return;
        }
        if (TextUtils.isEmpty(token)) {
          biometryPrefs().edit().remove("token").apply();
        } else {
          biometryPrefs().edit().putString("token", token).apply();
        }
        sendEvent("biometry_token_updated", new JSONObject().put("status", TextUtils.isEmpty(token) ? "removed" : "updated"));
      } catch (Throwable ignored) { }
    };
    if (TextUtils.isEmpty(token)) {
      // Removing the token needs no fingerprint, the same as Telegram
      save.onResult(biometryPrefs().getBoolean("granted", false));
    } else {
      withFingerprint(data.optString("reason"), save);
    }
  }

  private void openBiometrySettings () {
    boolean granted = biometryPrefs().getBoolean("granted", false);
    showOptions(Lang.getString(granted ? R.string.XgramMiniAppBiometryOn : R.string.XgramMiniAppBiometryOff),
      new int[] {R.id.btn_done, R.id.btn_cancel},
      new String[] {Lang.getString(granted ? R.string.XgramMiniAppBiometryTurnOff : R.string.XgramMiniAppBiometryTurnOn), Lang.getString(R.string.Cancel)},
      new int[] {granted ? OptionColor.RED : OptionColor.NORMAL, OptionColor.NORMAL},
      new int[] {R.drawable.baseline_fingerprint_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        if (id == R.id.btn_done) {
          android.content.SharedPreferences.Editor editor = biometryPrefs().edit().putBoolean("granted", !granted);
          if (granted) {
            editor.remove("token");
          }
          editor.apply();
          sendBiometryInfo();
        }
        return true;
      });
  }

  // XGram: motion sensors for mini apps (tilt and shake games, compasses)

  private final java.util.Map<String, android.hardware.SensorEventListener> sensorListeners = new java.util.HashMap<>();

  private void startSensor (String name, JSONObject data) {
    try {
      android.hardware.SensorManager manager = (android.hardware.SensorManager) context().getSystemService(Context.SENSOR_SERVICE);
      int sensorType;
      switch (name) {
        case "accelerometer": sensorType = android.hardware.Sensor.TYPE_ACCELEROMETER; break;
        case "gyroscope": sensorType = android.hardware.Sensor.TYPE_GYROSCOPE; break;
        default: sensorType = android.hardware.Sensor.TYPE_ROTATION_VECTOR; break;
      }
      android.hardware.Sensor sensor = manager != null ? manager.getDefaultSensor(sensorType) : null;
      if (sensor == null) {
        sendEvent(name + "_failed", new JSONObject().put("error", "UNSUPPORTED"));
        return;
      }
      stopSensor(name, false);
      long rate = Math.max(20, Math.min(1000, data.optLong("refresh_rate", 1000)));
      boolean absolute = data.optBoolean("need_absolute", false);
      long[] last = new long[1];
      float[] rotation = new float[9];
      float[] angles = new float[3];
      android.hardware.SensorEventListener listener = new android.hardware.SensorEventListener() {
        @Override
        public void onSensorChanged (android.hardware.SensorEvent event) {
          long now = android.os.SystemClock.uptimeMillis();
          if (now - last[0] < rate) {
            return;
          }
          last[0] = now;
          try {
            JSONObject values;
            if (sensorType == android.hardware.Sensor.TYPE_ROTATION_VECTOR) {
              android.hardware.SensorManager.getRotationMatrixFromVector(rotation, event.values);
              android.hardware.SensorManager.getOrientation(rotation, angles);
              values = new JSONObject().put("absolute", absolute)
                .put("alpha", -angles[0])
                .put("beta", -angles[1])
                .put("gamma", angles[2]);
            } else if (sensorType == android.hardware.Sensor.TYPE_ACCELEROMETER) {
              // Telegram reports acceleration with the browser's sign
              values = new JSONObject().put("x", -event.values[0]).put("y", -event.values[1]).put("z", -event.values[2]);
            } else {
              values = new JSONObject().put("x", event.values[0]).put("y", event.values[1]).put("z", event.values[2]);
            }
            sendEvent(name + "_changed", values);
          } catch (Throwable ignored) { }
        }

        @Override
        public void onAccuracyChanged (android.hardware.Sensor sensor, int accuracy) { }
      };
      manager.registerListener(listener, sensor, (int) Math.min(rate * 1000L, 200000L));
      sensorListeners.put(name, listener);
      sendEvent(name + "_started", new JSONObject());
    } catch (Throwable ignored) { }
  }

  private void stopSensor (String name, boolean notify) {
    android.hardware.SensorEventListener listener = sensorListeners.remove(name);
    if (listener != null) {
      try {
        android.hardware.SensorManager manager = (android.hardware.SensorManager) context().getSystemService(Context.SENSOR_SERVICE);
        if (manager != null) {
          manager.unregisterListener(listener);
        }
      } catch (Throwable ignored) { }
    }
    if (notify) {
      try {
        sendEvent(name + "_stopped", new JSONObject());
      } catch (Throwable ignored) { }
    }
  }

  private android.content.SharedPreferences locationPrefs () {
    return context().getSharedPreferences("xgram_miniapp_location_" + tdlib.id(), android.content.Context.MODE_PRIVATE);
  }

  private boolean locationAsked () {
    return locationPrefs().contains(Long.toString(getArgumentsStrict().botUserId));
  }

  private boolean locationAllowed () {
    return locationPrefs().getBoolean(Long.toString(getArgumentsStrict().botUserId), false);
  }

  private void requestLocation () {
    if (locationAsked()) {
      if (locationAllowed()) {
        withLocationPermission();
      } else {
        sendLocation(null);
      }
      return;
    }
    String bot = tdlib.cache().userDisplayName(getArgumentsStrict().botUserId, false, false);
    showOptions(Lang.getString(R.string.XgramMiniAppLocationAsk, bot), new int[] {R.id.btn_done, R.id.btn_cancel},
      new String[] {Lang.getString(R.string.XgramMiniAppLocationAllow), Lang.getString(R.string.XgramMiniAppLocationDeny)}, null,
      new int[] {R.drawable.baseline_location_on_24, R.drawable.baseline_cancel_24}, (itemView, id) -> {
        boolean allow = id == R.id.btn_done;
        locationPrefs().edit().putBoolean(Long.toString(getArgumentsStrict().botUserId), allow).apply();
        if (allow) {
          withLocationPermission();
        } else {
          sendLocation(null);
        }
        return true;
      });
  }

  private void withLocationPermission () {
    if (context().permissions().canAccessLocation()) {
      fetchLocation();
      return;
    }
    context().requestLocationPermission(false, true, () -> sendLocation(null), (code, permissions, grantResults, grantCount) -> {
      if (grantCount > 0) {
        fetchLocation();
      } else {
        sendLocation(null);
      }
    });
  }

  @SuppressLint("MissingPermission")
  private void fetchLocation () {
    android.location.LocationManager manager = (android.location.LocationManager) context().getSystemService(android.content.Context.LOCATION_SERVICE);
    if (manager == null) {
      sendLocation(null);
      return;
    }
    android.location.Location best = null;
    try {
      for (String provider : manager.getProviders(true)) {
        android.location.Location last = manager.getLastKnownLocation(provider);
        if (last != null && (best == null || last.getTime() > best.getTime())) {
          best = last;
        }
      }
    } catch (Throwable ignored) { }
    if (best != null && System.currentTimeMillis() - best.getTime() < 2 * 60_000L) {
      sendLocation(best);
      return;
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      String provider = manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ? android.location.LocationManager.GPS_PROVIDER : android.location.LocationManager.NETWORK_PROVIDER;
      final android.location.Location fallback = best;
      try {
        manager.getCurrentLocation(provider, null, context().getMainExecutor(), location -> sendLocation(location != null ? location : fallback));
      } catch (Throwable t) {
        sendLocation(fallback);
      }
    } else {
      sendLocation(best);
    }
  }

  private void sendLocation (@Nullable android.location.Location location) {
    try {
      JSONObject data = new JSONObject().put("available", location != null);
      if (location != null) {
        data.put("latitude", location.getLatitude()).put("longitude", location.getLongitude());
        if (location.hasAltitude()) data.put("altitude", location.getAltitude());
        if (location.hasBearing()) data.put("course", location.getBearing());
        if (location.hasSpeed()) data.put("speed", location.getSpeed());
        if (location.hasAccuracy()) data.put("horizontal_accuracy", location.getAccuracy());
      }
      sendEvent("location_requested", data);
    } catch (Throwable ignored) { }
  }

  // Theme and viewport

  private static String hex (int color) {
    return String.format("#%06x", color & 0xffffff);
  }

  private JSONObject themeParams () throws Exception {
    JSONObject theme = new JSONObject();
    theme.put("bg_color", hex(Theme.getColor(ColorId.filling)));
    theme.put("secondary_bg_color", hex(Theme.getColor(ColorId.background)));
    theme.put("header_bg_color", hex(Theme.getColor(ColorId.filling)));
    theme.put("bottom_bar_bg_color", hex(Theme.getColor(ColorId.filling)));
    theme.put("section_bg_color", hex(Theme.getColor(ColorId.filling)));
    theme.put("section_separator_color", hex(Theme.getColor(ColorId.separator)));
    theme.put("text_color", hex(Theme.getColor(ColorId.text)));
    theme.put("accent_text_color", hex(Theme.getColor(ColorId.textNeutral)));
    theme.put("section_header_text_color", hex(Theme.getColor(ColorId.textNeutral)));
    theme.put("subtitle_text_color", hex(Theme.getColor(ColorId.textLight)));
    theme.put("destructive_text_color", hex(Theme.getColor(ColorId.textNegative)));
    theme.put("hint_color", hex(Theme.getColor(ColorId.textLight)));
    theme.put("link_color", hex(Theme.getColor(ColorId.textLink)));
    theme.put("button_color", hex(Theme.getColor(ColorId.textNeutral)));
    theme.put("button_text_color", "#ffffff");
    return theme;
  }

  /** The same colors for TDLib (the page's first theme comes in its launch address). */
  public static TdApi.ThemeParameters themeParameters () {
    int filling = Theme.getColor(ColorId.filling) & 0xffffff;
    return new TdApi.ThemeParameters(
      filling,
      Theme.getColor(ColorId.background) & 0xffffff,
      filling,
      filling,
      filling,
      Theme.getColor(ColorId.separator) & 0xffffff,
      Theme.getColor(ColorId.text) & 0xffffff,
      Theme.getColor(ColorId.textNeutral) & 0xffffff,
      Theme.getColor(ColorId.textNeutral) & 0xffffff,
      Theme.getColor(ColorId.textLight) & 0xffffff,
      Theme.getColor(ColorId.textNegative) & 0xffffff,
      Theme.getColor(ColorId.textLight) & 0xffffff,
      Theme.getColor(ColorId.textLink) & 0xffffff,
      Theme.getColor(ColorId.textNeutral) & 0xffffff,
      0xffffff
    );
  }

  @Override
  public void onThemeChanged (org.thunderdog.challegram.theme.ThemeDelegate fromTheme, org.thunderdog.challegram.theme.ThemeDelegate toTheme) {
    super.onThemeChanged(fromTheme, toTheme);
    try {
      sendEvent("theme_changed", new JSONObject().put("theme_params", themeParams()));
    } catch (Throwable ignored) { }
  }

  private void sendViewport () {
    if (webView == null) {
      return;
    }
    try {
      float density = Screen.density();
      int height = (int) (webView.getHeight() / density);
      sendEvent("viewport_changed", new JSONObject().put("height", height).put("width", (int) (webView.getWidth() / density)).put("is_expanded", true).put("is_state_stable", true));
    } catch (Throwable ignored) { }
  }

  private static JSONObject insets () throws Exception {
    return new JSONObject().put("top", 0).put("bottom", 0).put("left", 0).put("right", 0);
  }

  // Buttons

  private static int parseColor (@Nullable String value, int fallback) {
    if (TextUtils.isEmpty(value)) {
      return fallback;
    }
    try {
      return Color.parseColor(value);
    } catch (Throwable t) {
      return fallback;
    }
  }

  private void setupButton (TextView button, JSONObject data, boolean main) {
    boolean visible = data.optBoolean("is_visible") && !TextUtils.isEmpty(data.optString("text"));
    button.setVisibility(visible ? View.VISIBLE : View.GONE);
    if (visible) {
      boolean active = data.optBoolean("is_active", true);
      boolean progress = data.optBoolean("is_progress_visible");
      int fallbackBackground = main ? Theme.getColor(ColorId.textNeutral) : Theme.getColor(ColorId.background);
      int fallbackText = main ? Color.WHITE : Theme.getColor(ColorId.textNeutral);
      int background = parseColor(data.optString("color", null), fallbackBackground);
      int text = parseColor(data.optString("text_color", null), fallbackText);
      GradientDrawable shape = new GradientDrawable();
      shape.setCornerRadius(Screen.dp(26f));
      shape.setColor(background);
      button.setBackground(shape);
      button.setTextColor(text);
      button.setText(progress ? "…" : data.optString("text"));
      button.setEnabled(active && !progress);
      button.setAlpha(active ? 1f : .6f);
    }
    bottomBar.setVisibility(mainButton.getVisibility() == View.VISIBLE || secondaryButton.getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);
  }

  // Popups

  private void showPopup (JSONObject data) {
    String title = data.optString("title");
    String message = data.optString("message");
    JSONArray buttons = data.optJSONArray("buttons");
    int count = buttons != null ? Math.min(3, buttons.length()) : 0;
    if (count == 0) {
      count = 1;
    }
    final int[] ids = new int[count];
    final String[] titles = new String[count];
    final String[] buttonIds = new String[count];
    final int[] colors = new int[count];
    final int[] popupIds = {R.id.btn_xgramMiniPopup0, R.id.btn_xgramMiniPopup1, R.id.btn_xgramMiniPopup2};
    for (int i = 0; i < count; i++) {
      JSONObject button = buttons != null ? buttons.optJSONObject(i) : null;
      String buttonType = button != null ? button.optString("type", "default") : "ok";
      String text = button != null ? button.optString("text") : "";
      switch (buttonType) {
        case "ok": text = Lang.getString(R.string.OK); break;
        case "close": text = Lang.getString(R.string.XgramMiniAppClose); break;
        case "cancel": text = Lang.getString(R.string.Cancel); break;
      }
      ids[i] = popupIds[i];
      titles[i] = text;
      buttonIds[i] = button != null ? button.optString("id") : "";
      colors[i] = "destructive".equals(buttonType) ? OptionColor.RED : OptionColor.NORMAL;
    }
    CharSequence info = TextUtils.isEmpty(title) ? message : title + "\n\n" + message;
    final boolean[] answered = {false};
    org.thunderdog.challegram.widget.PopupLayout popup = showOptions(info, ids, titles, colors, null, (view, id) -> {
      for (int i = 0; i < ids.length; i++) {
        if (ids[i] == id) {
          answered[0] = true;
          try {
            sendEvent("popup_closed", new JSONObject().put("button_id", buttonIds[i]));
          } catch (Throwable ignored) { }
        }
      }
      return true;
    });
    if (popup != null) {
      popup.setDismissListener(p -> {
        if (!answered[0]) {
          answered[0] = true;
          sendEvent("popup_closed", new JSONObject());
        }
      });
    }
  }

  // The bot

  private void sendData (String data) {
    Args args = getArgumentsStrict();
    if (dataSent || args.keyboardButtonText == null || TextUtils.isEmpty(data)) {
      return;
    }
    dataSent = true;
    tdlib.send(new TdApi.SendWebAppData(args.botUserId, args.keyboardButtonText, data), (ok, error) -> UI.post(() -> {
      if (error != null) {
        UI.showError(error);
      }
      close();
    }));
  }

  private void requestWriteAccess () {
    long botUserId = getArgumentsStrict().botUserId;
    tdlib.send(new TdApi.CanBotSendMessages(botUserId), (ok, error) -> UI.post(() -> {
      if (isDestroyed()) {
        return;
      }
      if (error == null) {
        answerWriteAccess(true);
        return;
      }
      final boolean[] answered = {false};
      org.thunderdog.challegram.widget.PopupLayout popup = showConfirm(Lang.getString(R.string.XgramMiniAppWriteAccess, tdlib.cache().userDisplayName(botUserId, false, false)), Lang.getString(R.string.XgramMiniAppAllow), () -> {
        answered[0] = true;
        tdlib.send(new TdApi.AllowBotToSendMessages(botUserId), (allowed, allowError) -> UI.post(() -> answerWriteAccess(allowError == null)));
      });
      if (popup != null) {
        popup.setDismissListener(p -> UI.post(() -> {
          if (!answered[0]) {
            answered[0] = true;
            answerWriteAccess(false);
          }
        }, 50));
      }
    }));
  }

  private void answerWriteAccess (boolean allowed) {
    try {
      sendEvent("write_access_requested", new JSONObject().put("status", allowed ? "allowed" : "cancelled"));
    } catch (Throwable ignored) { }
  }

  private void invokeCustomMethod (JSONObject data) {
    final String reqId = data.optString("req_id");
    String method = data.optString("method");
    Object params = data.opt("params");
    String parameters = params != null ? params.toString() : "{}";
    tdlib.send(new TdApi.SendWebAppCustomRequest(getArgumentsStrict().botUserId, method, parameters), (result, error) -> UI.post(() -> {
      try {
        JSONObject answer = new JSONObject().put("req_id", reqId);
        if (result != null) {
          Object value;
          try {
            value = new org.json.JSONTokener(result.result).nextValue();
          } catch (Throwable t) {
            value = result.result;
          }
          answer.put("result", value);
        } else {
          answer.put("error", error != null ? error.message : "UNKNOWN_ERROR");
        }
        sendEvent("custom_method_invoked", answer);
      } catch (Throwable ignored) { }
    }));
  }
}
