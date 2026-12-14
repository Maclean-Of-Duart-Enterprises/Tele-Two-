/*
 * This file is a part of Telegram X
 * Copyright © 2014 (tgx-android@pm.me)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package org.thunderdog.challegram.util;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentSender;

import androidx.annotation.IntDef;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fahadali.xgram.update.XgramUpdates;
import com.google.android.play.core.appupdate.AppUpdateInfo;
import com.google.android.play.core.appupdate.AppUpdateManager;
import com.google.android.play.core.appupdate.AppUpdateManagerFactory;
import com.google.android.play.core.install.InstallState;
import com.google.android.play.core.install.InstallStateUpdatedListener;
import com.google.android.play.core.install.model.ActivityResult;
import com.google.android.play.core.install.model.AppUpdateType;
import com.google.android.play.core.install.model.InstallErrorCode;
import com.google.android.play.core.install.model.InstallStatus;
import com.google.android.play.core.install.model.UpdateAvailability;

import org.drinkless.tdlib.TdApi;
import org.thunderdog.challegram.BaseActivity;
import org.thunderdog.challegram.BuildConfig;
import org.thunderdog.challegram.Log;
import org.thunderdog.challegram.data.TD;
import org.thunderdog.challegram.navigation.ViewController;
import org.thunderdog.challegram.telegram.AuthorizationListener;
import org.thunderdog.challegram.telegram.ConnectionListener;
import org.thunderdog.challegram.telegram.FileUpdateListener;
import org.thunderdog.challegram.telegram.Tdlib;
import org.thunderdog.challegram.telegram.TdlibContext;
import org.thunderdog.challegram.tool.Intents;
import org.thunderdog.challegram.tool.UI;
import org.thunderdog.challegram.unsorted.AppContext;
import org.thunderdog.challegram.unsorted.Settings;

import java.io.File;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

import me.vkryl.android.AppInstallationUtil;
import me.vkryl.core.StringUtils;
import me.vkryl.core.lambda.RunnableBool;
import me.vkryl.core.reference.ReferenceList;
import tgx.td.Td;

public class AppUpdater implements
  InstallStateUpdatedListener,
  FileUpdateListener,
  ConnectionListener,
  AuthorizationListener {
  public interface Listener {
    void onAppUpdateStateChanged (@State int state, @State int oldState, boolean isApk);
    default void onAppUpdateDownloadProgress (long bytesDownloaded, long totalBytesToDownload) { }
  }

  @Retention(RetentionPolicy.SOURCE)
  @IntDef({
    State.NONE,
    State.CHECKING,
    State.AVAILABLE,
    State.DOWNLOADING,
    State.READY_TO_INSTALL,
    State.INSTALLING
  })
  public @interface State {
    int NONE = 0; // No info whether there's an update
    int CHECKING = 1; // Checking whether there's any update
    int AVAILABLE = 2; // Available, but doing nothing
    int DOWNLOADING = 3; // Downloading an update
    int READY_TO_INSTALL = 4; // Update is downloaded and is ready to be installed
    int INSTALLING = 5;
  }

  @Retention(RetentionPolicy.SOURCE)
  @IntDef({
    FlowType.NONE,
    FlowType.TELEGRAM_CHANNEL,
    FlowType.GOOGLE_PLAY
  })
  public @interface FlowType {
    int
      NONE = 0,
      TELEGRAM_CHANNEL = 1,
      GOOGLE_PLAY = 2;
  }

  private final BaseActivity context;
  private final ReferenceList<Listener> listeners;

  private final AppUpdateManager googlePlayUpdateManager;
  private AppUpdateInfo googlePlayUpdateInfo;
  private boolean googlePlayFlowError;

  private boolean updateOffered;

  private long bytesDownloaded, totalBytesToDownload;
  @Nullable
  private String displayVersion, commit;
  @FlowType
  private int flowType;

  private boolean forceTelegramChannelFlow;
  private Tdlib telegramChannelTdlib;
  private Tdlib.UpdateFileInfo telegramChannelFile;
  private XgramUpdates.Found xgramUpdate; // XGram: the post telegramChannelFile comes from

  @State
  private int state = State.NONE;

  public AppUpdater (BaseActivity context) {
    this.context = context;
    this.listeners = new ReferenceList<>();
    AppUpdateManager appUpdateManager = null;
    // XGram: not on Google Play. Without a manager preferTelegramChannelFlow() always picks XGram's Telegram source.
    if (false && AppInstallationUtil.allowInAppGooglePlayUpdates(context)) {
      try {
        appUpdateManager = AppUpdateManagerFactory.create(context);
      } catch (Throwable t) {
        Log.e("Unable to initialize Google Play update manager", t);
      }
    }
    this.googlePlayUpdateManager = appUpdateManager;
  }

  @State
  public int state () {
    return state;
  }

  @FlowType
  public int flowType () {
    return flowType;
  }

  public long totalBytesToDownload () {
    return totalBytesToDownload;
  }

  @Nullable
  public String displayVersion () {
    return displayVersion;
  }

  @Nullable
  public String commit () {
    return commit;
  }

  public long bytesDownloaded () {
    return bytesDownloaded;
  }

  public void addListener (Listener listener) {
    listeners.add(listener);
  }

  public void removeListener (Listener listener) {
    listeners.remove(listener);
  }

  // XGram: Settings → XGram → Updates

  /** "Check for updates": a check now, whatever the 6-hour limit. */
  public void checkForUpdatesNow () {
    XgramUpdates.requestCheck();
    checkForUpdates();
  }

  /** The update channel changed: forget an update found in the old one, unless it is downloading or downloaded. */
  public void resetXgramUpdate () {
    if (state != State.AVAILABLE) {
      return;
    }
    if (telegramChannelTdlib != null) {
      telegramChannelTdlib.listeners().unsubscribeFromConnectivityUpdates(this);
      if (telegramChannelFile != null) {
        telegramChannelTdlib.listeners().removeFileListener(telegramChannelFile.document.document.id, this);
      }
    }
    xgramUpdate = null;
    updateOffered = false;
    setState(State.NONE);
  }

  @Nullable
  public XgramUpdates.Found xgramUpdate () {
    return xgramUpdate;
  }

  public void checkForUpdates () {
    // XGram: XGram's own posts on Telegram (Settings → XGram → Updates), never Telegram X's. A new check runs on app
    // start and then at most every 6 hours, never when updates are Off (XgramUpdates.isCheckDue).
    if (state == State.NONE && !XgramUpdates.isCheckDue()) {
      return;
    }
    if (state == State.NONE) {
      if (preferTelegramChannelFlow()) {
        checkForTelegramChannelUpdates();
      } else {
        checkForGooglePlayUpdates();
      }
    } else if (state == State.AVAILABLE) {
      offerUpdate();
    }
  }

  private boolean preferTelegramChannelFlow () {
    // TODO: add server config to force
    if (googlePlayUpdateManager == null ||
      forceTelegramChannelFlow) return true;
    if (!googlePlayFlowError) return false;
    return AppInstallationUtil.isAppSideLoaded(AppContext.get());
  }

  public static AppInstallationUtil.PublicMarketUrls publicMarketUrls () {
    return new AppInstallationUtil.PublicMarketUrls(
      BuildConfig.DOWNLOAD_URL,
      BuildConfig.GOOGLE_PLAY_URL,
      BuildConfig.GALAXY_STORE_URL,
      BuildConfig.HUAWEI_APPGALLERY_URL,
      BuildConfig.AMAZON_APPSTORE_URL
    );
  }

  public static AppInstallationUtil.DownloadUrl getDownloadUrl (@Nullable String serverSuggestedDownloadUrl) {
    @AppInstallationUtil.InstallerId int installerId = AppInstallationUtil.getInstallerId(AppContext.get());
    AppInstallationUtil.PublicMarketUrls publicMarketUrls = publicMarketUrls();
    return publicMarketUrls.toDownloadUrl(installerId, serverSuggestedDownloadUrl);
  }

  private void setState (@State int state) {
    if (this.state != state) {
      final int oldState = this.state;
      this.state = state;
      for (Listener listener : listeners) {
        listener.onAppUpdateStateChanged(state, oldState, flowType == FlowType.TELEGRAM_CHANNEL);
      }
    }
  }

  private void checkForGooglePlayUpdates () {
    if (googlePlayUpdateManager == null)
      return;
    setState(State.CHECKING);
    googlePlayUpdateManager.getAppUpdateInfo().addOnSuccessListener(updateInfo -> {
      this.googlePlayUpdateInfo = updateInfo;
      int installStatus = updateInfo.installStatus();
      if (installStatus == InstallStatus.DOWNLOADED) {
        onUpdateAvailable(FlowType.GOOGLE_PLAY, updateInfo.bytesDownloaded(), updateInfo.totalBytesToDownload(), "#" + (updateInfo.availableVersionCode() / 1000), null, true);
      } else if (installStatus == InstallStatus.FAILED) {
        onGooglePlayFlowError();
      } else {
        int updateAvailability = updateInfo.updateAvailability();
        switch (updateAvailability) {
          case UpdateAvailability.UPDATE_AVAILABLE: {
            onUpdateAvailable(FlowType.GOOGLE_PLAY, updateInfo.bytesDownloaded(), updateInfo.totalBytesToDownload(), "#" + (updateInfo.availableVersionCode() / 1000), null, false);
            break;
          }
          case UpdateAvailability.UNKNOWN: {
            onGooglePlayFlowError();
            break;
          }
          case UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS:
          case UpdateAvailability.UPDATE_NOT_AVAILABLE: {
            if (AppInstallationUtil.isAppSideLoaded(AppContext.get())) {
              onGooglePlayFlowError();
            } else {
              onUpdateUnavailable();
            }
            break;
          }
        }
      }
    }).addOnFailureListener(e -> {
      Log.i("Unable to check for app updates", e);
      onGooglePlayFlowError();
    });
  }

  private void onGooglePlayFlowError () {
    if (!this.googlePlayFlowError) {
      this.googlePlayFlowError = true;
      if (preferTelegramChannelFlow()) {
        checkForTelegramChannelUpdates();
      } else {
        onUpdateUnavailable();
      }
    }
  }

  private boolean offerGooglePlayUpdate () {
    int updateType;
    if (context.hasTdlib()) {
      Tdlib tdlib = context.currentTdlib();
      updateType = tdlib.context().inRecoveryMode() || !tdlib.context().hasActiveAccounts() ? AppUpdateType.IMMEDIATE : AppUpdateType.FLEXIBLE;
    } else {
      updateType = AppUpdateType.IMMEDIATE;
    }
    if (googlePlayUpdateInfo.isUpdateTypeAllowed(updateType)) {
      try {
        googlePlayUpdateManager.startUpdateFlowForResult(googlePlayUpdateInfo, updateType, context, Intents.ACTIVITY_RESULT_GOOGLE_PLAY_UPDATE);
        return true;
      } catch (IntentSender.SendIntentException e) {
        Log.e("Unable to offer an update", e);
      }
    }
    return false;
  }

  public void onGooglePlayFlowActivityResult (int resultCode, Intent data) {
    switch (resultCode) {
      case BaseActivity.RESULT_OK: {
        try {
          googlePlayUpdateManager.registerListener(this);
        } catch (Throwable t) {
          Log.e("Unable to register listener", t);
        }
        break;
      }
      case Activity.RESULT_CANCELED:
      case ActivityResult.RESULT_IN_APP_UPDATE_FAILED: {
        onGooglePlayFlowError();
        break;
      }
    }
  }

  @Override
  public void onStateUpdate (@NonNull InstallState state) {
    final int installStatus = state.installStatus();
    if (installStatus == InstallStatus.FAILED) {
      final int errorCode = state.installErrorCode();
      Log.i("Google Play update failed, code: %d", errorCode);
      if (errorCode == InstallErrorCode.ERROR_PLAY_STORE_NOT_FOUND ||
        errorCode == InstallErrorCode.ERROR_APP_NOT_OWNED) {
        forceTelegramChannelFlow = true;
      }
      onGooglePlayFlowError();
    } else if (installStatus == InstallStatus.DOWNLOADING) {
      onUpdateDownloading();
      onUpdateDownloadProgress(state.bytesDownloaded(), state.totalBytesToDownload());
    } else if (installStatus == InstallStatus.DOWNLOADED) {
      googlePlayUpdateManager.unregisterListener(this);
      onUpdateAvailable(FlowType.GOOGLE_PLAY, state.bytesDownloaded(), state.totalBytesToDownload(), displayVersion, commit, true);
    }
  }

  private void checkForTelegramChannelUpdates () {
    setState(State.CHECKING);
    Tdlib tdlib = context.hasTdlib() ? context.currentTdlib() : null;
    // XGram: XGram's posts (XgramUpdates) instead of Telegram X's channel. On app start TDLib may still be starting,
    // so XgramUpdates waits for it and finds nothing when logged out.
    if (tdlib == null || tdlib.context().inRecoveryMode()) {
      onUpdateUnavailable();
      return;
    }
    XgramUpdates.find(tdlib, found -> {
      final Tdlib.UpdateFileInfo updateFile = found != null ? found.file : null;
      RunnableBool act = updateFileLoadedAndExists -> tdlib.ui().post(() -> {
        if (updateFile != null) {
          this.xgramUpdate = found; // XGram
          this.telegramChannelTdlib = tdlib;
          this.telegramChannelFile = updateFile;
          TdApi.File file = updateFile.document.document;
          tdlib.listeners().addFileListener(file.id, this);
          tdlib.listeners().addAuthorizationChangeListener(this);
          onUpdateAvailable(FlowType.TELEGRAM_CHANNEL,
            file.local.downloadedSize,
            file.expectedSize,
            updateFile.version,
            updateFile.commit,
            updateFileLoadedAndExists
          );
        } else {
          onUpdateUnavailable();
        }
      });
      if (updateFile != null) {
        tdlib.files().isFileLoadedAndExists(updateFile.document.document, act);
      } else {
        act.runWithBool(false);
      }
    });
  }

  private boolean offerTelegramChannelUpdate () {
    switch (Settings.instance().getAutoUpdateMode()) {
      case Settings.AUTO_UPDATE_MODE_PROMPT: {
        ViewController<?> c = context.navigation().getCurrentStackItem();
        if (c != null && c.isFocused()) {
          // XGram: XGram's "Software update" screen in both designs: the notes, the download, the SHA-256 check and the
          // install in one card. Later only closes it, so the update is offered once, as before.
          return com.fahadali.xgram.update.XgramUpdateScreen.show(c);
        }
        break;
      }
      case Settings.AUTO_UPDATE_MODE_ALWAYS: {
        downloadUpdate();
        break;
      }
      case Settings.AUTO_UPDATE_MODE_WIFI_ONLY: {
        if (telegramChannelTdlib.networkType() instanceof TdApi.NetworkTypeWiFi) {
          downloadUpdate();
        } else {
          telegramChannelTdlib.listeners().subscribeToConnectivityUpdates(this);
          return true;
        }
        break;
      }
      case Settings.AUTO_UPDATE_MODE_NEVER: {
        break;
      }
    }
    return false;
  }

  @Override
  public void onConnectionTypeChanged (TdApi.NetworkType type) {
    if (type instanceof TdApi.NetworkTypeWiFi) {
      telegramChannelTdlib.listeners().unsubscribeFromConnectivityUpdates(this);
      downloadUpdate(); // XGram: checkForUpdates() would skip it, the update counts as offered already
    }
  }

  @Override
  public void onAuthorizationStateChanged (TdApi.AuthorizationState authorizationState) {
    if (authorizationState.getConstructor() != TdApi.AuthorizationStateClosed.CONSTRUCTOR) {
      return;
    }
    final Tdlib tdlib = telegramChannelTdlib;
    tdlib.ui().post(() -> {
      if (telegramChannelTdlib != tdlib || telegramChannelFile == null) {
        return;
      }
      // Ids of files are valid only until TDLib closes
      tdlib.listeners().removeAuthorizationChangeListener(this);
      tdlib.listeners().removeFileListener(telegramChannelFile.document.document.id, this);
      if (state != State.READY_TO_INSTALL) {
        telegramChannelFile = null;
        onUpdateUnavailable();
      }
    });
  }

  @Override
  public void onUpdateFile (TdApi.UpdateFile updateFile) {
    telegramChannelTdlib.ui().post(() -> {
      if (telegramChannelFile == null) {
        return;
      }
      TdApi.File currentFile = telegramChannelFile.document.document;
      String uniqueId = updateFile.file.remote.uniqueId;
      if (updateFile.file.id == currentFile.id &&
        StringUtils.equalsOrBothEmpty(uniqueId, currentFile.remote.uniqueId)) {
        Td.copyTo(updateFile.file, currentFile);
        if (TD.isFileLoadedAndExists(updateFile.file)) {
          onUpdateAvailable(FlowType.TELEGRAM_CHANNEL, updateFile.file.local.downloadedSize, updateFile.file.expectedSize, telegramChannelFile.version, telegramChannelFile.commit, true);
        } else if (TD.isFileLoading(updateFile.file)) {
          onUpdateDownloading();
          onUpdateDownloadProgress(updateFile.file.local.downloadedSize, updateFile.file.expectedSize);
        } else {
          onUpdateDownloadCanceled();
        }
      } else {
        telegramChannelTdlib.listeners().removeFileListener(updateFile.file.id, this);
      }
    });
  }

  private void onUpdateAvailable (@FlowType int flowType, long bytesDownloaded, long totalBytesToDownload, @Nullable String displayVersion, @Nullable String commit, boolean readyToInstall) {
    this.flowType = flowType;
    this.bytesDownloaded = bytesDownloaded;
    this.totalBytesToDownload = totalBytesToDownload;
    this.displayVersion = displayVersion;
    this.commit = commit;
    if (readyToInstall) {
      setState(State.READY_TO_INSTALL);
    } else {
      setState(State.AVAILABLE);
      offerUpdate();
    }
  }

  public void offerUpdate () {
    if (!updateOffered) {
      switch (flowType) {
        case FlowType.NONE:
          // Do nothing.
          break;
        case FlowType.GOOGLE_PLAY: {
          updateOffered = offerGooglePlayUpdate();
          break;
        }
        case FlowType.TELEGRAM_CHANNEL: {
          updateOffered = offerTelegramChannelUpdate();
          break;
        }
      }
    }
  }

  public void downloadUpdate () {
    if (state != State.AVAILABLE) {
      return;
    }
    switch (flowType) {
      case FlowType.NONE:
        // Do nothing.
        break;
      case FlowType.GOOGLE_PLAY: {
        updateOffered = offerGooglePlayUpdate();
        break;
      }
      case FlowType.TELEGRAM_CHANNEL: {
        // TODO add tdlib reference & show progress
        telegramChannelTdlib.files().downloadFile(telegramChannelFile.document.document);
        break;
      }
    }
  }

  /**
   * XGram: stops the download (the update screen's Cancel), also one asked for that hasn't started yet. TDLib's file
   * update then offers the update again (AVAILABLE); what was downloaded stays, so a new download goes on from there.
   */
  public void cancelDownload () {
    if ((state != State.DOWNLOADING && state != State.AVAILABLE) || flowType != FlowType.TELEGRAM_CHANNEL || telegramChannelTdlib == null || telegramChannelFile == null) {
      return;
    }
    final int fileId = telegramChannelFile.document.document.id;
    if (!telegramChannelTdlib.files().cancelDownloadOrUploadFile(telegramChannelFile.document.document, false, true)) {
      telegramChannelTdlib.send(new TdApi.CancelDownloadFile(fileId, false), (ok, error) -> { });
    }
  }

  private void onUpdateDownloadProgress (long bytesDownloaded, long totalBytesToDownload) {
    this.bytesDownloaded = bytesDownloaded;
    this.totalBytesToDownload = totalBytesToDownload;
    for (Listener listener : listeners) {
      listener.onAppUpdateDownloadProgress(bytesDownloaded, totalBytesToDownload);
    }
  }

  public void installUpdate () {
    installUpdate(null);
  }

  /**
   * XGram: {@link #installUpdate()} for XGram's update screen: {@code onChecked} gets true once the file passed its
   * SHA-256 check and the installer opened, false when it failed (the file is deleted, so the update is offered again);
   * the screen shows that itself, no snackbar. Nothing happens, and {@code onChecked} isn't called, unless the update
   * is ready to install.
   */
  public void installUpdate (@Nullable RunnableBool onChecked) {
    if (state != State.READY_TO_INSTALL) {
      return;
    }
    switch (flowType) {
      case FlowType.NONE:
        // Do nothing.
        break;
      case FlowType.TELEGRAM_CHANNEL: {
        // TODO guide on how to allow installing APKs
        // XGram: the installer opens only when the file's SHA-256 matches the post's "SHA-256:" line.
        final Tdlib.UpdateFileInfo updateFile = telegramChannelFile;
        final Tdlib updateTdlib = telegramChannelTdlib;
        XgramUpdates.verifyThenInstall(telegramChannelTdlib, xgramUpdate, () -> {
            final File apk = new File(updateFile.document.document.local.path);
            final Runnable systemInstaller = () ->
              UI.openFile(new TdlibContext(context, updateTdlib), updateFile.document.fileName, apk, updateFile.document.mimeType, 0);
            // XGram: Android 14+ installs it through a session that keeps full-screen calls allowed (an update reset
            // them); the system installer as before when that can't be done
            if (!com.fahadali.xgram.update.XgramSelfInstaller.install(context, apk, systemInstaller)) {
              systemInstaller.run();
            } else {
              // The system shows no "App installed / Open" after a session: said now, so XGram closing isn't a crash
              com.fahadali.xgram.appearance.XgramR6B3Shell.snackbar(org.thunderdog.challegram.core.Lang.getString(org.thunderdog.challegram.R.string.XgramUpdSelfCloses), true);
            }
          },
          this::downloadUpdate, // XGram M3E r6: "Download again" on the snackbar of a bad file
          onChecked
        );
        break;
      }
      case FlowType.GOOGLE_PLAY: {
        googlePlayUpdateManager.completeUpdate();
        setState(State.INSTALLING);
        if (onChecked != null) {
          onChecked.runWithBool(true);
        }
        break;
      }
    }
  }

  private void onUpdateDownloading () {
    if (state != State.AVAILABLE)
      return;
    setState(State.DOWNLOADING);
  }

  private void onUpdateDownloadCanceled () {
    if (state != State.DOWNLOADING && state != State.READY_TO_INSTALL)
      return;
    setState(State.AVAILABLE);
  }

  private void onUpdateUnavailable () {
    setState(State.NONE);
  }
}
