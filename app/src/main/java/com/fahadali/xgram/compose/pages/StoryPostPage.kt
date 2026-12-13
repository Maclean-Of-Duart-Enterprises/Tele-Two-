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

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.stories.XgramStoryPost
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R

/**
 * New story: the photo as it will look, where it goes (your story or a channel's), a caption, who sees it (your own
 * story), how long it stays (Premium: 6, 12 or 48 hours too), keep it on the profile, don't allow saving, and Post.
 */
@Composable
fun StoryPostPage() {
  val host = LocalXgramHost.current
  val tdlib = host.tdlib
  val draft = XgramStoryPost.draft
  var caption by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  val preview = remember(draft?.photoPath) {
    draft?.photoPath?.let { path ->
      val options = BitmapFactory.Options().apply { inSampleSize = 2 }
      BitmapFactory.decodeFile(path, options)?.asImageBitmap()
    }
  }

  SettingsPage(title = str(R.string.XgramStoryNew)) {
    host.version // read: rows follow the draft's changes
    if (draft == null) {
      description(R.string.XgramStoryPhotoError)
      return@SettingsPage
    }
    val premium = tdlib.hasPremium()
    val own = draft.chatId == tdlib.selfChatId()

    item("preview") {
      Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        if (preview != null) {
          Image(
            bitmap = preview, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.width(180.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(20.dp))
          )
        }
      }
    }

    if (draft.chatIds.size > 1) {
      group {
        value(R.id.btn_xgramStoryPostTo, s(R.string.XgramStoryPostTo), storyChatName(tdlib, draft.chatId)) {
          val ids = draft.chatIds
          host.controller.showOptions(
            s(R.string.XgramStoryPostTo),
            IntArray(ids.size) { it + 1 },
            Array(ids.size) { storyChatName(tdlib, ids[it]) }
          ) { _, id ->
            if (id in 1..ids.size) {
              draft.chatId = ids[id - 1]
              host.changed()
            }
            true
          }
        }
      }
    }

    item("caption") {
      OutlinedTextField(
        value = caption, onValueChange = { caption = it },
        label = { Text(str(R.string.XgramStoryCaption)) },
        minLines = 2, maxLines = 6,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
      )
    }

    if (own) {
      header(R.string.XgramStoryWhoCanSee)
      group("privacy") {
        radio(R.id.btn_xgramStoryPrivacyEveryone, s(R.string.XgramStoryEveryone), draft.privacy == XgramStoryPost.PRIVACY_EVERYONE) {
          draft.privacy = XgramStoryPost.PRIVACY_EVERYONE
        }
        radio(R.id.btn_xgramStoryPrivacyContacts, s(R.string.XgramStoryContacts), draft.privacy == XgramStoryPost.PRIVACY_CONTACTS) {
          draft.privacy = XgramStoryPost.PRIVACY_CONTACTS
        }
        radio(R.id.btn_xgramStoryPrivacyCloseFriends, s(R.string.XgramStoryCloseFriends), draft.privacy == XgramStoryPost.PRIVACY_CLOSE_FRIENDS) {
          draft.privacy = XgramStoryPost.PRIVACY_CLOSE_FRIENDS
        }
      }
    }

    group("options") {
      buttons(
        R.id.btn_xgramStoryDuration, s(R.string.XgramStoryDuration),
        listOf("6h" to 6 * 3600, "12h" to 12 * 3600, "24h" to 86400, "48h" to 2 * 86400),
        selected = if (premium) draft.activePeriod else 86400,
        enabled = premium,
        subtitle = if (premium) null else s(R.string.XgramStoryDurationPremium)
      ) {
        draft.activePeriod = it
        host.changed()
      }
      switch(R.id.btn_xgramStoryKeep, s(R.string.XgramStoryKeep), s(R.string.XgramStoryKeepSub), checked = draft.keepOnProfile) {
        draft.keepOnProfile = it
        host.changed()
      }
      switch(R.id.btn_xgramStoryProtect, s(R.string.XgramStoryProtect), s(R.string.XgramStoryProtectSub), checked = draft.protectContent) {
        draft.protectContent = it
        host.changed()
      }
    }

    item("post") {
      Button(
        onClick = {
          busy = true
          XgramStoryPost.post(tdlib, draft, TdApi.FormattedText(caption.trim(), arrayOf())) {
            busy = false
            XgramStoryPost.draft = null
            host.back()
          }
          // A problem shows a toast; the button comes back after a moment
          host.controller.runOnUiThreadOptional({ busy = false }, null, 2500)
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 56.dp),
        contentPadding = ButtonDefaults.contentPaddingFor(56.dp)
      ) {
        Text(str(R.string.XgramStoryPost), style = MaterialTheme.typography.titleMedium)
      }
    }
  }
}

private fun storyChatName(tdlib: org.thunderdog.challegram.telegram.Tdlib, chatId: Long): String =
  if (chatId == tdlib.selfChatId()) s(R.string.XgramStoryMine) else tdlib.chatTitle(chatId)
