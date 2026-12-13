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

import android.content.Context
import tgx.bridge.DeviceTokenRetriever
import tgx.bridge.TokenRetrieverListener

/** Telegram X's token step for UnifiedPush: the push address comes from the distributor app (see XgramUnifiedPush). */
class XgramUnifiedPushRetriever : DeviceTokenRetriever("unifiedpush") {
  override val configuration: String
    get() = XgramUnifiedPush.describe()

  override fun isAvailable(context: Context): Boolean =
    XgramUnifiedPush.hasDistributor(context)

  override fun performInitialization(context: Context): Boolean = true

  override fun fetchDeviceToken(context: Context, listener: TokenRetrieverListener) {
    XgramUnifiedPush.register(context, listener)
  }
}
