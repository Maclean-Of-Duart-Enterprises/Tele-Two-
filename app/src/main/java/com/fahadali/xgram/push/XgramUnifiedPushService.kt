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
package com.fahadali.xgram.push

import com.fahadali.xgram.XgramSettings
import org.drinkless.tdlib.TdApi
import org.json.JSONObject
import org.thunderdog.challegram.TDLib
import org.thunderdog.challegram.service.PushProcessor
import org.thunderdog.challegram.unsorted.AppContext
import org.thunderdog.challegram.unsorted.Settings
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage
import tgx.bridge.PushManagerBridge

/**
 * Where the UnifiedPush app (ntfy and others) delivers: the address Telegram should push to, and the pushes themselves,
 * which go through the same processing as Firebase's.
 */
class XgramUnifiedPushService : PushService() {
  override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
    AppContext.init(applicationContext)
    val url = endpoint.url
    TDLib.Tag.notifications("UnifiedPush: new endpoint")
    XgramSettings.instance().setUnifiedPushEndpoint(url)
    val token = TdApi.DeviceTokenSimplePush(url)
    XgramUnifiedPush.onEndpoint(token)
    if (XgramUnifiedPush.isInUse()) {
      PushManagerBridge.onNewToken(this, token)
    }
  }

  override fun onMessage(message: PushMessage, instance: String) {
    AppContext.init(applicationContext)
    val body = String(message.content, Charsets.UTF_8).trim()
    // Telegram posts the payload Firebase would carry; a bare value is the encrypted "p" field
    val payload = if (body.startsWith("{")) body else JSONObject().put("p", body).toString()
    val sentTime = System.currentTimeMillis()
    val pushId = Settings.instance().newPushId()
    val context = applicationContext
    Thread({
      try {
        PushProcessor(context).processPush(pushId, payload, sentTime, 0)
      } catch (t: Throwable) {
        PushManagerBridge.error("UnifiedPush: processing failed", t)
      }
    }, "XgramUnifiedPush").start()
  }

  override fun onRegistrationFailed(reason: FailedReason, instance: String) {
    AppContext.init(applicationContext)
    TDLib.Tag.notifications("UnifiedPush: registration failed: %s", reason.name)
    XgramUnifiedPush.onFailed("UNIFIEDPUSH_" + reason.name)
  }

  override fun onUnregistered(instance: String) {
    AppContext.init(applicationContext)
    TDLib.Tag.notifications("UnifiedPush: unregistered by the distributor")
    XgramSettings.instance().setUnifiedPushEndpoint(null)
    XgramUnifiedPush.onFailed("UNIFIEDPUSH_UNREGISTERED")
  }
}
