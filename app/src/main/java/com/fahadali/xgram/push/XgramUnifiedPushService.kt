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
import org.drinkless.tdlib.Client
import org.json.JSONObject
import org.thunderdog.challegram.Log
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
    val payload = payloadOf(message.content, message.decrypted)
    val sentTime = System.currentTimeMillis()
    val pushId = Settings.instance().newPushId()
    val context = applicationContext
    Thread({
      try {
        if (payload == null) {
          PushProcessor(context).processSyncPush(pushId, sentTime)
        } else {
          PushProcessor(context).processPush(pushId, payload, sentTime, 0)
        }
      } catch (t: Throwable) {
        PushManagerBridge.error("UnifiedPush: processing failed", t)
      }
    }, "XgramUnifiedPush").start()
  }

  /**
   * What TDLib reads (Firebase's JSON with the encrypted "p" field), or null for a push with nothing to read. Telegram's
   * simple push is a bare "version=..." ping (18 bytes on the owner's phone): the app then syncs, as after a push it
   * couldn't read. A body that does look like a payload is tried in each likely shape.
   */
  private fun payloadOf(content: ByteArray, decrypted: Boolean): String? {
    val text = String(content, Charsets.UTF_8).trim()
    val candidates = ArrayList<Pair<String, String>>()
    if (text.startsWith("{")) {
      candidates.add("json" to text)
      try {
        val json = JSONObject(text)
        val p = json.optString("p", "")
        if (p.isNotEmpty()) {
          candidates.add("json-urlsafe" to JSONObject(text).put("p", toUrlSafe(p)).toString())
        }
      } catch (_: Throwable) { }
    }
    if (text.isNotEmpty()) {
      candidates.add("text" to JSONObject().put("p", text).toString())
      candidates.add("text-urlsafe" to JSONObject().put("p", toUrlSafe(text)).toString())
    }
    // A bare "version=..." (or other short) ping has nothing to read: sync instead
    if (!text.startsWith("{") && content.size < 64) {
      TDLib.Tag.notifications("UnifiedPush: ping of %d bytes, syncing", content.size)
      return null
    }
    for ((form, payload) in candidates) {
      try {
        Client.execute(TdApi.GetPushReceiverId(payload))
        TDLib.Tag.notifications("UnifiedPush: push of %d bytes read as %s", content.size, form)
        return payload
      } catch (_: Throwable) { }
    }
    Log.w(Log.TAG_FCM, "UnifiedPush: push of %d bytes not readable (starts with %s, decrypted: %s), syncing", content.size, describeStart(text), decrypted)
    return null
  }

  private fun toUrlSafe(value: String): String =
    value.replace('+', '-').replace('/', '_').trimEnd('=').filterNot { it.isWhitespace() }

  /** The kind of characters it starts with, not the content. */
  private fun describeStart(text: String): String {
    if (text.isEmpty()) return "nothing"
    val c = text[0]
    return when {
      c == '{' -> "{"
      c.isLetterOrDigit() || c == '-' || c == '_' || c == '+' || c == '/' -> "base64-like"
      else -> "binary"
    }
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
