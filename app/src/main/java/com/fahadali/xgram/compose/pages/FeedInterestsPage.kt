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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.fahadali.xgram.chats.XgramFeedController
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.str
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.tool.UI

/**
 * Feed interests (the icon at the top of the Feed): Telegram's categories as checkboxes. Each tap is saved at once and
 * the Feed's For you refreshes with it.
 */
@Composable
fun FeedInterestsPage() {
  val host = LocalXgramHost.current
  val tdlib = host.tdlib
  var categories by remember { mutableStateOf<Array<TdApi.NewsfeedInterestCategory>?>(null) }
  var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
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

  SettingsPage(title = str(R.string.XgramFeedInterests)) {
    description(R.string.XgramFeedInterestsInfo)
    val list = categories
    when {
      list == null -> loading()
      list.isEmpty() -> description(R.string.XgramFeedNoInterests)
      else -> group("categories") {
        list.forEach { category ->
          val title = if (category.emoji.isNullOrEmpty()) category.title else category.emoji + "  " + category.title
          checkbox(R.id.btn_xgramFeedInterests, title, checked = selected.contains(category.id), key = category.id.toString()) { on ->
            val next = if (on) selected + category.id else selected - category.id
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
        }
      }
    }
  }
}
