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
  private companion object {
    val BASE64URL = Regex("^[A-Za-z0-9_\\-=]+$")
  }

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
    val payload = payloadOf(message.content)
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

  /**
   * What TDLib reads: Firebase's JSON with the encrypted "p" field. Telegram's simple push posts either that JSON,
   * the "p" value as text (base64url) or the encrypted bytes themselves (base64url-encoded here).
   */
  private fun payloadOf(content: ByteArray): String {
    val text = String(content, Charsets.UTF_8).trim()
    val form: String
    val payload = if (text.startsWith("{")) {
      form = "json"
      text
    } else if (text.isNotEmpty() && BASE64URL.matches(text)) {
      form = "text"
      JSONObject().put("p", text).toString()
    } else {
      form = "bytes"
      JSONObject().put("p", android.util.Base64.encodeToString(content, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)).toString()
    }
    TDLib.Tag.notifications("UnifiedPush: push of %d bytes (%s)", content.size, form)
    return payload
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
