package org.thunderdog.challegram.unsorted

import tgx.bridge.DeviceTokenRetriever
import tgx.bridge.PushManagerBridge

object DeviceTokenRetrieverInstance {
  private var deviceTokenRetriever: DeviceTokenRetriever? = null

  @JvmStatic
  @Synchronized
  @Suppress("USELESS_ELVIS")
  fun initialize(): Boolean {
    return deviceTokenRetriever.let {
      if (it != null) {
        it
      } else {
        val retriever = PushManagerBridge.onCreateNewTokenRetriever(AppContext.get())
          ?: return false
        deviceTokenRetriever = retriever
        retriever
      }
    }.initialize(AppContext.get())
  }

  // XGram: forget the token step so the next fetch picks it again (UnifiedPush switched on or off)
  @JvmStatic
  @Synchronized
  fun reset() {
    deviceTokenRetriever = null
  }

  @JvmStatic
  fun get(): DeviceTokenRetriever {
    if (deviceTokenRetriever == null) {
      initialize()
    }
    return deviceTokenRetriever!!
  }
}