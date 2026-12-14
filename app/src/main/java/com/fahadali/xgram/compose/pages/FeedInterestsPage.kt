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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahadali.xgram.chats.XgramFeedController
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.UI
import org.thunderdog.challegram.unsorted.Settings

/**
 * Feed settings (the tune button in the Feed, or a long press on the Feed tab): the interests For you recommends by,
 * as chips, each tap saved at once; and which channels Following shows (all joined ones or one chat folder's).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedInterestsPage() {
  val host = LocalXgramHost.current
  val tdlib = host.tdlib
  var categories by remember { mutableStateOf<Array<TdApi.NewsfeedInterestCategory>?>(null) }
  var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
  var folder by remember { mutableStateOf(Settings.instance().pmc().getInt(XgramFeedController.KEY_FOLDER, 0)) }
  LaunchedEffect(host.version) {
    tdlib.send(TdApi.GetNewsfeedInterestCategories()) { result, error ->
      UI.post {
        if (error != null) {
          UI.showError(error)
          categories = emptyArray()
        } else {
          categories = result.categories
          selected = result.selectedCategoryIds.toSet()
        }
      }
    }
  }

  SettingsPage(title = str(R.string.XgramFeedSettings)) {
    header(R.string.XgramFeedInterests)
    val list = categories
    when {
      list == null -> loading()
      list.isEmpty() -> description(R.string.XgramFeedNoInterests)
      else -> group("interests") {
        custom("chips", R.id.btn_xgramFeedInterests) { shapes ->
          val cs = MaterialTheme.colorScheme
          Box(Modifier.fillMaxWidth().clip(shapes.shape).background(cs.surfaceBright).padding(horizontal = 16.dp, vertical = 16.dp)) {
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              list.forEach { category ->
                val on = selected.contains(category.id)
                val label = if (category.emoji.isNullOrEmpty()) category.title else category.emoji + " " + category.title
                Box(
                  Modifier
                    .heightIn(min = 40.dp)
                    .clip(CircleShape)
                    .background(if (on) cs.primary else cs.secondaryContainer)
                    .toggleable(value = on, role = Role.Checkbox) { now ->
                      val next = if (now) selected + category.id else selected - category.id
                      selected = next
                      tdlib.send(TdApi.SetNewsfeedInterestCategories(next.toIntArray())) { _, error ->
                        UI.post {
                          if (error != null) {
                            UI.showError(error)
                          } else {
                            XgramFeedController.onInterestsChanged(tdlib)
                          }
                        }
                      }
                    }
                    .padding(horizontal = 16.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    label,
                    color = if (on) cs.onPrimary else cs.onSecondaryContainer,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                  )
                }
              }
            }
          }
        }
      }
    }
    description(R.string.XgramFeedInterestsHint)

    // Following: every joined channel, or the channels of one chat folder
    val folders = tdlib.chatFolders()
    if (folders.isNotEmpty()) {
      header(R.string.XgramFeedFolders)
      group("folders") {
        val choose = { id: Int ->
          folder = id
          Settings.instance().pmc().putInt(XgramFeedController.KEY_FOLDER, id)
          XgramFeedController.onFolderChanged(tdlib)
        }
        radio(R.id.btn_xgramFeedInterests, s(R.string.XgramFeedFoldersAll), selected = folder == 0, key = "folder0") { choose(0) }
        folders.forEach { info ->
          radio(R.id.btn_xgramFeedInterests, info.name.text.text, selected = folder == info.id, key = "folder" + info.id) { choose(info.id) }
        }
      }
      description(R.string.XgramFeedFoldersInfo)
    }
  }
}
