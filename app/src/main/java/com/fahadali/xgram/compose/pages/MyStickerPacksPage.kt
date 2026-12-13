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
package com.fahadali.xgram.compose.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.fahadali.xgram.chats.XgramStickerPacks
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.navigation.ViewController
import org.thunderdog.challegram.tool.UI

/** My sticker packs: the packs you made (open, add photos, copy the link) and Create a new pack. */
@Composable
fun MyStickerPacksPage() {
  val host = LocalXgramHost.current
  val tdlib = host.tdlib
  var sets by remember { mutableStateOf<Array<TdApi.StickerSetInfo>?>(null) }
  var reload by remember { mutableIntStateOf(0) }
  LaunchedEffect(reload, host.version) {
    tdlib.send(TdApi.GetOwnedStickerSets(0, 100)) { result, _ ->
      UI.post { sets = result?.sets ?: emptyArray() }
    }
  }
  val changed = Runnable { reload++ }

  SettingsPage(title = str(R.string.XgramStickerPacksMine)) {
    group("create") {
      action(R.id.btn_xgramStickerPackCreate, s(R.string.XgramStickerPackNew), s(R.string.XgramStickerPackNewSub), icon = R.drawable.baseline_add_24) {
        XgramStickerPacks.create(host.controller, changed)
      }
    }
    val list = sets
    when {
      list == null -> loading()
      list.isEmpty() -> description(R.string.XgramStickerPacksNone)
      else -> {
        header(R.string.XgramStickerPacksMine)
        group("packs") {
          list.forEach { set ->
            value(R.id.btn_xgramStickerPackOpen, set.title, s(R.string.XgramStickerPackCount, set.size), key = set.id.toString()) {
              host.controller.showOptions(
                set.title,
                intArrayOf(R.id.btn_xgramStickerPackOpen, R.id.btn_xgramStickerPackAdd, R.id.btn_xgramStickerPackLink),
                arrayOf(s(R.string.XgramStickerPackOpen), s(R.string.XgramStickerPackAdd), s(R.string.CopyLink)),
                intArrayOf(ViewController.OptionColor.NORMAL, ViewController.OptionColor.NORMAL, ViewController.OptionColor.NORMAL),
                intArrayOf(R.drawable.deproko_baseline_insert_sticker_24, R.drawable.baseline_add_24, R.drawable.baseline_link_24)
              ) { _, id ->
                when (id) {
                  R.id.btn_xgramStickerPackOpen -> tdlib.ui().showStickerSet(host.controller, set.id, null)
                  R.id.btn_xgramStickerPackAdd -> XgramStickerPacks.addTo(host.controller, set, changed)
                  R.id.btn_xgramStickerPackLink -> UI.copyText("https://t.me/addstickers/" + set.name, R.string.CopiedLink)
                }
                true
              }
            }
          }
        }
      }
    }
    description(R.string.XgramStickerPacksInfo)
  }
}
