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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.fahadali.xgram.compose.LocalXgramHost
import com.fahadali.xgram.compose.ui.SettingsPage
import com.fahadali.xgram.compose.ui.s
import com.fahadali.xgram.compose.ui.str
import com.fahadali.xgram.compose.ui.tgxIcon
import com.fahadali.xgram.stories.XgramStoryPost
import org.drinkless.tdlib.TdApi
import org.thunderdog.challegram.R
import org.thunderdog.challegram.telegram.Tdlib

/**
 * New story: the photo as it will look, where it goes (My story first, then the channels and groups you can post to),
 * a caption, who sees it (your own story), how long it stays (Premium: 6, 12 or 48 hours too), keep it on the profile,
 * don't allow saving, and the Post story button floating at the bottom.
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
  val bottomInset = with(LocalDensity.current) { host.bottomInset.toDp() }

  SettingsPage(
    title = str(R.string.XgramStoryNew),
    overlay = {
      if (draft != null) {
        Box(Modifier.fillMaxSize().padding(end = 16.dp, bottom = 16.dp + bottomInset), contentAlignment = Alignment.BottomEnd) {
          ExtendedFloatingActionButton(
            onClick = {
              if (busy) return@ExtendedFloatingActionButton
              busy = true
              XgramStoryPost.post(tdlib, draft, TdApi.FormattedText(caption.trim(), arrayOf())) {
                busy = false
                XgramStoryPost.draft = null
                host.back()
              }
              // A problem shows a message; the button comes back after a moment
              host.controller.runOnUiThreadOptional({ busy = false }, null, 2500)
            },
            icon = {
              if (busy) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
              } else {
                Icon(tgxIcon(R.drawable.baseline_send_24), contentDescription = null)
              }
            },
            text = { Text(str(R.string.XgramStoryPost)) }
          )
        }
      }
    }
  ) {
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
            modifier = Modifier.width(200.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(28.dp))
          )
        }
      }
    }

    if (draft.chatIds.size > 1) {
      header(R.string.XgramStoryPostTo)
      group("postTo") {
        for (id in draft.chatIds) {
          radio(R.id.btn_xgramStoryPostTo, storyChatName(tdlib, id), draft.chatId == id, key = id.toString()) {
            draft.chatId = id
          }
        }
      }
    }

    header(R.string.XgramStoryCaption)
    item("caption") {
      TextField(
        value = caption, onValueChange = { caption = it },
        placeholder = { Text(str(R.string.XgramStoryCaptionHint)) },
        minLines = 2, maxLines = 6,
        shape = RoundedCornerShape(20.dp),
        colors = TextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
          unfocusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
          focusedIndicatorColor = Color.Transparent,
          unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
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

    header(R.string.XgramStoryOptions)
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
      switch(R.id.btn_xgramStoryKeep, s(if (own) R.string.XgramStoryKeep else R.string.XgramStoryKeepChat), s(R.string.XgramStoryKeepSub), checked = draft.keepOnProfile) {
        draft.keepOnProfile = it
        host.changed()
      }
      switch(R.id.btn_xgramStoryProtect, s(R.string.XgramStoryProtect), s(R.string.XgramStoryProtectSub), checked = draft.protectContent) {
        draft.protectContent = it
        host.changed()
      }
    }

    // Room for the floating button
    item("fabSpace") { Spacer(Modifier.height(96.dp)) }
  }
}

private fun storyChatName(tdlib: Tdlib, chatId: Long): String =
  if (chatId == tdlib.selfChatId()) s(R.string.XgramStoryMine) else tdlib.chatTitle(chatId)
